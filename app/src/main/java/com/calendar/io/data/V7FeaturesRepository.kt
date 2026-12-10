package com.calendar.io.data

import android.content.Context
import com.calendar.io.model.PollOption
import com.calendar.io.model.UserAccount
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.util.UUID

// =============================================================================
// MODELS CHO PHIÊN BẢN v7.0 (FACEBOOK FULL SUITE)
// =============================================================================

data class FeedPollData(
    val postId: String = "",
    val question: String = "",
    val options: List<PollOption> = emptyList(),
    val createdAt: Long = System.currentTimeMillis()
)

data class StoryHighlight(
    val id: String = "",
    val userId: String = "",
    val title: String = "Nổi bật",
    val textContent: String = "",
    val imageUrl: String = "",
    val bgColorHex: Long = 0xFF6366F1L,
    val createdAt: Long = System.currentTimeMillis()
)

data class CommunityGroupJoinRequest(
    val id: String = "",
    val groupId: String = "",
    val userId: String = "",
    val userName: String = "",
    val userAvatar: String = "😀",
    val status: String = "PENDING", // PENDING, APPROVED, REJECTED
    val timestamp: Long = System.currentTimeMillis()
)

data class CommunityGroupMeta(
    val groupId: String = "",
    val adminIds: List<String> = emptyList(),
    val pinnedPostId: String = ""
)

data class RoomPinnedMessage(
    val roomKey: String = "",
    val messageId: String = "",
    val senderName: String = "",
    val preview: String = "",
    val updatedAt: Long = 0L
)

data class EditedMessageOverlay(
    val messageId: String = "",
    val newContent: String = "",
    val editedAt: Long = 0L
)

data class PokeEvent(
    val id: String = "",
    val fromUserId: String = "",
    val fromUserName: String = "",
    val fromUserAvatar: String = "😀",
    val toUserId: String = "",
    val timestamp: Long = System.currentTimeMillis()
)

data class ReelVideoItem(
    val id: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val authorAvatar: String = "😀",
    val caption: String = "",
    val videoUrl: String = "",
    val likedBy: List<String> = emptyList(),
    val viewCount: Int = 0,
    val commentCount: Int = 0,
    val timestamp: Long = System.currentTimeMillis()
)

data class CallSessionItem(
    val id: String = "",
    val roomCode: String = "",
    val callerId: String = "",
    val callerName: String = "",
    val callerAvatar: String = "😀",
    val calleeId: String = "",
    val calleeName: String = "",
    val callType: String = "VOICE", // VOICE | VIDEO
    val status: String = "RINGING", // RINGING | ACCEPTED | DECLINED | ENDED
    val offerSdp: String = "",
    val answerSdp: String = "",
    val timestamp: Long = System.currentTimeMillis()
)

data class CallIceCandidate(
    val id: String = "",
    val fromRole: String = "", // "caller" | "callee"
    val candidate: String = "",
    val sdpMid: String = "",
    val sdpMLineIndex: Int = 0
)

val V7_STICKER_PACK = listOf(
    "😂", "🔥", "❤️", "🎉", "👍", "🥳", "😍", "🙏",
    "💯", "😎", "😭", "🤯", "🫶", "✨", "🎁", "🚀",
    "🐱", "🦊", "🐼", "👑", "💐", "☕", "🎮", "🎵"
)

// =============================================================================
// REPOSITORY TỔNG HỢP CHO CÁC TÍNH NĂNG v7.0
// =============================================================================

object V7FeaturesRepository {
    private val db: FirebaseFirestore by lazy { FirebaseFirestore.getInstance() }

    // -------------------------------------------------------------------------
    // 1. BÌNH CHỌN (POLL) TRÊN BẢNG TIN
    // -------------------------------------------------------------------------

