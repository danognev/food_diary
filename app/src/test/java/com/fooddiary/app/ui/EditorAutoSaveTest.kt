package com.fooddiary.app.ui

import android.app.Application
import androidx.navigation.NavHostController
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.fooddiary.app.data.AppDb
import com.fooddiary.app.data.InMemoryPhotoStore
import com.fooddiary.app.data.PhotoCache
import com.fooddiary.app.data.Repository
import com.fooddiary.app.data.SettingsStore
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/**
 * Автосохранение редактора. Regression на баг «карточка создавалась только после
 * выхода»: процесс, выгруженный из фона прямо в редакторе, уносил введённое с собой.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EditorAutoSaveTest {

    private lateinit var db: AppDb
    private lateinit var repo: Repository
    private lateinit var main: TestDispatcher

    private val day = LocalDate.of(2026, 11, 11).toEpochDay().toInt()

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        db = Room.inMemoryDatabaseBuilder(context, AppDb::class.java)
            .allowMainThreadQueries()
            .build()
        // Снимки — память: проверка диска вышла бы проверкой Robolectric (см. InMemoryPhotoStore).
        repo = Repository(db, InMemoryPhotoStore())
        // viewModelScope живёт на Main; Unconfined прогоняет запуск без прокрутки лоопера.
        main = UnconfinedTestDispatcher()
        Dispatchers.setMain(main)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        db.close()
    }

    private fun editor(): EditorViewModel {
        val context = ApplicationProvider.getApplicationContext<Application>()
        return EditorViewModel(
            repo,
            PhotoCache(context),
            SettingsStore(context),
            NavHostController(context),
            entryId = 0L,
            dayEpochDay = day,
        )
    }

    /** Заметки записей за день — по ним видно, сколько записей живёт в базе. */
    private fun notes(): List<String> = runBlocking { repo.entriesOn(day).first().map { it.entry.note } }

    /** Автосохранение запускается асинхронно: ждём, пока день примет нужный вид. */
    private fun awaitNotes(vararg expected: String) = runBlocking {
        repeat(40) {
            if (notes() == expected.toList()) return@runBlocking
            delay(25)
        }
    }

    @Test
    fun `note reaches the database while the editor is still open`() {
        val vm = editor()
        vm.setNote("Суп и компот")
        // Как уход в фон: ни «назад», ни выхода из редактора.
        vm.flush()

        awaitNotes("Суп и компот")
        assertEquals(listOf("Суп и компот"), notes())
    }

    @Test
    fun `draft nobody filled in leaves no row`() {
        editor().flush()

        runBlocking { delay(200) }
        assertEquals(emptyList<String>(), notes())
    }

    @Test
    fun `later autosaves rewrite the same row instead of adding one`() {
        val vm = editor()
        vm.setNote("Суп")
        vm.flush()
        awaitNotes("Суп")

        vm.setNote("Суп и компот")
        vm.flush()
        awaitNotes("Суп и компот")

        assertEquals(listOf("Суп и компот"), notes())
    }

    @Test
    fun `typing alone saves after the pause — no exit needed`() {
        val vm = editor()
        vm.setNote("Каша")
        // Пауза автосохранения живёт на тестовом Main: прокручиваем её виртуальным
        // временем вместо реальных полусекунды.
        main.scheduler.advanceTimeBy(AUTO_SAVE_PAUSE_MS)
        main.scheduler.runCurrent()

        awaitNotes("Каша")
        assertEquals(listOf("Каша"), notes())
    }

    private companion object {
        // Заметно больше паузы из EditorViewModel: тест обязан пережить и её рост.
        const val AUTO_SAVE_PAUSE_MS = 2_000L
    }
}
