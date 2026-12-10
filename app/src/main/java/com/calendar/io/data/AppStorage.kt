package com.calendar.io.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.calendar.io.model.AppNotification
import com.calendar.io.model.BuffRequest
import com.calendar.io.model.ChatGroup
import com.calendar.io.model.ChatMessage
import com.calendar.io.model.FriendRequest
import com.calendar.io.model.GroupMessage
import com.calendar.io.model.PostComment
import com.calendar.io.model.PrivateMessage
import com.calendar.io.model.SocialPost
import com.calendar.io.model.UserAccount
import com.calendar.io.model.UserRole
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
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
    private var inMemorySession: UserAccount? = null

    val isFirebaseReady: Boolean
        get() = FirebaseConfig.ensureInitialized(context)

    private val db: FirebaseFirestore?
        get() = if (isFirebaseReady) runCatching { FirebaseFirestore.getInstance() }.getOrNull() else null

    private fun hashPassword(raw: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun getCurrentSession(): UserAccount? {
        inMemorySession?.let { return it }
        if (!SecurityRepository.getLocalSavedLoginEnabled(context)) return null
        val json = prefs.getString("current_user_session", null) ?: return null
        val parsed = runCatching { gson.fromJson(json, UserAccount::class.java) }.getOrNull()
        inMemorySession = parsed
        return parsed
    }

    fun setCurrentSession(user: UserAccount?) {
        inMemorySession = user
        if (user == null || !SecurityRepository.getLocalSavedLoginEnabled(context)) {
            prefs.edit().remove("current_user_session").apply()
        } else {
            prefs.edit().putString("current_user_session", gson.toJson(user)).apply()
        }
    }

    fun finalizeVerifiedLogin(user: UserAccount) {
        setCurrentSession(user)
    }

    fun logout() {
        inMemorySession = null
        prefs.edit().remove("current_user_session").apply()
    }

    private fun parseUserDoc(doc: DocumentSnapshot): UserAccount {
        val roleStr = doc.getString("role") ?: "USER"
        val role = runCatching { UserRole.valueOf(roleStr) }.getOrDefault(UserRole.USER)
        val links = (doc.get("socialLinks") as? List<*>)?.mapNotNull { it?.toString()?.takeIf { s -> s.isNotBlank() } } ?: ArrayList()
        val friends = (doc.get("friendIds") as? List<*>)?.mapNotNull { it?.toString()?.takeIf { s -> s.isNotBlank() } } ?: ArrayList()
        val followers = (doc.get("followerIds") as? List<*>)?.mapNotNull { it?.toString()?.takeIf { s -> s.isNotBlank() } } ?: ArrayList()
        val blocked = (doc.get("blockedIds") as? List<*>)?.mapNotNull { it?.toString()?.takeIf { s -> s.isNotBlank() } } ?: ArrayList()
        val boostedFollowers = (doc.getLong("boostedFollowers") ?: 0L).toInt()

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
            followerIds = followers,
            boostedFollowers = boostedFollowers,
            blockedIds = blocked,
            role = role,
            isBanned = doc.getBoolean("isBanned") ?: false,
            isChatBanned = doc.getBoolean("isChatBanned") ?: false,
            lastActive = doc.getLong("lastActive") ?: 0L,
            createdAt = doc.getLong("createdAt") ?: 0L
        )
    }

    // ==================== ĐĂNG KÝ / ĐĂNG NHẬP / GUEST ====================

    suspend fun registerPendingVerificationOnline(
        username: String,
        password: String,
        displayName: String,
        email: String
    ): Result<UserAccount> {
        val firestore = db ?: return Result.failure(Exception("Chưa kết nối được Firebase Cloud"))
        val cleanUser = username.trim().lowercase()
        val cleanName = displayName.trim().ifEmpty { cleanUser }
        val cleanEmail = email.trim().lowercase()

        if (cleanUser.length < 3) return Result.failure(Exception("Tên đăng nhập tối thiểu 3 ký tự"))
        if (!SecurityRepository.isValidEmail(cleanEmail)) return Result.failure(Exception("Vui lòng nhập địa chỉ Email hợp lệ"))
        if (password.length < 6) return Result.failure(Exception("Mật khẩu tối thiểu 6 ký tự"))

        return try {
            val existingUser = firestore.collection("users").whereEqualTo("username", cleanUser).limit(1).get().await()
            if (!existingUser.isEmpty) return Result.failure(Exception("Tên đăng nhập '$cleanUser' đã tồn tại"))

            val existingEmailInUsers = firestore.collection("users").whereEqualTo("email", cleanEmail).limit(1).get().await()
            if (!existingEmailInUsers.isEmpty || SecurityRepository.isEmailAlreadyUsed(cleanEmail)) {
                return Result.failure(Exception("Email '$cleanEmail' đã được đăng ký cho tài khoản khác"))
            }

            val allCheck = firestore.collection("users").limit(1).get().await()
            val assignedRole = if (allCheck.isEmpty) UserRole.ADMIN else UserRole.USER
            val newId = UUID.randomUUID().toString()
            val now = System.currentTimeMillis()
            val userMap = HashMap<String, Any>()
            userMap["username"] = cleanUser
            userMap["passwordHash"] = hashPassword(password)
            userMap["displayName"] = cleanName
            userMap["email"] = cleanEmail
            userMap["emailVerified"] = false
            userMap["avatarUrl"] = "😀"
            userMap["coverUrl"] = ""
            userMap["thoughtNote"] = ""
            userMap["bio"] = ""
            userMap["currentCity"] = ""
            userMap["hometown"] = ""
            userMap["relationshipStatus"] = ""
            userMap["education"] = ""
            userMap["gender"] = "Chưa cập nhật"
            userMap["birthday"] = ""
            userMap["socialLinks"] = ArrayList<String>()
            userMap["friendIds"] = ArrayList<String>()
            userMap["followerIds"] = ArrayList<String>()
            userMap["boostedFollowers"] = 0
            userMap["blockedIds"] = ArrayList<String>()
            userMap["role"] = assignedRole.name
            userMap["isBanned"] = false
            userMap["isChatBanned"] = false
            userMap["createdAt"] = now

            firestore.collection("users").document(newId).set(userMap).await()
            SecurityRepository.bindUserEmail(newId, cleanEmail, verified = false)

            val account = UserAccount(
                id = newId,
                username = cleanUser,
                displayName = cleanName,
                avatarUrl = "😀",
                role = assignedRole,
                createdAt = now
            )
            Result.success(account)
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Lỗi đăng ký tài khoản"))
        }
    }

    suspend fun registerOnline(username: String, password: String, displayName: String): Result<UserAccount> {
        val firestore = db ?: return Result.failure(Exception("Chưa kết nối được Firebase Cloud"))
        val cleanUser = username.trim().lowercase()
        val cleanName = displayName.trim().ifEmpty { cleanUser }
        if (cleanUser.length < 3) return Result.failure(Exception("Tên đăng nhập tối thiểu 3 ký tự"))
        if (password.length < 6) return Result.failure(Exception("Mật khẩu tối thiểu 6 ký tự"))

        return try {
            val existing = firestore.collection("users").whereEqualTo("username", cleanUser).limit(1).get().await()
            if (!existing.isEmpty) return Result.failure(Exception("Tên đăng nhập '$cleanUser' đã tồn tại"))

            val allCheck = firestore.collection("users").limit(1).get().await()
            val assignedRole = if (allCheck.isEmpty) UserRole.ADMIN else UserRole.USER
            val newId = UUID.randomUUID().toString()
            val now = System.currentTimeMillis()
            val userMap = HashMap<String, Any>()
            userMap["username"] = cleanUser
            userMap["passwordHash"] = hashPassword(password)
            userMap["displayName"] = cleanName
            userMap["avatarUrl"] = "😀"
            userMap["coverUrl"] = ""
            userMap["thoughtNote"] = ""
            userMap["bio"] = ""
            userMap["currentCity"] = ""
            userMap["hometown"] = ""
            userMap["relationshipStatus"] = ""
            userMap["education"] = ""
            userMap["gender"] = "Chưa cập nhật"
            userMap["birthday"] = ""
            userMap["socialLinks"] = ArrayList<String>()
            userMap["friendIds"] = ArrayList<String>()
            userMap["followerIds"] = ArrayList<String>()
            userMap["boostedFollowers"] = 0
            userMap["blockedIds"] = ArrayList<String>()
            userMap["role"] = assignedRole.name
            userMap["isBanned"] = false
            userMap["isChatBanned"] = false
            userMap["createdAt"] = now

            firestore.collection("users").document(newId).set(userMap).await()
            val account = UserAccount(id = newId, username = cleanUser, displayName = cleanName, avatarUrl = "😀", role = assignedRole, createdAt = now)
            setCurrentSession(account)
            Result.success(account)
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Lỗi đăng ký tài khoản"))
        }
    }

    suspend fun authenticateCredentialsOnlyOnline(usernameOrEmail: String, password: String): Result<UserAccount> {
        val firestore = db ?: return Result.failure(Exception("Chưa kết nối được Firebase Cloud"))
        val cleanInput = usernameOrEmail.trim().lowercase()
        if (cleanInput.isEmpty() || password.isEmpty()) {
            return Result.failure(Exception("Vui lòng nhập đầy đủ tên đăng nhập/email và mật khẩu"))
        }

        return try {
            var doc = firestore.collection("users")
                .whereEqualTo("username", cleanInput)
                .limit(1)
                .get()
                .await()
                .documents
                .firstOrNull()

            if (doc == null && SecurityRepository.isValidEmail(cleanInput)) {
                doc = firestore.collection("users")
                    .whereEqualTo("email", cleanInput)
                    .limit(1)
                    .get()
                    .await()
                    .documents
                    .firstOrNull()
            }

            if (doc == null) return Result.failure(Exception("Tài khoản không tồn tại"))

            val savedHash = doc.getString("passwordHash") ?: ""
            if (savedHash != hashPassword(password)) return Result.failure(Exception("Mật khẩu không chính xác"))

            val account = parseUserDoc(doc)
            if (account.isBanned) return Result.failure(Exception("Tài khoản của bạn đã bị Quản trị viên khóa!"))
            Result.success(account)
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Lỗi đăng nhập"))
        }
    }

    suspend fun loginOnline(username: String, password: String): Result<UserAccount> {
        val authRes = authenticateCredentialsOnlyOnline(username, password)
        return authRes.onSuccess { account ->
            setCurrentSession(account)
        }
    }

    suspend fun loginAsGuestOnline(): Result<UserAccount> {
        val firestore = db ?: return Result.failure(Exception("Chưa kết nối được Firebase Cloud"))
        return try {
            val configDoc = firestore.collection("system").document("config").get().await()
            val isGuestAllowed = configDoc.getBoolean("guestLoginEnabled") ?: true
            if (!isGuestAllowed) return Result.failure(Exception("Quản trị viên đã tạm khóa tính năng đăng nhập Khách (Guest)!"))

            val suffix = (1000..9999).random()
            val guestId = "guest_${UUID.randomUUID().toString().take(8)}"
            val guestUsername = "guest_$suffix"
            val guestName = "Khách #$suffix"
            val now = System.currentTimeMillis()
            val guestMap = HashMap<String, Any>()
            guestMap["username"] = guestUsername
            guestMap["passwordHash"] = ""
            guestMap["displayName"] = guestName
            guestMap["avatarUrl"] = "🧭"
            guestMap["coverUrl"] = ""
            guestMap["thoughtNote"] = ""
            guestMap["bio"] = ""
            guestMap["currentCity"] = ""
            guestMap["hometown"] = ""
            guestMap["relationshipStatus"] = ""
            guestMap["education"] = ""
            guestMap["gender"] = "Chưa cập nhật"
            guestMap["birthday"] = ""
            guestMap["socialLinks"] = ArrayList<String>()
            guestMap["friendIds"] = ArrayList<String>()
            guestMap["followerIds"] = ArrayList<String>()
            guestMap["boostedFollowers"] = 0
            guestMap["blockedIds"] = ArrayList<String>()
            guestMap["role"] = UserRole.GUEST.name
            guestMap["isBanned"] = false
            guestMap["isChatBanned"] = false
            guestMap["createdAt"] = now

            firestore.collection("users").document(guestId).set(guestMap).await()
            val guestAccount = UserAccount(id = guestId, username = guestUsername, displayName = guestName, avatarUrl = "🧭", role = UserRole.GUEST, createdAt = now)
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
        if (user.role == UserRole.GUEST) {
            return Result.failure(Exception("Vui lòng đăng ký tài khoản mới được sử dụng tính năng này!"))
        }
        val cleanName = displayName.trim()
        if (cleanName.length < 2) return Result.failure(Exception("Tên hiển thị tối thiểu 2 ký tự"))
        val cleanAvatar = avatarUrl.trim().ifEmpty { "😀" }
        val cleanGender = gender.trim().ifEmpty { "Chưa cập nhật" }
        val cleanLinks = socialLinks.map { it.trim() }.filter { it.isNotEmpty() }

        return try {
            val payload = HashMap<String, Any>()
            payload["displayName"] = cleanName
            payload["avatarUrl"] = cleanAvatar
            payload["bio"] = bio.trim()
            payload["gender"] = cleanGender
            payload["birthday"] = birthday.trim()
            payload["socialLinks"] = cleanLinks

            db?.collection("users")?.document(user.id)?.set(payload, SetOptions.merge())?.await()

            val updated = user.copy(displayName = cleanName, avatarUrl = cleanAvatar, bio = bio.trim(), gender = cleanGender, birthday = birthday.trim(), socialLinks = cleanLinks)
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
        if (user.role == UserRole.GUEST) {
            return Result.failure(Exception("Vui lòng đăng ký tài khoản mới được sử dụng tính năng này!"))
        }
        val cleanName = displayName.trim()
        if (cleanName.length < 2) return Result.failure(Exception("Tên hiển thị tối thiểu 2 ký tự"))
        val cleanAvatar = avatarUrl.trim().ifEmpty { "😀" }
        val cleanLinks = socialLinks.map { it.trim() }.filter { it.isNotEmpty() }

        return try {
            val payload = HashMap<String, Any>()
            payload["displayName"] = cleanName
            payload["avatarUrl"] = cleanAvatar
            payload["coverUrl"] = coverUrl
            payload["thoughtNote"] = thoughtNote.trim()
            payload["bio"] = bio.trim()
            payload["currentCity"] = currentCity.trim()
            payload["hometown"] = hometown.trim()
            payload["relationshipStatus"] = relationshipStatus.trim()
            payload["education"] = education.trim()
            payload["gender"] = gender.trim().ifEmpty { "Chưa cập nhật" }
            payload["birthday"] = birthday.trim()
            payload["socialLinks"] = cleanLinks

            db?.collection("users")?.document(user.id)?.set(payload, SetOptions.merge())?.await()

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

    suspend fun changePasswordForUserOnline(
        userId: String,
        currentPassword: String,
        newPassword: String
    ): Result<Unit> {
        if (userId.isBlank()) return Result.failure(Exception("Chưa đăng nhập"))
        val firestore = db ?: return Result.failure(Exception("Lỗi kết nối Cloud"))
        if (newPassword.length < 6) return Result.failure(Exception("Mật khẩu mới tối thiểu 6 ký tự"))

        return try {
            val doc = firestore.collection("users").document(userId).get().await()
            val savedHash = doc.getString("passwordHash") ?: ""
            if (savedHash != hashPassword(currentPassword)) return Result.failure(Exception("Mật khẩu hiện tại không đúng"))
            firestore.collection("users").document(userId).update("passwordHash", hashPassword(newPassword)).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Không thể đổi mật khẩu"))
        }
    }

    suspend fun changePasswordOnline(currentPassword: String, newPassword: String): Result<Unit> {
        val user = getCurrentSession() ?: return Result.failure(Exception("Chưa đăng nhập"))
        return changePasswordForUserOnline(user.id, currentPassword, newPassword)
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
            trySend(ArrayList())
            close()
            return@callbackFlow
        }
        val reg = firestore.collection("users")
            .addSnapshotListener { snap, _ ->
                val list = snap?.documents?.map { parseUserDoc(it) }?.sortedByDescending { it.createdAt } ?: ArrayList()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    // ==================== THEO DÕI (FOLLOW) ====================

    suspend fun toggleFollowUserOnline(actor: UserAccount, targetUserId: String): Result<Boolean> {
        if (actor.role == UserRole.GUEST) {
            return Result.failure(Exception("Vui lòng đăng ký tài khoản mới được sử dụng tính năng này!"))
        }
        val firestore = db ?: return Result.failure(Exception("Chưa kết nối Cloud"))
        if (actor.id == targetUserId) return Result.failure(Exception("Không thể tự theo dõi chính mình"))

        return try {
            val targetRef = firestore.collection("users").document(targetUserId)
            val targetDoc = targetRef.get().await()
            val currentFollowers = (targetDoc.get("followerIds") as? List<*>)?.mapNotNull { it?.toString() } ?: ArrayList()
            val alreadyFollowing = currentFollowers.contains(actor.id)
            val updatedFollowers = if (alreadyFollowing) {
                currentFollowers - actor.id
            } else {
                (currentFollowers + actor.id).distinct()
            }
            targetRef.update("followerIds", updatedFollowers).await()
            if (!alreadyFollowing) {
                pushNotificationOnline(targetUserId, "FOLLOW", actor, actor.id, "đã bắt đầu theo dõi bạn")
            }
            Result.success(!alreadyFollowing)
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Lỗi thao tác theo dõi"))
        }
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

            val myBlocked = ((myDoc.get("blockedIds") as? List<*>)?.mapNotNull { it?.toString() } ?: ArrayList()) + targetUserId
            val myFriends = ((myDoc.get("friendIds") as? List<*>)?.mapNotNull { it?.toString() } ?: ArrayList()) - targetUserId
            val targetFriends = ((targetDoc.get("friendIds") as? List<*>)?.mapNotNull { it?.toString() } ?: ArrayList()) - myUserId

            val myUpdates = HashMap<String, Any>()
            myUpdates["blockedIds"] = myBlocked.distinct()
            myUpdates["friendIds"] = myFriends

            myRef.update(myUpdates).await()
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
            val myBlocked = ((myDoc.get("blockedIds") as? List<*>)?.mapNotNull { it?.toString() } ?: ArrayList()) - targetUserId
            myRef.update("blockedIds", myBlocked).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Không thể bỏ chặn"))
        }
    }

    // ==================== THÔNG BÁO TẬP TRUNG ====================

    private suspend fun pushNotificationOnline(targetUserId: String, type: String, actor: UserAccount, targetId: String, previewText: String) {
        if (targetUserId.isBlank() || targetUserId == actor.id) return
        val firestore = db ?: return
        runCatching {
            val notifId = UUID.randomUUID().toString()
            val data = HashMap<String, Any>()
            data["type"] = type
            data["actorId"] = actor.id
            data["actorName"] = actor.displayName
            data["actorAvatar"] = actor.avatarUrl
            data["targetId"] = targetId
            data["previewText"] = previewText.take(120)
            data["isRead"] = false
            data["timestamp"] = System.currentTimeMillis()
            firestore.collection("users").document(targetUserId).collection("notifications").document(notifId).set(data).await()
        }
    }

    fun observeAppNotifications(myUserId: String): Flow<List<AppNotification>> = callbackFlow {
        val firestore = db
        if (firestore == null) {
            trySend(ArrayList())
            close()
            return@callbackFlow
        }
        val reg = firestore.collection("users").document(myUserId).collection("notifications")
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
                } ?: ArrayList()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun markNotificationReadOnline(myUserId: String, notifId: String) {
        runCatching {
            db?.collection("users")?.document(myUserId)?.collection("notifications")?.document(notifId)?.update("isRead", true)?.await()
        }
    }

    suspend fun markAllNotificationsReadOnline(myUserId: String) {
        val firestore = db ?: return
        runCatching {
            val snap = firestore.collection("users").document(myUserId).collection("notifications").whereEqualTo("isRead", false).get().await()
            if (!snap.isEmpty) {
                snap.documents.chunked(450).forEach { chunk ->
                    val batch = firestore.batch()
                    chunk.forEach { batch.update(it.reference, "isRead", true) }
                    batch.commit().await()
                }
            }
        }
    }

    // ==================== MẠNG XÃ HỘI ====================

    fun observeSocialPosts(): Flow<List<SocialPost>> = callbackFlow {
        val firestore = db
        if (firestore == null) {
            trySend(ArrayList())
            close()
            return@callbackFlow
        }
        val reg = firestore.collection("social_posts")
            .orderBy("timestamp", Query.Direction.DESCENDING)
            .limit(100)
            .addSnapshotListener { snap, _ ->
                val list = snap?.documents?.map { doc ->
                    val likes = (doc.get("likedBy") as? List<*>)?.mapNotNull { it?.toString() } ?: ArrayList()
                    SocialPost(
                        id = doc.id,
                        authorId = doc.getString("authorId") ?: "",
                        authorName = doc.getString("authorName") ?: "Thành viên",
                        authorAvatar = doc.getString("authorAvatar")?.takeIf { it.isNotBlank() } ?: "😀",
                        content = doc.getString("content") ?: "",
                        imageUrl = doc.getString("imageUrl") ?: "",
                        likedBy = likes,
                        boostedLikes = (doc.getLong("boostedLikes") ?: 0L).toInt(),
                        commentCount = (doc.getLong("commentCount") ?: 0L).toInt(),
                        shareCount = (doc.getLong("shareCount") ?: 0L).toInt(),
                        timestamp = doc.getLong("timestamp") ?: 0L
                    )
                } ?: ArrayList()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun createSocialPostReturningIdOnline(
        author: UserAccount,
        content: String,
        imageUrl: String = ""
    ): Result<String> {
        val firestore = db ?: return Result.failure(Exception("Chưa kết nối Cloud"))
        val cleanText = content.trim()
        if (cleanText.isEmpty() && imageUrl.isEmpty()) return Result.failure(Exception("Vui lòng nhập nội dung hoặc chọn ảnh để đăng"))

        return try {
            val postId = UUID.randomUUID().toString()
            val data = HashMap<String, Any>()
            data["authorId"] = author.id
            data["authorName"] = author.displayName
            data["authorAvatar"] = author.avatarUrl
            data["content"] = cleanText
            data["imageUrl"] = imageUrl
            data["likedBy"] = ArrayList<String>()
            data["boostedLikes"] = 0
            data["commentCount"] = 0
            data["shareCount"] = 0
            data["timestamp"] = System.currentTimeMillis()
            firestore.collection("social_posts").document(postId).set(data).await()
            Result.success(postId)
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Không thể đăng bài viết"))
        }
    }

    suspend fun createSocialPostOnline(author: UserAccount, content: String, imageUrl: String = ""): Result<Unit> {
        return createSocialPostReturningIdOnline(author, content, imageUrl).map { Unit }
    }

    suspend fun incrementPostShareCountOnline(post: SocialPost, sharer: UserAccount) {
        val firestore = db ?: return
        runCatching {
            firestore.collection("social_posts").document(post.id)
                .update("shareCount", FieldValue.increment(1L))
                .await()
            pushNotificationOnline(post.authorId, "SHARE", sharer, post.id, post.content.ifBlank { "bài viết có hình ảnh" })
        }
    }

    suspend fun toggleLikePostOnline(post: SocialPost, actor: UserAccount) {
        val firestore = db ?: return
        runCatching {
            val alreadyLiked = post.likedBy.contains(actor.id)
            val updatedLikes = if (alreadyLiked) post.likedBy - actor.id else post.likedBy + actor.id
            firestore.collection("social_posts").document(post.id).update("likedBy", updatedLikes).await()
            if (!alreadyLiked) {
                pushNotificationOnline(post.authorId, "LIKE", actor, post.id, post.content.ifBlank { "một hình ảnh" })
            }
        }
    }

    suspend fun shareSocialPostOnline(post: SocialPost, sharer: UserAccount): Result<Unit> {
        val firestore = db ?: return Result.failure(Exception("Chưa kết nối Cloud"))
        return try {
            val newPostId = UUID.randomUUID().toString()
            val sharedHeader = "🔁 Đã chia sẻ bài viết của ${post.authorName}"
            val fullContent = if (post.content.isNotBlank()) "$sharedHeader:\n\"${post.content}\"" else sharedHeader
            val data = HashMap<String, Any>()
            data["authorId"] = sharer.id
            data["authorName"] = sharer.displayName
            data["authorAvatar"] = sharer.avatarUrl
            data["content"] = fullContent
            data["imageUrl"] = post.imageUrl
            data["likedBy"] = ArrayList<String>()
            data["boostedLikes"] = 0
            data["commentCount"] = 0
            data["shareCount"] = 0
            data["timestamp"] = System.currentTimeMillis()
            firestore.collection("social_posts").document(newPostId).set(data).await()
            firestore.collection("social_posts").document(post.id).update("shareCount", FieldValue.increment(1L)).await()
            pushNotificationOnline(post.authorId, "SHARE", sharer, post.id, post.content.ifBlank { "bài viết có hình ảnh" })
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Không thể chia sẻ bài viết"))
        }
    }

    suspend fun deleteSocialPostOnline(postId: String) {
        runCatching { db?.collection("social_posts")?.document(postId)?.delete()?.await() }
    }

    fun observePostComments(postId: String): Flow<List<PostComment>> = callbackFlow {
        val firestore = db
        if (firestore == null) {
            trySend(ArrayList())
            close()
            return@callbackFlow
        }
        val reg = firestore.collection("social_posts").document(postId).collection("comments")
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
                } ?: ArrayList()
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
            val commentData = HashMap<String, Any>()
            commentData["authorId"] = author.id
            commentData["authorName"] = author.displayName
            commentData["authorAvatar"] = author.avatarUrl
            commentData["content"] = cleanText
            commentData["timestamp"] = System.currentTimeMillis()
            postRef.collection("comments").document(commentId).set(commentData).await()
            val snap = postRef.collection("comments").get().await()
            postRef.update("commentCount", snap.size()).await()
            pushNotificationOnline(post.authorId, "COMMENT", author, post.id, cleanText)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Lỗi gửi bình luận"))
        }
    }

    // ==================== HỆ THỐNG KẾT BẠN ====================

    fun observeFriendRequests(myUserId: String): Flow<List<FriendRequest>> = callbackFlow {
        val firestore = db
        if (firestore == null) {
            trySend(ArrayList())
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
                } ?: ArrayList()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun sendFriendRequestOnline(fromUser: UserAccount, toUserId: String): Result<Unit> {
        val firestore = db ?: return Result.failure(Exception("Chưa kết nối Cloud"))
        if (fromUser.id == toUserId) return Result.failure(Exception("Không thể tự kết bạn với chính mình"))

        return try {
            val targetDoc = firestore.collection("users").document(toUserId).get().await()
            val targetBlocked = (targetDoc.get("blockedIds") as? List<*>)?.mapNotNull { it?.toString() } ?: ArrayList()
            if (targetBlocked.contains(fromUser.id)) return Result.failure(Exception("Không thể gửi lời mời kết bạn cho người dùng này"))

            val reqId = "${fromUser.id}_$toUserId"
            val data = HashMap<String, Any>()
            data["fromUserId"] = fromUser.id
            data["fromUserName"] = fromUser.displayName
            data["fromUserAvatar"] = fromUser.avatarUrl
            data["toUserId"] = toUserId
            data["status"] = "PENDING"
            data["timestamp"] = System.currentTimeMillis()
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

            val myFriends = ((myDoc.get("friendIds") as? List<*>)?.mapNotNull { it?.toString() } ?: ArrayList()) + request.fromUserId
            val otherFriends = ((otherDoc.get("friendIds") as? List<*>)?.mapNotNull { it?.toString() } ?: ArrayList()) + myUser.id

            myRef.update("friendIds", myFriends.distinct()).await()
            otherRef.update("friendIds", otherFriends.distinct()).await()
            firestore.collection("friend_requests").document(request.id).delete().await()
            pushNotificationOnline(request.fromUserId, "FRIEND_ACCEPTED", myUser, myUser.id, "đã chấp nhận lời mời kết bạn của bạn")
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Lỗi chấp nhận kết bạn"))
        }
    }

    suspend fun cancelOrDeclineFriendRequestOnline(requestId: String) {
        runCatching { db?.collection("friend_requests")?.document(requestId)?.delete()?.await() }
    }

    suspend fun unfriendUserOnline(myUserId: String, targetUserId: String) {
        val firestore = db ?: return
        runCatching {
            val myRef = firestore.collection("users").document(myUserId)
            val targetRef = firestore.collection("users").document(targetUserId)
            val myDoc = myRef.get().await()
            val targetDoc = targetRef.get().await()
            val myFriends = ((myDoc.get("friendIds") as? List<*>)?.mapNotNull { it?.toString() } ?: ArrayList()) - targetUserId
            val targetFriends = ((targetDoc.get("friendIds") as? List<*>)?.mapNotNull { it?.toString() } ?: ArrayList()) - myUserId
            myRef.update("friendIds", myFriends).await()
            targetRef.update("friendIds", targetFriends).await()
        }
    }

    // ==================== NHÓM CHAT (GROUP CHAT) ====================

    fun observeMyGroups(myUserId: String): Flow<List<ChatGroup>> = callbackFlow {
        val firestore = db
        if (firestore == null) {
            trySend(ArrayList())
            close()
            return@callbackFlow
        }
        val reg = firestore.collection("group_chats")
            .whereArrayContains("memberIds", myUserId)
            .addSnapshotListener { snap, _ ->
                val list = snap?.documents?.map { doc ->
                    val members = (doc.get("memberIds") as? List<*>)?.mapNotNull { it?.toString() } ?: ArrayList()
                    ChatGroup(
                        id = doc.id,
                        name = doc.getString("name") ?: "Nhóm chat",
                        avatarEmoji = doc.getString("avatarEmoji")?.takeIf { it.isNotBlank() } ?: "👥",
                        creatorId = doc.getString("creatorId") ?: "",
                        memberIds = members,
                        lastMessage = doc.getString("lastMessage") ?: "",
                        lastTimestamp = doc.getLong("lastTimestamp") ?: 0L
                    )
                }?.sortedByDescending { it.lastTimestamp } ?: ArrayList()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun createGroupChatOnline(creator: UserAccount, groupName: String, emoji: String, selectedMemberIds: List<String>): Result<ChatGroup> {
        val firestore = db ?: return Result.failure(Exception("Chưa kết nối Cloud"))
        val cleanName = groupName.trim()
        if (cleanName.length < 2) return Result.failure(Exception("Tên nhóm tối thiểu 2 ký tự"))
        val allMembers = (selectedMemberIds + creator.id).distinct()
        if (allMembers.size < 2) return Result.failure(Exception("Vui lòng chọn ít nhất 1 thành viên vào nhóm"))

        return try {
            val groupId = UUID.randomUUID().toString()
            val now = System.currentTimeMillis()
            val cleanEmoji = emoji.trim().ifEmpty { "👥" }
            val welcomeMsg = "${creator.displayName} đã tạo nhóm \"$cleanName\""
            val data = HashMap<String, Any>()
            data["name"] = cleanName
            data["avatarEmoji"] = cleanEmoji
            data["creatorId"] = creator.id
            data["memberIds"] = allMembers
            data["lastMessage"] = welcomeMsg
            data["lastTimestamp"] = now
            firestore.collection("group_chats").document(groupId).set(data).await()
            Result.success(ChatGroup(id = groupId, name = cleanName, avatarEmoji = cleanEmoji, creatorId = creator.id, memberIds = allMembers, lastMessage = welcomeMsg, lastTimestamp = now))
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Không thể tạo nhóm chat"))
        }
    }

    fun observeGroupMessages(groupId: String): Flow<List<GroupMessage>> = callbackFlow {
        val firestore = db
        if (firestore == null) {
            trySend(ArrayList())
            close()
            return@callbackFlow
        }
        val reg = firestore.collection("group_chats").document(groupId).collection("messages")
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
                        reactions = ChatExtrasHelper.parseReactions(doc),
                        pollQuestion = doc.getString("pollQuestion") ?: "",
                        pollOptions = ChatExtrasHelper.parsePollOptions(doc),
                        timestamp = doc.getLong("timestamp") ?: 0L
                    )
                } ?: ArrayList()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun sendGroupMessageOnline(groupId: String, sender: UserAccount, content: String, imageUrl: String = ""): Result<Unit> {
        val firestore = db ?: return Result.failure(Exception("Chưa kết nối Cloud"))
        val cleanText = content.trim()
        if (cleanText.isEmpty() && imageUrl.isEmpty()) return Result.success(Unit)

        return try {
            val latestDoc = firestore.collection("users").document(sender.id).get().await()
            val isMuted = latestDoc.getBoolean("isChatBanned") ?: false
            if (isMuted && sender.role != UserRole.ADMIN) return Result.failure(Exception("Bạn đã bị Quản trị viên cấm chat!"))

            val now = System.currentTimeMillis()
            val msgId = UUID.randomUUID().toString()
            val data = HashMap<String, Any>()
            data["senderId"] = sender.id
            data["senderName"] = sender.displayName
            data["senderAvatar"] = sender.avatarUrl
            data["content"] = cleanText
            data["imageUrl"] = imageUrl
            data["reactions"] = HashMap<String, Any>()
            data["pollQuestion"] = ""
            data["pollOptions"] = ArrayList<Any>()
            data["timestamp"] = now
            val preview = cleanText.ifEmpty { "[Hình ảnh]" }
            val groupRef = firestore.collection("group_chats").document(groupId)
            groupRef.collection("messages").document(msgId).set(data).await()
            val groupUpdates = HashMap<String, Any>()
            groupUpdates["lastMessage"] = "${sender.displayName}: $preview"
            groupUpdates["lastTimestamp"] = now
            groupRef.update(groupUpdates).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Lỗi gửi tin nhắn nhóm"))
        }
    }

    suspend fun createGroupPollOnline(groupId: String, sender: UserAccount, question: String, options: List<String>): Result<Unit> {
        val firestore = db ?: return Result.failure(Exception("Chưa kết nối Cloud"))
        val cleanQuestion = question.trim()
        val serializedOpts = ChatExtrasHelper.buildPollOptionsPayload(options)
        if (cleanQuestion.isEmpty() || serializedOpts.size < 2) return Result.failure(Exception("Nhập câu hỏi và ít nhất 2 lựa chọn bình chọn"))

        return try {
            val latestDoc = firestore.collection("users").document(sender.id).get().await()
            val isMuted = latestDoc.getBoolean("isChatBanned") ?: false
            if (isMuted && sender.role != UserRole.ADMIN) return Result.failure(Exception("Bạn đã bị Quản trị viên cấm chat!"))

            val now = System.currentTimeMillis()
            val msgId = UUID.randomUUID().toString()
            val data = HashMap<String, Any>()
            data["senderId"] = sender.id
            data["senderName"] = sender.displayName
            data["senderAvatar"] = sender.avatarUrl
            data["content"] = ""
            data["imageUrl"] = ""
            data["reactions"] = HashMap<String, Any>()
            data["pollQuestion"] = cleanQuestion
            data["pollOptions"] = serializedOpts
            data["timestamp"] = now
            val groupRef = firestore.collection("group_chats").document(groupId)
            groupRef.collection("messages").document(msgId).set(data).await()
            val groupUpdates = HashMap<String, Any>()
            groupUpdates["lastMessage"] = "${sender.displayName} đã tạo bình chọn: $cleanQuestion"
            groupUpdates["lastTimestamp"] = now
            groupRef.update(groupUpdates).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Lỗi tạo bình chọn nhóm"))
        }
    }

    suspend fun toggleGroupReactionOnline(groupId: String, messageId: String, emoji: String, userId: String) {
        val docRef = db?.collection("group_chats")?.document(groupId)?.collection("messages")?.document(messageId)
        ChatExtrasHelper.toggleReaction(db, docRef, emoji, userId)
    }

    suspend fun voteGroupPollOnline(groupId: String, messageId: String, optionId: String, userId: String) {
        val docRef = db?.collection("group_chats")?.document(groupId)?.collection("messages")?.document(messageId)
        ChatExtrasHelper.votePoll(db, docRef, optionId, userId)
    }

    suspend fun leaveGroupChatOnline(group: ChatGroup, myUserId: String) {
        val firestore = db ?: return
        runCatching {
            val remaining = group.memberIds - myUserId
            val ref = firestore.collection("group_chats").document(group.id)
            if (remaining.isEmpty()) ref.delete().await() else ref.update("memberIds", remaining).await()
        }
    }

    // ==================== CHAT CHUNG & CHAT RIÊNG ====================

    fun observeGlobalChat(): Flow<List<ChatMessage>> = callbackFlow {
        val firestore = db
        if (firestore == null) {
            trySend(ArrayList())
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
                        reactions = ChatExtrasHelper.parseReactions(doc),
                        pollQuestion = doc.getString("pollQuestion") ?: "",
                        pollOptions = ChatExtrasHelper.parsePollOptions(doc),
                        timestamp = doc.getLong("timestamp") ?: 0L,
                        isPinned = doc.getBoolean("isPinned") ?: false
                    )
                } ?: ArrayList()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun sendChatMessageOnline(sender: UserAccount, content: String, imageUrl: String = ""): Result<Unit> {
        val firestore = db ?: return Result.failure(Exception("Chưa kết nối Cloud"))
        val cleanText = content.trim()
        if (cleanText.isEmpty() && imageUrl.isEmpty()) return Result.success(Unit)

        return try {
            val latestDoc = firestore.collection("users").document(sender.id).get().await()
            val isMuted = latestDoc.getBoolean("isChatBanned") ?: false
            if (isMuted && sender.role != UserRole.ADMIN) return Result.failure(Exception("Bạn đã bị Quản trị viên cấm chat!"))

            val msgId = UUID.randomUUID().toString()
            val data = HashMap<String, Any>()
            data["senderId"] = sender.id
            data["senderName"] = sender.displayName
            data["senderAvatar"] = sender.avatarUrl
            data["senderRole"] = sender.role.name
            data["content"] = cleanText
            data["imageUrl"] = imageUrl
            data["reactions"] = HashMap<String, Any>()
            data["pollQuestion"] = ""
            data["pollOptions"] = ArrayList<Any>()
            data["timestamp"] = System.currentTimeMillis()
            data["isPinned"] = false
            firestore.collection("global_chat").document(msgId).set(data).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Lỗi gửi tin nhắn"))
        }
    }

    suspend fun createGlobalPollOnline(sender: UserAccount, question: String, options: List<String>): Result<Unit> {
        val firestore = db ?: return Result.failure(Exception("Chưa kết nối Cloud"))
        if (sender.role != UserRole.ADMIN) return Result.failure(Exception("Ở Chat Chung chỉ Quản trị viên (Admin) mới được tạo bình chọn!"))
        val cleanQuestion = question.trim()
        val serializedOpts = ChatExtrasHelper.buildPollOptionsPayload(options)
        if (cleanQuestion.isEmpty() || serializedOpts.size < 2) return Result.failure(Exception("Nhập câu hỏi và ít nhất 2 lựa chọn bình chọn"))

        return try {
            val msgId = UUID.randomUUID().toString()
            val data = HashMap<String, Any>()
            data["senderId"] = sender.id
            data["senderName"] = sender.displayName
            data["senderAvatar"] = sender.avatarUrl
            data["senderRole"] = sender.role.name
            data["content"] = ""
            data["imageUrl"] = ""
            data["reactions"] = HashMap<String, Any>()
            data["pollQuestion"] = cleanQuestion
            data["pollOptions"] = serializedOpts
            data["timestamp"] = System.currentTimeMillis()
            data["isPinned"] = false
            firestore.collection("global_chat").document(msgId).set(data).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Lỗi tạo bình chọn"))
        }
    }

    suspend fun toggleGlobalReactionOnline(messageId: String, emoji: String, userId: String) {
        val docRef = db?.collection("global_chat")?.document(messageId)
        ChatExtrasHelper.toggleReaction(db, docRef, emoji, userId)
    }

    suspend fun voteGlobalPollOnline(messageId: String, optionId: String, userId: String) {
        val docRef = db?.collection("global_chat")?.document(messageId)
        ChatExtrasHelper.votePoll(db, docRef, optionId, userId)
    }

    suspend fun togglePinMessageOnline(messageId: String, currentPinned: Boolean) {
        runCatching { db?.collection("global_chat")?.document(messageId)?.update("isPinned", !currentPinned)?.await() }
    }

    suspend fun deleteChatMessageOnline(messageId: String) {
        runCatching { db?.collection("global_chat")?.document(messageId)?.delete()?.await() }
    }

    suspend fun clearAllChatMessagesOnline() {
        val firestore = db ?: return
        runCatching {
            val snap = firestore.collection("global_chat").get().await()
            snap.documents.chunked(450).forEach { chunk ->
                val batch = firestore.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
        }
    }

    fun buildPrivateRoomId(userIdA: String, userIdB: String): String = listOf(userIdA, userIdB).sorted().joinToString("_")

    fun observePrivateChat(roomId: String): Flow<List<PrivateMessage>> = callbackFlow {
        val firestore = db
        if (firestore == null) {
            trySend(ArrayList())
            close()
            return@callbackFlow
        }
        val reg = firestore.collection("private_chats").document(roomId).collection("messages")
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
                        reactions = ChatExtrasHelper.parseReactions(doc),
                        pollQuestion = doc.getString("pollQuestion") ?: "",
                        pollOptions = ChatExtrasHelper.parsePollOptions(doc),
                        timestamp = doc.getLong("timestamp") ?: 0L
                    )
                } ?: ArrayList()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeIncomingPrivateMessages(myUserId: String): Flow<List<PrivateMessage>> = callbackFlow {
        val firestore = db
        if (firestore == null) {
            trySend(ArrayList())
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
                        reactions = ChatExtrasHelper.parseReactions(doc),
                        pollQuestion = rawPoll,
                        pollOptions = ChatExtrasHelper.parsePollOptions(doc),
                        timestamp = doc.getLong("timestamp") ?: 0L
                    )
                }?.sortedBy { it.timestamp } ?: ArrayList()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun sendPrivateMessageOnline(sender: UserAccount, receiver: UserAccount, content: String, imageUrl: String = ""): Result<Unit> {
        val firestore = db ?: return Result.failure(Exception("Chưa kết nối Cloud"))
        val cleanText = content.trim()
        if (cleanText.isEmpty() && imageUrl.isEmpty()) return Result.success(Unit)

        return try {
            val senderDoc = firestore.collection("users").document(sender.id).get().await()
            val receiverDoc = firestore.collection("users").document(receiver.id).get().await()
            val isMuted = senderDoc.getBoolean("isChatBanned") ?: false
            if (isMuted && sender.role != UserRole.ADMIN) return Result.failure(Exception("Bạn đã bị Quản trị viên cấm chat!"))

            val senderBlocked = (senderDoc.get("blockedIds") as? List<*>)?.mapNotNull { it?.toString() } ?: ArrayList()
            val receiverBlocked = (receiverDoc.get("blockedIds") as? List<*>)?.mapNotNull { it?.toString() } ?: ArrayList()
            if (senderBlocked.contains(receiver.id)) return Result.failure(Exception("Bạn đã chặn người dùng này. Hãy bỏ chặn để nhắn tin riêng!"))
            if (receiverBlocked.contains(sender.id)) return Result.failure(Exception("Bạn đã bị người dùng này chặn nhắn tin riêng!"))

            val friends = (senderDoc.get("friendIds") as? List<*>)?.mapNotNull { it?.toString() } ?: ArrayList()
            if (!friends.contains(receiver.id)) {
                return Result.failure(Exception("Hai bạn cần kết bạn trước khi gửi tin nhắn riêng!"))
            }

            val roomId = buildPrivateRoomId(sender.id, receiver.id)
            val msgId = UUID.randomUUID().toString()
            val data = HashMap<String, Any>()
            data["senderId"] = sender.id
            data["senderName"] = sender.displayName
            data["receiverId"] = receiver.id
            data["content"] = cleanText
            data["imageUrl"] = imageUrl
            data["reactions"] = HashMap<String, Any>()
            data["pollQuestion"] = ""
            data["pollOptions"] = ArrayList<Any>()
            data["timestamp"] = System.currentTimeMillis()
            firestore.collection("private_chats").document(roomId).collection("messages").document(msgId).set(data).await()
            pushNotificationOnline(receiver.id, "MESSAGE", sender, sender.id, cleanText.ifEmpty { "📷 Đã gửi một hình ảnh" })
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Lỗi gửi tin nhắn riêng"))
        }
    }

    suspend fun createPrivatePollOnline(sender: UserAccount, receiver: UserAccount, question: String, options: List<String>): Result<Unit> {
        val firestore = db ?: return Result.failure(Exception("Chưa kết nối Cloud"))
        val cleanQuestion = question.trim()
        val serializedOpts = ChatExtrasHelper.buildPollOptionsPayload(options)
        if (cleanQuestion.isEmpty() || serializedOpts.size < 2) return Result.failure(Exception("Nhập câu hỏi và ít nhất 2 lựa chọn bình chọn"))

        return try {
            val senderDoc = firestore.collection("users").document(sender.id).get().await()
            val receiverDoc = firestore.collection("users").document(receiver.id).get().await()
            val isMuted = senderDoc.getBoolean("isChatBanned") ?: false
            if (isMuted && sender.role != UserRole.ADMIN) return Result.failure(Exception("Bạn đã bị Quản trị viên cấm chat!"))

            val senderBlocked = (senderDoc.get("blockedIds") as? List<*>)?.mapNotNull { it?.toString() } ?: ArrayList()
            val receiverBlocked = (receiverDoc.get("blockedIds") as? List<*>)?.mapNotNull { it?.toString() } ?: ArrayList()
            if (senderBlocked.contains(receiver.id) || receiverBlocked.contains(sender.id)) return Result.failure(Exception("Không thể gửi bình chọn do đang có trạng thái chặn!"))

            val friends = (senderDoc.get("friendIds") as? List<*>)?.mapNotNull { it?.toString() } ?: ArrayList()
            if (!friends.contains(receiver.id)) {
                return Result.failure(Exception("Hai bạn cần kết bạn trước khi gửi tin nhắn riêng!"))
            }

            val roomId = buildPrivateRoomId(sender.id, receiver.id)
            val msgId = UUID.randomUUID().toString()
            val data = HashMap<String, Any>()
            data["senderId"] = sender.id
            data["senderName"] = sender.displayName
            data["receiverId"] = receiver.id
            data["content"] = ""
            data["imageUrl"] = ""
            data["reactions"] = HashMap<String, Any>()
            data["pollQuestion"] = cleanQuestion
            data["pollOptions"] = serializedOpts
            data["timestamp"] = System.currentTimeMillis()
            firestore.collection("private_chats").document(roomId).collection("messages").document(msgId).set(data).await()
            pushNotificationOnline(receiver.id, "MESSAGE", sender, sender.id, "📊 Bình chọn: $cleanQuestion")
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Lỗi tạo bình chọn"))
        }
    }

    suspend fun togglePrivateReactionOnline(roomId: String, messageId: String, emoji: String, userId: String) {
        val docRef = db?.collection("private_chats")?.document(roomId)?.collection("messages")?.document(messageId)
        ChatExtrasHelper.toggleReaction(db, docRef, emoji, userId)
    }

    suspend fun votePrivatePollOnline(roomId: String, messageId: String, optionId: String, userId: String) {
        val docRef = db?.collection("private_chats")?.document(roomId)?.collection("messages")?.document(messageId)
        ChatExtrasHelper.votePoll(db, docRef, optionId, userId)
    }

    // ==================== QUẢN TRỊ ADMIN, BUFF & DUYỆT ĐƠN CTV ====================

    suspend fun adminBuffFollowersOnline(targetUserId: String, amount: Int, isSetExact: Boolean): Result<Unit> {
        val firestore = db ?: return Result.failure(Exception("Chưa kết nối Cloud"))
        if (amount < 0) return Result.failure(Exception("Số lượng không hợp lệ"))

        return try {
            val userRef = firestore.collection("users").document(targetUserId)
            val snap = userRef.get().await()
            val realCount = ((snap.get("followerIds") as? List<*>)?.size ?: 0)
            val currentBoost = (snap.getLong("boostedFollowers") ?: 0L).toInt()
            val newBoost = if (isSetExact) {
                (amount - realCount).coerceAtLeast(0)
            } else {
                (currentBoost + amount).coerceAtLeast(0)
            }
            userRef.update("boostedFollowers", newBoost).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Lỗi buff người theo dõi"))
        }
    }

    suspend fun adminBuffPostLikesOnline(postId: String, amount: Int, isSetExact: Boolean): Result<Unit> {
        val firestore = db ?: return Result.failure(Exception("Chưa kết nối Cloud"))
        if (amount < 0) return Result.failure(Exception("Số lượng không hợp lệ"))

        return try {
            val postRef = firestore.collection("social_posts").document(postId)
            val snap = postRef.get().await()
            val realLikes = ((snap.get("likedBy") as? List<*>)?.size ?: 0)
            val currentBoost = (snap.getLong("boostedLikes") ?: 0L).toInt()
            val newBoost = if (isSetExact) {
                (amount - realLikes).coerceAtLeast(0)
            } else {
                (currentBoost + amount).coerceAtLeast(0)
            }
            postRef.update("boostedLikes", newBoost).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Lỗi buff lượt thích"))
        }
    }

    suspend fun adminBuffPostSharesOnline(postId: String, amount: Int, isSetExact: Boolean): Result<Unit> {
        val firestore = db ?: return Result.failure(Exception("Chưa kết nối Cloud"))
        if (amount < 0) return Result.failure(Exception("Số lượng không hợp lệ"))

        return try {
            val postRef = firestore.collection("social_posts").document(postId)
            val snap = postRef.get().await()
            val currentShares = (snap.getLong("shareCount") ?: 0L).toInt()
            val newShares = if (isSetExact) amount else (currentShares + amount).coerceAtLeast(0)
            postRef.update("shareCount", newShares).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Lỗi buff lượt chia sẻ"))
        }
    }

    fun observeBuffRequests(): Flow<List<BuffRequest>> = callbackFlow {
        val firestore = db
        if (firestore == null) {
            trySend(ArrayList())
            close()
            return@callbackFlow
        }
        val reg = firestore.collection("buff_requests")
            .orderBy("timestamp", Query.Direction.DESCENDING)
            .limit(100)
            .addSnapshotListener { snap, _ ->
                val list = snap?.documents?.map { doc ->
                    BuffRequest(
                        id = doc.id,
                        requesterId = doc.getString("requesterId") ?: "",
                        requesterName = doc.getString("requesterName") ?: "Cộng tác viên",
                        requesterAvatar = doc.getString("requesterAvatar")?.takeIf { it.isNotBlank() } ?: "😀",
                        buffType = (doc.getLong("buffType") ?: 0L).toInt(),
                        isSetExact = doc.getBoolean("isSetExact") ?: false,
                        amount = (doc.getLong("amount") ?: 0L).toInt(),
                        targetId = doc.getString("targetId") ?: "",
                        targetLabel = doc.getString("targetLabel") ?: "",
                        status = doc.getString("status") ?: "PENDING",
                        timestamp = doc.getLong("timestamp") ?: 0L
                    )
                } ?: ArrayList()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun submitBuffRequestByCtvOnline(
        requester: UserAccount,
        buffType: Int,
        isSetExact: Boolean,
        amount: Int,
        targetId: String,
        targetLabel: String
    ): Result<Unit> {
        val firestore = db ?: return Result.failure(Exception("Chưa kết nối Cloud"))
        if (amount < 0) return Result.failure(Exception("Số lượng không hợp lệ"))
        if (targetId.isBlank()) return Result.failure(Exception("Chưa chọn đối tượng nhận buff"))

        return try {
            val reqId = UUID.randomUUID().toString()
            val data = HashMap<String, Any>()
            data["requesterId"] = requester.id
            data["requesterName"] = requester.displayName
            data["requesterAvatar"] = requester.avatarUrl
            data["buffType"] = buffType
            data["isSetExact"] = isSetExact
            data["amount"] = amount
            data["targetId"] = targetId
            data["targetLabel"] = targetLabel
            data["status"] = "PENDING"
            data["timestamp"] = System.currentTimeMillis()
            firestore.collection("buff_requests").document(reqId).set(data).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Không thể gửi yêu cầu buff"))
        }
    }

    suspend fun approveBuffRequestOnline(req: BuffRequest): Result<Unit> {
        val firestore = db ?: return Result.failure(Exception("Chưa kết nối Cloud"))
        return try {
            val buffRes = when (req.buffType) {
                0 -> adminBuffFollowersOnline(req.targetId, req.amount, req.isSetExact)
                1 -> adminBuffPostLikesOnline(req.targetId, req.amount, req.isSetExact)
                2 -> adminBuffPostSharesOnline(req.targetId, req.amount, req.isSetExact)
                3 -> FanpageRepository.buffPageFollowers(req.targetId, req.amount, req.isSetExact)
                4 -> FanpageRepository.buffPagePostLikes(req.targetId, req.amount, req.isSetExact)
                5 -> FanpageRepository.buffPagePostShares(req.targetId, req.amount, req.isSetExact)
                else -> adminBuffPostSharesOnline(req.targetId, req.amount, req.isSetExact)
            }
            buffRes.getOrThrow()
            firestore.collection("buff_requests").document(req.id)
                .update("status", "APPROVED")
                .await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Lỗi duyệt đơn buff"))
        }
    }

    suspend fun rejectBuffRequestOnline(requestId: String): Result<Unit> {
        val firestore = db ?: return Result.failure(Exception("Chưa kết nối Cloud"))
        return try {
            firestore.collection("buff_requests").document(requestId)
                .update("status", "REJECTED")
                .await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Lỗi từ chối đơn buff"))
        }
    }

    suspend fun toggleBanUserOnline(userId: String, currentBanned: Boolean) {
        runCatching { db?.collection("users")?.document(userId)?.update("isBanned", !currentBanned)?.await() }
    }

    suspend fun toggleChatMuteUserOnline(userId: String, currentMuted: Boolean) {
        runCatching { db?.collection("users")?.document(userId)?.update("isChatBanned", !currentMuted)?.await() }
    }

    suspend fun setUserRoleOnline(userId: String, newRole: UserRole) {
        runCatching { db?.collection("users")?.document(userId)?.update("role", newRole.name)?.await() }
    }

    suspend fun resetUserPasswordByAdminOnline(userId: String, newPassword: String): Result<Unit> {
        if (newPassword.length < 6) return Result.failure(Exception("Mật khẩu mới tối thiểu 6 ký tự"))
        return try {
            db?.collection("users")?.document(userId)?.update("passwordHash", hashPassword(newPassword))?.await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Lỗi đặt lại mật khẩu"))
        }
    }

    suspend fun deleteUserOnline(userId: String) {
        runCatching { db?.collection("users")?.document(userId)?.delete()?.await() }
    }

    suspend fun deleteGuestAccountComplete(userId: String) {
        if (userId.isBlank()) return
        val firestore = db ?: return
        runCatching { firestore.collection("users").document(userId).delete().await() }
        runCatching { firestore.collection("user_social_meta").document(userId).delete().await() }
        runCatching { firestore.collection("user_security").document(userId).delete().await() }
        runCatching { firestore.collection("user_wallets").document(userId).delete().await() }
        runCatching {
            val outgoing = firestore.collection("friend_requests").whereEqualTo("fromUserId", userId).get().await()
            outgoing.documents.forEach { it.reference.delete().await() }
        }
        runCatching {
            val incoming = firestore.collection("friend_requests").whereEqualTo("toUserId", userId).get().await()
            incoming.documents.forEach { it.reference.delete().await() }
        }
    }

    fun observeSystemAnnouncement(): Flow<String> = callbackFlow {
        val firestore = db
        if (firestore == null) {
            trySend("")
            close()
            return@callbackFlow
        }
        val reg = firestore.collection("system").document("config").addSnapshotListener { snap, _ ->
            trySend(snap?.getString("announcement") ?: "")
        }
        awaitClose { reg.remove() }
    }

    suspend fun updateSystemAnnouncementOnline(text: String) {
        val payload = HashMap<String, Any>()
        payload["announcement"] = text.trim()
        runCatching { db?.collection("system")?.document("config")?.set(payload, SetOptions.merge())?.await() }
    }

    fun observeMaintenanceState(): Flow<MaintenanceState> = callbackFlow {
        val firestore = db
        if (firestore == null) {
            trySend(MaintenanceState())
            close()
            return@callbackFlow
        }
        val reg = firestore.collection("system").document("config").addSnapshotListener { snap, _ ->
            val enabled = snap?.getBoolean("maintenanceEnabled") ?: false
            val msg = snap?.getString("maintenanceMessage")?.takeIf { it.isNotBlank() } ?: "Hệ thống đang bảo trì nâng cấp máy chủ. Vui lòng quay lại sau!"
            trySend(MaintenanceState(isEnabled = enabled, message = msg))
        }
        awaitClose { reg.remove() }
    }

    suspend fun updateMaintenanceStateOnline(enabled: Boolean, message: String) {
        val payload = HashMap<String, Any>()
        payload["maintenanceEnabled"] = enabled
        payload["maintenanceMessage"] = message.trim().ifEmpty { "Hệ thống đang bảo trì nâng cấp máy chủ. Vui lòng quay lại sau!" }
        runCatching { db?.collection("system")?.document("config")?.set(payload, SetOptions.merge())?.await() }
    }

    fun observeGuestLoginEnabled(): Flow<Boolean> = callbackFlow {
        val firestore = db
        if (firestore == null) {
            trySend(true)
            close()
            return@callbackFlow
        }
        val reg = firestore.collection("system").document("config").addSnapshotListener { snap, _ ->
            trySend(snap?.getBoolean("guestLoginEnabled") ?: true)
        }
        awaitClose { reg.remove() }
    }

    suspend fun updateGuestLoginEnabledOnline(enabled: Boolean) {
        val payload = HashMap<String, Any>()
        payload["guestLoginEnabled"] = enabled
        runCatching { db?.collection("system")?.document("config")?.set(payload, SetOptions.merge())?.await() }
    }

    suspend fun setGuestLoginEnabledOnline(enabled: Boolean) = updateGuestLoginEnabledOnline(enabled)

    fun observeAdminZaloPhone(): Flow<String> = callbackFlow {
        val firestore = db
        if (firestore == null) {
            trySend("")
            close()
            return@callbackFlow
        }
        val reg = firestore.collection("system").document("config").addSnapshotListener { snap, _ ->
            trySend(snap?.getString("adminZaloPhone") ?: "")
        }
        awaitClose { reg.remove() }
    }

    suspend fun getAdminZaloPhoneNow(): String = runCatching {
        db?.collection("system")?.document("config")?.get()?.await()?.getString("adminZaloPhone") ?: ""
    }.getOrDefault("")

    suspend fun updateAdminZaloPhoneOnline(phone: String) {
        val cleanPhone = phone.replace(" ", "").trim()
        val payload = HashMap<String, Any>()
        payload["adminZaloPhone"] = cleanPhone
        runCatching { db?.collection("system")?.document("config")?.set(payload, SetOptions.merge())?.await() }
    }

    fun openAdminZalo(ctx: Context, phone: String) {
        val clean = phone.replace(" ", "").trim()
        val url = if (clean.isNotEmpty()) "https://zalo.me/$clean" else "https://zalo.me"
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            ctx.startActivity(intent)
        }
    }

    suspend fun setAdminZaloPhoneOnline(phone: String) = updateAdminZaloPhoneOnline(phone)
    suspend fun setMaintenanceStateOnline(enabled: Boolean, message: String) = updateMaintenanceStateOnline(enabled, message)
    suspend fun setSystemAnnouncementOnline(text: String) = updateSystemAnnouncementOnline(text)
    suspend fun clearAllChatOnline() = clearAllChatMessagesOnline()
    suspend fun toggleUserChatBanOnline(userId: String, currentMuted: Boolean) = toggleChatMuteUserOnline(userId, currentMuted)
    suspend fun toggleUserRoleOnline(userId: String, newRole: UserRole) = setUserRoleOnline(userId, newRole)
    suspend fun toggleUserRoleOnline(user: UserAccount) = setUserRoleOnline(user.id, if (user.role == UserRole.ADMIN) UserRole.USER else UserRole.ADMIN)
    suspend fun toggleUserBanOnline(userId: String, currentBanned: Boolean) = toggleBanUserOnline(userId, currentBanned)
    suspend fun deleteUserRecordOnline(userId: String) = deleteUserOnline(userId)
    suspend fun adminSetUserPasswordOnline(userId: String, newPassword: String): Result<Unit> = resetUserPasswordByAdminOnline(userId, newPassword)
}
