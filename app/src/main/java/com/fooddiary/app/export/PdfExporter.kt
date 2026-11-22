package com.fooddiary.app.export

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.StaticLayout
import android.text.TextPaint
import com.fooddiary.app.data.EMOTION_LABELS
import com.fooddiary.app.data.EntryWithFoods
import com.fooddiary.app.ui.theme.EmotionPalette
import java.io.ByteArrayOutputStream
import java.io.IOException

/**
 * Чистая функция: записи за период → байты PDF (A4, портрет).
 * Никакого доступа к UI/контексту — доставку (SAF/share) делает вызывающий.
 *
 * Структура документа повторяет экран:
 * шапка с периодом → блок на каждый день → внутри: время, шкалы как 10 значков,
 * эмоции (эмодзи + название), заметки (с переносом), продукты «название —
 * количество» → номер страницы внизу.
 *
 * Логика планирования ([prepare]) отделена от рисования и покрыта юнит-тестами.
 */
object PdfExporter {

    /** Блок одного дня в документе. */
    data class DayBlock(
        val dateEpochDay: Int,
        val entries: List<EntryBlock>,
    )

    /** Ссылка на снимок: id записи обязателен — имена файлов уникальны внутри записи. */
    data class PhotoRef(val entryId: Long, val fileName: String)

