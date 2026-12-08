package com.calendar.io

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.calendar.io.data.AppStorage
import com.calendar.io.data.GlobalAnnouncement
import com.calendar.io.data.MaintenanceState
import com.calendar.io.data.SocialRepository
import com.calendar.io.data.UpgradeRepository
import com.calendar.io.model.UserAccount
import com.calendar.io.model.UserRole
import com.calendar.io.ui.components.UserAvatarView
import com.calendar.io.ui.components.VerifiedBadgeIcon
import com.calendar.io.ui.screens.AdminDashboardScreen
import com.calendar.io.ui.screens.AuthScreen
import com.calendar.io.ui.screens.DonateScreen
import com.calendar.io.ui.screens.GlobalChatScreen
import com.calendar.io.ui.screens.NotificationsScreen
import com.calendar.io.ui.screens.ProfileScreen
import com.calendar.io.ui.screens.SettingsScreen
import com.calendar.io.ui.screens.SocialFeedScreen
import com.calendar.io.ui.theme.DangerRed
import com.calendar.io.ui.theme.DarkSoftBg
import com.calendar.io.ui.theme.EmeraldPrimary
import com.calendar.io.ui.theme.IndigoPrimary
import com.calendar.io.ui.theme.LichNganSachTheme
import com.calendar.io.ui.theme.SoftBg
import com.calendar.io.ui.theme.ThemeModeManager
import com.calendar.io.util.ChatNotificationHelper
import com.calendar.io.util.GithubReleaseInfo
import com.calendar.io.util.GithubUpdateChecker
import com.calendar.io.util.InAppUpdater
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

