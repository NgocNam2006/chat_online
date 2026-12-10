package com.calendar.io.data

enum class PostPrivacy(val code: String, val label: String) {
    PUBLIC("PUBLIC", "Công khai"),
    FRIENDS("FRIENDS", "Bạn bè"),
    ONLY_ME("ONLY_ME", "Chỉ mình tôi");

    companion object {
        fun fromCode(code: String?): PostPrivacy {
            return entries.find { it.code == code } ?: PUBLIC
        }
    }
}

data class StoryItem(
    val id: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val authorAvatar: String = "😀",
    val textContent: String = "",
    val imageUrl: String = "",
    val bgColorHex: Long = 0xFF6366F1,
    val viewerIds: List<String> = emptyList(),
    val createdAt: Long = System.currentTimeMillis(),
    val expiresAt: Long = System.currentTimeMillis() + 24L * 60L * 60L * 1000L
)

data class PostExtraData(
    val postId: String = "",
    val privacy: String = PostPrivacy.PUBLIC.code,
    val feeling: String = "",
    val extraImages: List<String> = emptyList(),
    val reactions: Map<String, List<String>> = emptyMap(),
    val isEdited: Boolean = false,
    val editedContent: String = "",
    val quoteAuthorName: String = "",
    val quoteContent: String = "",
    val quoteImageUrl: String = "",
    val taggedUserIds: List<String> = emptyList(),
    val taggedUserNames: List<String> = emptyList(),
    val updatedAt: Long = 0L
)

data class NestedComment(
    val id: String = "",
    val postId: String = "",
    val parentCommentId: String = "",
    val replyToName: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val authorAvatar: String = "😀",
    val content: String = "",
    val imageUrl: String = "",
    val sticker: String = "",
    val likedBy: List<String> = emptyList(),
    val timestamp: Long = System.currentTimeMillis()
)

data class CommunityGroup(
    val id: String = "",
    val name: String = "",
    val description: String = "",
    val iconEmoji: String = "🌐",
    val coverUrl: String = "",
    val privacy: String = "PUBLIC", // "PUBLIC" | "PRIVATE"
    val creatorId: String = "",
    val creatorName: String = "",
    val memberIds: List<String> = emptyList(),
    val createdAt: Long = System.currentTimeMillis()
)

data class CommunityGroupPost(
    val id: String = "",
    val groupId: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val authorAvatar: String = "😀",
    val content: String = "",
    val imageUrl: String = "",
    val extraImages: List<String> = emptyList(),
    val likedBy: List<String> = emptyList(),
    val commentCount: Int = 0,
    val timestamp: Long = System.currentTimeMillis()
)

data class ContentReport(
    val id: String = "",
    val targetType: String = "POST", // "POST" | "USER"
    val targetId: String = "",
    val targetOwnerId: String = "",
    val targetLabel: String = "",
    val reporterId: String = "",
    val reporterName: String = "",
    val reason: String = "",
    val status: String = "PENDING", // "PENDING" | "RESOLVED" | "DISMISSED"
    val createdAt: Long = System.currentTimeMillis()
)

data class UserSocialMeta(
    val userId: String = "",
    val isVerified: Boolean = false,
    val pinnedPostId: String = "",
    val isProfileLocked: Boolean = false,
    val isProfessionalMode: Boolean = false,
    val professionalCategory: String = "Người sáng tạo nội dung số"
)

val PROFESSIONAL_CATEGORIES = listOf(
    "Người sáng tạo nội dung số",
    "Agency mạng xã hội",
    "Nghệ sĩ",
    "Blogger",
    "Game thủ",
    "Doanh nhân",
    "Nhiếp ảnh gia",
    "Giáo dục & Chia sẻ"
)

val FANPAGE_CATEGORIES = listOf(
    "Agency mạng xã hội",
    "Người sáng tạo nội dung số",
    "Cộng đồng",
    "Doanh nghiệp địa phương",
    "Cửa hàng / Mua sắm",
    "Giải trí",
    "Công nghệ",
    "Ẩm thực & Đồ uống"
)

data class TypingUserInfo(
    val userId: String = "",
    val userName: String = "",
    val updatedAt: Long = 0L
)

data class VoiceMessageItem(
    val id: String = "",
    val roomKey: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val audioBase64: String = "",
    val durationSec: Int = 0,
    val timestamp: Long = System.currentTimeMillis()
)

val POST_REACTIONS = listOf("👍", "❤️", "😆", "😮", "😢", "😡")

val POST_FEELINGS = listOf(
    "😊 vui vẻ",
    "🥰 hạnh phúc",
    "😎 tuyệt vời",
    "🥳 hào hứng",
    "🤔 suy tư",
    "😴 buồn ngủ",
    "😢 buồn",
    "☕ đang uống cà phê",
    "🎮 đang chơi game",
    "🎵 đang nghe nhạc"
)

val STORY_BG_COLORS = listOf(
    0xFF6366F1L,
    0xFF14B8A6L,
    0xFFEC4899L,
    0xFFF59E0BL,
    0xFF0EA5E9L,
    0xFF1E293BL
)
