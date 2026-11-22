package com.fooddiary.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Арифметика снимков: что уходит в хранилище и до какого размера декодируем
 * для показа.
 *
 * Главное правило, ради которого всё это: байты камеры не пережимаем. Прежний
 * импорт гнал кадр через JPEG q82 и потолок по БОЛЬШОЙ стороне — вертикальный
 * 1080×2400 превращался в 540×1200, а обратного хода у этой потери нет.
 */
@RunWith(AndroidJUnit4::class)
class PhotoImportTest {

    /** Во сколько раз уменьшать кадр при показе. */
    private fun scale(w: Int, h: Int, long: Int, pixels: Int = PhotoImport.MAX_DECODE_PIXELS): Double =
        PhotoImport.scaleWithin(w, h, long, pixels)

    /** Пиксели кадра после аварийного уменьшения (кадр тяжелее лимита хранения). */
    private fun emergency(w: Int, h: Int): Pair<Int, Int> =
        PhotoImport.fitWithin(w, h, PhotoImport.MAX_SIDE, PhotoImport.MAX_PIXELS)

    @Test
    fun `import keeps the camera bytes untouched`() {
        // Это и есть «без сжатия»: пикер отдал байты — они и легли в хранилище.
        // Проверить можно только на живом содержимом, поэтому здесь хотя бы
        // отсутствие уменьшения по умолчанию: кадр в лимитах не растёт и не тает.
        assertEquals(1.0, scale(4032, 3024, 0, 0), 0.0)
        assertEquals(4032 to 3024, PhotoImport.fitWithin(4032, 3024, 0, 0))
        assertEquals(1.0, scale(800, 600, PhotoImport.MAX_SIDE, PhotoImport.MAX_DECODE_PIXELS), 0.0)
    }

    @Test
    fun `preview scale keeps both sides under the limits`() {
        listOf(4000 to 3000, 3024 to 4032, 9000 to 9000, 1080 to 2400, 12000 to 4000).forEach { (w, h) ->
            val s = scale(w, h, PhotoImport.MAX_SIDE, PhotoImport.MAX_PIXELS)
            assertTrue("scale=$s из $w x $h", s > 0.0 && s <= 1.0)
            val tw = (w * s).toInt()
            val th = (h * s).toInt()
            assertTrue("длинная $tw x $th из $w x $h", maxOf(tw, th) <= PhotoImport.MAX_SIDE + 1)
            assertTrue("пиксели $tw x $th из $w x $h", tw.toLong() * th <= PhotoImport.MAX_PIXELS)
        }
    }

    @Test
    fun `preview scale never enlarges`() {
        assertEquals(1.0, scale(100, 80, 400, 4_000_000), 0.0)
        assertEquals(1.0, scale(1080, 2400, 2560, PhotoImport.MAX_DECODE_PIXELS), 0.0)
        // Мельче лимита — как есть, без растяжения вверх.
        assertEquals(100 to 80, PhotoImport.fitWithin(100, 80, 400, 4_000_000))
    }

    @Test
    fun `portrait preview keeps a usable short side`() {
        // Плитка 92 dp и просмотрщик берут короткий кадр целиком; на вертикальном
        // снимке короткая сторона — то, что остаётся читаемым.
        val s = scale(1080, 2400, 2560, PhotoImport.MAX_DECODE_PIXELS)
        assertEquals(1.0, s, 0.0)
        // Портрет 3:4 с камеры в потолок 2560 по большой стороне.
        val (tw, th) = PhotoImport.fitWithin(3024, 4032, 2560, PhotoImport.MAX_DECODE_PIXELS)
        assertEquals(2560, th)
        assertTrue("короткая сторона $tw", tw >= 1900)
    }

    @Test
    fun `emergency downscale respects both limits`() {
        // Только для кадров тяжелее MAX_STORE_BYTES: пропорции целы, лимиты целы.
        listOf(4000 to 3000, 3024 to 4032, 9000 to 9000, 12000 to 4000).forEach { (w, h) ->
            val (tw, th) = emergency(w, h)
            assertTrue("длинная $tw x $th", maxOf(tw, th) <= PhotoImport.MAX_SIDE)
            assertTrue("пиксели $tw x $th", tw.toLong() * th <= PhotoImport.MAX_PIXELS)
            val source = w.toDouble() / h
            val result = tw.toDouble() / th
            assertTrue("пропорции $w x $h -> $tw x $th", kotlin.math.abs(source - result) < 0.02)
        }
    }

