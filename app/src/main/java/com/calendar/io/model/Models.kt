package com.calendar.io.model

import java.util.UUID

enum class UserRole(val label: String) {
    ADMIN("Quản trị viên"),
    USER("Thành viên"),
    GUEST("Khách")
}

data class UserAccount(
    val id: String = UUID.randomUUID().toString(),
    val username: String = "",
    val passwordHash: String = "",
    val displayName: String = "",
    val avatarUrl: String = "😀", // Hỗ trợ chuỗi ảnh Base64 tải lên hoặc Emoji
    val bio: String = "",
    val gender: String = "Chưa cập nhật",
    val birthday: String = "",
    val socialLinks: List<String> = emptyList(),
    val role: UserRole = UserRole.USER,
    val isBanned: Boolean = false,
    val isChatBanned: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

data class ChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val senderId: String = "",
    val senderName: String = "",
    val senderAvatar: String = "😀",
    val senderRole: UserRole = UserRole.USER,
    val content: String = "",
    val timestamp: Long = System.currentTimeMillis(),
    val isPinned: Boolean = false
)

data class PrivateMessage(
    val id: String = UUID.randomUUID().toString(),
    val chatRoomId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val receiverId: String = "",
    val content: String = "",
    val timestamp: Long = System.currentTimeMillis()
)
