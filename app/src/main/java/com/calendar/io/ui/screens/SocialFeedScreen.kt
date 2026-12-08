package com.calendar.io.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calendar.io.data.AppStorage
import com.calendar.io.data.UpgradeRepository
import com.calendar.io.model.SocialPost
import com.calendar.io.model.UserAccount
import com.calendar.io.model.UserRole
import com.calendar.io.ui.components.Base64ImageView
import com.calendar.io.ui.components.UserAvatarView
import com.calendar.io.ui.components.encodeUriToPostImageDataUrl
import com.calendar.io.ui.theme.AmberAccent
import com.calendar.io.ui.theme.DangerRed
import com.calendar.io.ui.theme.IndigoPrimary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun SocialFeedScreen(
    storage: AppStorage,
    currentUser: UserAccount,
    onOpenUserProfile: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val posts by storage.observeSocialPosts().collectAsState(initial = emptyList())
    val allUsers by storage.observeAllUsers().collectAsState(initial = emptyList())
    val bookmarkedIds by remember(currentUser.id) {
        UpgradeRepository.observeBookmarkedPostIds(currentUser.id)
    }.collectAsState(initial = emptySet())

    var searchQuery by remember { mutableStateOf("") }
    var onlyBookmarked by remember { mutableStateOf(false) }
    var showCreatePostDialog by remember { mutableStateOf(false) }
    var activeCommentPost by remember { mutableStateOf<SocialPost?>(null) }

    val matchingUsers = remember(allUsers, searchQuery, currentUser.id, currentUser.blockedIds) {
        val q = searchQuery.trim()
        if (q.isBlank()) emptyList()
        else allUsers.filter { u ->
            u.id != currentUser.id &&
                !currentUser.blockedIds.contains(u.id) &&
                (u.displayName.contains(q, ignoreCase = true) || u.username.contains(q, ignoreCase = true))
        }.take(6)
    }

    val filteredPosts = remember(posts, searchQuery, onlyBookmarked, bookmarkedIds, currentUser.blockedIds) {
        val q = searchQuery.trim()
        posts.filter { post ->
            if (currentUser.blockedIds.contains(post.authorId)) return@filter false
            if (onlyBookmarked && !bookmarkedIds.contains(post.id)) return@filter false
            if (q.isBlank()) true
            else post.content.contains(q, ignoreCase = true) ||
                post.authorName.contains(q, ignoreCase = true)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Thanh tìm kiếm bài viết / thành viên + Lọc bài viết đã lưu
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Tìm bài viết hoặc @người dùng...", fontSize = 13.sp) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(19.dp)) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Default.Close, contentDescription = "Xóa", modifier = Modifier.size(17.dp))
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = Color.White,
                            unfocusedContainerColor = Color.White
                        ),
                        modifier = Modifier.weight(1f)
                    )

                    FilterChip(
                        selected = onlyBookmarked,
                        onClick = { onlyBookmarked = !onlyBookmarked },
                        leadingIcon = {
                            Icon(
                                imageVector = if (onlyBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                contentDescription = null,
                                tint = if (onlyBookmarked) AmberAccent else Color(0xFF475569),
                                modifier = Modifier.size(17.dp)
                            )
                        },
                        label = { Text("Đã lưu", fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                    )
                }

                if (matchingUsers.isNotEmpty()) {
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        elevation = CardDefaults.cardElevation(2.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Thành viên phù hợp (${matchingUsers.size})",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF64748B)
                            )
                            matchingUsers.forEach { u ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onOpenUserProfile(u.id) }
                                        .padding(vertical = 2.dp)
                                ) {
                                    UserAvatarView(avatarData = u.avatarUrl, size = 30.dp, emojiFontSize = 14.sp)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(u.displayName, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("@${u.username}", fontSize = 12.sp, color = Color(0xFF64748B))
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
                elevation = CardDefaults.cardElevation(2.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    UserAvatarView(
                        avatarData = currentUser.avatarUrl,
                        size = 42.dp,
                        emojiFontSize = 18.sp,
                        modifier = Modifier.clickable { onOpenUserProfile(currentUser.id) }
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color(0xFFF1F5F9),
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .clickable { showCreatePostDialog = true }
                    ) {
                        Box(
                            contentAlignment = Alignment.CenterStart,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        ) {
                            Text(
                                text = "Bạn đang nghĩ gì?",
                                color = Color(0xFF475569),
                                fontSize = 14.sp
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    IconButton(onClick = { showCreatePostDialog = true }) {
                        Icon(
                            imageVector = Icons.Default.Image,
                            contentDescription = "Đăng ảnh",
                            tint = Color(0xFF16A34A),
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
            }
        }

        if (filteredPosts.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.Default.DynamicFeed,
                            contentDescription = null,
                            tint = Color(0xFF94A3B8),
                            modifier = Modifier.size(42.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = when {
                                onlyBookmarked -> "Bạn chưa lưu bài viết nào"
                                searchQuery.isNotBlank() -> "Không tìm thấy bài viết phù hợp"
                                else -> "Chưa có bài viết nào trên bảng tin"
                            },
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF475569)
                        )
                        Text(
                            text = when {
                                onlyBookmarked -> "Nhấn biểu tượng dấu trang trên bài viết để lưu lại xem sau!"
                                searchQuery.isNotBlank() -> "Thử tìm kiếm với từ khóa khác."
                                else -> "Hãy là người đầu tiên chia sẻ trạng thái hoặc hình ảnh!"
                            },
                            fontSize = 12.sp,
                            color = Color(0xFF94A3B8)
                        )
                    }
                }
            }
        } else {
            items(filteredPosts, key = { it.id }) { post ->
                val isBookmarked = bookmarkedIds.contains(post.id)
                SocialPostCard(
                    post = post,
                    currentUser = currentUser,
                    onClickAuthor = { onOpenUserProfile(post.authorId) },
                    onToggleLike = { scope.launch { storage.toggleLikePostOnline(post, currentUser) } },
                    onOpenComments = { activeCommentPost = post },
                    onSharePost = {
                        scope.launch {
                            storage.shareSocialPostOnline(post, currentUser)
                                .onSuccess { Toast.makeText(context, "Đã chia sẻ bài viết lên bảng tin!", Toast.LENGTH_SHORT).show() }
                                .onFailure { Toast.makeText(context, it.message ?: "Lỗi chia sẻ", Toast.LENGTH_SHORT).show() }
                        }
                    },
                    onDeletePost = {
                        scope.launch {
                            storage.deleteSocialPostOnline(post.id)
                            Toast.makeText(context, "Đã xóa bài viết", Toast.LENGTH_SHORT).show()
                        }
                    },
                    isBookmarked = isBookmarked,
                    onToggleBookmark = {
                        scope.launch {
                            UpgradeRepository.toggleBookmarkPost(
                                userId = currentUser.id,
                                postId = post.id,
                                currentlyBookmarked = isBookmarked
                            )
                            Toast.makeText(
                                context,
                                if (isBookmarked) "Đã bỏ lưu bài viết" else "Đã lưu bài viết",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                )
            }
        }
    }

    if (showCreatePostDialog) {
        CreatePostDialog(
            currentUser = currentUser,
            onDismiss = { showCreatePostDialog = false },
            onPublish = { text, imageBase64 ->
                scope.launch {
                    storage.createSocialPostOnline(currentUser, text, imageBase64)
                        .onSuccess {
                            showCreatePostDialog = false
                            Toast.makeText(context, "Đã đăng bài viết!", Toast.LENGTH_SHORT).show()
                        }
                        .onFailure {
                            Toast.makeText(context, it.message ?: "Lỗi đăng bài", Toast.LENGTH_SHORT).show()
                        }
                }
            }
        )
    }

    if (activeCommentPost != null) {
        PostCommentsDialog(
            storage = storage,
            post = activeCommentPost!!,
            currentUser = currentUser,
            onDismiss = { activeCommentPost = null },
            onOpenProfile = { uid ->
                activeCommentPost = null
                onOpenUserProfile(uid)
            }
        )
    }
}

@Composable
fun SocialPostCard(
    post: SocialPost,
    currentUser: UserAccount,
    onClickAuthor: () -> Unit,
    onToggleLike: () -> Unit,
    onOpenComments: () -> Unit,
    onSharePost: () -> Unit = {},
    onDeletePost: () -> Unit,
    isBookmarked: Boolean = false,
    onToggleBookmark: (() -> Unit)? = null
) {
    val isLiked = post.likedBy.contains(currentUser.id)
    val totalLikes = post.likedBy.size + post.boostedLikes
    val canDelete = post.authorId == currentUser.id || currentUser.role == UserRole.ADMIN
    var showMenu by remember { mutableStateOf(false) }

    val timeStr = remember(post.timestamp) {
        SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).format(Date(post.timestamp))
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(2.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                UserAvatarView(
                    avatarData = post.authorAvatar,
                    size = 42.dp,
                    emojiFontSize = 18.sp,
                    modifier = Modifier.clickable { onClickAuthor() }
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onClickAuthor() }
                ) {
                    Text(
                        text = post.authorName,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = Color(0xFF0F172A)
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "$timeStr • ",
                            fontSize = 12.sp,
                            color = Color(0xFF64748B)
                        )
                        Icon(
                            imageVector = Icons.Default.Public,
                            contentDescription = null,
                            tint = Color(0xFF64748B),
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }

                if (onToggleBookmark != null) {
                    IconButton(onClick = onToggleBookmark) {
                        Icon(
                            imageVector = if (isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                            contentDescription = "Lưu bài viết",
                            tint = if (isBookmarked) AmberAccent else Color(0xFF64748B)
                        )
                    }
                }

                if (canDelete) {
                    Box {
                        IconButton(onClick = { showMenu = true }) {
                            Icon(Icons.Default.MoreHoriz, contentDescription = "Tùy chọn", tint = Color(0xFF64748B))
                        }
                        DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                            DropdownMenuItem(
                                text = { Text("Xóa bài viết", color = DangerRed, fontWeight = FontWeight.SemiBold) },
                                leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = DangerRed) },
                                onClick = {
                                    showMenu = false
                                    onDeletePost()
                                }
                            )
                        }
                    }
                }
            }

            if (post.content.isNotBlank()) {
                Text(
                    text = post.content,
                    fontSize = 14.sp,
                    color = Color(0xFF0F172A),
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
                )
            }

            if (post.imageUrl.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Base64ImageView(
                    imageData = post.imageUrl,
                    contentDescription = "Ảnh bài viết",
                    contentScale = ContentScale.FillWidth,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                )
            }

            if (totalLikes > 0 || post.commentCount > 0 || post.shareCount > 0) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (totalLikes > 0) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = CircleShape,
                                color = Color(0xFF2563EB),
                                modifier = Modifier.size(18.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Default.ThumbUp,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(11.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "$totalLikes",
                                fontSize = 12.sp,
                                color = Color(0xFF64748B)
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.width(1.dp))
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (post.commentCount > 0) {
                            Text(
                                text = "${post.commentCount} bình luận",
                                fontSize = 12.sp,
                                color = Color(0xFF64748B),
                                modifier = Modifier.clickable { onOpenComments() }
                            )
                        }
                        if (post.shareCount > 0) {
                            Text(
                                text = "${post.shareCount} chia sẻ",
                                fontSize = 12.sp,
                                color = Color(0xFF64748B)
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = Color(0xFFF1F5F9), thickness = 1.dp)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                TextButton(
                    onClick = onToggleLike,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (isLiked) Icons.Default.ThumbUp else Icons.Outlined.ThumbUp,
                        contentDescription = "Thích",
                        tint = if (isLiked) Color(0xFF2563EB) else Color(0xFF64748B),
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (isLiked) "Đã thích" else "Thích",
                        color = if (isLiked) Color(0xFF2563EB) else Color(0xFF475569),
                        fontWeight = if (isLiked) FontWeight.Bold else FontWeight.Medium,
                        fontSize = 12.sp
                    )
                }

                TextButton(
                    onClick = onOpenComments,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ChatBubbleOutline,
                        contentDescription = "Bình luận",
                        tint = Color(0xFF64748B),
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Bình luận",
                        color = Color(0xFF475569),
                        fontWeight = FontWeight.Medium,
                        fontSize = 12.sp
                    )
                }

                TextButton(
                    onClick = onSharePost,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Share,
                        contentDescription = "Chia sẻ",
                        tint = Color(0xFF64748B),
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Chia sẻ",
                        color = Color(0xFF475569),
                        fontWeight = FontWeight.Medium,
                        fontSize = 12.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun CreatePostDialog(
    currentUser: UserAccount,
    onDismiss: () -> Unit,
    onPublish: (String, String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var content by remember { mutableStateOf("") }
    var selectedImageBase64 by remember { mutableStateOf("") }
    var isSubmitting by remember { mutableStateOf(false) }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val encoded = withContext(Dispatchers.IO) {
                    encodeUriToPostImageDataUrl(context, uri)
                }
                if (encoded != null) {
                    selectedImageBase64 = encoded
                } else {
                    Toast.makeText(context, "Không đọc được ảnh đã chọn", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                UserAvatarView(avatarData = currentUser.avatarUrl, size = 36.dp, emojiFontSize = 16.sp)
                Spacer(modifier = Modifier.width(10.dp))
                Text("Tạo bài viết mới", fontWeight = FontWeight.Bold, fontSize = 17.sp)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    placeholder = { Text("${currentUser.displayName} ơi, bạn đang nghĩ gì thế?") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                )

                if (selectedImageBase64.isNotEmpty()) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Base64ImageView(
                            imageData = selectedImageBase64,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                        IconButton(
                            onClick = { selectedImageBase64 = "" },
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(4.dp)
                                .background(Color.Black.copy(alpha = 0.55f), CircleShape)
                                .size(28.dp)
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Bỏ ảnh", tint = Color.White, modifier = Modifier.size(16.dp))
                        }
                    }
                }

                OutlinedButton(
                    onClick = { imagePicker.launch("image/*") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, tint = Color(0xFF16A34A))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Thêm ảnh vào bài viết", color = Color(0xFF16A34A), fontWeight = FontWeight.SemiBold)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (isSubmitting) return@Button
                    isSubmitting = true
                    onPublish(content, selectedImageBase64)
                },
                enabled = !isSubmitting && (content.isNotBlank() || selectedImageBase64.isNotEmpty()),
                colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary)
            ) {
                Text("Đăng bài", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Hủy") }
        }
    )
}

@Composable
private fun PostCommentsDialog(
    storage: AppStorage,
    post: SocialPost,
    currentUser: UserAccount,
    onDismiss: () -> Unit,
    onOpenProfile: (String) -> Unit
) {
    val comments by storage.observePostComments(post.id).collectAsState(initial = emptyList())
    var commentInput by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Bình luận bài viết", fontWeight = FontWeight.Bold, fontSize = 17.sp) },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (comments.isEmpty()) {
                    Text(
                        text = "Chưa có bình luận nào. Hãy bình luận đầu tiên!",
                        fontSize = 13.sp,
                        color = Color.Gray,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(comments, key = { it.id }) { cmt ->
                            Row(verticalAlignment = Alignment.Top) {
                                UserAvatarView(
                                    avatarData = cmt.authorAvatar,
                                    size = 30.dp,
                                    emojiFontSize = 14.sp,
                                    modifier = Modifier.clickable { onOpenProfile(cmt.authorId) }
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Surface(
                                    color = Color(0xFFF1F5F9),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                                        Text(
                                            text = cmt.authorName,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp,
                                            modifier = Modifier.clickable { onOpenProfile(cmt.authorId) }
                                        )
                                        Text(text = cmt.content, fontSize = 13.sp)
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = commentInput,
                        onValueChange = { commentInput = it },
                        placeholder = { Text("Viết bình luận...") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(20.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    IconButton(
                        onClick = {
                            val text = commentInput
                            if (text.isNotBlank()) {
                                commentInput = ""
                                scope.launch {
                                    storage.addPostCommentOnline(post, currentUser, text)
                                }
                            }
                        }
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Gửi", tint = IndigoPrimary)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Đóng") }
        }
    )
}
