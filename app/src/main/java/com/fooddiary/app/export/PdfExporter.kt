package com.fooddiary.app.export

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.StaticLayout
import android.text.TextPaint
import com.fooddiary.app.data.EntryWithFoods
import java.io.ByteArrayOutputStream
import java.io.IOException

/**
 * Чистая функция: записи за период → байты PDF (A4, портрет).
 * Никакого доступа к UI/контексту — доставку (SAF/share) делает вызывающий.
 *
 * Структура документа повторяет экран:
 * шапка с периодом → блок на каждый день → внутри: время, шкалы как 9 значков,
 * эмоции, заметки (с переносом), продукты «название — количество» → номер страницы внизу.
 *
 * Логика планирования ([prepare]) отделена от рисования и покрыта юнит-тестами.
 */
object PdfExporter {

    /** Блок одного дня в документе. */
    data class DayBlock(
        val dateEpochDay: Int,
        val entries: List<EntryBlock>,
    )

    /** Один приём пищи в документе (все поля уже приведены к канону). */
    data class EntryBlock(
        val time: String,
        val hunger: Int,
        val satiety: Int,
        val emotions: List<String>,
        val note: String,
        val foods: List<String>,
    )

    /**
     * Планирование документа: сортировка, группировка по дням, нормализация шкал,
     * разбор эмоций и оформление строк «продукт — количество». Чисто и детерминировано.
     */
    fun prepare(entries: List<EntryWithFoods>): List<DayBlock> {
        if (entries.isEmpty()) throw IllegalStateException("Нет записей для экспорта")
        val sorted = entries.sortedWith(
            compareBy(
                { it.entry.dateEpochDay },
                { it.entry.timeSeconds },
                { it.entry.id },
            ),
        )
        return sorted.groupBy { it.entry.dateEpochDay }.values.map { dayEntries ->
            DayBlock(
                dateEpochDay = dayEntries.first().entry.dateEpochDay,
                entries = dayEntries.map { item ->
                    val e = item.entry
                    EntryBlock(
                        time = com.fooddiary.app.ui.timeSecondsToText(e.timeSeconds),
                        hunger = e.hungerBefore.coerceIn(1, 9),
                        satiety = e.satietyAfter.coerceIn(1, 9),
                        emotions = e.emotions.split(',').map { it.trim() }.filter { it.isNotEmpty() },
                        note = e.note.trim(),
                        foods = item.foods.map { f ->
                            if (f.quantity.isBlank()) f.name else "${f.name} — ${f.quantity}"
                        },
                    )
                },
            )
        }
    }

    private const val PAGE_W = 595.28f
    private const val PAGE_H = 841.89f
    private const val MARGIN = 42f
    private const val FOOTER_Y = 820f

    private val INK by lazy { Color.rgb(33, 33, 33) }
    private val MUTED by lazy { Color.rgb(112, 112, 112) }
    private val ACCENT by lazy { Color.rgb(46, 125, 70) }
    private val HAIRLINE by lazy { Color.rgb(200, 200, 200) }

    fun generate(entries: List<EntryWithFoods>): ByteArray =
        render(prepare(entries))

