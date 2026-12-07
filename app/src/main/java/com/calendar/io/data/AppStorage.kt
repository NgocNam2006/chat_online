package com.calendar.io.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.calendar.io.model.AppNotification
import com.calendar.io.model.ChatGroup
import com.calendar.io.model.ChatMessage
import com.calendar.io.model.FriendRequest
import com.calendar.io.model.GroupMessage
import com.calendar.io.model.PollOption
import com.calendar.io.model.PostComment
import com.calendar.io.model.PrivateMessage
import com.calendar.io.model.SocialPost
import com.calendar.io.model.UserAccount
import com.calendar.io.model.UserRole
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.google.gson.Gson
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.security.MessageDigest
import java.util.UUID

data class MaintenanceState(
    val isEnabled: Boolean = false,
    val message: String = "Hệ thống đang bảo trì nâng cấp máy chủ. Vui lòng quay lại sau!"
)

class AppStorage(private val context: Context) {

    private val prefs = context.getSharedPreferences("chat_online_session_prefs", Context.MODE_PRIVATE)
    private val gson = Gson()

    val isFirebaseReady: Boolean
        get() = FirebaseConfig.ensureInitialized(context)

    private val db: FirebaseFirestore?
        get() = if (isFirebaseReady) runCatching { FirebaseFirestore.getInstance() }.getOrNull() else null

