package com.calendar.io.ui.screens

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun PostImageView(
    imageData: String,
    modifier: Modifier = Modifier,
    maxHeight: Dp = 260.dp,
    onClick: (() -> Unit)? = null
) {
    if (imageData.isBlank()) return

    var showFullScreen by remember { mutableStateOf(false) }

    val imageBitmap by produceState<ImageBitmap?>(initialValue = null, key1 = imageData) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val cleanBase64 = if (imageData.contains(",")) {
                    imageData.substringAfter(",")
                } else {
                    imageData
                }
                val bytes = Base64.decode(cleanBase64, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            }.getOrNull()
        }
    }

    if (imageBitmap != null) {
        val bmp = imageBitmap!!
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
    } else {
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
