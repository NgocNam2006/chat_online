package com.calendar.io.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calendar.io.data.AppStorage
import com.calendar.io.model.UserAccount
import com.calendar.io.ui.components.Base64ImageView
import com.calendar.io.ui.components.UserAvatarView
import com.calendar.io.ui.components.encodeUriToAvatarDataUrl
import com.calendar.io.ui.components.encodeUriToPostImageDataUrl
import com.calendar.io.ui.theme.DangerRed
import com.calendar.io.ui.theme.EmeraldPrimary
import com.calendar.io.ui.theme.IndigoPrimary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ProfileScreen(
    storage: AppStorage,
    currentUser: UserAccount,
    targetUserId: String,
    onBack: (() -> Unit)? = null,
    onOpenSettings: () -> Unit = {},
    onStartPrivateChat: (UserAccount) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val allUsers by storage.observeAllUsers().collectAsState(initial = emptyList())
    val allPosts by storage.observeSocialPosts().collectAsState(initial = emptyList())
    val friendRequests by storage.observeFriendRequests(currentUser.id).collectAsState(initial = emptyList())

    val liveSelf = remember(allUsers, currentUser) {
        allUsers.find { it.id == currentUser.id } ?: currentUser
    }
    val profileUser = remember(allUsers, targetUserId, liveSelf) {
        if (targetUserId == currentUser.id) liveSelf
        else allUsers.find { it.id == targetUserId }
    }

    if (profileUser == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = IndigoPrimary)
        }
        return
    }

    val isSelf = profileUser.id == liveSelf.id
    val isFriend = liveSelf.friendIds.contains(profileUser.id)
    val isFollowing = profileUser.followerIds.contains(liveSelf.id)
    val totalFollowers = profileUser.followerIds.size + profileUser.boostedFollowers
    val isBlockedByMe = liveSelf.blockedIds.contains(profileUser.id)
    val isBlockedByThem = profileUser.blockedIds.contains(liveSelf.id)
    val incomingReq = friendRequests.find { it.fromUserId == profileUser.id && it.toUserId == liveSelf.id && it.status == "PENDING" }
    val outgoingReq = friendRequests.find { it.fromUserId == liveSelf.id && it.toUserId == profileUser.id && it.status == "PENDING" }

    val blockedUsersList = remember(allUsers, liveSelf.blockedIds) {
        allUsers.filter { liveSelf.blockedIds.contains(it.id) }
    }

    val userPosts = remember(allPosts, profileUser.id) {
        allPosts.filter { it.authorId == profileUser.id }
    }
    var postFilterTab by remember { mutableIntStateOf(0) }
    val displayedPosts = remember(userPosts, postFilterTab) {
        if (postFilterTab == 1) userPosts.filter { it.imageUrl.isNotBlank() } else userPosts
    }

    var showQuickEditDialog by remember { mutableStateOf(false) }

    val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null && isSelf) {
            scope.launch {
                val encoded = withContext(Dispatchers.IO) { encodeUriToPostImageDataUrl(context, uri, 900) }
                if (encoded != null) {
                    storage.updateExtendedProfileOnline(
                        user = liveSelf,
                        displayName = liveSelf.displayName,
                        avatarUrl = liveSelf.avatarUrl,
                        coverUrl = encoded,
                        thoughtNote = liveSelf.thoughtNote,
                        bio = liveSelf.bio,
                        currentCity = liveSelf.currentCity,
                        hometown = liveSelf.hometown,
                        relationshipStatus = liveSelf.relationshipStatus,
                        education = liveSelf.education,
                        gender = liveSelf.gender,
                        birthday = liveSelf.birthday,
                        socialLinks = liveSelf.socialLinks
                    )
                    Toast.makeText(context, "Đã cập nhật ảnh bìa!", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null && isSelf) {
            scope.launch {
                val encoded = withContext(Dispatchers.IO) { encodeUriToAvatarDataUrl(context, uri) }
                if (encoded != null) {
                    storage.updateExtendedProfileOnline(
                        user = liveSelf,
                        displayName = liveSelf.displayName,
                        avatarUrl = encoded,
                        coverUrl = liveSelf.coverUrl,
                        thoughtNote = liveSelf.thoughtNote,
                        bio = liveSelf.bio,
                        currentCity = liveSelf.currentCity,
                        hometown = liveSelf.hometown,
                        relationshipStatus = liveSelf.relationshipStatus,
                        education = liveSelf.education,
                        gender = liveSelf.gender,
                        birthday = liveSelf.birthday,
                        socialLinks = liveSelf.socialLinks
                    )
                    Toast.makeText(context, "Đã cập nhật ảnh đại diện!", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent),
        contentPadding = PaddingValues(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (onBack != null) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Quay lại")
                    }
                    Text(
                        text = profileUser.displayName,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp
                    )
                }
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(2.dp),
                modifier = Modifier.padding(horizontal = 12.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(235.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(165.dp)
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(Color(0xFF94A3B8), Color(0xFFCBD5E1))
                                    )
                                )
                        ) {
                            if (profileUser.coverUrl.isNotBlank()) {
                                Base64ImageView(
                                    imageData = profileUser.coverUrl,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            if (isSelf) {
                                Surface(
                                    shape = CircleShape,
                                    color = Color.White.copy(alpha = 0.9f),
                                    shadowElevation = 2.dp,
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(10.dp)
                                        .size(34.dp)
                                        .clickable { coverPicker.launch("image/*") }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            Icons.Default.PhotoCamera,
                                            contentDescription = "Đổi ảnh bìa",
                                            tint = Color(0xFF334155),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }

                        Column(
                            modifier = Modifier.align(Alignment.BottomCenter),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = Color.White,
                                shadowElevation = 4.dp,
                                modifier = Modifier
                                    .offset(y = 10.dp)
                                    .clickable(enabled = isSelf) { showQuickEditDialog = true }
                            ) {
                                Text(
                                    text = profileUser.thoughtNote.ifBlank {
                                        if (isSelf) "Chia sẻ suy nghĩ..." else "Đang hoạt động"
                                    },
                                    fontSize = 11.sp,
                                    color = Color(0xFF475569),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                )
                            }

                            Box(contentAlignment = Alignment.BottomEnd) {
                                Box(
                                    modifier = Modifier
                                        .size(116.dp)
                                        .clip(CircleShape)
                                        .border(4.dp, Color.White, CircleShape)
                                ) {
                                    UserAvatarView(
                                        avatarData = profileUser.avatarUrl,
                                        size = 116.dp,
                                        emojiFontSize = 48.sp
                                    )
                                }
                                if (isSelf) {
                                    Surface(
                                        shape = CircleShape,
                                        color = Color(0xFFE2E8F0),
                                        shadowElevation = 2.dp,
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clickable { avatarPicker.launch("image/*") }
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                Icons.Default.PhotoCamera,
                                                contentDescription = "Đổi avatar",
                                                tint = Color(0xFF0F172A),
                                                modifier = Modifier.size(17.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = profileUser.displayName,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF0F172A)
                    )
                    Text(
                        text = "@${profileUser.username}",
                        fontSize = 12.sp,
                        color = Color(0xFF64748B)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "${profileUser.friendIds.size} bạn bè",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF475569)
                        )
                        Text(
                            text = "•",
                            fontSize = 13.sp,
                            color = Color(0xFF94A3B8)
                        )
                        Text(
                            text = "$totalFollowers người theo dõi",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = IndigoPrimary
                        )
                    }

                    if (profileUser.bio.isNotBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = profileUser.bio,
                            fontSize = 13.sp,
                            color = Color(0xFF334155),
                            modifier = Modifier.padding(horizontal = 20.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    if (isSelf) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { showQuickEditDialog = true },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1877F2))
                            ) {
                                Icon(Icons.Default.EditNote, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Sửa giới thiệu", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }
                            Button(
                                onClick = onOpenSettings,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFFE2E8F0),
                                    contentColor = Color(0xFF0F172A)
                                )
                            ) {
                                Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Chỉnh sửa trang cá nhân", fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // Nút Theo dõi / Đang theo dõi
                            if (!isBlockedByMe && !isBlockedByThem) {
                                Button(
                                    onClick = {
                                        scope.launch {
                                            storage.toggleFollowUserOnline(liveSelf, profileUser.id)
                                                .onSuccess { nowFollowing ->
                                                    Toast.makeText(
                                                        context,
                                                        if (nowFollowing) "Đã theo dõi ${profileUser.displayName}"
                                                        else "Đã bỏ theo dõi ${profileUser.displayName}",
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                }
                                                .onFailure {
                                                    Toast.makeText(context, it.message ?: "Lỗi thao tác", Toast.LENGTH_SHORT).show()
                                                }
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (isFollowing) Color(0xFFE2E8F0) else IndigoPrimary,
                                        contentColor = if (isFollowing) Color(0xFF0F172A) else Color.White
                                    )
                                ) {
                                    Icon(
                                        imageVector = if (isFollowing) Icons.Default.Check else Icons.Default.RssFeed,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (isFollowing) "Đang theo dõi" else "Theo dõi",
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                when {
                                    isBlockedByMe -> {
                                        Button(
                                            onClick = {
                                                scope.launch {
                                                    storage.unblockUserOnline(liveSelf.id, profileUser.id)
                                                    Toast.makeText(context, "Đã bỏ chặn ${profileUser.displayName}", Toast.LENGTH_SHORT).show()
                                                }
                                            },
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = DangerRed)
                                        ) {
                                            Icon(Icons.Default.LockOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Bỏ chặn người này", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    isFriend -> {
                                        Button(
                                            onClick = {
                                                scope.launch {
                                                    storage.unfriendUserOnline(liveSelf.id, profileUser.id)
                                                    Toast.makeText(context, "Đã hủy kết bạn", Toast.LENGTH_SHORT).show()
                                                }
                                            },
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = Color(0xFFE2E8F0),
                                                contentColor = Color(0xFF0F172A)
                                            )
                                        ) {
                                            Icon(Icons.Default.HowToReg, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Bạn bè", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    incomingReq != null -> {
                                        Button(
                                            onClick = {
                                                scope.launch {
                                                    storage.acceptFriendRequestOnline(incomingReq, liveSelf)
                                                    Toast.makeText(context, "Hai bạn đã trở thành bạn bè!", Toast.LENGTH_SHORT).show()
                                                }
                                            },
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1877F2))
                                        ) {
                                            Icon(Icons.Default.PersonAddAlt1, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Chấp nhận", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                        }
                                    }
                                    outgoingReq != null -> {
                                        Button(
                                            onClick = {
                                                scope.launch {
                                                    storage.cancelOrDeclineFriendRequestOnline(outgoingReq.id)
                                                    Toast.makeText(context, "Đã hủy lời mời kết bạn", Toast.LENGTH_SHORT).show()
                                                }
                                            },
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = Color(0xFFE2E8F0),
                                                contentColor = Color(0xFF475569)
                                            )
                                        ) {
                                            Icon(Icons.Default.ScheduleSend, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Đã gửi lời mời", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                        }
                                    }
                                    else -> {
                                        Button(
                                            onClick = {
                                                scope.launch {
                                                    storage.sendFriendRequestOnline(liveSelf, profileUser.id)
                                                        .onSuccess { Toast.makeText(context, "Đã gửi lời mời kết bạn!", Toast.LENGTH_SHORT).show() }
                                                        .onFailure { Toast.makeText(context, it.message ?: "Không thể gửi lời mời", Toast.LENGTH_SHORT).show() }
                                                }
                                            },
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1877F2))
                                        ) {
                                            Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Thêm bạn bè", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }

                                if (!isBlockedByMe) {
                                    val canMessage = isFriend && !isBlockedByThem
                                    Button(
                                        onClick = {
                                            when {
                                                isBlockedByThem -> Toast.makeText(context, "Bạn không thể nhắn tin riêng cho người dùng này", Toast.LENGTH_SHORT).show()
                                                isFriend -> onStartPrivateChat(profileUser)
                                                else -> Toast.makeText(context, "Bạn cần kết bạn với ${profileUser.displayName} trước khi nhắn tin!", Toast.LENGTH_SHORT).show()
                                            }
                                        },
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (canMessage) EmeraldPrimary else Color(0xFFF1F5F9),
                                            contentColor = if (canMessage) Color.White else Color(0xFF94A3B8)
                                        )
                                    ) {
                                        Icon(
                                            imageVector = if (canMessage) Icons.Default.Chat else Icons.Default.Lock,
                                            contentDescription = null,
                                            modifier = Modifier.size(17.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Nhắn tin", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }

                            if (!isBlockedByMe) {
                                OutlinedButton(
                                    onClick = {
                                        scope.launch {
                                            storage.blockUserOnline(liveSelf.id, profileUser.id)
                                            Toast.makeText(
                                                context,
                                                "Đã chặn ${profileUser.displayName} nhắn tin riêng",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(Icons.Default.Block, contentDescription = null, tint = DangerRed, modifier = Modifier.size(17.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Chặn nhắn tin riêng", color = DangerRed, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = postFilterTab == 0,
                            onClick = { postFilterTab = 0 },
                            label = { Text("Tất cả (${userPosts.size})", fontWeight = FontWeight.Bold) }
                        )
                        FilterChip(
                            selected = postFilterTab == 1,
                            onClick = { postFilterTab = 1 },
                            label = { Text("Ảnh", fontWeight = FontWeight.Bold) }
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                }
            }
        }

        if (isSelf && blockedUsersList.isNotEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    elevation = CardDefaults.cardElevation(2.dp),
                    modifier = Modifier.padding(horizontal = 12.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Danh sách đã chặn nhắn riêng (${blockedUsersList.size})",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = DangerRed
                        )
                        blockedUsersList.forEach { blockedUser ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                UserAvatarView(avatarData = blockedUser.avatarUrl, size = 36.dp, emojiFontSize = 16.sp)
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = blockedUser.displayName,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedButton(
                                    onClick = {
                                        scope.launch {
                                            storage.unblockUserOnline(liveSelf.id, blockedUser.id)
                                            Toast.makeText(context, "Đã bỏ chặn ${blockedUser.displayName}", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                                ) {
                                    Text("Bỏ chặn", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(2.dp),
                modifier = Modifier.padding(horizontal = 12.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Xem nhanh", fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
                        if (isSelf) {
                            Text(
                                text = "Chỉnh sửa",
                                color = Color(0xFF1877F2),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.clickable { showQuickEditDialog = true }
                            )
                        }
                    }

                    if (profileUser.currentCity.isNotBlank()) {
                        ProfileInfoLine(Icons.Default.LocationOn, "Sống tại ${profileUser.currentCity}")
                    }
                    if (profileUser.hometown.isNotBlank()) {
                        ProfileInfoLine(Icons.Default.Home, "Đến từ ${profileUser.hometown}")
                    }
                    if (profileUser.relationshipStatus.isNotBlank()) {
                        ProfileInfoLine(Icons.Default.FavoriteBorder, profileUser.relationshipStatus)
                    }
                    if (profileUser.education.isNotBlank()) {
                        ProfileInfoLine(Icons.Default.School, "Học tại ${profileUser.education}")
                    }
                    if (profileUser.birthday.isNotBlank()) {
                        ProfileInfoLine(Icons.Default.Cake, "Sinh nhật ${profileUser.birthday}")
                    }
                    ProfileInfoLine(Icons.Default.Person, "Giới tính: ${profileUser.gender}")

                    profileUser.socialLinks.forEach { link ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable {
                                val url = if (link.startsWith("http")) link else "https://$link"
                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                            }
                        ) {
                            Icon(Icons.Default.Link, contentDescription = null, tint = Color(0xFF64748B), modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(link, color = Color(0xFF1877F2), fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = if (isSelf) "Quản lý bài viết của bạn (${displayedPosts.size})"
                else "Bài viết của ${profileUser.displayName} (${displayedPosts.size})",
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = Color(0xFF0F172A),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
            )
        }

        if (displayedPosts.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    modifier = Modifier.padding(horizontal = 12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Chưa có bài viết nào", color = Color.Gray, fontSize = 13.sp)
                    }
                }
            }
        } else {
            items(displayedPosts, key = { it.id }) { post ->
                Box(modifier = Modifier.padding(horizontal = 12.dp)) {
                    SocialPostCard(
                        post = post,
                        currentUser = liveSelf,
                        onClickAuthor = {},
                        onToggleLike = { scope.launch { storage.toggleLikePostOnline(post, liveSelf) } },
                        onOpenComments = {},
                        onSharePost = {
                            scope.launch {
                                storage.shareSocialPostOnline(post, liveSelf)
                                    .onSuccess { Toast.makeText(context, "Đã chia sẻ bài viết!", Toast.LENGTH_SHORT).show() }
                            }
                        },
                        onDeletePost = {
                            scope.launch {
                                storage.deleteSocialPostOnline(post.id)
                                Toast.makeText(context, "Đã xóa bài viết khỏi trang cá nhân", Toast.LENGTH_SHORT).show()
                            }
                        }
                    )
                }
            }
        }
    }

    if (showQuickEditDialog && isSelf) {
        QuickIntroEditDialog(
            user = liveSelf,
            onDismiss = { showQuickEditDialog = false },
            onSave = { thought, city, home, relation, edu ->
                scope.launch {
                    storage.updateExtendedProfileOnline(
                        user = liveSelf,
                        displayName = liveSelf.displayName,
                        avatarUrl = liveSelf.avatarUrl,
                        coverUrl = liveSelf.coverUrl,
                        thoughtNote = thought,
                        bio = liveSelf.bio,
                        currentCity = city,
                        hometown = home,
                        relationshipStatus = relation,
                        education = edu,
                        gender = liveSelf.gender,
                        birthday = liveSelf.birthday,
                        socialLinks = liveSelf.socialLinks
                    )
                    showQuickEditDialog = false
                    Toast.makeText(context, "Đã cập nhật giới thiệu trang cá nhân!", Toast.LENGTH_SHORT).show()
                }
            }
        )
    }
}

@Composable
private fun ProfileInfoLine(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = Color(0xFF64748B), modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.width(10.dp))
        Text(text = text, fontSize = 14.sp, color = Color(0xFF0F172A))
    }
}

@Composable
private fun QuickIntroEditDialog(
    user: UserAccount,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, String) -> Unit
) {
    var thought by remember { mutableStateOf(user.thoughtNote) }
    var city by remember { mutableStateOf(user.currentCity) }
    var hometown by remember { mutableStateOf(user.hometown) }
    var relation by remember { mutableStateOf(user.relationshipStatus) }
    var education by remember { mutableStateOf(user.education) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Chỉnh sửa giới thiệu & suy nghĩ", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = thought,
                    onValueChange = { if (it.length <= 40) thought = it },
                    label = { Text("Chia sẻ suy nghĩ (trên Avatar)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = city,
                    onValueChange = { city = it },
                    label = { Text("Sống tại (vd: An Nhơn)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = hometown,
                    onValueChange = { hometown = it },
                    label = { Text("Đến từ (vd: An Nhơn)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = relation,
                    onValueChange = { relation = it },
                    label = { Text("Tình trạng quan hệ (vd: Độc thân)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = education,
                    onValueChange = { education = it },
                    label = { Text("Học vấn / Trường học") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(thought, city, hometown, relation, education) },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1877F2))
            ) {
                Text("Lưu", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Hủy") }
        }
    )
}
