package com.calendar.io.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calendar.io.data.GlobalAnnouncement
import com.calendar.io.data.ReplyQuote
import com.calendar.io.data.UpgradedMessage
import com.calendar.io.data.UserPresenceInfo

// =============================================================================
// 1. THANH REPLY, TRÍCH DẪN TRONG BONG BÓNG & MENU THU HỒI TIN NHẮN
// =============================================================================

@Composable
fun ReplyComposerBar(
    replyQuote: ReplyQuote?,
    onCancelReply: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (replyQuote == null) return
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(34.dp)
                    .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(2.dp))
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Đang trả lời ${replyQuote.senderName}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = replyQuote.previewText,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onCancelReply, modifier = Modifier.size(28.dp)) {
                Icon(Icons.Default.Close, contentDescription = "Hủy trả lời", modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
fun QuotedMessageBox(
    replyQuote: ReplyQuote,
    isMine: Boolean,
    modifier: Modifier = Modifier
) {
    val bg = if (isMine) Color.White.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceVariant
    val barColor = if (isMine) Color.White else MaterialTheme.colorScheme.primary
    val textColor = if (isMine) Color.White else MaterialTheme.colorScheme.onSurface

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 6.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(30.dp)
                .background(barColor, RoundedCornerShape(2.dp))
        )
        Spacer(Modifier.width(8.dp))
        Column {
            Text(
                text = replyQuote.senderName,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = barColor
            )
            Text(
                text = replyQuote.previewText,
                fontSize = 12.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                color = textColor.copy(alpha = 0.85f)
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun UpgradedMessageItem(
    message: UpgradedMessage,
    isMine: Boolean,
    isAdmin: Boolean,
    partnerId: String = "",
    onReplyClick: (ReplyQuote) -> Unit,
    onRecallClick: (UpgradedMessage) -> Unit
) {
    var showMenu by remember { mutableStateOf(false) }

    Column(
        horizontalAlignment = if (isMine) Alignment.End else Alignment.Start,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
    ) {
        if (!isMine) {
            Text(
                text = message.senderName,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp, bottom = 2.dp)
            )
        }

        Box {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = when {
                    message.isRecalled -> MaterialTheme.colorScheme.surfaceVariant
                    isMine -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.secondaryContainer
                },
                modifier = Modifier
                    .widthIn(max = 280.dp)
                    .combinedClickable(
                        onClick = {},
                        onLongClick = {
                            if (!message.isRecalled) showMenu = true
                        }
                    )
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    if (message.replyTo != null && !message.isRecalled) {
                        QuotedMessageBox(replyQuote = message.replyTo, isMine = isMine)
                    }

                    if (message.imageUrl.isNotBlank() && !message.isRecalled) {
                        Base64ImageView(
                            imageData = message.imageUrl,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 200.dp)
                                .padding(bottom = if (message.content.isNotBlank()) 6.dp else 0.dp)
                                .clip(RoundedCornerShape(10.dp))
                        )
                    }

                    if (message.content.isNotBlank() || message.isRecalled) {
                        Text(
                            text = message.content,
                            fontStyle = if (message.isRecalled) FontStyle.Italic else FontStyle.Normal,
                            color = when {
                                message.isRecalled -> MaterialTheme.colorScheme.onSurfaceVariant
                                isMine -> MaterialTheme.colorScheme.onPrimary
                                else -> MaterialTheme.colorScheme.onSecondaryContainer
                            }
                        )
                    }
                }
            }

            DropdownMenu(
                expanded = showMenu,
                onDismissRequest = { showMenu = false }
            ) {
                DropdownMenuItem(
                    text = { Text("Trả lời tin nhắn") },
                    leadingIcon = { Icon(Icons.Default.Reply, contentDescription = null) },
                    onClick = {
                        showMenu = false
                        val preview = message.content.ifBlank { "[Hình ảnh]" }
                        onReplyClick(
                            ReplyQuote(
                                messageId = message.id,
                                senderName = message.senderName,
                                previewText = preview
                            )
                        )
                    }
                )
                if (isMine || isAdmin) {
                    DropdownMenuItem(
                        text = { Text("Thu hồi tin nhắn", color = MaterialTheme.colorScheme.error) },
                        leadingIcon = {
                            Icon(
                                Icons.Default.DeleteForever,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error
                            )
                        },
                        onClick = {
                            showMenu = false
                            onRecallClick(message)
                        }
                    )
                }
            }
        }

        if (isMine && !message.isRecalled) {
            val isSeen = if (partnerId.isNotBlank()) {
                message.seenBy.contains(partnerId)
            } else {
                message.seenBy.size > 1
            }
            Text(
                text = if (isSeen) "Đã xem" else "Đã gửi",
                fontSize = 10.sp,
                color = if (isSeen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp, end = 4.dp)
            )
        }
    }
}

// =============================================================================
// 2. HIỂN THỊ CHẤM XANH TRẠNG THÁI ONLINE
// =============================================================================

