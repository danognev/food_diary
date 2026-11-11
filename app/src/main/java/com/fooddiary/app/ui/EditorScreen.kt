package com.fooddiary.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavHostController
import com.fooddiary.app.data.EntryWithFoods
import com.fooddiary.app.data.FoodDraft
import com.fooddiary.app.data.Repository
import com.fooddiary.app.data.SavedEntry
import com.fooddiary.app.di.Graph
import com.fooddiary.app.di.localViewModel
import com.fooddiary.app.ui.components.AddEmotionDialog
import com.fooddiary.app.ui.components.EmotionChips
import com.fooddiary.app.ui.components.FoodItemsField
import com.fooddiary.app.ui.components.FoodRowUi
import com.fooddiary.app.ui.components.HungerScale
import com.fooddiary.app.ui.components.PRESET_EMOTIONS
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Редактор записи: создание нового приёма пищи или правка существующего (pre-fill). */
class EditorViewModel(
    private val repository: Repository,
    private val nav: NavHostController,
    val entryId: Long,
    val dayEpochDay: Int,
) : ViewModel() {

    val isNew: Boolean get() = entryId <= 0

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

    val customEmotions: StateFlow<List<String>> = repository.customEmotionLabels()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _addingEmotion = MutableStateFlow(false)
    val addingEmotion: StateFlow<Boolean> = _addingEmotion.asStateFlow()

    private val _emotionDraft = MutableStateFlow("")
    val emotionDraft: StateFlow<String> = _emotionDraft.asStateFlow()

    private val _emotionError = MutableStateFlow<String?>(null)
    val emotionError: StateFlow<String?> = _emotionError.asStateFlow()

    private val _saving = MutableStateFlow(false)
    val saving: StateFlow<Boolean> = _saving.asStateFlow()

    init {
        if (isNew) {
            _loading.value = false
        } else {
            viewModelScope.launch {
                val loaded = repository.entryWithFoods(entryId)
                if (loaded == null) {
                    nav.popBackStack()
                } else {
                    prefill(loaded)
                }
                _loading.value = false
            }
        }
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
    }

    // ---------- действия ----------

    fun dismiss() {
        nav.popBackStack()
    }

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

    fun onEmotionAddRequested() {
        _emotionError.value = null
        _emotionDraft.value = ""
        _addingEmotion.value = true
    }

    fun onEmotionDraftChanged(value: String) {
        _emotionDraft.value = value
        _emotionError.value = null
    }

    fun onEmotionDialogClosed() {
        _addingEmotion.value = false
    }

    /** Подтверждение из диалога: пусто — inline-подсказка; дубликат — молча закрыть (по дизайну). */
    fun onEmotionConfirmed() {
        val draft = _emotionDraft.value
        if (draft.isBlank()) {
            _emotionError.value = "Введите название эмоции"
            return
        }
        // Пресеты — тот же case-insensitive-гарант: «Стресс» не дублирует пресет «стресс».
        if (draft.trim().lowercase(Locale.ROOT) in PRESET_EMOTIONS.map { it.lowercase(Locale.ROOT) }) {
            onEmotionDialogClosed()
            return
        }
        viewModelScope.launch {
            when (val result = repository.addCustomEmotion(draft)) {
                com.fooddiary.app.data.AddCustomEmotionResult.Blank ->
                    _emotionError.value = "Введите название эмоции"
                com.fooddiary.app.data.AddCustomEmotionResult.Duplicate ->
                    onEmotionDialogClosed()
                is com.fooddiary.app.data.AddCustomEmotionResult.Added -> {
                    onEmotionDialogClosed()
                    _emotions.value = _emotions.value + result.label
                }
            }
        }
    }

    fun save() {
        if (_saving.value) return
        _saving.value = true
        viewModelScope.launch {
            val ordered = (PRESET_EMOTIONS + customEmotions.value)
                .distinct()
                .filter { it in _emotions.value }
            repository.saveEntry(
                SavedEntry(
                    id = if (isNew) 0L else entryId,
                    dateEpochDay = dayEpochDay,
                    timeSeconds = _timeSeconds.value,
                    hungerBefore = _hunger.value,
                    satietyAfter = _satiety.value,
                    emotions = ordered,
                    note = _note.value,
                    foods = _foodRows.value.map { FoodDraft(it.name, it.quantity) },
                ),
            )
            _saving.value = false
            nav.popBackStack()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(entryId: Long, dayArg: Int, nav: NavHostController) {
    val vm: EditorViewModel = localViewModel(key = "editor-$entryId-$dayArg") { app ->
        EditorViewModel(Graph.repository(app), nav, entryId, dayArg)
    }

    val loading by vm.loading.collectAsState()
    val time by vm.timeSeconds.collectAsState()
    val hunger by vm.hunger.collectAsState()
    val satiety by vm.satiety.collectAsState()
    val emotions by vm.emotions.collectAsState()
    val note by vm.note.collectAsState()
    val foodRows by vm.foodRows.collectAsState()
    val customEmotions by vm.customEmotions.collectAsState()
    val addingEmotion by vm.addingEmotion.collectAsState()
    val emotionDraft by vm.emotionDraft.collectAsState()
    val emotionError by vm.emotionError.collectAsState()
    val saving by vm.saving.collectAsState()

    var showTimePicker by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            androidx.compose.material3.CenterAlignedTopAppBar(
                title = {
                    Text(
                        if (vm.isNew) "Новая запись" else "Редактирование",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = { vm.dismiss() }) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = "Назад")
                    }
                },
            )
        },
        bottomBar = {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
            ) {
                Button(
                    onClick = { vm.save() },
                    enabled = !saving,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(if (vm.isNew) "Сохранить запись" else "Сохранить изменения") }
            }
        },
    ) { padding ->
        if (loading) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                androidx.compose.material3.CircularProgressIndicator()
            }
        } else {
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            item {
                Section("Время приёма пищи") {
                    OutlinedCard(onClick = { showTimePicker = true }) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                timeSecondsToText(time),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Spacer(Modifier.weight(1f))
                            TextButton(onClick = { showTimePicker = true }) { Text("Изменить") }
                        }
                    }
                }
            }
            item {
                Section("Голод до еды") {
                    HungerScale(value = hunger, onChange = { vm.setHunger(it) })
                }
            }
            item {
                Section("Эмоции перед едой") {
                    EmotionChips(
                        customEmotions = customEmotions,
                        selected = emotions,
                        onToggle = { vm.toggleEmotion(it) },
                        onAddRequested = { vm.onEmotionAddRequested() },
                    )
                }
            }
            item {
                Section("Заметки") {
                    OutlinedTextField(
                        value = note,
                        onValueChange = { vm.setNote(it) },
                        placeholder = {
                            Text("Как вы себя чувствовали? Почему пошли поесть?")
                        },
                        minLines = 2,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            item {
                Section("Что вы съели") {
                    FoodItemsField(
                        rows = foodRows,
                        onNameChanged = { uid, v -> vm.renameFoodRow(uid, v) },
                        onQuantityChanged = { uid, v -> vm.setFoodQuantity(uid, v) },
                        onAddRow = { vm.addFoodRow() },
                        onRemoveRow = { vm.removeFoodRow(it) },
                    )
                }
            }
            item {
                Section("Сытость после еды") {
                    HungerScale(value = satiety, onChange = { vm.setSatiety(it) })
                }
            }
        }
        }
    }

    if (showTimePicker) {
        val tpState = rememberTimePickerState(
            initialHour = time / 3600,
            initialMinute = (time % 3600) / 60,
            is24Hour = true,
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("Время приёма пищи") },
            text = { TimePicker(state = tpState) },
            confirmButton = {
                TextButton(onClick = {
                    vm.setTime(tpState.hour * 3600 + tpState.minute * 60)
                    showTimePicker = false
                }) { Text("Ок") }
            },
            dismissButton = { TextButton(onClick = { showTimePicker = false }) { Text("Отмена") } },
        )
    }

    if (addingEmotion) {
        AddEmotionDialog(
            text = emotionDraft,
            error = emotionError,
            onTextChanged = { vm.onEmotionDraftChanged(it) },
            onConfirm = { vm.onEmotionConfirmed() },
            onDismiss = { vm.onEmotionDialogClosed() },
        )
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column {
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Medium,
        )
        Spacer(Modifier.height(8.dp))
        content()
    }
}
