package com.calendar.io.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calendar.io.data.LoginDeviceSession
import com.calendar.io.data.SecurityEmailLog
import com.calendar.io.data.SecurityRepository
import com.calendar.io.data.UserSecurityMeta
import com.calendar.io.model.UserAccount
import com.calendar.io.ui.theme.DangerRed
import com.calendar.io.ui.theme.IndigoPrimary
import com.calendar.io.util.TotpHelper
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val SecurityBlue = Color(0xFF0064E0)
private val SecurityCardBorder = Color(0xFFE2E8F0)
private val SecuritySubtleText = Color(0xFF475569)

@Composable
fun SecurityCenterScreen(
    currentUser: UserAccount,
    onBack: () -> Unit,
    onChangePassword: suspend (currentPass: String, newPass: String) -> Result<Unit>,
    onRemoteLogoutTriggered: () -> Unit = {}
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val securityMeta by remember(currentUser.id) {
        SecurityRepository.observeUserSecurityMeta(currentUser.id)
    }.collectAsState(initial = UserSecurityMeta(userId = currentUser.id))

    val loginSessions by remember(currentUser.id) {
        SecurityRepository.observeLoginSessions(currentUser.id)
    }.collectAsState(initial = emptyList())

    val emailLogs by remember(currentUser.id) {
        SecurityRepository.observeEmailLogs(currentUser.id)
    }.collectAsState(initial = emptyList())

    val localSessionDocId = remember(currentUser.id) {
        "${currentUser.id}_${SecurityRepository.getOrCreateLocalSessionId(context)}"
    }

    LaunchedEffect(currentUser.id) {
        SecurityRepository.recordCurrentDeviceLogin(context, currentUser.id)
    }

    val recommendedCount = securityMeta.recommendedActionsCount()

    var showSecurityCheckupDialog by remember { mutableStateOf(false) }
    var showContactEmailDialog by remember { mutableStateOf(false) }
    var showChangePasswordDialog by remember { mutableStateOf(false) }
    var showTwoFactorDialog by remember { mutableStateOf(false) }
    var showSavedLoginDialog by remember { mutableStateOf(false) }
    var showDevicesDialog by remember { mutableStateOf(false) }
    var showEmailLogsDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // Thanh tiêu đề Đăng nhập và bảo mật
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.offset(x = (-10).dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Quay lại",
                    tint = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.size(26.dp)
                )
            }
            Text(
                text = "Đăng nhập và bảo mật",
                fontSize = 26.sp,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        // Thẻ Kiểm tra bảo mật
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, SecurityCardBorder),
            modifier = Modifier
                .fillMaxWidth()
                .clickable { showSecurityCheckupDialog = true }
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Icon(
                    imageVector = if (recommendedCount > 0) Icons.Default.GppMaybe else Icons.Default.VerifiedUser,
                    contentDescription = null,
                    tint = if (recommendedCount > 0) SecurityBlue else Color(0xFF16A34A),
                    modifier = Modifier.size(30.dp)
                )
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Kiểm tra bảo mật tài khoản",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (recommendedCount > 0) "$recommendedCount hành động đề xuất"
                        else "Tài khoản đã được bảo vệ tốt",
                        fontSize = 13.sp,
                        color = if (recommendedCount > 0) SecuritySubtleText else Color(0xFF16A34A)
                    )
                }
                Icon(
                    imageVector = Icons.Default.ChevronRight,
                    contentDescription = null,
                    tint = Color(0xFF64748B)
                )
            }
        }

        // Nhóm 1: Đăng nhập và khôi phục
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Đăng nhập và khôi phục",
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = "Quản lý mật khẩu, tùy chọn đăng nhập và phương thức khôi phục.",
                fontSize = 13.sp,
                color = SecuritySubtleText,
                lineHeight = 18.sp
            )

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, SecurityCardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    SecurityMenuItemRow(
                        title = "Thông tin liên hệ",
                        subtitle = if (securityMeta.email.isNotBlank()) {
                            "${securityMeta.email} • ${if (securityMeta.emailVerified) "Đã xác minh" else "Chưa xác minh"}"
                        } else {
                            "Chưa liên kết email xác nhận"
                        },
                        onClick = { showContactEmailDialog = true }
                    )
                    HorizontalDivider(color = SecurityCardBorder, thickness = 0.8.dp)

                    SecurityMenuItemRow(
                        title = "Đổi mật khẩu",
                        subtitle = if (securityMeta.lastPasswordChangeAt > 0L) {
                            val d = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date(securityMeta.lastPasswordChangeAt))
                            "Cập nhật lần cuối: $d"
                        } else null,
                        onClick = { showChangePasswordDialog = true }
                    )
                    HorizontalDivider(color = SecurityCardBorder, thickness = 0.8.dp)

                    SecurityMenuItemRow(
                        title = "Xác thực 2 yếu tố",
                        subtitle = when {
                            securityMeta.authenticatorEnabled && securityMeta.twoFactorEnabled -> "Đang bật • Google Authenticator & Gmail"
                            securityMeta.authenticatorEnabled -> "Đang bật • Ứng dụng Google Authenticator"
                            securityMeta.twoFactorEnabled -> "Đang bật • Gửi mã qua Gmail"
                            else -> "Đang tắt"
                        },
                        onClick = { showTwoFactorDialog = true }
                    )
                    HorizontalDivider(color = SecurityCardBorder, thickness = 0.8.dp)

                    SecurityMenuItemRow(
                        title = "Thông tin đăng nhập đã lưu",
                        subtitle = if (securityMeta.savedLoginEnabled) "Đang bật trên thiết bị này" else "Đang tắt",
                        onClick = { showSavedLoginDialog = true }
                    )
                }
            }
        }

        // Nhóm 2: Kiểm tra bảo mật
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Kiểm tra bảo mật",
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = "Xem xét các vấn đề bảo mật bằng cách chạy quy trình kiểm tra trên các ứng dụng, thiết bị và email đã gửi.",
                fontSize = 13.sp,
                color = SecuritySubtleText,
                lineHeight = 18.sp
            )

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, SecurityCardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    val latestSession = loginSessions.firstOrNull()
                    SecurityMenuItemRow(
                        title = "Nơi bạn đăng nhập",
                        subtitle = latestSession?.formatDeviceAndTime(),
                        onClick = { showDevicesDialog = true }
                    )
                    HorizontalDivider(color = SecurityCardBorder, thickness = 0.8.dp)

                    SecurityMenuItemRow(
                        title = "Email từ hệ thống",
                        subtitle = if (emailLogs.isNotEmpty()) "${emailLogs.size} email bảo mật gần đây" else "Chưa có email nào được gửi",
                        onClick = { showEmailLogsDialog = true }
                    )
                }
            }
        }

        Spacer(Modifier.height(24.dp))
    }

    // ==================== CÁC HỘP THOẠI CHI TIẾT ====================

    if (showSecurityCheckupDialog) {
        AlertDialog(
            onDismissRequest = { showSecurityCheckupDialog = false },
            title = { Text("Kiểm tra bảo mật tài khoản", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    CheckupStatusRow(
                        label = "Email xác minh tài khoản",
                        done = securityMeta.email.isNotBlank() && securityMeta.emailVerified,
                        onAction = {
                            showSecurityCheckupDialog = false
                            showContactEmailDialog = true
                        }
                    )
                    CheckupStatusRow(
                        label = "Xác thực 2 yếu tố (Google Authenticator / Gmail)",
                        done = securityMeta.hasAnyTwoFactor(),
                        onAction = {
                            showSecurityCheckupDialog = false
                            showTwoFactorDialog = true
                        }
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showSecurityCheckupDialog = false }) { Text("Đóng") }
            }
        )
    }

    if (showContactEmailDialog) {
        ContactEmailOtpDialog(
            currentUser = currentUser,
            securityMeta = securityMeta,
            onDismiss = { showContactEmailDialog = false }
        )
    }

    if (showChangePasswordDialog) {
        ChangePasswordSecurityDialog(
            onDismiss = { showChangePasswordDialog = false },
            onSubmit = { oldPass, newPass ->
                val res = onChangePassword(oldPass, newPass)
                if (res.isSuccess) {
                    SecurityRepository.markPasswordChanged(currentUser.id)
                    Toast.makeText(context, "Đổi mật khẩu thành công!", Toast.LENGTH_SHORT).show()
                    showChangePasswordDialog = false
                } else {
                    Toast.makeText(context, res.exceptionOrNull()?.message ?: "Lỗi đổi mật khẩu", Toast.LENGTH_SHORT).show()
                }
            }
        )
    }

    if (showTwoFactorDialog) {
        val clipboardManager = LocalClipboardManager.current
        var isSettingUpAuthApp by remember { mutableStateOf(false) }
        var pendingTotpSecret by remember { mutableStateOf("") }
        var totpVerifyCode by remember { mutableStateOf("") }
        var isSavingTotp by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { if (!isSavingTotp) showTwoFactorDialog = false },
            title = { Text("Xác thực 2 yếu tố (2FA)", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = "Tăng cường bảo mật đăng nhập bằng ứng dụng Google Authenticator hoặc mã OTP gửi qua Gmail.",
                        fontSize = 12.5.sp,
                        color = SecuritySubtleText
                    )

                    // 1. ỨNG DỤNG XÁC THỰC (GOOGLE AUTHENTICATOR)
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, if (securityMeta.authenticatorEnabled) Color(0xFF16A34A).copy(alpha = 0.45f) else SecurityCardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Default.PhonelinkLock,
                                    contentDescription = null,
                                    tint = if (securityMeta.authenticatorEnabled) Color(0xFF16A34A) else SecurityBlue,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Ứng dụng Google Authenticator", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                    Text(
                                        text = if (securityMeta.authenticatorEnabled) "Đang bật • Mã 6 số đổi mỗi 30 giây"
                                        else "Khuyên dùng • Hoạt động cả khi không có mạng",
                                        fontSize = 11.5.sp,
                                        color = if (securityMeta.authenticatorEnabled) Color(0xFF16A34A) else SecuritySubtleText
                                    )
                                }
                            }

                            if (securityMeta.authenticatorEnabled) {
                                OutlinedButton(
                                    enabled = !isSavingTotp,
                                    onClick = {
                                        isSavingTotp = true
                                        scope.launch {
                                            SecurityRepository.disableAuthenticator2fa(currentUser.id)
                                                .onSuccess {
                                                    Toast.makeText(context, "Đã TẮT xác minh Google Authenticator", Toast.LENGTH_SHORT).show()
                                                }
                                            isSavingTotp = false
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text("Tắt Google Authenticator", color = DangerRed, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                            } else if (!isSettingUpAuthApp) {
                                Button(
                                    onClick = {
                                        pendingTotpSecret = TotpHelper.generateSecret()
                                        totpVerifyCode = ""
                                        isSettingUpAuthApp = true
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = SecurityBlue),
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Thiết lập Google Authenticator", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                                }
                            } else {
                                Text(
                                    text = "Bước 1: Mở Google Authenticator trên máy hoặc bấm nút bên dưới để thêm tài khoản Chat Online.",
                                    fontSize = 11.5.sp,
                                    color = SecuritySubtleText
                                )
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, SecurityBlue.copy(alpha = 0.35f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text("Khóa thiết lập (Setup Key):", fontSize = 11.sp, color = SecuritySubtleText)
                                        Text(
                                            text = TotpHelper.formatSecretForDisplay(pendingTotpSecret),
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 13.sp,
                                            color = SecurityBlue
                                        )
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                    OutlinedButton(
                                        onClick = {
                                            clipboardManager.setText(AnnotatedString(pendingTotpSecret))
                                            Toast.makeText(context, "Đã sao chép khóa bí mật!", Toast.LENGTH_SHORT).show()
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Sao chép", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                    }
                                    Button(
                                        onClick = {
                                            val uri = TotpHelper.buildOtpAuthUri(
                                                accountName = currentUser.username.ifBlank { currentUser.displayName },
                                                secret = pendingTotpSecret
                                            )
                                            runCatching {
                                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(uri)))
                                            }.onFailure {
                                                clipboardManager.setText(AnnotatedString(pendingTotpSecret))
                                                Toast.makeText(
                                                    context,
                                                    "Không tìm thấy app Google Authenticator. Đã sao chép khóa — hãy mở app và nhập thủ công!",
                                                    Toast.LENGTH_LONG
                                                ).show()
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = SecurityBlue),
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                        modifier = Modifier.weight(1.2f)
                                    ) {
                                        Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Mở Authenticator", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                                Text(
                                    text = "Bước 2: Nhập mã 6 số hiện trên Google Authenticator để xác nhận kích hoạt:",
                                    fontSize = 11.5.sp,
                                    color = SecuritySubtleText
                                )
                                OutlinedTextField(
                                    value = totpVerifyCode,
                                    onValueChange = { raw -> totpVerifyCode = raw.filter { it.isDigit() }.take(6) },
                                    label = { Text("Mã 6 số từ Google Authenticator") },
                                    placeholder = { Text("VD: 123456") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    OutlinedButton(
                                        enabled = !isSavingTotp,
                                        onClick = { isSettingUpAuthApp = false },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Hủy", fontSize = 12.sp)
                                    }
                                    Button(
                                        enabled = !isSavingTotp && totpVerifyCode.length == 6,
                                        onClick = {
                                            isSavingTotp = true
                                            scope.launch {
                                                SecurityRepository.enableAuthenticator2fa(
                                                    userId = currentUser.id,
                                                    secret = pendingTotpSecret,
                                                    inputCode = totpVerifyCode
                                                ).onSuccess {
                                                    isSettingUpAuthApp = false
                                                    Toast.makeText(context, "Đã BẬT 2FA qua Google Authenticator!", Toast.LENGTH_LONG).show()
                                                }.onFailure { err ->
                                                    Toast.makeText(context, err.message ?: "Mã xác nhận không đúng", Toast.LENGTH_SHORT).show()
                                                }
                                                isSavingTotp = false
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.weight(1.4f)
                                    ) {
                                        Text(if (isSavingTotp) "Đang kiểm tra..." else "Xác nhận & Bật", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = SecurityCardBorder)

                    // 2. NHẬN MÃ OTP QUA GMAIL
                    if (securityMeta.email.isBlank() || !securityMeta.emailVerified) {
                        Surface(
                            color = Color(0xFFFEF3C7),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Để bật thêm 2FA qua Gmail, hãy liên kết và xác minh Email trong mục Thông tin liên hệ.",
                                fontSize = 12.sp,
                                color = Color(0xFF92400E),
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Nhận mã qua Gmail", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Text(securityMeta.email, fontSize = 12.sp, color = SecuritySubtleText)
                            }
                            Switch(
                                checked = securityMeta.twoFactorEnabled,
                                onCheckedChange = { enabled ->
                                    scope.launch {
                                        SecurityRepository.setTwoFactorEnabled(currentUser.id, enabled)
                                            .onSuccess {
                                                Toast.makeText(
                                                    context,
                                                    if (enabled) "Đã BẬT xác thực 2 yếu tố qua Gmail" else "Đã TẮT 2FA qua Gmail",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                    }
                                }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = !isSavingTotp, onClick = { showTwoFactorDialog = false }) { Text("Đóng") }
            }
        )
    }

    if (showSavedLoginDialog) {
        AlertDialog(
            onDismissRequest = { showSavedLoginDialog = false },
            title = { Text("Thông tin đăng nhập đã lưu", fontWeight = FontWeight.Bold) },
            text = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Ghi nhớ đăng nhập", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text(
                            text = "Tự động giữ phiên đăng nhập trên thiết bị này khi mở lại ứng dụng.",
                            fontSize = 12.sp,
                            color = SecuritySubtleText
                        )
                    }
                    Switch(
                        checked = securityMeta.savedLoginEnabled,
                        onCheckedChange = { enabled ->
                            scope.launch {
                                SecurityRepository.setSavedLoginEnabled(context, currentUser.id, enabled)
                                Toast.makeText(
                                    context,
                                    if (enabled) "Đã bật lưu thông tin đăng nhập" else "Đã tắt lưu thông tin đăng nhập",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showSavedLoginDialog = false }) { Text("Đóng") }
            }
        )
    }

    if (showDevicesDialog) {
        LoginDevicesDialog(
            sessions = loginSessions,
            localSessionDocId = localSessionDocId,
            onDismiss = { showDevicesDialog = false },
            onRevokeSession = { session ->
                scope.launch {
                    SecurityRepository.revokeLoginSession(session.id)
                        .onSuccess {
                            Toast.makeText(context, "Đã đăng xuất ${session.deviceName}", Toast.LENGTH_SHORT).show()
                            if (session.id == localSessionDocId) {
                                showDevicesDialog = false
                                onRemoteLogoutTriggered()
                            }
                        }
                }
            }
        )
    }

    if (showEmailLogsDialog) {
        SecurityEmailLogsDialog(
            logs = emailLogs,
            onDismiss = { showEmailLogsDialog = false }
        )
    }
}

@Composable
private fun SecurityMenuItemRow(
    title: String,
    subtitle: String? = null,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = title,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    fontSize = 12.sp,
                    color = SecuritySubtleText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Icon(
            imageVector = Icons.Default.ChevronRight,
            contentDescription = null,
            tint = Color(0xFF64748B)
        )
    }
}

@Composable
private fun CheckupStatusRow(
    label: String,
    done: Boolean,
    onAction: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable { onAction() }
            .padding(vertical = 4.dp)
    ) {
        Icon(
            imageVector = if (done) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
            contentDescription = null,
            tint = if (done) Color(0xFF16A34A) else SecurityBlue,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = if (done) "Ổn" else "Thiết lập",
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = if (done) Color(0xFF16A34A) else SecurityBlue
        )
    }
}

@Composable
private fun ContactEmailOtpDialog(
    currentUser: UserAccount,
    securityMeta: UserSecurityMeta,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var emailInput by remember(securityMeta.email) { mutableStateOf(securityMeta.email) }
    var otpInput by remember { mutableStateOf("") }
    var otpSent by remember { mutableStateOf(false) }
    var isBusy by remember { mutableStateOf(false) }
    var statusError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Thông tin liên hệ (Email)", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Email dùng để nhận mã xác nhận khi đăng nhập, xác thực 2 yếu tố và khôi phục tài khoản.",
                    fontSize = 12.sp,
                    color = SecuritySubtleText
                )
                OutlinedTextField(
                    value = emailInput,
                    onValueChange = {
                        emailInput = it
                        if (otpSent) {
                            otpSent = false
                            otpInput = ""
                        }
                    },
                    label = { Text("Địa chỉ Gmail") },
                    singleLine = true,
                    enabled = !isBusy,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    enabled = !isBusy && SecurityRepository.isValidEmail(emailInput),
                    onClick = {
                        isBusy = true
                        statusError = null
                        scope.launch {
                            SecurityRepository.sendEmailOtpCode(
                                userId = currentUser.id,
                                toEmail = emailInput,
                                displayName = currentUser.displayName,
                                purpose = "xác minh email liên hệ"
                            ).onSuccess {
                                otpSent = true
                                Toast.makeText(context, "Đã gửi mã 6 số tới $emailInput!", Toast.LENGTH_SHORT).show()
                            }.onFailure { err ->
                                statusError = err.message ?: "Không gửi được mã"
                            }
                            isBusy = false
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (isBusy) "Đang gửi mã..." else if (otpSent) "Gửi lại mã xác nhận" else "Gửi mã xác nhận qua Gmail",
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                }

                if (otpSent) {
                    OutlinedTextField(
                        value = otpInput,
                        onValueChange = { raw -> otpInput = raw.filter { it.isDigit() }.take(6) },
                        label = { Text("Nhập mã OTP 6 số") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (!statusError.isNullOrBlank()) {
                    Text(statusError!!, color = DangerRed, fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            if (otpSent) {
                Button(
                    enabled = !isBusy && otpInput.length == 6,
                    onClick = {
                        isBusy = true
                        statusError = null
                        scope.launch {
                            val verifyRes = SecurityRepository.verifyEmailOtpCode(currentUser.id, emailInput, otpInput)
                            if (verifyRes.isSuccess) {
                                SecurityRepository.bindUserEmail(currentUser.id, emailInput, verified = true)
                                    .onSuccess {
                                        Toast.makeText(context, "Đã xác minh email thành công!", Toast.LENGTH_SHORT).show()
                                        onDismiss()
                                    }
                                    .onFailure { statusError = it.message }
                            } else {
                                statusError = verifyRes.exceptionOrNull()?.message ?: "Mã xác nhận không đúng"
                            }
                            isBusy = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary)
                ) {
                    Text("Xác minh", fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Đóng") }
        }
    )
}

@Composable
private fun ChangePasswordSecurityDialog(
    onDismiss: () -> Unit,
    onSubmit: suspend (String, String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var currentPass by remember { mutableStateOf("") }
    var newPass by remember { mutableStateOf("") }
    var confirmPass by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var isBusy by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Đổi mật khẩu", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = currentPass,
                    onValueChange = { currentPass = it },
                    label = { Text("Mật khẩu hiện tại") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = newPass,
                    onValueChange = { newPass = it },
                    label = { Text("Mật khẩu mới (tối thiểu 6 ký tự)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = confirmPass,
                    onValueChange = { confirmPass = it },
                    label = { Text("Nhập lại mật khẩu mới") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                if (!errorMsg.isNullOrBlank()) {
                    Text(errorMsg!!, color = DangerRed, fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isBusy,
                onClick = {
                    if (newPass.length < 6) {
                        errorMsg = "Mật khẩu mới cần ít nhất 6 ký tự"
                        return@Button
                    }
                    if (newPass != confirmPass) {
                        errorMsg = "Mật khẩu xác nhận không khớp"
                        return@Button
                    }
                    isBusy = true
                    errorMsg = null
                    scope.launch {
                        onSubmit(currentPass, newPass)
                        isBusy = false
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary)
            ) {
                Text(if (isBusy) "Đang lưu..." else "Đổi mật khẩu", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Hủy") }
        }
    )
}

@Composable
private fun LoginDevicesDialog(
    sessions: List<LoginDeviceSession>,
    localSessionDocId: String,
    onDismiss: () -> Unit,
    onRevokeSession: (LoginDeviceSession) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nơi bạn đăng nhập", fontWeight = FontWeight.Bold) },
        text = {
            if (sessions.isEmpty()) {
                Text("Chưa ghi nhận thiết bị đăng nhập nào.", fontSize = 13.sp, color = SecuritySubtleText)
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(max = 300.dp)
                ) {
                    items(sessions, key = { it.id }) { session ->
                        val isThisDevice = session.id == localSessionDocId
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(10.dp)
                            ) {
                                Icon(Icons.Default.PhoneAndroid, contentDescription = null, tint = IndigoPrimary)
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = session.formatDateTimeHeader(isThisDevice),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp
                                    )
                                    Text(
                                        text = session.formatDateDetail(),
                                        fontSize = 11.sp,
                                        color = SecuritySubtleText
                                    )
                                }
                                TextButton(onClick = { onRevokeSession(session) }) {
                                    Text("Đăng xuất", color = DangerRed, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Đóng") }
        }
    )
}

private fun LoginDeviceSession.formatDateTimeHeader(isThisDevice: Boolean): String {
    val base = formatDeviceAndTime()
    return if (isThisDevice) "$base (Thiết bị này)" else base
}

@Composable
private fun SecurityEmailLogsDialog(
    logs: List<SecurityEmailLog>,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Email từ hệ thống", fontWeight = FontWeight.Bold) },
        text = {
            if (logs.isEmpty()) {
                Text("Chưa có email bảo mật nào được gửi cho tài khoản này.", fontSize = 13.sp, color = SecuritySubtleText)
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp)
                ) {
                    items(logs, key = { it.id }) { log ->
                        val timeStr = remember(log.sentAt) {
                            SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date(log.sentAt))
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(log.subject.ifBlank { "Thông báo bảo mật" }, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                Text("Tới: ${log.toEmail}", fontSize = 12.sp, color = IndigoPrimary)
                                Text(timeStr, fontSize = 11.sp, color = SecuritySubtleText)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Đóng") }
        }
    )
}
