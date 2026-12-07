package com.calendar.io.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calendar.io.data.AppStorage
import com.calendar.io.data.GlobalAnnouncement
import com.calendar.io.data.UpgradeRepository
import com.calendar.io.data.UserPresenceInfo
import com.calendar.io.model.UserAccount
import com.calendar.io.ui.components.AdminControlUpgradesSection
import com.calendar.io.ui.theme.DangerRed
import com.calendar.io.ui.theme.IndigoPrimary
import kotlinx.coroutines.launch

data class AdminBuffRequest(
    val id: String = "",
    val requesterName: String = "",
    val targetInfo: String = "",
    val status: String = "pending"
)

@Composable
fun AdminDashboardScreen(
    storage: AppStorage,
    currentUser: UserAccount,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val allUsers by storage.observeAllUsers().collectAsState(initial = emptyList())
    val currentAnnouncement by UpgradeRepository.observeGlobalAnnouncement()
        .collectAsState(initial = GlobalAnnouncement())

    var usersPresence by remember { mutableStateOf<List<UserPresenceInfo>>(emptyList()) }
    var feedbackText by remember { mutableStateOf<String?>(null) }

    fun reloadUsers() {
        scope.launch {
            usersPresence = UpgradeRepository.getAllUsersForAdmin()
        }
    }

    LaunchedEffect(Unit) {
        reloadUsers()
    }

    val onlineCount = remember(usersPresence) {
        usersPresence.count { it.isOnlineNow() }
    }
    val bannedCount = remember(usersPresence) {
        usersPresence.count { it.isBanned }
    }

    LazyColumn(
        contentPadding = PaddingValues(bottom = 84.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxSize()
    ) {
        item {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            ) {
                AdminStatBox(
                    label = "Thành viên",
                    value = maxOf(allUsers.size, usersPresence.size).toString(),
                    modifier = Modifier.weight(1f)
                )
                AdminStatBox(
                    label = "Đang Online",
                    value = onlineCount.toString(),
                    modifier = Modifier.weight(1f)
                )
                AdminStatBox(
                    label = "Đang bị khóa",
                    value = bannedCount.toString(),
                    modifier = Modifier.weight(1f)
                )
            }
        }

        if (feedbackText != null) {
            item {
                Surface(
                    color = Color(0xFFEEF2FF),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                ) {
                    Text(
                        text = feedbackText.orEmpty(),
                        color = IndigoPrimary,
                        fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }

        item {
            AdminControlUpgradesSection(
                currentAnnouncement = currentAnnouncement,
                users = usersPresence,
                onSaveAnnouncement = { active, title, content ->
                    scope.launch {
                        val res = UpgradeRepository.saveGlobalAnnouncement(
                            active = active,
                            title = title,
                            content = content,
                            adminName = currentUser.displayName.ifBlank { "Admin" }
                        )
                        feedbackText = if (res.isSuccess) {
                            "Đã cập nhật thông báo ghim toàn ứng dụng"
                        } else {
                            res.exceptionOrNull()?.message ?: "Lỗi cập nhật thông báo"
                        }
                    }
                },
                onToggleBanUser = { userId, ban, reason ->
                    scope.launch {
                        val res = UpgradeRepository.setUserAccountBanned(
                            targetUserId = userId,
                            banned = ban,
                            reason = reason
                        )
                        if (res.isSuccess) {
                            feedbackText = if (ban) "Đã khóa tài khoản thành viên" else "Đã mở khóa tài khoản"
                            reloadUsers()
                        } else {
                            feedbackText = res.exceptionOrNull()?.message ?: "Không thể cập nhật trạng thái tài khoản"
                        }
                    }
                }
            )
        }
    }
}

@Composable
fun AdminStatBox(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        color = Color.White,
        shape = RoundedCornerShape(14.dp),
        tonalElevation = 2.dp,
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp)
        ) {
            Text(
                text = value,
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
                color = IndigoPrimary
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = label,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun BuffRequestItemCard(
    request: AdminBuffRequest,
    onApprove: () -> Unit,
    onReject: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(12.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = request.requesterName.ifBlank { "Người dùng" },
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp
                )
                if (request.targetInfo.isNotBlank()) {
                    Text(
                        text = request.targetInfo,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = "Trạng thái: ${request.status}",
                    fontSize = 11.sp,
                    color = IndigoPrimary
                )
            }
            IconButton(onClick = onApprove) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = "Duyệt",
                    tint = IndigoPrimary
                )
            }
            IconButton(onClick = onReject) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Từ chối",
                    tint = DangerRed
                )
            }
        }
    }
}
