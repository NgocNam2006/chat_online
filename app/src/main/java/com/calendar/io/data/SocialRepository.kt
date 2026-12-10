package com.calendar.io.data

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

typealias PostExtrasMap = Map<String, PostExtraData>
typealias UserSocialMetaMap = Map<String, UserSocialMeta>

object SocialRepository {
    private val db: FirebaseFirestore by lazy { FirebaseFirestore.getInstance() }

    // =========================================================================
    // 1. TIN 24 GIỜ (STORIES)
    // =========================================================================

    fun observeActiveStories(): Flow<List<StoryItem>> = callbackFlow {
        val reg = db.collection("stories")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(100)
            .addSnapshotListener { snap, error ->
                if (error != null || snap == null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val now = System.currentTimeMillis()
                val list = snap.documents.mapNotNull { doc ->
                    val created = doc.getLong("createdAt") ?: 0L
                    val expires = doc.getLong("expiresAt") ?: (created + 24L * 60L * 60L * 1000L)
                    if (expires <= now) return@mapNotNull null

                    @Suppress("UNCHECKED_CAST")
                    val viewers = (doc.get("viewerIds") as? List<String>).orEmpty()

                    StoryItem(
                        id = doc.id,
                        authorId = doc.getString("authorId").orEmpty(),
                        authorName = doc.getString("authorName") ?: "Thành viên",
                        authorAvatar = doc.getString("authorAvatar")?.takeIf { it.isNotBlank() } ?: "😀",
                        textContent = doc.getString("textContent").orEmpty(),
                        imageUrl = doc.getString("imageUrl").orEmpty(),
                        bgColorHex = doc.getLong("bgColorHex") ?: 0xFF6366F1L,
                        viewerIds = viewers,
                        createdAt = created,
                        expiresAt = expires
                    )
                }
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun createStory(
        authorId: String,
        authorName: String,
        authorAvatar: String,
        textContent: String,
        imageUrl: String,
        bgColorHex: Long
    ): Result<Unit> = runCatching {
        require(textContent.isNotBlank() || imageUrl.isNotBlank()) {
            "Vui lòng nhập nội dung hoặc chọn ảnh cho Tin 24h"
        }
        val now = System.currentTimeMillis()
        val ref = db.collection("stories").document()
        ref.set(
            mapOf(
                "id" to ref.id,
                "authorId" to authorId,
                "authorName" to authorName,
                "authorAvatar" to authorAvatar,
                "textContent" to textContent.trim(),
                "imageUrl" to imageUrl,
                "bgColorHex" to bgColorHex,
                "viewerIds" to listOf(authorId),
                "createdAt" to now,
                "expiresAt" to (now + 24L * 60L * 60L * 1000L)
            )
        ).await()
    }

    suspend fun markStoryViewed(storyId: String, viewerId: String) {
        if (storyId.isBlank() || viewerId.isBlank()) return
        runCatching {
            db.collection("stories").document(storyId)
                .update("viewerIds", FieldValue.arrayUnion(viewerId))
                .await()
        }
    }

    suspend fun deleteStory(storyId: String): Result<Unit> = runCatching {
        db.collection("stories").document(storyId).delete().await()
    }

    // =========================================================================
    // 2. DỮ LIỆU MỞ RỘNG BÀI VIẾT: 6 BIỂU CẢM, ALBUM ẢNH, QUYỀN RIÊNG TƯ, QUOTE, SỬA BÀI
    // =========================================================================

    fun observeAllPostExtras(): Flow<PostExtrasMap> = callbackFlow {
        val reg = db.collection("post_extras")
            .limit(300)
            .addSnapshotListener { snap, error ->
                if (error != null || snap == null) {
                    trySend(emptyMap())
                    return@addSnapshotListener
                }
                val result = mutableMapOf<String, PostExtraData>()
                snap.documents.forEach { doc ->
                    @Suppress("UNCHECKED_CAST")
                    val extraImages = (doc.get("extraImages") as? List<String>).orEmpty()
                    @Suppress("UNCHECKED_CAST")
                    val rawReactions = (doc.get("reactions") as? Map<String, List<String>>).orEmpty()
                    @Suppress("UNCHECKED_CAST")
                    val taggedIds = (doc.get("taggedUserIds") as? List<String>).orEmpty()
                    @Suppress("UNCHECKED_CAST")
                    val taggedNames = (doc.get("taggedUserNames") as? List<String>).orEmpty()

                    result[doc.id] = PostExtraData(
                        postId = doc.id,
                        privacy = doc.getString("privacy") ?: PostPrivacy.PUBLIC.code,
                        feeling = doc.getString("feeling").orEmpty(),
                        extraImages = extraImages,
                        reactions = rawReactions,
                        isEdited = doc.getBoolean("isEdited") ?: false,
                        editedContent = doc.getString("editedContent").orEmpty(),
                        quoteAuthorName = doc.getString("quoteAuthorName").orEmpty(),
                        quoteContent = doc.getString("quoteContent").orEmpty(),
                        quoteImageUrl = doc.getString("quoteImageUrl").orEmpty(),
                        taggedUserIds = taggedIds,
                        taggedUserNames = taggedNames,
                        updatedAt = doc.getLong("updatedAt") ?: 0L
                    )
                }
                trySend(result)
            }
        awaitClose { reg.remove() }
    }

    suspend fun savePostExtraMetadata(
        postId: String,
        privacy: PostPrivacy,
        feeling: String = "",
        extraImages: List<String> = emptyList(),
        quoteAuthorName: String = "",
        quoteContent: String = "",
        quoteImageUrl: String = "",
        taggedUserIds: List<String> = emptyList(),
        taggedUserNames: List<String> = emptyList()
    ): Result<Unit> = runCatching {
        if (postId.isBlank()) return@runCatching
        val data = hashMapOf<String, Any>(
            "postId" to postId,
            "privacy" to privacy.code,
            "feeling" to feeling.trim(),
            "extraImages" to extraImages,
            "quoteAuthorName" to quoteAuthorName,
            "quoteContent" to quoteContent,
            "quoteImageUrl" to quoteImageUrl,
            "taggedUserIds" to taggedUserIds,
            "taggedUserNames" to taggedUserNames,
            "updatedAt" to System.currentTimeMillis()
        )
        db.collection("post_extras").document(postId)
            .set(data, SetOptions.merge())
            .await()
    }

    suspend fun togglePostReaction(
        postId: String,
        emoji: String,
        userId: String
    ): Result<Unit> = runCatching {
        val docRef = db.collection("post_extras").document(postId)
        db.runTransaction { tx ->
            val snap = tx.get(docRef)
            @Suppress("UNCHECKED_CAST")
            val currentMap = ((snap.get("reactions") as? Map<String, List<String>>).orEmpty())
                .mapValues { it.value.toMutableList() }
                .toMutableMap()

            val alreadyHasThis = currentMap[emoji]?.contains(userId) == true

            currentMap.values.forEach { list -> list.remove(userId) }

            if (!alreadyHasThis) {
                val list = currentMap.getOrPut(emoji) { mutableListOf() }
                list.add(userId)
            }

            val cleaned = currentMap.filterValues { it.isNotEmpty() }
            tx.set(
                docRef,
                mapOf(
                    "postId" to postId,
                    "reactions" to cleaned,
                    "updatedAt" to System.currentTimeMillis()
                ),
                SetOptions.merge()
            )
        }.await()
    }

    suspend fun editPostContent(
        postId: String,
        newContent: String,
        newPrivacy: PostPrivacy
    ): Result<Unit> = runCatching {
        val clean = newContent.trim()
        db.collection("post_extras").document(postId)
            .set(
                mapOf(
                    "postId" to postId,
                    "isEdited" to true,
                    "editedContent" to clean,
                    "privacy" to newPrivacy.code,
                    "updatedAt" to System.currentTimeMillis()
                ),
                SetOptions.merge()
            ).await()

        runCatching {
            db.collection("social_posts").document(postId)
                .update("content", clean)
                .await()
        }
    }

    // =========================================================================
    // 3. BÌNH LUẬN LỒNG NHAU (NESTED COMMENTS + LIKE + @MENTION + ẢNH/STICKER)
    // =========================================================================

    fun observeNestedComments(postId: String): Flow<List<NestedComment>> = callbackFlow {
        if (postId.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val reg = db.collection("post_comments_v2")
            .whereEqualTo("postId", postId)
            .addSnapshotListener { snap, error ->
                if (error != null || snap == null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap.documents.map { doc ->
                    @Suppress("UNCHECKED_CAST")
                    val likes = (doc.get("likedBy") as? List<String>).orEmpty()
                    NestedComment(
                        id = doc.id,
                        postId = doc.getString("postId").orEmpty(),
                        parentCommentId = doc.getString("parentCommentId").orEmpty(),
                        replyToName = doc.getString("replyToName").orEmpty(),
                        authorId = doc.getString("authorId").orEmpty(),
                        authorName = doc.getString("authorName") ?: "Thành viên",
                        authorAvatar = doc.getString("authorAvatar")?.takeIf { it.isNotBlank() } ?: "😀",
                        content = doc.getString("content").orEmpty(),
                        imageUrl = doc.getString("imageUrl").orEmpty(),
                        sticker = doc.getString("sticker").orEmpty(),
                        likedBy = likes,
                        timestamp = doc.getLong("timestamp") ?: 0L
                    )
                }.sortedBy { it.timestamp }
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun addNestedComment(
        postId: String,
        parentCommentId: String = "",
        replyToName: String = "",
        authorId: String,
        authorName: String,
        authorAvatar: String,
        content: String,
        imageUrl: String = "",
        sticker: String = ""
    ): Result<Unit> = runCatching {
        val clean = content.trim()
        require(clean.isNotEmpty() || imageUrl.isNotBlank() || sticker.isNotBlank()) { "Nội dung bình luận trống" }
        val ref = db.collection("post_comments_v2").document()
        ref.set(
            mapOf(
                "id" to ref.id,
                "postId" to postId,
                "parentCommentId" to parentCommentId,
                "replyToName" to replyToName,
                "authorId" to authorId,
                "authorName" to authorName,
                "authorAvatar" to authorAvatar,
                "content" to clean,
                "imageUrl" to imageUrl,
                "sticker" to sticker,
                "likedBy" to emptyList<String>(),
                "timestamp" to System.currentTimeMillis()
            )
        ).await()
        // Đồng bộ lại commentCount trên social_posts nếu đây là bài trên Bảng tin
        runCatching {
            db.collection("social_posts").document(postId)
                .update("commentCount", FieldValue.increment(1L))
                .await()
        }
    }

    suspend fun toggleLikeNestedComment(
        commentId: String,
        userId: String,
        currentlyLiked: Boolean
    ): Result<Unit> = runCatching {
        val op = if (currentlyLiked) FieldValue.arrayRemove(userId) else FieldValue.arrayUnion(userId)
        db.collection("post_comments_v2").document(commentId)
            .update("likedBy", op)
            .await()
    }

    suspend fun deleteNestedComment(
        commentId: String,
        postId: String = "",
        isGroupPost: Boolean = false
    ): Result<Unit> = runCatching {
        val targetPostId = if (postId.isNotBlank()) {
            postId
        } else {
            runCatching {
                db.collection("post_comments_v2").document(commentId).get().await().getString("postId").orEmpty()
            }.getOrDefault("")
        }
        db.collection("post_comments_v2").document(commentId).delete().await()
        if (targetPostId.isNotBlank()) {
            val remaining = runCatching {
                db.collection("post_comments_v2")
                    .whereEqualTo("postId", targetPostId)
                    .get()
                    .await()
                    .size()
            }.getOrNull()
            if (remaining != null) {
                val col = if (isGroupPost) "community_group_posts" else "social_posts"
                runCatching {
                    db.collection(col).document(targetPostId)
                        .update("commentCount", remaining)
                        .await()
                }
            }
        }
    }

    // =========================================================================
    // 4. TÍCH XANH XÁC MINH & GHIM BÀI VIẾT TRANG CÁ NHÂN
    // =========================================================================

    fun observeAllUserSocialMeta(): Flow<UserSocialMetaMap> = callbackFlow {
        val reg = db.collection("user_social_meta")
            .limit(300)
            .addSnapshotListener { snap, error ->
                if (error != null || snap == null) {
                    trySend(emptyMap())
                    return@addSnapshotListener
                }
                val map = mutableMapOf<String, UserSocialMeta>()
                snap.documents.forEach { doc ->
                    map[doc.id] = UserSocialMeta(
                        userId = doc.id,
                        isVerified = doc.getBoolean("isVerified") ?: false,
                        pinnedPostId = doc.getString("pinnedPostId").orEmpty(),
                        isProfileLocked = doc.getBoolean("isProfileLocked") ?: false,
                        isProfessionalMode = doc.getBoolean("isProfessionalMode") ?: false,
                        professionalCategory = doc.getString("professionalCategory")
                            ?.takeIf { it.isNotBlank() }
                            ?: "Người sáng tạo nội dung số"
                    )
                }
                trySend(map)
            }
        awaitClose { reg.remove() }
    }

    suspend fun setUserVerified(targetUserId: String, verified: Boolean): Result<Unit> = runCatching {
        db.collection("user_social_meta").document(targetUserId)
            .set(
                mapOf(
                    "userId" to targetUserId,
                    "isVerified" to verified
                ),
                SetOptions.merge()
            ).await()
    }

    suspend fun setPinnedPostForUser(userId: String, postId: String): Result<Unit> = runCatching {
        db.collection("user_social_meta").document(userId)
            .set(
                mapOf(
                    "userId" to userId,
                    "pinnedPostId" to postId
                ),
                SetOptions.merge()
            ).await()
    }

    suspend fun setProfileLocked(userId: String, locked: Boolean): Result<Unit> = runCatching {
        val ref = db.collection("user_social_meta").document(userId)
        if (locked) {
            val snap = ref.get().await()
            val proOn = snap.getBoolean("isProfessionalMode") ?: false
            require(!proOn) {
                "Bạn đang bật Chế độ chuyên nghiệp. Vui lòng tắt Chế độ chuyên nghiệp trước khi bật Khóa bảo vệ trang cá nhân!"
            }
        }
        ref.set(
            mapOf(
                "userId" to userId,
                "isProfileLocked" to locked
            ),
            SetOptions.merge()
        ).await()
    }

    suspend fun setProfessionalMode(
        userId: String,
        enabled: Boolean,
        category: String = "Người sáng tạo nội dung số"
    ): Result<Unit> = runCatching {
        val ref = db.collection("user_social_meta").document(userId)
        if (enabled) {
            val snap = ref.get().await()
            val lockOn = snap.getBoolean("isProfileLocked") ?: false
            require(!lockOn) {
                "Bạn đang bật Khóa bảo vệ trang cá nhân. Vui lòng tắt Khóa bảo vệ trước khi bật Chế độ chuyên nghiệp!"
            }
        }
        ref.set(
            mapOf(
                "userId" to userId,
                "isProfessionalMode" to enabled,
                "professionalCategory" to category.trim().ifBlank { "Người sáng tạo nội dung số" }
            ),
            SetOptions.merge()
        ).await()
    }

    suspend fun updateProfessionalCategory(userId: String, category: String): Result<Unit> = runCatching {
        db.collection("user_social_meta").document(userId)
            .set(
                mapOf(
                    "userId" to userId,
                    "professionalCategory" to category.trim().ifBlank { "Người sáng tạo nội dung số" }
                ),
                SetOptions.merge()
            ).await()
    }

    // =========================================================================
    // 5. HỘI NHÓM CỘNG ĐỒNG (FACEBOOK GROUPS)
    // =========================================================================

    fun observeCommunityGroups(): Flow<List<CommunityGroup>> = callbackFlow {
        val reg = db.collection("community_groups")
            .limit(100)
            .addSnapshotListener { snap, error ->
                if (error != null || snap == null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap.documents.map { doc ->
                    @Suppress("UNCHECKED_CAST")
                    val members = (doc.get("memberIds") as? List<String>).orEmpty()
                    CommunityGroup(
                        id = doc.id,
                        name = doc.getString("name") ?: "Hội nhóm",
                        description = doc.getString("description").orEmpty(),
                        iconEmoji = doc.getString("iconEmoji")?.takeIf { it.isNotBlank() } ?: "🌐",
                        coverUrl = doc.getString("coverUrl").orEmpty(),
                        privacy = doc.getString("privacy") ?: "PUBLIC",
                        creatorId = doc.getString("creatorId").orEmpty(),
                        creatorName = doc.getString("creatorName").orEmpty(),
                        memberIds = members,
                        createdAt = doc.getLong("createdAt") ?: 0L
                    )
                }.sortedByDescending { it.createdAt }
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun createCommunityGroup(
        name: String,
        description: String,
        iconEmoji: String,
        creatorId: String,
        creatorName: String,
        coverUrl: String = "",
        privacy: String = "PUBLIC"
    ): Result<Unit> = runCatching {
        require(name.isNotBlank()) { "Tên hội nhóm không được để trống" }
        val ref = db.collection("community_groups").document()
        ref.set(
            mapOf(
                "id" to ref.id,
                "name" to name.trim(),
                "description" to description.trim(),
                "iconEmoji" to iconEmoji.ifBlank { "🌐" },
                "coverUrl" to coverUrl,
                "privacy" to privacy,
                "creatorId" to creatorId,
                "creatorName" to creatorName,
                "memberIds" to listOf(creatorId),
                "createdAt" to System.currentTimeMillis()
            )
        ).await()
    }

    suspend fun updateCommunityGroupCover(
        groupId: String,
        coverUrl: String
    ): Result<Unit> = runCatching {
        db.collection("community_groups").document(groupId)
            .update("coverUrl", coverUrl)
            .await()
    }

    suspend fun toggleJoinCommunityGroup(
        groupId: String,
        userId: String,
        currentlyJoined: Boolean
    ): Result<Unit> = runCatching {
        val op = if (currentlyJoined) FieldValue.arrayRemove(userId) else FieldValue.arrayUnion(userId)
        db.collection("community_groups").document(groupId)
            .update("memberIds", op)
            .await()
    }

    suspend fun inviteUserToCommunityGroup(
        groupId: String,
        targetUserId: String
    ): Result<Unit> = runCatching {
        db.collection("community_groups").document(groupId)
            .update("memberIds", FieldValue.arrayUnion(targetUserId))
            .await()
    }

    fun observeCommunityGroupPosts(groupId: String): Flow<List<CommunityGroupPost>> = callbackFlow {
        if (groupId.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val reg = db.collection("community_group_posts")
            .whereEqualTo("groupId", groupId)
            .addSnapshotListener { snap, error ->
                if (error != null || snap == null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap.documents.map { doc ->
                    @Suppress("UNCHECKED_CAST")
                    val likes = (doc.get("likedBy") as? List<String>).orEmpty()
                    @Suppress("UNCHECKED_CAST")
                    val extras = (doc.get("extraImages") as? List<String>).orEmpty()
                    CommunityGroupPost(
                        id = doc.id,
                        groupId = doc.getString("groupId").orEmpty(),
                        authorId = doc.getString("authorId").orEmpty(),
                        authorName = doc.getString("authorName") ?: "Thành viên",
                        authorAvatar = doc.getString("authorAvatar")?.takeIf { it.isNotBlank() } ?: "😀",
                        content = doc.getString("content").orEmpty(),
                        imageUrl = doc.getString("imageUrl").orEmpty(),
                        extraImages = extras,
                        likedBy = likes,
                        commentCount = (doc.getLong("commentCount") ?: 0L).toInt(),
                        timestamp = doc.getLong("timestamp") ?: 0L
                    )
                }.sortedByDescending { it.timestamp }
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun createCommunityGroupPost(
        groupId: String,
        authorId: String,
        authorName: String,
        authorAvatar: String,
        content: String,
        imageUrl: String = "",
        extraImages: List<String> = emptyList()
    ): Result<Unit> = runCatching {
        require(content.isNotBlank() || imageUrl.isNotBlank() || extraImages.isNotEmpty()) {
            "Nhập nội dung hoặc chọn ảnh"
        }
        val ref = db.collection("community_group_posts").document()
        ref.set(
            mapOf(
                "id" to ref.id,
                "groupId" to groupId,
                "authorId" to authorId,
                "authorName" to authorName,
                "authorAvatar" to authorAvatar,
                "content" to content.trim(),
                "imageUrl" to imageUrl,
                "extraImages" to extraImages,
                "likedBy" to emptyList<String>(),
                "commentCount" to 0,
                "timestamp" to System.currentTimeMillis()
            )
        ).await()
    }

    suspend fun toggleLikeCommunityGroupPost(
        postId: String,
        userId: String,
        currentlyLiked: Boolean
    ): Result<Unit> = runCatching {
        val op = if (currentlyLiked) FieldValue.arrayRemove(userId) else FieldValue.arrayUnion(userId)
        db.collection("community_group_posts").document(postId)
            .update("likedBy", op)
            .await()
    }

    suspend fun incrementGroupPostCommentCount(postId: String) {
        if (postId.isBlank()) return
        runCatching {
            db.collection("community_group_posts").document(postId)
                .update("commentCount", FieldValue.increment(1L))
                .await()
        }
    }

    suspend fun deleteCommunityGroupPost(postId: String): Result<Unit> = runCatching {
        db.collection("community_group_posts").document(postId).delete().await()
    }

    // =========================================================================
    // 6. BÁO CÁO VI PHẠM (MODERATION REPORTS)
    // =========================================================================

    suspend fun submitContentReport(
        targetType: String,
        targetId: String,
        targetOwnerId: String,
        targetLabel: String,
        reporterId: String,
        reporterName: String,
        reason: String
    ): Result<Unit> = runCatching {
        val ref = db.collection("content_reports").document()
        ref.set(
            mapOf(
                "id" to ref.id,
                "targetType" to targetType,
                "targetId" to targetId,
                "targetOwnerId" to targetOwnerId,
                "targetLabel" to targetLabel.take(120),
                "reporterId" to reporterId,
                "reporterName" to reporterName,
                "reason" to reason.trim().ifBlank { "Nội dung vi phạm quy tắc cộng đồng" },
                "status" to "PENDING",
                "createdAt" to System.currentTimeMillis()
            )
        ).await()
    }

    fun observeAllReports(): Flow<List<ContentReport>> = callbackFlow {
        val reg = db.collection("content_reports")
            .limit(150)
            .addSnapshotListener { snap, error ->
                if (error != null || snap == null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap.documents.map { doc ->
                    ContentReport(
                        id = doc.id,
                        targetType = doc.getString("targetType") ?: "POST",
                        targetId = doc.getString("targetId").orEmpty(),
                        targetOwnerId = doc.getString("targetOwnerId").orEmpty(),
                        targetLabel = doc.getString("targetLabel").orEmpty(),
                        reporterId = doc.getString("reporterId").orEmpty(),
                        reporterName = doc.getString("reporterName") ?: "Thành viên",
                        reason = doc.getString("reason").orEmpty(),
                        status = doc.getString("status") ?: "PENDING",
                        createdAt = doc.getLong("createdAt") ?: 0L
                    )
                }.sortedByDescending { it.createdAt }
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun updateReportStatus(reportId: String, status: String): Result<Unit> = runCatching {
        db.collection("content_reports").document(reportId)
            .update("status", status)
            .await()
    }

    // =========================================================================
    // 7. CHỈ BÁO "ĐANG NHẬP..." & TIN NHẮN THOẠI (VOICE MESSAGES)
    // =========================================================================

    suspend fun updateTypingStatus(
        roomKey: String,
        userId: String,
        userName: String,
        isTyping: Boolean
    ) {
        if (roomKey.isBlank() || userId.isBlank()) return
        runCatching {
            val docRef = db.collection("typing_status").document(roomKey)
            val value = mapOf(
                "name" to userName,
                "updatedAt" to if (isTyping) System.currentTimeMillis() else 0L
            )
            docRef.set(mapOf("u_$userId" to value), SetOptions.merge()).await()
        }
    }

    fun observeTypingUsers(roomKey: String, myUserId: String): Flow<List<TypingUserInfo>> = callbackFlow {
        if (roomKey.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val reg = db.collection("typing_status").document(roomKey)
            .addSnapshotListener { doc, _ ->
                if (doc == null || !doc.exists()) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val now = System.currentTimeMillis()
                val active = mutableListOf<TypingUserInfo>()
                doc.data?.forEach { (key, raw) ->
                    if (key.startsWith("u_")) {
                        val uid = key.removePrefix("u_")
                        if (uid != myUserId) {
                            @Suppress("UNCHECKED_CAST")
                            val map = raw as? Map<String, Any?>
                            val ts = (map?.get("updatedAt") as? Number)?.toLong() ?: 0L
                            val name = (map?.get("name") as? String).orEmpty()
                            if (ts > 0L && (now - ts) <= 7_000L && name.isNotBlank()) {
                                active.add(TypingUserInfo(userId = uid, userName = name, updatedAt = ts))
                            }
                        }
                    }
                }
                trySend(active)
            }
        awaitClose { reg.remove() }
    }

    fun observeVoiceMessages(roomKey: String): Flow<List<VoiceMessageItem>> = callbackFlow {
        if (roomKey.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val reg = db.collection("voice_messages")
            .whereEqualTo("roomKey", roomKey)
            .addSnapshotListener { snap, error ->
                if (error != null || snap == null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap.documents.map { doc ->
                    VoiceMessageItem(
                        id = doc.id,
                        roomKey = doc.getString("roomKey").orEmpty(),
                        senderId = doc.getString("senderId").orEmpty(),
                        senderName = doc.getString("senderName") ?: "Thành viên",
                        audioBase64 = doc.getString("audioBase64").orEmpty(),
                        durationSec = (doc.getLong("durationSec") ?: 0L).toInt(),
                        timestamp = doc.getLong("timestamp") ?: 0L
                    )
                }.sortedBy { it.timestamp }
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun sendVoiceMessage(
        roomKey: String,
        senderId: String,
        senderName: String,
        audioBase64: String,
        durationSec: Int
    ): Result<Unit> = runCatching {
        require(audioBase64.isNotBlank()) { "Dữ liệu ghi âm trống" }
        val ref = db.collection("voice_messages").document()
        ref.set(
            mapOf(
                "id" to ref.id,
                "roomKey" to roomKey,
                "senderId" to senderId,
                "senderName" to senderName,
                "audioBase64" to audioBase64,
                "durationSec" to durationSec.coerceAtLeast(1),
                "timestamp" to System.currentTimeMillis()
            )
        ).await()
    }
}
