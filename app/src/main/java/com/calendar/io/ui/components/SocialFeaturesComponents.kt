package com.calendar.io.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.util.Base64
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.calendar.io.data.*
import com.calendar.io.model.SocialPost
import com.calendar.io.model.UserAccount
import com.calendar.io.model.UserRole
import com.calendar.io.ui.theme.DangerRed
import com.calendar.io.ui.theme.FacebookBlue
import com.calendar.io.ui.theme.IndigoPrimary
import com.calendar.io.ui.theme.TealAccent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// =============================================================================
// 1. TÍCH XANH XÁC MINH (VERIFIED BADGE)
// =============================================================================

@Composable
fun VerifiedBadgeIcon(
    isVerified: Boolean,
    size: Dp = 15.dp,
    modifier: Modifier = Modifier
) {
    if (!isVerified) return
    Icon(
        imageVector = Icons.Default.Verified,
        contentDescription = "Tài khoản đã xác minh",
        tint = FacebookBlue,
        modifier = modifier
            .padding(start = 4.dp)
            .size(size)
    )
}

// =============================================================================
// 2. TIN 24 GIỜ (STORIES BAR KIỂU FACEBOOK + TẠO TIN + TRÌNH XEM TOÀN MÀN HÌNH)
// =============================================================================

@Composable
fun StoriesBarSection(
    currentUser: UserAccount,
    stories: List<StoryItem>,
    onCreateStoryClick: () -> Unit,
    onOpenStory: (StoryItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val surfaceColor = MaterialTheme.colorScheme.surface
    val cardBorderColor = Color(0xFFE4E6EB)

    LazyRow(
        modifier = modifier
            .fillMaxWidth()
            .background(surfaceColor),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Thẻ Tạo tin kiểu Facebook (ảnh tràn 2/3 trên + nút + xanh dương bo viền trắng)
        item(key = "create_story_card") {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = surfaceColor,
                border = BorderStroke(1.dp, cardBorderColor),
                modifier = Modifier
                    .width(114.dp)
                    .height(198.dp)
                    .clickable { onCreateStoryClick() }
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(130.dp)
                                .background(Color(0xFFE7F3FF))
                        ) {
                            if (currentUser.avatarUrl.startsWith("data:image") ||
                                currentUser.avatarUrl.startsWith("http://") ||
                                currentUser.avatarUrl.startsWith("https://")
                            ) {
                                Base64ImageView(
                                    imageData = currentUser.avatarUrl,
                                    contentDescription = "Ảnh đại diện",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                UserAvatarView(
                                    avatarData = currentUser.avatarUrl,
                                    size = 76.dp,
                                    emojiFontSize = 36.sp
                                )
                            }
                        }

                        Box(
                            contentAlignment = Alignment.BottomCenter,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .background(surfaceColor)
                                .padding(bottom = 10.dp)
                        ) {
                            Text(
                                text = "Tạo tin",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    Surface(
                        shape = CircleShape,
                        color = FacebookBlue,
                        border = BorderStroke(3.dp, surfaceColor),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .offset(y = 110.dp)
                            .size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = "Tạo tin",
                                tint = Color.White,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }
            }
        }

        items(stories, key = { it.id }) { story ->
            val seen = story.viewerIds.contains(currentUser.id)
            val ringColor = if (seen) Color(0xFFCBD5E1) else FacebookBlue

            Surface(
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, cardBorderColor),
                modifier = Modifier
                    .width(114.dp)
                    .height(198.dp)
                    .clickable { onOpenStory(story) }
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(story.bgColorHex))
                ) {
                    if (story.imageUrl.isNotBlank()) {
                        Base64ImageView(
                            imageData = story.imageUrl,
                            contentDescription = "Story",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            Color.Black.copy(alpha = 0.12f),
                                            Color.Transparent,
                                            Color.Black.copy(alpha = 0.65f)
                                        )
                                    )
                                )
                        )
                    } else if (story.textContent.isNotBlank()) {
                        Surface(
                            color = Color.White,
                            shape = RoundedCornerShape(14.dp),
                            shadowElevation = 2.dp,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(horizontal = 10.dp)
                        ) {
                            Text(
                                text = story.textContent,
                                color = Color(0xFF050505),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
                            )
                        }
                    }

                    // Avatar vòng xanh dương góc trên trái giống Facebook
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
                            .size(40.dp)
                            .clip(CircleShape)
                            .border(2.5.dp, ringColor, CircleShape)
                            .padding(3.dp)
                    ) {
                        UserAvatarView(avatarData = story.authorAvatar, size = 34.dp, emojiFontSize = 14.sp)
                    }

                    Text(
                        text = story.authorName,
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        lineHeight = 15.sp,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(horizontal = 8.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun CreateStoryDialog(
    currentUser: UserAccount,
    onDismiss: () -> Unit,
    onPublished: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var textContent by remember { mutableStateOf("") }
    var imageBase64 by remember { mutableStateOf("") }
    var selectedBg by remember { mutableLongStateOf(STORY_BG_COLORS.first()) }
    var isSaving by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val encoded = withContext(Dispatchers.IO) {
                    encodeUriToPostImageDataUrl(context, uri, 720)
                }
                if (encoded != null) imageBase64 = encoded
                else Toast.makeText(context, "Không đọc được ảnh đã chọn", Toast.LENGTH_SHORT).show()
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tạo Tin 24 giờ", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(170.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(selectedBg))
                ) {
                    if (imageBase64.isNotBlank()) {
                        Base64ImageView(
                            imageData = imageBase64,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    if (textContent.isNotBlank()) {
                        Surface(
                            color = Color.Black.copy(alpha = if (imageBase64.isNotBlank()) 0.45f else 0f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.padding(12.dp)
                        ) {
                            Text(
                                text = textContent,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                    } else if (imageBase64.isBlank()) {
                        Text("Xem trước Tin của bạn", color = Color.White.copy(alpha = 0.8f), fontSize = 13.sp)
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    STORY_BG_COLORS.forEach { colorHex ->
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color(colorHex))
                                .border(
                                    width = if (selectedBg == colorHex) 2.5.dp else 1.dp,
                                    color = if (selectedBg == colorHex) Color.Black else Color.White,
                                    shape = CircleShape
                                )
                                .clickable { selectedBg = colorHex }
                        )
                    }
                }

                OutlinedTextField(
                    value = textContent,
                    onValueChange = { if (it.length <= 160) textContent = it },
                    placeholder = { Text("Viết trạng thái cho Tin 24h...") },
                    maxLines = 3,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { picker.launch("image/*") },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Chọn ảnh", fontSize = 12.sp)
                    }
                    if (imageBase64.isNotBlank()) {
                        OutlinedButton(onClick = { imageBase64 = "" }) {
                            Text("Bỏ ảnh", color = DangerRed, fontSize = 12.sp)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isSaving && (textContent.isNotBlank() || imageBase64.isNotBlank()),
                onClick = {
                    isSaving = true
                    scope.launch {
                        SocialRepository.createStory(
                            authorId = currentUser.id,
                            authorName = currentUser.displayName.ifBlank { "Thành viên" },
                            authorAvatar = currentUser.avatarUrl.ifBlank { "😀" },
                            textContent = textContent,
                            imageUrl = imageBase64,
                            bgColorHex = selectedBg
                        ).onSuccess {
                            Toast.makeText(context, "Đã đăng Tin 24 giờ!", Toast.LENGTH_SHORT).show()
                            onPublished()
                        }.onFailure {
                            Toast.makeText(context, it.message ?: "Lỗi đăng tin", Toast.LENGTH_SHORT).show()
                        }
                        isSaving = false
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary)
            ) {
                Text(if (isSaving) "Đang đăng..." else "Đăng Tin", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Hủy") }
        }
    )
}

@Composable
fun StoryViewerDialog(
    story: StoryItem,
    currentUser: UserAccount,
    allUsers: List<UserAccount>,
    onDismiss: () -> Unit,
    onDeleteStory: (String) -> Unit
) {
    var progress by remember(story.id) { mutableFloatStateOf(0f) }
    var showViewersSheet by remember { mutableStateOf(false) }
    val canDelete = story.authorId == currentUser.id || currentUser.role == UserRole.ADMIN
    val timeStr = remember(story.createdAt) {
        SimpleDateFormat("HH:mm dd/MM", Locale.getDefault()).format(Date(story.createdAt))
    }

    LaunchedEffect(story.id) {
        SocialRepository.markStoryViewed(story.id, currentUser.id)
        val steps = 60
        for (i in 1..steps) {
            if (!showViewersSheet) {
                progress = i / steps.toFloat()
            }
            delay(100L)
        }
        if (!showViewersSheet) onDismiss()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(story.bgColorHex))
        ) {
            if (story.imageUrl.isNotBlank()) {
                Base64ImageView(
                    imageData = story.imageUrl,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            }

            if (story.textContent.isNotBlank()) {
                Surface(
                    color = if (story.imageUrl.isNotBlank()) Color.Black.copy(alpha = 0.5f) else Color.Transparent,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 24.dp)
                ) {
                    Text(
                        text = story.textContent,
                        color = Color.White,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }

            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                LinearProgressIndicator(
                    progress = { progress },
                    color = Color.White,
                    trackColor = Color.White.copy(alpha = 0.35f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(50))
                )
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    UserAvatarView(avatarData = story.authorAvatar, size = 36.dp, emojiFontSize = 16.sp)
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(story.authorName, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text(timeStr, color = Color.White.copy(alpha = 0.8f), fontSize = 11.sp)
                    }
                    if (canDelete) {
                        IconButton(onClick = { onDeleteStory(story.id) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Xóa tin", tint = Color.White)
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Đóng", tint = Color.White)
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(50),
                color = Color.Black.copy(alpha = 0.5f),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .navigationBarsPadding()
                    .padding(16.dp)
                    .clickable { showViewersSheet = true }
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Icon(Icons.Default.Visibility, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("${story.viewerIds.size} người xem", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    if (showViewersSheet) {
        val viewers = remember(allUsers, story.viewerIds) {
            allUsers.filter { story.viewerIds.contains(it.id) }
        }
        AlertDialog(
            onDismissRequest = { showViewersSheet = false },
            title = { Text("Người đã xem Tin (${story.viewerIds.size})", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (viewers.isEmpty()) {
                        Text("Chưa có dữ liệu người xem", fontSize = 13.sp, color = Color.Gray)
                    } else {
                        viewers.forEach { u ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                UserAvatarView(avatarData = u.avatarUrl, size = 32.dp, emojiFontSize = 14.sp)
                                Spacer(Modifier.width(8.dp))
                                Text(u.displayName, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showViewersSheet = false }) { Text("Đóng") }
            }
        )
    }
}

// =============================================================================
// 3. 6 BIỂU CẢM BÀI VIẾT (FACEBOOK REACTIONS PICKER)
// =============================================================================

@Composable
fun PostReactionPickerPopup(
    onSelectEmoji: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 6.dp,
        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
        modifier = modifier
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            POST_REACTIONS.forEach { emoji ->
                Text(
                    text = emoji,
                    fontSize = 24.sp,
                    modifier = Modifier
                        .clickable { onSelectEmoji(emoji) }
                        .padding(horizontal = 2.dp)
                )
            }
        }
    }
}

// =============================================================================
// 4. LƯỚI NHIỀU ẢNH (ALBUM) + XEM TOÀN MÀN HÌNH PHÓNG TO (PINCH-TO-ZOOM)
// =============================================================================

@Composable
fun MultiImageAlbumGrid(
    images: List<String>,
    onImageClick: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val clean = remember(images) { images.filter { it.isNotBlank() } }
    if (clean.isEmpty()) return

    when (clean.size) {
        1 -> {
            Base64ImageView(
                imageData = clean[0],
                contentDescription = "Ảnh bài viết",
                contentScale = ContentScale.FillWidth,
                modifier = modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .clickable { onImageClick(0) }
            )
        }
        2 -> {
            Row(
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                modifier = modifier.fillMaxWidth().height(230.dp)
            ) {
                clean.forEachIndexed { idx, img ->
                    Base64ImageView(
                        imageData = img,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable { onImageClick(idx) }
                    )
                }
            }
        }
        else -> {
            Column(
                verticalArrangement = Arrangement.spacedBy(3.dp),
                modifier = modifier.fillMaxWidth()
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier.fillMaxWidth().height(165.dp)
                ) {
                    Base64ImageView(
                        imageData = clean[0],
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable { onImageClick(0) }
                    )
                    Base64ImageView(
                        imageData = clean[1],
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable { onImageClick(1) }
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier.fillMaxWidth().height(165.dp)
                ) {
                    Base64ImageView(
                        imageData = clean[2],
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable { onImageClick(2) }
                    )
                    if (clean.size >= 4) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clickable { onImageClick(3) }
                        ) {
                            Base64ImageView(
                                imageData = clean[3],
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            if (clean.size > 4) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Color.Black.copy(alpha = 0.5f))
                                ) {
                                    Text(
                                        text = "+${clean.size - 4}",
                                        color = Color.White,
                                        fontSize = 22.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun FullScreenZoomImageDialog(
    images: List<String>,
    initialIndex: Int = 0,
    onDismiss: () -> Unit
) {
    var currentIndex by remember { mutableIntStateOf(initialIndex.coerceIn(0, (images.size - 1).coerceAtLeast(0))) }
    var scale by remember(currentIndex) { mutableFloatStateOf(1f) }
    var offset by remember(currentIndex) { mutableStateOf(Offset.Zero) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            if (images.isNotEmpty()) {
                Base64ImageView(
                    imageData = images[currentIndex],
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(currentIndex) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                scale = (scale * zoom).coerceIn(1f, 4f)
                                offset = if (scale > 1f) offset + pan else Offset.Zero
                            }
                        }
                        .graphicsLayer(
                            scaleX = scale,
                            scaleY = scale,
                            translationX = offset.x,
                            translationY = offset.y
                        )
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(12.dp)
            ) {
                Text(
                    text = "${currentIndex + 1} / ${images.size}",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Đóng", tint = Color.White)
                }
            }

            if (images.size > 1) {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(16.dp)
                ) {
                    FilledTonalButton(
                        enabled = currentIndex > 0,
                        onClick = { currentIndex-- }
                    ) {
                        Text("Ảnh trước")
                    }
                    FilledTonalButton(
                        enabled = currentIndex < images.lastIndex,
                        onClick = { currentIndex++ }
                    ) {
                        Text("Ảnh sau")
                    }
                }
            }
        }
    }
}

// =============================================================================
// 5. BÌNH LUẬN BOTTOMSHEET + TRẢ LỜI LỒNG NHAU + LIKE + @MENTION
// =============================================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NestedCommentsBottomSheet(
    post: SocialPost,
    currentUser: UserAccount,
    allUsers: List<UserAccount>,
    verifiedMap: Map<String, UserSocialMeta>,
    onAddLegacyComment: (String) -> Unit,
    onOpenProfile: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val comments by remember(post.id) {
        SocialRepository.observeNestedComments(post.id)
    }.collectAsState(initial = emptyList())

    var commentInput by remember { mutableStateOf("") }
    var replyingTo by remember { mutableStateOf<NestedComment?>(null) }

    val rootComments = remember(comments) { comments.filter { it.parentCommentId.isBlank() } }
    val repliesByParent = remember(comments) {
        comments.filter { it.parentCommentId.isNotBlank() }.groupBy { it.parentCommentId }
    }

    val mentionSuggestions = remember(commentInput, allUsers) {
        val lastToken = commentInput.substringAfterLast(" ")
        if (lastToken.startsWith("@") && lastToken.length >= 2) {
            val q = lastToken.removePrefix("@")
            allUsers.filter {
                it.username.contains(q, ignoreCase = true) || it.displayName.contains(q, ignoreCase = true)
            }.take(4)
        } else emptyList()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 6.dp)
        ) {
            Text(
                text = "Bình luận (${comments.size})",
                fontWeight = FontWeight.ExtraBold,
                fontSize = 17.sp,
                modifier = Modifier.padding(bottom = 8.dp)
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 180.dp, max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (rootComments.isEmpty()) {
                    item {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp)
                        ) {
                            Text("Chưa có bình luận nào. Hãy là người đầu tiên!", color = Color(0xFF64748B), fontSize = 13.sp)
                        }
                    }
                } else {
                    items(rootComments, key = { it.id }) { root ->
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            SingleNestedCommentRow(
                                comment = root,
                                currentUser = currentUser,
                                isVerified = verifiedMap[root.authorId]?.isVerified == true,
                                isReplyIndent = false,
                                onOpenProfile = onOpenProfile,
                                onToggleLike = {
                                    scope.launch {
                                        SocialRepository.toggleLikeNestedComment(
                                            commentId = root.id,
                                            userId = currentUser.id,
                                            currentlyLiked = root.likedBy.contains(currentUser.id)
                                        )
                                    }
                                },
                                onReply = { replyingTo = root },
                                onDelete = {
                                    scope.launch { SocialRepository.deleteNestedComment(root.id) }
                                }
                            )

                            val childReplies = repliesByParent[root.id].orEmpty()
                            childReplies.forEach { reply ->
                                SingleNestedCommentRow(
                                    comment = reply,
                                    currentUser = currentUser,
                                    isVerified = verifiedMap[reply.authorId]?.isVerified == true,
                                    isReplyIndent = true,
                                    onOpenProfile = onOpenProfile,
                                    onToggleLike = {
                                        scope.launch {
                                            SocialRepository.toggleLikeNestedComment(
                                                commentId = reply.id,
                                                userId = currentUser.id,
                                                currentlyLiked = reply.likedBy.contains(currentUser.id)
                                            )
                                        }
                                    },
                                    onReply = {
                                        replyingTo = root.copy(authorName = reply.authorName)
                                    },
                                    onDelete = {
                                        scope.launch { SocialRepository.deleteNestedComment(reply.id) }
                                    }
                                )
                            }
                        }
                    }
                }
            }

            if (mentionSuggestions.isNotEmpty()) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(vertical = 4.dp)
                ) {
                    items(mentionSuggestions, key = { it.id }) { u ->
                        AssistChip(
                            onClick = {
                                val prefix = commentInput.substringBeforeLast("@")
                                commentInput = "$prefix@${u.username} "
                            },
                            label = { Text("@${u.username} (${u.displayName})", fontSize = 11.sp) }
                        )
                    }
                }
            }

            if (replyingTo != null) {
                Surface(
                    color = IndigoPrimary.copy(alpha = 0.1f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "Đang trả lời ${replyingTo!!.authorName}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = IndigoPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { replyingTo = null }, modifier = Modifier.size(24.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "Hủy", modifier = Modifier.size(15.dp))
                        }
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 12.dp)
            ) {
                OutlinedTextField(
                    value = commentInput,
                    onValueChange = { commentInput = it },
                    placeholder = { Text("Viết bình luận (dùng @ để nhắc tên)...", fontSize = 13.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(6.dp))
                FilledIconButton(
                    enabled = commentInput.isNotBlank(),
                    onClick = {
                        val text = commentInput.trim()
                        val targetReply = replyingTo
                        commentInput = ""
                        replyingTo = null
                        scope.launch {
                            SocialRepository.addNestedComment(
                                postId = post.id,
                                parentCommentId = targetReply?.id.orEmpty(),
                                replyToName = targetReply?.authorName.orEmpty(),
                                authorId = currentUser.id,
                                authorName = currentUser.displayName.ifBlank { "Thành viên" },
                                authorAvatar = currentUser.avatarUrl.ifBlank { "😀" },
                                content = text
                            )
                            onAddLegacyComment(text)
                        }
                    },
                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = IndigoPrimary)
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Gửi", tint = Color.White)
                }
            }
        }
    }
}

@Composable
private fun SingleNestedCommentRow(
    comment: NestedComment,
    currentUser: UserAccount,
    isVerified: Boolean,
    isReplyIndent: Boolean,
    onOpenProfile: (String) -> Unit,
    onToggleLike: () -> Unit,
    onReply: () -> Unit,
    onDelete: () -> Unit
) {
    val isLiked = comment.likedBy.contains(currentUser.id)
    val canDelete = comment.authorId == currentUser.id || currentUser.role == UserRole.ADMIN
    val timeStr = remember(comment.timestamp) {
        SimpleDateFormat("HH:mm dd/MM", Locale.getDefault()).format(Date(comment.timestamp))
    }

    Row(
        verticalAlignment = Alignment.Top,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = if (isReplyIndent) 34.dp else 0.dp)
    ) {
        UserAvatarView(
            avatarData = comment.authorAvatar,
            size = if (isReplyIndent) 26.dp else 32.dp,
            emojiFontSize = if (isReplyIndent) 12.sp else 14.sp,
            modifier = Modifier.clickable { onOpenProfile(comment.authorId) }
        )
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable { onOpenProfile(comment.authorId) }
                    ) {
                        Text(comment.authorName, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        VerifiedBadgeIcon(isVerified = isVerified, size = 13.dp)
                    }
                    if (comment.replyToName.isNotBlank()) {
                        Text(
                            text = "↪ ${comment.replyToName}",
                            fontSize = 11.sp,
                            color = IndigoPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Text(comment.content, fontSize = 13.sp)
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = 8.dp, top = 3.dp)
            ) {
                Text(timeStr, fontSize = 10.sp, color = Color(0xFF64748B))
                Text(
                    text = if (comment.likedBy.isNotEmpty()) "Thích (${comment.likedBy.size})" else "Thích",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isLiked) IndigoPrimary else Color(0xFF64748B),
                    modifier = Modifier.clickable { onToggleLike() }
                )
                Text(
                    text = "Trả lời",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF64748B),
                    modifier = Modifier.clickable { onReply() }
                )
                if (canDelete) {
                    Text(
                        text = "Xóa",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = DangerRed,
                        modifier = Modifier.clickable { onDelete() }
                    )
                }
            }
        }
    }
}

// =============================================================================
// 6. CHIA SẺ KÈM TRẠNG THÁI (QUOTE SHARE) & BÁO CÁO VI PHẠM (REPORT)
// =============================================================================

@Composable
fun QuoteShareDialog(
    post: SocialPost,
    onDismiss: () -> Unit,
    onConfirmShare: (note: String, privacy: PostPrivacy) -> Unit
) {
    var note by remember { mutableStateOf("") }
    var privacy by remember { mutableStateOf(PostPrivacy.PUBLIC) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Chia sẻ bài viết", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PostPrivacy.entries.forEach { p ->
                        FilterChip(
                            selected = privacy == p,
                            onClick = { privacy = p },
                            label = { Text(p.label, fontSize = 11.sp) }
                        )
                    }
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    placeholder = { Text("Viết cảm nghĩ của bạn về bài viết này...") },
                    maxLines = 3,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFF8FAFC),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(post.authorName, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = IndigoPrimary)
                        Text(
                            text = post.content.ifBlank { "[Bài viết hình ảnh]" },
                            fontSize = 12.sp,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirmShare(note, privacy) },
                colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary)
            ) {
                Text("Chia sẻ ngay", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Hủy") }
        }
    )
}

@Composable
fun ReportContentDialog(
    targetTitle: String,
    onDismiss: () -> Unit,
    onSubmitReason: (String) -> Unit
) {
    val presets = listOf(
        "Spam / Quảng cáo gây phiền toái",
        "Ngôn từ xúc phạm / Quấy rối",
        "Nội dung nhạy cảm / Không phù hợp",
        "Thông tin sai sự thật / Lừa đảo"
    )
    var selectedReason by remember { mutableStateOf(presets.first()) }
    var customReason by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Báo cáo $targetTitle", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                presets.forEach { reason ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedReason = reason }
                    ) {
                        RadioButton(selected = selectedReason == reason, onClick = { selectedReason = reason })
                        Text(reason, fontSize = 13.sp)
                    }
                }
                OutlinedTextField(
                    value = customReason,
                    onValueChange = { customReason = it },
                    placeholder = { Text("Chi tiết thêm (không bắt buộc)...") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val full = if (customReason.isNotBlank()) "$selectedReason - $customReason" else selectedReason
                    onSubmitReason(full)
                },
                colors = ButtonDefaults.buttonColors(containerColor = DangerRed)
            ) {
                Text("Gửi báo cáo", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Hủy") }
        }
    )
}

// =============================================================================
// 7. GỢI Ý KẾT BẠN (HIỂN THỊ BẠN CHUNG)
// =============================================================================

@Composable
fun FriendSuggestionsRow(
    currentUser: UserAccount,
    allUsers: List<UserAccount>,
    verifiedMap: Map<String, UserSocialMeta>,
    onOpenProfile: (String) -> Unit,
    onAddFriendClick: (UserAccount) -> Unit,
    modifier: Modifier = Modifier
) {
    val suggestions = remember(allUsers, currentUser.id, currentUser.friendIds, currentUser.blockedIds) {
        allUsers.filter { u ->
            u.id != currentUser.id &&
                !currentUser.friendIds.contains(u.id) &&
                !currentUser.blockedIds.contains(u.id) &&
                !u.isBanned
        }.sortedByDescending { u ->
            u.friendIds.count { currentUser.friendIds.contains(it) }
        }.take(10)
    }

    if (suggestions.isEmpty()) return

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .padding(vertical = 10.dp)
    ) {
        Text(
            text = "Những người bạn có thể biết",
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(suggestions, key = { it.id }) { user ->
                val mutualCount = remember(user.friendIds, currentUser.friendIds) {
                    user.friendIds.count { currentUser.friendIds.contains(it) }
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, Color(0xFFE4E6EB)),
                    modifier = Modifier.width(138.dp)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenProfile(user.id) }
                            .padding(10.dp)
                    ) {
                        UserAvatarView(avatarData = user.avatarUrl, size = 56.dp, emojiFontSize = 24.sp)
                        Spacer(Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = user.displayName,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            VerifiedBadgeIcon(isVerified = verifiedMap[user.id]?.isVerified == true, size = 13.dp)
                        }
                        Text(
                            text = if (mutualCount > 0) "$mutualCount bạn chung" else "@${user.username}",
                            fontSize = 11.sp,
                            color = Color(0xFF65676B),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = { onAddFriendClick(user) },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = FacebookBlue),
                            modifier = Modifier.fillMaxWidth().height(32.dp)
                        ) {
                            Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Kết bạn", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

// =============================================================================
// 8. HỘI NHÓM CỘNG ĐỒNG (FACEBOOK GROUPS)
// =============================================================================

@Composable
fun CommunityGroupsDialog(
    currentUser: UserAccount,
    verifiedMap: Map<String, UserSocialMeta>,
    onOpenProfile: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val groups by remember { SocialRepository.observeCommunityGroups() }.collectAsState(initial = emptyList())
    var selectedGroup by remember { mutableStateOf<CommunityGroup?>(null) }
    var showCreateGroup by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.background,
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.88f)
        ) {
            val activeGroup = groups.find { it.id == selectedGroup?.id } ?: selectedGroup
            if (activeGroup != null) {
                CommunityGroupFeedPane(
                    group = activeGroup,
                    currentUser = currentUser,
                    verifiedMap = verifiedMap,
                    onBack = { selectedGroup = null },
                    onOpenProfile = {
                        onDismiss()
                        onOpenProfile(it)
                    }
                )
            } else {
                Column(modifier = Modifier.fillMaxSize().padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Groups, contentDescription = null, tint = IndigoPrimary)
                        Spacer(Modifier.width(8.dp))
                        Text("Hội nhóm cộng đồng", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, modifier = Modifier.weight(1f))
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "Đóng")
                        }
                    }

                    Button(
                        onClick = { showCreateGroup = true },
                        colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Tạo hội nhóm mới", fontWeight = FontWeight.Bold)
                    }

                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        if (groups.isEmpty()) {
                            item {
                                Text(
                                    "Chưa có hội nhóm nào. Hãy tạo cộng đồng đầu tiên!",
                                    color = Color(0xFF64748B),
                                    fontSize = 13.sp,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        } else {
                            items(groups, key = { it.id }) { grp ->
                                val joined = grp.memberIds.contains(currentUser.id)
                                Card(
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { selectedGroup = grp }
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(12.dp)
                                    ) {
                                        Text(grp.iconEmoji, fontSize = 26.sp)
                                        Spacer(Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(grp.name, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                            Text(
                                                text = "${grp.memberIds.size} thành viên • ${grp.description.ifBlank { "Cộng đồng mở" }}",
                                                fontSize = 12.sp,
                                                color = Color(0xFF64748B),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        FilledTonalButton(
                                            onClick = {
                                                scope.launch {
                                                    SocialRepository.toggleJoinCommunityGroup(grp.id, currentUser.id, joined)
                                                    Toast.makeText(
                                                        context,
                                                        if (joined) "Đã rời nhóm" else "Đã tham gia ${grp.name}",
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                }
                                            },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                                        ) {
                                            Text(if (joined) "Đã vào" else "Tham gia", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateGroup) {
        var name by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        var emoji by remember { mutableStateOf("🌐") }
        val icons = listOf("🌐", "🎮", "📚", "🎵", "📸", "⚽")

        AlertDialog(
            onDismissRequest = { showCreateGroup = false },
            title = { Text("Tạo hội nhóm mới", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Tên hội nhóm") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Mô tả chủ đề") }, maxLines = 2, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        icons.forEach { ic ->
                            Surface(
                                shape = CircleShape,
                                color = if (emoji == ic) IndigoPrimary.copy(alpha = 0.2f) else Color(0xFFF1F5F9),
                                modifier = Modifier.size(34.dp).clickable { emoji = ic }
                            ) {
                                Box(contentAlignment = Alignment.Center) { Text(ic, fontSize = 16.sp) }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = name.isNotBlank(),
                    onClick = {
                        scope.launch {
                            SocialRepository.createCommunityGroup(
                                name = name,
                                description = desc,
                                iconEmoji = emoji,
                                creatorId = currentUser.id,
                                creatorName = currentUser.displayName
                            ).onSuccess {
                                showCreateGroup = false
                                Toast.makeText(context, "Đã tạo hội nhóm!", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary)
                ) { Text("Tạo nhóm") }
            },
            dismissButton = { TextButton(onClick = { showCreateGroup = false }) { Text("Hủy") } }
        )
    }
}

@Composable
private fun CommunityGroupFeedPane(
    group: CommunityGroup,
    currentUser: UserAccount,
    verifiedMap: Map<String, UserSocialMeta>,
    onBack: () -> Unit,
    onOpenProfile: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val posts by remember(group.id) { SocialRepository.observeCommunityGroupPosts(group.id) }.collectAsState(initial = emptyList())
    val joined = group.memberIds.contains(currentUser.id)
    var postText by remember { mutableStateOf("") }
    var imageBase64 by remember { mutableStateOf("") }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val enc = withContext(Dispatchers.IO) { encodeUriToPostImageDataUrl(context, uri, 680) }
                if (enc != null) imageBase64 = enc
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, contentDescription = "Quay lại") }
            Text("${group.iconEmoji} ${group.name}", fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.weight(1f))
            FilledTonalButton(
                onClick = {
                    scope.launch { SocialRepository.toggleJoinCommunityGroup(group.id, currentUser.id, joined) }
                }
            ) {
                Text(if (joined) "Rời nhóm" else "Tham gia", fontSize = 11.sp)
            }
        }

        if (joined) {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = postText,
                        onValueChange = { postText = it },
                        placeholder = { Text("Đăng bài vào ${group.name}...") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (imageBase64.isNotBlank()) {
                        Base64ImageView(imageData = imageBase64, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().height(120.dp).clip(RoundedCornerShape(10.dp)))
                    }
                    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        TextButton(onClick = { picker.launch("image/*") }) {
                            Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Ảnh", fontSize = 12.sp)
                        }
                        Button(
                            enabled = postText.isNotBlank() || imageBase64.isNotBlank(),
                            onClick = {
                                val content = postText
                                val img = imageBase64
                                postText = ""
                                imageBase64 = ""
                                scope.launch {
                                    SocialRepository.createCommunityGroupPost(
                                        groupId = group.id,
                                        authorId = currentUser.id,
                                        authorName = currentUser.displayName,
                                        authorAvatar = currentUser.avatarUrl,
                                        content = content,
                                        imageUrl = img
                                    )
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary)
                        ) { Text("Đăng", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                    }
                }
            }
        }

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            items(posts, key = { it.id }) { p ->
                val isLiked = p.likedBy.contains(currentUser.id)
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable { onOpenProfile(p.authorId) }
                        ) {
                            UserAvatarView(avatarData = p.authorAvatar, size = 32.dp, emojiFontSize = 14.sp)
                            Spacer(Modifier.width(8.dp))
                            Text(p.authorName, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            VerifiedBadgeIcon(isVerified = verifiedMap[p.authorId]?.isVerified == true, size = 13.dp)
                        }
                        if (p.content.isNotBlank()) Text(p.content, fontSize = 14.sp)
                        if (p.imageUrl.isNotBlank()) {
                            Base64ImageView(imageData = p.imageUrl, contentScale = ContentScale.FillWidth, modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp).clip(RoundedCornerShape(10.dp)))
                        }
                        TextButton(
                            onClick = {
                                scope.launch {
                                    SocialRepository.toggleLikeCommunityGroupPost(p.id, currentUser.id, isLiked)
                                }
                            }
                        ) {
                            Icon(
                                imageVector = if (isLiked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                contentDescription = null,
                                tint = if (isLiked) DangerRed else Color(0xFF64748B),
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("${p.likedBy.size} Thích", fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}

// =============================================================================
// 9. CHỈ BÁO "ĐANG NHẬP..." + GHI/PHÁT TIN NHẮN THOẠI (VOICE) + SHIMMER
// =============================================================================

@Composable
fun TypingIndicatorBanner(
    typingUsers: List<TypingUserInfo>,
    modifier: Modifier = Modifier
) {
    if (typingUsers.isEmpty()) return
    val infinite = rememberInfiniteTransition(label = "typing")
    val alpha by infinite.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(600),
            repeatMode = RepeatMode.Reverse
        ),
        label = "typingAlpha"
    )
    val label = if (typingUsers.size == 1) {
        "${typingUsers.first().userName} đang soạn tin..."
    } else {
        "${typingUsers.joinToString(", ") { it.userName }} đang soạn tin..."
    }
    Text(
        text = "✍️ $label",
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        color = IndigoPrimary.copy(alpha = alpha),
        modifier = modifier.padding(horizontal = 8.dp, vertical = 2.dp)
    )
}

@Composable
fun VoiceRecorderIconButton(
    enabled: Boolean,
    onVoiceRecorded: (audioBase64: String, durationSec: Int) -> Unit
) {
    val context = LocalContext.current
    var isRecording by remember { mutableStateOf(false) }
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var outputFile by remember { mutableStateOf<File?>(null) }
    var startTimeMs by remember { mutableLongStateOf(0L) }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            Toast.makeText(context, "Cần quyền Micro để gửi tin nhắn thoại", Toast.LENGTH_SHORT).show()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { recorder?.stop() }
            runCatching { recorder?.release() }
        }
    }

    IconButton(
        enabled = enabled,
        onClick = {
            if (!isRecording) {
                val hasPerm = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                if (!hasPerm) {
                    permLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    return@IconButton
                }
                val started = runCatching {
                    val file = File(context.cacheDir, "rec_${System.currentTimeMillis()}.m4a")
                    @Suppress("DEPRECATION")
                    val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(context) else MediaRecorder()
                    mr.setAudioSource(MediaRecorder.AudioSource.MIC)
                    mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                    mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                    mr.setAudioEncodingBitRate(24_000)
                    mr.setAudioSamplingRate(16_000)
                    mr.setOutputFile(file.absolutePath)
                    mr.prepare()
                    mr.start()
                    recorder = mr
                    outputFile = file
                    startTimeMs = System.currentTimeMillis()
                    true
                }.getOrDefault(false)

                if (started) {
                    isRecording = true
                    Toast.makeText(context, "Đang ghi âm... Bấm lại để gửi", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "Không thể bật ghi âm trên thiết bị này", Toast.LENGTH_SHORT).show()
                }
            } else {
                isRecording = false
                val dur = ((System.currentTimeMillis() - startTimeMs) / 1000L).toInt().coerceAtLeast(1)
                val file = outputFile
                runCatching { recorder?.stop() }
                runCatching { recorder?.release() }
                recorder = null
                if (file != null && file.exists()) {
                    val bytes = runCatching { file.readBytes() }.getOrNull()
                    file.delete()
                    if (bytes != null && bytes.size <= 450_000) {
                        val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                        onVoiceRecorded(b64, dur)
                    } else {
                        Toast.makeText(context, "Đoạn ghi âm quá dài (tối đa ~45 giây)", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        },
        modifier = Modifier.size(38.dp)
    ) {
        Icon(
            imageVector = if (isRecording) Icons.Default.Stop else Icons.Default.Mic,
            contentDescription = if (isRecording) "Dừng & Gửi thoại" else "Ghi âm",
            tint = if (isRecording) DangerRed else IndigoPrimary
        )
    }
}

@Composable
fun VoiceMessagePlayerChip(
    voice: VoiceMessageItem,
    isMine: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var isPlaying by remember { mutableStateOf(false) }
    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }

    DisposableEffect(voice.id) {
        onDispose {
            runCatching { mediaPlayer?.stop() }
            runCatching { mediaPlayer?.release() }
        }
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isMine) IndigoPrimary else MaterialTheme.colorScheme.surface,
        shadowElevation = 1.dp,
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .clickable {
                    if (isPlaying) {
                        runCatching { mediaPlayer?.stop() }
                        runCatching { mediaPlayer?.release() }
                        mediaPlayer = null
                        isPlaying = false
                    } else {
                        runCatching {
                            val bytes = Base64.decode(voice.audioBase64, Base64.DEFAULT)
                            val tempFile = File(context.cacheDir, "play_${voice.id}.m4a")
                            tempFile.writeBytes(bytes)
                            val mp = MediaPlayer().apply {
                                setDataSource(tempFile.absolutePath)
                                prepare()
                                setOnCompletionListener {
                                    isPlaying = false
                                    runCatching { release() }
                                    mediaPlayer = null
                                }
                                start()
                            }
                            mediaPlayer = mp
                            isPlaying = true
                        }.onFailure {
                            Toast.makeText(context, "Không phát được tin nhắn thoại", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
                .padding(horizontal = 10.dp, vertical = 7.dp)
        ) {
            Icon(
                imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                contentDescription = "Phát thoại",
                tint = if (isMine) Color.White else IndigoPrimary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = "🎙️ Tin nhắn thoại • ${voice.durationSec}s",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (isMine) Color.White else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
fun ShimmerPostPlaceholder(modifier: Modifier = Modifier) {
    val infinite = rememberInfiniteTransition(label = "shimmer")
    val alpha by infinite.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.65f,
        animationSpec = infiniteRepeatable(tween(800), RepeatMode.Reverse),
        label = "shimmerAlpha"
    )
    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.size(40.dp).clip(CircleShape).background(Color.Gray.copy(alpha = alpha)))
                Spacer(Modifier.width(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(modifier = Modifier.width(120.dp).height(12.dp).clip(RoundedCornerShape(6.dp)).background(Color.Gray.copy(alpha = alpha)))
                    Box(modifier = Modifier.width(75.dp).height(10.dp).clip(RoundedCornerShape(6.dp)).background(Color.Gray.copy(alpha = alpha)))
                }
            }
            Box(modifier = Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(6.dp)).background(Color.Gray.copy(alpha = alpha)))
            Box(modifier = Modifier.fillMaxWidth(0.7f).height(14.dp).clip(RoundedCornerShape(6.dp)).background(Color.Gray.copy(alpha = alpha)))
        }
    }
}
