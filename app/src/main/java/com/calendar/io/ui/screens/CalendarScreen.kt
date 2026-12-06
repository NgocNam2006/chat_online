package com.calendar.io.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calendar.io.data.AppStorage
import com.calendar.io.model.CalendarEvent
import com.calendar.io.ui.theme.AmberAccent
import com.calendar.io.ui.theme.EmeraldPrimary
import com.calendar.io.util.LunarCalendarUtil
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun CalendarScreen(
    storage: AppStorage,
    userId: String
) {
    var currentMonth by remember { mutableStateOf(YearMonth.now()) }
    var selectedDate by remember { mutableStateOf(LocalDate.now()) }
    var events by remember(userId) { mutableStateOf(storage.getEvents(userId)) }
    var showAddDialog by remember { mutableStateOf(false) }

    val selectedLunar = remember(selectedDate) { LunarCalendarUtil.convertSolar2Lunar(selectedDate) }
    val dayEvents = remember(events, selectedDate) {
        events.filter { it.dateIso == selectedDate.toString() }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF8FAFC))
            .padding(14.dp)
    ) {
        // Month Navigation Header
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            elevation = CardDefaults.cardElevation(2.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { currentMonth = currentMonth.minusMonths(1) }) {
                        Icon(Icons.Default.ChevronLeft, contentDescription = "Tháng trước")
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "Tháng ${currentMonth.monthValue} / ${currentMonth.year}",
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp
                        )
                        Text(
                            text = "Âm lịch: ${selectedLunar.day}/${selectedLunar.month} năm ${selectedLunar.getCanChiYear()}",
                            fontSize = 12.sp,
                            color = AmberAccent,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    IconButton(onClick = { currentMonth = currentMonth.plusMonths(1) }) {
                        Icon(Icons.Default.ChevronRight, contentDescription = "Tháng sau")
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Day of Week Headers
                val daysOfWeek = listOf("T2", "T3", "T4", "T5", "T6", "T7", "CN")
                Row(modifier = Modifier.fillMaxWidth()) {
                    daysOfWeek.forEach { d ->
                        Text(
                            text = d,
                            modifier = Modifier.weight(1f),
                            textAlign = TextAlign.Center,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (d == "CN") Color.Red else Color(0xFF64748B)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Calendar Days Grid
                val firstDay = currentMonth.atDay(1)
                val offset = firstDay.dayOfWeek.value - 1
                val daysInMonth = currentMonth.lengthOfMonth()
                val totalCells = offset + daysInMonth

                LazyVerticalGrid(
                    columns = GridCells.Fixed(7),
                    modifier = Modifier.height(270.dp),
                    userScrollEnabled = false
                ) {
                    items(totalCells) { index ->
                        if (index < offset) {
                            Box(modifier = Modifier.size(42.dp))
                        } else {
                            val dayNum = index - offset + 1
                            val date = currentMonth.atDay(dayNum)
                            val lunar = LunarCalendarUtil.convertSolar2Lunar(date)
                            val isSelected = date == selectedDate
                            val isToday = date == LocalDate.now()
                            val hasEvent = events.any { it.dateIso == date.toString() }

                            Column(
                                modifier = Modifier
                                    .padding(2.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        when {
                                            isSelected -> EmeraldPrimary
                                            isToday -> EmeraldPrimary.copy(alpha = 0.14f)
                                            else -> Color.Transparent
                                        }
                                    )
                                    .clickable { selectedDate = date }
                                    .padding(vertical = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "$dayNum",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSelected) Color.White else Color(0xFF0F172A)
                                )
                                Text(
                                    text = lunar.formatShort(),
                                    fontSize = 9.sp,
                                    color = if (isSelected) Color.White.copy(alpha = 0.85f)
                                    else if (lunar.day == 1 || lunar.day == 15) AmberAccent
                                    else Color(0xFF64748B)
                                )
                                if (hasEvent) {
                                    Box(
                                        modifier = Modifier
                                            .size(4.dp)
                                            .clip(CircleShape)
                                            .background(if (isSelected) Color.White else AmberAccent)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Events Section Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Sự kiện ngày ${selectedDate.dayOfMonth}/${selectedDate.monthValue}",
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp
            )
            FilledTonalButton(onClick = { showAddDialog = true }) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Thêm sự kiện")
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (dayEvents.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Text("Chưa có sự kiện nào trong ngày này", color = Color.Gray, fontSize = 13.sp)
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(dayEvents, key = { it.id }) { ev ->
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(ev.title, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                Text("Lúc ${ev.time} • ${ev.note.ifEmpty { "Nhắc nhở lịch" }}", fontSize = 12.sp, color = Color.Gray)
                            }
                            IconButton(onClick = {
                                val updated = events.filterNot { it.id == ev.id }
                                events = updated
                                storage.saveEvents(userId, updated)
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
        var time by remember { mutableStateOf("08:30") }
        var note by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Thêm sự kiện (${selectedDate})") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Tiêu đề") })
                    OutlinedTextField(value = time, onValueChange = { time = it }, label = { Text("Giờ (HH:mm)") })
                    OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Ghi chú") })
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (title.isNotBlank()) {
                        val updated = events + CalendarEvent(
                            title = title.trim(),
                            dateIso = selectedDate.toString(),
                            time = time.trim(),
                            note = note.trim()
                        )
                        events = updated
                        storage.saveEvents(userId, updated)
                        showAddDialog = false
                    }
                }) { Text("Lưu") }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text("Hủy") }
            }
        )
    }
}