    fun observeAllFeedPolls(): Flow<Map<String, FeedPollData>> = callbackFlow {
        val reg = db.collection("feed_polls")
            .limit(200)
            .addSnapshotListener { snap, error ->
                if (error != null || snap == null) {
                    trySend(emptyMap())
                    return@addSnapshotListener
                }
                val map = mutableMapOf<String, FeedPollData>()
                snap.documents.forEach { doc ->
                    val opts = ChatExtrasHelper.parsePollOptions(doc)
                    val q = doc.getString("question").orEmpty()
                    if (q.isNotBlank() && opts.isNotEmpty()) {
                        map[doc.id] = FeedPollData(
                            postId = doc.id,
                            question = q,
                            options = opts,
                            createdAt = doc.getLong("createdAt") ?: 0L
                        )
                    }
                }
                trySend(map)
            }
        awaitClose { reg.remove() }
    }

    suspend fun createFeedPoll(
        postId: String,
        question: String,
        options: List<String>
    ): Result<Unit> = runCatching {
        val cleanQ = question.trim()
        val cleanOpts = options.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(6)
        require(postId.isNotBlank() && cleanQ.isNotEmpty() && cleanOpts.size >= 2) {
            "Cần câu hỏi và ít nhất 2 lựa chọn"
        }
        val payload = mapOf(
            "postId" to postId,
            "question" to cleanQ,
            "pollOptions" to ChatExtrasHelper.buildPollOptionsPayload(cleanOpts),
            "createdAt" to System.currentTimeMillis()
        )
        db.collection("feed_polls").document(postId).set(payload).await()
    }

    suspend fun voteFeedPoll(postId: String, optionId: String, userId: String): Result<Unit> = runCatching {
        val docRef = db.collection("feed_polls").document(postId)
        ChatExtrasHelper.votePoll(db, docRef, optionId, userId)
    }

    // -------------------------------------------------------------------------
    // 2. XÓA THÔNG BÁO ĐƠN LẺ
    // -------------------------------------------------------------------------

    suspend fun deleteNotification(userId: String, notifId: String): Result<Unit> = runCatching {
        db.collection("users").document(userId)
            .collection("notifications").document(notifId)
            .delete().await()
    }

    // -------------------------------------------------------------------------
    // 3. STORY HIGHLIGHTS (TIN NỔI BẬT TRÊN PROFILE)
    // -------------------------------------------------------------------------

