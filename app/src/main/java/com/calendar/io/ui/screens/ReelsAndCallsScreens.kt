package com.calendar.io.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.MediaController
import android.widget.Toast
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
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
import androidx.core.content.ContextCompat
import com.calendar.io.data.*
import com.calendar.io.model.SocialPost
import com.calendar.io.model.UserAccount
import com.calendar.io.model.UserRole
import com.calendar.io.ui.components.*
import com.calendar.io.ui.theme.DangerRed
import com.calendar.io.ui.theme.EmeraldPrimary
import com.calendar.io.ui.theme.FacebookBlue
import com.calendar.io.ui.theme.IndigoPrimary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject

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
                    val isGuestReels = currentUser.isGuestAccount()
                    Button(
                        onClick = {
                            if (isGuestReels) showGuestRestrictionToast(context)
                            else showCreateReel = true
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = FacebookBlue),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier
                            .height(34.dp)
                            .alpha(if (isGuestReels) GUEST_RESTRICTION_ALPHA else 1f)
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

            val reelContext = LocalContext.current
            val isGuestReel = currentUser.isGuestAccount()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                TextButton(
                    onClick = {
                        if (isGuestReel) showGuestRestrictionToast(reelContext)
                        else onToggleLike()
                    },
                    modifier = Modifier.alpha(if (isGuestReel) GUEST_RESTRICTION_ALPHA else 1f)
                ) {
                    Icon(
                        imageVector = if (isLiked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = null,
                        tint = if (isLiked) DangerRed else Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("${reel.likedBy.size}", color = Color.White, fontSize = 13.sp)
                }
                TextButton(
                    onClick = {
                        if (isGuestReel) showGuestRestrictionToast(reelContext)
                        else onOpenComments()
                    },
                    modifier = Modifier.alpha(if (isGuestReel) GUEST_RESTRICTION_ALPHA else 1f)
                ) {
                    Icon(Icons.Default.ChatBubbleOutline, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Bình luận", color = Color.White, fontSize = 13.sp)
                }
                TextButton(
                    onClick = {
                        if (isGuestReel) showGuestRestrictionToast(reelContext)
                        else onShareToFeed()
                    },
                    modifier = Modifier.alpha(if (isGuestReel) GUEST_RESTRICTION_ALPHA else 1f)
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Chia sẻ", color = Color.White, fontSize = 13.sp)
                }
            }
        }
    }
}

// =============================================================================
// 3. GỌI THOẠI & GỌI VIDEO TRỰC TIẾP TRONG APP (P2P WEBRTC + FIRESTORE SIGNALING)
// =============================================================================

private class WebRtcCallJsBridge(
    private val callId: String,
    private val localRole: String,
    private val uiScope: CoroutineScope,
    private val onPageReady: () -> Unit,
    private val onConnectionState: (String) -> Unit,
    private val onMediaError: (String) -> Unit
) {
    @JavascriptInterface
    fun notifyPageReady() {
        uiScope.launch(Dispatchers.Main) { onPageReady() }
    }

    @JavascriptInterface
    fun onLocalOffer(sdp: String) {
        uiScope.launch(Dispatchers.IO) {
            V7FeaturesRepository.saveCallOfferSdp(callId, sdp)
        }
    }

    @JavascriptInterface
    fun onLocalAnswer(sdp: String) {
        uiScope.launch(Dispatchers.IO) {
            V7FeaturesRepository.saveCallAnswerSdp(callId, sdp)
        }
    }

    @JavascriptInterface
    fun onLocalIceCandidate(candidate: String, sdpMid: String, sdpMLineIndex: Int) {
        uiScope.launch(Dispatchers.IO) {
            V7FeaturesRepository.addCallIceCandidate(
                callId = callId,
                fromRole = localRole,
                candidate = candidate,
                sdpMid = sdpMid,
                sdpMLineIndex = sdpMLineIndex
            )
        }
    }

    @JavascriptInterface
    fun onConnectionStateChanged(state: String) {
        uiScope.launch(Dispatchers.Main) { onConnectionState(state) }
    }

    @JavascriptInterface
    fun onError(message: String) {
        uiScope.launch(Dispatchers.Main) { onMediaError(message) }
    }
}

