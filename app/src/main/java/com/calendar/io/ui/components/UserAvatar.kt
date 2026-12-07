package com.calendar.io.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calendar.io.ui.theme.IndigoPrimary
import java.io.ByteArrayOutputStream
import kotlin.math.min

@Composable
fun UserAvatarView(
    avatarData: String,
    size: Dp = 44.dp,
    emojiFontSize: TextUnit = 20.sp,
    backgroundColor: Color = IndigoPrimary.copy(alpha = 0.14f),
    modifier: Modifier = Modifier
) {
    val decodedBitmap = remember(avatarData) {
        if (avatarData.startsWith("data:image")) {
            runCatching {
                val base64Str = avatarData.substringAfter("base64,", "")
                if (base64Str.isNotEmpty()) {
                    val bytes = Base64.decode(base64Str, Base64.DEFAULT)
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                } else null
            }.getOrNull()
        } else null
    }

    Surface(
        shape = CircleShape,
        color = backgroundColor,
        modifier = modifier
            .size(size)
            .clip(CircleShape)
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (decodedBitmap != null) {
                Image(
                    bitmap = decodedBitmap,
                    contentDescription = "Avatar",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Text(
                    text = avatarData.ifBlank { "😀" }.take(2),
                    fontSize = emojiFontSize
                )
            }
        }
    }
}

fun encodeUriToAvatarDataUrl(context: Context, uri: Uri): String? {
    return runCatching {
        val rawBitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream)
        } ?: return null

        // Cắt vuông ở tâm và thu nhỏ về 200x200px để đồng bộ Firestore siêu nhanh
        val minDim = min(rawBitmap.width, rawBitmap.height)
        val xOffset = (rawBitmap.width - minDim) / 2
        val yOffset = (rawBitmap.height - minDim) / 2
        val squared = Bitmap.createBitmap(rawBitmap, xOffset, yOffset, minDim, minDim)
        val scaled = Bitmap.createScaledBitmap(squared, 200, 200, true)

        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 80, out)
        val base64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        "data:image/jpeg;base64,$base64"
    }.getOrNull()
}
