package com.calendar.io.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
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
import com.calendar.io.model.BuffRequest
import com.calendar.io.model.SocialPost
import com.calendar.io.model.UserAccount
import com.calendar.io.model.UserRole
import com.calendar.io.ui.components.UserAvatarView
import com.calendar.io.ui.theme.AmberAccent
import com.calendar.io.ui.theme.DangerRed
import com.calendar.io.ui.theme.EmeraldPrimary
import com.calendar.io.ui.theme.IndigoPrimary
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun AdminDashboardScreen(
    storage: AppStorage,
    currentUser: UserAccount
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isFullAdmin = currentUser.role == UserRole.ADMIN
    val isCtv = currentUser.role == UserRole.COLLABORATOR
    val canAccessBuffTab = isFullAdmin || isCtv

    val users by storage.observeAllUsers().collectAsState(initial = emptyList())
    val posts by storage.observeSocialPosts().collectAsState(initial = emptyList())
    val buffRequests by storage.observeBuffRequests().collectAsState(initial = emptyList())
    val announcement by storage.observeSystemAnnouncement().collectAsState(initial = "")
    val maintenanceState by storage.observeMaintenanceState().collectAsState(initial = MaintenanceState())
    val guestLoginEnabled by storage.observeGuestLoginEnabled().collectAsState(initial = true)
    val savedZaloPhone by storage.observeAdminZaloPhone().collectAsState(initial = "")

    // 0: Quản lý chung | 1: Buff Tương Tác (Admin + CTV)
    var adminTabIndex by remember { mutableIntStateOf(0) }
    val pendingBuffCount = remember(buffRequests) { buffRequests.count { it.status == "PENDING" } }

    var announcementInput by remember(announcement) { mutableStateOf(announcement) }
    var maintenanceMsgInput by remember(maintenanceState.message) { mutableStateOf(maintenanceState.message) }
    var zaloInput by remember(savedZaloPhone) { mutableStateOf(savedZaloPhone) }
    var userSearchQuery by remember { mutableStateOf("") }

    var resetPasswordTarget by remember { mutableStateOf<UserAccount?>(null) }
    var newPasswordText by remember { mutableStateOf("") }
    var deleteUserTarget by remember { mutableStateOf<UserAccount?>(null) }
    var showClearChatConfirm by remember { mutableStateOf(false) }

    val filteredUsers = remember(users, userSearchQuery) {
        if (userSearchQuery.isBlank()) users
        else users.filter {
            it.displayName.contains(userSearchQuery, ignoreCase = true) ||
                it.username.contains(userSearchQuery, ignoreCase = true)
        }
    }

    if (canAccessBuffTab && adminTabIndex == 1) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Transparent)
        ) {
            AdminTabSwitcherRow(
                selectedTab = adminTabIndex,
                pendingCount = if (isFullAdmin) pendingBuffCount else 0,
                onSelectTab = { adminTabIndex = it }
            )
            AdminBuffTabPane(
                storage = storage,
                currentUser = currentUser,
                users = users,
                posts = posts,
                buffRequests = buffRequests,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            )
        }
        return
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (canAccessBuffTab) {
            item {
                AdminTabSwitcherRow(
                    selectedTab = adminTabIndex,
                    pendingCount = if (isFullAdmin) pendingBuffCount else 0,
                    onSelectTab = { adminTabIndex = it },
                    useHorizontalPadding = false
                )
            }
        }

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
                                text = "Chế độ Cộng tác viên",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = Color(0xFF0369A1)
                            )
                            Text(
                                text = "Bạn được xem thống kê, danh sách thành viên và gửi yêu cầu Buff Tương Tác chờ Admin duyệt.",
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

        items(
            items = filteredUsers,
            key = { user -> user.id.ifBlank { user.username } }
        ) { user ->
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
private fun AdminTabSwitcherRow(
    selectedTab: Int,
    pendingCount: Int,
    onSelectTab: (Int) -> Unit,
    useHorizontalPadding: Boolean = true
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = if (useHorizontalPadding) 14.dp else 0.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        FilterChip(
            selected = selectedTab == 0,
            onClick = { onSelectTab(0) },
            leadingIcon = {
                Icon(Icons.Default.AdminPanelSettings, contentDescription = null, modifier = Modifier.size(18.dp))
            },
            label = { Text("Quản lý hệ thống", fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            modifier = Modifier.weight(1f)
        )
        FilterChip(
            selected = selectedTab == 1,
            onClick = { onSelectTab(1) },
            leadingIcon = {
                Icon(Icons.Default.RocketLaunch, contentDescription = null, modifier = Modifier.size(18.dp))
            },
            label = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Buff Tương Tác", fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (pendingCount > 0) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Surface(shape = CircleShape, color = DangerRed) {
                            Text(
                                text = pendingCount.toString(),
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
            },
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun AdminBuffTabPane(
    storage: AppStorage,
    currentUser: UserAccount,
    users: List<UserAccount>,
    posts: List<SocialPost>,
    buffRequests: List<BuffRequest>,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isFullAdmin = currentUser.role == UserRole.ADMIN

    // Tab con trong Buff Tương Tác:
    // 0: Tạo đơn / Buff trực tiếp
    // 1: Thông báo duyệt đơn (Admin duyệt đơn CTV, hoặc CTV xem trạng thái đơn đã gửi)
    var subTabIndex by remember { mutableIntStateOf(0) }

    val pendingCount = remember(buffRequests) { buffRequests.count { it.status == "PENDING" } }
    val visibleRequests = remember(buffRequests, isFullAdmin, currentUser.id) {
        if (isFullAdmin) buffRequests
        else buffRequests.filter { it.requesterId == currentUser.id }
    }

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

    Column(modifier = modifier.fillMaxSize()) {
        // Thanh tab con bên trong Buff Tương Tác
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = subTabIndex == 0,
                onClick = { subTabIndex = 0 },
                leadingIcon = {
                    Icon(
                        imageVector = if (isFullAdmin) Icons.Default.Bolt else Icons.Default.AddTask,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                label = {
                    Text(
                        text = if (isFullAdmin) "Buff trực tiếp" else "Gửi yêu cầu Buff",
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                modifier = Modifier.weight(1f)
            )
            FilterChip(
                selected = subTabIndex == 1,
                onClick = { subTabIndex = 1 },
                leadingIcon = {
                    Icon(Icons.Default.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp))
                },
                label = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = if (isFullAdmin) "Thông báo duyệt đơn" else "Đơn của tôi",
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (isFullAdmin && pendingCount > 0) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(shape = CircleShape, color = DangerRed) {
                                Text(
                                    text = pendingCount.toString(),
                                    color = Color.White,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                },
                modifier = Modifier.weight(1f)
            )
        }

        if (subTabIndex == 1) {
            BuffApprovalListPane(
                storage = storage,
                isFullAdmin = isFullAdmin,
                requests = visibleRequests,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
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
                                    text = if (isFullAdmin) "Buff Like • Theo dõi • Share"
                                    else "Yêu cầu Buff (Chờ Admin duyệt)",
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 16.sp,
                                    color = Color(0xFF0F172A)
                                )
                            }

                            if (!isFullAdmin) {
                                Surface(
                                    color = Color(0xFFFEF3C7),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "Tài khoản Cộng tác viên không buff trực tiếp. Đơn yêu cầu sẽ được gửi tới mục Thông báo duyệt đơn của Admin.",
                                        fontSize = 12.sp,
                                        color = Color(0xFF92400E),
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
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
                                leadingIcon = { Icon(Icons.Default.Tag, contentDescription = null) },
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
                                        if (isFullAdmin) {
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
                                        } else {
                                            val targetId = if (buffType == 0) selectedUserId else selectedPostId
                                            val targetLabel = if (buffType == 0) {
                                                val u = users.find { it.id == selectedUserId }
                                                if (u != null) "${u.displayName} (@${u.username})" else selectedUserId
                                            } else {
                                                val p = posts.find { it.id == selectedPostId }
                                                if (p != null) {
                                                    val preview = p.content.ifBlank { "[Bài viết hình ảnh]" }.take(35)
                                                    "Bài của ${p.authorName}: $preview"
                                                } else selectedPostId
                                            }

                                            val res = storage.submitBuffRequestByCtvOnline(
                                                requester = currentUser,
                                                buffType = buffType,
                                                isSetExact = isSetExact,
                                                amount = num,
                                                targetId = targetId,
                                                targetLabel = targetLabel
                                            )
                                            isProcessing = false
                                            res.onSuccess {
                                                Toast.makeText(context, "Đã gửi yêu cầu buff! Chờ Admin duyệt.", Toast.LENGTH_SHORT).show()
                                                subTabIndex = 1
                                            }.onFailure { err ->
                                                Toast.makeText(context, err.message ?: "Lỗi gửi yêu cầu", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isFullAdmin) IndigoPrimary else Color(0xFF0284C7)
                                )
                            ) {
                                Icon(
                                    imageVector = if (isFullAdmin) Icons.Default.RocketLaunch else Icons.Default.Send,
                                    contentDescription = null
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = when {
                                        isProcessing -> "Đang xử lý..."
                                        isFullAdmin -> "Thực hiện Buff ngay"
                                        else -> "Gửi yêu cầu chờ Admin duyệt"
                                    },
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                // 4. Tiêu đề và thanh tìm kiếm đối tượng nhận Buff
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
                        }
                    }
                }

                if (buffType == 0) {
                    items(
                        items = filteredUsers,
                        key = { u -> "buff_u_${u.id.ifBlank { u.username }}" }
                    ) { u ->
                        val totalFol = u.followerIds.size + u.boostedFollowers
                        val isChosen = u.id == selectedUserId
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isChosen) IndigoPrimary.copy(alpha = 0.16f) else Color.White,
                            shadowElevation = 1.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedUserId = u.id }
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                UserAvatarView(avatarData = u.avatarUrl, size = 38.dp, emojiFontSize = 16.sp)
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(u.displayName, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                    Text("@${u.username}", fontSize = 12.sp, color = Color(0xFF64748B))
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
                    items(
                        items = filteredPosts,
                        key = { p -> "buff_p_${p.id.ifBlank { "${p.authorId}_${p.timestamp}" }}" }
                    ) { p ->
                        val totalLikes = p.likedBy.size + p.boostedLikes
                        val isChosen = p.id == selectedPostId
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isChosen) IndigoPrimary.copy(alpha = 0.16f) else Color.White,
                            shadowElevation = 1.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedPostId = p.id }
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(p.authorName, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                    Text(
                                        text = "👍 $totalLikes • 🔁 ${p.shareCount}",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = EmeraldPrimary
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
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
private fun BuffApprovalListPane(
    storage: AppStorage,
    isFullAdmin: Boolean,
    requests: List<BuffRequest>,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var processingId by remember { mutableStateOf("") }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (requests.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    elevation = CardDefaults.cardElevation(2.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.Default.Inbox,
                            contentDescription = null,
                            tint = Color(0xFF94A3B8),
                            modifier = Modifier.size(40.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = if (isFullAdmin) "Chưa có yêu cầu duyệt buff nào từ CTV"
                            else "Bạn chưa gửi yêu cầu buff nào",
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF475569),
                            fontSize = 14.sp
                        )
                    }
                }
            }
        } else {
            items(
                items = requests,
                key = { req -> req.id.ifBlank { "${req.requesterId}_${req.timestamp}" } }
            ) { req ->
                val typeName = when (req.buffType) {
                    0 -> "Theo dõi"
                    1 -> "Like bài viết"
                    else -> "Share bài viết"
                }
                val modePrefix = if (req.isSetExact) "Đặt trực tiếp =" else "Cộng thêm +"
                val timeStr = remember(req.timestamp) {
                    runCatching {
                        if (req.timestamp > 0L) {
                            SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).format(Date(req.timestamp))
                        } else ""
                    }.getOrDefault("")
                }

                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    elevation = CardDefaults.cardElevation(2.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            UserAvatarView(avatarData = req.requesterAvatar, size = 36.dp, emojiFontSize = 16.sp)
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "CTV: ${req.requesterName}",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = Color(0xFF0F172A)
                                )
                                if (timeStr.isNotEmpty()) {
                                    Text(
                                        text = timeStr,
                                        fontSize = 11.sp,
                                        color = Color(0xFF64748B)
                                    )
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = when (req.status) {
                                    "APPROVED" -> EmeraldPrimary.copy(alpha = 0.14f)
                                    "REJECTED" -> DangerRed.copy(alpha = 0.14f)
                                    else -> AmberAccent.copy(alpha = 0.18f)
                                }
                            ) {
                                Text(
                                    text = when (req.status) {
                                        "APPROVED" -> "ĐÃ DUYỆT"
                                        "REJECTED" -> "TỪ CHỐI"
                                        else -> "CHỜ DUYỆT"
                                    },
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = when (req.status) {
                                        "APPROVED" -> EmeraldPrimary
                                        "REJECTED" -> DangerRed
                                        else -> Color(0xFFB45309)
                                    },
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFFF8FAFC),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "Loại: $typeName • $modePrefix ${req.amount}",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = IndigoPrimary
                                )
                                Text(
                                    text = "Mục tiêu: ${req.targetLabel}",
                                    fontSize = 12.sp,
                                    color = Color(0xFF334155),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        if (isFullAdmin && req.status == "PENDING") {
                            val isBusy = processingId == req.id
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    enabled = !isBusy,
                                    onClick = {
                                        processingId = req.id
                                        scope.launch {
                                            storage.approveBuffRequestOnline(req)
                                                .onSuccess {
                                                    Toast.makeText(context, "Đã duyệt & thực hiện buff!", Toast.LENGTH_SHORT).show()
                                                }
                                                .onFailure {
                                                    Toast.makeText(context, it.message ?: "Lỗi duyệt đơn", Toast.LENGTH_SHORT).show()
                                                }
                                            processingId = ""
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (isBusy) "Đang duyệt..." else "Duyệt & Buff",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp
                                    )
                                }

                                OutlinedButton(
                                    enabled = !isBusy,
                                    onClick = {
                                        processingId = req.id
                                        scope.launch {
                                            storage.rejectBuffRequestOnline(req.id)
                                                .onSuccess {
                                                    Toast.makeText(context, "Đã từ chối đơn buff", Toast.LENGTH_SHORT).show()
                                                }
                                            processingId = ""
                                        }
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.Cancel, contentDescription = null, tint = DangerRed, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Từ chối", color = DangerRed, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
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
