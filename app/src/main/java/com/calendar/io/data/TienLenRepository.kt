package com.calendar.io.data

import com.calendar.io.model.UserAccount
import com.calendar.io.model.UserRole
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlin.random.Random

data class TienLenPlayer(
    val id: String = "",
    val name: String = "",
    val avatar: String = "😀",
    val isBot: Boolean = false,
    val hand: List<Int> = emptyList(),
    val passed: Boolean = false,
    val finishRank: Int = 0, // 0 = đang chơi, 1 = Nhất, 2 = Nhì, 3 = Ba, 4 = Bét
    val payoutVnd: Long = 0L // Tổng Coin nhận lại/thắng sau khi kết toán ván
)

data class TienLenRoom(
    val id: String = "",
    val roomCode: String = "",
    val roomName: String = "",
    val hostId: String = "",
    val hostName: String = "",
    val maxPlayers: Int = 4, // 2 | 3 | 4
    val botCount: Int = 0,   // 0..maxPlayers-1
    val betAmountVnd: Long = 10_000L,
    val status: String = "WAITING", // WAITING | PLAYING | FINISHED
    val players: List<TienLenPlayer> = emptyList(),
    val finishOrderIds: List<String> = emptyList(),
    val currentTurnIndex: Int = 0,
    val lastPlayedByIndex: Int = -1,
    val tableCards: List<Int> = emptyList(),
    val tableLabel: String = "",
    val winnerId: String = "",
    val winnerName: String = "",
    val potVnd: Long = 0L,
    val distributablePotVnd: Long = 0L,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
)

data class TienLenChatMessage(
    val id: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val senderAvatar: String = "😀",
    val content: String = "",
    val timestamp: Long = 0L
)

object TienLenRepository {
    private val db: FirebaseFirestore by lazy { FirebaseFirestore.getInstance() }
    private val BOT_AVATARS = listOf("🤖", "🦊", "🐯", "🐼")

    fun rankTitle(rank: Int, totalPlayers: Int): String = when {
        rank == 1 -> "Hạng Nhất"
        rank == totalPlayers && totalPlayers >= 2 -> "Hạng Bét"
        rank == 2 -> "Hạng Nhì"
        rank == 3 -> "Hạng 3"
        else -> "Hạng $rank"
    }

    fun rankShortBadge(rank: Int, totalPlayers: Int): String = when {
        rank == 1 -> "🥇 Nhất"
        rank == totalPlayers && totalPlayers >= 2 -> "💀 Bét"
        rank == 2 -> "🥈 Nhì"
        rank == 3 -> "🥉 Hạng 3"
        else -> "#$rank"
    }

