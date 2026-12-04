package com.fooddiary.app.ui

import android.app.Application
import androidx.navigation.NavHostController
import androidx.navigation.compose.ComposeNavigator
import androidx.navigation.compose.composable
import androidx.navigation.createGraph
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.fooddiary.app.data.AppDb
import com.fooddiary.app.data.InMemoryPhotoStore
import com.fooddiary.app.data.PhotoCache
import com.fooddiary.app.data.Repository
import com.fooddiary.app.data.SavedEntry
import com.fooddiary.app.data.SettingsStore
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
 * Корзина в шапке редактора. Главное здесь — что удаление не оживает: автосохранение
 * обязано остановиться до того, как строка уйдёт из базы, иначе следующий сброс
 * черновика вернул бы запись.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@OptIn(ExperimentalCoroutinesApi::class)
class EditorDeleteTest {

    private lateinit var db: AppDb
    private lateinit var repo: Repository
    private lateinit var main: TestDispatcher
    private lateinit var nav: NavHostController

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
        // Редактор закрывается через popBackStack, поэтому под ним обязан лежать день:
        // по возврату на него и видно, что экран ушёл.
        nav = NavHostController(context).apply {
            // Нужен настоящий ComposeNavigator: тестовый провайдер не умеет composable-маршруты.
            navigatorProvider.addNavigator(ComposeNavigator())
            graph = createGraph(startDestination = ROUTE_DAY) {
                composable(ROUTE_DAY) {}
                composable(ROUTE_EDITOR) {}
            }
            navigate(ROUTE_EDITOR)
        }
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        db.close()
    }

    private fun editor(entryId: Long = 0L): EditorViewModel {
        val context = ApplicationProvider.getApplicationContext<Application>()
        return EditorViewModel(
            repo,
            PhotoCache(context),
            SettingsStore(context),
            nav,
            entryId = entryId,
            dayEpochDay = day,
        )
    }

    /** Заметки записей за день — по ним видно, что в базе осталось (или нет). */
    private fun notes(): List<String> = runBlocking { repo.entriesOn(day).first().map { it.entry.note } }

    /** Запись уходит не на этом потоке (транзакция Room), поэтому ждём, а не надеемся. */
    private fun awaitNotes(vararg expected: String) = runBlocking {
        repeat(40) {
            if (notes() == expected.toList()) return@runBlocking
            delay(25)
        }
    }

    /** Маршрут, на котором остался стек, после закрытия редактора. */
    private fun awaitDestination(route: String): String? {
        runBlocking {
            repeat(40) {
                if (nav.currentDestination?.route == route) return@runBlocking
                delay(25)
            }
        }
        return nav.currentDestination?.route
    }

    @Test
    fun `trash removes the entry autosave had already created`() {
        val vm = editor()
        vm.setNote("Каша")
        vm.flush()
        awaitNotes("Каша")

        vm.requestDelete()
        assertEquals(true, vm.pendingDelete.value)
        vm.confirmDelete()

        awaitNotes()
        assertEquals(emptyList<String>(), notes())
        assertEquals(ROUTE_DAY, awaitDestination(ROUTE_DAY))
    }

    @Test
    fun `confirm is asked before anything is deleted`() {
        val vm = editor()
        vm.setNote("Каша")
        vm.flush()
        awaitNotes("Каша")

        vm.requestDelete()
        vm.cancelDelete()
        runBlocking { delay(200) }

        assertEquals(listOf("Каша"), notes())
        assertEquals(ROUTE_EDITOR, nav.currentDestination?.route)
        assertEquals(false, vm.pendingDelete.value)
    }

    @Test
    fun `trash on an untouched draft leaves no row and closes the editor`() {
        editor().confirmDelete()

        runBlocking { delay(200) }
        assertEquals(emptyList<String>(), notes())
        assertEquals(ROUTE_DAY, awaitDestination(ROUTE_DAY))
    }

    @Test
    fun `nothing saves the entry back after it was deleted`() {
        val vm = editor()
        vm.setNote("Каша")
        vm.flush()
        awaitNotes("Каша")

        vm.confirmDelete()
        awaitNotes()

        // Правка «после» удаления: ни сброс при уходе в фон, ни пауза автосохранения.
        vm.setNote("Каша и компот")
        vm.flush()
        main.scheduler.advanceTimeBy(AUTO_SAVE_PAUSE_MS)
        main.scheduler.runCurrent()
        runBlocking { delay(200) }

        assertEquals(emptyList<String>(), notes())
    }

    @Test
    fun `entry opened for editing is deleted by its own id`() {
        val id = runBlocking {
            repo.saveEntry(
                SavedEntry(
                    dateEpochDay = day,
                    timeSeconds = 8 * 3600,
                    hungerBefore = 5,
                    satietyAfter = 5,
                    emotions = emptyList(),
                    note = "Ужин у друзей",
                    foods = emptyList(),
                ),
            )
        }

        editor(entryId = id).confirmDelete()

        awaitNotes()
        assertEquals(emptyList<String>(), notes())
        assertEquals(ROUTE_DAY, awaitDestination(ROUTE_DAY))
    }

    private companion object {
        const val ROUTE_DAY = "day"
        const val ROUTE_EDITOR = "editor"

        // Заметно больше паузы из EditorViewModel: тест обязан пережить и её рост.
        const val AUTO_SAVE_PAUSE_MS = 2_000L
    }
}
