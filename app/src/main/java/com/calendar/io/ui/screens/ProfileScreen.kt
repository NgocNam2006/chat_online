package com.calendar.io.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calendar.io.data.*
import com.calendar.io.model.SocialPost
import com.calendar.io.model.UserAccount
import com.calendar.io.model.UserRole
import com.calendar.io.ui.components.*
import com.calendar.io.ui.theme.AmberAccent
import com.calendar.io.ui.theme.DangerRed
import com.calendar.io.ui.theme.EmeraldPrimary
import com.calendar.io.ui.theme.IndigoPrimary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ProfileScreen(
    storage: AppStorage,
    currentUser: UserAccount,
    targetUserId: String,
    onBack: (() -> Unit)? = null,
    onOpenSettings: () -> Unit = {},
    onStartPrivateChat: (UserAccount) -> Unit = {},
    onOpenOtherProfile: ((String) -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val allUsers by storage.observeAllUsers().collectAsState(initial = emptyList())
    val allPosts by storage.observeSocialPosts().collectAsState(initial = emptyList())
    val friendRequests by storage.observeFriendRequests(currentUser.id).collectAsState(initial = emptyList())
    val postExtrasMap by remember { SocialRepository.observeAllPostExtras() }.collectAsState(initial = emptyMap())
    val userMetaMap by remember { SocialRepository.observeAllUserSocialMeta() }.collectAsState(initial = emptyMap())
    val bookmarkedIds by remember(currentUser.id) {
        UpgradeRepository.observeBookmarkedPostIds(currentUser.id)
    }.collectAsState(initial = emptySet())

    val liveSelf = remember(allUsers, currentUser) {
        allUsers.find { it.id == currentUser.id } ?: currentUser
    }
    val profileUser = remember(allUsers, targetUserId, liveSelf) {
        if (targetUserId == currentUser.id) liveSelf
        else allUsers.find { it.id == targetUserId }
    }

    if (onBack != null) {
        BackHandler(onBack = onBack)
    }

    if (profileUser == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (allUsers.isNotEmpty()) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(24.dp)
                ) {
                    Text(
                        "Không tìm thấy người dùng này hoặc tài khoản đã bị xóa.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (onBack != null) {
                        Button(onClick = onBack) { Text("Quay lại") }
                    }
                }
            } else {
                CircularProgressIndicator(color = IndigoPrimary)
            }
        }
        return
    }

    val presence by remember(profileUser.id) {
        UpgradeRepository.observeUserPresence(profileUser.id)
    }.collectAsState(initial = null)

    val isSelf = profileUser.id == liveSelf.id
    val isGuest = liveSelf.isGuestAccount()
    val isFriend = liveSelf.friendIds.contains(profileUser.id)
    val isFollowing = profileUser.followerIds.contains(liveSelf.id)
    val totalFollowers = profileUser.followerIds.size + profileUser.boostedFollowers
    val mutualFriendsList = remember(allUsers, liveSelf.friendIds, profileUser.friendIds, isSelf) {
        if (isSelf) emptyList()
        else allUsers.filter { profileUser.friendIds.contains(it.id) && liveSelf.friendIds.contains(it.id) }
    }
    val mutualFriendsCount = mutualFriendsList.size
    val isBlockedByMe = liveSelf.blockedIds.contains(profileUser.id)
    val isBlockedByThem = profileUser.blockedIds.contains(liveSelf.id)
    val incomingReq = friendRequests.find { it.fromUserId == profileUser.id && it.toUserId == liveSelf.id && it.status == "PENDING" }
    val outgoingReq = friendRequests.find { it.fromUserId == liveSelf.id && it.toUserId == profileUser.id && it.status == "PENDING" }

    val profileMeta = userMetaMap[profileUser.id]
    val isProfileVerified = profileMeta?.isVerified == true
    val pinnedPostId = profileMeta?.pinnedPostId.orEmpty()
    val isProfileLocked = profileMeta?.isProfileLocked == true
    val isProfessionalMode = profileMeta?.isProfessionalMode == true
    val professionalCategory = profileMeta?.professionalCategory?.takeIf { it.isNotBlank() } ?: "Người sáng tạo nội dung số"
    val isLockedForViewer = isProfileLocked && !isSelf && !isFriend && liveSelf.role != UserRole.ADMIN

    val blockedUsersList = remember(allUsers, liveSelf.blockedIds) {
        allUsers.filter { liveSelf.blockedIds.contains(it.id) }
    }

    val userPosts = remember(allPosts, postExtrasMap, profileUser.id, liveSelf.id, liveSelf.friendIds, liveSelf.role, pinnedPostId) {
        allPosts.filter { post ->
            if (post.authorId != profileUser.id) return@filter false
            val privacy = PostPrivacy.fromCode(postExtrasMap[post.id]?.privacy)
            when (privacy) {
                PostPrivacy.PUBLIC -> true
                PostPrivacy.FRIENDS ->
                    post.authorId == liveSelf.id ||
                        liveSelf.role == UserRole.ADMIN ||
                        liveSelf.friendIds.contains(post.authorId)
                PostPrivacy.ONLY_ME ->
                    post.authorId == liveSelf.id || liveSelf.role == UserRole.ADMIN
            }
        }.sortedByDescending { if (it.id == pinnedPostId) Long.MAX_VALUE else it.timestamp }
    }

    val allProfilePhotos = remember(userPosts, postExtrasMap) {
        userPosts.flatMap { p ->
            buildList {
                if (p.imageUrl.isNotBlank()) add(p.imageUrl)
                postExtrasMap[p.id]?.extraImages?.forEach { if (it.isNotBlank()) add(it) }
            }
        }
    }

    val bookmarkedPosts = remember(allPosts, bookmarkedIds, postExtrasMap, liveSelf.blockedIds, liveSelf.friendIds, liveSelf.id, liveSelf.role) {
        allPosts.filter { post ->
            if (!bookmarkedIds.contains(post.id)) return@filter false
            if (liveSelf.blockedIds.contains(post.authorId)) return@filter false
            val privacy = PostPrivacy.fromCode(postExtrasMap[post.id]?.privacy)
            when (privacy) {
                PostPrivacy.PUBLIC -> true
                PostPrivacy.FRIENDS ->
                    post.authorId == liveSelf.id ||
                        liveSelf.role == UserRole.ADMIN ||
                        liveSelf.friendIds.contains(post.authorId)
                PostPrivacy.ONLY_ME ->
                    post.authorId == liveSelf.id || liveSelf.role == UserRole.ADMIN
            }
        }
    }

    // 0: Tất cả | 1: Ảnh (Lưới 3 cột) | 2: Đã lưu (chỉ hiện với chính mình)
    var postFilterTab by remember { mutableIntStateOf(0) }
    val displayedPosts = remember(userPosts, bookmarkedPosts, postFilterTab, isSelf) {
        when {
            postFilterTab == 1 -> userPosts.filter { it.imageUrl.isNotBlank() || !postExtrasMap[it.id]?.extraImages.isNullOrEmpty() }
            postFilterTab == 2 && isSelf -> bookmarkedPosts
            else -> userPosts
        }
    }

    val storyHighlights by remember(profileUser.id) {
        V7FeaturesRepository.observeStoryHighlights(profileUser.id)
    }.collectAsState(initial = emptyList())
    val feedPollsMap by remember { V7FeaturesRepository.observeAllFeedPolls() }.collectAsState(initial = emptyMap())

    var showQuickEditDialog by remember { mutableStateOf(false) }
    var showProfileModesDialog by remember { mutableStateOf(false) }
    var showProDashboardDialog by remember { mutableStateOf(false) }
    var showConnectionsDialog by remember { mutableStateOf(false) }
    var connectionsInitialTab by remember { mutableIntStateOf(0) }
    var showMutualFriendsDialog by remember { mutableStateOf(false) }
    var viewingHighlight by remember { mutableStateOf<StoryHighlight?>(null) }
    var reactionBreakdownPost by remember { mutableStateOf<SocialPost?>(null) }
    var showReportUserDialog by remember { mutableStateOf(false) }
    var showUnfriendConfirm by remember { mutableStateOf(false) }
    var showBlockConfirm by remember { mutableStateOf(false) }

    var activeCommentPost by remember { mutableStateOf<SocialPost?>(null) }
    var editingPost by remember { mutableStateOf<SocialPost?>(null) }
    var sharingQuotePost by remember { mutableStateOf<SocialPost?>(null) }
    var reportingPost by remember { mutableStateOf<SocialPost?>(null) }
    var viewerImages by remember { mutableStateOf<Pair<List<String>, Int>?>(null) }

    val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null && isSelf) {
            scope.launch {
                val encoded = withContext(Dispatchers.IO) { encodeUriToPostImageDataUrl(context, uri, 900) }
                if (encoded != null) {
                    storage.updateExtendedProfileOnline(
                        user = liveSelf,
                        displayName = liveSelf.displayName,
                        avatarUrl = liveSelf.avatarUrl,
                        coverUrl = encoded,
                        thoughtNote = liveSelf.thoughtNote,
                        bio = liveSelf.bio,
                        currentCity = liveSelf.currentCity,
                        hometown = liveSelf.hometown,
                        relationshipStatus = liveSelf.relationshipStatus,
                        education = liveSelf.education,
                        gender = liveSelf.gender,
                        birthday = liveSelf.birthday,
                        socialLinks = liveSelf.socialLinks
                    )
                    Toast.makeText(context, "Đã cập nhật ảnh bìa!", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null && isSelf) {
            scope.launch {
                val encoded = withContext(Dispatchers.IO) { encodeUriToAvatarDataUrl(context, uri) }
                if (encoded != null) {
                    storage.updateExtendedProfileOnline(
                        user = liveSelf,
                        displayName = liveSelf.displayName,
                        avatarUrl = encoded,
                        coverUrl = liveSelf.coverUrl,
                        thoughtNote = liveSelf.thoughtNote,
                        bio = liveSelf.bio,
                        currentCity = liveSelf.currentCity,
                        hometown = liveSelf.hometown,
                        relationshipStatus = liveSelf.relationshipStatus,
                        education = liveSelf.education,
                        gender = liveSelf.gender,
                        birthday = liveSelf.birthday,
                        socialLinks = liveSelf.socialLinks
                    )
                    Toast.makeText(context, "Đã cập nhật ảnh đại diện!", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent),
        contentPadding = PaddingValues(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (onBack != null) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Quay lại")
                    }
                    Text(
                        text = profileUser.displayName,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp
                    )
                    VerifiedBadgeIcon(isVerified = isProfileVerified, size = 16.dp)
                }
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(2.dp),
                modifier = Modifier.padding(horizontal = 12.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(235.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(165.dp)
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(Color(0xFF94A3B8), Color(0xFFCBD5E1))
                                    )
                                )
                        ) {
                            if (profileUser.coverUrl.isNotBlank()) {
                                Base64ImageView(
                                    imageData = profileUser.coverUrl,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clickable {
                                            if (isLockedForViewer) {
                                                Toast.makeText(context, "${profileUser.displayName} đã khóa bảo vệ trang cá nhân", Toast.LENGTH_SHORT).show()
                                            } else {
                                                viewerImages = listOf(profileUser.coverUrl) to 0
                                            }
                                        }
                                )
                            }
                            if (isSelf) {
                                Surface(
                                    shape = CircleShape,
                                    color = Color.White.copy(alpha = 0.9f),
                                    shadowElevation = 2.dp,
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(10.dp)
                                        .size(34.dp)
                                        .alpha(if (isGuest) GUEST_RESTRICTION_ALPHA else 1f)
                                        .clickable {
                                            if (isGuest) showGuestRestrictionToast(context)
                                            else coverPicker.launch("image/*")
                                        }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            Icons.Default.PhotoCamera,
                                            contentDescription = "Đổi ảnh bìa",
                                            tint = Color(0xFF334155),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }

                        Column(
                            modifier = Modifier.align(Alignment.BottomCenter),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.surface,
                                shadowElevation = 4.dp,
                                modifier = Modifier
                                    .offset(y = 10.dp)
                                    .alpha(if (isSelf && isGuest) GUEST_RESTRICTION_ALPHA else 1f)
                                    .clickable(enabled = isSelf) {
                                        if (isGuest) showGuestRestrictionToast(context)
                                        else showQuickEditDialog = true
                                    }
                            ) {
                                Text(
                                    text = profileUser.thoughtNote.ifBlank {
                                        if (isSelf) "Chia sẻ suy nghĩ..." else "Đang hoạt động"
                                    },
                                    fontSize = 11.sp,
                                    color = Color(0xFF475569),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                )
                            }

                            Box(contentAlignment = Alignment.BottomEnd) {
                                Box(
                                    modifier = Modifier
                                        .size(116.dp)
                                        .clip(CircleShape)
                                        .border(4.dp, MaterialTheme.colorScheme.surface, CircleShape)
                                        .clickable {
                                            if (isLockedForViewer) {
                                                Toast.makeText(context, "${profileUser.displayName} đã khóa bảo vệ trang cá nhân", Toast.LENGTH_SHORT).show()
                                            } else if (profileUser.avatarUrl.startsWith("data:image")) {
                                                viewerImages = listOf(profileUser.avatarUrl) to 0
                                            }
                                        }
                                ) {
                                    UserAvatarView(
                                        avatarData = profileUser.avatarUrl,
                                        size = 116.dp,
                                        emojiFontSize = 48.sp
                                    )
                                }
                                if (isSelf) {
                                    Surface(
                                        shape = CircleShape,
                                        color = Color(0xFFE2E8F0),
                                        shadowElevation = 2.dp,
                                        modifier = Modifier
                                            .size(32.dp)
                                            .alpha(if (isGuest) GUEST_RESTRICTION_ALPHA else 1f)
                                            .clickable {
                                                if (isGuest) showGuestRestrictionToast(context)
                                                else avatarPicker.launch("image/*")
                                            }
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                Icons.Default.PhotoCamera,
                                                contentDescription = "Đổi avatar",
                                                tint = Color(0xFF0F172A),
                                                modifier = Modifier.size(17.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = profileUser.displayName,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        VerifiedBadgeIcon(isVerified = isProfileVerified, size = 20.dp)
                    }
                    Text(
                        text = "@${profileUser.username}",
                        fontSize = 12.sp,
                        color = Color(0xFF64748B)
                    )
                    if (isProfessionalMode) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = IndigoPrimary.copy(alpha = 0.12f)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                            ) {
                                Icon(Icons.Default.Workspaces, contentDescription = null, tint = IndigoPrimary, modifier = Modifier.size(13.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "Trang cá nhân · $professionalCategory",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = IndigoPrimary
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    OnlineStatusPill(presence = presence)

                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "${profileUser.friendIds.size} bạn bè",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF475569),
                            modifier = Modifier.clickable(enabled = !isLockedForViewer) {
                                connectionsInitialTab = 0
                                showConnectionsDialog = true
                            }
                        )
                        Text(
                            text = "•",
                            fontSize = 13.sp,
                            color = Color(0xFF94A3B8)
                        )
                        Text(
                            text = "$totalFollowers người theo dõi",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = IndigoPrimary,
                            modifier = Modifier.clickable(enabled = !isLockedForViewer) {
                                connectionsInitialTab = 1
                                showConnectionsDialog = true
                            }
                        )
                    }

                    if (!isSelf && mutualFriendsCount > 0) {
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = "$mutualFriendsCount bạn chung • Xem",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = IndigoPrimary,
                            modifier = Modifier.clickable { showMutualFriendsDialog = true }
                        )
                    }

                    if (profileUser.bio.isNotBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = profileUser.bio,
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                            modifier = Modifier.padding(horizontal = 20.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    if (isSelf) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Button(
                                    onClick = {
                                        if (isGuest) showGuestRestrictionToast(context)
                                        else showQuickEditDialog = true
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .alpha(if (isGuest) GUEST_RESTRICTION_ALPHA else 1f),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1877F2))
                                ) {
                                    Icon(Icons.Default.EditNote, contentDescription = null, modifier = Modifier.size(17.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Sửa giới thiệu", fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
                                }
                                Button(
                                    onClick = {
                                        if (isGuest) showGuestRestrictionToast(context)
                                        else onOpenSettings()
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .alpha(if (isGuest) GUEST_RESTRICTION_ALPHA else 1f),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color(0xFFE2E8F0),
                                        contentColor = Color(0xFF0F172A)
                                    )
                                ) {
                                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Chỉnh sửa", fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
                                }
                                FilledTonalIconButton(
                                    onClick = {
                                        if (isGuest) showGuestRestrictionToast(context)
                                        else showProfileModesDialog = true
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .size(40.dp)
                                        .alpha(if (isGuest) GUEST_RESTRICTION_ALPHA else 1f)
                                ) {
                                    Icon(Icons.Default.MoreHoriz, contentDescription = "Bảo vệ & Chế độ chuyên nghiệp")
                                }
                            }

                            if (isProfessionalMode) {
                                Button(
                                    onClick = { showProDashboardDialog = true },
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Default.BarChart, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Xem bảng điều khiển chuyên nghiệp", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                }
                            }

                            if (isProfileLocked) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = Color(0xFFE7F3FF),
                                    border = BorderStroke(1.dp, Color(0xFF1877F2).copy(alpha = 0.3f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            if (isGuest) showGuestRestrictionToast(context)
                                            else showProfileModesDialog = true
                                        }
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                    ) {
                                        Icon(Icons.Default.Security, contentDescription = null, tint = Color(0xFF1877F2), modifier = Modifier.size(22.dp))
                                        Spacer(Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("Bạn đã khóa bảo vệ trang cá nhân", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))
                                            Text("Chỉ bạn bè mới thấy ảnh đại diện phóng to, bài viết và kho ảnh. Bấm để quản lý.", fontSize = 11.sp, color = Color(0xFF475569))
                                        }
                                        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = Color(0xFF1877F2))
                                    }
                                }
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (!isBlockedByMe && !isBlockedByThem) {
                                Button(
                                    onClick = {
                                        if (isGuest) {
                                            showGuestRestrictionToast(context)
                                            return@Button
                                        }
                                        scope.launch {
                                            storage.toggleFollowUserOnline(liveSelf, profileUser.id)
                                                .onSuccess { nowFollowing ->
                                                    Toast.makeText(
                                                        context,
                                                        if (nowFollowing) "Đã theo dõi ${profileUser.displayName}"
                                                        else "Đã bỏ theo dõi ${profileUser.displayName}",
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                }
                                                .onFailure {
                                                    Toast.makeText(context, it.message ?: "Lỗi thao tác", Toast.LENGTH_SHORT).show()
                                                }
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .alpha(if (isGuest) GUEST_RESTRICTION_ALPHA else 1f),
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (isFollowing) Color(0xFFE2E8F0) else IndigoPrimary,
                                        contentColor = if (isFollowing) Color(0xFF0F172A) else Color.White
                                    )
                                ) {
                                    Icon(
                                        imageVector = if (isFollowing) Icons.Default.Check else Icons.Default.RssFeed,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (isFollowing) "Đang theo dõi" else "Theo dõi",
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                when {
                                    isBlockedByMe -> {
                                        Button(
                                            onClick = {
                                                scope.launch {
                                                    storage.unblockUserOnline(liveSelf.id, profileUser.id)
                                                    Toast.makeText(context, "Đã bỏ chặn ${profileUser.displayName}", Toast.LENGTH_SHORT).show()
                                                }
                                            },
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = DangerRed)
                                        ) {
                                            Icon(Icons.Default.LockOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Bỏ chặn người này", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    isFriend -> {
                                        Button(
                                            onClick = { showUnfriendConfirm = true },
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                                contentColor = MaterialTheme.colorScheme.onSurface
                                            )
                                        ) {
                                            Icon(Icons.Default.HowToReg, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Bạn bè", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    incomingReq != null -> {
                                        Button(
                                            onClick = {
                                                scope.launch {
                                                    storage.acceptFriendRequestOnline(incomingReq, liveSelf)
                                                    Toast.makeText(context, "Hai bạn đã trở thành bạn bè!", Toast.LENGTH_SHORT).show()
                                                }
                                            },
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1877F2))
                                        ) {
                                            Icon(Icons.Default.PersonAddAlt1, contentDescription = null, modifier = Modifier.size(17.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Chấp nhận", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                scope.launch {
                                                    storage.cancelOrDeclineFriendRequestOnline(incomingReq.id)
                                                    Toast.makeText(context, "Đã từ chối lời mời kết bạn", Toast.LENGTH_SHORT).show()
                                                }
                                            },
                                            modifier = Modifier.weight(0.85f),
                                            shape = RoundedCornerShape(10.dp)
                                        ) {
                                            Text("Từ chối", color = DangerRed, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                        }
                                    }
                                    outgoingReq != null -> {
                                        Button(
                                            onClick = {
                                                scope.launch {
                                                    storage.cancelOrDeclineFriendRequestOnline(outgoingReq.id)
                                                    Toast.makeText(context, "Đã hủy lời mời kết bạn", Toast.LENGTH_SHORT).show()
                                                }
                                            },
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        ) {
                                            Icon(Icons.Default.ScheduleSend, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Đã gửi lời mời", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                        }
                                    }
                                    else -> {
                                        Button(
                                            onClick = {
                                                scope.launch {
                                                    storage.sendFriendRequestOnline(liveSelf, profileUser.id)
                                                        .onSuccess { Toast.makeText(context, "Đã gửi lời mời kết bạn!", Toast.LENGTH_SHORT).show() }
                                                        .onFailure { Toast.makeText(context, it.message ?: "Không thể gửi lời mời", Toast.LENGTH_SHORT).show() }
                                                }
                                            },
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1877F2))
                                        ) {
                                            Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Thêm bạn bè", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }

                                if (!isBlockedByMe && incomingReq == null) {
                                    val canMessage = isFriend && !isBlockedByThem
                                    Button(
                                        onClick = {
                                            when {
                                                isBlockedByThem -> Toast.makeText(context, "Bạn không thể nhắn tin riêng cho người dùng này", Toast.LENGTH_SHORT).show()
                                                isFriend -> onStartPrivateChat(profileUser)
                                                else -> Toast.makeText(context, "Bạn cần kết bạn với ${profileUser.displayName} trước khi nhắn tin!", Toast.LENGTH_SHORT).show()
                                            }
                                        },
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (canMessage) EmeraldPrimary else MaterialTheme.colorScheme.surfaceVariant,
                                            contentColor = if (canMessage) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    ) {
                                        Icon(
                                            imageVector = if (canMessage) Icons.Default.Chat else Icons.Default.Lock,
                                            contentDescription = null,
                                            modifier = Modifier.size(17.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Nhắn tin", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (!isBlockedByMe && !isBlockedByThem) {
                                    OutlinedButton(
                                        onClick = {
                                            scope.launch {
                                                V7FeaturesRepository.sendPoke(liveSelf, profileUser.id)
                                                    .onSuccess {
                                                        Toast.makeText(context, "Bạn vừa chọc ${profileUser.displayName} 👋", Toast.LENGTH_SHORT).show()
                                                    }
                                                    .onFailure {
                                                        Toast.makeText(context, it.message ?: "Không thể chọc lúc này", Toast.LENGTH_SHORT).show()
                                                    }
                                            }
                                        },
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp)
                                    ) {
                                        Text("👋 Chọc", color = IndigoPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    }
                                }
                                if (!isBlockedByMe) {
                                    OutlinedButton(
                                        onClick = { showBlockConfirm = true },
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp)
                                    ) {
                                        Icon(Icons.Default.Block, contentDescription = null, tint = DangerRed, modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(3.dp))
                                        Text("Chặn", color = DangerRed, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    }
                                }
                                OutlinedButton(
                                    onClick = { showReportUserDialog = true },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp)
                                ) {
                                    Icon(Icons.Default.Flag, contentDescription = null, tint = AmberAccent, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text("Báo cáo", color = AmberAccent, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                            }
                        }
                    }

                    if (!isLockedForViewer) {
                        StoryHighlightsRow(
                            highlights = storyHighlights,
                            isSelf = isSelf,
                            onOpenHighlight = { viewingHighlight = it }
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = postFilterTab == 0,
                                onClick = { postFilterTab = 0 },
                                label = { Text("Tất cả (${userPosts.size})", fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                            )
                            FilterChip(
                                selected = postFilterTab == 1,
                                onClick = { postFilterTab = 1 },
                                label = { Text("Ảnh (${allProfilePhotos.size})", fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                            )
                            if (isSelf) {
                                FilterChip(
                                    selected = postFilterTab == 2,
                                    onClick = { postFilterTab = 2 },
                                    label = { Text("Đã lưu (${bookmarkedPosts.size})", fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                }
            }
        }

        if (isSelf && blockedUsersList.isNotEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(2.dp),
                    modifier = Modifier.padding(horizontal = 12.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Danh sách đã chặn nhắn riêng (${blockedUsersList.size})",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = DangerRed
                        )
                        blockedUsersList.forEach { blockedUser ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                UserAvatarView(avatarData = blockedUser.avatarUrl, size = 36.dp, emojiFontSize = 16.sp)
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = blockedUser.displayName,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedButton(
                                    onClick = {
                                        scope.launch {
                                            storage.unblockUserOnline(liveSelf.id, blockedUser.id)
                                            Toast.makeText(context, "Đã bỏ chặn ${blockedUser.displayName}", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                                ) {
                                    Text("Bỏ chặn", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }

        if (isLockedForViewer) {
            item(key = "profile_locked_shield_card") {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(2.dp),
                    modifier = Modifier.padding(horizontal = 12.dp)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 28.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color(0xFF1877F2).copy(alpha = 0.14f),
                            modifier = Modifier.size(64.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Default.Security,
                                    contentDescription = null,
                                    tint = Color(0xFF1877F2),
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                        }
                        Text(
                            text = "${profileUser.displayName} đã khóa bảo vệ trang cá nhân",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 16.sp,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Chỉ bạn bè của ${profileUser.displayName} mới có thể xem những gì họ chia sẻ trên trang cá nhân, ảnh đại diện phóng to và kho ảnh.",
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center,
                            color = Color(0xFF64748B)
                        )
                    }
                }
            }
        } else {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(2.dp),
                    modifier = Modifier.padding(horizontal = 12.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Xem nhanh", fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
                            if (isSelf) {
                                Text(
                                    text = "Chỉnh sửa",
                                    color = Color(0xFF1877F2),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .alpha(if (isGuest) GUEST_RESTRICTION_ALPHA else 1f)
                                        .clickable {
                                            if (isGuest) showGuestRestrictionToast(context)
                                            else showQuickEditDialog = true
                                        }
                                )
                            }
                        }

                        if (isProfessionalMode) {
                            ProfileInfoLine(Icons.Default.Workspaces, "Trang cá nhân · $professionalCategory")
                        }
                        if (profileUser.currentCity.isNotBlank()) {
                            ProfileInfoLine(Icons.Default.LocationOn, "Sống tại ${profileUser.currentCity}")
                        }
                        if (profileUser.hometown.isNotBlank()) {
                            ProfileInfoLine(Icons.Default.Home, "Đến từ ${profileUser.hometown}")
                        }
                        if (profileUser.relationshipStatus.isNotBlank()) {
                            ProfileInfoLine(Icons.Default.FavoriteBorder, profileUser.relationshipStatus)
                        }
                        if (profileUser.education.isNotBlank()) {
                            ProfileInfoLine(Icons.Default.School, "Học tại ${profileUser.education}")
                        }
                        if (profileUser.birthday.isNotBlank()) {
                            ProfileInfoLine(Icons.Default.Cake, "Sinh nhật ${profileUser.birthday}")
                        }
                        ProfileInfoLine(Icons.Default.Person, "Giới tính: ${profileUser.gender}")

                        profileUser.socialLinks.forEach { link ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.clickable {
                                    val url = if (link.startsWith("http")) link else "https://$link"
                                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                                }
                            ) {
                                Icon(Icons.Default.Link, contentDescription = null, tint = Color(0xFF64748B), modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(link, color = Color(0xFF1877F2), fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    text = when {
                        postFilterTab == 1 -> "Kho ảnh của ${profileUser.displayName} (${allProfilePhotos.size})"
                        postFilterTab == 2 && isSelf -> "Bài viết bạn đã lưu (${displayedPosts.size})"
                        isSelf -> "Quản lý bài viết của bạn (${displayedPosts.size})"
                        else -> "Bài viết của ${profileUser.displayName} (${displayedPosts.size})"
                    },
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
                )
            }

            if (postFilterTab == 1) {
                item(key = "profile_photos_grid") {
                    ProfilePhotosGrid(
                        images = allProfilePhotos,
                        onOpenImages = { imgs, idx -> viewerImages = imgs to idx }
                    )
                }
            } else if (displayedPosts.isEmpty()) {
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier.padding(horizontal = 12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (postFilterTab == 2 && isSelf) "Bạn chưa lưu bài viết nào" else "Chưa có bài viết nào",
                                color = Color.Gray,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            } else {
                items(displayedPosts, key = { it.id }) { post ->
                    val isBookmarked = bookmarkedIds.contains(post.id)
                    val isPinnedHere = post.id == pinnedPostId && post.authorId == profileUser.id
                    Box(modifier = Modifier.padding(horizontal = 12.dp)) {
                        SocialPostCard(
                            post = post,
                            currentUser = liveSelf,
                            onClickAuthor = {
                                if (post.authorId != profileUser.id) {
                                    onOpenOtherProfile?.invoke(post.authorId)
                                }
                            },
                            onToggleLike = { scope.launch { storage.toggleLikePostOnline(post, liveSelf) } },
                            onOpenComments = { activeCommentPost = post },
                            onSharePost = { sharingQuotePost = post },
                            onDeletePost = {
                                scope.launch {
                                    storage.deleteSocialPostOnline(post.id)
                                    Toast.makeText(context, "Đã xóa bài viết khỏi trang cá nhân", Toast.LENGTH_SHORT).show()
                                }
                            },
                            postExtra = postExtrasMap[post.id],
                            isVerifiedAuthor = userMetaMap[post.authorId]?.isVerified == true,
                            isPinned = isPinnedHere,
                            isBookmarked = isBookmarked,
                            onToggleBookmark = {
                                scope.launch {
                                    UpgradeRepository.toggleBookmarkPost(liveSelf.id, post.id, isBookmarked)
                                    Toast.makeText(
                                        context,
                                        if (isBookmarked) "Đã bỏ lưu bài viết" else "Đã lưu bài viết",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            onSelectReaction = { emoji ->
                                scope.launch { SocialRepository.togglePostReaction(post.id, emoji, liveSelf.id) }
                            },
                            onEditPost = if (post.authorId == liveSelf.id) {
                                { editingPost = post }
                            } else null,
                            onTogglePinPost = if (post.authorId == liveSelf.id) {
                                {
                                    scope.launch {
                                        val nextPin = if (isPinnedHere) "" else post.id
                                        SocialRepository.setPinnedPostForUser(liveSelf.id, nextPin)
                                        Toast.makeText(
                                            context,
                                            if (nextPin.isNotBlank()) "Đã ghim bài viết lên đầu trang cá nhân!"
                                            else "Đã bỏ ghim bài viết",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            } else null,
                            onReportPost = if (post.authorId != liveSelf.id) {
                                { reportingPost = post }
                            } else null,
                            onOpenImages = { imgs, idx -> viewerImages = imgs to idx },
                            feedPoll = feedPollsMap[post.id],
                            onVoteFeedPoll = { optId ->
                                scope.launch { V7FeaturesRepository.voteFeedPoll(post.id, optId, liveSelf.id) }
                            },
                            onOpenReactionsList = { reactionBreakdownPost = post }
                        )
                    }
                }
            }
        }
    }

    if (showQuickEditDialog && isSelf) {
        QuickIntroEditDialog(
            user = liveSelf,
            onDismiss = { showQuickEditDialog = false },
            onSave = { thought, city, home, relation, edu ->
                scope.launch {
                    storage.updateExtendedProfileOnline(
                        user = liveSelf,
                        displayName = liveSelf.displayName,
                        avatarUrl = liveSelf.avatarUrl,
                        coverUrl = liveSelf.coverUrl,
                        thoughtNote = thought,
                        bio = liveSelf.bio,
                        currentCity = city,
                        hometown = home,
                        relationshipStatus = relation,
                        education = edu,
                        gender = liveSelf.gender,
                        birthday = liveSelf.birthday,
                        socialLinks = liveSelf.socialLinks
                    )
                    showQuickEditDialog = false
                    Toast.makeText(context, "Đã cập nhật giới thiệu trang cá nhân!", Toast.LENGTH_SHORT).show()
                }
            }
        )
    }

    if (showConnectionsDialog) {
        ProfileConnectionsDialog(
            profileUser = profileUser,
            allUsers = allUsers,
            verifiedMap = userMetaMap,
            initialTab = connectionsInitialTab,
            onDismiss = { showConnectionsDialog = false },
            onSelectUser = { uid ->
                showConnectionsDialog = false
                onOpenOtherProfile?.invoke(uid)
            }
        )
    }

    if (showReportUserDialog && !isSelf) {
        ReportContentDialog(
            targetTitle = "tài khoản ${profileUser.displayName}",
            onDismiss = { showReportUserDialog = false },
            onSubmitReason = { reason ->
                showReportUserDialog = false
                scope.launch {
                    SocialRepository.submitContentReport(
                        targetType = "USER",
                        targetId = profileUser.id,
                        targetOwnerId = profileUser.id,
                        targetLabel = "Tài khoản ${profileUser.displayName} (@${profileUser.username})",
                        reporterId = liveSelf.id,
                        reporterName = liveSelf.displayName,
                        reason = reason
                    ).onSuccess {
                        Toast.makeText(context, "Đã gửi báo cáo tài khoản tới Quản trị viên!", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }

    if (activeCommentPost != null) {
        val targetPost = activeCommentPost!!
        NestedCommentsBottomSheet(
            post = targetPost,
            currentUser = liveSelf,
            allUsers = allUsers,
            verifiedMap = userMetaMap,
            onAddLegacyComment = { text ->
                scope.launch { storage.addPostCommentOnline(targetPost, liveSelf, text) }
            },
            onOpenProfile = { uid ->
                activeCommentPost = null
                onOpenOtherProfile?.invoke(uid)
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
                        storage.shareSocialPostOnline(target, liveSelf)
                            .onSuccess { Toast.makeText(context, "Đã chia sẻ bài viết!", Toast.LENGTH_SHORT).show() }
                            .onFailure { Toast.makeText(context, it.message ?: "Lỗi chia sẻ", Toast.LENGTH_SHORT).show() }
                    } else {
                        storage.createSocialPostReturningIdOnline(
                            liveSelf,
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
                            storage.incrementPostShareCountOnline(target, liveSelf)
                            Toast.makeText(context, "Đã chia sẻ bài viết kèm cảm nghĩ!", Toast.LENGTH_SHORT).show()
                        }.onFailure {
                            Toast.makeText(context, it.message ?: "Lỗi chia sẻ", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
        )
    }

    if (showUnfriendConfirm) {
        AlertDialog(
            onDismissRequest = { showUnfriendConfirm = false },
            title = { Text("Hủy kết bạn?", fontWeight = FontWeight.Bold) },
            text = { Text("Bạn có chắc muốn hủy kết bạn với ${profileUser.displayName}?") },
            confirmButton = {
                Button(
                    onClick = {
                        showUnfriendConfirm = false
                        scope.launch {
                            storage.unfriendUserOnline(liveSelf.id, profileUser.id)
                            Toast.makeText(context, "Đã hủy kết bạn", Toast.LENGTH_SHORT).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DangerRed)
                ) { Text("Hủy kết bạn") }
            },
            dismissButton = {
                TextButton(onClick = { showUnfriendConfirm = false }) { Text("Đóng") }
            }
        )
    }

    if (showBlockConfirm) {
        AlertDialog(
            onDismissRequest = { showBlockConfirm = false },
            title = { Text("Chặn ${profileUser.displayName}?", fontWeight = FontWeight.Bold) },
            text = { Text("Hai bạn sẽ tự động hủy kết bạn và không thể nhắn tin riêng với nhau.") },
            confirmButton = {
                Button(
                    onClick = {
                        showBlockConfirm = false
                        scope.launch {
                            storage.blockUserOnline(liveSelf.id, profileUser.id)
                            Toast.makeText(context, "Đã chặn ${profileUser.displayName}", Toast.LENGTH_SHORT).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DangerRed)
                ) { Text("Chặn") }
            },
            dismissButton = {
                TextButton(onClick = { showBlockConfirm = false }) { Text("Hủy") }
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
                        reporterId = liveSelf.id,
                        reporterName = liveSelf.displayName,
                        reason = reason
                    ).onSuccess {
                        Toast.makeText(context, "Đã gửi báo cáo tới Quản trị viên!", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }

    if (showMutualFriendsDialog) {
        MutualFriendsDialog(
            mutualFriends = mutualFriendsList,
            verifiedMap = userMetaMap,
            onOpenProfile = { uid ->
                showMutualFriendsDialog = false
                onOpenOtherProfile?.invoke(uid)
            },
            onDismiss = { showMutualFriendsDialog = false }
        )
    }

    val activeHighlight = viewingHighlight
    if (activeHighlight != null) {
        HighlightViewerDialog(
            highlight = activeHighlight,
            canDelete = isSelf || liveSelf.role == UserRole.ADMIN,
            onDelete = {
                scope.launch {
                    V7FeaturesRepository.deleteStoryHighlight(activeHighlight.id)
                    viewingHighlight = null
                    Toast.makeText(context, "Đã xóa tin nổi bật", Toast.LENGTH_SHORT).show()
                }
            },
            onDismiss = { viewingHighlight = null }
        )
    }

    val activeBreakdown = reactionBreakdownPost
    if (activeBreakdown != null) {
        ReactionBreakdownBottomSheet(
            post = activeBreakdown,
            postExtra = postExtrasMap[activeBreakdown.id],
            allUsers = allUsers,
            verifiedMap = userMetaMap,
            onOpenProfile = { uid ->
                reactionBreakdownPost = null
                onOpenOtherProfile?.invoke(uid)
            },
            onDismiss = { reactionBreakdownPost = null }
        )
    }

    if (showProfileModesDialog && isSelf) {
        ProfileModesSettingsDialog(
            isProfileLocked = isProfileLocked,
            isProfessionalMode = isProfessionalMode,
            currentCategory = professionalCategory,
            onToggleProfileLock = { nextLock ->
                scope.launch {
                    SocialRepository.setProfileLocked(liveSelf.id, nextLock)
                        .onSuccess {
                            Toast.makeText(
                                context,
                                if (nextLock) "Đã bật Khóa bảo vệ trang cá nhân 🛡️"
                                else "Đã mở khóa bảo vệ trang cá nhân",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                        .onFailure { err ->
                            Toast.makeText(context, err.message ?: "Không thể thay đổi Khóa bảo vệ", Toast.LENGTH_LONG).show()
                        }
                }
            },
            onToggleProMode = { nextPro, cat ->
                scope.launch {
                    SocialRepository.setProfessionalMode(liveSelf.id, nextPro, cat)
                        .onSuccess {
                            Toast.makeText(
                                context,
                                if (nextPro) "Đã bật Chế độ chuyên nghiệp 💼"
                                else "Đã tắt Chế độ chuyên nghiệp",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                        .onFailure { err ->
                            Toast.makeText(context, err.message ?: "Không thể thay đổi Chế độ chuyên nghiệp", Toast.LENGTH_LONG).show()
                        }
                }
            },
            onChangeCategory = { cat ->
                scope.launch {
                    SocialRepository.updateProfessionalCategory(liveSelf.id, cat)
                        .onSuccess { Toast.makeText(context, "Đã đổi hạng mục: $cat", Toast.LENGTH_SHORT).show() }
                }
            },
            onOpenDashboard = {
                showProfileModesDialog = false
                showProDashboardDialog = true
            },
            onDismiss = { showProfileModesDialog = false }
        )
    }

    if (showProDashboardDialog && isSelf && isProfessionalMode) {
        val totalInteractions = remember(userPosts, postExtrasMap) {
            userPosts.sumOf { p ->
                val rx = postExtrasMap[p.id]?.reactions?.values?.sumOf { it.size } ?: 0
                p.likedBy.size + rx + p.boostedLikes + p.commentCount + p.shareCount
            }
        }
        ProfessionalDashboardDialog(
            user = liveSelf,
            category = professionalCategory,
            followersCount = totalFollowers,
            postsCount = userPosts.size,
            interactionsCount = totalInteractions,
            onOpenModesSettings = {
                showProDashboardDialog = false
                showProfileModesDialog = true
            },
            onDismiss = { showProDashboardDialog = false }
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

@Composable
private fun ProfileConnectionsDialog(
    profileUser: UserAccount,
    allUsers: List<UserAccount>,
    verifiedMap: Map<String, UserSocialMeta>,
    initialTab: Int,
    onDismiss: () -> Unit,
    onSelectUser: (String) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(initialTab) }
    val friendsList = remember(allUsers, profileUser.friendIds) {
        allUsers.filter { profileUser.friendIds.contains(it.id) }
    }
    val followersList = remember(allUsers, profileUser.followerIds) {
        allUsers.filter { profileUser.followerIds.contains(it.id) }
    }
    val currentList = if (selectedTab == 0) friendsList else followersList

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    label = { Text("Bạn bè (${friendsList.size})", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                )
                FilterChip(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    label = { Text("Theo dõi (${profileUser.followerIds.size + profileUser.boostedFollowers})", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (selectedTab == 1 && profileUser.boostedFollowers > 0) {
                    Text(
                        text = "+ ${profileUser.boostedFollowers} lượt theo dõi khác",
                        fontSize = 12.sp,
                        color = IndigoPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                if (currentList.isEmpty()) {
                    Text(
                        text = if (selectedTab == 0) "Chưa có bạn bè nào" else "Chưa có người theo dõi hiển thị",
                        fontSize = 13.sp,
                        color = Color.Gray,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(currentList, key = { it.id }) { u ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectUser(u.id) }
                                    .padding(vertical = 2.dp)
                            ) {
                                UserAvatarView(avatarData = u.avatarUrl, size = 36.dp, emojiFontSize = 16.sp)
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(u.displayName, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                        VerifiedBadgeIcon(isVerified = verifiedMap[u.id]?.isVerified == true, size = 14.dp)
                                    }
                                    Text("@${u.username}", fontSize = 12.sp, color = Color(0xFF64748B))
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Đóng") }
        }
    )
}

@Composable
private fun ProfileInfoLine(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = Color(0xFF64748B), modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.width(10.dp))
        Text(text = text, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun QuickIntroEditDialog(
    user: UserAccount,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, String) -> Unit
) {
    var thought by remember { mutableStateOf(user.thoughtNote) }
    var city by remember { mutableStateOf(user.currentCity) }
    var hometown by remember { mutableStateOf(user.hometown) }
    var relation by remember { mutableStateOf(user.relationshipStatus) }
    var education by remember { mutableStateOf(user.education) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Chỉnh sửa giới thiệu & suy nghĩ", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = thought,
                    onValueChange = { if (it.length <= 40) thought = it },
                    label = { Text("Chia sẻ suy nghĩ (trên Avatar)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = city,
                    onValueChange = { city = it },
                    label = { Text("Sống tại (vd: An Nhơn)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = hometown,
                    onValueChange = { hometown = it },
                    label = { Text("Đến từ (vd: An Nhơn)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = relation,
                    onValueChange = { relation = it },
                    label = { Text("Tình trạng quan hệ (vd: Độc thân)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = education,
                    onValueChange = { education = it },
                    label = { Text("Học vấn / Trường học") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(thought, city, hometown, relation, education) },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1877F2))
            ) {
                Text("Lưu", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Hủy") }
        }
    )
}

@Composable
private fun ProfileModesSettingsDialog(
    isProfileLocked: Boolean,
    isProfessionalMode: Boolean,
    currentCategory: String,
    onToggleProfileLock: (Boolean) -> Unit,
    onToggleProMode: (Boolean, String) -> Unit,
    onChangeCategory: (String) -> Unit,
    onOpenDashboard: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var selectedCategory by remember(currentCategory) { mutableStateOf(currentCategory) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Cài đặt trang cá nhân", fontWeight = FontWeight.ExtraBold, fontSize = 17.sp) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = AmberAccent.copy(alpha = 0.12f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Lưu ý chuẩn Facebook: Khóa bảo vệ trang cá nhân và Chế độ chuyên nghiệp không thể bật cùng lúc. Cần tắt chế độ đang bật trước khi chuyển đổi.",
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(10.dp)
                    )
                }

                // 1. Khóa bảo vệ trang cá nhân
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    border = BorderStroke(
                        1.dp,
                        if (isProfileLocked) Color(0xFF1877F2) else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Security, contentDescription = null, tint = Color(0xFF1877F2), modifier = Modifier.size(22.dp))
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Khóa bảo vệ trang cá nhân", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Text(
                                    text = if (isProfileLocked) "Đang bật bảo vệ" else "Ẩn bài viết, kho ảnh và zoom avatar với người lạ",
                                    fontSize = 11.sp,
                                    color = Color(0xFF64748B)
                                )
                            }
                            Switch(
                                checked = isProfileLocked,
                                enabled = !isProfessionalMode,
                                onCheckedChange = { wantLock ->
                                    if (wantLock && isProfessionalMode) {
                                        Toast.makeText(
                                            context,
                                            "Tắt Chế độ chuyên nghiệp trước khi bật Khóa bảo vệ!",
                                            Toast.LENGTH_LONG
                                        ).show()
                                    } else {
                                        onToggleProfileLock(wantLock)
                                    }
                                }
                            )
                        }
                        if (isProfessionalMode) {
                            Text(
                                text = "⚠️ Không thể bật vì bạn đang dùng Chế độ chuyên nghiệp. Hãy tắt Chế độ chuyên nghiệp bên dưới trước.",
                                fontSize = 11.sp,
                                color = DangerRed,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                // 2. Chế độ chuyên nghiệp
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    border = BorderStroke(
                        1.dp,
                        if (isProfessionalMode) IndigoPrimary else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Workspaces, contentDescription = null, tint = IndigoPrimary, modifier = Modifier.size(22.dp))
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Chế độ chuyên nghiệp", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Text(
                                    text = if (isProfessionalMode) "Đang bật · $currentCategory" else "Mở Bảng điều khiển, thống kê tương tác & hạng mục sáng tạo",
                                    fontSize = 11.sp,
                                    color = Color(0xFF64748B)
                                )
                            }
                            Switch(
                                checked = isProfessionalMode,
                                enabled = !isProfileLocked,
                                onCheckedChange = { wantPro ->
                                    if (wantPro && isProfileLocked) {
                                        Toast.makeText(
                                            context,
                                            "Mở Khóa bảo vệ trang cá nhân trước khi bật Chế độ chuyên nghiệp!",
                                            Toast.LENGTH_LONG
                                        ).show()
                                    } else {
                                        onToggleProMode(wantPro, selectedCategory)
                                    }
                                }
                            )
                        }

                        if (isProfileLocked) {
                            Text(
                                text = "⚠️ Không thể bật vì bạn đang bật Khóa bảo vệ trang cá nhân. Hãy tắt Khóa bảo vệ bên trên trước.",
                                fontSize = 11.sp,
                                color = DangerRed,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        if (isProfessionalMode) {
                            HorizontalDivider()
                            Text("Hạng mục trang cá nhân:", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(PROFESSIONAL_CATEGORIES) { cat ->
                                    FilterChip(
                                        selected = selectedCategory == cat,
                                        onClick = {
                                            selectedCategory = cat
                                            onChangeCategory(cat)
                                        },
                                        label = { Text(cat, fontSize = 11.sp) }
                                    )
                                }
                            }
                            Button(
                                onClick = onOpenDashboard,
                                colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.BarChart, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Mở bảng điều khiển chuyên nghiệp", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Đóng", fontWeight = FontWeight.Bold) }
        }
    )
}

@Composable
private fun ProfessionalDashboardDialog(
    user: UserAccount,
    category: String,
    followersCount: Int,
    postsCount: Int,
    interactionsCount: Int,
    onOpenModesSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    val estimatedReach = followersCount * 3 + interactionsCount * 7 + postsCount * 12

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.BarChart, contentDescription = null, tint = IndigoPrimary)
                Spacer(Modifier.width(8.dp))
                Column {
                    Text("Bảng điều khiển chuyên nghiệp", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                    Text("${user.displayName} · $category", fontSize = 11.sp, color = Color(0xFF64748B))
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Hiệu suất trang cá nhân (28 ngày qua)", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    ProStatBox("Người theo dõi", "$followersCount", Color(0xFF1877F2), Modifier.weight(1f))
                    ProStatBox("Lượt tiếp cận", "$estimatedReach", IndigoPrimary, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    ProStatBox("Lượt tương tác", "$interactionsCount", EmeraldPrimary, Modifier.weight(1f))
                    ProStatBox("Bài viết", "$postsCount", AmberAccent, Modifier.weight(1f))
                }
                OutlinedButton(
                    onClick = onOpenModesSettings,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Đổi hạng mục / Tắt Chế độ chuyên nghiệp", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Đóng", fontWeight = FontWeight.Bold) }
        }
    )
}

@Composable
private fun ProStatBox(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = accent.copy(alpha = 0.12f),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(label, fontSize = 11.sp, color = Color(0xFF64748B))
            Spacer(Modifier.height(2.dp))
            Text(value, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, color = accent)
        }
    }
}

