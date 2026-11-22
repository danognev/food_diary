package com.fooddiary.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.exifinterface.media.ExifInterface
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException

/**
 * Снимки: что храним и как декодируем.
 *
 * Храним **байты камеры как есть** — импорт не меняет ни размер, ни сжатие.
 * Любой пересчёт JPEG → JPEG это вторая потерянная генерация, а обратного хода
 * у неё нет: 12-мегапиксельный камерный кадр (1.9 МБ) при перекодировании в
 * 4.2 МП q82 терял половину деталей навсегда, и вернуть их было нельзя уже
 * никак. Превью, просмотрщик и PDF уменьшают кадр только для себя, на лету.
 *
 * Цена честная: файл весит как снимок с камеры (2–5 МБ), а не 300–800 КБ.
 * Единственное исключение — [MAX_STORE_BYTES]: кадр крупнее держать без потерь
 * неразумно, его одним разлом уменьшаем ([import]).
 *
 * Повернуть кадр по EXIF теперь обязан **декод**, а не импорт: байты лежат
 * нетронутые, ориентация осталась в заголовке. На API 28+ это делает
 * [ImageDecoder] (он же читает HEIF), на 26–27 — запасной путь BitmapFactory с
 * поворотом вручную.
 */
object PhotoImport {

    /**
     * Больше этого байтов без потерь не храним: панорама или RAW на сотни
     * мегабайт забьют внутреннее хранилище. Обычно камерный JPEG в 10 раз
     * меньше, так что ветка редкая.
     */
    const val MAX_STORE_BYTES = 32_000_000

    /**
     * Больше этого за раз не декодируем: кадр после декода лежит в памяти как
     * ARGB по 4 байта на пиксель, и 48-мегапиксельный режим уронил бы процесс.
     * Камерные 12 МП (48 МБ) в потолок входят целиком.
     */
    const val MAX_DECODE_PIXELS = 20_000_000

    // ---------- аварийный путь (только для кадров тяжелее MAX_STORE_BYTES) ----------

    /** Бо́льшая сторона аварийно уменьшенного кадра. */
    const val MAX_SIDE = 2560

    /** Всего пикселей в аварийно уменьшенном кадре. */
    const val MAX_PIXELS = 4_200_000

    /** Качество аварийного перекодирования: выше уже не различимо, файл раздувается. */
    const val QUALITY = 92

    /** Дальше этого шага уменьшать некуда: кадр стал размером с плитку. */
    private const val MAX_SAMPLE = 64

    /**
     * Байты выбранного снимка — ровно те, что отдал пикер.
     *
     * null — содержимое не читается как картинка (пользователь выбрал не фото)
     * или прочесть не удалось. Кадр тяжелее [MAX_STORE_BYTES] — единственный
     * случай, когда мы всё-таки уменьшаем и пережимаем.
     *
     * Синхронный ввод-вывод: вызывать на IO-диспетчере.
     */
    fun import(context: Context, uri: Uri): ByteArray? = try {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        when {
            // Пикер отдал ссылку на то, чего уже нет, или это не картинка.
            bytes == null || bytes.isEmpty() || !isImage(bytes) -> null
            // Обычный случай: байты камеры уходят в хранилище как есть.
            bytes.size <= MAX_STORE_BYTES -> bytes
            // Тяжёлый кадр одним разом уменьшаем: хранить его без потерь — значит
            // забить внутреннее хранилище панорамой.
            else -> decodeScaled(bytes, MAX_SIDE, MAX_PIXELS)?.let(::encode)
        }
    } catch (t: IOException) {
        null
    } catch (t: OutOfMemoryError) {
        null
    }

