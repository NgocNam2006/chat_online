package com.calendar.io.ui.screens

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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calendar.io.data.AppStorage
import com.calendar.io.data.ReplyQuote
import com.calendar.io.data.UpgradeRepository
import com.calendar.io.data.UpgradedMessage
import com.calendar.io.model.UserAccount
import com.calendar.io.model.UserRole
import com.calendar.io.ui.components.OnlineStatusPill
import com.calendar.io.ui.components.ReplyComposerBar
import com.calendar.io.ui.components.UpgradedMessageItem
import com.calendar.io.ui.components.UserAvatarView
import com.calendar.io.ui.theme.DangerRed
import com.calendar.io.ui.theme.IndigoPrimary
import com.calendar.io.util.ChatNotificationHelper
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

private data class SimpleChatGroup(
    val id: String = "",
    val name: String = "",
    val avatarEmoji: String = "👥",
    val lastMessage: String = ""
)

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
    onReadStateChanged: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val allUsers by storage.observeAllUsers().collectAsState(initial = emptyList())
    var selectedSubTab by remember(initialSubTab) { mutableIntStateOf(initialSubTab.coerceIn(0, 2)) }
    var selectedPartnerId by remember(initialPartnerId) { mutableStateOf(initialPartnerId) }
    var selectedGroup by remember { mutableStateOf<SimpleChatGroup?>(null) }

    val isAdmin = currentUser.role == UserRole.ADMIN

    LaunchedEffect(selectedSubTab, selectedPartnerId) {
        onSubTabChanged(selectedSubTab)
        if (selectedSubTab == 1 && !selectedPartnerId.isNullOrBlank()) {
            onActivePrivatePartnerChange(selectedPartnerId)
            notifHelper.markPrivateRead(selectedPartnerId!!)
            onReadStateChanged()
        } else {
            onActivePrivatePartnerChange(null)
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Thanh chuyển 3 chế độ: Chat Chung | Chat Riêng | Nhóm
        TabRow(
            selectedTabIndex = selectedSubTab,
            containerColor = Color.White,
            contentColor = IndigoPrimary
        ) {
            Tab(
                selected = selectedSubTab == 0,
                onClick = {
                    selectedSubTab = 0
                    selectedPartnerId = null
                    selectedGroup = null
                },
                text = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Forum, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Chat Chung", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        if (unreadGlobalCount > 0) {
                            Spacer(Modifier.width(4.dp))
                            Badge(containerColor = DangerRed) {
                                Text(unreadGlobalCount.toString(), color = Color.White, fontSize = 10.sp)
                            }
                        }
                    }
                }
            )
            Tab(
                selected = selectedSubTab == 1,
                onClick = {
                    selectedSubTab = 1
                    selectedGroup = null
                },
                text = {
                    val privateBadge = unreadPrivateMap.values.sum()
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Person, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Chat Riêng", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        if (privateBadge > 0) {
                            Spacer(Modifier.width(4.dp))
                            Badge(containerColor = DangerRed) {
                                Text(privateBadge.toString(), color = Color.White, fontSize = 10.sp)
                            }
                        }
                    }
                }
            )
            Tab(
                selected = selectedSubTab == 2,
                onClick = {
                    selectedSubTab = 2
                    selectedPartnerId = null
                },
                text = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Group, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Nhóm", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            )
        }

        when (selectedSubTab) {
            0 -> {
                UpgradedChatConversationBox(
                    currentUser = currentUser,
                    isAdmin = isAdmin,
                    chatType = "public",
                    targetId = "",
                    chatTitle = "Phòng chat cộng đồng",
                    partnerId = "",
                    onBack = null,
                    onTitleClick = null
                )
            }

            1 -> {
                val activePartner = allUsers.find { it.id == selectedPartnerId }
                if (selectedPartnerId != null && activePartner != null) {
                    val privateChatId = remember(currentUser.id, activePartner.id) {
                        listOf(currentUser.id, activePartner.id).sorted().joinToString("_")
                    }
                    UpgradedChatConversationBox(
                        currentUser = currentUser,
                        isAdmin = isAdmin,
                        chatType = "private",
                        targetId = privateChatId,
                        chatTitle = activePartner.displayName,
                        partnerId = activePartner.id,
                        onBack = { selectedPartnerId = null },
                        onTitleClick = { onOpenUserProfile(activePartner.id) }
                    )
                } else {
                    val candidates = remember(allUsers, currentUser.id, currentUser.blockedIds) {
                        allUsers.filter { it.id != currentUser.id && !currentUser.blockedIds.contains(it.id) }
                    }
                    LazyColumn(
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(items = candidates, key = { it.id }) { user ->
                            val unread = unreadPrivateMap[user.id] ?: 0
                            val presence by remember(user.id) {
                                UpgradeRepository.observeUserPresence(user.id)
                            }.collectAsState(initial = null)

                            Card(
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedPartnerId = user.id
                                        notifHelper.markPrivateRead(user.id)
                                        onReadStateChanged()
                                    }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(12.dp)
                                ) {
                                    UserAvatarView(avatarData = user.avatarUrl, size = 44.dp)
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = user.displayName,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.sp
                                        )
                                        OnlineStatusPill(presence = presence)
                                    }
                                    if (unread > 0) {
                                        Surface(
                                            color = DangerRed,
                                            shape = CircleShape
                                        ) {
                                            Text(
                                                text = unread.toString(),
                                                color = Color.White,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            2 -> {
                val activeGroup = selectedGroup
                if (activeGroup != null) {
                    UpgradedChatConversationBox(
                        currentUser = currentUser,
                        isAdmin = isAdmin,
                        chatType = "group",
                        targetId = activeGroup.id,
                        chatTitle = "${activeGroup.avatarEmoji} ${activeGroup.name}",
                        partnerId = "",
                        onBack = { selectedGroup = null },
                        onTitleClick = null
                    )
                } else {
                    GroupListPane(
                        currentUser = currentUser,
                        allUsers = allUsers,
                        onSelectGroup = { selectedGroup = it }
                    )
                }
            }
        }
    }
}

@Composable
private fun GroupListPane(
    currentUser: UserAccount,
    allUsers: List<UserAccount>,
    onSelectGroup: (SimpleChatGroup) -> Unit
) {
    val scope = rememberCoroutineScope()
    var groups by remember { mutableStateOf<List<SimpleChatGroup>>(emptyList()) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var newGroupName by remember { mutableStateOf("") }
    var selectedMemberIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    DisposableEffect(currentUser.id) {
        val reg = FirebaseFirestore.getInstance()
            .collection("group_chats")
            .whereArrayContains("memberIds", currentUser.id)
            .addSnapshotListener { snap, _ ->
                if (snap != null) {
                    groups = snap.documents.map { doc ->
                        SimpleChatGroup(
                            id = doc.id,
                            name = doc.getString("name") ?: "Nhóm chat",
                            avatarEmoji = doc.getString("avatarEmoji")?.takeIf { it.isNotBlank() } ?: "👥",
                            lastMessage = doc.getString("lastMessage").orEmpty()
                        )
                    }
                }
            }
        onDispose { reg.remove() }
    }

    Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
        Button(
            onClick = { showCreateDialog = true },
            colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.Add, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text("Tạo nhóm chat mới", fontWeight = FontWeight.Bold)
        }

        Spacer(Modifier.height(10.dp))

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            items(items = groups, key = { it.id }) { grp ->
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectGroup(grp) }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(12.dp)
                    ) {
                        Text(grp.avatarEmoji, fontSize = 26.sp)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(grp.name, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            if (grp.lastMessage.isNotBlank()) {
                                Text(
                                    text = grp.lastMessage,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("Tạo nhóm chat", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newGroupName,
                        onValueChange = { newGroupName = it },
                        label = { Text("Tên nhóm") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Chọn thành viên:", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    Column(modifier = Modifier.heightIn(max = 200.dp)) {
                        allUsers.filter { it.id != currentUser.id }.forEach { u ->
                            val checked = selectedMemberIds.contains(u.id)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedMemberIds = if (checked) selectedMemberIds - u.id else selectedMemberIds + u.id
                                    }
                                    .padding(vertical = 4.dp)
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = {
                                        selectedMemberIds = if (it) selectedMemberIds + u.id else selectedMemberIds - u.id
                                    }
                                )
                                Text(u.displayName, fontSize = 14.sp)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = newGroupName.isNotBlank(),
                    onClick = {
                        val title = newGroupName.trim()
                        val members = (selectedMemberIds + currentUser.id).toList()
                        showCreateDialog = false
                        newGroupName = ""
                        selectedMemberIds = emptySet()
                        scope.launch {
                            runCatching {
                                val db = FirebaseFirestore.getInstance()
                                val doc = db.collection("group_chats").document()
                                doc.set(
                                    mapOf(
                                        "id" to doc.id,
                                        "name" to title,
                                        "avatarEmoji" to "👥",
                                        "creatorId" to currentUser.id,
                                        "memberIds" to members,
                                        "lastMessage" to "${currentUser.displayName} đã tạo nhóm",
                                        "lastTimestamp" to System.currentTimeMillis()
                                    )
                                ).await()
                            }
                        }
                    }
                ) {
                    Text("Tạo nhóm")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) {
                    Text("Hủy")
                }
            }
        )
    }
}

@Composable
private fun UpgradedChatConversationBox(
    currentUser: UserAccount,
    isAdmin: Boolean,
    chatType: String,
    targetId: String,
    chatTitle: String,
    partnerId: String,
    onBack: (() -> Unit)?,
    onTitleClick: (() -> Unit)?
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
    var errorBanner by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(messages.size, chatType, targetId, currentUser.id) {
        if (messages.isNotEmpty()) {
            UpgradeRepository.markMessagesAsSeen(
                chatType = chatType,
                targetId = targetId,
                myUserId = currentUser.id,
                messages = messages
            )
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Header hội thoại
        Surface(
            color = Color.White,
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                if (onBack != null) {
                    IconButton(onClick = onBack, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Quay lại")
                    }
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .let { mod -> if (onTitleClick != null) mod.clickable { onTitleClick() } else mod }
                ) {
                    Text(
                        text = chatTitle,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (chatType == "private" && partnerId.isNotBlank()) {
                        OnlineStatusPill(presence = partnerPresence)
                    } else {
                        Text(
                            text = "Nhấn giữ tin nhắn để Trả lời hoặc Thu hồi",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        if (errorBanner != null) {
            Text(
                text = errorBanner.orEmpty(),
                color = DangerRed,
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
            )
        }

        // Danh sách tin nhắn
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(vertical = 8.dp),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            items(items = messages, key = { it.id }) { msg ->
                UpgradedMessageItem(
                    message = msg,
                    isMine = msg.senderId == currentUser.id,
                    isAdmin = isAdmin,
                    partnerId = partnerId,
                    onReplyClick = { quote -> activeReply = quote },
                    onRecallClick = { targetMsg ->
                        scope.launch {
                            val res = UpgradeRepository.recallMessage(
                                chatType = chatType,
                                targetId = targetId,
                                messageId = targetMsg.id,
                                requesterId = currentUser.id,
                                isAdmin = isAdmin
                            )
                            res.onFailure { errorBanner = it.message }
                        }
                    }
                )
            }
        }

        // Thanh trích dẫn Reply + Khung nhập tin nhắn
        ReplyComposerBar(
            replyQuote = activeReply,
            onCancelReply = { activeReply = null }
        )

        Surface(
            color = Color.White,
            tonalElevation = 3.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp)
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
                        val contentToSend = inputText.trim()
                        if (contentToSend.isNotEmpty()) {
                            val replySnapshot = activeReply
                            inputText = ""
                            activeReply = null
                            scope.launch {
                                val res = UpgradeRepository.sendMessageWithReply(
                                    chatType = chatType,
                                    targetId = targetId,
                                    senderId = currentUser.id,
                                    senderName = currentUser.displayName.ifBlank { "Người dùng" },
                                    senderAvatar = currentUser.avatarUrl.ifBlank { "🙂" },
                                    content = contentToSend,
                                    replyTo = replySnapshot
                                )
                                res.onFailure { errorBanner = it.message }
                            }
                        }
                    },
                    enabled = inputText.isNotBlank(),
                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = IndigoPrimary)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Gửi"
                    )
                }
            }
        }
    }
}
