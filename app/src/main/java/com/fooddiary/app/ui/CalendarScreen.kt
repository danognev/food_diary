package com.fooddiary.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavHostController
import com.fooddiary.app.data.Repository
import com.fooddiary.app.di.Graph
import com.fooddiary.app.di.localViewModel
import com.fooddiary.app.ui.theme.numStyle
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * Календарь месяца — разворот «Погодного альманаха»: крупное название месяца,
 * «сегодня» — янтарный кружок, дни с записями — янтарная точка под числом.
 */
class CalendarViewModel(private val repository: Repository) : ViewModel() {

    private val _anchor = MutableStateFlow(monthStartEpochDay(todayEpochDay()))
    val anchor: StateFlow<Int> = _anchor.asStateFlow()

    /** Дни месяца (эпохи-дни), где есть хотя бы одна запись. */
    val markedDays: StateFlow<Set<Int>> = _anchor
        .flatMapLatest { start ->
            val days = (0 until daysInMonth(start)).map { start + it }
            repository.daysWithEntries(days)
        }
        .map { list -> list.toSet() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptySet())

    fun onAnchorSet(epochDay: Int) {
        val start = monthStartEpochDay(epochDay)
        if (_anchor.value != start) _anchor.value = start
    }

    fun shiftMonth(deltaMonths: Long) {
        _anchor.value = epochDayToLocalDate(_anchor.value)
            .plusMonths(deltaMonths)
            .withDayOfMonth(1)
            .toEpochDay()
            .toInt()
    }

    fun jumpToToday() {
        onAnchorSet(todayEpochDay())
    }
}

