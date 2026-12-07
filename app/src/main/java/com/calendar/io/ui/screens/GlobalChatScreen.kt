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
import com.calendar.io.ui.components.UserAvatarView
import com.calendar.io.ui.theme.AmberAccent
import com.calendar.io.ui.theme.DangerRed
import com.calendar.io.ui.theme.EmeraldPrimary
import com.calendar.io.ui.theme.IndigoPrimary
import com.calendar.io.util.ChatNotificationHelper
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun GlobalChatScreen(
    storage: AppStorage,
    notifHelper: ChatNotificationHelper,
    currentUser: UserAccount,
    initialSubTab: Int = 0,
    initialPartnerId: String? = null,
    unreadPrivateMap: Map<String, Int> = emptyMap(),
    onOpenUserProfile: (String) -> Unit = {},
    onActivePrivatePartnerChange: (String?) -> Unit = {},
    onReadStateChanged: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val allUsers by storage.observeAllUsers().collectAsState(initial = emptyList())
    val liveUserDoc by storage.observeCurrentUserDoc(currentUser.id).collectAsState(initial = currentUser)
    val liveSelf = remember(allUsers, liveUserDoc, currentUser) {
        allUsers.find { it.id == currentUser.id } ?: liveUserDoc ?: currentUser
    }

    var selectedSubTab by remember(initialSubTab) { mutableIntStateOf(initialSubTab) }
    var activePrivatePartner by remember(initialSubTab, initialPartnerId) {
        mutableStateOf(
            if (initialPartnerId != null) allUsers.find { it.id == initialPartnerId } else null
        )
    }

    LaunchedEffect(initialPartnerId, allUsers) {
        if (initialPartnerId != null && activePrivatePartner == null) {
            activePrivatePartner = allUsers.find { it.id == initialPartnerId }
        }
    }

    LaunchedEffect(selectedSubTab, activePrivatePartner) {
        if (selectedSubTab == 1) {
            onActivePrivatePartnerChange(activePrivatePartner?.id)
        } else {
            onActivePrivatePartnerChange(null)
        }
    }

    DisposableEffect(Unit) {
        onDispose { onActivePrivatePartnerChange(null) }
    }

    val isChatMuted = liveSelf.isChatBanned && liveSelf.role != UserRole.ADMIN

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
    ) {
        if (selectedSubTab == 0) {
            PublicChatContent(
                storage = storage,
                notifHelper = notifHelper,
                currentUser = liveSelf,
                isChatMuted = isChatMuted,
                onReadStateChanged = onReadStateChanged,
                onOpenProfile = { senderId -> onOpenUserProfile(senderId) }
            )
        } else {
            val partner = activePrivatePartner
            if (partner == null) {
                PrivateUserListContent(
                    storage = storage,
                    currentUser = liveSelf,
                    users = allUsers.filter { it.id != liveSelf.id },
                    notifHelper = notifHelper,
                    unreadPrivateMap = unreadPrivateMap,
                    onSelectChat = { selected ->
                        notifHelper.markPrivateRead(selected.id)
                        onReadStateChanged()
                        activePrivatePartner = selected
                    },
                    onViewProfile = { onOpenUserProfile(it.id) }
                )
            } else {
                val livePartner = allUsers.find { it.id == partner.id } ?: partner
                PrivateChatRoomContent(
                    storage = storage,
                    notifHelper = notifHelper,
                    currentUser = liveSelf,
                    partner = livePartner,
                    isChatMuted = isChatMuted,
                    onReadStateChanged = onReadStateChanged,
                    onBack = { activePrivatePartner = null },
                    onViewProfile = { onOpenUserProfile(livePartner.id) }
                )
            }
        }
    }
}

