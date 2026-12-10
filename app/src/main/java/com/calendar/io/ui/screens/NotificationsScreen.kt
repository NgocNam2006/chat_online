package com.calendar.io.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calendar.io.data.AppStorage
import com.calendar.io.data.V7FeaturesRepository
import com.calendar.io.model.AppNotification
import com.calendar.io.model.UserAccount
import com.calendar.io.ui.components.UserAvatarView
import com.calendar.io.ui.theme.AmberAccent
import com.calendar.io.ui.theme.DangerRed
import com.calendar.io.ui.theme.EmeraldPrimary
import com.calendar.io.ui.theme.IndigoPrimary
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun NotificationsScreen(
    storage: AppStorage,
    currentUser: UserAccount,
    onOpenUserProfile: (String) -> Unit,
    onOpenPrivateChat: (String) -> Unit,
    onOpenFeed: () -> Unit,
    onOpenPost: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val friendRequests by storage.observeFriendRequests(currentUser.id).collectAsState(initial = emptyList())
    val notifications by storage.observeAppNotifications(currentUser.id).collectAsState(initial = emptyList())

    val incomingRequests = remember(friendRequests, currentUser.id) {
        friendRequests.filter { it.toUserId == currentUser.id && it.status == "PENDING" }
    }
    val unreadCount = remember(notifications) { notifications.count { !it.isRead } }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Thanh tiêu đề & đánh dấu đã đọc tất cả
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (unreadCount > 0) "Mới ($unreadCount chưa đọc)" else "Tất cả thông báo",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (unreadCount > 0) {
                    TextButton(
                        onClick = {
                            scope.launch {
                                storage.markAllNotificationsReadOnline(currentUser.id)
                                Toast.makeText(context, "Đã đánh dấu tất cả đã đọc", Toast.LENGTH_SHORT).show()
                            }
                        }
                    ) {
                        Icon(Icons.Default.DoneAll, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Đánh dấu đã đọc", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Khối Lời mời kết bạn kiểu Facebook
        if (incomingRequests.isNotEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(2.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "Lời mời kết bạn",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 16.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(color = DangerRed, shape = CircleShape) {
                                Text(
                                    text = "${incomingRequests.size}",
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }

                        incomingRequests.forEach { req ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenUserProfile(req.fromUserId) },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                UserAvatarView(avatarData = req.fromUserAvatar, size = 52.dp, emojiFontSize = 22.sp)
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = req.fromUserName,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Đã gửi lời mời kết bạn cho bạn",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = {
                                                scope.launch {
                                                    storage.acceptFriendRequestOnline(req, currentUser)
                                                    Toast.makeText(context, "Đã chấp nhận kết bạn với ${req.fromUserName}!", Toast.LENGTH_SHORT).show()
                                                }
                                            },
                                            modifier = Modifier.weight(1f).height(34.dp),
                                            contentPadding = PaddingValues(horizontal = 8.dp),
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1877F2))
                                        ) {
                                            Text("Chấp nhận", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                scope.launch {
                                                    storage.cancelOrDeclineFriendRequestOnline(req.id)
                                                    Toast.makeText(context, "Đã xóa lời mời", Toast.LENGTH_SHORT).show()
                                                }
                                            },
                                            modifier = Modifier.weight(1f).height(34.dp),
                                            contentPadding = PaddingValues(horizontal = 8.dp),
                                            shape = RoundedCornerShape(10.dp)
                                        ) {
                                            Text("Xóa", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF475569))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Danh sách thông báo hoạt động (Like, Comment, Share, Tin nhắn mới)
        if (notifications.isEmpty() && incomingRequests.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.Default.NotificationsNone,
                            contentDescription = null,
                            tint = Color(0xFF94A3B8),
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Bạn chưa có thông báo nào", fontWeight = FontWeight.Bold, color = Color(0xFF475569))
                        Text(
                            "Khi có người thích, bình luận, chia sẻ bài viết hoặc nhắn tin, thông báo sẽ hiện tại đây.",
                            fontSize = 12.sp,
                            color = Color(0xFF94A3B8)
                        )
                    }
                }
            }
        } else {
            items(notifications, key = { it.id }) { item ->
                NotificationRowCard(
                    item = item,
                    onClick = {
                        scope.launch {
                            if (!item.isRead) {
                                storage.markNotificationReadOnline(currentUser.id, item.id)
                            }
                        }
                        when (item.type) {
                            "MESSAGE" -> onOpenPrivateChat(item.actorId)
                            "FRIEND_ACCEPTED", "FOLLOW" -> onOpenUserProfile(item.actorId)
                            "LIKE", "COMMENT", "SHARE" -> {
                                if (item.targetId.isNotBlank()) onOpenPost(item.targetId) else onOpenFeed()
                            }
                            else -> onOpenFeed()
                        }
                    },
                    onDelete = {
                        scope.launch {
                            V7FeaturesRepository.deleteNotification(currentUser.id, item.id)
                        }
                    }
                )
            }
        }
    }
}

