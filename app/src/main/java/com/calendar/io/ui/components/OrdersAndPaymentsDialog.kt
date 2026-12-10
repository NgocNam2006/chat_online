package com.calendar.io.ui.components

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.*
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.calendar.io.data.AppStorage
import com.calendar.io.data.FanpageItem
import com.calendar.io.data.FanpagePostItem
import com.calendar.io.data.FanpageRepository
import com.calendar.io.data.UserWallet
import com.calendar.io.data.WalletOrderItem
import com.calendar.io.data.WalletRepository
import com.calendar.io.data.WalletTransaction
import com.calendar.io.model.SocialPost
import com.calendar.io.model.UserAccount
import com.calendar.io.ui.theme.AmberAccent
import com.calendar.io.ui.theme.DangerRed
import com.calendar.io.ui.theme.EmeraldPrimary
import com.calendar.io.ui.theme.FacebookBlue
import com.calendar.io.ui.theme.IndigoPrimary
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun OrdersAndPaymentsDialog(
    storage: AppStorage,
    currentUser: UserAccount,
    allUsers: List<UserAccount>,
    allSocialPosts: List<SocialPost>,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current

    val wallet by remember(currentUser.id) { WalletRepository.observeWallet(currentUser.id) }
        .collectAsState(initial = UserWallet(userId = currentUser.id))
    val transactions by remember(currentUser.id) { WalletRepository.observeTransactions(currentUser.id) }
        .collectAsState(initial = emptyList())
    val orders by remember(currentUser.id) { WalletRepository.observeOrders(currentUser.id) }
        .collectAsState(initial = emptyList())
    val adminZaloPhone by storage.observeAdminZaloPhone().collectAsState(initial = "")
    val allPages by remember { FanpageRepository.observeAllPages() }.collectAsState(initial = emptyList())
    val allPagePosts by remember { FanpageRepository.observeAllPagePosts() }.collectAsState(initial = emptyList())

    val myPages = remember(allPages, currentUser.id) {
        allPages.filter { it.creatorId == currentUser.id || it.adminIds.contains(currentUser.id) }
    }
    val isRestricted = wallet.isMoneyRestricted()
    val dateFmt = remember { SimpleDateFormat("HH:mm dd/MM/yyyy", Locale.getDefault()) }
    val dueFmt = remember { SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()) }

    // 0: Ví & Nạp tiền | 1: Mua dịch vụ | 2: Lịch sử & Đơn hàng
    var activeTab by remember { mutableIntStateOf(0) }
    var showRepayDebtDialog by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.background,
            modifier = Modifier.fillMaxSize()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                // Header
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(horizontal = 6.dp, vertical = 8.dp)
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = "Quay lại",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                    Icon(
                        Icons.Default.AccountBalanceWallet,
                        contentDescription = null,
                        tint = EmeraldPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Đơn hàng và thanh toán",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 18.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Số dư: ${WalletRepository.formatVnd(wallet.balanceVnd)}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = EmeraldPrimary
                        )
                    }
                }

                // Tab Bar
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(bottom = 8.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        FilterChip(
                            selected = activeTab == 0,
                            onClick = { activeTab = 0 },
                            leadingIcon = { Icon(Icons.Default.AccountBalanceWallet, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text("Ví & Nạp tiền", fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                        )
                    }
                    item {
                        FilterChip(
                            selected = activeTab == 1,
                            onClick = { activeTab = 1 },
                            leadingIcon = { Icon(Icons.Default.ShoppingCart, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text("Dịch vụ Tick xanh & Buff", fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                        )
                    }
                    item {
                        FilterChip(
                            selected = activeTab == 2,
                            onClick = { activeTab = 2 },
                            leadingIcon = { Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text("Lịch sử (${transactions.size})", fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                        )
                    }
                }
                HorizontalDivider()

                when (activeTab) {
                    0 -> WalletTopUpTab(
                        currentUser = currentUser,
                        wallet = wallet,
                        isRestricted = isRestricted,
                        adminZaloPhone = adminZaloPhone,
                        dueFmt = dueFmt,
                        onOpenZalo = { storage.openAdminZalo(context, adminZaloPhone) },
                        onCopyTransferNote = { note ->
                            clipboard.setText(AnnotatedString(note))
                            Toast.makeText(context, "Đã sao chép nội dung nạp tiền!", Toast.LENGTH_SHORT).show()
                        },
                        onOpenRepayDialog = { showRepayDebtDialog = true },
                        onGoToServices = { activeTab = 1 }
                    )

                    1 -> ServicesStoreTab(
                        storage = storage,
                        currentUser = currentUser,
                        wallet = wallet,
                        isRestricted = isRestricted,
                        allUsers = allUsers,
                        allSocialPosts = allSocialPosts,
                        allPages = allPages,
                        myPages = myPages,
                        allPagePosts = allPagePosts
                    )

                    else -> WalletHistoryAndOrdersTab(
                        transactions = transactions,
                        orders = orders,
                        dateFmt = dateFmt
                    )
                }
            }
        }
    }

    if (showRepayDebtDialog && wallet.debtVnd > 0L) {
        var payInput by remember(wallet.debtVnd, wallet.balanceVnd) {
            mutableStateOf(minOf(wallet.debtVnd, wallet.balanceVnd).coerceAtLeast(0L).toString())
        }
        var isPaying by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { if (!isPaying) showRepayDebtDialog = false },
            icon = { Icon(Icons.Default.Payments, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(30.dp)) },
            title = { Text("Thanh toán nợ trả góp", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Số dư ví hiện tại: ${WalletRepository.formatVnd(wallet.balanceVnd)}\nTổng nợ cần trả: ${WalletRepository.formatVnd(wallet.debtVnd)}",
                        fontSize = 13.sp,
                        color = Color(0xFF475569)
                    )
                    OutlinedTextField(
                        value = payInput,
                        onValueChange = { raw -> payInput = raw.filter { it.isDigit() }.take(10) },
                        label = { Text("Số tiền muốn thanh toán (VNĐ)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AssistChip(
                            onClick = { payInput = minOf(wallet.debtVnd, wallet.balanceVnd).toString() },
                            label = { Text("Trả tối đa", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                        )
                        AssistChip(
                            onClick = { payInput = wallet.debtVnd.toString() },
                            label = { Text("Trả đủ nợ", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                        )
                    }
                    if (wallet.balanceVnd < wallet.debtVnd) {
                        Text(
                            "Nếu số dư chưa đủ trả hết nợ, hãy liên hệ Zalo Admin để nạp thêm tiền vào ví.",
                            fontSize = 11.5.sp,
                            color = AmberAccent
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !isPaying && (payInput.toLongOrNull() ?: 0L) > 0L,
                    onClick = {
                        val amt = payInput.toLongOrNull() ?: 0L
                        isPaying = true
                        scope.launch {
                            WalletRepository.repayDebtFromBalance(currentUser.id, amt, currentUser.displayName)
                                .onSuccess { updated ->
                                    val msg = if (updated.debtVnd == 0L) {
                                        "Đã thanh toán hết nợ! Mọi tính năng thanh toán đã được mở khóa."
                                    } else {
                                        "Đã trả ${WalletRepository.formatVnd(amt)}. Còn nợ: ${WalletRepository.formatVnd(updated.debtVnd)}"
                                    }
                                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                    showRepayDebtDialog = false
                                }
                                .onFailure { err ->
                                    Toast.makeText(context, err.message ?: "Lỗi thanh toán nợ", Toast.LENGTH_LONG).show()
                                }
                            isPaying = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                ) {
                    Text(if (isPaying) "Đang thanh toán..." else "Thanh toán ngay", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(enabled = !isPaying, onClick = { showRepayDebtDialog = false }) { Text("Hủy") }
            }
        )
    }
}

@Composable
private fun WalletTopUpTab(
    currentUser: UserAccount,
    wallet: UserWallet,
    isRestricted: Boolean,
    adminZaloPhone: String,
    dueFmt: SimpleDateFormat,
    onOpenZalo: () -> Unit,
    onCopyTransferNote: (String) -> Unit,
    onOpenRepayDialog: () -> Unit,
    onGoToServices: () -> Unit
) {
    val transferCode = "NAP ${currentUser.username.ifBlank { currentUser.id }}"

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (isRestricted) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = DangerRed.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, DangerRed.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = DangerRed, modifier = Modifier.size(24.dp))
                        Spacer(Modifier.width(10.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                "Tạm thời hạn chế tính năng liên quan đến tiền",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 14.sp,
                                color = DangerRed
                            )
                            Text(
                                "Khoản ghi nợ trả góp quảng cáo của bạn đã trễ hạn quá 1 ngày (${wallet.overdueDays()} ngày). Vui lòng thanh toán đủ ${WalletRepository.formatVnd(wallet.debtVnd)} để mở khóa lại toàn bộ dịch vụ.",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }

        // Balance Card
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(Color(0xFF0F172A), Color(0xFF1E3A8A), FacebookBlue)
                        )
                    )
                    .padding(18.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("VÍ CHAT ONLINE", color = Color.White.copy(alpha = 0.78f), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Surface(shape = RoundedCornerShape(8.dp), color = Color.White.copy(alpha = 0.16f)) {
                            Text(
                                text = "@${currentUser.username}",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    Text(
                        text = WalletRepository.formatVnd(wallet.balanceVnd),
                        color = Color.White,
                        fontSize = 30.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "Số dư khả dụng để mua Tick xanh, Buff tương tác và chạy Quảng cáo Trang",
                        color = Color.White.copy(alpha = 0.8f),
                        fontSize = 11.5.sp
                    )
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = onOpenZalo,
                            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = FacebookBlue),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.AddCard, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Nạp tiền", fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                        }
                        OutlinedButton(
                            onClick = onGoToServices,
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.6f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.ShoppingBag, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Dùng tiền", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    }
                }
            }
        }

        // Installment Debt Card (nếu có nợ)
        if (wallet.debtVnd > 0L) {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, if (isRestricted) DangerRed else AmberAccent),
                    elevation = CardDefaults.cardElevation(2.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.ReceiptLong,
                                contentDescription = null,
                                tint = if (isRestricted) DangerRed else AmberAccent
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "Dư nợ trả góp quảng cáo",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 15.sp,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                WalletRepository.formatVnd(wallet.debtVnd),
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 16.sp,
                                color = DangerRed
                            )
                        }
                        if (wallet.debtDueAt > 0L) {
                            Text(
                                text = "Hạn thanh toán: ${dueFmt.format(Date(wallet.debtDueAt))}" +
                                    if (isRestricted) " (Đã trễ hạn ${wallet.overdueDays()} ngày)" else "",
                                fontSize = 12.sp,
                                color = if (isRestricted) DangerRed else Color(0xFF64748B),
                                fontWeight = if (isRestricted) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                        Text(
                            text = "Lưu ý: Trễ hạn thanh toán quá 1 ngày sẽ tạm thời hạn chế các tính năng thanh toán, quảng cáo và mua dịch vụ cho đến khi trả đủ nợ.",
                            fontSize = 11.5.sp,
                            color = Color(0xFF64748B)
                        )
                        Button(
                            onClick = onOpenRepayDialog,
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Payments, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Thanh toán nợ từ số dư ví", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Top-up via Admin Zalo
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(2.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(shape = CircleShape, color = Color(0xFF0284C7).copy(alpha = 0.14f), modifier = Modifier.size(40.dp)) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.SupportAgent, contentDescription = null, tint = Color(0xFF0284C7))
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text("Nạp tiền qua Zalo Admin", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                            Text(
                                text = if (adminZaloPhone.isNotBlank()) "Zalo hỗ trợ: $adminZaloPhone" else "Liên hệ trực tiếp Quản trị viên để nạp tiền",
                                fontSize = 12.sp,
                                color = Color(0xFF0284C7),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    Text(
                        "Nhắn Zalo Admin kèm mã nạp bên dưới để được cộng số dư trực tiếp vào ví trong vài phút:",
                        fontSize = 12.5.sp,
                        color = Color(0xFF64748B)
                    )

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Nội dung nạp tiền:", fontSize = 11.sp, color = Color(0xFF64748B))
                                Text(transferCode, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, color = IndigoPrimary)
                            }
                            TextButton(onClick = { onCopyTransferNote(transferCode) }) {
                                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Sao chép", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                    }

                    Button(
                        onClick = onOpenZalo,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0068FF)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Chat, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Liên hệ Zalo Admin để nạp tiền", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun ServicesStoreTab(
    storage: AppStorage,
    currentUser: UserAccount,
    wallet: UserWallet,
    isRestricted: Boolean,
    allUsers: List<UserAccount>,
    allSocialPosts: List<SocialPost>,
    allPages: List<FanpageItem>,
    myPages: List<FanpageItem>,
    allPagePosts: List<FanpagePostItem>
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // --- Mua Tick xanh state ---
    var verifyForPage by remember { mutableStateOf(false) }
    var selectedVerifyPageId by remember(myPages) { mutableStateOf(myPages.firstOrNull()?.id.orEmpty()) }
    var verifyReason by remember { mutableStateOf("") }
    var isBuyingVerify by remember { mutableStateOf(false) }

    // --- Mua Buff state ---
    var buffForPage by remember { mutableStateOf(false) }
    var buffService by remember { mutableStateOf("FOLLOW") } // FOLLOW | LIKE | SHARE
    var buffQtyInput by remember { mutableStateOf("100") }
    var buffSearch by remember { mutableStateOf("") }
    var selectedTargetUserId by remember { mutableStateOf(currentUser.id) }
    var selectedTargetPostId by remember(allSocialPosts) {
        mutableStateOf(allSocialPosts.firstOrNull { it.authorId == currentUser.id }?.id ?: allSocialPosts.firstOrNull()?.id.orEmpty())
    }
    var selectedTargetPageId by remember(allPages) {
        mutableStateOf(myPages.firstOrNull()?.id ?: allPages.firstOrNull()?.id.orEmpty())
    }
    var selectedTargetPagePostId by remember(allPagePosts) {
        mutableStateOf(allPagePosts.firstOrNull()?.id.orEmpty())
    }
    var isBuyingBuff by remember { mutableStateOf(false) }

    val qty = (buffQtyInput.toIntOrNull() ?: 0).coerceAtLeast(0)
    val unitPrice = when (buffService) {
        "FOLLOW" -> WalletRepository.PRICE_PER_FOLLOW_VND
        "LIKE" -> WalletRepository.PRICE_PER_LIKE_VND
        else -> WalletRepository.PRICE_PER_SHARE_VND
    }
    val buffTotalCost = qty.toLong() * unitPrice

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (isRestricted) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = DangerRed.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, DangerRed.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "Tài khoản đang bị hạn chế mua dịch vụ do trễ hạn thanh toán nợ trả góp quá 1 ngày. Vui lòng thanh toán đủ ${WalletRepository.formatVnd(wallet.debtVnd)} ở tab Ví & Nạp tiền.",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = DangerRed,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }

        // 1. MUA YÊU CẦU TICK XANH
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(2.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Verified, contentDescription = null, tint = FacebookBlue, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Yêu cầu mua Tick xanh", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = FacebookBlue)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        FilterChip(
                            selected = !verifyForPage,
                            onClick = { verifyForPage = false },
                            label = { Text("User • ${WalletRepository.formatVnd(WalletRepository.PRICE_VERIFY_USER_VND)}", fontSize = 11.5.sp, fontWeight = FontWeight.Bold) },
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = verifyForPage,
                            onClick = { verifyForPage = true },
                            label = { Text("Trang • ${WalletRepository.formatVnd(WalletRepository.PRICE_VERIFY_PAGE_VND)}", fontSize = 11.5.sp, fontWeight = FontWeight.Bold) },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (verifyForPage) {
                        if (myPages.isEmpty()) {
                            Text("Bạn chưa quản lý Trang nào. Hãy tạo Trang trước để mua tick xanh cho Trang!", fontSize = 12.sp, color = DangerRed)
                        } else {
                            Text("Chọn Trang của bạn:", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(myPages, key = { it.id }) { p ->
                                    FilterChip(
                                        selected = selectedVerifyPageId == p.id,
                                        onClick = { selectedVerifyPageId = p.id },
                                        label = { Text(p.name, fontSize = 12.sp, maxLines = 1) }
                                    )
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = verifyReason,
                        onValueChange = { verifyReason = it },
                        label = { Text("Thông tin xác minh / Ghi chú") },
                        placeholder = { Text("VD: Xác minh chính chủ, thương hiệu uy tín...") },
                        minLines = 2,
                        maxLines = 3,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    val verifyPrice = if (verifyForPage) WalletRepository.PRICE_VERIFY_PAGE_VND else WalletRepository.PRICE_VERIFY_USER_VND
                    Button(
                        enabled = !isRestricted && !isBuyingVerify && (!verifyForPage || selectedVerifyPageId.isNotBlank()),
                        onClick = {
                            isBuyingVerify = true
                            scope.launch {
                                val targetPage = myPages.find { it.id == selectedVerifyPageId }
                                val res = if (verifyForPage && targetPage != null) {
                                    WalletRepository.purchaseVerificationBadge(
                                        requester = currentUser,
                                        targetType = "PAGE",
                                        targetId = targetPage.id,
                                        targetName = targetPage.name,
                                        targetAvatar = targetPage.avatarUrl,
                                        category = targetPage.category,
                                        reason = verifyReason
                                    )
                                } else {
                                    WalletRepository.purchaseVerificationBadge(
                                        requester = currentUser,
                                        targetType = "USER",
                                        targetId = currentUser.id,
                                        targetName = currentUser.displayName,
                                        targetAvatar = currentUser.avatarUrl,
                                        category = "Tài khoản cá nhân",
                                        reason = verifyReason
                                    )
                                }
                                res.onSuccess {
                                    verifyReason = ""
                                    Toast.makeText(context, "Đã thanh toán & gửi yêu cầu mua Tick xanh tới Admin!", Toast.LENGTH_LONG).show()
                                }.onFailure { err ->
                                    Toast.makeText(context, err.message ?: "Không thể thanh toán", Toast.LENGTH_LONG).show()
                                }
                                isBuyingVerify = false
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = FacebookBlue),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Verified, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (isBuyingVerify) "Đang xử lý..." else "Thanh toán ${WalletRepository.formatVnd(verifyPrice)} & Gửi yêu cầu",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // 2. MUA BUFF LIKE - FOLLOW - SHARE CHO TRANG VÀ USER
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(2.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.RocketLaunch, contentDescription = null, tint = IndigoPrimary, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Mua Buff Like • Follow • Share", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = IndigoPrimary)
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        FilterChip(
                            selected = !buffForPage,
                            onClick = { buffForPage = false },
                            leadingIcon = { Icon(Icons.Default.Person, contentDescription = null, modifier = Modifier.size(15.dp)) },
                            label = { Text("Cho Người dùng", fontWeight = FontWeight.Bold, fontSize = 12.sp) },
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = buffForPage,
                            onClick = { buffForPage = true },
                            leadingIcon = { Icon(Icons.Default.Flag, contentDescription = null, modifier = Modifier.size(15.dp)) },
                            label = { Text("Cho Trang", fontWeight = FontWeight.Bold, fontSize = 12.sp) },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        FilterChip(
                            selected = buffService == "FOLLOW",
                            onClick = { buffService = "FOLLOW" },
                            label = { Text("Follow (200đ)", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = buffService == "LIKE",
                            onClick = { buffService = "LIKE" },
                            label = { Text("Like (100đ)", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = buffService == "SHARE",
                            onClick = { buffService = "SHARE" },
                            label = { Text("Share (150đ)", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    OutlinedTextField(
                        value = buffSearch,
                        onValueChange = { buffSearch = it },
                        placeholder = { Text("Lọc nhanh tên người dùng, Trang hoặc nội dung bài...") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Target selector chips
                    val q = buffSearch.trim()
                    if (!buffForPage && buffService == "FOLLOW") {
                        val list = allUsers.filter { q.isBlank() || it.displayName.contains(q, true) || it.username.contains(q, true) }.take(20)
                        Text("Chọn tài khoản nhận Follow:", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(list, key = { it.id }) { u ->
                                FilterChip(
                                    selected = selectedTargetUserId == u.id,
                                    onClick = { selectedTargetUserId = u.id },
                                    label = { Text("${u.displayName} (@${u.username})", fontSize = 11.5.sp, maxLines = 1) }
                                )
                            }
                        }
                    } else if (!buffForPage) {
                        val list = allSocialPosts.filter { q.isBlank() || it.authorName.contains(q, true) || it.content.contains(q, true) }.take(20)
                        Text("Chọn bài viết Người dùng:", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        if (list.isEmpty()) {
                            Text("Chưa có bài viết nào phù hợp.", fontSize = 12.sp, color = Color(0xFF64748B))
                        } else {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(list, key = { it.id }) { p ->
                                    val preview = p.content.ifBlank { "[Ảnh]" }.take(22)
                                    FilterChip(
                                        selected = selectedTargetPostId == p.id,
                                        onClick = { selectedTargetPostId = p.id },
                                        label = { Text("${p.authorName}: $preview", fontSize = 11.5.sp, maxLines = 1) }
                                    )
                                }
                            }
                        }
                    } else if (buffService == "FOLLOW") {
                        val list = allPages.filter { q.isBlank() || it.name.contains(q, true) || it.category.contains(q, true) }.take(20)
                        Text("Chọn Trang nhận Follow:", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        if (list.isEmpty()) {
                            Text("Chưa có Trang nào.", fontSize = 12.sp, color = Color(0xFF64748B))
                        } else {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(list, key = { it.id }) { pg ->
                                    FilterChip(
                                        selected = selectedTargetPageId == pg.id,
                                        onClick = { selectedTargetPageId = pg.id },
                                        label = { Text(pg.name, fontSize = 11.5.sp, maxLines = 1) }
                                    )
                                }
                            }
                        }
                    } else {
                        val list = allPagePosts.filter { q.isBlank() || it.pageName.contains(q, true) || it.content.contains(q, true) }.take(20)
                        Text("Chọn bài viết của Trang:", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        if (list.isEmpty()) {
                            Text("Chưa có bài viết Trang nào.", fontSize = 12.sp, color = Color(0xFF64748B))
                        } else {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(list, key = { it.id }) { pp ->
                                    val preview = pp.content.ifBlank { "[Ảnh Trang]" }.take(22)
                                    FilterChip(
                                        selected = selectedTargetPagePostId == pp.id,
                                        onClick = { selectedTargetPagePostId = pp.id },
                                        label = { Text("${pp.pageName}: $preview", fontSize = 11.5.sp, maxLines = 1) }
                                    )
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = buffQtyInput,
                        onValueChange = { raw -> buffQtyInput = raw.filter { it.isDigit() }.take(7) },
                        label = { Text("Số lượng cần buff") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        listOf("50", "100", "500", "1000").forEach { preset ->
                            AssistChip(
                                onClick = { buffQtyInput = preset },
                                label = { Text(preset, fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = IndigoPrimary.copy(alpha = 0.08f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(12.dp)
                        ) {
                            Text("Tổng thanh toán:", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Text(
                                WalletRepository.formatVnd(buffTotalCost),
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 16.sp,
                                color = IndigoPrimary
                            )
                        }
                    }

                    Button(
                        enabled = !isRestricted && !isBuyingBuff && qty > 0,
                        onClick = {
                            val (tId, tName) = when {
                                !buffForPage && buffService == "FOLLOW" -> {
                                    val u = allUsers.find { it.id == selectedTargetUserId }
                                    selectedTargetUserId to (u?.displayName ?: selectedTargetUserId)
                                }
                                !buffForPage -> {
                                    val p = allSocialPosts.find { it.id == selectedTargetPostId }
                                    selectedTargetPostId to (p?.let { "Bài của ${it.authorName}" } ?: selectedTargetPostId)
                                }
                                buffService == "FOLLOW" -> {
                                    val pg = allPages.find { it.id == selectedTargetPageId }
                                    selectedTargetPageId to (pg?.name ?: selectedTargetPageId)
                                }
                                else -> {
                                    val pp = allPagePosts.find { it.id == selectedTargetPagePostId }
                                    selectedTargetPagePostId to (pp?.let { "Bài Trang ${it.pageName}" } ?: selectedTargetPagePostId)
                                }
                            }
                            if (tId.isBlank()) {
                                Toast.makeText(context, "Vui lòng chọn đối tượng cần buff!", Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            isBuyingBuff = true
                            scope.launch {
                                WalletRepository.purchaseBuffService(
                                    buyer = currentUser,
                                    storage = storage,
                                    isPageTarget = buffForPage,
                                    serviceType = buffService,
                                    targetId = tId,
                                    targetName = tName,
                                    quantity = qty
                                ).onSuccess {
                                    Toast.makeText(context, "Thanh toán & Buff +$qty thành công!", Toast.LENGTH_LONG).show()
                                }.onFailure { err ->
                                    Toast.makeText(context, err.message ?: "Lỗi thanh toán buff", Toast.LENGTH_LONG).show()
                                }
                                isBuyingBuff = false
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.RocketLaunch, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (isBuyingBuff) "Đang xử lý..." else "Thanh toán ${WalletRepository.formatVnd(buffTotalCost)} & Buff ngay",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WalletHistoryAndOrdersTab(
    transactions: List<WalletTransaction>,
    orders: List<WalletOrderItem>,
    dateFmt: SimpleDateFormat
) {
    var subMode by remember { mutableIntStateOf(0) } // 0: Lịch sử tiền | 1: Đơn hàng

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                FilterChip(
                    selected = subMode == 0,
                    onClick = { subMode = 0 },
                    label = { Text("Lịch sử cộng / trừ tiền (${transactions.size})", fontWeight = FontWeight.Bold, fontSize = 12.sp) },
                    modifier = Modifier.weight(1f)
                )
                FilterChip(
                    selected = subMode == 1,
                    onClick = { subMode = 1 },
                    label = { Text("Đơn hàng (${orders.size})", fontWeight = FontWeight.Bold, fontSize = 12.sp) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        if (subMode == 0) {
            if (transactions.isEmpty()) {
                item {
                    Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Box(modifier = Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
                            Text("Chưa có giao dịch cộng / trừ tiền nào.", fontSize = 13.sp, color = Color(0xFF64748B))
                        }
                    }
                }
            } else {
                items(transactions, key = { it.id }) { tx ->
                    val isPlus = tx.type == "CREDIT"
                    val isDebtAdd = tx.type == "DEBT_ADD"
                    val isDebtRepay = tx.type == "DEBT_REPAY"
                    val color = when {
                        isPlus -> EmeraldPrimary
                        isDebtAdd -> AmberAccent
                        isDebtRepay -> FacebookBlue
                        else -> DangerRed
                    }
                    val sign = when {
                        isPlus -> "+"
                        isDebtAdd -> "Nợ +"
                        isDebtRepay -> "Trả nợ -"
                        else -> "-"
                    }
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(1.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = color.copy(alpha = 0.14f),
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = when {
                                            isPlus -> Icons.Default.AddCircle
                                            isDebtAdd -> Icons.Default.ReceiptLong
                                            isDebtRepay -> Icons.Default.Payments
                                            else -> Icons.Default.RemoveCircle
                                        },
                                        contentDescription = null,
                                        tint = color,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(tx.title.ifBlank { tx.type }, fontWeight = FontWeight.Bold, fontSize = 13.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (tx.note.isNotBlank()) {
                                    Text(tx.note, fontSize = 11.5.sp, color = Color(0xFF64748B), maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                                Text(
                                    text = "${if (tx.timestamp > 0L) dateFmt.format(Date(tx.timestamp)) else ""} • Số dư sau: ${WalletRepository.formatVnd(tx.balanceAfterVnd)}",
                                    fontSize = 10.5.sp,
                                    color = Color(0xFF94A3B8)
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "$sign${WalletRepository.formatVnd(tx.amountVnd)}",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 13.5.sp,
                                color = color
                            )
                        }
                    }
                }
            }
        } else {
            if (orders.isEmpty()) {
                item {
                    Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Box(modifier = Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
                            Text("Bạn chưa có đơn hàng dịch vụ nào.", fontSize = 13.sp, color = Color(0xFF64748B))
                        }
                    }
                }
            } else {
                items(orders, key = { it.id }) { ord ->
                    val isInstallment = ord.paymentMode == "INSTALLMENT"
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(1.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = ord.serviceDetail.ifBlank { ord.orderType },
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.5.sp,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = WalletRepository.formatVnd(ord.amountVnd),
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 14.sp,
                                    color = if (isInstallment) AmberAccent else FacebookBlue
                                )
                            }
                            Text("Mục tiêu: ${ord.targetName}", fontSize = 12.sp, color = Color(0xFF475569))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (isInstallment) AmberAccent.copy(alpha = 0.15f) else EmeraldPrimary.copy(alpha = 0.15f)
                                ) {
                                    Text(
                                        text = if (isInstallment) "TRẢ GÓP" else "ĐÃ THANH TOÁN",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (isInstallment) AmberAccent else EmeraldPrimary,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                Text(
                                    text = if (ord.timestamp > 0L) dateFmt.format(Date(ord.timestamp)) else "",
                                    fontSize = 11.sp,
                                    color = Color(0xFF94A3B8)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
