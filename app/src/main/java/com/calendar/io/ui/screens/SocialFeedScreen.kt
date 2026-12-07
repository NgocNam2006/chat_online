package com.calendar.io.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calendar.io.data.FeedPostItem
import com.calendar.io.data.GlobalAnnouncement
import com.calendar.io.data.UpgradeRepository
import com.calendar.io.data.UserPresenceInfo
import com.calendar.io.ui.components.Base64ImageView
import com.calendar.io.ui.components.BookmarkActionButton
import com.calendar.io.ui.components.FeedSearchAndBookmarkBar
import com.calendar.io.ui.components.GlobalAnnouncementBanner
import com.calendar.io.ui.components.UserAvatarView
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SocialFeedScreen(
    currentUserId: String,
    currentUserName: String,
    currentUserAvatar: String = "🙂",
    onOpenUserChat: (UserPresenceInfo) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()

    val allPosts by remember {
        UpgradeRepository.observeFeedPosts()
    }.collectAsState(initial = emptyList<FeedPostItem>())

    val bookmarkedIds by remember(currentUserId) {
        UpgradeRepository.observeBookmarkedPostIds(currentUserId)
    }.collectAsState(initial = emptySet())

    val globalAnnouncement by remember {
        UpgradeRepository.observeGlobalAnnouncement()
    }.collectAsState(initial = GlobalAnnouncement())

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

    val filteredPosts = remember(allPosts, searchQuery, onlyBookmarked, bookmarkedIds) {
        allPosts.filter { post ->
            val matchBookmark = !onlyBookmarked || bookmarkedIds.contains(post.id)
            val q = searchQuery.trim().lowercase()
            val matchQuery = q.isBlank() ||
                post.content.lowercase().contains(q) ||
                post.authorName.lowercase().contains(q)
            matchBookmark && matchQuery
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Bảng tin cộng đồng",
                        fontWeight = FontWeight.Bold
                    )
                }
            )
        },
        modifier = modifier
    ) { innerPadding ->
        LazyColumn(
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            item {
                GlobalAnnouncementBanner(announcement = globalAnnouncement)
            }

            item {
                FeedSearchAndBookmarkBar(
                    searchQuery = searchQuery,
                    onSearchQueryChange = { searchQuery = it },
                    onlyBookmarked = onlyBookmarked,
                    onToggleOnlyBookmarked = { onlyBookmarked = it },
                    searchedUsers = searchedUsers,
                    onUserSelect = onOpenUserChat
                )
            }

            item {
                Card(
                    shape = RoundedCornerShape(14.dp),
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
                            placeholder = { Text("Bạn đang nghĩ gì?") },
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
                                            authorId = currentUserId,
                                            authorName = currentUserName.ifBlank { "Thành viên" },
                                            authorAvatar = currentUserAvatar,
                                            content = text
                                        )
                                        newPostContent = ""
                                        isPosting = false
                                    }
                                }
                            },
                            enabled = newPostContent.isNotBlank() && !isPosting,
                            modifier = Modifier.align(Alignment.End)
                        ) {
                            Text(if (isPosting) "Đang đăng..." else "Đăng bài")
                        }
                    }
                }
            }

            items(items = filteredPosts, key = { it.id }) { post ->
                val isLiked = post.likedBy.contains(currentUserId)
                val isBookmarked = bookmarkedIds.contains(post.id)

                Card(
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            UserAvatarView(avatarData = post.authorAvatar, size = 38.dp)
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = post.authorName,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp
                                )
                                if (post.timestamp > 0L) {
                                    val timeStr = remember(post.timestamp) {
                                        SimpleDateFormat("dd/MM HH:mm", Locale.getDefault())
                                            .format(Date(post.timestamp))
                                    }
                                    Text(
                                        text = timeStr,
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            BookmarkActionButton(
                                isBookmarked = isBookmarked,
                                onToggle = {
                                    scope.launch {
                                        UpgradeRepository.toggleBookmarkPost(
                                            userId = currentUserId,
                                            postId = post.id,
                                            currentlyBookmarked = isBookmarked
                                        )
                                    }
                                }
                            )
                        }

                        if (post.content.isNotBlank()) {
                            Spacer(Modifier.height(8.dp))
                            Text(text = post.content, fontSize = 14.sp)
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
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(
                                onClick = {
                                    scope.launch {
                                        UpgradeRepository.toggleLikeFeedPost(
                                            postId = post.id,
                                            userId = currentUserId,
                                            currentlyLiked = isLiked
                                        )
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = if (isLiked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                    contentDescription = "Thích",
                                    tint = if (isLiked) Color(0xFFEF4444) else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("${post.likedBy.size} Thích")
                            }
                        }
                    }
                }
            }
        }
    }
}
