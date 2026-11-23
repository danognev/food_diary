package com.fooddiary.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewModelScope
import com.fooddiary.app.data.EntryWithFoods
import com.fooddiary.app.data.Repository
import com.fooddiary.app.di.Graph
import com.fooddiary.app.di.localViewModel
import com.fooddiary.app.export.PdfExporter
import com.fooddiary.app.ui.components.EmotionMark
import com.fooddiary.app.ui.components.EntryPhotoStrip
import com.fooddiary.app.ui.components.PhotoViewer
import com.fooddiary.app.ui.components.ThermoscopeDial
import com.fooddiary.app.ui.components.WeatherIcon
import com.fooddiary.app.ui.theme.numStyle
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

    /** Стартовый «сегодня»: без даты в маршруте, иначе она замёрзнет на день запуска. */
    const val DAY_TODAY = "day"
    const val EDITOR = "editor?entryId={entryId}&day={day}"
    const val CALENDAR = "calendar?anchor={anchor}"
    const val SETTINGS = "settings"

    fun day(day: Int) = "day?day=$day"
    fun editor(entryId: Long, day: Int) = "editor?entryId=$entryId&day=$day"
    fun calendar(anchor: Int) = "calendar?anchor=$anchor"
}

/** ViewModel главного экрана. */
class DayViewModel(private val repository: Repository) : ViewModel() {

    private val _selectedDay = MutableStateFlow(todayEpochDay())
    val selectedDay: StateFlow<Int> = _selectedDay.asStateFlow()

    /** День выбран как «сегодня»: при возврате нужно догнать сменившиеся сутки. */
    private var wasToday = true

    /** Дню из маршрута применяется один раз на запись стека. */
    private var routeApplied = false

