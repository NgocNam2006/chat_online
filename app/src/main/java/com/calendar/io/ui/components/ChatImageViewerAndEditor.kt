package com.calendar.io.ui.components

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.ColorMatrix as AndroidColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.URL

private val MessengerBlue = Color(0xFF2E89FF)
private val MessengerInputBg = Color(0xFF242526)
private val MessengerPlaceholder = Color(0xFFB0B3B8)

private val EDITOR_COLORS = listOf(
    Color.White,
    Color(0xFFEF4444),
    Color(0xFFFACC15),
    Color(0xFF22C55E),
    Color(0xFF2E89FF),
    Color(0xFFA855F7),
    Color.Black
)

private enum class ImageCropPreset(val label: String, val ratio: Float?) {
    ORIGINAL("Gốc", null),
    SQUARE("1:1", 1f),
    LANDSCAPE_4_3("4:3", 4f / 3f),
    PORTRAIT_3_4("3:4", 3f / 4f),
    WIDE_16_9("16:9", 16f / 9f)
}

private enum class ImageFilterPreset(val label: String) {
    NONE("Gốc"),
    BW("Đen trắng"),
    WARM("Ấm áp"),
    COOL("Lạnh"),
    VIVID("Rực rỡ"),
    SEPIA("Cổ điển")
}

private data class DrawStroke(
    val color: Color,
    val widthFraction: Float,
    val points: List<Offset> // tọa độ chuẩn hóa 0f..1f theo khung ảnh
)

private data class TextOverlayItem(
    val id: Long,
    val text: String,
    val color: Color,
    val normX: Float = 0.5f,
    val normY: Float = 0.5f
)

