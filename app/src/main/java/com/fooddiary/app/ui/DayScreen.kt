package com.fooddiary.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.ui.window.Dialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fooddiary.app.data.EntryWithFoods
import com.fooddiary.app.data.Repository
import com.fooddiary.app.di.Graph
import com.fooddiary.app.di.localViewModel
import com.fooddiary.app.export.PdfExporter
import com.fooddiary.app.ui.components.HungerScale
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Маршруты навигации приложения. */
object Routes {
    const val DAY = "day?day={day}"
    const val EDITOR = "editor?entryId={entryId}&day={day}"
    const val CALENDAR = "calendar?anchor={anchor}"

    fun day(day: Int) = "day?day=$day"
    fun editor(entryId: Long, day: Int) = "editor?entryId=$entryId&day=$day"
    fun calendar(anchor: Int) = "calendar?anchor=$anchor"
}

/** ViewModel главного экрана. */
class DayViewModel(private val repository: Repository) : ViewModel() {

    private val _selectedDay = MutableStateFlow(todayEpochDay())
    val selectedDay: StateFlow<Int> = _selectedDay.asStateFlow()

    val entries: StateFlow<List<EntryWithFoods>> = _selectedDay
        .flatMapLatest { repository.entriesOn(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    private val _pendingDelete = MutableStateFlow<Long?>(null)
    val pendingDelete: StateFlow<Long?> = _pendingDelete.asStateFlow()

    fun selectDay(epochDay: Int) {
        if (_selectedDay.value != epochDay) _selectedDay.value = epochDay
    }

    fun requestDelete(entryId: Long) {
        _pendingDelete.value = entryId
    }

    fun cancelDelete() {
        _pendingDelete.value = null
    }

    fun confirmDelete() {
        val id = _pendingDelete.value ?: return
        _pendingDelete.value = null
        viewModelScope.launch { repository.deleteEntry(id) }
    }
}

/** Главный экран: таймлайн выбранного дня, стрелки «‹ ›», вход в календарь и экспорт. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DayScreen(dayArg: Int, nav: androidx.navigation.NavHostController) {
    val viewModel: DayViewModel = localViewModel { app -> DayViewModel(Graph.repository(app)) }
    val selectedDay by viewModel.selectedDay.collectAsState()
    val entries by viewModel.entries.collectAsState()
    val pendingDelete by viewModel.pendingDelete.collectAsState()

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var exportVisible by remember { mutableStateOf(false) }
    var exportFile by remember { mutableStateOf<File?>(null) }

    // Доставка: сохранение в файл через SAF (пользователь сам выбирает место).
    val saveLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf"),
    ) { uri ->
        val file = exportFile
        if (uri != null && file != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(file.readBytes())
                        }
                    }.isSuccess
                }
                if (ok) snackbarHostState.showSnackbar("Файл сохранён", duration = SnackbarDuration.Short)
                else snackbarHostState.showSnackbar("Не удалось сохранить файл", duration = SnackbarDuration.Long)
                exportFile = null
            }
        }
    }
    val shareLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { exportFile = null }

    // При заходе с календаря фиксируем нужную дату.
    LaunchedEffect(dayArg) { viewModel.selectDay(dayArg) }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = formatDayFull(selectedDay),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "Таймлайн дня",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { viewModel.selectDay(selectedDay - 1) }) {
                        Icon(Icons.Filled.KeyboardArrowLeft, contentDescription = "Предыдущий день")
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.selectDay(selectedDay + 1) }) {
                        Icon(Icons.Filled.KeyboardArrowRight, contentDescription = "Следующий день")
                    }
                    IconButton(onClick = { nav.navigate(Routes.calendar(selectedDay)) }) {
                        Icon(Icons.Filled.DateRange, contentDescription = "Календарь")
                    }
                    IconButton(onClick = { exportVisible = true }) {
                        Icon(Icons.Filled.Share, contentDescription = "Экспорт в PDF")
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { nav.navigate(Routes.editor(-1L, selectedDay)) }) {
                Icon(Icons.Filled.Add, contentDescription = "Добавить запись")
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        if (entries.isEmpty()) {
            EmptyDayContent(padding)
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 88.dp),
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(entries, key = { it.entry.id }) { item ->
                    EntryCard(
                        item = item,
                        onClick = { nav.navigate(Routes.editor(item.entry.id, selectedDay)) },
                        onDelete = { viewModel.requestDelete(item.entry.id) },
                    )
                }
            }
        }
    }

    pendingDelete?.let { id ->
        AlertDialog(
            onDismissRequest = { viewModel.cancelDelete() },
            title = { Text("Удалить запись?") },
            text = { Text("Запись будет удалена безвозвратно.") },
            confirmButton = { TextButton(onClick = { viewModel.confirmDelete() }) { Text("Удалить") } },
            dismissButton = { TextButton(onClick = { viewModel.cancelDelete() }) { Text("Отмена") } },
        )
    }

    if (exportVisible) {
        ExportRangeDialog(
            defaultFromMs = millisUtcMidnight(selectedDay),
            defaultToMs = millisUtcMidnight(selectedDay),
            onClose = { exportVisible = false },
            onStartExport = { fromMs, toMs ->
                scope.launch {
                    val repo = Graph.repository(context)
                    val list = repo.loadRange(
                        epochDayOfUtcMidmillis(fromMs),
                        epochDayOfUtcMidmillis(toMs),
                    )
                    if (list.isEmpty()) {
                        snackbarHostState.showSnackbar("Нет записей для экспорта", duration = SnackbarDuration.Long)
                        return@launch
                    }
                    val bytes = withContext(Dispatchers.IO) {
                        runCatching { PdfExporter.generate(list) }.getOrNull()
                    }
                    if (bytes == null) {
                        snackbarHostState.showSnackbar("Ошибка при формировании PDF", duration = SnackbarDuration.Long)
                        return@launch
                    }
                    val dir = File(context.cacheDir, "pdfs").apply { mkdirs() }
                    val fileName = "дневник_" +
                        formatDateDigits(epochDayOfUtcMidmillis(fromMs)) + "_" +
                        formatDateDigits(epochDayOfUtcMidmillis(toMs)) + ".pdf"
                    exportFile = File(dir, fileName).apply { writeBytes(bytes) }
                }
            },
        )
    }

    exportFile?.let { file ->
        Dialog(onDismissRequest = { exportFile = null }) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp,
            ) {
                Column(Modifier.padding(20.dp)) {
                    Text("PDF готов", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Выберите, как получить документ:",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = {
                            // exportFile сбрасывается в колбэке ланчера — только
                            // после выбора Uri и реальной записи байтов;
                            // обнулить раньше колбэк увидит file == null.
                            saveLauncher.launch(file.name)
                        },
                    ) { Text("Сохранить в файл") }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            val uri = FileProvider.getUriForFile(
                                context,
                                "${context.packageName}.fileprovider",
                                file,
                            )
                            val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                type = "application/pdf"
                                putExtra(android.content.Intent.EXTRA_STREAM, uri)
                                addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            shareLauncher.launch(
                                android.content.Intent.createChooser(intent, "Отправить PDF"),
                            )
                            exportFile = null
                        },
                    ) { Text("Поделиться") }
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = { exportFile = null }) { Text("Закрыть") }
                }
            }
        }
    }
}

@Composable
private fun EmptyDayContent(padding: PaddingValues) {
    Box(
        Modifier.fillMaxSize().padding(padding),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                "За этот день записей пока нет",
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "Нажмите круглую кнопку внизу, чтобы добавить первую запись.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun EntryCard(
    item: EntryWithFoods,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    timeSecondsToText(item.entry.timeSeconds),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onDelete) {
                    Icon(
                        Icons.Filled.Delete,
                        contentDescription = "Удалить запись",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 8.dp))

            Text(
                "Голод до еды",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
            HungerScale(value = item.entry.hungerBefore)
            Spacer(Modifier.height(10.dp))
            Text(
                "Сытость после еды",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
            HungerScale(value = item.entry.satietyAfter)

            val emotions = item.entry.emotions.split(',').map { it.trim() }.filter { it.isNotEmpty() }
            if (emotions.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Text(
                    "Эмоции",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(2.dp))
                Text(emotions.joinToString(", "), style = MaterialTheme.typography.bodyMedium)
            }

            if (item.entry.note.isNotBlank()) {
                Spacer(Modifier.height(12.dp))
                Text(
                    "Заметки",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(2.dp))
                Text(item.entry.note, style = MaterialTheme.typography.bodyMedium)
            }

            if (item.foods.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Text(
                    "Съедено",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(2.dp))
                item.foods.forEach { food ->
                    val line = if (food.quantity.isBlank()) "•  ${food.name}"
                    else "•  ${food.name} — ${food.quantity}"
                    Text(line, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}
