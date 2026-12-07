package com.calendar.io

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.calendar.io.data.AppStorage
import com.calendar.io.data.MaintenanceState
import com.calendar.io.model.UserAccount
import com.calendar.io.model.UserRole
import com.calendar.io.ui.components.UserAvatarView
import com.calendar.io.ui.screens.AdminDashboardScreen
import com.calendar.io.ui.screens.AuthScreen
import com.calendar.io.ui.screens.DonateScreen
import com.calendar.io.ui.screens.GlobalChatScreen
import com.calendar.io.ui.screens.SettingsScreen
import com.calendar.io.ui.theme.DangerRed
import com.calendar.io.ui.theme.IndigoPrimary
import com.calendar.io.ui.theme.LichNganSachTheme
import com.calendar.io.ui.theme.SoftBg

data class NavTabItem(
    val route: String,
    val label: String,
    val subtitle: String,
    val icon: ImageVector
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            LichNganSachTheme {
                val context = LocalContext.current
                val storage = remember { AppStorage(context) }
                var currentUser by remember { mutableStateOf(storage.getCurrentSession()) }
                val maintenanceState by storage.observeMaintenanceState().collectAsState(initial = MaintenanceState())
                var maintenancePopupMessage by remember { mutableStateOf<String?>(null) }

                LaunchedEffect(maintenanceState.isEnabled, maintenanceState.message, currentUser) {
                    val user = currentUser
                    if (maintenanceState.isEnabled && user != null && user.role != UserRole.ADMIN) {
                        maintenancePopupMessage = maintenanceState.message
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
                        currentUser = currentUser!!,
                        onUserUpdated = { updated -> currentUser = updated },
                        onLogout = {
                            storage.logout()
                            currentUser = null
                        }
                    )
                }

                if (maintenancePopupMessage != null) {
                    AlertDialog(
                        onDismissRequest = { maintenancePopupMessage = null },
                        icon = {
                            Icon(
                                Icons.Default.Engineering,
                                contentDescription = null,
                                tint = DangerRed,
                                modifier = Modifier.size(32.dp)
                            )
                        },
                        title = {
                            Text(
                                text = "Thông báo bảo trì máy chủ",
                                fontWeight = FontWeight.Bold
                            )
                        },
                        text = {
                            Text(text = maintenancePopupMessage!!)
                        },
                        confirmButton = {
                            Button(
                                onClick = { maintenancePopupMessage = null },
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
    currentUser: UserAccount,
    onUserUpdated: (UserAccount) -> Unit,
    onLogout: () -> Unit
) {
    val isAdmin = currentUser.role == UserRole.ADMIN
    val tabs = remember(isAdmin) {
        buildList {
            add(NavTabItem("chat_public", "Chat Chung", "Phòng trò chuyện cộng đồng", Icons.Default.Forum))
            add(NavTabItem("chat_private", "Chat Riêng", "Nhắn tin & xem Profile thành viên", Icons.Default.PersonSearch))
            add(NavTabItem("donate", "Donate", "Ủng hộ phát triển ứng dụng", Icons.Default.Favorite))
            add(NavTabItem("settings", "Cài đặt", "Chỉnh sửa Profile & bảo mật", Icons.Default.Settings))
            if (isAdmin) {
                add(NavTabItem("admin", "Admin", "Quản trị hệ thống Cloud", Icons.Default.AdminPanelSettings))
            }
        }
    }

    var selectedTabIndex by remember { mutableIntStateOf(0) }
    val currentTab = tabs.getOrElse(selectedTabIndex) { tabs.first() }
    val announcement by storage.observeSystemAnnouncement().collectAsState(initial = "")
    var dismissedBannerText by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(announcement) {
        if (announcement != dismissedBannerText) {
            dismissedBannerText = null
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SoftBg)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                color = Color(0xFFE0E7FF).copy(alpha = 0.65f),
                radius = size.width * 0.42f,
                center = Offset(size.width * 0.12f, size.height * 0.04f)
            )
            drawCircle(
                color = Color(0xFFCCFBF1).copy(alpha = 0.65f),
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
                                fontSize = 26.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF0F172A)
                            )
                            Text(
                                text = currentTab.subtitle,
                                fontSize = 13.sp,
                                color = Color(0xFF64748B)
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(50),
                            color = Color(0xFFEEF2FF),
                            shadowElevation = 2.dp
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 8.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                UserAvatarView(
                                    avatarData = currentUser.avatarUrl,
                                    size = 26.dp,
                                    emojiFontSize = 14.sp
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = currentUser.displayName,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = IndigoPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.widthIn(max = 95.dp)
                                )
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
                }
            },
            bottomBar = {
                FloatingPillBottomBar(
                    tabs = tabs,
                    selectedIndex = selectedTabIndex,
                    onSelect = { selectedTabIndex = it }
                )
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                when (currentTab.route) {
                    "chat_public" -> GlobalChatScreen(
                        storage = storage,
                        currentUser = currentUser,
                        initialSubTab = 0
                    )
                    "chat_private" -> GlobalChatScreen(
                        storage = storage,
                        currentUser = currentUser,
                        initialSubTab = 1
                    )
                    "donate" -> DonateScreen()
                    "settings" -> SettingsScreen(
                        storage = storage,
                        currentUser = currentUser,
                        onUserUpdated = onUserUpdated,
                        onLogout = onLogout
                    )
                    "admin" -> if (isAdmin) {
                        AdminDashboardScreen(storage = storage, currentUser = currentUser)
                    }
                }
            }
        }
    }
}

@Composable
private fun FloatingPillBottomBar(
    tabs: List<NavTabItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit
) {
    val activeGradient = Brush.linearGradient(
        colors = listOf(Color(0xFF6366F1), Color(0xFF14B8A6))
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(elevation = 14.dp, shape = RoundedCornerShape(28.dp)),
            shape = RoundedCornerShape(28.dp),
            color = Color.White
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                tabs.forEachIndexed { index, item ->
                    val isSelected = index == selectedIndex
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .weight(1f)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { onSelect(index) }
                    ) {
                        if (isSelected) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(activeGradient)
                            ) {
                                Icon(
                                    imageVector = item.icon,
                                    contentDescription = item.label,
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        } else {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.size(44.dp)
                            ) {
                                Icon(
                                    imageVector = item.icon,
                                    contentDescription = item.label,
                                    tint = Color(0xFF64748B),
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = item.label,
                            fontSize = 10.sp,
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
