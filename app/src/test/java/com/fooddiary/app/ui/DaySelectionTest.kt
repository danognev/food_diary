package com.fooddiary.app.ui

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.fooddiary.app.data.AppDb
import com.fooddiary.app.data.InMemoryPhotoStore
import com.fooddiary.app.data.Repository
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/**
 * Выбор дня на главном экране. Regression на баг «при возврате день съехал
 * на вчерашний»: раньше дата запуска зашивалась в маршрут и LaunchedEffect
 * применял её при каждом входе обратно в композицию.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DaySelectionTest {

    private lateinit var db: AppDb
    private lateinit var repo: Repository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        db = Room.inMemoryDatabaseBuilder(context, AppDb::class.java)
            .allowMainThreadQueries()
            .build()
        repo = Repository(db, InMemoryPhotoStore())
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `route day applies once — return does not reset viewed day`() {
        val vm = DayViewModel(repo)
        val past = todayEpochDay() - 3

        vm.applyRouteDay(past) // заход с календаря
        assertEquals(past, vm.selectedDay.value)

        vm.selectDay(past + 1) // пользователь свайпнул
        vm.applyRouteDay(past) // возврат из редактора: эффект прогоняется заново

        assertEquals(past + 1, vm.selectedDay.value)
    }

    @Test
    fun `midnight while viewing today — return advances to new day`() {
        val vm = DayViewModel(repo)
        val today = todayEpochDay()
        assertEquals(today, vm.selectedDay.value)

        vm.refreshToday(today + 1) // вернулись из недавних после полуночи
        assertEquals(today + 1, vm.selectedDay.value)

        vm.refreshToday(today + 2) // и ещё одни сутки — догоняем снова
        assertEquals(today + 2, vm.selectedDay.value)
    }

    @Test
    fun `viewing a past day survives midnight`() {
        val vm = DayViewModel(repo)
        val past = todayEpochDay() - 3

        vm.selectDay(past)
        vm.refreshToday(todayEpochDay() + 1)

        assertEquals(past, vm.selectedDay.value)
    }

    @Test
    fun `calendar day equal to today still follows midnight`() {
        val vm = DayViewModel(repo)
        val today = todayEpochDay()

        vm.applyRouteDay(today) // тап по «сегодня» в календаре
        vm.refreshToday(today + 1)

        assertEquals(today + 1, vm.selectedDay.value)
    }
}
