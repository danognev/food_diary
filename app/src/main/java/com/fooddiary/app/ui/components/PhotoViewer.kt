package com.fooddiary.app.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.fooddiary.app.ui.theme.numStyle
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Просмотр приложенных снимков во весь экран: листается свайпом, закрывается
 * крестиком или «назад».
 *
 * Фон всегда тёмный: так снимок виден в любом оформлении, и светлая карточка
 * редактора не просвечивает через поля тёмной фотографии.
 *
 * [photos] — снимки в том же порядке, что и плитки; null означает «файл
 * потерян», такая страница остаётся на месте и объясняет себя сама.
 */
@Composable
fun PhotoViewer(
    photos: List<File?>,
    startIndex: Int,
    onDismiss: () -> Unit,
) {
    if (photos.isEmpty()) return
    val pager = rememberPagerState(
        initialPage = startIndex.coerceIn(0, photos.lastIndex),
        pageCount = { photos.size },
    )
    // Широкий диалог: Material-диалог узкий, а снимку нужно всё окно.
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(ViewerBackdrop),
        ) {
            HorizontalPager(state = pager, modifier = Modifier.fillMaxSize()) { page ->
                ViewerPhoto(photos.getOrNull(page))
            }
            // Крестик — явный выход; свайп занят листанием, поэтому тап по
            // снимку специально ничего не делает (иначе закрытие ловилось бы
            // вместо перелистывания).
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(10.dp)
                    .size(44.dp)
                    .background(Color.White.copy(alpha = 0.16f), RoundedCornerShape(22.dp))
                    .clickable(onClick = onDismiss),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Default.Close,
                    contentDescription = "Закрыть просмотр",
                    tint = Color.White,
                    modifier = Modifier.size(22.dp),
                )
            }
            if (photos.size > 1) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = 18.dp)
                        .background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(20.dp))
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = "${pager.currentPage + 1} / ${photos.size}",
                        style = numStyle(15.sp, FontWeight.Normal),
                        color = Color.White,
                    )
                }
            }
        }
    }
}

/** Одна страница: снимок целиком, большой декод вне UI-потока. */
@Composable
private fun ViewerPhoto(file: File?) {
    val lost = file == null || file === LOST_FILE
    val bitmap = remember(file) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(file) {
        bitmap.value = withContext(Dispatchers.IO) {
            val bytes = if (lost) null else runCatching { file?.readBytes() }.getOrNull()
            bytes?.let { decodePreviewBytes(it, VIEWER_DECODE_PX) }
        }
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val shown = bitmap.value
        when {
            lost -> Text(
                "файл потерян",
                style = numStyle(15.sp, FontWeight.Normal),
                color = Color.White.copy(alpha = 0.7f),
            )
            shown != null -> Image(
                bitmap = shown,
                contentDescription = "Фотография",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
            else -> CircularProgressIndicator(
                color = Color.White.copy(alpha = 0.7f),
                strokeWidth = 2.dp,
                modifier = Modifier.size(28.dp),
            )
        }
    }
}

/**
 * Просмотрщик показывает кадр так, как он лежит в файле: 2560 px по большой
 * стороне — это больше, чем экран в нативном разрешении, и меньше, чем даёт
 * камера. Мерить меньше — значит тянуть вверх на полном экране.
 */
private const val VIEWER_DECODE_PX = 2560

private val ViewerBackdrop = Color(0xFF07090C)
