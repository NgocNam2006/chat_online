package com.calendar.io.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calendar.io.data.AppStorage
import com.calendar.io.data.ReplyQuote
import com.calendar.io.data.UpgradeRepository
import com.calendar.io.data.UpgradedMessage
import com.calendar.io.data.UserPresenceInfo
import com.calendar.io.model.ChatGroup
import com.calendar.io.model.ChatMessage
import com.calendar.io.model.GroupMessage
import com.calendar.io.model.PollOption
import com.calendar.io.model.PrivateMessage
import com.calendar.io.model.UserAccount
import com.calendar.io.model.UserRole
import com.calendar.io.ui.components.UserAvatarView
import com.calendar.io.ui.components.encodeUriToPostImageDataUrl
import com.calendar.io.ui.theme.AmberAccent
import com.calendar.io.theme.DangerRed
import com.calendar.io.theme.EmeraldPrimary
import com.calendar.io.theme.IndigoPrimary
import com.calendar.io.util.ChatNotificationHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val QUICK_REACTIONS = listOf("❤️", "😂", "😮", "😢", "👍", "🔥")

@Composable
fun GlobalChatScreen(
    storage: AppStorage,
    notifHelper: ChatNotificationHelper,
    currentUser: UserAccount,
    initialSubTab: Int = 0,
    initialPartnerId: String? = null,
    unreadGlobalCount: Int = 0,
    unreadPrivateMap: Map<String, Int> = emptyMap(),
    onOpenUserProfile: (String) -> Unit = {},
    onSubTabChanged: (Int) -> Unit = {},
    onActivePrivatePartnerChange: (String?) -> Unit = {},
    onReadStateChanged: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var subTab by remember(initialSubTab) { mutableIntStateOf(initialSubTab) }
    var selectedPartner by remember { mutableStateOf<UserAccount?>(null) }
    var selectedGroup by remember { mutableStateOf<ChatGroup?>(null) }
    var showCreateGroupDialog by remember { mutableStateOf(false) }

    val allUsers by storage.observeAllUsers().collectAsState(initial = emptyList())
    val myGroups by storage.observeMyGroups(currentUser.id).collectAsState(initial = emptyList())

    val friendUsers = remember(allUsers, currentUser.friendIds, currentUser.blockedIds, currentUser.role) {
        allUsers.filter { other ->
            other.id != currentUser.id &&
                !currentUser.blockedIds.contains(other.id) &&
                !other.blockedIds.contains(currentUser.id) &&
                (currentUser.friendIds.contains(other.id) || other.role == UserRole.ADMIN || currentUser.role == UserRole.ADMIN)
        }
    }

    LaunchedEffect(initialPartnerId, allUsers) {
        if (!initialPartnerId.isNullOrBlank()) {
            val found = allUsers.find { it.id == initialPartnerId }
            if (found != null) {
                subTab = 1
                selectedPartner = found
                selectedGroup = null
                onSubTabChanged(1)
                onActivePrivatePartnerChange(found.id)
                notifHelper.markPrivateRead(found.id)
                onReadStateChanged()
            }
        }
    }

    LaunchedEffect(subTab, selectedPartner?.id) {
        if (subTab == 1 && selectedPartner != null) {
            onActivePrivatePartnerChange(selectedPartner!!.id)
        } else {
            onActivePrivatePartnerChange(null)
        }
    }

    val totalPrivateUnread = remember(unreadPrivateMap) { unreadPrivateMap.values.sum() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            SubChatTabChip(
                selected = subTab == 0,
                label = "Chat Chung",
                badge = unreadGlobalCount,
                onClick = {
                    subTab = 0
                    selectedPartner = null
                    selectedGroup = null
                    onSubTabChanged(0)
                },
                modifier = Modifier.weight(1f)
            )
            SubChatTabChip(
                selected = subTab == 1,
                label = "Chat Riêng",
                badge = totalPrivateUnread,
                onClick = {
                    subTab = 1
                    selectedGroup = null
                    onSubTabChanged(1)
                },
                modifier = Modifier.weight(1f)
            )
            SubChatTabChip(
                selected = subTab == 2,
                label = "Nhóm (${myGroups.size})",
                badge = 0,
                onClick = {
                    subTab = 2
                    selectedPartner = null
                    onSubTabChanged(2)
                },
                modifier = Modifier.weight(1f)
            )
        }

        when (subTab) {
            0 -> PublicGlobalChatPane(
                storage = storage,
                notifHelper = notifHelper,
                currentUser = currentUser,
                onOpenUserProfile = onOpenUserProfile
            )

            1 -> {
                val partner = selectedPartner
                if (partner == null) {
                    PrivateContactsListPane(
                        friends = friendUsers,
                        unreadMap = unreadPrivateMap,
                        onSelectPartner = { chosen ->
                            selectedPartner = chosen
                            notifHelper.markPrivateRead(chosen.id)
                            onReadStateChanged()
                        },
                        onOpenUserProfile = onOpenUserProfile
                    )
                } else {
                    PrivateRoomChatPane(
                        storage = storage,
                        notifHelper = notifHelper,
                        currentUser = currentUser,
                        partner = partner,
                        onBack = {
                            selectedPartner = null
                            onActivePrivatePartnerChange(null)
                        },
                        onOpenUserProfile = onOpenUserProfile,
                        onReadStateChanged = onReadStateChanged
                    )
                }
            }

            2 -> {
                val activeGroup = myGroups.find { it.id == selectedGroup?.id } ?: selectedGroup
                if (activeGroup == null) {
                    GroupListPane(
                        groups = myGroups,
                        onCreateGroupClick = { showCreateGroupDialog = true },
                        onSelectGroup = { selectedGroup = it }
                    )
                } else {
                    GroupRoomChatPane(
                        storage = storage,
                        currentUser = currentUser,
                        group = activeGroup,
                        allUsers = allUsers,
                        onBack = { selectedGroup = null },
                        onLeaveGroup = {
                            scope.launch {
                                storage.leaveGroupChatOnline(activeGroup, currentUser.id)
                                selectedGroup = null
                                Toast.makeText(context, "Đã rời khỏi nhóm ${activeGroup.name}", Toast.LENGTH_SHORT).show()
                            }
                        },
                        onOpenUserProfile = onOpenUserProfile
                    )
                }
            }
        }
    }

    if (showCreateGroupDialog) {
        CreateGroupDialog(
            friends = friendUsers,
            onDismiss = { showCreateGroupDialog = false },
            onCreate = { name, emoji, memberIds ->
                scope.launch {
                    storage.createGroupChatOnline(currentUser, name, emoji, memberIds)
                        .onSuccess { created ->
                            showCreateGroupDialog = false
                            selectedGroup = created
                            Toast.makeText(context, "Đã tạo nhóm \"${created.name}\"!", Toast.LENGTH_SHORT).show()
                        }
                        .onFailure { err ->
                            Toast.makeText(context, err.message ?: "Lỗi tạo nhóm", Toast.LENGTH_SHORT).show()
                        }
                }
            }
        )
    }
}

@Composable
private fun SubChatTabChip(
    selected: Boolean,
    label: String,
    badge: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (selected) IndigoPrimary else Color.White,
        shadowElevation = if (selected) 3.dp else 1.dp,
        modifier = modifier.clickable { onClick() }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = if (selected) Color.White else Color(0xFF475569),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (badge > 0) {
                Spacer(modifier = Modifier.width(4.dp))
                Surface(color = DangerRed, shape = CircleShape) {
                    Text(
                        text = if (badge > 99) "99+" else badge.toString(),
                        color = Color.White,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                }
            }
        }
    }
}

