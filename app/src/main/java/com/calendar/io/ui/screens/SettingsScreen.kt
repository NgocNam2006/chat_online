package com.calendar.io.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calendar.io.data.AppStorage
import com.calendar.io.model.UserAccount
import com.calendar.io.model.UserRole
import com.calendar.io.ui.components.UserAvatarView
import com.calendar.io.ui.components.encodeUriToAvatarDataUrl
import com.calendar.io.ui.theme.AmberAccent
import com.calendar.io.ui.theme.DangerRed
import com.calendar.io.ui.theme.EmeraldPrimary
import com.calendar.io.ui.theme.IndigoPrimary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SettingsScreen(
    storage: AppStorage,
    currentUser: UserAccount,
    onUserUpdated: (UserAccount) -> Unit,
    onLogout: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isGuest = currentUser.role == UserRole.GUEST
    val adminZaloPhone by storage.observeAdminZaloPhone().collectAsState(initial = "")

    // State chỉnh sửa Profile
    val presetAvatars = listOf("😀", "😎", "🥳", "🦊", "🐱", "🐼", "🚀", "💎", "🌸", "🔥", "👑", "🍀")
    var selectedAvatar by remember(currentUser.avatarUrl) { mutableStateOf(currentUser.avatarUrl.ifEmpty { "😀" }) }
    var displayNameInput by remember(currentUser.displayName) { mutableStateOf(currentUser.displayName) }
    var bioInput by remember(currentUser.bio) { mutableStateOf(currentUser.bio) }
    var genderInput by remember(currentUser.gender) { mutableStateOf(currentUser.gender.ifEmpty { "Nam" }) }
    var birthdayInput by remember(currentUser.birthday) { mutableStateOf(currentUser.birthday) }
    var linksInput by remember(currentUser.socialLinks) {
        mutableStateOf(currentUser.socialLinks.joinToString("\n"))
    }
    var profileStatus by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var isSavingProfile by remember { mutableStateOf(false) }

    // Bộ chọn ảnh từ thư viện điện thoại (JPG, PNG, WebP...)
    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val encoded = withContext(Dispatchers.IO) {
                    encodeUriToAvatarDataUrl(context, uri)
                }
                if (encoded != null) {
                    selectedAvatar = encoded
                    profileStatus = null
                    Toast.makeText(context, "Đã chọn ảnh! Bấm 'Lưu thông tin Profile' để áp dụng.", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "Không đọc được tệp ảnh này", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    // Đổi mật khẩu
    var currentPassword by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var passVisible by remember { mutableStateOf(false) }
    var passStatus by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var isSavingPass by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Thẻ xem trước Profile hiện tại
        Card(
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            elevation = CardDefaults.cardElevation(2.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                UserAvatarView(
                    avatarData = selectedAvatar,
                    size = 64.dp,
                    emojiFontSize = 30.sp
                )
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = currentUser.displayName,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = Color(0xFF0F172A)
                    )
                    Text(
                        text = "@${currentUser.username}",
                        fontSize = 13.sp,
                        color = Color(0xFF64748B)
                    )
                    if (currentUser.bio.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = currentUser.bio,
                            fontSize = 12.sp,
                            color = Color(0xFF334155)
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    val roleColor = when (currentUser.role) {
                        UserRole.ADMIN -> DangerRed
                        UserRole.GUEST -> AmberAccent
                        UserRole.USER -> IndigoPrimary
                    }
                    Surface(
                        color = roleColor.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = currentUser.role.label,
                            color = roleColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }
        }

        // Khối 1: Chỉnh sửa Profile
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            elevation = CardDefaults.cardElevation(2.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.ManageAccounts, contentDescription = null, tint = IndigoPrimary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Chỉnh sửa Profile cá nhân", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }

                // Nút tải ảnh đại diện (JPG, PNG...) từ thư viện máy
                OutlinedButton(
                    onClick = { imagePickerLauncher.launch("image/*") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, tint = IndigoPrimary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Tải ảnh đại diện lên (JPG, PNG...)", color = IndigoPrimary, fontWeight = FontWeight.SemiBold)
                }

                Text("Hoặc chọn nhanh biểu tượng:", fontSize = 12.sp, color = Color(0xFF64748B))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(presetAvatars) { emoji ->
                        val isSelected = selectedAvatar == emoji
                        Surface(
                            shape = CircleShape,
                            color = if (isSelected) IndigoPrimary else Color(0xFFF1F5F9),
                            modifier = Modifier
                                .size(42.dp)
                                .clickable { selectedAvatar = emoji; profileStatus = null }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(emoji, fontSize = 20.sp)
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = displayNameInput,
                    onValueChange = { displayNameInput = it; profileStatus = null },
                    label = { Text("Tên hiển thị") },
                    leadingIcon = { Icon(Icons.Default.Badge, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )

                OutlinedTextField(
                    value = bioInput,
                    onValueChange = { if (it.length <= 150) { bioInput = it; profileStatus = null } },
                    label = { Text("Tiểu sử (tối đa 150 ký tự)") },
                    placeholder = { Text("Giới thiệu ngắn về bản thân bạn...") },
                    leadingIcon = { Icon(Icons.Default.Info, contentDescription = null) },
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )

                Text("Giới tính:", fontSize = 12.sp, color = Color(0xFF64748B))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Nam", "Nữ", "Khác").forEach { g ->
                        FilterChip(
                            selected = genderInput == g,
                            onClick = { genderInput = g; profileStatus = null },
                            label = { Text(g) }
                        )
                    }
                }

                OutlinedTextField(
                    value = birthdayInput,
                    onValueChange = { birthdayInput = it; profileStatus = null },
                    label = { Text("Ngày sinh nhật (vd: 15/08/2004)") },
                    leadingIcon = { Icon(Icons.Default.Cake, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )

                OutlinedTextField(
                    value = linksInput,
                    onValueChange = { linksInput = it; profileStatus = null },
                    label = { Text("Đường dẫn các liên kết (mỗi link 1 dòng)") },
                    placeholder = { Text("https://facebook.com/...\nhttps://zalo.me/...") },
                    leadingIcon = { Icon(Icons.Default.Link, contentDescription = null) },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )

                if (profileStatus != null) {
                    Text(
                        text = profileStatus!!.second,
                        fontSize = 12.sp,
                        color = if (profileStatus!!.first) Color(0xFF0D9488) else DangerRed
                    )
                }

                Button(
                    onClick = {
                        isSavingProfile = true
                        profileStatus = null
                        val linksList = linksInput.lines().map { it.trim() }.filter { it.isNotEmpty() }
                        scope.launch {
                            val res = storage.updateUserProfileOnline(
                                user = currentUser,
                                displayName = displayNameInput,
                                avatarUrl = selectedAvatar,
                                bio = bioInput,
                                gender = genderInput,
                                birthday = birthdayInput,
                                socialLinks = linksList
                            )
                            isSavingProfile = false
                            res.onSuccess { updated ->
                                onUserUpdated(updated)
                                profileStatus = Pair(true, "Đã lưu hồ sơ Profile lên Cloud!")
                            }.onFailure { err ->
                                profileStatus = Pair(false, err.message ?: "Lỗi lưu Profile")
                            }
                        }
                    },
                    enabled = !isSavingProfile,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary)
                ) {
                    if (isSavingProfile) {
                        CircularProgressIndicator(color = Color.White, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Text("Lưu thông tin Profile", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Khối 2: Đổi mật khẩu
        if (!isGuest) {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(2.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.LockReset, contentDescription = null, tint = IndigoPrimary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Đổi mật khẩu đăng nhập", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = currentPassword,
                        onValueChange = { currentPassword = it; passStatus = null },
                        label = { Text("Mật khẩu hiện tại") },
                        visualTransformation = if (passVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = newPassword,
                        onValueChange = { newPassword = it; passStatus = null },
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
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = confirmPassword,
                        onValueChange = { confirmPassword = it; passStatus = null },
                        label = { Text("Nhập lại mật khẩu mới") },
                        visualTransformation = if (passVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )
                    if (passStatus != null) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = passStatus!!.second,
                            fontSize = 12.sp,
                            color = if (passStatus!!.first) Color(0xFF0D9488) else DangerRed
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = {
                            if (newPassword != confirmPassword) {
                                passStatus = Pair(false, "Mật khẩu xác nhận không khớp!")
                                return@Button
                            }
                            isSavingPass = true
                            passStatus = null
                            scope.launch {
                                val res = storage.changePasswordOnline(currentPassword, newPassword)
                                isSavingPass = false
                                res.onSuccess {
                                    currentPassword = ""
                                    newPassword = ""
                                    confirmPassword = ""
                                    passStatus = Pair(true, "Đã đổi mật khẩu thành công!")
                                }.onFailure { err ->
                                    passStatus = Pair(false, err.message ?: "Đổi mật khẩu thất bại")
                                }
                            }
                        },
                        enabled = !isSavingPass,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary)
                    ) {
                        if (isSavingPass) {
                            CircularProgressIndicator(color = Color.White, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Text("Cập nhật mật khẩu", fontWeight = FontWeight.Bold)
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    TextButton(
                        onClick = {
                            scope.launch {
                                val phone = adminZaloPhone.ifEmpty { storage.getAdminZaloPhoneNow() }
                                storage.openAdminZalo(context, phone)
                            }
                        },
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    ) {
                        Icon(
                            Icons.Default.SupportAgent,
                            contentDescription = null,
                            tint = Color(0xFF0284C7),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Quên mật khẩu hiện tại? Nhắn Zalo Admin",
                            fontSize = 12.sp,
                            color = Color(0xFF0284C7),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        // Khối 3: Đăng xuất
        OutlinedButton(
            onClick = onLogout,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = DangerRed)
        ) {
            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Đăng xuất khỏi tài khoản", fontWeight = FontWeight.Bold)
        }
    }
}
