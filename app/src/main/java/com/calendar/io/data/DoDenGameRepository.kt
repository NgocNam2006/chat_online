package com.calendar.io.data

import com.calendar.io.model.UserAccount
import com.calendar.io.model.UserRole
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlin.random.Random

data class DoDenSharedRound(
    val roundId: Long = 0L,
    val d1: Int = 0,
    val d2: Int = 0,
    val d3: Int = 0,
    val total: Int = 0,
    val isTai: Boolean = false,
    val settled: Boolean = false,
    val totalTaiVnd: Long = 0L,
    val totalXiuVnd: Long = 0L,
    val taiBetsCount: Long = 0L,
    val xiuBetsCount: Long = 0L,
    val timestamp: Long = 0L
) {
    val dice: List<Int> get() = if (d1 in 1..6 && d2 in 1..6 && d3 in 1..6) listOf(d1, d2, d3) else listOf(3, 4, 5)
}

data class DoDenAnnouncement(
    val id: String = "",
    val type: String = "BIG_BET", // BIG_BET | BIG_WIN
    val userId: String = "",
    val userName: String = "",
    val side: String = "TAI",
    val amountVnd: Long = 0L,
    val roundId: Long = 0L,
    val message: String = "",
    val timestamp: Long = 0L
)

data class DoDenChatMessage(
    val id: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val senderAvatar: String = "😀",
    val content: String = "",
    val timestamp: Long = 0L
)

object DoDenGameRepository {
    const val BETTING_SECONDS = 20
    const val ROLLING_MS = 1_200L
    const val RESULT_MS = 2_800L
    const val ROUND_DURATION_MS = BETTING_SECONDS * 1_000L + ROLLING_MS + RESULT_MS // 24_000ms

    // Ngưỡng thông báo tổng trong trò chơi: >= 50.000.000đ
    const val HIGH_ROLLER_THRESHOLD_VND = 50_000_000L

    private val db: FirebaseFirestore by lazy { FirebaseFirestore.getInstance() }

    fun currentRoundId(nowMs: Long = System.currentTimeMillis()): Long = nowMs / ROUND_DURATION_MS

    fun elapsedInRoundMs(nowMs: Long = System.currentTimeMillis()): Long = nowMs % ROUND_DURATION_MS

    fun observeRound(roundId: Long): Flow<DoDenSharedRound> = callbackFlow {
        val reg = db.collection("doden_rounds").document(roundId.toString())
            .addSnapshotListener { doc, _ ->
                if (doc != null && doc.exists()) {
                    trySend(parseRound(roundId, doc))
                } else {
                    trySend(DoDenSharedRound(roundId = roundId))
                }
            }
        awaitClose { reg.remove() }
    }

