package com.calendar.io

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.calendar.io.data.ForceUpdateState
import com.calendar.io.data.GlobalAnnouncement
import com.calendar.io.data.MaintenanceState
import com.calendar.io.data.UpgradeRepository
import com.calendar.io.data.isAppVersionBelowMinimum
import com.calendar.io.model.UserAccount
import com.calendar.io.model.UserRole
import com.calendar.io.ui.components.UserAvatarView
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
import com.calendar.io.ui.theme.FacebookBlue
import com.calendar.io.ui.theme.FacebookDividerDark
import com.calendar.io.ui.theme.FacebookDividerLight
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
    val icon: ImageVector,
    val outlinedIcon: ImageVector = icon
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
                val forceUpdateState by storage.observeForceUpdateState().collectAsState(initial = ForceUpdateState())
                val installedVersion = remember { GithubUpdateChecker.getCurrentAppVersion(context) }
                val isForceUpdateRequired = remember(installedVersion, forceUpdateState.minRequiredVersion) {
                    isAppVersionBelowMinimum(installedVersion, forceUpdateState.minRequiredVersion)
                }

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

                if (isForceUpdateRequired) {
                    ForceUpdateBlockingScreen(
                        installedVersion = installedVersion,
                        forceUpdateState = forceUpdateState
                    )
                } else if (currentUser == null) {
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

                if (!isForceUpdateRequired && systemPopupMessage != null) {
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
private fun ForceUpdateBlockingScreen(
    installedVersion: String,
    forceUpdateState: ForceUpdateState
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isDark = ThemeModeManager.isDarkTheme.value

    var releaseInfo by remember { mutableStateOf<GithubReleaseInfo?>(null) }
    var isCheckingRelease by remember { mutableStateOf(false) }
    var isDownloading by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableIntStateOf(0) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    BackHandler(enabled = true) {}

    LaunchedEffect(Unit) {
        isCheckingRelease = true
        GithubUpdateChecker.checkForUpdate(context)
            .onSuccess { info -> releaseInfo = info }
        isCheckingRelease = false
    }

    val requiredLabel = remember(forceUpdateState.minRequiredVersion) {
        val clean = forceUpdateState.minRequiredVersion.trim().removePrefix("v").removePrefix("V")
        if (clean.isNotBlank()) "v$clean" else "mới nhất"
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(if (isDark) DarkSoftBg else SoftBg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(22.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(6.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = IndigoPrimary.copy(alpha = 0.14f),
                    modifier = Modifier.size(72.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.SystemUpdate,
                            contentDescription = null,
                            tint = IndigoPrimary,
                            modifier = Modifier.size(38.dp)
                        )
                    }
                }

                Text(
                    text = "Yêu cầu cập nhật ứng dụng",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )

                Text(
                    text = forceUpdateState.message,
                    fontSize = 13.sp,
                    color = Color(0xFF64748B),
                    textAlign = TextAlign.Center
                )

                Surface(
                    color = Color(0xFFE7F3FF),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Phiên bản hiện tại: v${installedVersion.removePrefix("v").removePrefix("V")}",
                            fontSize = 12.sp,
                            color = Color(0xFF475569)
                        )
                        Text(
                            text = "Phiên bản yêu cầu tối thiểu: $requiredLabel",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = DangerRed
                        )
                        if (!releaseInfo?.latestVersion.isNullOrBlank()) {
                            Text(
                                text = "Phiên bản mới nhất trên máy chủ: ${releaseInfo!!.latestVersion}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = EmeraldPrimary
                            )
                        }
                    }
                }

                if (!releaseInfo?.releaseNotes.isNullOrBlank()) {
                    Text(
                        text = releaseInfo!!.releaseNotes,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (isDownloading) {
                    LinearProgressIndicator(
                        progress = { downloadProgress / 100f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(50)),
                        color = IndigoPrimary
                    )
                    Text(
                        text = "Đang tải gói cài đặt APK: $downloadProgress%",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = IndigoPrimary
                    )
                }

                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage!!,
                        fontSize = 12.sp,
                        color = DangerRed,
                        textAlign = TextAlign.Center
                    )
                }

                Button(
                    enabled = !isDownloading && !isCheckingRelease,
                    onClick = {
                        errorMessage = null
                        val directApkUrl = forceUpdateState.apkUrl
                            .takeIf { it.startsWith("http://") || it.startsWith("https://") }
                            ?: releaseInfo?.apkDownloadUrl

                        if (!directApkUrl.isNullOrBlank()) {
                            isDownloading = true
                            downloadProgress = 0
                            scope.launch {
                                InAppUpdater.downloadAndInstallApk(
                                    context = context,
                                    apkUrl = directApkUrl,
                                    onProgress = { percent -> downloadProgress = percent },
                                    onError = { errMsg ->
                                        isDownloading = false
                                        errorMessage = errMsg
                                    }
                                )
                                isDownloading = false
                            }
                        } else {
                            val fallbackUrl = releaseInfo?.htmlUrl?.takeIf { it.isNotBlank() }
                                ?: GithubUpdateChecker.RELEASES_PAGE_URL
                            GithubUpdateChecker.openBrowserUrl(context, fallbackUrl)
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    if (isDownloading || isCheckingRelease) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isDownloading) "Đang tải ($downloadProgress%)..." else "Đang tìm bản cập nhật...",
                            fontWeight = FontWeight.Bold
                        )
                    } else {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Cập nhật ngay", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    }
                }

                OutlinedButton(
                    enabled = !isDownloading && !isCheckingRelease,
                    onClick = {
                        errorMessage = null
                        isCheckingRelease = true
                        scope.launch {
                            GithubUpdateChecker.checkForUpdate(context)
                                .onSuccess { info -> releaseInfo = info }
                                .onFailure { err -> errorMessage = err.message }
                            isCheckingRelease = false
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Kiểm tra lại bản cập nhật", fontSize = 12.sp, fontWeight = FontWeight.Bold)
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
    val liveSelfDoc by storage.observeCurrentUserDoc(currentUser.id).collectAsState(initial = currentUser)
    val liveSelf = remember(allUsers, liveSelfDoc, currentUser) {
        allUsers.find { it.id == currentUser.id } ?: liveSelfDoc ?: currentUser
    }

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
            add(NavTabItem("feed", "Bảng tin", "Mạng xã hội cộng đồng", Icons.Filled.Home, Icons.Outlined.Home))
            add(NavTabItem("chat", "Chat", "Chat Chung • Chat Riêng • Nhóm", Icons.Filled.Forum, Icons.Outlined.Forum))
            add(NavTabItem("notifications", "Thông báo", "Kết bạn, tin nhắn & tương tác", Icons.Filled.Notifications, Icons.Outlined.Notifications))
            add(NavTabItem("donate", "Donate", "Ủng hộ phát triển ứng dụng", Icons.Filled.Favorite, Icons.Outlined.FavoriteBorder))
            add(NavTabItem("settings", "Cài đặt", "Chỉnh sửa Profile & bảo mật", Icons.Filled.Settings, Icons.Outlined.Settings))
            if (liveSelf.role == UserRole.ADMIN) {
                add(NavTabItem("admin", "Admin", "Quản trị hệ thống Cloud", Icons.Filled.AdminPanelSettings, Icons.Outlined.AdminPanelSettings))
            } else if (liveSelf.role == UserRole.COLLABORATOR) {
                add(NavTabItem("admin", "CTV", "Bảng theo dõi thành viên", Icons.Filled.AdminPanelSettings, Icons.Outlined.AdminPanelSettings))
            }
            add(NavTabItem("profile", "Cá nhân", "Trang cá nhân & bài viết", Icons.Filled.AccountCircle, Icons.Outlined.AccountCircle))
        }
    }

    var selectedTabIndex by remember { mutableIntStateOf(0) }
    val currentTab = tabs.getOrElse(selectedTabIndex) { tabs.first() }
    val announcement by storage.observeSystemAnnouncement().collectAsState(initial = "")
    var dismissedBannerText by remember { mutableStateOf<String?>(null) }

    var showHeaderMenu by remember { mutableStateOf(false) }
    var feedSearchExpanded by remember { mutableStateOf(false) }
    var feedCreatePostSignal by remember { mutableIntStateOf(0) }
    var feedOpenGroupsSignal by remember { mutableIntStateOf(0) }
    var feedToggleBookmarkedSignal by remember { mutableIntStateOf(0) }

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

    val topSurfaceColor = MaterialTheme.colorScheme.surface
    val topIconTint = MaterialTheme.colorScheme.onSurface
    val dividerColor = if (isDark) FacebookDividerDark else FacebookDividerLight

    Scaffold(
        containerColor = if (isDark) DarkSoftBg else SoftBg,
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(topSurfaceColor)
                    .statusBarsPadding()
            ) {
                // Hàng 1: [≡] [Tên tab kiểu logo Facebook] ... [+] [🔍] [💬]
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box {
                        IconButton(
                            onClick = { showHeaderMenu = true },
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Menu,
                                contentDescription = "Menu",
                                tint = topIconTint,
                                modifier = Modifier.size(28.dp)
                            )
                        }

                        DropdownMenu(
                            expanded = showHeaderMenu,
                            onDismissRequest = { showHeaderMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = if (isDark) "Chuyển chế độ Sáng" else "Chuyển chế độ Tối",
                                        fontWeight = FontWeight.SemiBold
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (isDark) Icons.Default.LightMode else Icons.Default.DarkMode,
                                        contentDescription = null,
                                        tint = if (isDark) Color(0xFFFBBF24) else FacebookBlue
                                    )
                                },
                                onClick = {
                                    showHeaderMenu = false
                                    ThemeModeManager.toggle(context)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Hội nhóm cộng đồng", fontWeight = FontWeight.SemiBold) },
                                leadingIcon = {
                                    Icon(Icons.Default.Groups, contentDescription = null, tint = FacebookBlue)
                                },
                                onClick = {
                                    showHeaderMenu = false
                                    viewingProfileUserId = null
                                    val feedIdx = tabs.indexOfFirst { it.route == "feed" }
                                    if (feedIdx >= 0) selectedTabIndex = feedIdx
                                    feedOpenGroupsSignal++
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Bài viết đã lưu", fontWeight = FontWeight.SemiBold) },
                                leadingIcon = {
                                    Icon(Icons.Default.Bookmark, contentDescription = null, tint = Color(0xFFF59E0B))
                                },
                                onClick = {
                                    showHeaderMenu = false
                                    viewingProfileUserId = null
                                    val feedIdx = tabs.indexOfFirst { it.route == "feed" }
                                    if (feedIdx >= 0) selectedTabIndex = feedIdx
                                    feedToggleBookmarkedSignal++
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Cài đặt & Bảo mật", fontWeight = FontWeight.SemiBold) },
                                leadingIcon = {
                                    Icon(Icons.Default.Settings, contentDescription = null, tint = topIconTint)
                                },
                                onClick = {
                                    showHeaderMenu = false
                                    viewingProfileUserId = null
                                    val idx = tabs.indexOfFirst { it.route == "settings" }
                                    if (idx >= 0) selectedTabIndex = idx
                                }
                            )
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("Đăng xuất (${liveSelf.displayName})", color = DangerRed, fontWeight = FontWeight.Bold) },
                                leadingIcon = {
                                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = DangerRed)
                                },
                                onClick = {
                                    showHeaderMenu = false
                                    onLogout()
                                }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(2.dp))

                    // Giữ nguyên tên tab hiện tại, hiển thị đậm màu xanh kiểu logo Facebook
                    Text(
                        text = currentTab.label,
                        fontSize = 27.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.6).sp,
                        color = FacebookBlue,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    // Nút [+] tạo bài viết nhanh
                    IconButton(
                        onClick = {
                            viewingProfileUserId = null
                            val feedIdx = tabs.indexOfFirst { it.route == "feed" }
                            if (feedIdx >= 0) selectedTabIndex = feedIdx
                            feedCreatePostSignal++
                        },
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AddBox,
                            contentDescription = "Tạo bài viết",
                            tint = topIconTint,
                            modifier = Modifier.size(26.dp)
                        )
                    }

                    // Nút [🔍] tìm kiếm
                    IconButton(
                        onClick = {
                            viewingProfileUserId = null
                            val feedIdx = tabs.indexOfFirst { it.route == "feed" }
                            if (feedIdx >= 0 && selectedTabIndex != feedIdx) {
                                selectedTabIndex = feedIdx
                                feedSearchExpanded = true
                            } else {
                                feedSearchExpanded = !feedSearchExpanded
                            }
                        },
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = "Tìm kiếm",
                            tint = if (feedSearchExpanded && currentTab.route == "feed") FacebookBlue else topIconTint,
                            modifier = Modifier.size(27.dp)
                        )
                    }

                    // Nút Messenger / Chat nhanh kèm badge đỏ
                    Box(contentAlignment = Alignment.TopEnd) {
                        IconButton(
                            onClick = {
                                viewingProfileUserId = null
                                directPrivatePartnerId = null
                                val chatIdx = tabs.indexOfFirst { it.route == "chat" }
                                if (chatIdx >= 0) selectedTabIndex = chatIdx
                            },
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.MarkChatUnread,
                                contentDescription = "Chat",
                                tint = if (currentTab.route == "chat") FacebookBlue else topIconTint,
                                modifier = Modifier.size(25.dp)
                            )
                        }
                        if (totalUnreadChat > 0) {
                            Surface(
                                color = DangerRed,
                                shape = CircleShape,
                                modifier = Modifier
                                    .offset(x = (-3).dp, y = 4.dp)
                                    .defaultMinSize(minWidth = 17.dp, minHeight = 17.dp)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                ) {
                                    Text(
                                        text = if (totalUnreadChat > 99) "99+" else totalUnreadChat.toString(),
                                        color = Color.White,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        lineHeight = 10.sp
                                    )
                                }
                            }
                        }
                    }
                }

                // Hàng 2: Thanh điều hướng Icon kiểu Facebook (không có bottom bar che màn hình)
                FacebookTopNavigationBar(
                    tabs = tabs,
                    selectedIndex = selectedTabIndex,
                    currentUser = liveSelf,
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

                HorizontalDivider(color = dividerColor, thickness = 1.dp)

                // Thông báo hệ thống chạy phía trên nếu Admin đang phát
                if (announcement.isNotBlank() && announcement != dismissedBannerText) {
                    Surface(
                        color = Color(0xFFFEF3C7),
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
                    Surface(
                        color = Color(0xFFE7F3FF),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.Campaign,
                                contentDescription = null,
                                tint = FacebookBlue,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                if (pinnedAnnouncement.title.isNotBlank()) {
                                    Text(
                                        text = pinnedAnnouncement.title,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = FacebookBlue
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
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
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
                        onOpenUserProfile = { uid -> viewingProfileUserId = uid },
                        externalSearchVisible = feedSearchExpanded,
                        onExternalSearchVisibleChange = { feedSearchExpanded = it },
                        externalCreatePostSignal = feedCreatePostSignal,
                        externalOpenGroupsSignal = feedOpenGroupsSignal,
                        externalToggleBookmarkedSignal = feedToggleBookmarkedSignal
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
                        color = Color(0xFFE7F3FF),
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
private fun FacebookTopNavigationBar(
    tabs: List<NavTabItem>,
    selectedIndex: Int,
    currentUser: UserAccount,
    badgeCounts: Map<String, Int>,
    onSelect: (Int) -> Unit
) {
    val inactiveTint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(46.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        tabs.forEachIndexed { index, item ->
            val isSelected = index == selectedIndex
            val unreadCount = badgeCounts[item.route] ?: 0

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onSelect(index) }
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    Box(contentAlignment = Alignment.TopEnd) {
                        if (item.route == "profile") {
                            Box(
                                modifier = Modifier
                                    .size(29.dp)
                                    .clip(CircleShape)
                                    .border(
                                        width = if (isSelected) 2.dp else 1.dp,
                                        color = if (isSelected) FacebookBlue else Color(0xFFCBD5E1),
                                        shape = CircleShape
                                    )
                                    .padding(1.dp)
                            ) {
                                UserAvatarView(
                                    avatarData = currentUser.avatarUrl,
                                    size = 27.dp,
                                    emojiFontSize = 13.sp
                                )
                            }
                        } else {
                            Icon(
                                imageVector = if (isSelected) item.icon else item.outlinedIcon,
                                contentDescription = item.label,
                                tint = if (isSelected) FacebookBlue else inactiveTint,
                                modifier = Modifier.size(26.dp)
                            )
                        }

                        if (unreadCount > 0) {
                            Surface(
                                color = DangerRed,
                                shape = CircleShape,
                                modifier = Modifier
                                    .offset(x = 7.dp, y = (-4).dp)
                                    .defaultMinSize(minWidth = 16.dp, minHeight = 16.dp)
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
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.72f)
                        .height(2.5.dp)
                        .clip(RoundedCornerShape(topStart = 2.dp, topEnd = 2.dp))
                        .background(if (isSelected) FacebookBlue else Color.Transparent)
                )
            }
        }
    }
}
