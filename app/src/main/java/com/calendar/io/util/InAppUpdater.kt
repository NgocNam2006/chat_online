package com.calendar.io.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

object InAppUpdater {

    suspend fun downloadAndInstallApk(
        context: Context,
        apkUrl: String,
        onProgress: (Int) -> Unit,
        onError: (String) -> Unit
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (!context.packageManager.canRequestPackageInstalls()) {
                onError("Vui lòng cấp quyền 'Cài đặt ứng dụng không xác định' cho app rồi thử lại!")
                val permIntent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                runCatching { context.startActivity(permIntent) }
                return
            }
        }

        val apkFile = withContext(Dispatchers.IO) {
            runCatching {
                val updateDir = File(context.cacheDir, "updates").apply {
                    if (!exists()) mkdirs()
                }
                // Xóa file cũ nếu có
                updateDir.listFiles()?.forEach { it.delete() }

                val targetFile = File(updateDir, "update_${System.currentTimeMillis()}.apk")
                val connection = (URL(apkUrl).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = true
                    connectTimeout = 15000
                    readTimeout = 30000
                    connect()
                }
                try {
                    if (connection.responseCode !in 200..299) {
                        throw Exception("Máy chủ trả về mã lỗi ${connection.responseCode}")
                    }

                    val totalBytes = connection.contentLength
                    var downloadedBytes = 0L
                    var lastPercent = -1

                    connection.inputStream.use { input ->
                        FileOutputStream(targetFile).use { output ->
                            val buffer = ByteArray(8192)
                            var bytesRead: Int
                            while (input.read(buffer).also { bytesRead = it } != -1) {
                                output.write(buffer, 0, bytesRead)
                                downloadedBytes += bytesRead
                                if (totalBytes > 0) {
                                    val percent = ((downloadedBytes * 100) / totalBytes).toInt().coerceIn(0, 100)
                                    if (percent != lastPercent) {
                                        lastPercent = percent
                                        withContext(Dispatchers.Main) {
                                            onProgress(percent)
                                        }
                                    }
                                }
                            }
                            output.flush()
                        }
                    }
                    targetFile
                } finally {
                    connection.disconnect()
                }
            }.getOrElse { err ->
                withContext(Dispatchers.Main) {
                    onError(err.localizedMessage ?: "Lỗi tải gói cập nhật")
                }
                null
            }
        } ?: return

        installApkFile(context, apkFile, onError)
    }

    private fun installApkFile(context: Context, apkFile: File, onError: (String) -> Unit) {
        runCatching {
            val contentUri: Uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(installIntent)
        }.onFailure { err ->
            onError(err.localizedMessage ?: "Không thể mở trình cài đặt APK")
        }
    }
}
