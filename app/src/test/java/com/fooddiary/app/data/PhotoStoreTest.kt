package com.fooddiary.app.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/**
 * Живой [PhotoStore] на файловой системе процесса — тот случай, который
 * Robolectric-тесты репозитория проверить не могут: они работают поверх
 * [InMemoryPhotoStore], и «строка в БД есть, файла нет» там не воспроизводится.
 *
 * Ввод-вывод хранилища идёт через `java.nio.file`, а не `File.writeBytes()`:
 * в Robolectric эти два пути расходятся — запись уходит в песочный FS, а
 * `File.listFiles()`/`isFile` смотрят на настоящий диск. На устройстве разницы
 * нет, но без этого тест проверял бы песочницу Robolectric, а не контракт
 * хранилища (именно так и проглядели пустую папку `photos/` на телефоне).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PhotoStoreTest {

    private val root: File = File(ApplicationProvider.getApplicationContext<Context>().cacheDir, "store-test")

    /** Байты файла — через тот же `java.nio.file`, что и запись. */
    private fun bytesOf(file: File?): List<Int>? =
        file?.let { java.nio.file.Files.readAllBytes(it.toPath()).map { b -> b.toInt() } }

    @Test
    fun `persist writes a readable file`() {
        root.deleteRecursively()
        val store = PhotoStore(root)

        val id = store.persist(entryId = 11, source = byteArrayOf(1, 2, 3, 4))

        val file = store.fileOf(11, id)
        assertTrue("файл снимка должен существовать", file != null && file.isFile)
        assertEquals(listOf(1, 2, 3, 4), bytesOf(file))
    }

    @Test
    fun `copy duplicates a saved photo under a new id`() {
        root.deleteRecursively()
        val store = PhotoStore(root)
        val id = store.persist(12, byteArrayOf(7, 7, 7))

        val copyId = store.copy(12, id)

        assertTrue("копия обязана появиться", copyId != null)
        assertNotEquals(id, copyId)
        assertEquals(listOf(7, 7, 7), bytesOf(store.fileOf(12, copyId!!)))
    }

    @Test
    fun `copy of a missing photo returns nothing`() {
        root.deleteRecursively()

        assertTrue(PhotoStore(root).copy(12, "net-takogo-fayla") == null)
    }

    @Test
    fun `retain does not drop the kept photo even if another id starts with the same prefix`() {
        root.deleteRecursively()
        val store = PhotoStore(root)
        val keep = store.persist(15, byteArrayOf(1))
        val other = store.persist(15, byteArrayOf(2))

        assertEquals(1, store.retain(15, setOf(keep)))
        assertEquals(0, store.retain(15, setOf(keep)))
        assertTrue(store.fileOf(15, keep) != null)
    }

    @Test
    fun `retain removes files outside the keep list`() {
        root.deleteRecursively()
        val store = PhotoStore(root)
        val keep = store.persist(13, byteArrayOf(1))
        val doomed = store.persist(13, byteArrayOf(2))

        val removed = store.retain(13, setOf(keep))

        assertEquals(1, removed)
        assertTrue(store.fileOf(13, keep) != null)
        assertTrue(store.fileOf(13, doomed) == null)
    }

    @Test
    fun `deleteAll removes the whole entry folder`() {
        root.deleteRecursively()
        val store = PhotoStore(root)
        store.persist(14, byteArrayOf(1))
        store.persist(14, byteArrayOf(2))

        store.deleteAll(14)

        assertTrue("папка записи обязана исчезнуть", !File(root, "14").exists())
    }

    @Test
    fun `new photos for an unsaved entry live in the staging folder`() {
        // Раньше снимки новой записи уходили в каталог `photos/0`: mkdirs() на имени
        // "0" в Android не создаёт папку, Files.write бросал IOException — файл
        // молча не появлялся, хотя строка в БД оставалась.
        root.deleteRecursively()
        val store = PhotoStore(root)

        val id = store.persist(PhotoStore.TEMP_ENTRY, byteArrayOf(9, 9))

        assertTrue(store.fileOf(PhotoStore.TEMP_ENTRY, id) != null)
        assertTrue("временный каталог — строка, а не каталог записи", File(root, PhotoStore.STAGING_DIR).isDirectory)
    }

    @Test
    fun `staged photos move to the entry folder on adopt`() = runBlocking {
        root.deleteRecursively()
        val store = PhotoStore(root)
        val dao = AppDb.get(ApplicationProvider.getApplicationContext()).entryPhotoDao()
        val id = store.persist(PhotoStore.TEMP_ENTRY, byteArrayOf(5, 6))
        dao.insertAll(listOf(EntryPhoto(entryId = PhotoStore.TEMP_ENTRY, sortOrder = 0, fileName = id)))

        store.adoptStaged(77, dao)

        assertTrue("файл обязан переехать в каталог записи", store.fileOf(77, id) != null)
        assertTrue(store.fileOf(PhotoStore.TEMP_ENTRY, id) == null)
        assertEquals(listOf(5, 6), bytesOf(store.fileOf(77, id)))
        assertEquals(listOf(id), dao.byEntry(77).map { it.fileName })
        assertTrue("временный каталог обязан опустеть", File(root, PhotoStore.STAGING_DIR).list().isNullOrEmpty())
    }

    @Test
    fun `dropStaged empties the staging folder`() {
        root.deleteRecursively()
        val store = PhotoStore(root)
        store.persist(PhotoStore.TEMP_ENTRY, byteArrayOf(1))

        store.dropStaged()

        assertTrue(File(root, PhotoStore.STAGING_DIR).list().isNullOrEmpty())
    }
}
