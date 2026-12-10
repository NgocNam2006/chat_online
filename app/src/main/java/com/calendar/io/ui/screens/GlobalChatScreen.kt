package com.calendar.io.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calendar.io.data.AppStorage
import com.calendar.io.data.CallSessionItem
import com.calendar.io.data.EditedMessageOverlay
import com.calendar.io.data.ReplyQuote
import com.calendar.io.data.RoomPinnedMessage
import com.calendar.io.data.SocialRepository
import com.calendar.io.data.UpgradeRepository
import com.calendar.io.data.UserPresenceInfo
import com.calendar.io.data.UserSocialMeta
import com.calendar.io.data.V7FeaturesRepository
import com.calendar.io.data.VoiceMessageItem
import kotlinx.coroutines.CoroutineScope
import com.calendar.io.model.ChatGroup
import com.calendar.io.model.ChatMessage
import com.calendar.io.model.GroupMessage
import com.calendar.io.model.PollOption
import com.calendar.io.model.PrivateMessage
import com.calendar.io.model.UserAccount
import com.calendar.io.model.UserRole
import com.calendar.io.ui.components.Base64ImageView
import com.calendar.io.ui.components.ChatImageEditorDialog
import com.calendar.io.ui.components.EditChatMessageDialog
import com.calendar.io.ui.components.ForwardMessageDialog
import com.calendar.io.ui.components.ManageChatGroupDialog
import com.calendar.io.ui.components.MessengerChatImageViewerDialog
import com.calendar.io.ui.components.OnlineStatusPill
import com.calendar.io.ui.components.ReplyComposerBar
import com.calendar.io.ui.components.StickerPickerRow
import com.calendar.io.ui.components.TypingIndicatorBanner
import com.calendar.io.ui.components.UserAvatarView
import com.calendar.io.ui.components.VerifiedBadgeIcon
import com.calendar.io.ui.components.VoiceMessagePlayerChip
import com.calendar.io.ui.components.VoiceRecorderIconButton
import com.calendar.io.ui.components.decodeChatImageToBitmap
import com.calendar.io.ui.components.encodeUriToPostImageDataUrl
import com.calendar.io.ui.theme.AmberAccent
import com.calendar.io.ui.theme.DangerRed
import com.calendar.io.ui.theme.EmeraldPrimary
import com.calendar.io.ui.theme.IndigoPrimary
import com.calendar.io.util.ChatNotificationHelper
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val QUICK_REACTIONS = listOf("❤️", "😂", "😮", "😢", "👍", "🔥")

private data class ChatImageViewerTarget(
    val messageId: String,
    val senderName: String,
    val imageUrl: String
)

private sealed interface ChatTimelineEntry {
    val sortTime: Long
    val itemKey: String

    data class PublicItem(val msg: ChatMessage) : ChatTimelineEntry {
        override val sortTime: Long get() = msg.timestamp
        override val itemKey: String get() = "pub_${msg.id}"
    }

    data class PrivateItem(val msg: PrivateMessage) : ChatTimelineEntry {
        override val sortTime: Long get() = msg.timestamp
        override val itemKey: String get() = "prv_${msg.id}"
    }

    data class GroupItem(val msg: GroupMessage) : ChatTimelineEntry {
        override val sortTime: Long get() = msg.timestamp
        override val itemKey: String get() = "grp_${msg.id}"
    }

    data class VoiceItem(val voice: VoiceMessageItem) : ChatTimelineEntry {
        override val sortTime: Long get() = voice.timestamp
        override val itemKey: String get() = "voice_${voice.id}"
    }
}

@Composable
private fun rememberRecalledMessageIds(): Set<String> {
    var recalledIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    DisposableEffect(Unit) {
        val reg = FirebaseFirestore.getInstance()
            .collection("recalled_messages")
            .addSnapshotListener { snap, _ ->
                if (snap != null) {
                    recalledIds = snap.documents
                        .filter { it.getBoolean("recalled") == true }
                        .map { it.id }
                        .toSet()
                }
            }
        onDispose { reg.remove() }
    }
    return recalledIds
}

private suspend fun markMessageRecalledInCloud(messageId: String, requesterId: String) {
    if (messageId.isBlank()) return
    runCatching {
        FirebaseFirestore.getInstance()
            .collection("recalled_messages")
            .document(messageId)
            .set(
                mapOf(
                    "recalled" to true,
                    "recalledBy" to requesterId,
                    "recalledAt" to System.currentTimeMillis()
                ),
                SetOptions.merge()
            )
            .await()
    }
}

private fun buildMessageWithReplyHeader(reply: ReplyQuote?, rawText: String): String {
    val cleanBody = rawText.trim()
    if (reply == null) return cleanBody
    val preview = reply.previewText.replace("\n", " ").trim().take(80)
    return "↪ Trả lời ${reply.senderName}: \"$preview\"\n$cleanBody"
}

