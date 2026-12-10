package com.calendar.io.util

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.calendar.io.MainActivity

class ChatNotificationHelper(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("chat_notif_prefs", Context.MODE_PRIVATE)
    private val notificationManager =
        appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    companion object {
        const val CHANNEL_ID = "chat_online_messages_channel"
        private const val KEY_MUTE_GLOBAL = "mute_global_chat"
        private const val KEY_LAST_READ_GLOBAL = "last_read_global_ts"
        private const val KEY_LAST_NOTIFIED_GLOBAL = "last_notified_global_ts"
        private const val KEY_LAST_NOTIFIED_PRIVATE = "last_notified_private_ts"
    }

    init {
        createChannel()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Tin nhắn Chat Online",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Thông báo khi có tin nhắn mới ở Chat Chung hoặc Chat Riêng"
                enableVibration(true)
            }
            notificationManager.createNotificationChannel(channel)
        }
    }

    // ==================== BẬT / TẮT THÔNG BÁO ====================

    fun isGlobalMuted(): Boolean = prefs.getBoolean(KEY_MUTE_GLOBAL, false)

    fun setGlobalMuted(muted: Boolean) {
        prefs.edit().putBoolean(KEY_MUTE_GLOBAL, muted).apply()
    }

    fun isPrivateMuted(partnerId: String): Boolean =
        prefs.getBoolean("mute_private_$partnerId", false)

    fun setPrivateMuted(partnerId: String, muted: Boolean) {
        prefs.edit().putBoolean("mute_private_$partnerId", muted).apply()
    }

    fun isGroupMuted(groupId: String): Boolean =
        prefs.getBoolean("mute_group_$groupId", false)

    fun setGroupMuted(groupId: String, muted: Boolean) {
        prefs.edit().putBoolean("mute_group_$groupId", muted).apply()
    }

    // ==================== ĐÁNH DẤU ĐÃ ĐỌC & MỐC THỜI GIAN ====================

    fun getLastReadGlobal(): Long {
        val saved = prefs.getLong(KEY_LAST_READ_GLOBAL, 0L)
        if (saved == 0L) {
            val now = System.currentTimeMillis()
            prefs.edit().putLong(KEY_LAST_READ_GLOBAL, now).apply()
            return now
        }
        return saved
    }

    fun markGlobalRead(latestTimestamp: Long = System.currentTimeMillis()) {
        val current = prefs.getLong(KEY_LAST_READ_GLOBAL, 0L)
        if (latestTimestamp >= current) {
            prefs.edit().putLong(KEY_LAST_READ_GLOBAL, latestTimestamp).apply()
        }
    }

    fun getLastReadPrivate(partnerId: String): Long {
        val key = "last_read_private_$partnerId"
        val saved = prefs.getLong(key, 0L)
        if (saved == 0L) {
            val now = System.currentTimeMillis()
            prefs.edit().putLong(key, now).apply()
            return now
        }
        return saved
    }

    fun markPrivateRead(partnerId: String, latestTimestamp: Long = System.currentTimeMillis()) {
        val key = "last_read_private_$partnerId"
        val current = prefs.getLong(key, 0L)
        if (latestTimestamp >= current) {
            prefs.edit().putLong(key, latestTimestamp).apply()
        }
    }

    fun getLastReadGroup(groupId: String): Long {
        val key = "last_read_group_$groupId"
        val saved = prefs.getLong(key, 0L)
        if (saved == 0L) {
            val now = System.currentTimeMillis()
            prefs.edit().putLong(key, now).apply()
            return now
        }
        return saved
    }

    fun markGroupRead(groupId: String, latestTimestamp: Long = System.currentTimeMillis()) {
        val key = "last_read_group_$groupId"
        val current = prefs.getLong(key, 0L)
        if (latestTimestamp >= current) {
            prefs.edit().putLong(key, latestTimestamp).apply()
        }
    }

    fun getLastNotifiedGlobal(): Long = prefs.getLong(KEY_LAST_NOTIFIED_GLOBAL, 0L)
    fun setLastNotifiedGlobal(ts: Long) {
        prefs.edit().putLong(KEY_LAST_NOTIFIED_GLOBAL, ts).apply()
    }

    fun getLastNotifiedPrivate(): Long = prefs.getLong(KEY_LAST_NOTIFIED_PRIVATE, 0L)
    fun setLastNotifiedPrivate(ts: Long) {
        prefs.edit().putLong(KEY_LAST_NOTIFIED_PRIVATE, ts).apply()
    }

    // ==================== HIỂN THỊ THÔNG BÁO ANDROID ====================

    fun showMessageNotification(
        notificationId: Int,
        title: String,
        body: String
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val intent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            appContext,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.sym_action_chat)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        notificationManager.notify(notificationId, notification)
    }
}
