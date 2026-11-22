package com.fooddiary.app.data

import android.content.Context
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Локальное хранилище фотографий записей.
 *
 * Файлы лежат во внутренней директории `photos/<entryId>/<uuid>.jpg`:
 * папка привязана к id записи, поэтому удаление записи — это `deleteAll(entryId)`.
 * id фото — это имя файла без расширения; сам путь выводится из id, наружу он не отдаётся.
 *
 * Снимки ещё не сохранённой записи (её id известен только после вставки) лежат
 * в `photos/<TEMP_ENTRY>` и переезжают в каталог записи вместе с её строками.
 *
 * Ввод-вывод синхронный, кроме [adoptStaged]: вызывающий обязан запускать его
 * на IO-диспетчере.
 *
 * Хранилище открыто для наследования: интеграционные тесты ставят сюда память,
 * потому что Robolectric разводит запись и чтение файлов по разным FS.
 */
open class PhotoStore(private val root: File) {

    init { if (root.path.isNotEmpty()) root.mkdirs() }

    /** Боевой вариант: внутреннее хранилище приложения. */
    constructor(context: Context) : this(File(context.filesDir, DIR))

    /**
     * Каталог снимков записи, которая ещё не вставлена в БД. Отдельный, а не
     * `photos/0`: каталог с именем `0` в Android не создаётся, а молча проваленная
     * запись — это строка в БД без файла (см. [PhotoStoreTest]).
     */
    private val stagingDir: File = File(root, STAGING_DIR)

    /** Путь к снимку; [TEMP_ENTRY] — временный каталог новых снимков. */
    protected fun photoPath(entryId: Long, photoId: String): File =
        File(entryDir(entryId), "$photoId.$EXT")

    /** Есть ли файл по пути хранилища — точка, которую подменяют тесты (см. InMemoryPhotoStore). */
    protected open fun existsAt(path: File): Boolean = path.isFile

    /** Каталог записи; [TEMP_ENTRY] — временное хранилище новых снимков. */
    protected fun entryDir(entryId: Long): File =
        if (entryId == TEMP_ENTRY) stagingDir else File(root, entryId.toString())

    /** Каталог записи вместе с родителями — путь существует, пока на нём есть снимки. */
    private fun entryDirOrCreate(entryId: Long): File {
        val dir = entryDir(entryId)
        // mkdirs() возвращает false и на уже существующей папке, и на отказе —
        // проверять здесь нечем, поэтому ошибка наружу придёт из записи файла.
        dir.mkdirs()
        return dir
    }

    /** Убирает каталог записи, если в нём ничего не осталось. */
    private fun dirWhenEmpty(entryId: Long) = entryDir(entryId).deleteWhenEmpty()

    /**
     * Сохраняет содержимое [source] под новым id и возвращает id фото.
     *
     * Запись идёт через `java.nio.file`, а не `File.writeBytes()`: в Robolectric
     * эти два пути расходятся (запись уходит в песочный FS, `listFiles()`/`isFile`
     * смотрят на настоящий диск), и интеграционный тест не увидел бы сохранённый
     * снимок. На телефоне разницы нет — см. [PhotoStoreTest].
     */
    open fun persist(entryId: Long, source: ByteArray): String {
        val dir = entryDirOrCreate(entryId)
        val id = UUID.randomUUID().toString()
        val dest = photoPath(entryId, id)
        try {
            java.nio.file.Files.write(dest.toPath(), source)
        } catch (t: IOException) {
            dest.delete()
            dir.deleteWhenEmpty()
            throw IllegalStateException("Не удалось сохранить фото", t)
        }
        return id
    }

    /** Копирует уже сохранённое фото под новый id (дубликаты в черновике не пережимаем). */
    open fun copy(entryId: Long, existingId: String): String? {
        val src = fileOf(entryId, existingId) ?: return null
        val id = UUID.randomUUID().toString()
        val dest = photoPath(entryId, id)
        return try {
            java.nio.file.Files.copy(src.toPath(), dest.toPath())
            id
        } catch (t: IOException) {
            dest.delete()
            dirWhenEmpty(entryId)
            null
        }
    }

