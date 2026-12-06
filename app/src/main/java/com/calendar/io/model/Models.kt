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
    val role: UserRole = UserRole.USER,
    val isBanned: Boolean = false,
    val isChatBanned: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

data class ChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val senderId: String = "",
    val senderName: String = "",
    val senderRole: UserRole = UserRole.USER,
    val content: String = "",
    val timestamp: Long = System.currentTimeMillis(),
    val isPinned: Boolean = false
)

data class CalendarEvent(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "",
    val dateStr: String = "", // yyyy-MM-dd
    val timeStr: String = "08:00",
    val note: String = "",
    val colorHex: Long = 0xFF0D9488
)

enum class TransactionType(val label: String) {
    INCOME("Khoản Thu"),
    EXPENSE("Khoản Chi")
}

data class BudgetTransaction(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "",
    val amount: Long = 0L,
    val type: TransactionType = TransactionType.EXPENSE,
    val category: String = "Ăn uống",
    val dateIso: String = "", // yyyy-MM-dd
    val timestamp: Long = System.currentTimeMillis()
)

data class AlarmItem(
    val id: String = UUID.randomUUID().toString(),
    val label: String = "Báo thức",
    val hour: Int = 7,
    val minute: Int = 0,
    val isEnabled: Boolean = true,
    val vibrate: Boolean = true,
    val repeatDays: String = "Hàng ngày"
)
