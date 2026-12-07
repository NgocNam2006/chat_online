package com.calendar.io.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

@Composable
fun DonateScreen() {
    val context = LocalContext.current
    val bankName = "Vietcombank"
    val bankBin = 970436 // Mã BIN chuẩn Vietcombank
    val accountNumber = "1070305973"
    val accountHolder = "HO NGOC NAM"

    var qrBitmap by remember { mutableStateOf< Bitmap? >(null) }
    var isLoadingQr by remember { mutableStateOf(true) }
    var reloadKey by remember { mutableIntStateOf(0) }

    LaunchedEffect(reloadKey) {
        isLoadingQr = true
        qrBitmap = withContext(Dispatchers.IO) {
            fetchVietQrDirect(
                acqId = bankBin,
                accountNo = accountNumber,
                accountName = accountHolder
            )
        }
        isLoadingQr = false
    }

    fun copyAccountNumber(showAppHint: Boolean = false) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("STK Vietcombank", accountNumber))
        val msg = if (showAppHint) {
            "Đã sao chép STK $accountNumber! Mở app Ngân hàng để dán."
        } else {
            "Đã sao chép STK: $accountNumber"
        }
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
    }

    val buttonGradient = Brush.horizontalGradient(
        colors = listOf(Color(0xFF6366F1), Color(0xFF14B8A6))
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(elevation = 10.dp, shape = RoundedCornerShape(26.dp)),
            shape = RoundedCornerShape(26.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    VietcombankLogo(modifier = Modifier.size(56.dp))

                    Spacer(modifier = Modifier.width(14.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = bankName,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF006A38)
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable { copyAccountNumber(false) }
                        ) {
                            Text(
                                text = "STK: $accountNumber",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF0F172A)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = "Sao chép STK",
                                tint = Color(0xFF6366F1),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = "CTK: $accountHolder",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF64748B)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                // Khung mã VietQR nhận trực tiếp từ API api.vietqr.io
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color(0xFFF1F5F9),
                    modifier = Modifier.size(220.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(14.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color.White,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                when {
                                    qrBitmap != null -> {
                                        Image(
                                            bitmap = qrBitmap!!.asImageBitmap(),
                                            contentDescription = "Mã VietQR $accountNumber",
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(6.dp)
                                        )
                                    }
                                    isLoadingQr -> {
                                        CircularProgressIndicator(
                                            color = Color(0xFF006A38),
                                            strokeWidth = 2.5.dp,
                                            modifier = Modifier.size(32.dp)
                                        )
                                    }
                                    else -> {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            modifier = Modifier
                                                .clickable { reloadKey++ }
                                                .padding(8.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Refresh,
                                                contentDescription = "Tải lại QR",
                                                tint = Color(0xFF006A38),
                                                modifier = Modifier.size(32.dp)
                                            )
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Text(
                                                text = "Chạm để tải lại mã VietQR",
                                                fontSize = 11.sp,
                                                color = Color(0xFF475569),
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = "Quét mã VietQR để tự động điền Ngân hàng & STK",
                    fontSize = 12.sp,
                    color = Color(0xFF64748B),
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(16.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .clip(RoundedCornerShape(50))
                        .background(buttonGradient)
                        .clickable {
                            copyAccountNumber(showAppHint = true)
                            val bankIntent = context.packageManager.getLaunchIntentForPackage("com.VCB")
                                ?: Intent(Intent.ACTION_VIEW, Uri.parse("https://dl.vietqr.io/pay?app=vcb&ba=1070305973@vcb"))
                            runCatching {
                                bankIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                context.startActivity(bankIntent)
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.AccountBalance,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Chuyển khoản",
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

private fun fetchVietQrDirect(
    acqId: Int,
    accountNo: String,
    accountName: String
): Bitmap? {
    // 1. Gọi trực tiếp API chính thức của VietQR (trả về ảnh Base64 chuẩn xác)
    val apiBitmap = runCatching {
        val conn = (URL("https://api.vietqr.io/v2/generate").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 10000
            readTimeout = 10000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("Accept", "application/json")
        }
        val bodyJson = JSONObject().apply {
            put("accountNo", accountNo)
            put("accountName", accountName)
            put("acqId", acqId)
            put("template", "qr_only")
        }.toString()

        conn.outputStream.use { it.write(bodyJson.toByteArray(Charsets.UTF_8)) }

        if (conn.responseCode == HttpURLConnection.HTTP_OK) {
            val responseText = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()
            val dataUrl = JSONObject(responseText)
                .optJSONObject("data")
                ?.optString("qrDataURL")
                .orEmpty()
            val base64Part = dataUrl.substringAfter("base64,", "")
            if (base64Part.isNotEmpty()) {
                val decodedBytes = Base64.decode(base64Part, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(decodedBytes, 0, decodedBytes.size)
            } else null
        } else {
            conn.disconnect()
            null
        }
    }.getOrNull()

    if (apiBitmap != null) return apiBitmap

    // 2. Dự phòng: tải trực tiếp ảnh PNG từ img.vietqr.io
    return runCatching {
        val fallbackUrl = "https://img.vietqr.io/image/$acqId-$accountNo-qr_only.png"
        val conn = (URL(fallbackUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10000
            readTimeout = 10000
            setRequestProperty("User-Agent", "Mozilla/5.0")
        }
        if (conn.responseCode == HttpURLConnection.HTTP_OK) {
            conn.inputStream.use { BitmapFactory.decodeStream(it) }.also { conn.disconnect() }
        } else {
            conn.disconnect()
            null
        }
    }.getOrNull()
}

@Composable
private fun VietcombankLogo(modifier: Modifier = Modifier) {
    val vcbDarkGreen = Color(0xFF006A38)
    val vcbMidGreen = Color(0xFF1E9B4B)
    val vcbLightGreen = Color(0xFF7AC143)

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        // 1. Mảng cánh trái tạo khối chữ V (xanh vừa sang xanh đậm)
        val leftWing = Path().apply {
            moveTo(w * 0.14f, h * 0.24f)
            cubicTo(
                w * 0.10f, h * 0.14f,
                w * 0.28f, h * 0.12f,
                w * 0.36f, h * 0.24f
            )
            lineTo(w * 0.50f, h * 0.56f)
            lineTo(w * 0.50f, h * 0.88f)
            cubicTo(
                w * 0.34f, h * 0.72f,
                w * 0.18f, h * 0.44f,
                w * 0.14f, h * 0.24f
            )
            close()
        }
        drawPath(
            path = leftWing,
            brush = Brush.linearGradient(
                colors = listOf(vcbMidGreen, vcbDarkGreen),
                start = Offset(w * 0.15f, h * 0.15f),
                end = Offset(w * 0.50f, h * 0.88f)
            )
        )

        // 2. Mảng cánh phải tạo khối chữ V (xanh chuối sáng sang xanh đậm)
        val rightWing = Path().apply {
            moveTo(w * 0.86f, h * 0.24f)
            cubicTo(
                w * 0.90f, h * 0.14f,
                w * 0.72f, h * 0.12f,
                w * 0.64f, h * 0.24f
            )
            lineTo(w * 0.50f, h * 0.56f)
            lineTo(w * 0.50f, h * 0.88f)
            cubicTo(
                w * 0.66f, h * 0.72f,
                w * 0.82f, h * 0.44f,
                w * 0.86f, h * 0.24f
            )
            close()
        }
        drawPath(
            path = rightWing,
            brush = Brush.linearGradient(
                colors = listOf(vcbLightGreen, vcbMidGreen, vcbDarkGreen),
                start = Offset(w * 0.85f, h * 0.15f),
                end = Offset(w * 0.50f, h * 0.88f)
            )
        )

        // 3. Mảng sáng đan chéo ở đỉnh nhọn chữ V phía trên tạo hiệu ứng 3D
        val topAccent = Path().apply {
            moveTo(w * 0.36f, h * 0.24f)
            quadraticBezierTo(w * 0.50f, h * 0.32f, w * 0.64f, h * 0.24f)
            lineTo(w * 0.50f, h * 0.56f)
            close()
        }
        drawPath(
            path = topAccent,
            color = vcbLightGreen.copy(alpha = 0.85f)
        )
    }
}
