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
    val passed: Boolean = false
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
    val currentTurnIndex: Int = 0,
    val lastPlayedByIndex: Int = -1,
    val tableCards: List<Int> = emptyList(),
    val tableLabel: String = "",
    val winnerId: String = "",
    val winnerName: String = "",
    val potVnd: Long = 0L,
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
            p.copy(hand = hand, passed = false)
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
        val updated = room.copy(
            status = "PLAYING",
            players = dealtPlayers,
            currentTurnIndex = firstSeat,
            lastPlayedByIndex = -1,
            tableCards = emptyList(),
            tableLabel = "Ván mới • ${dealtPlayers[firstSeat].name} đi trước",
            winnerId = "",
            winnerName = "",
            potVnd = room.betAmountVnd * dealtPlayers.size.toLong(),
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
        newPlayers[seatIndex] = player.copy(hand = newHand, passed = false)
        val comboText = "${player.name}: ${TienLenEngine.comboLabel(cards)}"
        val now = System.currentTimeMillis()

        // Kiểm tra chiến thắng (hết bài)
        if (newHand.isEmpty()) {
            val finished = room.copy(
                status = "FINISHED",
                players = newPlayers,
                tableCards = cards,
                tableLabel = "$comboText • 🏆 VỀ NHẤT!",
                lastPlayedByIndex = seatIndex,
                winnerId = player.id,
                winnerName = player.name,
                updatedAt = now
            )
            db.collection("tienlen_rooms").document(room.id).set(roomToMap(finished)).await()
            if (!player.isBot && room.potVnd > 0L) {
                WalletRepository.payoutTienLenWin(
                    userId = player.id,
                    userName = player.name,
                    payoutVnd = room.potVnd,
                    roomCode = room.roomCode
                )
            }
            return@runCatching finished
        }

        // Tìm người kế tiếp chưa bỏ lượt
        val nextIdx = findNextActiveSeat(newPlayers, seatIndex)
        val updated = room.copy(
            players = newPlayers,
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
        val activeOthers = newPlayers.indices.filter { !newPlayers[it].passed }
        val now = System.currentTimeMillis()

        // Nếu chỉ còn 1 người (người đánh cuối) -> vòng mới!
        val updated = if (activeOthers.size <= 1) {
            val leaderIdx = activeOthers.firstOrNull() ?: room.lastPlayedByIndex.coerceIn(0, newPlayers.lastIndex)
            val resetPlayers = newPlayers.map { it.copy(passed = false) }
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
        "players" to r.players.map { p ->
            hashMapOf(
                "id" to p.id,
                "name" to p.name,
                "avatar" to p.avatar,
                "isBot" to p.isBot,
                "hand" to p.hand,
                "passed" to p.passed
            )
        },
        "currentTurnIndex" to r.currentTurnIndex,
        "lastPlayedByIndex" to r.lastPlayedByIndex,
        "tableCards" to r.tableCards,
        "tableLabel" to r.tableLabel,
        "winnerId" to r.winnerId,
        "winnerName" to r.winnerName,
        "potVnd" to r.potVnd,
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
                passed = m["passed"] as? Boolean ?: false
            )
        }
        val rawTable = doc.get("tableCards") as? List<*> ?: emptyList<Any>()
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
            currentTurnIndex = (doc.getLong("currentTurnIndex") ?: 0L).toInt(),
            lastPlayedByIndex = (doc.getLong("lastPlayedByIndex") ?: -1L).toInt(),
            tableCards = rawTable.mapNotNull { (it as? Number)?.toInt() },
            tableLabel = doc.getString("tableLabel").orEmpty(),
            winnerId = doc.getString("winnerId").orEmpty(),
            winnerName = doc.getString("winnerName").orEmpty(),
            potVnd = doc.getLong("potVnd") ?: 0L,
            createdAt = doc.getLong("createdAt") ?: 0L,
            updatedAt = doc.getLong("updatedAt") ?: 0L
        )
    }
}
