package com.fooddiary.app.ui

import com.fooddiary.app.ui.components.EmotionSlot
import com.fooddiary.app.ui.components.draggedTopLeft
import com.fooddiary.app.ui.components.gridSlots
import com.fooddiary.app.ui.components.moveIndex
import com.fooddiary.app.ui.components.restoreOrder
import com.fooddiary.app.ui.components.slotIndexAt
import com.fooddiary.app.ui.components.slotIndexUnderCenter
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Чистая геометрия перестановки карточек эмоций (см. EmotionCards): слоты
 * сетки, поиск слота под центром тащимой карточки, перестановка и отмена.
 *
 * Главный регресс, который тут держим: положение тащимой карточки считается
 * ТОЛЬКО от пальца и точки захвата. Никакого «дома», который уезжает вместе с
 * перестройкой сетки, — из-за него карточка в прошлый раз догоняла палец
 * вдвое быстрее и замирала на месте.
 */
class EmotionDragTest {

    // Три карточки в ряд, 100×60 с зазором 8: слоты A(0,0) B(108,0) C(216,0).
    private val card = IntSize(100, 60)

    private fun slots(order: List<String>, perRow: Int = 3) =
        gridSlots(order = order, cardWidth = 100, cardHeight = 60, slotsPerRow = perRow, gap = 8)

    @Test
    fun `сетка — равные колонки с зазором`() {
        val row = slots(listOf("A", "B", "C"))
        assertEquals(
            listOf(0 to 0, 108 to 0, 216 to 0),
            row.map { it.left to it.top },
        )
        assertEquals(listOf(100, 100, 100), row.map { it.width })
        assertEquals(listOf(60, 60, 60), row.map { it.height })
        assertEquals(listOf("A", "B", "C"), row.map { it.label })
    }

    @Test
    fun `строки идут ступенькой по высоте плитки`() {
        val grid = gridSlots(
            order = listOf("A", "B", "C", "A"),
            cardWidth = 100,
            cardHeight = 90,
            slotsPerRow = 3,
            gap = 8,
        )
        // Первая строка: 90 + зазор 8 → вторая начинается с 98.
        assertEquals(listOf(0, 0, 0, 98), grid.map { it.top })
        assertEquals(listOf(90, 90, 90, 90), grid.map { it.height })
    }

    @Test
    fun `пока ширина не измерена — сетки нет`() {
        // Первый кадр: на нём карточкам негде встать, и рисовать их в куче в
        // углу нельзя — иначе они «выстреливают» на место анимацией.
        assertEquals(emptyList<EmotionSlot>(), gridSlots(listOf("A", "B"), 0, 60, 3, 8))
        assertEquals(emptyList<EmotionSlot>(), gridSlots(emptyList(), 100, 60, 3, 8))
    }

    @Test
    fun `две колонки — четвёртая карточка уходит на вторую строку`() {
        val grid = slots(listOf("A", "B", "C", "A"), perRow = 2)
        assertEquals(listOf(0, 108, 0, 108), grid.map { it.left })
        assertEquals(listOf(0, 0, 68, 68), grid.map { it.top })
    }

    @Test
    fun `центр над соседним слотом — перестановка к нему`() {
        // Карточку A тащим так, что её центр встал в центр слота B.
        val over = slotIndexUnderCenter(
            slots = slots(listOf("A", "B", "C")),
            topLeft = IntOffset(108, 0),
            size = card,
        )
        assertEquals(1, over)
    }

    @Test
    fun `центр вне карточек — цели нет`() {
        val over = slotIndexUnderCenter(
            slots = slots(listOf("A", "B", "C")),
            topLeft = IntOffset(0, -200),
            size = card,
        )
        assertEquals(-1, over)
    }

    @Test
    fun `тащимая держится под пальцем, независимо от перестройки сетки`() {
        // Взяли карточку за (20;10) на палец (50;30) — левый верх уехал на (30;20).
        val topLeft = draggedTopLeft(pointer = Offset(50f, 30f), grab = Offset(20f, 10f))
        assertEquals(IntOffset(30, 20), topLeft)
        // Порядок поменялся, палец тот же — карточка всё там же: положение не
        // зависит от слотов.
        val order = mutableListOf("A", "B", "C")
        moveIndex(order, 0, 1)
        assertEquals(
            topLeft,
            draggedTopLeft(pointer = Offset(50f, 30f), grab = Offset(20f, 10f)),
        )
    }

    @Test
    fun `перестановка сдвигает соседей в дырку`() {
        val order = mutableListOf("A", "B", "C")
        moveIndex(order, from = 0, to = 1)
        assertEquals(listOf("B", "A", "C"), order)
        moveIndex(order, from = 1, to = 2)
        assertEquals(listOf("B", "C", "A"), order)
        moveIndex(order, from = 2, to = 0)
        assertEquals(listOf("A", "B", "C"), order)
    }

    @Test
    fun `перестановка на себя и на несуществующий слот — без эффекта`() {
        val order = mutableListOf("A", "B", "C")
        moveIndex(order, from = 1, to = 1)
        moveIndex(order, from = 1, to = 9)
        moveIndex(order, from = -1, to = 1)
        assertEquals(listOf("A", "B", "C"), order)
    }

    @Test
    fun `отмена жеста возвращает порядок с захвата`() {
        val order = mutableListOf("A", "B", "C")
        val snapshot = order.toList()
        moveIndex(order, from = 0, to = 2)
        assertEquals(listOf("B", "C", "A"), order)
        restoreOrder(order, snapshot)
        assertEquals(listOf("A", "B", "C"), order)
    }

    @Test
    fun `пустой снимок порядка ничего не ломает`() {
        val order = mutableListOf("A", "B")
        restoreOrder(order, emptyList())
        assertEquals(listOf("A", "B"), order)
    }

    @Test
    fun `slotIndexAt различает строки`() {
        val grid: List<EmotionSlot> = slots(listOf("A", "B", "C", "A"), perRow = 2)
        assertEquals(0, slotIndexAt(grid, 10, 10))
        assertEquals(1, slotIndexAt(grid, 150, 10))
        assertEquals(2, slotIndexAt(grid, 10, 80))
        assertEquals(-1, slotIndexAt(grid, 400, 80))
    }
}