    fun observeRooms(): Flow<List<TienLenRoom>> = callbackFlow {
        val reg = db.collection("tienlen_rooms")
            .orderBy("updatedAt", Query.Direction.DESCENDING)
            .limit(40)
            .addSnapshotListener { snap, error ->
                if (error != null || snap == null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap.documents.map { parseRoom(it.id, it) }
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeRoom(roomId: String): Flow<TienLenRoom?> = callbackFlow {
        if (roomId.isBlank()) {
            trySend(null)
            close()
            return@callbackFlow
        }
        val reg = db.collection("tienlen_rooms").document(roomId)
            .addSnapshotListener { doc, _ ->
                if (doc != null && doc.exists()) {
                    trySend(parseRoom(doc.id, doc))
                } else {
                    trySend(null)
                }
            }
        awaitClose { reg.remove() }
    }

    suspend fun createRoom(
        host: UserAccount,
        roomName: String,
        maxPlayers: Int,
        botCount: Int,
        betAmountVnd: Long
    ): Result<TienLenRoom> = runCatching {
        require(host.role != UserRole.GUEST) { "Tài khoản Khách không thể tạo phòng Tiến Lên!" }
        val safeMax = maxPlayers.coerceIn(2, 4)
        val safeBots = botCount.coerceIn(0, safeMax - 1)
        val safeBet = betAmountVnd.coerceAtLeast(0L)

        if (safeBet > 0L) {
            val w = WalletRepository.getWalletOnce(host.id)
            if (w.isMoneyRestricted()) error("Tài khoản đang bị hạn chế do trễ hạn trả góp quá 1 ngày!")
            require(w.balanceVnd >= safeBet) {
                "Số dư không đủ để tạo phòng cược ${WalletRepository.formatVnd(safeBet)} (hiện có ${WalletRepository.formatVnd(w.balanceVnd)})!"
            }
        }

        val now = System.currentTimeMillis()
        val code = "TL${Random.nextInt(1000, 9999)}"
        val players = mutableListOf<TienLenPlayer>()
        players.add(
            TienLenPlayer(
                id = host.id,
                name = host.displayName,
                avatar = host.avatarUrl.ifBlank { "😀" },
                isBot = false
            )
        )
        for (i in 1..safeBots) {
            players.add(
                TienLenPlayer(
                    id = "bot_${now}_$i",
                    name = "Bot $i",
                    avatar = BOT_AVATARS[(i - 1) % BOT_AVATARS.size],
                    isBot = true
                )
            )
        }

        val ref = db.collection("tienlen_rooms").document()
        val room = TienLenRoom(
            id = ref.id,
            roomCode = code,
            roomName = roomName.trim().ifBlank { "Phòng của ${host.displayName}" },
            hostId = host.id,
            hostName = host.displayName,
            maxPlayers = safeMax,
            botCount = safeBots,
            betAmountVnd = safeBet,
            status = "WAITING",
            players = players,
            createdAt = now,
            updatedAt = now
        )
        ref.set(roomToMap(room)).await()
        room
    }

    suspend fun joinRoom(roomId: String, user: UserAccount): Result<TienLenRoom> = runCatching {
        require(user.role != UserRole.GUEST) { "Tài khoản Khách không thể tham gia phòng Tiến Lên!" }
        val ref = db.collection("tienlen_rooms").document(roomId)
        val doc = ref.get().await()
        if (!doc.exists()) error("Phòng không tồn tại hoặc đã đóng!")
        val room = parseRoom(doc.id, doc)

        if (room.players.any { it.id == user.id }) return@runCatching room
        require(room.status == "WAITING") { "Phòng đang trong ván chơi, không thể vào!" }
        require(room.players.size < room.maxPlayers) { "Phòng đã đủ ${room.maxPlayers} người!" }

        if (room.betAmountVnd > 0L) {
            val w = WalletRepository.getWalletOnce(user.id)
            if (w.isMoneyRestricted()) error("Tài khoản đang bị hạn chế do trễ hạn trả góp quá 1 ngày!")
            require(w.balanceVnd >= room.betAmountVnd) {
                "Số dư không đủ để vào phòng cược ${WalletRepository.formatVnd(room.betAmountVnd)}!"
            }
        }

        val updatedPlayers = room.players + TienLenPlayer(
            id = user.id,
            name = user.displayName,
            avatar = user.avatarUrl.ifBlank { "😀" },
            isBot = false
        )
        val updated = room.copy(players = updatedPlayers, updatedAt = System.currentTimeMillis())
        ref.set(roomToMap(updated)).await()
        updated
    }

    suspend fun joinRoomByCode(codeRaw: String, user: UserAccount): Result<TienLenRoom> = runCatching {
        val code = codeRaw.trim().uppercase()
        require(code.length >= 4) { "Vui lòng nhập mã phòng hợp lệ (VD: TL1234)!" }
        val snap = db.collection("tienlen_rooms")
            .whereEqualTo("roomCode", code)
            .limit(1)
            .get()
            .await()
        val doc = snap.documents.firstOrNull() ?: error("Không tìm thấy phòng có mã $code!")
        joinRoom(doc.id, user).getOrThrow()
    }

    suspend fun leaveRoom(room: TienLenRoom, userId: String): Result<Unit> = runCatching {
        val ref = db.collection("tienlen_rooms").document(room.id)
        if (room.hostId == userId && room.status != "PLAYING") {
            ref.delete().await()
            return@runCatching
        }
        val remaining = room.players.filterNot { it.id == userId }
        val humanCount = remaining.count { !it.isBot }
        if (humanCount == 0) {
            ref.delete().await()
        } else {
            val newHost = if (room.hostId == userId) remaining.first { !it.isBot } else null
            val updated = room.copy(
                hostId = newHost?.id ?: room.hostId,
                hostName = newHost?.name ?: room.hostName,
                players = remaining,
                updatedAt = System.currentTimeMillis()
            )
            ref.set(roomToMap(updated)).await()
        }
    }

    suspend fun startGame(room: TienLenRoom): Result<TienLenRoom> = runCatching {
        require(room.players.size >= 2) { "Cần ít nhất 2 người (hoặc Bot) để bắt đầu ván!" }

        // Thu tiền cược từ tất cả người chơi thật
        if (room.betAmountVnd > 0L) {
            for (p in room.players.filter { !it.isBot }) {
                WalletRepository.placeTienLenBet(
                    userId = p.id,
                    userName = p.name,
                    betAmountVnd = room.betAmountVnd,
                    roomCode = room.roomCode
                ).getOrThrow()
            }
        }

        // Xáo 52 lá & chia mỗi người 13 lá
        val deck = (0..51).shuffled(Random(System.currentTimeMillis()))
        val dealtPlayers = room.players.mapIndexed { idx, p ->
            val hand = deck.subList(idx * 13, (idx + 1) * 13).sorted()
            p.copy(hand = hand, passed = false, finishRank = 0, payoutVnd = 0L)
        }

        // Ai cầm lá nhỏ nhất (ưu tiên 3♠ = 0) đánh trước
        var firstSeat = 0
        var lowestCard = Int.MAX_VALUE
        dealtPlayers.forEachIndexed { idx, p ->
            val minC = p.hand.firstOrNull() ?: Int.MAX_VALUE
            if (minC < lowestCard) {
                lowestCard = minC
                firstSeat = idx
            }
        }

        val now = System.currentTimeMillis()
        val totalPot = room.betAmountVnd * dealtPlayers.size.toLong()
        val distPot = if (dealtPlayers.size == 4) totalPot - (room.betAmountVnd / 2L) else totalPot
        val updated = room.copy(
            status = "PLAYING",
            players = dealtPlayers,
            finishOrderIds = emptyList(),
            currentTurnIndex = firstSeat,
            lastPlayedByIndex = -1,
            tableCards = emptyList(),
            tableLabel = "Ván mới • ${dealtPlayers[firstSeat].name} đi trước",
            winnerId = "",
            winnerName = "",
            potVnd = totalPot,
            distributablePotVnd = distPot,
            updatedAt = now
        )
        db.collection("tienlen_rooms").document(room.id).set(roomToMap(updated)).await()
        updated
    }

    suspend fun playCards(room: TienLenRoom, seatIndex: Int, rawCards: List<Int>): Result<TienLenRoom> = runCatching {
        require(room.status == "PLAYING") { "Ván bài chưa bắt đầu!" }
        require(seatIndex == room.currentTurnIndex) { "Chưa tới lượt của bạn!" }
        val player = room.players.getOrNull(seatIndex) ?: error("Không tìm thấy người chơi!")
        val cards = rawCards.distinct().sorted()
        require(cards.isNotEmpty()) { "Vui lòng chọn lá bài để đánh!" }
        require(cards.all { it in player.hand }) { "Bài chọn không hợp lệ!" }
        require(TienLenEngine.canBeat(cards, room.tableCards)) {
            if (room.tableCards.isEmpty()) "Bộ bài đánh ra không hợp lệ!"
            else "Bộ bài không đủ mạnh để chặn ${room.tableLabel}!"
        }

        val newHand = player.hand.filterNot { it in cards }
        val newPlayers = room.players.toMutableList()
        val newFinishOrder = room.finishOrderIds.toMutableList()
        var comboText = "${player.name}: ${TienLenEngine.comboLabel(cards)}"
        val now = System.currentTimeMillis()
        val totalPlayers = newPlayers.size

        if (newHand.isEmpty()) {
            val rank = newFinishOrder.size + 1
            newFinishOrder.add(player.id)
            newPlayers[seatIndex] = player.copy(hand = emptyList(), passed = true, finishRank = rank)
            comboText = "$comboText • ${rankShortBadge(rank, totalPlayers)}!"

            val remainingSeats = newPlayers.indices.filter { newPlayers[it].hand.isNotEmpty() }

            // Nếu chỉ còn <= 1 người trên bàn -> kết thúc ván, người cuối là Hạng Bét và kết toán toàn bộ thứ hạng!
            if (remainingSeats.size <= 1) {
                remainingSeats.forEach { lastIdx ->
                    val lastPlayer = newPlayers[lastIdx]
                    val lastRank = newFinishOrder.size + 1
                    newFinishOrder.add(lastPlayer.id)
                    newPlayers[lastIdx] = lastPlayer.copy(finishRank = lastRank, passed = true)
                }

                val settledPlayers = computeAndPayoutRanks(
                    players = newPlayers,
                    betAmountVnd = room.betAmountVnd,
                    roomCode = room.roomCode
                )
                val winner = settledPlayers.firstOrNull { it.finishRank == 1 } ?: settledPlayers.first()
                val totalPot = room.betAmountVnd * totalPlayers.toLong()
                val distPot = if (totalPlayers == 4) totalPot - (room.betAmountVnd / 2L) else totalPot

                val finished = room.copy(
                    status = "FINISHED",
                    players = settledPlayers,
                    finishOrderIds = newFinishOrder,
                    tableCards = cards,
                    tableLabel = "🏁 Ván bài kết thúc • Nhất: ${winner.name}",
                    lastPlayedByIndex = seatIndex,
                    winnerId = winner.id,
                    winnerName = winner.name,
                    potVnd = totalPot,
                    distributablePotVnd = distPot,
                    updatedAt = now
                )
                db.collection("tienlen_rooms").document(room.id).set(roomToMap(finished)).await()
                return@runCatching finished
            }

            // Vẫn còn >= 2 người đang chơi tiếp để phân hạng Nhì / 3 / Bét!
            val activeRemaining = remainingSeats.filter { !newPlayers[it].passed }
            val updated = if (activeRemaining.isEmpty()) {
                val resetPlayers = newPlayers.map { if (it.hand.isNotEmpty()) it.copy(passed = false) else it }
                val nextLeader = findNextSeatWithCards(resetPlayers, seatIndex)
                room.copy(
                    players = resetPlayers,
                    finishOrderIds = newFinishOrder,
                    currentTurnIndex = nextLeader,
                    lastPlayedByIndex = -1,
                    tableCards = emptyList(),
                    tableLabel = "$comboText • Vòng mới: ${resetPlayers[nextLeader].name}",
                    updatedAt = now
                )
            } else {
                val nextIdx = findNextActiveSeat(newPlayers, seatIndex)
                room.copy(
                    players = newPlayers,
                    finishOrderIds = newFinishOrder,
                    currentTurnIndex = nextIdx,
                    lastPlayedByIndex = seatIndex,
                    tableCards = cards,
                    tableLabel = comboText,
                    updatedAt = now
                )
            }
            db.collection("tienlen_rooms").document(room.id).set(roomToMap(updated)).await()
            return@runCatching updated
        }

        // Người chơi vẫn còn bài trên tay -> chuyển lượt bình thường
        newPlayers[seatIndex] = player.copy(hand = newHand, passed = false)
        val nextIdx = findNextActiveSeat(newPlayers, seatIndex)
        val updated = room.copy(
            players = newPlayers,
            finishOrderIds = newFinishOrder,
            currentTurnIndex = nextIdx,
            lastPlayedByIndex = seatIndex,
            tableCards = cards,
            tableLabel = comboText,
            updatedAt = now
        )
        db.collection("tienlen_rooms").document(room.id).set(roomToMap(updated)).await()
        updated
    }

    suspend fun passTurn(room: TienLenRoom, seatIndex: Int): Result<TienLenRoom> = runCatching {
        require(room.status == "PLAYING") { "Ván bài chưa bắt đầu!" }
        require(seatIndex == room.currentTurnIndex) { "Chưa tới lượt của bạn!" }
        require(room.tableCards.isNotEmpty()) { "Bạn đang đi đầu vòng mới, không thể bỏ lượt!" }

        val newPlayers = room.players.toMutableList()
        newPlayers[seatIndex] = newPlayers[seatIndex].copy(passed = true)
        val remainingSeats = newPlayers.indices.filter { newPlayers[it].hand.isNotEmpty() }
        val activeRemaining = remainingSeats.filter { !newPlayers[it].passed }
        val now = System.currentTimeMillis()

        val lastPlayedStillHasCards = room.lastPlayedByIndex in remainingSeats
        val shouldStartNewRound = activeRemaining.isEmpty() ||
            (activeRemaining.size == 1 && lastPlayedStillHasCards && activeRemaining.first() == room.lastPlayedByIndex)

        val updated = if (shouldStartNewRound) {
            val resetPlayers = newPlayers.map { if (it.hand.isNotEmpty()) it.copy(passed = false) else it }
            val leaderIdx = when {
                activeRemaining.size == 1 -> activeRemaining.first()
                room.lastPlayedByIndex >= 0 -> findNextSeatWithCards(resetPlayers, room.lastPlayedByIndex)
                else -> remainingSeats.firstOrNull() ?: 0
            }
            room.copy(
                players = resetPlayers,
                currentTurnIndex = leaderIdx,
                lastPlayedByIndex = -1,
                tableCards = emptyList(),
                tableLabel = "Vòng mới • ${resetPlayers[leaderIdx].name} được đi trước",
                updatedAt = now
            )
        } else {
            val nextIdx = findNextActiveSeat(newPlayers, seatIndex)
            room.copy(
                players = newPlayers,
                currentTurnIndex = nextIdx,
                updatedAt = now
            )
        }
        db.collection("tienlen_rooms").document(room.id).set(roomToMap(updated)).await()
        updated
    }

    /**
     * Kết toán Coin theo đúng luật thứ hạng:
     * - 4 người (tổng 4*B): Hạng 3 mất 50% (hoàn B/2), Hạng Bét mất 100% (0) => Quỹ chia = 3.5*B (VD: 10k => 35k)
     *   -> Hạng Nhất ăn 70% quỹ chia; Hạng Nhì ăn 30% quỹ chia.
     * - 3 người (tổng 3*B): Hạng Nhất ăn 70%, Hạng Nhì ăn 30%, Hạng Bét mất 100% (0).
     * - 2 người (tổng 2*B): Hạng Nhất ăn 100%, Hạng Bét mất 100% (0).
     */
    private suspend fun computeAndPayoutRanks(
        players: List<TienLenPlayer>,
        betAmountVnd: Long,
        roomCode: String
    ): List<TienLenPlayer> {
        val n = players.size
        val totalPot = betAmountVnd * n.toLong()
        val refundRank3 = if (n == 4) betAmountVnd / 2L else 0L
        val distPool = (totalPot - refundRank3).coerceAtLeast(0L)

        val rank1Payout = when {
            betAmountVnd <= 0L -> 0L
            n == 2 -> totalPot
            else -> (distPool * 70L) / 100L
        }
        val rank2Payout = when {
            betAmountVnd <= 0L || n == 2 -> 0L
            else -> distPool - rank1Payout
        }

        return players.map { p ->
            val payout = when {
                betAmountVnd <= 0L -> 0L
                p.finishRank == 1 -> rank1Payout
                p.finishRank == 2 && n >= 3 -> rank2Payout
                p.finishRank == 3 && n == 4 -> refundRank3
                else -> 0L
            }
            if (!p.isBot && payout > 0L) {
                WalletRepository.payoutTienLenWin(
                    userId = p.id,
                    userName = p.name,
                    payoutVnd = payout,
                    roomCode = roomCode,
                    rankLabel = rankTitle(p.finishRank, n)
                )
            }
            p.copy(payoutVnd = payout)
        }
    }

    fun observeRoomChat(roomId: String, limitCount: Long = 50L): Flow<List<TienLenChatMessage>> = callbackFlow {
        if (roomId.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val reg = db.collection("tienlen_rooms").document(roomId).collection("chat")
            .orderBy("timestamp", Query.Direction.DESCENDING)
            .limit(limitCount)
            .addSnapshotListener { snap, error ->
                if (error != null || snap == null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap.documents.map { doc ->
                    TienLenChatMessage(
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

    suspend fun sendRoomChat(roomId: String, user: UserAccount, content: String): Result<Unit> = runCatching {
        require(user.role != UserRole.GUEST) { "Tài khoản Khách không thể chat!" }
        if (user.isChatBanned && user.role != UserRole.ADMIN) error("Bạn đang bị cấm chat!")
        val clean = content.trim().take(240)
        require(clean.isNotEmpty()) { "Vui lòng nhập nội dung!" }
        val data = hashMapOf(
            "senderId" to user.id,
            "senderName" to user.displayName,
            "senderAvatar" to user.avatarUrl.ifBlank { "😀" },
            "content" to clean,
            "timestamp" to System.currentTimeMillis()
        )
        db.collection("tienlen_rooms").document(roomId).collection("chat").add(data).await()
    }

    private fun findNextActiveSeat(players: List<TienLenPlayer>, fromIdx: Int): Int {
        val n = players.size
        for (step in 1..n) {
            val candidate = (fromIdx + step) % n
            if (!players[candidate].passed && players[candidate].hand.isNotEmpty()) return candidate
        }
        return findNextSeatWithCards(players, fromIdx)
    }

    private fun findNextSeatWithCards(players: List<TienLenPlayer>, fromIdx: Int): Int {
        val n = players.size
        for (step in 1..n) {
            val candidate = (fromIdx + step) % n
            if (players[candidate].hand.isNotEmpty()) return candidate
        }
        return fromIdx
    }

    private fun roomToMap(r: TienLenRoom): HashMap<String, Any> = hashMapOf(
        "roomCode" to r.roomCode,
        "roomName" to r.roomName,
        "hostId" to r.hostId,
        "hostName" to r.hostName,
        "maxPlayers" to r.maxPlayers,
        "botCount" to r.botCount,
        "betAmountVnd" to r.betAmountVnd,
        "status" to r.status,
        "finishOrderIds" to r.finishOrderIds,
        "players" to r.players.map { p ->
            hashMapOf(
                "id" to p.id,
                "name" to p.name,
                "avatar" to p.avatar,
                "isBot" to p.isBot,
                "hand" to p.hand,
                "passed" to p.passed,
                "finishRank" to p.finishRank,
                "payoutVnd" to p.payoutVnd
            )
        },
        "currentTurnIndex" to r.currentTurnIndex,
        "lastPlayedByIndex" to r.lastPlayedByIndex,
        "tableCards" to r.tableCards,
        "tableLabel" to r.tableLabel,
        "winnerId" to r.winnerId,
        "winnerName" to r.winnerName,
        "potVnd" to r.potVnd,
        "distributablePotVnd" to r.distributablePotVnd,
        "createdAt" to r.createdAt,
        "updatedAt" to r.updatedAt
    )

    @Suppress("UNCHECKED_CAST")
    private fun parseRoom(id: String, doc: com.google.firebase.firestore.DocumentSnapshot): TienLenRoom {
        val rawPlayers = doc.get("players") as? List<Map<String, Any?>> ?: emptyList()
        val players = rawPlayers.map { m ->
            val rawHand = m["hand"] as? List<*> ?: emptyList<Any>()
            TienLenPlayer(
                id = m["id"] as? String ?: "",
                name = m["name"] as? String ?: "Người chơi",
                avatar = m["avatar"] as? String ?: "😀",
                isBot = m["isBot"] as? Boolean ?: false,
                hand = rawHand.mapNotNull { (it as? Number)?.toInt() },
                passed = m["passed"] as? Boolean ?: false,
                finishRank = (m["finishRank"] as? Number)?.toInt() ?: 0,
                payoutVnd = (m["payoutVnd"] as? Number)?.toLong() ?: 0L
            )
        }
        val rawTable = doc.get("tableCards") as? List<*> ?: emptyList<Any>()
        val rawFinish = doc.get("finishOrderIds") as? List<*> ?: emptyList<Any>()
        return TienLenRoom(
            id = id,
            roomCode = doc.getString("roomCode").orEmpty(),
            roomName = doc.getString("roomName").orEmpty(),
            hostId = doc.getString("hostId").orEmpty(),
            hostName = doc.getString("hostName").orEmpty(),
            maxPlayers = (doc.getLong("maxPlayers") ?: 4L).toInt(),
            botCount = (doc.getLong("botCount") ?: 0L).toInt(),
            betAmountVnd = doc.getLong("betAmountVnd") ?: 0L,
            status = doc.getString("status") ?: "WAITING",
            players = players,
            finishOrderIds = rawFinish.mapNotNull { it as? String },
            currentTurnIndex = (doc.getLong("currentTurnIndex") ?: 0L).toInt(),
            lastPlayedByIndex = (doc.getLong("lastPlayedByIndex") ?: -1L).toInt(),
            tableCards = rawTable.mapNotNull { (it as? Number)?.toInt() },
            tableLabel = doc.getString("tableLabel").orEmpty(),
            winnerId = doc.getString("winnerId").orEmpty(),
            winnerName = doc.getString("winnerName").orEmpty(),
            potVnd = doc.getLong("potVnd") ?: 0L,
            distributablePotVnd = doc.getLong("distributablePotVnd") ?: 0L,
            createdAt = doc.getLong("createdAt") ?: 0L,
            updatedAt = doc.getLong("updatedAt") ?: 0L
        )
    }
}