@Composable
private fun PublicChatContent(
    storage: AppStorage,
    notifHelper: ChatNotificationHelper,
    currentUser: UserAccount,
    isChatMuted: Boolean,
    onReadStateChanged: () -> Unit,
    onOpenProfile: (String) -> Unit
) {
    val context = LocalContext.current
    val messages by storage.observeGlobalChat().collectAsState(initial = emptyList())
    var inputText by remember { mutableStateOf("") }
    var isGlobalNotifMuted by remember { mutableStateOf(notifHelper.isGlobalMuted()) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val isAdmin = currentUser.role == UserRole.ADMIN
    val pinnedMessages = remember(messages) { messages.filter { it.isPinned } }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
            notifHelper.markGlobalRead(messages.last().timestamp)
            onReadStateChanged()
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Surface(
            color = Color.White,
            shape = RoundedCornerShape(14.dp),
            shadowElevation = 1.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (isGlobalNotifMuted) Icons.Default.NotificationsOff else Icons.Default.NotificationsActive,
                        contentDescription = null,
                        tint = if (isGlobalNotifMuted) Color(0xFF94A3B8) else IndigoPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isGlobalNotifMuted) "Thông báo Chat Chung: Đang tắt" else "Thông báo Chat Chung: Đang bật",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isGlobalNotifMuted) Color(0xFF64748B) else Color(0xFF0F172A)
                    )
                }

                TextButton(
                    onClick = {
                        val next = !isGlobalNotifMuted
                        isGlobalNotifMuted = next
                        notifHelper.setGlobalMuted(next)
                        Toast.makeText(
                            context,
                            if (next) "Đã tắt thông báo Chat Chung" else "Đã bật thông báo Chat Chung",
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.height(28.dp)
                ) {
                    Text(
                        text = if (isGlobalNotifMuted) "Bật lại" else "Tắt thông báo",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isGlobalNotifMuted) IndigoPrimary else DangerRed
                    )
                }
            }
        }

        if (pinnedMessages.isNotEmpty()) {
            val latestPinned = pinnedMessages.last()
            Surface(
                color = Color(0xFFFEF3C7),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp)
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
                        overflow = TextOverflow.Ellipsis,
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
    storage: AppStorage,
    currentUser: UserAccount,
    users: List<UserAccount>,
    notifHelper: ChatNotificationHelper,
    unreadPrivateMap: Map<String, Int>,
    onSelectChat: (UserAccount) -> Unit,
    onViewProfile: (UserAccount) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val friendRequests by storage.observeFriendRequests(currentUser.id).collectAsState(initial = emptyList())
    var searchQuery by remember { mutableStateOf("") }
    var muteStateTick by remember { mutableIntStateOf(0) }

    val filtered = remember(users, searchQuery, unreadPrivateMap, currentUser.friendIds) {
        val base = if (searchQuery.isBlank()) users
        else users.filter {
            it.displayName.contains(searchQuery, ignoreCase = true) ||
                it.username.contains(searchQuery, ignoreCase = true)
        }
        base.sortedWith(
            compareByDescending<UserAccount> { unreadPrivateMap[it.id] ?: 0 }
                .thenByDescending { currentUser.friendIds.contains(it.id) }
        )
    }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 8.dp)) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Tìm thành viên để kết bạn & nhắn riêng...") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = Color.White,
                unfocusedContainerColor = Color.White
            ),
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
                    val unreadCount = unreadPrivateMap[user.id] ?: 0
                    val isFriend = currentUser.friendIds.contains(user.id) ||
                        currentUser.role == UserRole.ADMIN || user.role == UserRole.ADMIN
                    val incomingReq = friendRequests.find {
                        it.fromUserId == user.id && it.toUserId == currentUser.id && it.status == "PENDING"
                    }
                    val outgoingReq = friendRequests.find {
                        it.fromUserId == currentUser.id && it.toUserId == user.id && it.status == "PENDING"
                    }
                    val isMuted = remember(user.id, muteStateTick) {
                        notifHelper.isPrivateMuted(user.id)
                    }

                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        elevation = CardDefaults.cardElevation(2.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectChat(user) }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(contentAlignment = Alignment.TopEnd) {
                                UserAvatarView(
                                    avatarData = user.avatarUrl,
                                    size = 46.dp,
                                    emojiFontSize = 20.sp,
                                    modifier = Modifier.clickable { onViewProfile(user) }
                                )
                                if (unreadCount > 0) {
                                    Surface(
                                        color = DangerRed,
                                        shape = CircleShape,
                                        shadowElevation = 2.dp,
                                        modifier = Modifier
                                            .offset(x = 3.dp, y = (-2).dp)
                                            .defaultMinSize(minWidth = 19.dp, minHeight = 19.dp)
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                        ) {
                                            Text(
                                                text = if (unreadCount > 99) "99+" else unreadCount.toString(),
                                                color = Color.White,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.ExtraBold
                                            )
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = user.displayName,
                                        fontWeight = if (unreadCount > 0) FontWeight.ExtraBold else FontWeight.Bold,
                                        fontSize = 15.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    if (isFriend) {
                                        Text("Bạn bè", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = EmeraldPrimary)
                                    }
                                }
                                Text(
                                    text = if (unreadCount > 0) "$unreadCount tin nhắn mới chưa đọc"
                                    else if (!isFriend) "Chưa kết bạn • Chạm để xem hoặc kết bạn"
                                    else if (user.bio.isNotBlank()) user.bio
                                    else "@${user.username}",
                                    fontSize = 12.sp,
                                    fontWeight = if (unreadCount > 0) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (unreadCount > 0) DangerRed else Color(0xFF64748B),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            if (!isFriend) {
                                when {
                                    incomingReq != null -> {
                                        TextButton(
                                            onClick = {
                                                scope.launch {
                                                    storage.acceptFriendRequestOnline(incomingReq, currentUser.id)
                                                    Toast.makeText(context, "Đã chấp nhận kết bạn!", Toast.LENGTH_SHORT).show()
                                                }
                                            },
                                            contentPadding = PaddingValues(horizontal = 8.dp)
                                        ) {
                                            Text("Chấp nhận", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1877F2))
                                        }
                                    }
                                    outgoingReq != null -> {
                                        Text("Đã gửi", fontSize = 11.sp, color = Color(0xFF94A3B8), modifier = Modifier.padding(horizontal = 6.dp))
                                    }
                                    else -> {
                                        IconButton(
                                            onClick = {
                                                scope.launch {
                                                    storage.sendFriendRequestOnline(currentUser, user.id)
                                                    Toast.makeText(context, "Đã gửi lời mời kết bạn!", Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        ) {
                                            Icon(Icons.Default.PersonAdd, contentDescription = "Kết bạn", tint = Color(0xFF1877F2))
                                        }
                                    }
                                }
                            } else {
                                IconButton(
                                    onClick = {
                                        val next = !isMuted
                                        notifHelper.setPrivateMuted(user.id, next)
                                        muteStateTick++
                                        Toast.makeText(
                                            context,
                                            if (next) "Đã tắt thông báo từ ${user.displayName}"
                                            else "Đã bật thông báo từ ${user.displayName}",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                ) {
                                    Icon(
                                        imageVector = if (isMuted) Icons.Default.NotificationsOff else Icons.Default.NotificationsActive,
                                        contentDescription = "Bật/tắt thông báo",
                                        tint = if (isMuted) Color(0xFF94A3B8) else AmberAccent
                                    )
                                }
                            }

                            IconButton(onClick = { onViewProfile(user) }) {
                                Icon(Icons.Default.AccountCircle, contentDescription = "Xem Profile", tint = Color(0xFF0284C7))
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
    notifHelper: ChatNotificationHelper,
    currentUser: UserAccount,
    partner: UserAccount,
    isChatMuted: Boolean,
    onReadStateChanged: () -> Unit,
    onBack: () -> Unit,
    onViewProfile: () -> Unit
) {
    val context = LocalContext.current
    val roomId = remember(currentUser.id, partner.id) {
        storage.buildPrivateRoomId(currentUser.id, partner.id)
    }
    val messages by storage.observePrivateChat(roomId).collectAsState(initial = emptyList())
    val friendRequests by storage.observeFriendRequests(currentUser.id).collectAsState(initial = emptyList())

    val isFriendWithPartner = currentUser.friendIds.contains(partner.id) ||
        currentUser.role == UserRole.ADMIN || partner.role == UserRole.ADMIN
    val incomingReq = friendRequests.find {
        it.fromUserId == partner.id && it.toUserId == currentUser.id && it.status == "PENDING"
    }
    val hasSentRequest = friendRequests.any {
        it.fromUserId == currentUser.id && it.toUserId == partner.id && it.status == "PENDING"
    }

    var inputText by remember { mutableStateOf("") }
    var isPartnerMuted by remember(partner.id) { mutableStateOf(notifHelper.isPrivateMuted(partner.id)) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
            notifHelper.markPrivateRead(partner.id, messages.last().timestamp)
            onReadStateChanged()
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Surface(
            color = Color.White,
            shape = RoundedCornerShape(16.dp),
            shadowElevation = 2.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp)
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
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onViewProfile() },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    UserAvatarView(avatarData = partner.avatarUrl, size = 36.dp, emojiFontSize = 18.sp)
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(partner.displayName, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text(
                            text = if (isPartnerMuted) "Đã tắt thông báo • Chạm xem trang cá nhân"
                            else "Chạm để xem trang cá nhân",
                            fontSize = 11.sp,
                            color = if (isPartnerMuted) Color(0xFF94A3B8) else Color(0xFF0284C7)
                        )
                    }
                }

                IconButton(
                    onClick = {
                        val next = !isPartnerMuted
                        isPartnerMuted = next
                        notifHelper.setPrivateMuted(partner.id, next)
                        Toast.makeText(
                            context,
                            if (next) "Đã tắt thông báo từ ${partner.displayName}"
                            else "Đã bật thông báo từ ${partner.displayName}",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                ) {
                    Icon(
                        imageVector = if (isPartnerMuted) Icons.Default.NotificationsOff else Icons.Default.NotificationsActive,
                        contentDescription = "Bật/tắt thông báo người này",
                        tint = if (isPartnerMuted) Color(0xFF94A3B8) else IndigoPrimary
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

        if (!isFriendWithPartner) {
            Surface(
                color = Color.White,
                shape = RoundedCornerShape(18.dp),
                shadowElevation = 4.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = if (incomingReq != null) "${partner.displayName} đã gửi lời mời kết bạn cho bạn!"
                        else "Hai bạn chưa kết bạn. Hãy kết bạn để gửi tin nhắn riêng!",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF475569)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    if (incomingReq != null) {
                        Button(
                            onClick = {
                                scope.launch {
                                    storage.acceptFriendRequestOnline(incomingReq, currentUser.id)
                                    Toast.makeText(context, "Hai bạn đã trở thành bạn bè!", Toast.LENGTH_SHORT).show()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1877F2))
                        ) {
                            Icon(Icons.Default.PersonAddAlt1, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Chấp nhận kết bạn ngay")
                        }
                    } else {
                        Button(
                            onClick = {
                                if (!hasSentRequest) {
                                    scope.launch {
                                        storage.sendFriendRequestOnline(currentUser, partner.id)
                                        Toast.makeText(context, "Đã gửi lời mời kết bạn tới ${partner.displayName}", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            enabled = !hasSentRequest,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1877F2))
                        ) {
                            Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (hasSentRequest) "Đã gửi lời mời kết bạn" else "Kết bạn ngay")
                        }
                    }
                }
            }
        } else {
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
}

@Composable
private fun ChatInputBar(
    isChatMuted: Boolean,
    placeholder: String,
    inputText: String,
    onInputChange: (String) -> Unit,
    onSend: () -> Unit
) {
    Surface(
        color = Color.White,
        shape = RoundedCornerShape(22.dp),
        shadowElevation = 4.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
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
                Text("Bạn đã bị Quản trị viên cấm chat!", color = DangerRed, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = onInputChange,
                    placeholder = { Text(placeholder) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(20.dp),
                    maxLines = 3
                )
                Spacer(modifier = Modifier.width(8.dp))
                FilledIconButton(
                    onClick = onSend,
                    colors = IconButtonDefaults.iconButtonColors(
                        containerColor = EmeraldPrimary,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.size(46.dp)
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
            UserAvatarView(avatarData = message.senderAvatar, size = 20.dp, emojiFontSize = 11.sp)
            Spacer(modifier = Modifier.width(6.dp))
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

        Spacer(modifier = Modifier.height(3.dp))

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
                UserAvatarView(
                    avatarData = user.avatarUrl,
                    size = 52.dp,
                    emojiFontSize = 24.sp
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(user.displayName, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text("@${user.username} • ${user.role.label}", fontSize = 12.sp, color = Color(0xFF64748B))
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (user.bio.isNotBlank()) {
                    Surface(
                        color = Color(0xFFF1F5F9),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = user.bio,
                            fontSize = 13.sp,
                            color = Color(0xFF334155),
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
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
