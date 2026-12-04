package com.fooddiary.app.ui

import android.net.Uri

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerState
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavHostController
import com.fooddiary.app.data.EntryWithFoods
import com.fooddiary.app.data.FoodDraft
import com.fooddiary.app.data.PhotoCache
import com.fooddiary.app.data.PhotoDraft
import com.fooddiary.app.data.PhotoImport
import com.fooddiary.app.data.Repository
import com.fooddiary.app.data.SavedEntry
import com.fooddiary.app.data.SettingsStore
import com.fooddiary.app.di.Graph
import com.fooddiary.app.di.localViewModel
import com.fooddiary.app.ui.components.MAX_PHOTOS
import com.fooddiary.app.ui.components.EmotionCardHeader
import com.fooddiary.app.ui.components.EmotionCards
import com.fooddiary.app.ui.components.FoodItemsField
import com.fooddiary.app.ui.components.FoodRowUi
import com.fooddiary.app.ui.components.HungerScale
import com.fooddiary.app.ui.components.HungerScaleLegend
import com.fooddiary.app.ui.components.orderedEmotionLabels
import com.fooddiary.app.ui.components.LOST_FILE
import com.fooddiary.app.ui.components.PhotoAttachmentsField
import com.fooddiary.app.ui.components.PhotoTiles
import com.fooddiary.app.ui.components.PhotoRowUi
import com.fooddiary.app.ui.components.PhotoViewer
import com.fooddiary.app.ui.theme.HUNGER_MAX
import com.fooddiary.app.ui.theme.hungerLevelDescription
import com.fooddiary.app.ui.theme.hungerRampColor
import com.fooddiary.app.ui.theme.numStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Редактор записи: создание нового приёма пищи или правка существующего (pre-fill). */
class EditorViewModel(
    private val repository: Repository,
    private val cache: PhotoCache,
    private val settings: SettingsStore,
    private val nav: NavHostController,
    val entryId: Long,
    val dayEpochDay: Int,
) : ViewModel() {

    val isNew: Boolean get() = entryId <= 0

    /** id записи в базе: у новой записи появляется при первом автосохранении. */
    private var savedId = if (isNew) 0L else entryId

    /** Ключ последнего записанного содержимого: по нему видно, что правок нет. */
    private var lastSavedKey: String? = null

    /** Решение уйти без сохранения принято: автосохранение больше не пишет. */
    private var leftEditor = false

    private val saveMutex = Mutex()

    private val _loading = MutableStateFlow(true)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    private val _timeSeconds = MutableStateFlow(nowTimeSeconds())
    val timeSeconds: StateFlow<Int> = _timeSeconds.asStateFlow()

    private val _hunger = MutableStateFlow(5)
    val hunger: StateFlow<Int> = _hunger.asStateFlow()

    private val _satiety = MutableStateFlow(5)
    val satiety: StateFlow<Int> = _satiety.asStateFlow()

    private val _emotions = MutableStateFlow(setOf<String>())
    val emotions: StateFlow<Set<String>> = _emotions.asStateFlow()

    private val _note = MutableStateFlow("")
    val note: StateFlow<String> = _note.asStateFlow()

    private var nextUid = 0
    private val _foodRows = MutableStateFlow(initialFoodRows())
    val foodRows: StateFlow<List<FoodRowUi>> = _foodRows.asStateFlow()

    private val _photos = MutableStateFlow<List<PhotoRowUi>>(emptyList())
    val photos: StateFlow<List<PhotoRowUi>> = _photos.asStateFlow()

    private var nextPhotoUid = 0

    /**
     * Плитки перечитываются по этой версии: файлы живут на диске, и Compose не
     * должен резать пути на каждом recompose.
     */
    private val _photoVersion = MutableStateFlow(0)
    val photoVersion: StateFlow<Int> = _photoVersion.asStateFlow()

    private fun touchPhotos() {
        _photoVersion.value++
    }

    /**
     * Режим правки карточек эмоций: карандаш в заголовке блока. В нём карточки
     * переставляются перетаскиванием.
     */
    private val _editingCardLayout = MutableStateFlow(false)
    val editingCardLayout: StateFlow<Boolean> = _editingCardLayout.asStateFlow()

    /** Сохранённый порядок карточек эмоций (названия): виден и вне режима правки. */
    val emotionLayout: StateFlow<List<String>> = settings.emotionLayout

    /** Черновой порядок карточек внутри режима правки (названия). Применяется галочкой. */
    private val _emotionLayoutDraft = MutableStateFlow<List<String>>(emptyList())

    /** Корзина нажата: открыто подтверждение удаления. */
    private val _pendingDelete = MutableStateFlow(false)
    val pendingDelete: StateFlow<Boolean> = _pendingDelete.asStateFlow()

    // Пока идёт последний сброс — выход или удаление — повторное нажатие игнорируется.
    private var leaving = false

    init {
        if (isNew) {
            _loading.value = false
            startAutoSave()
        } else {
            viewModelScope.launch {
                val loaded = repository.entryWithFoods(entryId)
                if (loaded == null) {
                    nav.popBackStack()
                } else {
                    prefill(loaded)
                }
                _loading.value = false
                startAutoSave()
            }
        }
    }

    /**
     * Черновик пишется в базу сам, по первому содержанию: ждём паузу в вводе,
     * чтобы не гнать запись на каждый символ. Первый снимок состояний — дефолты
     * новой записи, на нём сохранять нечего.
     */
    @OptIn(FlowPreview::class)
    private fun startAutoSave() {
        viewModelScope.launch {
            merge(
                _note.map { Unit },
                _foodRows.map { Unit },
                _emotions.map { Unit },
                _photos.map { Unit },
                _timeSeconds.map { Unit },
                _hunger.map { Unit },
                _satiety.map { Unit },
            )
                .debounce(AUTO_SAVE_DEBOUNCE_MS)
                .collect { autosave() }
        }
    }

    /** Сброс незаписанного при уходе в фон: процесс могут выгрузить без нас. */
    fun flush() {
        viewModelScope.launch { autosave() }
    }

    private suspend fun autosave() {
        if (leftEditor) return
        val state = draftState()
        if (isBlank(state) || contentKey(state) == lastSavedKey) return
        saveMutex.withLock { saveDraft(state) }
    }

    private fun initialFoodRows(): List<FoodRowUi> = listOf(newRow("", ""))

    private fun newRow(name: String, quantity: String): FoodRowUi =
        FoodRowUi(uid = nextUid++, name = name, quantity = quantity)

    private fun prefill(loaded: EntryWithFoods) {
        _timeSeconds.value = loaded.entry.timeSeconds
        _hunger.value = loaded.entry.hungerBefore
        _satiety.value = loaded.entry.satietyAfter
        _emotions.value = loaded.entry.emotions
            .split(',')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toSet()
        _note.value = loaded.entry.note
        _foodRows.value = if (loaded.foods.isEmpty()) {
            initialFoodRows()
        } else {
            loaded.foods.map { FoodRowUi(uid = nextUid++, name = it.name, quantity = it.quantity) }
        }
        _photos.value = loaded.photos
            .sortedBy { it.sortOrder }
            .map { PhotoRowUi(uid = nextPhotoUid++, photoId = it.fileName, isNew = false) }
        // Загруженное уже лежит в базе: без этого ключа первое же автосохранение
        // открытой без правок записи переписало бы её заново.
        lastSavedKey = contentKey(draftState())
    }

    // ---------- действия ----------

    /**
     * Выход с экрана: черновик сохранён автосохранением, отдельной кнопки нет.
     * Здесь только то, что автосохранение пропустить не могло: удалить пустую
     * новую запись и дописать последний кадр, если пауза в вводе не успела пройти.
     */
    fun leave() {
        if (_loading.value) { nav.popBackStack(); return }
        if (leaving) return
        leaving = true
        viewModelScope.launch {
            val state = draftState()
            saveMutex.withLock {
                when {
                    isNew && isBlank(state) -> discardEntryLocked()
                    contentKey(state) != lastSavedKey -> saveDraft(state)
                }
            }
            leaving = false
            nav.popBackStack()
        }
    }

    /** Корзина: спросить подтверждение. */
    fun requestDelete() {
        _pendingDelete.value = true
    }

    /** «Отмена» в подтверждении: запись остаётся. */
    fun cancelDelete() {
        _pendingDelete.value = false
    }

    /**
     * Подтвердили корзину: запись уходит из базы вместе со снимками, редактор
     * закрывается. У новой записи, которую автосохранение ещё не успело создать,
     * в базе ничего нет — тогда остаётся только выйти.
     */
    fun confirmDelete() {
        _pendingDelete.value = false
        if (leaving) return
        leaving = true
        viewModelScope.launch {
            saveMutex.withLock { discardEntryLocked() }
            nav.popBackStack()
        }
    }

    /**
     * Записи больше нет: автосохранение остановлено, строка удалена вместе со
     * снимками. Вызывается из-под [saveMutex], чтобы не разминуться с автосбором.
     */
    private suspend fun discardEntryLocked() {
        leftEditor = true
        if (savedId <= 0L) return
        repository.deleteEntry(savedId)
        savedId = 0L
    }

    /**
     * Один снимок черновика в базу. Новая запись вставляется, и её id остаётся у
     * ViewModel — следующие правки идут в ту же строку.
     */
    private suspend fun saveDraft(state: DraftState) {
        if (leftEditor) return
        val ordered = emotionCardLabels().filter { it in state.emotions }
        val drafts = state.photos.map { row ->
            if (row.isNew) {
                PhotoDraft(bytes = readStashed(row.photoId), bytesId = row.photoId)
            } else {
                PhotoDraft(existingId = row.photoId)
            }
        }
        val id = repository.saveEntry(
            SavedEntry(
                id = savedId,
                dateEpochDay = dayEpochDay,
                timeSeconds = state.timeSeconds,
                hungerBefore = state.hunger,
                satietyAfter = state.satiety,
                emotions = ordered,
                note = state.note,
                foods = state.foods.map { FoodDraft(it.name, it.quantity) },
                photos = drafts,
            ),
        )
        if (id <= 0L) return
        savedId = id
        lastSavedKey = contentKey(state)
        // Дошедшие до диска снимки лежат под id черновика: строка больше не черновик.
        val landed = state.photos.filterIndexed { i, _ -> drafts[i].bytes != null }.map { it.uid }.toSet()
        if (landed.isNotEmpty()) {
            _photos.update { rows -> rows.map { if (it.uid in landed) it.copy(isNew = false) else it } }
            touchPhotos()
        }
    }

    /**
     * Ключ содержимого: по нему узнаём, что дописывать нечего. В него не входят
     * uid строк и признак черновика — это служебное, а не пользовательское.
     */
    private fun contentKey(state: DraftState): String = buildString {
        append(state.timeSeconds).append('\n')
        append(state.hunger).append('\n').append(state.satiety).append('\n')
        append(emotionCardLabels().filter { it in state.emotions }.joinToString(", ")).append('\n')
        append(state.note).append('\n')
        append(state.foods.joinToString("\n") { "${it.name}\t${it.quantity}" }).append('\n')
        append(state.photos.joinToString(",") { it.photoId })
    }

    private fun draftState() = DraftState(
        timeSeconds = _timeSeconds.value,
        hunger = _hunger.value,
        satiety = _satiety.value,
        emotions = _emotions.value,
        note = _note.value,
        foods = _foodRows.value,
        photos = _photos.value,
    )

    /** В записи нет никакого содержания — сохранять нечего. */
    private fun isBlank(state: DraftState): Boolean =
        state.note.isBlank() &&
            state.photos.isEmpty() &&
            state.emotions.isEmpty() &&
            state.foods.all { it.name.isBlank() && it.quantity.isBlank() }

    /** Снимок черновика на момент записи в базу. */
    private data class DraftState(
        val timeSeconds: Int,
        val hunger: Int,
        val satiety: Int,
        val emotions: Set<String>,
        val note: String,
        val foods: List<FoodRowUi>,
        val photos: List<PhotoRowUi>,
    )

    /**
     * Сохраняет фото во временный кэш и возвращает id для черновика.
     * Постоянный файл появится только при сохранении записи (см. Repository.saveEntry).
     */
    fun stashPhoto(bytes: ByteArray): String = cache.stash(bytes)

    /** Байты временно приложенного фото. */
    fun readStashed(id: String): ByteArray? = cache.read(id)

    /**
     * Плитки фото для редактора — в порядке строк черновика: черновой кадр и кадр
     * сохранённой записи выглядят одинаково, и место в ряду у них общее. Раздельно
     * их держать нельзя: после автосохранения новый снимок перепрыгнул бы из
     * начала ряда в конец.
     */
    fun photoTiles(): PhotoTiles = PhotoTiles(_photos.value.map { photoFileOf(it) ?: LOST_FILE })

    /** Файл строки: черновик — во временном кэше, сохранённый снимок — в хранилище. */
    private fun photoFileOf(row: PhotoRowUi): java.io.File? =
        if (row.isNew) cache.fileOf(row.photoId) else repository.photoFile(savedId, row.photoId)

    /** Крестик на плитке: убирает строку черновика и её временный файл. */
    fun removePhoto(file: java.io.File) {
        if (file === LOST_FILE) {
            // Потерянный файл показать нечем, поэтому строку убираем без сравнения id.
            _photos.value = _photos.value.filterNot { photoFileOf(it) == null }
        } else {
            val id = file.nameWithoutExtension
            _photos.value = _photos.value.filterNot { it.photoId == id }
            // У сохранённого снимка временного файла нет — discard тогда пустой ход.
            cache.discard(id)
        }
        touchPhotos()
    }

    /** Байты уже сохранённого фото записи — для PDF и превью. */
    fun savedPhotoBytes(entryId: Long, photoId: String): ByteArray? =
        repository.photoFile(entryId, photoId)?.readBytes()

    fun setTime(seconds: Int) {
        _timeSeconds.value = seconds
    }

    fun setHunger(v: Int) {
        _hunger.value = v
    }

    fun setSatiety(v: Int) {
        _satiety.value = v
    }

    fun toggleEmotion(label: String) {
        _emotions.value = _emotions.value.let { set ->
            if (label in set) set - label else set + label
        }
    }

    fun setNote(value: String) {
        _note.value = value
    }

    fun renameFoodRow(uid: Int, value: String) {
        _foodRows.value = _foodRows.value.map { if (it.uid == uid) it.copy(name = value) else it }
    }

    fun setFoodQuantity(uid: Int, value: String) {
        _foodRows.value = _foodRows.value.map { if (it.uid == uid) it.copy(quantity = value) else it }
    }

    fun addFoodRow() {
        _foodRows.value = _foodRows.value + newRow("", "")
    }

    fun removeFoodRow(uid: Int) {
        _foodRows.value = _foodRows.value.filterNot { it.uid == uid }
    }

    /**
     * Добавляет снимок в черновик: id временного файла возвращается наружу,
     * карточка получает строку. Если лимит исчерпан — возвращает false.
     */
    fun addPhoto(stashedId: String): Boolean {
        if (_photos.value.size >= MAX_PHOTOS) return false
        _photos.value = _photos.value + PhotoRowUi(uid = nextPhotoUid++, photoId = stashedId, isNew = true)
        touchPhotos()
        return true
    }

    /**
     * Импорт выбранных фото: читаем и пережимаем на IO, добавляем до лимита.
     * Нечитаемые файлы (не картинки) просто пропускаются — отдельной ошибки нет.
     */
    fun importPhotos(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val free = MAX_PHOTOS - _photos.value.size
            if (free <= 0) return@launch
            // withContext внутри mapNotNull недопустим (sequence ленивая), поэтому
            // читаем всё на IO, а уже потом раскладываем по черновику.
            val bytes = withContext(Dispatchers.IO) {
                uris.take(free).mapNotNull { uri -> PhotoImport.import(cache.context(), uri) }
            }
            bytes.forEach { addPhoto(cache.stash(it)) }
        }
    }

    override fun onCleared() {
        // Черновик закрыт: временные файлы, которые не дожили до сохранения, не нужны.
        cache.clear()
        super.onCleared()
    }

    // ---------- карточки эмоций: порядок ----------

    /** Карандаш: войти в режим перестановки, снять черновой порядок. */
    fun beginCardLayoutEdit() {
        _emotionLayoutDraft.value = emotionCardLabels()
        _editingCardLayout.value = true
    }

    /** карточки эмоций в том порядке, в каком их показывать (сохранённый поверх порядка по умолчанию). */
    fun emotionCardLabels(): List<String> = orderedEmotionLabels(
        layout = settings.emotionLayout.value,
    )

    /** Карандаш ещё раз: выйти, отбросив черновик порядка. */
    fun cancelCardLayoutEdit() {
        _editingCardLayout.value = false
        _emotionLayoutDraft.value = emptyList()
    }

    /** Черновой порядок карточек из перетаскивания (названия). */
    fun setEmotionLayoutDraft(labels: List<String>) {
        _emotionLayoutDraft.value = labels
    }

    /** Галочка: применить порядок карточек. */
    fun applyCardLayoutEdit() {
        val layout = _emotionLayoutDraft.value
        viewModelScope.launch {
            if (layout.isNotEmpty()) settings.setEmotionLayout(layout)
            cancelCardLayoutEdit()
        }
    }

    private companion object {
        // Пауза в вводе, после которой черновик уходит в базу.
        const val AUTO_SAVE_DEBOUNCE_MS = 500L
    }
}

