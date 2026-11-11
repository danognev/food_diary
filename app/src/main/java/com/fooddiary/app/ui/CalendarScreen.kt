package com.fooddiary.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavHostController
import com.fooddiary.app.data.Repository
import com.fooddiary.app.di.Graph
import com.fooddiary.app.di.localViewModel
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * Календарь месяца. Invariant: [anchor] — всегда 1-е число текущего месяца.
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarScreen(anchorArg: Int, nav: NavHostController) {
    val viewModel: CalendarViewModel = localViewModel { app ->
        CalendarViewModel(Graph.repository(app))
    }
    val anchor by viewModel.anchor.collectAsState()
    val markedDays by viewModel.markedDays.collectAsState()

    // При заходе из главного экрана показываем нужный месяц.
    androidx.compose.runtime.LaunchedEffect(anchorArg) { viewModel.onAnchorSet(anchorArg) }

    val monthStart = remember(anchor) { anchor } // инвариант: всегда 1-е число
    val firstOfMonth = remember(anchor) { epochDayToLocalDate(monthStart) }
    val dayCount = remember(anchor) { daysInMonth(anchor) }
    val monthDays = remember(anchor) { (0 until dayCount).toList() }
    val leadingBlanks = remember(anchor) {
        firstOfMonth.dayOfWeek.value - 1 // Пн=0 … Вс=6
    }
    val todayEpochDay = remember { LocalDate.now(DEVICE_ZONE).toEpochDay().toInt() }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        formatMonthYear(firstOfMonth),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                },
                actions = {
                    IconButton(onClick = { viewModel.jumpToToday() }) {
                        Text("Сегодня")
                    }
                    IconButton(onClick = { viewModel.shiftMonth(-1) }) {
                        Icon(Icons.Filled.KeyboardArrowLeft, contentDescription = "Предыдущий месяц")
                    }
                    IconButton(onClick = { viewModel.shiftMonth(1) }) {
                        Icon(Icons.Filled.KeyboardArrowRight, contentDescription = "Следующий месяц")
                    }
                    IconButton(onClick = { nav.popBackStack() }) {
                        Icon(Icons.Filled.Close, contentDescription = "Закрыть календарь")
                    }
                },
            )
        },
    ) { padding ->
        WeekdayHeader()
        LazyVerticalGrid(
            columns = GridCells.Fixed(7),
            contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(padding),
        ) {
            items(leadingBlanks, key = { "blank$it" }) { _ ->
                Box(
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .padding(2.dp),
                )
            }
            itemsIndexed(
                monthDays,
                key = { _, day -> "day$day" },
            ) { _, dayIndex ->
                val epochDay = monthStart + dayIndex
                DayCell(
                    dayOfMonth = dayIndex + 1,
                    hasMark = epochDay in markedDays,
                    isToday = epochDay == todayEpochDay,
                    onClick = { nav.navigate(Routes.day(epochDay)) },
                )
            }
        }
    }
}

@Composable
private fun WeekdayHeader() {
    val labels = listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс")
    Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
        labels.forEach { w ->
            Text(
                w,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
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
    onClick: () -> Unit,
) {
    val shape = CircleShape
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .padding(2.dp)
            .then(
                if (isToday) {
                    Modifier.border(BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary), shape)
                } else {
                    Modifier
                }
            )
            .clip(shape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                dayOfMonth.toString(),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (hasMark || isToday) FontWeight.SemiBold else FontWeight.Normal,
                color = if (hasMark) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(2.dp))
            Box(
                Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(if (hasMark) MaterialTheme.colorScheme.primary else Color.Transparent),
            )
        }
    }
}