    /** JPEG из готового bitmap (аварийный импорт и тесты). */
    fun encode(bitmap: Bitmap): ByteArray {
        val bos = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, QUALITY, bos)
        return bos.toByteArray()
    }

    /**
     * Декод для показа: кадр не больше [maxLongSide] px по большой стороне и
     * [maxPixels] всего, пропорционально, без растягивания вверх. Ориентация по
     * EXIF уже применена.
     */
    fun decodeScaled(bytes: ByteArray, maxLongSide: Int = MAX_SIDE, maxPixels: Int = MAX_DECODE_PIXELS): Bitmap? =
        decode(bytes) { w, h -> scaleWithin(w, h, maxLongSide, maxPixels) }

    /**
     * Декод в нативном размере: ровно те пиксели, что лежат в файле, — ни
     * уменьшения, ни пересчёта. Потолок один и он про память, а не про качество:
     * [MAX_DECODE_PIXELS]. Нужен PDF, где кадр рисуется целиком и любой
     * пересэмплилинг был бы тем самым «сжатием».
     */
    fun decodeOriginal(bytes: ByteArray): Bitmap? =
        decode(bytes) { w, h -> scaleWithin(w, h, 0, MAX_DECODE_PIXELS) }

    /**
     * Во сколько раз уменьшать кадр [width]×[height]: пропорционально, чтобы
     * большая сторона не превосходила [maxLongSide] (≤ 0 — без ограничения), а
     * всего пикселей было не больше [maxPixels] (≤ 0 — без ограничения).
     * Кадр мельче лимитов не растим: возвращаем 1.0.
     */
    fun scaleWithin(width: Int, height: Int, maxLongSide: Int, maxPixels: Int): Double {
        if (width <= 0 || height <= 0) return 1.0
        val long = maxOf(width, height)
        val pixels = width.toLong() * height.toLong()
        val byLong = if (maxLongSide > 0 && long > maxLongSide) maxLongSide.toDouble() / long else 1.0
        val byPixels = if (maxPixels > 0 && pixels > maxPixels) {
            kotlin.math.sqrt(maxPixels.toDouble() / pixels)
        } else {
            1.0
        }
        return minOf(byLong, byPixels).coerceIn(0.0, 1.0)
    }

    /**
     * Размер, в который надо уложить кадр [width]×[height] по тем же лимитам,
     * что и [scaleWithin]: большую сторону держим ровно на потолке, вторую
     * округляем вниз — иначе округление вверх само же лимит и нарушает.
     */
    fun fitWithin(width: Int, height: Int, maxLongSide: Int, maxPixels: Int): Pair<Int, Int> {
        if (width <= 0 || height <= 0) return 1 to 1
        val scale = scaleWithin(width, height, maxLongSide, maxPixels)
        if (scale >= 1.0) return width to height
        if (maxLongSide > 0 && maxOf(width, height) > maxLongSide) {
            val (w, h) = longExact(width, height, maxLongSide)
            if (maxPixels <= 0 || w.toLong() * h <= maxPixels) return w to h
        }
        return shrinkBoth(width, height, scale)
    }

    /**
     * Крупнейшая степень двойки для `inSampleSize`, при которой кадр после
     * декода ещё не меньше цели [targetW]×[targetH] — доравниваем потом точно
     * (запасной путь до [ImageDecoder]).
     */
    fun sampleForTarget(width: Int, height: Int, targetW: Int, targetH: Int): Int {
        if (width <= 0 || height <= 0 || targetW <= 0 || targetH <= 0) return 1
        var sample = 1
        while (width / (sample * 2) >= targetW && height / (sample * 2) >= targetH) sample *= 2
        while (
            width.toLong() / sample * (height.toLong() / sample) > MAX_DECODE_PIXELS &&
            width / (sample * 2) > 0 && height / (sample * 2) > 0
        ) {
            sample *= 2
        }
        return sample
    }

    /** Читается ли содержимое как картинка — по заголовку, без полного декода. */
    private fun isImage(bytes: ByteArray): Boolean {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        return bounds.outWidth > 0 && bounds.outHeight > 0
    }

    /**
     * Общий путь декода: границы → коэффициент → декод уже нужного размера, с
     * ориентацией по EXIF.
     *
     * [ImageDecoder] умеет и то, и другое сам, и делает это внутри своего
     * декодера — пиксельные данные не проходят через лишние копии. Он же читает
     * HEIF, который `BitmapFactory` на тех же версиях не видит.
     *
     * Коэффициент считаем от размеров, которые отдал декодер, а не от «наших»:
     * EXIF-поворот меняет стороны местами, и пропорции это переживает.
     */
    private fun decode(bytes: ByteArray, scaleFor: (Int, Int) -> Double): Bitmap? {
        if (bytes.isEmpty()) return null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val viaDecoder = runCatching { decodeWithImageDecoder(bytes, scaleFor) }
            // OOM здесь — не приговор: пробуем запасной путь, он умеет шаг двойки.
            if (viaDecoder.isSuccess) return viaDecoder.getOrNull()
        }
        return decodeLegacy(bytes, scaleFor)
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun decodeWithImageDecoder(bytes: ByteArray, scaleFor: (Int, Int) -> Double): Bitmap? {
        var failure: Throwable? = null
        val bitmap = try {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(bytes)) { decoder, info, _ ->
                // Софтверный аллокатор нарочно: `PdfDocument` рисует софтверным
                // холстом, а на нём аппаратный битмап — это
                // IllegalArgumentException «Software rendering doesn't support
                // hardware bitmaps» ровно посреди экспорта. По умолчанию
                // ImageDecoder отдаёт именно аппаратный.
                decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE)
                val bounds = info.size
                val scale = scaleFor(bounds.width, bounds.height)
                if (scale < 1.0) {
                    decoder.setTargetSize(
                        (bounds.width * scale).toInt().coerceIn(1, bounds.width),
                        (bounds.height * scale).toInt().coerceIn(1, bounds.height),
                    )
                }
            }
        } catch (t: Throwable) {
            failure = t
            null
        }
        if (bitmap == null && failure != null && failure !is IOException) throw failure
        return bitmap
    }

    /**
     * Запасной путь (API 26–28, и OOM внутри `ImageDecoder`): `BitmapFactory`
     * шагом двойки + точное уменьшение, затем поворот по EXIF вручную.
     */
    private fun decodeLegacy(bytes: ByteArray, scaleFor: (Int, Int) -> Double): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val width = bounds.outWidth
        val height = bounds.outHeight
        if (width <= 0 || height <= 0) return null

        val scale = scaleFor(width, height)
        val targetW = if (scale < 1.0) (width * scale).toInt().coerceIn(1, width) else width
        val targetH = if (scale < 1.0) (height * scale).toInt().coerceIn(1, height) else height
        var sample = sampleForTarget(width, height, targetW, targetH)
        while (true) {
            try {
                val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return null
                val shrunk = if (decoded.width == targetW && decoded.height == targetH) {
                    decoded
                } else {
                    val scaled = shrink(decoded, targetW, targetH)
                    if (scaled != decoded) decoded.recycle()
                    scaled
                }
                return orient(shrunk, bytes)
            } catch (t: OutOfMemoryError) {
                if (sample >= MAX_SAMPLE || width / (sample * 2) <= 0 || height / (sample * 2) <= 0) return null
                sample *= 2
            } catch (t: IOException) {
                return null
            }
        }
    }

    /**
     * Поворот по EXIF для пути, который его не применяет сам. Ориентация
     * считается по байтам, а не по URI: файл мог быть сохранён заново.
     */
    private fun orient(bitmap: Bitmap, bytes: ByteArray): Bitmap {
        val orientation = try {
            ExifInterface(ByteArrayInputStream(bytes)).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL,
            )
        } catch (t: IOException) {
            ExifInterface.ORIENTATION_NORMAL
        } catch (t: RuntimeException) {
            ExifInterface.ORIENTATION_NORMAL
        }

        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        val flipH = orientation == ExifInterface.ORIENTATION_FLIP_HORIZONTAL ||
            orientation == ExifInterface.ORIENTATION_TRANSPOSE
        val flipV = orientation == ExifInterface.ORIENTATION_FLIP_VERTICAL ||
            orientation == ExifInterface.ORIENTATION_TRANSVERSE
        if (degrees == 0f && !flipH && !flipV) return bitmap

        val m = Matrix()
        if (degrees != 0f) m.postRotate(degrees)
        if (flipH || flipV) m.postScale(if (flipH) -1f else 1f, if (flipV) -1f else 1f)
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, m, true)
        if (rotated != bitmap) bitmap.recycle()
        return rotated
    }

    /**
     * Уменьшение до [targetW]×[targetH] без растяжения: сначала шаги двойки,
     * чтобы последний шаг был не крупнее двукратного и не алиасил.
     */
    private fun shrink(bitmap: Bitmap, targetW: Int, targetH: Int): Bitmap {
        if (targetW <= 0 || targetH <= 0) return bitmap
        var current = bitmap
        while (current.width / 2 >= targetW && current.height / 2 >= targetH) {
            val next = Bitmap.createScaledBitmap(current, current.width / 2, current.height / 2, true)
            if (current != bitmap) current.recycle()
            current = next
        }
        if (current.width == targetW && current.height == targetH) return current
        return Bitmap.createScaledBitmap(current, targetW.coerceAtLeast(1), targetH.coerceAtLeast(1), true)
    }

    /** Целые размеры при уменьшении: вниз, но не в ноль. */
    private fun shrinkBoth(width: Int, height: Int, scale: Double): Pair<Int, Int> =
        (width * scale).toInt().coerceIn(1, width) to (height * scale).toInt().coerceIn(1, height)

    /** Кадр, где бо́льшая сторона ровно [maxLongSide], вторая — пропорционально вниз. */
    private fun longExact(width: Int, height: Int, maxLongSide: Int): Pair<Int, Int> {
        val scale = maxLongSide.toDouble() / maxOf(width, height)
        return if (width >= height) {
            maxLongSide to (height * scale).toInt().coerceIn(1, height)
        } else {
            (width * scale).toInt().coerceIn(1, width) to maxLongSide
        }
    }
}
