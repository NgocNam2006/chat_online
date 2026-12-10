package com.calendar.io.data

import com.calendar.io.model.UserAccount
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.text.NumberFormat
import java.util.Locale

data class UserWallet(
    val userId: String = "",
    val balanceVnd: Long = 0L,
    val debtVnd: Long = 0L,
    val debtDueAt: Long = 0L,
    val badDebtFlag: Boolean = false,
    val updatedAt: Long = 0L
) {
    /**
     * Quá hạn trả góp hơn 1 ngày (24h) tính từ kỳ hạn [debtDueAt] => bị đánh dấu Nợ xấu
     * và tạm thời hạn chế các tính năng liên quan đến tiền cho tới khi thanh toán đủ nợ.
     */
    fun isOverdueBadDebt(now: Long = System.currentTimeMillis()): Boolean {
        if (debtVnd <= 0L) return false
        if (badDebtFlag) return true
        return debtDueAt > 0L && now > (debtDueAt + 86_400_000L)
    }

    fun overdueDays(now: Long = System.currentTimeMillis()): Long {
        if (debtVnd <= 0L || debtDueAt <= 0L || now <= debtDueAt) return 0L
        return ((now - debtDueAt) / 86_400_000L).coerceAtLeast(1L)
    }

    fun isMoneyRestricted(now: Long = System.currentTimeMillis()): Boolean = isOverdueBadDebt(now)
}

data class WalletTransaction(
    val id: String = "",
    val userId: String = "",
    val type: String = "DEBIT", // CREDIT | DEBIT | DEBT_ADD | DEBT_REPAY
    val amountVnd: Long = 0L,
    val balanceAfterVnd: Long = 0L,
    val debtAfterVnd: Long = 0L,
    val title: String = "",
    val note: String = "",
    val actorName: String = "",
    val timestamp: Long = System.currentTimeMillis()
)

data class WalletOrderItem(
    val id: String = "",
    val userId: String = "",
    val userName: String = "",
    val orderType: String = "", // VERIFY_USER | VERIFY_PAGE | BUFF_USER | BUFF_PAGE | PAGE_AD
    val targetId: String = "",
    val targetName: String = "",
    val serviceDetail: String = "",
    val quantity: Int = 1,
    val amountVnd: Long = 0L,
    val paymentMode: String = "BALANCE", // BALANCE | INSTALLMENT
    val status: String = "COMPLETED", // PENDING | COMPLETED | PAID
    val timestamp: Long = System.currentTimeMillis()
)

object WalletRepository {
    const val PRICE_VERIFY_USER_VND = 100_000L
    const val PRICE_VERIFY_PAGE_VND = 150_000L
    const val PRICE_PER_FOLLOW_VND = 200L
    const val PRICE_PER_LIKE_VND = 100L
    const val PRICE_PER_SHARE_VND = 150L

    private val db: FirebaseFirestore by lazy { FirebaseFirestore.getInstance() }

    fun formatVnd(amount: Long): String {
        val nf = NumberFormat.getInstance(Locale("vi", "VN"))
        return "${nf.format(amount)}đ"
    }

    fun observeWallet(userId: String): Flow<UserWallet> = callbackFlow {
        if (userId.isBlank()) {
            trySend(UserWallet())
            close()
            return@callbackFlow
        }
        val reg = db.collection("user_wallets").document(userId)
            .addSnapshotListener { doc, _ ->
                if (doc != null && doc.exists()) {
                    trySend(
                        UserWallet(
                            userId = doc.id,
                            balanceVnd = doc.getLong("balanceVnd") ?: 0L,
                            debtVnd = doc.getLong("debtVnd") ?: 0L,
                            debtDueAt = doc.getLong("debtDueAt") ?: 0L,
                            badDebtFlag = doc.getBoolean("badDebtFlag") ?: false,
                            updatedAt = doc.getLong("updatedAt") ?: 0L
                        )
                    )
                } else {
                    trySend(UserWallet(userId = userId))
                }
            }
        awaitClose { reg.remove() }
    }

