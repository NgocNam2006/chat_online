package com.calendar.io.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calendar.io.data.AppStorage
import com.calendar.io.data.FanpageRepository
import com.calendar.io.data.SecurityRepository
import com.calendar.io.data.SocialRepository
import com.calendar.io.data.UserSecurityMeta
import com.calendar.io.model.UserAccount
import com.calendar.io.model.UserRole
import com.calendar.io.ui.components.GUEST_RESTRICTION_ALPHA
import com.calendar.io.ui.components.UserAvatarView
import com.calendar.io.ui.components.VerifiedBadgeIcon
import com.calendar.io.ui.components.encodeUriToAvatarDataUrl
import com.calendar.io.ui.components.isGuestAccount
import com.calendar.io.ui.components.showGuestRestrictionToast
import com.calendar.io.ui.theme.DangerRed
import com.calendar.io.ui.theme.EmeraldPrimary
import com.calendar.io.ui.theme.FacebookBlue
import com.calendar.io.ui.theme.IndigoPrimary
import com.calendar.io.util.GithubReleaseInfo
import com.calendar.io.util.GithubUpdateChecker
import com.calendar.io.util.InAppUpdater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SettingsScreen(
    storage: AppStorage,
    currentUser: UserAccount,
    initialUpdateInfo: GithubReleaseInfo? = null,
    onUpdateStatusChanged: (GithubReleaseInfo?) -> Unit = {},
    onUserUpdated: (UserAccount) -> Unit,
    onLogout: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var showSecurityCenter by remember { mutableStateOf(false) }

    if (showSecurityCenter) {
        SecurityCenterScreen(
            currentUser = currentUser,
            onBack = { showSecurityCenter = false },
            onChangePassword = { currentPass, newPass ->
                storage.changePasswordForUserOnline(currentUser.id, currentPass, newPass)
            },
            onRemoteLogoutTriggered = {
                showSecurityCenter = false
                onLogout()
            }
        )
        return
    }

    val securityMeta by remember(currentUser.id) {
        SecurityRepository.observeUserSecurityMeta(currentUser.id)
    }.collectAsState(initial = UserSecurityMeta(userId = currentUser.id))
    val recommendedActions = securityMeta.recommendedActionsCount()

    val userMetaMap by remember { SocialRepository.observeAllUserSocialMeta() }.collectAsState(initial = emptyMap())
    val allVerifyReqs by remember { FanpageRepository.observeAllVerificationRequests() }.collectAsState(initial = emptyList())
    val isUserVerified = userMetaMap[currentUser.id]?.isVerified == true
    val myVerifyReq = remember(allVerifyReqs, currentUser.id) {
        allVerifyReqs.find { it.targetType == "USER" && it.targetId == currentUser.id }
    }
    var showVerifyRequestDialog by remember { mutableStateOf(false) }

    var displayName by remember(currentUser.id, currentUser.displayName) { mutableStateOf(currentUser.displayName) }
    var avatarData by remember(currentUser.id, currentUser.avatarUrl) { mutableStateOf(currentUser.avatarUrl) }
    var bio by remember(currentUser.id, currentUser.bio) { mutableStateOf(currentUser.bio) }
    var gender by remember(currentUser.id, currentUser.gender) { mutableStateOf(currentUser.gender) }
    var birthday by remember(currentUser.id, currentUser.birthday) { mutableStateOf(currentUser.birthday) }
    var linksText by remember(currentUser.id, currentUser.socialLinks) { mutableStateOf(currentUser.socialLinks.joinToString("\n")) }

    var oldPass by remember { mutableStateOf("") }
    var newPass by remember { mutableStateOf("") }
    var isSaving by remember { mutableStateOf(false) }

    // Trạng thái kiểm tra & tải cập nhật trực tiếp
    val currentVersion = remember { GithubUpdateChecker.getCurrentAppVersion(context) }
    var isCheckingUpdate by remember { mutableStateOf(false) }
    var availableUpdate by remember(initialUpdateInfo) { mutableStateOf(initialUpdateInfo) }
    var updateDialogInfo by remember { mutableStateOf<GithubReleaseInfo?>(null) }
    var isDownloadingUpdate by remember { mutableStateOf(false) }
    var updateDownloadProgress by remember { mutableIntStateOf(0) }
    var updateDownloadError by remember { mutableStateOf<String?>(null) }

    val quickEmojis = listOf("😀", "😎", "🥳", "🦊", "🐱", "🐼", "🚀")
    val genderOptions = listOf("Nam", "Nữ", "Khác")

    val avatarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val encoded = withContext(Dispatchers.IO) {
                    encodeUriToAvatarDataUrl(context, uri)
                }
                if (encoded != null) {
                    avatarData = encoded
                    Toast.makeText(context, "Đã tải ảnh đại diện lên!", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "Không thể đọc ảnh đã chọn", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Thẻ thông tin tài khoản hiện tại
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(2.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                UserAvatarView(avatarData = avatarData, size = 64.dp, emojiFontSize = 28.sp)
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = displayName.ifBlank { currentUser.displayName },
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "@${currentUser.username}",
                        fontSize = 13.sp,
                        color = Color(0xFF64748B)
                    )
                    if (securityMeta.email.isNotBlank()) {
                        Text(
                            text = securityMeta.email,
                            fontSize = 12.sp,
                            color = IndigoPrimary
                        )
                    }
                    if (bio.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = bio,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                            maxLines = 2
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Surface(
                        color = if (currentUser.role == UserRole.ADMIN) DangerRed.copy(alpha = 0.12f)
                        else IndigoPrimary.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = currentUser.role.label,
                            color = if (currentUser.role == UserRole.ADMIN) DangerRed else IndigoPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }
        }

        // Thẻ Đăng nhập và bảo mật (mở trang SecurityCenterScreen)
        if (currentUser.role != UserRole.GUEST) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                shadowElevation = 2.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showSecurityCenter = true }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFF0064E0).copy(alpha = 0.12f),
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (recommendedActions > 0) Icons.Default.GppMaybe else Icons.Default.VerifiedUser,
                                contentDescription = null,
                                tint = if (recommendedActions > 0) Color(0xFF0064E0) else Color(0xFF16A34A),
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Đăng nhập và bảo mật",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (recommendedActions > 0) {
                                "$recommendedActions hành động đề xuất • Email, 2FA, Nơi bạn đăng nhập"
                            } else {
                                "Thông tin liên hệ, đổi mật khẩu, 2FA, Nơi bạn đăng nhập"
                            },
                            fontSize = 12.sp,
                            color = Color(0xFF64748B)
                        )
                    }
                    Icon(
                        imageVector = Icons.Default.ChevronRight,
                        contentDescription = null,
                        tint = Color(0xFF64748B)
                    )
                }
            }

            // Thẻ Yêu cầu cấp tick xanh cho tài khoản cá nhân
            val isPendingVerify = myVerifyReq?.status == "PENDING"
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, if (isUserVerified) FacebookBlue.copy(alpha = 0.4f) else Color(0xFFE2E8F0)),
                shadowElevation = 2.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = !isUserVerified && !isPendingVerify) {
                        showVerifyRequestDialog = true
                    }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = CircleShape,
                        color = FacebookBlue.copy(alpha = 0.14f),
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Verified,
                                contentDescription = null,
                                tint = FacebookBlue,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "Xác minh tài khoản (Tick xanh)",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            VerifiedBadgeIcon(isVerified = isUserVerified, size = 15.dp)
                        }
                        Text(
                            text = when {
                                isUserVerified -> "Tài khoản của bạn đã được cấp tick xanh chính chủ"
                                isPendingVerify -> "Đã gửi yêu cầu • Đang chờ Quản trị viên xét duyệt"
                                myVerifyReq?.status == "REJECTED" -> "Yêu cầu trước chưa được duyệt • Bấm để gửi lại"
                                else -> "Gửi yêu cầu cấp tick xanh chính chủ cho tài khoản cá nhân"
                            },
                            fontSize = 12.sp,
                            color = when {
                                isUserVerified -> FacebookBlue
                                isPendingVerify -> Color(0xFFD97706)
                                else -> Color(0xFF64748B)
                            }
                        )
                    }
                    if (!isUserVerified && !isPendingVerify) {
                        Icon(
                            imageVector = Icons.Default.ChevronRight,
                            contentDescription = null,
                            tint = Color(0xFF64748B)
                        )
                    }
                }
            }
        }

        if (showVerifyRequestDialog) {
            var reqCategory by remember { mutableStateOf("Người sáng tạo nội dung") }
            var reqReason by remember { mutableStateOf("") }
            var isSubmitting by remember { mutableStateOf(false) }

            AlertDialog(
                onDismissRequest = { if (!isSubmitting) showVerifyRequestDialog = false },
                icon = { Icon(Icons.Default.Verified, contentDescription = null, tint = FacebookBlue, modifier = Modifier.size(32.dp)) },
                title = { Text("Yêu cầu cấp tick xanh", fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            "Gửi hồ sơ xác minh chính chủ cho tài khoản ${currentUser.displayName} (@${currentUser.username}) tới Quản trị viên.",
                            fontSize = 12.5.sp,
                            color = Color(0xFF64748B)
                        )
                        OutlinedTextField(
                            value = reqCategory,
                            onValueChange = { reqCategory = it },
                            label = { Text("Lĩnh vực / Danh mục") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = reqReason,
                            onValueChange = { reqReason = it },
                            label = { Text("Lý do & thông tin xác minh") },
                            placeholder = { Text("Giới thiệu ngắn về bản thân hoặc lý do cần xác minh...") },
                            minLines = 3,
                            maxLines = 5,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    Button(
                        enabled = !isSubmitting && reqReason.trim().length >= 4,
                        onClick = {
                            isSubmitting = true
                            scope.launch {
                                FanpageRepository.submitVerificationRequest(
                                    targetType = "USER",
                                    targetId = currentUser.id,
                                    targetName = currentUser.displayName,
                                    targetAvatar = currentUser.avatarUrl,
                                    requester = currentUser,
                                    category = reqCategory,
                                    reason = reqReason
                                ).onSuccess {
                                    isSubmitting = false
                                    showVerifyRequestDialog = false
                                    Toast.makeText(context, "Đã gửi yêu cầu cấp tick xanh tới Quản trị viên!", Toast.LENGTH_SHORT).show()
                                }.onFailure { err ->
                                    isSubmitting = false
                                    Toast.makeText(context, err.message ?: "Lỗi gửi yêu cầu", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = FacebookBlue)
                    ) { Text(if (isSubmitting) "Đang gửi..." else "Gửi yêu cầu", fontWeight = FontWeight.Bold) }
                },
                dismissButton = {
                    TextButton(enabled = !isSubmitting, onClick = { showVerifyRequestDialog = false }) { Text("Hủy") }
                }
            )
        }

        // Thẻ chỉnh sửa Profile cá nhân
        val isGuest = currentUser.isGuestAccount()
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(2.dp)
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(if (isGuest) GUEST_RESTRICTION_ALPHA else 1f)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.ManageAccounts, contentDescription = null, tint = IndigoPrimary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Chỉnh sửa Profile cá nhân", fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.weight(1f))
                        if (isGuest) {
                            Icon(Icons.Default.Lock, contentDescription = "Yêu cầu đăng ký", tint = Color(0xFF64748B), modifier = Modifier.size(18.dp))
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            if (isGuest) showGuestRestrictionToast(context)
                            else avatarPicker.launch("image/*")
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, tint = IndigoPrimary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Tải ảnh đại diện lên (JPG, PNG...)", fontWeight = FontWeight.Bold, color = IndigoPrimary)
                    }

                    Text("Hoặc chọn nhanh biểu tượng:", fontSize = 12.sp, color = Color(0xFF64748B))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        quickEmojis.forEach { emo ->
                            Surface(
                                shape = CircleShape,
                                color = if (avatarData == emo) IndigoPrimary.copy(alpha = 0.18f) else Color(0xFFF1F5F9),
                                modifier = Modifier
                                    .size(38.dp)
                                    .clickable {
                                        if (isGuest) showGuestRestrictionToast(context)
                                        else avatarData = emo
                                    }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(emo, fontSize = 18.sp)
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = displayName,
                        onValueChange = { if (!isGuest) displayName = it },
                        readOnly = isGuest,
                        label = { Text("Tên hiển thị") },
                        leadingIcon = { Icon(Icons.Default.Badge, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = bio,
                        onValueChange = { if (!isGuest && it.length <= 150) bio = it },
                        readOnly = isGuest,
                        label = { Text("Tiểu sử (tối đa 150 ký tự)") },
                        leadingIcon = { Icon(Icons.Default.Info, contentDescription = null) },
                        minLines = 2,
                        maxLines = 3,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text("Giới tính:", fontSize = 12.sp, color = Color(0xFF64748B), fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        genderOptions.forEach { opt ->
                            FilterChip(
                                selected = gender == opt,
                                onClick = {
                                    if (isGuest) showGuestRestrictionToast(context)
                                    else gender = opt
                                },
                                label = { Text(opt, fontWeight = FontWeight.SemiBold) }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = birthday,
                        onValueChange = { if (!isGuest) birthday = it },
                        readOnly = isGuest,
                        label = { Text("Ngày sinh nhật (vd: 15/08/2004)") },
                        leadingIcon = { Icon(Icons.Default.Cake, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = linksText,
                        onValueChange = { if (!isGuest) linksText = it },
                        readOnly = isGuest,
                        label = { Text("Liên kết mạng xã hội (mỗi dòng 1 link)") },
                        placeholder = { Text("https://facebook.com/...\nhttps://zalo.me/...") },
                        leadingIcon = { Icon(Icons.Default.Link, contentDescription = null) },
                        minLines = 2,
                        maxLines = 4,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Button(
                        onClick = {
                            if (isGuest) {
                                showGuestRestrictionToast(context)
                                return@Button
                            }
                            if (isSaving) return@Button
                            isSaving = true
                            val parsedLinks = linksText.lines().map { it.trim() }.filter { it.isNotEmpty() }
                            scope.launch {
                                val res = storage.updateUserProfileOnline(
                                    user = currentUser,
                                    displayName = displayName,
                                    avatarUrl = avatarData,
                                    bio = bio,
                                    gender = gender,
                                    birthday = birthday,
                                    socialLinks = parsedLinks
                                )
                                isSaving = false
                                res.onSuccess { updated ->
                                    onUserUpdated(updated)
                                    Toast.makeText(context, "Đã lưu Profile lên Cloud!", Toast.LENGTH_SHORT).show()
                                }.onFailure { err ->
                                    Toast.makeText(context, err.message ?: "Lỗi lưu Profile", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        enabled = !isSaving,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary)
                    ) {
                        Icon(Icons.Default.Save, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (isSaving) "Đang lưu..." else "Lưu thay đổi Profile", fontWeight = FontWeight.Bold)
                    }
                }

                if (isGuest) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .clickable { showGuestRestrictionToast(context) }
                    )
                }
            }
        }

        // Thẻ đổi mật khẩu nhanh (nếu không phải tài khoản Khách)
        if (currentUser.role != UserRole.GUEST) {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(2.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Security, contentDescription = null, tint = EmeraldPrimary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Đổi mật khẩu nhanh", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }

                    OutlinedTextField(
                        value = oldPass,
                        onValueChange = { oldPass = it },
                        label = { Text("Mật khẩu hiện tại") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = newPass,
                        onValueChange = { newPass = it },
                        label = { Text("Mật khẩu mới (tối thiểu 6 ký tự)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Button(
                        onClick = {
                            scope.launch {
                                storage.changePasswordForUserOnline(currentUser.id, oldPass, newPass)
                                    .onSuccess {
                                        SecurityRepository.markPasswordChanged(currentUser.id)
                                        oldPass = ""
                                        newPass = ""
                                        Toast.makeText(context, "Đổi mật khẩu thành công!", Toast.LENGTH_SHORT).show()
                                    }
                                    .onFailure { err ->
                                        Toast.makeText(context, err.message ?: "Lỗi đổi mật khẩu", Toast.LENGTH_SHORT).show()
                                    }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                    ) {
                        Icon(Icons.Default.Key, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Cập nhật mật khẩu", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Thẻ Kiểm tra cập nhật ứng dụng
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(2.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Surface(
                            shape = CircleShape,
                            color = if (availableUpdate != null) DangerRed.copy(alpha = 0.14f) else IndigoPrimary.copy(alpha = 0.12f),
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.SystemUpdate,
                                    contentDescription = null,
                                    tint = if (availableUpdate != null) DangerRed else IndigoPrimary,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Cập nhật ứng dụng",
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (availableUpdate != null) {
                                    "Phiên bản hiện tại: $currentVersion • Có bản mới: ${availableUpdate!!.latestVersion}"
                                } else {
                                    "Phiên bản hiện tại: $currentVersion"
                                },
                                fontSize = 12.sp,
                                fontWeight = if (availableUpdate != null) FontWeight.Bold else FontWeight.Normal,
                                color = if (availableUpdate != null) DangerRed else Color(0xFF64748B)
                            )
                        }
                    }

                    if (availableUpdate != null) {
                        Surface(color = DangerRed, shape = CircleShape) {
                            Text(
                                text = "MỚI",
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                Button(
                    onClick = {
                        val existing = availableUpdate
                        if (existing != null) {
                            updateDialogInfo = existing
                            return@Button
                        }
                        if (isCheckingUpdate) return@Button
                        isCheckingUpdate = true
                        scope.launch {
                            val res = GithubUpdateChecker.checkForUpdate(context)
                            isCheckingUpdate = false
                            res.onSuccess { info ->
                                if (info.hasUpdate) {
                                    availableUpdate = info
                                    onUpdateStatusChanged(info)
                                    updateDialogInfo = info
                                } else {
                                    availableUpdate = null
                                    onUpdateStatusChanged(null)
                                    Toast.makeText(
                                        context,
                                        "Bạn đang dùng phiên bản mới nhất (${info.currentVersion})",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }.onFailure { err ->
                                Toast.makeText(
                                    context,
                                    err.message ?: "Không thể kiểm tra cập nhật",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    },
                    enabled = !isCheckingUpdate,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (availableUpdate != null) DangerRed else IndigoPrimary
                    )
                ) {
                    if (isCheckingUpdate) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Đang kiểm tra trên GitHub...", fontWeight = FontWeight.Bold)
                    } else {
                        Icon(
                            imageVector = if (availableUpdate != null) Icons.Default.Download else Icons.Default.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (availableUpdate != null) "Tải bản cập nhật ${availableUpdate!!.latestVersion}"
                            else "Kiểm tra cập nhật",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Nút đăng xuất
        Button(
            onClick = onLogout,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = DangerRed)
        ) {
            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Đăng xuất tài khoản", fontWeight = FontWeight.Bold)
        }

        Spacer(modifier = Modifier.height(14.dp))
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
                        color = Color(0xFFEEF2FF),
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