    @Test
    fun `narrow panorama is limited by its long side`() {
        // Пиксельный бюджет позволил бы больше, но длинная сторона за потолок
        // не уходит, и пропорции остаются.
        assertEquals(2560 to 853, emergency(12000, 4000))
        assertEquals(2560 to 640, emergency(12000, 3000))
    }

    @Test
    fun `memory ceiling alone limits the native decode`() {
        // PDF просит кадр без уменьшения: ведёт только потолок памяти.
        assertEquals(1.0, scale(4032, 3024, 0, PhotoImport.MAX_DECODE_PIXELS), 0.0)
        val s = scale(12000, 9000, 0, PhotoImport.MAX_DECODE_PIXELS)
        assertTrue("scale=$s", s < 1.0)
        assertTrue("декод ${12000 * s} x ${9000 * s}", (12000 * s).toLong() * (9000 * s) <= PhotoImport.MAX_DECODE_PIXELS + 1)
    }

    @Test
    fun `decode step stays at or above the target`() {
        // Крупнейший шаг двойки, при котором кадр ещё не меньше цели, — иначе
        // точное уменьшение вынуждено тянуть кадр вверх.
        listOf(4032 to 3024, 12000 to 4000).forEach { (w, h) ->
            val (tw, th) = emergency(w, h)
            val sample = PhotoImport.sampleForTarget(w, h, tw, th)
            assertTrue("декод ${w / sample} x ${h / sample} меньше цели $tw x $th",
                w / sample >= tw && h / sample >= th)
            assertTrue("шаг можно было взять крупнее",
                sample == 1 || w / (sample * 2) < tw || h / (sample * 2) < th)
        }
    }

    @Test
    fun `decode step respects the memory ceiling`() {
        // Гигантская панорама: цели не достигнуть без OOM, шаг берётся до потолка памяти.
        val sample = PhotoImport.sampleForTarget(30000, 24000, 25000, 20000)
        assertTrue("sample=$sample", sample > 1)
        assertTrue(
            "декод ${30000 / sample} x ${24000 / sample} не влезает в память",
            30000L / sample * (24000 / sample) <= PhotoImport.MAX_DECODE_PIXELS,
        )
    }

    @Test
    fun `decode step is a power of two`() {
        listOf(Triple(4000, 3000, 2366), Triple(3024, 4032, 1774), Triple(123, 45, 10)).forEach { (w, h, t) ->
            val s = PhotoImport.sampleForTarget(w, h, t, t)
            assertTrue("sample=$s for $w x $h", s > 0 && (s and (s - 1)) == 0)
        }
    }

    @Test
    fun `bad dimensions fall back to no downsampling`() {
        assertEquals(1, PhotoImport.sampleForTarget(0, 100, 10, 10))
        assertEquals(1, PhotoImport.sampleForTarget(100, -5, 10, 10))
        assertEquals(1 to 1, PhotoImport.fitWithin(0, 100, 100, 100))
        assertEquals(1.0, scale(-1, 100, 100, 100), 0.0)
    }

    @Test
    fun `encode round-trips through the jpeg decoder`() {
        val source = Bitmap.createBitmap(200, 120, Bitmap.Config.ARGB_8888)
        val bytes = PhotoImport.encode(source)
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        assertTrue(bytes.isNotEmpty())
        assertEquals(200, decoded?.width)
        assertEquals(120, decoded?.height)
    }

    @Test
    fun `importing an unreadable source yields no bytes`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        // Пикер иногда отдаёт ссылку, которая к моменту импорта уже ничему не
        // соответствует: импорт обязан вернуть null, а не уронить редактор.
        val uri = Uri.fromFile(File(context.cacheDir, "no-such-photo.jpg"))
        assertEquals(null, PhotoImport.import(context, uri))
    }
}
