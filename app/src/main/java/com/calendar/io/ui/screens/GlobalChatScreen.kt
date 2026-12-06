package com.calendar.io.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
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
    val messages by storage.observeGlobalChat().collectAsState(initial = emptyList())
    val liveUserDoc by storage.observeCurrentUserDoc(currentUser.id).collectAsState(initial = currentUser)
    val isChatMuted = (liveUserDoc?.isChatBanned == true || currentUser.isChatBanned) && currentUser.role != UserRole.ADMIN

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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF1F5F9))
    ) {
        // Tin nhắn ghim
        if (pinnedMessages.isNotEmpty()) {
            val latestPinned = pinnedMessages.last()
            Surface(
                color = Color(0xFFFEF3C7),
                modifier = Modifier.fillMaxWidth()
            ) {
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

        // Danh sách tin nhắn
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
                    onTogglePin = {
                        scope.launch { storage.togglePinMessageOnline(msg.id, msg.isPinned) }
                    },
                    onDelete = {
                        scope.launch { storage.deleteChatMessageOnline(msg.id) }
                    }
                )
            }
        }

        // Thanh nhập tin nhắn hoặc thông báo bị cấm chat
        Surface(
            color = Color.White,
            shadowElevation = 6.dp
        ) {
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
                    Text(
                        text = "Bạn đã bị Quản trị viên cấm chat!",
                        color = DangerRed,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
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
                        onValueChange = { inputText = it },
                        placeholder = { Text("Nhắn tin vào Chat Tổng...") },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(24.dp),
                        maxLines = 3
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    FilledIconButton(
                        onClick = {
                            val textToSend = inputText
                            if (textToSend.isNotBlank()) {
                                inputText = ""
                                scope.launch {
                                    val res = storage.sendChatMessageOnline(currentUser, textToSend)
                                    res.onFailure { err ->
                                        Toast.makeText(context, err.message ?: "Lỗi gửi tin", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                        },
                        colors = IconButtonDefaults.filledIconColors(containerColor = EmeraldPrimary),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Gửi", tint = Color.White)
                    }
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
        Row(verticalAlignment = Alignment.CenterVertically) {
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
