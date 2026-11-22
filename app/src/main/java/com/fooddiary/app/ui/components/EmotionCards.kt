package com.fooddiary.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.fooddiary.app.ui.theme.EMOTION_SIGNS
import com.fooddiary.app.ui.theme.EmotionPalette
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Знак эмоции — тематический символ (эмодзи) вместо прежнего «погодного»
 * знака. Цвет не перекрашивает эмодзи: он несёт подпись, как и раньше.
 */
@Composable
fun EmotionMark(
    label: String,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
) {
    Text(
        EmotionPalette.emojiFor(label),
        fontSize = size.value.sp,
        lineHeight = (size.value + 4f).sp,
        modifier = modifier,
    )
}

/**
 * Набор эмоций по умолчанию — закрытый «цветок эмоций». Порядок = порядок
 * лепестков на картинке. Итоговый порядок задаёт [orderedEmotionLabels]:
 * сохранённый пользователем поверх этого списка.
 */
val PRESET_EMOTIONS: List<String> = EMOTION_SIGNS.keys.toList()

/**
 * Порядок карточек: сохранённый [layout] поверх порядка по умолчанию.
 * Названия, которых уже нет в наборе (старые свои эмоции, удалённые при
 * переходе на «цветок»), игнорируются; новые дописываются в конец.
 * Сравнение регистронезависимое.
 */
fun orderedEmotionLabels(
    presets: List<String> = PRESET_EMOTIONS,
    layout: List<String> = emptyList(),
): List<String> {
    if (layout.isEmpty()) return presets
    val byLabel = presets.associateBy { it.lowercase() }
    val picked = layout.mapNotNull { byLabel[it.lowercase()] }
    return (picked + presets).distinctBy { it.lowercase() }
}

/* ------------------------------------------------------------------------
 * Геометрия перестановки. Вся математика здесь честная и без Compose — её
 * проверяет EmotionDragTest; ломался всегда Compose-слой, поэтому он тонкий.
 * --------------------------------------------------------------------- */

/**
 * Слот карточки [label] в координатах сетки. Высота у всех слотов одна
 * ([height]) — плитки ровные, как в шторке быстрых настроек, и новое место
 * карточки известно ДО раскладки: только поэтому сосед может в него въехать
 * плавно, а не прыжком.
 */
data class EmotionSlot(
    val label: String,
    val index: Int,
    val left: Int,
    val top: Int,
    val width: Int,
    val height: Int,
)

/**
 * Раскладка [order] в сетку: [slotsPerRow] колонок шириной [cardWidth] и
 * высотой [cardHeight], зазор [gap]. Один проход по списку, без измерения
 * карточек.
 *
 * Пока ширина карточки не измерена ([cardWidth] = 0), сетки ещё нет: на этом
 * кадре рисовать нечего, и оставлять карточки в куче у левого края нельзя —
 * на следующем кадре они «выстрелили» бы на места анимацией.
 */
fun gridSlots(
    order: List<String>,
    cardWidth: Int,
    cardHeight: Int,
    slotsPerRow: Int,
    gap: Int,
): List<EmotionSlot> {
    if (cardWidth <= 0 || cardHeight <= 0 || order.isEmpty()) return emptyList()
    val perRow = slotsPerRow.coerceAtLeast(1)
    return order.mapIndexed { index, label ->
        EmotionSlot(
            label = label,
            index = index,
            left = index % perRow * (cardWidth + gap),
            top = index / perRow * (cardHeight + gap),
            width = cardWidth,
            height = cardHeight,
        )
    }
}

/** Индекс слота, в котором стоит точка (x; y), или -1 — мимо сетки. */
fun slotIndexAt(
    slots: List<EmotionSlot>,
    x: Int,
    y: Int,
): Int = slots.indexOfFirst { s ->
    x >= s.left && x < s.left + s.width && y >= s.top && y < s.top + s.height
}

/** Над каким слотом висит ЦЕНТР тащимой карточки; -1 — над пустотой. */
fun slotIndexUnderCenter(
    slots: List<EmotionSlot>,
    topLeft: IntOffset,
    size: IntSize,
): Int = slotIndexAt(slots, topLeft.x + size.width / 2, topLeft.y + size.height / 2)

/**
 * Левый верхний угол тащимой карточки: точка захвата ([grab] — палец
 * относительно угла карточки) держится под пальцем [pointer]. Обе точки — в
 * координатах сетки, поэтому «дом» тащимой не нужен: карточка не догоняет
 * палец вдвое быстрее, как это было, когда её везли от прежнего места.
 */
