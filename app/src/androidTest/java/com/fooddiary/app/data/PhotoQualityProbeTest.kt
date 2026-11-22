package com.fooddiary.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Живой прогон снимков на устройстве. Юнит-тесты считают только арифметику
 * лимитов, а `BitmapFactory` в Robolectric настоящий JPEG не декодирует — здесь
 * же проверяется то, что реально лежит на диске и что реально уходит в PDF.
 *
 * Главное, что тут сторожится: хранилище не трогает байты камеры, а PDF получает
 * кадр в нативном размере. Обе прежние регрессии («12 МП → 4.2 МП q82», «кадр →
 * 800 px») были именно здесь, и обе были невидимы для JVM-тестов.
 *
 * Отчёт идёт в logcat с тегом [TAG], прогон читается через `adb logcat -s FDPROBE`.
 */
@RunWith(AndroidJUnit4::class)
class PhotoQualityProbeTest {

    /** Портретный снимок с мелкой сеткой: на нём видно любое мыло. */
    private fun portraitJpeg(w: Int, h: Int, quality: Int = 95): ByteArray {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        var y = 0
        var i = 0
        while (y < h) {
            paint.color = if (i % 2 == 0) Color.rgb(20, 60, 120) else Color.rgb(240, 150, 40)
            canvas.drawRect(0f, y.toFloat(), w.toFloat(), (y + 3).toFloat(), paint)
            y += 6
            i++
        }
        val bos = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, quality, bos)
        bmp.recycle()
        return bos.toByteArray()
    }

    /** Кадр в хранилище через тот же путь, что проходит пользователь. */
    private fun saveThroughRepository(bytes: ByteArray): Pair<Long, Repository> = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = Repository(AppDb.get(context), PhotoStore(context))
        val entryId = repo.saveEntry(
            SavedEntry(
                dateEpochDay = PROBE_DAY,
                timeSeconds = 3600,
                hungerBefore = 5,
                satietyAfter = 5,
                emotions = emptyList(),
                note = "quality probe",
                foods = emptyList(),
                photos = listOf(PhotoDraft(bytes = bytes)),
            ),
        )
        entryId to repo
    }

    @Test
    fun importHandsOverTheCameraBytesUntouched() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val source = File(context.cacheDir, "probe_source.jpg")
        val bytes = portraitJpeg(1080, 2400)
        source.writeBytes(bytes)

        val imported = requireNotNull(PhotoImport.import(context, Uri.fromFile(source))) { "импорт ничего не вернул" }
        log("импорт ${bytes.size / 1024} КБ -> ${imported.size / 1024} КБ")
        assertArrayEquals("импорт переписал байты", bytes, imported)
        source.delete()
    }

    @Test
    fun pdfFrameIsTheWholeNativeFrame() = runBlocking {
        val (entryId, repo) = saveThroughRepository(portraitJpeg(1080, 2400))
        try {
            val photo = repo.entryWithFoods(entryId)!!.photos.first()
            val stored = PhotoImport.decodeOriginal(repo.photoFile(entryId, photo.fileName)!!.readBytes())
            assertEquals("в хранилище кадр уменьшен", 1080, stored!!.width)
            assertEquals("в хранилище кадр уменьшен", 2400, stored.height)
            stored.recycle()

            val frame = withContext(Dispatchers.IO) { repo.pdfPhotoBitmap(entryId, photo.fileName) }
            log("в PDF -> ${frame?.width}x${frame?.height}")
            // Ни уменьшения, ни кропа: в документ уходит кадр ровно из файла.
            assertEquals(1080, frame!!.width)
            assertEquals(2400, frame.height)
            frame.recycle()
        } finally {
            repo.deleteEntry(entryId)
        }
    }

    @Test
    fun previewStillDecodesSmall() {
        val bytes = portraitJpeg(1080, 2400)
        val tile = requireNotNull(PhotoImport.decodeScaled(bytes, 400)) { "кадр не декодировался" }
        log("плитка 1080x2400 -> ${tile.width}x${tile.height}")
        // Цель — 400x180; декод округляет пиксель-другой, но не в разы.
        assertTrue("большая сторона ${tile.width}x${tile.height}", kotlin.math.abs(maxOf(tile.width, tile.height) - 400) <= 2)
        assertTrue("маленькая сторона ${tile.width}x${tile.height}", kotlin.math.abs(minOf(tile.width, tile.height) - 180) <= 2)
        tile.recycle()
    }

    /**
     * Ориентация переехала из импорта в декод: байты лежат как с камеры, а
     * поворот читается из заголовка каждый раз. Телефон кладёт сенсор
     * горизонтально, так что вертикальный снимок — это горизонтальный кадр с
     * флагом «повернуть на 90°».
     */
    @Test
    fun exifOrientationIsAppliedByTheDecoder() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val file = File(context.cacheDir, "probe_rotated.jpg")
        file.writeBytes(portraitJpeg(1600, 1200))
        ExifInterface(file.path).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
            saveAttributes()
        }

        val upright = requireNotNull(PhotoImport.decodeOriginal(file.readBytes())) { "кадр не декодировался" }
        log("EXIF 90°: файл 1600x1200 -> декод ${upright.width}x${upright.height}")
        assertEquals(1200, upright.width)
        assertEquals(1600, upright.height)
        upright.recycle()

        // Превью поворачивается так же, иначе плитка показала бы кадр на боку.
        val tile = requireNotNull(PhotoImport.decodeScaled(file.readBytes(), 400)) { "кадр не декодировался" }
        assertTrue("плитка ${tile.width}x${tile.height} не вертикальная", tile.height > tile.width)
        tile.recycle()
        file.delete()
    }

    /**
     * Кадр с реальной камеры, подложенный в cacheDir (`adb push … /data/data/…/cache/`).
     * Без файла тест пропускается: он нужен, чтобы увидеть разрешение живьём и
     * поймать регрессии «байты пережаты» и «в PDF ушло меньше, чем в файле».
     */
    @Test
    fun cameraFrameReachesThePdfAtFullSize() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val file = File(context.cacheDir, "camera_12mp.jpg")
        Assume.assumeTrue("нет ${file.name} в cacheDir", file.exists())
        val bytes = file.readBytes()

        val imported = requireNotNull(PhotoImport.import(context, Uri.fromFile(file))) { "импорт ничего не вернул" }
        assertArrayEquals("камерный кадр пережат при импорте", bytes, imported)

        val (entryId, repo) = saveThroughRepository(bytes)
        try {
            val photo = repo.entryWithFoods(entryId)!!.photos.first()
            val frame = withContext(Dispatchers.IO) { repo.pdfPhotoBitmap(entryId, photo.fileName) }
            val pixels = frame!!.width.toLong() * frame.height
            log("камера ${file.length() / 1024} КБ -> в PDF ${frame.width}x${frame.height} (${pixels / 1000} тыс. px)")
            assertTrue("в PDF ушло ${pixels / 1000} тыс. px — кадр урезан", pixels >= 12_000_000)
            frame.recycle()
        } finally {
            repo.deleteEntry(entryId)
        }
    }

    private fun log(message: String) = android.util.Log.i(TAG, message)

    private companion object {
        const val TAG = "FDPROBE"
        const val PROBE_DAY = 20708
    }
}
