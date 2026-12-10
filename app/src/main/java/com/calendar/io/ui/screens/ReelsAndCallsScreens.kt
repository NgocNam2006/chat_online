package com.calendar.io.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.MediaController
import android.widget.Toast
import android.widget.VideoView
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.calendar.io.data.*
import com.calendar.io.model.SocialPost
import com.calendar.io.model.UserAccount
import com.calendar.io.model.UserRole
import com.calendar.io.ui.components.*
import com.calendar.io.ui.theme.DangerRed
import com.calendar.io.ui.theme.EmeraldPrimary
import com.calendar.io.ui.theme.FacebookBlue
import com.calendar.io.ui.theme.IndigoPrimary
import kotlinx.coroutines.launch

// =============================================================================
// 1. MÀN HÌNH CHI TIẾT BÀI VIẾT (MỞ THẲNG TỪ THÔNG BÁO / KỶ NIỆM)
// =============================================================================

@Composable
fun PostDetailDialog(
    post: SocialPost,
    postExtra: PostExtraData?,
    feedPoll: FeedPollData?,
    storage: AppStorage,
    currentUser: UserAccount,
    allUsers: List<UserAccount>,
    verifiedMap: Map<String, UserSocialMeta>,
    isBookmarked: Boolean,
    onOpenUserProfile: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showComments by remember { mutableStateOf(false) }
    var showReactions by remember { mutableStateOf(false) }
    var viewerImages by remember { mutableStateOf<Pair<List<String>, Int>?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.background,
            modifier = Modifier.fillMaxSize()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Đóng")
                    }
                    Text(
                        text = "Bài viết của ${post.authorName}",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
                HorizontalDivider()

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(vertical = 8.dp)
                ) {
                    item {
                        SocialPostCard(
                            post = post,
                            currentUser = currentUser,
                            onClickAuthor = {
                                onDismiss()
                                onOpenUserProfile(post.authorId)
                            },
                            onToggleLike = { scope.launch { storage.toggleLikePostOnline(post, currentUser) } },
                            onOpenComments = { showComments = true },
                            onSharePost = {
                                scope.launch {
                                    storage.shareSocialPostOnline(post, currentUser)
                                        .onSuccess { Toast.makeText(context, "Đã chia sẻ bài viết!", Toast.LENGTH_SHORT).show() }
                                }
                            },
                            onDeletePost = {
                                scope.launch {
                                    storage.deleteSocialPostOnline(post.id)
                                    Toast.makeText(context, "Đã xóa bài viết", Toast.LENGTH_SHORT).show()
                                    onDismiss()
                                }
                            },
                            postExtra = postExtra,
                            feedPoll = feedPoll,
                            onVoteFeedPoll = { optId ->
                                scope.launch { V7FeaturesRepository.voteFeedPoll(post.id, optId, currentUser.id) }
                            },
                            onOpenReactionsList = { showReactions = true },
                            isVerifiedAuthor = verifiedMap[post.authorId]?.isVerified == true,
                            isBookmarked = isBookmarked,
                            onToggleBookmark = {
                                scope.launch {
                                    UpgradeRepository.toggleBookmarkPost(currentUser.id, post.id, isBookmarked)
                                }
                            },
                            onSelectReaction = { emoji ->
                                scope.launch { SocialRepository.togglePostReaction(post.id, emoji, currentUser.id) }
                            },
                            onOpenImages = { imgs, idx -> viewerImages = imgs to idx },
                            isEdgeToEdge = true
                        )
                    }
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            FilledTonalButton(onClick = { showComments = true }) {
                                Icon(Icons.Default.ChatBubbleOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Xem & viết bình luận (${post.commentCount})")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showComments) {
        NestedCommentsBottomSheet(
            post = post,
            currentUser = currentUser,
            allUsers = allUsers,
            verifiedMap = verifiedMap,
            onAddLegacyComment = { txt ->
                scope.launch { storage.addPostCommentOnline(post, currentUser, txt) }
            },
            onOpenProfile = { uid ->
                showComments = false
                onDismiss()
                onOpenUserProfile(uid)
            },
            onDismiss = { showComments = false }
        )
    }

    if (showReactions) {
        ReactionBreakdownBottomSheet(
            post = post,
            postExtra = postExtra,
            allUsers = allUsers,
            verifiedMap = verifiedMap,
            onOpenProfile = { uid ->
                showReactions = false
                onDismiss()
                onOpenUserProfile(uid)
            },
            onDismiss = { showReactions = false }
        )
    }

    if (viewerImages != null) {
        val (imgs, idx) = viewerImages!!
        FullScreenZoomImageDialog(
            images = imgs,
            initialIndex = idx,
            onDismiss = { viewerImages = null }
        )
    }
}

// =============================================================================
// 2. VIDEO NGẮN / REELS SCREEN (FACEBOOK REELS STYLE)
// =============================================================================

@Composable
fun ReelsScreenDialog(
    storage: AppStorage,
    currentUser: UserAccount,
    allUsers: List<UserAccount>,
    verifiedMap: Map<String, UserSocialMeta>,
    onOpenUserProfile: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val reels by remember { V7FeaturesRepository.observeReels() }.collectAsState(initial = emptyList())
    var showCreateReel by remember { mutableStateOf(false) }
    var activeCommentReel by remember { mutableStateOf<ReelVideoItem?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = Color(0xFF0B0D12),
            modifier = Modifier.fillMaxSize()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Đóng", tint = Color.White)
                    }
                    Icon(Icons.Default.Movie, contentDescription = null, tint = Color(0xFFEC4899), modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Reels • Video ngắn",
                        color = Color.White,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 18.sp,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = { showCreateReel = true },
                        colors = ButtonDefaults.buttonColors(containerColor = FacebookBlue),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Icon(Icons.Default.VideoCall, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Đăng Reel", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }

                if (reels.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                            Icon(Icons.Default.OndemandVideo, contentDescription = null, tint = Color.White.copy(alpha = 0.5f), modifier = Modifier.size(56.dp))
                            Spacer(Modifier.height(10.dp))
                            Text("Chưa có video Reels nào", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "Hãy bấm 'Đăng Reel' để chia sẻ video ngắn (.mp4 / link trực tiếp) với mọi người!",
                                color = Color.White.copy(alpha = 0.7f),
                                fontSize = 13.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        items(reels, key = { it.id }) { reel ->
                            ReelVideoCard(
                                reel = reel,
                                currentUser = currentUser,
                                isVerified = verifiedMap[reel.authorId]?.isVerified == true,
                                onOpenAuthor = {
                                    onDismiss()
                                    onOpenUserProfile(reel.authorId)
                                },
                                onToggleLike = {
                                    scope.launch {
                                        V7FeaturesRepository.toggleLikeReel(
                                            reel.id,
                                            currentUser.id,
                                            reel.likedBy.contains(currentUser.id)
                                        )
                                    }
                                },
                                onOpenComments = { activeCommentReel = reel },
                                onShareToFeed = {
                                    scope.launch {
                                        val txt = "🎬 Chia sẻ Reel của ${reel.authorName}: ${reel.caption}\n${reel.videoUrl}"
                                        storage.createSocialPostOnline(currentUser, txt, "")
                                            .onSuccess { Toast.makeText(context, "Đã chia sẻ Reel ra Bảng tin!", Toast.LENGTH_SHORT).show() }
                                    }
                                },
                                onDelete = {
                                    scope.launch {
                                        V7FeaturesRepository.deleteReel(reel.id)
                                        Toast.makeText(context, "Đã xóa Reel", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                onPlayed = {
                                    scope.launch { V7FeaturesRepository.incrementReelView(reel.id) }
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCreateReel) {
        var caption by remember { mutableStateOf("") }
        var videoUrl by remember { mutableStateOf("") }
        var isPosting by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { if (!isPosting) showCreateReel = false },
            title = { Text("Đăng Video ngắn (Reel)", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = videoUrl,
                        onValueChange = { videoUrl = it },
                        label = { Text("Đường dẫn video (.mp4 / Cloudinary URL)") },
                        placeholder = { Text("https://.../video.mp4") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = caption,
                        onValueChange = { caption = it },
                        label = { Text("Mô tả video") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "Hỗ trợ link video trực tiếp (.mp4, .webm, Cloudinary, GitHub raw).",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = !isPosting && videoUrl.isNotBlank(),
                    onClick = {
                        isPosting = true
                        scope.launch {
                            V7FeaturesRepository.createReel(currentUser, caption, videoUrl)
                                .onSuccess {
                                    showCreateReel = false
                                    Toast.makeText(context, "Đã đăng Reel thành công!", Toast.LENGTH_SHORT).show()
                                }
                                .onFailure {
                                    Toast.makeText(context, it.message ?: "Lỗi đăng Reel", Toast.LENGTH_SHORT).show()
                                }
                            isPosting = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = FacebookBlue)
                ) { Text(if (isPosting) "Đang đăng..." else "Đăng") }
            },
            dismissButton = {
                TextButton(enabled = !isPosting, onClick = { showCreateReel = false }) { Text("Hủy") }
            }
        )
    }

    val commentTarget = activeCommentReel
    if (commentTarget != null) {
        val wrapper = remember(commentTarget.id) {
            SocialPost(
                id = "reel_${commentTarget.id}",
                authorId = commentTarget.authorId,
                authorName = commentTarget.authorName,
                authorAvatar = commentTarget.authorAvatar,
                content = commentTarget.caption
            )
        }
        NestedCommentsBottomSheet(
            post = wrapper,
            currentUser = currentUser,
            allUsers = allUsers,
            verifiedMap = verifiedMap,
            onAddLegacyComment = {},
            onOpenProfile = { uid ->
                activeCommentReel = null
                onDismiss()
                onOpenUserProfile(uid)
            },
            onDismiss = { activeCommentReel = null }
        )
    }
}

@Composable
private fun ReelVideoCard(
    reel: ReelVideoItem,
    currentUser: UserAccount,
    isVerified: Boolean,
    onOpenAuthor: () -> Unit,
    onToggleLike: () -> Unit,
    onOpenComments: () -> Unit,
    onShareToFeed: () -> Unit,
    onDelete: () -> Unit,
    onPlayed: () -> Unit
) {
    val context = LocalContext.current
    var isPlayingVideo by remember(reel.id) { mutableStateOf(false) }
    val isLiked = reel.likedBy.contains(currentUser.id)
    val canDelete = reel.authorId == currentUser.id || currentUser.role == UserRole.ADMIN

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFF18191A),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.1f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onOpenAuthor() }
                ) {
                    UserAvatarView(avatarData = reel.authorAvatar, size = 38.dp, emojiFontSize = 16.sp)
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(reel.authorName, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            VerifiedBadgeIcon(isVerified = isVerified, size = 14.dp)
                        }
                        Text("${reel.viewCount} lượt xem", color = Color.White.copy(alpha = 0.65f), fontSize = 11.sp)
                    }
                }
                if (canDelete) {
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Default.Delete, contentDescription = "Xóa Reel", tint = DangerRed)
                    }
                }
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(340.dp)
                    .background(Color.Black)
            ) {
                if (isPlayingVideo) {
                    AndroidView(
                        factory = { ctx ->
                            VideoView(ctx).apply {
                                val controller = MediaController(ctx)
                                controller.setAnchorView(this)
                                setMediaController(controller)
                                setVideoURI(Uri.parse(reel.videoUrl))
                                setOnPreparedListener { mp ->
                                    mp.isLooping = true
                                    start()
                                }
                                setOnErrorListener { _, _, _ ->
                                    Toast.makeText(ctx, "Không phát trực tiếp được, thử mở bằng trình duyệt!", Toast.LENGTH_SHORT).show()
                                    isPlayingVideo = false
                                    true
                                }
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .fillMaxSize()
                            .clickable {
                                isPlayingVideo = true
                                onPlayed()
                            }
                            .padding(20.dp),
                        verticalArrangement = Arrangement.Center
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = FacebookBlue.copy(alpha = 0.9f),
                            modifier = Modifier.size(64.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.PlayArrow, contentDescription = "Phát", tint = Color.White, modifier = Modifier.size(38.dp))
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Text("Chạm để phát video", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Spacer(Modifier.height(4.dp))
                        TextButton(
                            onClick = {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(reel.videoUrl)))
                                }
                            }
                        ) {
                            Text("Mở bằng trình duyệt", color = Color(0xFF93C5FD), fontSize = 12.sp)
                        }
                    }
                }
            }

            if (reel.caption.isNotBlank()) {
                Text(
                    text = reel.caption,
                    color = Color.White,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                TextButton(onClick = onToggleLike) {
                    Icon(
                        imageVector = if (isLiked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = null,
                        tint = if (isLiked) DangerRed else Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("${reel.likedBy.size}", color = Color.White, fontSize = 13.sp)
                }
                TextButton(onClick = onOpenComments) {
                    Icon(Icons.Default.ChatBubbleOutline, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Bình luận", color = Color.White, fontSize = 13.sp)
                }
                TextButton(onClick = onShareToFeed) {
                    Icon(Icons.Default.Share, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Chia sẻ", color = Color.White, fontSize = 13.sp)
                }
            }
        }
    }
}

// =============================================================================
// 3. GỌI THOẠI & GỌI VIDEO (WEBRTC JITSI + FIRESTORE SIGNALING)
// =============================================================================

fun launchWebRtcCallRoom(context: Context, roomCode: String, isVideo: Boolean) {
    val safeRoom = roomCode.replace(Regex("[^A-Za-z0-9_-]"), "")
    val videoFlag = if (isVideo) "false" else "true"
    val url = "https://meet.jit.si/$safeRoom#config.startWithVideoMuted=$videoFlag&config.prejoinPageEnabled=false"
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }.onFailure {
        Toast.makeText(context, "Không thể mở phòng gọi WebRTC", Toast.LENGTH_SHORT).show()
    }
}

@Composable
fun IncomingCallOverlayDialog(
    call: CallSessionItem,
    onAccept: () -> Unit,
    onDecline: () -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "call_pulse")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.95f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "pulse"
    )
    val isVideo = call.callType == "VIDEO"

    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFF0F172A),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(24.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = FacebookBlue.copy(alpha = 0.25f)
                ) {
                    Text(
                        text = if (isVideo) "📹 Cuộc gọi Video đến" else "📞 Cuộc gọi Thoại đến",
                        color = Color(0xFF93C5FD),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }
                Spacer(Modifier.height(18.dp))
                Box(modifier = Modifier.scale(pulse)) {
                    UserAvatarView(avatarData = call.callerAvatar, size = 86.dp, emojiFontSize = 36.sp)
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    text = call.callerName,
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = "Đang đổ chuông...",
                    color = Color.White.copy(alpha = 0.7f),
                    fontSize = 13.sp
                )
                Spacer(Modifier.height(24.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        IconButton(
                            onClick = onDecline,
                            modifier = Modifier
                                .size(58.dp)
                                .clip(CircleShape)
                                .background(DangerRed)
                        ) {
                            Icon(Icons.Default.CallEnd, contentDescription = "Từ chối", tint = Color.White, modifier = Modifier.size(28.dp))
                        }
                        Spacer(Modifier.height(6.dp))
                        Text("Từ chối", color = Color.White, fontSize = 12.sp)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        IconButton(
                            onClick = onAccept,
                            modifier = Modifier
                                .size(58.dp)
                                .clip(CircleShape)
                                .background(EmeraldPrimary)
                        ) {
                            Icon(
                                imageVector = if (isVideo) Icons.Default.Videocam else Icons.Default.Call,
                                contentDescription = "Nghe máy",
                                tint = Color.White,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text("Nghe máy", color = Color.White, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun OutgoingCallDialog(
    call: CallSessionItem,
    partnerAvatar: String,
    onCancel: () -> Unit,
    onJoinedRoom: () -> Unit
) {
    val context = LocalContext.current
    val liveCall by remember(call.id) {
        V7FeaturesRepository.observeCallSession(call.id)
    }.collectAsState(initial = call)

    LaunchedEffect(liveCall?.status) {
        when (liveCall?.status) {
            "ACCEPTED" -> {
                launchWebRtcCallRoom(context, call.roomCode, call.callType == "VIDEO")
                onJoinedRoom()
            }
            "DECLINED" -> {
                Toast.makeText(context, "${call.calleeName} đã từ chối cuộc gọi", Toast.LENGTH_SHORT).show()
                onCancel()
            }
        }
    }

    AlertDialog(
        onDismissRequest = onCancel,
        title = {
            Text(
                text = if (call.callType == "VIDEO") "📹 Đang gọi Video..." else "📞 Đang gọi Thoại...",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                UserAvatarView(avatarData = partnerAvatar, size = 72.dp, emojiFontSize = 30.sp)
                Spacer(Modifier.height(10.dp))
                Text(call.calleeName, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Đang chờ ${call.calleeName} bắt máy... Bạn cũng có thể vào phòng gọi ngay.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    launchWebRtcCallRoom(context, call.roomCode, call.callType == "VIDEO")
                    onJoinedRoom()
                },
                colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary)
            ) { Text("Vào phòng gọi ngay") }
        },
        dismissButton = {
            Button(
                onClick = onCancel,
                colors = ButtonDefaults.buttonColors(containerColor = DangerRed)
            ) { Text("Hủy cuộc gọi") }
        }
    )
}
