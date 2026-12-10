package com.calendar.io.data

import com.calendar.io.model.UserAccount
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

// =============================================================================
// MODELS CHO TRANG (FANPAGE) & QUẢNG CÁO TRANG KIỂU FACEBOOK
// =============================================================================

data class FanpageItem(
    val id: String = "",
    val name: String = "",
    val category: String = "Agency mạng xã hội",
    val bio: String = "",
    val avatarUrl: String = "🚩",
    val coverUrl: String = "",
    val creatorId: String = "",
    val creatorName: String = "",
    val adminIds: List<String> = emptyList(),
    val followerIds: List<String> = emptyList(),
    val boostedFollowers: Int = 0,
    val followingCount: Int = 0,
    val website: String = "",
    val phone: String = "",
    val address: String = "",
    val isVerified: Boolean = false,
    val blockedByUserIds: List<String> = emptyList(),
    val createdAt: Long = System.currentTimeMillis()
)

data class FanpagePostItem(
    val id: String = "",
    val pageId: String = "",
    val pageName: String = "",
    val pageAvatar: String = "🚩",
    val authorId: String = "",
    val content: String = "",
    val imageUrl: String = "",
    val extraImages: List<String> = emptyList(),
    val isSystemAvatarUpdate: Boolean = false,
    val likedBy: List<String> = emptyList(),
    val boostedLikes: Int = 0,
    val commentCount: Int = 0,
    val shareCount: Int = 0,
    val isBoosted: Boolean = false,
    val timestamp: Long = System.currentTimeMillis()
)

data class FanpageReviewItem(
    val id: String = "",
    val pageId: String = "",
    val userId: String = "",
    val userName: String = "",
    val userAvatar: String = "😀",
    val rating: Int = 5,
    val comment: String = "",
    val timestamp: Long = System.currentTimeMillis()
)

data class FanpageAdCampaign(
    val id: String = "",
    val pageId: String = "",
    val pageName: String = "",
    val pageAvatar: String = "🚩",
    val creatorId: String = "",
    val objective: String = "PAGE_VISITS", // PAGE_VISITS | POST_ENGAGEMENT | MESSAGES | PAGE_FOLLOWERS
    val headline: String = "",
    val bodyText: String = "",
    val imageUrl: String = "",
    val ctaLabel: String = "Truy cập Trang",
    val targetLocation: String = "Việt Nam",
    val targetAgeRange: String = "18 - 65+",
    val targetGender: String = "Tất cả",
    val dailyBudgetVnd: Int = 50_000,
    val durationDays: Int = 5,
    val impressions: Int = 0,
    val clicks: Int = 0,
    val status: String = "ACTIVE", // ACTIVE | PAUSED | ENDED
    val createdAt: Long = System.currentTimeMillis(),
    val expiresAt: Long = System.currentTimeMillis() + 5L * 24L * 60L * 60L * 1000L
)

data class VerificationRequestItem(
    val id: String = "",
    val targetType: String = "USER", // "USER" | "PAGE"
    val targetId: String = "",
    val targetName: String = "",
    val targetAvatar: String = "😀",
    val requesterId: String = "",
    val requesterName: String = "",
    val category: String = "",
    val reason: String = "",
    val status: String = "PENDING", // "PENDING" | "APPROVED" | "REJECTED"
    val timestamp: Long = System.currentTimeMillis()
)

object FanpageRepository {
    private val db: FirebaseFirestore by lazy { FirebaseFirestore.getInstance() }

    // =========================================================================
    // 1. QUẢN LÝ TRANG (FANPAGES)
    // =========================================================================

