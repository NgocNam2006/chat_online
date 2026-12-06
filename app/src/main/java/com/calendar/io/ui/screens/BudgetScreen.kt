package com.calendar.io.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calendar.io.data.AppStorage
import com.calendar.io.model.BudgetTransaction
import com.calendar.io.model.TransactionType
import com.calendar.io.ui.theme.DangerRed
import com.calendar.io.ui.theme.EmeraldPrimary
import java.text.NumberFormat
import java.time.LocalDate
import java.util.Locale

@Composable
fun BudgetScreen(
    storage: AppStorage,
    userId: String
) {
    var transactions by remember(userId) { mutableStateOf(storage.getTransactions(userId)) }
    var budgetLimit by remember(userId) { mutableLongStateOf(storage.getMonthlyBudgetLimit(userId)) }
    var showAddDialog by remember { mutableStateOf(false) }
    var showLimitDialog by remember { mutableStateOf(false) }

    val nf = remember { NumberFormat.getNumberInstance(Locale("vi", "VN")) }
    val totalIncome = transactions.filter { it.type == TransactionType.INCOME }.sumOf { it.amount }
    val totalExpense = transactions.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amount }
    val balance = totalIncome - totalExpense
    val progress = if (budgetLimit > 0) (totalExpense.toFloat() / budgetLimit.toFloat()).coerceIn(0f, 1f) else 0f

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF8FAFC))
            .padding(14.dp)
    ) {
        // Overview Card
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = EmeraldPrimary)
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Số dư hiện tại", color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp)
                    TextButton(onClick = { showLimitDialog = true }) {
                        Text("Hạn mức: ${nf.format(budgetLimit)}đ", color = Color.White, fontSize = 12.sp)
                    }
                }
                Text(
                    text = "${nf.format(balance)} VNĐ",
                    color = Color.White,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp),
                    color = if (progress > 0.85f) Color(0xFFFCA5A5) else Color.White,
                    trackColor = Color.White.copy(alpha = 0.25f)
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Thu: +${nf.format(totalIncome)}đ", color = Color(0xFFA7F3D0), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text("Chi: -${nf.format(totalExpense)}đ", color = Color(0xFFFECACA), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Lịch sử giao dịch", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Button(
                onClick = { showAddDialog = true },
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Ghi thu/chi")
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(transactions.reversed(), key = { it.id }) { tx ->
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(tx.title, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Text("${tx.category} • ${tx.dateIso}", fontSize = 12.sp, color = Color.Gray)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val isIncome = tx.type == TransactionType.INCOME
                            Text(
                                text = "${if (isIncome) "+" else "-"}${nf.format(tx.amount)}đ",
                                color = if (isIncome) EmeraldPrimary else DangerRed,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                            IconButton(onClick = {
                                val updated = transactions.filterNot { it.id == tx.id }
                                transactions = updated
                                storage.saveTransactions(userId, updated)
                            }) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "Xóa", tint = Color.Gray)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var title by remember { mutableStateOf("") }
        var amountStr by remember { mutableStateOf("") }
        var category by remember { mutableStateOf("Ăn uống") }
        var type by remember { mutableStateOf(TransactionType.EXPENSE) }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Thêm giao dịch mới") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = type == TransactionType.EXPENSE,
                            onClick = { type = TransactionType.EXPENSE },
                            label = { Text("Khoản Chi") }
                        )
                        FilterChip(
                            selected = type == TransactionType.INCOME,
                            onClick = { type = TransactionType.INCOME },
                            label = { Text("Khoản Thu") }
                        )
                    }
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Nội dung") })
                    OutlinedTextField(
                        value = amountStr,
                        onValueChange = { amountStr = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Số tiền (VNĐ)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                    OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("Hạng mục") })
                }
            },
            confirmButton = {
                Button(onClick = {
                    val amt = amountStr.toLongOrNull() ?: 0L
                    if (title.isNotBlank() && amt > 0L) {
                        val updated = transactions + BudgetTransaction(
                            title = title.trim(),
                            amount = amt,
                            category = category.trim().ifEmpty { "Khác" },
                            type = type,
                            dateIso = LocalDate.now().toString()
                        )
                        transactions = updated
                        storage.saveTransactions(userId, updated)
                        showAddDialog = false
                    }
                }) { Text("Lưu") }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text("Hủy") }
            }
        )
    }

    if (showLimitDialog) {
        var limitStr by remember { mutableStateOf(budgetLimit.toString()) }
        AlertDialog(
            onDismissRequest = { showLimitDialog = false },
            title = { Text("Cài đặt hạn mức chi tiêu") },
            text = {
                OutlinedTextField(
                    value = limitStr,
                    onValueChange = { limitStr = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Hạn mức tháng (VNĐ)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
            },
            confirmButton = {
                Button(onClick = {
                    val newLimit = limitStr.toLongOrNull() ?: budgetLimit
                    budgetLimit = newLimit
                    storage.setMonthlyBudgetLimit(userId, newLimit)
                    showLimitDialog = false
                }) { Text("Cập nhật") }
            },
            dismissButton = {
                TextButton(onClick = { showLimitDialog = false }) { Text("Hủy") }
            }
        )
    }
}
