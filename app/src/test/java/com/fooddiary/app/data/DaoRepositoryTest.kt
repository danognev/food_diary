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

    private val sampleDay = LocalDate.of(2026, 11, 11).toEpochDay().toInt()
    private val otherDay = LocalDate.of(2026, 11, 12).toEpochDay().toInt()

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        db = Room.inMemoryDatabaseBuilder(context, AppDb::class.java)
            .allowMainThreadQueries()
            .build()
        repo = Repository(db)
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
        emotions = listOf("Стресс", "Радость"),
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
        assertEquals("Стресс, Радость", e.entry.emotions)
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
    fun `scale values are coerced into 1-9 on save`() = runBlocking {
        repo.saveEntry(baseEntry().copy(hungerBefore = 0, satietyAfter = 10))
        val e = repo.entriesOn(sampleDay).first().first()
        assertEquals(1, e.entry.hungerBefore)
        assertEquals(9, e.entry.satietyAfter)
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
    fun `custom emotions — case-insensitive duplicate ignored, order preserved`() = runBlocking {
        val r1 = repo.addCustomEmotion("Обида")
        assertTrue(r1 is AddCustomEmotionResult.Added)

        val r2 = repo.addCustomEmotion("  обида ")
        assertTrue(r2 is AddCustomEmotionResult.Duplicate)

        val r3 = repo.addCustomEmotion("")
        assertTrue(r3 is AddCustomEmotionResult.Blank)

        repo.addCustomEmotion("Восхищение")
        val labels = repo.customEmotionLabels().first()
        assertEquals(listOf("Обида", "Восхищение"), labels)
    }
}
