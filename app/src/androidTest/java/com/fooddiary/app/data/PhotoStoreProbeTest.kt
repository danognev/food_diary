package com.fooddiary.app.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Проверка пути фото на устройстве: юнит-тесты не могут отличить «строка в БД
 * есть, файла нет» — там файловое хранилище подменено памятью.
 *
 * Отчёт идёт в logcat с тегом [TAG], прогон читается через `adb logcat -s FDPROBE`.
 */
@RunWith(AndroidJUnit4::class)
class PhotoStoreProbeTest {

    @Test
    fun probeLivePhotoStore() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = PhotoStore(context)
        val bytes = ByteArray(4096) { (it % 251).toByte() }
        val photosRoot = File(context.filesDir, "photos")

        // 1) persist + retain + deleteAll на живом PhotoStore.
        val id = store.persist(PROBE_ENTRY, bytes)
        val file = store.fileOf(PROBE_ENTRY, id)
        log("persist -> id=$id, path=${file?.absolutePath}, isFile=${file?.isFile}, size=${file?.length()}")
        log("retain(keep=id) удалил=${store.retain(PROBE_ENTRY, setOf(id))}")
        store.deleteAll(PROBE_ENTRY)
        log("deleteAll -> папка existeв=${File(photosRoot, PROBE_ENTRY.toString()).exists()}")

        // 2) тот же путь через Repository: строка БД и файл обязаны появиться вместе.
        val repo = Repository(AppDb.get(context), store)
        val entryId = repo.saveEntry(probeSaved(note = "probe", photos = listOf(PhotoDraft(bytes = bytes))))
        val saved = repo.entryWithFoods(entryId)!!
        log("saveEntry -> entryId=$entryId, строк фото=${saved.photos.size}")
        withContext(Dispatchers.IO) {
            saved.photos.forEach { p ->
                val f = repo.photoFile(entryId, p.fileName)
                log("photo ${p.fileName}: path=${f?.absolutePath} isFile=${f?.isFile} size=${f?.length()}")
            }
        }
        repo.deleteEntry(entryId)
        log("deleteEntry -> папка существует=${File(photosRoot, entryId.toString()).exists()}")

        // Прямая проверка контракта: если строка есть, файл обязан быть живым.
        val id2 = repo.saveEntry(probeSaved(note = "probe2", timeSeconds = 3660, photos = listOf(PhotoDraft(bytes = bytes))))
        val rows = repo.entryWithFoods(id2)!!.photos
        val alive = rows.count { repo.photoFile(id2, it.fileName)?.isFile == true }
        log("контракт: строк=${rows.size}, живых файлов=$alive")
        repo.deleteEntry(id2)
        assertTrue("на каждую строку фото обязан быть файл", rows.isEmpty() || alive == rows.size)
    }

    /**
     * Автосохранение пересохраняет запись много раз: кадр обязан остаться под id
     * черновика и не множиться — иначе строки фото указывали бы на удалённые файлы.
     */
    @Test
    fun reSavingTheSameDraftKeepsOnePhotoFile() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = PhotoStore(context)
        val repo = Repository(AppDb.get(context), store)
        val bytes = ByteArray(2048) { (it % 197).toByte() }
        val draftId = "00000000-0000-4000-8000-000000000001"
        val draft = listOf(PhotoDraft(bytes = bytes, bytesId = draftId))

        val entryId = repo.saveEntry(probeSaved(note = "стабильный id", photos = draft))
        val firstName = repo.entryWithFoods(entryId)!!.photos.single().fileName
        log("первое сохранение -> fileName=$firstName")

        repo.saveEntry(probeSaved(id = entryId, note = "стабильный id", photos = draft))
        val again = repo.entryWithFoods(entryId)!!.photos.single()
        log("второе сохранение -> fileName=${again.fileName}")

        val files = File(context.filesDir, "photos/$entryId").listFiles()?.filter { it.isFile }.orEmpty()
        log("файлов в папке записи: ${files.size}")

        assertEquals("имя файла обязано пережить пересохранение", firstName, again.fileName)
        assertEquals("пересохранение не плодит копии", 1, files.size)
        assertTrue("файл обязан быть живым", repo.photoFile(entryId, again.fileName)?.isFile == true)

        repo.deleteEntry(entryId)
    }

    private fun probeSaved(
        id: Long = 0L,
        note: String,
        timeSeconds: Int = 3600,
        photos: List<PhotoDraft>,
    ) = SavedEntry(
        id = id,
        dateEpochDay = PROBE_DAY,
        timeSeconds = timeSeconds,
        hungerBefore = 5,
        satietyAfter = 5,
        emotions = emptyList(),
        note = note,
        foods = emptyList(),
        photos = photos,
    )

    private fun log(message: String) = android.util.Log.i(TAG, message)

    private companion object {
        const val TAG = "FDPROBE"
        const val PROBE_ENTRY = 999_001L
        const val PROBE_DAY = 20708
    }
}
