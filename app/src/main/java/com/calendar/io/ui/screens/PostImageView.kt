package com.calendar.io.ui.screens

import android.graphics.BitmapFactory
import android.util.Base64
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private object PostImageBitmapLruCache {
    private val cache = object : LruCache<String, ImageBitmap>(44) {}

    fun keyFor(data: String): String = "${data.length}_${data.hashCode()}"

    fun get(key: String): ImageBitmap? = synchronized(cache) { cache.get(key) }

    fun put(key: String, bmp: ImageBitmap) {
        synchronized(cache) { cache.put(key, bmp) }
    }
}

private sealed interface PostImgLoadState {
    data object Loading : PostImgLoadState
    data class Ready(val bitmap: ImageBitmap) : PostImgLoadState
    data object Failed : PostImgLoadState
}

@Composable
fun PostImageView(
    imageData: String,
    modifier: Modifier = Modifier,
    maxHeight: Dp = 260.dp,
    onClick: (() -> Unit)? = null
) {
    if (imageData.isBlank()) return

    var showFullScreen by remember { mutableStateOf(false) }
    val isHttpUrl = imageData.startsWith("http://", ignoreCase = true) ||
        imageData.startsWith("https://", ignoreCase = true)

    if (isHttpUrl) {
        AsyncImage(
            model = imageData,
            contentDescription = "Hình ảnh đính kèm",
            contentScale = ContentScale.Crop,
            modifier = modifier
                .fillMaxWidth()
                .heightIn(max = maxHeight)
                .clip(RoundedCornerShape(12.dp))
                .clickable {
                    if (onClick != null) onClick() else showFullScreen = true
                }
        )
        if (showFullScreen) {
            AlertDialog(
                onDismissRequest = { showFullScreen = false },
                confirmButton = {
                    TextButton(onClick = { showFullScreen = false }) { Text("Đóng") }
                },
                text = {
                    AsyncImage(
                        model = imageData,
                        contentDescription = "Xem ảnh đầy đủ",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 460.dp)
                            .clip(RoundedCornerShape(10.dp))
                    )
                }
            )
        }
        return
    }

    val cacheKey = remember(imageData) { PostImageBitmapLruCache.keyFor(imageData) }
    val cachedNow = remember(cacheKey) { PostImageBitmapLruCache.get(cacheKey) }

    val loadState by produceState<PostImgLoadState>(
        initialValue = if (cachedNow != null) PostImgLoadState.Ready(cachedNow) else PostImgLoadState.Loading,
        key1 = cacheKey
    ) {
        if (cachedNow != null) {
            value = PostImgLoadState.Ready(cachedNow)
            return@produceState
        }
        val decoded = withContext(Dispatchers.IO) {
            runCatching {
                val cleanBase64 = if (imageData.contains(",")) {
                    imageData.substringAfter(",")
                } else {
                    imageData
                }
                val bytes = Base64.decode(cleanBase64, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()?.also {
                    PostImageBitmapLruCache.put(cacheKey, it)
                }
            }.getOrNull()
        }
        value = if (decoded != null) PostImgLoadState.Ready(decoded) else PostImgLoadState.Failed
    }

    when (val state = loadState) {
        is PostImgLoadState.Ready -> {
            val bmp = state.bitmap
            Image(
                bitmap = bmp,
                contentDescription = "Hình ảnh đính kèm",
                contentScale = ContentScale.Crop,
                modifier = modifier
                    .fillMaxWidth()
                    .heightIn(max = maxHeight)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable {
                        if (onClick != null) onClick() else showFullScreen = true
                    }
            )

            if (showFullScreen) {
                AlertDialog(
                    onDismissRequest = { showFullScreen = false },
                    confirmButton = {
                        TextButton(onClick = { showFullScreen = false }) {
                            Text("Đóng")
                        }
                    },
                    text = {
                        Image(
                            bitmap = bmp,
                            contentDescription = "Xem ảnh đầy đủ",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 460.dp)
                                .clip(RoundedCornerShape(10.dp))
                        )
                    }
                )
            }
        }

        PostImgLoadState.Loading -> {
            Box(
                contentAlignment = Alignment.Center,
                modifier = modifier
                    .fillMaxWidth()
                    .height(140.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            ) {
                CircularProgressIndicator(
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(24.dp)
                )
            }
        }

        PostImgLoadState.Failed -> {
            Box(
                contentAlignment = Alignment.Center,
                modifier = modifier
                    .fillMaxWidth()
                    .heightIn(min = 80.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.Gray.copy(alpha = 0.15f))
                    .padding(12.dp)
            ) {
                Text(
                    text = "🖼️ Không thể tải hình ảnh",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
