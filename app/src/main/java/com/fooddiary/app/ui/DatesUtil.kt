package com.fooddiary.app.ui

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val RU = Locale.forLanguageTag("ru-RU")
private val DAY_FULL = DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", RU)
private val MONTH_YEAR = DateTimeFormatter.ofPattern("LLLL yyyy", RU)
private val SHORT_DATE = DateTimeFormatter.ofPattern("d MMM", RU)
private val DIGITS_DATE = DateTimeFormatter.ofPattern("d.M.yy", RU)
private val DAY_NO_YEAR = DateTimeFormatter.ofPattern("d MMMM", RU)
private val WEEKDAY = DateTimeFormatter.ofPattern("EEEE", RU)
private val YEAR = DateTimeFormatter.ofPattern("yyyy", RU)
private val MONTH_GENITIVE = DateTimeFormatter.ofPattern("MMMM", RU)
private val MONTH_NOMINATIVE = DateTimeFormatter.ofPattern("LLLL", RU)

val DEVICE_ZONE: ZoneId get() = ZoneId.systemDefault()

fun epochDayToLocalDate(epochDay: Int): LocalDate = LocalDate.ofEpochDay(epochDay.toLong())

fun todayEpochDay(): Int = LocalDate.now(DEVICE_ZONE).toEpochDay().toInt()

/** «Четверг, 11 ноября 2026» (первая буква заглавная). */
fun formatDayFull(epochDay: Int): String =
    capitalizeRu(epochDayToLocalDate(epochDay).let(DAY_FULL::format))

/** «12 ноября» (для рукописной даты на странице). */
fun formatDayNoYear(epochDay: Int): String = epochDayToLocalDate(epochDay).let(DAY_NO_YEAR::format)

/** «четверг» (строчная буква). */
fun weekdayLower(epochDay: Int): String = epochDayToLocalDate(epochDay).let(WEEKDAY::format)

/** «2026». */
fun yearOf(epochDay: Int): String = epochDayToLocalDate(epochDay).let(YEAR::format)

/** «ноябрь 2026». */
fun formatMonthYear(localDate: LocalDate): String = MONTH_YEAR.format(localDate)

/** «11 ноя» (для диаграмм/маркеров). */
fun formatDayShort(epochDay: Int): String = epochDayToLocalDate(epochDay).let(SHORT_DATE::format)

/** «11.11.2026». */
fun formatDateDigits(epochDay: Int): String = epochDayToLocalDate(epochDay).let(DIGITS_DATE::format)

fun timeSecondsToText(timeSeconds: Int): String {
    val h = timeSeconds / 3600
    val m = (timeSeconds % 3600) / 60
    return "%02d:%02d".format(h, m)
}

/** Локальное «сейчас» в секундах от полуночи. */
fun nowTimeSeconds(zone: ZoneId = DEVICE_ZONE): Int {
    val lt = LocalTime.now(zone)
    return lt.hour * 3600 + lt.minute * 60
}

fun timeAtMinutes(hour: Int, minute: Int): Int = hour * 3600 + minute * 60

fun capitalizeRu(s: String): String =
    if (s.isEmpty()) s else s.substring(0, 1).uppercase(RU) + s.substring(1)

/** «12» — число месяца. */
fun dayOfMonth(epochDay: Int): Int = epochDayToLocalDate(epochDay).dayOfMonth

/** «ноября» — месяц в родительном падеже. */
fun monthNameGenitive(epochDay: Int): String = epochDayToLocalDate(epochDay).let(MONTH_GENITIVE::format)

/** «ноябрь» — месяц в именительном падеже. */
fun monthNameNominative(epochDay: Int): String = epochDayToLocalDate(epochDay).let(MONTH_NOMINATIVE::format)

/** Первый день месяца для произвольной точки внутри него. */
fun monthStartEpochDay(anyDateEpochDay: Int): Int {
    val ld = epochDayToLocalDate(anyDateEpochDay)
    return ld.withDayOfMonth(1).toEpochDay().toInt()
}

/** Дней в месяце, содержащем дату. */
fun daysInMonth(anyDateEpochDay: Int): Int =
    epochDayToLocalDate(anyDateEpochDay).lengthOfMonth()

/** Индекс дня недели: Пн=0 … Вс=6. */
fun mondayBasedWeekdayIndex(epochDay: Int): Int {
    val dow = epochDayToLocalDate(epochDay).dayOfWeek.value // Пн=1 … Вс=7
    return dow - 1
}

/** ISO миллисекунды UTC середины дня для DatePicker'а (работаем в UTC, чтобы не слететь при переходе между часовыми поясами). */
fun millisUtcMidnight(epochDay: Int): Long =
    Instant.ofEpochSecond(epochDay.toLong() * 86_400L, 0).toEpochMilli()

fun epochDayOfUtcMidmillis(millis: Long): Int =
    ((millis / 1000L) / 86_400L).toInt()