    fun observeAllWallets(): Flow<Map<String, UserWallet>> = callbackFlow {
        val reg = db.collection("user_wallets")
            .limit(300)
            .addSnapshotListener { snap, error ->
                if (error != null || snap == null) {
                    trySend(emptyMap())
                    return@addSnapshotListener
                }
                val map = HashMap<String, UserWallet>()
                snap.documents.forEach { doc ->
                    map[doc.id] = UserWallet(
                        userId = doc.id,
                        balanceVnd = doc.getLong("balanceVnd") ?: 0L,
                        debtVnd = doc.getLong("debtVnd") ?: 0L,
                        debtDueAt = doc.getLong("debtDueAt") ?: 0L,
                        badDebtFlag = doc.getBoolean("badDebtFlag") ?: false,
                        updatedAt = doc.getLong("updatedAt") ?: 0L
                    )
                }
                trySend(map)
            }
        awaitClose { reg.remove() }
    }

    suspend fun getWalletOnce(userId: String): UserWallet {
        if (userId.isBlank()) return UserWallet()
        return runCatching {
            val doc = db.collection("user_wallets").document(userId).get().await()
            if (!doc.exists()) return@runCatching UserWallet(userId = userId)
            UserWallet(
                userId = doc.id,
                balanceVnd = doc.getLong("balanceVnd") ?: 0L,
                debtVnd = doc.getLong("debtVnd") ?: 0L,
                debtDueAt = doc.getLong("debtDueAt") ?: 0L,
                badDebtFlag = doc.getBoolean("badDebtFlag") ?: false,
                updatedAt = doc.getLong("updatedAt") ?: 0L
            )
        }.getOrDefault(UserWallet(userId = userId))
    }