@Composable
fun CalendarScreen(anchorArg: Int, nav: NavHostController) {
    val viewModel: CalendarViewModel = localViewModel { app ->
        CalendarViewModel(Graph.repository(app))
    }
    val anchor by viewModel.anchor.collectAsState()
    val markedDays by viewModel.markedDays.collectAsState()

    // При заходе из главного экрана показываем нужный месяц.
    LaunchedEffect(anchorArg) { viewModel.onAnchorSet(anchorArg) }

    val todayEpoch = remember { LocalDate.now(DEVICE_ZONE).toEpochDay().toInt() }

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(
            Modifier
                .fillMaxWidth()
                .padding(padding)
                .padding(horizontal = 16.dp)
                // Шапка и сетка прижаты к верху: на высокой странице сетка
                // не «растягивается» по центру пустоты.
                .verticalScroll(rememberScrollState()),
        ) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val screenW = maxWidth
                MonthHeader(
                    anchor = anchor,
                    onBack = { nav.popBackStack() },
                    onPrev = { viewModel.shiftMonth(-1) },
                    onNext = { viewModel.shiftMonth(1) },
                    onToday = { viewModel.jumpToToday() },
                    maxW = screenW,
                )
            }
            Spacer(Modifier.height(8.dp))
            // Ширина для расчёта высоты сетки: считаем по фактической ширине
            // карточки (BoxWithConstraints внутри самой карточки) — так ячейки
            // остаются квадратными и на узком телефоне, и на широком планшете.
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                // Внутренняя область карточки = вся её ширина минус горизонтальный
                // padding карточки (16.dp) и contentPadding сетки (16.dp).
                val contentWidth = maxWidth - 32.dp
                val cellSize = (contentWidth - 6.dp * 6) / 7f   // 7 ячеек, 6 промежутков
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(horizontal = 8.dp, vertical = 12.dp)) {
                        val cellSpacing = 6.dp
                        val rows = 6
                        val gridHeight: Dp = cellSize * 7f + cellSpacing * (rows - 1) + 4.dp
                        WeekdayHeader()
                        AnimatedContent(
                            targetState = anchor,
                            transitionSpec = {
                                val forward = targetState > initialState
                                val shift = if (forward) 1 else -1
                                (slideInHorizontally(tween(300)) { w -> shift * w / 5 } + fadeIn(tween(240)))
                                    .togetherWith(slideOutHorizontally(tween(300)) { w -> -shift * w / 5 } + fadeOut(tween(160)))
                            },
                            // Переход между месяцами двигает и сетку, и строку
                            // «месяц + год»: в это время на экране живут два
                            // заголовка (уходящий и входящий), и uiautomator
                            // показывает только один из них. Замер и расчёт
                            // потолка от этого не меняются — оба мёрятся в
                            // покое.
                            label = "month-grid",
                        ) { monthStart ->
                            val firstOfMonth = remember(monthStart) { epochDayToLocalDate(monthStart) }
                            val dayCount = remember(monthStart) { daysInMonth(monthStart) }
                            val monthDays = remember(monthStart) { (0 until dayCount).toList() }
                            val leadingBlanks = remember(monthStart) {
                                firstOfMonth.dayOfWeek.value - 1 // Пн=0 … Вс=6
                            }
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(7),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                verticalArrangement = Arrangement.spacedBy(cellSpacing),
                                userScrollEnabled = false,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(gridHeight),
                            ) {
                                items(leadingBlanks, key = { "blank$it" }) { _ ->
                                    Box(
                                        Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(1f)
                                            .padding(2.dp),
                                    )
                                }
                                itemsIndexed(monthDays, key = { _, day -> "day$day" }) { _, dayIndex ->
                                    val epochDay = monthStart + dayIndex
                                    DayCell(
                                        dayOfMonth = dayIndex + 1,
                                        hasMark = epochDay in markedDays,
                                        isToday = epochDay == todayEpoch,
                                        isWeekend = epochDayToLocalDate(epochDay).dayOfWeek.value >= 6,
                                        onClick = { nav.navigate(Routes.day(epochDay)) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Шапка месяца. Кегль заголовка считается по ширине слова, а не по угаданным
 * порогами экрана: «Ноябрь» остаётся крупным даже на узком телефоне, а
 * «Сентябрь»/«Декабрь» сами просят поменьше там, где не влезают.
 */
@Composable
private fun MonthHeader(
    anchor: Int,
    onBack: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onToday: () -> Unit,
    maxW: Dp,
) {
    val ink = MaterialTheme.colorScheme.onSurface
    // Ширина строки = фактическая ширина контейнера (maxWidth из
    // BoxWithConstraints), а не LocalConfiguration.screenWidthDp.
    val availW = maxW - 32.dp
    val btnW = 48.dp
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    val yearStyle = MaterialTheme.typography.labelLarge
    // КЕГЛЬ ПОД ПОТОЛОК — ВЕЩИЧНОЕ число: строка «МММММ
    // 2026» в 38.sp занимает `textW38Px`, значит в `avail`
    // влезает `38 * avail / textW38`. Считается ДЛЯ
    // КАЖДОГО МЕСЯЦА: «Май» и «Июнь» короче «Сентября»,
    // и кегль обязан подстраиваться под факт. Строку
    // набирает ОДИН `Text`, поэтому и год входит в
    // замер в стиле месяца (год отличается только
    // цветом).
    fun fitSp(text: String, availPx: Float): Float {
        val w38 = textMeasurer.measure(AnnotatedString(text), numStyle(38.sp)).size.width.toFloat()
        return 38f * 0.97f * availPx / w38
    }
    // Инвариант макета — ОДНА строка «Ноябрь 2026» (год
    // СПРАВА ОТ МЕСЯЦА). Разъезд `labelLarge` (год) и
    // `numStyle` (месяц) по базовым линиям разворачивал
    // Row в ДВЕ строки — «месяц ниже года» (uiautomator
    // видел «2026» y=156..200, «Ноябрь» y=224..283).
    // Лечится ровно двумя вещами:
    //  1) ОДИН `Text` на месяц+год (`buildAnnotatedString`)
    //     + явный `lineHeight` — базовая линия одна,
    //     строка физически одна.
    //  2) КЕГЛЬ подгоняется ПО ВЕСЬ ТЕКСТ «МММММ 2026».
    //     Старый расчёт (месяц отдельно + год в
    //     `labelLarge`) завышал кегль, Compose обрезал
    //     строку до «Нояб…».
    // ПОТОЛОК СТРОКИ = остаток после кнопок: назад
    // (48+8), две стрелки (48*2), «Сегодня» и зазоры
    // 8+8. «Сегодня» — ТЕКСТ (116dp) там, где «месяц +
    // год» влезает в остаток читаемым кеглём (1080dp,
    // 840dp); при 320dp — она становится иконкой (48dp)
    // и забирает на 68dp меньше. Порог dp
    // (`availW < 608.dp`) резал строку на 400dp.
    val gapPx = with(density) { 8.dp.toPx() }
    fun availPx(todayW: Dp) = kotlin.math.floor(
        with(density) {
            (availW - btnW - 8.dp - btnW * 2 - todayW - 8.dp).coerceAtLeast(40.dp).toPx()
        } - gapPx,
    )
    val widePx = availPx(116.dp)
    val narrowPx = availPx(btnW)
    // Полноценный заголовок — не ниже 14.sp (keгль
    // masthead, ниже которого «Ноябрь» перестаёт читаться
    // как заголовок). Ниже — режем кнопку. Выбор кнопки
    // считаем по САМОМУ ДЛИННОМУ месяцу года: кнопка не
    // должна прыгать при пролистывании, а длинный месяц
    // не должен обрезаться.
    val MIN_SP = 14f
    val yearText = yearOf(anchor)
    // Ширина САМОГО ДЛИННОГО месяца (в метрике 38.sp,
    // которой мы мёрим все месяцы) — не 0.
    val widestText = (0..11).maxOf { mm ->
        val label = capitalizeRu(
            monthNameNominative(LocalDate.of(2026, mm + 1, 1).toEpochDay().toInt()),
        )
        textMeasurer.measure(AnnotatedString("$label 2026"), numStyle(38.sp)).size.width.toFloat()
    }.coerceAtLeast(1f)
    val widestFitsWide = 38f * 0.97f * widePx / widestText >= MIN_SP
    val compactToday = !widestFitsWide
    val monthAvailPx = if (compactToday) narrowPx else widePx
    // КЕГЛЬ — одна величина на ВСЮ строку кнопок, она не
    // меняется от месяца к месяцу (иначе заголовок
    // «прыгает» при пролистывании и на переходе живёт не
    // на строке кнопок). Мёрим по САМОМУ ДЛИННОМУ месяцу
    // года: в него обязан влезать и «Сентябрь», и
    // «Май».
    // Ступеней нет: они всегда дают кегль КРУПНЕЕ
    // точного, и строка вылезала за остаток (Compose
    // обрезал её до «Нояб…»). Floor в 9.sp — мельче
    // masthead не читается.
    val monthSpFloat = kotlin.math.floor(38f * 0.97f * monthAvailPx / widestText).coerceIn(9f, 38f)
    val monthSpPick: TextUnit = monthSpFloat.sp
    val lineHeightSp: TextUnit = (monthSpFloat * 1.25f).sp
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        // `CenterVertically`, а НЕ `Bottom`: у стрелок
        // высота 48dp, у заголовка — `lineHeight` месяца
        // (12..48dp). С `Bottom` совпадали нижние края,
        // и при мелком кегле строка сидела ВНИЗУ слота,
        // т.е. НИЖЕ центра кнопок — «месяц и год ниже
        // стрелок».
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack, modifier = Modifier.size(btnW)) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад", tint = ink)
        }
        Spacer(Modifier.width(8.dp))
        // ЗАГОЛОВОК — ОБЫЧНЫЙ `Text` в этом же `Row`, без
        // `AnimatedContent`. Обёртка удваивала слот на
        // exit-слайде и сдвигала стрелки, т.е. на
        // переходе месяц и год уезжали со строки кнопок.
        // `weight(1f)` (fill = true) — заголовок ЖЁСТКО
        // занимает весь остаток до кнопок: с `fill =
        // false` остаток доставался пустому spacer'у, и
        // «Ноябрь 2026» резалось до «Ноябрь …» даже на
        // 411dp.
        val monthText = capitalizeRu(monthNameNominative(anchor))
        Text(
            // ОДИН `Text`: месяц + пробел + год — базовая
            // линия одна, строка физически одна.
            text = buildAnnotatedString {
                withStyle(numStyle(monthSpPick, FontWeight.Normal).toSpanStyle()) {
                    append(monthText)
                }
                append(" ")
                withStyle(yearStyle.toSpanStyle()) {
                    append(yearText)
                }
            },
            maxLines = 1,
            softWrap = false,
            lineHeight = lineHeightSp,
            color = MaterialTheme.colorScheme.onSurface,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .semantics { contentDescription = "$monthText $yearText" },
        )
        IconButton(onClick = onPrev, modifier = Modifier.size(btnW)) {
            Icon(Icons.Filled.KeyboardArrowLeft, contentDescription = "Предыдущий месяц", tint = ink)
        }
        IconButton(onClick = onNext, modifier = Modifier.size(btnW)) {
            Icon(Icons.Filled.KeyboardArrowRight, contentDescription = "Следующий месяц", tint = ink)
        }
        if (compactToday) {
            // `contentDescription` обязана остаться
            // «Сегодня» — по ней сверяются смоук-тесты.
            IconButton(
                onClick = onToday,
                modifier = Modifier.size(btnW),
            ) {
                Icon(
                    Icons.Filled.CalendarMonth,
                    contentDescription = "Сегодня",
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        } else {
            TextButton(
                onClick = onToday,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Text("Сегодня", style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false)
            }
        }
    }
}

private val RU_LOCALE = java.util.Locale.forLanguageTag("ru-RU")

@Composable
private fun WeekdayHeader() {
    val labels = listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс")
    // Отступ заголовков совмещён с contentPadding сетки (8.dp) и padding
    // ячейки (2.dp): иначе подписи столбцов уедут от чисел.
    Row(Modifier.padding(horizontal = 10.dp, vertical = 4.dp)) {
        labels.forEachIndexed { index, w ->
            // Выходные — кобальтом (рабочая сетка недели нейтральна).
            Text(
                w,
                style = MaterialTheme.typography.labelMedium,
                color = if (index >= 5) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun DayCell(
    dayOfMonth: Int,
    hasMark: Boolean,
    isToday: Boolean,
    isWeekend: Boolean,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val cellBg = if (isToday) scheme.secondary else Color.Transparent
    val textColor = when {
        isToday -> scheme.onSecondary
        isWeekend -> scheme.primary
        hasMark -> scheme.onSurface
        else -> scheme.onSurface.copy(alpha = 0.65f)
    }
    // Сегодня «входит» мягким ростом.
    val todayGrow by animateFloatAsState(
        targetValue = if (isToday) 1f else 0f,
        animationSpec = tween(320),
        label = "today-cell",
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .padding(2.dp)
            .clip(CircleShape)
            .background(cellBg)
            .border(
                width = if (isToday) 0.dp else 1.dp,
                color = if (hasMark && !isToday) scheme.outlineVariant.copy(alpha = 0.5f) else Color.Transparent,
                shape = CircleShape,
            )
            .clickable { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                dayOfMonth.toString(),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (hasMark || isToday) FontWeight.SemiBold else FontWeight.Normal,
                color = textColor,
                modifier = Modifier.scale(todayGrow.coerceIn(0.999f, 1f)),
            )
            Spacer(Modifier.height(2.dp))
            // Янтарная точка — день с записями.
            Box(
                Modifier
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            hasMark && isToday -> scheme.onSecondary
                            hasMark -> scheme.secondary
                            else -> Color.Transparent
                        },
                    ),
            )
        }
    }
}
