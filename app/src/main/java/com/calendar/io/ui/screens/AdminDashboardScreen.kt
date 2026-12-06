package com.calendar.io.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calendar.io.data.AppStorage
import com.calendar.io.data.MaintenanceState
import com.calendar.io.model.UserAccount
import com.calendar.io.model.UserRole
import com.calendar.io.ui.theme.AmberAccent
import com.calendar.io.ui.theme.DangerRed
import com.calendar.io.ui.theme.EmeraldPrimary
import kotlinx.coroutines.launch

@Composable
fun AdminDashboardScreen(
    storage: AppStorage,
    currentUser: UserAccount
) {
    val users by storage.observeAllUsers().collectAsState(initial = emptyList())
    val chatMessages by storage.observeGlobalChat().collectAsState(initial = emptyList())
    val liveBanner by storage.observeSystemAnnouncement().collectAsState(initial = "")
    val maintenanceState by storage.observeMaintenanceState().collectAsState(initial = MaintenanceState())

    var announcementInput by remember(liveBanner) { mutableStateOf(liveBanner) }
    var savedBannerToast by remember { mutableStateOf(false) }

    var maintEnabled by remember(maintenanceState.isEnabled) { mutableStateOf(maintenanceState.isEnabled) }
    var maintMessageInput by remember(maintenanceState.message) { mutableStateOf(maintenanceState.message) }
    var savedMaintToast by remember { mutableStateOf(false) }

    val scope = rememberCoroutineScope()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF8FAFC))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    Text(
                        text = "Admin Dashboard Online",
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF0F172A)
                    )
                    Text(
                        text = "Quản trị tài khoản & phòng Chat Tổng thời gian thực",
                        fontSize = 13.sp,
                        color = Color(0xFF64748B)
                    )
                }
                Surface(
                    color = DangerRed.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        text = "CLOUD ADMIN",
                        color = DangerRed,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatCard(
                    title = "Thành viên Cloud",
                    value = "${users.size}",
                    icon = Icons.Default.Group,
                    color = EmeraldPrimary,
                    modifier = Modifier.weight(1f)
                )
                StatCard(
                    title = "Tin nhắn Chat",
                    value = "${chatMessages.size}",
                    icon = Icons.Default.Forum,
                    color = Color(0xFF2563EB),
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Khối Bảo trì máy chủ
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (maintEnabled) Color(0xFFFEF2F2) else Color.White
                ),
                elevation = CardDefaults.cardElevation(2.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                Icons.Default.Engineering,
                                contentDescription = null,
                                tint = if (maintEnabled) DangerRed else AmberAccent
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "Bảo trì máy chủ",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = if (maintEnabled) DangerRed else Color(0xFF0F172A)
                                )
                                Text(
                                    text = if (maintEnabled) "ĐANG BẬT: Thành viên & Guest bị đẩy ra cổng đăng nhập"
                                    else "Tắt: Mọi thành viên truy cập bình thường",
                                    fontSize = 11.sp,
                                    color = if (maintEnabled) DangerRed else Color.Gray
                                )
                            }
                        }
                        Switch(
                            checked = maintEnabled,
                            onCheckedChange = { checked ->
                                maintEnabled = checked
                                savedMaintToast = false
                                scope.launch {
                                    storage.setMaintenanceStateOnline(checked, maintMessageInput)
                                    savedMaintToast = true
                                }
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = DangerRed
                            )
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedTextField(
                        value = maintMessageInput,
                        onValueChange = { maintMessageInput = it; savedMaintToast = false },
                        label = { Text("Thông báo bảo trì riêng gửi tới thành viên") },
                        placeholder = { Text("Nhập lý do hoặc thời gian dự kiến hoàn tất...") },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        minLines = 2
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (savedMaintToast) "Đã cập nhật trạng thái bảo trì!" else "Chỉ Admin vẫn ở lại được trong app",
                            fontSize = 12.sp,
                            color = if (savedMaintToast) EmeraldPrimary else Color.Gray
                        )
                        Button(
                            onClick = {
                                scope.launch {
                                    storage.setMaintenanceStateOnline(maintEnabled, maintMessageInput)
                                    savedMaintToast = true
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (maintEnabled) DangerRed else EmeraldPrimary
                            )
                        ) {
                            Text("Lưu bảo trì")
                        }
                    }
                }
            }
        }

        // Khối Live Banner
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(2.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Thông báo toàn hệ thống (Live Banner)",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = announcementInput,
                        onValueChange = { announcementInput = it; savedBannerToast = false },
                        placeholder = { Text("Nhập thông báo đẩy realtime cho mọi thiết bị...") },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (savedBannerToast) "Đã đồng bộ thông báo lên Cloud!" else "Để trống để ẩn banner",
                            fontSize = 12.sp,
                            color = if (savedBannerToast) EmeraldPrimary else Color.Gray
                        )
                        Button(
                            onClick = {
                                scope.launch {
                                    storage.setSystemAnnouncementOnline(announcementInput)
                                    savedBannerToast = true
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                        ) {
                            Text("Phát thông báo")
                        }
                    }
                }
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(2.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Dọn dẹp kênh Chat Tổng", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text("Xóa toàn bộ tin nhắn trên Firestore", fontSize = 12.sp, color = Color.Gray)
                    }
                    OutlinedButton(
                        onClick = { scope.launch { storage.clearAllChatOnline() } },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = DangerRed)
                    ) {
                        Icon(Icons.Default.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Xóa Chat")
                    }
                }
            }
        }

        item {
            Text(
                text = "Danh sách tài khoản Online (${users.size})",
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = Color(0xFF0F172A)
            )
        }

        items(users, key = { it.id }) { user ->
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(1.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = user.displayName,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(
                                color = if (user.role == UserRole.ADMIN) DangerRed.copy(alpha = 0.12f)
                                else EmeraldPrimary.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = user.role.name,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (user.role == UserRole.ADMIN) DangerRed else EmeraldPrimary,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            if (user.isBanned) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("BỊ KHÓA", color = DangerRed, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        Text(
                            text = "@${user.username}",
                            fontSize = 12.sp,
                            color = Color(0xFF64748B)
                        )
                    }

                    if (!user.username.equals("admin", ignoreCase = true) && user.id != currentUser.id) {
                        Row {
                            IconButton(onClick = {
                                scope.launch { storage.toggleUserRoleOnline(user.id, user.role) }
                            }) {
                                Icon(
                                    Icons.Default.AdminPanelSettings,
                                    contentDescription = "Đổi quyền Admin/User",
                                    tint = AmberAccent
                                )
                            }
                            IconButton(onClick = {
                                scope.launch { storage.toggleUserBanOnline(user.id, user.isBanned) }
                            }) {
                                Icon(
                                    if (user.isBanned) Icons.Default.LockOpen else Icons.Default.Block,
                                    contentDescription = "Khóa/Mở khóa",
                                    tint = if (user.isBanned) EmeraldPrimary else DangerRed
                                )
                            }
                            IconButton(onClick = {
                                scope.launch { storage.deleteUserRecordOnline(user.id) }
                            }) {
                                Icon(Icons.Default.Delete, contentDescription = "Xóa user", tint = Color.Gray)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatCard(
    title: String,
    value: String,
    icon: ImageVector,
    color: Color,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(2.dp)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = color.copy(alpha = 0.14f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.size(42.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = color)
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(value, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Color(0xFF0F172A))
                Text(title, fontSize = 11.sp, color = Color(0xFF64748B))
            }
        }
    }
}