    val entries: StateFlow<List<EntryWithFoods>> = _selectedDay
        .flatMapLatest { repository.entriesOn(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    /** Пока снимок не пришёл из БД — страница «читается». */
    val isLoading: StateFlow<Boolean> = MutableStateFlow(true).also { flag ->
        viewModelScope.launch {
            repository.entriesOn(_selectedDay.value).collect { flag.value = false }
        }
    }

    private val _pendingDelete = MutableStateFlow<Long?>(null)
    val pendingDelete: StateFlow<Long?> = _pendingDelete.asStateFlow()

    fun selectDay(epochDay: Int, nowEpochDay: Int = todayEpochDay()) {
        if (_selectedDay.value != epochDay) _selectedDay.value = epochDay
        wasToday = epochDay == nowEpochDay
    }

    /** Дню из маршрута (заход с календаря). Повторные возвраты не должны затирать выбор пользователя. */
    fun applyRouteDay(epochDay: Int) {
        if (routeApplied) return
        routeApplied = true
        selectDay(epochDay)
    }

    /**
     * При возврате на экран: смотрели «сегодня», а сутки сменились — идём за новым
     * сегодня. Старый «сегодня» вчера — именно он и выглядел багом «день съехал на
     * вчерашний». Кто листал прошлые дни — остаётся там, где его оставили.
     * [nowEpochDay] — «сегодня» на момент проверки, параметр для теста.
     */
    fun refreshToday(nowEpochDay: Int = todayEpochDay()) {
        if (wasToday && _selectedDay.value != nowEpochDay) selectDay(nowEpochDay, nowEpochDay)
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

/**
 * Экран дня — страница «Погодного альманаха»: крупное число даты,
 * записи строками «прогноза» с термоскопами. День листается стрелками и свайпом.
 */
@Composable
fun DayScreen(dayArg: Int, nav: androidx.navigation.NavHostController) {
    val viewModel: DayViewModel = localViewModel { app -> DayViewModel(Graph.repository(app)) }
    val selectedDay by viewModel.selectedDay.collectAsState()
    val entries by viewModel.entries.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val pendingDelete by viewModel.pendingDelete.collectAsState()

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var exportVisible by remember { mutableStateOf(false) }
    var exportFile by remember { mutableStateOf<File?>(null) }
    // Копия файла для ланчеров: сам exportFile становится «закрой окно» сигналом,
    // а ланчер может вернуться позже (или с null Uri) и не должен держать окно открытым.
    var pendingExportFile by remember { mutableStateOf<File?>(null) }

    val openLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { }

    /**
     * Открывает сохранённый документ в просмотрщике. Если просмотрщика PDF в
     * системе нет, говорим об этом прямо — молчаливая кнопка хуже её отсутствия.
     */
    fun openSavedPdf(uri: android.net.Uri) {
        val intent = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/pdf")
            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val viewer = runCatching { intent.resolveActivity(context.packageManager) != null }.getOrDefault(false)
        if (!viewer) {
            scope.launch {
                snackbarHostState.showSnackbar(
                    "Нет приложения, которое открывает PDF",
                    duration = SnackbarDuration.Long,
                )
            }
            return
        }
        runCatching { openLauncher.launch(intent) }.onFailure {
            scope.launch {
                snackbarHostState.showSnackbar("Не удалось открыть файл", duration = SnackbarDuration.Long)
            }
        }
    }

    // Доставка: сохранение в файл через SAF (пользователь сам выбирает место).
    val saveLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf"),
    ) { uri ->
        // Диалог «PDF готов» закрываем сразу по возврату из системного
        // проводника — независимо от того, чем закончилась запись.
        exportFile = null
        val file = pendingExportFile
        if (uri != null && file != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(file.readBytes())
                        }
                    }.isSuccess
                }
                if (ok) {
                    // Кнопка «Открыть» прямо в сообщении: документ только что
                    // положили на диск, и искать его в проводнике — лишняя работа.
                    // Держим без таймаута: на «долгих» 2.75 с до кнопки не дотянуться,
                    // а убирается она свайпом или тапом по «Открыть».
                    val answer = snackbarHostState.showSnackbar(
                        message = "Файл сохранён",
                        actionLabel = "Открыть",
                        duration = SnackbarDuration.Indefinite,
                    )
                    if (answer == SnackbarResult.ActionPerformed) openSavedPdf(uri)
                } else snackbarHostState.showSnackbar("Не удалось сохранить файл", duration = SnackbarDuration.Long)
            }
        }
    }
    val shareLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { pendingExportFile = null }

    // Дату фиксируем только когда её передали явно (заход с календаря) и только
    // первый раз: экран при возврате из редактора/настроек пересоздаётся, а
    // повторное применение застыло бы на дне запуска приложения.
    LaunchedEffect(dayArg) { if (dayArg >= 0) viewModel.applyRouteDay(dayArg) }

    // Возврат из фона или по «назад» мог наступить после полуночи — обновляем
    // «сегодня» при входе в композицию и при резюме владельца экрана (NavBackStackEntry
    // резюмируется и при возврате из недавних приложений).
    LaunchedEffect(Unit) { viewModel.refreshToday() }
    val screenLifecycle = LocalLifecycleOwner.current
    DisposableEffect(screenLifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.refreshToday()
        }
        screenLifecycle.lifecycle.addObserver(observer)
        onDispose { screenLifecycle.lifecycle.removeObserver(observer) }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { nav.navigate(Routes.editor(-1L, selectedDay)) },
                shape = CircleShape,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Добавить запись")
            }
        },
    ) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .swipeableDay(
                    onLeft = { viewModel.selectDay(selectedDay + 1) },  // свайп влево — день вперёд
                    onRight = { viewModel.selectDay(selectedDay - 1) },
                ),
        ) {
            // Одна колонка по центру; на широких экранах лента ограничена
            // читаемой шириной, как в редакторе.
            Column(
                Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxSize()
                    .align(Alignment.TopCenter),
            ) {
                DayMasthead(
                    day = selectedDay,
                    onPrev = { viewModel.selectDay(selectedDay - 1) },
                    onNext = { viewModel.selectDay(selectedDay + 1) },
                    onCalendar = { nav.navigate(Routes.calendar(selectedDay)) },
                    onExport = { exportVisible = true },
                    onSettings = { nav.navigate(Routes.SETTINGS) },
                )
                DayAlmanacBody(
                    selectedDay = selectedDay,
                    entries = entries,
                    isLoading = isLoading,
                    onOpen = { nav.navigate(Routes.editor(it.entry.id, selectedDay)) },
                    onDelete = { viewModel.requestDelete(it.entry.id) },
                )
            }
        }
    }

    pendingDelete?.let { id ->
        AlertDialog(
            onDismissRequest = { viewModel.cancelDelete() },
            title = { Text("Удалить запись?") },
            text = { Text("Запись будет удалена безвозвратно.") },
            confirmButton = {
                TextButton(
                    onClick = { viewModel.confirmDelete() },
                    colors = androidx.compose.material3.ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                ) { Text("Удалить") }
            },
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
                        runCatching {
                            PdfExporter.generate(list) { entryId, name ->
                                repo.pdfPhotoBitmap(entryId, name)
                            }
                        }.getOrNull()
                    }
                    if (bytes == null) {
                        snackbarHostState.showSnackbar("Ошибка при формировании PDF", duration = SnackbarDuration.Long)
                        return@launch
                    }
                    val dir = File(context.cacheDir, "pdfs").apply { mkdirs() }
                    val fileName = "дневник_" +
                        formatDateDigits(epochDayOfUtcMidmillis(fromMs)) + "_" +
                        formatDateDigits(epochDayOfUtcMidmillis(toMs)) + ".pdf"
                    val pdf = File(dir, fileName).apply { writeBytes(bytes) }
                    pendingExportFile = pdf
                    exportFile = pdf
                }
            },
        )
    }

    exportFile?.let { file ->
        androidx.compose.ui.window.Dialog(onDismissRequest = { exportFile = null }) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 4.dp,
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
                            // Окно закрывает колбэк ланчера (сразу по возврату из
                            // проводника), а не этот клик.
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
                            pendingExportFile = null
                        },
                    ) { Text("Поделиться") }
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = { exportFile = null }) { Text("Закрыть") }
                }
            }
        }
    }
}