private fun buildAndroidColorMatrix(filter: ImageFilterPreset): AndroidColorMatrix {
    val cm = AndroidColorMatrix()
    when (filter) {
        ImageFilterPreset.NONE -> Unit
        ImageFilterPreset.BW -> cm.setSaturation(0f)
        ImageFilterPreset.WARM -> cm.set(
            floatArrayOf(
                1.14f, 0f, 0f, 0f, 10f,
                0f, 1.04f, 0f, 0f, 4f,
                0f, 0f, 0.88f, 0f, -6f,
                0f, 0f, 0f, 1f, 0f
            )
        )
        ImageFilterPreset.COOL -> cm.set(
            floatArrayOf(
                0.88f, 0f, 0f, 0f, -6f,
                0f, 1.02f, 0f, 0f, 2f,
                0f, 0f, 1.18f, 0f, 12f,
                0f, 0f, 0f, 1f, 0f
            )
        )
        ImageFilterPreset.VIVID -> {
            cm.setSaturation(1.45f)
            val contrast = AndroidColorMatrix(
                floatArrayOf(
                    1.12f, 0f, 0f, 0f, -12f,
                    0f, 1.12f, 0f, 0f, -12f,
                    0f, 0f, 1.12f, 0f, -12f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            cm.postConcat(contrast)
        }
        ImageFilterPreset.SEPIA -> cm.set(
            floatArrayOf(
                0.393f, 0.769f, 0.189f, 0f, 0f,
                0.349f, 0.686f, 0.168f, 0f, 0f,
                0.272f, 0.534f, 0.131f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            )
        )
    }
    return cm
}

suspend fun decodeChatImageToBitmap(imageData: String): Bitmap? = withContext(Dispatchers.IO) {
    if (imageData.isBlank()) return@withContext null
    runCatching {
        if (imageData.startsWith("http://") || imageData.startsWith("https://")) {
            URL(imageData).openStream().use { stream ->
                BitmapFactory.decodeStream(stream)
            }
        } else {
            val pureBase64 = if (imageData.contains(",")) {
                imageData.substringAfter(",")
            } else {
                imageData
            }
            val bytes = Base64.decode(pureBase64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }
    }.getOrNull()
}

private fun applyCropRotateFlip(
    source: Bitmap,
    rotationDegrees: Int,
    flipHorizontal: Boolean,
    cropPreset: ImageCropPreset
): Bitmap {
    val matrix = Matrix().apply {
        if (rotationDegrees != 0) postRotate(rotationDegrees.toFloat())
        if (flipHorizontal) postScale(-1f, 1f)
    }
    val rotated = if (rotationDegrees != 0 || flipHorizontal) {
        Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
    } else {
        source
    }

    val targetRatio = cropPreset.ratio ?: return rotated
    val w = rotated.width
    val h = rotated.height
    val currentRatio = w.toFloat() / h.toFloat()

    return if (currentRatio > targetRatio) {
        val newW = (h * targetRatio).toInt().coerceIn(1, w)
        val x = ((w - newW) / 2).coerceAtLeast(0)
        Bitmap.createBitmap(rotated, x, 0, newW, h)
    } else {
        val newH = (w / targetRatio).toInt().coerceIn(1, h)
        val y = ((h - newH) / 2).coerceAtLeast(0)
        Bitmap.createBitmap(rotated, 0, y, w, newH)
    }
}

private fun renderEditedBitmap(
    baseBitmap: Bitmap,
    filter: ImageFilterPreset,
    strokes: List<DrawStroke>,
    texts: List<TextOverlayItem>
): Bitmap {
    val maxSide = 1080
    val scaleFactor = if (maxOf(baseBitmap.width, baseBitmap.height) > maxSide) {
        maxSide.toFloat() / maxOf(baseBitmap.width, baseBitmap.height).toFloat()
    } else {
        1f
    }
    val outW = (baseBitmap.width * scaleFactor).toInt().coerceAtLeast(1)
    val outH = (baseBitmap.height * scaleFactor).toInt().coerceAtLeast(1)

    val result = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(result)

    val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    if (filter != ImageFilterPreset.NONE) {
        bitmapPaint.colorFilter = ColorMatrixColorFilter(buildAndroidColorMatrix(filter))
    }
    val scaledBase = if (outW != baseBitmap.width || outH != baseBitmap.height) {
        Bitmap.createScaledBitmap(baseBitmap, outW, outH, true)
    } else {
        baseBitmap
    }
    canvas.drawBitmap(scaledBase, 0f, 0f, bitmapPaint)

    // Vẽ các nét vẽ tay lên Bitmap
    strokes.forEach { stroke ->
        if (stroke.points.isNotEmpty()) {
            val drawPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = stroke.color.toArgb()
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
                strokeWidth = (stroke.widthFraction * outW).coerceAtLeast(4f)
            }
            if (stroke.points.size == 1) {
                val p = stroke.points.first()
                canvas.drawPoint(p.x * outW, p.y * outH, drawPaint)
            } else {
                val path = android.graphics.Path()
                val first = stroke.points.first()
                path.moveTo(first.x * outW, first.y * outH)
                for (i in 1 until stroke.points.size) {
                    val pt = stroke.points[i]
                    path.lineTo(pt.x * outW, pt.y * outH)
                }
                canvas.drawPath(path, drawPaint)
            }
        }
    }

    // Vẽ các dòng chữ chèn lên Bitmap
    texts.forEach { item ->
        val textSizePx = (outW * 0.062f).coerceIn(28f, 84f)
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = item.color.toArgb()
            textSize = textSizePx
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
            setShadowLayer(6f, 0f, 2f, AndroidColor.BLACK)
        }
        val x = item.normX * outW
        val y = item.normY * outH + textSizePx * 0.35f
        canvas.drawText(item.text, x, y, textPaint)
    }

    return result
}

fun encodeBitmapToChatDataUrl(bitmap: Bitmap): String {
    var working = bitmap
    val maxDim = 900
    if (maxOf(working.width, working.height) > maxDim) {
        val ratio = maxDim.toFloat() / maxOf(working.width, working.height).toFloat()
        working = Bitmap.createScaledBitmap(
            working,
            (working.width * ratio).toInt().coerceAtLeast(1),
            (working.height * ratio).toInt().coerceAtLeast(1),
            true
        )
    }

    var quality = 84
    var bytes: ByteArray
    do {
        val baos = ByteArrayOutputStream()
        working.compress(Bitmap.CompressFormat.JPEG, quality, baos)
        bytes = baos.toByteArray()
        quality -= 10
    } while (bytes.size > 420_000 && quality >= 40)

    val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
    return "data:image/jpeg;base64,$b64"
}

suspend fun saveBitmapToDeviceGallery(context: Context, bitmap: Bitmap): Result<String> = withContext(Dispatchers.IO) {
    runCatching {
        val fileName = "ChatOnline_${System.currentTimeMillis()}.jpg"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/ChatOnline")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("Không tạo được tệp ảnh trong thư viện")
            resolver.openOutputStream(uri)?.use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
            } ?: error("Không ghi được dữ liệu ảnh")
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            "Đã lưu ảnh vào Thư viện (Pictures/ChatOnline)"
        } else {
            @Suppress("DEPRECATION")
            val saved = MediaStore.Images.Media.insertImage(
                context.contentResolver,
                bitmap,
                fileName,
                "Ảnh từ Chat Online"
            )
            require(!saved.isNullOrBlank()) { "Không thể lưu ảnh về máy" }
            "Đã lưu ảnh vào Thư viện!"
        }
    }
}