private fun formatCallDuration(seconds: Int): String {
    val mins = seconds / 60
    val secs = seconds % 60
    return String.format("%02d:%02d", mins, secs)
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
                    text = "Đang đổ chuông trực tiếp...",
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

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun InAppCallScreenDialog(
    call: CallSessionItem,
    isCaller: Boolean,
    partnerName: String,
    partnerAvatar: String,
    onEnded: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isVideo = call.callType == "VIDEO"
    val localRole = if (isCaller) "caller" else "callee"
    val remoteRole = if (isCaller) "callee" else "caller"

    val requiredPermissions = remember(isVideo) {
        if (isVideo) arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA)
        else arrayOf(Manifest.permission.RECORD_AUDIO)
    }

    var permissionsGranted by remember(call.id) {
        mutableStateOf(
            requiredPermissions.all { perm ->
                ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
            }
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        permissionsGranted = requiredPermissions.all { result[it] == true ||
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }
        if (!permissionsGranted) {
            Toast.makeText(
                context,
                if (isVideo) "Cần quyền Micro và Camera để thực hiện cuộc gọi Video!"
                else "Cần quyền Micro để thực hiện cuộc gọi Thoại!",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    LaunchedEffect(call.id) {
        if (!permissionsGranted) {
            permissionLauncher.launch(requiredPermissions)
        }
    }

    val liveCall by remember(call.id) {
        V7FeaturesRepository.observeCallSession(call.id)
    }.collectAsState(initial = call)

    val remoteCandidates by remember(call.id, remoteRole) {
        V7FeaturesRepository.observeRemoteIceCandidates(call.id, remoteRole)
    }.collectAsState(initial = emptyList())

    var webViewRef by remember(call.id) { mutableStateOf<WebView?>(null) }
    var webPageReady by remember(call.id) { mutableStateOf(false) }
    var startInvoked by remember(call.id) { mutableStateOf(false) }
    var offerInjected by remember(call.id) { mutableStateOf(false) }
    var answerInjected by remember(call.id) { mutableStateOf(false) }
    val injectedCandidateIds = remember(call.id) { mutableSetOf<String>() }

    var isMicMuted by remember(call.id) { mutableStateOf(false) }
    var isCamOff by remember(call.id) { mutableStateOf(false) }
    var isSpeakerOn by remember(call.id) { mutableStateOf(isVideo) }
    var connState by remember(call.id) { mutableStateOf("new") }
    var callSeconds by remember(call.id) { mutableIntStateOf(0) }
    var hasClosed by remember(call.id) { mutableStateOf(false) }

    fun finishCall(updateCloud: Boolean) {
        if (hasClosed) return
        hasClosed = true
        runCatching {
            webViewRef?.evaluateJavascript("window.cleanupCall && window.cleanupCall()", null)
        }
        if (updateCloud) {
            CoroutineScope(Dispatchers.IO).launch {
                V7FeaturesRepository.updateCallStatus(call.id, "ENDED")
            }
        }
        onEnded()
    }

    // Quản lý chế độ âm thanh thoại / loa ngoài native của Android
    val audioManager = remember {
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }
    DisposableEffect(call.id) {
        val prevMode = audioManager?.mode ?: AudioManager.MODE_NORMAL
        @Suppress("DEPRECATION")
        val prevSpeaker = audioManager?.isSpeakerphoneOn ?: false
        runCatching {
            audioManager?.mode = AudioManager.MODE_IN_COMMUNICATION
            @Suppress("DEPRECATION")
            audioManager?.isSpeakerphoneOn = isVideo
        }
        onDispose {
            runCatching {
                webViewRef?.evaluateJavascript("window.cleanupCall && window.cleanupCall()", null)
                webViewRef?.destroy()
            }
            runCatching {
                @Suppress("DEPRECATION")
                audioManager?.isSpeakerphoneOn = prevSpeaker
                audioManager?.mode = prevMode
            }
            if (!hasClosed) {
                CoroutineScope(Dispatchers.IO).launch {
                    V7FeaturesRepository.updateCallStatus(call.id, "ENDED")
                }
            }
        }
    }

    LaunchedEffect(isSpeakerOn) {
        runCatching {
            @Suppress("DEPRECATION")
            audioManager?.isSpeakerphoneOn = isSpeakerOn
        }
    }

    // Đếm thời gian gọi khi P2P đã kết nối
    LaunchedEffect(connState) {
        if (connState == "connected") {
            while (true) {
                delay(1000L)
                callSeconds += 1
            }
        }
    }

    // Theo dõi trạng thái đối phương từ chối / cúp máy
    LaunchedEffect(liveCall?.status) {
        when (liveCall?.status) {
            "DECLINED" -> {
                Toast.makeText(context, "$partnerName đã từ chối cuộc gọi", Toast.LENGTH_SHORT).show()
                finishCall(updateCloud = false)
            }
            "ENDED" -> {
                Toast.makeText(context, "Cuộc gọi đã kết thúc", Toast.LENGTH_SHORT).show()
                finishCall(updateCloud = false)
            }
        }
    }

    // Tự động ngắt nếu đổ chuông quá 60s không ai nghe máy
    LaunchedEffect(call.id, isCaller) {
        if (isCaller) {
            delay(60_000L)
            if (liveCall?.status == "RINGING" && connState != "connected") {
                Toast.makeText(context, "$partnerName không bắt máy", Toast.LENGTH_SHORT).show()
                finishCall(updateCloud = true)
            }
        }
    }

    // Khởi chạy WebRTC P2P ngay khi WebView sẵn sàng
    LaunchedEffect(webPageReady, permissionsGranted) {
        val wv = webViewRef
        if (webPageReady && permissionsGranted && wv != null && !startInvoked) {
            startInvoked = true
            wv.evaluateJavascript("window.startCall($isCaller, $isVideo);", null)
        }
    }

    // Bơm SDP Offer cho người nghe (Callee)
    LaunchedEffect(webPageReady, startInvoked, liveCall?.offerSdp) {
        val wv = webViewRef
        val offer = liveCall?.offerSdp.orEmpty()
        if (!isCaller && webPageReady && startInvoked && wv != null && offer.isNotBlank() && !offerInjected) {
            offerInjected = true
            wv.evaluateJavascript("window.applyRemoteOffer(${JSONObject.quote(offer)});", null)
        }
    }

    // Bơm SDP Answer cho người gọi (Caller)
    LaunchedEffect(webPageReady, startInvoked, liveCall?.answerSdp) {
        val wv = webViewRef
        val answer = liveCall?.answerSdp.orEmpty()
        if (isCaller && webPageReady && startInvoked && wv != null && answer.isNotBlank() && !answerInjected) {
            answerInjected = true
            wv.evaluateJavascript("window.applyRemoteAnswer(${JSONObject.quote(answer)});", null)
        }
    }

    // Bơm các ICE Candidates từ đối phương
    LaunchedEffect(webPageReady, startInvoked, remoteCandidates) {
        val wv = webViewRef
        if (webPageReady && startInvoked && wv != null) {
            remoteCandidates.forEach { ice ->
                if (injectedCandidateIds.add(ice.id)) {
                    val js = "window.addRemoteIceCandidate(${JSONObject.quote(ice.candidate)}, ${JSONObject.quote(ice.sdpMid)}, ${ice.sdpMLineIndex});"
                    wv.evaluateJavascript(js, null)
                }
            }
        }
    }

    val statusText = when {
        !permissionsGranted -> "Đang chờ cấp quyền Micro/Camera..."
        connState == "connected" -> formatCallDuration(callSeconds)
        connState == "failed" -> "Kết nối yếu, đang thử lại..."
        connState == "disconnected" -> "Đang kết nối lại..."
        liveCall?.status == "ACCEPTED" || connState == "connecting" -> "Đang thiết lập kết nối P2P..."
        isCaller -> "Đang đổ chuông..."
        else -> "Đang kết nối cuộc gọi..."
    }

    val pulseTransition = rememberInfiniteTransition(label = "in_app_call_pulse")
    val avatarPulse by pulseTransition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "avatar_pulse"
    )

    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = false,
            dismissOnClickOutside = false
        )
    ) {
        BackHandler {
            Toast.makeText(context, "Bấm nút đỏ để kết thúc cuộc gọi", Toast.LENGTH_SHORT).show()
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF0F172A), Color(0xFF1E293B), Color(0xFF0B1120))
                    )
                )
        ) {
            // Lớp WebRTC P2P trực tiếp trong app (không chuyển sang app/trình duyệt thứ 3)
            if (permissionsGranted) {
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            setBackgroundColor(android.graphics.Color.BLACK)
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.mediaPlaybackRequiresUserGesture = false
                            webViewClient = WebViewClient()
                            webChromeClient = object : WebChromeClient() {
                                override fun onPermissionRequest(request: PermissionRequest?) {
                                    runCatching { request?.grant(request.resources) }
                                }
                            }
                            addJavascriptInterface(
                                WebRtcCallJsBridge(
                                    callId = call.id,
                                    localRole = localRole,
                                    uiScope = scope,
                                    onPageReady = { webPageReady = true },
                                    onConnectionState = { st -> connState = st },
                                    onMediaError = { msg ->
                                        Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
                                    }
                                ),
                                "AndroidBridge"
                            )
                            loadDataWithBaseURL(
                                "https://chatonline.local/",
                                buildLocalWebRtcCallHtml(),
                                "text/html",
                                "UTF-8",
                                null
                            )
                            webViewRef = this
                        }
                    },
                    modifier = if (isVideo) Modifier.fillMaxSize() else Modifier.size(1.dp)
                )
            }

            // Giao diện gọi thoại hoặc màn chờ trước khi video kết nối
            if (!isVideo || connState != "connected" || !permissionsGranted) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            if (isVideo && permissionsGranted) Color.Black.copy(alpha = 0.45f)
                            else Color.Transparent
                        )
                        .padding(horizontal = 24.dp)
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(modifier = Modifier.scale(if (connState == "connected") 1f else avatarPulse)) {
                            UserAvatarView(
                                avatarData = partnerAvatar,
                                size = 112.dp,
                                emojiFontSize = 48.sp
                            )
                        }
                        Spacer(Modifier.height(18.dp))
                        Text(
                            text = partnerName,
                            color = Color.White,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.ExtraBold,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = statusText,
                            color = if (connState == "connected") EmeraldPrimary else Color(0xFFCBD5E1),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (!permissionsGranted) {
                            Spacer(Modifier.height(16.dp))
                            Button(
                                onClick = { permissionLauncher.launch(requiredPermissions) },
                                colors = ButtonDefaults.buttonColors(containerColor = FacebookBlue)
                            ) {
                                Text("Cấp quyền Micro / Camera", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // Thanh tiêu đề nổi trên cùng
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color.Black.copy(alpha = 0.48f)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = if (isVideo) Icons.Default.Videocam else Icons.Default.Call,
                            contentDescription = null,
                            tint = EmeraldPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "$partnerName • $statusText",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Thanh nút điều khiển cuộc gọi nổi ở đáy màn hình
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = Color(0xFF0F172A).copy(alpha = 0.82f),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 22.dp)
                    .fillMaxWidth()
            ) {
                Row(
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(vertical = 14.dp, horizontal = 8.dp)
                ) {
                    InAppCallActionButton(
                        icon = if (isMicMuted) Icons.Default.MicOff else Icons.Default.Mic,
                        label = if (isMicMuted) "Bật mic" else "Tắt mic",
                        activeHighlight = isMicMuted,
                        onClick = {
                            isMicMuted = !isMicMuted
                            webViewRef?.evaluateJavascript("window.setMicEnabled(${!isMicMuted});", null)
                        }
                    )

                    InAppCallActionButton(
                        icon = if (isSpeakerOn) Icons.Default.VolumeUp else Icons.Default.VolumeDown,
                        label = if (isSpeakerOn) "Loa ngoài" else "Loa trong",
                        activeHighlight = isSpeakerOn,
                        onClick = { isSpeakerOn = !isSpeakerOn }
                    )

                    if (isVideo) {
                        InAppCallActionButton(
                            icon = if (isCamOff) Icons.Default.VideocamOff else Icons.Default.Videocam,
                            label = if (isCamOff) "Bật cam" else "Tắt cam",
                            activeHighlight = isCamOff,
                            onClick = {
                                isCamOff = !isCamOff
                                webViewRef?.evaluateJavascript("window.setCamEnabled(${!isCamOff});", null)
                            }
                        )

                        InAppCallActionButton(
                            icon = Icons.Default.FlipCameraAndroid,
                            label = "Đổi cam",
                            activeHighlight = false,
                            onClick = {
                                webViewRef?.evaluateJavascript("window.switchCamera();", null)
                            }
                        )
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        IconButton(
                            onClick = { finishCall(updateCloud = true) },
                            modifier = Modifier
                                .size(54.dp)
                                .clip(CircleShape)
                                .background(DangerRed)
                        ) {
                            Icon(
                                Icons.Default.CallEnd,
                                contentDescription = "Kết thúc",
                                tint = Color.White,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text("Kết thúc", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun InAppCallActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    activeHighlight: Boolean,
    onClick: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(
            onClick = onClick,
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(if (activeHighlight) Color.White else Color.White.copy(alpha = 0.16f))
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (activeHighlight) Color(0xFF0F172A) else Color.White,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(label, color = Color.White.copy(alpha = 0.88f), fontSize = 10.sp)
    }
}

private fun buildLocalWebRtcCallHtml(): String = """
<!DOCTYPE html>
<html>
<head>
<meta charset="utf-8" />
<meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
<style>
  html, body {
    margin: 0; padding: 0; width: 100%; height: 100%;
    background: #000; overflow: hidden;
  }
  #remoteVideo {
    position: fixed; inset: 0; width: 100%; height: 100%;
    object-fit: cover; background: #0B1120;
  }
  #localVideo {
    position: fixed; top: 82px; right: 14px;
    width: 112px; height: 158px;
    object-fit: cover; border-radius: 16px;
    border: 2px solid rgba(255,255,255,0.75);
    box-shadow: 0 8px 24px rgba(0,0,0,0.45);
    background: #1E293B; z-index: 10;
    transform: scaleX(-1);
  }
</style>
</head>
<body>
<video id="remoteVideo" autoplay playsinline></video>
<audio id="remoteAudio" autoplay playsinline></audio>
<video id="localVideo" autoplay playsinline muted></video>
<script>
  const ICE_SERVERS = [
    { urls: 'stun:stun.l.google.com:19302' },
    { urls: 'stun:stun1.l.google.com:19302' },
    { urls: 'stun:stun2.l.google.com:19302' },
    { urls: 'stun:stun.cloudflare.com:3478' }
  ];

  let pc = null;
  let localStream = null;
  let remoteStream = new MediaStream();
  let pendingIce = [];
  let pendingOfferSdp = null;
  let pendingAnswerSdp = null;
  let localReady = false;
  let isVideoCall = false;
  let facingMode = 'user';

  const remoteVideo = document.getElementById('remoteVideo');
  const remoteAudio = document.getElementById('remoteAudio');
  const localVideo = document.getElementById('localVideo');

  function notifyState(st) {
    try { AndroidBridge.onConnectionStateChanged(String(st)); } catch(e) {}
  }

  function flushPendingIce() {
    if (!pc || !pc.remoteDescription) return;
    while (pendingIce.length > 0) {
      const item = pendingIce.shift();
      pc.addIceCandidate(new RTCIceCandidate(item)).catch(() => {});
    }
  }

  function initPeerConnection() {
    pc = new RTCPeerConnection({ iceServers: ICE_SERVERS });

    pc.onicecandidate = (ev) => {
      if (ev.candidate && ev.candidate.candidate) {
        try {
          AndroidBridge.onLocalIceCandidate(
            ev.candidate.candidate,
            ev.candidate.sdpMid || '',
            ev.candidate.sdpMLineIndex || 0
          );
        } catch(e) {}
      }
    };

    pc.ontrack = (ev) => {
      if (ev.streams && ev.streams[0]) {
        remoteVideo.srcObject = ev.streams[0];
        remoteAudio.srcObject = ev.streams[0];
      } else if (ev.track) {
        remoteStream.addTrack(ev.track);
        remoteVideo.srcObject = remoteStream;
        remoteAudio.srcObject = remoteStream;
      }
      remoteVideo.play().catch(() => {});
      remoteAudio.play().catch(() => {});
    };

    pc.onconnectionstatechange = () => {
      notifyState(pc.connectionState || 'connecting');
    };

    pc.oniceconnectionstatechange = () => {
      const st = pc.iceConnectionState;
      if (st === 'connected' || st === 'completed') notifyState('connected');
      else if (st === 'checking') notifyState('connecting');
      else if (st === 'disconnected') notifyState('disconnected');
      else if (st === 'failed') notifyState('failed');
    };
  }

  window.startCall = async function(isCaller, isVideo) {
    isVideoCall = !!isVideo;
    if (!isVideoCall) {
      localVideo.style.display = 'none';
      remoteVideo.style.display = 'none';
    }
    try {
      const constraints = isVideoCall
        ? { audio: { echoCancellation: true, noiseSuppression: true }, video: { facingMode: facingMode, width: { ideal: 640 }, height: { ideal: 480 } } }
        : { audio: { echoCancellation: true, noiseSuppression: true }, video: false };

      localStream = await navigator.mediaDevices.getUserMedia(constraints);
      if (isVideoCall) {
        localVideo.srcObject = localStream;
        localVideo.play().catch(() => {});
      }

      initPeerConnection();
      localStream.getTracks().forEach(track => pc.addTrack(track, localStream));
      localReady = true;

      if (isCaller) {
        const offer = await pc.createOffer({ offerToReceiveAudio: true, offerToReceiveVideo: isVideoCall });
        await pc.setLocalDescription(offer);
        AndroidBridge.onLocalOffer(offer.sdp);
        if (pendingAnswerSdp) {
          const ans = pendingAnswerSdp;
          pendingAnswerSdp = null;
          await window.applyRemoteAnswer(ans);
        }
      } else if (pendingOfferSdp) {
        const off = pendingOfferSdp;
        pendingOfferSdp = null;
        await window.applyRemoteOffer(off);
      }
    } catch (err) {
      try { AndroidBridge.onError('Không thể truy cập Micro/Camera: ' + (err.message || err)); } catch(e) {}
    }
  };

  window.applyRemoteOffer = async function(sdp) {
    if (!sdp) return;
    if (!localReady || !pc) {
      pendingOfferSdp = sdp;
      return;
    }
    try {
      await pc.setRemoteDescription(new RTCSessionDescription({ type: 'offer', sdp: sdp }));
      flushPendingIce();
      const answer = await pc.createAnswer();
      await pc.setLocalDescription(answer);
      AndroidBridge.onLocalAnswer(answer.sdp);
    } catch (err) {
      try { AndroidBridge.onError('Lỗi nhận tín hiệu cuộc gọi'); } catch(e) {}
    }
  };

  window.applyRemoteAnswer = async function(sdp) {
    if (!sdp) return;
    if (!localReady || !pc) {
      pendingAnswerSdp = sdp;
      return;
    }
    try {
      await pc.setRemoteDescription(new RTCSessionDescription({ type: 'answer', sdp: sdp }));
      flushPendingIce();
    } catch (err) {}
  };

  window.addRemoteIceCandidate = function(candidate, sdpMid, sdpMLineIndex) {
    const iceObj = { candidate: candidate, sdpMid: sdpMid, sdpMLineIndex: sdpMLineIndex };
    if (pc && pc.remoteDescription) {
      pc.addIceCandidate(new RTCIceCandidate(iceObj)).catch(() => {});
    } else {
      pendingIce.push(iceObj);
    }
  };

  window.setMicEnabled = function(enabled) {
    if (!localStream) return;
    localStream.getAudioTracks().forEach(t => { t.enabled = !!enabled; });
  };

  window.setCamEnabled = function(enabled) {
    if (!localStream) return;
    localStream.getVideoTracks().forEach(t => { t.enabled = !!enabled; });
    localVideo.style.opacity = enabled ? '1' : '0.2';
  };

  window.switchCamera = async function() {
    if (!isVideoCall || !localStream || !pc) return;
    try {
      facingMode = (facingMode === 'user') ? 'environment' : 'user';
      const newStream = await navigator.mediaDevices.getUserMedia({
        video: { facingMode: facingMode, width: { ideal: 640 }, height: { ideal: 480 } },
        audio: false
      });
      const newTrack = newStream.getVideoTracks()[0];
      if (!newTrack) return;
      const oldTrack = localStream.getVideoTracks()[0];
      const sender = pc.getSenders().find(s => s.track && s.track.kind === 'video');
      if (sender) await sender.replaceTrack(newTrack);
      if (oldTrack) {
        oldTrack.stop();
        localStream.removeTrack(oldTrack);
      }
      localStream.addTrack(newTrack);
      localVideo.srcObject = localStream;
      localVideo.style.transform = (facingMode === 'user') ? 'scaleX(-1)' : 'scaleX(1)';
    } catch (err) {}
  };

  window.cleanupCall = function() {
    try {
      if (localStream) {
        localStream.getTracks().forEach(t => t.stop());
        localStream = null;
      }
      if (pc) {
        pc.close();
        pc = null;
      }
      remoteVideo.srcObject = null;
      remoteAudio.srcObject = null;
      localVideo.srcObject = null;
    } catch (e) {}
  };

  window.addEventListener('load', () => {
    try { AndroidBridge.notifyPageReady(); } catch(e) {}
  });
</script>
</body>
</html>
""".trimIndent()
