package com.fooddiary.app.data

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

/** Интеграционные тесты DAO + репозитория поверх in-memory SQLite. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
class DaoRepositoryTest {

    private lateinit var db: AppDb
    private lateinit var repo: Repository
    private lateinit var photos: InMemoryPhotoStore

    private val sampleDay = LocalDate.of(2026, 11, 11).toEpochDay().toInt()
    private val otherDay = LocalDate.of(2026, 11, 12).toEpochDay().toInt()

    // Содержимое снимков в тесте произвольное: хранилище его не разбирает.
    private val byte1 = byteArrayOf(1, 2, 3)
    private val byte2 = byteArrayOf(9, 8, 7, 6)

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        db = Room.inMemoryDatabaseBuilder(context, AppDb::class.java)
            .allowMainThreadQueries()
            .build()
        // Хранилище снимков — память: Robolectric разводит запись и чтение
        // файлов по разным FS, и проверка диска получилась бы проверкой Robolectric.
        photos = InMemoryPhotoStore()
        repo = Repository(db, photos)
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun baseEntry(id: Long = 0L, day: Int = sampleDay, time: Int = 8 * 3600) = SavedEntry(
        id = id,
        dateEpochDay = day,
        timeSeconds = time,
        hungerBefore = 7,
        satietyAfter = 3,
        emotions = listOf("Тревога", "Радость"),
        note = "Шёл по улице и голодный",
        foods = listOf(
            FoodDraft("Яблоко", "200 г"),
            FoodDraft("Хлеб", ""),
        ),
    )

    @Test
    fun `save entry then observe it on its day with foods`() = runBlocking {
        val id = repo.saveEntry(baseEntry())
        assertTrue(id > 0)

        val list = repo.entriesOn(sampleDay).first()
        assertEquals(1, list.size)
        val e = list.first()
        assertEquals(id, e.entry.id)
        assertEquals(7, e.entry.hungerBefore)
        assertEquals(3, e.entry.satietyAfter)
        assertEquals("Тревога, Радость", e.entry.emotions)
        assertEquals(2, e.foods.size)
        assertEquals("Яблоко", e.foods[0].name)
        assertEquals("200 г", e.foods[0].quantity)
        assertEquals("", e.foods[1].quantity)
        assertEquals(0, e.foods[0].sortOrder)
        assertEquals(1, e.foods[1].sortOrder)
    }

    @Test
    fun `entries listed chronologically within a day`() = runBlocking {
        repo.saveEntry(baseEntry(time = 18 * 3600 + 15 * 60))
        repo.saveEntry(baseEntry(time = 8 * 3600))
        repo.saveEntry(baseEntry(day = otherDay))

        val list = repo.entriesOn(sampleDay).first()
        assertEquals(2, list.size)
        assertEquals(8 * 3600, list[0].entry.timeSeconds)
        assertEquals(18 * 3600 + 15 * 60, list[1].entry.timeSeconds)
    }

    @Test
    fun `scale values are coerced into 1-10 on save`() = runBlocking {
        repo.saveEntry(baseEntry().copy(hungerBefore = 0, satietyAfter = 11))
        val e = repo.entriesOn(sampleDay).first().first()
        assertEquals(1, e.entry.hungerBefore)
        assertEquals(10, e.entry.satietyAfter)
    }

    @Test
    fun `updating replaces fields and foods`() = runBlocking {
        val id = repo.saveEntry(baseEntry())
        repo.saveEntry(
            SavedEntry(
                id = id,
                dateEpochDay = sampleDay,
                timeSeconds = 12 * 3600,
                hungerBefore = 4,
                satietyAfter = 8,
                emotions = emptyList(),
                note = "Обновлённые заметки",
                foods = listOf(FoodDraft("Чай", "1 стакан")),
            ),
        )
        val e = repo.entryWithFoods(id)!!
        assertEquals(12 * 3600, e.entry.timeSeconds)
        assertEquals(4, e.entry.hungerBefore)
        assertEquals("", e.entry.emotions)
        assertEquals("Обновлённые заметки", e.entry.note)
        assertEquals(1, e.foods.size)
        assertEquals("Чай", e.foods[0].name)
    }

    @Test
    fun `delete removes entry and its foods and clears calendar mark`() = runBlocking {
        val id = repo.saveEntry(baseEntry())
        assertEquals(listOf(sampleDay), repo.daysWithEntries(listOf(sampleDay)).first())

        repo.deleteEntry(id)

        assertTrue(repo.entriesOn(sampleDay).first().isEmpty())
        assertEquals(emptyList<Int>(), repo.daysWithEntries(listOf(sampleDay, otherDay)).first())
        assertTrue(repo.entryWithFoods(id) == null)
    }

    @Test
    fun `loadRange normalizes inverted bounds`() = runBlocking {
        repo.saveEntry(baseEntry(day = otherDay))
        repo.saveEntry(baseEntry(day = sampleDay))

        val list = repo.loadRange(otherDay, sampleDay)
        assertEquals(2, list.size)
    }

    @Test
    fun `эмоции вне закрытого набора уходят при сохранении`() = runBlocking {
        val id = repo.saveEntry(baseEntry().copy(emotions = listOf("Стресс", " тревога ", "уверенность")))
        // «Стресс» в закрытом набора нет — он уходит; остальное остаётся как введено.
        assertEquals("тревога, уверенность", repo.entryWithFoods(id)!!.entry.emotions)
    }

    // ---------- фото заметки ----------

    @Test
    fun `save stores photos in order and files are readable`() = runBlocking {
        val id = repo.saveEntry(baseEntry().copy(photos = listOf(PhotoDraft(bytes = byte1), PhotoDraft(bytes = byte2))))

        val e = repo.entryWithFoods(id)!!
        assertEquals(2, e.photos.size)
        assertEquals(0, e.photos[0].sortOrder)
        assertEquals(1, e.photos[1].sortOrder)
        // Порядок сохранён, а содержимое каждого снимка дошло до хранилища целым.
        assertEquals(
            listOf(byte1.toList(), byte2.toList()),
            e.photos.map { repo.photoFile(id, it.fileName)?.readBytes()?.toList() },
        )
    }

    @Test
    fun `update keeps existing photo and drops removed one`() = runBlocking {
        val id = repo.saveEntry(baseEntry().copy(photos = listOf(PhotoDraft(bytes = byte1), PhotoDraft(bytes = byte2))))
        val first = repo.entryWithFoods(id)!!.photos[0].fileName

        // Черновик вернулся с одним старым снимком: второй убран пользователем.
        repo.saveEntry(baseEntry().copy(id = id, photos = listOf(PhotoDraft(existingId = first))))

        val e = repo.entryWithFoods(id)!!
        assertEquals(1, e.photos.size)
        assertTrue(repo.photoFile(id, e.photos[0].fileName) != null)
        // Убранный снимок не должен остаться сиротой в хранилище.
        assertEquals(1, photoFilesOf(id))
    }

    /**
     * Автосохранение пишет одну запись много раз: снимок обязан лежать в одном
     * файле, а не плодить копии с каждой правкой.
     */
    @Test
    fun `repeated save keeps one file per photo`() = runBlocking {
        val id = repo.saveEntry(
            baseEntry().copy(photos = listOf(PhotoDraft(bytes = byte1, bytesId = "stashed"))),
        )
        // Тот же снимок уходит в базу повторно: те же байты под тем же id.
        repo.saveEntry(
            baseEntry().copy(id = id, photos = listOf(PhotoDraft(bytes = byte1, bytesId = "stashed"))),
        )

        val e = repo.entryWithFoods(id)!!
        assertEquals(listOf("stashed"), e.photos.map { it.fileName })
        assertEquals(1, photoFilesOf(id))
        assertEquals(byte1.toList(), repo.photoFile(id, "stashed")?.readBytes()?.toList())
    }

    @Test
    fun `delete entry removes its photo files`() = runBlocking {
        val id = repo.saveEntry(baseEntry().copy(photos = listOf(PhotoDraft(bytes = byte1))))
        assertEquals(1, photoFilesOf(id))

        repo.deleteEntry(id)

        assertEquals(0, photoFilesOf(id))
    }

    @Test
    fun `photo drafts without bytes or id are skipped`() = runBlocking {
        val id = repo.saveEntry(
            baseEntry().copy(photos = listOf(PhotoDraft(), PhotoDraft(bytes = byte1))),
        )
        assertEquals(1, repo.entryWithFoods(id)!!.photos.size)
    }

    /**
     * Фото не может остаться без содержимого. Ровно этот случай словили на
     * устройстве: пикер отдал URI, байты не прочитались, кэш черновика был пуст —
     * и запись ушла в БД со строкой фото, которой нечем показать.
     */
    @Test
    fun `photo draft without readable bytes does not create a dangling row`() = runBlocking {
        val id = repo.saveEntry(
            baseEntry().copy(
                photos = listOf(
                    PhotoDraft(existingId = "нет-такого-файла"),
                    PhotoDraft(bytes = byte1),
                ),
            ),
        )

        val e = repo.entryWithFoods(id)!!
        assertEquals(1, e.photos.size)
        assertTrue(repo.photoFile(id, e.photos[0].fileName) != null)
    }

    /** Сколько снимков осталось у записи в хранилище. */
    private fun photoFilesOf(entryId: Long): Int = photos.countOf(entryId)
}