data class NavTabItem(
    val route: String,
    val label: String,
    val subtitle: String,
    val icon: ImageVector
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ThemeModeManager.init(this)
        setContent {
            LichNganSachTheme {
                val context = LocalContext.current
                val storage = remember { AppStorage(context) }
                val notifHelper = remember { ChatNotificationHelper(context) }
                var currentUser by remember { mutableStateOf(storage.getCurrentSession()) }
                val maintenanceState by storage.observeMaintenanceState().collectAsState(initial = MaintenanceState())
                var systemPopupTitle by remember { mutableStateOf<String?>(null) }
                var systemPopupMessage by remember { mutableStateOf<String?>(null) }

                val notifPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission()
                ) { }

                LaunchedEffect(Unit) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        val granted = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.POST_NOTIFICATIONS
                        ) == PackageManager.PERMISSION_GRANTED
                        if (!granted) {
                            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }
                }

                LaunchedEffect(maintenanceState.isEnabled, maintenanceState.message, currentUser) {
                    val user = currentUser
                    if (maintenanceState.isEnabled && user != null && user.role != UserRole.ADMIN) {
                        systemPopupTitle = "Thông báo bảo trì máy chủ"
                        systemPopupMessage = maintenanceState.message
                        storage.logout()
                        currentUser = null
                    }
                }

                LaunchedEffect(currentUser?.id) {
                    val user = currentUser ?: return@LaunchedEffect
                    if (user.isBanned) {
                        systemPopupTitle = "Tài khoản đã bị khóa"
                        systemPopupMessage = "Tài khoản của bạn đã bị Quản trị viên khóa. Vui lòng liên hệ Admin để được hỗ trợ!"
                        storage.logout()
                        currentUser = null
                    }
                }

                if (currentUser == null) {
                    AuthScreen(
                        storage = storage,
                        onAuthSuccess = { user -> currentUser = user }
                    )
                } else {
                    MainAppScaffold(
                        storage = storage,
                        notifHelper = notifHelper,
                        currentUser = currentUser!!,
                        onUserUpdated = { updated -> currentUser = updated },
                        onForceKicked = { title, reason ->
                            systemPopupTitle = title
                            systemPopupMessage = reason
                            storage.logout()
                            currentUser = null
                        },
                        onLogout = {
                            storage.logout()
                            currentUser = null
                        }
                    )
                }

                if (systemPopupMessage != null) {
                    AlertDialog(
                        onDismissRequest = {
                            systemPopupTitle = null
                            systemPopupMessage = null
                        },
                        icon = {
                            Icon(
                                Icons.Default.Block,
                                contentDescription = null,
                                tint = DangerRed,
                                modifier = Modifier.size(32.dp)
                            )
                        },
                        title = {
                            Text(
                                text = systemPopupTitle ?: "Thông báo hệ thống",
                                fontWeight = FontWeight.Bold
                            )
                        },
                        text = {
                            Text(text = systemPopupMessage!!)
                        },
                        confirmButton = {
                            Button(
                                onClick = {
                                    systemPopupTitle = null
                                    systemPopupMessage = null
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary)
                            ) {
                                Text("OK", fontWeight = FontWeight.Bold)
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun MainAppScaffold(
    storage: AppStorage,
    notifHelper: ChatNotificationHelper,
    currentUser: UserAccount,
    onUserUpdated: (UserAccount) -> Unit,
    onForceKicked: (String, String) -> Unit,
    onLogout: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isDark = ThemeModeManager.isDarkTheme.value

    val allUsers by storage.observeAllUsers().collectAsState(initial = emptyList())
    val userMetaMap by remember { SocialRepository.observeAllUserSocialMeta() }.collectAsState(initial = emptyMap())
    val liveSelfDoc by storage.observeCurrentUserDoc(currentUser.id).collectAsState(initial = currentUser)
    val liveSelf = remember(allUsers, liveSelfDoc, currentUser) {
        allUsers.find { it.id == currentUser.id } ?: liveSelfDoc ?: currentUser
    }

    // Cập nhật trạng thái Online định kỳ mỗi 45 giây
    LaunchedEffect(liveSelf.id) {
        if (liveSelf.id.isBlank()) return@LaunchedEffect
        while (true) {
            UpgradeRepository.updateUserHeartbeat(liveSelf.id)
            delay(45_000L)
        }
    }

    val pinnedAnnouncement by UpgradeRepository.observeGlobalAnnouncement()
        .collectAsState(initial = GlobalAnnouncement())

    var availableUpdate by remember { mutableStateOf<GithubReleaseInfo?>(null) }
    var updateDialogInfo by remember { mutableStateOf<GithubReleaseInfo?>(null) }
    var isDownloadingUpdate by remember { mutableStateOf(false) }
    var updateDownloadProgress by remember { mutableIntStateOf(0) }
    var updateDownloadError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        GithubUpdateChecker.checkForUpdate(context).onSuccess { info ->
            if (info.hasUpdate) {
                availableUpdate = info
                updateDialogInfo = info
            }
        }
    }

    LaunchedEffect(liveSelf.isBanned, allUsers.size) {
        if (liveSelf.isBanned) {
            onForceKicked(
                "Tài khoản đã bị khóa",
                "Tài khoản của bạn đã bị Quản trị viên khóa. Bạn đã được đăng xuất khỏi hệ thống!"
            )
            return@LaunchedEffect
        }
        if (allUsers.isNotEmpty() && allUsers.none { it.id == currentUser.id }) {
            onForceKicked(
                "Tài khoản không còn tồn tại",
                "Tài khoản của bạn đã bị xóa bởi Quản trị viên."
            )
        }
    }

    val canAccessControlPanel = liveSelf.role == UserRole.ADMIN || liveSelf.role == UserRole.COLLABORATOR
    val tabs = remember(liveSelf.role) {
        buildList {
            add(NavTabItem("feed", "Bảng tin", "Mạng xã hội cộng đồng", Icons.Default.DynamicFeed))
            add(NavTabItem("chat", "Chat", "Chat Chung • Chat Riêng • Nhóm", Icons.Default.Forum))
            add(NavTabItem("notifications", "Thông báo", "Kết bạn, tin nhắn & tương tác", Icons.Default.Notifications))
            add(NavTabItem("profile", "Cá nhân", "Trang cá nhân & bài viết", Icons.Default.AccountCircle))
            add(NavTabItem("donate", "Donate", "Ủng hộ phát triển ứng dụng", Icons.Default.Favorite))
            add(NavTabItem("settings", "Cài đặt", "Chỉnh sửa Profile & bảo mật", Icons.Default.Settings))
            if (liveSelf.role == UserRole.ADMIN) {
                add(NavTabItem("admin", "Admin", "Quản trị hệ thống Cloud", Icons.Default.AdminPanelSettings))
            } else if (liveSelf.role == UserRole.COLLABORATOR) {
                add(NavTabItem("admin", "CTV", "Bảng theo dõi thành viên", Icons.Default.AdminPanelSettings))
            }
        }
    }

    var selectedTabIndex by remember { mutableIntStateOf(0) }
    val currentTab = tabs.getOrElse(selectedTabIndex) { tabs.first() }
    val announcement by storage.observeSystemAnnouncement().collectAsState(initial = "")
    var dismissedBannerText by remember { mutableStateOf<String?>(null) }

    var viewingProfileUserId by remember { mutableStateOf<String?>(null) }
    var chatSubTabIndex by remember { mutableIntStateOf(0) }
    var directPrivatePartnerId by remember { mutableStateOf<String?>(null) }
    var activePrivatePartnerId by remember { mutableStateOf<String?>(null) }
    var badgeTick by remember { mutableIntStateOf(0) }

    val globalMessages by storage.observeGlobalChat().collectAsState(initial = emptyList())
    val incomingPrivateMessages by storage.observeIncomingPrivateMessages(liveSelf.id)
        .collectAsState(initial = emptyList())
    val friendRequests by storage.observeFriendRequests(liveSelf.id).collectAsState(initial = emptyList())
    val appNotifications by storage.observeAppNotifications(liveSelf.id).collectAsState(initial = emptyList())

    val pendingFriendCount = remember(friendRequests, liveSelf.id) {
        friendRequests.count { it.toUserId == liveSelf.id && it.status == "PENDING" }
    }
    val unreadActivityNotifCount = remember(appNotifications) {
        appNotifications.count { !it.isRead }
    }

    LaunchedEffect(currentTab.route, chatSubTabIndex, viewingProfileUserId, globalMessages.size) {
        if (currentTab.route == "chat" && chatSubTabIndex == 0 && viewingProfileUserId == null) {
            val latestTs = globalMessages.maxOfOrNull { it.timestamp } ?: System.currentTimeMillis()
            notifHelper.markGlobalRead(latestTs)
            badgeTick++
        }
    }

    LaunchedEffect(globalMessages.size) {
        val newest = globalMessages.lastOrNull() ?: return@LaunchedEffect
        if (newest.senderId != liveSelf.id && newest.timestamp > notifHelper.getLastNotifiedGlobal()) {
            notifHelper.setLastNotifiedGlobal(newest.timestamp)
            val isViewingPublicChat = currentTab.route == "chat" && chatSubTabIndex == 0 && viewingProfileUserId == null
            if (!isViewingPublicChat && !notifHelper.isGlobalMuted()) {
                val preview = when {
                    newest.content.isNotEmpty() -> newest.content
                    newest.pollQuestion.isNotEmpty() -> "📊 Bình chọn: ${newest.pollQuestion}"
                    newest.imageUrl.isNotEmpty() -> "📷 Đã gửi một hình ảnh"
                    else -> ""
                }
                notifHelper.showMessageNotification(
                    notificationId = 1001,
                    title = "Chat Chung • ${newest.senderName}",
                    body = preview
                )
            }
            badgeTick++
        }
    }

    LaunchedEffect(incomingPrivateMessages.size) {
        val newest = incomingPrivateMessages.lastOrNull() ?: return@LaunchedEffect
        if (newest.senderId != liveSelf.id &&
            !liveSelf.blockedIds.contains(newest.senderId) &&
            newest.timestamp > notifHelper.getLastNotifiedPrivate()
        ) {
            notifHelper.setLastNotifiedPrivate(newest.timestamp)
            val isViewingSamePartner =
                currentTab.route == "chat" && chatSubTabIndex == 1 && viewingProfileUserId == null && activePrivatePartnerId == newest.senderId
            if (!isViewingSamePartner && !notifHelper.isPrivateMuted(newest.senderId)) {
                notifHelper.showMessageNotification(
                    notificationId = newest.senderId.hashCode(),
                    title = "Tin nhắn riêng từ ${newest.senderName}",
                    body = newest.content
                )
            }
            badgeTick++
        }
    }

    val unreadGlobalCount = remember(globalMessages, currentTab.route, chatSubTabIndex, viewingProfileUserId, badgeTick) {
        if (currentTab.route == "chat" && chatSubTabIndex == 0 && viewingProfileUserId == null) 0
        else {
            val lastRead = notifHelper.getLastReadGlobal()
            globalMessages.count { it.senderId != liveSelf.id && it.timestamp > lastRead }
        }
    }

    val unreadPrivateBySender = remember(
        incomingPrivateMessages,
        activePrivatePartnerId,
        currentTab.route,
        chatSubTabIndex,
        viewingProfileUserId,
        liveSelf.blockedIds,
        badgeTick
    ) {
        incomingPrivateMessages
            .filter { msg ->
                val isCurrentlyOpen =
                    currentTab.route == "chat" && chatSubTabIndex == 1 && viewingProfileUserId == null && activePrivatePartnerId == msg.senderId
                !isCurrentlyOpen &&
                    !liveSelf.blockedIds.contains(msg.senderId) &&
                    msg.timestamp > notifHelper.getLastReadPrivate(msg.senderId)
            }
            .groupBy { it.senderId }
            .mapValues { it.value.size }
    }

    val totalUnreadChat = unreadGlobalCount + unreadPrivateBySender.values.sum()
    val totalNotifTabBadge = pendingFriendCount + unreadActivityNotifCount

    LaunchedEffect(announcement) {
        if (announcement != dismissedBannerText) {
            dismissedBannerText = null
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(if (isDark) DarkSoftBg else SoftBg)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                color = if (isDark) Color(0xFF312E81).copy(alpha = 0.35f) else Color(0xFFE0E7FF).copy(alpha = 0.65f),
                radius = size.width * 0.42f,
                center = Offset(size.width * 0.12f, size.height * 0.04f)
            )
            drawCircle(
                color = if (isDark) Color(0xFF134E4A).copy(alpha = 0.35f) else Color(0xFFCCFBF1).copy(alpha = 0.65f),
                radius = size.width * 0.36f,
                center = Offset(size.width * 0.92f, size.height * 0.03f)
            )
        }

        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 18.dp, vertical = 10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = currentTab.label,
                                fontSize = 24.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = currentTab.subtitle,
                                fontSize = 12.sp,
                                color = Color(0xFF64748B)
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            // Nút chuyển nhanh Chế độ Sáng / Tối
                            Surface(
                                shape = CircleShape,
                                color = if (isDark) Color(0xFF1E293B) else Color(0xFFEEF2FF),
                                shadowElevation = 2.dp
                            ) {
                                IconButton(
                                    onClick = { ThemeModeManager.toggle(context) },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isDark) Icons.Default.LightMode else Icons.Default.DarkMode,
                                        contentDescription = "Chế độ Sáng / Tối",
                                        tint = if (isDark) Color(0xFFFBBF24) else IndigoPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (isDark) Color(0xFF1E293B) else Color(0xFFEEF2FF),
                                shadowElevation = 2.dp
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 8.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.clickable {
                                            viewingProfileUserId = null
                                            val idx = tabs.indexOfFirst { it.route == "profile" }
                                            if (idx >= 0) selectedTabIndex = idx
                                        }
                                    ) {
                                        UserAvatarView(
                                            avatarData = liveSelf.avatarUrl,
                                            size = 26.dp,
                                            emojiFontSize = 14.sp
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = liveSelf.displayName,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isDark) Color(0xFFA5B4FC) else IndigoPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.widthIn(max = 80.dp)
                                        )
                                        VerifiedBadgeIcon(
                                            isVerified = userMetaMap[liveSelf.id]?.isVerified == true,
                                            size = 13.dp
                                        )
                                    }
                                    IconButton(
                                        onClick = onLogout,
                                        modifier = Modifier.size(30.dp)
                                    ) {
                                        Icon(
                                            Icons.AutoMirrored.Filled.Logout,
                                            contentDescription = "Đăng xuất",
                                            tint = DangerRed,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (announcement.isNotBlank() && announcement != dismissedBannerText) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Surface(
                            color = Color(0xFFFEF3C7),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "📢 $announcement",
                                    color = Color(0xFF92400E),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = { dismissedBannerText = announcement },
                                    modifier = Modifier.size(26.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = "Ẩn",
                                        tint = Color(0xFF92400E),
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (pinnedAnnouncement.active && pinnedAnnouncement.content.isNotBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Surface(
                            color = Color(0xFFE0E7FF),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.Campaign,
                                    contentDescription = null,
                                    tint = IndigoPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    if (pinnedAnnouncement.title.isNotBlank()) {
                                        Text(
                                            text = pinnedAnnouncement.title,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = IndigoPrimary
                                        )
                                    }
                                    Text(
                                        text = pinnedAnnouncement.content,
                                        fontSize = 12.sp,
                                        color = Color(0xFF1E293B)
                                    )
                                }
                            }
                        }
                    }
                }
            },
            bottomBar = {
                FloatingPillBottomBar(
                    tabs = tabs,
                    selectedIndex = selectedTabIndex,
                    badgeCounts = mapOf(
                        "chat" to totalUnreadChat,
                        "notifications" to totalNotifTabBadge,
                        "settings" to if (availableUpdate != null) 1 else 0
                    ),
                    onSelect = { idx ->
                        viewingProfileUserId = null
                        directPrivatePartnerId = null
                        selectedTabIndex = idx
                    }
                )
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                val targetProfileId = viewingProfileUserId
                if (targetProfileId != null) {
                    ProfileScreen(
                        storage = storage,
                        currentUser = liveSelf,
                        targetUserId = targetProfileId,
                        onBack = { viewingProfileUserId = null },
                        onOpenSettings = {
                            viewingProfileUserId = null
                            val idx = tabs.indexOfFirst { it.route == "settings" }
                            if (idx >= 0) selectedTabIndex = idx
                        },
                        onStartPrivateChat = { partner ->
                            viewingProfileUserId = null
                            chatSubTabIndex = 1
                            directPrivatePartnerId = partner.id
                            notifHelper.markPrivateRead(partner.id)
                            badgeTick++
                            val idx = tabs.indexOfFirst { it.route == "chat" }
                            if (idx >= 0) selectedTabIndex = idx
                        },
                        onOpenOtherProfile = { uid ->
                            viewingProfileUserId = uid
                        }
                    )
                } else {
                    when (currentTab.route) {
                        "feed" -> SocialFeedScreen(
                            storage = storage,
                            currentUser = liveSelf,
                            onOpenUserProfile = { uid -> viewingProfileUserId = uid }
                        )
                        "chat" -> GlobalChatScreen(
                            storage = storage,
                            notifHelper = notifHelper,
                            currentUser = liveSelf,
                            initialSubTab = chatSubTabIndex,
                            initialPartnerId = directPrivatePartnerId,
                            unreadGlobalCount = unreadGlobalCount,
                            unreadPrivateMap = unreadPrivateBySender,
                            onOpenUserProfile = { uid -> viewingProfileUserId = uid },
                            onSubTabChanged = { chatSubTabIndex = it },
                            onActivePrivatePartnerChange = { activePrivatePartnerId = it },
                            onReadStateChanged = { badgeTick++ }
                        )
                        "notifications" -> NotificationsScreen(
                            storage = storage,
                            currentUser = liveSelf,
                            onOpenUserProfile = { uid -> viewingProfileUserId = uid },
                            onOpenPrivateChat = { partnerId ->
                                chatSubTabIndex = 1
                                directPrivatePartnerId = partnerId
                                notifHelper.markPrivateRead(partnerId)
                                badgeTick++
                                val idx = tabs.indexOfFirst { it.route == "chat" }
                                if (idx >= 0) selectedTabIndex = idx
                            },
                            onOpenFeed = {
                                val idx = tabs.indexOfFirst { it.route == "feed" }
                                if (idx >= 0) selectedTabIndex = idx
                            }
                        )
                        "profile" -> ProfileScreen(
                            storage = storage,
                            currentUser = liveSelf,
                            targetUserId = liveSelf.id,
                            onOpenSettings = {
                                val idx = tabs.indexOfFirst { it.route == "settings" }
                                if (idx >= 0) selectedTabIndex = idx
                            },
                            onStartPrivateChat = { partner ->
                                chatSubTabIndex = 1
                                directPrivatePartnerId = partner.id
                                notifHelper.markPrivateRead(partner.id)
                                badgeTick++
                                val idx = tabs.indexOfFirst { it.route == "chat" }
                                if (idx >= 0) selectedTabIndex = idx
                            },
                            onOpenOtherProfile = { uid ->
                                viewingProfileUserId = uid
                            }
                        )
                        "donate" -> DonateScreen()
                        "settings" -> SettingsScreen(
                            storage = storage,
                            currentUser = liveSelf,
                            initialUpdateInfo = availableUpdate,
                            onUpdateStatusChanged = { availableUpdate = it },
                            onUserUpdated = onUserUpdated,
                            onLogout = onLogout
                        )
                        "admin" -> if (canAccessControlPanel) {
                            AdminDashboardScreen(storage = storage, currentUser = liveSelf)
                        }
                    }
                }
            }
        }
    }

    val release = updateDialogInfo
    if (release != null) {
        AlertDialog(
            onDismissRequest = {
                if (!isDownloadingUpdate) {
                    updateDialogInfo = null
                    updateDownloadError = null
                }
            },
            icon = {
                Icon(
                    Icons.Default.SystemUpdate,
                    contentDescription = null,
                    tint = IndigoPrimary,
                    modifier = Modifier.size(34.dp)
                )
            },
            title = {
                Text(
                    text = "Có phiên bản mới!",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 18.sp
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        color = Color(0xFFEEF2FF),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = "Phiên bản hiện tại: ${release.currentVersion}",
                                fontSize = 12.sp,
                                color = Color(0xFF475569)
                            )
                            Text(
                                text = "Phiên bản mới nhất: ${release.latestVersion}",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = EmeraldPrimary
                            )
                        }
                    }

                    if (release.releaseTitle.isNotBlank()) {
                        Text(
                            text = release.releaseTitle,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    if (release.releaseNotes.isNotBlank()) {
                        Text(
                            text = release.releaseNotes,
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
                        )
                    } else {
                        Text(
                            text = "Vui lòng cập nhật lên phiên bản mới để trải nghiệm đầy đủ tính năng và bản sửa lỗi mới nhất.",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
                        )
                    }

                    if (isDownloadingUpdate) {
                        Spacer(modifier = Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { updateDownloadProgress / 100f },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(50)),
                            color = IndigoPrimary
                        )
                        Text(
                            text = "Đang tải gói cài đặt trực tiếp: $updateDownloadProgress%",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = IndigoPrimary
                        )
                    }

                    if (!updateDownloadError.isNullOrBlank()) {
                        Text(
                            text = updateDownloadError!!,
                            fontSize = 12.sp,
                            color = DangerRed,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !isDownloadingUpdate,
                    onClick = {
                        val apkUrl = release.apkDownloadUrl
                        if (!apkUrl.isNullOrBlank()) {
                            isDownloadingUpdate = true
                            updateDownloadProgress = 0
                            updateDownloadError = null
                            scope.launch {
                                InAppUpdater.downloadAndInstallApk(
                                    context = context,
                                    apkUrl = apkUrl,
                                    onProgress = { percent ->
                                        updateDownloadProgress = percent
                                    },
                                    onError = { errMsg ->
                                        isDownloadingUpdate = false
                                        updateDownloadError = errMsg
                                    }
                                )
                                isDownloadingUpdate = false
                            }
                        } else {
                            val fallbackUrl = release.htmlUrl.ifBlank { GithubUpdateChecker.RELEASES_PAGE_URL }
                            GithubUpdateChecker.openBrowserUrl(context, fallbackUrl)
                            updateDialogInfo = null
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary)
                ) {
                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isDownloadingUpdate) "Đang tải ($updateDownloadProgress%)..." else "Cập nhật ngay",
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isDownloadingUpdate,
                    onClick = {
                        updateDialogInfo = null
                        updateDownloadError = null
                    }
                ) {
                    Text("Để sau")
                }
            }
        )
    }
}

