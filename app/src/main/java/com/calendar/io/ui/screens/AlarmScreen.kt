package com.calendar.io.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddAlarm
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calendar.io.data.AppStorage
import com.calendar.io.model.AlarmItem
import com.calendar.io.receiver.AlarmReceiver
import com.calendar.io.ui.theme.EmeraldPrimary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlarmScreen(
    storage: AppStorage,
    userId: String
) {
    val context = LocalContext.current
    var alarms by remember(userId) { mutableStateOf(storage.getAlarms(userId)) }
    var showAddDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF8FAFC))
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Báo thức ưu tiên cao", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Text("Hỗ trợ đánh thức chính xác & rung mạnh", fontSize = 12.sp, color = Color.Gray)
            }
            Button(
                onClick = { showAddDialog = true },
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
            ) {
                Icon(Icons.Default.AddAlarm, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Tạo báo thức")
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(alarms, key = { it.id }) { alarm ->
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = String.format("%02d:%02d", alarm.hour, alarm.minute),
                                fontSize = 28.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (alarm.isEnabled) Color(0xFF0F172A) else Color.Gray
                            )
                            Text(
                                text = "${alarm.label} ${if (alarm.vibrate) "• Có rung" else ""}",
                                fontSize = 13.sp,
                                color = Color.Gray
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Switch(
                                checked = alarm.isEnabled,
                                onCheckedChange = { checked ->
                                    val updated = alarms.map {
                                        if (it.id == alarm.id) it.copy(isEnabled = checked) else it
                                    }
                                    alarms = updated
                                    storage.saveAlarms(userId, updated)
                                    if (checked) {
                                        AlarmReceiver.scheduleAlarm(context, alarm.id, alarm.hour, alarm.minute, alarm.label, alarm.vibrate)
                                    } else {
                                        AlarmReceiver.cancelAlarm(context, alarm.id)
                                    }
                                }
                            )
                            IconButton(onClick = {
                                AlarmReceiver.cancelAlarm(context, alarm.id)
                                val updated = alarms.filterNot { it.id == alarm.id }
                                alarms = updated
                                storage.saveAlarms(userId, updated)
                            }) {
                                Icon(Icons.Default.Delete, contentDescription = "Xóa", tint = Color.Gray)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        val timePickerState = rememberTimePickerState(initialHour = 6, initialMinute = 30, is24Hour = true)
        var label by remember { mutableStateOf("Báo thức sáng") }
        var vibrate by remember { mutableStateOf(true) }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Đặt báo thức mới") },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    TimePicker(state = timePickerState)
                    OutlinedTextField(
                        value = label,
                        onValueChange = { label = it },
                        label = { Text("Nhãn báo thức") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Checkbox(checked = vibrate, onCheckedChange = { vibrate = it })
                        Text("Bật rung khi đổ chuông")
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val item = AlarmItem(
                        hour = timePickerState.hour,
                        minute = timePickerState.minute,
                        label = label.ifEmpty { "Báo thức" },
                        vibrate = vibrate
                    )
                    val updated = alarms + item
                    alarms = updated
                    storage.saveAlarms(userId, updated)
                    AlarmReceiver.scheduleAlarm(context, item.id, item.hour, item.minute, item.label, item.vibrate)
                    showAddDialog = false
                }) { Text("Lưu") }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text("Hủy") }
            }
        )
    }
}