/** Листание дней свайпом: короткий горизонтальный жест меняет сутки. */
private fun Modifier.swipeableDay(onLeft: () -> Unit, onRight: () -> Unit): Modifier =
    pointerInput(Unit) {
        val threshold = 140.dp.toPx()
        var acc = 0f
        detectHorizontalDragGestures(
            onDragStart = { acc = 0f },
            onDragEnd = {
                when {
                    acc < -threshold -> onLeft()
                    acc > threshold -> onRight()
                }
            },
            onDragCancel = { acc = 0f },
        ) { _, dragAmount -> acc += dragAmount }
    }

/** Masthead: число дня крупно, стрелки и «ещё» по краям; число перелистывается с днём. */
@Composable
private fun DayMasthead(
    day: Int,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onCalendar: () -> Unit,
    onExport: () -> Unit,
    onSettings: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val ink = MaterialTheme.colorScheme.onSurface

    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 8.dp, end = 4.dp, top = 8.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        IconButton(onClick = onPrev) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Предыдущий день", tint = ink)
        }
        AnimatedContent(
            targetState = day,
            transitionSpec = {
                val forward = targetState > initialState
                val shift = if (forward) 1 else -1
                (slideInHorizontally(tween(300)) { w -> shift * w / 6 } + fadeIn(tween(260)))
                    .togetherWith(slideOutHorizontally(tween(300)) { w -> -shift * w / 6 } + fadeOut(tween(180)))
            },
            label = "masthead-day",
        ) { target ->
            Column {
                Text(
                    dayOfMonth(target).toString(),
                    style = numStyle(52.sp, FontWeight.Normal),
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    "${monthNameGenitive(target)} · ${capitalizeRu(weekdayLower(target))} · ${yearOf(target)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 6.dp),
                )
            }
        }
        Spacer(Modifier.weight(1f))
        IconButton(onClick = onNext) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Следующий день", tint = ink)
        }
        Box {
            IconButton(onClick = { menuOpen = true }) {
                Icon(Icons.Rounded.MoreVert, contentDescription = "Ещё", tint = ink)
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                DropdownMenuItem(
                    text = { Text("Календарь") },
                    leadingIcon = { Icon(Icons.Filled.CalendarMonth, contentDescription = null) },
                    onClick = {
                        menuOpen = false
                        onCalendar()
                    },
                )
                DropdownMenuItem(
                    text = { Text("Экспорт в PDF") },
                    leadingIcon = { Icon(Icons.Rounded.FileDownload, contentDescription = null) },
                    onClick = {
                        menuOpen = false
                        onExport()
                    },
                )
                DropdownMenuItem(
                    text = { Text("Настройки") },
                    leadingIcon = { Icon(Icons.Rounded.Settings, contentDescription = null) },
                    onClick = {
                        menuOpen = false
                        onSettings()
                    },
                )
            }
        }
    }
}

