package com.calendar.io.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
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
    val context = LocalContext.current
    val users by storage.observeAllUsers().collectAsState(initial = emptyList())
    val chatMessages by storage.observeGlobalChat().collectAsState(initial = emptyList())
    val liveBanner by storage.observeSystemAnnouncement().collectAsState(initial = "")
    val maintenanceState by storage.observeMaintenanceState().collectAsState(initial = MaintenanceState())
    val savedZaloPhone by storage.observeAdminZaloPhone().collectAsState(initial = "")

    var announcementInput by remember(liveBanner) { mutableStateOf(liveBanner) }
    var savedBannerToast by remember { mutableStateOf(false) }

    var maintEnabled by remember(maintenanceState.isEnabled) { mutableStateOf(maintenanceState.isEnabled) }
    var maintMessageInput by remember(maintenanceState.message) { mutableStateOf(maintenanceState.message) }
    var savedMaintToast by remember { mutableStateOf(false) }

    var zaloPhoneInput by remember(savedZaloPhone) { mutableStateOf(savedZaloPhone) }
    var savedZaloToast by remember { mutableStateOf(false) }

    var resetTargetUser by remember { mutableStateOf<UserAccount?>(null) }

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
                        text = "Quản trị tài khoản, Guest & phòng Chat Tổng",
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
            val guestCount = users.count { it.role == UserRole.GUEST }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatCard(
                    title = "Tài khoản (${guestCount} Guest)",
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

        // Khối Số điện thoại Zalo hỗ trợ của Admin
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(2.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.SupportAgent, contentDescription = null, tint = Color(0xFF0284C7))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Số điện thoại Zalo của Admin",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Thành viên bấm 'Quên mật khẩu' ở cổng đăng nhập hoặc cài đặt sẽ chuyển thẳng sang Zalo này.",
                        fontSize = 12.sp,
                        color = Color(0xFF64748B)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = zaloPhoneInput,
                        onValueChange = { zaloPhoneInput = it.filter { ch -> ch.isDigit() }; savedZaloToast = false },
                        label = { Text("SĐT Zalo (vd: 0912345678)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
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
                            text = if (savedZaloToast) "Đã lưu số Zalo Admin!" else "Đang dùng: ${savedZaloPhone.ifEmpty { "Chưa cài đặt" }}",
                            fontSize = 12.sp,
                            color = if (savedZaloToast) EmeraldPrimary else Color.Gray
                        )
                        Button(
                            onClick = {
                                scope.launch {
                                    storage.setAdminZaloPhoneOnline(zaloPhoneInput)
                                    savedZaloToast = true
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
                        ) {
                            Text("Lưu SĐT Zalo")
                        }
                    }
                }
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
                text = "Danh sách tài khoản & Guest (${users.size})",
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = Color(0xFF0F172A)
            )
        }

        items(users, key = { it.id }) { user ->
            val isSelfOrRootAdmin = user.username.equals("admin", ignoreCase = true) || user.id == currentUser.id
            val isGuest = user.role == UserRole.GUEST
            val badgeColor = when (user.role) {
                UserRole.ADMIN -> DangerRed
                UserRole.GUEST -> AmberAccent
                UserRole.USER -> EmeraldPrimary
            }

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
                                color = badgeColor.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = user.role.name,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = badgeColor,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            if (user.isChatBanned) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("CẤM CHAT", color = Color(0xFFD97706), fontSize = 10.sp, fontWeight = FontWeight.Bold)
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

                    Row {
                        // Đổi mật khẩu (áp dụng cho tài khoản đăng ký & bản thân Admin, bỏ qua Guest)
                        if (!isGuest) {
                            IconButton(onClick = { resetTargetUser = user }) {
                                Icon(
                                    Icons.Default.Key,
                                    contentDescription = "Đổi mật khẩu",
                                    tint = Color(0xFF0284C7)
                                )
                            }
                        }

                        if (!isSelfOrRootAdmin) {
                            // Nút Cấm chat / Mở chat (áp dụng cho cả USER và GUEST)
                            IconButton(onClick = {
                                scope.launch {
                                    storage.toggleUserChatBanOnline(user.id, user.isChatBanned)
                                    Toast.makeText(
                                        context,
                                        if (!user.isChatBanned) "Đã cấm chat ${user.displayName}" else "Đã mở chat cho ${user.displayName}",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }) {
                                Icon(
                                    imageVector = if (user.isChatBanned) Icons.Default.VoiceOverOff else Icons.Default.RecordVoiceOver,
                                    contentDescription = if (user.isChatBanned) "Mở chat" else "Cấm chat",
                                    tint = if (user.isChatBanned) DangerRed else Color(0xFF0284C7)
                                )
                            }

                            // Nút Đổi quyền Admin/User (chỉ áp dụng cho tài khoản đăng ký)
                            if (!isGuest) {
                                IconButton(onClick = {
                                    scope.launch { storage.toggleUserRoleOnline(user.id, user.role) }
                                }) {
                                    Icon(
                                        Icons.Default.AdminPanelSettings,
                                        contentDescription = "Đổi quyền Admin/User",
                                        tint = AmberAccent
                                    )
                                }
                            }

                            // Nút Khóa / Mở khóa truy cập ứng dụng (áp dụng cho cả USER và GUEST)
                            IconButton(onClick = {
                                scope.launch { storage.toggleUserBanOnline(user.id, user.isBanned) }
                            }) {
                                Icon(
                                    if (user.isBanned) Icons.Default.LockOpen else Icons.Default.Block,
                                    contentDescription = "Khóa/Mở khóa",
                                    tint = if (user.isBanned) EmeraldPrimary else DangerRed
                                )
                            }

                            // Nút Xóa bản ghi khỏi danh sách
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

    // Hộp thoại đổi mật khẩu: chỉ cần nhập mật khẩu mới (bỏ qua mật khẩu cũ)
    if (resetTargetUser != null) {
        val target = resetTargetUser!!
        var newPassInput by remember { mutableStateOf("") }
        var passVisible by remember { mutableStateOf(false) }
        var isUpdating by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { if (!isUpdating) resetTargetUser = null },
            title = { Text("Đổi mật khẩu: ${target.displayName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Tài khoản: @${target.username}. Nhập trực tiếp mật khẩu mới:",
                        fontSize = 13.sp,
                        color = Color(0xFF64748B)
                    )
                    OutlinedTextField(
                        value = newPassInput,
                        onValueChange = { newPassInput = it },
                        label = { Text("Mật khẩu mới (tối thiểu 6 ký tự)") },
                        visualTransformation = if (passVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { passVisible = !passVisible }) {
                                Icon(
                                    if (passVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = null
                                )
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = !isUpdating,
                    onClick = {
                        isUpdating = true
                        scope.launch {
                            val res = storage.adminSetUserPasswordOnline(target.id, newPassInput.trim())
                            isUpdating = false
                            res.onSuccess {
                                Toast.makeText(
                                    context,
                                    "Đã cập nhật mật khẩu mới cho @${target.username}",
                                    Toast.LENGTH_SHORT
                                ).show()
                                resetTargetUser = null
                            }.onFailure { err ->
                                Toast.makeText(context, err.message ?: "Lỗi đổi mật khẩu", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                ) {
                    Text("Lưu mật khẩu")
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isUpdating,
                    onClick = { resetTargetUser = null }
                ) {
                    Text("Hủy")
                }
            }
        )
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
