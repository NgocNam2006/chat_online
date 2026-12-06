package com.calendar.io

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calendar.io.data.AppStorage
import com.calendar.io.model.UserAccount
import com.calendar.io.model.UserRole
import com.calendar.io.ui.screens.*
import com.calendar.io.ui.theme.AmberAccent
import com.calendar.io.ui.theme.DangerRed
import com.calendar.io.ui.theme.EmeraldPrimary
import com.calendar.io.ui.theme.LichNganSachTheme

data class NavTabItem(
    val route: String,
    val label: String,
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
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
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
            add(NavTabItem("calendar", "Lịch", Icons.Default.CalendarMonth))
            add(NavTabItem("budget", "Ngân sách", Icons.Default.AccountBalanceWallet))
            add(NavTabItem("chat", "Chat Tổng", Icons.Default.Forum))
            add(NavTabItem("alarm", "Báo thức", Icons.Default.Alarm))
            add(NavTabItem("video", "Tải video", Icons.Default.VideoLibrary))
            add(NavTabItem("donate", "Donate", Icons.Default.Favorite))
            add(NavTabItem("settings", "Cài đặt", Icons.Default.Settings))
            if (isAdmin) {
                add(NavTabItem("admin", "Admin", Icons.Default.AdminPanelSettings))
            }
        }
    }

    var selectedTabIndex by remember { mutableIntStateOf(0) }
    val announcement by storage.observeSystemAnnouncement().collectAsState(initial = "")

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = currentUser.displayName,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            val roleColor = when (currentUser.role) {
                                UserRole.ADMIN -> DangerRed
                                UserRole.GUEST -> AmberAccent
                                UserRole.USER -> EmeraldPrimary
                            }
                            Surface(
                                color = roleColor.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = currentUser.role.label,
                                    color = roleColor,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    },
                    actions = {
                        IconButton(onClick = onLogout) {
                            Icon(
                                Icons.AutoMirrored.Filled.Logout,
                                contentDescription = "Đăng xuất",
                                tint = DangerRed
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.White)
                )

                if (announcement.isNotBlank()) {
                    Surface(
                        color = Color(0xFFFEF3C7),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "📢 $announcement",
                            color = Color(0xFF92400E),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        },
        bottomBar = {
            NavigationBar(
                containerColor = Color.White,
                tonalElevation = 6.dp
            ) {
                tabs.forEachIndexed { index, item ->
                    NavigationBarItem(
                        selected = selectedTabIndex == index,
                        onClick = { selectedTabIndex = index },
                        icon = { Icon(item.icon, contentDescription = item.label) },
                        label = {
                            Text(
                                text = item.label,
                                fontSize = 9.sp,
                                maxLines = 1
                            )
                        },
                        alwaysShowLabel = true
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            val currentRoute = tabs.getOrNull(selectedTabIndex)?.route ?: "calendar"
            when (currentRoute) {
                "calendar" -> CalendarScreen(storage = storage, userId = currentUser.id)
                "budget" -> BudgetScreen(storage = storage, userId = currentUser.id)
                "chat" -> GlobalChatScreen(storage = storage, currentUser = currentUser)
                "alarm" -> AlarmScreen(storage = storage, userId = currentUser.id)
                "video" -> DownloaderScreen()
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
