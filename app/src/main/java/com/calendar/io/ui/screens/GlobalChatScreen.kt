package com.calendar.io.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calendar.io.data.AppStorage
import com.calendar.io.model.ChatMessage
import com.calendar.io.model.UserAccount
import com.calendar.io.model.UserRole
import com.calendar.io.ui.theme.AmberAccent
import com.calendar.io.ui.theme.DangerRed
import com.calendar.io.ui.theme.EmeraldPrimary
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun GlobalChatScreen(
    storage: AppStorage,
    currentUser: UserAccount
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedSubTab by remember { mutableIntStateOf(0) } // 0 = Chat Chung, 1 = Chat Riêng
    var activePrivatePartner by remember { mutableStateOf<UserAccount?>(null) }
    var viewingProfileUser by remember { mutableStateOf<UserAccount?>(null) }

    val allUsers by storage.observeAllUsers().collectAsState(initial = emptyList())
    val liveUserDoc by storage.observeCurrentUserDoc(currentUser.id).collectAsState(initial = currentUser)
    val isChatMuted = (liveUserDoc?.isChatBanned == true || currentUser.isChatBanned) && currentUser.role != UserRole.ADMIN

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF1F5F9))
    ) {
        // Thanh chuyển đổi Chat Chung / Chat Riêng
        Surface(color = Color.White, shadowElevation = 2.dp) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { selectedSubTab = 0; activePrivatePartner = null },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (selectedSubTab == 0) EmeraldPrimary else Color(0xFFF1F5F9),
                        contentColor = if (selectedSubTab == 0) Color.White else Color(0xFF475569)
                    )
                ) {
                    Icon(Icons.Default.Groups, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Chat Chung", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }

                Button(
                    onClick = { selectedSubTab = 1 },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (selectedSubTab == 1) EmeraldPrimary else Color(0xFFF1F5F9),
                        contentColor = if (selectedSubTab == 1) Color.White else Color(0xFF475569)
                    )
                ) {
                    Icon(Icons.Default.PersonSearch, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Chat Riêng", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
        }

        if (selectedSubTab == 0) {
            PublicChatContent(
                storage = storage,
                currentUser = currentUser,
                isChatMuted = isChatMuted,
                onOpenProfile = { senderId ->
                    val found = allUsers.find { it.id == senderId }
                    if (found != null) {
                        viewingProfileUser = found
                    } else {
                        scope.launch {
                            val fetched = storage.getUserProfileById(senderId)
                            if (fetched != null) viewingProfileUser = fetched
                            else Toast.makeText(context, "Không tìm thấy hồ sơ người dùng", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            )
        } else {
            val partner = activePrivatePartner
            if (partner == null) {
                PrivateUserListContent(
                    users = allUsers.filter { it.id != currentUser.id },
                    onSelectChat = { activePrivatePartner = it },
                    onViewProfile = { viewingProfileUser = it }
                )
            } else {
                PrivateChatRoomContent(
                    storage = storage,
                    currentUser = currentUser,
                    partner = partner,
                    isChatMuted = isChatMuted,
                    onBack = { activePrivatePartner = null },
                    onViewProfile = { viewingProfileUser = partner }
                )
            }
        }
    }

    // Hộp thoại xem Profile thành viên
    if (viewingProfileUser != null) {
        val target = viewingProfileUser!!
        UserProfileDialog(
            user = target,
            isSelf = target.id == currentUser.id,
            onDismiss = { viewingProfileUser = null },
            onStartPrivateChat = {
                viewingProfileUser = null
                selectedSubTab = 1
                activePrivatePartner = target
            }
        )
    }
}

@Composable
private fun PublicChatContent(
    storage: AppStorage,
    currentUser: UserAccount,
    isChatMuted: Boolean,
    onOpenProfile: (String) -> Unit
) {
    val context = LocalContext.current
    val messages by storage.observeGlobalChat().collectAsState(initial = emptyList())
    var inputText by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val isAdmin = currentUser.role == UserRole.ADMIN
    val pinnedMessages = remember(messages) { messages.filter { it.isPinned } }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        if (pinnedMessages.isNotEmpty()) {
            val latestPinned = pinnedMessages.last()
            Surface(color = Color(0xFFFEF3C7), modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.PushPin, contentDescription = null, tint = AmberAccent, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Ghim: ${latestPinned.senderName}: ${latestPinned.content}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF92400E),
                        maxLines = 1,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(messages, key = { it.id }) { msg ->
                ChatBubbleItem(
                    message = msg,
                    isMine = msg.senderId == currentUser.id,
                    isAdmin = isAdmin,
                    onClickSender = { onOpenProfile(msg.senderId) },
                    onTogglePin = { scope.launch { storage.togglePinMessageOnline(msg.id, msg.isPinned) } },
                    onDelete = { scope.launch { storage.deleteChatMessageOnline(msg.id) } }
                )
            }
        }

        ChatInputBar(
            isChatMuted = isChatMuted,
            placeholder = "Nhắn tin vào Chat Chung...",
            inputText = inputText,
            onInputChange = { inputText = it },
            onSend = {
                val text = inputText
                if (text.isNotBlank()) {
                    inputText = ""
                    scope.launch {
                        storage.sendChatMessageOnline(currentUser, text)
                            .onFailure { Toast.makeText(context, it.message ?: "Lỗi gửi tin", Toast.LENGTH_SHORT).show() }
                    }
                }
            }
        )
    }
}

@Composable
private fun PrivateUserListContent(
    users: List<UserAccount>,
    onSelectChat: (UserAccount) -> Unit,
    onViewProfile: (UserAccount) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    val filtered = remember(users, searchQuery) {
        if (searchQuery.isBlank()) users
        else users.filter {
            it.displayName.contains(searchQuery, ignoreCase = true) ||
                it.username.contains(searchQuery, ignoreCase = true)
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Tìm thành viên để nhắn riêng...") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(10.dp))

        if (filtered.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Không tìm thấy thành viên nào", color = Color.Gray)
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(filtered, key = { it.id }) { user ->
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        elevation = CardDefaults.cardElevation(1.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectChat(user) }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = EmeraldPrimary.copy(alpha = 0.14f),
                                modifier = Modifier
                                    .size(44.dp)
                                    .clickable { onViewProfile(user) }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(user.avatarUrl.take(2), fontSize = 20.sp)
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(user.displayName, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    val roleColor = when (user.role) {
                                        UserRole.ADMIN -> DangerRed
                                        UserRole.GUEST -> AmberAccent
                                        UserRole.USER -> EmeraldPrimary
                                    }
                                    Text(user.role.name, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = roleColor)
                                }
                                Text("@${user.username}", fontSize = 12.sp, color = Color(0xFF64748B))
                            }
                            IconButton(onClick = { onViewProfile(user) }) {
                                Icon(Icons.Default.AccountCircle, contentDescription = "Xem Profile", tint = Color(0xFF0284C7))
                            }
                            IconButton(onClick = { onSelectChat(user) }) {
                                Icon(Icons.Default.Chat, contentDescription = "Nhắn riêng", tint = EmeraldPrimary)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PrivateChatRoomContent(
    storage: AppStorage,
    currentUser: UserAccount,
    partner: UserAccount,
    isChatMuted: Boolean,
    onBack: () -> Unit,
    onViewProfile: () -> Unit
) {
    val context = LocalContext.current
    val roomId = remember(currentUser.id, partner.id) {
        storage.buildPrivateRoomId(currentUser.id, partner.id)
    }
    val messages by storage.observePrivateChat(roomId).collectAsState(initial = emptyList())
    var inputText by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Header người đang chat riêng
        Surface(color = Color.White, shadowElevation = 2.dp) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Quay lại")
                }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onViewProfile() },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(partner.avatarUrl.take(2), fontSize = 22.sp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(partner.displayName, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text("Chạm để xem Profile", fontSize = 11.sp, color = Color(0xFF0284C7))
                    }
                }
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(messages, key = { it.id }) { msg ->
                val isMine = msg.senderId == currentUser.id
                val timeStr = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(msg.timestamp))
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = if (isMine) Alignment.End else Alignment.Start
                ) {
                    Text(timeStr, fontSize = 10.sp, color = Color.Gray)
                    Surface(
                        color = if (isMine) EmeraldPrimary else Color.White,
                        shape = RoundedCornerShape(16.dp),
                        shadowElevation = 1.dp
                    ) {
                        Text(
                            text = msg.content,
                            color = if (isMine) Color.White else Color(0xFF0F172A),
                            fontSize = 14.sp,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                        )
                    }
                }
            }
        }

        ChatInputBar(
            isChatMuted = isChatMuted,
            placeholder = "Nhắn riêng cho ${partner.displayName}...",
            inputText = inputText,
            onInputChange = { inputText = it },
            onSend = {
                val text = inputText
                if (text.isNotBlank()) {
                    inputText = ""
                    scope.launch {
                        storage.sendPrivateMessageOnline(currentUser, partner, text)
                            .onFailure { Toast.makeText(context, it.message ?: "Lỗi gửi tin", Toast.LENGTH_SHORT).show() }
                    }
                }
            }
        )
    }
}

@Composable
private fun ChatInputBar(
    isChatMuted: Boolean,
    placeholder: String,
    inputText: String,
    onInputChange: (String) -> Unit,
    onSend: () -> Unit
) {
    Surface(color = Color.White, shadowElevation = 6.dp) {
        if (isChatMuted) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFFFEF2F2))
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(Icons.Default.VoiceOverOff, contentDescription = null, tint = DangerRed, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Bạn đã bị Quản trị viên cấm chat!", color = DangerRed, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = onInputChange,
                    placeholder = { Text(placeholder) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(24.dp),
                    maxLines = 3
                )
                Spacer(modifier = Modifier.width(8.dp))
                FilledIconButton(
                    onClick = onSend,
                    colors = IconButtonDefaults.iconButtonColors(
                        containerColor = EmeraldPrimary,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Gửi", tint = Color.White)
                }
            }
        }
    }
}

