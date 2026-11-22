package com.fooddiary.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fooddiary.app.ui.capitalizeRu
import com.fooddiary.app.ui.dayOfMonth
import com.fooddiary.app.ui.monthNameGenitive
import com.fooddiary.app.ui.monthNameNominative
import com.fooddiary.app.ui.todayEpochDay
import com.fooddiary.app.ui.weekdayLower
import com.fooddiary.app.ui.yearOf
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.abs

/**
 * Смоук-тесты главного экрана: старт приложения без крашей, отображение ключевых
 * элементов и базовая навигация (стрелки дней, переход в календарь и обратно).
 *
 * Тесты только читают состояние (без записи в БД), поэтому не зависят от данных.
 * Даты берутся из «сегодня»: зафиксированный день умирал в полночь.
 */
@RunWith(AndroidJUnit4::class)
class AppSmokeTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    private val today = todayEpochDay()

    @Test
    fun dayScreenShowsTodaysTitleAndToolbarActions() {
        // Masthead рендерит число крупным шрифтом, а подпись «ноября · Суббота ·
        // 2026» — отдельным Text: полная строка заголовка в дереве недоступна,
        // проверяем части.
        composeRule.onNode(hasText(dayOfMonth(today).toString())).assertIsDisplayed()
        composeRule
            .onNode(
                hasText("${monthNameGenitive(today)} · ${capitalizeRu(weekdayLower(today))} · ${yearOf(today)}"),
            )
            .assertIsDisplayed()
        composeRule.onNode(hasContentDescription("Добавить запись")).assertIsDisplayed()
        composeRule.onNode(hasContentDescription("Предыдущий день")).assertIsDisplayed()
        composeRule.onNode(hasContentDescription("Следующий день")).assertIsDisplayed()
        composeRule.onNode(hasContentDescription("Ещё")).assertIsDisplayed()
    }

    @Test
    fun dayArrowsShiftTheShownDay() {
        composeRule.onNode(hasContentDescription("Следующий день")).performClick()
        composeRule.waitForIdle()
        composeRule.onNode(hasText(dayOfMonth(today + 1).toString())).assertIsDisplayed()

        composeRule.onNode(hasContentDescription("Предыдущий день")).performClick()
        composeRule.waitForIdle()
        composeRule.onNode(hasText(dayOfMonth(today).toString())).assertIsDisplayed()
    }

    @Test
    fun calendarOpensAndCanBeClosedBackToDayScreen() {
        composeRule.onNode(hasContentDescription("Ещё")).performClick()
        composeRule.waitForIdle()
        composeRule.onNode(hasText("Календарь")).performClick()
        composeRule.waitForIdle()

        // Шапка — ОДИН Text «месяц + пробел + год» (см. MonthHeader), поэтому
        // месяц отдельно не ищется.
        composeRule
            .onNode(hasText("${monthNameNominative(today)} ${yearOf(today)}"))
            .assertIsDisplayed()
        // В компактном режиме узких экранов подпись «Сегодня» — иконка, на
        // широком — текст; проверяем и то, и другое.
        composeRule
            .onNode(hasText("Сегодня") or hasContentDescription("Сегодня"))
            .assertExists()

        composeRule.onNode(hasContentDescription("Назад")).performClick()
        composeRule.waitForIdle()
        composeRule.onNode(hasContentDescription("Добавить запись")).assertIsDisplayed()
    }

    /**
     * Инвариант шапки календаря (см. MonthHeader): «месяц год» — ОДИН Text в
     * ОДНОЙ строке с кнопками, а не два текста и не перенос. Исторически
     * шапка то разъезжалась в две строки, то сдвигала стрелки. Проверяем:
     * 1) месяц и год живут в одном узле (одна базовая линия), 2) строка
     * заголовка отцентрована по кнопкам смены месяца.
     */
    @Test
    fun calendarHeaderKeepsMonthAndYearOnSameRow() {
        composeRule.onNode(hasContentDescription("Ещё")).performClick()
        composeRule.waitForIdle()
        composeRule.onNode(hasText("Календарь")).performClick()
        composeRule.waitForIdle()

        val header = composeRule
            .onNode(hasText("${monthNameNominative(today)} ${yearOf(today)}"), useUnmergedTree = true)
            .apply { assertIsDisplayed() }
        val prevMonth = composeRule.onNode(hasContentDescription("Предыдущий месяц"))
        val nextMonth = composeRule.onNode(hasContentDescription("Следующий месяц"))

        val hBox = header.fetchSemanticsNode().boundsInRoot
        val prevBox = prevMonth.fetchSemanticsNode().boundsInRoot
        val nextBox = nextMonth.fetchSemanticsNode().boundsInRoot

        // Заголовок — между стрелками, то есть не выехал из строки.
        assertTrue(
            "заголовок выехал за стрелки: header=$hBox prev=$prevBox next=$nextBox",
            hBox.center.x > prevBox.center.x && hBox.center.x < nextBox.center.x,
        )
        // Одна горизонтальная строка: центры заголовка и кнопок совпадают
        // (с Bottom-выравниванием заголовок сидел ниже центра кнопок).
        assertTrue(
            "заголовок не по центру кнопок: header=${hBox.center.y} prev=${prevBox.center.y}",
            abs(hBox.center.y - prevBox.center.y) < 16f,
        )
        assertTrue(
            "заголовок не по центру кнопок: header=${hBox.center.y} next=${nextBox.center.y}",
            abs(hBox.center.y - nextBox.center.y) < 16f,
        )
    }
}
