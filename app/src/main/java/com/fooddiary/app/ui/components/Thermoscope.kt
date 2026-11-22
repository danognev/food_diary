package com.fooddiary.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fooddiary.app.ui.theme.HUNGER_MAX
import com.fooddiary.app.ui.theme.hungerRampColor
import com.fooddiary.app.ui.theme.numStyle

/**
 * Термоскоп-циферблат: кольцо-трек и дуга значения цвета из фиксированной
 * шкалы 1–10 (красные края, зелёная середина — инварианта пользователя),
 * цифра уровня в центре. Дуга дорастает при смене значения.
 */
@Composable
fun ThermoscopeDial(
    value: Int,
    modifier: Modifier = Modifier,
    dialSize: Dp = 38.dp,
    label: String = "",
) {
    val clamped = value.coerceIn(1, HUNGER_MAX)
    val color = hungerRampColor(clamped)
    val track = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    val ink = MaterialTheme.colorScheme.onSurface
    val sweep by animateFloatAsState(
        targetValue = clamped.toFloat() / HUNGER_MAX,
        animationSpec = tween(durationMillis = 550, easing = androidx.compose.animation.core.EaseOutCubic),
        label = "dial-sweep",
    )
    Box(
        modifier = modifier
            .size(dialSize)
            .semantics { contentDescription = "$label $clamped из $HUNGER_MAX" },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = dialSize.toPx() * 0.11f
            val inset = stroke / 2f
            val arcSize = Size(dialSize.toPx() - stroke, dialSize.toPx() - stroke)
            // Трек — полное кольцо, поверх — дуга значения от полуночи по часовой.
            drawArc(
                color = track,
                startAngle = -90f, sweepAngle = 360f, useCenter = false,
                topLeft = Offset(inset, inset), size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
            drawArc(
                color = color,
                startAngle = -90f, sweepAngle = 360f * sweep, useCenter = false,
                topLeft = Offset(inset, inset), size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
        }
        Text(
            clamped.toString(),
            style = numStyle((dialSize.value * 0.42f).sp, FontWeight.Medium),
            color = ink,
        )
    }
}
