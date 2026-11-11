package com.fooddiary.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Строка списка «съедено» в редакторе (унид — устойчивый идентификатор строки). */
data class FoodRowUi(
    val uid: Int,
    val name: String,
    val quantity: String,
)

/**
 * Список «название + количество»: добавление/удаление строк.
 * Количество — свободный текст («200 г», «2 шт»): парсинг/валидация единиц НЕ выполняется.
 */
@Composable
fun FoodItemsField(
    rows: List<FoodRowUi>,
    modifier: Modifier = Modifier,
    onNameChanged: (uid: Int, value: String) -> Unit,
    onQuantityChanged: (uid: Int, value: String) -> Unit,
    onAddRow: () -> Unit,
    onRemoveRow: (uid: Int) -> Unit,
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (rows.isEmpty()) {
            Text(
                text = "Пока пусто — добавьте хотя бы один пункт.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        rows.forEach { row ->
            FoodRow(
                row = row,
                onNameChanged = { onNameChanged(row.uid, it) },
                onQuantityChanged = { onQuantityChanged(row.uid, it) },
                onRemove = { onRemoveRow(row.uid) },
            )
        }
        AssistChip(
            onClick = onAddRow,
            label = { Text("Добавить блюдо") },
            leadingIcon = { Icon(Icons.Rounded.Add, contentDescription = null) },
        )
    }
}

@Composable
private fun FoodRow(
    row: FoodRowUi,
    onNameChanged: (String) -> Unit,
    onQuantityChanged: (String) -> Unit,
    onRemove: () -> Unit,
) {
    Row(verticalAlignment = Alignment.Top) {
        OutlinedTextField(
            value = row.name,
            onValueChange = onNameChanged,
            label = { Text("Название") },
            placeholder = { Text("Яблоко") },
            singleLine = true,
            modifier = Modifier.weight(1f),
        )
        OutlinedTextField(
            value = row.quantity,
            onValueChange = onQuantityChanged,
            label = { Text("Кол-во") },
            placeholder = { Text("200 г") },
            singleLine = true,
            modifier = Modifier
                .weight(0f)
                .width(110.dp)
                .padding(start = 8.dp),
        )
        IconButton(onClick = onRemove) {
            Icon(
                Icons.Rounded.Delete,
                contentDescription = "Убрать строку",
                tint = MaterialTheme.colorScheme.error,
            )
        }
    }
}