    fun observeStoryHighlights(userId: String): Flow<List<StoryHighlight>> = callbackFlow {
        if (userId.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val reg = db.collection("story_highlights")
            .whereEqualTo("userId", userId)
            .addSnapshotListener { snap, error ->
                if (error != null || snap == null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap.documents.map { doc ->
                    StoryHighlight(
                        id = doc.id,
                        userId = doc.getString("userId").orEmpty(),
                        title = doc.getString("title")?.takeIf { it.isNotBlank() } ?: "Nổi bật",
                        textContent = doc.getString("textContent").orEmpty(),
                        imageUrl = doc.getString("imageUrl").orEmpty(),
                        bgColorHex = doc.getLong("bgColorHex") ?: 0xFF6366F1L,
                        createdAt = doc.getLong("createdAt") ?: 0L
                    )
                }.sortedByDescending { it.createdAt }
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun saveStoryToHighlight(
        userId: String,
        title: String,
        story: StoryItem
    ): Result<Unit> = runCatching {
        val ref = db.collection("story_highlights").document()
        ref.set(
            mapOf(
                "id" to ref.id,
                "userId" to userId,
                "title" to title.trim().ifBlank { "Tin nổi bật" }.take(28),
                "textContent" to story.textContent,
                "imageUrl" to story.imageUrl,
                "bgColorHex" to story.bgColorHex,
                "createdAt" to System.currentTimeMillis()
            )
        ).await()
    }

    suspend fun deleteStoryHighlight(highlightId: String): Result<Unit> = runCatching {
        db.collection("story_highlights").document(highlightId).delete().await()
    }

    // -------------------------------------------------------------------------
    // 4. QUẢN TRỊ HỘI NHÓM (DUYỆT PRIVATE, PHÂN QUYỀN ADMIN NHÓM, GHIM BÀI, SỬA/XÓA NHÓM)
    // -------------------------------------------------------------------------

    fun observeGroupMeta(groupId: String): Flow<CommunityGroupMeta> = callbackFlow {
        if (groupId.isBlank()) {
            trySend(CommunityGroupMeta())
            close()
            return@callbackFlow
        }
        val reg = db.collection("community_group_meta").document(groupId)
            .addSnapshotListener { doc, _ ->
                if (doc != null && doc.exists()) {
                    @Suppress("UNCHECKED_CAST")
                    val admins = (doc.get("adminIds") as? List<String>).orEmpty()
                    trySend(
                        CommunityGroupMeta(
                            groupId = groupId,
                            adminIds = admins,
                            pinnedPostId = doc.getString("pinnedPostId").orEmpty()
                        )
                    )
                } else {
                    trySend(CommunityGroupMeta(groupId = groupId))
                }
            }
        awaitClose { reg.remove() }
    }

    suspend fun setGroupPinnedPost(groupId: String, postId: String): Result<Unit> = runCatching {
        db.collection("community_group_meta").document(groupId)
            .set(mapOf("groupId" to groupId, "pinnedPostId" to postId), SetOptions.merge())
            .await()
    }

    suspend fun toggleGroupAdmin(groupId: String, memberId: String, makeAdmin: Boolean): Result<Unit> = runCatching {
        val op = if (makeAdmin) FieldValue.arrayUnion(memberId) else FieldValue.arrayRemove(memberId)
        db.collection("community_group_meta").document(groupId)
            .set(mapOf("groupId" to groupId, "adminIds" to op), SetOptions.merge())
            .await()
    }

    suspend fun kickMemberFromCommunityGroup(groupId: String, memberId: String): Result<Unit> = runCatching {
        db.collection("community_groups").document(groupId)
            .update("memberIds", FieldValue.arrayRemove(memberId))
            .await()
        runCatching {
            db.collection("community_group_meta").document(groupId)
                .update("adminIds", FieldValue.arrayRemove(memberId))
                .await()
        }
    }

    suspend fun updateCommunityGroupInfo(
        groupId: String,
        name: String,
        description: String,
        privacy: String
    ): Result<Unit> = runCatching {
        require(name.trim().isNotEmpty()) { "Tên nhóm không được trống" }
        db.collection("community_groups").document(groupId)
            .update(
                mapOf(
                    "name" to name.trim(),
                    "description" to description.trim(),
                    "privacy" to privacy
                )
            ).await()
    }

    suspend fun deleteCommunityGroup(groupId: String): Result<Unit> = runCatching {
        db.collection("community_groups").document(groupId).delete().await()
        runCatching { db.collection("community_group_meta").document(groupId).delete().await() }
    }

    fun observeGroupJoinRequests(groupId: String): Flow<List<CommunityGroupJoinRequest>> = callbackFlow {
        if (groupId.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val reg = db.collection("community_group_join_requests")
            .whereEqualTo("groupId", groupId)
            .addSnapshotListener { snap, error ->
                if (error != null || snap == null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap.documents.map { doc ->
                    CommunityGroupJoinRequest(
                        id = doc.id,
                        groupId = doc.getString("groupId").orEmpty(),
                        userId = doc.getString("userId").orEmpty(),
                        userName = doc.getString("userName") ?: "Thành viên",
                        userAvatar = doc.getString("userAvatar")?.takeIf { it.isNotBlank() } ?: "😀",
                        status = doc.getString("status") ?: "PENDING",
                        timestamp = doc.getLong("timestamp") ?: 0L
                    )
                }.filter { it.status == "PENDING" }.sortedByDescending { it.timestamp }
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun requestJoinPrivateGroup(groupId: String, user: UserAccount): Result<Unit> = runCatching {
        val docId = "${groupId}_${user.id}"
        db.collection("community_group_join_requests").document(docId)
            .set(
                mapOf(
                    "id" to docId,
                    "groupId" to groupId,
                    "userId" to user.id,
                    "userName" to user.displayName,
                    "userAvatar" to user.avatarUrl,
                    "status" to "PENDING",
                    "timestamp" to System.currentTimeMillis()
                )
            ).await()
    }

    suspend fun approveGroupJoinRequest(req: CommunityGroupJoinRequest): Result<Unit> = runCatching {
        db.collection("community_groups").document(req.groupId)
            .update("memberIds", FieldValue.arrayUnion(req.userId))
            .await()
        db.collection("community_group_join_requests").document(req.id)
            .update("status", "APPROVED")
            .await()
    }

    suspend fun rejectGroupJoinRequest(requestId: String): Result<Unit> = runCatching {
        db.collection("community_group_join_requests").document(requestId)
            .update("status", "REJECTED")
            .await()
    }

    // -------------------------------------------------------------------------
    // 5. NÂNG CẤP CHAT MESSENGER (SỬA TIN NHẮN, GHIM TIN RIÊNG/NHÓM, QUẢN LÝ NHÓM CHAT)
    // -------------------------------------------------------------------------

    fun observeEditedMessagesMap(): Flow<Map<String, EditedMessageOverlay>> = callbackFlow {
        val reg = db.collection("edited_messages")
            .limit(400)
            .addSnapshotListener { snap, error ->
                if (error != null || snap == null) {
                    trySend(emptyMap())
                    return@addSnapshotListener
                }
                val map = mutableMapOf<String, EditedMessageOverlay>()
                snap.documents.forEach { doc ->
                    val txt = doc.getString("newContent").orEmpty()
                    if (txt.isNotBlank()) {
                        map[doc.id] = EditedMessageOverlay(
                            messageId = doc.id,
                            newContent = txt,
                            editedAt = doc.getLong("editedAt") ?: 0L
                        )
                    }
                }
                trySend(map)
            }
        awaitClose { reg.remove() }
    }

    suspend fun editChatMessageOverlay(messageId: String, newContent: String): Result<Unit> = runCatching {
        val clean = newContent.trim()
        require(clean.isNotEmpty()) { "Nội dung mới không được trống" }
        db.collection("edited_messages").document(messageId)
            .set(
                mapOf(
                    "messageId" to messageId,
                    "newContent" to clean,
                    "editedAt" to System.currentTimeMillis()
                ),
                SetOptions.merge()
            ).await()
    }

    fun observeRoomPinnedMessage(roomKey: String): Flow<RoomPinnedMessage?> = callbackFlow {
        if (roomKey.isBlank()) {
            trySend(null)
            close()
            return@callbackFlow
        }
        val reg = db.collection("room_pinned_messages").document(roomKey)
            .addSnapshotListener { doc, _ ->
                if (doc != null && doc.exists()) {
                    val msgId = doc.getString("messageId").orEmpty()
                    if (msgId.isNotBlank()) {
                        trySend(
                            RoomPinnedMessage(
                                roomKey = roomKey,
                                messageId = msgId,
                                senderName = doc.getString("senderName").orEmpty(),
                                preview = doc.getString("preview").orEmpty(),
                                updatedAt = doc.getLong("updatedAt") ?: 0L
                            )
                        )
                    } else trySend(null)
                } else trySend(null)
            }
        awaitClose { reg.remove() }
    }

    suspend fun pinRoomMessage(
        roomKey: String,
        messageId: String,
        senderName: String,
        preview: String
    ): Result<Unit> = runCatching {
        db.collection("room_pinned_messages").document(roomKey)
            .set(
                mapOf(
                    "roomKey" to roomKey,
                    "messageId" to messageId,
                    "senderName" to senderName,
                    "preview" to preview.take(120),
                    "updatedAt" to System.currentTimeMillis()
                )
            ).await()
    }

    suspend fun unpinRoomMessage(roomKey: String): Result<Unit> = runCatching {
        db.collection("room_pinned_messages").document(roomKey).delete().await()
    }

    suspend fun addMemberToChatGroup(groupId: String, userId: String): Result<Unit> = runCatching {
        db.collection("group_chats").document(groupId)
            .update("memberIds", FieldValue.arrayUnion(userId))
            .await()
    }

    suspend fun removeMemberFromChatGroup(groupId: String, userId: String): Result<Unit> = runCatching {
        db.collection("group_chats").document(groupId)
            .update("memberIds", FieldValue.arrayRemove(userId))
            .await()
    }

    suspend fun renameChatGroup(groupId: String, newName: String, newEmoji: String): Result<Unit> = runCatching {
        require(newName.trim().isNotEmpty()) { "Tên nhóm không được trống" }
        db.collection("group_chats").document(groupId)
            .update(mapOf("name" to newName.trim(), "avatarEmoji" to newEmoji))
            .await()
    }

    // -------------------------------------------------------------------------
    // 6. CHỌC (POKE) KIỂU FACEBOOK
    // -------------------------------------------------------------------------

    suspend fun sendPoke(fromUser: UserAccount, toUserId: String): Result<Unit> = runCatching {
        require(fromUser.id != toUserId) { "Không thể tự chọc chính mình" }
        val docId = "${fromUser.id}_${toUserId}"
        db.collection("user_pokes").document(docId)
            .set(
                mapOf(
                    "id" to docId,
                    "fromUserId" to fromUser.id,
                    "fromUserName" to fromUser.displayName,
                    "fromUserAvatar" to fromUser.avatarUrl,
                    "toUserId" to toUserId,
                    "timestamp" to System.currentTimeMillis()
                )
            ).await()
    }

    fun observeIncomingPokes(myUserId: String): Flow<List<PokeEvent>> = callbackFlow {
        if (myUserId.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val reg = db.collection("user_pokes")
            .whereEqualTo("toUserId", myUserId)
            .addSnapshotListener { snap, error ->
                if (error != null || snap == null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap.documents.map { doc ->
                    PokeEvent(
                        id = doc.id,
                        fromUserId = doc.getString("fromUserId").orEmpty(),
                        fromUserName = doc.getString("fromUserName") ?: "Thành viên",
                        fromUserAvatar = doc.getString("fromUserAvatar")?.takeIf { it.isNotBlank() } ?: "😀",
                        toUserId = doc.getString("toUserId").orEmpty(),
                        timestamp = doc.getLong("timestamp") ?: 0L
                    )
                }.sortedByDescending { it.timestamp }
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun dismissPoke(pokeId: String) {
        runCatching { db.collection("user_pokes").document(pokeId).delete().await() }
    }

    // -------------------------------------------------------------------------
    // 7. VIDEO NGẮN / REELS
    // -------------------------------------------------------------------------

    fun observeReels(): Flow<List<ReelVideoItem>> = callbackFlow {
        val reg = db.collection("reels_videos")
            .orderBy("timestamp", Query.Direction.DESCENDING)
            .limit(80)
            .addSnapshotListener { snap, error ->
                if (error != null || snap == null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap.documents.map { doc ->
                    @Suppress("UNCHECKED_CAST")
                    val likes = (doc.get("likedBy") as? List<String>).orEmpty()
                    ReelVideoItem(
                        id = doc.id,
                        authorId = doc.getString("authorId").orEmpty(),
                        authorName = doc.getString("authorName") ?: "Thành viên",
                        authorAvatar = doc.getString("authorAvatar")?.takeIf { it.isNotBlank() } ?: "😀",
                        caption = doc.getString("caption").orEmpty(),
                        videoUrl = doc.getString("videoUrl").orEmpty(),
                        likedBy = likes,
                        viewCount = (doc.getLong("viewCount") ?: 0L).toInt(),
                        commentCount = (doc.getLong("commentCount") ?: 0L).toInt(),
                        timestamp = doc.getLong("timestamp") ?: 0L
                    )
                }
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun createReel(author: UserAccount, caption: String, videoUrl: String): Result<Unit> = runCatching {
        val cleanUrl = videoUrl.trim()
        require(cleanUrl.startsWith("http://", true) || cleanUrl.startsWith("https://", true)) {
            "Vui lòng nhập đường dẫn video http(s):// hợp lệ (.mp4 / Cloudinary / Direct URL)"
        }
        val ref = db.collection("reels_videos").document()
        ref.set(
            mapOf(
                "id" to ref.id,
                "authorId" to author.id,
                "authorName" to author.displayName,
                "authorAvatar" to author.avatarUrl,
                "caption" to caption.trim(),
                "videoUrl" to cleanUrl,
                "likedBy" to emptyList<String>(),
                "viewCount" to 1,
                "commentCount" to 0,
                "timestamp" to System.currentTimeMillis()
            )
        ).await()
    }

    suspend fun toggleLikeReel(reelId: String, userId: String, currentlyLiked: Boolean): Result<Unit> = runCatching {
        val op = if (currentlyLiked) FieldValue.arrayRemove(userId) else FieldValue.arrayUnion(userId)
        db.collection("reels_videos").document(reelId).update("likedBy", op).await()
    }

    suspend fun incrementReelView(reelId: String) {
        runCatching {
            db.collection("reels_videos").document(reelId)
                .update("viewCount", FieldValue.increment(1L))
                .await()
        }
    }

    suspend fun deleteReel(reelId: String): Result<Unit> = runCatching {
        db.collection("reels_videos").document(reelId).delete().await()
    }

    // -------------------------------------------------------------------------
    // 8. GỌI THOẠI & GỌI VIDEO TRỰC TIẾP TRONG APP (P2P WEBRTC + FIRESTORE SIGNALING)
    // -------------------------------------------------------------------------

    suspend fun startCallSession(
        caller: UserAccount,
        callee: UserAccount,
        callType: String // "VOICE" | "VIDEO"
    ): Result<CallSessionItem> = runCatching {
        val callId = UUID.randomUUID().toString()
        val roomCode = "ChatOnline_${listOf(caller.id, callee.id).sorted().joinToString("_").take(18)}_${System.currentTimeMillis() % 10000}"
        val item = CallSessionItem(
            id = callId,
            roomCode = roomCode,
            callerId = caller.id,
            callerName = caller.displayName,
            callerAvatar = caller.avatarUrl,
            calleeId = callee.id,
            calleeName = callee.displayName,
            callType = callType,
            status = "RINGING",
            offerSdp = "",
            answerSdp = "",
            timestamp = System.currentTimeMillis()
        )
        db.collection("call_sessions").document(callId)
            .set(
                mapOf(
                    "id" to item.id,
                    "roomCode" to item.roomCode,
                    "callerId" to item.callerId,
                    "callerName" to item.callerName,
                    "callerAvatar" to item.callerAvatar,
                    "calleeId" to item.calleeId,
                    "calleeName" to item.calleeName,
                    "callType" to item.callType,
                    "status" to item.status,
                    "offerSdp" to "",
                    "answerSdp" to "",
                    "timestamp" to item.timestamp
                )
            ).await()
        item
    }

    fun observeIncomingCalls(myUserId: String): Flow<CallSessionItem?> = callbackFlow {
        if (myUserId.isBlank()) {
            trySend(null)
            close()
            return@callbackFlow
        }
        val reg = db.collection("call_sessions")
            .whereEqualTo("calleeId", myUserId)
            .addSnapshotListener { snap, error ->
                if (error != null || snap == null) {
                    trySend(null)
                    return@addSnapshotListener
                }
                val now = System.currentTimeMillis()
                val active = snap.documents.map { doc ->
                    CallSessionItem(
                        id = doc.id,
                        roomCode = doc.getString("roomCode").orEmpty(),
                        callerId = doc.getString("callerId").orEmpty(),
                        callerName = doc.getString("callerName") ?: "Thành viên",
                        callerAvatar = doc.getString("callerAvatar")?.takeIf { it.isNotBlank() } ?: "😀",
                        calleeId = doc.getString("calleeId").orEmpty(),
                        calleeName = doc.getString("calleeName").orEmpty(),
                        callType = doc.getString("callType") ?: "VOICE",
                        status = doc.getString("status") ?: "ENDED",
                        offerSdp = doc.getString("offerSdp").orEmpty(),
                        answerSdp = doc.getString("answerSdp").orEmpty(),
                        timestamp = doc.getLong("timestamp") ?: 0L
                    )
                }.filter { it.status == "RINGING" && (now - it.timestamp) <= 65_000L }
                    .maxByOrNull { it.timestamp }
                trySend(active)
            }
        awaitClose { reg.remove() }
    }

    fun observeCallSession(callId: String): Flow<CallSessionItem?> = callbackFlow {
        if (callId.isBlank()) {
            trySend(null)
            close()
            return@callbackFlow
        }
        val reg = db.collection("call_sessions").document(callId)
            .addSnapshotListener { doc, _ ->
                if (doc != null && doc.exists()) {
                    trySend(
                        CallSessionItem(
                            id = doc.id,
                            roomCode = doc.getString("roomCode").orEmpty(),
                            callerId = doc.getString("callerId").orEmpty(),
                            callerName = doc.getString("callerName").orEmpty(),
                            callerAvatar = doc.getString("callerAvatar").orEmpty(),
                            calleeId = doc.getString("calleeId").orEmpty(),
                            calleeName = doc.getString("calleeName").orEmpty(),
                            callType = doc.getString("callType") ?: "VOICE",
                            status = doc.getString("status") ?: "ENDED",
                            offerSdp = doc.getString("offerSdp").orEmpty(),
                            answerSdp = doc.getString("answerSdp").orEmpty(),
                            timestamp = doc.getLong("timestamp") ?: 0L
                        )
                    )
                } else trySend(null)
            }
        awaitClose { reg.remove() }
    }

    suspend fun saveCallOfferSdp(callId: String, sdp: String) {
        if (callId.isBlank() || sdp.isBlank()) return
        runCatching {
            db.collection("call_sessions").document(callId)
                .set(mapOf("offerSdp" to sdp), SetOptions.merge())
                .await()
        }
    }

    suspend fun saveCallAnswerSdp(callId: String, sdp: String) {
        if (callId.isBlank() || sdp.isBlank()) return
        runCatching {
            db.collection("call_sessions").document(callId)
                .set(mapOf("answerSdp" to sdp, "status" to "ACCEPTED"), SetOptions.merge())
                .await()
        }
    }

    suspend fun addCallIceCandidate(
        callId: String,
        fromRole: String,
        candidate: String,
        sdpMid: String,
        sdpMLineIndex: Int
    ) {
        if (callId.isBlank() || candidate.isBlank()) return
        runCatching {
            db.collection("call_sessions").document(callId)
                .collection("candidates")
                .add(
                    mapOf(
                        "fromRole" to fromRole,
                        "candidate" to candidate,
                        "sdpMid" to sdpMid,
                        "sdpMLineIndex" to sdpMLineIndex,
                        "timestamp" to System.currentTimeMillis()
                    )
                ).await()
        }
    }

    fun observeRemoteIceCandidates(callId: String, remoteRole: String): Flow<List<CallIceCandidate>> = callbackFlow {
        if (callId.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val reg = db.collection("call_sessions").document(callId)
            .collection("candidates")
            .whereEqualTo("fromRole", remoteRole)
            .addSnapshotListener { snap, error ->
                if (error != null || snap == null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap.documents.map { doc ->
                    CallIceCandidate(
                        id = doc.id,
                        fromRole = doc.getString("fromRole").orEmpty(),
                        candidate = doc.getString("candidate").orEmpty(),
                        sdpMid = doc.getString("sdpMid").orEmpty(),
                        sdpMLineIndex = (doc.getLong("sdpMLineIndex") ?: 0L).toInt()
                    )
                }.filter { it.candidate.isNotBlank() }
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun updateCallStatus(callId: String, status: String) {
        if (callId.isBlank()) return
        runCatching {
            db.collection("call_sessions").document(callId)
                .update("status", status)
                .await()
        }
    }

    // -------------------------------------------------------------------------
    // 9. LỊCH SỬ TÌM KIẾM GẦN ĐÂY (LOCAL SHARED PREFERENCES)
    // -------------------------------------------------------------------------

    private const val SEARCH_PREFS = "chat_online_search_history"
    private const val KEY_RECENT = "recent_queries_v7"

    fun getRecentSearches(context: Context): List<String> {
        val raw = context.getSharedPreferences(SEARCH_PREFS, Context.MODE_PRIVATE)
            .getString(KEY_RECENT, "").orEmpty()
        return raw.split("||").map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(8)
    }

    fun addRecentSearch(context: Context, query: String) {
        val clean = query.trim().replace("||", " ")
        if (clean.length < 2) return
        val updated = (listOf(clean) + getRecentSearches(context).filterNot { it.equals(clean, true) }).take(8)
        context.getSharedPreferences(SEARCH_PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_RECENT, updated.joinToString("||")).apply()
    }

    fun clearRecentSearches(context: Context) {
        context.getSharedPreferences(SEARCH_PREFS, Context.MODE_PRIVATE)
            .edit().remove(KEY_RECENT).apply()
    }
}
