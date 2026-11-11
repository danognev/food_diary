package com.fooddiary.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

private val DotSize = 22.dp
private val DotGap = 2.dp

/**
 * ЕДИНОЕ представление шкалы 1–9 во всём приложении:
 * 9 кружков, заполненные до [value], подпись «Голоден (1) … Сытый (9)».
 *
 * Если передать [onChange] — шкала интерактивна (редактор), иначе читательская (таймлайн).
 * Значение всегда нормализуется в пределы 1..9.
 */
@Composable
fun HungerScale(
    value: Int,
    modifier: Modifier = Modifier,
    onChange: ((Int) -> Unit)? = null,
) {
    val clamped = value.coerceIn(1, 9)
    val filledColor = MaterialTheme.colorScheme.primary
    val emptyColor = MaterialTheme.colorScheme.outlineVariant

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(Modifier.weight(1f))
        repeat(9) { index ->
            val v = index + 1
            val filled = v <= clamped
            var dotModifier: Modifier = Modifier
                .size(DotSize)
                .padding(DotGap)
                .clip(CircleShape)
                .background(if (filled) filledColor else emptyColor)
                .semantics { contentDescription = "Уровень $v" }
            if (onChange != null) {
                dotModifier = dotModifier.clickable { onChange.invoke(v) }
            }
            Box(dotModifier)
        }
        Spacer(Modifier.weight(1f))
    }

    Text(
        text = "Голоден (1) … Сытый (9)",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth(),
    )
}
