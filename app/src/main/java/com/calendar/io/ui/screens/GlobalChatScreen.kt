package com.calendar.io.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.calendar.io.data.ReplyQuote
import com.calendar.io.data.UpgradeRepository
import com.calendar.io.data.UpgradedMessage
import com.calendar.io.ui.components.OnlineStatusPill
import com.calendar.io.ui.components.ReplyComposerBar
import com.calendar.io.ui.components.UpgradedMessageItem
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlobalChatScreen(
    currentUserId: String,
    currentUserName: String,
    currentUserAvatar: String = "🙂",
    isAdmin: Boolean = false,
    chatType: String = "public", // "public" | "private" | "group"
    targetId: String = "",
    chatTitle: String = "Phòng chat chung",
    partnerId: String = "",
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    val messages by remember(chatType, targetId) {
        UpgradeRepository.observeUpgradedMessages(chatType = chatType, targetId = targetId)
    }.collectAsState(initial = emptyList<UpgradedMessage>())

    val partnerPresence by remember(partnerId) {
        UpgradeRepository.observeUserPresence(partnerId)
    }.collectAsState(initial = null)

    var inputText by remember { mutableStateOf("") }
    var activeReply by remember { mutableStateOf<ReplyQuote?>(null) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(messages.size, chatType, targetId, currentUserId) {
        if (messages.isNotEmpty()) {
            UpgradeRepository.markMessagesAsSeen(
                chatType = chatType,
                targetId = targetId,
                myUserId = currentUserId,
                messages = messages
            )
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = chatTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        if (chatType == "private" && partnerId.isNotBlank()) {
                            OnlineStatusPill(presence = partnerPresence)
                        }
                    }
                }
            )
        },
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
            ) {
                ReplyComposerBar(
                    replyQuote = activeReply,
                    onCancelReply = { activeReply = null }
                )
                Surface(
                    tonalElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        OutlinedTextField(
                            value = inputText,
                            onValueChange = { inputText = it },
                            placeholder = { Text("Nhập tin nhắn...") },
                            shape = RoundedCornerShape(24.dp),
                            maxLines = 4,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        FilledIconButton(
                            onClick = {
                                val textToSend = inputText.trim()
                                if (textToSend.isNotEmpty()) {
                                    val replySnapshot = activeReply
                                    inputText = ""
                                    activeReply = null
                                    scope.launch {
                                        val res = UpgradeRepository.sendMessageWithReply(
                                            chatType = chatType,
                                            targetId = targetId,
                                            senderId = currentUserId,
                                            senderName = currentUserName.ifBlank { "Người dùng" },
                                            senderAvatar = currentUserAvatar,
                                            content = textToSend,
                                            replyTo = replySnapshot
                                        )
                                        res.onFailure { statusMessage = it.message }
                                    }
                                }
                            },
                            enabled = inputText.isNotBlank()
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Gửi tin nhắn"
                            )
                        }
                    }
                }
            }
        },
        modifier = modifier
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (statusMessage != null) {
                Text(
                    text = statusMessage.orEmpty(),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                )
            }

            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(vertical = 8.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(items = messages, key = { it.id }) { msg ->
                    UpgradedMessageItem(
                        message = msg,
                        isMine = msg.senderId == currentUserId,
                        isAdmin = isAdmin,
                        partnerId = partnerId,
                        onReplyClick = { quote -> activeReply = quote },
                        onRecallClick = { targetMsg ->
                            scope.launch {
                                val res = UpgradeRepository.recallMessage(
                                    chatType = chatType,
                                    targetId = targetId,
                                    messageId = targetMsg.id,
                                    requesterId = currentUserId,
                                    isAdmin = isAdmin
                                )
                                res.onFailure { statusMessage = it.message }
                            }
                        }
                    )
                }
            }
        }
    }
}
