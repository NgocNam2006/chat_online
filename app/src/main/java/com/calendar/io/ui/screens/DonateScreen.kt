package com.calendar.io.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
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
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

@Composable
fun DonateScreen() {
    val context = LocalContext.current
    val bankName = "Vietcombank"
    val accountNumber = "1070305973"
    val accountHolder = "HO NGOC NAM"
    val vietQrUrl = "https://img.vietqr.io/image/VCB-$accountNumber-qr_only.png?accountName=HO%20NGOC%20NAM"

    var qrBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isLoadingQr by remember { mutableStateOf(true) }

    LaunchedEffect(vietQrUrl) {
        isLoadingQr = true
        qrBitmap = withContext(Dispatchers.IO) {
            runCatching {
                val conn = URL(vietQrUrl).openConnection() as HttpURLConnection
                conn.connectTimeout = 8000
                conn.readTimeout = 8000
                conn.doInput = true
                conn.connect()
                conn.inputStream.use { BitmapFactory.decodeStream(it) }
            }.getOrNull()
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
                // Hàng thông tin Ngân hàng + Logo VCB + STK + CTK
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
                            color = Color(0xFF0F763E)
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

                // Khung mã VietQR bo góc xám nhạt ở giữa + logo chữ V đỏ ở tâm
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
                                                .padding(8.dp)
                                        )
                                    }
                                    isLoadingQr -> {
                                        CircularProgressIndicator(
                                            color = Color(0xFF0F763E),
                                            strokeWidth = 2.5.dp,
                                            modifier = Modifier.size(32.dp)
                                        )
                                    }
                                    else -> {
                                        Icon(
                                            imageVector = Icons.Default.QrCode2,
                                            contentDescription = null,
                                            tint = Color(0xFF0F172A),
                                            modifier = Modifier.size(140.dp)
                                        )
                                    }
                                }

                                // Huy hiệu chữ V đỏ ở chính giữa mã QR giống ảnh mẫu
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = Color.White,
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Canvas(modifier = Modifier.size(16.dp)) {
                                            val path = Path().apply {
                                                moveTo(size.width * 0.15f, size.height * 0.2f)
                                                lineTo(size.width * 0.5f, size.height * 0.85f)
                                                lineTo(size.width * 0.85f, size.height * 0.2f)
                                            }
                                            drawPath(
                                                path = path,
                                                color = Color(0xFFE11D48),
                                                style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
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

                // Nút Chuyển khoản gradient tím -> xanh ngọc bo tròn 50%
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .clip(RoundedCornerShape(50))
                        .background(buttonGradient)
                        .clickable {
                            copyAccountNumber(showAppHint = true)
                            val bankIntent = context.packageManager.getLaunchIntentForPackage("com.VCB")
                                ?: Intent(Intent.ACTION_VIEW, Uri.parse("https://dl.vietqr.io/pay?app=vcb"))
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

@Composable
private fun VietcombankLogo(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val outerTriangle = Path().apply {
            moveTo(w * 0.14f, h * 0.18f)
            cubicTo(w * 0.45f, h * 0.10f, w * 0.78f, h * 0.14f, w * 0.88f, h * 0.28f)
            cubicTo(w * 0.92f, h * 0.46f, w * 0.70f, h * 0.80f, w * 0.50f, h * 0.90f)
            cubicTo(w * 0.30f, h * 0.80f, w * 0.08f, h * 0.44f, w * 0.14f, h * 0.18f)
            close()
        }
        drawPath(
            path = outerTriangle,
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFF84CC16), Color(0xFF0F763E))
            )
        )

        val innerCutout = Path().apply {
            moveTo(w * 0.34f, h * 0.36f)
            lineTo(w * 0.68f, h * 0.36f)
            lineTo(w * 0.50f, h * 0.66f)
            close()
        }
        drawPath(path = innerCutout, color = Color.White)
    }
}