/**
 * Редактор записи — карточки альманаха над туманом/ночным небом:
 * крупное время Unbounded, термоскопы, чипы эмоций со знаками, блюда, заметка.
 * Ширина колонки ограничена, чтобы на планшете поля не растягивались во весь экран.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(entryId: Long, dayArg: Int, nav: NavHostController) {
    val cache = Graph.photoCache(LocalContext.current)
    val vm: EditorViewModel = localViewModel(key = "editor-$entryId-$dayArg") { app ->
        EditorViewModel(
            Graph.repository(app),
            Graph.photoCache(app),
            Graph.settings(app),
            nav,
            entryId,
            dayArg,
        )
    }

    val loading by vm.loading.collectAsState()
    val time by vm.timeSeconds.collectAsState()
    val hunger by vm.hunger.collectAsState()
    val satiety by vm.satiety.collectAsState()
    val emotions by vm.emotions.collectAsState()
    val note by vm.note.collectAsState()
    val foodRows by vm.foodRows.collectAsState()
    // Плитки фото: версии списка хватает, чтобы перерезать резолв файлов после
    // добавления/удаления; на обычном recompose текста这条路 не ходит.
    val photoVersion by vm.photoVersion.collectAsState()
    val photoTiles = remember(photoVersion, loading) { vm.photoTiles() }
    val editingCardLayout by vm.editingCardLayout.collectAsState()
    val pendingDelete by vm.pendingDelete.collectAsState()
    // Порядок карточек: сохранённый пользователем поверх порядка по умолчанию.
    val emotionLayout by vm.emotionLayout.collectAsState()
    val cardLabels = remember(emotionLayout) {
        orderedEmotionLabels(layout = emotionLayout)
    }

    var showTimePicker by remember { mutableStateOf(false) }
    // Открытый снимок: номер плитки; null — просмотр закрыт.
    var viewedPhoto by remember { mutableStateOf<Int?>(null) }
    val pageScroll = rememberScrollState()
    // Страницу редактора можно прокручивать и в режиме правки: до нижних
    // карточек (48 эмоций — это ~16 строк) иначе не дотянуться. На время жеста
    // прокрутка выключается, чтобы вертикальный свайп не ушёл в скролл.
    var emotionDrag by remember { mutableStateOf(false) }

    // Пикер изображений: контент-URIs фото-типа. Байты читаются и пережимаются на IO.
    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(maxItems = MAX_PHOTOS),
    ) { uris ->
        if (uris.isNotEmpty()) {
            vm.importPhotos(uris)
        }
    }

    // Системный «назад» тоже идёт через leave(): черновик уже в базе, остаётся
    // только дописать последний кадр или убрать пустую новую запись.
    BackHandler { vm.leave() }

    // Уход в фон: процесс могут выгрузить, поэтому ненаписанное сбрасываем в базу
    // сразу, не полагаясь на остаток debounce-а.
    val editorLifecycle = LocalLifecycleOwner.current
    DisposableEffect(editorLifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) vm.flush()
        }
        editorLifecycle.lifecycle.addObserver(observer)
        onDispose { editorLifecycle.lifecycle.removeObserver(observer) }
    }

    // Порядок карточек один на всё дерево редактора — карта своих эмоций больше
    // не нужна: набор закрытый.
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Row(
                Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp)
                    .height(64.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { vm.leave() }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    if (vm.isNew) "Новая запись" else "Правка записи",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                // Дата прижата к корзине и тянется на всё, что осталось после
                // заголовка: на узком экране укорачивается она, а не кнопка.
                Text(
                    capitalizeRu(formatDayNoYear(dayArg)),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 4.dp),
                )
                // Корзина напротив «назад»: тот же ряд, тот же размер кнопки.
                // Тихим тоном — удаление не должно перетягивать на себя шапку.
                IconButton(onClick = { vm.requestDelete() }) {
                    Icon(
                        Icons.Outlined.Delete,
                        contentDescription = "Удалить запись",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
    ) { padding ->
        if (loading) {
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
        } else {
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(padding)
                    // Клавиатура при edge-to-edge окно не сжимает, поэтому её
                    // высоту надо внести в размер прокручиваемой области самому:
                    // иначе боксы «Мысли перед едой» и «Что вы съели» уходят под
                    // клавиатуру. Padding стоит ДО verticalScroll — он уменьшает
                    // видимое окно прокрутки (а не раздувает контент), и тогда
                    // наведение фокуса на поле работает от края клавиатуры.
                    .imePadding()
                    .verticalScroll(pageScroll, enabled = !emotionDrag),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .widthIn(max = 640.dp)
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .padding(bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // Время записи: крупное, кобальтом, вся карточка — кнопка выбора.
                    // Подпись у времени и стрелка у края объясняют, что карточка нажимается;
                    // лишних знаков здесь нет — время читается само.
                    EditorCard(onClick = { showTimePicker = true }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "Время приёма пищи",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    timeSecondsToText(time),
                                    style = numStyle(36.sp, FontWeight.Normal),
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    "Нажмите, чтобы изменить",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Icon(
                                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = "Изменить время",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    ScaleField(
                        label = "Голод до еды",
                        value = hunger,
                        onChange = { vm.setHunger(it) },
                    )
                    EditorCard {
                        EmotionCardHeader(
                            editMode = editingCardLayout,
                            onToggleEdit = {
                                if (editingCardLayout) vm.applyCardLayoutEdit() else vm.beginCardLayoutEdit()
                            },
                        )
                        Spacer(Modifier.height(10.dp))
                        EmotionCards(
                            selected = emotions,
                            presets = cardLabels,
                            editMode = editingCardLayout,
                            onToggle = { vm.toggleEmotion(it) },
                            onLayoutChange = { vm.setEmotionLayoutDraft(it) },
                            onDragActive = { emotionDrag = it },
                        )
                    }
                    EditorCard {
                        FieldLabel("Фотографии")
                        Spacer(Modifier.height(10.dp))
                        PhotoAttachmentsField(
                            photos = photoTiles.tiles,
                            maxPhotos = MAX_PHOTOS,
                            onAddClick = {
                                photoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                )
                            },
                            onPhotoClick = { viewedPhoto = it },
                            onRemove = { vm.removePhoto(it) },
                        )
                    }
                    EditorCard {
                        FieldLabel("Мысли перед едой")
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = note,
                            onValueChange = { vm.setNote(it) },
                            placeholder = { Text("Как вы себя чувствовали? Почему пошли поесть?") },
                            minLines = 2,
                            maxLines = 6,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    EditorCard {
                        FieldLabel("Что вы съели")
                        Spacer(Modifier.height(4.dp))
                        FoodItemsField(
                            rows = foodRows,
                            onNameChanged = { uid, v -> vm.renameFoodRow(uid, v) },
                            onQuantityChanged = { uid, v -> vm.setFoodQuantity(uid, v) },
                            onAddRow = { vm.addFoodRow() },
                            onRemoveRow = { vm.removeFoodRow(it) },
                        )
                    }
                    ScaleField(
                        label = "Сытость после еды",
                        value = satiety,
                        onChange = { vm.setSatiety(it) },
                    )
                }
            }
        }
    }

    viewedPhoto?.let { index ->
        PhotoViewer(
            photos = photoTiles.tiles,
            startIndex = index,
            onDismiss = { viewedPhoto = null },
        )
    }

    if (showTimePicker) {
        // Material TimePicker в M3 1.3 умеет два режима: циферблат и текстовый
        // ввод. На узких экранах (ландшафт телефона, маленькие плотные экраны)
        // циферблат не влезает в диалог — выбираем текстовый ввод там, где
        // меньшая сторона окна меньше 600 dp (порог compact height).
        val bounds = androidx.compose.ui.platform.LocalConfiguration.current
        val minSideDp = minOf(bounds.screenWidthDp, bounds.screenHeightDp).dp
        val tpState = rememberTimePickerState(
            initialHour = time / 3600,
            initialMinute = (time % 3600) / 60,
            is24Hour = true,
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("Время приёма пищи") },
            text = {
                if (minSideDp < 600.dp) {
                    // В текстовом режиме пользователь набирает ЧЧ:ММ с клавиатуры
                    // — компонент сам валидирует поля и не даёт выйти за 23:59.
                    TimeInputRu(state = tpState)
                } else {
                    TimePicker(state = tpState)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.setTime(tpState.hour * 3600 + tpState.minute * 60)
                    showTimePicker = false
                }) { Text("Ок") }
            },
            dismissButton = { TextButton(onClick = { showTimePicker = false }) { Text("Отмена") } },
        )
    }

    if (pendingDelete) {
        AlertDialog(
            onDismissRequest = { vm.cancelDelete() },
            title = { Text("Удалить запись?") },
            text = { Text("Запись будет удалена безвозвратно.") },
            confirmButton = {
                TextButton(
                    onClick = { vm.confirmDelete() },
                    colors = androidx.compose.material3.ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                ) { Text("Удалить") }
            },
            dismissButton = { TextButton(onClick = { vm.cancelDelete() }) { Text("Отмена") } },
        )
    }
}

/**
 * Текстовый ввод времени с русскими подписями полей. Стандартный TimeInput
 * берёт «Hour/Minute» из строк material3 и не переводится подменой локали у
 * контекста (компонент читает ресурсы библиотеки в обход контекста), поэтому
 * поля собираются вручную: ввод чисел, 24-часовой формат, автоклэмпинг 0–23 / 0–59.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeInputRu(state: TimePickerState) {
    val shape = RoundedCornerShape(8.dp)
    val fieldColors = TextFieldDefaults.colors(
        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        focusedIndicatorColor = MaterialTheme.colorScheme.primary,
        unfocusedIndicatorColor = Color.Transparent,
    )
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedTextField(
            value = state.hour.toString().padStart(2, '0'),
            onValueChange = { raw ->
                val h = raw.filter(Char::isDigit).take(2).toIntOrNull()
                if (h != null) state.hour = h.coerceIn(0, 23)
            },
            label = { Text("Часы") },
            textStyle = MaterialTheme.typography.headlineMedium,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            shape = shape,
            colors = fieldColors,
            modifier = Modifier.weight(1f),
        )
        Text(
            ":",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        OutlinedTextField(
            value = state.minute.toString().padStart(2, '0'),
            onValueChange = { raw ->
                val m = raw.filter(Char::isDigit).take(2).toIntOrNull()
                if (m != null) state.minute = m.coerceIn(0, 59)
            },
            label = { Text("Минуты") },
            textStyle = MaterialTheme.typography.headlineMedium,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            shape = shape,
            colors = fieldColors,
            modifier = Modifier.weight(1f),
        )
    }
}

/** Карточка поля редактора: белая страница над туманом, тонкая штриховка края. */
@Composable
private fun EditorCard(
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
    ) {
        Column(Modifier.padding(16.dp)) { content() }
    }
}

/** Печатная подпись поля. */
@Composable
private fun FieldLabel(label: String) {
    Text(
        label,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/**
 * Поле шкалы: подпись, расшифровка текущего уровня, интерактивный ряд 1–10
 * на всю ширину карточки и легенда-подсказка под ним.
 */
@Composable
private fun ScaleField(
    label: String,
    value: Int,
    onChange: (Int) -> Unit,
) {
    val clamped = value.coerceIn(1, HUNGER_MAX)
    EditorCard {
        // Подпись поля и расшифровка текущего уровня — одной парой: так видно,
        // что шкала показывает именно это состояние, а не «кружки вообще».
        FieldLabel(label)
        Spacer(Modifier.height(4.dp))
        Text(
            "$clamped — ${hungerLevelDescription(clamped)}",
            style = MaterialTheme.typography.bodySmall,
            color = hungerRampColor(clamped),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
        // Шкала на всю ширину карточки: втиснутая между циферблатом и краем,
        // она сжимала кружки так, что цифра выбранного уровня в них не читалась.
        HungerScale(value = clamped, onChange = onChange)
        Spacer(Modifier.height(6.dp))
        HungerScaleLegend(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
        )
    }
}