/** Лента дня, листается вместе с днём. */
@Composable
private fun DayAlmanacBody(
    selectedDay: Int,
    entries: List<EntryWithFoods>,
    isLoading: Boolean,
    onOpen: (EntryWithFoods) -> Unit,
    onDelete: (EntryWithFoods) -> Unit,
) {
    AnimatedContent(
        targetState = selectedDay,
        transitionSpec = {
            val forward = targetState > initialState
            val shift = if (forward) 1 else -1
            (slideInHorizontally(tween(320)) { w -> shift * w / 6 } + fadeIn(tween(260)))
                .togetherWith(slideOutHorizontally(tween(320)) { w -> -shift * w / 6 } + fadeOut(tween(180)))
        },
        label = "day-body",
        modifier = Modifier.fillMaxSize(),
    ) { target ->
        val shown = entries  // снапшот целевого дня уже в VM (selectedDay обновлён)
        DayEntries(shown, isLoading, target == todayEpochDay(), onOpen, onDelete)
    }
}

/** Лента записей — строки «почасового прогноза». */
@Composable
private fun DayEntries(
    entries: List<EntryWithFoods>,
    isLoading: Boolean,
    isToday: Boolean,
    onOpen: (EntryWithFoods) -> Unit,
    onDelete: (EntryWithFoods) -> Unit,
    contentEndPad: androidx.compose.ui.unit.Dp = 96.dp,
) {
    if (isLoading && entries.isEmpty()) {
        SkeletonEntries()
        return
    }
    if (entries.isEmpty()) {
        EmptyDay(isToday = isToday)
        return
    }
    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = contentEndPad),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        items(entries, key = { it.entry.id }) { item ->
            ForecastRow(
                item = item,
                repository = Graph.repository(LocalContext.current),
                onOpen = { onOpen(item) },
                onDelete = { onDelete(item) },
            )
        }
    }
}

/** Тонкая линейка-разделитель между блоками карточки (эмоции/заметка/еда). */
@Composable
private fun SectionRule() {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 9.dp)
            .height(1.dp)
            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
    )
}

/** «Погодный» пустой день: честная подпись + действие. */
@Composable
private fun EmptyDay(isToday: Boolean) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        WeatherIcon(
            com.fooddiary.app.ui.components.WeatherSign.Sun,
            MaterialTheme.colorScheme.secondary.copy(alpha = 0.8f),
            size = 44.dp,
        )
        Spacer(Modifier.height(14.dp))
        Text(
            if (isToday) "Сегодня записей пока нет" else "В этот день записей нет",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "Нажмите «+», чтобы записать первый приём пищи.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

/** Скелет чтения: три строки-карточки мягко «дышат», пока ждём БД. */
@Composable
private fun SkeletonEntries() {
    val transition = rememberInfiniteTransition(label = "skeleton")
    val alpha by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.75f,
        animationSpec = infiniteRepeatable(tween(700, easing = LinearEasing), RepeatMode.Reverse),
        label = "skeleton-alpha",
    )
    Column(
        Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        repeat(3) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = alpha),
            ) {
                Box(Modifier.fillMaxWidth().height(112.dp))
            }
        }
        Box(Modifier.fillMaxWidth(), Alignment.Center) {
            CircularProgressIndicator(Modifier.padding(top = 12.dp), strokeWidth = 2.dp)
        }
    }
}

