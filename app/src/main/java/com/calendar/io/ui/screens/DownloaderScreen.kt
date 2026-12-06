package com.calendar.io.ui.screens

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calendar.io.ui.theme.EmeraldPrimary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

@Composable
fun DownloaderScreen() {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    var videoUrl by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf("Dán link TikTok / Douyin để tải video không logo (No Watermark)") }
    var parsedTitle by remember { mutableStateOf<String?>(null) }
    var directNoWmUrl by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF8FAFC))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            elevation = CardDefaults.cardElevation(2.dp)
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.VideoLibrary, contentDescription = null, tint = EmeraldPrimary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Tải Video TikTok / Douyin", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(statusText, fontSize = 13.sp, color = Color(0xFF64748B))

                Spacer(modifier = Modifier.height(14.dp))

                OutlinedTextField(
                    value = videoUrl,
                    onValueChange = { videoUrl = it },
                    placeholder = { Text("https://vt.tiktok.com/...") },
                    trailingIcon = {
                        IconButton(onClick = {
                            clipboard.getText()?.text?.let { videoUrl = it }
                        }) {
                            Icon(Icons.Default.ContentPaste, contentDescription = "Dán link")
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    singleLine = true
                )

                Spacer(modifier = Modifier.height(14.dp))

                Button(
                    onClick = {
                        if (videoUrl.isBlank()) return@Button
                        isLoading = true
                        parsedTitle = null
                        directNoWmUrl = null
                        scope.launch {
                            val res = fetchNoWatermarkVideo(videoUrl.trim())
                            isLoading = false
                            if (res != null) {
                                parsedTitle = res.first
                                directNoWmUrl = res.second
                                statusText = "Đã lấy link gốc chất lượng cao thành công!"
                            } else {
                                statusText = "Không thể phân tích liên kết này. Vui lòng kiểm tra lại link!"
                            }
                        }
                    },
                    enabled = !isLoading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(color = Color.White, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        Text("Phân tích & Lấy link tải", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        if (directNoWmUrl != null) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = parsedTitle ?: "Video sẵn sàng tải",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                        maxLines = 2
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = {
                            enqueueDownload(context, directNoWmUrl!!, "TikTok_NoWM_${System.currentTimeMillis()}.mp4")
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Tải MP4 về máy (Không Watermark)")
                    }
                }
            }
        }
    }
}

private suspend fun fetchNoWatermarkVideo(rawUrl: String): Pair<String, String>? = withContext(Dispatchers.IO) {
    try {
        val encoded = URLEncoder.encode(rawUrl, "UTF-8")
        val apiUrl = URL("https://www.tikwm.com/api/?url=$encoded")
        val conn = apiUrl.openConnection() as HttpURLConnection
        conn.requestMethod = "GET"
        conn.connectTimeout = 10000
        conn.readTimeout = 10000
        val responseText = conn.inputStream.bufferedReader().use { it.readText() }
        val json = JSONObject(responseText)
        if (json.optInt("code") == 0) {
            val data = json.getJSONObject("data")
            val title = data.optString("title", "TikTok Video")
            val playUrl = data.optString("play", "")
            if (playUrl.isNotEmpty()) return@withContext Pair(title, playUrl)
        }
        null
    } catch (_: Exception) {
        null
    }
}

private fun enqueueDownload(context: Context, url: String, fileName: String) {
    try {
        val request = DownloadManager.Request(Uri.parse(url))
            .setTitle(fileName)
            .setDescription("Đang tải video từ Lịch Ngân Sách")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        dm.enqueue(request)
        Toast.makeText(context, "Đang tải xuống thư mục Downloads...", Toast.LENGTH_SHORT).show()
    } catch (e: Exception) {
        Toast.makeText(context, "Lỗi tải xuống: ${e.message}", Toast.LENGTH_SHORT).show()
    }
}