    private fun render(blocks: List<DayBlock>): ByteArray {
        val document = PdfDocument()
        val wInt = PAGE_W.toInt()
        val hInt = PAGE_H.toInt()
        var page = document.startPage(PdfDocument.PageInfo.Builder(wInt, hInt, 1).create())
        var canvas = page.canvas
        var pageNo = 1
        var y = MARGIN
        val usableWidth = PAGE_W - 2 * MARGIN

        fun solid(size: Float, bold: Boolean = false, color: Int = INK): TextPaint {
            val p = TextPaint(Paint.ANTI_ALIAS_FLAG)
            p.textSize = size
            p.color = color
            if (bold) p.typeface = Typeface.DEFAULT_BOLD
            return p
        }
        val titlePaint = solid(16f, bold = true)
        val periodPaint = solid(10.5f, color = MUTED)
        val dayPaint = solid(13f, bold = true)
        val timePaint = solid(11.5f, bold = true, color = ACCENT)
        val labelPaint = solid(10f, color = MUTED)
        val bodyPaint = solid(11f)
        val footerPaint = solid(9f, color = MUTED)
        val hairlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = HAIRLINE
            strokeWidth = 0.6f
            style = Paint.Style.STROKE
        }
        val iconStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = MUTED
            strokeWidth = 1f
            style = Paint.Style.STROKE
        }
        val iconFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ACCENT }

        fun footer(c: Canvas, number: Int) {
            val old = footerPaint.textAlign
            footerPaint.textAlign = Paint.Align.RIGHT
            c.drawText("Страница $number", PAGE_W - MARGIN, FOOTER_Y, footerPaint)
            footerPaint.textAlign = old
        }

        fun newPage() {
            footer(canvas, pageNo)
            document.finishPage(page)
            pageNo++
            page = document.startPage(PdfDocument.PageInfo.Builder(wInt, hInt, pageNo).create())
            canvas = page.canvas
            y = MARGIN
        }

        fun ensure(space: Float) {
            if (y + space > PAGE_H - MARGIN - 14f) newPage()
        }

        // ---------- шапка ----------
        ensure(60f)
        canvas.drawText("Дневник питания", MARGIN, y + 16f, titlePaint)
        y += 26f
        val period = "Период: " +
            com.fooddiary.app.ui.formatDateDigits(blocks.first().dateEpochDay) + " — " +
            com.fooddiary.app.ui.formatDateDigits(blocks.last().dateEpochDay)
        canvas.drawText(period, MARGIN, y + 10f, periodPaint)
        y += 16f
        canvas.drawLine(MARGIN, y + 8f, PAGE_W - MARGIN, y + 8f, hairlinePaint)
        y += 22f

        // ---------- дни ----------
        var drawnEntries = 0
        val totalEntries = blocks.sumOf { it.entries.size }
        for (block in blocks) {
            ensure(34f)
            canvas.drawText(com.fooddiary.app.ui.formatDayFull(block.dateEpochDay), MARGIN, y + 14f, dayPaint)
            y += 22f
            canvas.drawLine(MARGIN, y + 6f, PAGE_W - MARGIN, y + 6f, hairlinePaint)
            y += 12f

            for (item in block.entries) {
                drawnEntries++
                ensure(22f)
                canvas.drawText(item.time, MARGIN, y + 12f, timePaint)
                y += 20f

                drawScaleRow(canvas, MARGIN, y, "Голод до еды:", item.hunger, iconStroke, iconFill, labelPaint)
                y += 20f
                drawScaleRow(canvas, MARGIN, y, "Сытость после еды:", item.satiety, iconStroke, iconFill, labelPaint)
                y += 20f

                if (item.emotions.isNotEmpty()) {
                    val emoText = "Эмоции: ${item.emotions.joinToString(", ")}"
                    val emoLayout = StaticLayout.Builder.obtain(
                        emoText, 0, emoText.length, bodyPaint, usableWidth.toInt(),
                    ).build()
                    ensure(emoLayout.height.toFloat() + 6f)
                    canvas.save()
                    canvas.translate(MARGIN, y)
                    emoLayout.draw(canvas)
                    canvas.restore()
                    y += emoLayout.height + 6f
                }

                if (item.note.isNotEmpty()) {
                    val layout = StaticLayout.Builder.obtain(
                        item.note, 0, item.note.length, bodyPaint, usableWidth.toInt(),
                    ).build()
                    ensure(layout.height.toFloat() + 6f)
                    canvas.save()
                    canvas.translate(MARGIN, y)
                    layout.draw(canvas)
                    canvas.restore()
                    y += layout.height + 8f
                }

                item.foods.forEach { line ->
                    val foodText = "•  $line"
                    val foodLayout = StaticLayout.Builder.obtain(
                        foodText, 0, foodText.length, bodyPaint, usableWidth.toInt(),
                    ).build()
                    ensure(foodLayout.height.toFloat() + 6f)
                    canvas.save()
                    canvas.translate(MARGIN, y)
                    foodLayout.draw(canvas)
                    canvas.restore()
                    y += foodLayout.height + 6f
                }

                if (drawnEntries < totalEntries) {
                    ensure(20f)
                    canvas.drawLine(MARGIN, y + 6f, PAGE_W - MARGIN, y + 6f, hairlinePaint)
                    y += 20f
                }
            }
            y += 6f
        }

        // ---------- последняя страница ----------
        footer(canvas, pageNo)
        document.finishPage(page)

        val bos = ByteArrayOutputStream()
        var error: Throwable? = null
        try {
            document.writeTo(bos)
        } catch (t: Throwable) {
            error = t
        } finally {
            runCatching { document.close() }
        }
        if (error != null) {
            val io = error as? IOException
            throw IllegalStateException("Не удалось собрать PDF", io ?: error)
        }
        return bos.toByteArray()
    }

    /** Ряд «метка: ●●●○○○○○○» — те же 9 значков, что в компоненте HungerScale. */
    private fun drawScaleRow(
        canvas: Canvas,
        x0: Float,
        y: Float,
        label: String,
        value: Int,
        stroke: Paint,
        fill: Paint,
        labelPaint: TextPaint,
    ) {
        val radius = 5f
        val dx = 15f
        val cy = y + 8f
        canvas.drawText(label, x0, cy + 3f, labelPaint)
        val startX = x0 + 120f
        val v = value.coerceIn(1, 9)
        for (i in 0 until 9) {
            val cx = startX + i * dx
            if (i < v) canvas.drawCircle(cx, cy, radius, fill)
            else canvas.drawCircle(cx, cy, radius, stroke)
        }
    }
}

