package com.calendar.io.ui.components

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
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
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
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
import com.calendar.io.ui.theme.FacebookBlue
import com.calendar.io.ui.theme.FacebookDividerDark
import com.calendar.io.ui.theme.FacebookDividerLight
import com.calendar.io.ui.theme.ThemeModeManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class GroupPillFilter(val label: String) {
    ALL("Tất cả"),
    YOU("Bạn"),
    PHOTOS("Ảnh"),
    EVENTS("Sự kiện"),
    FILES("File"),
    ALBUM("Album")
}

private fun formatMemberCountDot(count: Int): String {
    val symbols = DecimalFormatSymbols(Locale.US).apply { groupingSeparator = '.' }
    return DecimalFormat("#,###", symbols).format(count.coerceAtLeast(0))
}

private fun formatGroupRelativeTime(timestamp: Long): String {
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
        else -> SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).format(Date(timestamp))
    }
}

@Composable
fun CommunityGroupsDialog(
    currentUser: UserAccount,
    verifiedMap: Map<String, UserSocialMeta>,
    onOpenProfile: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val storage = remember { AppStorage(context) }
    val isDark = ThemeModeManager.isDarkTheme.value
    val gapColor = if (isDark) FacebookDividerDark else FacebookDividerLight

    val groups by remember { SocialRepository.observeCommunityGroups() }.collectAsState(initial = emptyList())
    val allUsers by storage.observeAllUsers().collectAsState(initial = emptyList())

    var selectedGroup by remember { mutableStateOf<CommunityGroup?>(null) }
    var showCreateGroup by remember { mutableStateOf(false) }
    var groupSearch by remember { mutableStateOf("") }

    val filteredGroups = remember(groups, groupSearch) {
        val q = groupSearch.trim()
        if (q.isBlank()) groups
        else groups.filter {
            it.name.contains(q, ignoreCase = true) ||
                it.description.contains(q, ignoreCase = true)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Surface(
            color = MaterialTheme.colorScheme.background,
            modifier = Modifier.fillMaxSize()
        ) {
            val activeGroup = groups.find { it.id == selectedGroup?.id } ?: selectedGroup
            if (activeGroup != null) {
                FacebookStyleGroupDetailPage(
                    group = activeGroup,
                    currentUser = currentUser,
                    storage = storage,
                    allUsers = allUsers,
                    verifiedMap = verifiedMap,
                    onBack = { selectedGroup = null },
                    onOpenProfile = { uid ->
                        onDismiss()
                        onOpenProfile(uid)
                    }
                )
            } else {
                // Trang danh sách Hội nhóm kiểu Facebook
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
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                contentDescription = "Quay lại",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                        Text(
                            text = "Nhóm",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 22.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        FilledTonalButton(
                            onClick = { showCreateGroup = true },
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = FacebookBlue,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Tạo nhóm", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    }

                    OutlinedTextField(
                        value = groupSearch,
                        onValueChange = { groupSearch = it },
                        placeholder = { Text("Tìm kiếm hội nhóm...", fontSize = 14.sp) },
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
                        if (filteredGroups.isEmpty()) {
                            item {
                                Surface(
                                    color = MaterialTheme.colorScheme.surface,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier.padding(32.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Groups,
                                            contentDescription = null,
                                            tint = Color(0xFF94A3B8),
                                            modifier = Modifier.size(44.dp)
                                        )
                                        Spacer(Modifier.height(8.dp))
                                        Text(
                                            text = "Chưa có hội nhóm nào",
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF65676B)
                                        )
                                        Text(
                                            text = "Bấm \"Tạo nhóm\" ở góc phải để mở cộng đồng đầu tiên!",
                                            fontSize = 12.sp,
                                            color = Color(0xFF94A3B8)
                                        )
                                    }
                                }
                            }
                        } else {
                            items(filteredGroups, key = { it.id }) { grp ->
                                val joined = grp.memberIds.contains(currentUser.id)
                                Surface(
                                    color = MaterialTheme.colorScheme.surface,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { selectedGroup = grp }
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .size(54.dp)
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(
                                                    Brush.linearGradient(
                                                        listOf(Color(0xFF0F172A), Color(0xFF1E3A8A))
                                                    )
                                                )
                                        ) {
                                            if (grp.coverUrl.isNotBlank()) {
                                                Base64ImageView(
                                                    imageData = grp.coverUrl,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            } else {
                                                Text(grp.iconEmoji, fontSize = 24.sp)
                                            }
                                        }
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "${grp.name} ${grp.iconEmoji}",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 15.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${if (grp.privacy == "PRIVATE") "Nhóm Riêng tư" else "Nhóm Công khai"} • ${formatMemberCountDot(grp.memberIds.size)} thành viên",
                                                fontSize = 12.sp,
                                                color = Color(0xFF65676B)
                                            )
                                            if (grp.creatorName.isNotBlank()) {
                                                Text(
                                                    text = "Nhóm của ${grp.creatorName}",
                                                    fontSize = 11.sp,
                                                    color = Color(0xFF65676B)
                                                )
                                            }
                                        }
                                        Spacer(Modifier.width(8.dp))
                                        val isPrivateNonAdmin = !joined && grp.privacy == "PRIVATE" && grp.creatorId != currentUser.id && currentUser.role != UserRole.ADMIN
                                        Button(
                                            onClick = {
                                                scope.launch {
                                                    if (isPrivateNonAdmin) {
                                                        V7FeaturesRepository.requestJoinPrivateGroup(grp.id, currentUser)
                                                            .onSuccess {
                                                                Toast.makeText(context, "Đã gửi yêu cầu tham gia ${grp.name}!", Toast.LENGTH_SHORT).show()
                                                            }
                                                            .onFailure {
                                                                Toast.makeText(context, it.message ?: "Lỗi gửi yêu cầu", Toast.LENGTH_SHORT).show()
                                                            }
                                                    } else {
                                                        SocialRepository.toggleJoinCommunityGroup(grp.id, currentUser.id, joined)
                                                        Toast.makeText(
                                                            context,
                                                            if (joined) "Đã rời nhóm" else "Đã tham gia ${grp.name}",
                                                            Toast.LENGTH_SHORT
                                                        ).show()
                                                    }
                                                }
                                            },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = if (joined) Color(0xFFE4E6EB) else FacebookBlue,
                                                contentColor = if (joined) Color(0xFF050505) else Color.White
                                            ),
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                            modifier = Modifier.height(34.dp)
                                        ) {
                                            Text(
                                                text = when {
                                                    joined -> "Đã vào"
                                                    isPrivateNonAdmin -> "Yêu cầu"
                                                    else -> "Tham gia"
                                                },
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

    if (showCreateGroup) {
        CreateCommunityGroupDialog(
            currentUser = currentUser,
            onDismiss = { showCreateGroup = false },
            onCreated = {
                showCreateGroup = false
                Toast.makeText(context, "Đã tạo hội nhóm thành công!", Toast.LENGTH_SHORT).show()
            }
        )
    }
}

@Composable
private fun CreateCommunityGroupDialog(
    currentUser: UserAccount,
    onDismiss: () -> Unit,
    onCreated: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var name by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    var emoji by remember { mutableStateOf("🇻🇳") }
    var privacy by remember { mutableStateOf("PUBLIC") }
    var coverBase64 by remember { mutableStateOf("") }
    var isCreating by remember { mutableStateOf(false) }

    val icons = listOf("🇻🇳", "🌐", "📱", "🎮", "📚", "📸", "🎵")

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
        title = { Text("Tạo nhóm mới", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(110.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Brush.linearGradient(listOf(Color(0xFF0A1931), Color(0xFF1E3A8A))))
                        .clickable { coverPicker.launch("image/*") }
                ) {
                    if (coverBase64.isNotBlank()) {
                        Base64ImageView(
                            imageData = coverBase64,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, tint = Color.White)
                            Spacer(Modifier.height(4.dp))
                            Text("Bấm để chọn ảnh bìa nhóm", color = Color.White, fontSize = 12.sp)
                        }
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Tên nhóm (VD: Xiaomi HyperOS Việt Nam)") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = desc,
                    onValueChange = { desc = it },
                    label = { Text("Giới thiệu nhóm") },
                    maxLines = 3,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = privacy == "PUBLIC",
                        onClick = { privacy = "PUBLIC" },
                        leadingIcon = { Icon(Icons.Default.Public, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Công khai", fontSize = 12.sp) }
                    )
                    FilterChip(
                        selected = privacy == "PRIVATE",
                        onClick = { privacy = "PRIVATE" },
                        leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Riêng tư", fontSize = 12.sp) }
                    )
                }

                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(icons) { ic ->
                        Surface(
                            shape = CircleShape,
                            color = if (emoji == ic) FacebookBlue.copy(alpha = 0.2f) else Color(0xFFF1F5F9),
                            modifier = Modifier
                                .size(36.dp)
                                .clickable { emoji = ic }
                        ) {
                            Box(contentAlignment = Alignment.Center) { Text(ic, fontSize = 18.sp) }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isCreating && name.isNotBlank(),
                onClick = {
                    isCreating = true
                    scope.launch {
                        SocialRepository.createCommunityGroup(
                            name = name,
                            description = desc,
                            iconEmoji = emoji,
                            creatorId = currentUser.id,
                            creatorName = currentUser.displayName.ifBlank { "Quản trị viên" },
                            coverUrl = coverBase64,
                            privacy = privacy
                        ).onSuccess {
                            isCreating = false
                            onCreated()
                        }.onFailure { err ->
                            isCreating = false
                            Toast.makeText(context, err.message ?: "Lỗi tạo nhóm", Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = FacebookBlue)
            ) {
                Text(if (isCreating) "Đang tạo..." else "Tạo nhóm", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Hủy") }
        }
    )
}

// =============================================================================
// TRANG CHI TIẾT NHÓM KIỂU FACEBOOK (CHUẨN THEO ẢNH MẪU)
// =============================================================================

@Composable
private fun FacebookStyleGroupDetailPage(
    group: CommunityGroup,
    currentUser: UserAccount,
    storage: AppStorage,
    allUsers: List<UserAccount>,
    verifiedMap: Map<String, UserSocialMeta>,
    onBack: () -> Unit,
    onOpenProfile: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isDark = ThemeModeManager.isDarkTheme.value
    val surfaceColor = MaterialTheme.colorScheme.surface
    val gapColor = if (isDark) FacebookDividerDark else FacebookDividerLight
    val pillBgColor = if (isDark) Color(0xFF3A3B3C) else Color(0xFFE4E6EB)

    val posts by remember(group.id) {
        SocialRepository.observeCommunityGroupPosts(group.id)
    }.collectAsState(initial = emptyList())

    val groupMeta by remember(group.id) {
        V7FeaturesRepository.observeGroupMeta(group.id)
    }.collectAsState(initial = CommunityGroupMeta(groupId = group.id))
    val joinRequests by remember(group.id) {
        V7FeaturesRepository.observeGroupJoinRequests(group.id)
    }.collectAsState(initial = emptyList())

    val joined = group.memberIds.contains(currentUser.id)
    val isGroupCreatorOrSystemAdmin = group.creatorId == currentUser.id || currentUser.role == UserRole.ADMIN
    val canManageGroup = isGroupCreatorOrSystemAdmin || groupMeta.adminIds.contains(currentUser.id)
    val hasPendingJoinReq = joinRequests.any { it.userId == currentUser.id }

    var activePill by remember(group.id) { mutableStateOf(GroupPillFilter.ALL) }
    var sortMostRelevant by remember { mutableStateOf(true) }
    var showSearchField by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    var showTopMoreMenu by remember { mutableStateOf(false) }
    var showJoinedMenu by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showCreatePostDialog by remember { mutableStateOf(false) }
    var showInviteDialog by remember { mutableStateOf(false) }
    var showMembersDialog by remember { mutableStateOf(false) }
    var showGroupInfoDialog by remember { mutableStateOf(false) }
    var showJoinRequestsDialog by remember { mutableStateOf(false) }
    var showEditGroupDialog by remember { mutableStateOf(false) }
    var showDeleteGroupConfirm by remember { mutableStateOf(false) }
    var activeCommentPost by remember { mutableStateOf<CommunityGroupPost?>(null) }
    var reportingPost by remember { mutableStateOf<CommunityGroupPost?>(null) }
    var viewerImages by remember { mutableStateOf<Pair<List<String>, Int>?>(null) }

    val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null && canManageGroup) {
            scope.launch {
                val enc = withContext(Dispatchers.IO) { encodeUriToPostImageDataUrl(context, uri, 960) }
                if (enc != null) {
                    SocialRepository.updateCommunityGroupCover(group.id, enc)
                        .onSuccess { Toast.makeText(context, "Đã cập nhật ảnh bìa nhóm!", Toast.LENGTH_SHORT).show() }
                        .onFailure { Toast.makeText(context, it.message ?: "Lỗi đổi ảnh bìa", Toast.LENGTH_SHORT).show() }
                }
            }
        }
    }

    val allGroupAlbumImages = remember(posts) {
        posts.flatMap { p ->
            buildList {
                if (p.imageUrl.isNotBlank()) add(p.imageUrl)
                p.extraImages.forEach { if (it.isNotBlank()) add(it) }
            }
        }
    }

    val filteredPosts = remember(posts, activePill, searchQuery, sortMostRelevant, currentUser.id, groupMeta.pinnedPostId) {
        val q = searchQuery.trim()
        val base = posts.filter { post ->
            val matchesPill = when (activePill) {
                GroupPillFilter.ALL, GroupPillFilter.ALBUM -> true
                GroupPillFilter.YOU -> post.authorId == currentUser.id
                GroupPillFilter.PHOTOS -> post.imageUrl.isNotBlank() || post.extraImages.isNotEmpty()
                GroupPillFilter.EVENTS ->
                    post.content.contains("sự kiện", ignoreCase = true) ||
                        post.content.contains("#sukien", ignoreCase = true) ||
                        post.content.contains("thông báo", ignoreCase = true)
                GroupPillFilter.FILES ->
                    post.content.contains("http", ignoreCase = true) ||
                        post.content.contains(".apk", ignoreCase = true) ||
                        post.content.contains(".zip", ignoreCase = true) ||
                        post.content.contains("file", ignoreCase = true)
            }
            if (!matchesPill) return@filter false
            if (q.isBlank()) true
            else post.content.contains(q, ignoreCase = true) || post.authorName.contains(q, ignoreCase = true)
        }
        val pinnedId = groupMeta.pinnedPostId
        if (sortMostRelevant) {
            base.sortedWith(
                compareByDescending<CommunityGroupPost> { if (pinnedId.isNotBlank() && it.id == pinnedId) 1 else 0 }
                    .thenByDescending { it.likedBy.size * 2 + it.commentCount * 3 }
                    .thenByDescending { it.timestamp }
            )
        } else {
            base.sortedWith(
                compareByDescending<CommunityGroupPost> { if (pinnedId.isNotBlank() && it.id == pinnedId) 1 else 0 }
                    .thenByDescending { it.timestamp }
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(gapColor)
            .navigationBarsPadding()
    ) {
        // 1. Thanh điều hướng trên cùng: [<] ... [🔍] [(•••)]
        Surface(
            color = surfaceColor,
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                ) {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = "Quay lại",
                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                            modifier = Modifier.size(32.dp)
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                showSearchField = !showSearchField
                                if (!showSearchField) searchQuery = ""
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = "Tìm trong nhóm",
                                tint = if (showSearchField) FacebookBlue else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.82f),
                                modifier = Modifier.size(27.dp)
                            )
                        }

                        Box {
                            IconButton(onClick = { showTopMoreMenu = true }) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(26.dp)
                                        .border(
                                            width = 1.6.dp,
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f),
                                            shape = CircleShape
                                        )
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.MoreHoriz,
                                        contentDescription = "Tùy chọn nhóm",
                                        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.82f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            DropdownMenu(
                                expanded = showTopMoreMenu,
                                onDismissRequest = { showTopMoreMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Giới thiệu nhóm") },
                                    leadingIcon = { Icon(Icons.Default.Info, contentDescription = null) },
                                    onClick = {
                                        showTopMoreMenu = false
                                        showGroupInfoDialog = true
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Danh sách thành viên (${group.memberIds.size})") },
                                    leadingIcon = { Icon(Icons.Default.Groups, contentDescription = null) },
                                    onClick = {
                                        showTopMoreMenu = false
                                        showMembersDialog = true
                                    }
                                )
                                if (canManageGroup) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                "Duyệt yêu cầu tham gia (${joinRequests.size})",
                                                fontWeight = if (joinRequests.isNotEmpty()) FontWeight.Bold else FontWeight.Normal,
                                                color = if (joinRequests.isNotEmpty()) FacebookBlue else MaterialTheme.colorScheme.onSurface
                                            )
                                        },
                                        leadingIcon = { Icon(Icons.Default.HowToReg, contentDescription = null, tint = FacebookBlue) },
                                        onClick = {
                                            showTopMoreMenu = false
                                            showJoinRequestsDialog = true
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Chỉnh sửa thông tin nhóm") },
                                        leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null, tint = FacebookBlue) },
                                        onClick = {
                                            showTopMoreMenu = false
                                            showEditGroupDialog = true
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Đổi ảnh bìa nhóm") },
                                        leadingIcon = { Icon(Icons.Default.PhotoCamera, contentDescription = null, tint = FacebookBlue) },
                                        onClick = {
                                            showTopMoreMenu = false
                                            coverPicker.launch("image/*")
                                        }
                                    )
                                }
                                if (isGroupCreatorOrSystemAdmin) {
                                    DropdownMenuItem(
                                        text = { Text("Xóa nhóm", color = DangerRed, fontWeight = FontWeight.Bold) },
                                        leadingIcon = { Icon(Icons.Default.DeleteForever, contentDescription = null, tint = DangerRed) },
                                        onClick = {
                                            showTopMoreMenu = false
                                            showDeleteGroupConfirm = true
                                        }
                                    )
                                }
                                val needPrivateApproval = !joined && group.privacy == "PRIVATE" && !canManageGroup
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = when {
                                                joined -> "Rời khỏi nhóm"
                                                needPrivateApproval && hasPendingJoinReq -> "Đã gửi yêu cầu tham gia"
                                                needPrivateApproval -> "Yêu cầu tham gia nhóm"
                                                else -> "Tham gia nhóm"
                                            },
                                            color = if (joined) DangerRed else FacebookBlue,
                                            fontWeight = FontWeight.Bold
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = if (joined) Icons.Default.ExitToApp else Icons.Default.GroupAdd,
                                            contentDescription = null,
                                            tint = if (joined) DangerRed else FacebookBlue
                                        )
                                    },
                                    onClick = {
                                        showTopMoreMenu = false
                                        scope.launch {
                                            if (needPrivateApproval) {
                                                if (!hasPendingJoinReq) {
                                                    V7FeaturesRepository.requestJoinPrivateGroup(group.id, currentUser)
                                                        .onSuccess { Toast.makeText(context, "Đã gửi yêu cầu tham gia nhóm!", Toast.LENGTH_SHORT).show() }
                                                }
                                            } else {
                                                SocialRepository.toggleJoinCommunityGroup(group.id, currentUser.id, joined)
                                                Toast.makeText(
                                                    context,
                                                    if (joined) "Đã rời khỏi ${group.name}" else "Đã tham gia ${group.name}!",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        }
                                    }
                                )
                            }
                        }
                    }
                }

                if (showSearchField) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Tìm kiếm bài viết trong ${group.name}...", fontSize = 13.sp) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Default.Close, contentDescription = "Xóa", modifier = Modifier.size(16.dp))
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 14.dp, bottom = 8.dp)
                    )
                }
            }
        }

        // 2. Nội dung cuộn của trang Nhóm
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 20.dp)
        ) {
            // Ảnh bìa + dải "Nhóm của [Tên người tạo]"
            item(key = "group_cover_header") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(205.dp)
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color(0xFF061529), Color(0xFF0D2854), Color(0xFF143A75))
                                )
                            )
                            .clickable {
                                if (group.coverUrl.isNotBlank()) {
                                    viewerImages = listOf(group.coverUrl) to 0
                                } else if (canManageGroup) {
                                    coverPicker.launch("image/*")
                                }
                            }
                    ) {
                        if (group.coverUrl.isNotBlank()) {
                            Base64ImageView(
                                imageData = group.coverUrl,
                                contentDescription = "Ảnh bìa nhóm",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(16.dp)
                            ) {
                                Text(group.iconEmoji, fontSize = 52.sp)
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    text = group.name,
                                    color = Color.White,
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        if (canManageGroup) {
                            Surface(
                                shape = CircleShape,
                                color = Color.Black.copy(alpha = 0.55f),
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(10.dp)
                                    .size(34.dp)
                                    .clickable { coverPicker.launch("image/*") }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.PhotoCamera,
                                        contentDescription = "Đổi ảnh bìa",
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Dải đen mờ "Nhóm của [Tên người tạo]" ngay sát dưới ảnh bìa
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF3A3B3C))
                            .clickable {
                                if (group.creatorId.isNotBlank()) onOpenProfile(group.creatorId)
                            }
                            .padding(horizontal = 14.dp, vertical = 9.dp)
                    ) {
                        Text(
                            text = buildAnnotatedString {
                                append("Nhóm của ")
                                withStyle(SpanStyle(fontWeight = FontWeight.ExtraBold)) {
                                    append(group.creatorName.ifBlank { "Quản trị viên" })
                                }
                            },
                            color = Color.White,
                            fontSize = 14.sp
                        )
                    }
                }
            }

            // Tiêu đề nhóm, số thành viên, 2 nút "Đã tham gia ▾" & "Mời", thanh pill lọc & khung "Bạn viết gì đi..."
            item(key = "group_info_and_actions") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(surfaceColor)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Tên nhóm + emoji + >
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showGroupInfoDialog = true }
                        ) {
                            Text(
                                text = "${group.name} ${group.iconEmoji}",
                                fontSize = 22.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Default.ChevronRight,
                                contentDescription = "Chi tiết nhóm",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        // 🌐 Nhóm Công khai • 6.565 thành viên
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable { showMembersDialog = true }
                        ) {
                            Icon(
                                imageVector = if (group.privacy == "PRIVATE") Icons.Default.Lock else Icons.Default.Public,
                                contentDescription = null,
                                tint = Color(0xFF65676B),
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = buildAnnotatedString {
                                    append(if (group.privacy == "PRIVATE") "Nhóm Riêng tư • " else "Nhóm Công khai • ")
                                    withStyle(SpanStyle(fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onSurface)) {
                                        append(formatMemberCountDot(group.memberIds.size))
                                    }
                                    append(" thành viên")
                                },
                                fontSize = 14.sp,
                                color = Color(0xFF65676B)
                            )
                        }

                        // 2 nút ngang: [Đã tham gia ▾] | [👤+ Mời]
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp)
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                val needPrivateReq = !joined && group.privacy == "PRIVATE" && !canManageGroup
                                Button(
                                    enabled = !(needPrivateReq && hasPendingJoinReq),
                                    onClick = {
                                        if (joined) {
                                            showJoinedMenu = true
                                        } else if (needPrivateReq) {
                                            scope.launch {
                                                V7FeaturesRepository.requestJoinPrivateGroup(group.id, currentUser)
                                                    .onSuccess {
                                                        Toast.makeText(context, "Đã gửi yêu cầu tham gia ${group.name}!", Toast.LENGTH_SHORT).show()
                                                    }
                                                    .onFailure {
                                                        Toast.makeText(context, it.message ?: "Lỗi gửi yêu cầu", Toast.LENGTH_SHORT).show()
                                                    }
                                            }
                                        } else {
                                            scope.launch {
                                                SocialRepository.toggleJoinCommunityGroup(group.id, currentUser.id, false)
                                                Toast.makeText(context, "Đã tham gia ${group.name}!", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (joined || (needPrivateReq && hasPendingJoinReq)) pillBgColor else FacebookBlue,
                                        contentColor = if (joined || (needPrivateReq && hasPendingJoinReq)) MaterialTheme.colorScheme.onSurface else Color.White
                                    ),
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(38.dp)
                                ) {
                                    Icon(
                                        imageVector = when {
                                            joined -> Icons.Default.Groups
                                            needPrivateReq && hasPendingJoinReq -> Icons.Default.HourglassTop
                                            else -> Icons.Default.GroupAdd
                                        },
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = when {
                                            joined -> "Đã tham gia"
                                            needPrivateReq && hasPendingJoinReq -> "Đã gửi yêu cầu"
                                            needPrivateReq -> "Yêu cầu vào"
                                            else -> "Tham gia"
                                        },
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                    if (joined) {
                                        Icon(
                                            imageVector = Icons.Default.ArrowDropDown,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }

                                DropdownMenu(
                                    expanded = showJoinedMenu,
                                    onDismissRequest = { showJoinedMenu = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Xem thành viên nhóm") },
                                        leadingIcon = { Icon(Icons.Default.Groups, contentDescription = null) },
                                        onClick = {
                                            showJoinedMenu = false
                                            showMembersDialog = true
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Rời khỏi nhóm", color = DangerRed, fontWeight = FontWeight.Bold) },
                                        leadingIcon = { Icon(Icons.Default.ExitToApp, contentDescription = null, tint = DangerRed) },
                                        onClick = {
                                            showJoinedMenu = false
                                            scope.launch {
                                                SocialRepository.toggleJoinCommunityGroup(group.id, currentUser.id, true)
                                                Toast.makeText(context, "Đã rời khỏi ${group.name}", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    )
                                }
                            }

                            Button(
                                onClick = { showInviteDialog = true },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = FacebookBlue,
                                    contentColor = Color.White
                                ),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(38.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PersonAdd,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "Mời",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    // Hàng viên thuốc: [Avatar Bạn] [Ảnh] [Sự kiện] [File] [Album]
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val pills = listOf(
                            GroupPillFilter.YOU,
                            GroupPillFilter.PHOTOS,
                            GroupPillFilter.EVENTS,
                            GroupPillFilter.FILES,
                            GroupPillFilter.ALBUM
                        )
                        items(pills) { pill ->
                            val selected = activePill == pill
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (selected) FacebookBlue.copy(alpha = 0.16f) else pillBgColor,
                                modifier = Modifier.clickable {
                                    activePill = if (selected) GroupPillFilter.ALL else pill
                                }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(
                                        start = if (pill == GroupPillFilter.YOU) 6.dp else 14.dp,
                                        end = 14.dp,
                                        top = 7.dp,
                                        bottom = 7.dp
                                    )
                                ) {
                                    if (pill == GroupPillFilter.YOU) {
                                        UserAvatarView(
                                            avatarData = currentUser.avatarUrl,
                                            size = 24.dp,
                                            emojiFontSize = 11.sp
                                        )
                                        Spacer(Modifier.width(6.dp))
                                    }
                                    Text(
                                        text = pill.label,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (selected) FacebookBlue else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(4.dp))

                    // Khung đăng bài: [Avatar] [ Bạn viết gì đi... ] [🖼️]
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        UserAvatarView(
                            avatarData = currentUser.avatarUrl,
                            size = 40.dp,
                            emojiFontSize = 18.sp,
                            modifier = Modifier.clickable { onOpenProfile(currentUser.id) }
                        )
                        Spacer(Modifier.width(10.dp))
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (isDark) Color(0xFF3A3B3C) else Color(0xFFF0F2F5),
                            border = BorderStroke(1.dp, if (isDark) Color(0xFF4E4F50) else Color(0xFFCED0D4)),
                            modifier = Modifier
                                .weight(1f)
                                .height(40.dp)
                                .clickable {
                                    if (joined) {
                                        showCreatePostDialog = true
                                    } else {
                                        Toast.makeText(context, "Hãy bấm Tham gia nhóm trước khi đăng bài!", Toast.LENGTH_SHORT).show()
                                    }
                                }
                        ) {
                            Box(
                                contentAlignment = Alignment.CenterStart,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            ) {
                                Text(
                                    text = "Bạn viết gì đi...",
                                    fontSize = 15.sp,
                                    color = Color(0xFF65676B),
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                        Spacer(Modifier.width(6.dp))
                        IconButton(
                            onClick = {
                                if (joined) {
                                    showCreatePostDialog = true
                                } else {
                                    Toast.makeText(context, "Hãy bấm Tham gia nhóm trước khi đăng ảnh!", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.size(38.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Image,
                                contentDescription = "Đăng ảnh vào nhóm",
                                tint = Color(0xFF45BD62),
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }
                }

                // Dải phân cách xám giữa phần đầu nhóm và bảng tin nhóm
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .background(gapColor)
                )
            }

            // Chế độ xem Album ảnh của nhóm nếu đang bấm pill "Album"
            if (activePill == GroupPillFilter.ALBUM) {
                item(key = "group_album_view") {
                    Surface(
                        color = surfaceColor,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Album ảnh trong nhóm (${allGroupAlbumImages.size})",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp
                                )
                                TextButton(onClick = { activePill = GroupPillFilter.ALL }) {
                                    Text("Xem bài viết", color = FacebookBlue, fontWeight = FontWeight.Bold)
                                }
                            }
                            if (allGroupAlbumImages.isEmpty()) {
                                Text(
                                    text = "Chưa có hình ảnh nào được đăng trong nhóm.",
                                    fontSize = 13.sp,
                                    color = Color(0xFF65676B),
                                    modifier = Modifier.padding(vertical = 20.dp)
                                )
                            } else {
                                LazyVerticalGrid(
                                    columns = GridCells.Fixed(3),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 140.dp, max = 460.dp)
                                ) {
                                    itemsIndexed(allGroupAlbumImages) { idx, img ->
                                        Base64ImageView(
                                            imageData = img,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .aspectRatio(1f)
                                                .clip(RoundedCornerShape(6.dp))
                                                .clickable { viewerImages = allGroupAlbumImages to idx }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                // Thanh sắp xếp: "Phù hợp nhất" ... [⚙️/Tune]
                item(key = "group_sort_row") {
                    Surface(
                        color = surfaceColor,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.clickable { showSortMenu = true }
                            ) {
                                Text(
                                    text = if (sortMostRelevant) "Phù hợp nhất" else "Mới nhất",
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (activePill != GroupPillFilter.ALL) {
                                    Spacer(Modifier.width(8.dp))
                                    Surface(
                                        color = FacebookBlue.copy(alpha = 0.14f),
                                        shape = RoundedCornerShape(50)
                                    ) {
                                        Text(
                                            text = activePill.label,
                                            color = FacebookBlue,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }

                            Box {
                                IconButton(
                                    onClick = { showSortMenu = true },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Tune,
                                        contentDescription = "Sắp xếp",
                                        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                                        modifier = Modifier.size(23.dp)
                                    )
                                }
                                DropdownMenu(
                                    expanded = showSortMenu,
                                    onDismissRequest = { showSortMenu = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Phù hợp nhất", fontWeight = if (sortMostRelevant) FontWeight.Bold else FontWeight.Normal) },
                                        leadingIcon = {
                                            Icon(
                                                Icons.Default.AutoAwesome,
                                                contentDescription = null,
                                                tint = if (sortMostRelevant) FacebookBlue else Color.Gray
                                            )
                                        },
                                        onClick = {
                                            sortMostRelevant = true
                                            showSortMenu = false
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Mới nhất", fontWeight = if (!sortMostRelevant) FontWeight.Bold else FontWeight.Normal) },
                                        leadingIcon = {
                                            Icon(
                                                Icons.Default.Schedule,
                                                contentDescription = null,
                                                tint = if (!sortMostRelevant) FacebookBlue else Color.Gray
                                            )
                                        },
                                        onClick = {
                                            sortMostRelevant = false
                                            showSortMenu = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // Danh sách bài viết trong nhóm
                val canViewGroupContent = group.privacy != "PRIVATE" || joined || canManageGroup
                if (!canViewGroupContent) {
                    item(key = "group_private_locked") {
                        Surface(
                            color = surfaceColor,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 36.dp, horizontal = 20.dp)
                            ) {
                                Icon(
                                    Icons.Default.Lock,
                                    contentDescription = null,
                                    tint = Color(0xFF64748B),
                                    modifier = Modifier.size(40.dp)
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = "Đây là Nhóm Riêng tư",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "Hãy tham gia nhóm để xem các bài viết và bình luận từ thành viên.",
                                    color = Color(0xFF64748B),
                                    fontSize = 13.sp,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                } else if (filteredPosts.isEmpty()) {
                    item(key = "group_posts_empty") {
                        Surface(
                            color = surfaceColor,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 36.dp, horizontal = 20.dp)
                            ) {
                                Icon(
                                    Icons.Default.Article,
                                    contentDescription = null,
                                    tint = Color(0xFF94A3B8),
                                    modifier = Modifier.size(40.dp)
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = if (activePill != GroupPillFilter.ALL || searchQuery.isNotBlank()) {
                                        "Không có bài viết nào phù hợp bộ lọc"
                                    } else {
                                        "Chưa có bài viết nào trong nhóm này"
                                    },
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF65676B),
                                    fontSize = 14.sp
                                )
                            }
                        }
                    }
                } else {
                    items(filteredPosts, key = { it.id }) { post ->
                        val authorUser = remember(allUsers, post.authorId) {
                            allUsers.find { it.id == post.authorId }
                        }
                        val isFollowingAuthor = authorUser?.followerIds?.contains(currentUser.id) == true

                        val isPinnedPost = groupMeta.pinnedPostId.isNotBlank() && post.id == groupMeta.pinnedPostId
                        FacebookGroupPostCard(
                            post = post,
                            groupPrivacy = group.privacy,
                            currentUser = currentUser,
                            isVerifiedAuthor = verifiedMap[post.authorId]?.isVerified == true,
                            isFollowingAuthor = isFollowingAuthor,
                            isPinned = isPinnedPost,
                            canManagePin = canManageGroup,
                            canModerateDelete = canManageGroup,
                            onTogglePin = {
                                scope.launch {
                                    val nextPin = if (isPinnedPost) "" else post.id
                                    V7FeaturesRepository.setGroupPinnedPost(group.id, nextPin)
                                        .onSuccess {
                                            Toast.makeText(
                                                context,
                                                if (nextPin.isNotBlank()) "Đã ghim bài viết lên đầu nhóm!" else "Đã bỏ ghim bài viết",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                }
                            },
                            onClickAuthor = { onOpenProfile(post.authorId) },
                            onToggleFollowAuthor = {
                                scope.launch {
                                    storage.toggleFollowUserOnline(currentUser, post.authorId)
                                        .onSuccess { nowFollow ->
                                            Toast.makeText(
                                                context,
                                                if (nowFollow) "Đã theo dõi ${post.authorName}" else "Đã bỏ theo dõi ${post.authorName}",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                }
                            },
                            onToggleLike = {
                                scope.launch {
                                    SocialRepository.toggleLikeCommunityGroupPost(
                                        postId = post.id,
                                        userId = currentUser.id,
                                        currentlyLiked = post.likedBy.contains(currentUser.id)
                                    )
                                }
                            },
                            onOpenComments = { activeCommentPost = post },
                            onShareToMainFeed = {
                                scope.launch {
                                    val shareText = "🔁 Chia sẻ từ nhóm ${group.name} (bài của ${post.authorName}):\n${post.content}"
                                    storage.createSocialPostReturningIdOnline(currentUser, shareText, post.imageUrl)
                                        .onSuccess { newPostId ->
                                            if (post.extraImages.isNotEmpty()) {
                                                SocialRepository.savePostExtraMetadata(
                                                    postId = newPostId,
                                                    privacy = PostPrivacy.PUBLIC,
                                                    extraImages = post.extraImages
                                                )
                                            }
                                            Toast.makeText(context, "Đã chia sẻ bài viết ra Bảng tin!", Toast.LENGTH_SHORT).show()
                                        }
                                        .onFailure { Toast.makeText(context, it.message ?: "Lỗi chia sẻ", Toast.LENGTH_SHORT).show() }
                                }
                            },
                            onDeletePost = {
                                scope.launch {
                                    SocialRepository.deleteCommunityGroupPost(post.id)
                                    Toast.makeText(context, "Đã xóa bài viết khỏi nhóm", Toast.LENGTH_SHORT).show()
                                }
                            },
                            onReportPost = { reportingPost = post },
                            onOpenImages = { imgs, idx -> viewerImages = imgs to idx }
                        )

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .background(gapColor)
                        )
                    }
                }
            }
        }
    }

    // Hộp thoại đăng bài nhiều ảnh trong nhóm
    if (showCreatePostDialog) {
        CreateGroupPostDialog(
            group = group,
            currentUser = currentUser,
            onDismiss = { showCreatePostDialog = false },
            onPublished = {
                showCreatePostDialog = false
                Toast.makeText(context, "Đã đăng bài vào ${group.name}!", Toast.LENGTH_SHORT).show()
            }
        )
    }

    // Hộp thoại Mời thành viên vào nhóm
    if (showInviteDialog) {
        val invitableUsers = remember(allUsers, group.memberIds) {
            allUsers.filter { !group.memberIds.contains(it.id) && !it.isBanned }
        }
        AlertDialog(
            onDismissRequest = { showInviteDialog = false },
            title = { Text("Mời vào ${group.name}", fontWeight = FontWeight.Bold) },
            text = {
                if (invitableUsers.isEmpty()) {
                    Text("Tất cả thành viên hiện tại đều đã tham gia nhóm này!", fontSize = 13.sp, color = Color(0xFF65676B))
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp)
                    ) {
                        items(invitableUsers, key = { it.id }) { u ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                UserAvatarView(avatarData = u.avatarUrl, size = 36.dp, emojiFontSize = 15.sp)
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(u.displayName, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                        VerifiedBadgeIcon(isVerified = verifiedMap[u.id]?.isVerified == true, size = 13.dp)
                                    }
                                    Text("@${u.username}", fontSize = 11.sp, color = Color(0xFF65676B))
                                }
                                Button(
                                    onClick = {
                                        scope.launch {
                                            SocialRepository.inviteUserToCommunityGroup(group.id, u.id)
                                                .onSuccess {
                                                    Toast.makeText(context, "Đã mời ${u.displayName} vào nhóm!", Toast.LENGTH_SHORT).show()
                                                }
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = FacebookBlue),
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                                    modifier = Modifier.height(32.dp)
                                ) {
                                    Text("Mời", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showInviteDialog = false }) { Text("Xong") }
            }
        )
    }

    // Hộp thoại Danh sách thành viên (hỗ trợ phân quyền QTV & mời ra khỏi nhóm)
    if (showMembersDialog) {
        val members = remember(allUsers, group.memberIds) {
            allUsers.filter { group.memberIds.contains(it.id) }
        }
        AlertDialog(
            onDismissRequest = { showMembersDialog = false },
            title = { Text("Thành viên (${formatMemberCountDot(group.memberIds.size)})", fontWeight = FontWeight.Bold) },
            text = {
                if (members.isEmpty()) {
                    Text("Chưa có dữ liệu thành viên.", fontSize = 13.sp, color = Color(0xFF65676B))
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 340.dp)
                    ) {
                        items(members, key = { it.id }) { m ->
                            val isCreator = m.id == group.creatorId
                            val isGrpAdmin = isCreator || groupMeta.adminIds.contains(m.id)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        showMembersDialog = false
                                        onOpenProfile(m.id)
                                    }
                            ) {
                                UserAvatarView(avatarData = m.avatarUrl, size = 36.dp, emojiFontSize = 15.sp)
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            m.displayName,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        VerifiedBadgeIcon(isVerified = verifiedMap[m.id]?.isVerified == true, size = 13.dp)
                                    }
                                    Text(
                                        text = when {
                                            isCreator -> "Trưởng nhóm • @${m.username}"
                                            isGrpAdmin -> "Quản trị viên nhóm • @${m.username}"
                                            else -> "@${m.username}"
                                        },
                                        fontSize = 11.sp,
                                        color = if (isGrpAdmin) FacebookBlue else Color(0xFF65676B)
                                    )
                                }
                                if (canManageGroup && !isCreator && m.id != currentUser.id) {
                                    IconButton(
                                        onClick = {
                                            scope.launch {
                                                val makeAdmin = !groupMeta.adminIds.contains(m.id)
                                                V7FeaturesRepository.toggleGroupAdmin(group.id, m.id, makeAdmin)
                                                    .onSuccess {
                                                        Toast.makeText(
                                                            context,
                                                            if (makeAdmin) "Đã bổ nhiệm ${m.displayName} làm QTV nhóm"
                                                            else "Đã gỡ quyền QTV của ${m.displayName}",
                                                            Toast.LENGTH_SHORT
                                                        ).show()
                                                    }
                                            }
                                        },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isGrpAdmin) Icons.Default.AdminPanelSettings else Icons.Default.Shield,
                                            contentDescription = "Quyền QTV",
                                            tint = if (isGrpAdmin) FacebookBlue else Color(0xFF94A3B8),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            scope.launch {
                                                V7FeaturesRepository.kickMemberFromCommunityGroup(group.id, m.id)
                                                    .onSuccess {
                                                        Toast.makeText(context, "Đã mời ${m.displayName} ra khỏi nhóm", Toast.LENGTH_SHORT).show()
                                                    }
                                            }
                                        },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.PersonRemove,
                                            contentDescription = "Xóa khỏi nhóm",
                                            tint = DangerRed,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showMembersDialog = false }) { Text("Đóng") }
            }
        )
    }

    // Hộp thoại Giới thiệu nhóm
    if (showGroupInfoDialog) {
        AlertDialog(
            onDismissRequest = { showGroupInfoDialog = false },
            title = { Text("${group.name} ${group.iconEmoji}", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = group.description.ifBlank { "Cộng đồng trao đổi và chia sẻ kiến thức cùng nhau." },
                        fontSize = 14.sp
                    )
                    HorizontalDivider()
                    Text(
                        text = "• Quản trị viên: ${group.creatorName.ifBlank { "Admin" }}",
                        fontSize = 13.sp,
                        color = Color(0xFF65676B)
                    )
                    Text(
                        text = "• Quyền riêng tư: ${if (group.privacy == "PRIVATE") "Nhóm Riêng tư" else "Nhóm Công khai"}",
                        fontSize = 13.sp,
                        color = Color(0xFF65676B)
                    )
                    Text(
                        text = "• Thành viên: ${formatMemberCountDot(group.memberIds.size)} người",
                        fontSize = 13.sp,
                        color = Color(0xFF65676B)
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showGroupInfoDialog = false }) { Text("Đóng") }
            }
        )
    }

    // Bình luận bài viết trong nhóm
    val targetCommentPost = activeCommentPost
    if (targetCommentPost != null) {
        val wrapper = remember(targetCommentPost.id) {
            SocialPost(
                id = targetCommentPost.id,
                authorId = targetCommentPost.authorId,
                authorName = targetCommentPost.authorName,
                authorAvatar = targetCommentPost.authorAvatar,
                content = targetCommentPost.content,
                imageUrl = targetCommentPost.imageUrl
            )
        }
        NestedCommentsBottomSheet(
            post = wrapper,
            currentUser = currentUser,
            allUsers = allUsers,
            verifiedMap = verifiedMap,
            onAddLegacyComment = {
                scope.launch {
                    SocialRepository.incrementGroupPostCommentCount(targetCommentPost.id)
                }
            },
            onOpenProfile = { uid ->
                activeCommentPost = null
                onOpenProfile(uid)
            },
            onDismiss = { activeCommentPost = null },
            isGroupPost = true
        )
    }

    // Báo cáo bài viết trong nhóm
    val targetReport = reportingPost
    if (targetReport != null) {
        ReportContentDialog(
            targetTitle = "bài viết của ${targetReport.authorName}",
            onDismiss = { reportingPost = null },
            onSubmitReason = { reason ->
                reportingPost = null
                scope.launch {
                    SocialRepository.submitContentReport(
                        targetType = "POST",
                        targetId = targetReport.id,
                        targetOwnerId = targetReport.authorId,
                        targetLabel = "[Nhóm ${group.name}] ${targetReport.authorName}: ${targetReport.content.ifBlank { "[Hình ảnh]" }}",
                        reporterId = currentUser.id,
                        reporterName = currentUser.displayName,
                        reason = reason
                    ).onSuccess {
                        Toast.makeText(context, "Đã gửi báo cáo tới Quản trị viên!", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }

    // Hộp thoại Duyệt yêu cầu tham gia nhóm riêng tư
    if (showJoinRequestsDialog && canManageGroup) {
        AlertDialog(
            onDismissRequest = { showJoinRequestsDialog = false },
            title = { Text("Yêu cầu tham gia (${joinRequests.size})", fontWeight = FontWeight.Bold) },
            text = {
                if (joinRequests.isEmpty()) {
                    Text("Hiện không có yêu cầu tham gia nào đang chờ duyệt.", fontSize = 13.sp, color = Color(0xFF65676B))
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp)
                    ) {
                        items(joinRequests, key = { it.id }) { req ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                UserAvatarView(avatarData = req.userAvatar, size = 36.dp, emojiFontSize = 15.sp)
                                Spacer(Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(req.userName, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(formatGroupRelativeTime(req.timestamp), fontSize = 11.sp, color = Color(0xFF65676B))
                                }
                                FilledTonalButton(
                                    onClick = {
                                        scope.launch {
                                            V7FeaturesRepository.approveGroupJoinRequest(req)
                                                .onSuccess { Toast.makeText(context, "Đã duyệt ${req.userName} vào nhóm!", Toast.LENGTH_SHORT).show() }
                                        }
                                    },
                                    colors = ButtonDefaults.filledTonalButtonColors(containerColor = FacebookBlue, contentColor = Color.White),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                    modifier = Modifier.height(30.dp)
                                ) { Text("Duyệt", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                                Spacer(Modifier.width(4.dp))
                                IconButton(
                                    onClick = {
                                        scope.launch {
                                            V7FeaturesRepository.rejectGroupJoinRequest(req.id)
                                                .onSuccess { Toast.makeText(context, "Đã từ chối yêu cầu", Toast.LENGTH_SHORT).show() }
                                        }
                                    },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = "Từ chối", tint = DangerRed, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showJoinRequestsDialog = false }) { Text("Đóng") }
            }
        )
    }

    // Hộp thoại Chỉnh sửa thông tin nhóm
    if (showEditGroupDialog && canManageGroup) {
        var editName by remember(group.id, group.name) { mutableStateOf(group.name) }
        var editDesc by remember(group.id, group.description) { mutableStateOf(group.description) }
        var editPrivacy by remember(group.id, group.privacy) { mutableStateOf(group.privacy) }
        AlertDialog(
            onDismissRequest = { showEditGroupDialog = false },
            title = { Text("Chỉnh sửa thông tin nhóm", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = editName,
                        onValueChange = { editName = it },
                        label = { Text("Tên nhóm") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = editDesc,
                        onValueChange = { editDesc = it },
                        label = { Text("Mô tả nhóm") },
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = editPrivacy == "PUBLIC",
                            onClick = { editPrivacy = "PUBLIC" },
                            leadingIcon = { Icon(Icons.Default.Public, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text("Công khai", fontSize = 12.sp) }
                        )
                        FilterChip(
                            selected = editPrivacy == "PRIVATE",
                            onClick = { editPrivacy = "PRIVATE" },
                            leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text("Riêng tư", fontSize = 12.sp) }
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = editName.isNotBlank(),
                    onClick = {
                        scope.launch {
                            V7FeaturesRepository.updateCommunityGroupInfo(group.id, editName, editDesc, editPrivacy)
                                .onSuccess {
                                    showEditGroupDialog = false
                                    Toast.makeText(context, "Đã cập nhật thông tin nhóm!", Toast.LENGTH_SHORT).show()
                                }
                                .onFailure { Toast.makeText(context, it.message ?: "Lỗi cập nhật", Toast.LENGTH_SHORT).show() }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = FacebookBlue)
                ) { Text("Lưu", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showEditGroupDialog = false }) { Text("Hủy") }
            }
        )
    }

    // Xác nhận Xóa nhóm
    if (showDeleteGroupConfirm && isGroupCreatorOrSystemAdmin) {
        AlertDialog(
            onDismissRequest = { showDeleteGroupConfirm = false },
            title = { Text("Xóa nhóm ${group.name}?", fontWeight = FontWeight.Bold, color = DangerRed) },
            text = { Text("Hành động này sẽ xóa vĩnh viễn nhóm khỏi cộng đồng. Bạn có chắc muốn tiếp tục?") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteGroupConfirm = false
                        scope.launch {
                            V7FeaturesRepository.deleteCommunityGroup(group.id)
                                .onSuccess {
                                    Toast.makeText(context, "Đã xóa nhóm ${group.name}", Toast.LENGTH_SHORT).show()
                                    onBack()
                                }
                                .onFailure { Toast.makeText(context, it.message ?: "Lỗi xóa nhóm", Toast.LENGTH_SHORT).show() }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DangerRed)
                ) { Text("Xóa nhóm", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteGroupConfirm = false }) { Text("Hủy") }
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

@Composable
private fun FacebookGroupPostCard(
    post: CommunityGroupPost,
    groupPrivacy: String,
    currentUser: UserAccount,
    isVerifiedAuthor: Boolean,
    isFollowingAuthor: Boolean,
    isPinned: Boolean = false,
    canManagePin: Boolean = false,
    canModerateDelete: Boolean = false,
    onTogglePin: () -> Unit = {},
    onClickAuthor: () -> Unit,
    onToggleFollowAuthor: () -> Unit,
    onToggleLike: () -> Unit,
    onOpenComments: () -> Unit,
    onShareToMainFeed: () -> Unit,
    onDeletePost: () -> Unit,
    onReportPost: () -> Unit,
    onOpenImages: (List<String>, Int) -> Unit
) {
    val isMine = post.authorId == currentUser.id
    val canDelete = isMine || currentUser.role == UserRole.ADMIN || canModerateDelete
    val isLiked = post.likedBy.contains(currentUser.id)
    var showMenu by remember { mutableStateOf(false) }
    var isExpanded by remember(post.id) { mutableStateOf(false) }
    val isLongText = remember(post.content) { post.content.length > 105 || post.content.count { it == '\n' } >= 2 }

    val allImages = remember(post.imageUrl, post.extraImages) {
        buildList {
            if (post.imageUrl.isNotBlank()) add(post.imageUrl)
            post.extraImages.forEach { if (it.isNotBlank()) add(it) }
        }
    }

    val timeStr = remember(post.timestamp) { formatGroupRelativeTime(post.timestamp) }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (isPinned) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(start = 14.dp, top = 8.dp)
                ) {
                    Icon(Icons.Default.PushPin, contentDescription = null, tint = FacebookBlue, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Bài viết đã ghim trong nhóm", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = FacebookBlue)
                }
            }
            // Header: Avatar viền xanh | Tên tác giả • Theo dõi / 4 giờ • 🌐 | •••
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .border(2.dp, FacebookBlue, CircleShape)
                        .padding(2.dp)
                        .clickable { onClickAuthor() }
                ) {
                    UserAvatarView(avatarData = post.authorAvatar, size = 40.dp, emojiFontSize = 17.sp)
                }

                Spacer(Modifier.width(10.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = post.authorName,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.clickable { onClickAuthor() }
                        )
                        VerifiedBadgeIcon(isVerified = isVerifiedAuthor, size = 14.dp)
                        if (!isMine) {
                            Text(
                                text = " • ",
                                fontSize = 14.sp,
                                color = Color(0xFF65676B)
                            )
                            Text(
                                text = if (isFollowingAuthor) "Đang theo dõi" else "Theo dõi",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isFollowingAuthor) Color(0xFF65676B) else FacebookBlue,
                                modifier = Modifier.clickable { onToggleFollowAuthor() }
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "$timeStr • ",
                            fontSize = 12.sp,
                            color = Color(0xFF65676B)
                        )
                        Icon(
                            imageVector = if (groupPrivacy == "PRIVATE") Icons.Default.Lock else Icons.Default.Public,
                            contentDescription = null,
                            tint = Color(0xFF65676B),
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }

                Box {
                    IconButton(onClick = { showMenu = true }) {
                        Icon(Icons.Default.MoreHoriz, contentDescription = "Tùy chọn", tint = Color(0xFF65676B))
                    }
                    DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                        if (canManagePin) {
                            DropdownMenuItem(
                                text = { Text(if (isPinned) "Bỏ ghim bài viết" else "Ghim bài viết lên đầu nhóm", fontWeight = FontWeight.SemiBold) },
                                leadingIcon = { Icon(Icons.Default.PushPin, contentDescription = null, tint = FacebookBlue) },
                                onClick = {
                                    showMenu = false
                                    onTogglePin()
                                }
                            )
                        }
                        if (!isMine) {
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

            // Nội dung bài viết kèm "... xem thêm"
            if (post.content.isNotBlank()) {
                val shown = if (!isLongText || isExpanded) post.content else post.content.take(102).trimEnd()
                Text(
                    text = buildAnnotatedString {
                        append(shown)
                        if (isLongText && !isExpanded) {
                            withStyle(SpanStyle(color = Color(0xFF65676B), fontWeight = FontWeight.SemiBold)) {
                                append(".... xem thêm")
                            }
                        }
                    },
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = isLongText) { isExpanded = !isExpanded }
                        .padding(horizontal = 14.dp, vertical = 4.dp)
                )
            }

            // Ảnh bài viết (1 ảnh tràn viền, 2 ảnh song song, 3-4 ảnh lưới)
            if (allImages.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                MultiImageAlbumGrid(
                    images = allImages,
                    onImageClick = { idx -> onOpenImages(allImages, idx) }
                )
            }

            // Dòng đếm lượt thích & bình luận
            if (post.likedBy.isNotEmpty() || post.commentCount > 0) {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    if (post.likedBy.isNotEmpty()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = CircleShape,
                                color = FacebookBlue,
                                modifier = Modifier.size(18.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.ThumbUp, contentDescription = null, tint = Color.White, modifier = Modifier.size(11.dp))
                                }
                            }
                            Spacer(Modifier.width(6.dp))
                            Text("${post.likedBy.size}", fontSize = 12.sp, color = Color(0xFF65676B))
                        }
                    } else {
                        Spacer(Modifier.width(1.dp))
                    }

                    if (post.commentCount > 0) {
                        Text(
                            text = "${post.commentCount} bình luận",
                            fontSize = 12.sp,
                            color = Color(0xFF65676B),
                            modifier = Modifier.clickable { onOpenComments() }
                        )
                    }
                }
            }

            HorizontalDivider(
                color = Color(0xFFE4E6EB),
                thickness = 0.8.dp,
                modifier = Modifier.padding(horizontal = 14.dp)
            )

            // 3 nút tương tác: Thích | Bình luận | Chia sẻ
            Row(
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 2.dp)
            ) {
                TextButton(
                    onClick = onToggleLike,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (isLiked) Icons.Default.ThumbUp else Icons.Outlined.ThumbUp,
                        contentDescription = "Thích",
                        tint = if (isLiked) FacebookBlue else Color(0xFF65676B),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = if (isLiked) "Đã thích" else "Thích",
                        color = if (isLiked) FacebookBlue else Color(0xFF65676B),
                        fontWeight = if (isLiked) FontWeight.Bold else FontWeight.SemiBold,
                        fontSize = 13.sp
                    )
                }

                TextButton(
                    onClick = onOpenComments,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ChatBubbleOutline,
                        contentDescription = "Bình luận",
                        tint = Color(0xFF65676B),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = "Bình luận",
                        color = Color(0xFF65676B),
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp
                    )
                }

                TextButton(
                    onClick = onShareToMainFeed,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Share,
                        contentDescription = "Chia sẻ",
                        tint = Color(0xFF65676B),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(5.dp))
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
private fun CreateGroupPostDialog(
    group: CommunityGroup,
    currentUser: UserAccount,
    onDismiss: () -> Unit,
    onPublished: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var content by remember { mutableStateOf("") }
    var selectedImages by remember { mutableStateOf<List<String>>(emptyList()) }
    var isSaving by remember { mutableStateOf(false) }

    val multiPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetMultipleContents()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            scope.launch {
                val remain = (4 - selectedImages.size).coerceAtLeast(0)
                val encoded = withContext(Dispatchers.IO) {
                    uris.take(remain).mapNotNull { uri ->
                        encodeUriToPostImageDataUrl(context, uri, 680)
                    }
                }
                if (encoded.isNotEmpty()) {
                    selectedImages = (selectedImages + encoded).take(4)
                } else {
                    Toast.makeText(context, "Không đọc được ảnh đã chọn", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("Tạo bài viết", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Text("Đăng vào ${group.name}", fontSize = 12.sp, color = Color(0xFF65676B))
            }
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    placeholder = { Text("Bạn viết gì đi...") },
                    minLines = 3,
                    maxLines = 6,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                if (selectedImages.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(selectedImages.indices.toList()) { idx ->
                            Box(modifier = Modifier.size(90.dp)) {
                                Base64ImageView(
                                    imageData = selectedImages[idx],
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(10.dp))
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

                OutlinedButton(
                    enabled = selectedImages.size < 4,
                    onClick = { multiPicker.launch("image/*") },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, tint = Color(0xFF45BD62), modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Chọn ảnh (${selectedImages.size}/4)", color = Color(0xFF45BD62), fontWeight = FontWeight.Bold)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isSaving && (content.isNotBlank() || selectedImages.isNotEmpty()),
                onClick = {
                    isSaving = true
                    val primary = selectedImages.firstOrNull().orEmpty()
                    val extras = if (selectedImages.size > 1) selectedImages.drop(1) else emptyList()
                    scope.launch {
                        SocialRepository.createCommunityGroupPost(
                            groupId = group.id,
                            authorId = currentUser.id,
                            authorName = currentUser.displayName.ifBlank { "Thành viên" },
                            authorAvatar = currentUser.avatarUrl.ifBlank { "😀" },
                            content = content,
                            imageUrl = primary,
                            extraImages = extras
                        ).onSuccess {
                            isSaving = false
                            onPublished()
                        }.onFailure { err ->
                            isSaving = false
                            Toast.makeText(context, err.message ?: "Lỗi đăng bài", Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = FacebookBlue)
            ) {
                Text(if (isSaving) "Đang đăng..." else "Đăng", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Hủy") }
        }
    )
}
