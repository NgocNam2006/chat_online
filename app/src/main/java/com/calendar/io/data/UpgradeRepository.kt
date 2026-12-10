package com.calendar.io.data

import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

object UpgradeRepository {
    private val db: FirebaseFirestore by lazy { FirebaseFirestore.getInstance() }

    // =========================================================================
    // 1. REPLY (TRÍCH DẪN) & THU HỒI TIN NHẮN (CÔNG KHAI / RIÊNG / NHÓM)
    // =========================================================================

    fun getMessageCollection(
        chatType: String, // "public", "private", hoặc "group"
        targetId: String = ""
    ): CollectionReference {
        return when (chatType) {
            "private" -> db.collection("private_chats").document(targetId).collection("messages")
            "group" -> db.collection("group_chats").document(targetId).collection("messages")
            else -> db.collection("public_messages")
        }
    }

    suspend fun sendMessageWithReply(
        chatType: String,
        targetId: String = "",
        senderId: String,
        senderName: String,
        senderAvatar: String,
        content: String,
        imageUrl: String = "",
        replyTo: ReplyQuote? = null
    ): Result<Unit> = runCatching {
        val now = System.currentTimeMillis()
        val col = getMessageCollection(chatType, targetId)
        val docRef = col.document()

        val payload = hashMapOf<String, Any>(
            "id" to docRef.id,
            "senderId" to senderId,
            "senderName" to senderName,
            "senderAvatar" to senderAvatar,
            "content" to content.trim(),
            "imageUrl" to imageUrl,
            "timestamp" to now,
            "isRecalled" to false,
            "seenBy" to listOf(senderId)
        )

        if (replyTo != null && replyTo.messageId.isNotBlank()) {
            payload["replyMessageId"] = replyTo.messageId
            payload["replySenderName"] = replyTo.senderName
            payload["replyPreviewText"] = replyTo.previewText.take(120)
        }

        docRef.set(payload).await()

        if (chatType == "group" && targetId.isNotBlank()) {
            val preview = if (content.isNotBlank()) content.trim() else "[Hình ảnh]"
            db.collection("group_chats").document(targetId).update(
                mapOf(
                    "lastMessage" to "$senderName: $preview",
                    "lastTimestamp" to now
                )
            )
        }
    }

    suspend fun recallMessage(
        chatType: String,
        targetId: String = "",
        messageId: String,
        requesterId: String,
        isAdmin: Boolean = false
    ): Result<Unit> = runCatching {
        val docRef = getMessageCollection(chatType, targetId).document(messageId)
        val snap = docRef.get().await()
        val ownerId = snap.getString("senderId").orEmpty()
        require(ownerId == requesterId || isAdmin) {
            "Bạn chỉ có thể thu hồi tin nhắn của chính mình"
        }

        docRef.update(
            mapOf(
                "content" to "Tin nhắn đã được thu hồi",
                "imageUrl" to "",
                "isRecalled" to true,
                "replyMessageId" to "",
                "replySenderName" to "",
                "replyPreviewText" to ""
            )
        ).await()
    }

    fun observeUpgradedMessages(
        chatType: String,
        targetId: String = "",
        limitCount: Long = 150L
    ): Flow<List<UpgradedMessage>> = callbackFlow {
        val query = getMessageCollection(chatType, targetId)
            .orderBy("timestamp", Query.Direction.DESCENDING)
            .limit(limitCount)

        val reg = query.addSnapshotListener { snapshot, error ->
            if (error != null || snapshot == null) {
                trySend(emptyList())
                return@addSnapshotListener
            }
            val list = snapshot.documents.map { doc ->
                val replyId = doc.getString("replyMessageId").orEmpty()
                val replyQuote = if (replyId.isNotBlank()) {
                    ReplyQuote(
                        messageId = replyId,
                        senderName = doc.getString("replySenderName").orEmpty(),
                        previewText = doc.getString("replyPreviewText").orEmpty()
                    )
                } else null

                @Suppress("UNCHECKED_CAST")
                val seenList = (doc.get("seenBy") as? List<String>).orEmpty()

                UpgradedMessage(
                    id = doc.id,
                    senderId = doc.getString("senderId").orEmpty(),
                    senderName = doc.getString("senderName") ?: "Thành viên",
                    senderAvatar = doc.getString("senderAvatar")?.takeIf { it.isNotBlank() } ?: "🙂",
                    content = doc.getString("content").orEmpty(),
                    imageUrl = doc.getString("imageUrl").orEmpty(),
                    timestamp = doc.getLong("timestamp") ?: 0L,
                    isRecalled = doc.getBoolean("isRecalled") ?: false,
                    seenBy = seenList,
                    replyTo = replyQuote
                )
            }.reversed()
            trySend(list)
        }
        awaitClose { reg.remove() }
    }

