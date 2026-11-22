package com.fooddiary.app.export

import com.fooddiary.app.data.EMOTION_LABELS
import com.fooddiary.app.data.EntryWithFoods
import com.fooddiary.app.data.FoodItem
import com.fooddiary.app.data.MealEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class PdfExporterTest {

    private val baseDay = 19_919

    private fun entry(
        id: Long, day: Int, time: Int = 9 * 3600, hunger: Int = 5, satiety: Int = 5,
        emotions: String = "Тревога, Радость", note: String = "Перекус.",
        foods: List<FoodItem> = listOf(
            FoodItem(entryId = id, sortOrder = 0, name = "Яблоко", quantity = "200 г"),
            FoodItem(entryId = id, sortOrder = 1, name = "Чай", quantity = ""),
        ),
    ) = EntryWithFoods(
        entry = MealEntry(
            id = id, dateEpochDay = day, timeSeconds = time,
            hungerBefore = hunger, satietyAfter = satiety, emotions = emotions, note = note,
        ),
        foods = foods,
    )

    @Test
    fun `empty list is rejected`() {
        assertThrows(IllegalStateException::class.java) { PdfExporter.prepare(emptyList()) }
        assertThrows(IllegalStateException::class.java) { PdfExporter.generate(emptyList()) }
    }

    @Test
    fun `chronological order within and across days`() {
        val blocks = PdfExporter.prepare(
            listOf(
                entry(1, baseDay + 1, time = 8 * 3600),
                entry(2, baseDay, time = 18 * 3600),
                entry(3, baseDay, time = 9 * 3600),
            ),
        )
        assertEquals(listOf(baseDay, baseDay + 1), blocks.map { it.dateEpochDay })
        assertEquals(listOf("09:00", "18:00"), blocks[0].entries.map { it.time })
        assertEquals(listOf("08:00"), blocks[1].entries.map { it.time })
    }

    @Test
    fun `scales are coerced into 1-10`() {
        val b = PdfExporter.prepare(listOf(entry(1, baseDay, hunger = 0, satiety = 11))).first()
        assertEquals(1, b.entries.first().hunger)
        assertEquals(10, b.entries.first().satiety)
    }

    @Test
    fun `emotions trimmed, empties and off-set names dropped`() {
        // «Стресс» и «эйфория» — вне закрытого набора (снят с набора / старая своя):
        // в документ попадают только названия набора, как они записаны.
        val b = PdfExporter.prepare(
            listOf(entry(1, baseDay, emotions = " Стресс ,, Радость, эйфория, ")),
        ).first()
        assertEquals(listOf("Радость"), b.entries.first().emotions)
        val none = PdfExporter.prepare(listOf(entry(2, baseDay, emotions = ", ,")))
        assertEquals(emptyList<String>(), none.first().entries.first().emotions)
    }

    @Test
    fun `emotions captioned with their emoji`() {
        // Эмодзи перед названием — как в интерфейсе; в строке остаётся и слово.
        val b = PdfExporter.prepare(listOf(entry(1, baseDay, emotions = "Радость, Тревога"))).first()
        assertEquals(listOf("Радость", "Тревога"), b.entries.first().emotions)
        val caption = com.fooddiary.app.ui.theme.EmotionPalette.captionFor("Радость")
        assertEquals("😊 Радость", caption)
        assertEquals("😊 Радость, 😰 Тревога", b.entries.first().emotions.joinToString(", ") {
            com.fooddiary.app.ui.theme.EmotionPalette.captionFor(it)
        })
    }

    @Test
    fun `foods rendered as name and dash quantity`() {
        val b = PdfExporter.prepare(listOf(entry(1, baseDay))).first()
        assertEquals(listOf("Яблоко — 200 г", "Чай"), b.entries.first().foods)
    }

    @Test
    fun `note is trimmed and planning deterministic`() {
        val a = PdfExporter.prepare(listOf(entry(1, baseDay, note = "  Хмель.  ")))
        val c = PdfExporter.prepare(listOf(entry(1, baseDay, note = "  Хмель.  ")))
        assertEquals("Хмель.", a.first().entries.first().note)
        assertEquals(a, c)
    }
}
