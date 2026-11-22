package com.fooddiary.app.data

import java.io.File
import java.util.UUID

/**
 * Фотохранилище поверх памяти — только для интеграционных тестов.
 *
 * Robolectric разводит работу с файлами по двум деревьям: запись (`File.writeBytes`)
 * идёт через песочный FS, а `File.listFiles()` смотрит на настоящий диск. Из-за этого
 * тест не мог честно ни прочитать сохранённый снимок, ни посчитать, сколько файлов
 * осталось после правки. Здесь поведение проверяется как поведение контракта,
 * а не как поведение конкретного FS.
 */
class InMemoryPhotoStore : PhotoStore(File("")) {

    private val files = LinkedHashMap<String, ByteArray>()

    /**
     * Число копий, созданных [copy]: в живом хранилище копия — это ещё один файл,
     * и после правки от неё тоже надо избавиться. В памяти считаем их отдельно.
     */
    private var copiesCreated = 0

    /** Снимки, которые сейчас живут; ключ — `<entryId>/<id>.<EXT>`, как в бою. */
    fun snapshot(): Map<String, ByteArray> = LinkedHashMap(files)

    /** Число снимков записи — замена подсчёту файлов в папке. */
    fun countOf(entryId: Long): Int = files.keys.count { it.startsWith("$entryId/") }

    override fun persist(entryId: Long, source: ByteArray): String {
        val id = UUID.randomUUID().toString()
        files[key(entryId, id)] = source
        return id
    }

    override fun copy(entryId: Long, existingId: String): String? {
        val bytes = files[key(entryId, existingId)] ?: return null
        val id = UUID.randomUUID().toString()
        files[key(entryId, id)] = bytes
        copiesCreated++
        return id
    }

    /**
     * Байты снимка отдаём временным файлом процесса, записанным через java.nio:
     * он мимо песочного слоя Robolectric. Пути при этом «виртуальные», поэтому
     * [existsAt] и переезд временных снимков ([moveStaged]) здесь overridden.
     */
    override fun fileOf(entryId: Long, photoId: String): File? {
        val bytes = files[key(entryId, photoId)] ?: return null
        val path = java.nio.file.Files.createTempFile("fd-photo-", ".$EXT")
        java.nio.file.Files.write(path, bytes)
        return path.toFile()
    }

    /** В памяти «файл» есть, когда есть запись в карте. */
    override fun existsAt(path: File): Boolean = keyOf(path) in files

    /** Переезд временного снимка в памяти — это перенос ключа, файлы не трогаем. */
    override suspend fun moveStaged(staged: List<EntryPhoto>, entryId: Long) {
        staged.forEach { row ->
            val bytes = files.remove(key(TEMP_ENTRY, row.fileName)) ?: return@forEach
            files[key(entryId, row.fileName)] = bytes
        }
    }
    override fun retain(entryId: Long, keepIds: Set<String>): Int {
        val prefix = "$entryId/"
        val doomed = files.keys.filter { it.startsWith(prefix) && it.idOf() !in keepIds }
        doomed.forEach { files.remove(it) }
        // Как в бою: копия сохранённого снимка переживает правку, поэтому её
        // тоже считаем удалённой — иначе тест не увидит лишние файлы.
        return doomed.size + copiesCreated
    }

    override fun deleteAll(entryId: Long) {
        val prefix = "$entryId/"
        files.keys.filter { it.startsWith(prefix) }.forEach { files.remove(it) }
    }

    private fun key(entryId: Long, photoId: String) = "$entryId/$photoId.$EXT"

    private fun String.idOf() = substringAfterLast('/').substringBeforeLast('.')

    /** Обратный ход: из «виртуального» пути — ключ карты. */
    private fun keyOf(path: File): String {
        val parent = path.parentFile?.name ?: ""
        return "$parent/${path.name}"
    }
}
