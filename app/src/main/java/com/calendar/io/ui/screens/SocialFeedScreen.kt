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
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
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
import com.calendar.io.ui.theme.FacebookBlue
import com.calendar.io.ui.theme.FacebookDividerDark
import com.calendar.io.ui.theme.FacebookDividerLight
import com.calendar.io.ui.theme.IndigoPrimary
import com.calendar.io.ui.theme.ThemeModeManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*

private val feedDateFormat = object : java.lang.ThreadLocal<SimpleDateFormat>() {
    override fun initialValue(): SimpleDateFormat = SimpleDateFormat("dd/MM HH:mm", Locale.getDefault())
}

private fun formatFacebookRelativeTime(timestamp: Long): String {
    if (timestamp <= 0L) return ""
    val diffMs = (System.currentTimeMillis() - timestamp).coerceAtLeast(0L)
    val minutes = diffMs / 60_000L
    val hours = minutes / 60L
    val days = hours / 24L
    return when {
        minutes < 1L -> "Vừa xong"
        minutes < 60L -> "$minutes phút"
        hours < 24L -> "$hours giờ"
        days < 7L -> "$days ngày"
        else -> feedDateFormat.get()?.format(Date(timestamp)).orEmpty()
    }
}

@Composable
fun SocialFeedScreen(
    storage: AppStorage,
    currentUser: UserAccount,
    onOpenUserProfile: (String) -> Unit,
    onStartMessageUser: (UserAccount) -> Unit = {},
    externalSearchVisible: Boolean = false,
    onExternalSearchVisibleChange: (Boolean) -> Unit = {},
    externalCreatePostSignal: Int = 0,
    externalOpenGroupsSignal: Int = 0,
    externalToggleBookmarkedSignal: Int = 0
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isDark = ThemeModeManager.isDarkTheme.value
    val isGuest = currentUser.isGuestAccount()
    val feedSectionGapColor = if (isDark) FacebookDividerDark else FacebookDividerLight

    val posts by storage.observeSocialPosts().collectAsState(initial = emptyList())
    val allUsers by storage.observeAllUsers().collectAsState(initial = emptyList())
    val stories by remember { SocialRepository.observeActiveStories() }.collectAsState(initial = emptyList())
    val postExtrasMap by remember { SocialRepository.observeAllPostExtras() }.collectAsState(initial = emptyMap())
    val feedPollsMap by remember { V7FeaturesRepository.observeAllFeedPolls() }.collectAsState(initial = emptyMap())
    val activePageAds by remember { FanpageRepository.observeAllActiveAds() }.collectAsState(initial = emptyList())
    val userMetaMap by remember { SocialRepository.observeAllUserSocialMeta() }.collectAsState(initial = emptyMap())
    val bookmarkedIds by remember(currentUser.id) {
        UpgradeRepository.observeBookmarkedPostIds(currentUser.id)
    }.collectAsState(initial = emptySet())

    var searchQuery by remember { mutableStateOf("") }
    var recentSearches by remember { mutableStateOf(V7FeaturesRepository.getRecentSearches(context)) }
    var feedTabMode by remember { mutableIntStateOf(0) } // 0: Tất cả | 1: Bạn bè | 2: Đang theo dõi | 3: Nổi bật
    var activeHashtag by remember { mutableStateOf<String?>(null) }
    var onlyBookmarked by remember { mutableStateOf(false) }
    var hiddenPostIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var isRefreshing by remember { mutableStateOf(false) }
    var isInitialLoading by remember { mutableStateOf(true) }

    var showCreatePostDialog by remember { mutableStateOf(false) }
    var showCreateStoryDialog by remember { mutableStateOf(false) }
    var viewingStory by remember { mutableStateOf<StoryItem?>(null) }
    var showCommunityGroupsDialog by remember { mutableStateOf(false) }
    var showReelsDialog by remember { mutableStateOf(false) }
    var showFanpagesDialog by remember { mutableStateOf(false) }
    var initialFanpageId by remember { mutableStateOf<String?>(null) }
    var activeCommentPost by remember { mutableStateOf<SocialPost?>(null) }
    var reactionBreakdownPost by remember { mutableStateOf<SocialPost?>(null) }
    var memoryDetailPost by remember { mutableStateOf<SocialPost?>(null) }
    var editingPost by remember { mutableStateOf<SocialPost?>(null) }
    var sharingQuotePost by remember { mutableStateOf<SocialPost?>(null) }
    var reportingPost by remember { mutableStateOf<SocialPost?>(null) }
    var postToDelete by remember { mutableStateOf<SocialPost?>(null) }
    var viewerImages by remember { mutableStateOf<Pair<List<String>, Int>?>(null) }

    LaunchedEffect(Unit) {
        delay(450L)
        isInitialLoading = false
    }

    LaunchedEffect(searchQuery) {
        val clean = searchQuery.trim()
        if (clean.length >= 2) {
            delay(1200L)
            V7FeaturesRepository.addRecentSearch(context, clean)
            recentSearches = V7FeaturesRepository.getRecentSearches(context)
        }
    }

    LaunchedEffect(externalCreatePostSignal) {
        if (externalCreatePostSignal > 0 && !isGuest) {
            showCreatePostDialog = true
        }
    }

    LaunchedEffect(externalOpenGroupsSignal) {
        if (externalOpenGroupsSignal > 0 && !isGuest) {
            showCommunityGroupsDialog = true
        }
    }

    LaunchedEffect(externalToggleBookmarkedSignal) {
        if (externalToggleBookmarkedSignal > 0) {
            onlyBookmarked = !onlyBookmarked
        }
    }

    val followingAuthorIds = remember(allUsers, currentUser.id) {
        allUsers.filter { it.followerIds.contains(currentUser.id) }.map { it.id }.toSet()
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
        hiddenPostIds,
        feedTabMode,
        followingAuthorIds,
        currentUser.id,
        currentUser.friendIds,
        currentUser.blockedIds,
        currentUser.role
    ) {
        val q = searchQuery.trim()
        val tagFilter = activeHashtag
        val base = posts.filter { post ->
            if (hiddenPostIds.contains(post.id)) return@filter false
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

            when (feedTabMode) {
                1 -> if (post.authorId != currentUser.id && !currentUser.friendIds.contains(post.authorId)) return@filter false
                2 -> if (post.authorId != currentUser.id && !followingAuthorIds.contains(post.authorId)) return@filter false
            }

            val effectiveContent = extra?.editedContent?.takeIf { extra.isEdited && it.isNotBlank() } ?: post.content
            if (!tagFilter.isNullOrBlank() && !effectiveContent.contains(tagFilter, ignoreCase = true)) {
                return@filter false
            }

            if (q.isBlank()) true
            else effectiveContent.contains(q, ignoreCase = true) ||
                post.authorName.contains(q, ignoreCase = true) ||
                (extra?.feeling?.contains(q, ignoreCase = true) == true)
        }
        if (feedTabMode == 3) {
            base.sortedByDescending { p ->
                val ex = postExtrasMap[p.id]
                val rxCount = ex?.reactions?.values?.sumOf { it.size } ?: 0
                (p.likedBy.size + rxCount + p.boostedLikes) * 2 + p.commentCount * 3 + p.shareCount * 4
            }
        } else base
    }

    val myPinnedPostId = userMetaMap[currentUser.id]?.pinnedPostId.orEmpty()
    val showSearchSection = externalSearchVisible || searchQuery.isNotBlank() || onlyBookmarked || !activeHashtag.isNullOrBlank()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(feedSectionGapColor),
        contentPadding = PaddingValues(bottom = 16.dp)
    ) {
        // 1. Thanh tìm kiếm & lọc (mở khi bấm icon kính lúp trên thanh tiêu đề hoặc đang lọc)
        if (showSearchSection) {
            item(key = "feed_search_tools") {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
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
                                IconButton(
                                    onClick = {
                                        if (searchQuery.isNotEmpty()) {
                                            searchQuery = ""
                                        } else {
                                            onExternalSearchVisibleChange(false)
                                        }
                                    }
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = "Đóng", modifier = Modifier.size(17.dp))
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(50),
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
                                label = { Text("Tất cả", fontWeight = FontWeight.Bold, fontSize = 12.sp) }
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
                                onClick = {
                                    if (isGuest) showGuestRestrictionToast(context)
                                    else showCommunityGroupsDialog = true
                                },
                                leadingIcon = {
                                    Icon(Icons.Default.Groups, contentDescription = null, tint = FacebookBlue, modifier = Modifier.size(17.dp))
                                },
                                label = { Text("Hội nhóm", fontWeight = FontWeight.Bold, fontSize = 12.sp) },
                                modifier = Modifier.alpha(if (isGuest) GUEST_RESTRICTION_ALPHA else 1f)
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

                    if (searchQuery.isBlank() && recentSearches.isNotEmpty()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Tìm kiếm gần đây",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF64748B)
                            )
                            Text(
                                text = "Xóa lịch sử",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = DangerRed,
                                modifier = Modifier.clickable {
                                    V7FeaturesRepository.clearRecentSearches(context)
                                    recentSearches = emptyList()
                                }
                            )
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(recentSearches) { itemQuery ->
                                AssistChip(
                                    onClick = { searchQuery = itemQuery },
                                    leadingIcon = {
                                        Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(15.dp))
                                    },
                                    label = { Text(itemQuery, fontSize = 12.sp) }
                                )
                            }
                        }
                    }

                    if (matchingUsers.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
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
                                            .clickable {
                                                V7FeaturesRepository.addRecentSearch(context, searchQuery.ifBlank { u.displayName })
                                                recentSearches = V7FeaturesRepository.getRecentSearches(context)
                                                onOpenUserProfile(u.id)
                                            }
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
                HorizontalDivider(color = feedSectionGapColor, thickness = 1.dp)
            }
        }

        // 2. Khung "Bạn đang nghĩ gì?" đặt trên cùng giống ảnh Facebook
        item(key = "feed_create_post_box") {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    UserAvatarView(
                        avatarData = currentUser.avatarUrl,
                        size = 40.dp,
                        emojiFontSize = 18.sp,
                        modifier = Modifier.clickable { onOpenUserProfile(currentUser.id) }
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, if (isDark) Color(0xFF3A3B3C) else Color(0xFFCED0D4)),
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                            .alpha(if (isGuest) GUEST_RESTRICTION_ALPHA else 1f)
                            .clickable {
                                if (isGuest) showGuestRestrictionToast(context)
                                else showCreatePostDialog = true
                            }
                    ) {
                        Box(
                            contentAlignment = Alignment.CenterStart,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        ) {
                            Text(
                                text = "Bạn đang nghĩ gì?",
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    IconButton(
                        onClick = {
                            if (isGuest) showGuestRestrictionToast(context)
                            else showCreatePostDialog = true
                        },
                        modifier = Modifier
                            .size(38.dp)
                            .alpha(if (isGuest) GUEST_RESTRICTION_ALPHA else 1f)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Image,
                            contentDescription = "Đăng ảnh",
                            tint = if (isDark) Color(0xFFB0B3B8) else Color(0xFF65676B),
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
            }
        }

        // 3. Hàng Tin 24 giờ (Stories) ngay phía dưới khung "Bạn đang nghĩ gì?"
        item(key = "feed_stories_bar") {
            StoriesBarSection(
                currentUser = currentUser,
                stories = stories,
                onCreateStoryClick = { showCreateStoryDialog = true },
                onOpenStory = { story -> viewingStory = story }
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .background(feedSectionGapColor)
            )
        }

        // Thanh bộ lọc Bảng tin kiểu Facebook + nút Reels nhanh
        item(key = "feed_mode_bar") {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
            ) {
                val tabItems = listOf(
                    0 to "Tất cả",
                    1 to "Bạn bè",
                    2 to "Đang theo dõi",
                    3 to "🔥 Nổi bật"
                )
                items(tabItems) { (mode, label) ->
                    FilterChip(
                        selected = feedTabMode == mode && !onlyBookmarked,
                        onClick = {
                            onlyBookmarked = false
                            feedTabMode = mode
                        },
                        label = { Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
                    )
                }
                item {
                    AssistChip(
                        onClick = { showReelsDialog = true },
                        leadingIcon = {
                            Icon(Icons.Default.Movie, contentDescription = null, tint = Color(0xFFEC4899), modifier = Modifier.size(16.dp))
                        },
                        label = { Text("Reels", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFFEC4899)) }
                    )
                }
                item {
                    AssistChip(
                        onClick = {
                            initialFanpageId = null
                            showFanpagesDialog = true
                        },
                        leadingIcon = {
                            Icon(Icons.Default.Flag, contentDescription = null, tint = Color(0xFFF97316), modifier = Modifier.size(16.dp))
                        },
                        label = { Text("Trang", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFFF97316)) }
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .background(feedSectionGapColor)
            )
        }

        // Nhắc sinh nhật bạn bè & Kỷ niệm ngày này năm xưa
        item(key = "feed_birthdays_memories") {
            BirthdayAndMemoriesSection(
                currentUser = currentUser,
                allUsers = allUsers,
                allPosts = posts,
                onWishBirthday = { friend ->
                    scope.launch {
                        storage.sendPrivateMessageOnline(
                            currentUser,
                            friend,
                            "🎂 Chúc mừng sinh nhật ${friend.displayName}! Chúc bạn một tuổi mới thật nhiều niềm vui và thành công nhé! 🎉"
                        ).onSuccess {
                            Toast.makeText(context, "Đã gửi lời chúc sinh nhật tới ${friend.displayName}!", Toast.LENGTH_SHORT).show()
                        }.onFailure {
                            Toast.makeText(context, it.message ?: "Không gửi được lời chúc", Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                onOpenMemoryPost = { mem -> memoryDetailPost = mem }
            )
        }

        if (isInitialLoading || isRefreshing) {
            items(3) {
                ShimmerPostPlaceholder()
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .background(feedSectionGapColor)
                )
            }
        } else if (filteredPosts.isEmpty()) {
            item(key = "feed_empty") {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth()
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
                                onlyBookmarked -> "Mở menu ••• trên bài viết để lưu lại xem sau!"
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
            items(filteredPosts.size, key = { idx -> filteredPosts[idx].id }) { index ->
                val post = filteredPosts[index]
                val isBookmarked = bookmarkedIds.contains(post.id)
                val postExtra = postExtrasMap[post.id]
                val feedPoll = feedPollsMap[post.id]
                val isVerifiedAuthor = userMetaMap[post.authorId]?.isVerified == true
                val isPinnedByAuthor = post.authorId == currentUser.id && myPinnedPostId == post.id

                SocialPostCard(
                    post = post,
                    currentUser = currentUser,
                    onClickAuthor = { onOpenUserProfile(post.authorId) },
                    onToggleLike = { scope.launch { storage.toggleLikePostOnline(post, currentUser) } },
                    onOpenComments = { activeCommentPost = post },
                    onSharePost = { sharingQuotePost = post },
                    onDeletePost = { postToDelete = post },
                    postExtra = postExtra,
                    feedPoll = feedPoll,
                    onVoteFeedPoll = { optId ->
                        scope.launch { V7FeaturesRepository.voteFeedPoll(post.id, optId, currentUser.id) }
                    },
                    onOpenReactionsList = { reactionBreakdownPost = post },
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
                    onOpenImages = { images, idx -> viewerImages = images to idx },
                    onHidePost = {
                        hiddenPostIds = hiddenPostIds + post.id
                        Toast.makeText(context, "Đã ẩn bài viết khỏi bảng tin", Toast.LENGTH_SHORT).show()
                    },
                    isEdgeToEdge = true
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .background(feedSectionGapColor)
                )

                // Xen kẽ Gợi ý kết bạn sau bài viết đầu tiên (không che phần đầu bảng tin giống Facebook)
                if (index == 0 && !onlyBookmarked && searchQuery.isBlank() && activeHashtag == null) {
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
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .background(feedSectionGapColor)
                    )
                }

                // Xen kẽ bài Quảng cáo Trang (Được tài trợ) chuẩn Facebook vào Bảng tin
                val shouldShowAdHere = activePageAds.isNotEmpty() &&
                    !onlyBookmarked &&
                    searchQuery.isBlank() &&
                    activeHashtag == null &&
                    ((filteredPosts.size == 1 && index == 0) || (index >= 1 && (index - 1) % 3 == 0))
                if (shouldShowAdHere) {
                    val adSlot = if (filteredPosts.size == 1) 0 else (index - 1) / 3
                    val adItem = activePageAds[adSlot % activePageAds.size]
                    SponsoredFeedAdCard(
                        ad = adItem,
                        onOpenPage = {
                            scope.launch { FanpageRepository.recordAdClick(adItem.id) }
                            initialFanpageId = adItem.pageId
                            showFanpagesDialog = true
                        },
                        onClickCta = {
                            scope.launch { FanpageRepository.recordAdClick(adItem.id) }
                            if (adItem.ctaLabel == "Nhắn tin ngay") {
                                val owner = allUsers.find { it.id == adItem.creatorId }
                                if (owner != null && owner.id != currentUser.id) {
                                    onStartMessageUser(owner)
                                } else {
                                    initialFanpageId = adItem.pageId
                                    showFanpagesDialog = true
                                }
                            } else {
                                initialFanpageId = adItem.pageId
                                showFanpagesDialog = true
                            }
                        }
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .background(feedSectionGapColor)
                    )
                }
            }
        }
    }

    if (postToDelete != null) {
        val target = postToDelete!!
        AlertDialog(
            onDismissRequest = { postToDelete = null },
            title = { Text("Xóa bài viết?", fontWeight = FontWeight.Bold) },
            text = { Text("Bài viết này sẽ bị xóa vĩnh viễn và không thể khôi phục.") },
            confirmButton = {
                Button(
                    onClick = {
                        postToDelete = null
                        scope.launch {
                            storage.deleteSocialPostOnline(target.id)
                            Toast.makeText(context, "Đã xóa bài viết", Toast.LENGTH_SHORT).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DangerRed)
                ) {
                    Text("Xóa")
                }
            },
            dismissButton = {
                TextButton(onClick = { postToDelete = null }) { Text("Hủy") }
            }
        )
    }

    if (showCreatePostDialog) {
        val myFriendsList = remember(allUsers, currentUser.friendIds) {
            allUsers.filter { currentUser.friendIds.contains(it.id) && !it.isBanned }
        }
        CreatePostDialog(
            currentUser = currentUser,
            friends = myFriendsList,
            onDismiss = { showCreatePostDialog = false },
            onPublish = { text, primaryImage, extraImages, privacy, feeling, taggedFriends, pollQuestion, pollOptions, onDone ->
                scope.launch {
                    val effectiveText = text.ifBlank {
                        if (pollQuestion.isNotBlank()) "📊 $pollQuestion" else ""
                    }
                    storage.createSocialPostReturningIdOnline(currentUser, effectiveText, primaryImage)
                        .onSuccess { newPostId ->
                            if (extraImages.isNotEmpty() || privacy != PostPrivacy.PUBLIC || feeling.isNotBlank() || taggedFriends.isNotEmpty()) {
                                SocialRepository.savePostExtraMetadata(
                                    postId = newPostId,
                                    privacy = privacy,
                                    feeling = feeling,
                                    extraImages = extraImages,
                                    taggedUserIds = taggedFriends.map { it.id },
                                    taggedUserNames = taggedFriends.map { it.displayName }
                                )
                            }
                            if (pollQuestion.isNotBlank() && pollOptions.size >= 2) {
                                V7FeaturesRepository.createFeedPoll(newPostId, pollQuestion, pollOptions)
                            }
                            onDone()
                            showCreatePostDialog = false
                            Toast.makeText(context, "Đã đăng bài viết!", Toast.LENGTH_SHORT).show()
                        }
                        .onFailure {
                            onDone()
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
        val activeStory = viewingStory!!
        StoryViewerDialog(
            story = activeStory,
            currentUser = currentUser,
            allUsers = allUsers,
            onDismiss = { viewingStory = null },
            onDeleteStory = { storyId ->
                scope.launch {
                    SocialRepository.deleteStory(storyId)
                    viewingStory = null
                    Toast.makeText(context, "Đã xóa Tin 24h", Toast.LENGTH_SHORT).show()
                }
            },
            onReplyStory = { replyMsg ->
                scope.launch {
                    val targetAuthor = allUsers.find { it.id == activeStory.authorId }
                    if (targetAuthor != null) {
                        val quoted = "↪ Trả lời Tin 24h của ${activeStory.authorName}: \"${activeStory.textContent.ifBlank { "📷 Hình ảnh" }.take(50)}\"\n$replyMsg"
                        storage.sendPrivateMessageOnline(currentUser, targetAuthor, quoted)
                            .onFailure { err ->
                                Toast.makeText(context, err.message ?: "Chỉ bạn bè mới trả lời Tin 24h được", Toast.LENGTH_SHORT).show()
                            }
                    }
                }
            },
            onSaveHighlight = { hlTitle ->
                scope.launch {
                    V7FeaturesRepository.saveStoryToHighlight(currentUser.id, hlTitle, activeStory)
                }
            }
        )
    }

    if (reactionBreakdownPost != null) {
        val target = reactionBreakdownPost!!
        ReactionBreakdownBottomSheet(
            post = target,
            postExtra = postExtrasMap[target.id],
            allUsers = allUsers,
            verifiedMap = userMetaMap,
            onOpenProfile = { uid ->
                reactionBreakdownPost = null
                onOpenUserProfile(uid)
            },
            onDismiss = { reactionBreakdownPost = null }
        )
    }

    if (showReelsDialog) {
        ReelsScreenDialog(
            storage = storage,
            currentUser = currentUser,
            allUsers = allUsers,
            verifiedMap = userMetaMap,
            onOpenUserProfile = { uid ->
                showReelsDialog = false
                onOpenUserProfile(uid)
            },
            onDismiss = { showReelsDialog = false }
        )
    }

    if (memoryDetailPost != null) {
        val mem = memoryDetailPost!!
        PostDetailDialog(
            post = mem,
            postExtra = postExtrasMap[mem.id],
            feedPoll = feedPollsMap[mem.id],
            storage = storage,
            currentUser = currentUser,
            allUsers = allUsers,
            verifiedMap = userMetaMap,
            isBookmarked = bookmarkedIds.contains(mem.id),
            onOpenUserProfile = { uid ->
                memoryDetailPost = null
                onOpenUserProfile(uid)
            },
            onDismiss = { memoryDetailPost = null }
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

    if (showFanpagesDialog) {
        FanpagesHubDialog(
            currentUser = currentUser,
            verifiedMap = userMetaMap,
            initialPageId = initialFanpageId,
            onOpenProfile = onOpenUserProfile,
            onStartMessageToOwner = onStartMessageUser,
            onDismiss = {
                showFanpagesDialog = false
                initialFanpageId = null
            }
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
                        storage.createSocialPostReturningIdOnline(
                            currentUser,
                            note.trim().ifBlank { "Đã chia sẻ bài viết của ${target.authorName}" },
                            ""
                        ).onSuccess { newPostId ->
                            SocialRepository.savePostExtraMetadata(
                                postId = newPostId,
                                privacy = privacy,
                                quoteAuthorName = target.authorName,
                                quoteContent = origContent,
                                quoteImageUrl = target.imageUrl
                            )
                            storage.incrementPostShareCountOnline(target, currentUser)
                            Toast.makeText(context, "Đã chia sẻ bài viết kèm cảm nghĩ!", Toast.LENGTH_SHORT).show()
                        }.onFailure {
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
    onOpenImages: ((List<String>, Int) -> Unit)? = null,
    onHidePost: (() -> Unit)? = null,
    isEdgeToEdge: Boolean = false,
    feedPoll: FeedPollData? = null,
    onVoteFeedPoll: ((String) -> Unit)? = null,
    onOpenReactionsList: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val isGuest = currentUser.isGuestAccount()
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
    var isContentExpanded by remember(post.id) { mutableStateOf(false) }
    val isLongContent = remember(displayContent) { displayContent.length > 110 || displayContent.count { it == '\n' } >= 2 }

    val timeStr = remember(post.timestamp) {
        formatFacebookRelativeTime(post.timestamp)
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
        "👍" -> FacebookBlue
        "❤️" -> DangerRed
        "😆", "😮", "😢" -> AmberAccent
        "😡" -> Color(0xFFEA580C)
        else -> Color(0xFF65676B)
    }

    Surface(
        shape = if (isEdgeToEdge) RoundedCornerShape(0.dp) else RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = if (isEdgeToEdge) 0.dp else 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (isPinned) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(start = 12.dp, top = 8.dp)
                ) {
                    Icon(Icons.Default.PushPin, contentDescription = null, tint = FacebookBlue, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Bài viết đã ghim", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = FacebookBlue)
                }
            }

            // Header bài viết kiểu Facebook: Avatar | Tên + Tích xanh + "3 giờ • 🌐" | •••  ×
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 4.dp, top = if (isPinned) 4.dp else 10.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                UserAvatarView(
                    avatarData = post.authorAvatar,
                    size = 40.dp,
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
                    val taggedNames = postExtra?.taggedUserNames.orEmpty()
                    val statusLine = buildString {
                        if (!postExtra?.feeling.isNullOrBlank()) {
                            append("đang cảm thấy ${postExtra!!.feeling}")
                        }
                        if (taggedNames.isNotEmpty()) {
                            if (isNotEmpty()) append(" • ")
                            append("cùng với ")
                            append(
                                if (taggedNames.size <= 2) taggedNames.joinToString(" và ")
                                else "${taggedNames.first()} và ${taggedNames.size - 1} người khác"
                            )
                        }
                    }
                    if (statusLine.isNotBlank()) {
                        Text(
                            text = statusLine,
                            fontSize = 11.sp,
                            color = FacebookBlue,
                            fontWeight = FontWeight.Medium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "$timeStr • ",
                            fontSize = 12.sp,
                            color = Color(0xFF65676B)
                        )
                        Icon(
                            imageVector = when (privacy) {
                                PostPrivacy.PUBLIC -> Icons.Default.Public
                                PostPrivacy.FRIENDS -> Icons.Default.Group
                                PostPrivacy.ONLY_ME -> Icons.Default.Lock
                            },
                            contentDescription = privacy.label,
                            tint = Color(0xFF65676B),
                            modifier = Modifier.size(13.dp)
                        )
                        if (postExtra?.isEdited == true) {
                            Text(
                                text = " • Đã chỉnh sửa",
                                fontSize = 11.sp,
                                color = Color(0xFF65676B)
                            )
                        }
                    }
                }

                Box {
                    IconButton(
                        onClick = { showMenu = true },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(Icons.Default.MoreHoriz, contentDescription = "Tùy chọn", tint = Color(0xFF65676B))
                    }
                    DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                        if (onToggleBookmark != null) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = if (isBookmarked) "Bỏ lưu bài viết" else "Lưu bài viết",
                                        fontWeight = FontWeight.SemiBold
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                        contentDescription = null,
                                        tint = if (isBookmarked) AmberAccent else Color(0xFF475569)
                                    )
                                },
                                onClick = {
                                    showMenu = false
                                    onToggleBookmark()
                                }
                            )
                        }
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
                                leadingIcon = { Icon(Icons.Default.PushPin, contentDescription = null, tint = FacebookBlue) },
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

                if (onHidePost != null) {
                    IconButton(
                        onClick = onHidePost,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Ẩn bài viết",
                            tint = Color(0xFF65676B),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            if (displayContent.isNotBlank()) {
                val truncatedPreview = remember(displayContent) {
                    val lines = displayContent.lines()
                    val byLines = if (lines.size > 2) lines.take(2).joinToString("\n") else displayContent
                    if (byLines.length > 105) byLines.take(105).trimEnd() else byLines.trimEnd()
                }
                val canTruncate = truncatedPreview.length < displayContent.trimEnd().length
                val shownText = remember(displayContent, truncatedPreview, isContentExpanded, canTruncate) {
                    if (!canTruncate || isContentExpanded) displayContent else truncatedPreview
                }
                val annotatedText = remember(shownText, canTruncate, isContentExpanded) {
                    buildAnnotatedString {
                        val regex = Regex("#[\\p{L}\\p{N}_]+")
                        var lastIdx = 0
                        regex.findAll(shownText).forEach { match ->
                            if (match.range.first > lastIdx) {
                                append(shownText.substring(lastIdx, match.range.first))
                            }
                            withStyle(SpanStyle(color = FacebookBlue, fontWeight = FontWeight.Bold)) {
                                append(match.value)
                            }
                            lastIdx = match.range.last + 1
                        }
                        if (lastIdx < shownText.length) {
                            append(shownText.substring(lastIdx))
                        }
                        if (canTruncate && !isContentExpanded) {
                            withStyle(SpanStyle(color = Color(0xFF65676B), fontWeight = FontWeight.SemiBold)) {
                                append("... xem thêm")
                            }
                        }
                    }
                }
                Text(
                    text = annotatedText,
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = canTruncate) { isContentExpanded = !isContentExpanded }
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                )

                if (hashtags.isNotEmpty() && onClickHashtag != null) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                    ) {
                        hashtags.forEach { tag ->
                            Text(
                                text = tag,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = FacebookBlue,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(FacebookBlue.copy(alpha = 0.08f))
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
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, Color(0xFFE4E6EB)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "🔁 Bài viết gốc của ${postExtra!!.quoteAuthorName}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = FacebookBlue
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

            if (feedPoll != null) {
                FeedPollCard(
                    poll = feedPoll,
                    currentUserId = currentUser.id,
                    onVote = { optId -> onVoteFeedPoll?.invoke(optId) }
                )
            }

            if (totalLikes > 0 || post.commentCount > 0 || post.shareCount > 0) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (totalLikes > 0) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(enabled = onOpenReactionsList != null) {
                                    onOpenReactionsList?.invoke()
                                }
                                .padding(vertical = 2.dp, horizontal = 2.dp)
                        ) {
                            if (topReactionEmojis.isNotEmpty()) {
                                Text(
                                    text = topReactionEmojis.joinToString(""),
                                    fontSize = 14.sp
                                )
                            } else {
                                Surface(
                                    shape = CircleShape,
                                    color = FacebookBlue,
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
                                color = Color(0xFF65676B)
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
                                color = Color(0xFF65676B),
                                modifier = Modifier
                                    .alpha(if (isGuest) GUEST_RESTRICTION_ALPHA else 1f)
                                    .clickable {
                                        if (isGuest) showGuestRestrictionToast(context)
                                        else onOpenComments()
                                    }
                            )
                        }
                        if (post.shareCount > 0) {
                            Text(
                                text = "${post.shareCount} chia sẻ",
                                fontSize = 12.sp,
                                color = Color(0xFF65676B)
                            )
                        }
                    }
                }
            }

            if (showReactionPicker && onSelectReaction != null && !isGuest) {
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

            HorizontalDivider(
                color = Color(0xFFE4E6EB),
                thickness = 0.8.dp,
                modifier = Modifier.padding(horizontal = 12.dp)
            )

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
                        .clip(RoundedCornerShape(8.dp))
                        .alpha(if (isGuest) GUEST_RESTRICTION_ALPHA else 1f)
                        .combinedClickable(
                            onClick = {
                                if (isGuest) {
                                    showGuestRestrictionToast(context)
                                } else if (myExtraEmoji != null && onSelectReaction != null) {
                                    onSelectReaction(myExtraEmoji)
                                    if (isLegacyLiked) onToggleLike()
                                } else {
                                    onToggleLike()
                                }
                            },
                            onLongClick = {
                                if (isGuest) {
                                    showGuestRestrictionToast(context)
                                } else if (onSelectReaction != null) {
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
                            tint = if (activeReactionEmoji != null) reactionColor else Color(0xFF65676B),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = reactionLabel,
                        color = reactionColor,
                        fontWeight = if (activeReactionEmoji != null) FontWeight.Bold else FontWeight.SemiBold,
                        fontSize = 13.sp
                    )
                }

                TextButton(
                    onClick = {
                        if (isGuest) showGuestRestrictionToast(context)
                        else onOpenComments()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .alpha(if (isGuest) GUEST_RESTRICTION_ALPHA else 1f)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ChatBubbleOutline,
                        contentDescription = "Bình luận",
                        tint = Color(0xFF65676B),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "Bình luận",
                        color = Color(0xFF65676B),
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp
                    )
                }

                TextButton(
                    onClick = {
                        if (isGuest) showGuestRestrictionToast(context)
                        else onSharePost()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .alpha(if (isGuest) GUEST_RESTRICTION_ALPHA else 1f)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Share,
                        contentDescription = "Chia sẻ",
                        tint = Color(0xFF65676B),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "Chia sẻ",
                        color = Color(0xFF65676B),
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun CreatePostDialog(
    currentUser: UserAccount,
    friends: List<UserAccount> = emptyList(),
    onDismiss: () -> Unit,
    onPublish: (
        text: String,
        primaryImage: String,
        extraImages: List<String>,
        privacy: PostPrivacy,
        feeling: String,
        taggedFriends: List<UserAccount>,
        pollQuestion: String,
        pollOptions: List<String>,
        onDone: () -> Unit
    ) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var content by remember { mutableStateOf("") }
    var selectedImages by remember { mutableStateOf<List<String>>(emptyList()) }
    var selectedPrivacy by remember { mutableStateOf(PostPrivacy.PUBLIC) }
    var selectedFeeling by remember { mutableStateOf("") }
    var showFeelingPicker by remember { mutableStateOf(false) }
    var taggedFriends by remember { mutableStateOf<List<UserAccount>>(emptyList()) }
    var showTagFriendsDialog by remember { mutableStateOf(false) }
    var showPollBuilder by remember { mutableStateOf(false) }
    var pollQuestion by remember { mutableStateOf("") }
    var pollOption1 by remember { mutableStateOf("") }
    var pollOption2 by remember { mutableStateOf("") }
    var pollOption3 by remember { mutableStateOf("") }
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

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { showTagFriendsDialog = true },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.PersonAddAlt1, contentDescription = null, tint = FacebookBlue, modifier = Modifier.size(17.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (taggedFriends.isEmpty()) "Gắn thẻ" else "Thẻ (${taggedFriends.size})",
                            color = FacebookBlue,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp
                        )
                    }
                    OutlinedButton(
                        onClick = { showPollBuilder = !showPollBuilder },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Poll, contentDescription = null, tint = Color(0xFF8B5CF6), modifier = Modifier.size(17.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Bình chọn", color = Color(0xFF8B5CF6), fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                    }
                }

                if (taggedFriends.isNotEmpty()) {
                    Text(
                        text = "Cùng với: ${taggedFriends.joinToString(", ") { it.displayName }}",
                        fontSize = 11.sp,
                        color = FacebookBlue,
                        fontWeight = FontWeight.Medium
                    )
                }

                if (showPollBuilder) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(10.dp)
                        ) {
                            Text("Tạo bình chọn trên Bảng tin", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF8B5CF6))
                            OutlinedTextField(
                                value = pollQuestion,
                                onValueChange = { pollQuestion = it },
                                placeholder = { Text("Câu hỏi bình chọn...", fontSize = 12.sp) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = pollOption1,
                                onValueChange = { pollOption1 = it },
                                placeholder = { Text("Lựa chọn 1", fontSize = 12.sp) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = pollOption2,
                                onValueChange = { pollOption2 = it },
                                placeholder = { Text("Lựa chọn 2", fontSize = 12.sp) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = pollOption3,
                                onValueChange = { pollOption3 = it },
                                placeholder = { Text("Lựa chọn 3 (tùy chọn)", fontSize = 12.sp) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            val validPollOptions = listOf(pollOption1, pollOption2, pollOption3).map { it.trim() }.filter { it.isNotEmpty() }
            val hasValidPoll = showPollBuilder && pollQuestion.isNotBlank() && validPollOptions.size >= 2
            Button(
                onClick = {
                    if (isSubmitting) return@Button
                    isSubmitting = true
                    val primary = selectedImages.firstOrNull().orEmpty()
                    val extras = if (selectedImages.size > 1) selectedImages.drop(1) else emptyList()
                    onPublish(
                        content,
                        primary,
                        extras,
                        selectedPrivacy,
                        selectedFeeling,
                        taggedFriends,
                        if (hasValidPoll) pollQuestion.trim() else "",
                        if (hasValidPoll) validPollOptions else emptyList()
                    ) {
                        isSubmitting = false
                    }
                },
                enabled = !isSubmitting && (content.isNotBlank() || selectedImages.isNotEmpty() || hasValidPoll),
                colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary)
            ) {
                Text(if (isSubmitting) "Đang đăng..." else "Đăng bài", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSubmitting) { Text("Hủy") }
        }
    )

    if (showTagFriendsDialog) {
        TagFriendsPickerDialog(
            friends = friends,
            initialSelectedIds = taggedFriends.map { it.id }.toSet(),
            onDismiss = { showTagFriendsDialog = false },
            onConfirm = { picked ->
                taggedFriends = picked
                showTagFriendsDialog = false
            }
        )
    }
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
