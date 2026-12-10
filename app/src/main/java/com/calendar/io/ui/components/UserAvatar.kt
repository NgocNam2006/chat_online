package com.calendar.io.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.Base64
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.calendar.io.ui.theme.IndigoPrimary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.min

private object Base64BitmapLruCache {
    private val cache = object : LruCache<String, ImageBitmap>(96) {}

    fun get(key: String): ImageBitmap? = synchronized(cache) { cache.get(key) }

    fun put(key: String, bmp: ImageBitmap) {
        synchronized(cache) { cache.put(key, bmp) }
    }
}

internal suspend fun decodeBase64ImageCached(dataUrl: String): ImageBitmap? {
    if (!dataUrl.startsWith("data:image")) return null
    val cacheKey = "${dataUrl.length}_${dataUrl.hashCode()}"
    Base64BitmapLruCache.get(cacheKey)?.let { return it }

    return withContext(Dispatchers.IO) {
        runCatching {
            val base64Str = dataUrl.substringAfter("base64,", "")
            if (base64Str.isNotEmpty()) {
                val bytes = Base64.decode(base64Str, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()?.also {
                    Base64BitmapLruCache.put(cacheKey, it)
                }
            } else null
        }.getOrNull()
    }
}

@Composable
fun UserAvatarView(
    avatarData: String,
    size: Dp = 44.dp,
    emojiFontSize: TextUnit = 20.sp,
    backgroundColor: Color = IndigoPrimary.copy(alpha = 0.14f),
    modifier: Modifier = Modifier
) {
    val isHttpUrl = avatarData.startsWith("http://", ignoreCase = true) ||
        avatarData.startsWith("https://", ignoreCase = true)
    val isBase64 = avatarData.startsWith("data:image")

    val decodedBitmap by produceState<ImageBitmap?>(
        initialValue = if (isBase64) Base64BitmapLruCache.get("${avatarData.length}_${avatarData.hashCode()}") else null,
        key1 = avatarData
    ) {
        value = if (isBase64) decodeBase64ImageCached(avatarData) else null
    }

    Surface(
        shape = CircleShape,
        color = backgroundColor,
        modifier = modifier
            .size(size)
            .clip(CircleShape)
    ) {
        Box(contentAlignment = Alignment.Center) {
            when {
                isHttpUrl -> {
                    AsyncImage(
                        model = avatarData,
                        contentDescription = "Avatar",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                decodedBitmap != null -> {
                    Image(
                        bitmap = decodedBitmap!!,
                        contentDescription = "Avatar",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                else -> {
                    Text(
                        text = if (isBase64) "😀" else avatarData.ifBlank { "😀" }.take(2),
                        fontSize = emojiFontSize
                    )
                }
            }
        }
    }
}

@Composable
fun Base64ImageView(
    imageData: String,
    contentDescription: String = "",
    contentScale: ContentScale = ContentScale.Crop,
    modifier: Modifier = Modifier
) {
    val isHttpUrl = imageData.startsWith("http://", ignoreCase = true) ||
        imageData.startsWith("https://", ignoreCase = true)
    if (isHttpUrl) {
        AsyncImage(
            model = imageData,
            contentDescription = contentDescription,
            contentScale = contentScale,
            modifier = modifier
        )
        return
    }

    val bmp by produceState<ImageBitmap?>(
        initialValue = if (imageData.startsWith("data:image")) {
            Base64BitmapLruCache.get("${imageData.length}_${imageData.hashCode()}")
        } else null,
        key1 = imageData
    ) {
        value = decodeBase64ImageCached(imageData)
    }

    if (bmp != null) {
        Image(
            bitmap = bmp!!,
            contentDescription = contentDescription,
            contentScale = contentScale,
            modifier = modifier
        )
    }
}

private fun decodeSampledAndRotatedBitmap(context: Context, uri: Uri, reqMaxSide: Int): Bitmap? {
    val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { stream ->
        BitmapFactory.decodeStream(stream, null, boundsOpts)
    }
    val rawW = boundsOpts.outWidth
    val rawH = boundsOpts.outHeight
    var sampleSize = 1
    if (rawW > 0 && rawH > 0) {
        val longest = max(rawW, rawH)
        while ((longest / sampleSize) > reqMaxSide * 2) {
            sampleSize *= 2
        }
    }

    val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
    val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
        BitmapFactory.decodeStream(stream, null, decodeOpts)
    } ?: return null

    val orientation = runCatching {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            ExifInterface(stream).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        } ?: ExifInterface.ORIENTATION_NORMAL
    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

    val matrix = Matrix()
    when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
        ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
        ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
        else -> return decoded
    }

    return runCatching {
        Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
    }.getOrDefault(decoded)
}

fun encodeUriToAvatarDataUrl(context: Context, uri: Uri): String? {
    return runCatching {
        val rawBitmap = decodeSampledAndRotatedBitmap(context, uri, 220) ?: return null

        val minDim = min(rawBitmap.width, rawBitmap.height)
        val xOffset = (rawBitmap.width - minDim) / 2
        val yOffset = (rawBitmap.height - minDim) / 2
        val squared = Bitmap.createBitmap(rawBitmap, xOffset, yOffset, minDim, minDim)
        val scaled = Bitmap.createScaledBitmap(squared, 220, 220, true)

        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
        val base64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        "data:image/jpeg;base64,$base64"
    }.getOrNull()
}

fun encodeUriToPostImageDataUrl(context: Context, uri: Uri, maxSide: Int = 720): String? {
    return runCatching {
        val rawBitmap = decodeSampledAndRotatedBitmap(context, uri, maxSide) ?: return null

        val longest = max(rawBitmap.width, rawBitmap.height)
        val scale = if (longest > maxSide) maxSide.toFloat() / longest.toFloat() else 1f
        val targetW = (rawBitmap.width * scale).toInt().coerceAtLeast(1)
        val targetH = (rawBitmap.height * scale).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(rawBitmap, targetW, targetH, true)

        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 76, out)
        val base64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        "data:image/jpeg;base64,$base64"
    }.getOrNull()
}
