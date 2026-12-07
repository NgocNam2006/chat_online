package com.calendar.io.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calendar.io.data.AppStorage
import com.calendar.io.data.MaintenanceState
import com.calendar.io.model.SocialPost
import com.calendar.io.model.UserAccount
import com.calendar.io.model.UserRole
import com.calendar.io.ui.components.UserAvatarView
import com.calendar.io.ui.theme.AmberAccent
import com.calendar.io.ui.theme.DangerRed
import com.calendar.io.ui.theme.EmeraldPrimary
import com.calendar.io.ui.theme.IndigoPrimary
import kotlinx.coroutines.launch

@Composable
fun AdminDashboardScreen(
    storage: AppStorage,
    currentUser: UserAccount
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isFullAdmin = currentUser.role == UserRole.ADMIN

    val users by storage.observeAllUsers().collectAsState(initial = emptyList())
    val posts by storage.observeSocialPosts().collectAsState(initial = emptyList())
    val announcement by storage.observeSystemAnnouncement().collectAsState(initial = "")
    val maintenanceState by storage.observeMaintenanceState().collectAsState(initial = MaintenanceState())
    val guestLoginEnabled by storage.observeGuestLoginEnabled().collectAsState(initial = true)
    val savedZaloPhone by storage.observeAdminZaloPhone().collectAsState(initial = "")

    // 0: Quản lý chung | 1: Buff Tương Tác (Admin)
    var adminTabIndex by remember { mutableIntStateOf(0) }

    var announcementInput by remember(announcement) { mutableStateOf(announcement) }
    var maintenanceMsgInput by remember(maintenanceState.message) { mutableStateOf(maintenanceState.message) }
    var zaloInput by remember(savedZaloPhone) { mutableStateOf(savedZaloPhone) }
    var userSearchQuery by remember { mutableStateOf("") }

    var resetPasswordTarget by remember { mutableStateOf< UserAccount? >(null) }
    var newPasswordText by remember { mutableStateOf("") }
    var deleteUserTarget by remember { mutableStateOf< UserAccount? >(null) }
    var showClearChatConfirm by remember { mutableStateOf(false) }

    val filteredUsers = remember(users, userSearchQuery) {
        if (userSearchQuery.isBlank()) users
        else users.filter {
            it.displayName.contains(userSearchQuery, ignoreCase = true) ||
                it.username.contains(userSearchQuery, ignoreCase = true)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
    ) {
        // Thanh chuyển tab trong Admin Control Panel (hiển thị tab Buff cho Admin)
        if (isFullAdmin) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = adminTabIndex == 0,
                    onClick = { adminTabIndex = 0 },
                    leadingIcon = {
                        Icon(Icons.Default.AdminPanelSettings, contentDescription = null, modifier = Modifier.size(18.dp))
                    },
                    label = { Text("Quản lý hệ thống", fontWeight = FontWeight.Bold) },
                    modifier = Modifier.weight(1f)
                )
                FilterChip(
                    selected = adminTabIndex == 1,
                    onClick = { adminTabIndex = 1 },
                    leadingIcon = {
                        Icon(Icons.Default.RocketLaunch, contentDescription = null, modifier = Modifier.size(18.dp))
                    },
                    label = { Text("Buff Tương Tác", fontWeight = FontWeight.Bold) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        if (isFullAdmin && adminTabIndex == 1) {
            AdminBuffTabPane(
                storage = storage,
                users = users,
                posts = posts
            )
            return@Column
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!isFullAdmin) {
                item {
                    Surface(
                        color = Color(0xFFE0F2FE),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.Visibility,
                                contentDescription = null,
                                tint = Color(0xFF0284C7),
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "Chế độ Cộng tác viên (Chỉ xem)",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = Color(0xFF0369A1)
                                )
                                Text(
                                    text = "Bạn được xem thống kê và danh sách thành viên. Chỉ Quản trị viên (Admin) mới có quyền chỉnh sửa hệ thống.",
                                    fontSize = 12.sp,
                                    color = Color(0xFF0C4A6E)
                                )
                            }
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AdminStatBox(
                        title = "Tổng TK",
                        value = users.size.toString(),
                        color = IndigoPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    AdminStatBox(
                        title = "Admin",
                        value = users.count { it.role == UserRole.ADMIN }.toString(),
                        color = EmeraldPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    AdminStatBox(
                        title = "CTV",
                        value = users.count { it.role == UserRole.COLLABORATOR }.toString(),
                        color = Color(0xFF0284C7),
                        modifier = Modifier.weight(1f)
                    )
                    AdminStatBox(
                        title = "Guest",
                        value = users.count { it.role == UserRole.GUEST }.toString(),
                        color = AmberAccent,
                        modifier = Modifier.weight(1f)
                    )
                    AdminStatBox(
                        title = "Bị khóa",
                        value = users.count { it.isBanned }.toString(),
                        color = DangerRed,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (isFullAdmin) {
                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        elevation = CardDefaults.cardElevation(2.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (guestLoginEnabled) EmeraldPrimary.copy(alpha = 0.14f) else DangerRed.copy(alpha = 0.14f),
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = if (guestLoginEnabled) Icons.Default.Explore else Icons.Default.NoAccounts,
                                            contentDescription = null,
                                            tint = if (guestLoginEnabled) EmeraldPrimary else DangerRed,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = "Đăng nhập chế độ Khách (Guest)",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        color = Color(0xFF0F172A)
                                    )
                                    Text(
                                        text = if (guestLoginEnabled) "Đang bật: Người dùng có thể vào nhanh không cần tài khoản"
                                        else "Đang tắt: Bắt buộc đăng nhập hoặc đăng ký tài khoản",
                                        fontSize = 12.sp,
                                        color = if (guestLoginEnabled) EmeraldPrimary else DangerRed
                                    )
                                }
                            }

                            Switch(
                                checked = guestLoginEnabled,
                                onCheckedChange = { nextState ->
                                    scope.launch {
                                        storage.updateGuestLoginEnabledOnline(nextState)
                                        Toast.makeText(
                                            context,
                                            if (nextState) "Đã BẬT đăng nhập Khách (Guest)"
                                            else "Đã TẮT đăng nhập Khách (Guest)",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            )
                        }
                    }
                }

                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        elevation = CardDefaults.cardElevation(2.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Icon(
                                        Icons.Default.Engineering,
                                        contentDescription = null,
                                        tint = if (maintenanceState.isEnabled) DangerRed else IndigoPrimary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = "Chế độ bảo trì hệ thống",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp
                                        )
                                        Text(
                                            text = if (maintenanceState.isEnabled) "ĐANG BẬT (Chỉ Admin được truy cập)"
                                            else "Đang tắt (Mọi người truy cập bình thường)",
                                            fontSize = 12.sp,
                                            color = if (maintenanceState.isEnabled) DangerRed else Color(0xFF64748B)
                                        )
                                    }
                                }
                                Switch(
                                    checked = maintenanceState.isEnabled,
                                    onCheckedChange = { enabled ->
                                        scope.launch {
                                            storage.updateMaintenanceStateOnline(enabled, maintenanceMsgInput)
                                            Toast.makeText(
                                                context,
                                                if (enabled) "Đã bật chế độ bảo trì" else "Đã tắt chế độ bảo trì",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                                )
                            }

                            OutlinedTextField(
                                value = maintenanceMsgInput,
                                onValueChange = { maintenanceMsgInput = it },
                                label = { Text("Nội dung thông báo bảo trì") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            )
                            Button(
                                onClick = {
                                    scope.launch {
                                        storage.updateMaintenanceStateOnline(maintenanceState.isEnabled, maintenanceMsgInput)
                                        Toast.makeText(context, "Đã lưu nội dung bảo trì!", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary),
                                modifier = Modifier.align(Alignment.End)
                            ) {
                                Text("Lưu thông báo bảo trì", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        elevation = CardDefaults.cardElevation(2.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("Thông báo chạy trên đầu ứng dụng", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            OutlinedTextField(
                                value = announcementInput,
                                onValueChange = { announcementInput = it },
                                placeholder = { Text("Nhập thông báo gửi tới toàn bộ thành viên (để trống để tắt)...") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        scope.launch {
                                            storage.updateSystemAnnouncementOnline(announcementInput)
                                            Toast.makeText(context, "Đã cập nhật thông báo!", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                                ) {
                                    Text("Phát thông báo", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                                OutlinedButton(
                                    onClick = {
                                        announcementInput = ""
                                        scope.launch {
                                            storage.updateSystemAnnouncementOnline("")
                                            Toast.makeText(context, "Đã gỡ thông báo", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                ) {
                                    Text("Gỡ bỏ", fontSize = 12.sp)
                                }
                            }

                            HorizontalDivider(color = Color(0xFFF1F5F9))

                            Text("Số điện thoại Zalo hỗ trợ quên mật khẩu", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = zaloInput,
                                    onValueChange = { zaloInput = it },
                                    placeholder = { Text("VD: 0987654321") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                Button(
                                    onClick = {
                                        scope.launch {
                                            storage.updateAdminZaloPhoneOnline(zaloInput)
                                            Toast.makeText(context, "Đã lưu Zalo hỗ trợ!", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary)
                                ) {
                                    Text("Lưu", fontWeight = FontWeight.Bold)
                                }
                            }

                            HorizontalDivider(color = Color(0xFFF1F5F9))

                            OutlinedButton(
                                onClick = { showClearChatConfirm = true },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Default.DeleteSweep, contentDescription = null, tint = DangerRed)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Xóa toàn bộ lịch sử Chat Chung", color = DangerRed, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (isFullAdmin) "Quản lý thành viên (${filteredUsers.size})"
                        else "Danh sách thành viên (${filteredUsers.size})",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 16.sp,
                        color = Color(0xFF0F172A)
                    )
                    OutlinedTextField(
                        value = userSearchQuery,
                        onValueChange = { userSearchQuery = it },
                        placeholder = { Text("Tìm theo tên hiển thị hoặc @username...") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = Color.White,
                            unfocusedContainerColor = Color.White
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            items(filteredUsers, key = { it.id }) { user ->
                val isMe = user.id == currentUser.id
                val totalFol = user.followerIds.size + user.boostedFollowers
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    elevation = CardDefaults.cardElevation(2.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            UserAvatarView(avatarData = user.avatarUrl, size = 42.dp, emojiFontSize = 18.sp)
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = user.displayName,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = when (user.role) {
                                            UserRole.ADMIN -> DangerRed.copy(alpha = 0.14f)
                                            UserRole.COLLABORATOR -> Color(0xFF0284C7).copy(alpha = 0.14f)
                                            UserRole.GUEST -> AmberAccent.copy(alpha = 0.18f)
                                            UserRole.USER -> IndigoPrimary.copy(alpha = 0.14f)
                                        }
                                    ) {
                                        Text(
                                            text = when (user.role) {
                                                UserRole.ADMIN -> "ADMIN"
                                                UserRole.COLLABORATOR -> "CỘNG TÁC VIÊN"
                                                UserRole.GUEST -> "GUEST"
                                                UserRole.USER -> "USER"
                                            },
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = when (user.role) {
                                                UserRole.ADMIN -> DangerRed
                                                UserRole.COLLABORATOR -> Color(0xFF0284C7)
                                                UserRole.GUEST -> Color(0xFFB45309)
                                                UserRole.USER -> IndigoPrimary
                                            },
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "@${user.username} • $totalFol theo dõi" +
                                        (if (user.isBanned) " • ĐÃ KHÓA TK" else "") +
                                        (if (user.isChatBanned) " • CẤM CHAT" else ""),
                                    fontSize = 12.sp,
                                    color = if (user.isBanned || user.isChatBanned) DangerRed else Color(0xFF64748B)
                                )
                            }
                        }

                        if (isFullAdmin && !isMe) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        scope.launch {
                                            storage.toggleBanUserOnline(user.id, user.isBanned)
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = if (user.isBanned) "Mở khóa" else "Khóa TK",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (user.isBanned) EmeraldPrimary else DangerRed
                                    )
                                }

                                OutlinedButton(
                                    onClick = {
                                        scope.launch {
                                            storage.toggleChatMuteUserOnline(user.id, user.isChatBanned)
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = if (user.isChatBanned) "Mở chat" else "Cấm chat",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (user.isChatBanned) EmeraldPrimary else AmberAccent
                                    )
                                }

                                if (user.role != UserRole.GUEST) {
                                    OutlinedButton(
                                        onClick = {
                                            scope.launch {
                                                val next = if (user.role == UserRole.COLLABORATOR) {
                                                    UserRole.USER
                                                } else {
                                                    UserRole.COLLABORATOR
                                                }
                                                storage.setUserRoleOnline(user.id, next)
                                                Toast.makeText(
                                                    context,
                                                    if (next == UserRole.COLLABORATOR) "Đã cấp quyền Cộng tác viên cho ${user.displayName}"
                                                    else "Đã gỡ quyền Cộng tác viên của ${user.displayName}",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        },
                                        contentPadding = PaddingValues(horizontal = 6.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(
                                            text = if (user.role == UserRole.COLLABORATOR) "Gỡ CTV" else "Cấp CTV",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF0284C7)
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (user.role != UserRole.GUEST) {
                                    OutlinedButton(
                                        onClick = {
                                            scope.launch {
                                                val next = if (user.role == UserRole.ADMIN) UserRole.USER else UserRole.ADMIN
                                                storage.setUserRoleOnline(user.id, next)
                                            }
                                        },
                                        contentPadding = PaddingValues(horizontal = 6.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(
                                            text = if (user.role == UserRole.ADMIN) "Hạ User" else "Lên Admin",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = IndigoPrimary
                                        )
                                    }

                                    OutlinedButton(
                                        onClick = {
                                            resetPasswordTarget = user
                                            newPasswordText = ""
                                        },
                                        contentPadding = PaddingValues(horizontal = 6.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Đổi MK", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }

                                OutlinedButton(
                                    onClick = { deleteUserTarget = user },
                                    contentPadding = PaddingValues(horizontal = 6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Xóa TK", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = DangerRed)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (isFullAdmin && resetPasswordTarget != null) {
        val target = resetPasswordTarget!!
        AlertDialog(
            onDismissRequest = { resetPasswordTarget = null },
            title = { Text("Đặt lại mật khẩu cho ${target.displayName}", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
            text = {
                OutlinedTextField(
                    value = newPasswordText,
                    onValueChange = { newPasswordText = it },
                    label = { Text("Mật khẩu mới (tối thiểu 6 ký tự)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            storage.resetUserPasswordByAdminOnline(target.id, newPasswordText)
                                .onSuccess {
                                    Toast.makeText(context, "Đã đặt lại mật khẩu thành công!", Toast.LENGTH_SHORT).show()
                                    resetPasswordTarget = null
                                }
                                .onFailure {
                                    Toast.makeText(context, it.message ?: "Lỗi đổi mật khẩu", Toast.LENGTH_SHORT).show()
                                }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary)
                ) {
                    Text("Xác nhận", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { resetPasswordTarget = null }) { Text("Hủy") }
            }
        )
    }

    if (isFullAdmin && deleteUserTarget != null) {
        val target = deleteUserTarget!!
        AlertDialog(
            onDismissRequest = { deleteUserTarget = null },
            title = { Text("Xóa tài khoản?", fontWeight = FontWeight.Bold) },
            text = { Text("Bạn có chắc muốn xóa vĩnh viễn tài khoản ${target.displayName} (@${target.username})?") },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            storage.deleteUserOnline(target.id)
                            Toast.makeText(context, "Đã xóa tài khoản", Toast.LENGTH_SHORT).show()
                            deleteUserTarget = null
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DangerRed)
                ) {
                    Text("Xóa vĩnh viễn", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteUserTarget = null }) { Text("Hủy") }
            }
        )
    }

    if (isFullAdmin && showClearChatConfirm) {
        AlertDialog(
            onDismissRequest = { showClearChatConfirm = false },
            title = { Text("Xóa toàn bộ Chat Chung?", fontWeight = FontWeight.Bold) },
            text = { Text("Toàn bộ tin nhắn trong phòng Chat Chung sẽ bị xóa vĩnh viễn.") },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            storage.clearAllChatMessagesOnline()
                            Toast.makeText(context, "Đã xóa sạch Chat Chung", Toast.LENGTH_SHORT).show()
                            showClearChatConfirm = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DangerRed)
                ) {
                    Text("Xóa sạch", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearChatConfirm = false }) { Text("Hủy") }
            }
        )
    }
}

@Composable
private fun AdminBuffTabPane(
    storage: AppStorage,
    users: List< UserAccount >,
    posts: List< SocialPost >
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // 0: Buff Theo dõi | 1: Buff Like bài | 2: Buff Share bài
    var buffType by remember { mutableIntStateOf(0) }
    // false = Cộng thêm (+) | true = Đặt số trực tiếp (=)
    var isSetExact by remember { mutableStateOf(false) }
    var amountInput by remember { mutableStateOf("100") }
    var selectedUserId by remember { mutableStateOf("") }
    var selectedPostId by remember { mutableStateOf("") }
    var searchFilter by remember { mutableStateOf("") }
    var isProcessing by remember { mutableStateOf(false) }

    LaunchedEffect(users) {
        if (selectedUserId.isBlank() && users.isNotEmpty()) {
            selectedUserId = users.first().id
        }
    }

    LaunchedEffect(posts) {
        if (selectedPostId.isBlank() && posts.isNotEmpty()) {
            selectedPostId = posts.first().id
        }
    }

    val filteredUsers = remember(users, searchFilter) {
        if (searchFilter.isBlank()) users
        else users.filter {
            it.displayName.contains(searchFilter, ignoreCase = true) ||
                it.username.contains(searchFilter, ignoreCase = true)
        }
    }

    val filteredPosts = remember(posts, searchFilter) {
        if (searchFilter.isBlank()) posts
        else posts.filter {
            it.authorName.contains(searchFilter, ignoreCase = true) ||
                it.content.contains(searchFilter, ignoreCase = true)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            elevation = CardDefaults.cardElevation(2.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Bolt, contentDescription = null, tint = IndigoPrimary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Buff Like • Theo dõi • Share",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 16.sp,
                        color = Color(0xFF0F172A)
                    )
                }

                // 1. Chọn loại dịch vụ Buff
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = buffType == 0,
                        onClick = { buffType = 0 },
                        label = { Text("Theo dõi", fontWeight = FontWeight.Bold, fontSize = 12.sp) },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = buffType == 1,
                        onClick = { buffType = 1 },
                        label = { Text("Like bài", fontWeight = FontWeight.Bold, fontSize = 12.sp) },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = buffType == 2,
                        onClick = { buffType = 2 },
                        label = { Text("Share bài", fontWeight = FontWeight.Bold, fontSize = 12.sp) },
                        modifier = Modifier.weight(1f)
                    )
                }

                // 2. Chọn chế độ Cộng thêm hay Đặt số trực tiếp
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = !isSetExact,
                        onClick = { isSetExact = false },
                        label = { Text("➕ Cộng thêm", fontWeight = FontWeight.SemiBold, fontSize = 12.sp) },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = isSetExact,
                        onClick = { isSetExact = true },
                        label = { Text("🎯 Đặt số trực tiếp", fontWeight = FontWeight.SemiBold, fontSize = 12.sp) },
                        modifier = Modifier.weight(1f)
                    )
                }

                // 3. Nhập số lượng tùy chỉnh trực tiếp
                OutlinedTextField(
                    value = amountInput,
                    onValueChange = { raw ->
                        amountInput = raw.filter { it.isDigit() }.take(9)
                    },
                    label = {
                        Text(
                            if (isSetExact) "Nhập tổng số muốn đặt trực tiếp (VD: 5000)"
                            else "Nhập số lượng muốn buff thêm (VD: 500)"
                        )
                    },
                    leadingIcon = { Icon(Icons.Default.Numbers, contentDescription = null) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                // Các nút điền nhanh mốc số
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("50", "100", "500", "1000", "10000").forEach { preset ->
                        AssistChip(
                            onClick = { amountInput = preset },
                            label = { Text(preset, fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Button(
                    enabled = !isProcessing,
                    onClick = {
                        val num = amountInput.toIntOrNull()
                        if (num == null || num < 0) {
                            Toast.makeText(context, "Vui lòng nhập số hợp lệ!", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        if (buffType == 0 && selectedUserId.isBlank()) {
                            Toast.makeText(context, "Chưa chọn tài khoản!", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        if (buffType != 0 && selectedPostId.isBlank()) {
                            Toast.makeText(context, "Chưa chọn bài viết!", Toast.LENGTH_SHORT).show()
                            return@Button
                        }

                        isProcessing = true
                        scope.launch {
                            val res = when (buffType) {
                                0 -> storage.adminBuffFollowersOnline(selectedUserId, num, isSetExact)
                                1 -> storage.adminBuffPostLikesOnline(selectedPostId, num, isSetExact)
                                else -> storage.adminBuffPostSharesOnline(selectedPostId, num, isSetExact)
                            }
                            isProcessing = false
                            res.onSuccess {
                                Toast.makeText(context, "Đã buff thành công!", Toast.LENGTH_SHORT).show()
                            }.onFailure { err ->
                                Toast.makeText(context, err.message ?: "Lỗi thực hiện buff", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary)
                ) {
                    Icon(Icons.Default.RocketLaunch, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isProcessing) "Đang xử lý..." else "Thực hiện Buff ngay",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // 4. Danh sách chọn đối tượng nhận Buff
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            elevation = CardDefaults.cardElevation(2.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = if (buffType == 0) "Chọn tài khoản nhận Theo dõi (${filteredUsers.size})"
                    else "Chọn bài viết nhận Buff (${filteredPosts.size})",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = Color(0xFF0F172A)
                )

                OutlinedTextField(
                    value = searchFilter,
                    onValueChange = { searchFilter = it },
                    placeholder = {
                        Text(if (buffType == 0) "Tìm tên hoặc @username..." else "Tìm tác giả hoặc nội dung bài...")
                    },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                if (buffType == 0) {
                    filteredUsers.forEach { u ->
                        val totalFol = u.followerIds.size + u.boostedFollowers
                        val isChosen = u.id == selectedUserId
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isChosen) IndigoPrimary.copy(alpha = 0.14f) else Color(0xFFF8FAFC),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedUserId = u.id }
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                UserAvatarView(avatarData = u.avatarUrl, size = 36.dp, emojiFontSize = 16.sp)
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(u.displayName, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    Text("@${u.username}", fontSize = 11.sp, color = Color(0xFF64748B))
                                }
                                Text(
                                    text = "$totalFol theo dõi",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = IndigoPrimary
                                )
                            }
                        }
                    }
                } else {
                    filteredPosts.forEach { p ->
                        val totalLikes = p.likedBy.size + p.boostedLikes
                        val isChosen = p.id == selectedPostId
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isChosen) IndigoPrimary.copy(alpha = 0.14f) else Color(0xFFF8FAFC),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedPostId = p.id }
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(p.authorName, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    Text(
                                        text = "👍 $totalLikes • 🔁 ${p.shareCount}",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = EmeraldPrimary
                                    )
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = p.content.ifBlank { "[Bài viết hình ảnh]" },
                                    fontSize = 12.sp,
                                    color = Color(0xFF475569),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminStatBox(
    title: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(2.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(text = value, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = color)
            Text(text = title, fontSize = 10.sp, color = Color(0xFF64748B), maxLines = 1)
        }
    }
}
