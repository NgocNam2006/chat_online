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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.calendar.io.data.DoDenGameRepository
import com.calendar.io.data.DoDenSharedRound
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
import kotlin.random.Random

private enum class DoDenPhase { BETTING, ROLLING, RESULT }

@Composable
fun GamesHubDialog(
    currentUser: UserAccount,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val wallet by remember(currentUser.id) { WalletRepository.observeWallet(currentUser.id) }
        .collectAsState(initial = UserWallet(userId = currentUser.id))
    val allTransactions by remember(currentUser.id) { WalletRepository.observeTransactions(currentUser.id) }
        .collectAsState(initial = emptyList())
    val betHistory = remember(allTransactions) {
        allTransactions.filter { it.title.contains("Đỏ Đen", ignoreCase = true) }
    }
    val sharedHistory by remember { DoDenGameRepository.observeRecentSettledRounds(16L) }
        .collectAsState(initial = emptyList())
    val announcements by remember { DoDenGameRepository.observeAnnouncements(8L) }
        .collectAsState(initial = emptyList())
    val chatMessages by remember { DoDenGameRepository.observeGameChat(40L) }
        .collectAsState(initial = emptyList())

    val timeFmt = remember { SimpleDateFormat("HH:mm:ss dd/MM", Locale.getDefault()) }
    val chatFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val isRestricted = wallet.isMoneyRestricted()
    var activeGameTab by remember { mutableIntStateOf(0) } // 0: Đỏ Đen | 1: Tiến Lên

    var currentRoundId by remember { mutableLongStateOf(DoDenGameRepository.currentRoundId()) }
    var phase by remember { mutableStateOf(DoDenPhase.BETTING) }
    var countdownSec by remember { mutableIntStateOf(DoDenGameRepository.BETTING_SECONDS) }
    var displayDice by remember { mutableStateOf(listOf(3, 4, 5)) }
    var settledRoundId by remember { mutableLongStateOf(-1L) }

    val liveRound by remember(currentRoundId) { DoDenGameRepository.observeRound(currentRoundId) }
        .collectAsState(initial = DoDenSharedRound(roundId = currentRoundId))

    var selectedSide by remember { mutableStateOf("TAI") } // "TAI" | "XIU"
    var betInput by remember { mutableStateOf("10000") }
    var betOnTai by remember { mutableLongStateOf(0L) }
    var betOnXiu by remember { mutableLongStateOf(0L) }
    var isPlacingBet by remember { mutableStateOf(false) }
    var lastSettlement by remember { mutableStateOf<Pair<Boolean, String>?>(null) }

    var chatInput by remember { mutableStateOf("") }
    var isSendingChat by remember { mutableStateOf(false) }

    val curTaiBet by rememberUpdatedState(betOnTai)
    val curXiuBet by rememberUpdatedState(betOnXiu)
    val curUserLatest by rememberUpdatedState(currentUser)

    // Đồng hồ đồng bộ toàn cầu: mọi user đều cùng 1 phiên, cùng 7 giây đặt cược -> văng xí ngầu -> kết toán chung
    LaunchedEffect(Unit) {
        while (true) {
            val now = System.currentTimeMillis()
            val rid = DoDenGameRepository.currentRoundId(now)
            val elapsed = DoDenGameRepository.elapsedInRoundMs(now)

            if (rid != currentRoundId) {
                currentRoundId = rid
                betOnTai = 0L
                betOnXiu = 0L
            }

            val bettingMs = DoDenGameRepository.BETTING_SECONDS * 1_000L
            val rollingEndMs = bettingMs + DoDenGameRepository.ROLLING_MS

            when {
                elapsed < bettingMs -> {
                    phase = DoDenPhase.BETTING
                    val remSec = ((bettingMs - elapsed + 999L) / 1_000L).toInt().coerceIn(1, DoDenGameRepository.BETTING_SECONDS)
                    countdownSec = remSec
                    delay(120L)
                }

                elapsed < rollingEndMs -> {
                    phase = DoDenPhase.ROLLING
                    countdownSec = 0
                    displayDice = listOf(Random.nextInt(1, 7), Random.nextInt(1, 7), Random.nextInt(1, 7))
                    delay(95L)
                }

                else -> {
                    phase = DoDenPhase.RESULT
                    countdownSec = 0
                    if (settledRoundId != rid) {
                        settledRoundId = rid
                        val resultRound = DoDenGameRepository.ensureRoundDiceResult(rid).getOrNull()
                        val finalDice = resultRound?.dice ?: listOf(Random.nextInt(1, 7), Random.nextInt(1, 7), Random.nextInt(1, 7))
                        val total = finalDice.sum()
                        val isTai = total >= 11
                        displayDice = finalDice

                        val stakedTai = curTaiBet
                        val stakedXiu = curXiuBet
                        val totalStaked = stakedTai + stakedXiu
                        val shortRound = (rid % 100000L).toInt()
                        if (totalStaked > 0L) {
                            val winningStake = if (isTai) stakedTai else stakedXiu
                            val payout = winningStake * 2L
                            val sideTxt = if (isTai) "TÀI" else "XỈU"
                            if (payout > 0L) {
                                WalletRepository.payoutDoDenWin(
                                    user = curUserLatest,
                                    payoutVnd = payout,
                                    roundNumber = shortRound,
                                    dice = finalDice
                                )
                                DoDenGameRepository.announceBigWinIfEligible(
                                    user = curUserLatest,
                                    roundId = rid,
                                    side = if (isTai) "TAI" else "XIU",
                                    payoutVnd = payout
                                )
                                val net = payout - totalStaked
                                lastSettlement = true to "Phiên #$shortRound ra $sideTxt ($total điểm) • Nhận +${WalletRepository.formatVnd(payout)} (Lãi ${if (net >= 0) "+" else ""}${WalletRepository.formatVnd(net)})"
                            } else {
                                lastSettlement = false to "Phiên #$shortRound ra $sideTxt ($total điểm) • Thua -${WalletRepository.formatVnd(totalStaked)}"
                            }
                        }
                    } else if (liveRound.settled) {
                        displayDice = liveRound.dice
                    }
                    delay(200L)
                }
            }
        }
    }

    val parsedAmount = betInput.filter { it.isDigit() }.toLongOrNull() ?: 0L
    val quickChips = remember { listOf(1_000L, 5_000L, 10_000L, 50_000L, 100_000L, 500_000L) }
    val displayRoundNo = (currentRoundId % 100000L).toInt()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Surface(
            color = Color(0xFF0B1120),
            modifier = Modifier.fillMaxSize()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                // Top App Bar
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF111827))
                        .padding(horizontal = 8.dp, vertical = 10.dp)
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = "Quay lại",
                            tint = Color.White,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                    Icon(
                        Icons.Default.SportsEsports,
                        contentDescription = null,
                        tint = Color(0xFFEF4444),
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (activeGameTab == 0) "Trò chơi • Đỏ Đen Online" else "Trò chơi • Tiến Lên",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 17.sp,
                            color = Color.White
                        )
                        Text(
                            text = if (activeGameTab == 0) "Đồng bộ toàn server • 20 giây / phiên" else "Tạo phòng • 2/3/4 người • Bot & Player",
                            fontSize = 11.5.sp,
                            color = Color(0xFF94A3B8)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(99.dp),
                        color = EmeraldPrimary.copy(alpha = 0.18f),
                        border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.5f))
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Icon(
                                Icons.Default.AccountBalanceWallet,
                                contentDescription = null,
                                tint = EmeraldPrimary,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = WalletRepository.formatVnd(wallet.balanceVnd),
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 12.5.sp,
                                color = EmeraldPrimary
                            )
                        }
                    }
                }

                // Thanh chuyển trò chơi: Đỏ Đen | Tiến Lên
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF111827))
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    FilterChip(
                        selected = activeGameTab == 0,
                        onClick = { activeGameTab = 0 },
                        leadingIcon = { Icon(Icons.Default.Casino, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Đỏ Đen (Tài Xỉu)", fontWeight = FontWeight.Bold, fontSize = 12.5.sp) }
                    )
                    FilterChip(
                        selected = activeGameTab == 1,
                        onClick = { activeGameTab = 1 },
                        leadingIcon = { Icon(Icons.Default.Style, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Đánh bài Tiến Lên", fontWeight = FontWeight.Bold, fontSize = 12.5.sp) }
                    )
                }

                if (activeGameTab == 1) {
                    TienLenGameView(
                        currentUser = currentUser,
                        wallet = wallet
                    )
                } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // THÔNG BÁO TỔNG RIÊNG TRONG TRÒ CHƠI (CƯỢC / THẮNG >= 50 TRIỆU)
                    item {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                            border = BorderStroke(1.5.dp, Color(0xFFFACC15).copy(alpha = 0.65f))
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(Color(0xFF451A03), Color(0xFF78350F), Color(0xFF450A0A))
                                        )
                                    )
                                    .padding(12.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Campaign,
                                        contentDescription = null,
                                        tint = Color(0xFFFDE047),
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = "THÔNG BÁO TỔNG ĐỎ ĐEN (≥ 50.000.000 Coin)",
                                        color = Color(0xFFFDE047),
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 12.sp
                                    )
                                }
                                if (announcements.isEmpty()) {
                                    Text(
                                        text = "Chưa có đại gia nào cược hoặc thắng trên 50.000.000 Coin. Hãy là người đầu tiên lên bảng vàng!",
                                        color = Color(0xFFFEF3C7).copy(alpha = 0.85f),
                                        fontSize = 12.sp
                                    )
                                } else {
                                    announcements.take(3).forEach { ann ->
                                        val isWin = ann.type == "BIG_WIN"
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = Color.Black.copy(alpha = 0.30f),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                                                Text(
                                                    text = ann.message,
                                                    color = if (isWin) Color(0xFF86EFAC) else Color(0xFFFDE68A),
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 12.sp
                                                )
                                                if (ann.timestamp > 0L) {
                                                    Text(
                                                        text = timeFmt.format(Date(ann.timestamp)),
                                                        color = Color(0xFFFDE68A).copy(alpha = 0.65f),
                                                        fontSize = 10.sp
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (isRestricted) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = DangerRed.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, DangerRed.copy(alpha = 0.5f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(Icons.Default.Warning, contentDescription = null, tint = DangerRed)
                                    Text(
                                        text = "Tài khoản đang bị hạn chế do trễ hạn trả góp quá 1 ngày. Thanh toán đủ nợ ${WalletRepository.formatVnd(wallet.debtVnd)} để tiếp tục đặt cược.",
                                        fontSize = 12.sp,
                                        color = Color(0xFFFCA5A5),
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }

                    // Bàn xí ngầu chính (Đồng bộ toàn server)
                    item {
                        Card(
                            shape = RoundedCornerShape(22.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                            border = BorderStroke(1.5.dp, Color(0xFFF59E0B).copy(alpha = 0.45f))
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(Color(0xFF3B0A0A), Color(0xFF1F0A14), Color(0xFF0F172A))
                                        )
                                    )
                                    .padding(16.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(99.dp),
                                        color = Color.White.copy(alpha = 0.12f)
                                    ) {
                                        Text(
                                            text = "PHIÊN #$displayRoundNo",
                                            color = Color(0xFFFDE68A),
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 12.sp,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                    val statusText = when (phase) {
                                        DoDenPhase.BETTING -> "ĐANG ĐẶT CƯỢC • ${countdownSec}s"
                                        DoDenPhase.ROLLING -> "ĐANG VĂNG XÍ NGẦU..."
                                        DoDenPhase.RESULT -> {
                                            val total = displayDice.sum()
                                            if (total >= 11) "KẾT QUẢ: TÀI ($total)" else "KẾT QUẢ: XỈU ($total)"
                                        }
                                    }
                                    val statusColor = when (phase) {
                                        DoDenPhase.BETTING -> if (countdownSec <= 2) Color(0xFFEF4444) else Color(0xFF10B981)
                                        DoDenPhase.ROLLING -> Color(0xFFF59E0B)
                                        DoDenPhase.RESULT -> if (displayDice.sum() >= 11) Color(0xFFEF4444) else Color(0xFF38BDF8)
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(99.dp),
                                        color = statusColor.copy(alpha = 0.22f),
                                        border = BorderStroke(1.dp, statusColor)
                                    ) {
                                        Text(
                                            text = statusText,
                                            color = Color.White,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 12.sp,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                }

                                // 3 Viên xí ngầu
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(vertical = 8.dp)
                                ) {
                                    displayDice.forEach { face ->
                                        DiceCubeView(value = face, isRolling = phase == DoDenPhase.ROLLING)
                                    }
                                }

                                // Thanh đếm ngược 7s hoặc kết quả
                                if (phase == DoDenPhase.BETTING) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        LinearProgressIndicator(
                                            progress = { countdownSec / DoDenGameRepository.BETTING_SECONDS.toFloat() },
                                            color = if (countdownSec <= 2) Color(0xFFEF4444) else Color(0xFFF59E0B),
                                            trackColor = Color.White.copy(alpha = 0.14f),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(7.dp)
                                                .clip(RoundedCornerShape(99.dp))
                                        )
                                        Text(
                                            text = "Còn $countdownSec giây để đặt cược chung bàn...",
                                            color = Color(0xFFCBD5E1),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                } else if (phase == DoDenPhase.ROLLING) {
                                    Text(
                                        text = "🎲 Xí ngầu đang lăn...",
                                        color = Color(0xFFFDE68A),
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                } else {
                                    val total = displayDice.sum()
                                    val isTai = total >= 11
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = if (isTai) Color(0xFFDC2626) else Color(0xFF1D4ED8),
                                        modifier = Modifier.padding(top = 2.dp)
                                    ) {
                                        Text(
                                            text = "${if (isTai) "🔴 TÀI" else "⚫ XỈU"} • ${displayDice.joinToString(" + ")} = $total ĐIỂM",
                                            color = Color.White,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 15.sp,
                                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Thông báo kết toán gần nhất của bạn
                    lastSettlement?.let { (won, msg) ->
                        item {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (won) EmeraldPrimary.copy(alpha = 0.16f) else DangerRed.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, if (won) EmeraldPrimary.copy(alpha = 0.5f) else DangerRed.copy(alpha = 0.5f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = msg,
                                    color = if (won) Color(0xFF6EE7B7) else Color(0xFFFCA5A5),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.5.sp,
                                    modifier = Modifier.padding(11.dp)
                                )
                            }
                        }
                    }

                    // Cầu lịch sử chung toàn server
                    if (sharedHistory.isNotEmpty()) {
                        item {
                            Card(
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = Color(0xFF111827))
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "Lịch sử cầu chung (${sharedHistory.size} phiên gần nhất)",
                                        color = Color(0xFF94A3B8),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp
                                    )
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        items(sharedHistory, key = { it.roundId }) { h ->
                                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                Box(
                                                    contentAlignment = Alignment.Center,
                                                    modifier = Modifier
                                                        .size(28.dp)
                                                        .clip(CircleShape)
                                                        .background(if (h.isTai) Color(0xFFDC2626) else Color(0xFF1E293B))
                                                        .border(1.dp, if (h.isTai) Color(0xFFFCA5A5) else Color(0xFF64748B), CircleShape)
                                                ) {
                                                    Text(
                                                        text = if (h.isTai) "T" else "X",
                                                        color = Color.White,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        fontSize = 12.sp
                                                    )
                                                }
                                                Text(
                                                    text = "${h.total}",
                                                    color = Color(0xFF94A3B8),
                                                    fontSize = 10.sp
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 2 Cửa cược TÀI (Đỏ) & XỈU (Đen) hiển thị tổng cược toàn server
                    item {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            BetSideCard(
                                title = "TÀI",
                                subtitle = "11 – 18 điểm • x2",
                                tableTotalVnd = liveRound.totalTaiVnd,
                                tableBetsCount = liveRound.taiBetsCount,
                                placedAmount = betOnTai,
                                isSelected = selectedSide == "TAI",
                                isWinnerHighlight = phase == DoDenPhase.RESULT && displayDice.sum() >= 11,
                                bgColors = listOf(Color(0xFFB91C1C), Color(0xFFDC2626)),
                                onClick = { selectedSide = "TAI" },
                                modifier = Modifier.weight(1f)
                            )
                            BetSideCard(
                                title = "XỈU",
                                subtitle = "3 – 10 điểm • x2",
                                tableTotalVnd = liveRound.totalXiuVnd,
                                tableBetsCount = liveRound.xiuBetsCount,
                                placedAmount = betOnXiu,
                                isSelected = selectedSide == "XIU",
                                isWinnerHighlight = phase == DoDenPhase.RESULT && displayDice.sum() <= 10,
                                bgColors = listOf(Color(0xFF1E293B), Color(0xFF0F172A)),
                                onClick = { selectedSide = "XIU" },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    // Khu vực chọn mức cược + ALL IN + Đặt cược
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
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Mức cược (${if (selectedSide == "TAI") "Cửa TÀI" else "Cửa XỈU"})",
                                        color = Color.White,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 14.sp
                                    )
                                    Button(
                                        enabled = wallet.balanceVnd >= 1_000L && phase == DoDenPhase.BETTING && !isPlacingBet && !isRestricted,
                                        onClick = { betInput = wallet.balanceVnd.toString() },
                                        colors = ButtonDefaults.buttonColors(containerColor = AmberAccent),
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                        modifier = Modifier.height(34.dp)
                                    ) {
                                        Text(
                                            text = "🔥 ALL IN",
                                            color = Color(0xFF111827),
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 12.sp
                                        )
                                    }
                                }

                                OutlinedTextField(
                                    value = betInput,
                                    onValueChange = { raw -> betInput = raw.filter { it.isDigit() }.take(11) },
                                    label = { Text("Nhập số tiền cược (Coin)", color = Color(0xFF94A3B8)) },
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
                                    items(quickChips) { chip ->
                                        FilterChip(
                                            selected = parsedAmount == chip,
                                            onClick = { betInput = chip.toString() },
                                            label = {
                                                Text(
                                                    text = WalletRepository.formatVnd(chip),
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 12.sp
                                                )
                                            }
                                        )
                                    }
                                }

                                val canBet = phase == DoDenPhase.BETTING &&
                                    !isPlacingBet &&
                                    !isRestricted &&
                                    parsedAmount >= 1_000L &&
                                    wallet.balanceVnd >= parsedAmount

                                Button(
                                    enabled = canBet,
                                    onClick = {
                                        val amt = parsedAmount
                                        val side = selectedSide
                                        val rid = currentRoundId
                                        val shortNo = (rid % 100000L).toInt()
                                        isPlacingBet = true
                                        scope.launch {
                                            WalletRepository.placeDoDenBet(
                                                user = currentUser,
                                                side = side,
                                                amountVnd = amt,
                                                roundNumber = shortNo
                                            ).onSuccess {
                                                val newSideTotal = if (side == "TAI") {
                                                    betOnTai += amt
                                                    betOnTai
                                                } else {
                                                    betOnXiu += amt
                                                    betOnXiu
                                                }
                                                DoDenGameRepository.recordSharedTableBet(
                                                    user = currentUser,
                                                    roundId = rid,
                                                    side = side,
                                                    betAmountVnd = amt,
                                                    cumulativeSideBetVnd = newSideTotal
                                                )
                                                Toast.makeText(
                                                    context,
                                                    "Đã cược ${WalletRepository.formatVnd(amt)} vào cửa ${if (side == "TAI") "TÀI" else "XỈU"}!",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }.onFailure { err ->
                                                Toast.makeText(context, err.message ?: "Không thể đặt cược", Toast.LENGTH_LONG).show()
                                            }
                                            isPlacingBet = false
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (selectedSide == "TAI") Color(0xFFDC2626) else Color(0xFF2563EB)
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                ) {
                                    Icon(Icons.Default.Casino, contentDescription = null, modifier = Modifier.size(20.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = when {
                                            isPlacingBet -> "Đang đặt cược..."
                                            phase != DoDenPhase.BETTING -> "Đang khóa cược..."
                                            parsedAmount > wallet.balanceVnd -> "Số dư không đủ"
                                            else -> "ĐẶT CƯỢC ${if (selectedSide == "TAI") "TÀI" else "XỈU"} (${WalletRepository.formatVnd(parsedAmount)})"
                                        },
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 14.sp
                                    )
                                }
                            }
                        }
                    }

                    // Ô CHAT TRỰC TUYẾN CHO TRÒ CHƠI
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
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Chat,
                                        contentDescription = null,
                                        tint = Color(0xFF38BDF8),
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Phòng Chat Đỏ Đen (${chatMessages.size})",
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
                                        .heightIn(min = 110.dp, max = 210.dp)
                                ) {
                                    if (chatMessages.isEmpty()) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(16.dp)
                                        ) {
                                            Text(
                                                text = "Chưa có tin nhắn nào. Hãy giao lưu cùng người chơi khác!",
                                                color = Color(0xFF64748B),
                                                fontSize = 12.sp,
                                                textAlign = TextAlign.Center
                                            )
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
                                                    UserAvatarView(avatarData = m.senderAvatar, size = 28.dp)
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Row(
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                        ) {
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
                                                        Text(
                                                            text = m.content,
                                                            color = Color(0xFFE2E8F0),
                                                            fontSize = 12.5.sp
                                                        )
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
                                        placeholder = { Text("Nhắn tin phòng Đỏ Đen...", color = Color(0xFF64748B), fontSize = 13.sp) },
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
                                            val text = chatInput.trim()
                                            if (text.isEmpty()) return@FilledIconButton
                                            isSendingChat = true
                                            scope.launch {
                                                DoDenGameRepository.sendGameChatMessage(currentUser, text)
                                                    .onSuccess { chatInput = "" }
                                                    .onFailure { err ->
                                                        Toast.makeText(context, err.message ?: "Không thể gửi tin nhắn", Toast.LENGTH_SHORT).show()
                                                    }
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

                    // Lịch sử đặt cược của người chơi (đồng bộ realtime từ wallet_transactions)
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
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        Icons.Default.History,
                                        contentDescription = null,
                                        tint = AmberAccent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Lịch sử đặt cược (${betHistory.size})",
                                        color = Color.White,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 14.sp
                                    )
                                }
                                if (betHistory.isEmpty()) {
                                    Text(
                                        text = "Chưa có lịch sử đặt cược nào. Hãy chọn cửa TÀI hoặc XỈU để bắt đầu!",
                                        color = Color(0xFF94A3B8),
                                        fontSize = 12.sp,
                                        modifier = Modifier.padding(vertical = 8.dp)
                                    )
                                } else {
                                    betHistory.take(30).forEach { tx ->
                                        val isWin = tx.type == "CREDIT"
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = Color(0xFF0F172A),
                                            border = BorderStroke(
                                                1.dp,
                                                if (isWin) EmeraldPrimary.copy(alpha = 0.35f) else Color(0xFF1E293B)
                                            ),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 12.dp, vertical = 9.dp)
                                            ) {
                                                Column(
                                                    modifier = Modifier.weight(1f),
                                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                                ) {
                                                    Text(
                                                        text = tx.title,
                                                        color = Color.White,
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 12.5.sp
                                                    )
                                                    if (tx.note.isNotBlank()) {
                                                        Text(
                                                            text = tx.note,
                                                            color = Color(0xFF94A3B8),
                                                            fontSize = 11.5.sp
                                                        )
                                                    }
                                                    Text(
                                                        text = "${if (tx.timestamp > 0L) timeFmt.format(Date(tx.timestamp)) else ""} • Số dư sau: ${WalletRepository.formatVnd(tx.balanceAfterVnd)}",
                                                        color = Color(0xFF64748B),
                                                        fontSize = 10.5.sp
                                                    )
                                                }
                                                Spacer(Modifier.width(8.dp))
                                                Text(
                                                    text = "${if (isWin) "+" else "-"}${WalletRepository.formatVnd(tx.amountVnd)}",
                                                    color = if (isWin) EmeraldPrimary else DangerRed,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    fontSize = 13.sp
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                }
            }
        }
    }
}

@Composable
private fun BetSideCard(
    title: String,
    subtitle: String,
    tableTotalVnd: Long,
    tableBetsCount: Long,
    placedAmount: Long,
    isSelected: Boolean,
    isWinnerHighlight: Boolean,
    bgColors: List<Color>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val borderColor = when {
        isWinnerHighlight -> Color(0xFFFACC15)
        isSelected -> Color(0xFFF59E0B)
        else -> Color.White.copy(alpha = 0.16f)
    }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(if (isSelected || isWinnerHighlight) 2.5.dp else 1.dp, borderColor),
        color = Color.Transparent,
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.verticalGradient(bgColors))
                .padding(vertical = 14.dp, horizontal = 10.dp)
        ) {
            Text(
                text = title,
                color = Color.White,
                fontWeight = FontWeight.Black,
                fontSize = 26.sp
            )
            Text(
                text = subtitle,
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "Tổng bàn: ${WalletRepository.formatVnd(tableTotalVnd)} ($tableBetsCount)",
                color = Color(0xFFFDE68A),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(2.dp))
            Surface(
                shape = RoundedCornerShape(99.dp),
                color = Color.Black.copy(alpha = 0.32f)
            ) {
                Text(
                    text = if (placedAmount > 0L) "Bạn cược: ${WalletRepository.formatVnd(placedAmount)}" else "Chạm để chọn",
                    color = if (placedAmount > 0L) Color(0xFF86EFAC) else Color(0xFFCBD5E1),
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.5.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun DiceCubeView(value: Int, isRolling: Boolean) {
    val pipColor = if (value == 1 || value == 4) Color(0xFFDC2626) else Color(0xFF111827)
    val pips = when (value) {
        1 -> setOf(4)
        2 -> setOf(0, 8)
        3 -> setOf(0, 4, 8)
        4 -> setOf(0, 2, 6, 8)
        5 -> setOf(0, 2, 4, 6, 8)
        else -> setOf(0, 2, 3, 5, 6, 8)
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isRolling) Color(0xFFFEF3C7) else Color(0xFFF8FAFC),
        shadowElevation = 6.dp,
        border = BorderStroke(2.dp, if (isRolling) AmberAccent else Color(0xFFCBD5E1)),
        modifier = Modifier.size(64.dp)
    ) {
        Column(
            verticalArrangement = Arrangement.SpaceEvenly,
            modifier = Modifier
                .fillMaxSize()
                .padding(8.dp)
        ) {
            for (row in 0..2) {
                Row(
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    for (col in 0..2) {
                        val idx = row * 3 + col
                        Box(
                            modifier = Modifier
                                .size(if (value == 1 && idx == 4) 16.dp else 11.dp)
                                .clip(CircleShape)
                                .background(if (idx in pips) pipColor else Color.Transparent)
                        )
                    }
                }
            }
        }
    }
}
