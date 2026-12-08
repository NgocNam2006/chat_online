package com.calendar.io.ui.screens

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calendar.io.data.AppStorage
import com.calendar.io.data.UpgradeRepository
import com.calendar.io.data.UserPresenceInfo
import com.calendar.io.model.SocialPost
import com.calendar.io.model.UserAccount
import com.calendar.io.model.UserRole
import com.calendar.io.ui.components.Base64ImageView
import com.calendar.io.ui.components.BookmarkActionButton
import com.calendar.io.ui.components.FeedSearchAndBookmarkBar
import com.calendar.io.ui.components.UserAvatarView
import com.calendar.io.ui.theme.DangerRed
import com.calendar.io.ui.theme.IndigoPrimary
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SocialFeedScreen(
    storage: AppStorage,
    currentUser: UserAccount,
    onOpenUserProfile: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val allPosts by storage.observeSocialPosts().collectAsState(initial = emptyList())
    val bookmarkedIds by remember(currentUser.id) {
        UpgradeRepository.observeBookmarkedPostIds(currentUser.id)
    }.collectAsState(initial = emptySet())

    var searchQuery by remember { mutableStateOf("") }
    var onlyBookmarked by remember { mutableStateOf(false) }
    var searchedUsers by remember { mutableStateOf<List<UserPresenceInfo>>(emptyList()) }
    var newPostContent by remember { mutableStateOf("") }
    var isPosting by remember { mutableStateOf(false) }

    LaunchedEffect(searchQuery) {
        searchedUsers = if (searchQuery.isNotBlank()) {
            UpgradeRepository.searchUsersByKeyword(searchQuery)
        } else {
            emptyList()
        }
    }

    val filteredPosts = remember(allPosts, searchQuery, onlyBookmarked, bookmarkedIds, currentUser.blockedIds) {
        allPosts.filter { post ->
            if (currentUser.blockedIds.contains(post.authorId)) return@filter false
            val matchBookmark = !onlyBookmarked || bookmarkedIds.contains(post.id)
            val q = searchQuery.trim().lowercase()
            val matchQuery = q.isBlank() ||
                post.content.lowercase().contains(q) ||
                post.authorName.lowercase().contains(q)
            matchBookmark && matchQuery
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(bottom = 84.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.fillMaxSize()
    ) {
        item {
            FeedSearchAndBookmarkBar(
                searchQuery = searchQuery,
                onSearchQueryChange = { searchQuery = it },
                onlyBookmarked = onlyBookmarked,
                onToggleOnlyBookmarked = { onlyBookmarked = it },
                searchedUsers = searchedUsers,
                onUserSelect = { user -> onOpenUserProfile(user.userId) }
            )
        }

        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(12.dp)
                ) {
                    OutlinedTextField(
                        value = newPostContent,
                        onValueChange = { newPostContent = it },
                        placeholder = { Text("Chia sẻ cảm nghĩ với cộng đồng...") },
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            val text = newPostContent.trim()
                            if (text.isNotEmpty() && !isPosting) {
                                isPosting = true
                                scope.launch {
                                    UpgradeRepository.createFeedPost(
                                        authorId = currentUser.id,
                                        authorName = currentUser.displayName.ifBlank { "Thành viên" },
                                        authorAvatar = currentUser.avatarUrl.ifBlank { "😀" },
                                        content = text
                                    )
                                    newPostContent = ""
                                    isPosting = false
                                }
                            }
                        },
                        enabled = newPostContent.isNotBlank() && !isPosting,
                        colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary),
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Text(if (isPosting) "Đang đăng..." else "Đăng bài", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        items(items = filteredPosts, key = { it.id }) { post ->
            val isBookmarked = bookmarkedIds.contains(post.id)

            Box(modifier = Modifier.padding(horizontal = 12.dp)) {
                SocialPostCard(
                    post = post,
                    currentUser = currentUser,
                    onClickAuthor = {
                        if (post.authorId.isNotBlank()) onOpenUserProfile(post.authorId)
                    },
                    onToggleLike = {
                        scope.launch { storage.toggleLikePostOnline(post, currentUser) }
                    },
                    onOpenComments = {},
                    onSharePost = {
                        scope.launch {
                            storage.shareSocialPostOnline(post, currentUser)
                                .onSuccess {
                                    Toast.makeText(context, "Đã chia sẻ bài viết!", Toast.LENGTH_SHORT).show()
                                }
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
                        }
                    }
                )
            }
        }
    }
}

@Composable
fun SocialPostCard(
    post: SocialPost,
    currentUser: UserAccount,
    onClickAuthor: () -> Unit,
    onToggleLike: () -> Unit,
    onOpenComments: () -> Unit,
    onSharePost: () -> Unit,
    onDeletePost: () -> Unit,
    isBookmarked: Boolean = false,
    onToggleBookmark: (() -> Unit)? = null
) {
    val isLiked = post.likedBy.contains(currentUser.id)
    val totalLikes = post.likedBy.size + post.boostedLikes
    val canDelete = post.authorId == currentUser.id || currentUser.role == UserRole.ADMIN

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onClickAuthor() }
                ) {
                    UserAvatarView(avatarData = post.authorAvatar, size = 38.dp)
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = post.authorName.ifBlank { "Thành viên" },
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = Color(0xFF0F172A)
                        )
                        if (post.timestamp > 0L) {
                            val timeStr = remember(post.timestamp) {
                                SimpleDateFormat("dd/MM HH:mm", Locale.getDefault())
                                    .format(Date(post.timestamp))
                            }
                            Text(
                                text = timeStr,
                                fontSize = 11.sp,
                                color = Color(0xFF64748B)
                            )
                        }
                    }
                }

                if (onToggleBookmark != null) {
                    BookmarkActionButton(
                        isBookmarked = isBookmarked,
                        onToggle = onToggleBookmark
                    )
                }

                if (canDelete) {
                    IconButton(onClick = onDeletePost, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "Xóa bài viết",
                            tint = Color(0xFF94A3B8),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            if (post.content.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = post.content,
                    fontSize = 14.sp,
                    color = Color(0xFF1E293B)
                )
            }

            if (post.imageUrl.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Base64ImageView(
                    imageData = post.imageUrl,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp)
                        .clip(RoundedCornerShape(12.dp))
                )
            }

            Spacer(Modifier.height(6.dp))
            HorizontalDivider(color = Color(0xFFF1F5F9))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onToggleLike) {
                    Icon(
                        imageVector = if (isLiked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = "Thích",
                        tint = if (isLiked) DangerRed else Color(0xFF64748B),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "$totalLikes Thích",
                        fontSize = 12.sp,
                        color = if (isLiked) DangerRed else Color(0xFF475569)
                    )
                }

                TextButton(onClick = onOpenComments) {
                    Icon(
                        imageVector = Icons.Default.ChatBubbleOutline,
                        contentDescription = "Bình luận",
                        tint = Color(0xFF64748B),
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "${post.commentCount} Bình luận",
                        fontSize = 12.sp,
                        color = Color(0xFF475569)
                    )
                }

                TextButton(onClick = onSharePost) {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = "Chia sẻ",
                        tint = Color(0xFF64748B),
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "${post.shareCount} Chia sẻ",
                        fontSize = 12.sp,
                        color = Color(0xFF475569)
                    )
                }
            }
        }
    }
}