@Composable
fun OnlineStatusPill(
    presence: UserPresenceInfo?,
    modifier: Modifier = Modifier
) {
    val online = presence?.isOnlineNow() == true
    val statusText = presence?.formatStatusText() ?: "Đang tải..."

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .size(9.dp)
                .clip(CircleShape)
                .background(if (online) Color(0xFF22C55E) else Color(0xFF9CA3AF))
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = statusText,
            fontSize = 12.sp,
            color = if (online) Color(0xFF16A34A) else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

// =============================================================================
// 3. TÌM KIẾM & LỌC BÀI VIẾT ĐÃ LƯU (BOOKMARKS)
// =============================================================================

@Composable
fun FeedSearchAndBookmarkBar(
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onlyBookmarked: Boolean,
    onToggleOnlyBookmarked: (Boolean) -> Unit,
    searchedUsers: List<UserPresenceInfo>,
    onUserSelect: (UserPresenceInfo) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchQueryChange,
            placeholder = { Text("Tìm bài viết hoặc @người dùng...") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            trailingIcon = {
                if (searchQuery.isNotBlank()) {
                    IconButton(onClick = { onSearchQueryChange("") }) {
                        Icon(Icons.Default.Close, contentDescription = "Xóa")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(8.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = !onlyBookmarked,
                onClick = { onToggleOnlyBookmarked(false) },
                label = { Text("Tất cả bài viết") }
            )
            FilterChip(
                selected = onlyBookmarked,
                onClick = { onToggleOnlyBookmarked(true) },
                label = { Text("Đã lưu") },
                leadingIcon = {
                    Icon(Icons.Default.Bookmark, contentDescription = null, modifier = Modifier.size(16.dp))
                }
            )
        }

        if (searchQuery.isNotBlank() && searchedUsers.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Surface(
                shape = RoundedCornerShape(12.dp),
                tonalElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(8.dp)) {
                    Text(
                        text = "Người dùng khớp từ khóa",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                    searchedUsers.take(5).forEach { user ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onUserSelect(user) }
                                .padding(vertical = 6.dp, horizontal = 4.dp)
                        ) {
                            UserAvatarView(avatarData = user.avatar, size = 34.dp, emojiFontSize = 16.sp)
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(user.displayName, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                OnlineStatusPill(presence = user)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun BookmarkActionButton(
    isBookmarked: Boolean,
    onToggle: () -> Unit
) {
    IconButton(onClick = onToggle) {
        Icon(
            imageVector = if (isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
            contentDescription = "Lưu bài viết",
            tint = if (isBookmarked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

// =============================================================================
// 4. BANNER THÔNG BÁO ADMIN, BẢNG KHÓA USER & MÀN HÌNH CHẶN
// =============================================================================

@Composable
fun GlobalAnnouncementBanner(
    announcement: GlobalAnnouncement,
    modifier: Modifier = Modifier
) {
    if (!announcement.active || announcement.content.isBlank()) return

    Surface(
        color = MaterialTheme.colorScheme.tertiaryContainer,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(12.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Campaign,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier.size(26.dp)
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                if (announcement.title.isNotBlank()) {
                    Text(
                        text = announcement.title,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                }
                Text(
                    text = announcement.content,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onTertiaryContainer
                )
            }
        }
    }
}

@Composable
fun AdminControlUpgradesSection(
    currentAnnouncement: GlobalAnnouncement,
    users: List<UserPresenceInfo>,
    onSaveAnnouncement: (active: Boolean, title: String, content: String) -> Unit,
    onToggleBanUser: (userId: String, ban: Boolean, reason: String) -> Unit
) {
    var annActive by remember(currentAnnouncement) { mutableStateOf(currentAnnouncement.active) }
    var annTitle by remember(currentAnnouncement) { mutableStateOf(currentAnnouncement.title) }
    var annContent by remember(currentAnnouncement) { mutableStateOf(currentAnnouncement.content) }
    var banReasonInput by remember { mutableStateOf("Vi phạm quy tắc cộng đồng") }

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth().padding(12.dp)
    ) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Thông báo ghim toàn ứng dụng",
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(checked = annActive, onCheckedChange = { annActive = it })
                }
                OutlinedTextField(
                    value = annTitle,
                    onValueChange = { annTitle = it },
                    label = { Text("Tiêu đề thông báo") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = annContent,
                    onValueChange = { annContent = it },
                    label = { Text("Nội dung hiển thị cho toàn bộ thành viên") },
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = { onSaveAnnouncement(annActive, annTitle, annContent) },
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text("Cập nhật thông báo")
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Kiểm duyệt & Khóa tài khoản", fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = banReasonInput,
                    onValueChange = { banReasonInput = it },
                    label = { Text("Lý do khóa tài khoản") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                users.forEach { user ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                    ) {
                        UserAvatarView(avatarData = user.avatar, size = 34.dp, emojiFontSize = 16.sp)
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(user.displayName, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = if (user.isBanned) "Đã khóa: ${user.banReason}" else user.formatStatusText(),
                                fontSize = 12.sp,
                                color = if (user.isBanned) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        FilledTonalButton(
                            onClick = { onToggleBanUser(user.userId, !user.isBanned, banReasonInput) },
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = if (user.isBanned) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.errorContainer
                            )
                        ) {
                            Text(if (user.isBanned) "Mở khóa" else "Khóa")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun BannedAccountBlockerScreen(
    reason: String,
    onLogoutClick: () -> Unit
) {
    Surface(modifier = Modifier.fillMaxSize()) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(24.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Block,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(64.dp)
            )
            Spacer(Modifier.height(16.dp))
            Text("Tài khoản đã bị tạm khóa", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Lý do: ${reason.ifBlank { "Vi phạm quy định sử dụng" }}",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(24.dp))
            Button(onClick = onLogoutClick) {
                Text("Đăng xuất")
            }
        }
    }
}
