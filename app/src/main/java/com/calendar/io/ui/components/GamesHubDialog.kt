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
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.SportsEsports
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

private data class DoDenRoundHistory(
    val roundNumber: Int,
    val dice: List<Int>,
    val total: Int,
    val isTai: Boolean
)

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
    val timeFmt = remember { SimpleDateFormat("HH:mm:ss dd/MM", Locale.getDefault()) }
    val isRestricted = wallet.isMoneyRestricted()

    var roundNumber by remember { mutableIntStateOf(1) }
    var phase by remember { mutableStateOf(DoDenPhase.BETTING) }
    var countdownSec by remember { mutableIntStateOf(7) }
    var dice by remember { mutableStateOf(listOf(3, 4, 5)) }
    var selectedSide by remember { mutableStateOf("TAI") } // "TAI" | "XIU"
    var betInput by remember { mutableStateOf("10000") }
    var betOnTai by remember { mutableLongStateOf(0L) }
    var betOnXiu by remember { mutableLongStateOf(0L) }
    var isPlacingBet by remember { mutableStateOf(false) }
    var lastSettlement by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var history by remember { mutableStateOf<List<DoDenRoundHistory>>(emptyList()) }

    val curTaiBet by rememberUpdatedState(betOnTai)
    val curXiuBet by rememberUpdatedState(betOnXiu)
    val curUserLatest by rememberUpdatedState(currentUser)

    // Vòng lặp liên tục: 7 giây đặt cược -> văng xí ngầu -> kết toán -> tự động sang phiên mới
    LaunchedEffect(Unit) {
        while (true) {
            phase = DoDenPhase.BETTING
            for (sec in 7 downTo 1) {
                countdownSec = sec
                delay(1_000L)
            }
            countdownSec = 0
            phase = DoDenPhase.ROLLING

            // Hiệu ứng văng 3 viên xí ngầu
            repeat(12) {
                dice = listOf(Random.nextInt(1, 7), Random.nextInt(1, 7), Random.nextInt(1, 7))
                delay(95L)
            }

            // Kết quả cuối cùng
            val finalDice = listOf(Random.nextInt(1, 7), Random.nextInt(1, 7), Random.nextInt(1, 7))
            val total = finalDice.sum()
            val isTai = total >= 11
            dice = finalDice
            phase = DoDenPhase.RESULT

            val rec = DoDenRoundHistory(roundNumber, finalDice, total, isTai)
            history = (listOf(rec) + history).take(16)

            val stakedTai = curTaiBet
            val stakedXiu = curXiuBet
            val totalStaked = stakedTai + stakedXiu
            if (totalStaked > 0L) {
                val winningStake = if (isTai) stakedTai else stakedXiu
                val payout = winningStake * 2L
                if (payout > 0L) {
                    WalletRepository.payoutDoDenWin(
                        user = curUserLatest,
                        payoutVnd = payout,
                        roundNumber = roundNumber,
                        dice = finalDice
                    )
                    val net = payout - totalStaked
                    val sideTxt = if (isTai) "TÀI" else "XỈU"
                    lastSettlement = true to "Phiên #$roundNumber ra $sideTxt ($total điểm) • Nhận +${WalletRepository.formatVnd(payout)} (Lãi ${if (net >= 0) "+" else ""}${WalletRepository.formatVnd(net)})"
                } else {
                    val sideTxt = if (isTai) "TÀI" else "XỈU"
                    lastSettlement = false to "Phiên #$roundNumber ra $sideTxt ($total điểm) • Thua -${WalletRepository.formatVnd(totalStaked)}"
                }
            }

            delay(2_400L)
            betOnTai = 0L
            betOnXiu = 0L
            roundNumber += 1
        }
    }

    val parsedAmount = betInput.filter { it.isDigit() }.toLongOrNull() ?: 0L
    val quickChips = remember { listOf(1_000L, 5_000L, 10_000L, 50_000L, 100_000L, 500_000L) }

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
                            text = "Trò chơi • Đỏ Đen",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 17.sp,
                            color = Color.White
                        )
                        Text(
                            text = "Tài Xỉu xí ngầu 7 giây / phiên",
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

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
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

                    // Bàn xí ngầu chính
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
                                            text = "PHIÊN #$roundNumber",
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
                                            val total = dice.sum()
                                            if (total >= 11) "KẾT QUẢ: TÀI ($total)" else "KẾT QUẢ: XỈU ($total)"
                                        }
                                    }
                                    val statusColor = when (phase) {
                                        DoDenPhase.BETTING -> if (countdownSec <= 2) Color(0xFFEF4444) else Color(0xFF10B981)
                                        DoDenPhase.ROLLING -> Color(0xFFF59E0B)
                                        DoDenPhase.RESULT -> if (dice.sum() >= 11) Color(0xFFEF4444) else Color(0xFF38BDF8)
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
                                    dice.forEach { face ->
                                        DiceCubeView(value = face, isRolling = phase == DoDenPhase.ROLLING)
                                    }
                                }

                                // Thanh đếm ngược hoặc kết quả điểm
                                if (phase == DoDenPhase.BETTING) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        LinearProgressIndicator(
                                            progress = { countdownSec / 7f },
                                            color = if (countdownSec <= 2) Color(0xFFEF4444) else Color(0xFFF59E0B),
                                            trackColor = Color.White.copy(alpha = 0.14f),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(7.dp)
                                                .clip(RoundedCornerShape(99.dp))
                                        )
                                        Text(
                                            text = "Còn $countdownSec giây để đặt cược...",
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
                                    val total = dice.sum()
                                    val isTai = total >= 11
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = if (isTai) Color(0xFFDC2626) else Color(0xFF1D4ED8),
                                        modifier = Modifier.padding(top = 2.dp)
                                    ) {
                                        Text(
                                            text = "${if (isTai) "🔴 TÀI" else "⚫ XỈU"} • ${dice.joinToString(" + ")} = $total ĐIỂM",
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

                    // Thông báo kết toán gần nhất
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

                    // Cầu lịch sử các phiên gần nhất
                    if (history.isNotEmpty()) {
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
                                        text = "Lịch sử cầu (${history.size} phiên gần nhất)",
                                        color = Color(0xFF94A3B8),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp
                                    )
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        items(history, key = { it.roundNumber }) { h ->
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

                    // 2 Cửa cược TÀI (Đỏ) & XỈU (Đen)
                    item {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            BetSideCard(
                                title = "TÀI",
                                subtitle = "11 – 18 điểm • x2",
                                placedAmount = betOnTai,
                                isSelected = selectedSide == "TAI",
                                isWinnerHighlight = phase == DoDenPhase.RESULT && dice.sum() >= 11,
                                bgColors = listOf(Color(0xFFB91C1C), Color(0xFFDC2626)),
                                onClick = { selectedSide = "TAI" },
                                modifier = Modifier.weight(1f)
                            )
                            BetSideCard(
                                title = "XỈU",
                                subtitle = "3 – 10 điểm • x2",
                                placedAmount = betOnXiu,
                                isSelected = selectedSide == "XIU",
                                isWinnerHighlight = phase == DoDenPhase.RESULT && dice.sum() <= 10,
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
                                    label = { Text("Nhập số tiền cược (VNĐ)", color = Color(0xFF94A3B8)) },
                                    suffix = { Text("đ", color = Color.White, fontWeight = FontWeight.Bold) },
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
                                        val round = roundNumber
                                        isPlacingBet = true
                                        scope.launch {
                                            WalletRepository.placeDoDenBet(
                                                user = currentUser,
                                                side = side,
                                                amountVnd = amt,
                                                roundNumber = round
                                            ).onSuccess {
                                                if (side == "TAI") betOnTai += amt else betOnXiu += amt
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

@Composable
private fun BetSideCard(
    title: String,
    subtitle: String,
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
                .padding(vertical = 16.dp, horizontal = 10.dp)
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
            Spacer(Modifier.height(4.dp))
            Surface(
                shape = RoundedCornerShape(99.dp),
                color = Color.Black.copy(alpha = 0.32f)
            ) {
                Text(
                    text = if (placedAmount > 0L) "Đã cược: ${WalletRepository.formatVnd(placedAmount)}" else "Chạm để chọn",
                    color = if (placedAmount > 0L) Color(0xFFFDE68A) else Color(0xFFCBD5E1),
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
