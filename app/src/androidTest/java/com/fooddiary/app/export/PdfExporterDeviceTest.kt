package com.fooddiary.app.export

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fooddiary.app.data.AppDb
import com.fooddiary.app.data.FoodDraft
import com.fooddiary.app.data.PhotoStore
import com.fooddiary.app.data.Repository
import com.fooddiary.app.data.PhotoDraft
import com.fooddiary.app.data.SavedEntry
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Экспорт на устройстве: `PdfDocument` в Robolectric не рисуется, поэтому
 * настоящая сборка листа проверяется только здесь.
 *
 * Это то место, где раньше тихо ломалось всё интересное: SIGSEGV при рисовании
 * в закрытую страницу, обрезанный ряд снимков и — с приходом кадров в нативном
 * разрешении — память. Юнит-тесты видят только планировщик [PdfExporter.prepare].
 */
@RunWith(AndroidJUnit4::class)
class PdfExporterDeviceTest {

    /** Кадр как с камеры: 12 МП, ориентация по EXIF, ~6 МБ JPEG. */
    private fun cameraBytes(context: Context): ByteArray {
        val pushed = File(context.cacheDir, "camera_12mp.jpg")
        if (pushed.exists()) return pushed.readBytes()
        val bmp = android.graphics.Bitmap.createBitmap(4032, 3024, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bmp)
        canvas.drawColor(android.graphics.Color.WHITE)
        val paint = android.graphics.Paint().apply { color = android.graphics.Color.rgb(20, 60, 120) }
        var y = 0
        while (y < 3024) { canvas.drawRect(0f, y.toFloat(), 4032f, (y + 3).toFloat(), paint); y += 6 }
        val bos = java.io.ByteArrayOutputStream()
        bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 92, bos)
        bmp.recycle()
        return bos.toByteArray()
    }

    @Test
    fun aDayWithNativeResolutionPhotosExports() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = PhotoStore(context)
        val repo = Repository(AppDb.get(context), store)
        val bytes = cameraBytes(context)
        val day = LocalDate.now().toEpochDay().toInt()
        val entryId = repo.saveEntry(
            SavedEntry(
                dateEpochDay = day,
                timeSeconds = 3600,
                hungerBefore = 5,
                satietyAfter = 5,
                emotions = emptyList(),
                note = "native photo export",
                foods = listOf(FoodDraft(name = "Тест", quantity = "1 шт")),
                photos = listOf(PhotoDraft(bytes = bytes)),
            ),
        )
        try {
            val entries = repo.loadRange(day, day)
            val photoSource = PdfExporter.PhotoSource { id, name -> repo.pdfPhotoBitmap(id, name) }
            val pdf = withContext(Dispatchers.IO) { PdfExporter.generate(entries, photoSource) }
            val out = File(context.cacheDir, "pdfs").apply { mkdirs() }
            val file = File(out, "device_test.pdf")
            withContext(Dispatchers.IO) { file.writeBytes(pdf) }
            android.util.Log.i("FDPROBE", "PDF ${pdf.size / 1024} КБ, кадр ${bytes.size / 1024} КБ")
            assertTrue("документ пустой", pdf.isNotEmpty())
            // Кадр в нативном разрешении не может «ужаться» в крошечный файл.
            assertTrue("PDF ${pdf.size} байт — снимок в нём не помещается", pdf.size > bytes.size / 2)
        } finally {
            repo.deleteEntry(entryId)
        }
    }
}