@Composable
private fun FormattedMessageContent(
    content: String,
    isMine: Boolean
) {
    val lines = remember(content) { content.split("\n", limit = 2) }
    val firstLine = lines.firstOrNull().orEmpty()
    val hasReplyHeader = firstLine.startsWith("↪ Trả lời ") && lines.size >= 2

    if (hasReplyHeader) {
        val header = firstLine.removePrefix("↪ ")
        val body = lines[1]
        Surface(
            color = if (isMine) Color.White.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 5.dp)
        ) {
            Row(modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .height(24.dp)
                        .background(
                            color = if (isMine) Color.White else IndigoPrimary,
                            shape = RoundedCornerShape(2.dp)
                        )
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = header,
                    fontSize = 11.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    color = if (isMine) Color.White.copy(alpha = 0.9f) else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (body.isNotBlank()) {
            Text(
                text = body,
                color = if (isMine) Color.White else MaterialTheme.colorScheme.onSurface,
                fontSize = 14.sp
            )
        }
    } else if (content.isNotEmpty()) {
        Text(
            text = content,
            color = if (isMine) Color.White else MaterialTheme.colorScheme.onSurface,
            fontSize = 14.sp
        )
    }
}

@Composable
private fun VoiceTimelineRow(
    voice: VoiceMessageItem,
    currentUserId: String,
    isVerifiedSender: Boolean,
    showSenderName: Boolean,
    onOpenUserProfile: (String) -> Unit
) {
    val isMine = voice.senderId == currentUserId
    val timeStr = remember(voice.timestamp) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(voice.timestamp))
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start
    ) {
        Column(
            horizontalAlignment = if (isMine) Alignment.End else Alignment.Start,
            modifier = Modifier.widthIn(max = 260.dp)
        ) {
            if (!isMine && showSenderName) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clickable { onOpenUserProfile(voice.senderId) }
                        .padding(bottom = 2.dp)
                ) {
                    Text(
                        text = voice.senderName,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF475569)
                    )
                    VerifiedBadgeIcon(isVerified = isVerifiedSender, size = 12.dp)
                }
            }
            VoiceMessagePlayerChip(voice = voice, isMine = isMine)
            Text(
                text = timeStr,
                fontSize = 10.sp,
                color = Color(0xFF94A3B8),
                modifier = Modifier.padding(top = 2.dp, start = 4.dp, end = 4.dp)
            )
        }
    }
}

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
    val userMetaMap by remember { SocialRepository.observeAllUserSocialMeta() }.collectAsState(initial = emptyMap())
    val editedMessagesMap by remember { V7FeaturesRepository.observeEditedMessagesMap() }.collectAsState(initial = emptyMap())

    val friendUsers = remember(allUsers, currentUser.friendIds, currentUser.blockedIds) {
        allUsers.filter { other ->
            other.id != currentUser.id &&
                !currentUser.blockedIds.contains(other.id) &&
                !other.blockedIds.contains(currentUser.id) &&
                currentUser.friendIds.contains(other.id)
        }
    }

    val liveSelectedPartner = remember(allUsers, selectedPartner?.id) {
        selectedPartner?.let { sel -> allUsers.find { it.id == sel.id } ?: sel }
    }

    LaunchedEffect(initialPartnerId, allUsers, currentUser.friendIds, currentUser.blockedIds) {
        if (!initialPartnerId.isNullOrBlank()) {
            val found = allUsers.find { it.id == initialPartnerId }
            if (found != null) {
                val isFriend = currentUser.friendIds.contains(found.id)
                val isBlocked = currentUser.blockedIds.contains(found.id) || found.blockedIds.contains(currentUser.id)
                if (isFriend && !isBlocked) {
                    subTab = 1
                    selectedPartner = found
                    selectedGroup = null
                    onSubTabChanged(1)
                    onActivePrivatePartnerChange(found.id)
                    notifHelper.markPrivateRead(found.id)
                    onReadStateChanged()
                } else {
                    subTab = 1
                    selectedPartner = null
                    selectedGroup = null
                    onSubTabChanged(1)
                    onActivePrivatePartnerChange(null)
                    Toast.makeText(
                        context,
                        if (isBlocked) "Bạn không thể nhắn tin riêng với người dùng này"
                        else "Bạn cần kết bạn với ${found.displayName} trước khi nhắn tin riêng!",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    LaunchedEffect(subTab, liveSelectedPartner?.id) {
        if (subTab == 1 && liveSelectedPartner != null) {
            onActivePrivatePartnerChange(liveSelectedPartner.id)
        } else {
            onActivePrivatePartnerChange(null)
        }
    }

    val friendIdSet = remember(friendUsers) { friendUsers.map { it.id }.toSet() }
    val totalPrivateUnread = remember(unreadPrivateMap, friendIdSet) {
        unreadPrivateMap.filterKeys { friendIdSet.contains(it) }.values.sum()
    }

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
                friendUsers = friendUsers,
                myGroups = myGroups,
                editedMessagesMap = editedMessagesMap,
                userMetaMap = userMetaMap,
                onOpenUserProfile = onOpenUserProfile
            )

            1 -> {
                val partner = liveSelectedPartner
                if (partner == null) {
                    PrivateContactsListPane(
                        friends = friendUsers,
                        unreadMap = unreadPrivateMap,
                        userMetaMap = userMetaMap,
                        onSelectPartner = { chosen ->
                            if (currentUser.friendIds.contains(chosen.id) &&
                                !currentUser.blockedIds.contains(chosen.id) &&
                                !chosen.blockedIds.contains(currentUser.id)
                            ) {
                                selectedPartner = chosen
                                notifHelper.markPrivateRead(chosen.id)
                                onReadStateChanged()
                            } else {
                                Toast.makeText(
                                    context,
                                    "Bạn cần kết bạn với ${chosen.displayName} trước khi nhắn tin riêng!",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        },
                        onOpenUserProfile = onOpenUserProfile
                    )
                } else {
                    val canPrivateChat = currentUser.friendIds.contains(partner.id) &&
                        !currentUser.blockedIds.contains(partner.id) &&
                        !partner.blockedIds.contains(currentUser.id)

                    PrivateRoomChatPane(
                        storage = storage,
                        notifHelper = notifHelper,
                        currentUser = currentUser,
                        partner = partner,
                        canSendPrivateMessage = canPrivateChat,
                        friendUsers = friendUsers,
                        myGroups = myGroups,
                        editedMessagesMap = editedMessagesMap,
                        userMetaMap = userMetaMap,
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
                        notifHelper = notifHelper,
                        currentUser = currentUser,
                        group = activeGroup,
                        allUsers = allUsers,
                        friendUsers = friendUsers,
                        myGroups = myGroups,
                        editedMessagesMap = editedMessagesMap,
                        userMetaMap = userMetaMap,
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
        color = if (selected) IndigoPrimary else MaterialTheme.colorScheme.surface,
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
                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f),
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
    friendUsers: List<UserAccount>,
    myGroups: List<ChatGroup>,
    editedMessagesMap: Map<String, EditedMessageOverlay>,
    userMetaMap: Map<String, UserSocialMeta>,
    onOpenUserProfile: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val roomKey = "global_public"

    val messages by storage.observeGlobalChat().collectAsState(initial = emptyList())
    val voiceMessages by remember { SocialRepository.observeVoiceMessages(roomKey) }.collectAsState(initial = emptyList())
    val typingUsers by remember(currentUser.id) {
        SocialRepository.observeTypingUsers(roomKey, currentUser.id)
    }.collectAsState(initial = emptyList())
    val recalledIds = rememberRecalledMessageIds()
    val listState = rememberLazyListState()

    var inputText by remember { mutableStateOf("") }
    var selectedImageData by remember { mutableStateOf("") }
    var activeReply by remember { mutableStateOf<ReplyQuote?>(null) }
    var isSending by remember { mutableStateOf(false) }
    var isGlobalMuted by remember { mutableStateOf(notifHelper.isGlobalMuted()) }
    var reactionTargetMsgId by remember { mutableStateOf<String?>(null) }
    var showPollDialog by remember { mutableStateOf(false) }
    var showSearchBar by remember { mutableStateOf(false) }
    var chatSearchQuery by remember { mutableStateOf("") }
    var viewingImageTarget by remember { mutableStateOf<ChatImageViewerTarget?>(null) }
    var editingMsgTarget by remember { mutableStateOf<Pair<String, String>?>(null) }
    var forwardingMsgTarget by remember { mutableStateOf<Pair<String, String>?>(null) }

    val isAdmin = currentUser.role == UserRole.ADMIN
    val canSendInPublic = !currentUser.isChatBanned || isAdmin
    val pinnedMessage = remember(messages, recalledIds) {
        messages.lastOrNull { it.isPinned && !recalledIds.contains(it.id) }
    }

    val timeline = remember(messages, voiceMessages, chatSearchQuery, recalledIds) {
        val q = chatSearchQuery.trim()
        val combined = buildList<ChatTimelineEntry> {
            messages.forEach { msg ->
                val isRecalled = recalledIds.contains(msg.id)
                if (q.isBlank() ||
                    (!isRecalled && (
                        msg.content.contains(q, ignoreCase = true) ||
                            msg.senderName.contains(q, ignoreCase = true) ||
                            msg.pollQuestion.contains(q, ignoreCase = true)
                        ))
                ) {
                    add(ChatTimelineEntry.PublicItem(msg))
                }
            }
            voiceMessages.forEach { v ->
                if (q.isBlank() || v.senderName.contains(q, ignoreCase = true) || "thoại".contains(q, ignoreCase = true)) {
                    add(ChatTimelineEntry.VoiceItem(v))
                }
            }
        }
        combined.sortedBy { it.sortTime }
    }

    var lastTypingSentMs by remember { mutableLongStateOf(0L) }
    LaunchedEffect(inputText) {
        if (inputText.isNotBlank()) {
            val now = System.currentTimeMillis()
            if (now - lastTypingSentMs >= 2500L) {
                lastTypingSentMs = now
                SocialRepository.updateTypingStatus(roomKey, currentUser.id, currentUser.displayName.ifBlank { "Thành viên" }, true)
            }
            delay(4000L)
            lastTypingSentMs = 0L
            SocialRepository.updateTypingStatus(roomKey, currentUser.id, currentUser.displayName.ifBlank { "Thành viên" }, false)
        } else if (lastTypingSentMs != 0L) {
            lastTypingSentMs = 0L
            SocialRepository.updateTypingStatus(roomKey, currentUser.id, currentUser.displayName.ifBlank { "Thành viên" }, false)
        }
    }

    DisposableEffect(roomKey) {
        onDispose {
            CoroutineScope(Dispatchers.IO).launch {
                SocialRepository.updateTypingStatus(roomKey, currentUser.id, currentUser.displayName.ifBlank { "Thành viên" }, false)
            }
        }
    }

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

    LaunchedEffect(timeline.size, chatSearchQuery) {
        if (timeline.isNotEmpty() && chatSearchQuery.isBlank()) {
            listState.animateScrollToItem(timeline.lastIndex)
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
                text = "Phòng trò chuyện cộng đồng (${messages.size + voiceMessages.size})",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFF64748B)
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = if (showSearchBar) IndigoPrimary.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .size(28.dp)
                        .clickable {
                            showSearchBar = !showSearchBar
                            if (!showSearchBar) chatSearchQuery = ""
                        }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = "Tìm trong chat",
                            tint = IndigoPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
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
        }

        if (showSearchBar) {
            OutlinedTextField(
                value = chatSearchQuery,
                onValueChange = { chatSearchQuery = it },
                placeholder = { Text("Tìm kiếm tin nhắn trong Chat Chung...", fontSize = 12.sp) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                trailingIcon = {
                    if (chatSearchQuery.isNotEmpty()) {
                        IconButton(onClick = { chatSearchQuery = "" }) {
                            Icon(Icons.Default.Close, contentDescription = "Xóa", modifier = Modifier.size(16.dp))
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp)
            )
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
                            color = Color(0xFF1E293B),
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
            items(timeline, key = { it.itemKey }) { entry ->
                when (entry) {
                    is ChatTimelineEntry.VoiceItem -> {
                        VoiceTimelineRow(
                            voice = entry.voice,
                            currentUserId = currentUser.id,
                            isVerifiedSender = userMetaMap[entry.voice.senderId]?.isVerified == true,
                            showSenderName = true,
                            onOpenUserProfile = onOpenUserProfile
                        )
                    }
                    is ChatTimelineEntry.PublicItem -> {
                        val msg = entry.msg
                        val isRecalled = recalledIds.contains(msg.id)
                        val editedOverlay = editedMessagesMap[msg.id]
                        val shownContent = editedOverlay?.newContent ?: msg.content
                        GlobalMessageBubble(
                            message = msg,
                            displayedContent = shownContent,
                            isEdited = editedOverlay != null,
                            currentUserId = currentUser.id,
                            isAdmin = isAdmin,
                            isVerifiedSender = userMetaMap[msg.senderId]?.isVerified == true,
                            isRecalled = isRecalled,
                            showReactionPicker = reactionTargetMsgId == msg.id && !isRecalled,
                            onToggleReactionPicker = {
                                if (!isRecalled) {
                                    reactionTargetMsgId = if (reactionTargetMsgId == msg.id) null else msg.id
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
                            onOpenImage = {
                                if (msg.imageUrl.isNotBlank()) {
                                    viewingImageTarget = ChatImageViewerTarget(
                                        messageId = msg.id,
                                        senderName = msg.senderName,
                                        imageUrl = msg.imageUrl
                                    )
                                }
                            },
                            onReply = {
                                val preview = when {
                                    shownContent.isNotBlank() -> shownContent.substringAfter("\n", shownContent)
                                    msg.pollQuestion.isNotBlank() -> "📊 ${msg.pollQuestion}"
                                    msg.imageUrl.isNotBlank() -> "📷 Hình ảnh"
                                    else -> "Tin nhắn"
                                }
                                activeReply = ReplyQuote(
                                    messageId = msg.id,
                                    senderName = msg.senderName,
                                    previewText = preview
                                )
                            },
                            onEdit = if (msg.senderId == currentUser.id && shownContent.isNotBlank()) {
                                { editingMsgTarget = msg.id to shownContent }
                            } else null,
                            onForward = {
                                forwardingMsgTarget = shownContent to msg.imageUrl
                            },
                            onRecall = {
                                scope.launch {
                                    markMessageRecalledInCloud(msg.id, currentUser.id)
                                    Toast.makeText(context, "Đã thu hồi tin nhắn", Toast.LENGTH_SHORT).show()
                                }
                            },
                            onTogglePin = {
                                scope.launch { storage.togglePinMessageOnline(msg.id, msg.isPinned) }
                            },
                            onDelete = {
                                scope.launch { storage.deleteChatMessageOnline(msg.id) }
                            }
                        )
                    }
                    else -> Unit
                }
            }
        }

        TypingIndicatorBanner(typingUsers = typingUsers)

        ReplyComposerBar(
            replyQuote = activeReply,
            onCancelReply = { activeReply = null }
        )

        ChatComposerBar(
            inputText = inputText,
            onInputTextChange = { inputText = it },
            selectedImageData = selectedImageData,
            onUpdateSelectedImage = { selectedImageData = it },
            onClearImage = { selectedImageData = "" },
            onPickImageClick = { imagePicker.launch("image/*") },
            onVoiceRecorded = { audioB64, durSec ->
                scope.launch {
                    SocialRepository.sendVoiceMessage(
                        roomKey = roomKey,
                        senderId = currentUser.id,
                        senderName = currentUser.displayName.ifBlank { "Thành viên" },
                        audioBase64 = audioB64,
                        durationSec = durSec
                    ).onFailure { err ->
                        Toast.makeText(context, err.message ?: "Lỗi gửi tin nhắn thoại", Toast.LENGTH_SHORT).show()
                    }
                }
            },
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
            placeholder = if (!canSendInPublic) "Bạn đang bị cấm chat..." else "Nhập tin nhắn chung...",
            enabled = canSendInPublic,
            isSending = isSending,
            onSend = {
                if ((inputText.isBlank() && selectedImageData.isEmpty()) || isSending) return@ChatComposerBar
                val toSend = buildMessageWithReplyHeader(activeReply, inputText)
                val imgToSend = selectedImageData
                inputText = ""
                selectedImageData = ""
                activeReply = null
                isSending = true
                scope.launch {
                    SocialRepository.updateTypingStatus(roomKey, currentUser.id, currentUser.displayName, false)
                    storage.sendChatMessageOnline(currentUser, toSend, imgToSend)
                        .onFailure { err ->
                            Toast.makeText(context, err.message ?: "Lỗi gửi tin", Toast.LENGTH_SHORT).show()
                        }
                    isSending = false
                }
            }
        )
    }

    val activeImage = viewingImageTarget
    if (activeImage != null) {
        MessengerChatImageViewerDialog(
            imageData = activeImage.imageUrl,
            senderName = activeImage.senderName,
            canReply = canSendInPublic,
            onDismiss = { viewingImageTarget = null },
            onSendQuickReply = { replyText ->
                scope.launch {
                    val replyHeader = ReplyQuote(
                        messageId = activeImage.messageId,
                        senderName = activeImage.senderName,
                        previewText = "📷 Hình ảnh"
                    )
                    storage.sendChatMessageOnline(
                        sender = currentUser,
                        content = buildMessageWithReplyHeader(replyHeader, replyText),
                        imageUrl = ""
                    ).onFailure { err ->
                        Toast.makeText(context, err.message ?: "Lỗi gửi tin", Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onSendThumbUp = {
                scope.launch {
                    storage.sendChatMessageOnline(currentUser, "👍", "")
                }
            },
            onQuickReact = { emoji ->
                scope.launch {
                    storage.toggleGlobalReactionOnline(activeImage.messageId, emoji, currentUser.id)
                }
            },
            onSendEditedImage = { editedDataUrl ->
                scope.launch {
                    storage.sendChatMessageOnline(currentUser, "", editedDataUrl)
                        .onFailure { err ->
                            Toast.makeText(context, err.message ?: "Lỗi gửi ảnh", Toast.LENGTH_SHORT).show()
                        }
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
    val activeEdit = editingMsgTarget
    if (activeEdit != null) {
        EditChatMessageDialog(
            initialContent = activeEdit.second,
            onDismiss = { editingMsgTarget = null },
            onSave = { newText ->
                editingMsgTarget = null
                scope.launch {
                    V7FeaturesRepository.editChatMessageOverlay(activeEdit.first, newText)
                        .onSuccess { Toast.makeText(context, "Đã chỉnh sửa tin nhắn", Toast.LENGTH_SHORT).show() }
                        .onFailure { Toast.makeText(context, it.message ?: "Lỗi chỉnh sửa", Toast.LENGTH_SHORT).show() }
                }
            }
        )
    }

    val activeFwd = forwardingMsgTarget
    if (activeFwd != null) {
        ForwardMessageDialog(
            friends = friendUsers,
            groups = myGroups,
            onDismiss = { forwardingMsgTarget = null },
            onForwardToFriend = { friend ->
                forwardingMsgTarget = null
                val body = if (activeFwd.first.isNotBlank()) "↪ Chuyển tiếp:\n${activeFwd.first}" else ""
                scope.launch {
                    storage.sendPrivateMessageOnline(currentUser, friend, body, activeFwd.second)
                        .onSuccess { Toast.makeText(context, "Đã chuyển tiếp tới ${friend.displayName}", Toast.LENGTH_SHORT).show() }
                }
            },
            onForwardToGroup = { grp ->
                forwardingMsgTarget = null
                val body = if (activeFwd.first.isNotBlank()) "↪ Chuyển tiếp:\n${activeFwd.first}" else ""
                scope.launch {
                    storage.sendGroupMessageOnline(grp.id, currentUser, body, activeFwd.second)
                        .onSuccess { Toast.makeText(context, "Đã chuyển tiếp vào ${grp.name}", Toast.LENGTH_SHORT).show() }
                }
            }
        )
    }
}

@Composable
private fun GlobalMessageBubble(
    message: ChatMessage,
    displayedContent: String = message.content,
    isEdited: Boolean = false,
    currentUserId: String,
    isAdmin: Boolean,
    isVerifiedSender: Boolean,
    isRecalled: Boolean,
    showReactionPicker: Boolean,
    onToggleReactionPicker: () -> Unit,
    onPickReaction: (String) -> Unit,
    onVotePoll: (String) -> Unit,
    onOpenUserProfile: (String) -> Unit,
    onOpenImage: () -> Unit,
    onReply: () -> Unit,
    onEdit: (() -> Unit)? = null,
    onForward: (() -> Unit)? = null,
    onRecall: () -> Unit,
    onTogglePin: () -> Unit,
    onDelete: () -> Unit
) {
    val isMine = message.senderId == currentUserId
    val timeStr = remember(message.timestamp) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(message.timestamp))
    }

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
                    VerifiedBadgeIcon(isVerified = isVerifiedSender, size = 12.dp)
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

            Surface(
                color = when {
                    isRecalled -> MaterialTheme.colorScheme.surfaceVariant
                    isMine -> IndigoPrimary
                    else -> MaterialTheme.colorScheme.surface
                },
                shape = RoundedCornerShape(
                    topStart = 18.dp,
                    topEnd = 18.dp,
                    bottomStart = if (isMine) 18.dp else 4.dp,
                    bottomEnd = if (isMine) 4.dp else 18.dp
                ),
                shadowElevation = if (isRecalled) 0.dp else 1.dp,
                modifier = Modifier.clickable { onToggleReactionPicker() }
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    if (isRecalled) {
                        Text(
                            text = "🚫 Tin nhắn đã được thu hồi",
                            fontSize = 13.sp,
                            fontStyle = FontStyle.Italic,
                            color = Color(0xFF64748B)
                        )
                    } else {
                        if (message.pollQuestion.isNotEmpty() && message.pollOptions.isNotEmpty()) {
                            ChatPollCard(
                                question = message.pollQuestion,
                                options = message.pollOptions,
                                currentUserId = currentUserId,
                                isMineBubble = isMine,
                                onVote = onVotePoll
                            )
                        }

                        if (message.imageUrl.isNotEmpty()) {
                            Base64ImageView(
                                imageData = message.imageUrl,
                                contentDescription = "Hình ảnh",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 210.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onOpenImage() }
                            )
                            if (displayedContent.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(6.dp))
                            }
                        }

                        FormattedMessageContent(content = displayedContent, isMine = isMine)
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(top = 3.dp)
                    ) {
                        Text(
                            text = if (isEdited && !isRecalled) "$timeStr • đã sửa" else timeStr,
                            fontSize = 10.sp,
                            color = if (isMine && !isRecalled) Color.White.copy(alpha = 0.75f) else Color(0xFF94A3B8)
                        )
                        if (!isRecalled) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                Icons.AutoMirrored.Filled.Reply,
                                contentDescription = "Trả lời",
                                tint = if (isMine) Color.White.copy(alpha = 0.85f) else Color(0xFF64748B),
                                modifier = Modifier
                                    .size(14.dp)
                                    .clickable { onReply() }
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                Icons.Default.AddReaction,
                                contentDescription = "Thả cảm xúc",
                                tint = if (isMine) Color.White.copy(alpha = 0.8f) else Color(0xFF94A3B8),
                                modifier = Modifier
                                    .size(13.dp)
                                    .clickable { onToggleReactionPicker() }
                            )
                            if (onForward != null) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(
                                    Icons.Default.Share,
                                    contentDescription = "Chuyển tiếp",
                                    tint = if (isMine) Color.White.copy(alpha = 0.8f) else Color(0xFF64748B),
                                    modifier = Modifier
                                        .size(13.dp)
                                        .clickable { onForward() }
                                )
                            }
                            if (onEdit != null) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(
                                    Icons.Default.Edit,
                                    contentDescription = "Sửa tin nhắn",
                                    tint = if (isMine) Color.White.copy(alpha = 0.85f) else Color(0xFF64748B),
                                    modifier = Modifier
                                        .size(13.dp)
                                        .clickable { onEdit() }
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
                                    Icons.Default.Undo,
                                    contentDescription = "Thu hồi",
                                    tint = if (isMine) Color.White.copy(alpha = 0.85f) else AmberAccent,
                                    modifier = Modifier
                                        .size(13.dp)
                                        .clickable { onRecall() }
                                )
                            }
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

            if (!isRecalled && message.reactions.isNotEmpty()) {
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
    userMetaMap: Map<String, UserSocialMeta>,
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
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface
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
                    val presence = remember(friend.id, friend.lastActive, friend.isBanned) {
                        UserPresenceInfo(
                            userId = friend.id,
                            username = friend.username,
                            displayName = friend.displayName,
                            avatar = friend.avatarUrl,
                            lastActive = friend.lastActive,
                            isBanned = friend.isBanned
                        )
                    }

                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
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
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(friend.displayName, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                    VerifiedBadgeIcon(isVerified = userMetaMap[friend.id]?.isVerified == true, size = 14.dp)
                                }
                                OnlineStatusPill(presence = presence)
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

@Composable
private fun PrivateRoomChatPane(
    storage: AppStorage,
    notifHelper: ChatNotificationHelper,
    currentUser: UserAccount,
    partner: UserAccount,
    canSendPrivateMessage: Boolean,
    friendUsers: List<UserAccount>,
    myGroups: List<ChatGroup>,
    editedMessagesMap: Map<String, EditedMessageOverlay>,
    userMetaMap: Map<String, UserSocialMeta>,
    onBack: () -> Unit,
    onOpenUserProfile: (String) -> Unit,
    onReadStateChanged: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val roomId = remember(currentUser.id, partner.id) {
        storage.buildPrivateRoomId(currentUser.id, partner.id)
    }
    val roomKey = "private_$roomId"

    val messages by storage.observePrivateChat(roomId).collectAsState(initial = emptyList())
    val voiceMessages by remember(roomKey) { SocialRepository.observeVoiceMessages(roomKey) }.collectAsState(initial = emptyList())
    val typingUsers by remember(roomKey, currentUser.id) {
        SocialRepository.observeTypingUsers(roomKey, currentUser.id)
    }.collectAsState(initial = emptyList())
    val pinnedRoomMsg by remember(roomKey) {
        V7FeaturesRepository.observeRoomPinnedMessage(roomKey)
    }.collectAsState(initial = null)
    val recalledIds = rememberRecalledMessageIds()
    val partnerPresence by remember(partner.id) {
        UpgradeRepository.observeUserPresence(partner.id)
    }.collectAsState(initial = null)
    val listState = rememberLazyListState()

    var partnerSeenMsgId by remember(roomId) { mutableStateOf("") }
    var inputText by remember { mutableStateOf("") }
    var selectedImageData by remember { mutableStateOf("") }
    var activeReply by remember { mutableStateOf<ReplyQuote?>(null) }
    var isSending by remember { mutableStateOf(false) }
    var isMuted by remember(partner.id) { mutableStateOf(notifHelper.isPrivateMuted(partner.id)) }
    var reactionTargetMsgId by remember { mutableStateOf<String?>(null) }
    var showPollDialog by remember { mutableStateOf(false) }
    var showSearchBar by remember { mutableStateOf(false) }
    var chatSearchQuery by remember { mutableStateOf("") }
    var viewingImageTarget by remember { mutableStateOf<ChatImageViewerTarget?>(null) }
    var editingMsgTarget by remember { mutableStateOf<Pair<String, String>?>(null) }
    var forwardingMsgTarget by remember { mutableStateOf<Pair<String, String>?>(null) }

    BackHandler(onBack = onBack)

    val isAdmin = currentUser.role == UserRole.ADMIN

    val timeline = remember(messages, voiceMessages, chatSearchQuery, recalledIds) {
        val q = chatSearchQuery.trim()
        val combined = buildList<ChatTimelineEntry> {
            messages.forEach { msg ->
                val isRecalled = recalledIds.contains(msg.id)
                if (q.isBlank() ||
                    (!isRecalled && (
                        msg.content.contains(q, ignoreCase = true) ||
                            msg.pollQuestion.contains(q, ignoreCase = true)
                        ))
                ) {
                    add(ChatTimelineEntry.PrivateItem(msg))
                }
            }
            voiceMessages.forEach { v ->
                if (q.isBlank() || v.senderName.contains(q, ignoreCase = true) || "thoại".contains(q, ignoreCase = true)) {
                    add(ChatTimelineEntry.VoiceItem(v))
                }
            }
        }
        combined.sortedBy { it.sortTime }
    }

    var lastTypingSentMs by remember { mutableLongStateOf(0L) }
    LaunchedEffect(inputText, canSendPrivateMessage) {
        if (canSendPrivateMessage && inputText.isNotBlank()) {
            val now = System.currentTimeMillis()
            if (now - lastTypingSentMs >= 2500L) {
                lastTypingSentMs = now
                SocialRepository.updateTypingStatus(roomKey, currentUser.id, currentUser.displayName.ifBlank { "Thành viên" }, true)
            }
            delay(4000L)
            lastTypingSentMs = 0L
            SocialRepository.updateTypingStatus(roomKey, currentUser.id, currentUser.displayName.ifBlank { "Thành viên" }, false)
        } else if (lastTypingSentMs != 0L) {
            lastTypingSentMs = 0L
            SocialRepository.updateTypingStatus(roomKey, currentUser.id, currentUser.displayName.ifBlank { "Thành viên" }, false)
        }
    }

    DisposableEffect(roomKey) {
        onDispose {
            CoroutineScope(Dispatchers.IO).launch {
                SocialRepository.updateTypingStatus(roomKey, currentUser.id, currentUser.displayName.ifBlank { "Thành viên" }, false)
            }
        }
    }

    DisposableEffect(roomId, partner.id) {
        val reg = FirebaseFirestore.getInstance()
            .collection("private_read_receipts")
            .document(roomId)
            .addSnapshotListener { snap, _ ->
                partnerSeenMsgId = snap?.getString("seen_${partner.id}").orEmpty()
            }
        onDispose { reg.remove() }
    }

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

    LaunchedEffect(timeline.size, chatSearchQuery) {
        if (timeline.isNotEmpty() && chatSearchQuery.isBlank()) {
            listState.animateScrollToItem(timeline.lastIndex)
        }
        if (messages.isNotEmpty()) {
            val latestTs = messages.maxOfOrNull { it.timestamp } ?: System.currentTimeMillis()
            notifHelper.markPrivateRead(partner.id, latestTs)
            onReadStateChanged()

            val lastIncoming = messages.lastOrNull { it.senderId != currentUser.id }
            if (lastIncoming != null && lastIncoming.id.isNotBlank()) {
                runCatching {
                    FirebaseFirestore.getInstance()
                        .collection("private_read_receipts")
                        .document(roomId)
                        .set(
                            mapOf(
                                "seen_${currentUser.id}" to lastIncoming.id,
                                "seenAt_${currentUser.id}" to System.currentTimeMillis()
                            ),
                            SetOptions.merge()
                        )
                        .await()
                }
            }
        }
    }

    val lastMyMessageId = remember(messages, currentUser.id) {
        messages.lastOrNull { it.senderId == currentUser.id }?.id.orEmpty()
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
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
                    UserAvatarView(avatarData = partner.avatarUrl, size = 36.dp, emojiFontSize = 16.sp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(partner.displayName, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            VerifiedBadgeIcon(isVerified = userMetaMap[partner.id]?.isVerified == true, size = 14.dp)
                        }
                        OnlineStatusPill(presence = partnerPresence)
                    }
                }
                var outgoingCall by remember { mutableStateOf<CallSessionItem?>(null) }
                if (canSendPrivateMessage) {
                    IconButton(
                        onClick = {
                            scope.launch {
                                V7FeaturesRepository.startCallSession(currentUser, partner, "VOICE")
                                    .onSuccess { call -> outgoingCall = call }
                                    .onFailure { Toast.makeText(context, it.message ?: "Không thể gọi", Toast.LENGTH_SHORT).show() }
                            }
                        }
                    ) {
                        Icon(Icons.Default.Call, contentDescription = "Gọi thoại", tint = EmeraldPrimary)
                    }
                    IconButton(
                        onClick = {
                            scope.launch {
                                V7FeaturesRepository.startCallSession(currentUser, partner, "VIDEO")
                                    .onSuccess { call -> outgoingCall = call }
                                    .onFailure { Toast.makeText(context, it.message ?: "Không thể gọi video", Toast.LENGTH_SHORT).show() }
                            }
                        }
                    ) {
                        Icon(Icons.Default.Videocam, contentDescription = "Gọi video", tint = IndigoPrimary)
                    }
                }
                IconButton(
                    onClick = {
                        showSearchBar = !showSearchBar
                        if (!showSearchBar) chatSearchQuery = ""
                    }
                ) {
                    Icon(Icons.Default.Search, contentDescription = "Tìm trong chat", tint = IndigoPrimary)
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
                if (outgoingCall != null) {
                    val activeCall = outgoingCall!!
                    OutgoingCallDialog(
                        call = activeCall,
                        partnerAvatar = partner.avatarUrl,
                        onCancel = {
                            outgoingCall = null
                            scope.launch { V7FeaturesRepository.updateCallStatus(activeCall.id, "ENDED") }
                        },
                        onJoinedRoom = { outgoingCall = null }
                    )
                }
            }
        }

        if (showSearchBar) {
            OutlinedTextField(
                value = chatSearchQuery,
                onValueChange = { chatSearchQuery = it },
                placeholder = { Text("Tìm kiếm tin nhắn với ${partner.displayName}...", fontSize = 12.sp) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                trailingIcon = {
                    if (chatSearchQuery.isNotEmpty()) {
                        IconButton(onClick = { chatSearchQuery = "" }) {
                            Icon(Icons.Default.Close, contentDescription = "Xóa", modifier = Modifier.size(16.dp))
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp)
            )
        }

        val activePinned = pinnedRoomMsg
        if (activePinned != null) {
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
                        Text("Tin nhắn ghim • ${activePinned.senderName}", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = IndigoPrimary)
                        Text(
                            text = activePinned.preview,
                            fontSize = 12.sp,
                            color = Color(0xFF1E293B),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = { scope.launch { V7FeaturesRepository.unpinRoomMessage(roomKey) } },
                        modifier = Modifier.size(26.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Bỏ ghim", tint = IndigoPrimary, modifier = Modifier.size(14.dp))
                    }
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
            items(timeline, key = { it.itemKey }) { entry ->
                when (entry) {
                    is ChatTimelineEntry.VoiceItem -> {
                        VoiceTimelineRow(
                            voice = entry.voice,
                            currentUserId = currentUser.id,
                            isVerifiedSender = userMetaMap[entry.voice.senderId]?.isVerified == true,
                            showSenderName = false,
                            onOpenUserProfile = onOpenUserProfile
                        )
                    }
                    is ChatTimelineEntry.PrivateItem -> {
                        val msg = entry.msg
                        val isMine = msg.senderId == currentUser.id
                        val isRecalled = recalledIds.contains(msg.id)
                        val editedOverlay = editedMessagesMap[msg.id]
                        val shownContent = editedOverlay?.newContent ?: msg.content
                        val isEdited = editedOverlay != null
                        val timeStr = remember(msg.timestamp) {
                            SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(msg.timestamp))
                        }
                        val showPicker = reactionTargetMsgId == msg.id && !isRecalled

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

                                Surface(
                                    color = when {
                                        isRecalled -> MaterialTheme.colorScheme.surfaceVariant
                                        isMine -> IndigoPrimary
                                        else -> MaterialTheme.colorScheme.surface
                                    },
                                    shape = RoundedCornerShape(16.dp),
                                    shadowElevation = if (isRecalled) 0.dp else 1.dp,
                                    modifier = Modifier.clickable {
                                        if (!isRecalled) {
                                            reactionTargetMsgId = if (showPicker) null else msg.id
                                        }
                                    }
                                ) {
                                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                        if (isRecalled) {
                                            Text(
                                                text = "🚫 Tin nhắn đã được thu hồi",
                                                fontSize = 13.sp,
                                                fontStyle = FontStyle.Italic,
                                                color = Color(0xFF64748B)
                                            )
                                        } else {
                                            if (msg.pollQuestion.isNotEmpty() && msg.pollOptions.isNotEmpty()) {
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

                                            if (msg.imageUrl.isNotEmpty()) {
                                                Base64ImageView(
                                                    imageData = msg.imageUrl,
                                                    contentDescription = "Hình ảnh",
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .heightIn(max = 210.dp)
                                                        .clip(RoundedCornerShape(12.dp))
                                                        .clickable {
                                                            viewingImageTarget = ChatImageViewerTarget(
                                                                messageId = msg.id,
                                                                senderName = if (isMine) currentUser.displayName else partner.displayName,
                                                                imageUrl = msg.imageUrl
                                                            )
                                                        }
                                                )
                                                if (shownContent.isNotEmpty()) {
                                                    Spacer(modifier = Modifier.height(6.dp))
                                                }
                                            }

                                            FormattedMessageContent(content = shownContent, isMine = isMine)
                                        }

                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(top = 3.dp)
                                        ) {
                                            Text(
                                                text = if (isEdited && !isRecalled) "$timeStr • đã sửa" else timeStr,
                                                fontSize = 10.sp,
                                                color = if (isMine && !isRecalled) Color.White.copy(alpha = 0.75f) else Color(0xFF94A3B8)
                                            )
                                            if (!isRecalled) {
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Icon(
                                                    Icons.AutoMirrored.Filled.Reply,
                                                    contentDescription = "Trả lời",
                                                    tint = if (isMine) Color.White.copy(alpha = 0.85f) else Color(0xFF64748B),
                                                    modifier = Modifier
                                                        .size(14.dp)
                                                        .clickable {
                                                            val preview = when {
                                                                shownContent.isNotBlank() -> shownContent.substringAfter("\n", shownContent)
                                                                msg.pollQuestion.isNotBlank() -> "📊 ${msg.pollQuestion}"
                                                                msg.imageUrl.isNotBlank() -> "📷 Hình ảnh"
                                                                else -> "Tin nhắn"
                                                            }
                                                            activeReply = ReplyQuote(
                                                                messageId = msg.id,
                                                                senderName = if (isMine) currentUser.displayName else partner.displayName,
                                                                previewText = preview
                                                            )
                                                        }
                                                )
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
                                                    Icons.Default.PushPin,
                                                    contentDescription = "Ghim tin nhắn",
                                                    tint = if (pinnedRoomMsg?.messageId == msg.id) AmberAccent else if (isMine) Color.White.copy(alpha = 0.8f) else Color(0xFF94A3B8),
                                                    modifier = Modifier
                                                        .size(13.dp)
                                                        .clickable {
                                                            val preview = shownContent.ifBlank { if (msg.imageUrl.isNotBlank()) "📷 Hình ảnh" else "📊 ${msg.pollQuestion}" }
                                                            val sender = if (isMine) currentUser.displayName else partner.displayName
                                                            scope.launch {
                                                                V7FeaturesRepository.pinRoomMessage(roomKey, msg.id, sender, preview)
                                                                Toast.makeText(context, "Đã ghim tin nhắn!", Toast.LENGTH_SHORT).show()
                                                            }
                                                        }
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Icon(
                                                    Icons.Default.Share,
                                                    contentDescription = "Chuyển tiếp",
                                                    tint = if (isMine) Color.White.copy(alpha = 0.8f) else Color(0xFF64748B),
                                                    modifier = Modifier
                                                        .size(13.dp)
                                                        .clickable { forwardingMsgTarget = shownContent to msg.imageUrl }
                                                )
                                                if (isMine && shownContent.isNotBlank()) {
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Icon(
                                                        Icons.Default.Edit,
                                                        contentDescription = "Sửa tin nhắn",
                                                        tint = Color.White.copy(alpha = 0.85f),
                                                        modifier = Modifier
                                                            .size(13.dp)
                                                            .clickable { editingMsgTarget = msg.id to shownContent }
                                                    )
                                                }
                                                if (isMine || isAdmin) {
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Icon(
                                                        Icons.Default.Undo,
                                                        contentDescription = "Thu hồi",
                                                        tint = if (isMine) Color.White.copy(alpha = 0.85f) else AmberAccent,
                                                        modifier = Modifier
                                                            .size(13.dp)
                                                            .clickable {
                                                                scope.launch {
                                                                    markMessageRecalledInCloud(msg.id, currentUser.id)
                                                                    Toast.makeText(context, "Đã thu hồi tin nhắn", Toast.LENGTH_SHORT).show()
                                                                }
                                                            }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                if (isMine && msg.id == lastMyMessageId) {
                                    val isSeen = partnerSeenMsgId == msg.id
                                    Text(
                                        text = if (isSeen) "✓✓ Đã xem" else "✓ Đã gửi",
                                        fontSize = 10.sp,
                                        color = if (isSeen) IndigoPrimary else Color(0xFF94A3B8),
                                        fontWeight = if (isSeen) FontWeight.SemiBold else FontWeight.Normal,
                                        modifier = Modifier.padding(top = 2.dp, end = 4.dp)
                                    )
                                }

                                if (!isRecalled && msg.reactions.isNotEmpty()) {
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
                    else -> Unit
                }
            }
        }

        if (!canSendPrivateMessage) {
            Surface(
                color = Color(0xFFFEE2E2),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Icon(Icons.Default.Lock, contentDescription = null, tint = DangerRed, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Hai bạn chưa kết bạn hoặc đã bị chặn. Hãy kết bạn để nhắn tin riêng!",
                        color = DangerRed,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = { onOpenUserProfile(partner.id) },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text("Xem trang", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        } else {
            TypingIndicatorBanner(typingUsers = typingUsers)
        }

        ReplyComposerBar(
            replyQuote = if (canSendPrivateMessage) activeReply else null,
            onCancelReply = { activeReply = null }
        )

        ChatComposerBar(
            inputText = inputText,
            onInputTextChange = { inputText = it },
            selectedImageData = selectedImageData,
            onUpdateSelectedImage = { selectedImageData = it },
            onClearImage = { selectedImageData = "" },
            onPickImageClick = {
                if (canSendPrivateMessage) {
                    imagePicker.launch("image/*")
                } else {
                    Toast.makeText(context, "Bạn cần kết bạn với ${partner.displayName} trước khi nhắn tin!", Toast.LENGTH_SHORT).show()
                }
            },
            onVoiceRecorded = { audioB64, durSec ->
                if (!canSendPrivateMessage) {
                    Toast.makeText(context, "Bạn cần kết bạn với ${partner.displayName} trước khi nhắn tin!", Toast.LENGTH_SHORT).show()
                    return@ChatComposerBar
                }
                scope.launch {
                    SocialRepository.sendVoiceMessage(
                        roomKey = roomKey,
                        senderId = currentUser.id,
                        senderName = currentUser.displayName.ifBlank { "Thành viên" },
                        audioBase64 = audioB64,
                        durationSec = durSec
                    ).onFailure { err ->
                        Toast.makeText(context, err.message ?: "Lỗi gửi tin nhắn thoại", Toast.LENGTH_SHORT).show()
                    }
                }
            },
            canCreatePoll = canSendPrivateMessage,
            onCreatePollClick = {
                if (canSendPrivateMessage) {
                    showPollDialog = true
                } else {
                    Toast.makeText(context, "Bạn cần kết bạn với ${partner.displayName} trước khi nhắn tin!", Toast.LENGTH_SHORT).show()
                }
            },
            placeholder = if (canSendPrivateMessage) "Nhắn riêng cho ${partner.displayName}..." else "Kết bạn để nhắn tin riêng...",
            enabled = canSendPrivateMessage,
            isSending = isSending,
            onSend = {
                if (!canSendPrivateMessage) {
                    Toast.makeText(context, "Bạn cần kết bạn với ${partner.displayName} trước khi nhắn tin!", Toast.LENGTH_SHORT).show()
                    return@ChatComposerBar
                }
                if ((inputText.isBlank() && selectedImageData.isEmpty()) || isSending) return@ChatComposerBar
                val toSend = buildMessageWithReplyHeader(activeReply, inputText)
                val imgToSend = selectedImageData
                inputText = ""
                selectedImageData = ""
                activeReply = null
                isSending = true
                scope.launch {
                    SocialRepository.updateTypingStatus(roomKey, currentUser.id, currentUser.displayName, false)
                    storage.sendPrivateMessageOnline(currentUser, partner, toSend, imgToSend)
                        .onFailure { err ->
                            Toast.makeText(context, err.message ?: "Lỗi gửi tin nhắn", Toast.LENGTH_SHORT).show()
                        }
                    isSending = false
                }
            }
        )
    }

    val activeImage = viewingImageTarget
    if (activeImage != null) {
        MessengerChatImageViewerDialog(
            imageData = activeImage.imageUrl,
            senderName = activeImage.senderName,
            canReply = canSendPrivateMessage,
            onDismiss = { viewingImageTarget = null },
            onSendQuickReply = { replyText ->
                scope.launch {
                    val replyHeader = ReplyQuote(
                        messageId = activeImage.messageId,
                        senderName = activeImage.senderName,
                        previewText = "📷 Hình ảnh"
                    )
                    storage.sendPrivateMessageOnline(
                        sender = currentUser,
                        receiver = partner,
                        content = buildMessageWithReplyHeader(replyHeader, replyText),
                        imageUrl = ""
                    ).onFailure { err ->
                        Toast.makeText(context, err.message ?: "Lỗi gửi tin nhắn", Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onSendThumbUp = {
                scope.launch {
                    storage.sendPrivateMessageOnline(currentUser, partner, "👍", "")
                }
            },
            onQuickReact = { emoji ->
                scope.launch {
                    storage.togglePrivateReactionOnline(roomId, activeImage.messageId, emoji, currentUser.id)
                }
            },
            onSendEditedImage = { editedDataUrl ->
                scope.launch {
                    storage.sendPrivateMessageOnline(currentUser, partner, "", editedDataUrl)
                        .onFailure { err ->
                            Toast.makeText(context, err.message ?: "Lỗi gửi ảnh", Toast.LENGTH_SHORT).show()
                        }
                }
            }
        )
    }

    if (showPollDialog && canSendPrivateMessage) {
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

    val activeEdit = editingMsgTarget
    if (activeEdit != null) {
        EditChatMessageDialog(
            initialContent = activeEdit.second,
            onDismiss = { editingMsgTarget = null },
            onSave = { newText ->
                editingMsgTarget = null
                scope.launch {
                    V7FeaturesRepository.editChatMessageOverlay(activeEdit.first, newText)
                        .onSuccess { Toast.makeText(context, "Đã chỉnh sửa tin nhắn", Toast.LENGTH_SHORT).show() }
                        .onFailure { Toast.makeText(context, it.message ?: "Lỗi chỉnh sửa", Toast.LENGTH_SHORT).show() }
                }
            }
        )
    }

    val activeFwd = forwardingMsgTarget
    if (activeFwd != null) {
        ForwardMessageDialog(
            friends = friendUsers,
            groups = myGroups,
            onDismiss = { forwardingMsgTarget = null },
            onForwardToFriend = { friend ->
                forwardingMsgTarget = null
                val body = if (activeFwd.first.isNotBlank()) "↪ Chuyển tiếp:\n${activeFwd.first}" else ""
                scope.launch {
                    storage.sendPrivateMessageOnline(currentUser, friend, body, activeFwd.second)
                        .onSuccess { Toast.makeText(context, "Đã chuyển tiếp tới ${friend.displayName}", Toast.LENGTH_SHORT).show() }
                }
            },
            onForwardToGroup = { grp ->
                forwardingMsgTarget = null
                val body = if (activeFwd.first.isNotBlank()) "↪ Chuyển tiếp:\n${activeFwd.first}" else ""
                scope.launch {
                    storage.sendGroupMessageOnline(grp.id, currentUser, body, activeFwd.second)
                        .onSuccess { Toast.makeText(context, "Đã chuyển tiếp vào ${grp.name}", Toast.LENGTH_SHORT).show() }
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
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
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

@Composable
private fun GroupRoomChatPane(
    storage: AppStorage,
    notifHelper: ChatNotificationHelper,
    currentUser: UserAccount,
    group: ChatGroup,
    allUsers: List<UserAccount>,
    friendUsers: List<UserAccount>,
    myGroups: List<ChatGroup>,
    editedMessagesMap: Map<String, EditedMessageOverlay>,
    userMetaMap: Map<String, UserSocialMeta>,
    onBack: () -> Unit,
    onLeaveGroup: () -> Unit,
    onOpenUserProfile: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val roomKey = "group_${group.id}"

    val messages by storage.observeGroupMessages(group.id).collectAsState(initial = emptyList())
    val voiceMessages by remember(roomKey) { SocialRepository.observeVoiceMessages(roomKey) }.collectAsState(initial = emptyList())
    val typingUsers by remember(roomKey, currentUser.id) {
        SocialRepository.observeTypingUsers(roomKey, currentUser.id)
    }.collectAsState(initial = emptyList())
    val pinnedRoomMsg by remember(roomKey) {
        V7FeaturesRepository.observeRoomPinnedMessage(roomKey)
    }.collectAsState(initial = null)
    val recalledIds = rememberRecalledMessageIds()
    val listState = rememberLazyListState()

    var inputText by remember { mutableStateOf("") }
    var selectedImageData by remember { mutableStateOf("") }
    var activeReply by remember { mutableStateOf<ReplyQuote?>(null) }
    var isSending by remember { mutableStateOf(false) }
    var isGroupMuted by remember(group.id) { mutableStateOf(notifHelper.isGroupMuted(group.id)) }
    var showMembersDialog by remember { mutableStateOf(false) }
    var showManageGroupDialog by remember { mutableStateOf(false) }
    var showPollDialog by remember { mutableStateOf(false) }
    var reactionTargetMsgId by remember { mutableStateOf<String?>(null) }
    var showSearchBar by remember { mutableStateOf(false) }
    var chatSearchQuery by remember { mutableStateOf("") }
    var viewingImageTarget by remember { mutableStateOf<ChatImageViewerTarget?>(null) }
    var editingMsgTarget by remember { mutableStateOf<Pair<String, String>?>(null) }
    var forwardingMsgTarget by remember { mutableStateOf<Pair<String, String>?>(null) }

    BackHandler(onBack = onBack)

    val isAdmin = currentUser.role == UserRole.ADMIN
    val canManageChatGroup = group.creatorId == currentUser.id || isAdmin

    val timeline = remember(messages, voiceMessages, chatSearchQuery, recalledIds) {
        val q = chatSearchQuery.trim()
        val combined = buildList<ChatTimelineEntry> {
            messages.forEach { msg ->
                val isRecalled = recalledIds.contains(msg.id)
                if (q.isBlank() ||
                    (!isRecalled && (
                        msg.content.contains(q, ignoreCase = true) ||
                            msg.senderName.contains(q, ignoreCase = true) ||
                            msg.pollQuestion.contains(q, ignoreCase = true)
                        ))
                ) {
                    add(ChatTimelineEntry.GroupItem(msg))
                }
            }
            voiceMessages.forEach { v ->
                if (q.isBlank() || v.senderName.contains(q, ignoreCase = true) || "thoại".contains(q, ignoreCase = true)) {
                    add(ChatTimelineEntry.VoiceItem(v))
                }
            }
        }
        combined.sortedBy { it.sortTime }
    }

    var lastTypingSentMs by remember { mutableLongStateOf(0L) }
    LaunchedEffect(inputText) {
        if (inputText.isNotBlank()) {
            val now = System.currentTimeMillis()
            if (now - lastTypingSentMs >= 2500L) {
                lastTypingSentMs = now
                SocialRepository.updateTypingStatus(roomKey, currentUser.id, currentUser.displayName.ifBlank { "Thành viên" }, true)
            }
            delay(4000L)
            lastTypingSentMs = 0L
            SocialRepository.updateTypingStatus(roomKey, currentUser.id, currentUser.displayName.ifBlank { "Thành viên" }, false)
        } else if (lastTypingSentMs != 0L) {
            lastTypingSentMs = 0L
            SocialRepository.updateTypingStatus(roomKey, currentUser.id, currentUser.displayName.ifBlank { "Thành viên" }, false)
        }
    }

    DisposableEffect(roomKey) {
        onDispose {
            CoroutineScope(Dispatchers.IO).launch {
                SocialRepository.updateTypingStatus(roomKey, currentUser.id, currentUser.displayName.ifBlank { "Thành viên" }, false)
            }
        }
    }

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

    LaunchedEffect(timeline.size, chatSearchQuery) {
        if (timeline.isNotEmpty() && chatSearchQuery.isBlank()) {
            listState.animateScrollToItem(timeline.lastIndex)
        }
        if (messages.isNotEmpty()) {
            val latestTs = messages.maxOfOrNull { it.timestamp } ?: System.currentTimeMillis()
            notifHelper.markGroupRead(group.id, latestTs)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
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
                IconButton(
                    onClick = {
                        showSearchBar = !showSearchBar
                        if (!showSearchBar) chatSearchQuery = ""
                    }
                ) {
                    Icon(Icons.Default.Search, contentDescription = "Tìm trong nhóm", tint = IndigoPrimary)
                }
                IconButton(
                    onClick = {
                        isGroupMuted = !isGroupMuted
                        notifHelper.setGroupMuted(group.id, isGroupMuted)
                        Toast.makeText(
                            context,
                            if (isGroupMuted) "Đã tắt thông báo nhóm ${group.name}" else "Đã bật thông báo nhóm ${group.name}",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                ) {
                    Icon(
                        imageVector = if (isGroupMuted) Icons.Default.NotificationsOff else Icons.Default.NotificationsActive,
                        contentDescription = "Tắt/Bật thông báo nhóm",
                        tint = if (isGroupMuted) DangerRed else EmeraldPrimary
                    )
                }
                IconButton(onClick = { showManageGroupDialog = true }) {
                    Icon(Icons.Default.Settings, contentDescription = "Quản lý nhóm", tint = IndigoPrimary)
                }
                IconButton(onClick = onLeaveGroup) {
                    Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = "Rời nhóm", tint = DangerRed)
                }
            }
        }

        if (showSearchBar) {
            OutlinedTextField(
                value = chatSearchQuery,
                onValueChange = { chatSearchQuery = it },
                placeholder = { Text("Tìm kiếm tin nhắn trong ${group.name}...", fontSize = 12.sp) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                trailingIcon = {
                    if (chatSearchQuery.isNotEmpty()) {
                        IconButton(onClick = { chatSearchQuery = "" }) {
                            Icon(Icons.Default.Close, contentDescription = "Xóa", modifier = Modifier.size(16.dp))
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp)
            )
        }

        val activePinnedGrp = pinnedRoomMsg
        if (activePinnedGrp != null) {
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
                        Text("Tin nhắn ghim • ${activePinnedGrp.senderName}", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = IndigoPrimary)
                        Text(
                            text = activePinnedGrp.preview,
                            fontSize = 12.sp,
                            color = Color(0xFF1E293B),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = { scope.launch { V7FeaturesRepository.unpinRoomMessage(roomKey) } },
                        modifier = Modifier.size(26.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Bỏ ghim", tint = IndigoPrimary, modifier = Modifier.size(14.dp))
                    }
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
            items(timeline, key = { it.itemKey }) { entry ->
                when (entry) {
                    is ChatTimelineEntry.VoiceItem -> {
                        VoiceTimelineRow(
                            voice = entry.voice,
                            currentUserId = currentUser.id,
                            isVerifiedSender = userMetaMap[entry.voice.senderId]?.isVerified == true,
                            showSenderName = true,
                            onOpenUserProfile = onOpenUserProfile
                        )
                    }
                    is ChatTimelineEntry.GroupItem -> {
                        val msg = entry.msg
                        val isMine = msg.senderId == currentUser.id
                        val isRecalled = recalledIds.contains(msg.id)
                        val editedOverlay = editedMessagesMap[msg.id]
                        val shownContent = editedOverlay?.newContent ?: msg.content
                        val isEdited = editedOverlay != null
                        val timeStr = remember(msg.timestamp) {
                            SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(msg.timestamp))
                        }
                        val showPicker = reactionTargetMsgId == msg.id && !isRecalled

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
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.clickable { onOpenUserProfile(msg.senderId) }
                                    ) {
                                        Text(
                                            text = msg.senderName,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF475569)
                                        )
                                        VerifiedBadgeIcon(isVerified = userMetaMap[msg.senderId]?.isVerified == true, size = 12.dp)
                                    }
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

                                Surface(
                                    color = when {
                                        isRecalled -> MaterialTheme.colorScheme.surfaceVariant
                                        isMine -> IndigoPrimary
                                        else -> MaterialTheme.colorScheme.surface
                                    },
                                    shape = RoundedCornerShape(16.dp),
                                    shadowElevation = if (isRecalled) 0.dp else 1.dp,
                                    modifier = Modifier.clickable {
                                        if (!isRecalled) {
                                            reactionTargetMsgId = if (showPicker) null else msg.id
                                        }
                                    }
                                ) {
                                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                        if (isRecalled) {
                                            Text(
                                                text = "🚫 Tin nhắn đã được thu hồi",
                                                fontSize = 13.sp,
                                                fontStyle = FontStyle.Italic,
                                                color = Color(0xFF64748B)
                                            )
                                        } else {
                                            if (msg.pollQuestion.isNotEmpty() && msg.pollOptions.isNotEmpty()) {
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

                                            if (msg.imageUrl.isNotEmpty()) {
                                                Base64ImageView(
                                                    imageData = msg.imageUrl,
                                                    contentDescription = "Hình ảnh",
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .heightIn(max = 210.dp)
                                                        .clip(RoundedCornerShape(12.dp))
                                                        .clickable {
                                                            viewingImageTarget = ChatImageViewerTarget(
                                                                messageId = msg.id,
                                                                senderName = msg.senderName,
                                                                imageUrl = msg.imageUrl
                                                            )
                                                        }
                                                )
                                                if (shownContent.isNotEmpty()) {
                                                    Spacer(modifier = Modifier.height(6.dp))
                                                }
                                            }

                                            FormattedMessageContent(content = shownContent, isMine = isMine)
                                        }

                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(top = 3.dp)
                                        ) {
                                            Text(
                                                text = if (isEdited && !isRecalled) "$timeStr • đã sửa" else timeStr,
                                                fontSize = 10.sp,
                                                color = if (isMine && !isRecalled) Color.White.copy(alpha = 0.75f) else Color(0xFF94A3B8)
                                            )
                                            if (!isRecalled) {
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Icon(
                                                    Icons.AutoMirrored.Filled.Reply,
                                                    contentDescription = "Trả lời",
                                                    tint = if (isMine) Color.White.copy(alpha = 0.85f) else Color(0xFF64748B),
                                                    modifier = Modifier
                                                        .size(14.dp)
                                                        .clickable {
                                                            val preview = when {
                                                                shownContent.isNotBlank() -> shownContent.substringAfter("\n", shownContent)
                                                                msg.pollQuestion.isNotBlank() -> "📊 ${msg.pollQuestion}"
                                                                msg.imageUrl.isNotBlank() -> "📷 Hình ảnh"
                                                                else -> "Tin nhắn"
                                                            }
                                                            activeReply = ReplyQuote(
                                                                messageId = msg.id,
                                                                senderName = msg.senderName,
                                                                previewText = preview
                                                            )
                                                        }
                                                )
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
                                                    Icons.Default.PushPin,
                                                    contentDescription = "Ghim tin nhắn",
                                                    tint = if (pinnedRoomMsg?.messageId == msg.id) AmberAccent else if (isMine) Color.White.copy(alpha = 0.8f) else Color(0xFF94A3B8),
                                                    modifier = Modifier
                                                        .size(13.dp)
                                                        .clickable {
                                                            val preview = shownContent.ifBlank { if (msg.imageUrl.isNotBlank()) "📷 Hình ảnh" else "📊 ${msg.pollQuestion}" }
                                                            scope.launch {
                                                                V7FeaturesRepository.pinRoomMessage(roomKey, msg.id, msg.senderName, preview)
                                                                Toast.makeText(context, "Đã ghim tin nhắn nhóm!", Toast.LENGTH_SHORT).show()
                                                            }
                                                        }
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Icon(
                                                    Icons.Default.Share,
                                                    contentDescription = "Chuyển tiếp",
                                                    tint = if (isMine) Color.White.copy(alpha = 0.8f) else Color(0xFF64748B),
                                                    modifier = Modifier
                                                        .size(13.dp)
                                                        .clickable { forwardingMsgTarget = shownContent to msg.imageUrl }
                                                )
                                                if (isMine && shownContent.isNotBlank()) {
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Icon(
                                                        Icons.Default.Edit,
                                                        contentDescription = "Sửa tin nhắn",
                                                        tint = Color.White.copy(alpha = 0.85f),
                                                        modifier = Modifier
                                                            .size(13.dp)
                                                            .clickable { editingMsgTarget = msg.id to shownContent }
                                                    )
                                                }
                                                if (isMine || isAdmin) {
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Icon(
                                                        Icons.Default.Undo,
                                                        contentDescription = "Thu hồi",
                                                        tint = if (isMine) Color.White.copy(alpha = 0.85f) else AmberAccent,
                                                        modifier = Modifier
                                                            .size(13.dp)
                                                            .clickable {
                                                                scope.launch {
                                                                    markMessageRecalledInCloud(msg.id, currentUser.id)
                                                                    Toast.makeText(context, "Đã thu hồi tin nhắn", Toast.LENGTH_SHORT).show()
                                                                }
                                                            }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                if (!isRecalled && msg.reactions.isNotEmpty()) {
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
                    else -> Unit
                }
            }
        }

        TypingIndicatorBanner(typingUsers = typingUsers)

        ReplyComposerBar(
            replyQuote = activeReply,
            onCancelReply = { activeReply = null }
        )

        ChatComposerBar(
            inputText = inputText,
            onInputTextChange = { inputText = it },
            selectedImageData = selectedImageData,
            onUpdateSelectedImage = { selectedImageData = it },
            onClearImage = { selectedImageData = "" },
            onPickImageClick = { imagePicker.launch("image/*") },
            onVoiceRecorded = { audioB64, durSec ->
                scope.launch {
                    SocialRepository.sendVoiceMessage(
                        roomKey = roomKey,
                        senderId = currentUser.id,
                        senderName = currentUser.displayName.ifBlank { "Thành viên" },
                        audioBase64 = audioB64,
                        durationSec = durSec
                    ).onFailure { err ->
                        Toast.makeText(context, err.message ?: "Lỗi gửi tin nhắn thoại", Toast.LENGTH_SHORT).show()
                    }
                }
            },
            canCreatePoll = true,
            onCreatePollClick = { showPollDialog = true },
            placeholder = "Nhắn tin vào nhóm ${group.name}...",
            enabled = true,
            isSending = isSending,
            onSend = {
                if ((inputText.isBlank() && selectedImageData.isEmpty()) || isSending) return@ChatComposerBar
                val toSend = buildMessageWithReplyHeader(activeReply, inputText)
                val imgToSend = selectedImageData
                inputText = ""
                selectedImageData = ""
                activeReply = null
                isSending = true
                scope.launch {
                    SocialRepository.updateTypingStatus(roomKey, currentUser.id, currentUser.displayName, false)
                    storage.sendGroupMessageOnline(group.id, currentUser, toSend, imgToSend)
                        .onFailure { err ->
                            Toast.makeText(context, err.message ?: "Lỗi gửi tin nhắn nhóm", Toast.LENGTH_SHORT).show()
                        }
                    isSending = false
                }
            }
        )
    }

    val activeImage = viewingImageTarget
    if (activeImage != null) {
        MessengerChatImageViewerDialog(
            imageData = activeImage.imageUrl,
            senderName = activeImage.senderName,
            canReply = true,
            onDismiss = { viewingImageTarget = null },
            onSendQuickReply = { replyText ->
                scope.launch {
                    val replyHeader = ReplyQuote(
                        messageId = activeImage.messageId,
                        senderName = activeImage.senderName,
                        previewText = "📷 Hình ảnh"
                    )
                    storage.sendGroupMessageOnline(
                        groupId = group.id,
                        sender = currentUser,
                        content = buildMessageWithReplyHeader(replyHeader, replyText),
                        imageUrl = ""
                    ).onFailure { err ->
                        Toast.makeText(context, err.message ?: "Lỗi gửi tin nhắn nhóm", Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onSendThumbUp = {
                scope.launch {
                    storage.sendGroupMessageOnline(group.id, currentUser, "👍", "")
                }
            },
            onQuickReact = { emoji ->
                scope.launch {
                    storage.toggleGroupReactionOnline(group.id, activeImage.messageId, emoji, currentUser.id)
                }
            },
            onSendEditedImage = { editedDataUrl ->
                scope.launch {
                    storage.sendGroupMessageOnline(group.id, currentUser, "", editedDataUrl)
                        .onFailure { err ->
                            Toast.makeText(context, err.message ?: "Lỗi gửi ảnh nhóm", Toast.LENGTH_SHORT).show()
                        }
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
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .heightIn(max = 340.dp)
                        .verticalScroll(rememberScrollState())
                ) {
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
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(member.displayName, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                    VerifiedBadgeIcon(isVerified = userMetaMap[member.id]?.isVerified == true, size = 13.dp)
                                }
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

    if (showManageGroupDialog) {
        ManageChatGroupDialog(
            group = group,
            currentUser = currentUser,
            allUsers = allUsers,
            canManage = canManageChatGroup,
            onDismiss = { showManageGroupDialog = false },
            onRename = { newName, newEmoji ->
                scope.launch {
                    V7FeaturesRepository.renameChatGroup(group.id, newName, newEmoji)
                        .onSuccess { Toast.makeText(context, "Đã cập nhật tên nhóm!", Toast.LENGTH_SHORT).show() }
                        .onFailure { Toast.makeText(context, it.message ?: "Lỗi đổi tên nhóm", Toast.LENGTH_SHORT).show() }
                }
            },
            onAddMember = { friend ->
                scope.launch {
                    V7FeaturesRepository.addMemberToChatGroup(group.id, friend.id)
                        .onSuccess { Toast.makeText(context, "Đã thêm ${friend.displayName} vào nhóm!", Toast.LENGTH_SHORT).show() }
                        .onFailure { Toast.makeText(context, it.message ?: "Lỗi thêm thành viên", Toast.LENGTH_SHORT).show() }
                }
            },
            onRemoveMember = { member ->
                scope.launch {
                    V7FeaturesRepository.removeMemberFromChatGroup(group.id, member.id)
                        .onSuccess { Toast.makeText(context, "Đã xóa ${member.displayName} khỏi nhóm", Toast.LENGTH_SHORT).show() }
                        .onFailure { Toast.makeText(context, it.message ?: "Lỗi xóa thành viên", Toast.LENGTH_SHORT).show() }
                }
            }
        )
    }

    val activeEditGrp = editingMsgTarget
    if (activeEditGrp != null) {
        EditChatMessageDialog(
            initialContent = activeEditGrp.second,
            onDismiss = { editingMsgTarget = null },
            onSave = { newText ->
                editingMsgTarget = null
                scope.launch {
                    V7FeaturesRepository.editChatMessageOverlay(activeEditGrp.first, newText)
                        .onSuccess { Toast.makeText(context, "Đã chỉnh sửa tin nhắn", Toast.LENGTH_SHORT).show() }
                        .onFailure { Toast.makeText(context, it.message ?: "Lỗi chỉnh sửa", Toast.LENGTH_SHORT).show() }
                }
            }
        )
    }

    val activeFwdGrp = forwardingMsgTarget
    if (activeFwdGrp != null) {
        ForwardMessageDialog(
            friends = friendUsers,
            groups = myGroups,
            onDismiss = { forwardingMsgTarget = null },
            onForwardToFriend = { friend ->
                forwardingMsgTarget = null
                val body = if (activeFwdGrp.first.isNotBlank()) "↪ Chuyển tiếp:\n${activeFwdGrp.first}" else ""
                scope.launch {
                    storage.sendPrivateMessageOnline(currentUser, friend, body, activeFwdGrp.second)
                        .onSuccess { Toast.makeText(context, "Đã chuyển tiếp tới ${friend.displayName}", Toast.LENGTH_SHORT).show() }
                }
            },
            onForwardToGroup = { grp ->
                forwardingMsgTarget = null
                val body = if (activeFwdGrp.first.isNotBlank()) "↪ Chuyển tiếp:\n${activeFwdGrp.first}" else ""
                scope.launch {
                    storage.sendGroupMessageOnline(grp.id, currentUser, body, activeFwdGrp.second)
                        .onSuccess { Toast.makeText(context, "Đã chuyển tiếp vào ${grp.name}", Toast.LENGTH_SHORT).show() }
                }
            }
        )
    }
}

// ==================== THÀNH PHẦN DÙNG CHUNG: COMPOSER, REACTION, POLL ====================

@Composable
private fun ChatComposerBar(
    inputText: String,
    onInputTextChange: (String) -> Unit,
    selectedImageData: String,
    onUpdateSelectedImage: (String) -> Unit,
    onClearImage: () -> Unit,
    onPickImageClick: () -> Unit,
    onVoiceRecorded: (String, Int) -> Unit,
    canCreatePoll: Boolean,
    onCreatePollClick: () -> Unit,
    placeholder: String,
    enabled: Boolean,
    isSending: Boolean,
    onSend: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var editorBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var showStickerPicker by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
    ) {
        if (showStickerPicker && enabled) {
            StickerPickerRow(
                onSelectSticker = { sticker ->
                    onInputTextChange(inputText + sticker)
                }
            )
            Spacer(modifier = Modifier.height(4.dp))
        }

        if (selectedImageData.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .padding(bottom = 6.dp)
                    .size(94.dp)
            ) {
                Base64ImageView(
                    imageData = selectedImageData,
                    contentDescription = "Ảnh xem trước",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            scope.launch {
                                editorBitmap = decodeChatImageToBitmap(selectedImageData)
                            }
                        }
                )
                Surface(
                    shape = CircleShape,
                    color = Color(0xFF2E89FF),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(4.dp)
                        .size(24.dp)
                        .clickable {
                            scope.launch {
                                editorBitmap = decodeChatImageToBitmap(selectedImageData)
                            }
                        }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.Edit,
                            contentDescription = "Chỉnh sửa ảnh",
                            tint = Color.White,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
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
                modifier = Modifier.size(34.dp)
            ) {
                Icon(
                    Icons.Default.Image,
                    contentDescription = "Gửi ảnh",
                    tint = if (enabled) IndigoPrimary else Color(0xFF94A3B8)
                )
            }

            IconButton(
                onClick = { showStickerPicker = !showStickerPicker },
                enabled = enabled && !isSending,
                modifier = Modifier.size(34.dp)
            ) {
                Icon(
                    Icons.Default.EmojiEmotions,
                    contentDescription = "Chọn nhãn dán",
                    tint = if (showStickerPicker) AmberAccent else if (enabled) IndigoPrimary else Color(0xFF94A3B8)
                )
            }

            if (canCreatePoll) {
                IconButton(
                    onClick = onCreatePollClick,
                    enabled = enabled && !isSending,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        Icons.Default.Poll,
                        contentDescription = "Tạo bình chọn",
                        tint = if (enabled) EmeraldPrimary else Color(0xFF94A3B8)
                    )
                }
            }

            VoiceRecorderIconButton(
                enabled = enabled && !isSending,
                onVoiceRecorded = onVoiceRecorded
            )

            OutlinedTextField(
                value = inputText,
                onValueChange = onInputTextChange,
                placeholder = { Text(placeholder, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                enabled = enabled,
                singleLine = true,
                shape = RoundedCornerShape(24.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface
                ),
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(6.dp))
            FilledIconButton(
                onClick = {
                    showStickerPicker = false
                    onSend()
                },
                enabled = enabled && !isSending,
                colors = IconButtonDefaults.filledIconButtonColors(containerColor = IndigoPrimary),
                modifier = Modifier.size(46.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Gửi", tint = Color.White)
            }
        }
    }

    if (editorBitmap != null) {
        ChatImageEditorDialog(
            sourceBitmap = editorBitmap!!,
            confirmButtonLabel = "Áp dụng",
            onDismiss = { editorBitmap = null },
            onConfirmEdited = { _, encodedDataUrl ->
                onUpdateSelectedImage(encodedDataUrl)
                editorBitmap = null
            }
        )
    }
}

@Composable
private fun ReactionPickerRow(
    onSelect: (String) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surface,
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
                    color = if (reactedByMe) IndigoPrimary.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surface,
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
                            color = if (reactedByMe) IndigoPrimary else MaterialTheme.colorScheme.onSurface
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
    val titleColor = if (isMineBubble) Color.White else MaterialTheme.colorScheme.onSurface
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
                    else -> MaterialTheme.colorScheme.surfaceVariant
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
