package com.calendar.io.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calendar.io.data.AppStorage
import com.calendar.io.data.FirebaseConfig
import com.calendar.io.model.UserAccount
import com.calendar.io.ui.theme.AmberAccent
import com.calendar.io.ui.theme.EmeraldPrimary
import kotlinx.coroutines.launch

@Composable
fun AuthScreen(
    storage: AppStorage,
    onAuthSuccess: (UserAccount) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var isFirebaseConnected by remember { mutableStateOf(storage.isFirebaseReady) }
    var showServerSetupDialog by remember { mutableStateOf(false) }

    var isRegisterMode by remember { mutableStateOf(false) }
    var username by remember { mutableStateOf("") }
    var displayName by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(EmeraldPrimary, Color(0xFF134E4A), Color(0xFFF1F5F9))
                )
            )
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Server Status Pill
                Surface(
                    onClick = { showServerSetupDialog = true },
                    shape = RoundedCornerShape(20.dp),
                    color = if (isFirebaseConnected) EmeraldPrimary.copy(alpha = 0.12f)
                    else AmberAccent.copy(alpha = 0.15f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            if (isFirebaseConnected) Icons.Default.CloudDone else Icons.Default.CloudOff,
                            contentDescription = null,
                            tint = if (isFirebaseConnected) EmeraldPrimary else AmberAccent,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isFirebaseConnected) "Firebase Online: Đã kết nối (Chạm để sửa)"
                            else "Chưa kết nối Server • Chạm để nhập Firebase Key",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isFirebaseConnected) EmeraldPrimary else Color(0xFF92400E)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = EmeraldPrimary.copy(alpha = 0.12f),
                    modifier = Modifier.size(60.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.AccountBalanceWallet,
                            contentDescription = null,
                            tint = EmeraldPrimary,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = "Lịch Ngân Sách Online",
                    fontSize = 23.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF0F172A)
                )
                Text(
                    text = if (isRegisterMode) "Đăng ký tài khoản đám mây" else "Đăng nhập & Chat Tổng thời gian thực",
                    fontSize = 13.sp,
                    color = Color(0xFF64748B)
                )

                Spacer(modifier = Modifier.height(18.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFFF1F5F9), RoundedCornerShape(12.dp))
                        .padding(4.dp)
                ) {
                    Button(
                        onClick = { isRegisterMode = false; errorMessage = null },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (!isRegisterMode) EmeraldPrimary else Color.Transparent,
                            contentColor = if (!isRegisterMode) Color.White else Color(0xFF475569)
                        ),
                        elevation = null
                    ) {
                        Text("Đăng nhập", fontWeight = FontWeight.SemiBold)
                    }
                    Button(
                        onClick = { isRegisterMode = true; errorMessage = null },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isRegisterMode) EmeraldPrimary else Color.Transparent,
                            contentColor = if (isRegisterMode) Color.White else Color(0xFF475569)
                        ),
                        elevation = null
                    ) {
                        Text("Đăng ký", fontWeight = FontWeight.SemiBold)
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                if (isRegisterMode) {
                    OutlinedTextField(
                        value = displayName,
                        onValueChange = { displayName = it },
                        label = { Text("Tên hiển thị trong Chat") },
                        leadingIcon = { Icon(Icons.Default.Badge, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                }

                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it; errorMessage = null },
                    label = { Text("Tên đăng nhập (vd: admin hoặc nam123)") },
                    leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it; errorMessage = null },
                    label = { Text("Mật khẩu (tối thiểu 6 ký tự)") },
                    leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                    trailingIcon = {
                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                            Icon(
                                if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = null
                            )
                        }
                    },
                    visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )

                if (errorMessage != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = errorMessage!!,
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 13.sp,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Button(
                    onClick = {
                        if (!isFirebaseConnected) {
                            showServerSetupDialog = true
                            return@Button
                        }
                        isLoading = true
                        errorMessage = null
                        scope.launch {
                            val result = if (isRegisterMode) {
                                storage.registerOnline(username, password, displayName)
                            } else {
                                storage.loginOnline(username, password)
                            }
                            isLoading = false
                            result.onSuccess { onAuthSuccess(it) }
                                .onFailure { errorMessage = it.message }
                        }
                    },
                    enabled = !isLoading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(color = Color.White, modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                    } else {
                        Text(
                            text = if (isRegisterMode) "Đăng ký Online" else "Đăng nhập Online",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = Color(0xFFE2E8F0))
                Spacer(modifier = Modifier.height(12.dp))

                OutlinedButton(
                    onClick = {
                        if (!isFirebaseConnected) {
                            showServerSetupDialog = true
                            return@OutlinedButton
                        }
                        isLoading = true
                        errorMessage = null
                        scope.launch {
                            val res = storage.loginAsGuestOnline()
                            isLoading = false
                            res.onSuccess { onAuthSuccess(it) }
                                .onFailure { errorMessage = it.message }
                        }
                    },
                    enabled = !isLoading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = EmeraldPrimary)
                ) {
                    Icon(Icons.Default.Explore, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Vào nhanh với chế độ Khách (Guest)", fontWeight = FontWeight.SemiBold)
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Mẹo: Đăng ký tài khoản với username là "admin" để tự động kích hoạt quyền Admin Dashboard.",
                    fontSize = 11.sp,
                    color = Color(0xFF64748B)
                )
            }
        }
    }

    if (showServerSetupDialog) {
        val saved = remember { FirebaseConfig.getSavedConfig(context) }
        var apiKey by remember { mutableStateOf(saved.first) }
        var appId by remember { mutableStateOf(saved.second) }
        var projectId by remember { mutableStateOf(saved.third) }

        AlertDialog(
            onDismissRequest = { showServerSetupDialog = false },
            title = { Text("Kết nối Firebase Project") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Lấy 3 thông số này trong Firebase Console -> Project Settings -> Your apps:",
                        fontSize = 12.sp,
                        color = Color.Gray
                    )
                    OutlinedTextField(
                        value = projectId,
                        onValueChange = { projectId = it },
                        label = { Text("Project ID (vd: lich-ngan-sach)") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = appId,
                        onValueChange = { appId = it },
                        label = { Text("App ID (1:xxx:android:xxx)") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = apiKey,
                        onValueChange = { apiKey = it },
                        label = { Text("Web/Android API Key (AIzaSy...)") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val ok = FirebaseConfig.saveRuntimeConfig(context, apiKey, appId, projectId)
                    isFirebaseConnected = ok
                    showServerSetupDialog = false
                }) {
                    Text("Kết nối ngay")
                }
            },
            dismissButton = {
                TextButton(onClick = { showServerSetupDialog = false }) {
                    Text("Đóng")
                }
            }
        )
    }
}