@Composable
private fun ChatBubbleItem(
    message: ChatMessage,
    isMine: Boolean,
    isAdmin: Boolean,
    onClickSender: () -> Unit,
    onTogglePin: () -> Unit,
    onDelete: () -> Unit
) {
    val timeStr = remember(message.timestamp) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(message.timestamp))
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isMine) Alignment.End else Alignment.Start
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.clickable { onClickSender() }
        ) {
            Text(text = message.senderAvatar.take(2), fontSize = 13.sp)
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = message.senderName,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = if (message.senderRole == UserRole.ADMIN) DangerRed else Color(0xFF475569)
            )
            if (message.senderRole == UserRole.ADMIN) {
                Spacer(modifier = Modifier.width(4.dp))
                Text("ADMIN", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = DangerRed)
            } else if (message.senderRole == UserRole.GUEST) {
                Spacer(modifier = Modifier.width(4.dp))
                Text("GUEST", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = AmberAccent)
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text(text = timeStr, fontSize = 10.sp, color = Color.Gray)
        }

        Spacer(modifier = Modifier.height(2.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(
                color = if (isMine) EmeraldPrimary else Color.White,
                shape = RoundedCornerShape(16.dp),
                shadowElevation = 1.dp
            ) {
                Text(
                    text = message.content,
                    color = if (isMine) Color.White else Color(0xFF0F172A),
                    fontSize = 14.sp,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                )
            }

            if (isAdmin) {
                IconButton(onClick = onTogglePin, modifier = Modifier.size(28.dp)) {
                    Icon(
                        Icons.Default.PushPin,
                        contentDescription = "Ghim",
                        tint = if (message.isPinned) AmberAccent else Color.LightGray,
                        modifier = Modifier.size(15.dp)
                    )
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(28.dp)) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = "Xóa",
                        tint = Color.LightGray,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun UserProfileDialog(
    user: UserAccount,
    isSelf: Boolean,
    onDismiss: () -> Unit,
    onStartPrivateChat: () -> Unit
) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = CircleShape,
                    color = EmeraldPrimary.copy(alpha = 0.14f),
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(user.avatarUrl.take(2), fontSize = 24.sp)
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(user.displayName, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text("@${user.username} • ${user.role.label}", fontSize = 12.sp, color = Color(0xFF64748B))
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Giới tính: ${user.gender}", fontSize = 14.sp)
                Text("Sinh nhật: ${user.birthday.ifEmpty { "Chưa cập nhật" }}", fontSize = 14.sp)
                if (user.socialLinks.isNotEmpty()) {
                    Text("Liên kết cá nhân:", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    user.socialLinks.forEach { link ->
                        Text(
                            text = "🔗 $link",
                            color = Color(0xFF0284C7),
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.clickable {
                                val url = if (link.startsWith("http")) link else "https://$link"
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                }
                            }
                        )
                    }
                } else {
                    Text("Liên kết: Chưa có", fontSize = 13.sp, color = Color.Gray)
                }
            }
        },
        confirmButton = {
            if (!isSelf) {
                Button(
                    onClick = onStartPrivateChat,
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                ) {
                    Icon(Icons.Default.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Nhắn tin riêng")
                }
            } else {
                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                ) {
                    Text("Đóng")
                }
            }
        },
        dismissButton = {
            if (!isSelf) {
                TextButton(onClick = onDismiss) { Text("Đóng") }
            }
        }
    )
}
