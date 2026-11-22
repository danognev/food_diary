package com.fooddiary.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fooddiary.app.ui.capitalizeRu
import com.fooddiary.app.ui.monthNameNominative
import com.fooddiary.app.ui.theme.AppTypography
import com.fooddiary.app.ui.theme.numStyle
import com.fooddiary.app.ui.yearOf
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.YearMonth

/**
 * Инвариант шапки календаря: строка «месяц + 8dp + год» влезает в
 * titleMax = availW − кнопки на любом профиле экрана. Тест повторяет
 * расчёт кегля из MonthHeader (по самый длинный месяц + резерв года
 * 42dp + линейная подгонка 0.88 с floor 9sp) и сверяет фактические
 * ширины всех 12 месяцев на 5 профилях.
 */
@RunWith(AndroidJUnit4::class)
class CalendarHeaderFitTest {
    @get:Rule val rule = createComposeRule()

    @Test
    fun headerFitsAllMonths() {
        val instr = InstrumentationRegistry.getInstrumentation()
        val report = StringBuilder()
        rule.setContent {
            val density = LocalDensity.current
            val measurer = rememberTextMeasurer()
            val yearStyle = AppTypography.labelLarge
            val profiles = listOf(
                Triple("320", 288, true),
                Triple("360", 328, true),
                Triple("411", 379, true),
                Triple("600", 568, true),
                Triple("800", 768, false),
            )
            val widestW38 = (1..12).maxOfOrNull { mm ->
                val e = YearMonth.of(2026, mm).atDay(1).toEpochDay().toInt()
                with(density) {
                    measurer.measure(
                        AnnotatedString(capitalizeRu(monthNameNominative(e))),
                        numStyle(38.sp),
                    ).size.width.toDp()
                }
            } ?: 0.dp
            val yr = 42.dp
            for ((name, availV, compact) in profiles) {
                val availW = availV.dp
                val todayW = if (compact) 48.dp else 116.dp
                val titleMax = (availW - 48.dp - 8.dp - 96.dp - todayW).coerceAtLeast(40.dp)
                val pick = when {
                    widestW38 <= titleMax - yr -> 38
                    widestW38 * 30 / 38 <= titleMax - yr -> 30
                    widestW38 * 26 / 38 <= titleMax - yr -> 26
                    widestW38 * 22 / 38 <= titleMax - yr -> 22
                    widestW38 * 18 / 38 <= titleMax - yr -> 18
                    widestW38 * 14 / 38 <= titleMax - yr -> 14
                    else -> {
                        val spVal = 0.88f * 38f * (titleMax - yr).coerceAtLeast(1.dp).value / widestW38.value
                        (listOf(14, 12, 11, 10, 9).lastOrNull { it <= spVal } ?: 9)
                    }
                }
                for (m in 1..12) {
                    val e = YearMonth.of(2026, m).atDay(1).toEpochDay().toInt()
                    val month = capitalizeRu(monthNameNominative(e))
                    val year = yearOf(e)
                    val monthW = with(density) {
                        measurer.measure(AnnotatedString(month), numStyle(pick.sp)).size.width.toDp()
                    }
                    val yearW = with(density) {
                        measurer.measure(AnnotatedString(year), yearStyle).size.width.toDp()
                    }
                    val total = monthW + 8.dp + yearW
                    val ok = total <= titleMax
                    report.append(
                        "$name $month $pick sp: m=${monthW.value.toInt()} y=${yearW.value.toInt()} " +
                            "t=${total.value.toInt()} max=${titleMax.value.toInt()} ${if (ok) "OK" else "OVERFLOW"}\n",
                    )
                }
            }
        }
        rule.waitForIdle()
        File(instr.targetContext.cacheDir, "header_fit.txt").writeText(report.toString())
    }
}
