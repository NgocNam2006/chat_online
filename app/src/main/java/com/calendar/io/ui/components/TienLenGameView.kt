package com.calendar.io.ui.components

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Style
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calendar.io.data.TienLenEngine
import com.calendar.io.data.TienLenPlayer
import com.calendar.io.data.TienLenRepository
import com.calendar.io.data.TienLenRoom
import com.calendar.io.data.UserWallet
import com.calendar.io.data.WalletRepository
import com.calendar.io.model.UserAccount
import com.calendar.io.ui.theme.AmberAccent
import com.calendar.io.ui.theme.DangerRed
import com.calendar.io.ui.theme.EmeraldPrimary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun TienLenGameView(
    currentUser: UserAccount,
    wallet: UserWallet
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var activeRoomId by remember { mutableStateOf<String?>(null) }

    if (activeRoomId != null) {
        TienLenRoomTableView(
            roomId = activeRoomId!!,
            currentUser = currentUser,
            onLeftRoom = { activeRoomId = null }
        )
    } else {
        TienLenLobbyView(
            currentUser = currentUser,
            wallet = wallet,
            onEnterRoom = { room -> activeRoomId = room.id }
        )
    }
}

@Composable
private fun TienLenLobbyView(
    currentUser: UserAccount,
    wallet: UserWallet,
    onEnterRoom: (TienLenRoom) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val rooms by remember { TienLenRepository.observeRooms() }.collectAsState(initial = emptyList())

    var roomName by remember { mutableStateOf("Phòng của ${currentUser.displayName}") }
    var maxPlayers by remember { mutableIntStateOf(4) }
    var botCount by remember { mutableIntStateOf(1) }
    var betInput by remember { mutableStateOf("10000") }
    var joinCode by remember { mutableStateOf("") }
    var isBusy by remember { mutableStateOf(false) }

    // Giữ botCount luôn hợp lệ trong 0..(maxPlayers - 1)
    LaunchedEffect(maxPlayers) {
        if (botCount >= maxPlayers) botCount = maxPlayers - 1
    }

    val betChips = remember { listOf(0L, 10_000L, 50_000L, 100_000L, 500_000L, 1_000_000L) }
    val parsedBet = betInput.filter { it.isDigit() }.toLongOrNull() ?: 0L

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Card Tạo phòng Tiến Lên
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF111827)),
                border = BorderStroke(1.5.dp, EmeraldPrimary.copy(alpha = 0.45f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Style, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(22.dp))
                        Text("Tạo phòng Đánh bài Tiến Lên", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 15.5.sp)
                    }

                    OutlinedTextField(
                        value = roomName,
                        onValueChange = { roomName = it.take(40) },
                        label = { Text("Tên phòng", color = Color(0xFF94A3B8)) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = EmeraldPrimary,
                            unfocusedBorderColor = Color(0xFF334155)
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Số người chơi: 2 / 3 / 4
                    Text("Số người chơi", color = Color(0xFFCBD5E1), fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(2, 3, 4).forEach { count ->
                            FilterChip(
                                selected = maxPlayers == count,
                                onClick = { maxPlayers = count },
                                leadingIcon = { Icon(Icons.Default.Groups, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                label = { Text("$count người", fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                            )
                        }
                    }

                    // Số Bot chơi hoặc chỉ Player
                    Text(
                        text = "Số Bot / Player (Bạn + $botCount Bot + ${maxPlayers - 1 - botCount} chỗ cho Player)",
                        color = Color(0xFFCBD5E1),
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.5.sp
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items((0 until maxPlayers).toList()) { bots ->
                            FilterChip(
                                selected = botCount == bots,
                                onClick = { botCount = bots },
                                leadingIcon = {
                                    Icon(
                                        if (bots == 0) Icons.Default.Groups else Icons.Default.SmartToy,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp)
                                    )
                                },
                                label = {
                                    Text(
                                        text = if (bots == 0) "Chỉ Player" else "$bots Bot",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp
                                    )
                                }
                            )
                        }
                    }

                    // Số tiền cược
                    OutlinedTextField(
                        value = betInput,
                        onValueChange = { raw -> betInput = raw.filter { it.isDigit() }.take(10) },
                        label = { Text("Số tiền cược mỗi ván (Coin, 0 = Chơi vui)", color = Color(0xFF94A3B8)) },
                        suffix = { Text("Coin", color = Color.White, fontWeight = FontWeight.Bold) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = AmberAccent,
                            unfocusedBorderColor = Color(0xFF334155)
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(betChips) { amt ->
                            FilterChip(
                                selected = parsedBet == amt,
                                onClick = { betInput = amt.toString() },
                                label = {
                                    Text(
                                        text = if (amt == 0L) "Chơi vui (0 Coin)" else WalletRepository.formatVnd(amt),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.5.sp
                                    )
                                }
                            )
                        }
                    }

                    Button(
                        enabled = !isBusy && (parsedBet == 0L || wallet.balanceVnd >= parsedBet),
                        onClick = {
                            isBusy = true
                            scope.launch {
                                TienLenRepository.createRoom(
                                    host = currentUser,
                                    roomName = roomName,
                                    maxPlayers = maxPlayers,
                                    botCount = botCount,
                                    betAmountVnd = parsedBet
                                ).onSuccess { created ->
                                    Toast.makeText(context, "Đã tạo phòng ${created.roomCode}!", Toast.LENGTH_SHORT).show()
                                    onEnterRoom(created)
                                }.onFailure { err ->
                                    Toast.makeText(context, err.message ?: "Không thể tạo phòng", Toast.LENGTH_LONG).show()
                                }
                                isBusy = false
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (isBusy) "Đang tạo phòng..." else "TẠO PHÒNG TIẾN LÊN",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 14.sp
                        )
                    }
                }
            }
        }

        // Gia nhập phòng bằng mã
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF111827)),
                border = BorderStroke(1.dp, Color(0xFF1F2937))
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp)
                ) {
                    OutlinedTextField(
                        value = joinCode,
                        onValueChange = { joinCode = it.uppercase().filter { c -> c.isLetterOrDigit() }.take(8) },
                        placeholder = { Text("Nhập mã phòng (VD: TL1234)", color = Color(0xFF64748B), fontSize = 13.sp) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = Color(0xFF38BDF8),
                            unfocusedBorderColor = Color(0xFF334155)
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        enabled = !isBusy && joinCode.length >= 4,
                        onClick = {
                            isBusy = true
                            scope.launch {
                                TienLenRepository.joinRoomByCode(joinCode, currentUser)
                                    .onSuccess { joined -> onEnterRoom(joined) }
                                    .onFailure { err -> Toast.makeText(context, err.message ?: "Không tìm thấy phòng", Toast.LENGTH_LONG).show() }
                                isBusy = false
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.height(52.dp)
                    ) {
                        Text("Vào", fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }

        // Danh sách phòng hiện có
        item {
            Text(
                text = "Danh sách phòng Tiến Lên (${rooms.size})",
                color = Color(0xFFCBD5E1),
                fontWeight = FontWeight.ExtraBold,
                fontSize = 14.sp,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        if (rooms.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF111827))
                ) {
                    Text(
                        text = "Chưa có phòng nào đang mở. Hãy tạo phòng mới ở phía trên để chơi cùng bạn bè hoặc Bot!",
                        color = Color(0xFF94A3B8),
                        fontSize = 12.5.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(22.dp)
                    )
                }
            }
        } else {
            items(rooms, key = { it.id }) { room ->
                val alreadyIn = room.players.any { it.id == currentUser.id }
                val canJoin = alreadyIn || (room.status == "WAITING" && room.players.size < room.maxPlayers)
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF111827)),
                    border = BorderStroke(1.dp, if (alreadyIn) EmeraldPrimary.copy(alpha = 0.6f) else Color(0xFF1F2937))
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = room.roomName,
                                    color = Color.White,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 14.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Surface(shape = RoundedCornerShape(6.dp), color = Color(0xFF1E293B)) {
                                    Text(
                                        text = room.roomCode,
                                        color = Color(0xFFFDE68A),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.5.sp,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = "Người chơi: ${room.players.size}/${room.maxPlayers} • ${room.botCount} Bot • Cược: ${if (room.betAmountVnd > 0L) WalletRepository.formatVnd(room.betAmountVnd) else "Vui (0 Coin)"}",
                                color = Color(0xFF94A3B8),
                                fontSize = 11.5.sp
                            )
                            Text(
                                text = "Chủ phòng: ${room.hostName} • ${if (room.status == "WAITING") "Đang chờ" else if (room.status == "PLAYING") "Đang chơi" else "Đã kết thúc"}",
                                color = Color(0xFF64748B),
                                fontSize = 11.sp
                            )
                        }
                        Button(
                            enabled = !isBusy && canJoin,
                            onClick = {
                                isBusy = true
                                scope.launch {
                                    TienLenRepository.joinRoom(room.id, currentUser)
                                        .onSuccess { joined -> onEnterRoom(joined) }
                                        .onFailure { err -> Toast.makeText(context, err.message ?: "Không thể vào phòng", Toast.LENGTH_LONG).show() }
                                    isBusy = false
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (alreadyIn) EmeraldPrimary else Color(0xFF2563EB)
                            ),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = if (alreadyIn) "Vào lại" else if (canJoin) "Gia nhập" else "Đầy",
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TienLenRoomTableView(
    roomId: String,
    currentUser: UserAccount,
    onLeftRoom: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current

    val room by remember(roomId) { TienLenRepository.observeRoom(roomId) }.collectAsState(initial = null)
    val chatMessages by remember(roomId) { TienLenRepository.observeRoomChat(roomId) }.collectAsState(initial = emptyList())
    val chatFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    var selectedCards by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var isActionBusy by remember { mutableStateOf(false) }
    var chatInput by remember { mutableStateOf("") }
    var isSendingChat by remember { mutableStateOf(false) }

    // Tự động điều khiển lượt của AI Bot (do Chủ phòng thực thi để tránh xung đột)
    LaunchedEffect(room?.status, room?.currentTurnIndex, room?.updatedAt) {
        val r = room ?: return@LaunchedEffect
        if (r.status != "PLAYING") return@LaunchedEffect
        if (r.hostId != currentUser.id) return@LaunchedEffect
        val curPlayer = r.players.getOrNull(r.currentTurnIndex) ?: return@LaunchedEffect
        if (!curPlayer.isBot) return@LaunchedEffect

        delay(950L)
        val move = TienLenEngine.chooseBotMove(curPlayer.hand, r.tableCards)
        if (move.isNotEmpty()) {
            TienLenRepository.playCards(r, r.currentTurnIndex, move)
        } else if (r.tableCards.isNotEmpty()) {
            TienLenRepository.passTurn(r, r.currentTurnIndex)
        } else if (curPlayer.hand.isNotEmpty()) {
            TienLenRepository.playCards(r, r.currentTurnIndex, listOf(curPlayer.hand.first()))
        }
    }

    val activeRoom = room
    if (activeRoom == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Phòng đã đóng hoặc đang tải...", color = Color(0xFF94A3B8))
                Button(onClick = onLeftRoom) { Text("Quay lại sảnh") }
            }
        }
        return
    }

    val mySeatIndex = activeRoom.players.indexOfFirst { it.id == currentUser.id }
    val myPlayer = activeRoom.players.getOrNull(mySeatIndex)
    val isHost = activeRoom.hostId == currentUser.id
    val isMyTurn = activeRoom.status == "PLAYING" && mySeatIndex >= 0 && mySeatIndex == activeRoom.currentTurnIndex
    val opponents = activeRoom.players.mapIndexedNotNull { idx, p -> if (idx == mySeatIndex) null else idx to p }

    // Tự xóa các lá không còn trên tay
    LaunchedEffect(myPlayer?.hand) {
        val handSet = myPlayer?.hand?.toSet() ?: emptySet()
        selectedCards = selectedCards.intersect(handSet)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Header phòng
        item {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF111827)),
                border = BorderStroke(1.dp, Color(0xFF1F2937))
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(activeRoom.roomName, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 14.5.sp)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Surface(
                                onClick = {
                                    clipboard.setText(AnnotatedString(activeRoom.roomCode))
                                    Toast.makeText(context, "Đã sao chép mã phòng ${activeRoom.roomCode}", Toast.LENGTH_SHORT).show()
                                },
                                shape = RoundedCornerShape(6.dp),
                                color = Color(0xFF1E293B)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text("Mã: ${activeRoom.roomCode}", color = Color(0xFFFDE68A), fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                    Icon(Icons.Default.ContentCopy, contentDescription = null, tint = Color(0xFFFDE68A), modifier = Modifier.size(12.dp))
                                }
                            }
                            Text(
                                text = "Cược: ${if (activeRoom.betAmountVnd > 0L) WalletRepository.formatVnd(activeRoom.betAmountVnd) else "Vui"}",
                                color = EmeraldPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.5.sp
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                TienLenRepository.leaveRoom(activeRoom, currentUser.id)
                                onLeftRoom()
                            }
                        },
                        border = BorderStroke(1.dp, DangerRed.copy(alpha = 0.6f)),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null, tint = DangerRed, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Rời", color = DangerRed, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }
        }

        // Bàn bài xanh lục
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                border = BorderStroke(1.5.dp, Color(0xFF10B981).copy(alpha = 0.5f))
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(listOf(Color(0xFF064E3B), Color(0xFF065F46), Color(0xFF022C22)))
                        )
                        .padding(14.dp)
                ) {
                    // Đối thủ
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        opponents.forEach { (idx, opp) ->
                            val isTurn = activeRoom.status == "PLAYING" && activeRoom.currentTurnIndex == idx
                            OpponentSeatBadge(
                                player = opp,
                                totalPlayers = activeRoom.players.size,
                                isTurn = isTurn,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    // Khu vực giữa bàn
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color.Black.copy(alpha = 0.25f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 126.dp)
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp)
                        ) {
                            when (activeRoom.status) {
                                "WAITING" -> {
                                    Text(
                                        text = "Đang chờ đủ người (${activeRoom.players.size}/${activeRoom.maxPlayers})",
                                        color = Color(0xFFFDE68A),
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 14.sp
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = "Chia sẻ mã ${activeRoom.roomCode} cho bạn bè vào phòng hoặc bấm Bắt đầu ngay khi có từ 2 người.",
                                        color = Color(0xFFD1FAE5),
                                        fontSize = 11.5.sp,
                                        textAlign = TextAlign.Center
                                    )
                                    if (isHost) {
                                        Spacer(Modifier.height(10.dp))
                                        Button(
                                            enabled = !isActionBusy && activeRoom.players.size >= 2,
                                            onClick = {
                                                isActionBusy = true
                                                scope.launch {
                                                    TienLenRepository.startGame(activeRoom)
                                                        .onFailure { err ->
                                                            Toast.makeText(context, err.message ?: "Không thể bắt đầu", Toast.LENGTH_LONG).show()
                                                        }
                                                    isActionBusy = false
                                                }
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = AmberAccent)
                                        ) {
                                            Icon(Icons.Default.PlayArrow, contentDescription = null, tint = Color(0xFF111827))
                                            Spacer(Modifier.width(4.dp))
                                            Text("BẮT ĐẦU VÁN", color = Color(0xFF111827), fontWeight = FontWeight.ExtraBold)
                                        }
                                    }
                                }

                                "FINISHED" -> {
                                    val totalP = activeRoom.players.size
                                    val rankedPlayers = activeRoom.players.sortedBy { if (it.finishRank > 0) it.finishRank else 99 }
                                    Text(
                                        text = "🏆 KẾT QUẢ XẾP HẠNG VÁN BÀI",
                                        color = Color(0xFFFDE047),
                                        fontWeight = FontWeight.Black,
                                        fontSize = 16.sp
                                    )
                                    if (activeRoom.betAmountVnd > 0L) {
                                        Text(
                                            text = "Tổng quỹ chia Nhất/Nhì: ${WalletRepository.formatVnd(activeRoom.distributablePotVnd.takeIf { it > 0L } ?: activeRoom.potVnd)}",
                                            color = Color(0xFF6EE7B7),
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp
                                        )
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(5.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        rankedPlayers.forEach { rp ->
                                            val rBadge = TienLenRepository.rankShortBadge(rp.finishRank, totalP)
                                            val detailText = when {
                                                activeRoom.betAmountVnd <= 0L -> "Chơi vui"
                                                rp.finishRank == 1 && totalP >= 3 -> "+${WalletRepository.formatVnd(rp.payoutVnd)} (70%)"
                                                rp.finishRank == 1 -> "+${WalletRepository.formatVnd(rp.payoutVnd)}"
                                                rp.finishRank == 2 && totalP >= 3 -> "+${WalletRepository.formatVnd(rp.payoutVnd)} (30%)"
                                                rp.finishRank == 3 && totalP == 4 -> "Hoàn ${WalletRepository.formatVnd(rp.payoutVnd)} (Mất 50%)"
                                                else -> "-${WalletRepository.formatVnd(activeRoom.betAmountVnd)} (Mất 100%)"
                                            }
                                            val detailColor = when {
                                                activeRoom.betAmountVnd <= 0L -> Color(0xFFCBD5E1)
                                                rp.finishRank == 1 || (rp.finishRank == 2 && totalP >= 3) -> Color(0xFF6EE7B7)
                                                rp.finishRank == 3 && totalP == 4 -> Color(0xFFFDE68A)
                                                else -> Color(0xFFFCA5A5)
                                            }
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = Color.Black.copy(alpha = 0.28f),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                                ) {
                                                    Text(
                                                        text = "$rBadge • ${rp.name}",
                                                        color = Color.White,
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 12.5.sp,
                                                        modifier = Modifier.weight(1f),
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        text = detailText,
                                                        color = detailColor,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        fontSize = 11.5.sp
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    if (isHost) {
                                        Spacer(Modifier.height(10.dp))
                                        Button(
                                            enabled = !isActionBusy,
                                            onClick = {
                                                isActionBusy = true
                                                scope.launch {
                                                    TienLenRepository.startGame(activeRoom)
                                                        .onFailure { err -> Toast.makeText(context, err.message ?: "Lỗi chia bài", Toast.LENGTH_LONG).show() }
                                                    isActionBusy = false
                                                }
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = AmberAccent)
                                        ) {
                                            Text("CHƠI VÁN MỚI", color = Color(0xFF111827), fontWeight = FontWeight.ExtraBold)
                                        }
                                    }
                                }

                                else -> {
                                    val turnPlayer = activeRoom.players.getOrNull(activeRoom.currentTurnIndex)
                                    Text(
                                        text = activeRoom.tableLabel.ifBlank { "Đang đánh..." },
                                        color = Color(0xFFFDE68A),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    if (activeRoom.tableCards.isEmpty()) {
                                        Text(
                                            text = "Bàn trống • Lượt của ${turnPlayer?.name ?: ""}",
                                            color = Color(0xFFA7F3D0),
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    } else {
                                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            items(activeRoom.tableCards) { c -> PlayingCardView(card = c, selected = false, compact = true, onClick = {}) }
                                        }
                                    }
                                    if (activeRoom.potVnd > 0L) {
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            text = "Tổng gà: ${WalletRepository.formatVnd(activeRoom.potVnd)}",
                                            color = Color(0xFF6EE7B7),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Bài trên tay của bạn
                    if (myPlayer != null && activeRoom.status == "PLAYING") {
                        if (myPlayer.finishRank > 0) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = EmeraldPrimary.copy(alpha = 0.22f),
                                border = BorderStroke(1.dp, EmeraldPrimary),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "🏅 Bạn đã về ${TienLenRepository.rankTitle(myPlayer.finishRank, activeRoom.players.size)}! Đang chờ các người chơi còn lại phân hạng...",
                                    color = Color(0xFF6EE7B7),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.5.sp,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        } else {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (isMyTurn) "🟢 ĐẾN LƯỢT BẠN (${myPlayer.hand.size} lá)" else "Bài của bạn (${myPlayer.hand.size} lá)",
                                    color = if (isMyTurn) Color(0xFFFDE047) else Color(0xFFD1FAE5),
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 13.sp
                                )
                                if (selectedCards.isNotEmpty()) {
                                    TextButton(
                                        onClick = { selectedCards = emptySet() },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                    ) {
                                        Text("Bỏ chọn (${selectedCards.size})", color = Color(0xFFFCA5A5), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }

                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                contentPadding = PaddingValues(top = 12.dp, bottom = 4.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                items(myPlayer.hand, key = { it }) { card ->
                                    val isSel = card in selectedCards
                                    PlayingCardView(
                                        card = card,
                                        selected = isSel,
                                        compact = false,
                                        onClick = {
                                            selectedCards = if (isSel) selectedCards - card else selectedCards + card
                                        }
                                    )
                                }
                            }

                            val chosenList = selectedCards.sorted()
                            val validMove = isMyTurn && chosenList.isNotEmpty() && TienLenEngine.canBeat(chosenList, activeRoom.tableCards)
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                OutlinedButton(
                                    enabled = isMyTurn && !isActionBusy && activeRoom.tableCards.isNotEmpty(),
                                    onClick = {
                                        isActionBusy = true
                                        scope.launch {
                                            TienLenRepository.passTurn(activeRoom, mySeatIndex)
                                                .onSuccess { selectedCards = emptySet() }
                                                .onFailure { err -> Toast.makeText(context, err.message ?: "Không thể bỏ lượt", Toast.LENGTH_SHORT).show() }
                                            isActionBusy = false
                                        }
                                    },
                                    border = BorderStroke(1.dp, Color(0xFFFCA5A5)),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(46.dp)
                                ) {
                                    Text("BỎ LƯỢT", color = Color(0xFFFCA5A5), fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                                }
                                Button(
                                    enabled = validMove && !isActionBusy,
                                    onClick = {
                                        isActionBusy = true
                                        scope.launch {
                                            TienLenRepository.playCards(activeRoom, mySeatIndex, chosenList)
                                                .onSuccess { selectedCards = emptySet() }
                                                .onFailure { err -> Toast.makeText(context, err.message ?: "Nước đi không hợp lệ", Toast.LENGTH_SHORT).show() }
                                            isActionBusy = false
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = AmberAccent),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1.3f)
                                        .height(46.dp)
                                ) {
                                    Text(
                                        text = if (chosenList.isNotEmpty()) "ĐÁNH (${TienLenEngine.comboLabel(chosenList)})" else "ĐÁNH BÀI",
                                        color = Color(0xFF111827),
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 12.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        }
                    }
                }
            }
        }

        // CHAT RIÊNG CHO PHÒNG TIẾN LÊN
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF111827)),
                border = BorderStroke(1.dp, Color(0xFF1F2937))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Chat, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(18.dp))
                        Text(
                            text = "Chat phòng ${activeRoom.roomCode} (${chatMessages.size})",
                            color = Color.White,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 14.sp
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFF0B1120),
                        border = BorderStroke(1.dp, Color(0xFF1E293B)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 100.dp, max = 190.dp)
                    ) {
                        if (chatMessages.isEmpty()) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().padding(14.dp)) {
                                Text("Chưa có tin nhắn trong phòng này.", color = Color(0xFF64748B), fontSize = 12.sp)
                            }
                        } else {
                            LazyColumn(
                                contentPadding = PaddingValues(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(chatMessages, key = { it.id }) { m ->
                                    val mine = m.senderId == currentUser.id
                                    Row(
                                        verticalAlignment = Alignment.Top,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        UserAvatarView(avatarData = m.senderAvatar, size = 26.dp)
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Text(
                                                    text = m.senderName,
                                                    color = if (mine) EmeraldPrimary else Color(0xFF38BDF8),
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 12.sp
                                                )
                                                Text(
                                                    text = if (m.timestamp > 0L) chatFmt.format(Date(m.timestamp)) else "",
                                                    color = Color(0xFF64748B),
                                                    fontSize = 10.sp
                                                )
                                            }
                                            Text(m.content, color = Color(0xFFE2E8F0), fontSize = 12.5.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedTextField(
                            value = chatInput,
                            onValueChange = { chatInput = it.take(240) },
                            placeholder = { Text("Nhắn tin riêng trong phòng...", color = Color(0xFF64748B), fontSize = 13.sp) },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = Color(0xFF38BDF8),
                                unfocusedBorderColor = Color(0xFF334155)
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        )
                        FilledIconButton(
                            enabled = !isSendingChat && chatInput.isNotBlank(),
                            onClick = {
                                val txt = chatInput.trim()
                                if (txt.isEmpty()) return@FilledIconButton
                                isSendingChat = true
                                scope.launch {
                                    TienLenRepository.sendRoomChat(activeRoom.id, currentUser, txt)
                                        .onSuccess { chatInput = "" }
                                        .onFailure { err -> Toast.makeText(context, err.message ?: "Lỗi gửi tin", Toast.LENGTH_SHORT).show() }
                                    isSendingChat = false
                                }
                            },
                            colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color(0xFF2563EB)),
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Gửi", tint = Color.White)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OpponentSeatBadge(
    player: TienLenPlayer,
    totalPlayers: Int,
    isTurn: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = when {
            player.finishRank > 0 -> EmeraldPrimary.copy(alpha = 0.22f)
            isTurn -> Color(0xFFF59E0B).copy(alpha = 0.22f)
            else -> Color.Black.copy(alpha = 0.28f)
        },
        border = BorderStroke(
            if (isTurn || player.finishRank > 0) 2.dp else 1.dp,
            when {
                player.finishRank > 0 -> EmeraldPrimary
                isTurn -> AmberAccent
                else -> Color.White.copy(alpha = 0.14f)
            }
        ),
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier.padding(8.dp)
        ) {
            UserAvatarView(avatarData = player.avatar, size = 30.dp)
            Text(
                text = player.name,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 11.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = when {
                    player.finishRank > 0 -> TienLenRepository.rankShortBadge(player.finishRank, totalPlayers)
                    player.passed -> "Bỏ lượt"
                    player.hand.isNotEmpty() -> "${player.hand.size} lá"
                    else -> if (player.isBot) "BOT" else "Sẵn sàng"
                },
                color = when {
                    player.finishRank > 0 -> Color(0xFF6EE7B7)
                    player.passed -> Color(0xFFFCA5A5)
                    else -> Color(0xFFFDE68A)
                },
                fontWeight = FontWeight.Bold,
                fontSize = 10.5.sp
            )
        }
    }
}

@Composable
private fun PlayingCardView(
    card: Int,
    selected: Boolean,
    compact: Boolean,
    onClick: () -> Unit
) {
    val isRed = TienLenEngine.isRedSuit(card)
    val textColor = if (isRed) Color(0xFFDC2626) else Color(0xFF111827)
    val w = if (compact) 46.dp else 54.dp
    val h = if (compact) 66.dp else 78.dp

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (selected) Color(0xFFFEF9C3) else Color.White,
        shadowElevation = if (selected) 8.dp else 3.dp,
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) AmberAccent else Color(0xFFCBD5E1)),
        modifier = Modifier
            .width(w)
            .height(h)
            .offset(y = if (selected) (-10).dp else 0.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxSize()
                .padding(vertical = 5.dp, horizontal = 4.dp)
        ) {
            Text(
                text = TienLenEngine.rankLabel(card),
                color = textColor,
                fontWeight = FontWeight.Black,
                fontSize = if (compact) 14.sp else 16.sp
            )
            Text(
                text = TienLenEngine.suitSymbol(card),
                color = textColor,
                fontSize = if (compact) 19.sp else 23.sp
            )
        }
    }
}
