package com.calendar.io.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.calendar.io.model.*
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.security.MessageDigest

data class MaintenanceState(
    val isEnabled: Boolean = false,
    val message: String = "Hệ thống đang bảo trì nâng cấp máy chủ. Vui lòng quay lại sau!"
)

class AppStorage(private val context: Context) {
    private val prefs = context.getSharedPreferences("lich_ngan_sach_v3_prefs", Context.MODE_PRIVATE)
    private val gson = Gson()

    val isFirebaseReady: Boolean
        get() = FirebaseConfig.ensureInitialized(context)

    private val auth: FirebaseAuth?
        get() = if (isFirebaseReady) FirebaseAuth.getInstance() else null

    private val db: FirebaseFirestore?
        get() = if (isFirebaseReady) FirebaseFirestore.getInstance() else null

    private fun hashPassword(raw: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun toSyntheticEmail(username: String): String {
        val clean = username.trim().lowercase().replace(Regex("[^a-z0-9._-]"), "")
        return if (clean.contains("@")) clean else "$clean@calendar.io"
    }

    private fun parseUserDoc(doc: DocumentSnapshot): UserAccount {
        val roleStr = doc.getString("role") ?: UserRole.USER.name
        val role = runCatching { UserRole.valueOf(roleStr) }.getOrDefault(UserRole.USER)
        val rawLinks = doc.get("socialLinks") as? List<*>
        val links = rawLinks?.mapNotNull { it?.toString()?.takeIf { s -> s.isNotBlank() } } ?: emptyList()

        return UserAccount(
            id = doc.id,
            username = doc.getString("username") ?: "",
            passwordHash = "",
            displayName = doc.getString("displayName") ?: "",
            avatarUrl = doc.getString("avatarUrl")?.takeIf { it.isNotBlank() } ?: "😀",
            gender = doc.getString("gender")?.takeIf { it.isNotBlank() } ?: "Chưa cập nhật",
            birthday = doc.getString("birthday") ?: "",
            socialLinks = links,
            role = role,
            isBanned = doc.getBoolean("isBanned") ?: false,
            isChatBanned = doc.getBoolean("isChatBanned") ?: false,
            createdAt = doc.getLong("createdAt") ?: 0L
        )
    }

    // --- ZALO ADMIN HELPER ---
    fun observeAdminZaloPhone(): Flow<String> = callbackFlow {
        val firestore = db
        if (firestore == null) {
            trySend("")
            close()
            return@callbackFlow
        }
        val listener = firestore.collection("system").document("config")
            .addSnapshotListener { snap, _ ->
                trySend(snap?.getString("adminZaloPhone") ?: "")
            }
        awaitClose { listener.remove() }
    }

    suspend fun setAdminZaloPhoneOnline(phone: String) {
        val cleanPhone = phone.trim().replace(" ", "")
        db?.collection("system")?.document("config")
            ?.set(hashMapOf("adminZaloPhone" to cleanPhone), SetOptions.merge())?.await()
    }

    suspend fun getAdminZaloPhoneNow(): String {
        return try {
            val snap = db?.collection("system")?.document("config")?.get()?.await()
            snap?.getString("adminZaloPhone")?.trim().orEmpty()
        } catch (_: Exception) {
            ""
        }
    }

    fun openAdminZalo(context: Context, phone: String) {
        val clean = phone.trim().filter { it.isDigit() }
        if (clean.isEmpty()) {
            Toast.makeText(context, "Admin chưa cập nhật số điện thoại Zalo!", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://zalo.me/$clean")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(context, "Không thể mở Zalo. SĐT Admin: $clean", Toast.LENGTH_LONG).show()
        }
    }

    // --- ONLINE AUTHENTICATION ---
    suspend fun registerOnline(username: String, password: String, displayName: String): Result<UserAccount> {
        val firebaseAuth = auth ?: return Result.failure(Exception("Chưa cấu hình máy chủ Firebase Online"))
        val firestore = db ?: return Result.failure(Exception("Chưa kết nối Firestore"))

        val cleanUser = username.trim()
        if (cleanUser.length < 3) return Result.failure(Exception("Tên đăng nhập tối thiểu 3 ký tự"))
        if (password.length < 6) return Result.failure(Exception("Mật khẩu Firebase yêu cầu tối thiểu 6 ký tự"))

        val isRootAdmin = cleanUser.equals("admin", ignoreCase = true)
        if (!isRootAdmin && isMaintenanceActiveNow()) {
            return Result.failure(Exception("Máy chủ đang bảo trì, tạm ngưng đăng ký mới!"))
        }

        return try {
            val email = toSyntheticEmail(cleanUser)
            val authRes = firebaseAuth.createUserWithEmailAndPassword(email, password).await()
            val uid = authRes.user?.uid ?: return Result.failure(Exception("Không lấy được UID"))

            val account = UserAccount(
                id = uid,
                username = cleanUser,
                passwordHash = hashPassword(password),
                displayName = displayName.trim().ifEmpty { cleanUser },
                avatarUrl = "😀",
                gender = "Chưa cập nhật",
                birthday = "",
                socialLinks = emptyList(),
                role = if (isRootAdmin) UserRole.ADMIN else UserRole.USER,
                isBanned = false,
                isChatBanned = false,
                createdAt = System.currentTimeMillis()
            )

            val userMap = hashMapOf(
                "id" to account.id,
                "username" to account.username,
                "displayName" to account.displayName,
                "avatarUrl" to account.avatarUrl,
                "gender" to account.gender,
                "birthday" to account.birthday,
                "socialLinks" to account.socialLinks,
                "role" to account.role.name,
                "isBanned" to account.isBanned,
                "isChatBanned" to account.isChatBanned,
                "createdAt" to account.createdAt
            )
            firestore.collection("users").document(uid).set(userMap).await()
            setCurrentSession(account)
            Result.success(account)
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Đăng ký thất bại"))
        }
    }

    suspend fun loginOnline(username: String, password: String): Result<UserAccount> {
        val firebaseAuth = auth ?: return Result.failure(Exception("Chưa cấu hình máy chủ Firebase Online"))
        val firestore = db ?: return Result.failure(Exception("Chưa kết nối Firestore"))

        val cleanUser = username.trim()
        if (cleanUser.isEmpty() || password.isEmpty()) {
            return Result.failure(Exception("Vui lòng nhập đầy đủ tài khoản & mật khẩu"))
        }

        return try {
            val email = toSyntheticEmail(cleanUser)
            var uid: String? = null

            try {
                val authRes = firebaseAuth.signInWithEmailAndPassword(email, password).await()
                uid = authRes.user?.uid
            } catch (authEx: Exception) {
                val querySnap = firestore.collection("users")
                    .whereEqualTo("username", cleanUser)
                    .limit(1)
                    .get()
                    .await()
                val doc = querySnap.documents.firstOrNull()
                val adminResetPass = doc?.getString("adminResetPassword")
                if (doc != null && !adminResetPass.isNullOrEmpty() && adminResetPass == password) {
                    uid = doc.id
                } else {
                    throw authEx
                }
            }

            val finalUid = uid ?: return Result.failure(Exception("Lỗi xác thực UID"))
            val snap = firestore.collection("users").document(finalUid).get().await()
            val account = if (snap.exists()) {
                val parsed = parseUserDoc(snap)
                if (cleanUser.equals("admin", ignoreCase = true)) parsed.copy(role = UserRole.ADMIN) else parsed
            } else {
                val fallback = UserAccount(
                    id = finalUid,
                    username = cleanUser,
                    passwordHash = "",
                    displayName = cleanUser,
                    role = if (cleanUser.equals("admin", ignoreCase = true)) UserRole.ADMIN else UserRole.USER
                )
                firestore.collection("users").document(finalUid).set(
                    hashMapOf(
                        "id" to fallback.id,
                        "username" to fallback.username,
                        "displayName" to fallback.displayName,
                        "avatarUrl" to fallback.avatarUrl,
                        "gender" to fallback.gender,
                        "birthday" to fallback.birthday,
                        "socialLinks" to fallback.socialLinks,
                        "role" to fallback.role.name,
                        "isBanned" to false,
                        "isChatBanned" to false,
                        "createdAt" to fallback.createdAt
                    )
                ).await()
                fallback
            }

            if (account.isBanned) {
                firebaseAuth.signOut()
                return Result.failure(Exception("Tài khoản của bạn đã bị Quản trị viên khóa!"))
            }

            if (account.role != UserRole.ADMIN && isMaintenanceActiveNow()) {
                val msg = getMaintenanceMessageNow()
                firebaseAuth.signOut()
                return Result.failure(Exception("Bảo trì máy chủ: $msg"))
            }

            val pendingPass = snap.getString("pendingNewPassword")
            if (!pendingPass.isNullOrEmpty() && firebaseAuth.currentUser != null) {
                try {
                    firebaseAuth.currentUser?.updatePassword(pendingPass)?.await()
                    firestore.collection("users").document(finalUid)
                        .update(mapOf("pendingNewPassword" to null, "adminResetPassword" to null))
                } catch (_: Exception) {
                }
            }

            setCurrentSession(account)
            Result.success(account)
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Sai tài khoản hoặc mật khẩu"))
        }
    }

    suspend fun loginAsGuestOnline(): Result<UserAccount> {
        val firebaseAuth = auth ?: return Result.failure(Exception("Chưa cấu hình máy chủ Firebase Online"))
        val firestore = db ?: return Result.failure(Exception("Chưa kết nối Firestore"))
        if (isMaintenanceActiveNow()) {
            val msg = getMaintenanceMessageNow()
            return Result.failure(Exception("Bảo trì máy chủ: $msg"))
        }
        return try {
            val res = firebaseAuth.signInAnonymously().await()
            val uid = res.user?.uid ?: "guest_${(1000..9999).random()}"
            val shortTag = uid.takeLast(4).uppercase()

            val snap = firestore.collection("users").document(uid).get().await()
            val guest = if (snap.exists()) {
                parseUserDoc(snap).copy(role = UserRole.GUEST)
            } else {
                val created = UserAccount(
                    id = uid,
                    username = "guest_$shortTag",
                    passwordHash = "",
                    displayName = "Khách #$shortTag",
                    avatarUrl = "🕵️",
                    role = UserRole.GUEST,
                    isBanned = false,
                    isChatBanned = false,
                    createdAt = System.currentTimeMillis()
                )
                firestore.collection("users").document(uid).set(
                    hashMapOf(
                        "id" to created.id,
                        "username" to created.username,
                        "displayName" to created.displayName,
                        "avatarUrl" to created.avatarUrl,
                        "gender" to created.gender,
                        "birthday" to created.birthday,
                        "socialLinks" to created.socialLinks,
                        "role" to UserRole.GUEST.name,
                        "isBanned" to false,
                        "isChatBanned" to false,
                        "createdAt" to created.createdAt
                    )
                ).await()
                created
            }

            if (guest.isBanned) {
                firebaseAuth.signOut()
                return Result.failure(Exception("Tài khoản Khách của bạn đã bị Quản trị viên khóa!"))
            }

            setCurrentSession(guest)
            Result.success(guest)
        } catch (e: Exception) {
            Result.failure(Exception("Không thể đăng nhập Guest: ${e.localizedMessage}"))
        }
    }

    fun logout() {
        auth?.signOut()
        setCurrentSession(null)
    }

    // --- PROFILE UPDATE ---
    suspend fun updateUserProfileOnline(
        user: UserAccount,
        displayName: String,
        avatarUrl: String,
        gender: String,
        birthday: String,
        socialLinks: List<String>
    ): Result<UserAccount> {
        val cleanName = displayName.trim()
        if (cleanName.length < 2) {
            return Result.failure(Exception("Tên hiển thị tối thiểu 2 ký tự"))
        }
        val cleanAvatar = avatarUrl.trim().ifEmpty { "😀" }
        val cleanGender = gender.trim().ifEmpty { "Chưa cập nhật" }
        val cleanBirthday = birthday.trim()
        val cleanLinks = socialLinks.map { it.trim() }.filter { it.isNotEmpty() }

        return try {
            db?.collection("users")?.document(user.id)?.set(
                hashMapOf(
                    "displayName" to cleanName,
                    "avatarUrl" to cleanAvatar,
                    "gender" to cleanGender,
                    "birthday" to cleanBirthday,
                    "socialLinks" to cleanLinks
                ),
                SetOptions.merge()
            )?.await()

            val updated = user.copy(
                displayName = cleanName,
                avatarUrl = cleanAvatar,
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

    suspend fun getUserProfileById(userId: String): UserAccount? {
        return try {
            val doc = db?.collection("users")?.document(userId)?.get()?.await()
            if (doc != null && doc.exists()) parseUserDoc(doc) else null
        } catch (_: Exception) {
            null
        }
    }

    suspend fun changePasswordOnline(currentPassword: String, newPassword: String): Result<Unit> {
        val firebaseUser = auth?.currentUser
            ?: return Result.failure(Exception("Không tìm thấy phiên đăng nhập"))
        val email = firebaseUser.email
            ?: return Result.failure(Exception("Tài khoản Guest không hỗ trợ đổi mật khẩu"))
        if (currentPassword.isEmpty()) {
            return Result.failure(Exception("Vui lòng nhập mật khẩu hiện tại"))
        }
        if (newPassword.length < 6) {
            return Result.failure(Exception("Mật khẩu mới yêu cầu tối thiểu 6 ký tự"))
        }
        return try {
            val credential = EmailAuthProvider.getCredential(email, currentPassword)
            firebaseUser.reauthenticate(credential).await()
            firebaseUser.updatePassword(newPassword).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(Exception("Mật khẩu hiện tại không đúng hoặc lỗi xác thực: ${e.localizedMessage}"))
        }
    }

    suspend fun adminSetUserPasswordOnline(userId: String, newPassword: String): Result<Unit> {
        if (newPassword.length < 6) {
            return Result.failure(Exception("Mật khẩu mới yêu cầu tối thiểu 6 ký tự"))
        }
        return try {
            val currentFirebaseUser = auth?.currentUser
            if (currentFirebaseUser != null && currentFirebaseUser.uid == userId) {
                try {
                    currentFirebaseUser.updatePassword(newPassword).await()
                    db?.collection("users")?.document(userId)?.update(
                        mapOf(
                            "adminResetPassword" to null,
                            "pendingNewPassword" to null
                        )
                    )?.await()
                    return Result.success(Unit)
                } catch (_: Exception) {
                }
            }

            db?.collection("users")?.document(userId)?.update(
                mapOf(
                    "adminResetPassword" to newPassword,
                    "pendingNewPassword" to newPassword
                )
            )?.await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Không thể cập nhật mật khẩu"))
        }
    }

    fun setCurrentSession(user: UserAccount?) {
        if (user == null) {
            prefs.edit().remove("current_session").apply()
        } else {
            prefs.edit().putString("current_session", gson.toJson(user)).apply()
        }
    }

    fun getCurrentSession(): UserAccount? {
        if (!isFirebaseReady) return null
        val json = prefs.getString("current_session", null) ?: return null
        return gson.fromJson(json, UserAccount::class.java)
    }

    fun observeCurrentUserDoc(userId: String): Flow<UserAccount?> = callbackFlow {
        val firestore = db
        if (firestore == null || userId.isEmpty()) {
            trySend(null)
            close()
            return@callbackFlow
        }
        val listener = firestore.collection("users").document(userId)
            .addSnapshotListener { doc, _ ->
                if (doc == null || !doc.exists()) {
                    trySend(null)
                } else {
                    trySend(parseUserDoc(doc))
                }
            }
        awaitClose { listener.remove() }
    }

    // --- REALTIME PUBLIC CHAT (CHAT CHUNG) ---
    fun observeGlobalChat(): Flow<List<ChatMessage>> = callbackFlow {
        val firestore = db
        if (firestore == null) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }

        val listener = firestore.collection("global_chat")
            .orderBy("timestamp", Query.Direction.ASCENDING)
            .limitToLast(150)
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) return@addSnapshotListener
                val list = snapshot.documents.mapNotNull { doc ->
                    val roleStr = doc.getString("senderRole") ?: UserRole.USER.name
                    val role = runCatching { UserRole.valueOf(roleStr) }.getOrDefault(UserRole.USER)
                    ChatMessage(
                        id = doc.id,
                        senderId = doc.getString("senderId") ?: "",
                        senderName = doc.getString("senderName") ?: "Ẩn danh",
                        senderAvatar = doc.getString("senderAvatar")?.takeIf { it.isNotBlank() } ?: "😀",
                        senderRole = role,
                        content = doc.getString("content") ?: "",
                        timestamp = doc.getLong("timestamp") ?: System.currentTimeMillis(),
                        isPinned = doc.getBoolean("isPinned") ?: false
                    )
                }
                trySend(list)
            }

        awaitClose { listener.remove() }
    }

    suspend fun sendChatMessageOnline(user: UserAccount, text: String): Result<Unit> {
        val firestore = db ?: return Result.failure(Exception("Chưa kết nối máy chủ"))
        val clean = text.trim()
        if (clean.isEmpty()) return Result.success(Unit)

        return try {
            if (user.role != UserRole.ADMIN) {
                val userSnap = firestore.collection("users").document(user.id).get().await()
                val isChatBanned = userSnap.getBoolean("isChatBanned") ?: false
                val isBanned = userSnap.getBoolean("isBanned") ?: false
                if (isBanned || isChatBanned) {
                    return Result.failure(Exception("Bạn đã bị Quản trị viên cấm chat!"))
                }
            }

            val payload = hashMapOf(
                "senderId" to user.id,
                "senderName" to user.displayName,
                "senderAvatar" to user.avatarUrl,
                "senderRole" to user.role.name,
                "content" to clean,
                "timestamp" to System.currentTimeMillis(),
                "isPinned" to false
            )
            firestore.collection("global_chat").add(payload).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Không thể gửi tin nhắn"))
        }
    }

    // --- REALTIME PRIVATE CHAT (CHAT RIÊNG 1-1) ---
    fun buildPrivateRoomId(userA: String, userB: String): String {
        return listOf(userA, userB).sorted().joinToString("_")
    }

    fun observePrivateChat(roomId: String): Flow<List<PrivateMessage>> = callbackFlow {
        val firestore = db
        if (firestore == null || roomId.isEmpty()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val listener = firestore.collection("private_chats")
            .document(roomId)
            .collection("messages")
            .orderBy("timestamp", Query.Direction.ASCENDING)
            .limitToLast(150)
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) return@addSnapshotListener
                val list = snapshot.documents.map { doc ->
                    PrivateMessage(
                        id = doc.id,
                        chatRoomId = roomId,
                        senderId = doc.getString("senderId") ?: "",
                        senderName = doc.getString("senderName") ?: "",
                        receiverId = doc.getString("receiverId") ?: "",
                        content = doc.getString("content") ?: "",
                        timestamp = doc.getLong("timestamp") ?: System.currentTimeMillis()
                    )
                }
                trySend(list)
            }
        awaitClose { listener.remove() }
    }

    suspend fun sendPrivateMessageOnline(
        sender: UserAccount,
        receiver: UserAccount,
        text: String
    ): Result<Unit> {
        val firestore = db ?: return Result.failure(Exception("Chưa kết nối máy chủ"))
        val clean = text.trim()
        if (clean.isEmpty()) return Result.success(Unit)

        return try {
            if (sender.role != UserRole.ADMIN) {
                val userSnap = firestore.collection("users").document(sender.id).get().await()
                val isChatBanned = userSnap.getBoolean("isChatBanned") ?: false
                val isBanned = userSnap.getBoolean("isBanned") ?: false
                if (isBanned || isChatBanned) {
                    return Result.failure(Exception("Bạn đã bị Quản trị viên cấm chat!"))
                }
            }

            val roomId = buildPrivateRoomId(sender.id, receiver.id)
            val now = System.currentTimeMillis()
            val roomMeta = hashMapOf(
                "participants" to listOf(sender.id, receiver.id),
                "lastMessage" to clean,
                "updatedAt" to now
            )
            firestore.collection("private_chats").document(roomId)
                .set(roomMeta, SetOptions.merge()).await()

            val msgPayload = hashMapOf(
                "senderId" to sender.id,
                "senderName" to sender.displayName,
                "receiverId" to receiver.id,
                "content" to clean,
                "timestamp" to now
            )
            firestore.collection("private_chats").document(roomId)
                .collection("messages").add(msgPayload).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Không thể gửi tin nhắn riêng"))
        }
    }

    suspend fun togglePinMessageOnline(messageId: String, currentPinned: Boolean) {
        db?.collection("global_chat")?.document(messageId)
            ?.update("isPinned", !currentPinned)?.await()
    }

    suspend fun deleteChatMessageOnline(messageId: String) {
        db?.collection("global_chat")?.document(messageId)?.delete()?.await()
    }

    suspend fun clearAllChatOnline() {
        val firestore = db ?: return
        val snap = firestore.collection("global_chat").get().await()
        val batch = firestore.batch()
        snap.documents.forEach { batch.delete(it.reference) }
        batch.commit().await()
    }

    // --- ADMIN REALTIME DASHBOARD & SERVER MAINTENANCE ---
    fun observeAllUsers(): Flow<List<UserAccount>> = callbackFlow {
        val firestore = db
        if (firestore == null) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val listener = firestore.collection("users")
            .addSnapshotListener { snapshot, _ ->
                if (snapshot == null) return@addSnapshotListener
                val users = snapshot.documents.map { parseUserDoc(it) }
                    .sortedWith(
                        compareBy<UserAccount> {
                            when (it.role) {
                                UserRole.ADMIN -> 0
                                UserRole.USER -> 1
                                UserRole.GUEST -> 2
                            }
                        }.thenByDescending { it.createdAt }
                    )
                trySend(users)
            }
        awaitClose { listener.remove() }
    }

    suspend fun toggleUserChatBanOnline(userId: String, currentChatBanned: Boolean) {
        db?.collection("users")?.document(userId)
            ?.set(hashMapOf("isChatBanned" to !currentChatBanned), SetOptions.merge())?.await()
    }

    suspend fun toggleUserBanOnline(userId: String, currentBanned: Boolean) {
        db?.collection("users")?.document(userId)
            ?.set(hashMapOf("isBanned" to !currentBanned), SetOptions.merge())?.await()
    }

    suspend fun toggleUserRoleOnline(userId: String, currentRole: UserRole) {
        val next = if (currentRole == UserRole.ADMIN) UserRole.USER.name else UserRole.ADMIN.name
        db?.collection("users")?.document(userId)?.update("role", next)?.await()
    }

    suspend fun deleteUserRecordOnline(userId: String) {
        db?.collection("users")?.document(userId)?.delete()?.await()
    }

    fun observeSystemAnnouncement(): Flow<String> = callbackFlow {
        val firestore = db
        if (firestore == null) {
            trySend("")
            close()
            return@callbackFlow
        }
        val listener = firestore.collection("system").document("config")
            .addSnapshotListener { snap, _ ->
                trySend(snap?.getString("announcement") ?: "")
            }
        awaitClose { listener.remove() }
    }

    suspend fun setSystemAnnouncementOnline(text: String) {
        db?.collection("system")?.document("config")
            ?.set(hashMapOf("announcement" to text.trim()), SetOptions.merge())?.await()
    }

    fun observeMaintenanceState(): Flow<MaintenanceState> = callbackFlow {
        val firestore = db
        if (firestore == null) {
            trySend(MaintenanceState())
            close()
            return@callbackFlow
        }
        val listener = firestore.collection("system").document("config")
            .addSnapshotListener { snap, _ ->
                val enabled = snap?.getBoolean("maintenanceEnabled") ?: false
                val msg = snap?.getString("maintenanceMessage")
                    ?.takeIf { it.isNotBlank() }
                    ?: "Hệ thống đang bảo trì nâng cấp máy chủ. Vui lòng quay lại sau!"
                trySend(MaintenanceState(isEnabled = enabled, message = msg))
            }
        awaitClose { listener.remove() }
    }

    suspend fun setMaintenanceStateOnline(enabled: Boolean, message: String) {
        val cleanMsg = message.trim().ifEmpty {
            "Hệ thống đang bảo trì nâng cấp máy chủ. Vui lòng quay lại sau!"
        }
        db?.collection("system")?.document("config")
            ?.set(
                hashMapOf(
                    "maintenanceEnabled" to enabled,
                    "maintenanceMessage" to cleanMsg
                ),
                SetOptions.merge()
            )?.await()
    }

    private suspend fun isMaintenanceActiveNow(): Boolean {
        return try {
            val snap = db?.collection("system")?.document("config")?.get()?.await()
            snap?.getBoolean("maintenanceEnabled") ?: false
        } catch (_: Exception) {
            false
        }
    }

    private suspend fun getMaintenanceMessageNow(): String {
        return try {
            val snap = db?.collection("system")?.document("config")?.get()?.await()
            snap?.getString("maintenanceMessage")?.takeIf { it.isNotBlank() }
                ?: "Hệ thống đang bảo trì nâng cấp máy chủ. Vui lòng quay lại sau!"
        } catch (_: Exception) {
            "Hệ thống đang bảo trì nâng cấp máy chủ. Vui lòng quay lại sau!"
        }
    }

    // --- USER SCOPED DATA ---
    private fun scopedKey(userId: String, base: String) = "${userId}_$base"

    fun getEvents(userId: String): List<CalendarEvent> {
        val json = prefs.getString(scopedKey(userId, "events"), null) ?: return emptyList()
        val type = object : TypeToken<List<CalendarEvent>>() {}.type
        return gson.fromJson(json, type) ?: emptyList()
    }

    fun saveEvents(userId: String, events: List<CalendarEvent>) {
        prefs.edit().putString(scopedKey(userId, "events"), gson.toJson(events)).apply()
        db?.collection("users")?.document(userId)?.collection("meta")?.document("events")
            ?.set(hashMapOf("json" to gson.toJson(events)))
    }

    fun getTransactions(userId: String): List<BudgetTransaction> {
        val json = prefs.getString(scopedKey(userId, "transactions"), null) ?: return emptyList()
        val type = object : TypeToken<List<BudgetTransaction>>() {}.type
        return gson.fromJson(json, type) ?: emptyList()
    }

    fun saveTransactions(userId: String, list: List<BudgetTransaction>) {
        prefs.edit().putString(scopedKey(userId, "transactions"), gson.toJson(list)).apply()
        db?.collection("users")?.document(userId)?.collection("meta")?.document("transactions")
            ?.set(hashMapOf("json" to gson.toJson(list)))
    }

    fun getMonthlyBudgetLimit(userId: String): Long {
        return prefs.getLong(scopedKey(userId, "budget_limit"), 10_000_000L)
    }

    fun setMonthlyBudgetLimit(userId: String, limit: Long) {
        prefs.edit().putLong(scopedKey(userId, "budget_limit"), limit).apply()
    }

    fun getAlarms(userId: String): List<AlarmItem> {
        val json = prefs.getString(scopedKey(userId, "alarms"), null) ?: return emptyList()
        val type = object : TypeToken<List<AlarmItem>>() {}.type
        return gson.fromJson(json, type) ?: emptyList()
    }

    fun saveAlarms(userId: String, list: List<AlarmItem>) {
        prefs.edit().putString(scopedKey(userId, "alarms"), gson.toJson(list)).apply()
    }
}