    fun observeRecentSettledRounds(limitCount: Long = 16L): Flow<List<DoDenSharedRound>> = callbackFlow {
        val reg = db.collection("doden_rounds")
            .whereEqualTo("settled", true)
            .limit(40)
            .addSnapshotListener { snap, error ->
                if (error != null || snap == null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap.documents
                    .mapNotNull { doc ->
                        val rid = doc.getLong("roundId") ?: doc.id.toLongOrNull() ?: return@mapNotNull null
                        parseRound(rid, doc)
                    }
                    .sortedByDescending { it.roundId }
                    .take(limitCount.toInt())
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    /**
     * Đảm bảo mọi người chơi ở phiên [roundId] đều nhận CÙNG 1 kết quả 3 viên xí ngầu
     * thông qua Firestore Transaction.
     */
    suspend fun ensureRoundDiceResult(roundId: Long): Result<DoDenSharedRound> = runCatching {
        val ref = db.collection("doden_rounds").document(roundId.toString())
        val now = System.currentTimeMillis()
        db.runTransaction { tx ->
            val snap = tx.get(ref)
            val alreadySettled = snap.exists() && (snap.getBoolean("settled") == true)
            if (alreadySettled) {
                parseRound(roundId, snap)
            } else {
                val d1 = Random.nextInt(1, 7)
                val d2 = Random.nextInt(1, 7)
                val d3 = Random.nextInt(1, 7)
                val total = d1 + d2 + d3
                val isTai = total >= 11
                val data = hashMapOf(
                    "roundId" to roundId,
                    "d1" to d1,
                    "d2" to d2,
                    "d3" to d3,
                    "total" to total,
                    "isTai" to isTai,
                    "settled" to true,
                    "timestamp" to now
                )
                tx.set(ref, data, SetOptions.merge())
                DoDenSharedRound(
                    roundId = roundId,
                    d1 = d1,
                    d2 = d2,
                    d3 = d3,
                    total = total,
                    isTai = isTai,
                    settled = true,
                    totalTaiVnd = snap.getLong("totalTaiVnd") ?: 0L,
                    totalXiuVnd = snap.getLong("totalXiuVnd") ?: 0L,
                    taiBetsCount = snap.getLong("taiBetsCount") ?: 0L,
                    xiuBetsCount = snap.getLong("xiuBetsCount") ?: 0L,
                    timestamp = now
                )
            }
        }.await()
    }

    /**
     * Ghi nhận tiền cược vào bàn chung của phiên [roundId], và tự động phát thông báo tổng
     * trong trò chơi nếu tổng mức cược đạt >= 50.000.000đ.
     */
    suspend fun recordSharedTableBet(
        user: UserAccount,
        roundId: Long,
        side: String,
        betAmountVnd: Long,
        cumulativeSideBetVnd: Long
    ) {
        val ref = db.collection("doden_rounds").document(roundId.toString())
        val updates = hashMapOf<String, Any>(
            "roundId" to roundId,
            "timestamp" to System.currentTimeMillis()
        )
        if (side == "TAI") {
            updates["totalTaiVnd"] = FieldValue.increment(betAmountVnd)
            updates["taiBetsCount"] = FieldValue.increment(1L)
        } else {
            updates["totalXiuVnd"] = FieldValue.increment(betAmountVnd)
            updates["xiuBetsCount"] = FieldValue.increment(1L)
        }
        runCatching { ref.set(updates, SetOptions.merge()).await() }

        if (betAmountVnd >= HIGH_ROLLER_THRESHOLD_VND || cumulativeSideBetVnd >= HIGH_ROLLER_THRESHOLD_VND) {
            val sideLabel = if (side == "TAI") "TÀI" else "XỈU"
            val displayAmt = maxOf(betAmountVnd, cumulativeSideBetVnd)
            postAnnouncement(
                type = "BIG_BET",
                user = user,
                side = side,
                amountVnd = displayAmt,
                roundId = roundId,
                message = "🔥 ĐẠI GIA ${user.displayName} vừa đặt cược ${WalletRepository.formatVnd(displayAmt)} vào cửa $sideLabel (Phiên #${roundId % 100000})!"
            )
        }
    }

    /**
     * Phát thông báo tổng trong trò chơi khi có người thắng >= 50.000.000đ.
     */
    suspend fun announceBigWinIfEligible(
        user: UserAccount,
        roundId: Long,
        side: String,
        payoutVnd: Long
    ) {
        if (payoutVnd < HIGH_ROLLER_THRESHOLD_VND) return
        val sideLabel = if (side == "TAI") "TÀI" else "XỈU"
        postAnnouncement(
            type = "BIG_WIN",
            user = user,
            side = side,
            amountVnd = payoutVnd,
            roundId = roundId,
            message = "🏆 NỔ HŨ! ${user.displayName} vừa thắng lớn +${WalletRepository.formatVnd(payoutVnd)} cửa $sideLabel (Phiên #${roundId % 100000})!"
        )
    }

    private suspend fun postAnnouncement(
        type: String,
        user: UserAccount,
        side: String,
        amountVnd: Long,
        roundId: Long,
        message: String
    ) {
        runCatching {
            val data = hashMapOf(
                "type" to type,
                "userId" to user.id,
                "userName" to user.displayName,
                "side" to side,
                "amountVnd" to amountVnd,
                "roundId" to roundId,
                "message" to message,
                "timestamp" to System.currentTimeMillis()
            )
            db.collection("doden_announcements").add(data).await()
        }
    }

    fun observeAnnouncements(limitCount: Long = 10L): Flow<List<DoDenAnnouncement>> = callbackFlow {
        val reg = db.collection("doden_announcements")
            .orderBy("timestamp", Query.Direction.DESCENDING)
            .limit(limitCount)
            .addSnapshotListener { snap, error ->
                if (error != null || snap == null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap.documents.map { doc ->
                    DoDenAnnouncement(
                        id = doc.id,
                        type = doc.getString("type") ?: "BIG_BET",
                        userId = doc.getString("userId").orEmpty(),
                        userName = doc.getString("userName").orEmpty(),
                        side = doc.getString("side") ?: "TAI",
                        amountVnd = doc.getLong("amountVnd") ?: 0L,
                        roundId = doc.getLong("roundId") ?: 0L,
                        message = doc.getString("message").orEmpty(),
                        timestamp = doc.getLong("timestamp") ?: 0L
                    )
                }
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeGameChat(limitCount: Long = 40L): Flow<List<DoDenChatMessage>> = callbackFlow {
        val reg = db.collection("doden_chat")
            .orderBy("timestamp", Query.Direction.DESCENDING)
            .limit(limitCount)
            .addSnapshotListener { snap, error ->
                if (error != null || snap == null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap.documents.map { doc ->
                    DoDenChatMessage(
                        id = doc.id,
                        senderId = doc.getString("senderId").orEmpty(),
                        senderName = doc.getString("senderName").orEmpty(),
                        senderAvatar = doc.getString("senderAvatar") ?: "😀",
                        content = doc.getString("content").orEmpty(),
                        timestamp = doc.getLong("timestamp") ?: 0L
                    )
                }.reversed()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun sendGameChatMessage(user: UserAccount, content: String): Result<Unit> = runCatching {
        require(user.role != UserRole.GUEST) { "Tài khoản Khách không thể chat trong phòng chơi!" }
        if (user.isChatBanned && user.role != UserRole.ADMIN) {
            error("Bạn đang bị cấm chat!")
        }
        val clean = content.trim().take(240)
        require(clean.isNotEmpty()) { "Vui lòng nhập nội dung tin nhắn!" }
        val data = hashMapOf(
            "senderId" to user.id,
            "senderName" to user.displayName,
            "senderAvatar" to user.avatarUrl.ifBlank { "😀" },
            "content" to clean,
            "timestamp" to System.currentTimeMillis()
        )
        db.collection("doden_chat").add(data).await()
    }

    private fun parseRound(roundId: Long, doc: com.google.firebase.firestore.DocumentSnapshot): DoDenSharedRound {
        return DoDenSharedRound(
            roundId = roundId,
            d1 = (doc.getLong("d1") ?: 0L).toInt(),
            d2 = (doc.getLong("d2") ?: 0L).toInt(),
            d3 = (doc.getLong("d3") ?: 0L).toInt(),
            total = (doc.getLong("total") ?: 0L).toInt(),
            isTai = doc.getBoolean("isTai") ?: false,
            settled = doc.getBoolean("settled") ?: false,
            totalTaiVnd = doc.getLong("totalTaiVnd") ?: 0L,
            totalXiuVnd = doc.getLong("totalXiuVnd") ?: 0L,
            taiBetsCount = doc.getLong("taiBetsCount") ?: 0L,
            xiuBetsCount = doc.getLong("xiuBetsCount") ?: 0L,
            timestamp = doc.getLong("timestamp") ?: 0L
        )
    }
}
