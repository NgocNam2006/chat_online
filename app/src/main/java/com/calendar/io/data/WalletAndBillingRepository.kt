package com.calendar.io.data

import com.calendar.io.model.UserAccount
import com.calendar.io.model.UserRole
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.text.NumberFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.roundToLong

data class UserWallet(
    val userId: String = "",
    val balanceVnd: Long = 0L,
    val debtVnd: Long = 0L,
    val debtDueAt: Long = 0L,
    val debtMonthsTotal: Int = 0,
    val debtMonthsRemaining: Int = 0,
    val debtMonthlyDueVnd: Long = 0L,
    val debtInterestRatePercent: Double = 0.0,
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

data class InstallmentQuote(
    val principalVnd: Long,
    val months: Int,
    val interestRatePercent: Double,
    val interestVnd: Long,
    val totalWithInterestVnd: Long,
    val monthlyPaymentVnd: Long,
    val firstDueAt: Long
)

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

data class VoucherItem(
    val code: String = "",
    val type: String = "CREDIT_WALLET", // CREDIT_WALLET | DISCOUNT_PERCENT | DISCOUNT_AMOUNT
    val value: Long = 0L, // VNĐ nếu CREDIT_WALLET/DISCOUNT_AMOUNT; % (1..100) nếu DISCOUNT_PERCENT
    val maxUses: Int = 100, // <= 0 nghĩa là không giới hạn
    val usedByUserIds: List<String> = emptyList(),
    val isActive: Boolean = true,
    val description: String = "",
    val createdBy: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

data class VoucherDiscountPreview(
    val voucher: VoucherItem,
    val originalAmountVnd: Long,
    val discountAmountVnd: Long,
    val finalAmountVnd: Long
)

object WalletRepository {
    const val PRICE_VERIFY_USER_VND = 100_000L
    const val PRICE_VERIFY_PAGE_VND = 150_000L
    const val PRICE_PER_FOLLOW_VND = 100L
    const val PRICE_PER_LIKE_VND = 50L
    const val PRICE_PER_SHARE_VND = 1L

    val INSTALLMENT_MONTH_OPTIONS = listOf(1, 3, 5, 7, 9)

    private val db: FirebaseFirestore by lazy { FirebaseFirestore.getInstance() }

    fun formatVnd(amount: Long): String {
        val nf = NumberFormat.getInstance(Locale("vi", "VN"))
        return "${nf.format(amount)} Coin"
    }

    fun interestRatePercentForMonths(months: Int): Double = when (months) {
        1 -> 0.5
        3 -> 2.0
        5 -> 6.0
        7 -> 11.0
        9 -> 15.0
        else -> 0.5
    }

    fun formatInterestRate(rate: Double): String {
        return if (rate % 1.0 == 0.0) "${rate.toInt()}%" else "$rate%"
    }

    /**
     * Tính hạn thanh toán tháng tiếp theo kể từ ngày trả góp:
     * Tăng 1 tháng dương lịch nhưng KHÔNG vượt quá 30 ngày (nếu tháng có 31 ngày thì giới hạn đúng 30 ngày).
     */
    fun nextMonthlyDueMillis(fromMillis: Long): Long {
        val cal = Calendar.getInstance()
        cal.timeInMillis = fromMillis
        cal.add(Calendar.MONTH, 1)
        val thirtyDaysCap = fromMillis + 30L * 86_400_000L
        return minOf(cal.timeInMillis, thirtyDaysCap)
    }

    fun calculateInstallmentQuote(
        principalVnd: Long,
        months: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): InstallmentQuote {
        val safeMonths = if (months in INSTALLMENT_MONTH_OPTIONS) months else 1
        val safePrincipal = principalVnd.coerceAtLeast(0L)
        val rate = interestRatePercentForMonths(safeMonths)
        val interest = (safePrincipal * rate / 100.0).roundToLong().coerceAtLeast(0L)
        val total = safePrincipal + interest
        val monthly = if (safeMonths > 0) (total + safeMonths - 1L) / safeMonths else total
        return InstallmentQuote(
            principalVnd = safePrincipal,
            months = safeMonths,
            interestRatePercent = rate,
            interestVnd = interest,
            totalWithInterestVnd = total,
            monthlyPaymentVnd = monthly,
            firstDueAt = nextMonthlyDueMillis(nowMillis)
        )
    }

    private fun parseWallet(docId: String, doc: com.google.firebase.firestore.DocumentSnapshot): UserWallet {
        return UserWallet(
            userId = docId,
            balanceVnd = doc.getLong("balanceVnd") ?: 0L,
            debtVnd = doc.getLong("debtVnd") ?: 0L,
            debtDueAt = doc.getLong("debtDueAt") ?: 0L,
            debtMonthsTotal = (doc.getLong("debtMonthsTotal") ?: 0L).toInt(),
            debtMonthsRemaining = (doc.getLong("debtMonthsRemaining") ?: 0L).toInt(),
            debtMonthlyDueVnd = doc.getLong("debtMonthlyDueVnd") ?: 0L,
            debtInterestRatePercent = doc.getDouble("debtInterestRatePercent") ?: 0.0,
            badDebtFlag = doc.getBoolean("badDebtFlag") ?: false,
            updatedAt = doc.getLong("updatedAt") ?: 0L
        )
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
                    trySend(parseWallet(doc.id, doc))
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
                    map[doc.id] = parseWallet(doc.id, doc)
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
            parseWallet(doc.id, doc)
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
        val hasDebt = wallet.debtVnd > 0L
        val isBad = hasDebt && wallet.isOverdueBadDebt(now)
        db.collection("user_wallets").document(wallet.userId)
            .set(
                mapOf(
                    "userId" to wallet.userId,
                    "balanceVnd" to wallet.balanceVnd.coerceAtLeast(0L),
                    "debtVnd" to wallet.debtVnd.coerceAtLeast(0L),
                    "debtDueAt" to if (hasDebt) wallet.debtDueAt else 0L,
                    "debtMonthsTotal" to if (hasDebt) wallet.debtMonthsTotal else 0,
                    "debtMonthsRemaining" to if (hasDebt) wallet.debtMonthsRemaining else 0,
                    "debtMonthlyDueVnd" to if (hasDebt) wallet.debtMonthlyDueVnd else 0L,
                    "debtInterestRatePercent" to if (hasDebt) wallet.debtInterestRatePercent else 0.0,
                    "badDebtFlag" to isBad,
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

    // =========================================================================
    // HỆ THỐNG VOUCHER (ADMIN TẠO • NHẬP CỘNG TIỀN • GIẢM GIÁ KHI THANH TOÁN)
    // =========================================================================

    fun observeAllVouchers(): Flow<List<VoucherItem>> = callbackFlow {
        val reg = db.collection("vouchers")
            .limit(200)
            .addSnapshotListener { snap, error ->
                if (error != null || snap == null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap.documents.map { doc ->
                    @Suppress("UNCHECKED_CAST")
                    val used = (doc.get("usedByUserIds") as? List<String>).orEmpty()
                    VoucherItem(
                        code = doc.id,
                        type = doc.getString("type") ?: "CREDIT_WALLET",
                        value = doc.getLong("value") ?: 0L,
                        maxUses = (doc.getLong("maxUses") ?: 100L).toInt(),
                        usedByUserIds = used,
                        isActive = doc.getBoolean("isActive") ?: true,
                        description = doc.getString("description").orEmpty(),
                        createdBy = doc.getString("createdBy").orEmpty(),
                        createdAt = doc.getLong("createdAt") ?: 0L
                    )
                }.sortedByDescending { it.createdAt }
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun getVoucherOnce(rawCode: String): VoucherItem? {
        val code = rawCode.trim().uppercase()
        if (code.isBlank()) return null
        return runCatching {
            val doc = db.collection("vouchers").document(code).get().await()
            if (!doc.exists()) return@runCatching null
            @Suppress("UNCHECKED_CAST")
            val used = (doc.get("usedByUserIds") as? List<String>).orEmpty()
            VoucherItem(
                code = doc.id,
                type = doc.getString("type") ?: "CREDIT_WALLET",
                value = doc.getLong("value") ?: 0L,
                maxUses = (doc.getLong("maxUses") ?: 100L).toInt(),
                usedByUserIds = used,
                isActive = doc.getBoolean("isActive") ?: true,
                description = doc.getString("description").orEmpty(),
                createdBy = doc.getString("createdBy").orEmpty(),
                createdAt = doc.getLong("createdAt") ?: 0L
            )
        }.getOrNull()
    }

    suspend fun createVoucher(
        rawCode: String,
        type: String, // CREDIT_WALLET | DISCOUNT_PERCENT | DISCOUNT_AMOUNT
        value: Long,
        maxUses: Int,
        description: String,
        createdBy: String
    ): Result<VoucherItem> = runCatching {
        val code = rawCode.trim().uppercase().filter { it.isLetterOrDigit() || it == '_' || it == '-' }
        require(code.length >= 3) { "Mã voucher phải từ 3 ký tự trở lên (chữ/số)" }
        require(value > 0L) { "Giá trị voucher phải lớn hơn 0" }
        if (type == "DISCOUNT_PERCENT") {
            require(value in 1L..100L) { "Phần trăm giảm phải từ 1% đến 100%" }
        }
        val existing = db.collection("vouchers").document(code).get().await()
        require(!existing.exists()) { "Mã voucher \"$code\" đã tồn tại!" }
        val now = System.currentTimeMillis()
        val item = VoucherItem(
            code = code,
            type = type,
            value = value,
            maxUses = maxUses.coerceAtLeast(0),
            usedByUserIds = emptyList(),
            isActive = true,
            description = description.trim(),
            createdBy = createdBy,
            createdAt = now
        )
        db.collection("vouchers").document(code).set(
            mapOf(
                "code" to item.code,
                "type" to item.type,
                "value" to item.value,
                "maxUses" to item.maxUses,
                "usedByUserIds" to emptyList<String>(),
                "isActive" to true,
                "description" to item.description,
                "createdBy" to item.createdBy,
                "createdAt" to item.createdAt
            )
        ).await()
        item
    }

    suspend fun toggleVoucherActive(code: String, active: Boolean): Result<Unit> = runCatching {
        db.collection("vouchers").document(code.trim().uppercase())
            .update("isActive", active)
            .await()
    }

    suspend fun deleteVoucher(code: String): Result<Unit> = runCatching {
        db.collection("vouchers").document(code.trim().uppercase()).delete().await()
    }

    private suspend fun markVoucherUsed(code: String, userId: String) {
        if (code.isBlank() || userId.isBlank()) return
        runCatching {
            db.collection("vouchers").document(code.trim().uppercase())
                .update("usedByUserIds", FieldValue.arrayUnion(userId))
                .await()
        }
    }

    /**
     * Nhập mã voucher tại mục riêng "Nhập Voucher" (CHỈ dùng để cộng tiền vào ví).
     */
    suspend fun redeemCreditVoucher(
        user: UserAccount,
        rawCode: String
    ): Result<Long> = runCatching {
        val code = rawCode.trim().uppercase()
        require(code.isNotBlank()) { "Vui lòng nhập mã voucher" }
        val voucher = getVoucherOnce(code) ?: error("Mã voucher \"$code\" không tồn tại")
        require(voucher.isActive) { "Mã voucher \"$code\" đã hết hiệu lực hoặc bị tạm khóa" }
        require(!voucher.usedByUserIds.contains(user.id)) { "Bạn đã sử dụng mã voucher \"$code\" này rồi!" }
        if (voucher.maxUses > 0) {
            require(voucher.usedByUserIds.size < voucher.maxUses) { "Mã voucher \"$code\" đã hết lượt sử dụng!" }
        }
        if (voucher.type != "CREDIT_WALLET") {
            val detail = if (voucher.type == "DISCOUNT_PERCENT") "giảm ${voucher.value}%" else "giảm ${formatVnd(voucher.value)}"
            error("Mã \"$code\" là voucher $detail khi thanh toán. Hãy nhập mã này ngay tại bước thanh toán (Mua Tick xanh, Buff hoặc Quảng cáo)!")
        }
        val creditAmount = voucher.value
        require(creditAmount > 0L) { "Giá trị voucher không hợp lệ" }

        val cur = getWalletOnce(user.id)
        val newBal = cur.balanceVnd + creditAmount
        writeWallet(cur.copy(balanceVnd = newBal, updatedAt = System.currentTimeMillis()))
        markVoucherUsed(code, user.id)
        recordTransaction(
            userId = user.id,
            type = "CREDIT",
            amountVnd = creditAmount,
            balanceAfterVnd = newBal,
            debtAfterVnd = cur.debtVnd,
            title = "Nhập Voucher cộng tiền ($code)",
            note = voucher.description.ifBlank { "Cộng thưởng từ mã voucher $code" },
            actorName = user.displayName
        )
        sendWalletNotification(
            userId = user.id,
            message = "Bạn vừa nhận +${formatVnd(creditAmount)} từ mã Voucher $code! Số dư hiện tại: ${formatVnd(newBal)}."
        )
        creditAmount
    }

    /**
     * Kiểm tra và tính toán mức giảm của voucher giảm giá ngay tại màn hình thanh toán.
     */
    suspend fun validateDiscountVoucher(
        userId: String,
        rawCode: String,
        originalAmountVnd: Long
    ): Result<VoucherDiscountPreview> = runCatching {
        val code = rawCode.trim().uppercase()
        require(code.isNotBlank()) { "Vui lòng nhập mã voucher" }
        val voucher = getVoucherOnce(code) ?: error("Mã voucher \"$code\" không tồn tại")
        require(voucher.isActive) { "Mã voucher \"$code\" đã hết hiệu lực hoặc bị tạm khóa" }
        require(!voucher.usedByUserIds.contains(userId)) { "Bạn đã sử dụng mã voucher \"$code\" này rồi!" }
        if (voucher.maxUses > 0) {
            require(voucher.usedByUserIds.size < voucher.maxUses) { "Mã voucher \"$code\" đã hết lượt sử dụng!" }
        }
        if (voucher.type == "CREDIT_WALLET") {
            error("Mã \"$code\" là voucher cộng tiền ví. Vui lòng vào Menu (≡) → Nhập Voucher để cộng tiền!")
        }
        val safeOriginal = originalAmountVnd.coerceAtLeast(0L)
        val discount = when (voucher.type) {
            "DISCOUNT_PERCENT" -> (safeOriginal * voucher.value / 100L).coerceIn(0L, safeOriginal)
            else -> voucher.value.coerceIn(0L, safeOriginal)
        }
        val finalAmt = (safeOriginal - discount).coerceAtLeast(0L)
        VoucherDiscountPreview(
            voucher = voucher,
            originalAmountVnd = safeOriginal,
            discountAmountVnd = discount,
            finalAmountVnd = finalAmt
        )
    }

    // =========================================================================
    // QUẢN LÝ VÍ, TRẢ GÓP THEO THÁNG, THANH TOÁN DỊCH VỤ & QUẢNG CÁO
    // =========================================================================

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
            debtMonthsTotal = 0,
            debtMonthsRemaining = 0,
            debtMonthlyDueVnd = 0L,
            debtInterestRatePercent = 0.0,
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
     * Thanh toán nợ trả góp từ số dư ví (trả kỳ hàng tháng hoặc trả đủ toàn bộ nợ).
     * - Nếu trả đủ toàn bộ nợ (debtVnd == 0): gỡ mọi hạn chế & nợ xấu ngay lập tức.
     * - Nếu đang trả đúng hạn (chưa nợ xấu) và trả đủ mức 1 kỳ hàng tháng: tự động chuyển hạn kỳ tiếp theo (<= 30 ngày).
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
        val now = System.currentTimeMillis()
        val wasBadDebt = cur.isOverdueBadDebt(now)
        val newBalance = cur.balanceVnd - payAmt
        val newDebt = (cur.debtVnd - payAmt).coerceAtLeast(0L)

        val updated = if (newDebt == 0L) {
            cur.copy(
                balanceVnd = newBalance,
                debtVnd = 0L,
                debtDueAt = 0L,
                debtMonthsTotal = 0,
                debtMonthsRemaining = 0,
                debtMonthlyDueVnd = 0L,
                debtInterestRatePercent = 0.0,
                badDebtFlag = false,
                updatedAt = now
            )
        } else {
            val metMonthlyInstallment = !wasBadDebt && cur.debtMonthlyDueVnd > 0L && payAmt >= cur.debtMonthlyDueVnd && cur.debtMonthsRemaining > 1
            val nextMonthsRem = if (metMonthlyInstallment) (cur.debtMonthsRemaining - 1).coerceAtLeast(1) else cur.debtMonthsRemaining
            val nextDue = if (metMonthlyInstallment) {
                nextMonthlyDueMillis(if (cur.debtDueAt > 0L) cur.debtDueAt else now)
            } else {
                cur.debtDueAt
            }
            cur.copy(
                balanceVnd = newBalance,
                debtVnd = newDebt,
                debtDueAt = nextDue,
                debtMonthsRemaining = nextMonthsRem,
                debtMonthlyDueVnd = if (nextMonthsRem > 0) (newDebt + nextMonthsRem - 1L) / nextMonthsRem else newDebt,
                badDebtFlag = wasBadDebt,
                updatedAt = now
            )
        }
        writeWallet(updated)
        recordTransaction(
            userId = userId,
            type = "DEBT_REPAY",
            amountVnd = payAmt,
            balanceAfterVnd = newBalance,
            debtAfterVnd = newDebt,
            title = if (newDebt == 0L) "Thanh toán hết nợ trả góp" else "Thanh toán kỳ nợ trả góp",
            note = if (newDebt == 0L) "Đã tất toán toàn bộ nợ • Mở khóa tính năng thanh toán" else "Còn nợ lại: ${formatVnd(newDebt)}",
            actorName = userName
        )
        updated
    }

    /**
     * Thanh toán trực tiếp hoặc ghi nợ trả góp theo tháng (1/3/5/7/9 tháng kèm lãi suất 0.5%/2%/6%/11%/15%)
     * khi tạo chiến dịch Quảng cáo Trang. Hỗ trợ nhập Voucher giảm giá!
     */
    suspend fun chargePageAdCampaign(
        user: UserAccount,
        page: FanpageItem,
        totalCostVnd: Long,
        useInstallment: Boolean,
        installmentMonths: Int,
        voucherCode: String = ""
    ): Result<UserWallet> = runCatching {
        require(totalCostVnd > 0L) { "Chi phí quảng cáo không hợp lệ" }
        val cur = getWalletOnce(user.id)
        val now = System.currentTimeMillis()
        if (cur.isMoneyRestricted(now)) {
            writeWallet(cur.copy(badDebtFlag = true))
            error("Tài khoản đang bị hạn chế tạm thời các tính năng liên quan đến tiền do trễ hạn trả góp quá 1 ngày. Vui lòng thanh toán đủ số nợ ${formatVnd(cur.debtVnd)}!")
        }

        val cleanVoucher = voucherCode.trim().uppercase()
        var effectivePrincipal = totalCostVnd
        var voucherNote = ""
        if (cleanVoucher.isNotBlank()) {
            val preview = validateDiscountVoucher(user.id, cleanVoucher, totalCostVnd).getOrThrow()
            effectivePrincipal = preview.finalAmountVnd
            voucherNote = " • Voucher $cleanVoucher (-${formatVnd(preview.discountAmountVnd)})"
        }

        if (!useInstallment || effectivePrincipal == 0L) {
            require(cur.balanceVnd >= effectivePrincipal) {
                "Số dư ví (${formatVnd(cur.balanceVnd)}) không đủ trả ${formatVnd(effectivePrincipal)}. Bạn có thể chọn Ghi nợ trả góp hoặc nạp tiền qua Zalo Admin!"
            }
            val newBal = cur.balanceVnd - effectivePrincipal
            val updated = cur.copy(balanceVnd = newBal, updatedAt = now)
            writeWallet(updated)
            if (cleanVoucher.isNotBlank()) markVoucherUsed(cleanVoucher, user.id)
            recordTransaction(
                userId = user.id,
                type = "DEBIT",
                amountVnd = effectivePrincipal,
                balanceAfterVnd = newBal,
                debtAfterVnd = cur.debtVnd,
                title = "Chạy quảng cáo Trang ${page.name}",
                note = "Thanh toán trực tiếp từ ví$voucherNote",
                actorName = user.displayName
            )
            recordOrder(
                userId = user.id,
                userName = user.displayName,
                orderType = "PAGE_AD",
                targetId = page.id,
                targetName = page.name,
                serviceDetail = "Quảng cáo Trang (Thanh toán trực tiếp$voucherNote)",
                quantity = 1,
                amountVnd = effectivePrincipal,
                paymentMode = "BALANCE",
                status = "PAID"
            )
            updated
        } else {
            val quote = calculateInstallmentQuote(effectivePrincipal, installmentMonths, now)
            val newDebt = cur.debtVnd + quote.totalWithInterestVnd
            val effectiveDue = if (cur.debtVnd > 0L && cur.debtDueAt > 0L) minOf(cur.debtDueAt, quote.firstDueAt) else quote.firstDueAt
            val newMonthsRem = maxOf(cur.debtMonthsRemaining, quote.months)
            val newMonthlyDue = (newDebt + newMonthsRem - 1L) / newMonthsRem
            val updated = cur.copy(
                debtVnd = newDebt,
                debtDueAt = effectiveDue,
                debtMonthsTotal = maxOf(cur.debtMonthsTotal, quote.months),
                debtMonthsRemaining = newMonthsRem,
                debtMonthlyDueVnd = newMonthlyDue,
                debtInterestRatePercent = quote.interestRatePercent,
                badDebtFlag = false,
                updatedAt = now
            )
            writeWallet(updated)
            if (cleanVoucher.isNotBlank()) markVoucherUsed(cleanVoucher, user.id)
            val rateStr = formatInterestRate(quote.interestRatePercent)
            recordTransaction(
                userId = user.id,
                type = "DEBT_ADD",
                amountVnd = quote.totalWithInterestVnd,
                balanceAfterVnd = cur.balanceVnd,
                debtAfterVnd = newDebt,
                title = "Ghi nợ trả góp quảng cáo Trang ${page.name}",
                note = "Kỳ hạn ${quote.months} tháng (lãi $rateStr: +${formatVnd(quote.interestVnd)})$voucherNote • Tổng nợ: ${formatVnd(newDebt)}",
                actorName = user.displayName
            )
            recordOrder(
                userId = user.id,
                userName = user.displayName,
                orderType = "PAGE_AD",
                targetId = page.id,
                targetName = page.name,
                serviceDetail = "Quảng cáo Trang (Trả góp ${quote.months} tháng • lãi $rateStr$voucherNote)",
                quantity = 1,
                amountVnd = quote.totalWithInterestVnd,
                paymentMode = "INSTALLMENT",
                status = "PAID"
            )
            updated
        }
    }

    /**
     * Thanh toán từ ví để mua Tick xanh cho User hoặc Trang.
     * Bỏ qua bước duyệt: trực tiếp cấp Tick xanh NGAY LẬP TỨC sau khi thanh toán thành công!
     * Hỗ trợ Voucher giảm giá và chống mua trùng nếu đã có Tick xanh.
     */
    suspend fun purchaseVerificationBadge(
        requester: UserAccount,
        targetType: String, // "USER" | "PAGE"
        targetId: String,
        targetName: String,
        targetAvatar: String,
        category: String = "",
        reason: String = "",
        voucherCode: String = ""
    ): Result<UserWallet> = runCatching {
        require(targetId.isNotBlank()) { "Chưa chọn đối tượng cấp Tick xanh" }
        val basePrice = if (targetType == "PAGE") PRICE_VERIFY_PAGE_VND else PRICE_VERIFY_USER_VND
        val cur = getWalletOnce(requester.id)
        val now = System.currentTimeMillis()
        if (cur.isMoneyRestricted(now)) {
            writeWallet(cur.copy(badDebtFlag = true))
            error("Tài khoản đang bị hạn chế tạm thời do trễ hạn trả góp quá 1 ngày. Vui lòng thanh toán đủ nợ ${formatVnd(cur.debtVnd)} trước!")
        }

        // Chống mua trùng nếu tài khoản / Trang đã có Tick xanh
        val alreadyVerified = if (targetType == "PAGE") {
            runCatching {
                db.collection("fanpages").document(targetId).get().await().getBoolean("isVerified") ?: false
            }.getOrDefault(false)
        } else {
            runCatching {
                db.collection("user_social_meta").document(targetId).get().await().getBoolean("isVerified") ?: false
            }.getOrDefault(false)
        }
        require(!alreadyVerified) {
            if (targetType == "PAGE") "Trang \"$targetName\" đã có Tick xanh rồi!"
            else "Tài khoản $targetName đã có Tick xanh rồi!"
        }

        val cleanVoucher = voucherCode.trim().uppercase()
        var finalPrice = basePrice
        var voucherNote = ""
        if (cleanVoucher.isNotBlank()) {
            val preview = validateDiscountVoucher(requester.id, cleanVoucher, basePrice).getOrThrow()
            finalPrice = preview.finalAmountVnd
            voucherNote = " • Voucher $cleanVoucher (-${formatVnd(preview.discountAmountVnd)})"
        }

        require(cur.balanceVnd >= finalPrice) {
            "Số dư không đủ (cần ${formatVnd(finalPrice)}, hiện có ${formatVnd(cur.balanceVnd)}). Hãy liên hệ Zalo Admin để nạp tiền!"
        }

        // Trực tiếp cấp Tick xanh ngay sau khi xác nhận đủ số dư (bỏ qua bước chờ duyệt)
        if (targetType == "PAGE") {
            FanpageRepository.setFanpageVerified(targetId, true).getOrThrow()
        } else {
            SocialRepository.setUserVerified(targetId, true).getOrThrow()
        }

        // Nếu trước đó có đơn xin duyệt miễn phí đang PENDING thì tự đánh dấu APPROVED cho sạch hàng chờ Admin
        runCatching {
            val reqDocId = "${targetType}_${targetId}"
            val reqRef = db.collection("verification_requests").document(reqDocId)
            val snap = reqRef.get().await()
            if (snap.exists() && snap.getString("status") == "PENDING") {
                reqRef.update("status", "APPROVED").await()
            }
        }

        val newBal = cur.balanceVnd - finalPrice
        val updated = cur.copy(balanceVnd = newBal, updatedAt = now)
        writeWallet(updated)
        if (cleanVoucher.isNotBlank()) markVoucherUsed(cleanVoucher, requester.id)
        val typeLabel = if (targetType == "PAGE") "Trang $targetName" else "tài khoản $targetName"
        recordTransaction(
            userId = requester.id,
            type = "DEBIT",
            amountVnd = finalPrice,
            balanceAfterVnd = newBal,
            debtAfterVnd = cur.debtVnd,
            title = "Mua & kích hoạt Tick xanh ($typeLabel)",
            note = "Cấp Tick xanh trực tiếp sau thanh toán$voucherNote",
            actorName = requester.displayName
        )
        recordOrder(
            userId = requester.id,
            userName = requester.displayName,
            orderType = if (targetType == "PAGE") "VERIFY_PAGE" else "VERIFY_USER",
            targetId = targetId,
            targetName = targetName,
            serviceDetail = "Mua & kích hoạt Tick xanh trực tiếp cho $typeLabel$voucherNote",
            quantity = 1,
            amountVnd = finalPrice,
            paymentMode = "BALANCE",
            status = "COMPLETED"
        )
        sendWalletNotification(
            userId = requester.id,
            message = "Chúc mừng! Huy hiệu Tick xanh cho $typeLabel đã được cấp trực tiếp ngay sau khi thanh toán."
        )
        updated
    }

    /**
     * Thanh toán từ ví để mua Buff Like / Follow / Share cho User hoặc Trang. Hỗ trợ Voucher giảm giá!
     */
    suspend fun purchaseBuffService(
        buyer: UserAccount,
        storage: AppStorage,
        isPageTarget: Boolean,
        serviceType: String, // "FOLLOW" | "LIKE" | "SHARE"
        targetId: String,
        targetName: String,
        quantity: Int,
        voucherCode: String = ""
    ): Result<UserWallet> = runCatching {
        require(quantity > 0) { "Số lượng buff phải lớn hơn 0" }
        require(targetId.isNotBlank()) { "Vui lòng chọn đối tượng cần buff" }
        val unitPrice = when (serviceType) {
            "FOLLOW" -> PRICE_PER_FOLLOW_VND
            "LIKE" -> PRICE_PER_LIKE_VND
            else -> PRICE_PER_SHARE_VND
        }
        val baseCost = unitPrice * quantity.toLong()
        val cur = getWalletOnce(buyer.id)
        val now = System.currentTimeMillis()
        if (cur.isMoneyRestricted(now)) {
            writeWallet(cur.copy(badDebtFlag = true))
            error("Tài khoản đang bị hạn chế tạm thời do trễ hạn trả góp quá 1 ngày. Vui lòng thanh toán đủ nợ ${formatVnd(cur.debtVnd)} trước!")
        }

        val cleanVoucher = voucherCode.trim().uppercase()
        var finalCost = baseCost
        var voucherNote = ""
        if (cleanVoucher.isNotBlank()) {
            val preview = validateDiscountVoucher(buyer.id, cleanVoucher, baseCost).getOrThrow()
            finalCost = preview.finalAmountVnd
            voucherNote = " • Voucher $cleanVoucher (-${formatVnd(preview.discountAmountVnd)})"
        }

        require(cur.balanceVnd >= finalCost) {
            "Số dư không đủ (cần ${formatVnd(finalCost)}, hiện có ${formatVnd(cur.balanceVnd)}). Hãy liên hệ Zalo Admin để nạp tiền!"
        }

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

        val newBal = cur.balanceVnd - finalCost
        val updated = cur.copy(balanceVnd = newBal, updatedAt = now)
        writeWallet(updated)
        if (cleanVoucher.isNotBlank()) markVoucherUsed(cleanVoucher, buyer.id)
        val serviceName = when (serviceType) {
            "FOLLOW" -> "Follow"
            "LIKE" -> "Like bài viết"
            else -> "Share bài viết"
        }
        val targetKind = if (isPageTarget) "Trang" else "Người dùng"
        recordTransaction(
            userId = buyer.id,
            type = "DEBIT",
            amountVnd = finalCost,
            balanceAfterVnd = newBal,
            debtAfterVnd = cur.debtVnd,
            title = "Mua Buff +$quantity $serviceName ($targetKind)",
            note = "Mục tiêu: $targetName$voucherNote",
            actorName = buyer.displayName
        )
        recordOrder(
            userId = buyer.id,
            userName = buyer.displayName,
            orderType = if (isPageTarget) "BUFF_PAGE" else "BUFF_USER",
            targetId = targetId,
            targetName = targetName,
            serviceDetail = "Buff +$quantity $serviceName cho $targetKind$voucherNote",
            quantity = quantity,
            amountVnd = finalCost,
            paymentMode = "BALANCE",
            status = "COMPLETED"
        )
        updated
    }

    /**
     * Chuyển tiền nội bộ từ ví của [sender] sang ví của [recipient].
     * Tự động ghi lịch sử DEBIT (trừ tiền) cho người gửi và CREDIT (cộng tiền) cho người nhận.
     */
    suspend fun transferMoney(
        sender: UserAccount,
        recipient: UserAccount,
        amountVnd: Long,
        note: String = ""
    ): Result<UserWallet> = runCatching {
        require(sender.role != UserRole.GUEST) { "Tài khoản Khách không thể sử dụng tính năng chuyển tiền!" }
        require(recipient.role != UserRole.GUEST) { "Không thể chuyển tiền cho tài khoản Khách!" }
        require(sender.id.isNotBlank() && recipient.id.isNotBlank()) { "Thông tin tài khoản không hợp lệ!" }
        require(sender.id != recipient.id) { "Bạn không thể tự chuyển tiền cho chính mình!" }
        require(amountVnd >= 1_000L) { "Số tiền chuyển tối thiểu là 1.000 Coin!" }

        val now = System.currentTimeMillis()
        val senderWallet = getWalletOnce(sender.id)
        if (senderWallet.isMoneyRestricted(now)) {
            writeWallet(senderWallet.copy(badDebtFlag = true, updatedAt = now))
            error("Tài khoản đang bị hạn chế tạm thời do trễ hạn trả góp quá 1 ngày. Vui lòng thanh toán đủ nợ ${formatVnd(senderWallet.debtVnd)} trước!")
        }
        require(senderWallet.balanceVnd >= amountVnd) {
            "Số dư không đủ để chuyển ${formatVnd(amountVnd)} (hiện có ${formatVnd(senderWallet.balanceVnd)})!"
        }

        val recipientWallet = getWalletOnce(recipient.id)
        val newSenderBalance = senderWallet.balanceVnd - amountVnd
        val newRecipientBalance = recipientWallet.balanceVnd + amountVnd

        val updatedSender = senderWallet.copy(balanceVnd = newSenderBalance, updatedAt = now)
        val updatedRecipient = recipientWallet.copy(balanceVnd = newRecipientBalance, updatedAt = now)

        writeWallet(updatedSender)
        writeWallet(updatedRecipient)

        val cleanNote = note.trim().take(160)
        recordTransaction(
            userId = sender.id,
            type = "DEBIT",
            amountVnd = amountVnd,
            balanceAfterVnd = newSenderBalance,
            debtAfterVnd = senderWallet.debtVnd,
            title = "Chuyển tiền cho ${recipient.displayName}",
            note = cleanNote.ifBlank { "Chuyển khoản đến @${recipient.username}" },
            actorName = sender.displayName
        )
        recordTransaction(
            userId = recipient.id,
            type = "CREDIT",
            amountVnd = amountVnd,
            balanceAfterVnd = newRecipientBalance,
            debtAfterVnd = recipientWallet.debtVnd,
            title = "Nhận tiền từ ${sender.displayName}",
            note = cleanNote.ifBlank { "Nhận chuyển khoản từ @${sender.username}" },
            actorName = sender.displayName
        )
        sendWalletNotification(
            userId = recipient.id,
            message = "Bạn vừa nhận được +${formatVnd(amountVnd)} từ ${sender.displayName}${if (cleanNote.isNotBlank()) " — \"$cleanNote\"" else ""}."
        )
        updatedSender
    }

    /**
     * Đặt cược trò chơi Đỏ Đen (Tài Xỉu): trừ tiền ngay từ ví và ghi lịch sử DEBIT.
     */
    suspend fun placeDoDenBet(
        user: UserAccount,
        side: String, // "TAI" | "XIU"
        amountVnd: Long,
        roundNumber: Int
    ): Result<UserWallet> = runCatching {
        require(user.role != UserRole.GUEST) { "Tài khoản Khách không thể chơi Đỏ Đen!" }
        require(amountVnd >= 1_000L) { "Mức cược tối thiểu là 1.000 Coin!" }
        val now = System.currentTimeMillis()
        val cur = getWalletOnce(user.id)
        if (cur.isMoneyRestricted(now)) {
            writeWallet(cur.copy(badDebtFlag = true, updatedAt = now))
            error("Tài khoản đang bị hạn chế do trễ hạn trả góp quá 1 ngày. Vui lòng thanh toán đủ nợ ${formatVnd(cur.debtVnd)} trước!")
        }
        require(cur.balanceVnd >= amountVnd) {
            "Số dư không đủ để cược ${formatVnd(amountVnd)} (hiện có ${formatVnd(cur.balanceVnd)})!"
        }
        val newBal = cur.balanceVnd - amountVnd
        val updated = cur.copy(balanceVnd = newBal, updatedAt = now)
        writeWallet(updated)
        val sideLabel = if (side == "TAI") "TÀI" else "XỈU"
        recordTransaction(
            userId = user.id,
            type = "DEBIT",
            amountVnd = amountVnd,
            balanceAfterVnd = newBal,
            debtAfterVnd = cur.debtVnd,
            title = "Cược Đỏ Đen • $sideLabel (Phiên #$roundNumber)",
            note = "Đặt cược ${formatVnd(amountVnd)} vào cửa $sideLabel",
            actorName = user.displayName
        )
        updated
    }

    /**
     * Trả thưởng khi thắng trò chơi Đỏ Đen (Tài Xỉu): cộng tiền thắng (x2 tiền cược) vào ví và ghi lịch sử CREDIT.
     */
    suspend fun payoutDoDenWin(
        user: UserAccount,
        payoutVnd: Long,
        roundNumber: Int,
        dice: List<Int>
    ): Result<UserWallet> = runCatching {
        require(payoutVnd > 0L) { "Số tiền thưởng không hợp lệ" }
        val now = System.currentTimeMillis()
        val cur = getWalletOnce(user.id)
        val newBal = cur.balanceVnd + payoutVnd
        val updated = cur.copy(balanceVnd = newBal, updatedAt = now)
        writeWallet(updated)
        val total = dice.sum()
        val resLabel = if (total >= 11) "TÀI" else "XỈU"
        recordTransaction(
            userId = user.id,
            type = "CREDIT",
            amountVnd = payoutVnd,
            balanceAfterVnd = newBal,
            debtAfterVnd = cur.debtVnd,
            title = "Thắng Đỏ Đen • $resLabel (Phiên #$roundNumber)",
            note = "Xí ngầu: ${dice.joinToString("-")} = $total ($resLabel)",
            actorName = user.displayName
        )
        updated
    }

    /**
     * Thu tiền cược ván bài Tiến Lên cho người chơi thật và ghi lịch sử DEBIT.
     */
    suspend fun placeTienLenBet(
        userId: String,
        userName: String,
        betAmountVnd: Long,
        roomCode: String
    ): Result<UserWallet> = runCatching {
        if (betAmountVnd <= 0L) return@runCatching getWalletOnce(userId)
        val now = System.currentTimeMillis()
        val cur = getWalletOnce(userId)
        if (cur.isMoneyRestricted(now)) {
            writeWallet(cur.copy(badDebtFlag = true, updatedAt = now))
            error("Tài khoản $userName đang bị hạn chế do nợ quá hạn trả góp!")
        }
        require(cur.balanceVnd >= betAmountVnd) {
            "$userName không đủ số dư (${formatVnd(cur.balanceVnd)} < ${formatVnd(betAmountVnd)})!"
        }
        val newBal = cur.balanceVnd - betAmountVnd
        val updated = cur.copy(balanceVnd = newBal, updatedAt = now)
        writeWallet(updated)
        recordTransaction(
            userId = userId,
            type = "DEBIT",
            amountVnd = betAmountVnd,
            balanceAfterVnd = newBal,
            debtAfterVnd = cur.debtVnd,
            title = "Cược Tiến Lên • Phòng $roomCode",
            note = "Vào ván Tiến Lên cược ${formatVnd(betAmountVnd)}",
            actorName = userName
        )
        updated
    }

    /**
     * Trả thưởng cho người thắng ván bài Tiến Lên và ghi lịch sử CREDIT.
     */
    suspend fun payoutTienLenWin(
        userId: String,
        userName: String,
        payoutVnd: Long,
        roomCode: String,
        rankLabel: String = "Hạng Nhất"
    ): Result<UserWallet> = runCatching {
        if (payoutVnd <= 0L) return@runCatching getWalletOnce(userId)
        val now = System.currentTimeMillis()
        val cur = getWalletOnce(userId)
        val newBal = cur.balanceVnd + payoutVnd
        val updated = cur.copy(balanceVnd = newBal, updatedAt = now)
        writeWallet(updated)
        recordTransaction(
            userId = userId,
            type = "CREDIT",
            amountVnd = payoutVnd,
            balanceAfterVnd = newBal,
            debtAfterVnd = cur.debtVnd,
            title = "Tiến Lên ($rankLabel) • Phòng $roomCode",
            note = "Nhận thưởng/hoàn $rankLabel (+${formatVnd(payoutVnd)})",
            actorName = userName
        )
        updated
    }
}