fun draggedTopLeft(
    pointer: Offset,
    grab: Offset,
): IntOffset = IntOffset(
    (pointer.x - grab.x).roundToInt(),
    (pointer.y - grab.y).roundToInt(),
)

/** Ставит карточку с [from] на место [to] (remove + insert), соседи сдвигаются. */
fun moveIndex(
    order: MutableList<String>,
    from: Int,
    to: Int,
) {
    if (from < 0 || to < 0 || from >= order.size || to >= order.size || from == to) return
    order.add(to, order.removeAt(from))
}

/** Отмена жеста: вернуть [order] к снимку [original], сделанному на захвате. */
fun restoreOrder(
    order: MutableList<String>,
    original: List<String>,
) {
    if (original.isEmpty() || order == original) return
    order.clear()
    order.addAll(original)
}

/** Позиция между [from] и [to] по прогрессу [fraction] — на ней ездят карточки. */
private fun lerpPos(
    from: IntOffset,
    to: IntOffset,
    fraction: Float,
): IntOffset = IntOffset(
    (from.x + (to.x - from.x) * fraction).roundToInt(),
    (from.y + (to.y - from.y) * fraction).roundToInt(),
)

/** Форма карточки и её дыры. */
private val CardShape = RoundedCornerShape(10.dp)

/**
 * Минимальная высота плитки: эмодзи 18sp + подпись в две строки по 16sp +
 * отступы. Дальше сетка берёт измеренную высоту, если она оказалась больше
 * (крупный шрифт в настройках системы), поэтому подпись не обрезается.
 */
private val CardMinHeight = 78.dp

/** Сосед переезжает в освободившийся слот за ~180 мс, как в шторке Android. */
private val SlideSpec = tween<Float>(durationMillis = 180, easing = FastOutSlowInEasing)

/** Живые данные сетки для блока жеста: pointerInput живёт дольше recompose. */
private class DragGeometry {
    var slots: List<EmotionSlot> = emptyList()
    var cardSize: IntSize = IntSize.Zero
}

/**
 * Множественный выбор эмоций карточками-лепестками: название печатается своим
 * цветом, как подпись лепестка на картинке. Порядок приходит снаружи уже
 * готовым ([presets] — результат [orderedEmotionLabels]).
 *
 * [editMode] (карандаш) вид карточек НЕ меняет: те же слоты, тот же ряд.
 * Меняется поведение — карточки перестанавливаются долгим нажатием с
 * перетаскиванием, как плитки в шторке быстрых настроек Android: тащимая
 * поднимается над сеткой с цветным ореолом, на её месте остаётся дыра, а
 * соседи въезжают в эту дыру. Дыра встаёт под ЦЕНТР тащимой, поэтому порядок
 * меняется ровно тогда, когда карточка нависла над чужим местом. Отпустили —
 * карточка доезжает до дыры и становится обычной; порядок уходит в
 * [onLayoutChange], применяется галочкой. Отменённый жест возвращает прежний
 * порядок. [onDragActive] сообщает экрану, что карточка в руке: на это время
 * страницу надо перестать прокручивать, иначе вертикальный жест уйдёт в
 * скролл и дыра не поедет за центром карточки.
 */