/**
 * Строка «прогноза»: время, пара термоскопов (голод→сытость),
 * съеденное текстом, эмоции знаками, заметка — и знак дня справа.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ForecastRow(
    item: EntryWithFoods,
    repository: Repository,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
) {
    val entry = item.entry
    val emotions = entry.emotions.split(',').map { it.trim() }.filter { it.isNotEmpty() }
    val photos = item.photos.sortedBy { it.sortOrder }
    // Открытый снимок: номер в полоске; null — просмотр закрыт.
    var viewedPhoto by remember { mutableStateOf<Int?>(null) }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen),
    ) {
        Row(
            Modifier.padding(start = 16.dp, end = 8.dp, top = 18.dp, bottom = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    timeSecondsToText(entry.timeSeconds),
                    style = numStyle(17.sp, FontWeight.Medium),
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Spacer(Modifier.width(12.dp))
        // Порядок «снизу вверх»: эмоции — заметка — еда, последняя.
        // Между блоками — тонкие линейки: без них три строки текста сливаются.
        Column(
            Modifier.weight(1f),
        ) {
            var shownAny = false
            if (emotions.isNotEmpty()) {
                shownAny = true
                // FlowRow: несколько эмоций переносятся на следующую строку,
                // а не обрезаются в одной.
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    emotions.forEach { emotion ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            // Тематический символ эмоции; название — обычным
                            // цветом, символ только помогает различать строки.
                            EmotionMark(emotion, size = 15.dp)
                            Spacer(Modifier.width(4.dp))
                            Text(
                                emotion,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
            if (entry.note.isNotBlank()) {
                if (shownAny) SectionRule()
                shownAny = true
                // Заметка переносится целиком и растягивает карточку: в дне
                // заметка — главное, обрезать её до двух строк нельзя.
                Text(
                    entry.note,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            val foodsLine = item.foods.joinToString(" · ") { f ->
                if (f.quantity.isBlank()) f.name else "${f.name} — ${f.quantity}"
            }
            if (foodsLine.isNotBlank()) {
                if (shownAny) SectionRule()
                // Список еды переносится целиком и растягивает карточку, как
                // заметка: в «каше · гретке · кофе» многоточие отрезало бы
                // половину съеденного, а это и есть смысл строки.
                Text(
                    foodsLine,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            if (photos.isNotEmpty()) {
                if (shownAny) SectionRule()
                EntryPhotoStrip(
                    entryId = entry.id,
                    fileNames = photos.map { it.fileName },
                    repository = repository,
                    onClick = { viewedPhoto = it },
                )
            }
        }
            Spacer(Modifier.width(10.dp))
            // Пара термоскопов: подписана сверху, иначе два одинаковых кольца
            // справа нечитаемы — непонятно, какое из чего и что за кружки.
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "голод → сытость",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ThermoscopeDial(value = entry.hungerBefore, dialSize = 34.dp, label = "Голод до еды")
                    Spacer(Modifier.width(6.dp))
                    ThermoscopeDial(value = entry.satietyAfter, dialSize = 34.dp, label = "Сытость после еды")
                }
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                Icon(
                    Icons.Outlined.Delete,
                    contentDescription = "Удалить запись",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }

    // Просмотр открыт поверх карточки: тап по миниатюре важнее, чем открыть запись.
    viewedPhoto?.let { index ->
        PhotoViewer(
            photos = photos.map { repository.photoFile(entry.id, it.fileName) },
            startIndex = index,
            onDismiss = { viewedPhoto = null },
        )
    }
}
