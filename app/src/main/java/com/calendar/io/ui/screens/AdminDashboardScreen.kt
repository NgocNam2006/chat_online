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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calendar.io.data.GlobalAnnouncement
import com.calendar.io.data.UpgradeRepository
import com.calendar.io.data.UserPresenceInfo
import com.calendar.io.ui.components.AdminControlUpgradesSection
import kotlinx.coroutines.launch

data class AdminBuffRequest(
    val id: String = "",
    val requesterName: String = "",
    val targetInfo: String = "",
    val status: String = "pending"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminDashboardScreen(
    adminName: String = "Admin",
    totalUsersCount: Int = 0,
    totalPostsCount: Int = 0,
    totalMessagesCount: Int = 0,
    buffRequests: List<AdminBuffRequest> = emptyList(),
    onApproveBuffRequest: (AdminBuffRequest) -> Unit = {},
    onRejectBuffRequest: (AdminBuffRequest) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val currentAnnouncement by UpgradeRepository.observeGlobalAnnouncement()
        .collectAsState(initial = GlobalAnnouncement())
    var users by remember { mutableStateOf<List<UserPresenceInfo>>(emptyList()) }
    var feedbackText by remember { mutableStateOf<String?>(null) }

    fun reloadUsers() {
        scope.launch {
            users = UpgradeRepository.getAllUsersForAdmin()
        }
    }

    LaunchedEffect(Unit) {
        reloadUsers()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Bảng điều khiển Admin",
                        fontWeight = FontWeight.Bold
                    )
                }
            )
        },
        modifier = modifier
    ) { innerPadding ->
        LazyColumn(
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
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
                        value = if (totalUsersCount > 0) totalUsersCount.toString() else users.size.toString(),
                        modifier = Modifier.weight(1f)
                    )
                    AdminStatBox(
                        label = "Bài viết",
                        value = totalPostsCount.toString(),
                        modifier = Modifier.weight(1f)
                    )
                    AdminStatBox(
                        label = "Tin nhắn",
                        value = totalMessagesCount.toString(),
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (feedbackText != null) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                    ) {
                        Text(
                            text = feedbackText.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }

            if (buffRequests.isNotEmpty()) {
                item {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                    ) {
                        Text(
                            text = "Yêu cầu hỗ trợ / Buff (${buffRequests.size})",
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleMedium
                        )
                        buffRequests.forEach { req ->
                            BuffRequestItemCard(
                                request = req,
                                onApprove = { onApproveBuffRequest(req) },
                                onReject = { onRejectBuffRequest(req) }
                            )
                        }
                    }
                }
            }

            item {
                AdminControlUpgradesSection(
                    currentAnnouncement = currentAnnouncement,
                    users = users,
                    onSaveAnnouncement = { active, title, content ->
                        scope.launch {
                            val res = UpgradeRepository.saveGlobalAnnouncement(
                                active = active,
                                title = title,
                                content = content,
                                adminName = adminName
                            )
                            feedbackText = if (res.isSuccess) {
                                "Đã cập nhật thông báo toàn ứng dụng"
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
                                feedbackText = if (ban) "Đã khóa tài khoản" else "Đã mở khóa tài khoản"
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
}

@Composable
fun AdminStatBox(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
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
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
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
                    color = MaterialTheme.colorScheme.primary
                )
            }
            IconButton(onClick = onApprove) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = "Duyệt",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            IconButton(onClick = onReject) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Từ chối",
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}
