package com.fooddiary.app.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fooddiary.app.data.Repository
import com.fooddiary.app.ui.theme.Unbounded
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Полоска фотографий записи в карточке дня: маленькие плитки и счётчик.
 *
 * Байты читаются с диска вне UI-потока; если снимок не декодировался или файл
 * пропал, на его месте остаётся серая плитка — карточка не меняет высоту.
 *
 * Плитки листаются пальцем по горизонтали (счётчик снаружи прокрутки, иначе
 * уезжает вместе с последними фото), карточка от этого шире не становится.
 *
 * [onClick] — тап по плитке (её номер в полоске): карточка дня нажимается
 * целиком, но снимок важнее — тап по плитке открывает просмотр.
 */
@Composable
fun EntryPhotoStrip(
    entryId: Long,
    fileNames: List<String>,
    repository: Repository,
    modifier: Modifier = Modifier,
    thumbDp: Int = 44,
    onClick: ((Int) -> Unit)? = null,
) {
    val placeholderArgb = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.7f).toArgb()
    val shape = RoundedCornerShape(8.dp)
    val scroll = rememberScrollState()

    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        // horizontalScroll: листает только по горизонтали (вертикальный жест
        // остаётся прокрутке страницы) и обрезает плитки по краю полоски.
        Row(
            Modifier
                .weight(1f)
                .horizontalScroll(scroll),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            fileNames.forEachIndexed { index, fileName ->
                // Декодим сами, а не через produceState: присваивание `value`
                // внутри withContext compose lint не засчитывает (ProduceStateDoesNotAssignValue).
                val bitmap = remember(entryId, fileName) { mutableStateOf<ImageBitmap?>(null) }
                LaunchedEffect(entryId, fileName) {
                    bitmap.value = withContext(Dispatchers.IO) {
                        val bytes = runCatching {
                            repository.photoFile(entryId, fileName)?.readBytes()
                        }.getOrNull()
                        if (bytes == null) {
                            placeholderBitmap(STRIP_PLACEHOLDER_PX, placeholderArgb)
                        } else {
                            decodePreviewBytes(bytes, STRIP_DECODE_PX)
                                ?: placeholderBitmap(STRIP_PLACEHOLDER_PX, placeholderArgb)
                        }
                    }
                }
                Box(
                    Modifier
                        .size(thumbDp.dp)
                        .clip(shape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f), shape)
                        .then(
                            if (onClick != null) {
                                Modifier.clickable { onClick(index) }
                            } else {
                                Modifier
                            },
                        ),
                ) {
                    bitmap.value?.let {
                        Image(
                            bitmap = it,
                            contentDescription = "Фото записи",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(thumbDp.dp),
                        )
                    }
                }
            }
        }
        Spacer(Modifier.width(8.dp))
        // Счётчик вместо слова: в карточке дня числа — свой голос, и он же
        // объясняет, что плиток может быть больше, чем видно.
        Text(
            text = "${fileNames.size}",
            fontFamily = Unbounded,
            fontWeight = FontWeight.Normal,
            fontSize = 15.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private const val STRIP_DECODE_PX = 200
private const val STRIP_PLACEHOLDER_PX = 64

/** Файл фото записи — наружу только для чтения превью. */
internal fun Repository.photoFileOrNull(entryId: Long, fileName: String): File? =
    photoFile(entryId, fileName)
