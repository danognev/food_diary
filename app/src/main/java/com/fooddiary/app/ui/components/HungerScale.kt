package com.fooddiary.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fooddiary.app.ui.theme.GolosText
import com.fooddiary.app.ui.theme.HUNGER_MAX
import com.fooddiary.app.ui.theme.hungerRampColor

private val SelectedSize = 34.dp

// Цифра в кружке: высота строки равна кеглю и обрезана по гифу — иначе
// длинная строка Golos сдвигает глифы цифр ниже геометрического центра.
private fun digitStyle(size: androidx.compose.ui.unit.TextUnit) = TextStyle(
    fontFamily = GolosText,
    fontSize = size,
    lineHeight = size,
    lineHeightStyle = LineHeightStyle(
        alignment = LineHeightStyle.Alignment.Center,
        trim = LineHeightStyle.Trim.Both,
    ),
    fontWeight = FontWeight.Bold,
    color = Color.White,
    textAlign = TextAlign.Center,
)

/**
 * ЕДИНОЕ представление шкалы 1–10 во всём приложении.
 *
 * Цвет выбранного — фиксированный термоскоп: красный на краях,
 * зелёный в центре (5–6). Инварианта пользователя, не зависит от темы.
 * Если передан [onChange] — шкала интерактивна (редактор): 10 кружков,
 * выбранный — крупный цветной с цифрой. Без [onChange] — читательский
 * вид (страница дня): только один циферблат с дугой уровня.
 */
@Composable
fun HungerScale(
    value: Int,
    modifier: Modifier = Modifier,
    onChange: ((Int) -> Unit)? = null,
) {
    val clamped = value.coerceIn(1, HUNGER_MAX)

    if (onChange == null) {
        // Читательский вид: циферблат с дугой цвета фиксированной шкалы.
        ThermoscopeDial(
            value = clamped,
            modifier = modifier,
            dialSize = SelectedSize,
        )
        return
    }

    val emptyColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)

    // Ширина кружка считается от ширины карточки, а не от ширины ряда:
    // с учётом межатмосферных зазоров ряд влезает целиком и на узких
    // телефонах. Раньше здесь стоял горизонтальный скролл — на практике он
    // просто обрезал десятый кружок по правому краю карточки.
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val gap = 2.dp
        val cell = minOf(SelectedSize, (maxWidth - gap * (HUNGER_MAX - 1)) / HUNGER_MAX)
        val dotSize = cell * 0.67f
        val selectedDot = cell * 0.92f
        val digit = (selectedDot.value * 0.48f).sp
        Row(
            Modifier
                .fillMaxWidth()
                .height(cell + 4.dp),
            horizontalArrangement = Arrangement.spacedBy(gap, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            repeat(HUNGER_MAX) { index ->
                val v = index + 1
                val selected = v == clamped
                // Выбранный кружок слегка «дышит», подчёркивая текущий выбор.
                val pulse by animateFloatAsState(
                    targetValue = if (selected) 1.12f else 1f,
                    animationSpec = spring(dampingRatio = 0.55f),
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(cell)
                        .padding(1.dp)
                        .scale(pulse)
                        .semantics { contentDescription = "Уровень $v" }
                        .clickable { onChange.invoke(v) },
                ) {
                    if (selected) {
                        Box(
                            Modifier
                                .size(selectedDot)
                                .clip(CircleShape)
                                .background(hungerRampColor(v)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                v.toString(),
                                style = digitStyle(digit),
                            )
                        }
                    } else {
                        Box(
                            Modifier
                                .size(dotSize)
                                .clip(CircleShape)
                                .background(emptyColor),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Подсказка под интерактивной шкалой: где голод, где комфорт, где переедание.
 * Ключевые слова окрашены цветом своего уровня из фиксированной шкалы,
 * поэтому легенда объясняет и кружки, и их цвета одним рядом.
 */
@Composable
fun HungerScaleLegend(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.semantics {
            contentDescription = "1 — сильный голод, 5–6 — комфорт, 10 — переедание"
        },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LevelHint("1", "голод", 1)
        Spacer(Modifier.width(6.dp))
        Text("·", color = MaterialTheme.colorScheme.outline, style = MaterialTheme.typography.labelSmall)
        Spacer(Modifier.width(6.dp))
        LevelHint("5–6", "комфорт", 5)
        Spacer(Modifier.width(6.dp))
        Text("·", color = MaterialTheme.colorScheme.outline, style = MaterialTheme.typography.labelSmall)
        Spacer(Modifier.width(6.dp))
        LevelHint("10", "переедание", 10)
    }
}

@Composable
private fun LevelHint(level: String, word: String, rampLevel: Int) {
    val color = hungerRampColor(rampLevel)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color),
        )
        Spacer(Modifier.width(4.dp))
        Text(
            "$level $word",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
