package com.calendar.io.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.calendar.io.data.*
import com.calendar.io.model.ChatGroup
import com.calendar.io.model.SocialPost
import com.calendar.io.model.UserAccount
import com.calendar.io.ui.theme.AmberAccent
import com.calendar.io.ui.theme.DangerRed
import com.calendar.io.ui.theme.EmeraldPrimary
import com.calendar.io.ui.theme.FacebookBlue
import com.calendar.io.ui.theme.IndigoPrimary
import java.text.SimpleDateFormat
import java.util.*

// =============================================================================
// 1. DANH SÁCH NGƯỜI ĐÃ THẢ CẢM XÚC (REACTION BREAKDOWN BOTTOM SHEET)
// =============================================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReactionBreakdownBottomSheet(
    post: SocialPost,
    postExtra: PostExtraData?,
    allUsers: List<UserAccount>,
    verifiedMap: Map<String, UserSocialMeta>,
    onOpenProfile: (String) -> Unit,
    onDismiss: () -> Unit
) {
    // Hợp nhất reaction mới và like cũ
    val reactionEntries = remember(post.likedBy, postExtra?.reactions) {
        val byEmoji = linkedMapOf<String, MutableList<String>>()
        val extraReactions = postExtra?.reactions.orEmpty()
        val extraUserIds = extraReactions.values.flatten().toSet()
        extraReactions.forEach { (emoji, ids) ->
            if (ids.isNotEmpty()) {
                byEmoji.getOrPut(emoji) { mutableListOf() }.addAll(ids)
            }
        }
        val legacyOnly = post.likedBy.filter { !extraUserIds.contains(it) }
        if (legacyOnly.isNotEmpty()) {
            byEmoji.getOrPut("👍") { mutableListOf() }.addAll(legacyOnly)
        }
        byEmoji.mapValues { it.value.distinct() }
    }

    val allReactors = remember(reactionEntries) {
        reactionEntries.flatMap { (emoji, ids) -> ids.map { uid -> uid to emoji } }
    }
    var selectedFilter by remember { mutableStateOf("ALL") }
    val shownList = remember(allReactors, selectedFilter) {
        if (selectedFilter == "ALL") allReactors
        else allReactors.filter { it.second == selectedFilter }
    }
    val userMap = remember(allUsers) { allUsers.associateBy { it.id } }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 240.dp, max = 520.dp)
                .padding(horizontal = 16.dp, vertical = 4.dp)
        ) {
            Text(
                text = "Người đã bày tỏ cảm xúc (${allReactors.size})",
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(10.dp))

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = selectedFilter == "ALL",
                        onClick = { selectedFilter = "ALL" },
                        label = { Text("Tất cả (${allReactors.size})", fontSize = 12.sp) }
                    )
                }
                items(reactionEntries.entries.toList()) { (emoji, ids) ->
                    FilterChip(
                        selected = selectedFilter == emoji,
                        onClick = { selectedFilter = emoji },
                        label = { Text("$emoji ${ids.size}", fontSize = 12.sp) }
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            if (shownList.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 28.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "Chưa có lượt bày tỏ cảm xúc nào",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp
                    )
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    items(shownList, key = { "${it.first}_${it.second}" }) { (uid, emoji) ->
                        val user = userMap[uid]
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    onDismiss()
                                    onOpenProfile(uid)
                                }
                                .padding(vertical = 4.dp)
                        ) {
                            Box(contentAlignment = Alignment.BottomEnd) {
                                UserAvatarView(
                                    avatarData = user?.avatarUrl ?: "😀",
                                    size = 42.dp,
                                    emojiFontSize = 18.sp
                                )
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surface,
                                    shadowElevation = 2.dp
                                ) {
                                    Text(
                                        text = emoji,
                                        fontSize = 12.sp,
                                        modifier = Modifier.padding(2.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = user?.displayName ?: "Thành viên",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    VerifiedBadgeIcon(isVerified = verifiedMap[uid]?.isVerified == true, size = 14.dp)
                                }
                                if (user != null && user.username.isNotBlank()) {
                                    Text(
                                        text = "@${user.username}",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Icon(
                                Icons.Default.ChevronRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

// =============================================================================
// 2. BÌNH CHỌN (POLL) NGAY TRÊN BẢNG TIN
// =============================================================================

@Composable
fun FeedPollCard(
    poll: FeedPollData,
    currentUserId: String,
    onVote: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val totalVotes = poll.options.sumOf { it.voterIds.size }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Poll, contentDescription = null, tint = FacebookBlue, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = poll.question,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            poll.options.forEach { opt ->
                val isSelected = opt.voterIds.contains(currentUserId)
                val pct = if (totalVotes > 0) (opt.voterIds.size * 100) / totalVotes else 0
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isSelected) FacebookBlue.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, if (isSelected) FacebookBlue else MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onVote(opt.id) }
                ) {
                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (isSelected) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                contentDescription = null,
                                tint = if (isSelected) FacebookBlue else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = opt.text,
                                fontSize = 13.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "${opt.voterIds.size} ($pct%)",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isSelected) FacebookBlue else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (totalVotes > 0) {
                            Spacer(Modifier.height(4.dp))
                            LinearProgressIndicator(
                                progress = { opt.voterIds.size.toFloat() / totalVotes.toFloat() },
                                color = if (isSelected) FacebookBlue else IndigoPrimary.copy(alpha = 0.55f),
                                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(4.dp))
                            )
                        }
                    }
                }
            }
            Text(
                text = "$totalVotes lượt bình chọn • Nhấn để chọn/đổi phiếu",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

// =============================================================================
// 3. GẮN THẺ BẠN BÈ ("CÙNG VỚI...") KHI ĐĂNG BÀI
// =============================================================================

@Composable
fun TagFriendsPickerDialog(
    friends: List<UserAccount>,
    initialSelectedIds: Set<String>,
    onDismiss: () -> Unit,
    onConfirm: (List<UserAccount>) -> Unit
) {
    var selected by remember { mutableStateOf(initialSelectedIds) }
    var search by remember { mutableStateOf("") }
    val filtered = remember(friends, search) {
        val q = search.trim()
        if (q.isBlank()) friends
        else friends.filter { it.displayName.contains(q, true) || it.username.contains(q, true) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Gắn thẻ bạn bè", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Tìm bạn bè...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (filtered.isEmpty()) {
                    Text(
                        "Không có bạn bè để gắn thẻ.",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .heightIn(max = 280.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        filtered.forEach { friend ->
                            val checked = selected.contains(friend.id)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        selected = if (checked) selected - friend.id else (selected + friend.id)
                                    }
                                    .padding(vertical = 4.dp)
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = {
                                        selected = if (it) selected + friend.id else selected - friend.id
                                    }
                                )
                                UserAvatarView(avatarData = friend.avatarUrl, size = 32.dp, emojiFontSize = 14.sp)
                                Spacer(Modifier.width(8.dp))
                                Text(friend.displayName, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(friends.filter { selected.contains(it.id) }) },
                colors = ButtonDefaults.buttonColors(containerColor = FacebookBlue)
            ) { Text("Xong (${selected.size})") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Hủy") }
        }
    )
}

// =============================================================================
// 4. DANH SÁCH BẠN CHUNG & LƯỚI ẢNH 3 CỘT TRANG CÁ NHÂN
// =============================================================================

@Composable
fun MutualFriendsDialog(
    mutualFriends: List<UserAccount>,
    verifiedMap: Map<String, UserSocialMeta>,
    onOpenProfile: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Bạn chung (${mutualFriends.size})", fontWeight = FontWeight.Bold) },
        text = {
            if (mutualFriends.isEmpty()) {
                Text("Chưa có bạn chung nào.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
            } else {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    mutualFriends.forEach { u ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    onDismiss()
                                    onOpenProfile(u.id)
                                }
                                .padding(vertical = 4.dp)
                        ) {
                            UserAvatarView(avatarData = u.avatarUrl, size = 36.dp, emojiFontSize = 16.sp)
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(u.displayName, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                    VerifiedBadgeIcon(isVerified = verifiedMap[u.id]?.isVerified == true, size = 13.dp)
                                }
                                Text("@${u.username}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Đóng") }
        }
    )
}

@Composable
fun ProfilePhotosGrid(
    images: List<String>,
    onOpenImages: (List<String>, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    if (images.isEmpty()) {
        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 28.dp)
            ) {
                Icon(Icons.Default.PhotoLibrary, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(34.dp))
                Spacer(Modifier.height(6.dp))
                Text("Chưa có ảnh nào được đăng", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        return
    }

    val rows = remember(images) { images.chunked(3) }
    Column(
        verticalArrangement = Arrangement.spacedBy(3.dp),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
    ) {
        rows.forEachIndexed { rowIdx, rowImgs ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                rowImgs.forEachIndexed { colIdx, img ->
                    val globalIdx = rowIdx * 3 + colIdx
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(6.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .clickable { onOpenImages(images, globalIdx) }
                    ) {
                        Base64ImageView(
                            imageData = img,
                            contentDescription = "Ảnh $globalIdx",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
                repeat(3 - rowImgs.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

// =============================================================================
// 5. TIN NỔI BẬT (STORY HIGHLIGHTS) TRÊN TRANG CÁ NHÂN
// =============================================================================

@Composable
fun StoryHighlightsRow(
    highlights: List<StoryHighlight>,
    isSelf: Boolean,
    onOpenHighlight: (StoryHighlight) -> Unit,
    modifier: Modifier = Modifier
) {
    if (highlights.isEmpty()) return

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 6.dp)
    ) {
        Text(
            text = "Tin nổi bật",
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(8.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(highlights, key = { it.id }) { item ->
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .width(68.dp)
                        .clickable { onOpenHighlight(item) }
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(62.dp)
                            .clip(CircleShape)
                            .border(2.dp, FacebookBlue, CircleShape)
                            .padding(3.dp)
                            .clip(CircleShape)
                            .background(Color(item.bgColorHex))
                    ) {
                        if (item.imageUrl.isNotBlank()) {
                            Base64ImageView(
                                imageData = item.imageUrl,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Text(
                                text = item.textContent.ifBlank { "⭐" }.take(10),
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(4.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = item.title,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
fun HighlightViewerDialog(
    highlight: StoryHighlight,
    canDelete: Boolean,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(highlight.bgColorHex))
        ) {
            if (highlight.imageUrl.isNotBlank()) {
                Base64ImageView(
                    imageData = highlight.imageUrl,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            }
            if (highlight.textContent.isNotBlank()) {
                Surface(
                    color = if (highlight.imageUrl.isNotBlank()) Color.Black.copy(alpha = 0.5f) else Color.Transparent,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp)
                ) {
                    Text(
                        text = highlight.textContent,
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(12.dp)
            ) {
                Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = AmberAccent, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = highlight.title,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    modifier = Modifier.weight(1f)
                )
                if (canDelete) {
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Default.Delete, contentDescription = "Xóa", tint = Color.White)
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Đóng", tint = Color.White)
                }
            }
        }
    }
}

// =============================================================================
// 6. BỘ STICKER NHANH CHO CHAT & BÌNH LUẬN
// =============================================================================

@Composable
fun StickerPickerRow(
    onSelectSticker: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(V7_STICKER_PACK) { sticker ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .size(40.dp)
                        .clickable { onSelectSticker(sticker) }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(sticker, fontSize = 22.sp)
                    }
                }
            }
        }
    }
}

// =============================================================================
// 7. NHẮC SINH NHẬT BẠN BÈ & KỶ NIỆM "NGÀY NÀY NĂM XƯA"
// =============================================================================

@Composable
fun BirthdayAndMemoriesSection(
    currentUser: UserAccount,
    allUsers: List<UserAccount>,
    allPosts: List<SocialPost>,
    onWishBirthday: (UserAccount) -> Unit,
    onOpenMemoryPost: (SocialPost) -> Unit,
    modifier: Modifier = Modifier
) {
    val todayCal = remember { Calendar.getInstance() }
    val todayDay = todayCal.get(Calendar.DAY_OF_MONTH)
    val todayMonth = todayCal.get(Calendar.MONTH) + 1
    val todayYear = todayCal.get(Calendar.YEAR)

    val birthdayFriends = remember(allUsers, currentUser.friendIds, todayDay, todayMonth) {
        allUsers.filter { u ->
            u.id != currentUser.id &&
                currentUser.friendIds.contains(u.id) &&
                u.birthday.isNotBlank() &&
                matchesBirthdayDayMonth(u.birthday, todayDay, todayMonth)
        }
    }

    val memoryPosts = remember(allPosts, currentUser.id, todayDay, todayMonth, todayYear) {
        val postCal = Calendar.getInstance()
        allPosts.filter { p ->
            if (p.authorId != currentUser.id || p.timestamp <= 0L) return@filter false
            postCal.timeInMillis = p.timestamp
            val pDay = postCal.get(Calendar.DAY_OF_MONTH)
            val pMonth = postCal.get(Calendar.MONTH) + 1
            val pYear = postCal.get(Calendar.YEAR)
            pDay == todayDay && ((pYear < todayYear && pMonth == todayMonth) || (pYear == todayYear && pMonth < todayMonth))
        }.take(2)
    }

    if (birthdayFriends.isEmpty() && memoryPosts.isEmpty()) return

    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        birthdayFriends.forEach { friend ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFFFDF2F8),
                border = BorderStroke(1.dp, Color(0xFFFBCFE8)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(10.dp)
                ) {
                    Text("🎂", fontSize = 26.sp)
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Hôm nay là sinh nhật của ${friend.displayName}!",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = Color(0xFF9D174D)
                        )
                        Text(
                            text = "Gửi lời chúc mừng ngay trên bảng tin hoặc tin nhắn",
                            fontSize = 11.sp,
                            color = Color(0xFFBE185D)
                        )
                    }
                    Button(
                        onClick = { onWishBirthday(friend) },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDB2777)),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Text("Chúc mừng", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        memoryPosts.forEach { mem ->
            val dateStr = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date(mem.timestamp))
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = FacebookBlue.copy(alpha = 0.08f),
                border = BorderStroke(1.dp, FacebookBlue.copy(alpha = 0.25f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenMemoryPost(mem) }
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(10.dp)
                ) {
                    Icon(Icons.Default.History, contentDescription = null, tint = FacebookBlue, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Kỷ niệm ngày này ($dateStr)",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = FacebookBlue
                        )
                        Text(
                            text = mem.content.ifBlank { "📷 Kỷ niệm hình ảnh của bạn" },
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Icon(Icons.Default.ChevronRight, contentDescription = null, tint = FacebookBlue)
                }
            }
        }
    }
}

private fun matchesBirthdayDayMonth(birthdayStr: String, day: Int, month: Int): Boolean {
    val nums = Regex("\\d+").findAll(birthdayStr).mapNotNull { it.value.toIntOrNull() }.toList()
    if (nums.size < 2) return false
    return (nums[0] == day && nums[1] == month)
}

// =============================================================================
// 8. DIALOG SỬA TIN NHẮN, CHUYỂN TIẾP TIN NHẮN & QUẢN LÝ NHÓM CHAT
// =============================================================================

@Composable
fun EditChatMessageDialog(
    initialContent: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var text by remember(initialContent) { mutableStateOf(initialContent) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Chỉnh sửa tin nhắn", fontWeight = FontWeight.Bold) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                minLines = 2,
                maxLines = 5,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                onClick = { onSave(text) },
                enabled = text.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = FacebookBlue)
            ) { Text("Lưu") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Hủy") }
        }
    )
}

@Composable
fun ForwardMessageDialog(
    friends: List<UserAccount>,
    groups: List<ChatGroup>,
    onDismiss: () -> Unit,
    onForwardToFriend: (UserAccount) -> Unit,
    onForwardToGroup: (ChatGroup) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Chuyển tiếp tin nhắn", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                if (friends.isNotEmpty()) {
                    Text("Bạn bè", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    friends.forEach { f ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onForwardToFriend(f) }
                                .padding(vertical = 5.dp)
                        ) {
                            UserAvatarView(avatarData = f.avatarUrl, size = 34.dp, emojiFontSize = 15.sp)
                            Spacer(Modifier.width(8.dp))
                            Text(f.displayName, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, modifier = Modifier.weight(1f))
                            Icon(Icons.Default.Send, contentDescription = null, tint = FacebookBlue, modifier = Modifier.size(16.dp))
                        }
                    }
                }
                if (groups.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text("Nhóm chat", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    groups.forEach { g ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onForwardToGroup(g) }
                                .padding(vertical = 5.dp)
                        ) {
                            Text(g.avatarEmoji, fontSize = 22.sp)
                            Spacer(Modifier.width(8.dp))
                            Text(g.name, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, modifier = Modifier.weight(1f))
                            Icon(Icons.Default.Send, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(16.dp))
                        }
                    }
                }
                if (friends.isEmpty() && groups.isEmpty()) {
                    Text("Chưa có bạn bè hoặc nhóm nào để chuyển tiếp.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Đóng") }
        }
    )
}

@Composable
fun ManageChatGroupDialog(
    group: ChatGroup,
    currentUser: UserAccount,
    allUsers: List<UserAccount>,
    canManage: Boolean,
    onDismiss: () -> Unit,
    onRename: (String, String) -> Unit,
    onAddMember: (UserAccount) -> Unit,
    onRemoveMember: (UserAccount) -> Unit
) {
    var nameInput by remember(group.id, group.name) { mutableStateOf(group.name) }
    var emojiInput by remember(group.id, group.avatarEmoji) { mutableStateOf(group.avatarEmoji) }
    val emojis = listOf("👥", "🔥", "🎮", "📚", "💼", "🎉", "💬", "⚡")
    val members = remember(allUsers, group.memberIds) { allUsers.filter { group.memberIds.contains(it.id) } }
    val addableFriends = remember(allUsers, currentUser.friendIds, group.memberIds) {
        allUsers.filter { currentUser.friendIds.contains(it.id) && !group.memberIds.contains(it.id) && !it.isBanned }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Quản lý nhóm chat", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                if (canManage) {
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        label = { Text("Tên nhóm") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(emojis) { em ->
                            FilterChip(
                                selected = emojiInput == em,
                                onClick = { emojiInput = em },
                                label = { Text(em, fontSize = 16.sp) }
                            )
                        }
                    }
                    Button(
                        onClick = { onRename(nameInput, emojiInput) },
                        enabled = nameInput.isNotBlank(),
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = FacebookBlue)
                    ) { Text("Lưu tên & biểu tượng nhóm", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                    HorizontalDivider()
                }

                Text("Thành viên (${members.size})", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                members.forEach { m ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        UserAvatarView(avatarData = m.avatarUrl, size = 30.dp, emojiFontSize = 14.sp)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (m.id == group.creatorId) "${m.displayName} (Trưởng nhóm)" else m.displayName,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        if (canManage && m.id != currentUser.id && m.id != group.creatorId) {
                            TextButton(onClick = { onRemoveMember(m) }) {
                                Text("Xóa", color = DangerRed, fontSize = 12.sp)
                            }
                        }
                    }
                }

                if (addableFriends.isNotEmpty()) {
                    HorizontalDivider()
                    Text("Thêm bạn vào nhóm", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    addableFriends.forEach { f ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            UserAvatarView(avatarData = f.avatarUrl, size = 30.dp, emojiFontSize = 14.sp)
                            Spacer(Modifier.width(8.dp))
                            Text(f.displayName, fontSize = 13.sp, modifier = Modifier.weight(1f))
                            FilledTonalButton(
                                onClick = { onAddMember(f) },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                modifier = Modifier.height(30.dp)
                            ) { Text("Thêm", fontSize = 11.sp) }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Đóng") }
        }
    )
}