@Composable
private fun FloatingPillBottomBar(
    tabs: List<NavTabItem>,
    selectedIndex: Int,
    badgeCounts: Map<String, Int>,
    onSelect: (Int) -> Unit
) {
    val activeGradient = Brush.linearGradient(
        colors = listOf(Color(0xFF6366F1), Color(0xFF14B8A6))
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(elevation = 14.dp, shape = RoundedCornerShape(28.dp)),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                tabs.forEachIndexed { index, item ->
                    val isSelected = index == selectedIndex
                    val unreadCount = badgeCounts[item.route] ?: 0

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .weight(1f)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { onSelect(index) }
                    ) {
                        Box(contentAlignment = Alignment.TopEnd) {
                            if (isSelected) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(activeGradient)
                                ) {
                                    Icon(
                                        imageVector = item.icon,
                                        contentDescription = item.label,
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            } else {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Icon(
                                        imageVector = item.icon,
                                        contentDescription = item.label,
                                        tint = Color(0xFF64748B),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }

                            if (unreadCount > 0) {
                                Surface(
                                    color = DangerRed,
                                    shape = CircleShape,
                                    shadowElevation = 2.dp,
                                    modifier = Modifier
                                        .offset(x = 4.dp, y = (-3).dp)
                                        .defaultMinSize(minWidth = 17.dp, minHeight = 17.dp)
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 3.dp, vertical = 1.dp)
                                    ) {
                                        Text(
                                            text = if (unreadCount > 99) "99+" else unreadCount.toString(),
                                            color = Color.White,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            lineHeight = 10.sp
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = item.label,
                            fontSize = 9.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) IndigoPrimary else Color(0xFF64748B),
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
