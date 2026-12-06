package com.calendar.io.model

import java.util.UUID

enum class UserRole(val label: String) {
    ADMIN("Quản trị viên"),
    USER("Thành viên"),
    GUEST("Khách (Guest)")
}

data class UserAccount(
    val id: String = UUID.randomUUID().toString(),
    val username: String,
    val passwordHash: String,
    val displayName: String,
    val role: UserRole = UserRole.USER,
    val isBanned: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

data class ChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val senderId: String,
    val senderName: String,
    val senderRole: UserRole,
    val content: String,
    val timestamp: Long = System.currentTimeMillis(),
    val isPinned: Boolean = false,
    val isDeleted: Boolean = false
)

data class CalendarEvent(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val dateIso: String, // yyyy-MM-dd
    val time: String = "08:00",
    val note: String = "",
    val hasReminder: Boolean = true
)

enum class TransactionType { INCOME, EXPENSE }

data class BudgetTransaction(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val amount: Long,
    val category: String,
    val type: TransactionType,
    val dateIso: String
)

data class AlarmItem(
    val id: Int = (System.currentTimeMillis() % 100000).toInt(),
    val hour: Int,
    val minute: Int,
    val label: String,
    val isEnabled: Boolean = true,
    val repeatDays: List<Int> = emptyList(), // 1=T2 .. 7=CN
    val vibrate: Boolean = true
)
