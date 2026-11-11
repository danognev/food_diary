package com.fooddiary.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow

/** Набор эмоций из ТЗ (порядок важен — это порядок хранения в записи). */
val PRESET_EMOTIONS: List<String> = listOf(
    "стресс",
    "усталость",
    "радость",
    "скука",
    "злость",
    "грусть",
    "тревога",
)

/**
 * Множественный выбор эмоций: пресеты ∪ свои.
 * Последняя строка — чип добавления своей эмоции.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EmotionChips(
    customEmotions: List<String>,
    selected: Set<String>,
    modifier: Modifier = Modifier,
    onToggle: (String) -> Unit,
    onAddRequested: () -> Unit,
) {
    val all = PRESET_EMOTIONS + customEmotions.distinct()
    Column(modifier = modifier.fillMaxWidth()) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            all.forEach { emotion ->
                FilterChip(
                    selected = emotion in selected,
                    onClick = { onToggle(emotion) },
                    label = { Text(emotion) },
                    leadingIcon = if (emotion in selected) {
                        { Icon(Icons.Rounded.Check, contentDescription = null) }
                    } else {
                        null
                    },
                )
            }
            FilterChip(
                selected = false,
                onClick = onAddRequested,
                label = { Text("Своя эмоция…") },
                leadingIcon = { Icon(Icons.Rounded.Add, contentDescription = null) },
            )
        }
    }
}

/**
 * Диалог добавления своей эмоции.
 * Пустая строка — чип НЕ сохраняется, показывается inline-подсказка.
 * Повтор (без учёта регистра) — молча закрываем (результат обработан вызывающим).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddEmotionDialog(
    text: String,
    error: String?,
    onTextChanged: (String) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    var busy by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Своя эмоция") },
        text = {
            Column {
                OutlinedTextField(
                    value = text,
                    onValueChange = { if (!busy) onTextChanged(it) },
                    label = { Text("Например: обида") },
                    isError = error != null,
                    supportingText = {
                        if (error != null) {
                            Text(error!!)
                        } else {
                            Text("Будет доступна среди других чипов навсегда.")
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (busy) return@TextButton
                    if (text.isBlank()) {
                        onConfirm()
                        return@TextButton
                    }
                    busy = true
                    onConfirm()
                },
            ) { Text("Добавить") }
        },
        dismissButton = {
            OutlinedButton(onClick = { if (!busy) onDismiss() }) { Text("Отмена") }
        },
    )
}
