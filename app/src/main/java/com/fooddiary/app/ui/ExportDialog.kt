package com.fooddiary.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

private enum class Slot { FROM, TO }

/**
 * Выбор диапазона дат для экспорта: «с» и «по» (два отдельных календаря M3).
 * При отправке границы нормализуются: если «с» позже «по» — они меняются местами.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportRangeDialog(
    defaultFromMs: Long,
    defaultToMs: Long,
    onClose: () -> Unit,
    onStartExport: (fromMs: Long, toMs: Long) -> Unit,
) {
    var fromMs by remember { mutableLongStateOf(defaultFromMs) }
    var toMs by remember { mutableLongStateOf(defaultToMs) }
    var picking by remember { mutableStateOf<Slot?>(null) }

    androidx.compose.material3.AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Экспорт в PDF") },
        text = {
            Column {
                Text(
                    "Период выгрузится одним документом.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(12.dp))
                RangeRow("С", fromMs, onPick = { picking = Slot.FROM })
                Spacer(Modifier.height(8.dp))
                RangeRow("По", toMs, onPick = { picking = Slot.TO })
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onClose()
                    val a = minOf(fromMs, toMs)
                    val b = maxOf(fromMs, toMs)
                    onStartExport(a, b)
                },
            ) { Text("Сформировать") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Отмена") } },
    )

    val slot = picking ?: return
    val dpState = rememberDatePickerState(
        initialSelectedDateMillis = if (slot == Slot.FROM) fromMs else toMs,
    )
    DatePickerDialog(
        onDismissRequest = { picking = null },
        confirmButton = {
            TextButton(
                enabled = dpState.selectedDateMillis != null,
                onClick = {
                    dpState.selectedDateMillis?.let { picked ->
                        if (slot == Slot.FROM) fromMs = picked else toMs = picked
                    }
                    picking = null
                },
            ) { Text("Ок") }
        },
        dismissButton = { TextButton(onClick = { picking = null }) { Text("Отмена") } },
    ) {
        DatePicker(state = dpState)
    }
}

@Composable
private fun RangeRow(label: String, valueMs: Long, onPick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(end = 12.dp),
        )
        FilledTonalButton(onClick = onPick, modifier = Modifier.fillMaxWidth()) {
            Text(formatDateDigits(epochDayOfUtcMidmillis(valueMs)))
        }
    }
}
