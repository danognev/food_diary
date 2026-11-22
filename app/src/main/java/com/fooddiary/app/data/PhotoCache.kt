package com.fooddiary.app.data

import android.content.Context
import java.io.File
import java.util.UUID

/**
 * Временное хранилище снимков, которые пользователь приложил к черновику,
 * но запись ещё не сохранена. Файлы живут в cacheDir и переживают только
 * сессию редактирования: [clear] вызывается, когда редактор закрывается.
 *
 * Всё ввод-вывод синхронное — запускать на IO-диспетчере.
 */
class PhotoCache(private val context: Context) {

    /** Контекст нужен импорту фото: чтение из пикера идёт через ContentResolver. */
    fun context(): Context = context.applicationContext

    private val dir: File = File(context.cacheDir, DIR).apply { mkdirs() }

    /** Кладёт байты во временный файл и возвращает id для черновика. */
    fun stash(bytes: ByteArray): String {
        dir.mkdirs()
        val id = UUID.randomUUID().toString()
        File(dir, "$id.$EXT").writeBytes(bytes)
        return id
    }

    /** Байты временного фото; null — файл уже стёрт (например, кэш почистила система). */
    fun read(id: String): ByteArray? {
        val f = fileOf(id) ?: return null
        return runCatching { f.readBytes() }.getOrNull()
    }

    fun fileOf(id: String): File? {
        if (id.isEmpty() || id.any { it == '/' || it == '\\' || it == '.' }) return null
        val f = File(dir, "$id.$EXT")
        return if (f.isFile) f else null
    }

    /** Убирает один временный снимок — пользователь передумал его прикладывать. */
    fun discard(id: String) {
        fileOf(id)?.delete()
    }

    /** Убирает все временные снимки. */
    fun clear() {
        dir.deleteRecursively()
    }

    private companion object {
        const val DIR = "photo_drafts"
        const val EXT = "jpg"
    }
}
