package com.calendar.io.data

data class ReplyQuote(
    val messageId: String = "",
    val senderName: String = "",
    val previewText: String = ""
)

data class UpgradedMessage(
    val id: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val senderAvatar: String = "🙂",
    val content: String = "",
    val imageUrl: String = "",
    val timestamp: Long = 0L,
    val isRecalled: Boolean = false,
    val seenBy: List<String> = emptyList(),
    val replyTo: ReplyQuote? = null
)

data class UserPresenceInfo(
    val userId: String = "",
    val username: String = "",
    val displayName: String = "",
    val avatar: String = "🙂",
    val lastActive: Long = 0L,
    val isBanned: Boolean = false,
    val banReason: String = ""
) {
    fun isOnlineNow(nowMillis: Long = System.currentTimeMillis()): Boolean {
        return lastActive > 0L && (nowMillis - lastActive) <= 90_000L
    }

    fun formatStatusText(nowMillis: Long = System.currentTimeMillis()): String {
        if (lastActive <= 0L) return "Ngoại tuyến"
        val diffSec = (nowMillis - lastActive) / 1000L
        return when {
            diffSec <= 90 -> "Đang hoạt động"
            diffSec < 3600 -> "Hoạt động ${diffSec / 60} phút trước"
            diffSec < 86400 -> "Hoạt động ${diffSec / 3600} giờ trước"
            else -> "Hoạt động ${diffSec / 86400} ngày trước"
        }
    }
}

data class GlobalAnnouncement(
    val active: Boolean = false,
    val title: String = "",
    val content: String = "",
    val updatedBy: String = "",
    val updatedAt: Long = 0L
)

data class FeedPostItem(
    val id: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val authorAvatar: String = "🙂",
    val content: String = "",
    val imageUrl: String = "",
    val likedBy: List<String> = emptyList(),
    val timestamp: Long = 0L
)