    fun observeTransactions(userId: String): Flow<List<WalletTransaction>> = callbackFlow {
        if (userId.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val reg = db.collection("wallet_transactions")
            .whereEqualTo("userId", userId)
            .limit(150)
            .addSnapshotListener { snap, error ->
                if (error != null || snap == null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap.documents.map { doc ->
                    WalletTransaction(
                        id = doc.id,
                        userId = doc.getString("userId").orEmpty(),
                        type = doc.getString("type") ?: "DEBIT",
                        amountVnd = doc.getLong("amountVnd") ?: 0L,
                        balanceAfterVnd = doc.getLong("balanceAfterVnd") ?: 0L,
                        debtAfterVnd = doc.getLong("debtAfterVnd") ?: 0L,
                        title = doc.getString("title").orEmpty(),
                        note = doc.getString("note").orEmpty(),
                        actorName = doc.getString("actorName").orEmpty(),
                        timestamp = doc.getLong("timestamp") ?: 0L
                    )
                }.sortedByDescending { it.timestamp }
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeOrders(userId: String): Flow<List<WalletOrderItem>> = callbackFlow {
        if (userId.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val reg = db.collection("wallet_orders")
            .whereEqualTo("userId", userId)
            .limit(120)
            .addSnapshotListener { snap, error ->
                if (error != null || snap == null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap.documents.map { doc ->
                    WalletOrderItem(
                        id = doc.id,
                        userId = doc.getString("userId").orEmpty(),
                        userName = doc.getString("userName").orEmpty(),
                        orderType = doc.getString("orderType").orEmpty(),
                        targetId = doc.getString("targetId").orEmpty(),
                        targetName = doc.getString("targetName").orEmpty(),
                        serviceDetail = doc.getString("serviceDetail").orEmpty(),
                        quantity = (doc.getLong("quantity") ?: 1L).toInt(),
                        amountVnd = doc.getLong("amountVnd") ?: 0L,
                        paymentMode = doc.getString("paymentMode") ?: "BALANCE",
                        status = doc.getString("status") ?: "COMPLETED",
                        timestamp = doc.getLong("timestamp") ?: 0L
                    )
                }.sortedByDescending { it.timestamp }
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    private suspend fun writeWallet(wallet: UserWallet) {
        val now = System.currentTimeMillis()
        val isBad = wallet.isOverdueBadDebt(now)
        db.collection("user_wallets").document(wallet.userId)
            .set(
                mapOf(
                    "userId" to wallet.userId,
                    "balanceVnd" to wallet.balanceVnd.coerceAtLeast(0L),
                    "debtVnd" to wallet.debtVnd.coerceAtLeast(0L),
                    "debtDueAt" to if (wallet.debtVnd > 0L) wallet.debtDueAt else 0L,
                    "badDebtFlag" to if (wallet.debtVnd > 0L) isBad else false,
                    "updatedAt" to now
                ),
                SetOptions.merge()
            ).await()
    }

    private suspend fun recordTransaction(
        userId: String,
        type: String,
        amountVnd: Long,
        balanceAfterVnd: Long,
        debtAfterVnd: Long,
        title: String,
        note: String,
        actorName: String
    ) {
        val ref = db.collection("wallet_transactions").document()
        ref.set(
            mapOf(
                "id" to ref.id,
                "userId" to userId,
                "type" to type,
                "amountVnd" to amountVnd,
                "balanceAfterVnd" to balanceAfterVnd,
                "debtAfterVnd" to debtAfterVnd,
                "title" to title,
                "note" to note,
                "actorName" to actorName,
                "timestamp" to System.currentTimeMillis()
            )
        ).await()
    }

    private suspend fun recordOrder(
        userId: String,
        userName: String,
        orderType: String,
        targetId: String,
        targetName: String,
        serviceDetail: String,
        quantity: Int,
        amountVnd: Long,
        paymentMode: String,
        status: String
    ) {
        val ref = db.collection("wallet_orders").document()
        ref.set(
            mapOf(
                "id" to ref.id,
                "userId" to userId,
                "userName" to userName,
                "orderType" to orderType,
                "targetId" to targetId,
                "targetName" to targetName,
                "serviceDetail" to serviceDetail,
                "quantity" to quantity,
                "amountVnd" to amountVnd,
                "paymentMode" to paymentMode,
                "status" to status,
                "timestamp" to System.currentTimeMillis()
            )
        ).await()
    }

    private suspend fun sendWalletNotification(userId: String, message: String) {
        if (userId.isBlank()) return
        runCatching {
            val nRef = db.collection("users").document(userId).collection("notifications").document()
            nRef.set(
                mapOf(
                    "id" to nRef.id,
                    "type" to "SYSTEM",
                    "fromUserId" to "wallet_system",
                    "fromUserName" to "Ví & Thanh toán",
                    "fromUserAvatar" to "💳",
                    "message" to message,
                    "targetId" to userId,
                    "isRead" to false,
                    "timestamp" to System.currentTimeMillis()
                )
            ).await()
        }
    }

    /**
     * Admin cộng (+) hoặc trừ (-) tiền trong ví người dùng (VD: nạp tiền qua Zalo Admin).
     */
    suspend fun adminAdjustBalance(
        targetUserId: String,
        deltaVnd: Long,
        note: String,
        adminName: String
    ): Result<UserWallet> = runCatching {
        require(targetUserId.isNotBlank()) { "Thiếu tài khoản mục tiêu" }
        require(deltaVnd != 0L) { "Số tiền điều chỉnh phải khác 0" }
        val cur = getWalletOnce(targetUserId)
        val newBalance = (cur.balanceVnd + deltaVnd).coerceAtLeast(0L)
        val updated = cur.copy(balanceVnd = newBalance, updatedAt = System.currentTimeMillis())
        writeWallet(updated)
        val isCredit = deltaVnd > 0L
        val absAmt = kotlin.math.abs(deltaVnd)
        val cleanNote = note.trim().ifBlank { if (isCredit) "Nạp tiền qua Zalo Admin" else "Admin điều chỉnh số dư" }
        recordTransaction(
            userId = targetUserId,
            type = if (isCredit) "CREDIT" else "DEBIT",
            amountVnd = absAmt,
            balanceAfterVnd = newBalance,
            debtAfterVnd = cur.debtVnd,
            title = if (isCredit) "Cộng tiền vào ví" else "Trừ tiền từ ví",
            note = cleanNote,
            actorName = adminName
        )
        sendWalletNotification(
            userId = targetUserId,
            message = if (isCredit) {
                "Ví của bạn vừa được cộng +${formatVnd(absAmt)} ($cleanNote). Số dư mới: ${formatVnd(newBalance)}."
            } else {
                "Ví của bạn vừa bị trừ -${formatVnd(absAmt)} ($cleanNote). Số dư mới: ${formatVnd(newBalance)}."
            }
        )
        updated
    }

    /**
     * Admin xóa nợ (xác nhận đã thanh toán ngoài qua Zalo) và gỡ trạng thái nợ xấu.
     */
    suspend fun adminClearUserDebt(
        targetUserId: String,
        adminName: String,
        note: String = "Admin xác nhận đã tất toán nợ trả góp"
    ): Result<UserWallet> = runCatching {
        val cur = getWalletOnce(targetUserId)
        require(cur.debtVnd > 0L) { "Tài khoản này không có dư nợ" }
        val cleared = cur.debtVnd
        val updated = cur.copy(
            debtVnd = 0L,
            debtDueAt = 0L,
            badDebtFlag = false,
            updatedAt = System.currentTimeMillis()
        )
        writeWallet(updated)
        recordTransaction(
            userId = targetUserId,
            type = "DEBT_REPAY",
            amountVnd = cleared,
            balanceAfterVnd = cur.balanceVnd,
            debtAfterVnd = 0L,
            title = "Tất toán nợ trả góp",
            note = note,
            actorName = adminName
        )
        sendWalletNotification(
            userId = targetUserId,
            message = "Khoản nợ ${formatVnd(cleared)} của bạn đã được tất toán. Mọi tính năng thanh toán đã được mở khóa!"
        )
        updated
    }

    /**
     * Người dùng dùng số dư ví để thanh toán nợ trả góp (trả một phần hoặc trả đủ).
     * Khi thanh toán đủ (debtVnd == 0), tự động gỡ hạn chế & nợ xấu ngay lập tức.
     */
    suspend fun repayDebtFromBalance(
        userId: String,
        amountVnd: Long,
        userName: String
    ): Result<UserWallet> = runCatching {
        val cur = getWalletOnce(userId)
        require(cur.debtVnd > 0L) { "Bạn hiện không có khoản nợ nào cần thanh toán" }
        require(amountVnd > 0L) { "Số tiền thanh toán không hợp lệ" }
        val payAmt = minOf(amountVnd, cur.debtVnd)
        require(cur.balanceVnd >= payAmt) {
            "Số dư hiện tại (${formatVnd(cur.balanceVnd)}) không đủ để trả ${formatVnd(payAmt)}. Hãy liên hệ Zalo Admin để nạp thêm!"
        }
        val newBalance = cur.balanceVnd - payAmt
        val newDebt = (cur.debtVnd - payAmt).coerceAtLeast(0L)
        val updated = cur.copy(
            balanceVnd = newBalance,
            debtVnd = newDebt,
            debtDueAt = if (newDebt == 0L) 0L else cur.debtDueAt,
            badDebtFlag = if (newDebt == 0L) false else cur.isOverdueBadDebt(),
            updatedAt = System.currentTimeMillis()
        )
        writeWallet(updated)
        recordTransaction(
            userId = userId,
            type = "DEBT_REPAY",
            amountVnd = payAmt,
            balanceAfterVnd = newBalance,
            debtAfterVnd = newDebt,
            title = if (newDebt == 0L) "Thanh toán hết nợ trả góp" else "Thanh toán một phần nợ trả góp",
            note = if (newDebt == 0L) "Đã tất toán toàn bộ nợ • Mở khóa tính năng thanh toán" else "Còn nợ lại: ${formatVnd(newDebt)}",
            actorName = userName
        )
        updated
    }

    /**
     * Thanh toán hoặc ghi nợ trả góp khi tạo chiến dịch Quảng cáo Trang.
     */
    suspend fun chargePageAdCampaign(
        user: UserAccount,
        page: FanpageItem,
        totalCostVnd: Long,
        useInstallment: Boolean,
        installmentTermDays: Int
    ): Result<UserWallet> = runCatching {
        require(totalCostVnd > 0L) { "Chi phí quảng cáo không hợp lệ" }
        val cur = getWalletOnce(user.id)
        val now = System.currentTimeMillis()
        if (cur.isMoneyRestricted(now)) {
            // Đảm bảo lưu badDebtFlag = true lên Firestore để Admin & CTV thấy rõ
            writeWallet(cur.copy(badDebtFlag = true))
            error("Tài khoản đang bị hạn chế tạm thời các tính năng liên quan đến tiền do trễ hạn trả góp quá 1 ngày. Vui lòng thanh toán đủ số nợ ${formatVnd(cur.debtVnd)}!")
        }

        if (!useInstallment) {
            require(cur.balanceVnd >= totalCostVnd) {
                "Số dư ví (${formatVnd(cur.balanceVnd)}) không đủ trả ${formatVnd(totalCostVnd)}. Bạn có thể chọn Ghi nợ trả góp hoặc nạp tiền qua Zalo Admin!"
            }
            val newBal = cur.balanceVnd - totalCostVnd
            val updated = cur.copy(balanceVnd = newBal, updatedAt = now)
            writeWallet(updated)
            recordTransaction(
                userId = user.id,
                type = "DEBIT",
                amountVnd = totalCostVnd,
                balanceAfterVnd = newBal,
                debtAfterVnd = cur.debtVnd,
                title = "Chạy quảng cáo Trang ${page.name}",
                note = "Thanh toán trực tiếp từ ví",
                actorName = user.displayName
            )
            recordOrder(
                userId = user.id,
                userName = user.displayName,
                orderType = "PAGE_AD",
                targetId = page.id,
                targetName = page.name,
                serviceDetail = "Quảng cáo Trang (Thanh toán trực tiếp)",
                quantity = 1,
                amountVnd = totalCostVnd,
                paymentMode = "BALANCE",
                status = "PAID"
            )
            updated
        } else {
            val safeTermDays = installmentTermDays.coerceIn(1, 30)
            val newDue = now + safeTermDays.toLong() * 86_400_000L
            val effectiveDue = if (cur.debtVnd > 0L && cur.debtDueAt > 0L) minOf(cur.debtDueAt, newDue) else newDue
            val newDebt = cur.debtVnd + totalCostVnd
            val updated = cur.copy(
                debtVnd = newDebt,
                debtDueAt = effectiveDue,
                badDebtFlag = false,
                updatedAt = now
            )
            writeWallet(updated)
            recordTransaction(
                userId = user.id,
                type = "DEBT_ADD",
                amountVnd = totalCostVnd,
                balanceAfterVnd = cur.balanceVnd,
                debtAfterVnd = newDebt,
                title = "Ghi nợ trả góp quảng cáo Trang ${page.name}",
                note = "Kỳ hạn $safeTermDays ngày • Tổng nợ: ${formatVnd(newDebt)}",
                actorName = user.displayName
            )
            recordOrder(
                userId = user.id,
                userName = user.displayName,
                orderType = "PAGE_AD",
                targetId = page.id,
                targetName = page.name,
                serviceDetail = "Quảng cáo Trang (Ghi nợ trả góp $safeTermDays ngày)",
                quantity = 1,
                amountVnd = totalCostVnd,
                paymentMode = "INSTALLMENT",
                status = "PAID"
            )
            updated
        }
    }

    /**
     * Thanh toán từ ví để gửi yêu cầu mua Tick xanh cho User hoặc Trang.
     */
    suspend fun purchaseVerificationBadge(
        requester: UserAccount,
        targetType: String, // "USER" | "PAGE"
        targetId: String,
        targetName: String,
        targetAvatar: String,
        category: String,
        reason: String
    ): Result<UserWallet> = runCatching {
        val price = if (targetType == "PAGE") PRICE_VERIFY_PAGE_VND else PRICE_VERIFY_USER_VND
        val cur = getWalletOnce(requester.id)
        val now = System.currentTimeMillis()
        if (cur.isMoneyRestricted(now)) {
            writeWallet(cur.copy(badDebtFlag = true))
            error("Tài khoản đang bị hạn chế tạm thời do trễ hạn trả góp quá 1 ngày. Vui lòng thanh toán đủ nợ ${formatVnd(cur.debtVnd)} trước!")
        }
        require(cur.balanceVnd >= price) {
            "Số dư không đủ (cần ${formatVnd(price)}, hiện có ${formatVnd(cur.balanceVnd)}). Hãy liên hệ Zalo Admin để nạp tiền!"
        }
        val cleanReason = reason.trim().ifBlank { "Yêu cầu mua gói Tick xanh chính chủ" }
        FanpageRepository.submitVerificationRequest(
            targetType = targetType,
            targetId = targetId,
            targetName = targetName,
            targetAvatar = targetAvatar,
            requester = requester,
            category = category.ifBlank { if (targetType == "PAGE") "Trang chính thức" else "Tài khoản cá nhân" },
            reason = "[ĐÃ THANH TOÁN ${formatVnd(price)}] $cleanReason"
        ).getOrThrow()

        val newBal = cur.balanceVnd - price
        val updated = cur.copy(balanceVnd = newBal, updatedAt = now)
        writeWallet(updated)
        val typeLabel = if (targetType == "PAGE") "Trang $targetName" else "tài khoản $targetName"
        recordTransaction(
            userId = requester.id,
            type = "DEBIT",
            amountVnd = price,
            balanceAfterVnd = newBal,
            debtAfterVnd = cur.debtVnd,
            title = "Mua yêu cầu Tick xanh ($typeLabel)",
            note = "Đã gửi hồ sơ chờ Admin phê duyệt",
            actorName = requester.displayName
        )
        recordOrder(
            userId = requester.id,
            userName = requester.displayName,
            orderType = if (targetType == "PAGE") "VERIFY_PAGE" else "VERIFY_USER",
            targetId = targetId,
            targetName = targetName,
            serviceDetail = "Yêu cầu mua Tick xanh cho $typeLabel",
            quantity = 1,
            amountVnd = price,
            paymentMode = "BALANCE",
            status = "PENDING"
        )
        updated
    }

    /**
     * Thanh toán từ ví để mua Buff Like / Follow / Share cho User hoặc Trang.
     * Thực thi buff ngay sau khi trừ tiền thành công và lưu đơn hàng + lịch sử giao dịch.
     */
    suspend fun purchaseBuffService(
        buyer: UserAccount,
        storage: AppStorage,
        isPageTarget: Boolean,
        serviceType: String, // "FOLLOW" | "LIKE" | "SHARE"
        targetId: String,
        targetName: String,
        quantity: Int
    ): Result<UserWallet> = runCatching {
        require(quantity > 0) { "Số lượng buff phải lớn hơn 0" }
        require(targetId.isNotBlank()) { "Vui lòng chọn đối tượng cần buff" }
        val unitPrice = when (serviceType) {
            "FOLLOW" -> PRICE_PER_FOLLOW_VND
            "LIKE" -> PRICE_PER_LIKE_VND
            else -> PRICE_PER_SHARE_VND
        }
        val totalCost = unitPrice * quantity.toLong()
        val cur = getWalletOnce(buyer.id)
        val now = System.currentTimeMillis()
        if (cur.isMoneyRestricted(now)) {
            writeWallet(cur.copy(badDebtFlag = true))
            error("Tài khoản đang bị hạn chế tạm thời do trễ hạn trả góp quá 1 ngày. Vui lòng thanh toán đủ nợ ${formatVnd(cur.debtVnd)} trước!")
        }
        require(cur.balanceVnd >= totalCost) {
            "Số dư không đủ (cần ${formatVnd(totalCost)}, hiện có ${formatVnd(cur.balanceVnd)}). Hãy liên hệ Zalo Admin để nạp tiền!"
        }

        // Thực hiện buff tương tác
        val buffRes = if (!isPageTarget) {
            when (serviceType) {
                "FOLLOW" -> storage.adminBuffFollowersOnline(targetId, quantity, false)
                "LIKE" -> storage.adminBuffPostLikesOnline(targetId, quantity, false)
                else -> storage.adminBuffPostSharesOnline(targetId, quantity, false)
            }
        } else {
            when (serviceType) {
                "FOLLOW" -> FanpageRepository.buffPageFollowers(targetId, quantity, false)
                "LIKE" -> FanpageRepository.buffPagePostLikes(targetId, quantity, false)
                else -> FanpageRepository.buffPagePostShares(targetId, quantity, false)
            }
        }
        buffRes.getOrThrow()

        val newBal = cur.balanceVnd - totalCost
        val updated = cur.copy(balanceVnd = newBal, updatedAt = now)
        writeWallet(updated)
        val serviceName = when (serviceType) {
            "FOLLOW" -> "Follow"
            "LIKE" -> "Like bài viết"
            else -> "Share bài viết"
        }
        val targetKind = if (isPageTarget) "Trang" else "Người dùng"
        recordTransaction(
            userId = buyer.id,
            type = "DEBIT",
            amountVnd = totalCost,
            balanceAfterVnd = newBal,
            debtAfterVnd = cur.debtVnd,
            title = "Mua Buff +$quantity $serviceName ($targetKind)",
            note = "Mục tiêu: $targetName",
            actorName = buyer.displayName
        )
        recordOrder(
            userId = buyer.id,
            userName = buyer.displayName,
            orderType = if (isPageTarget) "BUFF_PAGE" else "BUFF_USER",
            targetId = targetId,
            targetName = targetName,
            serviceDetail = "Buff +$quantity $serviceName cho $targetKind",
            quantity = quantity,
            amountVnd = totalCost,
            paymentMode = "BALANCE",
            status = "COMPLETED"
        )
        updated
    }
}