// ==================== 1. CHAT CHUNG ====================

@Composable
private fun PublicGlobalChatPane(
    storage: AppStorage,
    notifHelper: ChatNotificationHelper,
    currentUser: UserAccount,
    onOpenUserProfile: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val messages by storage.observeGlobalChat().collectAsState(initial = emptyList())
    val upgradedMessages by UpgradeRepository.observeUpgradedMessages(chatType = "public")
        .collectAsState(initial = emptyList())
    val upgradedMap = remember(upgradedMessages) { upgradedMessages.associateBy { it.id } }
    val listState = rememberLazyListState()

    var inputText by remember { mutableStateOf("") }
    var selectedImageData by remember { mutableStateOf("") }
    var activeReply by remember { mutableStateOf<ReplyQuote?>(null) }
    var isSending by remember { mutableStateOf(false) }
    var isGlobalMuted by remember { mutableStateOf(notifHelper.isGlobalMuted()) }
    var reactionTargetMsgId by remember { mutableStateOf<String?>(null) }
    var showPollDialog by remember { mutableStateOf(false) }

    val isAdmin = currentUser.role == UserRole.ADMIN
    val pinnedMessage = remember(messages) { messages.lastOrNull { it.isPinned } }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val encoded = withContext(Dispatchers.IO) {
                    encodeUriToPostImageDataUrl(context, uri)
                }
                if (encoded != null) {
                    selectedImageData = encoded
                } else {
                    Toast.makeText(context, "Không thể đọc ảnh đã chọn", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Phòng trò chuyện cộng đồng (${messages.size})",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFF64748B)
            )
            Surface(
                shape = RoundedCornerShape(50),
                color = if (isGlobalMuted) Color(0xFFFEE2E2) else Color(0xFFECFDF5),
                modifier = Modifier.clickable {
                    isGlobalMuted = !isGlobalMuted
                    notifHelper.setGlobalMuted(isGlobalMuted)
                }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (isGlobalMuted) Icons.Default.NotificationsOff else Icons.Default.NotificationsActive,
                        contentDescription = null,
                        tint = if (isGlobalMuted) DangerRed else EmeraldPrimary,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (isGlobalMuted) "Đang tắt TB" else "Bật TB",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isGlobalMuted) DangerRed else EmeraldPrimary
                    )
                }
            }
        }

        if (pinnedMessage != null) {
            Surface(
                color = Color(0xFFEEF2FF),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.PushPin, contentDescription = null, tint = IndigoPrimary, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Tin nhắn ghim • ${pinnedMessage.senderName}", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = IndigoPrimary)
                        Text(
                            text = when {
                                pinnedMessage.content.isNotEmpty() -> pinnedMessage.content
                                pinnedMessage.pollQuestion.isNotEmpty() -> "📊 Bình chọn: ${pinnedMessage.pollQuestion}"
                                pinnedMessage.imageUrl.isNotEmpty() -> "📷 Hình ảnh"
                                else -> ""
                            },
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (isAdmin) {
                        IconButton(
                            onClick = {
                                scope.launch { storage.togglePinMessageOnline(pinnedMessage.id, true) }
                            },
                            modifier = Modifier.size(26.dp)
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Bỏ ghim", tint = IndigoPrimary, modifier = Modifier.size(14.dp))
                        }
                    }
                }
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(vertical = 4.dp)
        ) {
            items(messages, key = { it.id }) { msg ->
                val extra = upgradedMap[msg.id]
                GlobalMessageBubble(
                    message = msg,
                    replyQuote = extra?.replyTo,
                    isRecalled = extra?.isRecalled == true,
                    currentUserId = currentUser.id,
                    isAdmin = isAdmin,
                    showReactionPicker = reactionTargetMsgId == msg.id,
                    onToggleReactionPicker = {
                        reactionTargetMsgId = if (reactionTargetMsgId == msg.id) null else msg.id
                    },
                    onReplyMessage = {
                        val preview = msg.content.ifBlank {
                            if (msg.imageUrl.isNotEmpty()) "[Hình ảnh]" else "[Bình chọn]"
                        }
                        activeReply = ReplyQuote(
                            messageId = msg.id,
                            senderName = msg.senderName,
                            previewText = preview
                        )
                    },
                    onRecallMessage = {
                        scope.launch {
                            UpgradeRepository.recallMessage(
                                chatType = "public",
                                messageId = msg.id,
                                requesterId = currentUser.id,
                                isAdmin = isAdmin
                            ).onFailure { err ->
                                Toast.makeText(context, err.message ?: "Không thể thu hồi", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    onPickReaction = { emoji ->
                        reactionTargetMsgId = null
                        scope.launch {
                            storage.toggleGlobalReactionOnline(msg.id, emoji, currentUser.id)
                        }
                    },
                    onVotePoll = { optionId ->
                        scope.launch {
                            storage.voteGlobalPollOnline(msg.id, optionId, currentUser.id)
                        }
                    },
                    onOpenUserProfile = onOpenUserProfile,
                    onTogglePin = {
                        scope.launch { storage.togglePinMessageOnline(msg.id, msg.isPinned) }
                    },
                    onDelete = {
                        scope.launch { storage.deleteChatMessageOnline(msg.id) }
                    }
                )
            }
        }

        ActiveReplyBar(
            replyQuote = activeReply,
            onCancel = { activeReply = null }
        )

        ChatComposerBar(
            inputText = inputText,
            onInputTextChange = { inputText = it },
            selectedImageData = selectedImageData,
            onClearImage = { selectedImageData = "" },
            onPickImageClick = { imagePicker.launch("image/*") },
            canCreatePoll = isAdmin,
            onCreatePollClick = {
                if (isAdmin) {
                    showPollDialog = true
                } else {
                    Toast.makeText(
                        context,
                        "Ở Chat Chung chỉ Quản trị viên (Admin) mới được tạo bình chọn!",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            },
            placeholder = if (currentUser.isChatBanned && !isAdmin) "Bạn đang bị cấm chat..." else "Nhập tin nhắn chung...",
            enabled = !currentUser.isChatBanned || isAdmin,
            isSending = isSending,
            onSend = {
                if ((inputText.isBlank() && selectedImageData.isEmpty()) || isSending) return@ChatComposerBar
                val toSend = inputText
                val imgToSend = selectedImageData
                val replyToSend = activeReply
                inputText = ""
                selectedImageData = ""
                activeReply = null
                isSending = true
                scope.launch {
                    if (replyToSend != null && imgToSend.isEmpty()) {
                        UpgradeRepository.sendMessageWithReply(
                            chatType = "public",
                            senderId = currentUser.id,
                            senderName = currentUser.displayName,
                            senderAvatar = currentUser.avatarUrl,
                            content = toSend,
                            imageUrl = "",
                            replyTo = replyToSend
                        ).onFailure { err ->
                            Toast.makeText(context, err.message ?: "Lỗi gửi tin", Toast.LENGTH_SHORT).show()
                        }
                    } else {
                        storage.sendChatMessageOnline(currentUser, toSend, imgToSend)
                            .onFailure { err ->
                                Toast.makeText(context, err.message ?: "Lỗi gửi tin", Toast.LENGTH_SHORT).show()
                            }
                    }
                    isSending = false
                }
            }
        )
    }

    if (showPollDialog && isAdmin) {
        CreatePollDialog(
            title = "Tạo bình chọn Chat Chung",
            onDismiss = { showPollDialog = false },
            onSubmit = { question, options ->
                scope.launch {
                    storage.createGlobalPollOnline(currentUser, question, options)
                        .onSuccess {
                            showPollDialog = false
                            Toast.makeText(context, "Đã tạo bình chọn!", Toast.LENGTH_SHORT).show()
                        }
                        .onFailure { err ->
                            Toast.makeText(context, err.message ?: "Lỗi tạo bình chọn", Toast.LENGTH_SHORT).show()
                        }
                }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GlobalMessageBubble(
    message: ChatMessage,
    replyQuote: ReplyQuote? = null,
    isRecalled: Boolean = false,
    currentUserId: String,
    isAdmin: Boolean,
    showReactionPicker: Boolean,
    onToggleReactionPicker: () -> Unit,
    onReplyMessage: () -> Unit = {},
    onRecallMessage: () -> Unit = {},
    onPickReaction: (String) -> Unit,
    onVotePoll: (String) -> Unit,
    onOpenUserProfile: (String) -> Unit,
    onTogglePin: () -> Unit,
    onDelete: () -> Unit
) {
    val isMine = message.senderId == currentUserId
    val timeStr = remember(message.timestamp) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(message.timestamp))
    }
    var showContextMenu by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Bottom
    ) {
        if (!isMine) {
            Box(modifier = Modifier.clickable { onOpenUserProfile(message.senderId) }) {
                UserAvatarView(avatarData = message.senderAvatar, size = 34.dp, emojiFontSize = 16.sp)
            }
            Spacer(modifier = Modifier.width(8.dp))
        }

        Column(
            horizontalAlignment = if (isMine) Alignment.End else Alignment.Start,
            modifier = Modifier.widthIn(max = 285.dp)
        ) {
            if (!isMine) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable { onOpenUserProfile(message.senderId) }
                ) {
                    Text(
                        text = message.senderName,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF475569)
                    )
                    if (message.senderRole == UserRole.ADMIN) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("ADMIN", fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, color = DangerRed)
                    } else if (message.senderRole == UserRole.COLLABORATOR) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("CTV", fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF0284C7))
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
            }

            if (showReactionPicker) {
                ReactionPickerRow(onSelect = onPickReaction)
                Spacer(modifier = Modifier.height(4.dp))
            }

            Box {
                Surface(
                    color = when {
                        isRecalled -> Color(0xFFE2E8F0)
                        isMine -> IndigoPrimary
                        else -> Color.White
                    },
                    shape = RoundedCornerShape(
                        topStart = 18.dp,
                        topEnd = 18.dp,
                        bottomStart = if (isMine) 18.dp else 4.dp,
                        bottomEnd = if (isMine) 4.dp else 18.dp
                    ),
                    shadowElevation = 1.dp,
                    modifier = Modifier.combinedClickable(
                        onClick = { if (!isRecalled) onToggleReactionPicker() },
                        onLongClick = { if (!isRecalled) showContextMenu = true }
                    )
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                        if (replyQuote != null && !isRecalled) {
                            QuotedPreviewBox(quote = replyQuote, isMine = isMine)
                        }

                        if (!isRecalled && message.pollQuestion.isNotEmpty() && message.pollOptions.isNotEmpty()) {
                            ChatPollCard(
                                question = message.pollQuestion,
                                options = message.pollOptions,
                                currentUserId = currentUserId,
                                isMineBubble = isMine,
                                onVote = onVotePoll
                            )
                        }

                        if (!isRecalled && message.imageUrl.isNotEmpty()) {
                            PostImageView(
                                imageData = message.imageUrl,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 210.dp)
                                    .clip(RoundedCornerShape(12.dp))
                            )
                            if (message.content.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(6.dp))
                            }
                        }

                        if (message.content.isNotEmpty()) {
                            Text(
                                text = message.content,
                                fontStyle = if (isRecalled) FontStyle.Italic else FontStyle.Normal,
                                color = when {
                                    isRecalled -> Color(0xFF475569)
                                    isMine -> Color.White
                                    else -> Color(0xFF0F172A)
                                },
                                fontSize = 14.sp
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(top = 3.dp)
                        ) {
                            Text(
                                text = timeStr,
                                fontSize = 10.sp,
                                color = if (isMine && !isRecalled) Color.White.copy(alpha = 0.75f) else Color(0xFF94A3B8)
                            )
                            if (!isRecalled) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(
                                    Icons.Default.AddReaction,
                                    contentDescription = "Thả cảm xúc",
                                    tint = if (isMine) Color.White.copy(alpha = 0.8f) else Color(0xFF94A3B8),
                                    modifier = Modifier
                                        .size(13.dp)
                                        .clickable { onToggleReactionPicker() }
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(
                                    Icons.Default.Reply,
                                    contentDescription = "Trả lời",
                                    tint = if (isMine) Color.White.copy(alpha = 0.8f) else Color(0xFF94A3B8),
                                    modifier = Modifier
                                        .size(13.dp)
                                        .clickable { onReplyMessage() }
                                )
                            }
                            if (isAdmin) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(
                                    Icons.Default.PushPin,
                                    contentDescription = "Ghim",
                                    tint = if (message.isPinned) AmberAccent else Color(0xFF94A3B8),
                                    modifier = Modifier
                                        .size(13.dp)
                                        .clickable { onTogglePin() }
                                )
                            }
                            if (isAdmin || isMine) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(
                                    Icons.Default.DeleteOutline,
                                    contentDescription = "Xóa",
                                    tint = if (isMine && !isRecalled) Color.White.copy(alpha = 0.8f) else DangerRed,
                                    modifier = Modifier
                                        .size(13.dp)
                                        .clickable { onDelete() }
                                )
                            }
                        }
                    }
                }

                DropdownMenu(
                    expanded = showContextMenu,
                    onDismissRequest = { showContextMenu = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Trả lời tin nhắn") },
                        leadingIcon = { Icon(Icons.Default.Reply, contentDescription = null) },
                        onClick = {
                            showContextMenu = false
                            onReplyMessage()
                        }
                    )
                    if (isMine || isAdmin) {
                        DropdownMenuItem(
                            text = { Text("Thu hồi tin nhắn", color = DangerRed) },
                            leadingIcon = { Icon(Icons.Default.DeleteForever, contentDescription = null, tint = DangerRed) },
                            onClick = {
                                showContextMenu = false
                                onRecallMessage()
                            }
                        )
                    }
                }
            }

            if (message.reactions.isNotEmpty() && !isRecalled) {
                Spacer(modifier = Modifier.height(3.dp))
                ReactionsSummaryRow(
                    reactions = message.reactions,
                    currentUserId = currentUserId,
                    onToggleReaction = onPickReaction
                )
            }
        }
    }
}