    // =========================================================================
    // 2. TRẠNG THÁI ONLINE & ĐÃ XEM (READ RECEIPTS)
    // =========================================================================

    suspend fun updateUserHeartbeat(userId: String) {
        if (userId.isBlank()) return
        runCatching {
            db.collection("users").document(userId)
                .set(mapOf("lastActive" to System.currentTimeMillis()), SetOptions.merge())
                .await()
        }
    }

    fun observeUserPresence(userId: String): Flow<UserPresenceInfo> = callbackFlow {
        if (userId.isBlank()) {
            close()
            return@callbackFlow
        }
        val reg = db.collection("users").document(userId)
            .addSnapshotListener { doc, _ ->
                if (doc != null && doc.exists()) {
                    trySend(
                        UserPresenceInfo(
                            userId = doc.id,
                            username = doc.getString("username").orEmpty(),
                            displayName = doc.getString("displayName") ?: doc.getString("username").orEmpty(),
                            avatar = doc.getString("avatarUrl")?.takeIf { it.isNotBlank() } ?: doc.getString("avatar")?.takeIf { it.isNotBlank() } ?: "🙂",
                            lastActive = doc.getLong("lastActive") ?: 0L,
                            isBanned = doc.getBoolean("isBanned") ?: false,
                            banReason = doc.getString("banReason").orEmpty()
                        )
                    )
                }
            }
        awaitClose { reg.remove() }
    }

    suspend fun markMessagesAsSeen(
        chatType: String,
        targetId: String,
        myUserId: String,
        messages: List<UpgradedMessage>
    ) {
        if (myUserId.isBlank()) return
        val col = getMessageCollection(chatType, targetId)
        val unread = messages.filter { it.senderId != myUserId && !it.seenBy.contains(myUserId) }
        if (unread.isEmpty()) return

        runCatching {
            val batch = db.batch()
            unread.takeLast(30).forEach { msg ->
                batch.update(col.document(msg.id), "seenBy", FieldValue.arrayUnion(myUserId))
            }
            batch.commit().await()
        }
    }

    // =========================================================================
    // 3. BẢNG TIN, TÌM KIẾM NGƯỜI DÙNG & LƯU BÀI VIẾT (BOOKMARKS)
    // =========================================================================

