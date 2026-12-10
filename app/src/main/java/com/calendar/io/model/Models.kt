package com.calendar.io.model

enum class UserRole(val label: String) {
    ADMIN("Quản trị viên"),
    COLLABORATOR("Cộng tác viên"),
    USER("Thành viên"),
    GUEST("Khách")
}

data class UserAccount(
    val id: String = "",
    val username: String = "",
    val passwordHash: String = "",
    val displayName: String = "",
    val avatarUrl: String = "😀",
    val coverUrl: String = "",
    val thoughtNote: String = "",
    val bio: String = "",
    val currentCity: String = "",
    val hometown: String = "",
    val relationshipStatus: String = "",
    val education: String = "",
    val gender: String = "Chưa cập nhật",
    val birthday: String = "",
    val socialLinks: List<String> = emptyList(),
    val friendIds: List<String> = emptyList(),
    val followerIds: List<String> = emptyList(),
    val boostedFollowers: Int = 0,
    val blockedIds: List<String> = emptyList(),
    val role: UserRole = UserRole.USER,
    val isBanned: Boolean = false,
    val isChatBanned: Boolean = false,
    val lastActive: Long = 0L,
    val createdAt: Long = System.currentTimeMillis()
)

data class PollOption(
    val id: String = "",
    val text: String = "",
    val voterIds: List<String> = emptyList()
)

data class ChatMessage(
    val id: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val senderAvatar: String = "😀",
    val senderRole: UserRole = UserRole.USER,
    val content: String = "",
    val imageUrl: String = "",
    val reactions: Map<String, List<String>> = emptyMap(),
    val pollQuestion: String = "",
    val pollOptions: List<PollOption> = emptyList(),
    val timestamp: Long = System.currentTimeMillis(),
    val isPinned: Boolean = false
)

data class PrivateMessage(
    val id: String = "",
    val chatRoomId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val receiverId: String = "",
    val content: String = "",
    val imageUrl: String = "",
    val reactions: Map<String, List<String>> = emptyMap(),
    val pollQuestion: String = "",
    val pollOptions: List<PollOption> = emptyList(),
    val timestamp: Long = System.currentTimeMillis()
)

data class ChatGroup(
    val id: String = "",
    val name: String = "",
    val avatarEmoji: String = "👥",
    val creatorId: String = "",
    val memberIds: List<String> = emptyList(),
    val lastMessage: String = "",
    val lastTimestamp: Long = System.currentTimeMillis()
)

data class GroupMessage(
    val id: String = "",
    val groupId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val senderAvatar: String = "😀",
    val content: String = "",
    val imageUrl: String = "",
    val reactions: Map<String, List<String>> = emptyMap(),
    val pollQuestion: String = "",
    val pollOptions: List<PollOption> = emptyList(),
    val timestamp: Long = System.currentTimeMillis()
)

data class SocialPost(
    val id: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val authorAvatar: String = "😀",
    val content: String = "",
    val imageUrl: String = "",
    val likedBy: List<String> = emptyList(),
    val boostedLikes: Int = 0,
    val commentCount: Int = 0,
    val shareCount: Int = 0,
    val timestamp: Long = System.currentTimeMillis()
)

data class PostComment(
    val id: String = "",
    val postId: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val authorAvatar: String = "😀",
    val content: String = "",
    val timestamp: Long = System.currentTimeMillis()
)

data class FriendRequest(
    val id: String = "",
    val fromUserId: String = "",
    val fromUserName: String = "",
    val fromUserAvatar: String = "😀",
    val toUserId: String = "",
    val status: String = "PENDING",
    val timestamp: Long = System.currentTimeMillis()
)

data class AppNotification(
    val id: String = "",
    val type: String = "LIKE",
    val actorId: String = "",
    val actorName: String = "",
    val actorAvatar: String = "😀",
    val targetId: String = "",
    val previewText: String = "",
    val isRead: Boolean = false,
    val timestamp: Long = System.currentTimeMillis()
)

data class BuffRequest(
    val id: String = "",
    val requesterId: String = "",
    val requesterName: String = "",
    val requesterAvatar: String = "😀",
    val buffType: Int = 0, // 0: Theo dõi, 1: Like bài, 2: Share bài
    val isSetExact: Boolean = false,
    val amount: Int = 0,
    val targetId: String = "",
    val targetLabel: String = "",
    val status: String = "PENDING", // PENDING, APPROVED, REJECTED
    val timestamp: Long = System.currentTimeMillis()
)