    /** Файл фото по id, если он ещё жив. */
    open fun fileOf(entryId: Long, photoId: String): File? {        // id приходит из БД, но всё равно не позволяем ему гулять по дереву.
        if (photoId.isEmpty() || photoId.any { it == '/' || it == '\\' || it == '.' }) return null
        val f = photoPath(entryId, photoId)
        return if (existsAt(f)) f else null
    }

    /**
     * Удаляет файлы, которых нет среди [keepIds]. Возвращает число удалённых.
     *
     * Синхронный ввод-вывод: запускать на IO-диспетчере.
     */
    open fun retain(entryId: Long, keepIds: Set<String>): Int {
        val dir = entryDir(entryId)
        // list() читает реальный диск: на несуществующей папке это null.
        val onDisk = dir.list() ?: return 0
        val keep = keepIds.filter { valid(it) }.map { "$it.$EXT" }.toSet()
        var removed = 0
        onDisk.forEach { name ->
            if (name !in keep) {
                if (File(dir, name).delete()) removed++
            }
        }
        dir.deleteWhenEmpty()
        return removed
    }

    /**
     * Переносит снимки, сохранённые под [TEMP_ENTRY], в каталог записи [entryId]
     * и переписывает id в её строках. Вызывать в той же транзакции, что и вставку
     * записи: строки и файлы переезжают вместе.
     *
     * Точки [stagedRows]/[moveStaged]/[reassignStaged] существуют ради
     * InMemoryPhotoStore: у снимков в памяти нет реального файла, поэтому там
     * переезд — это перенос ключа, а не `Files.move`.
     */
    suspend fun adoptStaged(entryId: Long, dao: EntryPhotoDao) {
        val staged = stagedRows(dao)
        if (staged.isEmpty()) return
        moveStaged(staged, entryId)
        reassignStaged(dao, entryId)
    }

    /** Строки временных снимков. */
    protected open suspend fun stagedRows(dao: EntryPhotoDao): List<EntryPhoto> = dao.byEntry(TEMP_ENTRY)

    /** Перенос временных файлов в каталог записи. */
    protected open suspend fun moveStaged(staged: List<EntryPhoto>, entryId: Long) {
        withContext(Dispatchers.IO) {
            val dir = entryDirOrCreate(entryId)
            staged.forEach { row ->
                val src = photoPath(TEMP_ENTRY, row.fileName)
                java.nio.file.Files.move(src.toPath(), File(dir, "${row.fileName}.$EXT").toPath())
            }
            stagingDir.deleteWhenEmpty()
        }
    }

    /** id строк записи переходит с [TEMP_ENTRY] на реальный. */
    protected open suspend fun reassignStaged(dao: EntryPhotoDao, entryId: Long) {
        dao.reassignEntryId(TEMP_ENTRY, entryId)
    }

    /** Снимает все временные снимки — черновик закрыли, ничего не сохранив. */
    open fun dropStaged() {
        stagingDir.listFiles()?.forEach { it.delete() }
        stagingDir.deleteWhenEmpty()
    }

    /** Полностью убирает папку записи (вместе с фото). */
    open fun deleteAll(entryId: Long) {
        entryDir(entryId).deleteRecursively()
    }

    /** Есть ли хоть одно существующее фото записи. */
    fun exists(entryId: Long, photoId: String): Boolean = fileOf(entryId, photoId) != null

    private fun valid(id: String): Boolean =
        id.isNotEmpty() && !id.any { it == '/' || it == '\\' || it == '.' }

    private fun File.deleteWhenEmpty() {
        if (isDirectory && (list().orEmpty().isEmpty())) delete()
    }

    companion object {
        const val DIR = "photos"
        const val EXT = "jpg"

        /** Имя каталога новых снимков: цифра `0` в Android не создаётся как папка. */
        const val STAGING_DIR = "pending"

        /** Место для снимков записи, которая ещё не вставлена в БД. */
        const val TEMP_ENTRY = -1L
    }
}