    fun observeFeedPosts(limitCount: Long = 100L): Flow<List<FeedPostItem>> = callbackFlow {
        val reg = db.collection("social_posts")
            .orderBy("timestamp", Query.Direction.DESCENDING)
            .limit(limitCount)
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val posts = snapshot.documents.map { doc ->
                    @Suppress("UNCHECKED_CAST")
                    val likes = (doc.get("likedBy") as? List<String>).orEmpty()
                    FeedPostItem(
                        id = doc.id,
                        authorId = doc.getString("authorId").orEmpty(),
                        authorName = doc.getString("authorName") ?: "Thành viên",
                        authorAvatar = doc.getString("authorAvatar")?.takeIf { it.isNotBlank() } ?: "🙂",
                        content = doc.getString("content").orEmpty(),
                        imageUrl = doc.getString("imageUrl").orEmpty(),
                        likedBy = likes,
                        timestamp = doc.getLong("timestamp") ?: 0L
                    )
                }
                trySend(posts)
            }
        awaitClose { reg.remove() }
    }

    suspend fun createFeedPost(
        authorId: String,
        authorName: String,
        authorAvatar: String,
        content: String,
        imageUrl: String = ""
    ): Result<Unit> = runCatching {
        val docRef = db.collection("social_posts").document()
        docRef.set(
            mapOf(
                "id" to docRef.id,
                "authorId" to authorId,
                "authorName" to authorName,
                "authorAvatar" to authorAvatar,
                "content" to content.trim(),
                "imageUrl" to imageUrl,
                "likedBy" to emptyList<String>(),
                "timestamp" to System.currentTimeMillis()
            )
        ).await()
    }

    suspend fun toggleLikeFeedPost(
        postId: String,
        userId: String,
        currentlyLiked: Boolean
    ): Result<Unit> = runCatching {
        val ref = db.collection("social_posts").document(postId)
        val op = if (currentlyLiked) FieldValue.arrayRemove(userId) else FieldValue.arrayUnion(userId)
        ref.update("likedBy", op).await()
    }

    suspend fun toggleBookmarkPost(
        userId: String,
        postId: String,
        currentlyBookmarked: Boolean
    ): Result<Boolean> = runCatching {
        val userRef = db.collection("users").document(userId)
        if (currentlyBookmarked) {
            userRef.set(mapOf("bookmarkedPosts" to FieldValue.arrayRemove(postId)), SetOptions.merge()).await()
            false
        } else {
            userRef.set(mapOf("bookmarkedPosts" to FieldValue.arrayUnion(postId)), SetOptions.merge()).await()
            true
        }
    }

    fun observeBookmarkedPostIds(userId: String): Flow<Set<String>> = callbackFlow {
        if (userId.isBlank()) {
            trySend(emptySet())
            close()
            return@callbackFlow
        }
        val reg = db.collection("users").document(userId)
            .addSnapshotListener { doc, _ ->
                @Suppress("UNCHECKED_CAST")
                val ids = (doc?.get("bookmarkedPosts") as? List<String>).orEmpty().toSet()
                trySend(ids)
            }
        awaitClose { reg.remove() }
    }

    suspend fun searchUsersByKeyword(keyword: String): List<UserPresenceInfo> = runCatching {
        val q = keyword.trim().removePrefix("@").lowercase()
        if (q.isBlank()) return@runCatching emptyList()
        val snap = db.collection("users").limit(100).get().await()
        snap.documents.mapNotNull { doc ->
            val username = doc.getString("username").orEmpty()
            val displayName = doc.getString("displayName").orEmpty()
            if (username.lowercase().contains(q) || displayName.lowercase().contains(q)) {
                UserPresenceInfo(
                    userId = doc.id,
                    username = username,
                    displayName = displayName.ifBlank { username },
                    avatar = doc.getString("avatarUrl")?.takeIf { it.isNotBlank() } ?: doc.getString("avatar")?.takeIf { it.isNotBlank() } ?: "🙂",
                    lastActive = doc.getLong("lastActive") ?: 0L,
                    isBanned = doc.getBoolean("isBanned") ?: false,
                    banReason = doc.getString("banReason").orEmpty()
                )
            } else null
        }
    }.getOrDefault(emptyList())

    // =========================================================================
    // 4. CÔNG CỤ ADMIN (THÔNG BÁO GHIM TOÀN APP & KHÓA TÀI KHOẢN)
    // =========================================================================

    suspend fun saveGlobalAnnouncement(
        active: Boolean,
        title: String,
        content: String,
        adminName: String
    ): Result<Unit> = runCatching {
        db.collection("app_config").document("global_announcement")
            .set(
                mapOf(
                    "active" to active,
                    "title" to title.trim(),
                    "content" to content.trim(),
                    "updatedBy" to adminName,
                    "updatedAt" to System.currentTimeMillis()
                ),
                SetOptions.merge()
            ).await()
    }

    fun observeGlobalAnnouncement(): Flow<GlobalAnnouncement> = callbackFlow {
        val reg = db.collection("app_config").document("global_announcement")
            .addSnapshotListener { doc, _ ->
                if (doc != null && doc.exists()) {
                    trySend(
                        GlobalAnnouncement(
                            active = doc.getBoolean("active") ?: false,
                            title = doc.getString("title").orEmpty(),
                            content = doc.getString("content").orEmpty(),
                            updatedBy = doc.getString("updatedBy").orEmpty(),
                            updatedAt = doc.getLong("updatedAt") ?: 0L
                        )
                    )
                } else {
                    trySend(GlobalAnnouncement(active = false))
                }
            }
        awaitClose { reg.remove() }
    }

    suspend fun setUserAccountBanned(
        targetUserId: String,
        banned: Boolean,
        reason: String = "Vi phạm quy tắc cộng đồng"
    ): Result<Unit> = runCatching {
        db.collection("users").document(targetUserId)
            .set(
                mapOf(
                    "isBanned" to banned,
                    "banReason" to if (banned) reason.trim() else ""
                ),
                SetOptions.merge()
            ).await()
    }

    suspend fun getAllUsersForAdmin(): List<UserPresenceInfo> = runCatching {
        val snap = db.collection("users").limit(200).get().await()
        snap.documents.map { doc ->
            UserPresenceInfo(
                userId = doc.id,
                username = doc.getString("username").orEmpty(),
                displayName = doc.getString("displayName") ?: doc.getString("username").orEmpty(),
                avatar = doc.getString("avatarUrl")?.takeIf { it.isNotBlank() } ?: doc.getString("avatar")?.takeIf { it.isNotBlank() } ?: "🙂",
                lastActive = doc.getLong("lastActive") ?: 0L,
                isBanned = doc.getBoolean("isBanned") ?: false,
                banReason = doc.getString("banReason").orEmpty()
            )
        }
    }.getOrDefault(emptyList())
}
