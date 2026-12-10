package com.calendar.io.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calendar.io.data.AppStorage
import com.calendar.io.data.SecurityRepository
import com.calendar.io.model.UserAccount
import com.calendar.io.ui.theme.DangerRed
import com.calendar.io.ui.theme.EmeraldPrimary
import com.calendar.io.ui.theme.IndigoPrimary
import com.calendar.io.util.TotpHelper
import kotlinx.coroutines.launch

private data class PendingOtpChallenge(
    val user: UserAccount,
    val email: String,
    val isRegistrationVerify: Boolean,
    val title: String,
    val description: String,
    val initialError: String? = null,
    val isAuthenticator2fa: Boolean = false,
    val authenticatorSecret: String = "",
    val hasEmailFallback: Boolean = false
)

@Composable
fun AuthScreen(
    storage: AppStorage,
    onAuthSuccess: (UserAccount) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val isGuestEnabled by storage.observeGuestLoginEnabled().collectAsState(initial = true)
    val adminZaloPhone by storage.observeAdminZaloPhone().collectAsState(initial = "")

    var isRegisterMode by remember { mutableStateOf(false) }
    var username by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var displayName by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }

    var otpChallenge by remember { mutableStateOf<PendingOtpChallenge?>(null) }
    var showForgotPasswordDialog by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFFEEF2FF), Color(0xFFF0FDFA), Color(0xFFF8FAFC))
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Surface(
                shape = CircleShape,
                color = IndigoPrimary.copy(alpha = 0.14f),
                modifier = Modifier.size(76.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Forum,
                        contentDescription = null,
                        tint = IndigoPrimary,
                        modifier = Modifier.size(38.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "Chat Online",
                fontSize = 28.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color(0xFF0F172A)
            )
            Text(
                text = "Mạng xã hội & Trò chuyện cộng đồng trực tuyến",
                fontSize = 13.sp,
                color = Color(0xFF64748B),
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(22.dp))

            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = !isRegisterMode,
                            onClick = { isRegisterMode = false },
                            label = {
                                Text(
                                    "Đăng nhập",
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp)
                                )
                            },
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = isRegisterMode,
                            onClick = { isRegisterMode = true },
                            label = {
                                Text(
                                    "Đăng ký mới",
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp)
                                )
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (isRegisterMode) {
                        OutlinedTextField(
                            value = displayName,
                            onValueChange = { displayName = it },
                            label = { Text("Tên hiển thị") },
                            leadingIcon = { Icon(Icons.Default.Badge, contentDescription = null) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedTextField(
                            value = email,
                            onValueChange = { email = it },
                            label = { Text("Email (bắt buộc để nhận mã xác nhận)") },
                            placeholder = { Text("example@gmail.com") },
                            leadingIcon = { Icon(Icons.Default.Email, contentDescription = null) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        label = { Text(if (isRegisterMode) "Tên đăng nhập" else "Tên đăng nhập hoặc Email") },
                        leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Mật khẩu") },
                        leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                        trailingIcon = {
                            IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                Icon(
                                    imageVector = if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = "Hiện/ẩn mật khẩu"
                                )
                            }
                        },
                        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (isRegisterMode) {
                        Text(
                            text = "Sau khi đăng ký, hệ thống sẽ gửi mã xác nhận 6 số về Gmail của bạn. Bạn cần nhập đúng mã mới có thể đăng nhập.",
                            fontSize = 11.sp,
                            color = Color(0xFF64748B)
                        )
                    }

                    Button(
                        onClick = {
                            if (isLoading) return@Button
                            if (isRegisterMode && !SecurityRepository.isValidEmail(email)) {
                                Toast.makeText(context, "Vui lòng nhập địa chỉ Email hợp lệ!", Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            isLoading = true
                            scope.launch {
                                if (isRegisterMode) {
                                    val regRes = storage.registerPendingVerificationOnline(
                                        username = username,
                                        password = password,
                                        displayName = displayName,
                                        email = email
                                    )
                                    regRes.onSuccess { createdUser ->
                                        val cleanEmail = email.trim().lowercase()
                                        val sendRes = SecurityRepository.sendEmailOtpCode(
                                            userId = createdUser.id,
                                            toEmail = cleanEmail,
                                            displayName = createdUser.displayName,
                                            purpose = "xác minh đăng ký tài khoản"
                                        )
                                        isLoading = false
                                        otpChallenge = PendingOtpChallenge(
                                            user = createdUser,
                                            email = cleanEmail,
                                            isRegistrationVerify = true,
                                            title = "Xác nhận Email đăng ký",
                                            description = "Mã xác nhận 6 số đã được gửi tới $cleanEmail. Nhập mã để kích hoạt và đăng nhập vào tài khoản.",
                                            initialError = sendRes.exceptionOrNull()?.message
                                        )
                                        if (sendRes.isSuccess) {
                                            Toast.makeText(context, "Đã gửi mã xác nhận tới $cleanEmail!", Toast.LENGTH_SHORT).show()
                                        }
                                    }.onFailure { err ->
                                        isLoading = false
                                        Toast.makeText(context, err.message ?: "Lỗi đăng ký tài khoản", Toast.LENGTH_SHORT).show()
                                    }
                                } else {
                                    val loginRes = storage.authenticateCredentialsOnlyOnline(username, password)
                                    loginRes.onSuccess { user ->
                                        val secMeta = SecurityRepository.getUserSecurityMetaOnce(user.id)
                                        when {
                                            secMeta.email.isNotBlank() && !secMeta.emailVerified -> {
                                                val sendRes = SecurityRepository.sendEmailOtpCode(
                                                    userId = user.id,
                                                    toEmail = secMeta.email,
                                                    displayName = user.displayName,
                                                    purpose = "xác minh tài khoản trước khi đăng nhập"
                                                )
                                                isLoading = false
                                                otpChallenge = PendingOtpChallenge(
                                                    user = user,
                                                    email = secMeta.email,
                                                    isRegistrationVerify = true,
                                                    title = "Tài khoản chưa xác minh Email",
                                                    description = "Bạn phải nhập mã xác nhận 6 số gửi tới ${secMeta.email} mới có thể đăng nhập.",
                                                    initialError = sendRes.exceptionOrNull()?.message
                                                )
                                            }
                                            secMeta.authenticatorEnabled && secMeta.authenticatorSecret.isNotBlank() -> {
                                                isLoading = false
                                                otpChallenge = PendingOtpChallenge(
                                                    user = user,
                                                    email = secMeta.email,
                                                    isRegistrationVerify = false,
                                                    title = "Xác thực Google Authenticator (2FA)",
                                                    description = "Mở ứng dụng Google Authenticator và nhập mã 6 số đang hiển thị để hoàn tất đăng nhập.",
                                                    isAuthenticator2fa = true,
                                                    authenticatorSecret = secMeta.authenticatorSecret,
                                                    hasEmailFallback = secMeta.twoFactorEnabled && secMeta.emailVerified && secMeta.email.isNotBlank()
                                                )
                                            }
                                            secMeta.twoFactorEnabled && secMeta.emailVerified && secMeta.email.isNotBlank() -> {
                                                val sendRes = SecurityRepository.sendEmailOtpCode(
                                                    userId = user.id,
                                                    toEmail = secMeta.email,
                                                    displayName = user.displayName,
                                                    purpose = "xác thực 2 yếu tố khi đăng nhập"
                                                )
                                                isLoading = false
                                                otpChallenge = PendingOtpChallenge(
                                                    user = user,
                                                    email = secMeta.email,
                                                    isRegistrationVerify = false,
                                                    title = "Xác thực 2 yếu tố (2FA)",
                                                    description = "Nhập mã 6 số vừa gửi tới ${secMeta.email} để hoàn tất đăng nhập.",
                                                    initialError = sendRes.exceptionOrNull()?.message
                                                )
                                            }
                                            else -> {
                                                SecurityRepository.setLocalSavedLoginEnabled(context, secMeta.savedLoginEnabled)
                                                storage.finalizeVerifiedLogin(user)
                                                SecurityRepository.recordCurrentDeviceLogin(context, user.id)
                                                isLoading = false
                                                onAuthSuccess(user)
                                            }
                                        }
                                    }.onFailure { err ->
                                        isLoading = false
                                        Toast.makeText(context, err.message ?: "Lỗi xác thực", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                        },
                        enabled = !isLoading,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(20.dp)
                            )
                        } else {
                            Icon(
                                imageVector = if (isRegisterMode) Icons.Default.MarkEmailRead else Icons.Default.Login,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isRegisterMode) "Đăng ký & Gửi mã xác nhận" else "Đăng nhập",
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                        }
                    }

                    HorizontalDivider(color = Color(0xFFE2E8F0))

                    OutlinedButton(
                        onClick = {
                            if (!isGuestEnabled) {
                                Toast.makeText(
                                    context,
                                    "Quản trị viên đã tắt đăng nhập chế độ Khách!",
                                    Toast.LENGTH_SHORT
                                ).show()
                                return@OutlinedButton
                            }
                            if (isLoading) return@OutlinedButton
                            isLoading = true
                            scope.launch {
                                storage.loginAsGuestOnline()
                                    .onSuccess { user ->
                                        SecurityRepository.recordCurrentDeviceLogin(context, user.id)
                                        isLoading = false
                                        onAuthSuccess(user)
                                    }
                                    .onFailure { err ->
                                        isLoading = false
                                        Toast.makeText(
                                            context,
                                            err.message ?: "Lỗi đăng nhập Khách",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                            }
                        },
                        enabled = isGuestEnabled && !isLoading,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                    ) {
                        Icon(
                            imageVector = if (isGuestEnabled) Icons.Default.Explore else Icons.Default.Lock,
                            contentDescription = null,
                            tint = if (isGuestEnabled) EmeraldPrimary else Color(0xFF94A3B8),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isGuestEnabled) "Vào nhanh bằng chế độ Khách (Guest)"
                            else "Đăng nhập Khách đang tạm khóa",
                            fontWeight = FontWeight.Bold,
                            color = if (isGuestEnabled) EmeraldPrimary else Color(0xFF94A3B8)
                        )
                    }

                    if (!isRegisterMode) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showForgotPasswordDialog = true }
                                .padding(top = 4.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.MarkEmailUnread,
                                contentDescription = null,
                                tint = IndigoPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Quên mật khẩu? Gửi mã khôi phục qua Email",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = IndigoPrimary
                            )
                        }
                    }
                }
            }
        }
    }

    if (showForgotPasswordDialog) {
        ForgotPasswordEmailDialog(
            storage = storage,
            initialIdentifier = username,
            onDismiss = { showForgotPasswordDialog = false },
            onPasswordResetSuccess = { recoveredUsername ->
                if (recoveredUsername.isNotBlank()) username = recoveredUsername
                password = ""
                showForgotPasswordDialog = false
            }
        )
    }

    val activeChallenge = otpChallenge
    if (activeChallenge != null) {
        AuthEmailOtpDialog(
            challenge = activeChallenge,
            onDismiss = { otpChallenge = null },
            onVerified = { verifiedUser ->
                scope.launch {
                    val secMeta = SecurityRepository.getUserSecurityMetaOnce(verifiedUser.id)
                    SecurityRepository.setLocalSavedLoginEnabled(context, secMeta.savedLoginEnabled)
                    storage.finalizeVerifiedLogin(verifiedUser)
                    SecurityRepository.recordCurrentDeviceLogin(context, verifiedUser.id)
                    otpChallenge = null
                    Toast.makeText(context, "Xác minh thành công! Chào mừng ${verifiedUser.displayName}", Toast.LENGTH_SHORT).show()
                    onAuthSuccess(verifiedUser)
                }
            }
        )
    }
}

@Composable
private fun AuthEmailOtpDialog(
    challenge: PendingOtpChallenge,
    onDismiss: () -> Unit,
    onVerified: (UserAccount) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var otpCode by remember(challenge.user.id, challenge.email, challenge.isAuthenticator2fa) { mutableStateOf("") }
    var useAuthApp by remember(challenge.user.id, challenge.isAuthenticator2fa) { mutableStateOf(challenge.isAuthenticator2fa) }
    var isBusy by remember { mutableStateOf(false) }
    var errorMsg by remember(challenge.initialError) { mutableStateOf(challenge.initialError) }

    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        icon = {
            Icon(
                imageVector = if (useAuthApp) Icons.Default.PhonelinkLock else Icons.Default.MarkEmailRead,
                contentDescription = null,
                tint = IndigoPrimary,
                modifier = Modifier.size(32.dp)
            )
        },
        title = {
            Text(
                text = if (useAuthApp) "Xác thực Google Authenticator (2FA)" else challenge.title,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 17.sp
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (useAuthApp) {
                        "Mở ứng dụng Google Authenticator và nhập mã 6 số của tài khoản Chat Online."
                    } else {
                        if (challenge.isAuthenticator2fa) "Nhập mã 6 số vừa gửi tới ${challenge.email} để hoàn tất đăng nhập."
                        else challenge.description
                    },
                    fontSize = 13.sp,
                    color = Color(0xFF475569)
                )
                OutlinedTextField(
                    value = otpCode,
                    onValueChange = { raw -> otpCode = raw.filter { it.isDigit() }.take(6) },
                    label = { Text("Mã xác nhận 6 số") },
                    placeholder = { Text(if (useAuthApp) "Nhập 6 số từ Google Authenticator" else "Nhập 6 chữ số từ Gmail") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                if (!useAuthApp) {
                    OutlinedButton(
                        enabled = !isBusy,
                        onClick = {
                            isBusy = true
                            errorMsg = null
                            scope.launch {
                                SecurityRepository.sendEmailOtpCode(
                                    userId = challenge.user.id,
                                    toEmail = challenge.email,
                                    displayName = challenge.user.displayName,
                                    purpose = if (challenge.isRegistrationVerify) "xác minh đăng ký tài khoản" else "xác thực 2 yếu tố"
                                ).onSuccess {
                                    Toast.makeText(context, "Đã gửi lại mã xác nhận tới ${challenge.email}!", Toast.LENGTH_SHORT).show()
                                }.onFailure { err ->
                                    errorMsg = err.message ?: "Không gửi lại được mã"
                                }
                                isBusy = false
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Gửi lại mã xác nhận qua Gmail", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                } else if (challenge.hasEmailFallback) {
                    TextButton(
                        enabled = !isBusy,
                        onClick = {
                            isBusy = true
                            errorMsg = null
                            scope.launch {
                                SecurityRepository.sendEmailOtpCode(
                                    userId = challenge.user.id,
                                    toEmail = challenge.email,
                                    displayName = challenge.user.displayName,
                                    purpose = "xác thực 2 yếu tố khi đăng nhập"
                                ).onSuccess {
                                    useAuthApp = false
                                    otpCode = ""
                                    Toast.makeText(context, "Đã gửi mã dự phòng tới ${challenge.email}", Toast.LENGTH_SHORT).show()
                                }.onFailure { err ->
                                    errorMsg = err.message ?: "Không thể gửi mã qua Gmail"
                                }
                                isBusy = false
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Hoặc nhận mã qua Gmail dự phòng", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }

                if (!errorMsg.isNullOrBlank()) {
                    Text(
                        text = errorMsg!!,
                        fontSize = 12.sp,
                        color = DangerRed,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isBusy && otpCode.length == 6,
                onClick = {
                    isBusy = true
                    errorMsg = null
                    scope.launch {
                        if (useAuthApp) {
                            val ok = TotpHelper.verifyCode(challenge.authenticatorSecret, otpCode)
                            if (ok) {
                                onVerified(challenge.user)
                            } else {
                                isBusy = false
                                errorMsg = "Mã Google Authenticator không đúng hoặc đã hết hạn (30 giây)."
                            }
                        } else {
                            val verifyRes = SecurityRepository.verifyEmailOtpCode(
                                userId = challenge.user.id,
                                email = challenge.email,
                                inputCode = otpCode
                            )
                            if (verifyRes.isSuccess) {
                                if (challenge.isRegistrationVerify) {
                                    val bindRes = SecurityRepository.bindUserEmail(
                                        userId = challenge.user.id,
                                        email = challenge.email,
                                        verified = true
                                    )
                                    if (bindRes.isFailure) {
                                        isBusy = false
                                        errorMsg = bindRes.exceptionOrNull()?.message ?: "Không thể lưu trạng thái xác minh email"
                                        return@launch
                                    }
                                }
                                onVerified(challenge.user)
                            } else {
                                isBusy = false
                                errorMsg = verifyRes.exceptionOrNull()?.message ?: "Mã xác nhận không đúng"
                            }
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary)
            ) {
                Text(if (isBusy) "Đang kiểm tra..." else "Xác nhận & Đăng nhập", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(enabled = !isBusy, onClick = onDismiss) {
                Text("Để sau")
            }
        }
    )
}

@Composable
private fun ForgotPasswordEmailDialog(
    storage: AppStorage,
    initialIdentifier: String,
    onDismiss: () -> Unit,
    onPasswordResetSuccess: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var identifier by remember { mutableStateOf(initialIdentifier) }
    var lookup by remember { mutableStateOf<SecurityRepository.PasswordResetLookup?>(null) }
    var otpCode by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var isBusy by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        icon = {
            Icon(
                imageVector = Icons.Default.MarkEmailUnread,
                contentDescription = null,
                tint = IndigoPrimary,
                modifier = Modifier.size(32.dp)
            )
        },
        title = {
            Text(
                text = if (lookup == null) "Khôi phục mật khẩu qua Email" else "Nhập mã OTP & Mật khẩu mới",
                fontWeight = FontWeight.ExtraBold,
                fontSize = 17.sp
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val found = lookup
                if (found == null) {
                    Text(
                        text = "Nhập Email đã liên kết hoặc Tên đăng nhập tài khoản. Hệ thống sẽ gửi mã xác nhận 6 số về Email của bạn để đặt lại mật khẩu.",
                        fontSize = 12.5.sp,
                        color = Color(0xFF475569)
                    )
                    OutlinedTextField(
                        value = identifier,
                        onValueChange = {
                            identifier = it
                            errorMsg = null
                        },
                        label = { Text("Email hoặc Tên đăng nhập") },
                        placeholder = { Text("VD: example@gmail.com") },
                        leadingIcon = { Icon(Icons.Default.Email, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    Text(
                        text = "Đã gửi mã 6 số tới ${found.email} (tài khoản @${found.username}). Nhập mã và mật khẩu mới bên dưới:",
                        fontSize = 12.5.sp,
                        color = Color(0xFF475569)
                    )
                    OutlinedTextField(
                        value = otpCode,
                        onValueChange = { raw ->
                            otpCode = raw.filter { it.isDigit() }.take(6)
                            errorMsg = null
                        },
                        label = { Text("Mã xác nhận 6 số từ Email") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newPassword,
                        onValueChange = {
                            newPassword = it
                            errorMsg = null
                        },
                        label = { Text("Mật khẩu mới (tối thiểu 6 ký tự)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = confirmPassword,
                        onValueChange = {
                            confirmPassword = it
                            errorMsg = null
                        },
                        label = { Text("Nhập lại mật khẩu mới") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    TextButton(
                        enabled = !isBusy,
                        onClick = {
                            isBusy = true
                            errorMsg = null
                            scope.launch {
                                SecurityRepository.sendEmailOtpCode(
                                    userId = found.userId,
                                    toEmail = found.email,
                                    displayName = found.displayName,
                                    purpose = "đặt lại mật khẩu"
                                ).onSuccess {
                                    Toast.makeText(context, "Đã gửi lại mã xác nhận tới ${found.email}!", Toast.LENGTH_SHORT).show()
                                }.onFailure { err ->
                                    errorMsg = err.message ?: "Không gửi lại được mã"
                                }
                                isBusy = false
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Gửi lại mã qua Email", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }

                if (!errorMsg.isNullOrBlank()) {
                    Text(
                        text = errorMsg!!,
                        fontSize = 12.sp,
                        color = DangerRed,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        },
        confirmButton = {
            val found = lookup
            if (found == null) {
                Button(
                    enabled = !isBusy && identifier.trim().isNotBlank(),
                    onClick = {
                        isBusy = true
                        errorMsg = null
                        scope.launch {
                            val findRes = SecurityRepository.findAccountForPasswordReset(identifier)
                            findRes.onSuccess { account ->
                                val sendRes = SecurityRepository.sendEmailOtpCode(
                                    userId = account.userId,
                                    toEmail = account.email,
                                    displayName = account.displayName,
                                    purpose = "đặt lại mật khẩu"
                                )
                                sendRes.onSuccess {
                                    lookup = account
                                    Toast.makeText(context, "Đã gửi mã 6 số tới ${account.email}!", Toast.LENGTH_LONG).show()
                                }.onFailure { err ->
                                    errorMsg = err.message ?: "Không thể gửi mã qua Email"
                                }
                            }.onFailure { err ->
                                errorMsg = err.message ?: "Không tìm thấy tài khoản"
                            }
                            isBusy = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary)
                ) {
                    Text(if (isBusy) "Đang gửi mã..." else "Gửi mã qua Email", fontWeight = FontWeight.Bold)
                }
            } else {
                Button(
                    enabled = !isBusy && otpCode.length == 6 && newPassword.length >= 6 && confirmPassword.isNotBlank(),
                    onClick = {
                        if (newPassword != confirmPassword) {
                            errorMsg = "Mật khẩu nhập lại không khớp!"
                            return@Button
                        }
                        isBusy = true
                        errorMsg = null
                        scope.launch {
                            val verifyRes = SecurityRepository.verifyEmailOtpCode(
                                userId = found.userId,
                                email = found.email,
                                inputCode = otpCode
                            )
                            if (verifyRes.isFailure) {
                                isBusy = false
                                errorMsg = verifyRes.exceptionOrNull()?.message ?: "Mã xác nhận không đúng"
                                return@launch
                            }
                            val resetRes = storage.resetUserPasswordByAdminOnline(found.userId, newPassword)
                            resetRes.onSuccess {
                                SecurityRepository.markPasswordChanged(found.userId)
                                isBusy = false
                                Toast.makeText(context, "Đặt lại mật khẩu thành công! Bạn có thể đăng nhập ngay.", Toast.LENGTH_LONG).show()
                                onPasswordResetSuccess(found.username)
                            }.onFailure { err ->
                                isBusy = false
                                errorMsg = err.message ?: "Không thể cập nhật mật khẩu mới"
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                ) {
                    Text(if (isBusy) "Đang cập nhật..." else "Xác nhận & Đổi mật khẩu", fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            TextButton(enabled = !isBusy, onClick = onDismiss) {
                Text("Hủy")
            }
        }
    )
}
