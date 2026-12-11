package com.calendar.io.ui.components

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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.calendar.io.data.*
import com.calendar.io.model.SocialPost
import com.calendar.io.model.UserAccount
import com.calendar.io.model.UserRole
import com.calendar.io.ui.theme.AmberAccent
import com.calendar.io.ui.theme.DangerRed
import com.calendar.io.ui.theme.EmeraldPrimary
import com.calendar.io.ui.theme.FacebookBlue
import com.calendar.io.ui.theme.FacebookDividerDark
import com.calendar.io.ui.theme.FacebookDividerLight
import com.calendar.io.ui.theme.IndigoPrimary
import com.calendar.io.ui.theme.ThemeModeManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class FanpageTabFilter(val label: String) {
    ALL("Tất cả"),
    PHOTOS("Ảnh"),
    REELS("Reels"),
    MENTIONS("Lượt nhắc")
}

private fun formatVndDot(amount: Int): String {
    val symbols = DecimalFormatSymbols(Locale.US).apply { groupingSeparator = '.' }
    return DecimalFormat("#,###", symbols).format(amount.coerceAtLeast(0)) + " Coin"
}

private fun formatFacebookVietnameseDate(timestamp: Long): String {
    if (timestamp <= 0L) return ""
    val diffMs = (System.currentTimeMillis() - timestamp).coerceAtLeast(0L)
    val mins = diffMs / 60_000L
    val hours = mins / 60L
    return when {
        mins < 1L -> "Vừa xong"
        mins < 60L -> "$mins phút"
        hours < 24L -> "$hours giờ"
        else -> SimpleDateFormat("d 'thg' M, yyyy", Locale("vi", "VN")).format(Date(timestamp))
    }
}

private fun objectiveLabel(code: String): String = when (code) {
    "PAGE_VISITS" -> "Thu hút truy cập vào Trang"
    "POST_ENGAGEMENT" -> "Tăng lượt tương tác bài viết"
    "MESSAGES" -> "Nhận thêm tin nhắn"
    "PAGE_FOLLOWERS" -> "Tăng lượt theo dõi Trang"
    else -> "Quảng bá Trang"
}

// =============================================================================
// 1. TRUNG TÂM TRANG (FANPAGES HUB) KIỂU FACEBOOK
// =============================================================================

