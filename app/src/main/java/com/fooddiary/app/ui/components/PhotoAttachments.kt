package com.fooddiary.app.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.fooddiary.app.data.PhotoImport
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Плитки редактора: файлы снимков в порядке строк черновика. [LOST_FILE] на месте
 * плитки значит «файл потерян» — показывать нечего, но крестик обязан остаться.
 */
data class PhotoTiles(val tiles: List<File>)

/**
 * Строка фото в черновике редактора.
 *
 * [photoId] — имя файла: у черновика это id временного кэша, у сохранённой
 * записи — id постоянного файла. Имя при переезде не меняется, поэтому
 * повторные сохранения (автосохранение) пишут в тот же файл. Разные хранилища,
 * поэтому и плитки читаются по-разному ([isNew] говорит, где искать).
 */
data class PhotoRowUi(
    val uid: Int,
    val photoId: String,
    val isNew: Boolean,
)

/** Сколько снимков максимум лежит на одной заметке. */
const val MAX_PHOTOS = 10

/**
 * Приложения к заметке: ряд квадратных превью и плитка «приложить ещё».
 *
 * Плитки идут потоком и переносятся, когда не влезают в ширину. [photos] —
 * снимки в порядке строк черновика: черновой кадр и кадр сохранённой записи
 * выглядят одинаково, и место в ряду у них общее.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PhotoAttachmentsField(
    /** Файлы снимков; [LOST_FILE] — файл потерян, такую плитку всё равно показываем. */
    photos: List<File>,
    onAddClick: () -> Unit,
    /** Тап по плитке: открыть снимок во весь экран (номер плитки). */
    onPhotoClick: (Int) -> Unit,
    onRemove: (File) -> Unit,
    modifier: Modifier = Modifier,
    maxPhotos: Int = MAX_PHOTOS,
) {
    val total = photos.size
    Column(modifier.fillMaxWidth()) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            photos.forEachIndexed { index, file ->
                PhotoTile(
                    number = index + 1,
                    file = file,
                    onClick = { onPhotoClick(index) },
                    onRemove = { onRemove(file) },
                )
            }
            if (total < maxPhotos) AddPhotoTile(onAddClick = onAddClick)
        }
        Text(
            text = if (total == 0) {
                "Фото к заметке — до $maxPhotos. Снимки сохраняются в приложении, оригинал не меняется."
            } else {
                "$total из $maxPhotos"
            },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

/** Плитка «приложить ещё»: значок фотоаппарата, тонкая рамка вместо заполнения. */
@Composable
private fun AddPhotoTile(onAddClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = Modifier
            .size(TILE_DP.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.9f), shape)
            .clickable(onClick = onAddClick),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                Icons.Default.AddAPhoto,
                contentDescription = "Приложить фото",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp),
            )
            Spacer(Modifier.width(4.dp))
            Text(
                "ещё фото",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/**
 * Квадратное превью: тап по нему открывает снимок во весь экран, крестик в
 * углу убирает плитку, номер слева объясняет порядок (он же «N / M» в просмотре).
 *
 * Оба кружка одного размера и на одном отступе от края — иначе пара «номер +
 * крестик» читается как два разных служебных знака. Красятся парой
 * inverseSurface/inverseOnSurface: она контрастна в любой теме, а полупрозрачный
 * чёрный над светлым снимком светлые же цифры и глотал.
 *
 * [LOST_FILE] означает «файл потерян» (кэш почистила система): плитку держим
 * серой — убирать её всё равно должен пользователь.
 */
@Composable
private fun PhotoTile(number: Int, file: File, onClick: () -> Unit, onRemove: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    val placeholderArgb = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.6f).toArgb()
    val lost = file === LOST_FILE
    // Декод вне UI-потока, но без produceState: lint не засчитывает присваивание
    // `value` внутри withContext (ProduceStateDoesNotAssignValue).
    val bitmap = remember(file) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(file) {
        bitmap.value = withContext(Dispatchers.IO) {
            val bytes = if (lost) null else runCatching { file.readBytes() }.getOrNull()
            if (bytes == null) {
                placeholderBitmap(PLACEHOLDER_PX, placeholderArgb)
            } else {
                decodePreviewBytes(bytes, TILE_DECODE_PX)
                    ?: placeholderBitmap(PLACEHOLDER_PX, placeholderArgb)
            }
        }
    }
    Box(
        modifier = Modifier
            .size(TILE_DP.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f), shape)
            .clickable(onClick = onClick),
    ) {
        bitmap.value?.let {
            Image(
                bitmap = it,
                contentDescription = "Приложенное фото",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        if (lost) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    "нет файла",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(5.dp)
                .size(CHIP_DP.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.inverseSurface),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                number.toString(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.inverseOnSurface,
            )
        }
        // Крестик: кружок ровно как у номера, но попадать по нему удобнее по
        // области чуть шире нарисованной — она прозрачная и края не двигает.
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(2.dp)
                .size(DELETE_TOUCH_DP.dp)
                .clickable(onClick = onRemove),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(CHIP_DP.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.inverseSurface),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Default.Close,
                    contentDescription = "Убрать фото",
                    tint = MaterialTheme.colorScheme.inverseOnSurface,
                    modifier = Modifier.size(13.dp),
                )
            }
        }
    }
}

private const val TILE_DP = 92
/** Номер и крестик — кружки одного размера, чтобы пара не спорила. */
private const val CHIP_DP = 20
/** Прозрачная область попадания крестика: чуть больше нарисованного кружка. */
private const val DELETE_TOUCH_DP = 26
private const val TILE_DECODE_PX = 400
private const val PLACEHOLDER_PX = 96

/**
 * Превью по байтам файла: кадр уменьшен до [maxSide] px по большой стороне.
 * Полный размер плитке не нужен, а большой снимок на 3–4 фото задерживал бы
 * прокрутку. Ужимаем точно, а не ступенью двойки: step-декод на 92 px плитке
 * давал бы то же мыло, что и в PDF.
 *
 * Ориентация по EXIF применяется здесь, а не при импорте: байты в хранилище
 * лежат как их отдала камера.
 *
 * null — содержимое не декодировалось.
 */
internal fun decodePreviewBytes(bytes: ByteArray, maxSide: Int): ImageBitmap? =
    runCatching { PhotoImport.decodeScaled(bytes, maxSide)?.asImageBitmap() }.getOrNull()

/** Однотонная плитка вместо битого декода — сетка не прыгает по высоте. */
internal fun placeholderBitmap(size: Int, argb: Int): ImageBitmap {
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    bmp.eraseColor(argb)
    return bmp.asImageBitmap()
}

/**
 * Маркер потерянного файла: снимка, которого на диске уже нет.
 * Отдельный экземпляр с заведомо не существующим путём — по нему и удаляют плитку.
 */
internal val LOST_FILE = File("lost-photo")