    private fun hashPassword(raw: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun getCurrentSession(): UserAccount? {
        val json = prefs.getString("current_user_session", null) ?: return null
        return runCatching { gson.fromJson(json, UserAccount::class.java) }.getOrNull()
    }

    fun setCurrentSession(user: UserAccount?) {
        if (user == null) {
            prefs.edit().remove("current_user_session").apply()
        } else {
            prefs.edit().putString("current_user_session", gson.toJson(user)).apply()
        }
    }

    fun logout() {
        setCurrentSession(null)
    }

    private fun parseUserDoc(doc: DocumentSnapshot): UserAccount {
        val roleStr = doc.getString("role") ?: "USER"
        val role = runCatching { UserRole.valueOf(roleStr) }.getOrDefault(UserRole.USER)
        val rawLinks = doc.get("socialLinks") as? List<*>
        val links = rawLinks?.mapNotNull { it?.toString()?.takeIf { s -> s.isNotBlank() } } ?: emptyList()
        val rawFriends = doc.get("friendIds") as? List<*>
        val friends = rawFriends?.mapNotNull { it?.toString()?.takeIf { s -> s.isNotBlank() } } ?: emptyList()
        val rawBlocked = doc.get("blockedIds") as? List<*>
        val blocked = rawBlocked?.mapNotNull { it?.toString()?.takeIf { s -> s.isNotBlank() } } ?: emptyList()

        return UserAccount(
            id = doc.id,
            username = doc.getString("username") ?: "",
            passwordHash = "",
            displayName = doc.getString("displayName") ?: "",
            avatarUrl = doc.getString("avatarUrl")?.takeIf { it.isNotBlank() } ?: "😀",
            coverUrl = doc.getString("coverUrl") ?: "",
            thoughtNote = doc.getString("thoughtNote") ?: "",
            bio = doc.getString("bio") ?: "",
            currentCity = doc.getString("currentCity") ?: "",
            hometown = doc.getString("hometown") ?: "",
            relationshipStatus = doc.getString("relationshipStatus") ?: "",
            education = doc.getString("education") ?: "",
            gender = doc.getString("gender")?.takeIf { it.isNotBlank() } ?: "Chưa cập nhật",
            birthday = doc.getString("birthday") ?: "",
            socialLinks = links,
            friendIds = friends,
            blockedIds = blocked,
            role = role,
            isBanned = doc.getBoolean("isBanned") ?: false,
            isChatBanned = doc.getBoolean("isChatBanned") ?: false,
            createdAt = doc.getLong("createdAt") ?: 0L
        )
    }

    private fun parseReactions(doc: DocumentSnapshot): Map<String, List<String>> {
        val raw = doc.get("reactions") as? Map<*, *> ?: return emptyMap()
        val out = LinkedHashMap<String, List<String>>()
        for ((k, v) in raw) {
            val emoji = k?.toString()?.takeIf { it.isNotBlank() } ?: continue
            val users = (v as? List<*>)?.mapNotNull { it?.toString()?.takeIf { id -> id.isNotBlank() } } ?: emptyList()
            if (users.isNotEmpty()) {
                out[emoji] = users
            }
        }
        return out
    }

    private fun parsePollOptions(doc: DocumentSnapshot): List<PollOption> {
        val rawList = doc.get("pollOptions") as? List<*> ?: return emptyList()
        return rawList.mapIndexedNotNull { index, item ->
            val map = item as? Map<*, *> ?: return@mapIndexedNotNull null
            val text = map["text"]?.toString()?.trim().orEmpty()
            if (text.isEmpty()) return@mapIndexedNotNull null
            val id = map["id"]?.toString()?.takeIf { it.isNotBlank() } ?: "opt_$index"
            val voters = (map["voterIds"] as? List<*>)?.mapNotNull { it?.toString() } ?: emptyList()
            PollOption(id = id, text = text, voterIds = voters)
        }
    }

    private fun serializePollOptions(options: List<String>): List> {
        val cleanList = options.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        val result = ArrayList>()
        for (i in cleanList.indices) {
            val itemMap = HashMap<String, Any>()
            itemMap["id"] = "opt_" + i + "_" + UUID.randomUUID().toString().take(4)
            itemMap["text"] = cleanList[i]
            itemMap["voterIds"] = emptyList<String>()
            result.add(itemMap)
        }
        return result
    }

    private suspend fun toggleReactionOnDoc(docRef: DocumentReference, emoji: String, userId: String) {
        val firestore = db ?: return
        runCatching {
            firestore.runTransaction { tx ->
                val snap = tx.get(docRef)
                val rawMap = snap.get("reactions") as? Map<*, *> ?: emptyMap<Any, Any>()
                val mutableMap = HashMap<String, List<String>>()
                for ((k, v) in rawMap) {
                    val key = k?.toString() ?: continue
                    val list = (v as? List<*>)?.mapNotNull { it?.toString() } ?: emptyList()
                    if (list.isNotEmpty()) mutableMap[key] = list
                }
                val currentUsers = mutableMap[emoji].orEmpty()
                val nextUsers = if (currentUsers.contains(userId)) {
                    currentUsers - userId
                } else {
                    currentUsers + userId
                }
                if (nextUsers.isEmpty()) {
                    mutableMap.remove(emoji)
                } else {
                    mutableMap[emoji] = nextUsers.distinct()
                }
                tx.update(docRef, "reactions", mutableMap)
            }.await()
        }
    }

    private suspend fun votePollOnDoc(docRef: DocumentReference, optionId: String, userId: String) {
        val firestore = db ?: return
        runCatching {
            firestore.runTransaction { tx ->
                val snap = tx.get(docRef)
                val rawOptions = snap.get("pollOptions") as? List<*> ?: return@runTransaction
                val updatedOptions = ArrayList>()
                for (idx in rawOptions.indices) {
                    val map = rawOptions[idx] as? Map<*, *> ?: continue
                    val id = map["id"]?.toString() ?: "opt_$idx"
                    val text = map["text"]?.toString() ?: ""
                    val voters = (map["voterIds"] as? List<*>)?.mapNotNull { it?.toString() } ?: emptyList()
                    val nextVoters = if (id == optionId) {
                        if (voters.contains(userId)) voters - userId else (voters + userId).distinct()
                    } else {
                        voters - userId
                    }
                    val itemMap = HashMap<String, Any>()
                    itemMap["id"] = id
                    itemMap["text"] = text
                    itemMap["voterIds"] = nextVoters
                    updatedOptions.add(itemMap)
                }
                tx.update(docRef, "pollOptions", updatedOptions)
            }.await()
        }
    }

    // ==================== ĐĂNG KÝ / ĐĂNG NHẬP / GUEST ====================

    suspend fun registerOnline(
        username: String,
        password: String,
        displayName: String
    ): Result<UserAccount> {
        val firestore = db ?: return Result.failure(Exception("Chưa kết nối được Firebase Cloud"))
        val cleanUser = username.trim().lowercase()
        val cleanName = displayName.trim().ifEmpty { cleanUser }

        if (cleanUser.length < 3) {
            return Result.failure(Exception("Tên đăng nhập tối thiểu 3 ký tự"))
        }
        if (password.length < 6) {
            return Result.failure(Exception("Mật khẩu tối thiểu 6 ký tự"))
        }

        return try {
            val existing = firestore.collection("users")
                .whereEqualTo("username", cleanUser)
                .limit(1)
                .get()
                .await()

            if (!existing.isEmpty) {
                return Result.failure(Exception("Tên đăng nhập '$cleanUser' đã tồn tại"))
            }

            val allCheck = firestore.collection("users").limit(1).get().await()
            val assignedRole = if (allCheck.isEmpty) UserRole.ADMIN else UserRole.USER

            val newId = UUID.randomUUID().toString()
            val now = System.currentTimeMillis()
            val userMap = hashMapOf(
                "username" to cleanUser,
                "passwordHash" to hashPassword(password),
                "displayName" to cleanName,
                "avatarUrl" to "😀",
                "coverUrl" to "",
                "thoughtNote" to "",
                "bio" to "",
                "currentCity" to "",
                "hometown" to "",
                "relationshipStatus" to "",
                "education" to "",
                "gender" to "Chưa cập nhật",
                "birthday" to "",
                "socialLinks" to emptyList<String>(),
                "friendIds" to emptyList<String>(),
                "blockedIds" to emptyList<String>(),
                "role" to assignedRole.name,
                "isBanned" to false,
                "isChatBanned" to false,
                "createdAt" to now
            )

            firestore.collection("users").document(newId).set(userMap).await()

            val account = UserAccount(
                id = newId,
                username = cleanUser,
                displayName = cleanName,
                avatarUrl = "😀",
                bio = "",
                role = assignedRole,
                createdAt = now
            )
            setCurrentSession(account)
            Result.success(account)
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Lỗi đăng ký tài khoản"))
        }
    }

    suspend fun loginOnline(username: String, password: String): Result<UserAccount> {
        val firestore = db ?: return Result.failure(Exception("Chưa kết nối được Firebase Cloud"))
        val cleanUser = username.trim().lowercase()

        if (cleanUser.isEmpty() || password.isEmpty()) {
            return Result.failure(Exception("Vui lòng nhập đầy đủ tên đăng nhập và mật khẩu"))
        }

        return try {
            val snap = firestore.collection("users")
                .whereEqualTo("username", cleanUser)
                .limit(1)
                .get()
                .await()

            val doc = snap.documents.firstOrNull()
                ?: return Result.failure(Exception("Tài khoản không tồn tại"))

            val savedHash = doc.getString("passwordHash") ?: ""
            if (savedHash != hashPassword(password)) {
                return Result.failure(Exception("Mật khẩu không chính xác"))
            }

            val account = parseUserDoc(doc)
            if (account.isBanned) {
                return Result.failure(Exception("Tài khoản của bạn đã bị Quản trị viên khóa!"))
            }

            setCurrentSession(account)
            Result.success(account)
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Lỗi đăng nhập"))
        }
    }

    suspend fun loginAsGuestOnline(): Result<UserAccount> {
        val firestore = db ?: return Result.failure(Exception("Chưa kết nối được Firebase Cloud"))
        return try {
            val configDoc = firestore.collection("system").document("config").get().await()
            val isGuestAllowed = configDoc.getBoolean("guestLoginEnabled") ?: true
            if (!isGuestAllowed) {
                return Result.failure(Exception("Quản trị viên đã tạm khóa tính năng đăng nhập Khách (Guest)!"))
            }

            val suffix = (1000..9999).random()
            val guestId = "guest_${UUID.randomUUID().toString().take(8)}"
            val guestUsername = "guest_$suffix"
            val guestName = "Khách #$suffix"
            val now = System.currentTimeMillis()

            val guestMap = hashMapOf(
                "username" to guestUsername,
                "passwordHash" to "",
                "displayName" to guestName,
                "avatarUrl" to "🧭",
                "coverUrl" to "",
                "thoughtNote" to "",
                "bio" to "",
                "currentCity" to "",
                "hometown" to "",
                "relationshipStatus" to "",
                "education" to "",
                "gender" to "Chưa cập nhật",
                "birthday" to "",
                "socialLinks" to emptyList<String>(),
                "friendIds" to emptyList<String>(),
                "blockedIds" to emptyList<String>(),
                "role" to UserRole.GUEST.name,
                "isBanned" to false,
                "isChatBanned" to false,
                "createdAt" to now
            )

            firestore.collection("users").document(guestId).set(guestMap).await()

            val guestAccount = UserAccount(
                id = guestId,
                username = guestUsername,
                displayName = guestName,
                avatarUrl = "🧭",
                bio = "",
                role = UserRole.GUEST,
                createdAt = now
            )
            setCurrentSession(guestAccount)
            Result.success(guestAccount)
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Không thể vào chế độ Khách"))
        }
    }

    // ==================== CẬP NHẬT PROFILE & ĐỔI MẬT KHẨU ====================

    suspend fun updateUserProfileOnline(
        user: UserAccount,
        displayName: String,
        avatarUrl: String,
        bio: String,
        gender: String,
        birthday: String,
        socialLinks: List<String>
    ): Result<UserAccount> {
        val cleanName = displayName.trim()
        if (cleanName.length < 2) {
            return Result.failure(Exception("Tên hiển thị tối thiểu 2 ký tự"))
        }
        val cleanAvatar = avatarUrl.trim().ifEmpty { "😀" }
        val cleanBio = bio.trim()
        val cleanGender = gender.trim().ifEmpty { "Chưa cập nhật" }
        val cleanBirthday = birthday.trim()
        val cleanLinks = socialLinks.map { it.trim() }.filter { it.isNotEmpty() }

        return try {
            db?.collection("users")?.document(user.id)?.set(
                hashMapOf(
                    "displayName" to cleanName,
                    "avatarUrl" to cleanAvatar,
                    "bio" to cleanBio,
                    "gender" to cleanGender,
                    "birthday" to cleanBirthday,
                    "socialLinks" to cleanLinks
                ),
                SetOptions.merge()
            )?.await()

            val updated = user.copy(
                displayName = cleanName,
                avatarUrl = cleanAvatar,
                bio = cleanBio,
                gender = cleanGender,
                birthday = cleanBirthday,
                socialLinks = cleanLinks
            )
            setCurrentSession(updated)
            Result.success(updated)
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Không thể cập nhật Profile"))
        }
    }

    suspend fun updateExtendedProfileOnline(
        user: UserAccount,
        displayName: String,
        avatarUrl: String,
        coverUrl: String,
        thoughtNote: String,
        bio: String,
        currentCity: String,
        hometown: String,
        relationshipStatus: String,
        education: String,
        gender: String,
        birthday: String,
        socialLinks: List<String>
    ): Result<UserAccount> {
        val cleanName = displayName.trim()
        if (cleanName.length < 2) {
            return Result.failure(Exception("Tên hiển thị tối thiểu 2 ký tự"))
        }
        val cleanAvatar = avatarUrl.trim().ifEmpty { "😀" }
        val cleanLinks = socialLinks.map { it.trim() }.filter { it.isNotEmpty() }

        return try {
            db?.collection("users")?.document(user.id)?.set(
                hashMapOf(
                    "displayName" to cleanName,
                    "avatarUrl" to cleanAvatar,
                    "coverUrl" to coverUrl,
                    "thoughtNote" to thoughtNote.trim(),
                    "bio" to bio.trim(),
                    "currentCity" to currentCity.trim(),
                    "hometown" to hometown.trim(),
                    "relationshipStatus" to relationshipStatus.trim(),
                    "education" to education.trim(),
                    "gender" to gender.trim().ifEmpty { "Chưa cập nhật" },
                    "birthday" to birthday.trim(),
                    "socialLinks" to cleanLinks
                ),
                SetOptions.merge()
            )?.await()

            val updated = user.copy(
                displayName = cleanName,
                avatarUrl = cleanAvatar,
                coverUrl = coverUrl,
                thoughtNote = thoughtNote.trim(),
                bio = bio.trim(),
                currentCity = currentCity.trim(),
                hometown = hometown.trim(),
                relationshipStatus = relationshipStatus.trim(),
                education = education.trim(),
                gender = gender.trim().ifEmpty { "Chưa cập nhật" },
                birthday = birthday.trim(),
                socialLinks = cleanLinks
            )
            setCurrentSession(updated)
            Result.success(updated)
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Không thể cập nhật Profile"))
        }
    }

    suspend fun changePasswordOnline(currentPassword: String, newPassword: String): Result<Unit> {
        val user = getCurrentSession() ?: return Result.failure(Exception("Chưa đăng nhập"))
        val firestore = db ?: return Result.failure(Exception("Lỗi kết nối Cloud"))

        if (newPassword.length < 6) {
            return Result.failure(Exception("Mật khẩu mới tối thiểu 6 ký tự"))
        }

        return try {
            val doc = firestore.collection("users").document(user.id).get().await()
            val savedHash = doc.getString("passwordHash") ?: ""
            if (savedHash != hashPassword(currentPassword)) {
                return Result.failure(Exception("Mật khẩu hiện tại không đúng"))
            }

            firestore.collection("users").document(user.id)
                .update("passwordHash", hashPassword(newPassword))
                .await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Không thể đổi mật khẩu"))
        }
    }

    suspend fun getUserProfileById(userId: String): UserAccount? {
        val firestore = db ?: return null
        return runCatching {
            val doc = firestore.collection("users").document(userId).get().await()
            if (doc.exists()) parseUserDoc(doc) else null
        }.getOrNull()
    }

    fun observeCurrentUserDoc(userId: String): Flow<UserAccount?> = callbackFlow {
        val firestore = db
        if (firestore == null) {
            trySend(getCurrentSession())
            close()
            return@callbackFlow
        }
        val reg: ListenerRegistration = firestore.collection("users").document(userId)
            .addSnapshotListener { snap, _ ->
                if (snap != null && snap.exists()) {
                    val user = parseUserDoc(snap)
                    setCurrentSession(user)
                    trySend(user)
                }
            }
        awaitClose { reg.remove() }
    }

    fun observeAllUsers(): Flow<List<UserAccount>> = callbackFlow {
        val firestore = db
        if (firestore == null) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val reg = firestore.collection("users")
            .addSnapshotListener { snap, _ ->
                val list = snap?.documents?.map { parseUserDoc(it) }
                    ?.sortedByDescending { it.createdAt }
                    ?: emptyList()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    // ==================== CHẶN / BỎ CHẶN NGƯỜI DÙNG ====================

    suspend fun blockUserOnline(myUserId: String, targetUserId: String): Result<Unit> {
        val firestore = db ?: return Result.failure(Exception("Chưa kết nối Cloud"))
        if (myUserId == targetUserId) return Result.failure(Exception("Không thể tự chặn chính mình"))

        return try {
            val myRef = firestore.collection("users").document(myUserId)
            val targetRef = firestore.collection("users").document(targetUserId)

            val myDoc = myRef.get().await()
            val targetDoc = targetRef.get().await()

            val myBlocked = ((myDoc.get("blockedIds") as? List<*>)?.mapNotNull { it?.toString() } ?: emptyList()) + targetUserId
            val myFriends = ((myDoc.get("friendIds") as? List<*>)?.mapNotNull { it?.toString() } ?: emptyList()) - targetUserId
            val targetFriends = ((targetDoc.get("friendIds") as? List<*>)?.mapNotNull { it?.toString() } ?: emptyList()) - myUserId

            myRef.update(
                mapOf(
                    "blockedIds" to myBlocked.distinct(),
                    "friendIds" to myFriends
                )
            ).await()
            targetRef.update("friendIds", targetFriends).await()

            runCatching { firestore.collection("friend_requests").document("${myUserId}_$targetUserId").delete().await() }
            runCatching { firestore.collection("friend_requests").document("${targetUserId}_$myUserId").delete().await() }

            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Không thể chặn người dùng"))
        }
    }

    suspend fun unblockUserOnline(myUserId: String, targetUserId: String): Result<Unit> {
        val firestore = db ?: return Result.failure(Exception("Chưa kết nối Cloud"))
        return try {
            val myRef = firestore.collection("users").document(myUserId)
            val myDoc = myRef.get().await()
            val myBlocked = ((myDoc.get("blockedIds") as? List<*>)?.mapNotNull { it?.toString() } ?: emptyList()) - targetUserId
            myRef.update("blockedIds", myBlocked).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Không thể bỏ chặn"))
        }
    }

    // ==================== THÔNG BÁO TẬP TRUNG ====================

    private suspend fun pushNotificationOnline(
        targetUserId: String,
        type: String,
        actor: UserAccount,
        targetId: String,
        previewText: String
    ) {
        if (targetUserId.isBlank() || targetUserId == actor.id) return
        val firestore = db ?: return
        runCatching {
            val notifId = UUID.randomUUID().toString()
            val data = hashMapOf(
                "type" to type,
                "actorId" to actor.id,
                "actorName" to actor.displayName,
                "actorAvatar" to actor.avatarUrl,
                "targetId" to targetId,
                "previewText" to previewText.take(120),
                "isRead" to false,
                "timestamp" to System.currentTimeMillis()
            )
            firestore.collection("users")
                .document(targetUserId)
                .collection("notifications")
                .document(notifId)
                .set(data)
                .await()
        }
    }

    fun observeAppNotifications(myUserId: String): Flow<List<AppNotification>> = callbackFlow {
        val firestore = db
        if (firestore == null) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val reg = firestore.collection("users")
            .document(myUserId)
            .collection("notifications")
            .orderBy("timestamp", Query.Direction.DESCENDING)
            .limit(80)
            .addSnapshotListener { snap, _ ->
                val list = snap?.documents?.map { doc ->
                    AppNotification(
                        id = doc.id,
                        type = doc.getString("type") ?: "LIKE",
                        actorId = doc.getString("actorId") ?: "",
                        actorName = doc.getString("actorName") ?: "Thành viên",
                        actorAvatar = doc.getString("actorAvatar")?.takeIf { it.isNotBlank() } ?: "😀",
                        targetId = doc.getString("targetId") ?: "",
                        previewText = doc.getString("previewText") ?: "",
                        isRead = doc.getBoolean("isRead") ?: false,
                        timestamp = doc.getLong("timestamp") ?: 0L
                    )
                } ?: emptyList()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun markNotificationReadOnline(myUserId: String, notifId: String) {
        runCatching {
            db?.collection("users")?.document(myUserId)
                ?.collection("notifications")?.document(notifId)
                ?.update("isRead", true)?.await()
        }
    }

    suspend fun markAllNotificationsReadOnline(myUserId: String) {
        val firestore = db ?: return
        runCatching {
            val snap = firestore.collection("users").document(myUserId)
                .collection("notifications")
                .whereEqualTo("isRead", false)
                .get()
                .await()
            if (!snap.isEmpty) {
                val batch = firestore.batch()
                snap.documents.forEach { batch.update(it.reference, "isRead", true) }
                batch.commit().await()
            }
        }
    }

    // ==================== MẠNG XÃ HỘI ====================

    fun observeSocialPosts(): Flow<List<SocialPost>> = callbackFlow {
        val firestore = db
        if (firestore == null) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val reg = firestore.collection("social_posts")
            .orderBy("timestamp", Query.Direction.DESCENDING)
            .limit(100)
            .addSnapshotListener { snap, _ ->
                val list = snap?.documents?.map { doc ->
                    val rawLikes = doc.get("likedBy") as? List<*>
                    val likes = rawLikes?.mapNotNull { it?.toString() } ?: emptyList()
                    SocialPost(
                        id = doc.id,
                        authorId = doc.getString("authorId") ?: "",
                        authorName = doc.getString("authorName") ?: "Thành viên",
                        authorAvatar = doc.getString("authorAvatar")?.takeIf { it.isNotBlank() } ?: "😀",
                        content = doc.getString("content") ?: "",
                        imageUrl = doc.getString("imageUrl") ?: "",
                        likedBy = likes,
                        commentCount = (doc.getLong("commentCount") ?: 0L).toInt(),
                        shareCount = (doc.getLong("shareCount") ?: 0L).toInt(),
                        timestamp = doc.getLong("timestamp") ?: 0L
                    )
                } ?: emptyList()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun createSocialPostOnline(
        author: UserAccount,
        content: String,
        imageUrl: String = ""
    ): Result<Unit> {
        val firestore = db ?: return Result.failure(Exception("Chưa kết nối Cloud"))
        val cleanText = content.trim()
        if (cleanText.isEmpty() && imageUrl.isEmpty()) {
            return Result.failure(Exception("Vui lòng nhập nội dung hoặc chọn ảnh để đăng"))
        }

        return try {
            val postId = UUID.randomUUID().toString()
            val data = hashMapOf(
                "authorId" to author.id,
                "authorName" to author.displayName,
                "authorAvatar" to author.avatarUrl,
                "content" to cleanText,
                "imageUrl" to imageUrl,
                "likedBy" to emptyList<String>(),
                "commentCount" to 0,
                "shareCount" to 0,
                "timestamp" to System.currentTimeMillis()
            )
            firestore.collection("social_posts").document(postId).set(data).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Không thể đăng bài viết"))
        }
    }

    suspend fun toggleLikePostOnline(post: SocialPost, actor: UserAccount) {
        val firestore = db ?: return
        runCatching {
            val alreadyLiked = post.likedBy.contains(actor.id)
            val updatedLikes = if (alreadyLiked) {
                post.likedBy - actor.id
            } else {
                post.likedBy + actor.id
            }
            firestore.collection("social_posts").document(post.id)
                .update("likedBy", updatedLikes)
                .await()

            if (!alreadyLiked) {
                pushNotificationOnline(
                    targetUserId = post.authorId,
                    type = "LIKE",
                    actor = actor,
                    targetId = post.id,
                    previewText = post.content.ifBlank { "một hình ảnh" }
                )
            }
        }
    }

    suspend fun shareSocialPostOnline(post: SocialPost, sharer: UserAccount): Result<Unit> {
        val firestore = db ?: return Result.failure(Exception("Chưa kết nối Cloud"))
        return try {
            val newPostId = UUID.randomUUID().toString()
            val sharedHeader = "🔁 Đã chia sẻ bài viết của ${post.authorName}"
            val fullContent = if (post.content.isNotBlank()) {
                "$sharedHeader:\n\"${post.content}\""
            } else {
                sharedHeader
            }

            val data = hashMapOf(
                "authorId" to sharer.id,
                "authorName" to sharer.displayName,
                "authorAvatar" to sharer.avatarUrl,
                "content" to fullContent,
                "imageUrl" to post.imageUrl,
                "likedBy" to emptyList<String>(),
                "commentCount" to 0,
                "shareCount" to 0,
                "timestamp" to System.currentTimeMillis()
            )
            firestore.collection("social_posts").document(newPostId).set(data).await()
            firestore.collection("social_posts").document(post.id)
                .update("shareCount", post.shareCount + 1)
                .await()

            pushNotificationOnline(
                targetUserId = post.authorId,
                type = "SHARE",
                actor = sharer,
                targetId = post.id,
                previewText = post.content.ifBlank { "bài viết có hình ảnh" }
            )
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Không thể chia sẻ bài viết"))
        }
    }

    suspend fun deleteSocialPostOnline(postId: String) {
        runCatching {
            db?.collection("social_posts")?.document(postId)?.delete()?.await()
        }
    }

    fun observePostComments(postId: String): Flow<List<PostComment>> = callbackFlow {
        val firestore = db
        if (firestore == null) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val reg = firestore.collection("social_posts")
            .document(postId)
            .collection("comments")
            .orderBy("timestamp", Query.Direction.ASCENDING)
            .addSnapshotListener { snap, _ ->
                val list = snap?.documents?.map { doc ->
                    PostComment(
                        id = doc.id,
                        postId = postId,
                        authorId = doc.getString("authorId") ?: "",
                        authorName = doc.getString("authorName") ?: "Thành viên",
                        authorAvatar = doc.getString("authorAvatar")?.takeIf { it.isNotBlank() } ?: "😀",
                        content = doc.getString("content") ?: "",
                        timestamp = doc.getLong("timestamp") ?: 0L
                    )
                } ?: emptyList()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun addPostCommentOnline(post: SocialPost, author: UserAccount, content: String): Result<Unit> {
        val firestore = db ?: return Result.failure(Exception("Chưa kết nối Cloud"))
        val cleanText = content.trim()
        if (cleanText.isEmpty()) return Result.success(Unit)

        return try {
            val postRef = firestore.collection("social_posts").document(post.id)
            val commentId = UUID.randomUUID().toString()
            val commentData = hashMapOf(
                "authorId" to author.id,
                "authorName" to author.displayName,
                "authorAvatar" to author.avatarUrl,
                "content" to cleanText,
                "timestamp" to System.currentTimeMillis()
            )
            postRef.collection("comments").document(commentId).set(commentData).await()
            val snap = postRef.collection("comments").get().await()
            postRef.update("commentCount", snap.size()).await()

            pushNotificationOnline(
                targetUserId = post.authorId,
                type = "COMMENT",
                actor = author,
                targetId = post.id,
                previewText = cleanText
            )
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Lỗi gửi bình luận"))
        }
    }

    // ==================== HỆ THỐNG KẾT BẠN ====================

    fun observeFriendRequests(myUserId: String): Flow<List<FriendRequest>> = callbackFlow {
        val firestore = db
        if (firestore == null) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val reg = firestore.collection("friend_requests")
            .addSnapshotListener { snap, _ ->
                val list = snap?.documents?.mapNotNull { doc ->
                    val fromId = doc.getString("fromUserId") ?: return@mapNotNull null
                    val toId = doc.getString("toUserId") ?: return@mapNotNull null
                    if (fromId != myUserId && toId != myUserId) return@mapNotNull null
                    FriendRequest(
                        id = doc.id,
                        fromUserId = fromId,
                        fromUserName = doc.getString("fromUserName") ?: "",
                        fromUserAvatar = doc.getString("fromUserAvatar")?.takeIf { it.isNotBlank() } ?: "😀",
                        toUserId = toId,
                        status = doc.getString("status") ?: "PENDING",
                        timestamp = doc.getLong("timestamp") ?: 0L
                    )
                } ?: emptyList()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun sendFriendRequestOnline(fromUser: UserAccount, toUserId: String): Result<Unit> {
        val firestore = db ?: return Result.failure(Exception("Chưa kết nối Cloud"))
        if (fromUser.id == toUserId) return Result.failure(Exception("Không thể tự kết bạn với chính mình"))

        return try {
            val targetDoc = firestore.collection("users").document(toUserId).get().await()
            val targetBlocked = (targetDoc.get("blockedIds") as? List<*>)?.mapNotNull { it?.toString() } ?: emptyList()
            if (targetBlocked.contains(fromUser.id)) {
                return Result.failure(Exception("Không thể gửi lời mời kết bạn cho người dùng này"))
            }

            val reqId = "${fromUser.id}_$toUserId"
            val data = hashMapOf(
                "fromUserId" to fromUser.id,
                "fromUserName" to fromUser.displayName,
                "fromUserAvatar" to fromUser.avatarUrl,
                "toUserId" to toUserId,
                "status" to "PENDING",
                "timestamp" to System.currentTimeMillis()
            )
            firestore.collection("friend_requests").document(reqId).set(data).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Không thể gửi lời mời kết bạn"))
        }
    }

    suspend fun acceptFriendRequestOnline(request: FriendRequest, myUser: UserAccount): Result<Unit> {
        val firestore = db ?: return Result.failure(Exception("Chưa kết nối Cloud"))
        return try {
            val myRef = firestore.collection("users").document(myUser.id)
            val otherRef = firestore.collection("users").document(request.fromUserId)

            val myDoc = myRef.get().await()
            val otherDoc = otherRef.get().await()

            val myFriends = ((myDoc.get("friendIds") as? List<*>)?.mapNotNull { it?.toString() } ?: emptyList()) + request.fromUserId
            val otherFriends = ((otherDoc.get("friendIds") as? List<*>)?.mapNotNull { it?.toString() } ?: emptyList()) + myUser.id

            myRef.update("friendIds", myFriends.distinct()).await()
            otherRef.update("friendIds", otherFriends.distinct()).await()
            firestore.collection("friend_requests").document(request.id).delete().await()

            pushNotificationOnline(
                targetUserId = request.fromUserId,
                type = "FRIEND_ACCEPTED",
                actor = myUser,
                targetId = myUser.id,
                previewText = "đã chấp nhận lời mời kết bạn của bạn"
            )
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Lỗi chấp nhận kết bạn"))
        }
    }

    suspend fun cancelOrDeclineFriendRequestOnline(requestId: String) {
        runCatching {
            db?.collection("friend_requests")?.document(requestId)?.delete()?.await()
        }
    }

    suspend fun unfriendUserOnline(myUserId: String, targetUserId: String) {
        val firestore = db ?: return
        runCatching {
            val myRef = firestore.collection("users").document(myUserId)
            val targetRef = firestore.collection("users").document(targetUserId)

            val myDoc = myRef.get().await()
            val targetDoc = targetRef.get().await()

            val myFriends = ((myDoc.get("friendIds") as? List<*>)?.mapNotNull { it?.toString() } ?: emptyList()) - targetUserId
            val targetFriends = ((targetDoc.get("friendIds") as? List<*>)?.mapNotNull { it?.toString() } ?: emptyList()) - myUserId

            myRef.update("friendIds", myFriends).await()
            targetRef.update("friendIds", targetFriends).await()
        }
    }

    // ==================== NHÓM CHAT (GROUP CHAT) ====================

    fun observeMyGroups(myUserId: String): Flow<List<ChatGroup>> = callbackFlow {
        val firestore = db
        if (firestore == null) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val reg = firestore.collection("group_chats")
            .whereArrayContains("memberIds", myUserId)
            .addSnapshotListener { snap, _ ->
                val list = snap?.documents?.map { doc ->
                    val rawMembers = doc.get("memberIds") as? List<*>
                    val members = rawMembers?.mapNotNull { it?.toString() } ?: emptyList()
                    ChatGroup(
                        id = doc.id,
                        name = doc.getString("name") ?: "Nhóm chat",
                        avatarEmoji = doc.getString("avatarEmoji")?.takeIf { it.isNotBlank() } ?: "👥",
                        creatorId = doc.getString("creatorId") ?: "",
                        memberIds = members,
                        lastMessage = doc.getString("lastMessage") ?: "",
                        lastTimestamp = doc.getLong("lastTimestamp") ?: 0L
                    )
                }?.sortedByDescending { it.lastTimestamp } ?: emptyList()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun createGroupChatOnline(
        creator: UserAccount,
        groupName: String,
        emoji: String,
        selectedMemberIds: List<String>
    ): Result<ChatGroup> {
        val firestore = db ?: return Result.failure(Exception("Chưa kết nối Cloud"))
        val cleanName = groupName.trim()
        if (cleanName.length < 2) {
            return Result.failure(Exception("Tên nhóm tối thiểu 2 ký tự"))
        }
        val allMembers = (selectedMemberIds + creator.id).distinct()
        if (allMembers.size < 2) {
            return Result.failure(Exception("Vui lòng chọn ít nhất 1 thành viên vào nhóm"))
        }

        return try {
            val groupId = UUID.randomUUID().toString()
            val now = System.currentTimeMillis()
            val cleanEmoji = emoji.trim().ifEmpty { "👥" }
            val welcomeMsg = "${creator.displayName} đã tạo nhóm \"$cleanName\""

            val data = hashMapOf(
                "name" to cleanName,
                "avatarEmoji" to cleanEmoji,
                "creatorId" to creator.id,
                "memberIds" to allMembers,
                "lastMessage" to welcomeMsg,
                "lastTimestamp" to now
            )
            firestore.collection("group_chats").document(groupId).set(data).await()

            Result.success(
                ChatGroup(
                    id = groupId,
                    name = cleanName,
                    avatarEmoji = cleanEmoji,
                    creatorId = creator.id,
                    memberIds = allMembers,
                    lastMessage = welcomeMsg,
                    lastTimestamp = now
                )
            )
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Không thể tạo nhóm chat"))
        }
    }

    fun observeGroupMessages(groupId: String): Flow<List<GroupMessage>> = callbackFlow {
        val firestore = db
        if (firestore == null) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val reg = firestore.collection("group_chats")
            .document(groupId)
            .collection("messages")
            .orderBy("timestamp", Query.Direction.ASCENDING)
            .limitToLast(150)
            .addSnapshotListener { snap, _ ->
                val list = snap?.documents?.map { doc ->
                    GroupMessage(
                        id = doc.id,
                        groupId = groupId,
                        senderId = doc.getString("senderId") ?: "",
                        senderName = doc.getString("senderName") ?: "Thành viên",
                        senderAvatar = doc.getString("senderAvatar")?.takeIf { it.isNotBlank() } ?: "😀",
                        content = doc.getString("content") ?: "",
                        imageUrl = doc.getString("imageUrl") ?: "",
                        reactions = parseReactions(doc),
                        pollQuestion = doc.getString("pollQuestion") ?: "",
                        pollOptions = parsePollOptions(doc),
                        timestamp = doc.getLong("timestamp") ?: 0L
                    )
                } ?: emptyList()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun sendGroupMessageOnline(
        groupId: String,
        sender: UserAccount,
        content: String,
        imageUrl: String = ""
    ): Result<Unit> {
        val firestore = db ?: return Result.failure(Exception("Chưa kết nối Cloud"))
        val cleanText = content.trim()
        if (cleanText.isEmpty() && imageUrl.isEmpty()) return Result.success(Unit)

        return try {
            val latestDoc = firestore.collection("users").document(sender.id).get().await()
            val isMuted = latestDoc.getBoolean("isChatBanned") ?: false
            if (isMuted && sender.role != UserRole.ADMIN) {
                return Result.failure(Exception("Bạn đã bị Quản trị viên cấm chat!"))
            }

            val now = System.currentTimeMillis()
            val msgId = UUID.randomUUID().toString()
            val data = hashMapOf(
                "senderId" to sender.id,
                "senderName" to sender.displayName,
                "senderAvatar" to sender.avatarUrl,
                "content" to cleanText,
                "imageUrl" to imageUrl,
                "reactions" to emptyMap<String, List<String>>(),
                "pollQuestion" to "",
                "pollOptions" to emptyList>(),
                "timestamp" to now
            )
            val preview = when {
                cleanText.isNotEmpty() -> cleanText
                imageUrl.isNotEmpty() -> "[Hình ảnh]"
                else -> ""
            }
            val groupRef = firestore.collection("group_chats").document(groupId)
            groupRef.collection("messages").document(msgId).set(data).await()
            groupRef.update(
                mapOf(
                    "lastMessage" to "${sender.displayName}: $preview",
                    "lastTimestamp" to now
                )
            ).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Lỗi gửi tin nhắn nhóm"))
        }
    }

    suspend fun createGroupPollOnline(
        groupId: String,
        sender: UserAccount,
        question: String,
        options: List<String>
    ): Result<Unit> {
        val firestore = db ?: return Result.failure(Exception("Chưa kết nối Cloud"))
        val cleanQuestion = question.trim()
        val serializedOpts = serializePollOptions(options)
        if (cleanQuestion.isEmpty() || serializedOpts.size < 2) {
            return Result.failure(Exception("Nhập câu hỏi và ít nhất 2 lựa chọn bình chọn"))
        }

        return try {
            val latestDoc = firestore.collection("users").document(sender.id).get().await()
            val isMuted = latestDoc.getBoolean("isChatBanned") ?: false
            if (isMuted && sender.role != UserRole.ADMIN) {
                return Result.failure(Exception("Bạn đã bị Quản trị viên cấm chat!"))
            }

            val now = System.currentTimeMillis()
            val msgId = UUID.randomUUID().toString()
            val data = hashMapOf(
                "senderId" to sender.id,
                "senderName" to sender.displayName,
                "senderAvatar" to sender.avatarUrl,
                "content" to "",
                "imageUrl" to "",
                "reactions" to emptyMap<String, List<String>>(),
                "pollQuestion" to cleanQuestion,
                "pollOptions" to serializedOpts,
                "timestamp" to now
            )
            val groupRef = firestore.collection("group_chats").document(groupId)
            groupRef.collection("messages").document(msgId).set(data).await()
            groupRef.update(
                mapOf(
                    "lastMessage" to "${sender.displayName} đã tạo bình chọn: $cleanQuestion",
                    "lastTimestamp" to now
                )
            ).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Lỗi tạo bình chọn nhóm"))
        }
    }

    suspend fun toggleGroupReactionOnline(groupId: String, messageId: String, emoji: String, userId: String) {
        val docRef = db?.collection("group_chats")?.document(groupId)
            ?.collection("messages")?.document(messageId) ?: return
        toggleReactionOnDoc(docRef, emoji, userId)
    }

    suspend fun voteGroupPollOnline(groupId: String, messageId: String, optionId: String, userId: String) {
        val docRef = db?.collection("group_chats")?.document(groupId)
            ?.collection("messages")?.document(messageId) ?: return
        votePollOnDoc(docRef, optionId, userId)
    }

    suspend fun leaveGroupChatOnline(group: ChatGroup, myUserId: String) {
        val firestore = db ?: return
        runCatching {
            val remaining = group.memberIds - myUserId
            val ref = firestore.collection("group_chats").document(group.id)
            if (remaining.isEmpty()) {
                ref.delete().await()
            } else {
                ref.update("memberIds", remaining).await()
            }
        }
    }

    // ==================== CHAT CHUNG & CHAT RIÊNG ====================

    fun observeGlobalChat(): Flow<List<ChatMessage>> = callbackFlow {
        val firestore = db
        if (firestore == null) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val reg = firestore.collection("global_chat")
            .orderBy("timestamp", Query.Direction.ASCENDING)
            .limitToLast(150)
            .addSnapshotListener { snap, _ ->
                val list = snap?.documents?.map { doc ->
                    val roleStr = doc.getString("senderRole") ?: "USER"
                    ChatMessage(
                        id = doc.id,
                        senderId = doc.getString("senderId") ?: "",
                        senderName = doc.getString("senderName") ?: "Ẩn danh",
                        senderAvatar = doc.getString("senderAvatar")?.takeIf { it.isNotBlank() } ?: "😀",
                        senderRole = runCatching { UserRole.valueOf(roleStr) }.getOrDefault(UserRole.USER),
                        content = doc.getString("content") ?: "",
                        imageUrl = doc.getString("imageUrl") ?: "",
                        reactions = parseReactions(doc),
                        pollQuestion = doc.getString("pollQuestion") ?: "",
                        pollOptions = parsePollOptions(doc),
                        timestamp = doc.getLong("timestamp") ?: 0L,
                        isPinned = doc.getBoolean("isPinned") ?: false
                    )
                } ?: emptyList()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun sendChatMessageOnline(
        sender: UserAccount,
        content: String,
        imageUrl: String = ""
    ): Result<Unit> {
        val firestore = db ?: return Result.failure(Exception("Chưa kết nối Cloud"))
        val cleanText = content.trim()
        if (cleanText.isEmpty() && imageUrl.isEmpty()) return Result.success(Unit)

        return try {
            val latestDoc = firestore.collection("users").document(sender.id).get().await()
            val isMuted = latestDoc.getBoolean("isChatBanned") ?: false
            if (isMuted && sender.role != UserRole.ADMIN) {
                return Result.failure(Exception("Bạn đã bị Quản trị viên cấm chat!"))
            }

            val msgId = UUID.randomUUID().toString()
            val data = hashMapOf(
                "senderId" to sender.id,
                "senderName" to sender.displayName,
                "senderAvatar" to sender.avatarUrl,
                "senderRole" to sender.role.name,
                "content" to cleanText,
                "imageUrl" to imageUrl,
                "reactions" to emptyMap<String, List<String>>(),
                "pollQuestion" to "",
                "pollOptions" to emptyList>(),
                "timestamp" to System.currentTimeMillis(),
                "isPinned" to false
            )
            firestore.collection("global_chat").document(msgId).set(data).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Lỗi gửi tin nhắn"))
        }
    }

    suspend fun createGlobalPollOnline(
        sender: UserAccount,
        question: String,
        options: List<String>
    ): Result<Unit> {
        val firestore = db ?: return Result.failure(Exception("Chưa kết nối Cloud"))
        if (sender.role != UserRole.ADMIN) {
            return Result.failure(Exception("Ở Chat Chung chỉ Quản trị viên (Admin) mới được tạo bình chọn!"))
        }
        val cleanQuestion = question.trim()
        val serializedOpts = serializePollOptions(options)
        if (cleanQuestion.isEmpty() || serializedOpts.size < 2) {
            return Result.failure(Exception("Nhập câu hỏi và ít nhất 2 lựa chọn bình chọn"))
        }

        return try {
            val msgId = UUID.randomUUID().toString()
            val data = hashMapOf(
                "senderId" to sender.id,
                "senderName" to sender.displayName,
                "senderAvatar" to sender.avatarUrl,
                "senderRole" to sender.role.name,
                "content" to "",
                "imageUrl" to "",
                "reactions" to emptyMap<String, List<String>>(),
                "pollQuestion" to cleanQuestion,
                "pollOptions" to serializedOpts,
                "timestamp" to System.currentTimeMillis(),
                "isPinned" to false
            )
            firestore.collection("global_chat").document(msgId).set(data).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Lỗi tạo bình chọn"))
        }
    }

    suspend fun toggleGlobalReactionOnline(messageId: String, emoji: String, userId: String) {
        val docRef = db?.collection("global_chat")?.document(messageId) ?: return
        toggleReactionOnDoc(docRef, emoji, userId)
    }

    suspend fun voteGlobalPollOnline(messageId: String, optionId: String, userId: String) {
        val docRef = db?.collection("global_chat")?.document(messageId) ?: return
        votePollOnDoc(docRef, optionId, userId)
    }

    suspend fun togglePinMessageOnline(messageId: String, currentPinned: Boolean) {
        runCatching {
            db?.collection("global_chat")?.document(messageId)
                ?.update("isPinned", !currentPinned)?.await()
        }
    }

    suspend fun deleteChatMessageOnline(messageId: String) {
        runCatching {
            db?.collection("global_chat")?.document(messageId)?.delete()?.await()
        }
    }

    suspend fun clearAllChatMessagesOnline() {
        val firestore = db ?: return
        runCatching {
            val snap = firestore.collection("global_chat").get().await()
            val batch = firestore.batch()
            snap.documents.forEach { batch.delete(it.reference) }
            batch.commit().await()
        }
    }

    fun buildPrivateRoomId(userIdA: String, userIdB: String): String {
        return listOf(userIdA, userIdB).sorted().joinToString("_")
    }

    fun observePrivateChat(roomId: String): Flow<List<PrivateMessage>> = callbackFlow {
        val firestore = db
        if (firestore == null) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val reg = firestore.collection("private_chats")
            .document(roomId)
            .collection("messages")
            .orderBy("timestamp", Query.Direction.ASCENDING)
            .limitToLast(150)
            .addSnapshotListener { snap, _ ->
                val list = snap?.documents?.map { doc ->
                    PrivateMessage(
                        id = doc.id,
                        chatRoomId = roomId,
                        senderId = doc.getString("senderId") ?: "",
                        senderName = doc.getString("senderName") ?: "",
                        receiverId = doc.getString("receiverId") ?: "",
                        content = doc.getString("content") ?: "",
                        imageUrl = doc.getString("imageUrl") ?: "",
                        reactions = parseReactions(doc),
                        pollQuestion = doc.getString("pollQuestion") ?: "",
                        pollOptions = parsePollOptions(doc),
                        timestamp = doc.getLong("timestamp") ?: 0L
                    )
                } ?: emptyList()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeIncomingPrivateMessages(myUserId: String): Flow<List<PrivateMessage>> = callbackFlow {
        val firestore = db
        if (firestore == null) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val reg = firestore.collectionGroup("messages")
            .whereEqualTo("receiverId", myUserId)
            .addSnapshotListener { snap, _ ->
                val list = snap?.documents?.map { doc ->
                    val rawContent = doc.getString("content") ?: ""
                    val rawImg = doc.getString("imageUrl") ?: ""
                    val rawPoll = doc.getString("pollQuestion") ?: ""
                    val resolvedContent = when {
                        rawContent.isNotEmpty() -> rawContent
                        rawPoll.isNotEmpty() -> "📊 Bình chọn: $rawPoll"
                        rawImg.isNotEmpty() -> "📷 Đã gửi một hình ảnh"
                        else -> ""
                    }
                    PrivateMessage(
                        id = doc.id,
                        chatRoomId = doc.reference.parent.parent?.id ?: "",
                        senderId = doc.getString("senderId") ?: "",
                        senderName = doc.getString("senderName") ?: "Thành viên",
                        receiverId = doc.getString("receiverId") ?: "",
                        content = resolvedContent,
                        imageUrl = rawImg,
                        reactions = parseReactions(doc),
                        pollQuestion = rawPoll,
                        pollOptions = parsePollOptions(doc),
                        timestamp = doc.getLong("timestamp") ?: 0L
                    )
                }?.sortedBy { it.timestamp } ?: emptyList()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun sendPrivateMessageOnline(
        sender: UserAccount,
        receiver: UserAccount,
        content: String,
        imageUrl: String = ""
    ): Result<Unit> {
        val firestore = db ?: return Result.failure(Exception("Chưa kết nối Cloud"))
        val cleanText = content.trim()
        if (cleanText.isEmpty() && imageUrl.isEmpty()) return Result.success(Unit)

        return try {
            val senderDoc = firestore.collection("users").document(sender.id).get().await()
            val receiverDoc = firestore.collection("users").document(receiver.id).get().await()

            val isMuted = senderDoc.getBoolean("isChatBanned") ?: false
            if (isMuted && sender.role != UserRole.ADMIN) {
                return Result.failure(Exception("Bạn đã bị Quản trị viên cấm chat!"))
            }

            val senderBlocked = (senderDoc.get("blockedIds") as? List<*>)?.mapNotNull { it?.toString() } ?: emptyList()
            val receiverBlocked = (receiverDoc.get("blockedIds") as? List<*>)?.mapNotNull { it?.toString() } ?: emptyList()
            if (senderBlocked.contains(receiver.id)) {
                return Result.failure(Exception("Bạn đã chặn người dùng này. Hãy bỏ chặn để nhắn tin riêng!"))
            }
            if (receiverBlocked.contains(sender.id)) {
                return Result.failure(Exception("Bạn đã bị người dùng này chặn nhắn tin riêng!"))
            }

            if (sender.role != UserRole.ADMIN && receiver.role != UserRole.ADMIN) {
                val friends = (senderDoc.get("friendIds") as? List<*>)?.mapNotNull { it?.toString() } ?: emptyList()
                if (!friends.contains(receiver.id)) {
                    return Result.failure(Exception("Hai bạn cần kết bạn trước khi gửi tin nhắn riêng!"))
                }
            }

            val roomId = buildPrivateRoomId(sender.id, receiver.id)
            val msgId = UUID.randomUUID().toString()
            val data = hashMapOf(
                "senderId" to sender.id,
                "senderName" to sender.displayName,
                "receiverId" to receiver.id,
                "content" to cleanText,
                "imageUrl" to imageUrl,
                "reactions" to emptyMap<String, List<String>>(),
                "pollQuestion" to "",
                "pollOptions" to emptyList>(),
                "timestamp" to System.currentTimeMillis()
            )
            firestore.collection("private_chats")
                .document(roomId)
                .collection("messages")
                .document(msgId)
                .set(data)
                .await()

            pushNotificationOnline(
                targetUserId = receiver.id,
                type = "MESSAGE",
                actor = sender,
                targetId = sender.id,
                previewText = cleanText.ifEmpty { "📷 Đã gửi một hình ảnh" }
            )
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Lỗi gửi tin nhắn riêng"))
        }
    }

    suspend fun createPrivatePollOnline(
        sender: UserAccount,
        receiver: UserAccount,
        question: String,
        options: List<String>
    ): Result<Unit> {
        val firestore = db ?: return Result.failure(Exception("Chưa kết nối Cloud"))
        val cleanQuestion = question.trim()
        val serializedOpts = serializePollOptions(options)
        if (cleanQuestion.isEmpty() || serializedOpts.size < 2) {
            return Result.failure(Exception("Nhập câu hỏi và ít nhất 2 lựa chọn bình chọn"))
        }

        return try {
            val senderDoc = firestore.collection("users").document(sender.id).get().await()
            val receiverDoc = firestore.collection("users").document(receiver.id).get().await()

            val isMuted = senderDoc.getBoolean("isChatBanned") ?: false
            if (isMuted && sender.role != UserRole.ADMIN) {
                return Result.failure(Exception("Bạn đã bị Quản trị viên cấm chat!"))
            }

            val senderBlocked = (senderDoc.get("blockedIds") as? List<*>)?.mapNotNull { it?.toString() } ?: emptyList()
            val receiverBlocked = (receiverDoc.get("blockedIds") as? List<*>)?.mapNotNull { it?.toString() } ?: emptyList()
            if (senderBlocked.contains(receiver.id) || receiverBlocked.contains(sender.id)) {
                return Result.failure(Exception("Không thể gửi bình chọn do đang có trạng thái chặn!"))
            }

            if (sender.role != UserRole.ADMIN && receiver.role != UserRole.ADMIN) {
                val friends = (senderDoc.get("friendIds") as? List<*>)?.mapNotNull { it?.toString() } ?: emptyList()
                if (!friends.contains(receiver.id)) {
                    return Result.failure(Exception("Hai bạn cần kết bạn trước khi gửi tin nhắn riêng!"))
                }
            }

            val roomId = buildPrivateRoomId(sender.id, receiver.id)
            val msgId = UUID.randomUUID().toString()
            val data = hashMapOf(
                "senderId" to sender.id,
                "senderName" to sender.displayName,
                "receiverId" to receiver.id,
                "content" to "",
                "imageUrl" to "",
                "reactions" to emptyMap<String, List<String>>(),
                "pollQuestion" to cleanQuestion,
                "pollOptions" to serializedOpts,
                "timestamp" to System.currentTimeMillis()
            )
            firestore.collection("private_chats")
                .document(roomId)
                .collection("messages")
                .document(msgId)
                .set(data)
                .await()

            pushNotificationOnline(
                targetUserId = receiver.id,
                type = "MESSAGE",
                actor = sender,
                targetId = sender.id,
                previewText = "📊 Bình chọn: $cleanQuestion"
            )
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Lỗi tạo bình chọn"))
        }
    }

    suspend fun togglePrivateReactionOnline(roomId: String, messageId: String, emoji: String, userId: String) {
        val docRef = db?.collection("private_chats")?.document(roomId)
            ?.collection("messages")?.document(messageId) ?: return
        toggleReactionOnDoc(docRef, emoji, userId)
    }

    suspend fun votePrivatePollOnline(roomId: String, messageId: String, optionId: String, userId: String) {
        val docRef = db?.collection("private_chats")?.document(roomId)
            ?.collection("messages")?.document(messageId) ?: return
        votePollOnDoc(docRef, optionId, userId)
    }

    // ==================== QUẢN TRỊ ADMIN & HỆ THỐNG ====================

    suspend fun toggleBanUserOnline(userId: String, currentBanned: Boolean) {
        runCatching {
            db?.collection("users")?.document(userId)
                ?.update("isBanned", !currentBanned)?.await()
        }
    }

    suspend fun toggleChatMuteUserOnline(userId: String, currentMuted: Boolean) {
        runCatching {
            db?.collection("users")?.document(userId)
                ?.update("isChatBanned", !currentMuted)?.await()
        }
    }

    suspend fun setUserRoleOnline(userId: String, newRole: UserRole) {
        runCatching {
            db?.collection("users")?.document(userId)
                ?.update("role", newRole.name)?.await()
        }
    }

    suspend fun resetUserPasswordByAdminOnline(userId: String, newPassword: String): Result<Unit> {
        if (newPassword.length < 6) {
            return Result.failure(Exception("Mật khẩu mới tối thiểu 6 ký tự"))
        }
        return try {
            db?.collection("users")?.document(userId)
                ?.update("passwordHash", hashPassword(newPassword))?.await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Lỗi đặt lại mật khẩu"))
        }
    }

    suspend fun deleteUserOnline(userId: String) {
        runCatching {
            db?.collection("users")?.document(userId)?.delete()?.await()
        }
    }

    fun observeSystemAnnouncement(): Flow<String> = callbackFlow {
        val firestore = db
        if (firestore == null) {
            trySend("")
            close()
            return@callbackFlow
        }
        val reg = firestore.collection("system").document("config")
            .addSnapshotListener { snap, _ ->
                trySend(snap?.getString("announcement") ?: "")
            }
        awaitClose { reg.remove() }
    }

    suspend fun updateSystemAnnouncementOnline(text: String) {
        runCatching {
            db?.collection("system")?.document("config")
                ?.set(hashMapOf("announcement" to text.trim()), SetOptions.merge())
                ?.await()
        }
    }

    fun observeMaintenanceState(): Flow<MaintenanceState> = callbackFlow {
        val firestore = db
        if (firestore == null) {
            trySend(MaintenanceState())
            close()
            return@callbackFlow
        }
        val reg = firestore.collection("system").document("config")
            .addSnapshotListener { snap, _ ->
                val enabled = snap?.getBoolean("maintenanceEnabled") ?: false
                val msg = snap?.getString("maintenanceMessage")?.takeIf { it.isNotBlank() }
                    ?: "Hệ thống đang bảo trì nâng cấp máy chủ. Vui lòng quay lại sau!"
                trySend(MaintenanceState(isEnabled = enabled, message = msg))
            }
        awaitClose { reg.remove() }
    }

    suspend fun updateMaintenanceStateOnline(enabled: Boolean, message: String) {
        runCatching {
            db?.collection("system")?.document("config")
                ?.set(
                    hashMapOf(
                        "maintenanceEnabled" to enabled,
                        "maintenanceMessage" to message.trim().ifEmpty {
                            "Hệ thống đang bảo trì nâng cấp máy chủ. Vui lòng quay lại sau!"
                        }
                    ),
                    SetOptions.merge()
                )?.await()
        }
    }

    fun observeGuestLoginEnabled(): Flow<Boolean> = callbackFlow {
        val firestore = db
        if (firestore == null) {
            trySend(true)
            close()
            return@callbackFlow
        }
        val reg = firestore.collection("system").document("config")
            .addSnapshotListener { snap, _ ->
                trySend(snap?.getBoolean("guestLoginEnabled") ?: true)
            }
        awaitClose { reg.remove() }
    }

    suspend fun updateGuestLoginEnabledOnline(enabled: Boolean) {
        runCatching {
            db?.collection("system")?.document("config")
                ?.set(hashMapOf("guestLoginEnabled" to enabled), SetOptions.merge())
                ?.await()
        }
    }

    suspend fun setGuestLoginEnabledOnline(enabled: Boolean) {
        updateGuestLoginEnabledOnline(enabled)
    }

    fun observeAdminZaloPhone(): Flow<String> = callbackFlow {
        val firestore = db
        if (firestore == null) {
            trySend("")
            close()
            return@callbackFlow
        }
        val reg = firestore.collection("system").document("config")
            .addSnapshotListener { snap, _ ->
                trySend(snap?.getString("adminZaloPhone") ?: "")
            }
        awaitClose { reg.remove() }
    }

    suspend fun getAdminZaloPhoneNow(): String {
        return runCatching {
            db?.collection("system")?.document("config")?.get()?.await()
                ?.getString("adminZaloPhone") ?: ""
        }.getOrDefault("")
    }

    suspend fun updateAdminZaloPhoneOnline(phone: String) {
        val cleanPhone = phone.replace(" ", "").trim()
        runCatching {
            db?.collection("system")?.document("config")
                ?.set(hashMapOf("adminZaloPhone" to cleanPhone), SetOptions.merge())
                ?.await()
        }
    }

    fun openAdminZalo(ctx: Context, phone: String) {
        val clean = phone.replace(" ", "").trim()
        val url = if (clean.isNotEmpty()) "https://zalo.me/$clean" else "https://zalo.me"
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            ctx.startActivity(intent)
        }
    }

    // ==================== HÀM TƯƠNG THÍCH ====================

    suspend fun setAdminZaloPhoneOnline(phone: String) {
        updateAdminZaloPhoneOnline(phone)
    }

    suspend fun setMaintenanceStateOnline(enabled: Boolean, message: String) {
        updateMaintenanceStateOnline(enabled, message)
    }

    suspend fun setSystemAnnouncementOnline(text: String) {
        updateSystemAnnouncementOnline(text)
    }

    suspend fun clearAllChatOnline() {
        clearAllChatMessagesOnline()
    }

    suspend fun toggleUserChatBanOnline(userId: String, currentMuted: Boolean) {
        toggleChatMuteUserOnline(userId, currentMuted)
    }

    suspend fun toggleUserRoleOnline(userId: String, newRole: UserRole) {
        setUserRoleOnline(userId, newRole)
    }

    suspend fun toggleUserRoleOnline(user: UserAccount) {
        val nextRole = if (user.role == UserRole.ADMIN) UserRole.USER else UserRole.ADMIN
        setUserRoleOnline(user.id, nextRole)
    }

    suspend fun toggleUserBanOnline(userId: String, currentBanned: Boolean) {
        toggleBanUserOnline(userId, currentBanned)
    }

    suspend fun deleteUserRecordOnline(userId: String) {
        deleteUserOnline(userId)
    }

    suspend fun adminSetUserPasswordOnline(userId: String, newPassword: String): Result<Unit> {
        return resetUserPasswordByAdminOnline(userId, newPassword)
    }
}