// =============================================================================
// 1. TRÌNH XEM ẢNH TOÀN MÀN HÌNH KIỂU MESSENGER (ZOOM + LƯU + CHỈNH SỬA + NHẮN TIN)
// =============================================================================

@Composable
fun MessengerChatImageViewerDialog(
    imageData: String,
    senderName: String = "",
    canReply: Boolean = true,
    onDismiss: () -> Unit,
    onSendQuickReply: (String) -> Unit,
    onSendThumbUp: () -> Unit,
    onQuickReact: ((String) -> Unit)? = null,
    onSendEditedImage: ((String) -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var loadedBitmap by remember(imageData) { mutableStateOf<Bitmap?>(null) }
    var isLoading by remember(imageData) { mutableStateOf(true) }

    var scale by remember(imageData) { mutableFloatStateOf(1f) }
    var offset by remember(imageData) { mutableStateOf(Offset.Zero) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    var showChrome by remember { mutableStateOf(true) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showQuickEmojis by remember { mutableStateOf(false) }
    var showEditor by remember { mutableStateOf(false) }
    var replyInput by remember { mutableStateOf("") }

    LaunchedEffect(imageData) {
        isLoading = true
        loadedBitmap = decodeChatImageToBitmap(imageData)
        isLoading = false
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            // Vùng ảnh hỗ trợ phóng to 2 ngón, kéo vùng ảnh và chạm đúp zoom
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .onSizeChanged { containerSize = it }
                    .pointerInput(imageData) {
                        detectTapGestures(
                            onTap = {
                                showQuickEmojis = false
                                showChrome = !showChrome
                            },
                            onDoubleTap = {
                                if (scale > 1.05f) {
                                    scale = 1f
                                    offset = Offset.Zero
                                } else {
                                    scale = 2.6f
                                }
                            }
                        )
                    }
                    .pointerInput(imageData) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val newScale = (scale * zoom).coerceIn(1f, 5f)
                            scale = newScale
                            if (newScale <= 1.01f) {
                                offset = Offset.Zero
                            } else {
                                val maxX = (containerSize.width * (newScale - 1f)) / 2f
                                val maxY = (containerSize.height * (newScale - 1f)) / 2f
                                offset = Offset(
                                    x = (offset.x + pan.x).coerceIn(-maxX, maxX),
                                    y = (offset.y + pan.y).coerceIn(-maxY, maxY)
                                )
                            }
                        }
                    }
            ) {
                when {
                    isLoading -> {
                        CircularProgressIndicator(color = MessengerBlue)
                    }
                    loadedBitmap != null -> {
                        Image(
                            bitmap = loadedBitmap!!.asImageBitmap(),
                            contentDescription = "Xem ảnh",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer(
                                    scaleX = scale,
                                    scaleY = scale,
                                    translationX = offset.x,
                                    translationY = offset.y
                                )
                        )
                    }
                    else -> {
                        Text(
                            text = "Không thể hiển thị ảnh",
                            color = Color.White,
                            fontSize = 14.sp
                        )
                    }
                }
            }

            // Thanh công cụ phía trên giống Messenger: [X] ... [Chỉnh sửa] [Tải xuống] [⋮]
            if (showChrome) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.65f))
                        .statusBarsPadding()
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onDismiss) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Đóng",
                                tint = MessengerBlue,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        if (senderName.isNotBlank()) {
                            Column {
                                Text(
                                    text = senderName,
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (scale > 1.05f) {
                                    Text(
                                        text = "Thu phóng ${"%.1f".format(scale)}x",
                                        color = MessengerPlaceholder,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // Nút Chỉnh sửa ảnh
                        IconButton(
                            enabled = loadedBitmap != null,
                            onClick = { showEditor = true }
                        ) {
                            Icon(
                                imageVector = Icons.Default.PhotoFilter,
                                contentDescription = "Chỉnh sửa ảnh",
                                tint = MessengerBlue,
                                modifier = Modifier.size(25.dp)
                            )
                        }

                        // Nút Lưu ảnh về máy
                        IconButton(
                            enabled = loadedBitmap != null,
                            onClick = {
                                val bmp = loadedBitmap ?: return@IconButton
                                scope.launch {
                                    saveBitmapToDeviceGallery(context, bmp)
                                        .onSuccess { msg ->
                                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                        }
                                        .onFailure { err ->
                                            Toast.makeText(context, err.message ?: "Lỗi lưu ảnh", Toast.LENGTH_SHORT).show()
                                        }
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.Download,
                                contentDescription = "Tải xuống",
                                tint = MessengerBlue,
                                modifier = Modifier.size(26.dp)
                            )
                        }

                        // Nút Menu 3 chấm
                        Box {
                            IconButton(onClick = { showMoreMenu = true }) {
                                Icon(
                                    imageVector = Icons.Default.MoreVert,
                                    contentDescription = "Tùy chọn khác",
                                    tint = MessengerBlue,
                                    modifier = Modifier.size(25.dp)
                                )
                            }
                            DropdownMenu(
                                expanded = showMoreMenu,
                                onDismissRequest = { showMoreMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Chỉnh sửa ảnh") },
                                    leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null, tint = MessengerBlue) },
                                    onClick = {
                                        showMoreMenu = false
                                        if (loadedBitmap != null) showEditor = true
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Lưu về máy") },
                                    leadingIcon = { Icon(Icons.Default.SaveAlt, contentDescription = null, tint = MessengerBlue) },
                                    onClick = {
                                        showMoreMenu = false
                                        val bmp = loadedBitmap ?: return@DropdownMenuItem
                                        scope.launch {
                                            saveBitmapToDeviceGallery(context, bmp)
                                                .onSuccess { msg -> Toast.makeText(context, msg, Toast.LENGTH_SHORT).show() }
                                                .onFailure { err -> Toast.makeText(context, err.message ?: "Lỗi lưu ảnh", Toast.LENGTH_SHORT).show() }
                                        }
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Đặt lại thu phóng (1x)") },
                                    leadingIcon = { Icon(Icons.Default.ZoomOutMap, contentDescription = null) },
                                    onClick = {
                                        showMoreMenu = false
                                        scale = 1f
                                        offset = Offset.Zero
                                    }
                                )
                            }
                        }
                    }
                }

                // Thanh tương tác & Nhắn tin phía dưới giống Messenger
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.8f))
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(horizontal = 8.dp, vertical = 8.dp)
                ) {
                    if (showQuickEmojis && onQuickReact != null) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MessengerInputBg,
                            modifier = Modifier
                                .padding(start = 6.dp, bottom = 8.dp)
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                listOf("❤️", "😂", "😮", "😢", "👍", "🔥").forEach { emo ->
                                    Text(
                                        text = emo,
                                        fontSize = 22.sp,
                                        modifier = Modifier.clickable {
                                            showQuickEmojis = false
                                            onQuickReact(emo)
                                            Toast.makeText(context, "Đã thả cảm xúc $emo", Toast.LENGTH_SHORT).show()
                                        }
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        // Nút thả cảm xúc nhanh
                        IconButton(
                            onClick = {
                                if (onQuickReact != null) {
                                    showQuickEmojis = !showQuickEmojis
                                } else {
                                    Toast.makeText(context, "Không hỗ trợ cảm xúc cho ảnh này", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.AddReaction,
                                contentDescription = "Thả cảm xúc",
                                tint = MessengerBlue,
                                modifier = Modifier.size(25.dp)
                            )
                        }

                        // Nút mở nhanh Chỉnh sửa ảnh
                        IconButton(
                            enabled = loadedBitmap != null,
                            onClick = { showEditor = true },
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Image,
                                contentDescription = "Chỉnh sửa ảnh",
                                tint = MessengerBlue,
                                modifier = Modifier.size(25.dp)
                            )
                        }

                        // Ô nhập "Nhắn tin" màu tối bo tròn giống Messenger
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MessengerInputBg,
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .padding(horizontal = 4.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.CenterStart,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 16.dp)
                            ) {
                                if (replyInput.isEmpty()) {
                                    Text(
                                        text = if (canReply) "Nhắn tin" else "Không thể nhắn tin",
                                        color = MessengerPlaceholder,
                                        fontSize = 15.sp
                                    )
                                }
                                BasicTextField(
                                    value = replyInput,
                                    onValueChange = { replyInput = it },
                                    enabled = canReply,
                                    singleLine = true,
                                    textStyle = TextStyle(
                                        color = Color.White,
                                        fontSize = 15.sp
                                    ),
                                    cursorBrush = SolidColor(MessengerBlue),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }

                        // Nút Thích 👍 hoặc Gửi tin nhắn
                        IconButton(
                            enabled = canReply,
                            onClick = {
                                val text = replyInput.trim()
                                if (text.isNotEmpty()) {
                                    replyInput = ""
                                    onSendQuickReply(text)
                                    Toast.makeText(context, "Đã gửi phản hồi!", Toast.LENGTH_SHORT).show()
                                    onDismiss()
                                } else {
                                    onSendThumbUp()
                                    Toast.makeText(context, "Đã gửi 👍", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.size(42.dp)
                        ) {
                            Icon(
                                imageVector = if (replyInput.isNotBlank()) Icons.AutoMirrored.Filled.Send else Icons.Default.ThumbUp,
                                contentDescription = if (replyInput.isNotBlank()) "Gửi" else "Thích",
                                tint = if (canReply) MessengerBlue else Color.Gray,
                                modifier = Modifier.size(25.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showEditor && loadedBitmap != null) {
        ChatImageEditorDialog(
            sourceBitmap = loadedBitmap!!,
            confirmButtonLabel = if (canReply && onSendEditedImage != null) "Gửi ảnh" else "Lưu ảnh",
            onDismiss = { showEditor = false },
            onConfirmEdited = { editedBmp, encodedDataUrl ->
                scope.launch {
                    if (canReply && onSendEditedImage != null) {
                        onSendEditedImage(encodedDataUrl)
                        Toast.makeText(context, "Đã gửi ảnh đã chỉnh sửa!", Toast.LENGTH_SHORT).show()
                        showEditor = false
                        onDismiss()
                    } else {
                        saveBitmapToDeviceGallery(context, editedBmp)
                            .onSuccess { msg -> Toast.makeText(context, msg, Toast.LENGTH_SHORT).show() }
                            .onFailure { err -> Toast.makeText(context, err.message ?: "Lỗi lưu ảnh", Toast.LENGTH_SHORT).show() }
                        showEditor = false
                    }
                }
            }
        )
    }
}

// =============================================================================
// 2. TRÌNH CHỈNH SỬA ẢNH TRỰC TIẾP (CẮT, XOAY, LẬT, VẼ TAY, CHÈN CHỮ, BỘ LỌC)
// =============================================================================

@Composable
fun ChatImageEditorDialog(
    sourceBitmap: Bitmap,
    confirmButtonLabel: String = "Xong",
    onDismiss: () -> Unit,
    onConfirmEdited: (editedBitmap: Bitmap, encodedDataUrl: String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // 0: Cắt/Xoay | 1: Vẽ tay | 2: Chữ | 3: Bộ lọc
    var activeTool by remember { mutableIntStateOf(0) }
    var rotationDegrees by remember { mutableIntStateOf(0) }
    var flipHorizontal by remember { mutableStateOf(false) }
    var cropPreset by remember { mutableStateOf(ImageCropPreset.ORIGINAL) }
    var filterPreset by remember { mutableStateOf(ImageFilterPreset.NONE) }

    var brushColor by remember { mutableStateOf(Color(0xFFEF4444)) }
    var brushWidthFraction by remember { mutableFloatStateOf(0.012f) }
    var strokes by remember { mutableStateOf<List<DrawStroke>>(emptyList()) }
    var currentStrokePoints by remember { mutableStateOf<List<Offset>>(emptyList()) }

    var textOverlays by remember { mutableStateOf<List<TextOverlayItem>>(emptyList()) }
    var showAddTextDialog by remember { mutableStateOf(false) }

    var previewBoxSize by remember { mutableStateOf(IntSize.Zero) }
    var isExporting by remember { mutableStateOf(false) }

    val transformedBitmap by produceState(
        initialValue = sourceBitmap,
        sourceBitmap,
        rotationDegrees,
        flipHorizontal,
        cropPreset
    ) {
        value = withContext(Dispatchers.Default) {
            applyCropRotateFlip(sourceBitmap, rotationDegrees, flipHorizontal, cropPreset)
        }
    }

    val liveColorFilter = remember(filterPreset) {
        if (filterPreset == ImageFilterPreset.NONE) null
        else ColorFilter.colorMatrix(ColorMatrix(buildAndroidColorMatrix(filterPreset).array))
    }

    val imageAspect = remember(transformedBitmap) {
        (transformedBitmap.width.toFloat() / transformedBitmap.height.toFloat()).coerceIn(0.35f, 2.8f)
    }

    Dialog(
        onDismissRequest = { if (!isExporting) onDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF0A0A0C))
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Thanh trên cùng trình chỉnh sửa
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                IconButton(enabled = !isExporting, onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Hủy", tint = Color.White)
                }

                Text(
                    text = "Chỉnh sửa ảnh",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        enabled = !isExporting,
                        onClick = {
                            isExporting = true
                            scope.launch {
                                val finalBmp = withContext(Dispatchers.Default) {
                                    renderEditedBitmap(transformedBitmap, filterPreset, strokes, textOverlays)
                                }
                                saveBitmapToDeviceGallery(context, finalBmp)
                                    .onSuccess { msg -> Toast.makeText(context, msg, Toast.LENGTH_SHORT).show() }
                                    .onFailure { err -> Toast.makeText(context, err.message ?: "Lỗi lưu ảnh", Toast.LENGTH_SHORT).show() }
                                isExporting = false
                            }
                        }
                    ) {
                        Icon(Icons.Default.Download, contentDescription = "Lưu về máy", tint = MessengerBlue)
                    }

                    Button(
                        enabled = !isExporting,
                        onClick = {
                            isExporting = true
                            scope.launch {
                                val (finalBmp, encoded) = withContext(Dispatchers.Default) {
                                    val rendered = renderEditedBitmap(transformedBitmap, filterPreset, strokes, textOverlays)
                                    rendered to encodeBitmapToChatDataUrl(rendered)
                                }
                                isExporting = false
                                onConfirmEdited(finalBmp, encoded)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MessengerBlue),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                        shape = RoundedCornerShape(50)
                    ) {
                        if (isExporting) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                        } else {
                            Text(confirmButtonLabel, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    }
                }
            }

            // Vùng xem trước ảnh + lớp vẽ tay + lớp chữ kéo thả
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .aspectRatio(imageAspect)
                        .clip(RoundedCornerShape(10.dp))
                        .onSizeChanged { previewBoxSize = it }
                        .pointerInput(activeTool, brushColor, brushWidthFraction, previewBoxSize) {
                            if (activeTool == 1) {
                                detectDragGestures(
                                    onDragStart = { start ->
                                        if (previewBoxSize.width > 0 && previewBoxSize.height > 0) {
                                            val nx = (start.x / previewBoxSize.width).coerceIn(0f, 1f)
                                            val ny = (start.y / previewBoxSize.height).coerceIn(0f, 1f)
                                            currentStrokePoints = listOf(Offset(nx, ny))
                                        }
                                    },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        if (previewBoxSize.width > 0 && previewBoxSize.height > 0) {
                                            val nx = (change.position.x / previewBoxSize.width).coerceIn(0f, 1f)
                                            val ny = (change.position.y / previewBoxSize.height).coerceIn(0f, 1f)
                                            currentStrokePoints = currentStrokePoints + Offset(nx, ny)
                                        }
                                    },
                                    onDragEnd = {
                                        if (currentStrokePoints.isNotEmpty()) {
                                            strokes = strokes + DrawStroke(
                                                color = brushColor,
                                                widthFraction = brushWidthFraction,
                                                points = currentStrokePoints
                                            )
                                            currentStrokePoints = emptyList()
                                        }
                                    },
                                    onDragCancel = {
                                        currentStrokePoints = emptyList()
                                    }
                                )
                            }
                        }
                ) {
                    Image(
                        bitmap = transformedBitmap.asImageBitmap(),
                        contentDescription = "Xem trước chỉnh sửa",
                        contentScale = ContentScale.FillBounds,
                        colorFilter = liveColorFilter,
                        modifier = Modifier.fillMaxSize()
                    )

                    // Lớp vẽ tay tự do
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val allStrokes = if (currentStrokePoints.isNotEmpty()) {
                            strokes + DrawStroke(brushColor, brushWidthFraction, currentStrokePoints)
                        } else {
                            strokes
                        }
                        allStrokes.forEach { st ->
                            if (st.points.size == 1) {
                                val pt = st.points.first()
                                drawCircle(
                                    color = st.color,
                                    radius = (st.widthFraction * size.width) / 2f,
                                    center = Offset(pt.x * size.width, pt.y * size.height)
                                )
                            } else if (st.points.size > 1) {
                                val path = Path().apply {
                                    val first = st.points.first()
                                    moveTo(first.x * size.width, first.y * size.height)
                                    for (i in 1 until st.points.size) {
                                        val pt = st.points[i]
                                        lineTo(pt.x * size.width, pt.y * size.height)
                                    }
                                }
                                drawPath(
                                    path = path,
                                    color = st.color,
                                    style = Stroke(
                                        width = (st.widthFraction * size.width).coerceAtLeast(3f),
                                        cap = StrokeCap.Round,
                                        join = StrokeJoin.Round
                                    )
                                )
                            }
                        }
                    }

                    // Lớp chữ có thể kéo thả tự do
                    textOverlays.forEach { item ->
                        val offsetX = if (previewBoxSize.width > 0) {
                            (item.normX - 0.5f) * previewBoxSize.width
                        } else 0f
                        val offsetY = if (previewBoxSize.height > 0) {
                            (item.normY - 0.5f) * previewBoxSize.height
                        } else 0f

                        Box(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .graphicsLayer(
                                    translationX = offsetX,
                                    translationY = offsetY
                                )
                                .pointerInput(item.id, previewBoxSize) {
                                    detectDragGestures { change, dragAmount ->
                                        change.consume()
                                        if (previewBoxSize.width > 0 && previewBoxSize.height > 0) {
                                            textOverlays = textOverlays.map { existing ->
                                                if (existing.id == item.id) {
                                                    existing.copy(
                                                        normX = (existing.normX + dragAmount.x / previewBoxSize.width).coerceIn(0.08f, 0.92f),
                                                        normY = (existing.normY + dragAmount.y / previewBoxSize.height).coerceIn(0.08f, 0.92f)
                                                    )
                                                } else existing
                                            }
                                        }
                                    }
                                }
                                .background(Color.Black.copy(alpha = 0.28f), RoundedCornerShape(8.dp))
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = item.text,
                                color = item.color,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 18.sp
                            )
                        }
                    }
                }
            }

            // Bảng điều khiển chi tiết theo công cụ đang chọn
            Surface(
                color = Color(0xFF18191A),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    when (activeTool) {
                        0 -> {
                            // Công cụ Cắt & Xoay
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                OutlinedButton(
                                    onClick = { rotationDegrees = (rotationDegrees + 90) % 360 },
                                    border = BorderStroke(1.dp, Color(0xFF3A3B3C)),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.RotateRight, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Xoay 90°", color = Color.White, fontSize = 12.sp)
                                }
                                OutlinedButton(
                                    onClick = { flipHorizontal = !flipHorizontal },
                                    border = BorderStroke(1.dp, Color(0xFF3A3B3C)),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.Flip, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Lật ngang", color = Color.White, fontSize = 12.sp)
                                }
                            }
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(ImageCropPreset.entries) { preset ->
                                    FilterChip(
                                        selected = cropPreset == preset,
                                        onClick = { cropPreset = preset },
                                        label = { Text(preset.label, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                                    )
                                }
                            }
                        }

                        1 -> {
                            // Công cụ Vẽ tay
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    EDITOR_COLORS.forEach { c ->
                                        Box(
                                            modifier = Modifier
                                                .size(26.dp)
                                                .clip(CircleShape)
                                                .background(c)
                                                .border(
                                                    width = if (brushColor == c) 2.5.dp else 1.dp,
                                                    color = if (brushColor == c) MessengerBlue else Color.Gray,
                                                    shape = CircleShape
                                                )
                                                .clickable { brushColor = c }
                                        )
                                    }
                                }
                                Row {
                                    IconButton(
                                        enabled = strokes.isNotEmpty(),
                                        onClick = { strokes = strokes.dropLast(1) },
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(Icons.Default.Undo, contentDescription = "Hoàn tác", tint = Color.White)
                                    }
                                    IconButton(
                                        enabled = strokes.isNotEmpty(),
                                        onClick = { strokes = emptyList() },
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(Icons.Default.Delete, contentDescription = "Xóa vẽ", tint = Color(0xFFEF4444))
                                    }
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("Nét vẽ:", color = MessengerPlaceholder, fontSize = 12.sp)
                                listOf("Mảnh" to 0.007f, "Vừa" to 0.013f, "Đậm" to 0.024f).forEach { (label, frac) ->
                                    FilterChip(
                                        selected = brushWidthFraction == frac,
                                        onClick = { brushWidthFraction = frac },
                                        label = { Text(label, fontSize = 11.sp) }
                                    )
                                }
                            }
                        }

                        2 -> {
                            // Công cụ Chèn chữ
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Button(
                                    onClick = { showAddTextDialog = true },
                                    colors = ButtonDefaults.buttonColors(containerColor = MessengerBlue),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.TextFields, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Thêm dòng chữ", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                                if (textOverlays.isNotEmpty()) {
                                    OutlinedButton(
                                        onClick = { textOverlays = textOverlays.dropLast(1) },
                                        border = BorderStroke(1.dp, Color(0xFF3A3B3C))
                                    ) {
                                        Text("Xóa chữ cuối", color = Color(0xFFEF4444), fontSize = 12.sp)
                                    }
                                }
                            }
                            Text(
                                text = "Kéo ngón tay trực tiếp vào dòng chữ trên ảnh để di chuyển vị trí.",
                                color = MessengerPlaceholder,
                                fontSize = 11.sp
                            )
                        }

                        3 -> {
                            // Công cụ Bộ lọc màu
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(ImageFilterPreset.entries) { f ->
                                    FilterChip(
                                        selected = filterPreset == f,
                                        onClick = { filterPreset = f },
                                        label = { Text(f.label, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = Color(0xFF2D2E30))

                    // Hàng chuyển 4 chế độ chỉnh sửa chính
                    Row(
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        EditorTabItem(
                            icon = Icons.Default.Crop,
                            label = "Cắt & Xoay",
                            selected = activeTool == 0,
                            onClick = { activeTool = 0 }
                        )
                        EditorTabItem(
                            icon = Icons.Default.Brush,
                            label = "Vẽ tay",
                            selected = activeTool == 1,
                            onClick = { activeTool = 1 }
                        )
                        EditorTabItem(
                            icon = Icons.Default.TextFields,
                            label = "Chèn chữ",
                            selected = activeTool == 2,
                            onClick = { activeTool = 2 }
                        )
                        EditorTabItem(
                            icon = Icons.Default.AutoFixHigh,
                            label = "Bộ lọc",
                            selected = activeTool == 3,
                            onClick = { activeTool = 3 }
                        )
                    }
                }
            }
        }
    }

    if (showAddTextDialog) {
        var textInput by remember { mutableStateOf("") }
        var pickedColor by remember { mutableStateOf(Color.White) }

        AlertDialog(
            onDismissRequest = { showAddTextDialog = false },
            title = { Text("Thêm chữ lên ảnh", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = textInput,
                        onValueChange = { if (it.length <= 60) textInput = it },
                        placeholder = { Text("Nhập nội dung chữ...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        EDITOR_COLORS.forEach { c ->
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(c)
                                    .border(
                                        width = if (pickedColor == c) 2.5.dp else 1.dp,
                                        color = if (pickedColor == c) MessengerBlue else Color.Gray,
                                        shape = CircleShape
                                    )
                                    .clickable { pickedColor = c }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = textInput.isNotBlank(),
                    onClick = {
                        textOverlays = textOverlays + TextOverlayItem(
                            id = System.currentTimeMillis(),
                            text = textInput.trim(),
                            color = pickedColor
                        )
                        showAddTextDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MessengerBlue)
                ) {
                    Text("Thêm", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddTextDialog = false }) { Text("Hủy") }
            }
        )
    }
}

@Composable
private fun EditorTabItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (selected) MessengerBlue else Color(0xFFB0B3B8),
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            color = if (selected) MessengerBlue else Color(0xFFB0B3B8),
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
        )
    }
}