    /** Один приём пищи в документе (все поля уже приведены к канону). */
    data class EntryBlock(
        val time: String,
        val hunger: Int,
        val satiety: Int,
        val emotions: List<String>,
        val note: String,
        val foods: List<String>,
        /** Снимки записи; их содержимое по (entryId, имя) отдаёт [PhotoSource]. */
        val photos: List<PhotoRef> = emptyList(),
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
                        hunger = e.hungerBefore.coerceIn(1, 10),
                        satiety = e.satietyAfter.coerceIn(1, 10),
                        // Старые записи могли содержать эмоции вне закрытого набора
                        // (свои, снятые с набора) — в документ они не попадают.
                        emotions = e.emotions.split(',')
                            .map { it.trim() }
                            .filter { it.isNotEmpty() && it.lowercase() in EMOTION_LABELS },
                        note = e.note.trim(),
                        foods = item.foods.map { f ->
                            if (f.quantity.isBlank()) f.name else "${f.name} — ${f.quantity}"
                        },
                        photos = item.photos.sortedBy { it.sortOrder }
                            .map { PhotoRef(e.id, it.fileName) },
                    )
                },
            )
        }
    }

    private const val PAGE_W = 595.28f
    private const val PAGE_H = 841.89f
    private const val MARGIN = 42f
    private const val FOOTER_Y = 820f

    /** Плитка-заглушка для битого снимка: 120 pt, треть ширины набора. */
    private const val PHOTO_SIZE = 120f
    /** Отступ под кадром и между кадрами. */
    private const val PHOTO_FRAME_GAP = 12f
    private val PHOTO_PLACEHOLDER by lazy { Color.rgb(226, 233, 239) }

    // Палитра под «Погодный альманах»: кобальтовые чернила, туманные линейки,
    // термоскоп шкал — тот же рамп, что в UI (инварианта пользователя).
    // val lazy — чтобы не дёргать android.graphics.Color при загрузке класса в JVM-тестах.
    private val INK by lazy { Color.rgb(35, 48, 63) }        // #23303F
    private val MUTED by lazy { Color.rgb(80, 96, 114) }     // #506072
    private val ACCENT by lazy { Color.rgb(31, 78, 140) }    // кобальт
    private val HAIRLINE by lazy { Color.rgb(196, 207, 217) } // #C4CFD9
    private val RAMP: IntArray by lazy { intArrayOf(
        Color.rgb(208, 33, 42), Color.rgb(232, 76, 44), Color.rgb(242, 143, 46),
        Color.rgb(183, 197, 66), Color.rgb(124, 185, 74), Color.rgb(96, 165, 66),
        Color.rgb(243, 152, 45), Color.rgb(233, 96, 43), Color.rgb(216, 40, 38),
        Color.rgb(176, 32, 40),
    ) }

    fun generate(
        entries: List<EntryWithFoods>,
        photoSource: PhotoSource = PhotoSource.NONE,
    ): ByteArray = render(prepare(entries), photoSource)

    private fun render(blocks: List<DayBlock>, photoSource: PhotoSource): ByteArray {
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

        /**
         * Снимки записи: каждый кадр ЦЕЛИКОМ, во всю ширину полосы, без кропа
         * и без уменьшения пикселей ([Repository.pdfPhotoBitmap] отдаёт кадр из
         * файла как есть). Пропорции держим по факту кадра: 4:3 остаётся 4:3.
         *
         * Полоса рисуется здесь, а не отдельным методом, нарочно: после смены
         * страницы меняются и canvas, и `y`. Переданные параметром, они
         * дорисовывали бы в уже закрытую страницу — PdfDocument на таком canvas
         * падает по SIGSEGV внутри drawBitmap.
         *
         * Битмапы отсюда не recycle-им: PdfDocument жмёт растр не сразу, а при
         * закрытии страницы, и освобождённый ранее кадр — это или чёрная плитка,
         * или тот же SIGSEGV.
         *
         * Битое или недоступное фото остаётся серой плиткой: строка «тут был
         * снимок» в экспорте не должна исчезать.
         */
        fun drawPhotoRow(refs: List<PhotoRef>, frame: Paint) {
            val placeholder = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = PHOTO_PLACEHOLDER }
            val column = PAGE_W - 2 * MARGIN
            val tallest = PAGE_H - 2 * MARGIN - PHOTO_FRAME_GAP
            refs.forEach { ref ->
                val bitmap = runCatching { photoSource.load(ref.entryId, ref.fileName) }.getOrNull()
                if (bitmap == null) {
                    ensure(PHOTO_SIZE + PHOTO_FRAME_GAP)
                    canvas.drawRect(MARGIN, y, MARGIN + PHOTO_SIZE, y + PHOTO_SIZE, placeholder)
                    canvas.drawRect(MARGIN, y, MARGIN + PHOTO_SIZE, y + PHOTO_SIZE, frame)
                    y += PHOTO_SIZE + PHOTO_FRAME_GAP
                    return@forEach
                }

                // Кадр во всю ширину колонки; если по пропорциям он выше
                // страницы — ведёт высота, ширину считаем обратно от неё.
                var w = column
                var h = column * bitmap.height.toFloat() / bitmap.width.toFloat()
                if (h > tallest) {
                    h = tallest
                    w = tallest * bitmap.width.toFloat() / bitmap.height.toFloat()
                }
                // Рвать кадр пополам между страницами нельзя: не влезает —
                // уходит на новую целиком.
                if (y + h + PHOTO_FRAME_GAP > PAGE_H - MARGIN - 14f) newPage()
                val x = MARGIN + (column - w) / 2f
                canvas.drawBitmap(bitmap, null, android.graphics.RectF(x, y, x + w, y + h), null)
                canvas.drawRect(x, y, x + w, y + h, frame)
                y += h + PHOTO_FRAME_GAP
            }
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
                    // Символ при названии — как в интерфейсе: эмодзи перед словом,
                    // экспортируются только названия из закрытого набора.
                    val emoText = "Эмоции: " + item.emotions
                        .joinToString(", ") { EmotionPalette.captionFor(it) }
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

                // Фото — в конце блока: сначала состав записи, потом снимки.
                if (item.photos.isNotEmpty()) {
                    drawPhotoRow(item.photos, hairlinePaint)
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

    /**
     * Источник содержимого фото для документа.
     * Экспортер остаётся чистой функцией: он не знает ни про БД, ни про диск —
     * в [EntryBlock] приходят только ссылки, байты отдаёт вызывающий.
     * [PhotoSource.NONE] — вариант для JVM-тестов планировщика (записи без фото).
     */
    fun interface PhotoSource {
        fun load(entryId: Long, fileName: String): android.graphics.Bitmap?

        companion object {
            val NONE = PhotoSource { _, _ -> null }
        }
    }

    /** Ряд «метка: ●●●●●○○○○» — кружки-термоскоп, тот же рамп, что в UI. */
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
        val startX = x0 + 140f
        val v = value.coerceIn(1, 10)
        for (i in 0 until 10) {
            val cx = startX + i * dx
            if (i < v) {
                fill.color = RAMP[i]
                canvas.drawCircle(cx, cy, radius, fill)
            } else {
                canvas.drawCircle(cx, cy, radius, stroke)
            }
        }
    }
}