@Composable
fun FanpagesHubDialog(
    currentUser: UserAccount,
    verifiedMap: Map<String, UserSocialMeta>,
    initialPageId: String? = null,
    onOpenProfile: (String) -> Unit,
    onStartMessageToOwner: (UserAccount) -> Unit = {},
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val storage = remember { AppStorage(context) }
    val isDark = ThemeModeManager.isDarkTheme.value
    val gapColor = if (isDark) FacebookDividerDark else FacebookDividerLight

    val pages by remember { FanpageRepository.observeAllPages() }.collectAsState(initial = emptyList())
    val allUsers by storage.observeAllUsers().collectAsState(initial = emptyList())
    val allFeedPosts by storage.observeSocialPosts().collectAsState(initial = emptyList())
    val allReels by remember { V7FeaturesRepository.observeReels() }.collectAsState(initial = emptyList())

    var selectedPageId by remember(initialPageId) { mutableStateOf(initialPageId) }
    var showCreatePage by remember { mutableStateOf(false) }
    var hubTab by remember { mutableIntStateOf(0) } // 0: Khám phá | 1: Trang của bạn | 2: Đang theo dõi
    var search by remember { mutableStateOf("") }

    val visiblePages = remember(pages, hubTab, search, currentUser.id) {
        val q = search.trim()
        pages.filter { p ->
            if (p.blockedByUserIds.contains(currentUser.id) && p.creatorId != currentUser.id) return@filter false
            val tabOk = when (hubTab) {
                1 -> p.creatorId == currentUser.id || p.adminIds.contains(currentUser.id)
                2 -> p.followerIds.contains(currentUser.id)
                else -> true
            }
            if (!tabOk) return@filter false
            if (q.isBlank()) true
            else p.name.contains(q, true) || p.category.contains(q, true) || p.bio.contains(q, true)
        }
    }

    val activePage = remember(pages, selectedPageId) {
        selectedPageId?.let { id -> pages.find { it.id == id } }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.background,
            modifier = Modifier.fillMaxSize()
        ) {
            if (activePage != null) {
                FacebookStyleFanpageDetailPage(
                    page = activePage,
                    currentUser = currentUser,
                    storage = storage,
                    allUsers = allUsers,
                    allFeedPosts = allFeedPosts,
                    allReels = allReels,
                    verifiedMap = verifiedMap,
                    onBack = {
                        if (initialPageId != null && selectedPageId == initialPageId) {
                            onDismiss()
                        } else {
                            selectedPageId = null
                        }
                    },
                    onOpenProfile = { uid ->
                        onDismiss()
                        onOpenProfile(uid)
                    },
                    onMessagePageOwner = { owner ->
                        onDismiss()
                        onStartMessageToOwner(owner)
                    }
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surface)
                        .statusBarsPadding()
                        .navigationBarsPadding()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 6.dp)
                    ) {
                        IconButton(onClick = onDismiss) {
                            Icon(
                                Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                contentDescription = "Quay lại",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                        Text(
                            text = "Trang",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 21.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        val isGuest = currentUser.isGuestAccount()
                        FilledTonalButton(
                            onClick = {
                                if (isGuest) showGuestRestrictionToast(context)
                                else showCreatePage = true
                            },
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = FacebookBlue,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            modifier = Modifier.alpha(if (isGuest) GUEST_RESTRICTION_ALPHA else 1f)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Tạo Trang", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    }

                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item {
                            FilterChip(
                                selected = hubTab == 0,
                                onClick = { hubTab = 0 },
                                label = { Text("Khám phá", fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                            )
                        }
                        item {
                            FilterChip(
                                selected = hubTab == 1,
                                onClick = { hubTab = 1 },
                                label = { Text("Trang của bạn", fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                            )
                        }
                        item {
                            FilterChip(
                                selected = hubTab == 2,
                                onClick = { hubTab = 2 },
                                label = { Text("Đang theo dõi", fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        placeholder = { Text("Tìm kiếm Trang, thương hiệu, danh mục...", fontSize = 14.sp) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                    )

                    HorizontalDivider(color = gapColor, thickness = 1.dp)

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(gapColor),
                        contentPadding = PaddingValues(vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (visiblePages.isEmpty()) {
                            item {
                                Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier.padding(32.dp)
                                    ) {
                                        Icon(Icons.Default.Flag, contentDescription = null, tint = Color(0xFF94A3B8), modifier = Modifier.size(44.dp))
                                        Spacer(Modifier.height(8.dp))
                                        Text("Chưa có Trang nào", fontWeight = FontWeight.Bold, color = Color(0xFF65676B))
                                        Text(
                                            "Bấm \"Tạo Trang\" ở góc phải để lập Trang và chạy quảng cáo ngay!",
                                            fontSize = 12.sp,
                                            color = Color(0xFF94A3B8),
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            }
                        } else {
                            items(visiblePages, key = { it.id }) { p ->
                                val isFollowing = p.followerIds.contains(currentUser.id)
                                val isGuestItem = currentUser.isGuestAccount()
                                Surface(
                                    color = MaterialTheme.colorScheme.surface,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { selectedPageId = p.id }
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                                    ) {
                                        UserAvatarView(avatarData = p.avatarUrl, size = 54.dp, emojiFontSize = 24.sp)
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(
                                                    text = p.name,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 15.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                VerifiedBadgeIcon(isVerified = p.isVerified, size = 14.dp)
                                            }
                                            Text(p.category, fontSize = 12.sp, color = Color(0xFF65676B))
                                            Text(
                                                "${p.followerIds.size + p.boostedFollowers} người theo dõi",
                                                fontSize = 11.sp,
                                                color = Color(0xFF65676B),
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                        Spacer(Modifier.width(8.dp))
                                        Button(
                                            onClick = {
                                                if (isGuestItem) {
                                                    showGuestRestrictionToast(context)
                                                    return@Button
                                                }
                                                scope.launch {
                                                    FanpageRepository.toggleFollowPage(p.id, currentUser.id, isFollowing)
                                                    Toast.makeText(
                                                        context,
                                                        if (isFollowing) "Đã bỏ theo dõi ${p.name}" else "Đã theo dõi ${p.name}!",
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                }
                                            },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = if (isFollowing) Color(0xFFE4E6EB) else FacebookBlue,
                                                contentColor = if (isFollowing) Color(0xFF050505) else Color.White
                                            ),
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                            modifier = Modifier
                                                .height(34.dp)
                                                .alpha(if (isGuestItem) GUEST_RESTRICTION_ALPHA else 1f)
                                        ) {
                                            Text(
                                                text = if (isFollowing) "Đang theo dõi" else "Theo dõi",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold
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
    }

    if (showCreatePage) {
        CreateFanpageDialog(
            currentUser = currentUser,
            onDismiss = { showCreatePage = false },
            onCreated = { created ->
                showCreatePage = false
                selectedPageId = created.id
                Toast.makeText(context, "Đã tạo Trang ${created.name} thành công!", Toast.LENGTH_SHORT).show()
            }
        )
    }
}

@Composable
private fun CreateFanpageDialog(
    currentUser: UserAccount,
    onDismiss: () -> Unit,
    onCreated: (FanpageItem) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var name by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(FANPAGE_CATEGORIES.first()) }
    var bio by remember { mutableStateOf("") }
    var avatarBase64 by remember { mutableStateOf("") }
    var coverBase64 by remember { mutableStateOf("") }
    var isSaving by remember { mutableStateOf(false) }

    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val enc = withContext(Dispatchers.IO) { encodeUriToAvatarDataUrl(context, uri) }
                if (enc != null) avatarBase64 = enc
            }
        }
    }

    val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val enc = withContext(Dispatchers.IO) { encodeUriToPostImageDataUrl(context, uri, 900) }
                if (enc != null) coverBase64 = enc
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tạo Trang mới", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(130.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(92.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF475569))
                            .clickable { coverPicker.launch("image/*") }
                    ) {
                        if (coverBase64.isNotBlank()) {
                            Base64ImageView(imageData = coverBase64, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        } else {
                            Text("Bấm chọn ảnh bìa Trang", color = Color.White, fontSize = 12.sp)
                        }
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .size(72.dp)
                            .clip(CircleShape)
                            .border(3.dp, MaterialTheme.colorScheme.surface, CircleShape)
                            .background(Color(0xFFE2E8F0))
                            .clickable { avatarPicker.launch("image/*") }
                    ) {
                        if (avatarBase64.isNotBlank()) {
                            UserAvatarView(avatarData = avatarBase64, size = 72.dp, emojiFontSize = 28.sp)
                        } else {
                            Icon(Icons.Default.PhotoCamera, contentDescription = "Chọn ảnh đại diện", tint = Color(0xFF334155))
                        }
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Tên Trang (VD: Ho Ngoc Nam)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Hạng mục Trang", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(FANPAGE_CATEGORIES) { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat, fontSize = 11.sp) }
                        )
                    }
                }

                OutlinedTextField(
                    value = bio,
                    onValueChange = { bio = it },
                    label = { Text("Tiểu sử / Mô tả Trang") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = !isSaving && name.trim().length >= 2,
                onClick = {
                    isSaving = true
                    scope.launch {
                        FanpageRepository.createFanpage(
                            name = name,
                            category = category,
                            bio = bio,
                            avatarUrl = avatarBase64,
                            coverUrl = coverBase64,
                            creator = currentUser
                        ).onSuccess { created ->
                            isSaving = false
                            onCreated(created)
                        }.onFailure { err ->
                            isSaving = false
                            Toast.makeText(context, err.message ?: "Lỗi tạo Trang", Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = FacebookBlue)
            ) {
                Text(if (isSaving) "Đang tạo..." else "Tạo Trang", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Hủy") }
        }
    )
}

// =============================================================================
// 2. TRANG CHI TIẾT FANPAGE CHUẨN FACEBOOK (THEO ĐÚNG 2 ẢNH MẪU)
// =============================================================================

@Composable
private fun FacebookStyleFanpageDetailPage(
    page: FanpageItem,
    currentUser: UserAccount,
    storage: AppStorage,
    allUsers: List<UserAccount>,
    allFeedPosts: List<SocialPost>,
    allReels: List<ReelVideoItem>,
    verifiedMap: Map<String, UserSocialMeta>,
    onBack: () -> Unit,
    onOpenProfile: (String) -> Unit,
    onMessagePageOwner: (UserAccount) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboardManager = LocalClipboardManager.current
    val isDark = ThemeModeManager.isDarkTheme.value
    val surfaceColor = MaterialTheme.colorScheme.surface
    val gapColor = if (isDark) FacebookDividerDark else FacebookDividerLight
    val pillBgColor = if (isDark) Color(0xFF3A3B3C) else Color(0xFFE4E6EB)
    val adminCardBg = if (isDark) Color(0xFF242526) else Color(0xFFF0F2F5)

    val pagePosts by remember(page.id) { FanpageRepository.observePagePosts(page.id) }.collectAsState(initial = emptyList())
    val pageReviews by remember(page.id) { FanpageRepository.observePageReviews(page.id) }.collectAsState(initial = emptyList())
    val pageAds by remember(page.id) { FanpageRepository.observeAdsForPage(page.id) }.collectAsState(initial = emptyList())
    val allVerifyReqs by remember { FanpageRepository.observeAllVerificationRequests() }.collectAsState(initial = emptyList())
    val pageVerifyReq = remember(allVerifyReqs, page.id) {
        allVerifyReqs.find { it.targetType == "PAGE" && it.targetId == page.id }
    }

    val isFollowing = page.followerIds.contains(currentUser.id)
    val isBlocked = page.blockedByUserIds.contains(currentUser.id)
    val canManagePage = page.creatorId == currentUser.id ||
        page.adminIds.contains(currentUser.id) ||
        currentUser.role == UserRole.ADMIN

    var activeTab by remember(page.id) { mutableStateOf(FanpageTabFilter.ALL) }
    var dismissedAdminQuickAccess by remember(page.id) { mutableStateOf(false) }
    var showSearchBar by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    var showMoreOptionsScreen by remember { mutableStateOf(false) }
    var showCreatePostDialog by remember { mutableStateOf(false) }
    var showEditPageDialog by remember { mutableStateOf(false) }
    var showReviewsDialog by remember { mutableStateOf(false) }
    var showAboutAllDialog by remember { mutableStateOf(false) }
    var showInviteFriendsDialog by remember { mutableStateOf(false) }
    var showHelpPageDialog by remember { mutableStateOf(false) }
    var showReportPageDialog by remember { mutableStateOf(false) }
    var showDeletePageConfirm by remember { mutableStateOf(false) }
    var showAdsManagerDialog by remember { mutableStateOf(false) }
    var showPageVerifyDialog by remember { mutableStateOf(false) }
    var createAdInitialState by remember { mutableStateOf<Pair<String, FanpagePostItem?>?>(null) } // objective to optional boosted post
    var activeCommentPost by remember { mutableStateOf<FanpagePostItem?>(null) }
    var viewerImages by remember { mutableStateOf<Pair<List<String>, Int>?>(null) }

    BackHandler {
        if (showMoreOptionsScreen) showMoreOptionsScreen = false else onBack()
    }

    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null && canManagePage) {
            scope.launch {
                val enc = withContext(Dispatchers.IO) { encodeUriToAvatarDataUrl(context, uri) }
                if (enc != null) {
                    FanpageRepository.updateFanpageAvatar(page, enc, currentUser.id)
                        .onSuccess { Toast.makeText(context, "Đã cập nhật ảnh đại diện Trang!", Toast.LENGTH_SHORT).show() }
                }
            }
        }
    }

    val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null && canManagePage) {
            scope.launch {
                val enc = withContext(Dispatchers.IO) { encodeUriToPostImageDataUrl(context, uri, 960) }
                if (enc != null) {
                    FanpageRepository.updateFanpageCover(page.id, enc)
                        .onSuccess { Toast.makeText(context, "Đã cập nhật ảnh bìa Trang!", Toast.LENGTH_SHORT).show() }
                }
            }
        }
    }

    val filteredPosts = remember(pagePosts, searchQuery) {
        val q = searchQuery.trim()
        if (q.isBlank()) pagePosts
        else pagePosts.filter { it.content.contains(q, true) || it.pageName.contains(q, true) }
    }

    val pageAllPhotos = remember(pagePosts, page.avatarUrl, page.coverUrl) {
        buildList {
            pagePosts.forEach { p ->
                if (p.imageUrl.isNotBlank()) add(p.imageUrl)
                p.extraImages.forEach { if (it.isNotBlank()) add(it) }
            }
            if (isEmpty() && page.avatarUrl.startsWith("data:image")) add(page.avatarUrl)
        }.distinct()
    }

    val pageReels = remember(allReels, page.creatorId, page.name) {
        allReels.filter { it.authorId == page.creatorId || it.caption.contains(page.name, true) }
    }

    val pageMentions = remember(allFeedPosts, page.name) {
        allFeedPosts.filter { it.content.contains(page.name, true) }
    }

    val avgRating = remember(pageReviews) {
        if (pageReviews.isEmpty()) 0.0 else pageReviews.map { it.rating }.average()
    }

    fun sharePageToFeed() {
        scope.launch {
            val txt = "🚩 Giới thiệu Trang ${page.name} (${page.category})\n${page.bio.ifBlank { "Theo dõi Trang để cập nhật những bài viết mới nhất!" }}"
            storage.createSocialPostOnline(currentUser, txt, page.coverUrl.ifBlank { if (page.avatarUrl.startsWith("data:image")) page.avatarUrl else "" })
                .onSuccess { Toast.makeText(context, "Đã chia sẻ Trang ${page.name} lên Bảng tin!", Toast.LENGTH_SHORT).show() }
                .onFailure { Toast.makeText(context, it.message ?: "Lỗi chia sẻ", Toast.LENGTH_SHORT).show() }
        }
    }

    // MÀN HÌNH TÙY CHỌN TRANG (...) GIỐNG ẢNH MẪU 1
    if (showMoreOptionsScreen) {
        FacebookPageMoreOptionsScreen(
            page = page,
            canManagePage = canManagePage,
            isBlocked = isBlocked,
            adsCount = pageAds.size,
            isVerifyPending = pageVerifyReq?.status == "PENDING",
            onBack = { showMoreOptionsScreen = false },
            onSearchInPage = {
                showMoreOptionsScreen = false
                showSearchBar = true
            },
            onCopyPageLink = {
                clipboardManager.setText(AnnotatedString("https://chatonline.app/page/${page.id}"))
                Toast.makeText(context, "Đã sao chép liên kết đến Trang của ${page.name}", Toast.LENGTH_SHORT).show()
            },
            onInviteFriends = { showInviteFriendsDialog = true },
            onSharePage = { sharePageToFeed() },
            onReportPage = { showReportPageDialog = true },
            onHelpPage = { showHelpPageDialog = true },
            onToggleBlockPage = {
                scope.launch {
                    FanpageRepository.toggleBlockPage(page.id, currentUser.id, isBlocked)
                        .onSuccess {
                            Toast.makeText(
                                context,
                                if (isBlocked) "Đã bỏ chặn Trang ${page.name}" else "Đã chặn Trang ${page.name}",
                                Toast.LENGTH_SHORT
                            ).show()
                            if (!isBlocked) {
                                showMoreOptionsScreen = false
                                onBack()
                            }
                        }
                }
            },
            onOpenAdsManager = {
                showMoreOptionsScreen = false
                showAdsManagerDialog = true
            },
            onRequestVerifyPage = {
                when {
                    page.isVerified -> Toast.makeText(context, "Trang ${page.name} đã có tick xanh xác minh!", Toast.LENGTH_SHORT).show()
                    pageVerifyReq?.status == "PENDING" -> Toast.makeText(context, "Yêu cầu cấp tick xanh của Trang đang chờ Admin duyệt!", Toast.LENGTH_SHORT).show()
                    else -> showPageVerifyDialog = true
                }
            },
            onEditPageInfo = { showEditPageDialog = true },
            onChangeAvatar = { avatarPicker.launch("image/*") },
            onChangeCover = { coverPicker.launch("image/*") },
            onDeletePage = { showDeletePageConfirm = true }
        )
    } else {
        // MÀN HÌNH CHÍNH FANPAGE GIỐNG ẢNH MẪU 2
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(gapColor)
                .navigationBarsPadding(),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            item(key = "fanpage_hero_header") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(surfaceColor)
                ) {
                    // Ảnh bìa trên cùng
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(215.dp)
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color(0xFF4B5563), Color(0xFF6B7280), Color(0xFF374151))
                                )
                            )
                            .clickable {
                                if (page.coverUrl.isNotBlank()) viewerImages = listOf(page.coverUrl) to 0
                                else if (canManagePage) coverPicker.launch("image/*")
                            }
                    ) {
                        if (page.coverUrl.isNotBlank()) {
                            Base64ImageView(
                                imageData = page.coverUrl,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Black.copy(alpha = 0.22f))
                            )
                        }

                        // Thanh icon nổi trên ảnh bìa: [<] ... [🔍] [(•••)] [↗]
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .statusBarsPadding()
                                .padding(horizontal = 6.dp, vertical = 6.dp)
                        ) {
                            IconButton(onClick = onBack) {
                                Icon(
                                    Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                    contentDescription = "Quay lại",
                                    tint = Color.White,
                                    modifier = Modifier.size(32.dp)
                                )
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = {
                                        showSearchBar = !showSearchBar
                                        if (!showSearchBar) searchQuery = ""
                                    }
                                ) {
                                    Icon(Icons.Default.Search, contentDescription = "Tìm kiếm", tint = Color.White, modifier = Modifier.size(26.dp))
                                }
                                IconButton(onClick = { showMoreOptionsScreen = true }) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(26.dp)
                                            .border(1.6.dp, Color.White, CircleShape)
                                    ) {
                                        Icon(Icons.Default.MoreHoriz, contentDescription = "Tùy chọn Trang", tint = Color.White, modifier = Modifier.size(18.dp))
                                    }
                                }
                                IconButton(onClick = { sharePageToFeed() }) {
                                    Icon(Icons.Outlined.Share, contentDescription = "Chia sẻ", tint = Color.White, modifier = Modifier.size(24.dp))
                                }
                            }
                        }
                    }

                    // Thẻ nội dung bo góc trên đè lên ảnh bìa + Avatar tròn ở giữa
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 152.dp)
                    ) {
                        Box(modifier = Modifier.fillMaxWidth()) {
                            Surface(
                                color = surfaceColor,
                                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 56.dp)
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 74.dp, start = 14.dp, end = 14.dp, bottom = 12.dp)
                                ) {
                                    // Tên Trang nổi bật giống ảnh mẫu
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = page.name,
                                            fontSize = 24.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontStyle = FontStyle.Italic,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            textAlign = TextAlign.Center
                                        )
                                        VerifiedBadgeIcon(isVerified = page.isVerified, size = 20.dp)
                                    }

                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = page.category,
                                        fontSize = 14.sp,
                                        color = Color(0xFF65676B)
                                    )

                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = buildAnnotatedString {
                                            withStyle(SpanStyle(fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onSurface)) {
                                                append("${page.followerIds.size + page.boostedFollowers}")
                                            }
                                            append(" người theo dõi  ·  ")
                                            withStyle(SpanStyle(fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onSurface)) {
                                                append("${page.followingCount}")
                                            }
                                            append(" đang theo dõi")
                                        },
                                        fontSize = 13.sp,
                                        color = Color(0xFF65676B)
                                    )

                                    Spacer(Modifier.height(14.dp))

                                    // 2 nút ngang chuẩn Facebook: [Theo dõi] | [Nhắn tin]
                                    val isGuestDetail = currentUser.isGuestAccount()
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Button(
                                            onClick = {
                                                if (isGuestDetail) {
                                                    showGuestRestrictionToast(context)
                                                    return@Button
                                                }
                                                scope.launch {
                                                    FanpageRepository.toggleFollowPage(page.id, currentUser.id, isFollowing)
                                                    Toast.makeText(
                                                        context,
                                                        if (isFollowing) "Đã bỏ theo dõi ${page.name}" else "Đã theo dõi ${page.name}!",
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                }
                                            },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = if (isFollowing) pillBgColor else FacebookBlue,
                                                contentColor = if (isFollowing) MaterialTheme.colorScheme.onSurface else Color.White
                                            ),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(40.dp)
                                                .alpha(if (isGuestDetail) GUEST_RESTRICTION_ALPHA else 1f)
                                        ) {
                                            Icon(
                                                imageVector = if (isFollowing) Icons.Default.Check else Icons.Default.LibraryAdd,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                text = if (isFollowing) "Đang theo dõi" else "Theo dõi",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 14.sp
                                            )
                                        }

                                        Button(
                                            onClick = {
                                                val owner = allUsers.find { it.id == page.creatorId }
                                                if (owner != null && owner.id != currentUser.id) {
                                                    onMessagePageOwner(owner)
                                                } else if (owner?.id == currentUser.id) {
                                                    Toast.makeText(context, "Đây là Trang do bạn quản trị", Toast.LENGTH_SHORT).show()
                                                } else {
                                                    Toast.makeText(context, "Không tìm thấy hộp thư của Trang này", Toast.LENGTH_SHORT).show()
                                                }
                                            },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = pillBgColor,
                                                contentColor = MaterialTheme.colorScheme.onSurface
                                            ),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(40.dp)
                                        ) {
                                            Icon(Icons.Default.Chat, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Nhắn tin", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                        }
                                    }

                                    if (showSearchBar) {
                                        Spacer(Modifier.height(10.dp))
                                        OutlinedTextField(
                                            value = searchQuery,
                                            onValueChange = { searchQuery = it },
                                            placeholder = { Text("Tìm kiếm bài viết trên ${page.name}...", fontSize = 13.sp) },
                                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                            trailingIcon = {
                                                IconButton(onClick = { searchQuery = ""; showSearchBar = false }) {
                                                    Icon(Icons.Default.Close, contentDescription = "Đóng", modifier = Modifier.size(16.dp))
                                                }
                                            },
                                            singleLine = true,
                                            shape = RoundedCornerShape(50),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }

                                    // THẺ "QUYỀN TRUY CẬP NHANH CỦA QUẢN TRỊ VIÊN" GIỐNG HỆT ẢNH MẪU 2
                                    if (canManagePage && !dismissedAdminQuickAccess) {
                                        Spacer(Modifier.height(14.dp))
                                        Surface(
                                            shape = RoundedCornerShape(14.dp),
                                            color = adminCardBg,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(14.dp),
                                                verticalArrangement = Arrangement.spacedBy(12.dp)
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.Top,
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = "Quyền truy cập nhanh của quản trị viên",
                                                            fontWeight = FontWeight.Bold,
                                                            fontSize = 15.sp,
                                                            color = MaterialTheme.colorScheme.onSurface
                                                        )
                                                        Spacer(Modifier.height(4.dp))
                                                        Text(
                                                            text = buildAnnotatedString {
                                                                append("Bạn có thể quảng bá hoặc quảng cáo bài viết trong khi dùng trang cá nhân chính của mình. Để xem thêm, hãy chuyển sang ")
                                                                withStyle(SpanStyle(color = FacebookBlue, fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic)) {
                                                                    append(page.name)
                                                                }
                                                                append(".")
                                                            },
                                                            fontSize = 12.5.sp,
                                                            lineHeight = 17.sp,
                                                            color = Color(0xFF65676B)
                                                        )
                                                    }
                                                    IconButton(
                                                        onClick = { dismissedAdminQuickAccess = true },
                                                        modifier = Modifier.size(28.dp)
                                                    ) {
                                                        Icon(Icons.Default.Close, contentDescription = "Ẩn", tint = Color(0xFF65676B), modifier = Modifier.size(20.dp))
                                                    }
                                                }

                                                // Mục 1: Quảng cáo
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .clickable { createAdInitialState = "POST_ENGAGEMENT" to null }
                                                        .padding(vertical = 4.dp)
                                                ) {
                                                    Icon(
                                                        Icons.Default.Campaign,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.onSurface,
                                                        modifier = Modifier.size(26.dp)
                                                    )
                                                    Spacer(Modifier.width(12.dp))
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = "Quảng cáo",
                                                            fontWeight = FontWeight.Bold,
                                                            fontSize = 14.5.sp,
                                                            color = MaterialTheme.colorScheme.onSurface
                                                        )
                                                        Text(
                                                            text = "Dùng văn bản, ảnh hoặc video để tạo quảng cáo quảng bá doanh nghiệp của bạn.",
                                                            fontSize = 12.sp,
                                                            lineHeight = 16.sp,
                                                            color = Color(0xFF65676B)
                                                        )
                                                    }
                                                    Icon(Icons.Default.ChevronRight, contentDescription = null, tint = Color(0xFF65676B))
                                                }

                                                // Mục 2: Thu hút mọi người truy cập vào Trang của bạn
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .clickable { createAdInitialState = "PAGE_VISITS" to null }
                                                        .padding(vertical = 4.dp)
                                                ) {
                                                    Icon(
                                                        Icons.Default.Flag,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.onSurface,
                                                        modifier = Modifier.size(24.dp)
                                                    )
                                                    Spacer(Modifier.width(12.dp))
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = "Thu hút mọi người truy cập vào Trang của bạn",
                                                            fontWeight = FontWeight.Bold,
                                                            fontSize = 14.5.sp,
                                                            color = MaterialTheme.colorScheme.onSurface
                                                        )
                                                        Text(
                                                            text = buildAnnotatedString {
                                                                append("Xây dựng lòng tin với thương hiệu, sản phẩm và dịch vụ của bạn bằng cách tăng lưu lượng truy cập vào ")
                                                                withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                                                                    append(page.name)
                                                                }
                                                                append(".")
                                                            },
                                                            fontSize = 12.sp,
                                                            lineHeight = 16.sp,
                                                            color = Color(0xFF65676B)
                                                        )
                                                    }
                                                    Icon(Icons.Default.ChevronRight, contentDescription = null, tint = Color(0xFF65676B))
                                                }

                                                // Thanh thao tác nhanh cho QTV Trang
                                                Row(
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    OutlinedButton(
                                                        onClick = { showCreatePostDialog = true },
                                                        shape = RoundedCornerShape(8.dp),
                                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                                        modifier = Modifier.weight(1f).height(34.dp)
                                                    ) {
                                                        Icon(Icons.Default.EditNote, contentDescription = null, modifier = Modifier.size(16.dp))
                                                        Spacer(Modifier.width(4.dp))
                                                        Text("Đăng bài Trang", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                                    }
                                                    FilledTonalButton(
                                                        onClick = { showAdsManagerDialog = true },
                                                        shape = RoundedCornerShape(8.dp),
                                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                                        modifier = Modifier.weight(1f).height(34.dp)
                                                    ) {
                                                        Icon(Icons.Default.BarChart, contentDescription = null, tint = FacebookBlue, modifier = Modifier.size(16.dp))
                                                        Spacer(Modifier.width(4.dp))
                                                        Text("Quản lý QC (${pageAds.size})", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = FacebookBlue)
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    Spacer(Modifier.height(14.dp))

                                    // 4 tab viên thuốc giống hệt ảnh mẫu: [Tất cả] [Ảnh] [Reels] [Lượt nhắc]
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        items(FanpageTabFilter.entries) { tab ->
                                            val selected = activeTab == tab
                                            Surface(
                                                shape = RoundedCornerShape(50),
                                                color = if (selected) FacebookBlue.copy(alpha = 0.14f) else Color.Transparent,
                                                modifier = Modifier.clickable { activeTab = tab }
                                            ) {
                                                Text(
                                                    text = tab.label,
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (selected) FacebookBlue else Color(0xFF65676B),
                                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                                                )
                                            }
                                        }
                                    }

                                    Spacer(Modifier.height(14.dp))

                                    // Khu vực "Xem nhanh" + "Xem tất cả" giống hệt ảnh mẫu 2
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = "Xem nhanh",
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 16.sp,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "Xem tất cả",
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = FacebookBlue,
                                            modifier = Modifier.clickable { showAboutAllDialog = true }
                                        )
                                    }

                                    Spacer(Modifier.height(10.dp))

                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { showReviewsDialog = true }
                                        ) {
                                            Icon(
                                                imageVector = if (pageReviews.isEmpty()) Icons.Outlined.StarOutline else Icons.Default.Star,
                                                contentDescription = null,
                                                tint = if (pageReviews.isEmpty()) MaterialTheme.colorScheme.onSurface else AmberAccent,
                                                modifier = Modifier.size(21.dp)
                                            )
                                            Spacer(Modifier.width(10.dp))
                                            Text(
                                                text = if (pageReviews.isEmpty()) {
                                                    "Chưa đánh giá (0 lượt đánh giá)"
                                                } else {
                                                    String.format(Locale.US, "%.1f ★ (%d lượt đánh giá)", avgRating, pageReviews.size)
                                                },
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }

                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    val owner = allUsers.find { it.id == page.creatorId }
                                                    if (owner != null && owner.id != currentUser.id) onMessagePageOwner(owner)
                                                }
                                        ) {
                                            Icon(
                                                Icons.Outlined.ChatBubbleOutline,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Spacer(Modifier.width(10.dp))
                                            Text(
                                                text = page.name,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Bold,
                                                fontStyle = FontStyle.Italic,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }

                                        if (page.bio.isNotBlank()) {
                                            Row(verticalAlignment = Alignment.Top) {
                                                Icon(Icons.Default.Info, contentDescription = null, tint = Color(0xFF65676B), modifier = Modifier.size(19.dp))
                                                Spacer(Modifier.width(10.dp))
                                                Text(page.bio, fontSize = 13.5.sp, color = MaterialTheme.colorScheme.onSurface)
                                            }
                                        }
                                    }
                                }
                            }

                            // Avatar tròn lớn ở giữa chồng lên ranh giới ảnh bìa
                            Box(
                                contentAlignment = Alignment.BottomEnd,
                                modifier = Modifier.align(Alignment.TopCenter)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(126.dp)
                                        .clip(CircleShape)
                                        .border(4.dp, surfaceColor, CircleShape)
                                        .clickable {
                                            if (page.avatarUrl.startsWith("data:image")) {
                                                viewerImages = listOf(page.avatarUrl) to 0
                                            } else if (canManagePage) {
                                                avatarPicker.launch("image/*")
                                            }
                                        }
                                ) {
                                    UserAvatarView(avatarData = page.avatarUrl, size = 126.dp, emojiFontSize = 52.sp)
                                }
                                if (canManagePage) {
                                    Surface(
                                        shape = CircleShape,
                                        color = pillBgColor,
                                        shadowElevation = 2.dp,
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clickable { avatarPicker.launch("image/*") }
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(Icons.Default.PhotoCamera, contentDescription = "Đổi avatar", tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Nội dung theo tab đã chọn
            when (activeTab) {
                FanpageTabFilter.PHOTOS -> {
                    item(key = "page_photos_section") {
                        Surface(color = surfaceColor, modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                            Column(modifier = Modifier.padding(vertical = 12.dp)) {
                                Text(
                                    text = "Ảnh của ${page.name} (${pageAllPhotos.size})",
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 16.sp,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                                )
                                ProfilePhotosGrid(
                                    images = pageAllPhotos,
                                    onOpenImages = { imgs, idx -> viewerImages = imgs to idx }
                                )
                            }
                        }
                    }
                }

                FanpageTabFilter.REELS -> {
                    item(key = "page_reels_section") {
                        Surface(color = surfaceColor, modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text("Reels của ${page.name} (${pageReels.size})", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                                if (pageReels.isEmpty()) {
                                    Text("Trang này chưa có video Reels nào.", fontSize = 13.sp, color = Color(0xFF65676B))
                                } else {
                                    pageReels.forEach { r ->
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = adminCardBg,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.padding(10.dp)
                                            ) {
                                                Icon(Icons.Default.OndemandVideo, contentDescription = null, tint = FacebookBlue, modifier = Modifier.size(30.dp))
                                                Spacer(Modifier.width(10.dp))
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(r.caption.ifBlank { "Video ngắn của ${page.name}" }, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 2)
                                                    Text("${r.viewCount} lượt xem · ${r.likedBy.size} lượt thích", fontSize = 11.sp, color = Color(0xFF65676B))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                FanpageTabFilter.MENTIONS -> {
                    item(key = "page_mentions_section") {
                        Surface(color = surfaceColor, modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text("Lượt nhắc đến ${page.name} (${pageMentions.size})", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                                if (pageMentions.isEmpty()) {
                                    Text("Chưa có bài viết nào nhắc đến ${page.name}.", fontSize = 13.sp, color = Color(0xFF65676B))
                                } else {
                                    pageMentions.forEach { mp ->
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = adminCardBg,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { onOpenProfile(mp.authorId) }
                                        ) {
                                            Column(modifier = Modifier.padding(10.dp)) {
                                                Text(mp.authorName, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                                Spacer(Modifier.height(3.dp))
                                                Text(mp.content, fontSize = 13.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                FanpageTabFilter.ALL -> {
                    // Tiêu đề "Tất cả bài viết" giống hệt ảnh mẫu 2
                    item(key = "page_all_posts_header") {
                        Surface(color = surfaceColor, modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp)
                            ) {
                                Text(
                                    text = "Tất cả bài viết",
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 16.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (canManagePage) {
                                    TextButton(onClick = { showCreatePostDialog = true }) {
                                        Text("+ Đăng bài", color = FacebookBlue, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }

                    if (filteredPosts.isEmpty()) {
                        item(key = "page_posts_empty") {
                            Surface(color = surfaceColor, modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.padding(28.dp)
                                ) {
                                    Text("Chưa có bài viết nào trên Trang này.", fontSize = 13.sp, color = Color(0xFF65676B))
                                }
                            }
                        }
                    } else {
                        items(filteredPosts, key = { it.id }) { post ->
                            FanpagePostCard(
                                post = post,
                                page = page,
                                currentUser = currentUser,
                                canManagePage = canManagePage,
                                onToggleLike = {
                                    scope.launch {
                                        FanpageRepository.toggleLikePagePost(post.id, currentUser.id, post.likedBy.contains(currentUser.id))
                                    }
                                },
                                onOpenComments = { activeCommentPost = post },
                                onShareToFeed = {
                                    scope.launch {
                                        val txt = "🚩 Chia sẻ từ Trang ${page.name}:\n${post.content.ifBlank { "${page.name} đã cập nhật ảnh đại diện." }}"
                                        storage.createSocialPostOnline(currentUser, txt, post.imageUrl)
                                            .onSuccess { Toast.makeText(context, "Đã chia sẻ bài viết lên Bảng tin!", Toast.LENGTH_SHORT).show() }
                                    }
                                },
                                onBoostPost = { createAdInitialState = "POST_ENGAGEMENT" to post },
                                onDeletePost = {
                                    scope.launch {
                                        FanpageRepository.deletePagePost(post.id)
                                        Toast.makeText(context, "Đã xóa bài viết khỏi Trang", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                onOpenImages = { imgs, idx -> viewerImages = imgs to idx }
                            )
                            Spacer(Modifier.height(6.dp))
                        }
                    }
                }
            }
        }
    }

    // --- CÁC HỘP THOẠI PHỤ CỦA TRANG ---

    if (showCreatePostDialog && canManagePage) {
        CreateFanpagePostDialog(
            page = page,
            currentUser = currentUser,
            onDismiss = { showCreatePostDialog = false },
            onPublished = {
                showCreatePostDialog = false
                Toast.makeText(context, "Đã đăng bài lên ${page.name}!", Toast.LENGTH_SHORT).show()
            }
        )
    }

    if (showEditPageDialog && canManagePage) {
        var eName by remember(page.id) { mutableStateOf(page.name) }
        var eCat by remember(page.id) { mutableStateOf(page.category) }
        var eBio by remember(page.id) { mutableStateOf(page.bio) }
        var eWeb by remember(page.id) { mutableStateOf(page.website) }
        var ePhone by remember(page.id) { mutableStateOf(page.phone) }
        var eAddr by remember(page.id) { mutableStateOf(page.address) }

        AlertDialog(
            onDismissRequest = { showEditPageDialog = false },
            title = { Text("Chỉnh sửa thông tin Trang", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    OutlinedTextField(value = eName, onValueChange = { eName = it }, label = { Text("Tên Trang") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = eCat, onValueChange = { eCat = it }, label = { Text("Hạng mục") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = eBio, onValueChange = { eBio = it }, label = { Text("Mô tả") }, maxLines = 3, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = ePhone, onValueChange = { ePhone = it }, label = { Text("Số điện thoại") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = eWeb, onValueChange = { eWeb = it }, label = { Text("Website") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = eAddr, onValueChange = { eAddr = it }, label = { Text("Địa chỉ") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    enabled = eName.trim().length >= 2,
                    onClick = {
                        scope.launch {
                            FanpageRepository.updateFanpageInfo(page.id, eName, eCat, eBio, eWeb, ePhone, eAddr)
                                .onSuccess {
                                    showEditPageDialog = false
                                    Toast.makeText(context, "Đã lưu thông tin Trang!", Toast.LENGTH_SHORT).show()
                                }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = FacebookBlue)
                ) { Text("Lưu", fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { showEditPageDialog = false }) { Text("Hủy") } }
        )
    }

    if (showReviewsDialog) {
        var myStars by remember { mutableIntStateOf(5) }
        var myComment by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showReviewsDialog = false },
            title = { Text("Đánh giá ${page.name} (${pageReviews.size})", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .heightIn(max = 380.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text("Chọn số sao của bạn:", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        (1..5).forEach { star ->
                            IconButton(onClick = { myStars = star }, modifier = Modifier.size(34.dp)) {
                                Icon(
                                    imageVector = if (star <= myStars) Icons.Default.Star else Icons.Outlined.StarOutline,
                                    contentDescription = "$star sao",
                                    tint = if (star <= myStars) AmberAccent else Color.Gray
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = myComment,
                        onValueChange = { myComment = it },
                        placeholder = { Text("Viết nhận xét về Trang...") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            scope.launch {
                                FanpageRepository.submitPageReview(page.id, currentUser, myStars, myComment)
                                    .onSuccess {
                                        myComment = ""
                                        Toast.makeText(context, "Đã gửi đánh giá $myStars sao!", Toast.LENGTH_SHORT).show()
                                    }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = FacebookBlue),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Gửi đánh giá", fontWeight = FontWeight.Bold) }

                    if (pageReviews.isNotEmpty()) {
                        HorizontalDivider()
                        pageReviews.forEach { rev ->
                            Row(verticalAlignment = Alignment.Top, modifier = Modifier.fillMaxWidth()) {
                                UserAvatarView(avatarData = rev.userAvatar, size = 30.dp, emojiFontSize = 13.sp)
                                Spacer(Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${rev.userName} · ${"★".repeat(rev.rating)}", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    if (rev.comment.isNotBlank()) {
                                        Text(rev.comment, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showReviewsDialog = false }) { Text("Đóng") } }
        )
    }

    if (showAboutAllDialog) {
        AlertDialog(
            onDismissRequest = { showAboutAllDialog = false },
            title = { Text("Giới thiệu ${page.name}", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("• Hạng mục: ${page.category}", fontSize = 13.sp)
                    Text("• Người theo dõi: ${page.followerIds.size + page.boostedFollowers}", fontSize = 13.sp)
                    Text(
                        text = if (pageReviews.isEmpty()) "• Đánh giá: Chưa đánh giá (0 lượt)" else String.format(Locale.US, "• Đánh giá: %.1f ★ (%d lượt)", avgRating, pageReviews.size),
                        fontSize = 13.sp
                    )
                    if (page.bio.isNotBlank()) Text("• Mô tả: ${page.bio}", fontSize = 13.sp)
                    if (page.phone.isNotBlank()) Text("• Điện thoại: ${page.phone}", fontSize = 13.sp)
                    if (page.website.isNotBlank()) Text("• Website: ${page.website}", fontSize = 13.sp)
                    if (page.address.isNotBlank()) Text("• Địa chỉ: ${page.address}", fontSize = 13.sp)
                    Text("• Quản trị viên: ${page.creatorName.ifBlank { "Admin" }}", fontSize = 13.sp, color = Color(0xFF65676B))
                }
            },
            confirmButton = { TextButton(onClick = { showAboutAllDialog = false }) { Text("Đóng") } }
        )
    }

    if (showInviteFriendsDialog) {
        val invitable = remember(allUsers, currentUser.friendIds, page.followerIds) {
            allUsers.filter { currentUser.friendIds.contains(it.id) && !page.followerIds.contains(it.id) }
        }
        AlertDialog(
            onDismissRequest = { showInviteFriendsDialog = false },
            title = { Text("Mời bạn bè theo dõi ${page.name}", fontWeight = FontWeight.Bold) },
            text = {
                if (invitable.isEmpty()) {
                    Text("Tất cả bạn bè của bạn đều đã theo dõi Trang này hoặc bạn chưa có bạn bè.", fontSize = 13.sp, color = Color(0xFF65676B))
                } else {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())
                    ) {
                        invitable.forEach { f ->
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                UserAvatarView(avatarData = f.avatarUrl, size = 34.dp, emojiFontSize = 15.sp)
                                Spacer(Modifier.width(8.dp))
                                Text(f.displayName, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, modifier = Modifier.weight(1f))
                                FilledTonalButton(
                                    onClick = {
                                        scope.launch {
                                            FanpageRepository.inviteFriendToFollowPage(page, currentUser, f.id)
                                                .onSuccess { Toast.makeText(context, "Đã gửi lời mời tới ${f.displayName}!", Toast.LENGTH_SHORT).show() }
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                    modifier = Modifier.height(30.dp)
                                ) { Text("Mời", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showInviteFriendsDialog = false }) { Text("Xong") } }
        )
    }

    if (showHelpPageDialog) {
        AlertDialog(
            onDismissRequest = { showHelpPageDialog = false },
            title = { Text("Giúp ${page.name}", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Nếu bạn thấy Trang ${page.name} đang gặp sự cố, bị mạo danh hoặc cần hỗ trợ từ Quản trị viên, hãy gửi báo cáo hoặc liên hệ trực tiếp với chủ Trang.",
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showHelpPageDialog = false
                        showReportPageDialog = true
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = FacebookBlue)
                ) { Text("Gửi phản hồi hỗ trợ") }
            },
            dismissButton = { TextButton(onClick = { showHelpPageDialog = false }) { Text("Đóng") } }
        )
    }

    if (showReportPageDialog) {
        ReportContentDialog(
            targetTitle = "Trang ${page.name}",
            onDismiss = { showReportPageDialog = false },
            onSubmitReason = { reason ->
                showReportPageDialog = false
                scope.launch {
                    SocialRepository.submitContentReport(
                        targetType = "PAGE",
                        targetId = page.id,
                        targetOwnerId = page.creatorId,
                        targetLabel = "Trang ${page.name} (${page.category})",
                        reporterId = currentUser.id,
                        reporterName = currentUser.displayName,
                        reason = reason
                    ).onSuccess {
                        Toast.makeText(context, "Đã gửi báo cáo Trang tới Quản trị viên!", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }

    if (showDeletePageConfirm && canManagePage) {
        AlertDialog(
            onDismissRequest = { showDeletePageConfirm = false },
            title = { Text("Xóa Trang ${page.name}?", fontWeight = FontWeight.Bold, color = DangerRed) },
            text = { Text("Trang sẽ bị xóa vĩnh viễn. Bạn có chắc muốn tiếp tục?") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeletePageConfirm = false
                        scope.launch {
                            FanpageRepository.deleteFanpage(page.id)
                                .onSuccess {
                                    Toast.makeText(context, "Đã xóa Trang ${page.name}", Toast.LENGTH_SHORT).show()
                                    onBack()
                                }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DangerRed)
                ) { Text("Xóa Trang", fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { showDeletePageConfirm = false }) { Text("Hủy") } }
        )
    }

    val adInit = createAdInitialState
    if (adInit != null && canManagePage) {
        CreatePageAdDialog(
            page = page,
            currentUser = currentUser,
            initialObjective = adInit.first,
            boostPost = adInit.second,
            onDismiss = { createAdInitialState = null },
            onCreated = {
                createAdInitialState = null
                showAdsManagerDialog = true
                Toast.makeText(context, "Chiến dịch quảng cáo đã bắt đầu chạy trên Bảng tin!", Toast.LENGTH_LONG).show()
            }
        )
    }

    if (showAdsManagerDialog && canManagePage) {
        PageAdsManagerDialog(
            page = page,
            ads = pageAds,
            onCreateNewAd = {
                showAdsManagerDialog = false
                createAdInitialState = "PAGE_VISITS" to null
            },
            onTogglePause = { ad ->
                scope.launch {
                    val next = if (ad.status == "ACTIVE") "PAUSED" else "ACTIVE"
                    FanpageRepository.setAdCampaignStatus(ad.id, next)
                }
            },
            onDeleteAd = { ad ->
                scope.launch {
                    FanpageRepository.deleteAdCampaign(ad.id)
                    Toast.makeText(context, "Đã xóa chiến dịch quảng cáo", Toast.LENGTH_SHORT).show()
                }
            },
            onDismiss = { showAdsManagerDialog = false }
        )
    }

    val targetComment = activeCommentPost
    if (targetComment != null) {
        val wrapper = remember(targetComment.id) {
            SocialPost(
                id = "pagepost_${targetComment.id}",
                authorId = targetComment.authorId,
                authorName = targetComment.pageName,
                authorAvatar = targetComment.pageAvatar,
                content = targetComment.content,
                imageUrl = targetComment.imageUrl
            )
        }
        NestedCommentsBottomSheet(
            post = wrapper,
            currentUser = currentUser,
            allUsers = allUsers,
            verifiedMap = verifiedMap,
            onAddLegacyComment = {
                scope.launch { FanpageRepository.incrementPagePostCommentCount(targetComment.id) }
            },
            onOpenProfile = { uid ->
                activeCommentPost = null
                onOpenProfile(uid)
            },
            onDismiss = { activeCommentPost = null }
        )
    }

    if (showPageVerifyDialog && canManagePage) {
        var reqReason by remember { mutableStateOf("") }
        var isSubmitting by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { if (!isSubmitting) showPageVerifyDialog = false },
            icon = {
                Icon(Icons.Default.Verified, contentDescription = null, tint = FacebookBlue, modifier = Modifier.size(34.dp))
            },
            title = {
                Text("Yêu cầu cấp tick xanh cho Trang", fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Xác minh Trang \"${page.name}\" (${page.category}) là Trang chính thức để nhận huy hiệu tick xanh uy tín.",
                        fontSize = 13.sp,
                        color = Color(0xFF65676B)
                    )
                    if (pageVerifyReq?.status == "REJECTED") {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = DangerRed.copy(alpha = 0.1f)
                        ) {
                            Text(
                                "Yêu cầu trước đó chưa được duyệt. Hãy bổ sung thông tin thuyết phục hơn để gửi lại.",
                                fontSize = 12.sp,
                                color = DangerRed,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                    OutlinedTextField(
                        value = reqReason,
                        onValueChange = { reqReason = it },
                        label = { Text("Lý do / Giới thiệu độ uy tín của Trang") },
                        placeholder = { Text("VD: Trang thương hiệu chính thức, cộng đồng hoạt động tích cực...") },
                        minLines = 3,
                        maxLines = 5,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = !isSubmitting && reqReason.trim().length >= 4,
                    onClick = {
                        isSubmitting = true
                        scope.launch {
                            FanpageRepository.submitVerificationRequest(
                                targetType = "PAGE",
                                targetId = page.id,
                                targetName = page.name,
                                targetAvatar = page.avatarUrl,
                                requester = currentUser,
                                category = page.category,
                                reason = reqReason
                            ).onSuccess {
                                Toast.makeText(context, "Đã gửi yêu cầu cấp tick xanh cho Trang!", Toast.LENGTH_LONG).show()
                                showPageVerifyDialog = false
                            }.onFailure {
                                Toast.makeText(context, it.message ?: "Không thể gửi yêu cầu", Toast.LENGTH_SHORT).show()
                            }
                            isSubmitting = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = FacebookBlue)
                ) {
                    Text(if (isSubmitting) "Đang gửi..." else "Gửi yêu cầu", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isSubmitting,
                    onClick = { showPageVerifyDialog = false }
                ) {
                    Text("Hủy")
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

// =============================================================================
// 3. MÀN HÌNH TÙY CHỌN TRANG (...) GIỐNG HOÀN TOÀN ẢNH MẪU 1
// =============================================================================

@Composable
private fun FacebookPageMoreOptionsScreen(
    page: FanpageItem,
    canManagePage: Boolean,
    isBlocked: Boolean,
    adsCount: Int,
    isVerifyPending: Boolean,
    onBack: () -> Unit,
    onSearchInPage: () -> Unit,
    onCopyPageLink: () -> Unit,
    onInviteFriends: () -> Unit,
    onSharePage: () -> Unit,
    onReportPage: () -> Unit,
    onHelpPage: () -> Unit,
    onToggleBlockPage: () -> Unit,
    onOpenAdsManager: () -> Unit,
    onRequestVerifyPage: () -> Unit,
    onEditPageInfo: () -> Unit,
    onChangeAvatar: () -> Unit,
    onChangeCover: () -> Unit,
    onDeletePage: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
    ) {
        // Thanh tiêu đề trên cùng: [<]   Ho Ngoc Nam
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 10.dp)
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.align(Alignment.CenterStart)
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = "Quay lại",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(32.dp)
                )
            }
            Text(
                text = page.name,
                fontWeight = FontWeight.ExtraBold,
                fontStyle = FontStyle.Italic,
                fontSize = 18.sp,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.align(Alignment.Center)
            )
        }
        HorizontalDivider(color = Color(0xFFE4E6EB), thickness = 0.8.dp)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text("Quan hệ kết nối", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = MaterialTheme.colorScheme.onSurface)
            PageOptionRow(Icons.Default.Search, "Tìm kiếm", onClick = onSearchInPage)

            Spacer(Modifier.height(10.dp))
            Text("Chia sẻ", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = MaterialTheme.colorScheme.onSurface)
            PageOptionRow(
                icon = Icons.Default.Link,
                label = "Liên kết đến Trang của ${page.name}",
                italicSuffix = page.name,
                onClick = onCopyPageLink
            )
            PageOptionRow(Icons.Default.LibraryAdd, "Mời bạn bè", onClick = onInviteFriends)
            PageOptionRow(Icons.Outlined.Share, "Chia sẻ trang cá nhân", onClick = onSharePage)

            Spacer(Modifier.height(10.dp))
            Text("Sự an toàn", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = MaterialTheme.colorScheme.onSurface)
            PageOptionRow(Icons.Default.Announcement, "Báo cáo Trang", onClick = onReportPage)
            PageOptionRow(
                icon = Icons.Default.FavoriteBorder,
                label = "Giúp ${page.name}",
                italicSuffix = page.name,
                onClick = onHelpPage
            )
            PageOptionRow(
                icon = Icons.Default.PersonOff,
                label = if (isBlocked) "Bỏ chặn" else "Chặn",
                onClick = onToggleBlockPage
            )

            if (canManagePage) {
                Spacer(Modifier.height(14.dp))
                HorizontalDivider(color = Color(0xFFE4E6EB))
                Spacer(Modifier.height(8.dp))
                Text("Quản lý Trang", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = FacebookBlue)
                PageOptionRow(Icons.Default.Campaign, "Trình quản lý quảng cáo ($adsCount)", tint = FacebookBlue, onClick = onOpenAdsManager)
                PageOptionRow(
                    icon = Icons.Default.Verified,
                    label = when {
                        page.isVerified -> "Trang đã có tick xanh ✓"
                        isVerifyPending -> "Đã gửi yêu cầu tick xanh (Chờ duyệt)"
                        else -> "Yêu cầu cấp tick xanh cho Trang"
                    },
                    tint = if (page.isVerified || isVerifyPending) FacebookBlue else MaterialTheme.colorScheme.onSurface,
                    onClick = onRequestVerifyPage
                )
                PageOptionRow(Icons.Default.Edit, "Chỉnh sửa thông tin Trang", onClick = onEditPageInfo)
                PageOptionRow(Icons.Default.PhotoCamera, "Đổi ảnh đại diện Trang", onClick = onChangeAvatar)
                PageOptionRow(Icons.Default.Image, "Đổi ảnh bìa Trang", onClick = onChangeCover)
                PageOptionRow(Icons.Default.DeleteForever, "Xóa Trang vĩnh viễn", tint = DangerRed, onClick = onDeletePage)
            }
        }
    }
}

@Composable
private fun PageOptionRow(
    icon: ImageVector,
    label: String,
    italicSuffix: String? = null,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable { onClick() }
            .padding(vertical = 11.dp, horizontal = 4.dp)
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(14.dp))
        if (italicSuffix != null && label.endsWith(italicSuffix)) {
            val prefix = label.removeSuffix(italicSuffix)
            Text(
                text = buildAnnotatedString {
                    append(prefix)
                    withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                        append(italicSuffix)
                    }
                },
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = tint
            )
        } else {
            Text(
                text = label,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = tint
            )
        }
    }
}

// =============================================================================
// 4. THẺ BÀI VIẾT TRÊN FANPAGE & TẠO BÀI VIẾT TRANG
// =============================================================================

@Composable
private fun FanpagePostCard(
    post: FanpagePostItem,
    page: FanpageItem,
    currentUser: UserAccount,
    canManagePage: Boolean,
    onToggleLike: () -> Unit,
    onOpenComments: () -> Unit,
    onShareToFeed: () -> Unit,
    onBoostPost: () -> Unit,
    onDeletePost: () -> Unit,
    onOpenImages: (List<String>, Int) -> Unit
) {
    val context = LocalContext.current
    val isGuest = currentUser.isGuestAccount()
    val isLiked = post.likedBy.contains(currentUser.id)
    var showMenu by remember { mutableStateOf(false) }
    val allImages = remember(post.imageUrl, post.extraImages) {
        buildList {
            if (post.imageUrl.isNotBlank()) add(post.imageUrl)
            post.extraImages.forEach { if (it.isNotBlank()) add(it) }
        }
    }

    Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 6.dp)
            ) {
                UserAvatarView(avatarData = page.avatarUrl, size = 40.dp, emojiFontSize = 17.sp)
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    if (post.isSystemAvatarUpdate) {
                        Text(
                            text = buildAnnotatedString {
                                withStyle(SpanStyle(fontWeight = FontWeight.ExtraBold, fontStyle = FontStyle.Italic)) {
                                    append(page.name)
                                }
                                append(" đã cập nhật ảnh đại diện của mình.")
                            },
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(page.name, fontWeight = FontWeight.ExtraBold, fontStyle = FontStyle.Italic, fontSize = 15.sp)
                            VerifiedBadgeIcon(isVerified = page.isVerified, size = 14.dp)
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "${formatFacebookVietnameseDate(post.timestamp)} · ",
                            fontSize = 12.sp,
                            color = Color(0xFF65676B)
                        )
                        Icon(Icons.Default.Public, contentDescription = null, tint = Color(0xFF65676B), modifier = Modifier.size(13.dp))
                        if (post.isBoosted) {
                            Spacer(Modifier.width(6.dp))
                            Text("· 📣 Đang quảng cáo", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = FacebookBlue)
                        }
                    }
                }
                if (canManagePage) {
                    Box {
                        IconButton(onClick = { showMenu = true }) {
                            Icon(Icons.Default.MoreHoriz, contentDescription = "Tùy chọn", tint = Color(0xFF65676B))
                        }
                        DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                            DropdownMenuItem(
                                text = { Text("Quảng cáo bài viết này", color = FacebookBlue, fontWeight = FontWeight.Bold) },
                                leadingIcon = { Icon(Icons.Default.Campaign, contentDescription = null, tint = FacebookBlue) },
                                onClick = { showMenu = false; onBoostPost() }
                            )
                            DropdownMenuItem(
                                text = { Text("Xóa bài viết", color = DangerRed) },
                                leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = DangerRed) },
                                onClick = { showMenu = false; onDeletePost() }
                            )
                        }
                    }
                }
            }

            if (post.content.isNotBlank()) {
                Text(
                    text = post.content,
                    fontSize = 15.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
                )
            }

            if (allImages.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                MultiImageAlbumGrid(
                    images = allImages,
                    onImageClick = { idx -> onOpenImages(allImages, idx) }
                )
            }

            if (canManagePage) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = if (post.isBoosted) "Bài viết đang được quảng bá" else "Tiếp cận nhiều người hơn với quảng cáo",
                        fontSize = 11.5.sp,
                        color = Color(0xFF65676B),
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = onBoostPost,
                        colors = ButtonDefaults.buttonColors(containerColor = FacebookBlue),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Text("Quảng cáo bài viết", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            if (post.likedBy.isNotEmpty() || post.commentCount > 0) {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    val totalLikes = post.likedBy.size + post.boostedLikes
                    Text(
                        text = if (totalLikes > 0) "👍 $totalLikes" else "",
                        fontSize = 12.sp,
                        color = Color(0xFF65676B)
                    )
                    Text(
                        text = if (post.commentCount > 0) "${post.commentCount} bình luận" else "",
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
            }

            HorizontalDivider(color = Color(0xFFE4E6EB), thickness = 0.8.dp, modifier = Modifier.padding(horizontal = 14.dp))

            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp)) {
                TextButton(
                    onClick = {
                        if (isGuest) showGuestRestrictionToast(context)
                        else onToggleLike()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .alpha(if (isGuest) GUEST_RESTRICTION_ALPHA else 1f)
                ) {
                    Icon(
                        imageVector = if (isLiked) Icons.Default.ThumbUp else Icons.Outlined.ThumbUp,
                        contentDescription = null,
                        tint = if (isLiked) FacebookBlue else Color(0xFF65676B),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(if (isLiked) "Đã thích" else "Thích", color = if (isLiked) FacebookBlue else Color(0xFF65676B), fontSize = 13.sp)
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
                    Icon(Icons.Outlined.ChatBubbleOutline, contentDescription = null, tint = Color(0xFF65676B), modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Bình luận", color = Color(0xFF65676B), fontSize = 13.sp)
                }
                TextButton(
                    onClick = {
                        if (isGuest) showGuestRestrictionToast(context)
                        else onShareToFeed()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .alpha(if (isGuest) GUEST_RESTRICTION_ALPHA else 1f)
                ) {
                    Icon(Icons.Outlined.Share, contentDescription = null, tint = Color(0xFF65676B), modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Chia sẻ", color = Color(0xFF65676B), fontSize = 13.sp)
                }
            }
        }
    }
}

@Composable
private fun CreateFanpagePostDialog(
    page: FanpageItem,
    currentUser: UserAccount,
    onDismiss: () -> Unit,
    onPublished: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var content by remember { mutableStateOf("") }
    var images by remember { mutableStateOf<List<String>>(emptyList()) }
    var isSaving by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                val enc = withContext(Dispatchers.IO) {
                    uris.take((4 - images.size).coerceAtLeast(0)).mapNotNull { encodeUriToPostImageDataUrl(context, it, 720) }
                }
                images = (images + enc).take(4)
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Đăng bài lên ${page.name}", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    placeholder = { Text("Bạn muốn chia sẻ điều gì trên Trang?") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth()
                )
                if (images.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(images.indices.toList()) { idx ->
                            Box(modifier = Modifier.size(84.dp)) {
                                Base64ImageView(imageData = images[idx], contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(8.dp)))
                                IconButton(
                                    onClick = { images = images.toMutableList().also { it.removeAt(idx) } },
                                    modifier = Modifier.align(Alignment.TopEnd).size(22.dp).background(Color.Black.copy(alpha = 0.6f), CircleShape)
                                ) { Icon(Icons.Default.Close, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp)) }
                            }
                        }
                    }
                }
                OutlinedButton(
                    enabled = images.size < 4,
                    onClick = { picker.launch("image/*") },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, tint = EmeraldPrimary)
                    Spacer(Modifier.width(6.dp))
                    Text("Thêm ảnh (${images.size}/4)", color = EmeraldPrimary, fontWeight = FontWeight.Bold)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isSaving && (content.isNotBlank() || images.isNotEmpty()),
                onClick = {
                    isSaving = true
                    scope.launch {
                        FanpageRepository.createPagePost(
                            page = page,
                            authorId = currentUser.id,
                            content = content,
                            imageUrl = images.firstOrNull().orEmpty(),
                            extraImages = if (images.size > 1) images.drop(1) else emptyList()
                        ).onSuccess {
                            isSaving = false
                            onPublished()
                        }.onFailure {
                            isSaving = false
                            Toast.makeText(context, it.message ?: "Lỗi đăng bài", Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = FacebookBlue)
            ) { Text(if (isSaving) "Đang đăng..." else "Đăng bài", fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Hủy") } }
    )
}

// =============================================================================
// 5. TRÌNH TẠO & QUẢN LÝ QUẢNG CÁO TRANG (FACEBOOK ADS MANAGER)
// =============================================================================

@Composable
private fun CreatePageAdDialog(
    page: FanpageItem,
    currentUser: UserAccount,
    initialObjective: String,
    boostPost: FanpagePostItem?,
    onDismiss: () -> Unit,
    onCreated: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val wallet by remember(currentUser.id) { WalletRepository.observeWallet(currentUser.id) }
        .collectAsState(initial = UserWallet(userId = currentUser.id))
    val isMoneyRestricted = wallet.isMoneyRestricted()

    var objective by remember { mutableStateOf(initialObjective) }
    var headline by remember { mutableStateOf(boostPost?.pageName?.let { "Khám phá $it ngay hôm nay!" } ?: "Ghé thăm ${page.name}") }
    var bodyText by remember { mutableStateOf(boostPost?.content?.ifBlank { page.bio } ?: page.bio.ifBlank { "Theo dõi ${page.name} để không bỏ lỡ nội dung nổi bật nhất!" }) }
    var imageUrl by remember { mutableStateOf(boostPost?.imageUrl?.ifBlank { page.coverUrl } ?: page.coverUrl) }
    var ctaLabel by remember {
        mutableStateOf(
            when (initialObjective) {
                "MESSAGES" -> "Nhắn tin ngay"
                "PAGE_FOLLOWERS" -> "Theo dõi Trang"
                else -> "Truy cập Trang"
            }
        )
    }
    var targetLocation by remember { mutableStateOf("Việt Nam") }
    var targetAge by remember { mutableStateOf("18 - 65+") }
    var targetGender by remember { mutableStateOf("Tất cả") }
    var dailyBudget by remember { mutableIntStateOf(50_000) }
    var durationDays by remember { mutableIntStateOf(5) }
    var useInstallment by remember { mutableStateOf(false) }
    var installmentMonths by remember { mutableIntStateOf(1) }
    var adVoucherPreview by remember { mutableStateOf<VoucherDiscountPreview?>(null) }
    var isLaunching by remember { mutableStateOf(false) }

    val adImgPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val enc = withContext(Dispatchers.IO) { encodeUriToPostImageDataUrl(context, uri, 720) }
                if (enc != null) imageUrl = enc
            }
        }
    }

    val minReach = (dailyBudget / 45).coerceAtLeast(350)
    val maxReach = (dailyBudget / 18).coerceAtLeast(1100)
    val baseTotalCost = dailyBudget.toLong() * durationDays.toLong()
    val effectiveCost = adVoucherPreview?.finalAmountVnd ?: baseTotalCost
    val installmentQuote = remember(effectiveCost, installmentMonths) {
        WalletRepository.calculateInstallmentQuote(effectiveCost, installmentMonths)
    }
    val dueDateFmt = remember { SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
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
                        .padding(horizontal = 8.dp, vertical = 8.dp)
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Đóng", modifier = Modifier.size(30.dp))
                    }
                    Icon(Icons.Default.Campaign, contentDescription = null, tint = FacebookBlue, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Tạo quảng cáo Trang", fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
                        Text(page.name, fontSize = 12.sp, color = Color(0xFF65676B))
                    }
                }
                HorizontalDivider()

                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp)
                ) {
                    if (isMoneyRestricted) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = DangerRed.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, DangerRed.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.Top) {
                                Icon(Icons.Default.Warning, contentDescription = null, tint = DangerRed, modifier = Modifier.size(22.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Tài khoản đang bị tạm thời hạn chế tạo quảng cáo do trễ hạn thanh toán trả góp quá 1 ngày. Vui lòng vào Menu (≡) → Đơn hàng và thanh toán để trả đủ ${WalletRepository.formatVnd(wallet.debtVnd)}.",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = DangerRed
                                )
                            }
                        }
                    }

                    // 1. Mục tiêu
                    Text("1. Mục tiêu quảng cáo", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                    val objectives = listOf(
                        "PAGE_VISITS" to "Thu hút truy cập Trang",
                        "POST_ENGAGEMENT" to "Tăng tương tác bài viết",
                        "MESSAGES" to "Nhận thêm tin nhắn",
                        "PAGE_FOLLOWERS" to "Tăng người theo dõi"
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(objectives) { (code, lbl) ->
                            FilterChip(
                                selected = objective == code,
                                onClick = {
                                    objective = code
                                    ctaLabel = when (code) {
                                        "MESSAGES" -> "Nhắn tin ngay"
                                        "PAGE_FOLLOWERS" -> "Theo dõi Trang"
                                        else -> "Truy cập Trang"
                                    }
                                },
                                label = { Text(lbl, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
                            )
                        }
                    }

                    // 2. Nội dung & Ảnh quảng cáo
                    Text("2. Nội dung quảng cáo", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                    OutlinedTextField(
                        value = headline,
                        onValueChange = { headline = it },
                        label = { Text("Tiêu đề nổi bật") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = bodyText,
                        onValueChange = { bodyText = it },
                        label = { Text("Văn bản chính của quảng cáo") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(onClick = { adImgPicker.launch("image/*") }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, tint = FacebookBlue)
                        Spacer(Modifier.width(6.dp))
                        Text(if (imageUrl.isBlank()) "Chọn ảnh quảng cáo" else "Đổi ảnh quảng cáo", color = FacebookBlue, fontWeight = FontWeight.Bold)
                    }

                    // Nút CTA
                    Text("Nút kêu gọi hành động (CTA)", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf("Truy cập Trang", "Tìm hiểu thêm", "Nhắn tin ngay", "Theo dõi Trang")) { cta ->
                            FilterChip(
                                selected = ctaLabel == cta,
                                onClick = { ctaLabel = cta },
                                label = { Text(cta, fontSize = 12.sp) }
                            )
                        }
                    }

                    // 3. Đối tượng mục tiêu
                    Text("3. Đối tượng mục tiêu", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = targetLocation,
                            onValueChange = { targetLocation = it },
                            label = { Text("Vị trí") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = targetAge,
                            onValueChange = { targetAge = it },
                            label = { Text("Độ tuổi") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Tất cả", "Nam", "Nữ").forEach { g ->
                            FilterChip(selected = targetGender == g, onClick = { targetGender = g }, label = { Text(g, fontSize = 12.sp) })
                        }
                    }

                    // 4. Ngân sách & Thanh toán
                    Text("4. Ngân sách & Thanh toán", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                Text("Ngân sách mỗi ngày", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                Text(formatVndDot(dailyBudget), fontWeight = FontWeight.ExtraBold, color = FacebookBlue, fontSize = 14.sp)
                            }
                            Slider(
                                value = dailyBudget.toFloat(),
                                onValueChange = { dailyBudget = (it.toInt() / 10_000) * 10_000 },
                                valueRange = 20_000f..500_000f
                            )
                            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                Text("Thời lượng chạy", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                Text("$durationDays ngày", fontWeight = FontWeight.ExtraBold, color = IndigoPrimary, fontSize = 14.sp)
                            }
                            Slider(
                                value = durationDays.toFloat(),
                                onValueChange = { durationDays = it.toInt().coerceIn(1, 30) },
                                valueRange = 1f..30f
                            )
                            HorizontalDivider()
                            Text(
                                text = "📊 Ước tính tiếp cận: $minReach - $maxReach người / ngày",
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.5.sp,
                                color = EmeraldPrimary
                            )

                            CheckoutVoucherBox(
                                userId = currentUser.id,
                                originalAmountVnd = baseTotalCost,
                                appliedPreview = adVoucherPreview,
                                onAppliedChanged = { adVoucherPreview = it }
                            )

                            if (adVoucherPreview != null) {
                                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                    Text("Chi phí gốc:", fontSize = 12.sp, color = Color(0xFF65676B))
                                    Text(WalletRepository.formatVnd(baseTotalCost), fontSize = 12.sp, color = Color(0xFF65676B))
                                }
                            }
                            Row(
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Tiền cần thanh toán:", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                Text(
                                    WalletRepository.formatVnd(effectiveCost),
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 15.sp,
                                    color = FacebookBlue
                                )
                            }
                            Row(
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Số dư ví hiện tại:", fontSize = 12.sp, color = Color(0xFF65676B))
                                Text(
                                    WalletRepository.formatVnd(wallet.balanceVnd),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.5.sp,
                                    color = if (wallet.balanceVnd >= effectiveCost) EmeraldPrimary else DangerRed
                                )
                            }
                            if (wallet.debtVnd > 0L) {
                                Text(
                                    text = "Dư nợ trả góp hiện tại: ${WalletRepository.formatVnd(wallet.debtVnd)}",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = AmberAccent
                                )
                            }

                            HorizontalDivider()
                            Text("Phương thức thanh toán:", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                FilterChip(
                                    selected = !useInstallment,
                                    onClick = { useInstallment = false },
                                    label = { Text("Trừ trực tiếp ví", fontWeight = FontWeight.Bold, fontSize = 12.sp) },
                                    modifier = Modifier.weight(1f)
                                )
                                FilterChip(
                                    selected = useInstallment,
                                    onClick = { useInstallment = true },
                                    label = { Text("Ghi nợ trả góp", fontWeight = FontWeight.Bold, fontSize = 12.sp) },
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            if (useInstallment) {
                                Text("Chọn kỳ hạn trả góp (theo tháng + lãi suất):", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    items(WalletRepository.INSTALLMENT_MONTH_OPTIONS) { months ->
                                        val rateStr = WalletRepository.formatInterestRate(WalletRepository.interestRatePercentForMonths(months))
                                        FilterChip(
                                            selected = installmentMonths == months,
                                            onClick = { installmentMonths = months },
                                            label = { Text("${months}T ($rateStr)", fontSize = 11.5.sp, fontWeight = FontWeight.Bold) }
                                        )
                                    }
                                }
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = AmberAccent.copy(alpha = 0.14f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        val rateStr = WalletRepository.formatInterestRate(installmentQuote.interestRatePercent)
                                        Text(
                                            text = "Kỳ hạn ${installmentQuote.months} tháng • Lãi suất $rateStr (+${WalletRepository.formatVnd(installmentQuote.interestVnd)})",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF92400E)
                                        )
                                        Text(
                                            text = "• Tổng phải trả: ${WalletRepository.formatVnd(installmentQuote.totalWithInterestVnd)} (~${WalletRepository.formatVnd(installmentQuote.monthlyPaymentVnd)}/tháng)",
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color(0xFF92400E)
                                        )
                                        Text(
                                            text = "• Hạn trả kỳ đầu: ${dueDateFmt.format(Date(installmentQuote.firstDueAt))} (mỗi tháng tính từ ngày trả góp, không quá 30 ngày). Trễ hạn quá 1 ngày sẽ tạm thời hạn chế các tính năng liên quan đến tiền.",
                                            fontSize = 11.sp,
                                            color = Color(0xFF92400E)
                                        )
                                    }
                                }
                            } else if (wallet.balanceVnd < effectiveCost) {
                                Text(
                                    text = "Số dư ví chưa đủ. Bạn có thể chọn \"Ghi nợ trả góp\" hoặc liên hệ Zalo Admin trong mục Đơn hàng và thanh toán để nạp thêm!",
                                    fontSize = 11.5.sp,
                                    color = DangerRed
                                )
                            }
                        }
                    }

                    // 5. Xem trước quảng cáo
                    Text("5. Xem trước trên Bảng tin", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                    SponsoredFeedAdCard(
                        ad = FanpageAdCampaign(
                            id = "preview",
                            pageId = page.id,
                            pageName = page.name,
                            pageAvatar = page.avatarUrl,
                            objective = objective,
                            headline = headline.ifBlank { page.name },
                            bodyText = bodyText,
                            imageUrl = imageUrl,
                            ctaLabel = ctaLabel
                        ),
                        isPreview = true,
                        onOpenPage = {},
                        onClickCta = {}
                    )
                }

                Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 4.dp) {
                    Button(
                        enabled = !isMoneyRestricted && !isLaunching && (headline.isNotBlank() || bodyText.isNotBlank()),
                        onClick = {
                            isLaunching = true
                            scope.launch {
                                val chargeRes = WalletRepository.chargePageAdCampaign(
                                    user = currentUser,
                                    page = page,
                                    totalCostVnd = baseTotalCost,
                                    useInstallment = useInstallment,
                                    installmentMonths = installmentMonths,
                                    voucherCode = adVoucherPreview?.voucher?.code.orEmpty()
                                )
                                if (chargeRes.isFailure) {
                                    isLaunching = false
                                    Toast.makeText(
                                        context,
                                        chargeRes.exceptionOrNull()?.message ?: "Không thể thanh toán quảng cáo",
                                        Toast.LENGTH_LONG
                                    ).show()
                                    return@launch
                                }

                                FanpageRepository.createPageAd(
                                    page = page,
                                    creatorId = currentUser.id,
                                    objective = objective,
                                    headline = headline,
                                    bodyText = bodyText,
                                    imageUrl = imageUrl,
                                    ctaLabel = ctaLabel,
                                    targetLocation = targetLocation,
                                    targetAgeRange = targetAge,
                                    targetGender = targetGender,
                                    dailyBudgetVnd = dailyBudget,
                                    durationDays = durationDays,
                                    boostedPostId = boostPost?.id.orEmpty()
                                ).onSuccess {
                                    isLaunching = false
                                    Toast.makeText(
                                        context,
                                        if (useInstallment && effectiveCost > 0L) {
                                            "Đã ghi nợ ${WalletRepository.formatVnd(installmentQuote.totalWithInterestVnd)} (${installmentQuote.months} tháng) & khởi chạy quảng cáo!"
                                        } else {
                                            "Đã trừ ${WalletRepository.formatVnd(effectiveCost)} & khởi chạy quảng cáo!"
                                        },
                                        Toast.LENGTH_LONG
                                    ).show()
                                    onCreated()
                                }.onFailure { err ->
                                    isLaunching = false
                                    Toast.makeText(context, err.message ?: "Lỗi tạo quảng cáo", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = if (useInstallment) IndigoPrimary else FacebookBlue),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                            .height(44.dp)
                    ) {
                        Icon(Icons.Default.Campaign, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = when {
                                isLaunching -> "Đang xử lý thanh toán..."
                                useInstallment && effectiveCost > 0L -> "Ghi nợ ${WalletRepository.formatVnd(installmentQuote.totalWithInterestVnd)} (${installmentQuote.months}T)"
                                else -> "Trừ ${WalletRepository.formatVnd(effectiveCost)} & Quảng cáo ngay"
                            },
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 14.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PageAdsManagerDialog(
    page: FanpageItem,
    ads: List<FanpageAdCampaign>,
    onCreateNewAd: () -> Unit,
    onTogglePause: (FanpageAdCampaign) -> Unit,
    onDeleteAd: (FanpageAdCampaign) -> Unit,
    onDismiss: () -> Unit
) {
    val totalImpressions = ads.sumOf { it.impressions }
    val totalClicks = ads.sumOf { it.clicks }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.BarChart, contentDescription = null, tint = FacebookBlue)
                Spacer(Modifier.width(8.dp))
                Text("Trình quản lý QC · ${page.name}", fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Surface(shape = RoundedCornerShape(10.dp), color = FacebookBlue.copy(alpha = 0.12f), modifier = Modifier.weight(1f)) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text("Lượt tiếp cận", fontSize = 11.sp, color = Color(0xFF65676B))
                            Text("$totalImpressions", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = FacebookBlue)
                        }
                    }
                    Surface(shape = RoundedCornerShape(10.dp), color = EmeraldPrimary.copy(alpha = 0.12f), modifier = Modifier.weight(1f)) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text("Lượt nhấp (CTA)", fontSize = 11.sp, color = Color(0xFF65676B))
                            Text("$totalClicks", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = EmeraldPrimary)
                        }
                    }
                }

                if (ads.isEmpty()) {
                    Text("Chưa có chiến dịch quảng cáo nào cho Trang này.", fontSize = 13.sp, color = Color(0xFF65676B))
                } else {
                    ads.forEach { ad ->
                        val isActive = ad.status == "ACTIVE"
                        val ctr = if (ad.impressions > 0) (ad.clicks * 100.0 / ad.impressions) else 0.0
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                    Text(ad.headline.ifBlank { objectiveLabel(ad.objective) }, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.weight(1f))
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = if (isActive) EmeraldPrimary.copy(alpha = 0.16f) else AmberAccent.copy(alpha = 0.18f)
                                    ) {
                                        Text(
                                            text = if (isActive) "Đang chạy" else "Tạm dừng",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isActive) EmeraldPrimary else AmberAccent,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Text(
                                    "${objectiveLabel(ad.objective)} · ${formatVndDot(ad.dailyBudgetVnd)}/ngày (${ad.durationDays} ngày)",
                                    fontSize = 11.sp,
                                    color = Color(0xFF65676B)
                                )
                                Text(
                                    text = String.format(Locale.US, "Hiển thị: %d · Nhấp: %d · CTR: %.1f%%", ad.impressions, ad.clicks, ctr),
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = FacebookBlue
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = { onTogglePause(ad) },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                        modifier = Modifier.height(30.dp)
                                    ) {
                                        Text(if (isActive) "Tạm dừng" else "Chạy tiếp", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                    TextButton(
                                        onClick = { onDeleteAd(ad) },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                        modifier = Modifier.height(30.dp)
                                    ) {
                                        Text("Xóa", fontSize = 11.sp, color = DangerRed, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onCreateNewAd, colors = ButtonDefaults.buttonColors(containerColor = FacebookBlue)) {
                Text("+ Tạo quảng cáo", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Đóng") } }
    )
}

// =============================================================================
// 6. THẺ QUẢNG CÁO "ĐƯỢC TÀI TRỢ" HIỂN THỊ TRÊN BẢNG TIN CHÍNH
// =============================================================================

@Composable
fun SponsoredFeedAdCard(
    ad: FanpageAdCampaign,
    isPreview: Boolean = false,
    onOpenPage: () -> Unit,
    onClickCta: () -> Unit,
    modifier: Modifier = Modifier
) {
    LaunchedEffect(ad.id, isPreview) {
        if (!isPreview && ad.id.isNotBlank()) {
            FanpageRepository.recordAdImpression(ad.id)
        }
    }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = !isPreview) { onOpenPage() }
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                UserAvatarView(avatarData = ad.pageAvatar, size = 40.dp, emojiFontSize = 18.sp)
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = ad.pageName,
                        fontWeight = FontWeight.ExtraBold,
                        fontStyle = FontStyle.Italic,
                        fontSize = 15.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Được tài trợ · ", fontSize = 12.sp, color = Color(0xFF65676B), fontWeight = FontWeight.Medium)
                        Icon(Icons.Default.Public, contentDescription = null, tint = Color(0xFF65676B), modifier = Modifier.size(13.dp))
                    }
                }
                Icon(Icons.Default.Campaign, contentDescription = null, tint = FacebookBlue, modifier = Modifier.size(20.dp))
            }

            if (ad.bodyText.isNotBlank()) {
                Text(
                    text = ad.bodyText,
                    fontSize = 14.5.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                )
            }

            if (ad.imageUrl.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Base64ImageView(
                    imageData = ad.imageUrl,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 180.dp, max = 260.dp)
                        .clickable(enabled = !isPreview) { onClickCta() }
                )
            }

            // Thanh CTA phía dưới ảnh quảng cáo chuẩn Facebook
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = ad.pageName.uppercase(),
                            fontSize = 10.sp,
                            color = Color(0xFF65676B),
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = ad.headline.ifBlank { ad.pageName },
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = onClickCta,
                        colors = ButtonDefaults.buttonColors(containerColor = FacebookBlue),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Text(ad.ctaLabel, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