private fun formatRelativeNotifTime(timestamp: Long): String {
    if (timestamp <= 0L) return ""
    val diffMs = (System.currentTimeMillis() - timestamp).coerceAtLeast(0L)
    val mins = diffMs / 60_000L
    val hrs = mins / 60L
    val days = hrs / 24L
    return when {
        mins < 1L -> "Vừa xong"
        mins < 60L -> "$mins phút trước"
        hrs < 24L -> "$hrs giờ trước"
        days < 7L -> "$days ngày trước"
        else -> SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).format(Date(timestamp))
    }
}

@Composable
private fun NotificationRowCard(
    item: AppNotification,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val (badgeBg, badgeIcon, actionText) = when (item.type) {
        "LIKE" -> Triple(Color(0xFF2563EB), Icons.Default.ThumbUp, "đã thích bài viết của bạn")
        "COMMENT" -> Triple(EmeraldPrimary, Icons.Default.ChatBubble, "đã bình luận bài viết của bạn")
        "SHARE" -> Triple(AmberAccent, Icons.Default.Share, "đã chia sẻ bài viết của bạn")
        "FOLLOW" -> Triple(Color(0xFF8B5CF6), Icons.Default.RssFeed, "đã bắt đầu theo dõi bạn")
        "MESSAGE" -> Triple(IndigoPrimary, Icons.Default.MarkChatUnread, "đã gửi tin nhắn riêng cho bạn")
        "FRIEND_ACCEPTED" -> Triple(Color(0xFF16A34A), Icons.Default.HowToReg, "đã chấp nhận lời mời kết bạn")
        else -> Triple(IndigoPrimary, Icons.Default.Notifications, "có hoạt động mới")
    }

    val timeStr = remember(item.timestamp) { formatRelativeNotifTime(item.timestamp) }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (item.isRead) {
                MaterialTheme.colorScheme.surface
            } else {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
            }
        ),
        elevation = CardDefaults.cardElevation(if (item.isRead) 1.dp else 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(contentAlignment = Alignment.BottomEnd) {
                UserAvatarView(avatarData = item.actorAvatar, size = 48.dp, emojiFontSize = 20.sp)
                Surface(
                    shape = CircleShape,
                    color = badgeBg,
                    modifier = Modifier.size(20.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = badgeIcon,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(11.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                val primaryTextColor = MaterialTheme.colorScheme.onSurface
                Text(
                    text = buildAnnotatedString {
                        withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = primaryTextColor)) {
                            append(item.actorName)
                        }
                        append(" $actionText")
                    },
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (item.previewText.isNotBlank()) {
                    Text(
                        text = "\"${item.previewText}\"",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = timeStr,
                    fontSize = 11.sp,
                    color = if (item.isRead) MaterialTheme.colorScheme.onSurfaceVariant else Color(0xFF2563EB),
                    fontWeight = if (item.isRead) FontWeight.Normal else FontWeight.SemiBold
                )
            }

            if (!item.isRead) {
                Spacer(modifier = Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .background(Color(0xFF2563EB), CircleShape)
                )
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(28.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Xóa thông báo",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}