// ==================== 2. CHAT RIÊNG ====================

@Composable
private fun PrivateContactsListPane(
    friends: List<UserAccount>,
    unreadMap: Map<String, Int>,
    onSelectPartner: (UserAccount) -> Unit,
    onOpenUserProfile: (String) -> Unit
) {
    var search by remember { mutableStateOf("") }
    val filtered = remember(friends, search) {
        if (search.isBlank()) friends
        else friends.filter {
            it.displayName.contains(search, ignoreCase = true) ||
                it.username.contains(search, ignoreCase = true)
        }
    }

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            placeholder = { Text("Tìm bạn bè để nhắn tin riêng...") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = Color.White,
                unfocusedContainerColor = Color.White
            ),
            modifier = Modifier.fillMaxWidth()
        )

        if (filtered.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "Chưa có bạn bè nào. Hãy kết bạn trên Bảng tin để nhắn tin riêng!",
                    color = Color(0xFF64748B),
                    fontSize = 13.sp
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filtered, key = { it.id }) { friend ->
                    val unread = unreadMap[friend.id] ?: 0
                    val presence by UpgradeRepository.observeUserPresence(friend.id)
                        .collectAsState(initial = UserPresenceInfo(userId = friend.id, displayName = friend.displayName))
                    val onlineNow = presence.isOnlineNow()

                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        elevation = CardDefaults.cardElevation(1.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectPartner(friend) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(modifier = Modifier.clickable { onOpenUserProfile(friend.id) }) {
                                UserAvatarView(avatarData = friend.avatarUrl, size = 44.dp, emojiFontSize = 18.sp)
                                if (onlineNow) {
                                    Box(
                                        modifier = Modifier
                                            .size(11.dp)
                                            .align(Alignment.BottomEnd)
                                            .clip(CircleShape)
                                            .background(Color(0xFF22C55E))
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(friend.displayName, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                Text(
                                    text = if (onlineNow) "Đang hoạt động" else presence.formatStatusText(),
                                    fontSize = 12.sp,
                                    color = if (onlineNow) Color(0xFF16A34A) else Color(0xFF64748B)
                                )
                            }
                            if (unread > 0) {
                                Surface(color = DangerRed, shape = CircleShape) {
                                    Text(
                                        text = unread.toString(),
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            } else {
                                Icon(Icons.Default.ChevronRight, contentDescription = null, tint = Color(0xFF94A3B8))
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PrivateRoomChatPane(
    storage: AppStorage,
    notifHelper: ChatNotificationHelper,
    currentUser: UserAccount,
    partner: UserAccount,
    onBack: () -> Unit,
    onOpenUserProfile: (String) -> Unit,
    onReadStateChanged: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val roomId = remember(currentUser.id, partner.id) {
        storage.buildPrivateRoomId(currentUser.id, partner.id)
    }
    val messages by storage.observePrivateChat(roomId).collectAsState(initial = emptyList())
    val upgradedMessages by UpgradeRepository.observeUpgradedMessages(chatType = "private", targetId = roomId)
        .collectAsState(initial = emptyList())
    val upgradedMap = remember(upgradedMessages) { upgradedMessages.associateBy { it.id } }
    val partnerPresence by UpgradeRepository.observeUserPresence(partner.id)
        .collectAsState(initial = UserPresenceInfo(userId = partner.id, displayName = partner.displayName))
    val listState = rememberLazyListState()

    var inputText by remember { mutableStateOf("") }
    var selectedImageData by remember { mutableStateOf("") }
    var activeReply by remember { mutableStateOf<ReplyQuote?>(null) }
    var isSending by remember { mutableStateOf(false) }
    var isMuted by remember(partner.id) { mutableStateOf(notifHelper.isPrivateMuted(partner.id)) }
    var reactionTargetMsgId by remember { mutableStateOf<String?>(null) }
    var showPollDialog by remember { mutableStateOf(false) }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val encoded = withContext(Dispatchers.IO) {
                    encodeUriToPostImageDataUrl(context, uri)
                }
                if (encoded != null) {
                    selectedImageData = encoded
                } else {
                    Toast.makeText(context, "Không thể đọc ảnh đã chọn", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
            val latestTs = messages.maxOfOrNull { it.timestamp } ?: System.currentTimeMillis()
            notifHelper.markPrivateRead(partner.id, latestTs)
            onReadStateChanged()
        }
    }

    LaunchedEffect(upgradedMessages.size) {
        if (upgradedMessages.isNotEmpty()) {
            UpgradeRepository.markMessagesAsSeen(
                chatType = "private",
                targetId = roomId,
                myUserId = currentUser.id,
                messages = upgradedMessages
            )
        }
    }

    val onlineNow = partnerPresence.isOnlineNow()

    Column(modifier = Modifier.fillMaxSize()) {
        Surface(
            color = Color.White,
            shape = RoundedCornerShape(16.dp),
            shadowElevation = 2.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp)
        ) {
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
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onOpenUserProfile(partner.id) }
                ) {
                    Box {
                        UserAvatarView(avatarData = partner.avatarUrl, size = 36.dp, emojiFontSize = 16.sp)
                        if (onlineNow) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .align(Alignment.BottomEnd)
                                    .clip(CircleShape)
                                    .background(Color(0xFF22C55E))
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(partner.displayName, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text(
                            text = if (onlineNow) "Đang hoạt động" else partnerPresence.formatStatusText(),
                            fontSize = 11.sp,
                            color = if (onlineNow) Color(0xFF16A34A) else Color(0xFF64748B)
                        )
                    }
                }
                IconButton(
                    onClick = {
                        isMuted = !isMuted
                        notifHelper.setPrivateMuted(partner.id, isMuted)
                    }
                ) {
                    Icon(
                        imageVector = if (isMuted) Icons.Default.NotificationsOff else Icons.Default.NotificationsActive,
                        contentDescription = "Tắt/Bật thông báo",
                        tint = if (isMuted) DangerRed else EmeraldPrimary
                    )
                }
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(messages, key = { it.id }) { msg ->
                val isMine = msg.senderId == currentUser.id
                val extra = upgradedMap[msg.id]
                val isRecalled = extra?.isRecalled == true
                val isSeenByPartner = extra?.seenBy?.contains(partner.id) == true
                val timeStr = remember(msg.timestamp) {
                    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(msg.timestamp))
                }
                val showPicker = reactionTargetMsgId == msg.id
                var showContextMenu by remember { mutableStateOf(false) }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start
                ) {
                    Column(
                        horizontalAlignment = if (isMine) Alignment.End else Alignment.Start,
                        modifier = Modifier.widthIn(max = 285.dp)
                    ) {
                        if (showPicker) {
                            ReactionPickerRow(
                                onSelect = { emoji ->
                                    reactionTargetMsgId = null
                                    scope.launch {
                                        storage.togglePrivateReactionOnline(roomId, msg.id, emoji, currentUser.id)
                                    }
                                }
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                        }

                        Box {
                            Surface(
                                color = when {
                                    isRecalled -> Color(0xFFE2E8F0)
                                    isMine -> IndigoPrimary
                                    else -> Color.White
                                },
                                shape = RoundedCornerShape(16.dp),
                                shadowElevation = 1.dp,
                                modifier = Modifier.combinedClickable(
                                    onClick = {
                                        if (!isRecalled) reactionTargetMsgId = if (showPicker) null else msg.id
                                    },
                                    onLongClick = { if (!isRecalled) showContextMenu = true }
                                )
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                    if (extra?.replyTo != null && !isRecalled) {
                                        QuotedPreviewBox(quote = extra.replyTo, isMine = isMine)
                                    }

                                    if (!isRecalled && msg.pollQuestion.isNotEmpty() && msg.pollOptions.isNotEmpty()) {
                                        ChatPollCard(
                                            question = msg.pollQuestion,
                                            options = msg.pollOptions,
                                            currentUserId = currentUser.id,
                                            isMineBubble = isMine,
                                            onVote = { optionId ->
                                                scope.launch {
                                                    storage.votePrivatePollOnline(roomId, msg.id, optionId, currentUser.id)
                                                }
                                            }
                                        )
                                    }

                                    if (!isRecalled && msg.imageUrl.isNotEmpty()) {
                                        PostImageView(
                                            imageData = msg.imageUrl,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(max = 210.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                        )
                                        if (msg.content.isNotEmpty()) {
                                            Spacer(modifier = Modifier.height(6.dp))
                                        }
                                    }

                                    if (msg.content.isNotEmpty()) {
                                        Text(
                                            text = msg.content,
                                            fontStyle = if (isRecalled) FontStyle.Italic else FontStyle.Normal,
                                            color = when {
                                                isRecalled -> Color(0xFF475569)
                                                isMine -> Color.White
                                                else -> Color(0xFF0F172A)
                                            },
                                            fontSize = 14.sp
                                        )
                                    }

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(top = 3.dp)
                                    ) {
                                        Text(
                                            text = timeStr,
                                            fontSize = 10.sp,
                                            color = if (isMine && !isRecalled) Color.White.copy(alpha = 0.75f) else Color(0xFF94A3B8)
                                        )
                                        if (!isRecalled) {
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Icon(
                                                Icons.Default.AddReaction,
                                                contentDescription = "Thả cảm xúc",
                                                tint = if (isMine) Color.White.copy(alpha = 0.8f) else Color(0xFF94A3B8),
                                                modifier = Modifier
                                                    .size(13.dp)
                                                    .clickable {
                                                        reactionTargetMsgId = if (showPicker) null else msg.id
                                                    }
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Icon(
                                                Icons.Default.Reply,
                                                contentDescription = "Trả lời",
                                                tint = if (isMine) Color.White.copy(alpha = 0.8f) else Color(0xFF94A3B8),
                                                modifier = Modifier
                                                    .size(13.dp)
                                                    .clickable {
                                                        activeReply = ReplyQuote(
                                                            messageId = msg.id,
                                                            senderName = msg.senderName,
                                                            previewText = msg.content.ifBlank { "[Hình ảnh]" }
                                                        )
                                                    }
                                            )
                                        }
                                    }
                                }
                            }

                            DropdownMenu(
                                expanded = showContextMenu,
                                onDismissRequest = { showContextMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Trả lời tin nhắn") },
                                    leadingIcon = { Icon(Icons.Default.Reply, contentDescription = null) },
                                    onClick = {
                                        showContextMenu = false
                                        activeReply = ReplyQuote(
                                            messageId = msg.id,
                                            senderName = msg.senderName,
                                            previewText = msg.content.ifBlank { "[Hình ảnh]" }
                                        )
                                    }
                                )
                                if (isMine) {
                                    DropdownMenuItem(
                                        text = { Text("Thu hồi tin nhắn", color = DangerRed) },
                                        leadingIcon = { Icon(Icons.Default.DeleteForever, contentDescription = null, tint = DangerRed) },
                                        onClick = {
                                            showContextMenu = false
                                            scope.launch {
                                                UpgradeRepository.recallMessage(
                                                    chatType = "private",
                                                    targetId = roomId,
                                                    messageId = msg.id,
                                                    requesterId = currentUser.id
                                                )
                                            }
                                        }
                                    )
                                }
                            }
                        }

                        if (isMine && !isRecalled) {
                            Text(
                                text = if (isSeenByPartner) "Đã xem" else "Đã gửi",
                                fontSize = 10.sp,
                                color = if (isSeenByPartner) IndigoPrimary else Color(0xFF94A3B8),
                                modifier = Modifier.padding(top = 2.dp, end = 4.dp)
                            )
                        }

                        if (msg.reactions.isNotEmpty() && !isRecalled) {
                            Spacer(modifier = Modifier.height(3.dp))
                            ReactionsSummaryRow(
                                reactions = msg.reactions,
                                currentUserId = currentUser.id,
                                onToggleReaction = { emoji ->
                                    scope.launch {
                                        storage.togglePrivateReactionOnline(roomId, msg.id, emoji, currentUser.id)
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }

        ActiveReplyBar(
            replyQuote = activeReply,
            onCancel = { activeReply = null }
        )

        ChatComposerBar(
            inputText = inputText,
            onInputTextChange = { inputText = it },
            selectedImageData = selectedImageData,
            onClearImage = { selectedImageData = "" },
            onPickImageClick = { imagePicker.launch("image/*") },
            canCreatePoll = true,
            onCreatePollClick = { showPollDialog = true },
            placeholder = "Nhắn riêng cho ${partner.displayName}...",
            enabled = true,
            isSending = isSending,
            onSend = {
                if ((inputText.isBlank() && selectedImageData.isEmpty()) || isSending) return@ChatComposerBar
                val toSend = inputText
                val imgToSend = selectedImageData
                val replyToSend = activeReply
                inputText = ""
                selectedImageData = ""
                activeReply = null
                isSending = true
                scope.launch {
                    if (replyToSend != null && imgToSend.isEmpty()) {
                        UpgradeRepository.sendMessageWithReply(
                            chatType = "private",
                            targetId = roomId,
                            senderId = currentUser.id,
                            senderName = currentUser.displayName,
                            senderAvatar = currentUser.avatarUrl,
                            content = toSend,
                            imageUrl = "",
                            replyTo = replyToSend
                        ).onFailure { err ->
                            Toast.makeText(context, err.message ?: "Lỗi gửi tin nhắn", Toast.LENGTH_SHORT).show()
                        }
                    } else {
                        storage.sendPrivateMessageOnline(currentUser, partner, toSend, imgToSend)
                            .onFailure { err ->
                                Toast.makeText(context, err.message ?: "Lỗi gửi tin nhắn", Toast.LENGTH_SHORT).show()
                            }
                    }
                    isSending = false
                }
            }
        )
    }

    if (showPollDialog) {
        CreatePollDialog(
            title = "Tạo bình chọn với ${partner.displayName}",
            onDismiss = { showPollDialog = false },
            onSubmit = { question, options ->
                scope.launch {
                    storage.createPrivatePollOnline(currentUser, partner, question, options)
                        .onSuccess {
                            showPollDialog = false
                            Toast.makeText(context, "Đã gửi bình chọn!", Toast.LENGTH_SHORT).show()
                        }
                        .onFailure { err ->
                            Toast.makeText(context, err.message ?: "Lỗi tạo bình chọn", Toast.LENGTH_SHORT).show()
                        }
                }
            }
        )
    }
}

// ==================== 3. NHÓM CHAT (GROUP CHAT) ====================

@Composable
private fun GroupListPane(
    groups: List<ChatGroup>,
    onCreateGroupClick: () -> Unit,
    onSelectGroup: (ChatGroup) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Button(
            onClick = onCreateGroupClick,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
        ) {
            Icon(Icons.Default.GroupAdd, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Tạo nhóm chat mới", fontWeight = FontWeight.Bold)
        }

        if (groups.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "Bạn chưa tham gia nhóm chat nào. Bấm \"Tạo nhóm chat mới\" phía trên!",
                    color = Color(0xFF64748B),
                    fontSize = 13.sp
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(groups, key = { it.id }) { group ->
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        elevation = CardDefaults.cardElevation(2.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectGroup(group) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = IndigoPrimary.copy(alpha = 0.14f),
                                modifier = Modifier.size(46.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(group.avatarEmoji, fontSize = 22.sp)
                                }
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = group.name,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "(${group.memberIds.size} TV)",
                                        fontSize = 11.sp,
                                        color = IndigoPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(
                                    text = group.lastMessage.ifBlank { "Chưa có tin nhắn" },
                                    fontSize = 12.sp,
                                    color = Color(0xFF64748B),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = Color(0xFF94A3B8))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GroupRoomChatPane(
    storage: AppStorage,
    currentUser: UserAccount,
    group: ChatGroup,
    allUsers: List<UserAccount>,
    onBack: () -> Unit,
    onLeaveGroup: () -> Unit,
    onOpenUserProfile: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val messages by storage.observeGroupMessages(group.id).collectAsState(initial = emptyList())
    val upgradedMessages by UpgradeRepository.observeUpgradedMessages(chatType = "group", targetId = group.id)
        .collectAsState(initial = emptyList())
    val upgradedMap = remember(upgradedMessages) { upgradedMessages.associateBy { it.id } }
    val listState = rememberLazyListState()

    var inputText by remember { mutableStateOf("") }
    var selectedImageData by remember { mutableStateOf("") }
    var activeReply by remember { mutableStateOf<ReplyQuote?>(null) }
    var isSending by remember { mutableStateOf(false) }
    var showMembersDialog by remember { mutableStateOf(false) }
    var showPollDialog by remember { mutableStateOf(false) }
    var reactionTargetMsgId by remember { mutableStateOf<String?>(null) }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val encoded = withContext(Dispatchers.IO) {
                    encodeUriToPostImageDataUrl(context, uri)
                }
                if (encoded != null) {
                    selectedImageData = encoded
                } else {
                    Toast.makeText(context, "Không thể đọc ảnh đã chọn", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    LaunchedEffect(upgradedMessages.size) {
        if (upgradedMessages.isNotEmpty()) {
            UpgradeRepository.markMessagesAsSeen(
                chatType = "group",
                targetId = group.id,
                myUserId = currentUser.id,
                messages = upgradedMessages
            )
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Surface(
            color = Color.White,
            shape = RoundedCornerShape(16.dp),
            shadowElevation = 2.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Quay lại")
                }
                Text(group.avatarEmoji, fontSize = 22.sp)
                Spacer(modifier = Modifier.width(8.dp))
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { showMembersDialog = true }
                ) {
                    Text(group.name, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${group.memberIds.size} thành viên • Bấm để xem", fontSize = 11.sp, color = Color(0xFF64748B))
                }
                IconButton(onClick = onLeaveGroup) {
                    Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = "Rời nhóm", tint = DangerRed)
                }
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(messages, key = { it.id }) { msg: GroupMessage ->
                val isMine = msg.senderId == currentUser.id
                val extra = upgradedMap[msg.id]
                val isRecalled = extra?.isRecalled == true
                val timeStr = remember(msg.timestamp) {
                    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(msg.timestamp))
                }
                val showPicker = reactionTargetMsgId == msg.id
                var showContextMenu by remember { mutableStateOf(false) }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start,
                    verticalAlignment = Alignment.Bottom
                ) {
                    if (!isMine) {
                        Box(modifier = Modifier.clickable { onOpenUserProfile(msg.senderId) }) {
                            UserAvatarView(avatarData = msg.senderAvatar, size = 32.dp, emojiFontSize = 15.sp)
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Column(
                        horizontalAlignment = if (isMine) Alignment.End else Alignment.Start,
                        modifier = Modifier.widthIn(max = 285.dp)
                    ) {
                        if (!isMine) {
                            Text(
                                text = msg.senderName,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF475569),
                                modifier = Modifier.clickable { onOpenUserProfile(msg.senderId) }
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                        }

                        if (showPicker) {
                            ReactionPickerRow(
                                onSelect = { emoji ->
                                    reactionTargetMsgId = null
                                    scope.launch {
                                        storage.toggleGroupReactionOnline(group.id, msg.id, emoji, currentUser.id)
                                    }
                                }
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                        }

                        Box {
                            Surface(
                                color = when {
                                    isRecalled -> Color(0xFFE2E8F0)
                                    isMine -> IndigoPrimary
                                    else -> Color.White
                                },
                                shape = RoundedCornerShape(16.dp),
                                shadowElevation = 1.dp,
                                modifier = Modifier.combinedClickable(
                                    onClick = {
                                        if (!isRecalled) reactionTargetMsgId = if (showPicker) null else msg.id
                                    },
                                    onLongClick = { if (!isRecalled) showContextMenu = true }
                                )
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                    if (extra?.replyTo != null && !isRecalled) {
                                        QuotedPreviewBox(quote = extra.replyTo, isMine = isMine)
                                    }

                                    if (!isRecalled && msg.pollQuestion.isNotEmpty() && msg.pollOptions.isNotEmpty()) {
                                        ChatPollCard(
                                            question = msg.pollQuestion,
                                            options = msg.pollOptions,
                                            currentUserId = currentUser.id,
                                            isMineBubble = isMine,
                                            onVote = { optionId ->
                                                scope.launch {
                                                    storage.voteGroupPollOnline(group.id, msg.id, optionId, currentUser.id)
                                                }
                                            }
                                        )
                                    }

                                    if (!isRecalled && msg.imageUrl.isNotEmpty()) {
                                        PostImageView(
                                            imageData = msg.imageUrl,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(max = 210.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                        )
                                        if (msg.content.isNotEmpty()) {
                                            Spacer(modifier = Modifier.height(6.dp))
                                        }
                                    }

                                    if (msg.content.isNotEmpty()) {
                                        Text(
                                            text = msg.content,
                                            fontStyle = if (isRecalled) FontStyle.Italic else FontStyle.Normal,
                                            color = when {
                                                isRecalled -> Color(0xFF475569)
                                                isMine -> Color.White
                                                else -> Color(0xFF0F172A)
                                            },
                                            fontSize = 14.sp
                                        )
                                    }

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(top = 3.dp)
                                    ) {
                                        Text(
                                            text = timeStr,
                                            fontSize = 10.sp,
                                            color = if (isMine && !isRecalled) Color.White.copy(alpha = 0.75f) else Color(0xFF94A3B8)
                                        )
                                        if (!isRecalled) {
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Icon(
                                                Icons.Default.AddReaction,
                                                contentDescription = "Thả cảm xúc",
                                                tint = if (isMine) Color.White.copy(alpha = 0.8f) else Color(0xFF94A3B8),
                                                modifier = Modifier
                                                    .size(13.dp)
                                                    .clickable {
                                                        reactionTargetMsgId = if (showPicker) null else msg.id
                                                    }
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Icon(
                                                Icons.Default.Reply,
                                                contentDescription = "Trả lời",
                                                tint = if (isMine) Color.White.copy(alpha = 0.8f) else Color(0xFF94A3B8),
                                                modifier = Modifier
                                                    .size(13.dp)
                                                    .clickable {
                                                        activeReply = ReplyQuote(
                                                            messageId = msg.id,
                                                            senderName = msg.senderName,
                                                            previewText = msg.content.ifBlank { "[Hình ảnh]" }
                                                        )
                                                    }
                                            )
                                        }
                                    }
                                }
                            }

                            DropdownMenu(
                                expanded = showContextMenu,
                                onDismissRequest = { showContextMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Trả lời tin nhắn") },
                                    leadingIcon = { Icon(Icons.Default.Reply, contentDescription = null) },
                                    onClick = {
                                        showContextMenu = false
                                        activeReply = ReplyQuote(
                                            messageId = msg.id,
                                            senderName = msg.senderName,
                                            previewText = msg.content.ifBlank { "[Hình ảnh]" }
                                        )
                                    }
                                )
                                if (isMine || currentUser.role == UserRole.ADMIN) {
                                    DropdownMenuItem(
                                        text = { Text("Thu hồi tin nhắn", color = DangerRed) },
                                        leadingIcon = { Icon(Icons.Default.DeleteForever, contentDescription = null, tint = DangerRed) },
                                        onClick = {
                                            showContextMenu = false
                                            scope.launch {
                                                UpgradeRepository.recallMessage(
                                                    chatType = "group",
                                                    targetId = group.id,
                                                    messageId = msg.id,
                                                    requesterId = currentUser.id,
                                                    isAdmin = currentUser.role == UserRole.ADMIN
                                                )
                                            }
                                        }
                                    )
                                }
                            }
                        }

                        if (msg.reactions.isNotEmpty() && !isRecalled) {
                            Spacer(modifier = Modifier.height(3.dp))
                            ReactionsSummaryRow(
                                reactions = msg.reactions,
                                currentUserId = currentUser.id,
                                onToggleReaction = { emoji ->
                                    scope.launch {
                                        storage.toggleGroupReactionOnline(group.id, msg.id, emoji, currentUser.id)
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }

        ActiveReplyBar(
            replyQuote = activeReply,
            onCancel = { activeReply = null }
        )

        ChatComposerBar(
            inputText = inputText,
            onInputTextChange = { inputText = it },
            selectedImageData = selectedImageData,
            onClearImage = { selectedImageData = "" },
            onPickImageClick = { imagePicker.launch("image/*") },
            canCreatePoll = true,
            onCreatePollClick = { showPollDialog = true },
            placeholder = "Nhắn tin vào nhóm ${group.name}...",
            enabled = true,
            isSending = isSending,
            onSend = {
                if ((inputText.isBlank() && selectedImageData.isEmpty()) || isSending) return@ChatComposerBar
                val toSend = inputText
                val imgToSend = selectedImageData
                val replyToSend = activeReply
                inputText = ""
                selectedImageData = ""
                activeReply = null
                isSending = true
                scope.launch {
                    if (replyToSend != null && imgToSend.isEmpty()) {
                        UpgradeRepository.sendMessageWithReply(
                            chatType = "group",
                            targetId = group.id,
                            senderId = currentUser.id,
                            senderName = currentUser.displayName,
                            senderAvatar = currentUser.avatarUrl,
                            content = toSend,
                            imageUrl = "",
                            replyTo = replyToSend
                        ).onFailure { err ->
                            Toast.makeText(context, err.message ?: "Lỗi gửi tin nhắn nhóm", Toast.LENGTH_SHORT).show()
                        }
                    } else {
                        storage.sendGroupMessageOnline(group.id, currentUser, toSend, imgToSend)
                            .onFailure { err ->
                                Toast.makeText(context, err.message ?: "Lỗi gửi tin nhắn nhóm", Toast.LENGTH_SHORT).show()
                            }
                    }
                    isSending = false
                }
            }
        )
    }

    if (showPollDialog) {
        CreatePollDialog(
            title = "Tạo bình chọn trong ${group.name}",
            onDismiss = { showPollDialog = false },
            onSubmit = { question, options ->
                scope.launch {
                    storage.createGroupPollOnline(group.id, currentUser, question, options)
                        .onSuccess {
                            showPollDialog = false
                            Toast.makeText(context, "Đã tạo bình chọn nhóm!", Toast.LENGTH_SHORT).show()
                        }
                        .onFailure { err ->
                            Toast.makeText(context, err.message ?: "Lỗi tạo bình chọn", Toast.LENGTH_SHORT).show()
                        }
                }
            }
        )
    }

    if (showMembersDialog) {
        val groupMembers = remember(allUsers, group.memberIds) {
            allUsers.filter { group.memberIds.contains(it.id) }
        }
        AlertDialog(
            onDismissRequest = { showMembersDialog = false },
            title = { Text("Thành viên nhóm (${groupMembers.size})", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    groupMembers.forEach { member ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showMembersDialog = false
                                    onOpenUserProfile(member.id)
                                }
                        ) {
                            UserAvatarView(avatarData = member.avatarUrl, size = 34.dp, emojiFontSize = 15.sp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(member.displayName, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Text("@${member.username}", fontSize = 11.sp, color = Color(0xFF64748B))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showMembersDialog = false }) { Text("Đóng") }
            }
        )
    }
}

// ==================== THÀNH PHẦN DÙNG CHUNG: REPLY, COMPOSER, REACTION, POLL ====================

@Composable
private fun ActiveReplyBar(
    replyQuote: ReplyQuote?,
    onCancel: () -> Unit
) {
    if (replyQuote == null) return
    Surface(
        color = Color(0xFFEEF2FF),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 4.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(28.dp)
                    .background(IndigoPrimary, RoundedCornerShape(2.dp))
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Trả lời ${replyQuote.senderName}",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = IndigoPrimary
                )
                Text(
                    text = replyQuote.previewText,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = Color(0xFF334155)
                )
            }
            IconButton(onClick = onCancel, modifier = Modifier.size(24.dp)) {
                Icon(Icons.Default.Close, contentDescription = "Hủy trả lời", modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun QuotedPreviewBox(
    quote: ReplyQuote,
    isMine: Boolean
) {
    val bg = if (isMine) Color.White.copy(alpha = 0.18f) else Color(0xFFF1F5F9)
    val accent = if (isMine) Color.White else IndigoPrimary
    val bodyColor = if (isMine) Color.White.copy(alpha = 0.9f) else Color(0xFF475569)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 6.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .padding(horizontal = 8.dp, vertical = 5.dp)
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(26.dp)
                .background(accent, RoundedCornerShape(2.dp))
        )
        Spacer(modifier = Modifier.width(6.dp))
        Column {
            Text(quote.senderName, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = accent)
            Text(quote.previewText, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = bodyColor)
        }
    }
}

@Composable
private fun ChatComposerBar(
    inputText: String,
    onInputTextChange: (String) -> Unit,
    selectedImageData: String,
    onClearImage: () -> Unit,
    onPickImageClick: () -> Unit,
    canCreatePoll: Boolean,
    onCreatePollClick: () -> Unit,
    placeholder: String,
    enabled: Boolean,
    isSending: Boolean,
    onSend: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
    ) {
        if (selectedImageData.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .padding(bottom = 6.dp)
                    .size(86.dp)
            ) {
                PostImageView(
                    imageData = selectedImageData,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(12.dp))
                )
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.7f),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .size(22.dp)
                        .clickable { onClearImage() }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "Gỡ ảnh",
                            tint = Color.White,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onPickImageClick,
                enabled = enabled && !isSending,
                modifier = Modifier.size(38.dp)
            ) {
                Icon(
                    Icons.Default.Image,
                    contentDescription = "Gửi ảnh",
                    tint = if (enabled) IndigoPrimary else Color(0xFF94A3B8)
                )
            }

            if (canCreatePoll) {
                IconButton(
                    onClick = onCreatePollClick,
                    enabled = enabled && !isSending,
                    modifier = Modifier.size(38.dp)
                ) {
                    Icon(
                        Icons.Default.Poll,
                        contentDescription = "Tạo bình chọn",
                        tint = if (enabled) EmeraldPrimary else Color(0xFF94A3B8)
                    )
                }
            }

            OutlinedTextField(
                value = inputText,
                onValueChange = onInputTextChange,
                placeholder = { Text(placeholder, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                enabled = enabled,
                singleLine = true,
                shape = RoundedCornerShape(24.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = Color.White,
                    unfocusedContainerColor = Color.White
                ),
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(6.dp))
            FilledIconButton(
                onClick = onSend,
                enabled = enabled && !isSending,
                colors = IconButtonDefaults.filledIconButtonColors(containerColor = IndigoPrimary),
                modifier = Modifier.size(46.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Gửi", tint = Color.White)
            }
        }
    }
}

@Composable
private fun ReactionPickerRow(
    onSelect: (String) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = Color.White,
        shadowElevation = 4.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            QUICK_REACTIONS.forEach { emoji ->
                Text(
                    text = emoji,
                    fontSize = 18.sp,
                    modifier = Modifier
                        .clickable { onSelect(emoji) }
                        .padding(horizontal = 2.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReactionsSummaryRow(
    reactions: Map<String, List<String>>,
    currentUserId: String,
    onToggleReaction: (String) -> Unit
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        reactions.forEach { (emoji, userIds) ->
            if (userIds.isNotEmpty()) {
                val reactedByMe = userIds.contains(currentUserId)
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (reactedByMe) IndigoPrimary.copy(alpha = 0.16f) else Color.White,
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (reactedByMe) IndigoPrimary else Color(0xFFE2E8F0)
                    ),
                    shadowElevation = 1.dp,
                    modifier = Modifier.clickable { onToggleReaction(emoji) }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(text = emoji, fontSize = 12.sp)
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = userIds.size.toString(),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (reactedByMe) IndigoPrimary else Color(0xFF475569)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatPollCard(
    question: String,
    options: List<PollOption>,
    currentUserId: String,
    isMineBubble: Boolean,
    onVote: (String) -> Unit
) {
    val totalVotes = remember(options) { options.sumOf { it.voterIds.size } }
    val titleColor = if (isMineBubble) Color.White else Color(0xFF0F172A)
    val subColor = if (isMineBubble) Color.White.copy(alpha = 0.8f) else Color(0xFF64748B)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Default.Poll,
                contentDescription = null,
                tint = if (isMineBubble) Color.White else IndigoPrimary,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "BÌNH CHỌN",
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold,
                color = subColor
            )
        }

        Text(
            text = question,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            color = titleColor
        )

        options.forEach { opt ->
            val isVoted = opt.voterIds.contains(currentUserId)
            val percent = if (totalVotes > 0) (opt.voterIds.size * 100) / totalVotes else 0
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = when {
                    isMineBubble && isVoted -> Color.White.copy(alpha = 0.28f)
                    isMineBubble -> Color.White.copy(alpha = 0.14f)
                    isVoted -> IndigoPrimary.copy(alpha = 0.14f)
                    else -> Color(0xFFF1F5F9)
                },
                border = if (isVoted) BorderStroke(
                    1.2.dp,
                    if (isMineBubble) Color.White else IndigoPrimary
                ) else null,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onVote(opt.id) }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = if (isVoted) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                            contentDescription = null,
                            tint = if (isMineBubble) Color.White else if (isVoted) IndigoPrimary else Color(0xFF64748B),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = opt.text,
                            fontSize = 13.sp,
                            fontWeight = if (isVoted) FontWeight.Bold else FontWeight.Normal,
                            color = titleColor
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "${opt.voterIds.size} ($percent%)",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = subColor
                    )
                }
            }
        }

        Text(
            text = "Tổng cộng $totalVotes lượt bình chọn • Bấm vào mục để chọn",
            fontSize = 10.sp,
            color = subColor
        )
    }
}

@Composable
private fun CreatePollDialog(
    title: String,
    onDismiss: () -> Unit,
    onSubmit: (String, List<String>) -> Unit
) {
    var question by remember { mutableStateOf("") }
    var options by remember { mutableStateOf(listOf("", "")) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = question,
                    onValueChange = { question = it },
                    label = { Text("Câu hỏi bình chọn") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                options.forEachIndexed { idx, optVal ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        OutlinedTextField(
                            value = optVal,
                            onValueChange = { newText ->
                                options = options.toMutableList().also { it[idx] = newText }
                            },
                            label = { Text("Lựa chọn ${idx + 1}") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        if (options.size > 2) {
                            IconButton(
                                onClick = {
                                    options = options.toMutableList().also { it.removeAt(idx) }
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Xóa", tint = DangerRed)
                            }
                        }
                    }
                }

                if (options.size < 6) {
                    TextButton(
                        onClick = { options = options + "" }
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Thêm lựa chọn", fontWeight = FontWeight.Bold)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(question, options) },
                colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary)
            ) {
                Text("Đăng bình chọn", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Hủy") }
        }
    )
}

@Composable
private fun CreateGroupDialog(
    friends: List<UserAccount>,
    onDismiss: () -> Unit,
    onCreate: (String, String, List<String>) -> Unit
) {
    var groupName by remember { mutableStateOf("") }
    var selectedEmoji by remember { mutableStateOf("👥") }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    val emojis = listOf("👥", "🔥", "🎮", "📚", "💼", "🎉")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tạo nhóm chat mới", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = groupName,
                    onValueChange = { groupName = it },
                    label = { Text("Tên nhóm chat") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    emojis.forEach { emo ->
                        Surface(
                            shape = CircleShape,
                            color = if (selectedEmoji == emo) IndigoPrimary.copy(alpha = 0.18f) else Color(0xFFF1F5F9),
                            modifier = Modifier
                                .size(34.dp)
                                .clickable { selectedEmoji = emo }
                        ) {
                            Box(contentAlignment = Alignment.Center) { Text(emo, fontSize = 16.sp) }
                        }
                    }
                }
                Text("Chọn thành viên tham gia:", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                if (friends.isEmpty()) {
                    Text("Bạn chưa có bạn bè nào để thêm vào nhóm.", fontSize = 12.sp, color = Color(0xFF64748B))
                } else {
                    friends.forEach { friend ->
                        val checked = selectedIds.contains(friend.id)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedIds = if (checked) selectedIds - friend.id else selectedIds + friend.id
                                }
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { isChecked ->
                                    selectedIds = if (isChecked) selectedIds + friend.id else selectedIds - friend.id
                                }
                            )
                            Text(friend.displayName, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(groupName, selectedEmoji, selectedIds.toList()) },
                colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary)
            ) {
                Text("Tạo nhóm", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Hủy") }
        }
    )
}
