package com.calendar.io.util

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class GithubReleaseInfo(
    val currentVersion: String,
    val latestVersion: String,
    val releaseTitle: String,
    val releaseNotes: String,
    val htmlUrl: String,
    val apkDownloadUrl: String?,
    val hasUpdate: Boolean
)

object GithubUpdateChecker {
    private const val LATEST_RELEASE_API =
        "https://api.github.com/repos/NgocNam2006/chat_online/releases/latest"
    const val RELEASES_PAGE_URL =
        "https://github.com/NgocNam2006/chat_online/releases"

    fun getCurrentAppVersion(context: Context): String {
        return runCatching {
            val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
            pkgInfo.versionName?.takeIf { it.isNotBlank() } ?: "1.0"
        }.getOrDefault("1.0")
    }

    suspend fun checkForUpdate(context: Context): Result<GithubReleaseInfo> =
        withContext(Dispatchers.IO) {
            try {
                val currentVer = getCurrentAppVersion(context)
                val conn = (URL(LATEST_RELEASE_API).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 8000
                    readTimeout = 8000
                    setRequestProperty("Accept", "application/vnd.github+json")
                    setRequestProperty("User-Agent", "ChatOnline-Android-App")
                }

                val responseCode = conn.responseCode
                if (responseCode == 404) {
                    conn.disconnect()
                    return@withContext Result.success(
                        GithubReleaseInfo(
                            currentVersion = currentVer,
                            latestVersion = currentVer,
                            releaseTitle = "Chưa có bản Release nào",
                            releaseNotes = "Kho lưu trữ GitHub chưa phát hành bản Release công khai nào.",
                            htmlUrl = RELEASES_PAGE_URL,
                            apkDownloadUrl = null,
                            hasUpdate = false
                        )
                    )
                }

                if (responseCode !in 200..299) {
                    conn.disconnect()
                    return@withContext Result.failure(
                        Exception("Không thể kết nối máy chủ GitHub (HTTP $responseCode)")
                    )
                }

                val jsonText = conn.inputStream.bufferedReader().use { it.readText() }
                conn.disconnect()

                val json = JSONObject(jsonText)
                val tagName = json.optString("tag_name", "").trim()
                val name = json.optString("name", tagName).trim().ifEmpty { tagName }
                val body = json.optString("body", "").trim()
                val htmlUrl = json.optString("html_url", RELEASES_PAGE_URL)
                    .ifBlank { RELEASES_PAGE_URL }

                var apkUrl: String? = null
                val assets = json.optJSONArray("assets")
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val item = assets.optJSONObject(i) ?: continue
                        val fileName = item.optString("name", "")
                        val dlUrl = item.optString("browser_download_url", "")
                        if (fileName.endsWith(".apk", ignoreCase = true) && dlUrl.isNotBlank()) {
                            apkUrl = dlUrl
                            break
                        }
                    }
                }

                val latestClean = tagName.ifEmpty { name }.ifEmpty { currentVer }
                val hasNewer = isNewerVersion(latestClean, currentVer)

                Result.success(
                    GithubReleaseInfo(
                        currentVersion = currentVer,
                        latestVersion = latestClean,
                        releaseTitle = name,
                        releaseNotes = body,
                        htmlUrl = htmlUrl,
                        apkDownloadUrl = apkUrl,
                        hasUpdate = hasNewer
                    )
                )
            } catch (e: Exception) {
                Result.failure(Exception(e.localizedMessage ?: "Lỗi kiểm tra cập nhật"))
            }
        }

    fun isNewerVersion(remoteVersion: String, localVersion: String): Boolean {
        val remoteParts = extractNumericParts(remoteVersion)
        val localParts = extractNumericParts(localVersion)

        if (remoteParts.isEmpty() || localParts.isEmpty()) {
            val r = remoteVersion.trim().removePrefix("v").removePrefix("V")
            val l = localVersion.trim().removePrefix("v").removePrefix("V")
            return r.isNotEmpty() && r != l
        }

        val maxLen = maxOf(remoteParts.size, localParts.size)
        for (i in 0 until maxLen) {
            val r = remoteParts.getOrElse(i) { 0 }
            val l = localParts.getOrElse(i) { 0 }
            if (r > l) return true
            if (r < l) return false
        }
        return false
    }

    private fun extractNumericParts(raw: String): List<Int> {
        val cleaned = raw.trim().removePrefix("v").removePrefix("V")
        return Regex("\\d+").findAll(cleaned).mapNotNull { it.value.toIntOrNull() }.toList()
    }

    fun openBrowserUrl(context: Context, url: String) {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }
}