    fun observeAllPages(): Flow<List<FanpageItem>> = callbackFlow {
        val reg = db.collection("fanpages")
            .limit(120)
            .addSnapshotListener { snap, error ->
                if (error != null || snap == null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap.documents.map { doc ->
                    @Suppress("UNCHECKED_CAST")
                    val admins = (doc.get("adminIds") as? List<String>).orEmpty()
                    @Suppress("UNCHECKED_CAST")
                    val followers = (doc.get("followerIds") as? List<String>).orEmpty()
                    @Suppress("UNCHECKED_CAST")
                    val blockedBy = (doc.get("blockedByUserIds") as? List<String>).orEmpty()
                    FanpageItem(
                        id = doc.id,
                        name = doc.getString("name") ?: "Trang mới",
                        category = doc.getString("category")?.takeIf { it.isNotBlank() } ?: "Agency mạng xã hội",
                        bio = doc.getString("bio").orEmpty(),
                        avatarUrl = doc.getString("avatarUrl")?.takeIf { it.isNotBlank() } ?: "🚩",
                        coverUrl = doc.getString("coverUrl").orEmpty(),
                        creatorId = doc.getString("creatorId").orEmpty(),
                        creatorName = doc.getString("creatorName").orEmpty(),
                        adminIds = admins,
                        followerIds = followers,
                        boostedFollowers = (doc.getLong("boostedFollowers") ?: 0L).toInt(),
                        followingCount = (doc.getLong("followingCount") ?: 0L).toInt(),
                        website = doc.getString("website").orEmpty(),
                        phone = doc.getString("phone").orEmpty(),
                        address = doc.getString("address").orEmpty(),
                        isVerified = doc.getBoolean("isVerified") ?: false,
                        blockedByUserIds = blockedBy,
                        createdAt = doc.getLong("createdAt") ?: 0L
                    )
                }.sortedByDescending { it.createdAt }
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun createFanpage(
        name: String,
        category: String,
        bio: String,
        avatarUrl: String,
        coverUrl: String,
        creator: UserAccount
    ): Result<FanpageItem> = runCatching {
        val cleanName = name.trim()
        require(cleanName.length >= 2) { "Tên Trang phải từ 2 ký tự trở lên" }
        val ref = db.collection("fanpages").document()
        val now = System.currentTimeMillis()
        val finalAvatar = avatarUrl.ifBlank { creator.avatarUrl.ifBlank { "🚩" } }
        val item = FanpageItem(
            id = ref.id,
            name = cleanName,
            category = category.trim().ifBlank { "Agency mạng xã hội" },
            bio = bio.trim(),
            avatarUrl = finalAvatar,
            coverUrl = coverUrl,
            creatorId = creator.id,
            creatorName = creator.displayName,
            adminIds = listOf(creator.id),
            followerIds = emptyList(),
            followingCount = 0,
            createdAt = now
        )
        ref.set(
            mapOf(
                "id" to item.id,
                "name" to item.name,
                "category" to item.category,
                "bio" to item.bio,
                "avatarUrl" to item.avatarUrl,
                "coverUrl" to item.coverUrl,
                "creatorId" to item.creatorId,
                "creatorName" to item.creatorName,
                "adminIds" to item.adminIds,
                "followerIds" to item.followerIds,
                "followingCount" to item.followingCount,
                "website" to "",
                "phone" to "",
                "address" to "",
                "isVerified" to false,
                "blockedByUserIds" to emptyList<String>(),
                "createdAt" to item.createdAt
            )
        ).await()

        // Tự động tạo bài viết cập nhật ảnh đại diện ban đầu giống Facebook
        if (finalAvatar.startsWith("data:image")) {
            createPagePost(
                page = item,
                authorId = creator.id,
                content = "",
                imageUrl = finalAvatar,
                isSystemAvatarUpdate = true
            )
        }
        item
    }

    suspend fun updateFanpageInfo(
        pageId: String,
        name: String,
        category: String,
        bio: String,
        website: String,
        phone: String,
        address: String
    ): Result<Unit> = runCatching {
        val cleanName = name.trim()
        require(cleanName.length >= 2) { "Tên Trang không hợp lệ" }
        db.collection("fanpages").document(pageId)
            .update(
                mapOf(
                    "name" to cleanName,
                    "category" to category.trim().ifBlank { "Agency mạng xã hội" },
                    "bio" to bio.trim(),
                    "website" to website.trim(),
                    "phone" to phone.trim(),
                    "address" to address.trim()
                )
            ).await()
    }

    suspend fun updateFanpageAvatar(page: FanpageItem, newAvatarUrl: String, actorId: String): Result<Unit> = runCatching {
        db.collection("fanpages").document(page.id)
            .update("avatarUrl", newAvatarUrl)
            .await()
        createPagePost(
            page = page.copy(avatarUrl = newAvatarUrl),
            authorId = actorId,
            content = "",
            imageUrl = newAvatarUrl,
            isSystemAvatarUpdate = true
        )
    }

    suspend fun updateFanpageCover(pageId: String, newCoverUrl: String): Result<Unit> = runCatching {
        db.collection("fanpages").document(pageId)
            .update("coverUrl", newCoverUrl)
            .await()
    }

    suspend fun deleteFanpage(pageId: String): Result<Unit> = runCatching {
        db.collection("fanpages").document(pageId).delete().await()
    }

    suspend fun toggleFollowPage(pageId: String, userId: String, currentlyFollowing: Boolean): Result<Unit> = runCatching {
        val op = if (currentlyFollowing) FieldValue.arrayRemove(userId) else FieldValue.arrayUnion(userId)
        db.collection("fanpages").document(pageId)
            .update("followerIds", op)
            .await()
    }

    suspend fun toggleBlockPage(pageId: String, userId: String, currentlyBlocked: Boolean): Result<Unit> = runCatching {
        val op = if (currentlyBlocked) FieldValue.arrayRemove(userId) else FieldValue.arrayUnion(userId)
        db.collection("fanpages").document(pageId)
            .update("blockedByUserIds", op)
            .await()
    }

    suspend fun inviteFriendToFollowPage(
        page: FanpageItem,
        inviter: UserAccount,
        friendId: String
    ): Result<Unit> = runCatching {
        val ref = db.collection("users").document(friendId).collection("notifications").document()
        ref.set(
            mapOf(
                "id" to ref.id,
                "type" to "FOLLOW",
                "fromUserId" to inviter.id,
                "fromUserName" to inviter.displayName,
                "fromUserAvatar" to inviter.avatarUrl,
                "message" to "${inviter.displayName} đã mời bạn theo dõi Trang \"${page.name}\"",
                "targetId" to page.id,
                "isRead" to false,
                "timestamp" to System.currentTimeMillis()
            )
        ).await()
    }

    // =========================================================================
    // 2. BÀI VIẾT CỦA TRANG (FANPAGE POSTS)
    // =========================================================================

    fun observePagePosts(pageId: String): Flow<List<FanpagePostItem>> = callbackFlow {
        if (pageId.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val reg = db.collection("fanpage_posts")
            .whereEqualTo("pageId", pageId)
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
                    FanpagePostItem(
                        id = doc.id,
                        pageId = doc.getString("pageId").orEmpty(),
                        pageName = doc.getString("pageName") ?: "Trang",
                        pageAvatar = doc.getString("pageAvatar")?.takeIf { it.isNotBlank() } ?: "🚩",
                        authorId = doc.getString("authorId").orEmpty(),
                        content = doc.getString("content").orEmpty(),
                        imageUrl = doc.getString("imageUrl").orEmpty(),
                        extraImages = extras,
                        isSystemAvatarUpdate = doc.getBoolean("isSystemAvatarUpdate") ?: false,
                        likedBy = likes,
                        boostedLikes = (doc.getLong("boostedLikes") ?: 0L).toInt(),
                        commentCount = (doc.getLong("commentCount") ?: 0L).toInt(),
                        shareCount = (doc.getLong("shareCount") ?: 0L).toInt(),
                        isBoosted = doc.getBoolean("isBoosted") ?: false,
                        timestamp = doc.getLong("timestamp") ?: 0L
                    )
                }.sortedByDescending { it.timestamp }
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeAllPagePosts(): Flow<List<FanpagePostItem>> = callbackFlow {
        val reg = db.collection("fanpage_posts")
            .limit(160)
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
                    FanpagePostItem(
                        id = doc.id,
                        pageId = doc.getString("pageId").orEmpty(),
                        pageName = doc.getString("pageName") ?: "Trang",
                        pageAvatar = doc.getString("pageAvatar")?.takeIf { it.isNotBlank() } ?: "🚩",
                        authorId = doc.getString("authorId").orEmpty(),
                        content = doc.getString("content").orEmpty(),
                        imageUrl = doc.getString("imageUrl").orEmpty(),
                        extraImages = extras,
                        isSystemAvatarUpdate = doc.getBoolean("isSystemAvatarUpdate") ?: false,
                        likedBy = likes,
                        boostedLikes = (doc.getLong("boostedLikes") ?: 0L).toInt(),
                        commentCount = (doc.getLong("commentCount") ?: 0L).toInt(),
                        shareCount = (doc.getLong("shareCount") ?: 0L).toInt(),
                        isBoosted = doc.getBoolean("isBoosted") ?: false,
                        timestamp = doc.getLong("timestamp") ?: 0L
                    )
                }.sortedByDescending { it.timestamp }
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun buffPageFollowers(pageId: String, amount: Int, isSetExact: Boolean): Result<Unit> = runCatching {
        require(pageId.isNotBlank()) { "Chưa chọn Trang" }
        require(amount >= 0) { "Số lượng không hợp lệ" }
        val ref = db.collection("fanpages").document(pageId)
        val snap = ref.get().await()
        val realCount = ((snap.get("followerIds") as? List<*>)?.size ?: 0)
        val currentBoost = (snap.getLong("boostedFollowers") ?: 0L).toInt()
        val newBoost = if (isSetExact) (amount - realCount).coerceAtLeast(0) else (currentBoost + amount).coerceAtLeast(0)
        ref.update("boostedFollowers", newBoost).await()
    }

    suspend fun buffPagePostLikes(postId: String, amount: Int, isSetExact: Boolean): Result<Unit> = runCatching {
        require(postId.isNotBlank()) { "Chưa chọn bài viết của Trang" }
        require(amount >= 0) { "Số lượng không hợp lệ" }
        val ref = db.collection("fanpage_posts").document(postId)
        val snap = ref.get().await()
        val realLikes = ((snap.get("likedBy") as? List<*>)?.size ?: 0)
        val currentBoost = (snap.getLong("boostedLikes") ?: 0L).toInt()
        val newBoost = if (isSetExact) (amount - realLikes).coerceAtLeast(0) else (currentBoost + amount).coerceAtLeast(0)
        ref.update("boostedLikes", newBoost).await()
    }

    suspend fun buffPagePostShares(postId: String, amount: Int, isSetExact: Boolean): Result<Unit> = runCatching {
        require(postId.isNotBlank()) { "Chưa chọn bài viết của Trang" }
        require(amount >= 0) { "Số lượng không hợp lệ" }
        val ref = db.collection("fanpage_posts").document(postId)
        val snap = ref.get().await()
        val currentShares = (snap.getLong("shareCount") ?: 0L).toInt()
        val newShares = if (isSetExact) amount else (currentShares + amount).coerceAtLeast(0)
        ref.update("shareCount", newShares).await()
    }

    suspend fun createPagePost(
        page: FanpageItem,
        authorId: String,
        content: String,
        imageUrl: String = "",
        extraImages: List<String> = emptyList(),
        isSystemAvatarUpdate: Boolean = false
    ): Result<String> = runCatching {
        require(isSystemAvatarUpdate || content.isNotBlank() || imageUrl.isNotBlank() || extraImages.isNotEmpty()) {
            "Vui lòng nhập nội dung hoặc chọn hình ảnh"
        }
        val ref = db.collection("fanpage_posts").document()
        ref.set(
            mapOf(
                "id" to ref.id,
                "pageId" to page.id,
                "pageName" to page.name,
                "pageAvatar" to page.avatarUrl,
                "authorId" to authorId,
                "content" to content.trim(),
                "imageUrl" to imageUrl,
                "extraImages" to extraImages,
                "isSystemAvatarUpdate" to isSystemAvatarUpdate,
                "likedBy" to emptyList<String>(),
                "commentCount" to 0,
                "shareCount" to 0,
                "isBoosted" to false,
                "timestamp" to System.currentTimeMillis()
            )
        ).await()
        ref.id
    }

    suspend fun toggleLikePagePost(postId: String, userId: String, currentlyLiked: Boolean): Result<Unit> = runCatching {
        val op = if (currentlyLiked) FieldValue.arrayRemove(userId) else FieldValue.arrayUnion(userId)
        db.collection("fanpage_posts").document(postId)
            .update("likedBy", op)
            .await()
    }

    suspend fun incrementPagePostCommentCount(postId: String) {
        if (postId.isBlank()) return
        runCatching {
            db.collection("fanpage_posts").document(postId)
                .update("commentCount", FieldValue.increment(1L))
                .await()
        }
    }

    suspend fun markPagePostBoosted(postId: String) {
        if (postId.isBlank()) return
        runCatching {
            db.collection("fanpage_posts").document(postId)
                .update("isBoosted", true)
                .await()
        }
    }

    suspend fun deletePagePost(postId: String): Result<Unit> = runCatching {
        db.collection("fanpage_posts").document(postId).delete().await()
    }

    // =========================================================================
    // 3. ĐÁNH GIÁ TRANG (FANPAGE REVIEWS)
    // =========================================================================

    fun observePageReviews(pageId: String): Flow<List<FanpageReviewItem>> = callbackFlow {
        if (pageId.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val reg = db.collection("fanpage_reviews")
            .whereEqualTo("pageId", pageId)
            .addSnapshotListener { snap, error ->
                if (error != null || snap == null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap.documents.map { doc ->
                    FanpageReviewItem(
                        id = doc.id,
                        pageId = doc.getString("pageId").orEmpty(),
                        userId = doc.getString("userId").orEmpty(),
                        userName = doc.getString("userName") ?: "Thành viên",
                        userAvatar = doc.getString("userAvatar")?.takeIf { it.isNotBlank() } ?: "😀",
                        rating = (doc.getLong("rating") ?: 5L).toInt().coerceIn(1, 5),
                        comment = doc.getString("comment").orEmpty(),
                        timestamp = doc.getLong("timestamp") ?: 0L
                    )
                }.sortedByDescending { it.timestamp }
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun submitPageReview(
        pageId: String,
        user: UserAccount,
        rating: Int,
        comment: String
    ): Result<Unit> = runCatching {
        val docId = "${pageId}_${user.id}"
        db.collection("fanpage_reviews").document(docId)
            .set(
                mapOf(
                    "id" to docId,
                    "pageId" to pageId,
                    "userId" to user.id,
                    "userName" to user.displayName,
                    "userAvatar" to user.avatarUrl,
                    "rating" to rating.coerceIn(1, 5),
                    "comment" to comment.trim(),
                    "timestamp" to System.currentTimeMillis()
                ),
                SetOptions.merge()
            ).await()
    }

    // =========================================================================
    // 4. QUẢNG CÁO TRANG (FACEBOOK PAGE ADS MANAGER)
    // =========================================================================

    fun observeAllActiveAds(): Flow<List<FanpageAdCampaign>> = callbackFlow {
        val reg = db.collection("fanpage_ads")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(60)
            .addSnapshotListener { snap, error ->
                if (error != null || snap == null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val now = System.currentTimeMillis()
                val list = snap.documents.map { parseAdDoc(it) }
                    .filter { it.status == "ACTIVE" && (it.expiresAt == 0L || it.expiresAt > now) }
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeAdsForPage(pageId: String): Flow<List<FanpageAdCampaign>> = callbackFlow {
        if (pageId.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val reg = db.collection("fanpage_ads")
            .whereEqualTo("pageId", pageId)
            .addSnapshotListener { snap, error ->
                if (error != null || snap == null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap.documents.map { parseAdDoc(it) }.sortedByDescending { it.createdAt }
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    private fun parseAdDoc(doc: com.google.firebase.firestore.DocumentSnapshot): FanpageAdCampaign {
        return FanpageAdCampaign(
            id = doc.id,
            pageId = doc.getString("pageId").orEmpty(),
            pageName = doc.getString("pageName") ?: "Trang",
            pageAvatar = doc.getString("pageAvatar")?.takeIf { it.isNotBlank() } ?: "🚩",
            creatorId = doc.getString("creatorId").orEmpty(),
            objective = doc.getString("objective") ?: "PAGE_VISITS",
            headline = doc.getString("headline").orEmpty(),
            bodyText = doc.getString("bodyText").orEmpty(),
            imageUrl = doc.getString("imageUrl").orEmpty(),
            ctaLabel = doc.getString("ctaLabel")?.takeIf { it.isNotBlank() } ?: "Truy cập Trang",
            targetLocation = doc.getString("targetLocation") ?: "Việt Nam",
            targetAgeRange = doc.getString("targetAgeRange") ?: "18 - 65+",
            targetGender = doc.getString("targetGender") ?: "Tất cả",
            dailyBudgetVnd = (doc.getLong("dailyBudgetVnd") ?: 50_000L).toInt(),
            durationDays = (doc.getLong("durationDays") ?: 5L).toInt(),
            impressions = (doc.getLong("impressions") ?: 0L).toInt(),
            clicks = (doc.getLong("clicks") ?: 0L).toInt(),
            status = doc.getString("status") ?: "ACTIVE",
            createdAt = doc.getLong("createdAt") ?: 0L,
            expiresAt = doc.getLong("expiresAt") ?: 0L
        )
    }

    suspend fun createPageAd(
        page: FanpageItem,
        creatorId: String,
        objective: String,
        headline: String,
        bodyText: String,
        imageUrl: String,
        ctaLabel: String,
        targetLocation: String,
        targetAgeRange: String,
        targetGender: String,
        dailyBudgetVnd: Int,
        durationDays: Int,
        boostedPostId: String = ""
    ): Result<FanpageAdCampaign> = runCatching {
        require(headline.isNotBlank() || bodyText.isNotBlank()) {
            "Vui lòng nhập tiêu đề hoặc nội dung quảng cáo"
        }
        val ref = db.collection("fanpage_ads").document()
        val now = System.currentTimeMillis()
        val days = durationDays.coerceIn(1, 30)
        val expires = now + days.toLong() * 24L * 60L * 60L * 1000L
        val ad = FanpageAdCampaign(
            id = ref.id,
            pageId = page.id,
            pageName = page.name,
            pageAvatar = page.avatarUrl,
            creatorId = creatorId,
            objective = objective,
            headline = headline.trim(),
            bodyText = bodyText.trim(),
            imageUrl = imageUrl,
            ctaLabel = ctaLabel.ifBlank { "Truy cập Trang" },
            targetLocation = targetLocation.ifBlank { "Việt Nam" },
            targetAgeRange = targetAgeRange.ifBlank { "18 - 65+" },
            targetGender = targetGender.ifBlank { "Tất cả" },
            dailyBudgetVnd = dailyBudgetVnd.coerceIn(20_000, 2_000_000),
            durationDays = days,
            impressions = 1,
            clicks = 0,
            status = "ACTIVE",
            createdAt = now,
            expiresAt = expires
        )
        ref.set(
            mapOf(
                "id" to ad.id,
                "pageId" to ad.pageId,
                "pageName" to ad.pageName,
                "pageAvatar" to ad.pageAvatar,
                "creatorId" to ad.creatorId,
                "objective" to ad.objective,
                "headline" to ad.headline,
                "bodyText" to ad.bodyText,
                "imageUrl" to ad.imageUrl,
                "ctaLabel" to ad.ctaLabel,
                "targetLocation" to ad.targetLocation,
                "targetAgeRange" to ad.targetAgeRange,
                "targetGender" to ad.targetGender,
                "dailyBudgetVnd" to ad.dailyBudgetVnd,
                "durationDays" to ad.durationDays,
                "impressions" to ad.impressions,
                "clicks" to ad.clicks,
                "status" to ad.status,
                "createdAt" to ad.createdAt,
                "expiresAt" to ad.expiresAt
            )
        ).await()
        if (boostedPostId.isNotBlank()) {
            markPagePostBoosted(boostedPostId)
        }
        ad
    }

    suspend fun setAdCampaignStatus(adId: String, status: String): Result<Unit> = runCatching {
        db.collection("fanpage_ads").document(adId)
            .update("status", status)
            .await()
    }

    suspend fun deleteAdCampaign(adId: String): Result<Unit> = runCatching {
        db.collection("fanpage_ads").document(adId).delete().await()
    }

    suspend fun recordAdImpression(adId: String) {
        if (adId.isBlank()) return
        runCatching {
            db.collection("fanpage_ads").document(adId)
                .update("impressions", FieldValue.increment(1L))
                .await()
        }
    }

    suspend fun recordAdClick(adId: String) {
        if (adId.isBlank()) return
        runCatching {
            db.collection("fanpage_ads").document(adId)
                .update("clicks", FieldValue.increment(1L))
                .await()
        }
    }

    // =========================================================================
    // 5. CẤP & DUYỆT YÊU CẦU TICK XANH (CHO NGƯỜI DÙNG & TRANG)
    // =========================================================================

    suspend fun setFanpageVerified(pageId: String, verified: Boolean): Result<Unit> = runCatching {
        db.collection("fanpages").document(pageId)
            .update("isVerified", verified)
            .await()
    }

    fun observeAllVerificationRequests(): Flow<List<VerificationRequestItem>> = callbackFlow {
        val reg = db.collection("verification_requests")
            .limit(200)
            .addSnapshotListener { snap, error ->
                if (error != null || snap == null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap.documents.map { doc ->
                    VerificationRequestItem(
                        id = doc.id,
                        targetType = doc.getString("targetType") ?: "USER",
                        targetId = doc.getString("targetId").orEmpty(),
                        targetName = doc.getString("targetName") ?: "Chưa rõ",
                        targetAvatar = doc.getString("targetAvatar")?.takeIf { it.isNotBlank() } ?: "😀",
                        requesterId = doc.getString("requesterId").orEmpty(),
                        requesterName = doc.getString("requesterName") ?: "Thành viên",
                        category = doc.getString("category").orEmpty(),
                        reason = doc.getString("reason").orEmpty(),
                        status = doc.getString("status") ?: "PENDING",
                        timestamp = doc.getLong("timestamp") ?: 0L
                    )
                }.sortedByDescending { it.timestamp }
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun submitVerificationRequest(
        targetType: String, // "USER" | "PAGE"
        targetId: String,
        targetName: String,
        targetAvatar: String,
        requester: UserAccount,
        category: String,
        reason: String
    ): Result<Unit> = runCatching {
        val cleanReason = reason.trim()
        require(cleanReason.length >= 4) { "Vui lòng nhập lý do xác minh (tối thiểu 4 ký tự)" }
        val docId = "${targetType}_${targetId}"
        db.collection("verification_requests").document(docId)
            .set(
                mapOf(
                    "id" to docId,
                    "targetType" to targetType,
                    "targetId" to targetId,
                    "targetName" to targetName.trim(),
                    "targetAvatar" to targetAvatar,
                    "requesterId" to requester.id,
                    "requesterName" to requester.displayName,
                    "category" to category.trim(),
                    "reason" to cleanReason,
                    "status" to "PENDING",
                    "timestamp" to System.currentTimeMillis()
                )
            ).await()
    }

    suspend fun approveVerificationRequest(req: VerificationRequestItem): Result<Unit> = runCatching {
        if (req.targetType == "PAGE") {
            setFanpageVerified(req.targetId, true).getOrThrow()
        } else {
            SocialRepository.setUserVerified(req.targetId, true).getOrThrow()
        }
        db.collection("verification_requests").document(req.id)
            .update("status", "APPROVED")
            .await()
        if (req.requesterId.isNotBlank()) {
            runCatching {
                val nRef = db.collection("users").document(req.requesterId).collection("notifications").document()
                val label = if (req.targetType == "PAGE") "Trang \"${req.targetName}\"" else "tài khoản ${req.targetName}"
                nRef.set(
                    mapOf(
                        "id" to nRef.id,
                        "type" to "SYSTEM",
                        "fromUserId" to "admin",
                        "fromUserName" to "Hệ thống xác minh",
                        "fromUserAvatar" to "☑️",
                        "message" to "Chúc mừng! Yêu cầu cấp tick xanh cho $label đã được phê duyệt.",
                        "targetId" to req.targetId,
                        "isRead" to false,
                        "timestamp" to System.currentTimeMillis()
                    )
                ).await()
            }
        }
    }

    suspend fun rejectVerificationRequest(req: VerificationRequestItem): Result<Unit> = runCatching {
        db.collection("verification_requests").document(req.id)
            .update("status", "REJECTED")
            .await()
        if (req.requesterId.isNotBlank()) {
            runCatching {
                val nRef = db.collection("users").document(req.requesterId).collection("notifications").document()
                val label = if (req.targetType == "PAGE") "Trang \"${req.targetName}\"" else "tài khoản ${req.targetName}"
                nRef.set(
                    mapOf(
                        "id" to nRef.id,
                        "type" to "SYSTEM",
                        "fromUserId" to "admin",
                        "fromUserName" to "Hệ thống xác minh",
                        "fromUserAvatar" to "ℹ️",
                        "message" to "Yêu cầu cấp tick xanh cho $label hiện chưa được duyệt. Bạn có thể gửi lại sau.",
                        "targetId" to req.targetId,
                        "isRead" to false,
                        "timestamp" to System.currentTimeMillis()
                    )
                ).await()
            }
        }
    }
}