@Composable
fun EmotionCards(
    selected: Set<String>,
    modifier: Modifier = Modifier,
    presets: List<String> = PRESET_EMOTIONS,
    editMode: Boolean = false,
    onToggle: (String) -> Unit = {},
    onLayoutChange: (List<String>) -> Unit = {},
    onDragActive: (Boolean) -> Unit = {},
) {
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    // Порядок правим БЕЗ пересоздания списка по смене editMode: с
    // remember(editMode) на входе в правку улетали все modifier-цепочки
    // карточек, и pointerInput для перетаскивания не прикреплялся.
    val order: SnapshotStateList<String> = remember(presets) { presets.toMutableStateList() }

    var widthPx by remember { mutableStateOf(0) }
    var measuredHeightPx by remember { mutableStateOf(0) }

    // Колонки равной ширины: иначе карточка с длинным названием шире соседних,
    // и сетка «гуляет» при перестановке. На узких окнах (маленький телефон
    // ~320dp, мультиокно) три колонки не дают месту — названия вроде
    // «вдохновение» рвутся по букве; там две колонки.
    val gap = 8.dp
    val gapPx = with(density) { gap.roundToPx() }
    val narrowPx = with(density) { 380.dp.roundToPx() }
    val slotsPerRow = if (widthPx in 1 until narrowPx) 2 else 3
    val cardWidthPx = if (widthPx > 0) (widthPx - gapPx * (slotsPerRow - 1)) / slotsPerRow else 0
    val cardWidthDp = with(density) { cardWidthPx.toDp() }
    val cardHeightPx = max(with(density) { CardMinHeight.roundToPx() }, measuredHeightPx)
    val cardHeightDp = with(density) { cardHeightPx.toDp() }

    val slots = gridSlots(order, cardWidthPx, cardHeightPx, slotsPerRow, gapPx)
    val gridHeightPx = slots.maxOfOrNull { it.top + it.height } ?: 0

    /* ---------------- жест ---------------- */

    // Жест читаёт живые слоты: pointerInput не перезапускается на каждую
    // перестановку, и захваченный список слотов устарел бы на первой же.
    val geometry = remember { DragGeometry() }
    geometry.slots = slots
    geometry.cardSize = IntSize(cardWidthPx, cardHeightPx)

    var dragLabel by remember { mutableStateOf<String?>(null) }
    /** Палец относительно угла карточки в момент подъёма. */
    var dragGrab by remember { mutableStateOf(Offset.Zero) }
    var dragPointer by remember { mutableStateOf(Offset.Zero) }
    var dragOriginal by remember { mutableStateOf<List<String>>(emptyList()) }
    // Отпускание: тащимая доезжает от пальца до своей дыры.
    var landing by remember { mutableStateOf(false) }
    var floatFrom by remember { mutableStateOf(IntOffset.Zero) }
    var floatTo by remember { mutableStateOf(IntOffset.Zero) }
    val floatProgress = remember { Animatable(1f) }
    var settle by remember { mutableStateOf<Job?>(null) }

    // Пока палец держат — карточка ровно под пальцем; после отпускания —
    // едет из последней точки пальца в слот.
    val floatPos = if (landing) {
        lerpPos(floatFrom, floatTo, floatProgress.value)
    } else {
        draggedTopLeft(dragPointer, dragGrab)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .onSizeChanged { widthPx = it.width },
    ) {
        if (editMode) {
            Text(
                "Удерживайте карточку и перетащите, чтобы изменить порядок.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }

        // Одна раскладка на оба режима: карточки лежат в контейнере в (0,0) и
        // уезжаются смещением в свой слот. Слот каждой известен заранее —
        // поэтому соседа можно везти на новое место плавно, а не показывать
        // ему прыжок.
        Box(
            Modifier
                .fillMaxWidth()
                .height(with(density) { gridHeightPx.toDp() })
                .pointerInput(editMode) {
                    if (!editMode) return@pointerInput
                    detectDragGesturesAfterLongPress(
                        onDragStart = { down ->
                            val index = slotIndexAt(
                                geometry.slots,
                                down.x.roundToInt(),
                                down.y.roundToInt(),
                            )
                            if (index < 0) return@detectDragGesturesAfterLongPress
                            settle?.cancel()
                            settle = null
                            landing = false
                            val slot = geometry.slots[index]
                            dragLabel = slot.label
                            dragGrab = Offset(down.x - slot.left, down.y - slot.top)
                            dragPointer = down
                            dragOriginal = order.toList()
                            onDragActive(true)
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            val label = dragLabel ?: return@detectDragGesturesAfterLongPress
                            dragPointer = change.position
                            // Перестройка по центру тащимой: дыра встаёт под
                            // карточку, соседи въезжают в эту дыру.
                            val over = slotIndexUnderCenter(
                                geometry.slots,
                                draggedTopLeft(change.position, dragGrab),
                                geometry.cardSize,
                            )
                            if (over >= 0) moveIndex(order, order.indexOf(label), over)
                        },
                        onDragEnd = {
                            val label = dragLabel ?: return@detectDragGesturesAfterLongPress
                            onLayoutChange(order.toList())
                            floatFrom = draggedTopLeft(dragPointer, dragGrab)
                            floatTo = geometry.slots
                                .getOrNull(order.indexOf(label))
                                ?.let { IntOffset(it.left, it.top) }
                                ?: floatFrom
                            landing = true
                            settle = scope.launch {
                                floatProgress.snapTo(0f)
                                floatProgress.animateTo(1f, SlideSpec)
                                if (dragLabel == label) dragLabel = null
                                landing = false
                                onDragActive(false)
                            }
                        },
                        onDragCancel = {
                            settle?.cancel()
                            settle = null
                            restoreOrder(order, dragOriginal)
                            dragLabel = null
                            landing = false
                            onDragActive(false)
                        },
                    )
                },
        ) {
            // Идём по слотам, а не по порядку: их ровно по одному на карточку,
            // и пока ширина не измерена (первый кадр) сетки ещё нет — рисовать
            // нечего. Возврат из середины key {} сломал бы баланс групп.
            slots.forEach { slot ->
                key(slot.label) {
                    val label = slot.label
                    // Сосед не прыгает на новое место, а доезжает до него:
                    // смещение от прежнего слота гасится до нуля.
                    val progress = remember { Animatable(1f) }
                    var from by remember { mutableStateOf(IntOffset(slot.left, slot.top)) }
                    var to by remember { mutableStateOf(IntOffset(slot.left, slot.top)) }
                    LaunchedEffect(slot.left, slot.top) {
                        val target = IntOffset(slot.left, slot.top)
                        val here = lerpPos(from, to, progress.value)
                        if (here == target) {
                            from = target
                            to = target
                            progress.snapTo(1f)
                            return@LaunchedEffect
                        }
                        from = here
                        to = target
                        progress.snapTo(0f)
                        progress.animateTo(1f, SlideSpec)
                    }
                    val placed = Modifier.offset { lerpPos(from, to, progress.value) }
                    if (label == dragLabel) {
                        // Дыра остаётся в сетке под тащимой: по ней видно, куда
                        // карточка встанет, и по ней же жест находит цель.
                        EmotionCardHole(
                            color = EmotionPalette.colorFor(label),
                            modifier = placed
                                .testTag("emotion-card-$label")
                                .width(cardWidthDp)
                                .height(cardHeightDp),
                        )
                    } else {
                        EmotionCardFace(
                            label = label,
                            selected = label in selected,
                            lifted = false,
                            modifier = placed
                                .testTag("emotion-card-$label")
                                .width(cardWidthDp)
                                .heightIn(min = cardHeightDp)
                                .onSizeChanged {
                                    if (it.width > 0 && it.height > 0) {
                                        measuredHeightPx = max(measuredHeightPx, it.height)
                                    }
                                }
                                .then(
                                    if (editMode) Modifier
                                    else Modifier.clickable { onToggle(label) },
                                ),
                        )
                    }
                }
            }

            // Тащимая поверх сетки: ореол цветом эмоции и лёгкое увеличение.
            // Своя метка, чтобы узел под пальцем (дыра) не менял координаты.
            dragLabel?.let { label ->
                val color = EmotionPalette.colorFor(label)
                EmotionCardFace(
                    label = label,
                    selected = label in selected,
                    lifted = true,
                    modifier = Modifier
                        .zIndex(1f)
                        .offset { floatPos }
                        .width(cardWidthDp)
                        .height(cardHeightDp)
                        .scale(1.04f)
                        .testTag("emotion-dragging")
                        .shadow(
                            elevation = 16.dp,
                            shape = CardShape,
                            clip = false,
                            ambientColor = color,
                            spotColor = color,
                        ),
                )
            }
        }
    }
}

/**
 * Карточка-лепесток: эмодзи над названием, название своим цветом; выбранное —
 * ещё и с подложкой того же тона, чтобы выбор читался без галочки.
 * Ветка Column + maxLines=2: с одной строкой «брезгливость» и «разочарование»
 * обрезались многоточием.
 */
@Composable
private fun EmotionCardFace(
    label: String,
    selected: Boolean,
    lifted: Boolean,
    modifier: Modifier = Modifier,
) {
    val color = EmotionPalette.colorFor(label)
    Column(
        modifier
            .clip(CardShape)
            // Тащимая не должна просвечивать сеткой насквозь.
            .then(if (lifted) Modifier.background(MaterialTheme.colorScheme.surface) else Modifier)
            .background(
                when {
                    lifted -> color.copy(alpha = 0.22f)
                    selected -> color.copy(alpha = 0.14f)
                    else -> Color.Transparent
                },
            )
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        EmotionMark(label, size = 18.dp)
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = color,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Дыра от тащимой карточки: тонкий контур тем же цветом — куда карточка встанет. */
@Composable
private fun EmotionCardHole(
    color: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .clip(CardShape)
            .background(color.copy(alpha = 0.10f))
            .border(1.dp, color.copy(alpha = 0.35f), CardShape),
    )
}

/**
 * Заголовок карточки «Эмоции» с переключателем правки: карандаш ↔ галочка.
 * Кнопка маленькая (28dp, знак 16dp) — не перетягивает внимание на себя.
 */
@Composable
fun EmotionCardHeader(
    editMode: Boolean,
    onToggleEdit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            if (editMode) "Порядок карточек" else "Эмоции перед едой",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        IconButton(
            onClick = onToggleEdit,
            modifier = Modifier.size(28.dp),
        ) {
            if (editMode) {
                Icon(
                    Icons.Rounded.Check,
                    contentDescription = "Применить изменения",
                    modifier = Modifier.size(16.dp),
                )
            } else {
                Icon(
                    Icons.Rounded.Edit,
                    contentDescription = "Изменить порядок карточек",
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}
