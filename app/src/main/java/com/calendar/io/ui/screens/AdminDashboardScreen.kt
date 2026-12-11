package com.calendar.io.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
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
import com.calendar.io.data.ContentReport
import com.calendar.io.data.FanpageItem
import com.calendar.io.data.FanpagePostItem
import com.calendar.io.data.FanpageRepository
import com.calendar.io.data.MaintenanceState
import com.calendar.io.data.SocialRepository
import com.calendar.io.data.UpgradeRepository
import com.calendar.io.data.UserPresenceInfo
import com.calendar.io.data.UserSocialMeta
import com.calendar.io.data.UserWallet
import com.calendar.io.data.VerificationRequestItem
import com.calendar.io.data.VoucherItem
import com.calendar.io.data.WalletRepository
import com.calendar.io.model.BuffRequest
import com.calendar.io.model.SocialPost
import com.calendar.io.model.UserAccount
import com.calendar.io.model.UserRole
import com.calendar.io.ui.components.OnlineStatusPill
import com.calendar.io.ui.components.UserAvatarView
import com.calendar.io.ui.components.VerifiedBadgeIcon
import com.calendar.io.ui.theme.AmberAccent
import com.calendar.io.ui.theme.DangerRed
import com.calendar.io.ui.theme.EmeraldPrimary
import com.calendar.io.ui.theme.FacebookBlue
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
    val reports by remember { SocialRepository.observeAllReports() }.collectAsState(initial = emptyList())
    val userMetaMap by remember { SocialRepository.observeAllUserSocialMeta() }.collectAsState(initial = emptyMap())
    val fanpages by remember { FanpageRepository.observeAllPages() }.collectAsState(initial = emptyList())
    val pagePosts by remember { FanpageRepository.observeAllPagePosts() }.collectAsState(initial = emptyList())
    val verifyRequests by remember { FanpageRepository.observeAllVerificationRequests() }.collectAsState(initial = emptyList())
    val walletsMap by remember { WalletRepository.observeAllWallets() }.collectAsState(initial = emptyMap())
    val allVouchers by remember { WalletRepository.observeAllVouchers() }.collectAsState(initial = emptyList())
    val announcement by storage.observeSystemAnnouncement().collectAsState(initial = "")
    val maintenanceState by storage.observeMaintenanceState().collectAsState(initial = MaintenanceState())
    val guestLoginEnabled by storage.observeGuestLoginEnabled().collectAsState(initial = true)
    val savedZaloPhone by storage.observeAdminZaloPhone().collectAsState(initial = "")

    // 0: Hệ thống | 1: Buff | 2: Báo cáo | 3: Tick xanh | 4: Voucher
    var adminTabIndex by remember { mutableIntStateOf(0) }
    val pendingBuffCount = remember(buffRequests) { buffRequests.count { it.status == "PENDING" } }
    val pendingReportsCount = remember(reports) { reports.count { it.status == "PENDING" } }
    val pendingVerifyCount = remember(verifyRequests) { verifyRequests.count { it.status == "PENDING" } }
    val badDebtUserCount = remember(walletsMap) { walletsMap.values.count { it.isOverdueBadDebt() } }

    var announcementInput by remember(announcement) { mutableStateOf(announcement) }
    var maintenanceMsgInput by remember(maintenanceState.message) { mutableStateOf(maintenanceState.message) }
    var zaloInput by remember(savedZaloPhone) { mutableStateOf(savedZaloPhone) }
    var userSearchQuery by remember { mutableStateOf("") }
    var onlyBadDebtFilter by remember { mutableStateOf(false) }

    var resetPasswordTarget by remember { mutableStateOf<UserAccount?>(null) }
    var newPasswordText by remember { mutableStateOf("") }
    var deleteUserTarget by remember { mutableStateOf<UserAccount?>(null) }
    var walletManageTarget by remember { mutableStateOf<UserAccount?>(null) }
    var showClearChatConfirm by remember { mutableStateOf(false) }

    val filteredUsers = remember(users, userSearchQuery, onlyBadDebtFilter, walletsMap) {
        users.filter { u ->
            val matchQuery = userSearchQuery.isBlank() ||
                u.displayName.contains(userSearchQuery, ignoreCase = true) ||
                u.username.contains(userSearchQuery, ignoreCase = true)
            val matchDebt = !onlyBadDebtFilter || (walletsMap[u.id]?.isOverdueBadDebt() == true)
            matchQuery && matchDebt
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
                pendingBuffCount = if (isFullAdmin) pendingBuffCount else 0,
                showReportsTab = isFullAdmin,
                pendingReportsCount = pendingReportsCount,
                showVerifyTab = isFullAdmin,
                pendingVerifyCount = pendingVerifyCount,
                showVoucherTab = isFullAdmin,
                onSelectTab = { adminTabIndex = it }
            )
            AdminBuffTabPane(
                storage = storage,
                currentUser = currentUser,
                users = users,
                posts = posts,
                fanpages = fanpages,
                pagePosts = pagePosts,
                buffRequests = buffRequests,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            )
        }
        return
    }

    if (isFullAdmin && adminTabIndex == 2) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Transparent)
        ) {
            AdminTabSwitcherRow(
                selectedTab = adminTabIndex,
                pendingBuffCount = pendingBuffCount,
                showReportsTab = true,
                pendingReportsCount = pendingReportsCount,
                showVerifyTab = true,
                pendingVerifyCount = pendingVerifyCount,
                showVoucherTab = true,
                onSelectTab = { adminTabIndex = it }
            )
            AdminReportsTabPane(
                storage = storage,
                users = users,
                reports = reports,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            )
        }
        return
    }

    if (isFullAdmin && adminTabIndex == 3) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Transparent)
        ) {
            AdminTabSwitcherRow(
                selectedTab = adminTabIndex,
                pendingBuffCount = pendingBuffCount,
                showReportsTab = true,
                pendingReportsCount = pendingReportsCount,
                showVerifyTab = true,
                pendingVerifyCount = pendingVerifyCount,
                showVoucherTab = true,
                onSelectTab = { adminTabIndex = it }
            )
            AdminVerificationTabPane(
                users = users,
                userMetaMap = userMetaMap,
                fanpages = fanpages,
                verifyRequests = verifyRequests,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            )
        }
        return
    }

    if (isFullAdmin && adminTabIndex == 4) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Transparent)
        ) {
            AdminTabSwitcherRow(
                selectedTab = adminTabIndex,
                pendingBuffCount = pendingBuffCount,
                showReportsTab = true,
                pendingReportsCount = pendingReportsCount,
                showVerifyTab = true,
                pendingVerifyCount = pendingVerifyCount,
                showVoucherTab = true,
                onSelectTab = { adminTabIndex = it }
            )
            AdminVoucherTabPane(
                currentUser = currentUser,
                vouchers = allVouchers,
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
                    pendingBuffCount = if (isFullAdmin) pendingBuffCount else 0,
                    showReportsTab = isFullAdmin,
                    pendingReportsCount = pendingReportsCount,
                    showVerifyTab = isFullAdmin,
                    pendingVerifyCount = pendingVerifyCount,
                    showVoucherTab = isFullAdmin,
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
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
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
                                    color = MaterialTheme.colorScheme.onSurface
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
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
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
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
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
                                        UpgradeRepository.saveGlobalAnnouncement(
                                            active = announcementInput.isNotBlank(),
                                            title = "Thông báo từ Quản trị viên",
                                            content = announcementInput.trim(),
                                            adminName = currentUser.displayName.ifBlank { "Admin" }
                                        )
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
                                        UpgradeRepository.saveGlobalAnnouncement(
                                            active = false,
                                            title = "",
                                            content = "",
                                            adminName = currentUser.displayName.ifBlank { "Admin" }
                                        )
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
                    color = MaterialTheme.colorScheme.onBackground
                )
                OutlinedTextField(
                    value = userSearchQuery,
                    onValueChange = { userSearchQuery = it },
                    placeholder = { Text("Tìm theo tên hiển thị hoặc @username...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                if (canAccessBuffTab) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !onlyBadDebtFilter,
                            onClick = { onlyBadDebtFilter = false },
                            label = { Text("Tất cả (${users.size})", fontSize = 11.5.sp, fontWeight = FontWeight.Bold) }
                        )
                        FilterChip(
                            selected = onlyBadDebtFilter,
                            onClick = { onlyBadDebtFilter = true },
                            leadingIcon = {
                                Icon(Icons.Default.Warning, contentDescription = null, tint = DangerRed, modifier = Modifier.size(15.dp))
                            },
                            label = {
                                Text(
                                    "Nợ xấu ($badDebtUserCount)",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (badDebtUserCount > 0) DangerRed else LocalContentColor.current
                                )
                            }
                        )
                    }
                }
            }
        }

        items(
            count = filteredUsers.size,
            key = { idx -> filteredUsers[idx].id }
        ) { idx ->
            val user = filteredUsers[idx]
            val isMe = user.id == currentUser.id
            val totalFol = user.followerIds.size + user.boostedFollowers
            val isVerified = userMetaMap[user.id]?.isVerified == true
            val userWallet = walletsMap[user.id] ?: UserWallet(userId = user.id)
            val isBadDebt = userWallet.isOverdueBadDebt()
            val presence = remember(user.id, user.lastActive, user.isBanned) {
                UserPresenceInfo(
                    userId = user.id,
                    username = user.username,
                    displayName = user.displayName,
                    avatar = user.avatarUrl,
                    lastActive = user.lastActive,
                    isBanned = user.isBanned
                )
            }

            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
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
                                VerifiedBadgeIcon(isVerified = isVerified, size = 15.dp)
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
                            // Thông tin ví & cảnh báo Nợ xấu (CHỈ hiển thị trong Control Panel cho Admin & CTV)
                            Text(
                                text = "💰 Ví: ${WalletRepository.formatVnd(userWallet.balanceVnd)}" +
                                    if (userWallet.debtVnd > 0L) " • Nợ: ${WalletRepository.formatVnd(userWallet.debtVnd)}" else "",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (userWallet.debtVnd > 0L) AmberAccent else EmeraldPrimary
                            )
                            if (isBadDebt && canAccessBuffTab) {
                                Spacer(modifier = Modifier.height(3.dp))
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = DangerRed.copy(alpha = 0.15f)
                                ) {
                                    Text(
                                        text = "⚠️ NỢ XẤU • Trễ hạn ${userWallet.overdueDays()} ngày • Nợ ${WalletRepository.formatVnd(userWallet.debtVnd)}",
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = DangerRed,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            OnlineStatusPill(presence = presence)
                        }
                    }

                    if (isFullAdmin) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    val nextVerified = !isVerified
                                    scope.launch {
                                        SocialRepository.setUserVerified(user.id, nextVerified)
                                            .onSuccess {
                                                Toast.makeText(
                                                    context,
                                                    if (nextVerified) "Đã cấp Tích xanh cho ${user.displayName}!"
                                                    else "Đã gỡ Tích xanh của ${user.displayName}",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Verified,
                                    contentDescription = null,
                                    tint = if (isVerified) Color(0xFF64748B) else Color(0xFF1D9BF0),
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (isVerified) "Gỡ tick xanh" else "Cấp tick xanh",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isVerified) Color(0xFF64748B) else Color(0xFF1D9BF0)
                                )
                            }

                            OutlinedButton(
                                onClick = { walletManageTarget = user },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AccountBalanceWallet,
                                    contentDescription = null,
                                    tint = EmeraldPrimary,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Ví tiền (+/-)",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = EmeraldPrimary
                                )
                            }
                        }
                    }

                    if (isFullAdmin && !isMe) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    val nextBanned = !user.isBanned
                                    scope.launch {
                                        storage.toggleBanUserOnline(user.id, user.isBanned)
                                        UpgradeRepository.setUserAccountBanned(
                                            targetUserId = user.id,
                                            banned = nextBanned,
                                            reason = if (nextBanned) "Tài khoản bị khóa bởi Quản trị viên" else ""
                                        )
                                        Toast.makeText(
                                            context,
                                            if (nextBanned) "Đã khóa tài khoản ${user.displayName}"
                                            else "Đã mở khóa tài khoản ${user.displayName}",
                                            Toast.LENGTH_SHORT
                                        ).show()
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

    val walletTarget = walletManageTarget
    if (isFullAdmin && walletTarget != null) {
        val targetWallet = walletsMap[walletTarget.id] ?: UserWallet(userId = walletTarget.id)
        var isCreditMode by remember(walletTarget.id) { mutableStateOf(true) }
        var amountText by remember(walletTarget.id) { mutableStateOf("100000") }
        var noteText by remember(walletTarget.id) { mutableStateOf("Nạp tiền qua Zalo Admin") }
        var isWorking by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { if (!isWorking) walletManageTarget = null },
            icon = {
                Icon(Icons.Default.AccountBalanceWallet, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(30.dp))
            },
            title = {
                Text("Quản lý ví: ${walletTarget.displayName}", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                "Số dư hiện tại: ${WalletRepository.formatVnd(targetWallet.balanceVnd)}",
                                fontWeight = FontWeight.ExtraBold,
                                color = EmeraldPrimary,
                                fontSize = 13.sp
                            )
                            Text(
                                "Dư nợ trả góp: ${WalletRepository.formatVnd(targetWallet.debtVnd)}" +
                                    if (targetWallet.isOverdueBadDebt()) " (⚠️ NỢ XẤU - Trễ ${targetWallet.overdueDays()} ngày)" else "",
                                fontWeight = FontWeight.Bold,
                                color = if (targetWallet.debtVnd > 0L) DangerRed else Color(0xFF64748B),
                                fontSize = 12.sp
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        FilterChip(
                            selected = isCreditMode,
                            onClick = {
                                isCreditMode = true
                                noteText = "Nạp tiền qua Zalo Admin"
                            },
                            label = { Text("➕ Cộng tiền", fontWeight = FontWeight.Bold, fontSize = 12.sp) },
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = !isCreditMode,
                            onClick = {
                                isCreditMode = false
                                noteText = "Admin điều chỉnh trừ tiền"
                            },
                            label = { Text("➖ Trừ tiền", fontWeight = FontWeight.Bold, fontSize = 12.sp) },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { raw -> amountText = raw.filter { it.isDigit() }.take(10) },
                        label = { Text("Số tiền (Coin)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        listOf("50000", "100000", "200000", "500000").forEach { preset ->
                            AssistChip(
                                onClick = { amountText = preset },
                                label = { Text("${preset.toInt() / 1000}k", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    OutlinedTextField(
                        value = noteText,
                        onValueChange = { noteText = it },
                        label = { Text("Ghi chú giao dịch") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (targetWallet.debtVnd > 0L) {
                        OutlinedButton(
                            enabled = !isWorking,
                            onClick = {
                                isWorking = true
                                scope.launch {
                                    WalletRepository.adminClearUserDebt(
                                        targetUserId = walletTarget.id,
                                        adminName = currentUser.displayName
                                    ).onSuccess {
                                        Toast.makeText(context, "Đã tất toán nợ & gỡ trạng thái Nợ xấu cho ${walletTarget.displayName}!", Toast.LENGTH_LONG).show()
                                        walletManageTarget = null
                                    }.onFailure { err ->
                                        Toast.makeText(context, err.message ?: "Lỗi xóa nợ", Toast.LENGTH_SHORT).show()
                                    }
                                    isWorking = false
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = FacebookBlue, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Xác nhận tất toán nợ & Gỡ nợ xấu", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = FacebookBlue)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !isWorking && (amountText.toLongOrNull() ?: 0L) > 0L,
                    onClick = {
                        val amt = amountText.toLongOrNull() ?: 0L
                        val delta = if (isCreditMode) amt else -amt
                        isWorking = true
                        scope.launch {
                            WalletRepository.adminAdjustBalance(
                                targetUserId = walletTarget.id,
                                deltaVnd = delta,
                                note = noteText,
                                adminName = currentUser.displayName
                            ).onSuccess {
                                Toast.makeText(
                                    context,
                                    if (isCreditMode) "Đã cộng +${WalletRepository.formatVnd(amt)} cho ${walletTarget.displayName}!"
                                    else "Đã trừ -${WalletRepository.formatVnd(amt)} của ${walletTarget.displayName}!",
                                    Toast.LENGTH_LONG
                                ).show()
                                walletManageTarget = null
                            }.onFailure { err ->
                                Toast.makeText(context, err.message ?: "Lỗi điều chỉnh ví", Toast.LENGTH_SHORT).show()
                            }
                            isWorking = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = if (isCreditMode) EmeraldPrimary else DangerRed)
                ) {
                    Text(if (isWorking) "Đang lưu..." else if (isCreditMode) "Cộng tiền" else "Trừ tiền", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(enabled = !isWorking, onClick = { walletManageTarget = null }) { Text("Đóng") }
            }
        )
    }
}

@Composable
private fun AdminTabSwitcherRow(
    selectedTab: Int,
    pendingBuffCount: Int,
    showReportsTab: Boolean,
    pendingReportsCount: Int,
    showVerifyTab: Boolean = false,
    pendingVerifyCount: Int = 0,
    showVoucherTab: Boolean = false,
    onSelectTab: (Int) -> Unit,
    useHorizontalPadding: Boolean = true
) {
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        contentPadding = PaddingValues(horizontal = if (useHorizontalPadding) 14.dp else 0.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            FilterChip(
                selected = selectedTab == 0,
                onClick = { onSelectTab(0) },
                leadingIcon = {
                    Icon(Icons.Default.AdminPanelSettings, contentDescription = null, modifier = Modifier.size(16.dp))
                },
                label = {
                    Text("Hệ thống", fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
                }
            )
        }
        item {
            FilterChip(
                selected = selectedTab == 1,
                onClick = { onSelectTab(1) },
                leadingIcon = {
                    Icon(Icons.Default.RocketLaunch, contentDescription = null, modifier = Modifier.size(16.dp))
                },
                label = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Buff", fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
                        if (pendingBuffCount > 0) {
                            Spacer(modifier = Modifier.width(5.dp))
                            Surface(shape = CircleShape, color = DangerRed) {
                                Text(
                                    text = pendingBuffCount.toString(),
                                    color = Color.White,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                }
            )
        }
        if (showReportsTab) {
            item {
                FilterChip(
                    selected = selectedTab == 2,
                    onClick = { onSelectTab(2) },
                    leadingIcon = {
                        Icon(Icons.Default.Flag, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    label = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Báo cáo", fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
                            if (pendingReportsCount > 0) {
                                Spacer(modifier = Modifier.width(5.dp))
                                Surface(shape = CircleShape, color = DangerRed) {
                                    Text(
                                        text = pendingReportsCount.toString(),
                                        color = Color.White,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }
                    }
                )
            }
        }
        if (showVerifyTab) {
            item {
                FilterChip(
                    selected = selectedTab == 3,
                    onClick = { onSelectTab(3) },
                    leadingIcon = {
                        Icon(
                            Icons.Default.Verified,
                            contentDescription = null,
                            tint = if (selectedTab == 3) FacebookBlue else LocalContentColor.current,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Tick xanh", fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
                            if (pendingVerifyCount > 0) {
                                Spacer(modifier = Modifier.width(5.dp))
                                Surface(shape = CircleShape, color = DangerRed) {
                                    Text(
                                        text = pendingVerifyCount.toString(),
                                        color = Color.White,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }
                    }
                )
            }
        }
        if (showVoucherTab) {
            item {
                FilterChip(
                    selected = selectedTab == 4,
                    onClick = { onSelectTab(4) },
                    leadingIcon = {
                        Icon(
                            Icons.Default.ConfirmationNumber,
                            contentDescription = null,
                            tint = if (selectedTab == 4) Color(0xFF9333EA) else LocalContentColor.current,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = {
                        Text("Voucher", fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
                    }
                )
            }
        }
    }
}

@Composable
private fun AdminVoucherTabPane(
    currentUser: UserAccount,
    vouchers: List<VoucherItem>,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var codeInput by remember { mutableStateOf("") }
    // CREDIT_WALLET | DISCOUNT_PERCENT | DISCOUNT_AMOUNT
    var voucherType by remember { mutableStateOf("CREDIT_WALLET") }
    var valueInput by remember { mutableStateOf("50000") }
    var maxUsesInput by remember { mutableStateOf("100") }
    var descInput by remember { mutableStateOf("") }
    var isCreating by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(2.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.ConfirmationNumber, contentDescription = null, tint = Color(0xFF9333EA), modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Tạo Voucher mới", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = Color(0xFF9333EA))
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedTextField(
                            value = codeInput,
                            onValueChange = { raw ->
                                codeInput = raw.uppercase().filter { it.isLetterOrDigit() || it == '_' || it == '-' }.take(24)
                            },
                            label = { Text("Mã Voucher (VD: NAP50K)") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = {
                                val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
                                val rnd = (1..8).map { chars.random() }.joinToString("")
                                codeInput = "CO$rnd"
                            },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp)
                        ) {
                            Text("Ngẫu nhiên", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    Text("Loại Voucher:", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item {
                            FilterChip(
                                selected = voucherType == "CREDIT_WALLET",
                                onClick = {
                                    voucherType = "CREDIT_WALLET"
                                    valueInput = "50000"
                                },
                                label = { Text("💰 Cộng tiền ví", fontWeight = FontWeight.Bold, fontSize = 11.5.sp) }
                            )
                        }
                        item {
                            FilterChip(
                                selected = voucherType == "DISCOUNT_PERCENT",
                                onClick = {
                                    voucherType = "DISCOUNT_PERCENT"
                                    valueInput = "20"
                                },
                                label = { Text("🏷️ Giảm % thanh toán", fontWeight = FontWeight.Bold, fontSize = 11.5.sp) }
                            )
                        }
                        item {
                            FilterChip(
                                selected = voucherType == "DISCOUNT_AMOUNT",
                                onClick = {
                                    voucherType = "DISCOUNT_AMOUNT"
                                    valueInput = "20000"
                                },
                                label = { Text("💸 Giảm tiền cụ thể", fontWeight = FontWeight.Bold, fontSize = 11.5.sp) }
                            )
                        }
                    }

                    Text(
                        text = when (voucherType) {
                            "CREDIT_WALLET" -> "Chỉ nhập tại mục riêng \"Nhập Voucher\" (Menu 3 gạch ≡) để cộng thẳng tiền vào ví."
                            "DISCOUNT_PERCENT" -> "Nhập tại bước thanh toán (Tick xanh, Buff, Quảng cáo) để giảm theo % hóa đơn (1–100%)."
                            else -> "Nhập tại bước thanh toán (Tick xanh, Buff, Quảng cáo) để trừ trực tiếp số tiền Coin cụ thể."
                        },
                        fontSize = 11.5.sp,
                        color = Color(0xFF64748B)
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = valueInput,
                            onValueChange = { raw -> valueInput = raw.filter { it.isDigit() }.take(10) },
                            label = {
                                Text(if (voucherType == "DISCOUNT_PERCENT") "Phần trăm (%)" else "Số tiền (Coin)")
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1.2f)
                        )
                        OutlinedTextField(
                            value = maxUsesInput,
                            onValueChange = { raw -> maxUsesInput = raw.filter { it.isDigit() }.take(6) },
                            label = { Text("Số lượt (0=∞)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    OutlinedTextField(
                        value = descInput,
                        onValueChange = { descInput = it },
                        label = { Text("Mô tả ngắn (không bắt buộc)") },
                        placeholder = { Text("VD: Quà tặng thành viên mới") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Button(
                        enabled = !isCreating && codeInput.trim().length >= 3 && (valueInput.toLongOrNull() ?: 0L) > 0L,
                        onClick = {
                            val valNum = valueInput.toLongOrNull() ?: 0L
                            val usesNum = maxUsesInput.toIntOrNull() ?: 100
                            isCreating = true
                            scope.launch {
                                WalletRepository.createVoucher(
                                    rawCode = codeInput,
                                    type = voucherType,
                                    value = valNum,
                                    maxUses = usesNum,
                                    description = descInput,
                                    createdBy = currentUser.displayName
                                ).onSuccess { created ->
                                    codeInput = ""
                                    descInput = ""
                                    Toast.makeText(context, "Đã tạo Voucher ${created.code} thành công!", Toast.LENGTH_LONG).show()
                                }.onFailure { err ->
                                    Toast.makeText(context, err.message ?: "Lỗi tạo voucher", Toast.LENGTH_LONG).show()
                                }
                                isCreating = false
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF9333EA)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (isCreating) "Đang tạo..." else "Tạo Voucher ngay", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        item {
            Text(
                text = "Danh sách Voucher đã tạo (${vouchers.size})",
                fontWeight = FontWeight.ExtraBold,
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        if (vouchers.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        Text("Chưa có Voucher nào được tạo.", fontSize = 13.sp, color = Color(0xFF64748B))
                    }
                }
            }
        } else {
            items(vouchers, key = { "adm_voucher_${it.code}" }) { v ->
                val typeTag = when (v.type) {
                    "CREDIT_WALLET" -> "CỘNG TIỀN VÍ"
                    "DISCOUNT_PERCENT" -> "GIẢM % THANH TOÁN"
                    else -> "GIẢM TIỀN THANH TOÁN"
                }
                val typeColor = when (v.type) {
                    "CREDIT_WALLET" -> EmeraldPrimary
                    "DISCOUNT_PERCENT" -> FacebookBlue
                    else -> Color(0xFF9333EA)
                }
                val valueLabel = when (v.type) {
                    "CREDIT_WALLET" -> "+${WalletRepository.formatVnd(v.value)}"
                    "DISCOUNT_PERCENT" -> "-${v.value}%"
                    else -> "-${WalletRepository.formatVnd(v.value)}"
                }
                val usageText = if (v.maxUses > 0) "${v.usedByUserIds.size}/${v.maxUses} lượt" else "${v.usedByUserIds.size} lượt (∞)"

                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(1.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(v.code, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = typeColor)
                                Surface(shape = RoundedCornerShape(6.dp), color = typeColor.copy(alpha = 0.14f)) {
                                    Text(
                                        text = typeTag,
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = typeColor,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(valueLabel, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, color = typeColor)
                        }

                        Text(
                            text = "Đã dùng: $usageText • Trạng thái: ${if (v.isActive) "Đang hoạt động" else "Đã tắt"}" +
                                if (v.description.isNotBlank()) "\n${v.description}" else "",
                            fontSize = 12.sp,
                            color = Color(0xFF64748B)
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        WalletRepository.toggleVoucherActive(v.code, !v.isActive)
                                            .onSuccess {
                                                Toast.makeText(
                                                    context,
                                                    if (!v.isActive) "Đã bật Voucher ${v.code}" else "Đã tạm tắt Voucher ${v.code}",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = if (v.isActive) "Tạm tắt" else "Bật lại",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = if (v.isActive) AmberAccent else EmeraldPrimary
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        WalletRepository.deleteVoucher(v.code)
                                            .onSuccess {
                                                Toast.makeText(context, "Đã xóa Voucher ${v.code}", Toast.LENGTH_SHORT).show()
                                            }
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = null, tint = DangerRed, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Xóa", color = DangerRed, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminVerificationTabPane(
    users: List<UserAccount>,
    userMetaMap: Map<String, UserSocialMeta>,
    fanpages: List<FanpageItem>,
    verifyRequests: List<VerificationRequestItem>,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val timeFmt = remember { SimpleDateFormat("HH:mm dd/MM", Locale.getDefault()) }

    // 0: Yêu cầu chờ duyệt | 1: Người dùng | 2: Trang
    var subTab by remember { mutableIntStateOf(0) }
    var onlyPending by remember { mutableStateOf(true) }
    var userQuery by remember { mutableStateOf("") }
    var pageQuery by remember { mutableStateOf("") }

    val pendingCount = remember(verifyRequests) { verifyRequests.count { it.status == "PENDING" } }
    val verifiedUsersCount = remember(users, userMetaMap) {
        users.count { userMetaMap[it.id]?.isVerified == true }
    }
    val verifiedPagesCount = remember(fanpages) { fanpages.count { it.isVerified } }

    val visibleRequests = remember(verifyRequests, onlyPending) {
        if (onlyPending) verifyRequests.filter { it.status == "PENDING" } else verifyRequests
    }

    val filteredUsers = remember(users, userQuery) {
        val q = userQuery.trim()
        if (q.isBlank()) users
        else users.filter {
            it.displayName.contains(q, ignoreCase = true) ||
                it.username.contains(q, ignoreCase = true)
        }
    }

    val filteredPages = remember(fanpages, pageQuery) {
        val q = pageQuery.trim()
        if (q.isBlank()) fanpages
        else fanpages.filter {
            it.name.contains(q, ignoreCase = true) ||
                it.category.contains(q, ignoreCase = true)
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(2.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Verified, contentDescription = null, tint = FacebookBlue, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "Quản lý & Duyệt Tick xanh",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 15.sp,
                            color = FacebookBlue
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        AdminStatBox("Chờ duyệt", pendingCount.toString(), AmberAccent, Modifier.weight(1f))
                        AdminStatBox("User tích xanh", verifiedUsersCount.toString(), FacebookBlue, Modifier.weight(1f))
                        AdminStatBox("Trang tích xanh", verifiedPagesCount.toString(), EmeraldPrimary, Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(10.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            FilterChip(
                                selected = subTab == 0,
                                onClick = { subTab = 0 },
                                label = { Text("Yêu cầu ($pendingCount)", fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                            )
                        }
                        item {
                            FilterChip(
                                selected = subTab == 1,
                                onClick = { subTab = 1 },
                                leadingIcon = { Icon(Icons.Default.Person, contentDescription = null, modifier = Modifier.size(15.dp)) },
                                label = { Text("Người dùng (${users.size})", fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                            )
                        }
                        item {
                            FilterChip(
                                selected = subTab == 2,
                                onClick = { subTab = 2 },
                                leadingIcon = { Icon(Icons.Default.Flag, contentDescription = null, modifier = Modifier.size(15.dp)) },
                                label = { Text("Trang (${fanpages.size})", fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                            )
                        }
                    }
                }
            }
        }

        when (subTab) {
            0 -> {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = onlyPending,
                            onClick = { onlyPending = true },
                            label = { Text("Chờ duyệt ($pendingCount)", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                        )
                        FilterChip(
                            selected = !onlyPending,
                            onClick = { onlyPending = false },
                            label = { Text("Tất cả (${verifyRequests.size})", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                        )
                    }
                }

                if (visibleRequests.isEmpty()) {
                    item {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(Icons.Default.Verified, contentDescription = null, tint = Color(0xFF94A3B8), modifier = Modifier.size(40.dp))
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    if (onlyPending) "Không có yêu cầu cấp tick xanh nào đang chờ duyệt."
                                    else "Chưa có yêu cầu cấp tick xanh nào.",
                                    fontSize = 13.sp,
                                    color = Color(0xFF64748B)
                                )
                            }
                        }
                    }
                } else {
                    items(visibleRequests, key = { it.id }) { req ->
                        var isBusy by remember(req.id) { mutableStateOf(false) }
                        val isPageReq = req.targetType == "PAGE"
                        val statusColor = when (req.status) {
                            "APPROVED" -> EmeraldPrimary
                            "REJECTED" -> DangerRed
                            else -> AmberAccent
                        }
                        val statusLabel = when (req.status) {
                            "APPROVED" -> "ĐÃ DUYỆT"
                            "REJECTED" -> "TỪ CHỐI"
                            else -> "CHỜ DUYỆT"
                        }

                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            elevation = CardDefaults.cardElevation(2.dp)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    UserAvatarView(avatarData = req.targetAvatar, size = 44.dp, emojiFontSize = 20.sp)
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = if (isPageReq) FacebookBlue.copy(alpha = 0.14f) else IndigoPrimary.copy(alpha = 0.14f)
                                            ) {
                                                Text(
                                                    text = if (isPageReq) "TRANG" else "NGƯỜI DÙNG",
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = if (isPageReq) FacebookBlue else IndigoPrimary,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = statusColor.copy(alpha = 0.14f)
                                            ) {
                                                Text(
                                                    text = statusLabel,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = statusColor,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                        Spacer(Modifier.height(3.dp))
                                        Text(
                                            text = req.targetName,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 15.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "Người gửi: ${req.requesterName} • ${if (req.timestamp > 0L) timeFmt.format(Date(req.timestamp)) else ""}",
                                            fontSize = 11.sp,
                                            color = Color(0xFF64748B)
                                        )
                                    }
                                }

                                if (req.category.isNotBlank()) {
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        text = "Danh mục: ${req.category}",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = FacebookBlue
                                    )
                                }

                                if (req.reason.isNotBlank()) {
                                    Spacer(Modifier.height(6.dp))
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = "Lý do: ${req.reason}",
                                            fontSize = 12.sp,
                                            lineHeight = 17.sp,
                                            modifier = Modifier.padding(10.dp)
                                        )
                                    }
                                }

                                if (req.status == "PENDING") {
                                    Spacer(Modifier.height(10.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                        Button(
                                            enabled = !isBusy,
                                            onClick = {
                                                isBusy = true
                                                scope.launch {
                                                    FanpageRepository.approveVerificationRequest(req)
                                                        .onSuccess {
                                                            Toast.makeText(context, "Đã cấp tick xanh cho ${req.targetName}!", Toast.LENGTH_SHORT).show()
                                                        }
                                                        .onFailure {
                                                            Toast.makeText(context, it.message ?: "Lỗi duyệt tick xanh", Toast.LENGTH_SHORT).show()
                                                        }
                                                    isBusy = false
                                                }
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = FacebookBlue),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Default.Verified, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(5.dp))
                                            Text(if (isBusy) "Đang duyệt..." else "Duyệt & Cấp", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                        }
                                        OutlinedButton(
                                            enabled = !isBusy,
                                            onClick = {
                                                isBusy = true
                                                scope.launch {
                                                    FanpageRepository.rejectVerificationRequest(req)
                                                        .onSuccess {
                                                            Toast.makeText(context, "Đã từ chối yêu cầu của ${req.targetName}", Toast.LENGTH_SHORT).show()
                                                        }
                                                    isBusy = false
                                                }
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Default.Cancel, contentDescription = null, tint = DangerRed, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(5.dp))
                                            Text("Từ chối", color = DangerRed, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            1 -> {
                item {
                    OutlinedTextField(
                        value = userQuery,
                        onValueChange = { userQuery = it },
                        placeholder = { Text("Tìm người dùng theo tên hoặc @username...", fontSize = 13.sp) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                items(filteredUsers, key = { "verify_user_${it.id}" }) { u ->
                    val isVerified = userMetaMap[u.id]?.isVerified == true
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(1.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            UserAvatarView(avatarData = u.avatarUrl, size = 42.dp, emojiFontSize = 19.sp)
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = u.displayName,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    VerifiedBadgeIcon(isVerified = isVerified, size = 14.dp)
                                }
                                Text("@${u.username}", fontSize = 11.sp, color = Color(0xFF64748B))
                            }
                            Spacer(Modifier.width(8.dp))
                            if (isVerified) {
                                OutlinedButton(
                                    onClick = {
                                        scope.launch {
                                            SocialRepository.setUserVerified(u.id, false)
                                                .onSuccess {
                                                    Toast.makeText(context, "Đã gỡ tick xanh của ${u.displayName}", Toast.LENGTH_SHORT).show()
                                                }
                                        }
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text("Gỡ tick", color = DangerRed, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                            } else {
                                Button(
                                    onClick = {
                                        scope.launch {
                                            SocialRepository.setUserVerified(u.id, true)
                                                .onSuccess {
                                                    Toast.makeText(context, "Đã cấp tick xanh cho ${u.displayName}!", Toast.LENGTH_SHORT).show()
                                                }
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = FacebookBlue),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Icon(Icons.Default.Verified, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Cấp tick", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }

            else -> {
                item {
                    OutlinedTextField(
                        value = pageQuery,
                        onValueChange = { pageQuery = it },
                        placeholder = { Text("Tìm Trang theo tên hoặc danh mục...", fontSize = 13.sp) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (filteredPages.isEmpty()) {
                    item {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("Chưa có Trang nào phù hợp.", fontSize = 13.sp, color = Color(0xFF64748B))
                            }
                        }
                    }
                } else {
                    items(filteredPages, key = { "verify_page_${it.id}" }) { p ->
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            elevation = CardDefaults.cardElevation(1.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                UserAvatarView(avatarData = p.avatarUrl, size = 44.dp, emojiFontSize = 20.sp)
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = p.name,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        VerifiedBadgeIcon(isVerified = p.isVerified, size = 14.dp)
                                    }
                                    Text(
                                        text = "${p.category} • ${p.followerIds.size + p.boostedFollowers} người theo dõi",
                                        fontSize = 11.sp,
                                        color = Color(0xFF64748B),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                if (p.isVerified) {
                                    OutlinedButton(
                                        onClick = {
                                            scope.launch {
                                                FanpageRepository.setFanpageVerified(p.id, false)
                                                    .onSuccess {
                                                        Toast.makeText(context, "Đã gỡ tick xanh của Trang ${p.name}", Toast.LENGTH_SHORT).show()
                                                    }
                                            }
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                    ) {
                                        Text("Gỡ tick", color = DangerRed, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    }
                                } else {
                                    Button(
                                        onClick = {
                                            scope.launch {
                                                FanpageRepository.setFanpageVerified(p.id, true)
                                                    .onSuccess {
                                                        Toast.makeText(context, "Đã cấp tick xanh cho Trang ${p.name}!", Toast.LENGTH_SHORT).show()
                                                    }
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = FacebookBlue),
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                    ) {
                                        Icon(Icons.Default.Verified, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Cấp tick", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    }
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
private fun AdminReportsTabPane(
    storage: AppStorage,
    users: List<UserAccount>,
    reports: List<ContentReport>,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var onlyPending by remember { mutableStateOf(true) }

    val visibleReports = remember(reports, onlyPending) {
        if (onlyPending) reports.filter { it.status == "PENDING" } else reports
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "report_filter_row") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = onlyPending,
                    onClick = { onlyPending = true },
                    label = {
                        Text(
                            text = "Chờ xử lý (${reports.count { it.status == "PENDING" }})",
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }
                )
                FilterChip(
                    selected = !onlyPending,
                    onClick = { onlyPending = false },
                    label = {
                        Text(
                            text = "Tất cả (${reports.size})",
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }
                )
            }
        }

        if (visibleReports.isEmpty()) {
            item(key = "report_empty") {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(2.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.Default.VerifiedUser,
                            contentDescription = null,
                            tint = Color(0xFF16A34A),
                            modifier = Modifier.size(40.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = if (onlyPending) "Không có báo cáo vi phạm nào đang chờ xử lý" else "Chưa có báo cáo vi phạm nào",
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF475569),
                            fontSize = 14.sp
                        )
                    }
                }
            }
        } else {
            items(
                count = visibleReports.size,
                key = { idx -> "rep_${idx}_${visibleReports[idx].id}" }
            ) { idx ->
                val rep = visibleReports[idx]
                val timeStr = remember(rep.createdAt) {
                    runCatching {
                        if (rep.createdAt > 0L) SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).format(Date(rep.createdAt))
                        else ""
                    }.getOrDefault("")
                }

                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(2.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (rep.targetType == "POST") IndigoPrimary.copy(alpha = 0.14f) else DangerRed.copy(alpha = 0.14f)
                                ) {
                                    Text(
                                        text = if (rep.targetType == "POST") "BÀI VIẾT" else "TÀI KHOẢN",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (rep.targetType == "POST") IndigoPrimary else DangerRed,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                Text(
                                    text = "Bởi ${rep.reporterName}",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFF64748B)
                                )
                            }

                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = when (rep.status) {
                                    "RESOLVED" -> Color(0xFF16A34A).copy(alpha = 0.15f)
                                    "DISMISSED" -> Color(0xFF94A3B8).copy(alpha = 0.2f)
                                    else -> AmberAccent.copy(alpha = 0.18f)
                                }
                            ) {
                                Text(
                                    text = when (rep.status) {
                                        "RESOLVED" -> "ĐÃ XỬ LÝ"
                                        "DISMISSED" -> "ĐÃ BỎ QUA"
                                        else -> "CHỜ XỬ LÝ"
                                    },
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = when (rep.status) {
                                        "RESOLVED" -> Color(0xFF16A34A)
                                        "DISMISSED" -> Color(0xFF64748B)
                                        else -> Color(0xFFB45309)
                                    },
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = rep.targetLabel.ifBlank { "ID: ${rep.targetId}" },
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Lý do: ${rep.reason}",
                                    fontSize = 12.sp,
                                    color = DangerRed
                                )
                                if (timeStr.isNotBlank()) {
                                    Text(text = timeStr, fontSize = 10.sp, color = Color(0xFF64748B))
                                }
                            }
                        }

                        if (rep.status == "PENDING") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (rep.targetType == "POST") {
                                    Button(
                                        onClick = {
                                            scope.launch {
                                                storage.deleteSocialPostOnline(rep.targetId)
                                                SocialRepository.updateReportStatus(rep.id, "RESOLVED")
                                                Toast.makeText(context, "Đã xóa bài viết vi phạm!", Toast.LENGTH_SHORT).show()
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = DangerRed),
                                        contentPadding = PaddingValues(horizontal = 8.dp),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Xóa bài", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }

                                Button(
                                    onClick = {
                                        scope.launch {
                                            val ownerId = rep.targetOwnerId.ifBlank { rep.targetId }
                                            val targetUser = users.find { it.id == ownerId }
                                            if (targetUser != null && !targetUser.isBanned) {
                                                storage.toggleBanUserOnline(targetUser.id, false)
                                            }
                                            UpgradeRepository.setUserAccountBanned(
                                                targetUserId = ownerId,
                                                banned = true,
                                                reason = "Vi phạm cộng đồng: ${rep.reason}"
                                            )
                                            SocialRepository.updateReportStatus(rep.id, "RESOLVED")
                                            Toast.makeText(context, "Đã khóa tài khoản vi phạm!", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = AmberAccent),
                                    contentPadding = PaddingValues(horizontal = 8.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Khóa TK", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                }

                                OutlinedButton(
                                    onClick = {
                                        scope.launch {
                                            SocialRepository.updateReportStatus(rep.id, "DISMISSED")
                                            Toast.makeText(context, "Đã bỏ qua báo cáo", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Bỏ qua", fontSize = 11.sp, fontWeight = FontWeight.Bold)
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
private fun AdminBuffTabPane(
    storage: AppStorage,
    currentUser: UserAccount,
    users: List<UserAccount>,
    posts: List<SocialPost>,
    fanpages: List<FanpageItem>,
    pagePosts: List<FanpagePostItem>,
    buffRequests: List<BuffRequest>,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isFullAdmin = currentUser.role == UserRole.ADMIN

    var subTabIndex by remember { mutableIntStateOf(0) }

    val pendingCount = remember(buffRequests) { buffRequests.count { it.status == "PENDING" } }
    val visibleRequests = remember(buffRequests, isFullAdmin, currentUser.id) {
        if (isFullAdmin) buffRequests
        else buffRequests.filter { it.requesterId == currentUser.id }
    }

    // 0: Người dùng | 1: Trang
    var targetScope by remember { mutableIntStateOf(0) }
    // 0: Follow | 1: Like bài | 2: Share bài (khi targetScope == 1 sẽ map sang buffType 3, 4, 5)
    var buffActionIndex by remember { mutableIntStateOf(0) }
    val effectiveBuffType = if (targetScope == 0) buffActionIndex else (buffActionIndex + 3)

    var isSetExact by remember { mutableStateOf(false) }
    var amountInput by remember { mutableStateOf("100") }
    var selectedUserId by remember { mutableStateOf("") }
    var selectedPostId by remember { mutableStateOf("") }
    var selectedPageId by remember { mutableStateOf("") }
    var selectedPagePostId by remember { mutableStateOf("") }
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

    LaunchedEffect(fanpages) {
        if (selectedPageId.isBlank() && fanpages.isNotEmpty()) {
            selectedPageId = fanpages.first().id
        }
    }

    LaunchedEffect(pagePosts) {
        if (selectedPagePostId.isBlank() && pagePosts.isNotEmpty()) {
            selectedPagePostId = pagePosts.first().id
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

    val filteredPages = remember(fanpages, searchFilter) {
        if (searchFilter.isBlank()) fanpages
        else fanpages.filter {
            it.name.contains(searchFilter, ignoreCase = true) ||
                it.category.contains(searchFilter, ignoreCase = true)
        }
    }

    val filteredPagePosts = remember(pagePosts, searchFilter) {
        if (searchFilter.isBlank()) pagePosts
        else pagePosts.filter {
            it.pageName.contains(searchFilter, ignoreCase = true) ||
                it.content.contains(searchFilter, ignoreCase = true)
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "buff_subtabs") {
            Row(
                modifier = Modifier.fillMaxWidth(),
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
        }

        if (subTabIndex == 1) {
            if (visibleRequests.isEmpty()) {
                item(key = "buff_empty_req") {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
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
                    count = visibleRequests.size,
                    key = { idx -> "req_${idx}_${visibleRequests[idx].id}" }
                ) { index ->
                    BuffRequestItemCard(
                        storage = storage,
                        isFullAdmin = isFullAdmin,
                        req = visibleRequests[index]
                    )
                }
            }
        } else {
            item(key = "buff_form_card") {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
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
                                color = MaterialTheme.colorScheme.onSurface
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

                        // Chọn đối tượng Buff: Người dùng hoặc Trang
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = targetScope == 0,
                                onClick = { targetScope = 0 },
                                leadingIcon = { Icon(Icons.Default.Person, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                label = { Text("Cho Người dùng", fontWeight = FontWeight.Bold, fontSize = 12.sp) },
                                modifier = Modifier.weight(1f)
                            )
                            FilterChip(
                                selected = targetScope == 1,
                                onClick = { targetScope = 1 },
                                leadingIcon = { Icon(Icons.Default.Flag, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                label = { Text("Cho Trang (${fanpages.size})", fontWeight = FontWeight.Bold, fontSize = 12.sp) },
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = buffActionIndex == 0,
                                onClick = { buffActionIndex = 0 },
                                label = { Text(if (targetScope == 1) "Follow Trang" else "Theo dõi", fontWeight = FontWeight.Bold, fontSize = 11.5.sp) },
                                modifier = Modifier.weight(1f)
                            )
                            FilterChip(
                                selected = buffActionIndex == 1,
                                onClick = { buffActionIndex = 1 },
                                label = { Text("Like bài", fontWeight = FontWeight.Bold, fontSize = 11.5.sp) },
                                modifier = Modifier.weight(1f)
                            )
                            FilterChip(
                                selected = buffActionIndex == 2,
                                onClick = { buffActionIndex = 2 },
                                label = { Text("Share bài", fontWeight = FontWeight.Bold, fontSize = 11.5.sp) },
                                modifier = Modifier.weight(1f)
                            )
                        }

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
                                val targetId = when (effectiveBuffType) {
                                    0 -> selectedUserId
                                    1, 2 -> selectedPostId
                                    3 -> selectedPageId
                                    else -> selectedPagePostId
                                }
                                if (targetId.isBlank()) {
                                    val missingMsg = when (effectiveBuffType) {
                                        0 -> "Chưa chọn tài khoản!"
                                        1, 2 -> "Chưa chọn bài viết người dùng!"
                                        3 -> "Chưa chọn Trang!"
                                        else -> "Chưa chọn bài viết của Trang!"
                                    }
                                    Toast.makeText(context, missingMsg, Toast.LENGTH_SHORT).show()
                                    return@Button
                                }

                                isProcessing = true
                                scope.launch {
                                    if (isFullAdmin) {
                                        val res = when (effectiveBuffType) {
                                            0 -> storage.adminBuffFollowersOnline(targetId, num, isSetExact)
                                            1 -> storage.adminBuffPostLikesOnline(targetId, num, isSetExact)
                                            2 -> storage.adminBuffPostSharesOnline(targetId, num, isSetExact)
                                            3 -> FanpageRepository.buffPageFollowers(targetId, num, isSetExact)
                                            4 -> FanpageRepository.buffPagePostLikes(targetId, num, isSetExact)
                                            else -> FanpageRepository.buffPagePostShares(targetId, num, isSetExact)
                                        }
                                        isProcessing = false
                                        res.onSuccess {
                                            Toast.makeText(context, "Đã buff thành công!", Toast.LENGTH_SHORT).show()
                                        }.onFailure { err ->
                                            Toast.makeText(context, err.message ?: "Lỗi thực hiện buff", Toast.LENGTH_SHORT).show()
                                        }
                                    } else {
                                        val targetLabel = when (effectiveBuffType) {
                                            0 -> {
                                                val u = users.find { it.id == targetId }
                                                if (u != null) "${u.displayName} (@${u.username})" else targetId
                                            }
                                            1, 2 -> {
                                                val p = posts.find { it.id == targetId }
                                                if (p != null) {
                                                    val preview = p.content.ifBlank { "[Bài viết hình ảnh]" }.take(35)
                                                    "Bài của ${p.authorName}: $preview"
                                                } else targetId
                                            }
                                            3 -> {
                                                val pg = fanpages.find { it.id == targetId }
                                                if (pg != null) "Trang ${pg.name}" else targetId
                                            }
                                            else -> {
                                                val pp = pagePosts.find { it.id == targetId }
                                                if (pp != null) {
                                                    val preview = pp.content.ifBlank { "[Bài viết Trang]" }.take(35)
                                                    "Bài Trang ${pp.pageName}: $preview"
                                                } else targetId
                                            }
                                        }

                                        val res = storage.submitBuffRequestByCtvOnline(
                                            requester = currentUser,
                                            buffType = effectiveBuffType,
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

            item(key = "buff_search_card") {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(2.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = when (effectiveBuffType) {
                                0 -> "Chọn tài khoản nhận Theo dõi (${filteredUsers.size})"
                                1, 2 -> "Chọn bài viết Người dùng nhận Buff (${filteredPosts.size})"
                                3 -> "Chọn Trang nhận Theo dõi (${filteredPages.size})"
                                else -> "Chọn bài viết của Trang nhận Buff (${filteredPagePosts.size})"
                            },
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        OutlinedTextField(
                            value = searchFilter,
                            onValueChange = { searchFilter = it },
                            placeholder = {
                                Text(
                                    when (effectiveBuffType) {
                                        0 -> "Tìm tên hoặc @username..."
                                        1, 2 -> "Tìm tác giả hoặc nội dung bài..."
                                        3 -> "Tìm tên Trang hoặc danh mục..."
                                        else -> "Tìm tên Trang hoặc nội dung bài..."
                                    }
                                )
                            },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            when (effectiveBuffType) {
                0 -> {
                    items(
                        count = filteredUsers.size,
                        key = { idx -> "buff_u_${idx}_${filteredUsers[idx].id}" }
                    ) { idx ->
                        val u = filteredUsers[idx]
                        val totalFol = u.followerIds.size + u.boostedFollowers
                        val isChosen = u.id == selectedUserId
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isChosen) IndigoPrimary.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surface,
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
                }

                1, 2 -> {
                    items(
                        count = filteredPosts.size,
                        key = { idx -> "buff_p_${idx}_${filteredPosts[idx].id}" }
                    ) { idx ->
                        val p = filteredPosts[idx]
                        val totalLikes = p.likedBy.size + p.boostedLikes
                        val isChosen = p.id == selectedPostId
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isChosen) IndigoPrimary.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surface,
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

                3 -> {
                    items(
                        count = filteredPages.size,
                        key = { idx -> "buff_pg_${idx}_${filteredPages[idx].id}" }
                    ) { idx ->
                        val pg = filteredPages[idx]
                        val totalFol = pg.followerIds.size + pg.boostedFollowers
                        val isChosen = pg.id == selectedPageId
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isChosen) FacebookBlue.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surface,
                            shadowElevation = 1.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedPageId = pg.id }
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                UserAvatarView(avatarData = pg.avatarUrl, size = 40.dp, emojiFontSize = 18.sp)
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(pg.name, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                        VerifiedBadgeIcon(isVerified = pg.isVerified, size = 14.dp)
                                    }
                                    Text(pg.category, fontSize = 12.sp, color = Color(0xFF64748B))
                                }
                                Text(
                                    text = "$totalFol theo dõi",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = FacebookBlue
                                )
                            }
                        }
                    }
                }

                else -> {
                    items(
                        count = filteredPagePosts.size,
                        key = { idx -> "buff_pp_${idx}_${filteredPagePosts[idx].id}" }
                    ) { idx ->
                        val pp = filteredPagePosts[idx]
                        val totalLikes = pp.likedBy.size + pp.boostedLikes
                        val isChosen = pp.id == selectedPagePostId
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isChosen) FacebookBlue.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surface,
                            shadowElevation = 1.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedPagePostId = pp.id }
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Trang: ${pp.pageName}", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                    Text(
                                        text = "👍 $totalLikes • 🔁 ${pp.shareCount}",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = EmeraldPrimary
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = pp.content.ifBlank { "[Bài viết hình ảnh Trang]" },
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
private fun BuffRequestItemCard(
    storage: AppStorage,
    isFullAdmin: Boolean,
    req: BuffRequest
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isBusy by remember { mutableStateOf(false) }

    val typeName = when (req.buffType) {
        0 -> "Theo dõi (User)"
        1 -> "Like bài viết (User)"
        2 -> "Share bài viết (User)"
        3 -> "Theo dõi (Trang)"
        4 -> "Like bài viết (Trang)"
        5 -> "Share bài viết (Trang)"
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
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                UserAvatarView(
                    avatarData = req.requesterAvatar.ifBlank { "😀" },
                    size = 36.dp,
                    emojiFontSize = 16.sp
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "CTV: ${req.requesterName}",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurface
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
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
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
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (isFullAdmin && req.status == "PENDING") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        enabled = !isBusy,
                        onClick = {
                            isBusy = true
                            scope.launch {
                                storage.approveBuffRequestOnline(req)
                                    .onSuccess {
                                        Toast.makeText(context, "Đã duyệt & thực hiện buff!", Toast.LENGTH_SHORT).show()
                                    }
                                    .onFailure {
                                        Toast.makeText(context, it.message ?: "Lỗi duyệt đơn", Toast.LENGTH_SHORT).show()
                                    }
                                isBusy = false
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
                            isBusy = true
                            scope.launch {
                                storage.rejectBuffRequestOnline(req.id)
                                    .onSuccess {
                                        Toast.makeText(context, "Đã từ chối đơn buff", Toast.LENGTH_SHORT).show()
                                    }
                                isBusy = false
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

@Composable
private fun AdminStatBox(
    title: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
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
