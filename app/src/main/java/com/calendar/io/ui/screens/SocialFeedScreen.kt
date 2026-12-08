package com.calendar.io.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calendar.io.data.*
import com.calendar.io.model.SocialPost
import com.calendar.io.model.UserAccount
import com.calendar.io.model.UserRole
import com.calendar.io.ui.components.*
import com.calendar.io.ui.theme.AmberAccent
import com.calendar.io.ui.theme.DangerRed
import com.calendar.io.ui.theme.IndigoPrimary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*

private data class PendingPostExtraAttachment(
    val authorId: String,
    val createdAtMs: Long,
    val privacy: PostPrivacy,
    val feeling: String = "",
    val extraImages: List<String> = emptyList(),
    val quoteAuthorName: String = "",
    val quoteContent: String = "",
    val quoteImageUrl: String = ""
)

@Composable
fun SocialFeedScreen(
    storage: AppStorage,
    currentUser: UserAccount,
    onOpenUserProfile: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val posts by storage.observeSocialPosts().collectAsState(initial = emptyList())
    val allUsers by storage.observeAllUsers().collectAsState(initial = emptyList())
    val stories by remember { SocialRepository.observeActiveStories() }.collectAsState(initial = emptyList())
    val postExtrasMap by remember { SocialRepository.observeAllPostExtras() }.collectAsState(initial = emptyMap())
    val userMetaMap by remember { SocialRepository.observeAllUserSocialMeta() }.collectAsState(initial = emptyMap())
    val bookmarkedIds by remember(currentUser.id) {
        UpgradeRepository.observeBookmarkedPostIds(currentUser.id)
    }.collectAsState(initial = emptySet())

    var searchQuery by remember { mutableStateOf("") }
    var activeHashtag by remember { mutableStateOf<String?>(null) }
    var onlyBookmarked by remember { mutableStateOf(false) }
    var isRefreshing by remember { mutableStateOf(false) }
    var isInitialLoading by remember { mutableStateOf(true) }

    var showCreatePostDialog by remember { mutableStateOf(false) }
    var showCreateStoryDialog by remember { mutableStateOf(false) }
    var viewingStory by remember { mutableStateOf<StoryItem?>(null) }
    var showCommunityGroupsDialog by remember { mutableStateOf(false) }
    var activeCommentPost by remember { mutableStateOf<SocialPost?>(null) }
    var editingPost by remember { mutableStateOf<SocialPost?>(null) }
    var sharingQuotePost by remember { mutableStateOf<SocialPost?>(null) }
    var reportingPost by remember { mutableStateOf<SocialPost?>(null) }
    var viewerImages by remember { mutableStateOf<Pair<List<String>, Int>?>(null) }
    var pendingExtra by remember { mutableStateOf<PendingPostExtraAttachment?>(null) }

    LaunchedEffect(Unit) {
        delay(450L)
        isInitialLoading = false
    }

    // Tự động gắn dữ liệu mở rộng (album ảnh, quyền riêng tư, cảm xúc, quote share) vào bài viết mới tạo
    LaunchedEffect(posts, pendingExtra) {
        val pending = pendingExtra ?: return@LaunchedEffect
        val matched = posts.firstOrNull { p ->
            p.authorId == pending.authorId && p.timestamp >= pending.createdAtMs - 10_000L
        }
        if (matched != null) {
            pendingExtra = null
            SocialRepository.savePostExtraMetadata(
                postId = matched.id,
                privacy = pending.privacy,
                feeling = pending.feeling,
                extraImages = pending.extraImages,
                quoteAuthorName = pending.quoteAuthorName,
                quoteContent = pending.quoteContent,
                quoteImageUrl = pending.quoteImageUrl
            )
        }
    }

    val matchingUsers = remember(allUsers, searchQuery, currentUser.id, currentUser.blockedIds) {
        val q = searchQuery.trim().removePrefix("@")
        if (q.isBlank()) emptyList()
        else allUsers.filter { u ->
            u.id != currentUser.id &&
                !currentUser.blockedIds.contains(u.id) &&
                (u.displayName.contains(q, ignoreCase = true) || u.username.contains(q, ignoreCase = true))
        }.take(6)
    }

    val filteredPosts = remember(
        posts,
        postExtrasMap,
        searchQuery,
        activeHashtag,
        onlyBookmarked,
        bookmarkedIds,
        currentUser.id,
        currentUser.friendIds,
        currentUser.blockedIds,
        currentUser.role
    ) {
        val q = searchQuery.trim()
        val tagFilter = activeHashtag
        posts.filter { post ->
            if (currentUser.blockedIds.contains(post.authorId)) return@filter false

            val extra = postExtrasMap[post.id]
            val privacy = PostPrivacy.fromCode(extra?.privacy)
            val canView = when (privacy) {
                PostPrivacy.PUBLIC -> true
                PostPrivacy.FRIENDS ->
                    post.authorId == currentUser.id ||
                        currentUser.role == UserRole.ADMIN ||
                        currentUser.friendIds.contains(post.authorId)
                PostPrivacy.ONLY_ME ->
                    post.authorId == currentUser.id || currentUser.role == UserRole.ADMIN
            }
            if (!canView) return@filter false

            if (onlyBookmarked && !bookmarkedIds.contains(post.id)) return@filter false

            val effectiveContent = extra?.editedContent?.takeIf { extra.isEdited && it.isNotBlank() } ?: post.content
            if (!tagFilter.isNullOrBlank() && !effectiveContent.contains(tagFilter, ignoreCase = true)) {
                return@filter false
            }

            if (q.isBlank()) true
            else effectiveContent.contains(q, ignoreCase = true) ||
                post.authorName.contains(q, ignoreCase = true) ||
                (extra?.feeling?.contains(q, ignoreCase = true) == true)
        }
    }

    val myPinnedPostId = userMetaMap[currentUser.id]?.pinnedPostId.orEmpty()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Thanh tìm kiếm + Đã lưu + Hội nhóm + Làm mới
        item(key = "feed_search_tools") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Tìm bài viết, #tag hoặc @người dùng...", fontSize = 13.sp) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(19.dp)) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Default.Close, contentDescription = "Xóa", modifier = Modifier.size(17.dp))
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surface,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surface
                        ),
                        modifier = Modifier.weight(1f)
                    )

                    FilledTonalIconButton(
                        onClick = {
                            if (!isRefreshing) {
                                scope.launch {
                                    isRefreshing = true
                                    delay(500L)
                                    isRefreshing = false
                                    Toast.makeText(context, "Đã làm mới bảng tin", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Làm mới", modifier = Modifier.size(20.dp))
                    }
                }

                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        FilterChip(
                            selected = !onlyBookmarked && activeHashtag == null,
                            onClick = {
                                onlyBookmarked = false
                                activeHashtag = null
                            },
                            label = { Text("Bảng tin", fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                        )
                    }
                    item {
                        FilterChip(
                            selected = onlyBookmarked,
                            onClick = { onlyBookmarked = !onlyBookmarked },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (onlyBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                    contentDescription = null,
                                    tint = if (onlyBookmarked) AmberAccent else Color(0xFF475569),
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text("Đã lưu (${bookmarkedIds.size})", fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                        )
                    }
                    item {
                        AssistChip(
                            onClick = { showCommunityGroupsDialog = true },
                            leadingIcon = {
                                Icon(Icons.Default.Groups, contentDescription = null, tint = IndigoPrimary, modifier = Modifier.size(17.dp))
                            },
                            label = { Text("Hội nhóm", fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                        )
                    }
                    if (!activeHashtag.isNullOrBlank()) {
                        item {
                            InputChip(
                                selected = true,
                                onClick = { activeHashtag = null },
                                label = { Text(activeHashtag!!, fontWeight = FontWeight.Bold, fontSize = 12.sp) },
                                trailingIcon = {
                                    Icon(Icons.Default.Close, contentDescription = "Bỏ lọc", modifier = Modifier.size(15.dp))
                                }
                            )
                        }
                    }
                }

                if (matchingUsers.isNotEmpty()) {
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(2.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Thành viên phù hợp (${matchingUsers.size})",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF64748B)
                            )
                            matchingUsers.forEach { u ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onOpenUserProfile(u.id) }
                                        .padding(vertical = 2.dp)
                                ) {
                                    UserAvatarView(avatarData = u.avatarUrl, size = 30.dp, emojiFontSize = 14.sp)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(u.displayName, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    VerifiedBadgeIcon(isVerified = userMetaMap[u.id]?.isVerified == true, size = 14.dp)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("@${u.username}", fontSize = 12.sp, color = Color(0xFF64748B))
                                }
                            }
                        }
                    }
                }
            }
        }

        // Hàng Tin 24 giờ (Stories)
        item(key = "feed_stories_bar") {
            StoriesBarSection(
                currentUser = currentUser,
                stories = stories,
                onCreateStoryClick = { showCreateStoryDialog = true },
                onOpenStory = { story -> viewingStory = story }
            )
        }

        // Khung đăng bài nhanh gốc (giữ nguyên giao diện ban đầu)
        item(key = "feed_create_post_box") {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(2.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    UserAvatarView(
                        avatarData = currentUser.avatarUrl,
                        size = 42.dp,
                        emojiFontSize = 18.sp,
                        modifier = Modifier.clickable { onOpenUserProfile(currentUser.id) }
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .clickable { showCreatePostDialog = true }
                    ) {
                        Box(
                            contentAlignment = Alignment.CenterStart,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        ) {
                            Text(
                                text = "Bạn đang nghĩ gì?",
                                color = Color(0xFF64748B),
                                fontSize = 14.sp
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    IconButton(onClick = { showCreatePostDialog = true }) {
                        Icon(
                            imageVector = Icons.Default.Image,
                            contentDescription = "Đăng ảnh",
                            tint = Color(0xFF16A34A),
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
            }
        }

        // Gợi ý kết bạn (Những người bạn có thể biết)
        if (!onlyBookmarked && searchQuery.isBlank() && activeHashtag == null) {
            item(key = "feed_friend_suggestions") {
                FriendSuggestionsRow(
                    currentUser = currentUser,
                    allUsers = allUsers,
                    verifiedMap = userMetaMap,
                    onOpenProfile = onOpenUserProfile,
                    onAddFriendClick = { targetUser ->
                        scope.launch {
                            storage.sendFriendRequestOnline(currentUser, targetUser.id)
                                .onSuccess {
                                    Toast.makeText(context, "Đã gửi lời mời kết bạn tới ${targetUser.displayName}!", Toast.LENGTH_SHORT).show()
                                }
                                .onFailure {
                                    Toast.makeText(context, it.message ?: "Không thể gửi lời mời", Toast.LENGTH_SHORT).show()
                                }
                        }
                    }
                )
            }
        }

        if (isInitialLoading || isRefreshing) {
            items(3) {
                ShimmerPostPlaceholder()
            }
        } else if (filteredPosts.isEmpty()) {
            item(key = "feed_empty") {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.Default.DynamicFeed,
                            contentDescription = null,
                            tint = Color(0xFF94A3B8),
                            modifier = Modifier.size(42.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = when {
                                onlyBookmarked -> "Bạn chưa lưu bài viết nào"
                                !activeHashtag.isNullOrBlank() -> "Không có bài viết nào chứa $activeHashtag"
                                searchQuery.isNotBlank() -> "Không tìm thấy bài viết phù hợp"
                                else -> "Chưa có bài viết nào trên bảng tin"
                            },
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF475569)
                        )
                        Text(
                            text = when {
                                onlyBookmarked -> "Nhấn biểu tượng dấu trang trên bài viết để lưu lại xem sau!"
                                searchQuery.isNotBlank() || !activeHashtag.isNullOrBlank() -> "Thử xóa bộ lọc hoặc tìm từ khóa khác."
                                else -> "Hãy là người đầu tiên chia sẻ trạng thái hoặc hình ảnh!"
                            },
                            fontSize = 12.sp,
                            color = Color(0xFF94A3B8)
                        )
                    }
                }
            }
        } else {
            items(filteredPosts, key = { it.id }) { post ->
                val isBookmarked = bookmarkedIds.contains(post.id)
                val postExtra = postExtrasMap[post.id]
                val isVerifiedAuthor = userMetaMap[post.authorId]?.isVerified == true
                val isPinnedByAuthor = post.authorId == currentUser.id && myPinnedPostId == post.id

                SocialPostCard(
                    post = post,
                    currentUser = currentUser,
                    onClickAuthor = { onOpenUserProfile(post.authorId) },
                    onToggleLike = { scope.launch { storage.toggleLikePostOnline(post, currentUser) } },
                    onOpenComments = { activeCommentPost = post },
                    onSharePost = { sharingQuotePost = post },
                    onDeletePost = {
                        scope.launch {
                            storage.deleteSocialPostOnline(post.id)
                            Toast.makeText(context, "Đã xóa bài viết", Toast.LENGTH_SHORT).show()
                        }
                    },
                    postExtra = postExtra,
                    isVerifiedAuthor = isVerifiedAuthor,
                    isPinned = isPinnedByAuthor,
                    isBookmarked = isBookmarked,
                    onToggleBookmark = {
                        scope.launch {
                            UpgradeRepository.toggleBookmarkPost(
                                userId = currentUser.id,
                                postId = post.id,
                                currentlyBookmarked = isBookmarked
                            )
                            Toast.makeText(
                                context,
                                if (isBookmarked) "Đã bỏ lưu bài viết" else "Đã lưu bài viết",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    },
                    onSelectReaction = { emoji ->
                        scope.launch {
                            SocialRepository.togglePostReaction(post.id, emoji, currentUser.id)
                        }
                    },
                    onEditPost = { editingPost = post },
                    onTogglePinPost = {
                        scope.launch {
                            val nextPin = if (isPinnedByAuthor) "" else post.id
                            SocialRepository.setPinnedPostForUser(currentUser.id, nextPin)
                            Toast.makeText(
                                context,
                                if (nextPin.isNotBlank()) "Đã ghim bài viết lên đầu trang cá nhân!"
                                else "Đã bỏ ghim bài viết",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    },
                    onReportPost = { reportingPost = post },
                    onClickHashtag = { tag -> activeHashtag = tag },
                    onOpenImages = { images, idx -> viewerImages = images to idx }
                )
            }
        }
    }

    if (showCreatePostDialog) {
        CreatePostDialog(
            currentUser = currentUser,
            onDismiss = { showCreatePostDialog = false },
            onPublish = { text, primaryImage, extraImages, privacy, feeling ->
                val now = System.currentTimeMillis()
                scope.launch {
                    if (extraImages.isNotEmpty() || privacy != PostPrivacy.PUBLIC || feeling.isNotBlank()) {
                        pendingExtra = PendingPostExtraAttachment(
                            authorId = currentUser.id,
                            createdAtMs = now,
                            privacy = privacy,
                            feeling = feeling,
                            extraImages = extraImages
                        )
                    }
                    storage.createSocialPostOnline(currentUser, text, primaryImage)
                        .onSuccess {
                            showCreatePostDialog = false
                            Toast.makeText(context, "Đã đăng bài viết!", Toast.LENGTH_SHORT).show()
                        }
                        .onFailure {
                            pendingExtra = null
                            Toast.makeText(context, it.message ?: "Lỗi đăng bài", Toast.LENGTH_SHORT).show()
                        }
                }
            }
        )
    }

    if (showCreateStoryDialog) {
        CreateStoryDialog(
            currentUser = currentUser,
            onDismiss = { showCreateStoryDialog = false },
            onPublished = { showCreateStoryDialog = false }
        )
    }

    if (viewingStory != null) {
        StoryViewerDialog(
            story = viewingStory!!,
            currentUser = currentUser,
            allUsers = allUsers,
            onDismiss = { viewingStory = null },
            onDeleteStory = { storyId ->
                scope.launch {
                    SocialRepository.deleteStory(storyId)
                    viewingStory = null
                    Toast.makeText(context, "Đã xóa Tin 24h", Toast.LENGTH_SHORT).show()
                }
            }
        )
    }

    if (showCommunityGroupsDialog) {
        CommunityGroupsDialog(
            currentUser = currentUser,
            verifiedMap = userMetaMap,
            onOpenProfile = onOpenUserProfile,
            onDismiss = { showCommunityGroupsDialog = false }
        )
    }

    if (activeCommentPost != null) {
        val targetPost = activeCommentPost!!
        NestedCommentsBottomSheet(
            post = targetPost,
            currentUser = currentUser,
            allUsers = allUsers,
            verifiedMap = userMetaMap,
            onAddLegacyComment = { text ->
                scope.launch {
                    storage.addPostCommentOnline(targetPost, currentUser, text)
                }
            },
            onOpenProfile = { uid ->
                activeCommentPost = null
                onOpenUserProfile(uid)
            },
            onDismiss = { activeCommentPost = null }
        )
    }

    if (editingPost != null) {
        val target = editingPost!!
        val existingExtra = postExtrasMap[target.id]
        val currentText = existingExtra?.editedContent?.takeIf { existingExtra.isEdited && it.isNotBlank() } ?: target.content
        EditPostDialog(
            initialContent = currentText,
            initialPrivacy = PostPrivacy.fromCode(existingExtra?.privacy),
            onDismiss = { editingPost = null },
            onSave = { newText, newPrivacy ->
                scope.launch {
                    SocialRepository.editPostContent(target.id, newText, newPrivacy)
                        .onSuccess {
                            editingPost = null
                            Toast.makeText(context, "Đã cập nhật bài viết!", Toast.LENGTH_SHORT).show()
                        }
                        .onFailure {
                            Toast.makeText(context, it.message ?: "Lỗi chỉnh sửa bài viết", Toast.LENGTH_SHORT).show()
                        }
                }
            }
        )
    }

    if (sharingQuotePost != null) {
        val target = sharingQuotePost!!
        val existingExtra = postExtrasMap[target.id]
        val origContent = existingExtra?.editedContent?.takeIf { existingExtra.isEdited && it.isNotBlank() } ?: target.content
        QuoteShareDialog(
            post = target.copy(content = origContent),
            onDismiss = { sharingQuotePost = null },
            onConfirmShare = { note, privacy ->
                sharingQuotePost = null
                scope.launch {
                    if (note.isBlank() && privacy == PostPrivacy.PUBLIC) {
                        storage.shareSocialPostOnline(target, currentUser)
                            .onSuccess { Toast.makeText(context, "Đã chia sẻ bài viết lên bảng tin!", Toast.LENGTH_SHORT).show() }
                            .onFailure { Toast.makeText(context, it.message ?: "Lỗi chia sẻ", Toast.LENGTH_SHORT).show() }
                    } else {
                        val now = System.currentTimeMillis()
                        pendingExtra = PendingPostExtraAttachment(
                            authorId = currentUser.id,
                            createdAtMs = now,
                            privacy = privacy,
                            quoteAuthorName = target.authorName,
                            quoteContent = origContent,
                            quoteImageUrl = target.imageUrl
                        )
                        storage.createSocialPostOnline(
                            currentUser,
                            note.trim().ifBlank { "Đã chia sẻ bài viết của ${target.authorName}" },
                            ""
                        ).onSuccess {
                            Toast.makeText(context, "Đã chia sẻ bài viết kèm cảm nghĩ!", Toast.LENGTH_SHORT).show()
                        }.onFailure {
                            pendingExtra = null
                            Toast.makeText(context, it.message ?: "Lỗi chia sẻ", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
        )
    }

    if (reportingPost != null) {
        val target = reportingPost!!
        ReportContentDialog(
            targetTitle = "bài viết của ${target.authorName}",
            onDismiss = { reportingPost = null },
            onSubmitReason = { reason ->
                reportingPost = null
                scope.launch {
                    SocialRepository.submitContentReport(
                        targetType = "POST",
                        targetId = target.id,
                        targetOwnerId = target.authorId,
                        targetLabel = "Bài của ${target.authorName}: ${target.content.ifBlank { "[Hình ảnh]" }}",
                        reporterId = currentUser.id,
                        reporterName = currentUser.displayName,
                        reason = reason
                    ).onSuccess {
                        Toast.makeText(context, "Đã gửi báo cáo tới Quản trị viên!", Toast.LENGTH_SHORT).show()
                    }.onFailure {
                        Toast.makeText(context, it.message ?: "Lỗi gửi báo cáo", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }

    if (viewerImages != null) {
        FullScreenZoomImageDialog(
            images = viewerImages!!.first,
            initialIndex = viewerImages!!.second,
            onDismiss = { viewerImages = null }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun SocialPostCard(
    post: SocialPost,
    currentUser: UserAccount,
    onClickAuthor: () -> Unit,
    onToggleLike: () -> Unit,
    onOpenComments: () -> Unit,
    onSharePost: () -> Unit = {},
    onDeletePost: () -> Unit,
    postExtra: PostExtraData? = null,
    isVerifiedAuthor: Boolean = false,
    isPinned: Boolean = false,
    isBookmarked: Boolean = false,
    onToggleBookmark: (() -> Unit)? = null,
    onSelectReaction: ((String) -> Unit)? = null,
    onEditPost: (() -> Unit)? = null,
    onTogglePinPost: (() -> Unit)? = null,
    onReportPost: (() -> Unit)? = null,
    onClickHashtag: ((String) -> Unit)? = null,
    onOpenImages: ((List<String>, Int) -> Unit)? = null
) {
    val isMine = post.authorId == currentUser.id
    val canDelete = isMine || currentUser.role == UserRole.ADMIN
    val privacy = PostPrivacy.fromCode(postExtra?.privacy)
    val displayContent = remember(post.content, postExtra?.isEdited, postExtra?.editedContent) {
        postExtra?.editedContent?.takeIf { postExtra.isEdited && it.isNotBlank() } ?: post.content
    }

    val extraReactions = postExtra?.reactions.orEmpty()
    val extraReactedUserIds = remember(extraReactions) { extraReactions.values.flatten().toSet() }
    val totalLikes = remember(post.likedBy, extraReactedUserIds, post.boostedLikes) {
        (post.likedBy + extraReactedUserIds).toSet().size + post.boostedLikes
    }

    val myExtraEmoji = remember(extraReactions, currentUser.id) {
        extraReactions.entries.firstOrNull { it.value.contains(currentUser.id) }?.key
    }
    val isLegacyLiked = post.likedBy.contains(currentUser.id)
    val activeReactionEmoji = myExtraEmoji ?: if (isLegacyLiked) "👍" else null

    val topReactionEmojis = remember(extraReactions, post.likedBy, post.boostedLikes) {
        val ranked = extraReactions.entries
            .filter { it.value.isNotEmpty() }
            .sortedByDescending { it.value.size }
            .map { it.key }
            .toMutableList()
        if ((post.likedBy.isNotEmpty() || post.boostedLikes > 0) && !ranked.contains("👍")) {
            ranked.add(0, "👍")
        }
        ranked.take(3)
    }

    val allImages = remember(post.imageUrl, postExtra?.extraImages) {
        buildList {
            if (post.imageUrl.isNotBlank()) add(post.imageUrl)
            postExtra?.extraImages?.forEach { if (it.isNotBlank()) add(it) }
        }
    }

    val hashtags = remember(displayContent) {
        Regex("#[\\p{L}\\p{N}_]+")
            .findAll(displayContent)
            .map { it.value }
            .distinct()
            .toList()
    }

    var showMenu by remember { mutableStateOf(false) }
    var showReactionPicker by remember { mutableStateOf(false) }

    val timeStr = remember(post.timestamp) {
        SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).format(Date(post.timestamp))
    }

    val reactionLabel = when (activeReactionEmoji) {
        "👍" -> "Đã thích"
        "❤️" -> "Yêu thích"
        "😆" -> "Haha"
        "😮" -> "Wow"
        "😢" -> "Buồn"
        "😡" -> "Phẫn nộ"
        else -> "Thích"
    }

    val reactionColor = when (activeReactionEmoji) {
        "👍" -> Color(0xFF2563EB)
        "❤️" -> DangerRed
        "😆", "😮", "😢" -> AmberAccent
        "😡" -> Color(0xFFEA580C)
        else -> Color(0xFF475569)
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(2.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (isPinned) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(start = 14.dp, top = 8.dp)
                ) {
                    Icon(Icons.Default.PushPin, contentDescription = null, tint = IndigoPrimary, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Bài viết đã ghim", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = IndigoPrimary)
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 6.dp, top = if (isPinned) 4.dp else 12.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                UserAvatarView(
                    avatarData = post.authorAvatar,
                    size = 42.dp,
                    emojiFontSize = 18.sp,
                    modifier = Modifier.clickable { onClickAuthor() }
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onClickAuthor() }
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = post.authorName,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        VerifiedBadgeIcon(isVerified = isVerifiedAuthor, size = 15.dp)
                    }
                    if (!postExtra?.feeling.isNullOrBlank()) {
                        Text(
                            text = "đang cảm thấy ${postExtra!!.feeling}",
                            fontSize = 11.sp,
                            color = IndigoPrimary,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "$timeStr • ",
                            fontSize = 12.sp,
                            color = Color(0xFF64748B)
                        )
                        Icon(
                            imageVector = when (privacy) {
                                PostPrivacy.PUBLIC -> Icons.Default.Public
                                PostPrivacy.FRIENDS -> Icons.Default.Group
                                PostPrivacy.ONLY_ME -> Icons.Default.Lock
                            },
                            contentDescription = privacy.label,
                            tint = Color(0xFF64748B),
                            modifier = Modifier.size(13.dp)
                        )
                        if (postExtra?.isEdited == true) {
                            Text(
                                text = " • Đã chỉnh sửa",
                                fontSize = 11.sp,
                                color = Color(0xFF64748B)
                            )
                        }
                    }
                }

                if (onToggleBookmark != null) {
                    IconButton(onClick = onToggleBookmark) {
                        Icon(
                            imageVector = if (isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                            contentDescription = "Lưu bài viết",
                            tint = if (isBookmarked) AmberAccent else Color(0xFF64748B)
                        )
                    }
                }

                Box {
                    IconButton(onClick = { showMenu = true }) {
                        Icon(Icons.Default.MoreHoriz, contentDescription = "Tùy chọn", tint = Color(0xFF64748B))
                    }
                    DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                        if (isMine && onEditPost != null) {
                            DropdownMenuItem(
                                text = { Text("Chỉnh sửa bài viết", fontWeight = FontWeight.SemiBold) },
                                leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                                onClick = {
                                    showMenu = false
                                    onEditPost()
                                }
                            )
                        }
                        if (isMine && onTogglePinPost != null) {
                            DropdownMenuItem(
                                text = { Text(if (isPinned) "Bỏ ghim bài viết" else "Ghim lên trang cá nhân", fontWeight = FontWeight.SemiBold) },
                                leadingIcon = { Icon(Icons.Default.PushPin, contentDescription = null, tint = IndigoPrimary) },
                                onClick = {
                                    showMenu = false
                                    onTogglePinPost()
                                }
                            )
                        }
                        if (!isMine && onReportPost != null) {
                            DropdownMenuItem(
                                text = { Text("Báo cáo bài viết", color = AmberAccent, fontWeight = FontWeight.SemiBold) },
                                leadingIcon = { Icon(Icons.Default.Flag, contentDescription = null, tint = AmberAccent) },
                                onClick = {
                                    showMenu = false
                                    onReportPost()
                                }
                            )
                        }
                        if (canDelete) {
                            DropdownMenuItem(
                                text = { Text("Xóa bài viết", color = DangerRed, fontWeight = FontWeight.SemiBold) },
                                leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = DangerRed) },
                                onClick = {
                                    showMenu = false
                                    onDeletePost()
                                }
                            )
                        }
                    }
                }
            }

            if (displayContent.isNotBlank()) {
                val annotatedText = remember(displayContent) {
                    buildAnnotatedString {
                        val regex = Regex("#[\\p{L}\\p{N}_]+")
                        var lastIdx = 0
                        regex.findAll(displayContent).forEach { match ->
                            if (match.range.first > lastIdx) {
                                append(displayContent.substring(lastIdx, match.range.first))
                            }
                            withStyle(SpanStyle(color = IndigoPrimary, fontWeight = FontWeight.Bold)) {
                                append(match.value)
                            }
                            lastIdx = match.range.last + 1
                        }
                        if (lastIdx < displayContent.length) {
                            append(displayContent.substring(lastIdx))
                        }
                    }
                }
                Text(
                    text = annotatedText,
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
                )

                if (hashtags.isNotEmpty() && onClickHashtag != null) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp)
                    ) {
                        hashtags.forEach { tag ->
                            Text(
                                text = tag,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = IndigoPrimary,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(IndigoPrimary.copy(alpha = 0.08f))
                                    .clickable { onClickHashtag(tag) }
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            // Bài viết trích dẫn (Quote Share)
            if (!postExtra?.quoteAuthorName.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "🔁 Bài viết gốc của ${postExtra!!.quoteAuthorName}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = IndigoPrimary
                        )
                        if (postExtra.quoteContent.isNotBlank()) {
                            Text(
                                text = postExtra.quoteContent,
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        if (postExtra.quoteImageUrl.isNotBlank()) {
                            Base64ImageView(
                                imageData = postExtra.quoteImageUrl,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(170.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        onOpenImages?.invoke(listOf(postExtra.quoteImageUrl), 0)
                                    }
                            )
                        }
                    }
                }
            }

            if (allImages.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                MultiImageAlbumGrid(
                    images = allImages,
                    onImageClick = { idx ->
                        onOpenImages?.invoke(allImages, idx)
                    }
                )
            }

            if (totalLikes > 0 || post.commentCount > 0 || post.shareCount > 0) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (totalLikes > 0) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (topReactionEmojis.isNotEmpty()) {
                                Text(
                                    text = topReactionEmojis.joinToString(""),
                                    fontSize = 14.sp
                                )
                            } else {
                                Surface(
                                    shape = CircleShape,
                                    color = Color(0xFF2563EB),
                                    modifier = Modifier.size(18.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            Icons.Default.ThumbUp,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(11.dp)
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "$totalLikes",
                                fontSize = 12.sp,
                                color = Color(0xFF64748B)
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.width(1.dp))
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (post.commentCount > 0) {
                            Text(
                                text = "${post.commentCount} bình luận",
                                fontSize = 12.sp,
                                color = Color(0xFF64748B),
                                modifier = Modifier.clickable { onOpenComments() }
                            )
                        }
                        if (post.shareCount > 0) {
                            Text(
                                text = "${post.shareCount} chia sẻ",
                                fontSize = 12.sp,
                                color = Color(0xFF64748B)
                            )
                        }
                    }
                }
            }

            if (showReactionPicker && onSelectReaction != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                ) {
                    PostReactionPickerPopup(
                        onSelectEmoji = { emoji ->
                            showReactionPicker = false
                            onSelectReaction(emoji)
                        }
                    )
                }
            }

            HorizontalDivider(color = Color(0xFFF1F5F9), thickness = 1.dp)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .combinedClickable(
                            onClick = {
                                if (myExtraEmoji != null && onSelectReaction != null) {
                                    onSelectReaction(myExtraEmoji)
                                    if (isLegacyLiked) onToggleLike()
                                } else {
                                    onToggleLike()
                                }
                            },
                            onLongClick = {
                                if (onSelectReaction != null) {
                                    showReactionPicker = !showReactionPicker
                                }
                            }
                        )
                        .padding(vertical = 10.dp)
                ) {
                    if (activeReactionEmoji != null && activeReactionEmoji != "👍") {
                        Text(activeReactionEmoji, fontSize = 15.sp)
                    } else {
                        Icon(
                            imageVector = if (activeReactionEmoji != null) Icons.Default.ThumbUp else Icons.Outlined.ThumbUp,
                            contentDescription = "Thích",
                            tint = if (activeReactionEmoji != null) reactionColor else Color(0xFF64748B),
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = reactionLabel,
                        color = reactionColor,
                        fontWeight = if (activeReactionEmoji != null) FontWeight.Bold else FontWeight.Medium,
                        fontSize = 12.sp
                    )
                }

                TextButton(
                    onClick = onOpenComments,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ChatBubbleOutline,
                        contentDescription = "Bình luận",
                        tint = Color(0xFF64748B),
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Bình luận",
                        color = Color(0xFF475569),
                        fontWeight = FontWeight.Medium,
                        fontSize = 12.sp
                    )
                }

                TextButton(
                    onClick = onSharePost,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Share,
                        contentDescription = "Chia sẻ",
                        tint = Color(0xFF64748B),
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Chia sẻ",
                        color = Color(0xFF475569),
                        fontWeight = FontWeight.Medium,
                        fontSize = 12.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun CreatePostDialog(
    currentUser: UserAccount,
    onDismiss: () -> Unit,
    onPublish: (
        text: String,
        primaryImage: String,
        extraImages: List<String>,
        privacy: PostPrivacy,
        feeling: String
    ) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var content by remember { mutableStateOf("") }
    var selectedImages by remember { mutableStateOf<List<String>>(emptyList()) }
    var selectedPrivacy by remember { mutableStateOf(PostPrivacy.PUBLIC) }
    var selectedFeeling by remember { mutableStateOf("") }
    var showFeelingPicker by remember { mutableStateOf(false) }
    var isSubmitting by remember { mutableStateOf(false) }

    val multiImagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetMultipleContents()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            scope.launch {
                val remaining = (4 - selectedImages.size).coerceAtLeast(0)
                val encodedList = withContext(Dispatchers.IO) {
                    uris.take(remaining).mapNotNull { uri ->
                        encodeUriToPostImageDataUrl(context, uri, 680)
                    }
                }
                if (encodedList.isNotEmpty()) {
                    selectedImages = (selectedImages + encodedList).take(4)
                } else {
                    Toast.makeText(context, "Không đọc được ảnh đã chọn", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                UserAvatarView(avatarData = currentUser.avatarUrl, size = 36.dp, emojiFontSize = 16.sp)
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text("Tạo bài viết mới", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    if (selectedFeeling.isNotBlank()) {
                        Text("đang cảm thấy $selectedFeeling", fontSize = 11.sp, color = IndigoPrimary)
                    }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Chọn quyền riêng tư
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(PostPrivacy.entries) { p ->
                        FilterChip(
                            selected = selectedPrivacy == p,
                            onClick = { selectedPrivacy = p },
                            leadingIcon = {
                                Icon(
                                    imageVector = when (p) {
                                        PostPrivacy.PUBLIC -> Icons.Default.Public
                                        PostPrivacy.FRIENDS -> Icons.Default.Group
                                        PostPrivacy.ONLY_ME -> Icons.Default.Lock
                                    },
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                            },
                            label = { Text(p.label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) }
                        )
                    }
                }

                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    placeholder = { Text("${currentUser.displayName} ơi, bạn đang nghĩ gì? (thêm #hashtag)") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                )

                if (selectedImages.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(selectedImages.indices.toList()) { idx ->
                            Box(modifier = Modifier.size(94.dp)) {
                                Base64ImageView(
                                    imageData = selectedImages[idx],
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(12.dp))
                                )
                                IconButton(
                                    onClick = {
                                        selectedImages = selectedImages.toMutableList().also { it.removeAt(idx) }
                                    },
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(2.dp)
                                        .background(Color.Black.copy(alpha = 0.6f), CircleShape)
                                        .size(22.dp)
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = "Bỏ ảnh", tint = Color.White, modifier = Modifier.size(14.dp))
                                }
                            }
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        enabled = selectedImages.size < 4,
                        onClick = { multiImagePicker.launch("image/*") },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, tint = Color(0xFF16A34A), modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Ảnh (${selectedImages.size}/4)", color = Color(0xFF16A34A), fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                    }

                    OutlinedButton(
                        onClick = { showFeelingPicker = !showFeelingPicker },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Mood, contentDescription = null, tint = AmberAccent, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Cảm xúc", color = AmberAccent, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                    }
                }

                if (showFeelingPicker) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(POST_FEELINGS) { feeling ->
                            FilterChip(
                                selected = selectedFeeling == feeling,
                                onClick = {
                                    selectedFeeling = if (selectedFeeling == feeling) "" else feeling
                                },
                                label = { Text(feeling, fontSize = 11.sp) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (isSubmitting) return@Button
                    isSubmitting = true
                    val primary = selectedImages.firstOrNull().orEmpty()
                    val extras = if (selectedImages.size > 1) selectedImages.drop(1) else emptyList()
                    onPublish(content, primary, extras, selectedPrivacy, selectedFeeling)
                },
                enabled = !isSubmitting && (content.isNotBlank() || selectedImages.isNotEmpty()),
                colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary)
            ) {
                Text("Đăng bài", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Hủy") }
        }
    )
}

@Composable
internal fun EditPostDialog(
    initialContent: String,
    initialPrivacy: PostPrivacy,
    onDismiss: () -> Unit,
    onSave: (String, PostPrivacy) -> Unit
) {
    var content by remember { mutableStateOf(initialContent) }
    var privacy by remember { mutableStateOf(initialPrivacy) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Chỉnh sửa bài viết", fontWeight = FontWeight.Bold, fontSize = 17.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(PostPrivacy.entries) { p ->
                        FilterChip(
                            selected = privacy == p,
                            onClick = { privacy = p },
                            label = { Text(p.label, fontSize = 11.sp) }
                        )
                    }
                }
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    minLines = 3,
                    maxLines = 6,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(content, privacy) },
                colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary)
            ) {
                Text("Lưu thay đổi", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Hủy") }
        }
    )
}
