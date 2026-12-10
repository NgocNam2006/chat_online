package com.calendar.io.data

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.provider.Settings
import android.util.Base64
import com.calendar.io.BuildConfig
import com.calendar.io.util.TotpHelper
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import kotlin.random.Random

data class UserSecurityMeta(
    val userId: String = "",
    val email: String = "",
    val emailVerified: Boolean = false,
    val twoFactorEnabled: Boolean = false,
    val authenticatorEnabled: Boolean = false,
    val authenticatorSecret: String = "",
    val savedLoginEnabled: Boolean = true,
    val lastPasswordChangeAt: Long = 0L,
    val updatedAt: Long = 0L
) {
    fun hasAnyTwoFactor(): Boolean = twoFactorEnabled || (authenticatorEnabled && authenticatorSecret.isNotBlank())

    fun recommendedActionsCount(): Int {
        var count = 0
        if (email.isBlank() || !emailVerified) count++
        if (!hasAnyTwoFactor()) count++
        return count
    }
}

data class LoginDeviceSession(
    val id: String = "",
    val userId: String = "",
    val deviceName: String = "",
    val androidVersion: String = "",
    val loginAt: Long = 0L,
    val isActive: Boolean = true
) {
    fun formatDeviceAndTime(): String {
        val timePart = if (loginAt > 0L) {
            SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(loginAt))
        } else {
            "--:--"
        }
        val cleanName = deviceName.ifBlank { "Thiết bị Android" }
        return "$cleanName - $timePart"
    }

    fun formatDateDetail(): String {
        if (loginAt <= 0L) return androidVersion
        val datePart = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date(loginAt))
        return if (androidVersion.isNotBlank()) "$datePart • $androidVersion" else datePart
    }
}

data class SecurityEmailLog(
    val id: String = "",
    val userId: String = "",
    val toEmail: String = "",
    val subject: String = "",
    val purpose: String = "",
    val sentAt: Long = 0L
)

private data class MailBotConfig(
    val webhookUrl: String = "",
    val smtpEmail: String = "",
    val smtpAppPassword: String = ""
)

object SecurityRepository {
    // Nạp tự động từ GitHub Actions Secrets qua BuildConfig lúc build APK (không lưu mật khẩu trong source code)
    val DEFAULT_SMTP_EMAIL: String = BuildConfig.SMTP_EMAIL.ifBlank { "Nam858307@gmail.com" }
    val DEFAULT_SMTP_APP_PASSWORD: String = BuildConfig.SMTP_APP_PASSWORD

    // Tùy chọn dự phòng nếu dùng Google Apps Script
    const val GMAIL_BOT_WEBHOOK_URL = ""

    private const val PREF_SECURITY = "chat_online_security_prefs"
    private const val KEY_DEVICE_SESSION_ID = "local_device_session_id"
    private const val KEY_SAVED_LOGIN = "local_saved_login_enabled"
    private const val OTP_EXPIRE_MS = 5L * 60L * 1000L
    private const val OTP_RESEND_COOLDOWN_MS = 45_000L

    private val db: FirebaseFirestore by lazy { FirebaseFirestore.getInstance() }

    fun isValidEmail(email: String): Boolean {
        val clean = email.trim()
        return clean.isNotEmpty() && android.util.Patterns.EMAIL_ADDRESS.matcher(clean).matches()
    }

    fun hashSecret(raw: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    /**
     * Trích xuất chính xác tên thương mại của thiết bị (vd: "Redmi Turbo 4 Pro")
     */
    @SuppressLint("PrivateApi")
    fun extractAccurateDeviceName(context: Context): String {
        val marketName = runCatching {
            val sysProps = Class.forName("android.os.SystemProperties")
            val getMethod = sysProps.getMethod("get", String::class.java, String::class.java)
            val propKeys = listOf(
                "ro.product.marketname",
                "ro.product.vendor.marketname",
                "ro.product.odm.marketname",
                "ro.oppo.market.name",
                "ro.vivo.market.name"
            )
            propKeys.firstNotNullOfOrNull { key ->
                (getMethod.invoke(null, key, "") as? String)?.trim()?.takeIf { it.isNotBlank() }
            }.orEmpty()
        }.getOrDefault("")

        if (marketName.isNotBlank()) return marketName

        val globalDeviceName = runCatching {
            Settings.Global.getString(context.contentResolver, Settings.Global.DEVICE_NAME)?.trim().orEmpty()
        }.getOrDefault("")

        if (globalDeviceName.isNotBlank() && !globalDeviceName.equals("Android", ignoreCase = true)) {
            return globalDeviceName
        }

        val btName = runCatching {
            Settings.System.getString(context.contentResolver, "bluetooth_name")?.trim().orEmpty()
        }.getOrDefault("")

        if (btName.isNotBlank()) return btName

        val model = Build.MODEL.orEmpty().trim()
        val manufacturer = Build.MANUFACTURER.orEmpty().trim()
        return when {
            model.isBlank() -> "Thiết bị Android"
            manufacturer.isBlank() -> model
            model.startsWith(manufacturer, ignoreCase = true) ||
                model.startsWith("Redmi", ignoreCase = true) ||
                model.startsWith("POCO", ignoreCase = true) ||
                model.startsWith("Galaxy", ignoreCase = true) -> model
            else -> "${manufacturer.replaceFirstChar { it.uppercase() }} $model"
        }
    }

    fun getOrCreateLocalSessionId(context: Context): String {
        val prefs = context.getSharedPreferences(PREF_SECURITY, Context.MODE_PRIVATE)
        val existing = prefs.getString(KEY_DEVICE_SESSION_ID, null)
        if (!existing.isNullOrBlank()) return existing
        val created = "dev_${System.currentTimeMillis()}_${Random.nextInt(1000, 9999)}"
        prefs.edit().putString(KEY_DEVICE_SESSION_ID, created).apply()
        return created
    }

    fun getLocalSavedLoginEnabled(context: Context): Boolean {
        return context.getSharedPreferences(PREF_SECURITY, Context.MODE_PRIVATE)
            .getBoolean(KEY_SAVED_LOGIN, true)
    }

    fun setLocalSavedLoginEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREF_SECURITY, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_SAVED_LOGIN, enabled)
            .apply()
    }

    private fun isValidAppPassword(raw: String): Boolean {
        val cleaned = raw.replace("\\s+".toRegex(), "")
        return cleaned.length == 16 && cleaned.all { it.isLetter() } && cleaned != "xxxxxxxxxxxxxxxx"
    }

    private suspend fun resolveMailBotConfig(): MailBotConfig {
        val remote = runCatching {
            val doc = db.collection("app_config").document("mail_bot").get().await()
            MailBotConfig(
                webhookUrl = doc.getString("webhookUrl").orEmpty().trim(),
                smtpEmail = doc.getString("smtpEmail").orEmpty().trim(),
                smtpAppPassword = doc.getString("smtpAppPassword").orEmpty().trim()
            )
        }.getOrDefault(MailBotConfig())

        val finalWebhook = when {
            remote.webhookUrl.startsWith("https://script.google.com/") -> remote.webhookUrl
            GMAIL_BOT_WEBHOOK_URL.startsWith("https://script.google.com/") -> GMAIL_BOT_WEBHOOK_URL.trim()
            else -> ""
        }

        val finalSmtpEmail = if (isValidEmail(remote.smtpEmail)) remote.smtpEmail else DEFAULT_SMTP_EMAIL.trim()
        val finalSmtpPass = if (isValidAppPassword(remote.smtpAppPassword)) {
            remote.smtpAppPassword
        } else {
            DEFAULT_SMTP_APP_PASSWORD.trim()
        }

        return MailBotConfig(
            webhookUrl = finalWebhook,
            smtpEmail = finalSmtpEmail,
            smtpAppPassword = finalSmtpPass
        )
    }

    // =========================================================================
    // 1. GỬI & XÁC THỰC MÃ OTP QUA GMAIL BOT (TỰ ĐỘNG ĐĂNG NHẬP SMTP)
    // =========================================================================

    suspend fun sendEmailOtpCode(
        userId: String,
        toEmail: String,
        displayName: String,
        purpose: String
    ): Result<Unit> = runCatching {
        val cleanEmail = toEmail.trim().lowercase()
        require(isValidEmail(cleanEmail)) { "Địa chỉ email không hợp lệ" }

        val config = resolveMailBotConfig()
        val hasWebhook = config.webhookUrl.startsWith("https://script.google.com/")
        val hasSmtp = isValidEmail(config.smtpEmail) && isValidAppPassword(config.smtpAppPassword)
        require(hasWebhook || hasSmtp) {
            "Chưa cấu hình Secret SMTP_APP_PASSWORD (16 chữ cái) trên GitHub Actions"
        }

        val otpDocId = hashSecret("${userId.ifBlank { cleanEmail }}_$cleanEmail")
        val otpRef = db.collection("email_otps").document(otpDocId)

        val now = System.currentTimeMillis()
        val prevSnap = runCatching { otpRef.get().await() }.getOrNull()
        val prevSentAt = prevSnap?.getLong("sentAt") ?: 0L
        if (prevSentAt > 0L && (now - prevSentAt) < OTP_RESEND_COOLDOWN_MS) {
            val waitSec = ((OTP_RESEND_COOLDOWN_MS - (now - prevSentAt)) / 1000L).coerceAtLeast(1L)
            error("Vui lòng chờ ${waitSec}s trước khi gửi lại mã")
        }

        val otpCode = Random.nextInt(100000, 999999).toString()
        val subject = "[$otpCode] Mã xác nhận $purpose"
        val cleanName = displayName.ifBlank { "Thành viên" }

        val mailSent = withContext(Dispatchers.IO) {
            if (hasSmtp) {
                sendViaGmailSmtp(
                    senderEmail = config.smtpEmail,
                    appPasswordRaw = config.smtpAppPassword,
                    toEmail = cleanEmail,
                    displayName = cleanName,
                    code = otpCode,
                    purpose = purpose,
                    subject = subject
                )
            } else {
                postToGmailBotWebhook(
                    webhookUrl = config.webhookUrl,
                    toEmail = cleanEmail,
                    code = otpCode,
                    displayName = cleanName,
                    purpose = purpose,
                    subject = subject
                )
            }
        }
        if (mailSent.isFailure) {
            throw mailSent.exceptionOrNull() ?: IllegalStateException("Gửi email thất bại")
        }

        otpRef.set(
            mapOf(
                "userId" to userId,
                "email" to cleanEmail,
                "codeHash" to hashSecret(otpCode),
                "purpose" to purpose,
                "sentAt" to now,
                "expiresAt" to (now + OTP_EXPIRE_MS),
                "used" to false
            )
        ).await()

        if (userId.isNotBlank()) {
            val logRef = db.collection("user_email_logs").document()
            logRef.set(
                mapOf(
                    "id" to logRef.id,
                    "userId" to userId,
                    "toEmail" to cleanEmail,
                    "subject" to "Mã xác nhận $purpose",
                    "purpose" to purpose,
                    "sentAt" to now
                )
            ).await()
        }
    }

    suspend fun verifyEmailOtpCode(
        userId: String,
        email: String,
        inputCode: String
    ): Result<Unit> = runCatching {
        val cleanEmail = email.trim().lowercase()
        val cleanCode = inputCode.trim()
        require(cleanCode.length == 6 && cleanCode.all { it.isDigit() }) {
            "Mã xác nhận phải gồm đúng 6 chữ số"
        }

        val otpDocId = hashSecret("${userId.ifBlank { cleanEmail }}_$cleanEmail")
        val otpRef = db.collection("email_otps").document(otpDocId)
        val snap = otpRef.get().await()
        require(snap.exists()) { "Không tìm thấy mã xác nhận. Vui lòng bấm gửi lại mã!" }

        val used = snap.getBoolean("used") ?: false
        require(!used) { "Mã xác nhận này đã được sử dụng" }

        val expiresAt = snap.getLong("expiresAt") ?: 0L
        require(System.currentTimeMillis() <= expiresAt) {
            "Mã xác nhận đã hết hạn (quá 5 phút). Vui lòng gửi mã mới!"
        }

        val savedHash = snap.getString("codeHash").orEmpty()
        require(savedHash == hashSecret(cleanCode)) { "Mã xác nhận không chính xác" }

        otpRef.update("used", true).await()
    }

    private fun postToGmailBotWebhook(
        webhookUrl: String,
        toEmail: String,
        code: String,
        displayName: String,
        purpose: String,
        subject: String
    ): Result<Unit> = runCatching {
        val json = JSONObject().apply {
            put("to", toEmail)
            put("code", code)
            put("displayName", displayName)
            put("purpose", purpose)
            put("subject", subject)
        }.toString()

        val conn = (URL(webhookUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            instanceFollowRedirects = false
            connectTimeout = 15_000
            readTimeout = 15_000
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
        }

        conn.outputStream.use { os ->
            os.write(json.toByteArray(Charsets.UTF_8))
        }

        val responseCode = conn.responseCode
        val responseBody = if (responseCode in 300..399) {
            val redirectUrl = conn.getHeaderField("Location")
            conn.disconnect()
            if (!redirectUrl.isNullOrBlank()) {
                val followConn = (URL(redirectUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 15_000
                    readTimeout = 15_000
                }
                val stream = if (followConn.responseCode in 200..299) followConn.inputStream else followConn.errorStream
                val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                followConn.disconnect()
                text
            } else {
                ""
            }
        } else {
            val stream = if (responseCode in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            conn.disconnect()
            text
        }

        if (responseBody.isNotBlank() && responseBody.trim().startsWith("{")) {
            val respJson = runCatching { JSONObject(responseBody) }.getOrNull()
            if (respJson != null && respJson.has("ok") && !respJson.optBoolean("ok", false)) {
                error(respJson.optString("error", "Bot Gmail từ chối gửi email"))
            }
        } else if (responseCode !in 200..399) {
            error("Lỗi kết nối Bot Gmail (HTTP $responseCode)")
        }
    }

    private fun sendViaGmailSmtp(
        senderEmail: String,
        appPasswordRaw: String,
        toEmail: String,
        displayName: String,
        code: String,
        purpose: String,
        subject: String
    ): Result<Unit> = runCatching {
        val cleanPass = appPasswordRaw.replace("\\s+".toRegex(), "")
        require(isValidAppPassword(cleanPass)) {
            "Mật khẩu ứng dụng Gmail phải gồm đúng 16 chữ cái"
        }

        val factory = SSLSocketFactory.getDefault()
        val socket = (factory.createSocket("smtp.gmail.com", 465) as SSLSocket).apply {
            soTimeout = 15_000
            startHandshake()
        }

        socket.use { s ->
            val reader = BufferedReader(InputStreamReader(s.inputStream, Charsets.UTF_8))
            val writer = BufferedWriter(OutputStreamWriter(s.outputStream, Charsets.UTF_8))

            fun readResponse(): Pair<Int, String> {
                val sb = StringBuilder()
                var statusCode = -1
                while (true) {
                    val line = reader.readLine() ?: break
                    sb.appendLine(line)
                    if (line.length >= 3 && line.substring(0, 3).all { it.isDigit() }) {
                        statusCode = line.substring(0, 3).toInt()
                        if (line.length == 3 || line[3] == ' ') break
                    }
                }
                return statusCode to sb.toString().trim()
            }

            fun sendCmd(cmd: String, expectedPrefix: Int) {
                writer.write("$cmd\r\n")
                writer.flush()
                val (respCode, respText) = readResponse()
                if (respCode / 100 != expectedPrefix) {
                    error("Lỗi SMTP Gmail ($respCode): $respText")
                }
            }

            val (greetCode, greetText) = readResponse()
            if (greetCode != 220) error("Không kết nối được SMTP Gmail ($greetCode): $greetText")

            sendCmd("EHLO chatonline.app", 2)
            sendCmd("AUTH LOGIN", 3)
            sendCmd(Base64.encodeToString(senderEmail.toByteArray(Charsets.UTF_8), Base64.NO_WRAP), 3)
            sendCmd(Base64.encodeToString(cleanPass.toByteArray(Charsets.UTF_8), Base64.NO_WRAP), 2)
            sendCmd("MAIL FROM:<$senderEmail>", 2)
            sendCmd("RCPT TO:<$toEmail>", 2)
            sendCmd("DATA", 3)

            val htmlBody = """
                <div style="font-family:Arial,sans-serif;max-width:480px;margin:0 auto;padding:24px;border:1px solid #e2e8f0;border-radius:16px;background:#ffffff;">
                  <h2 style="color:#4f46e5;margin-top:0;">Xác nhận bảo mật tài khoản</h2>
                  <p style="color:#334155;">Xin chào <b>$displayName</b>,</p>
                  <p style="color:#334155;">Mã xác nhận để <b>$purpose</b> của bạn là:</p>
                  <div style="font-size:32px;font-weight:bold;letter-spacing:8px;text-align:center;color:#0f172a;background:#f1f5f9;padding:16px;border-radius:12px;margin:18px 0;">$code</div>
                  <p style="color:#64748b;font-size:13px;">Mã có hiệu lực trong <b>5 phút</b>. Vui lòng không chia sẻ mã này cho bất kỳ ai.</p>
                </div>
            """.trimIndent()

            val rfcDate = SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss Z", Locale.US).format(Date())
            val msgId = "<${UUID.randomUUID()}@gmail.com>"
            val encodedSubject = "=?UTF-8?B?" + Base64.encodeToString(subject.toByteArray(Charsets.UTF_8), Base64.NO_WRAP) + "?="
            val encodedBody = Base64.encodeToString(htmlBody.toByteArray(Charsets.UTF_8), Base64.CRLF)

            val mimePayload = buildString {
                append("Date: $rfcDate\r\n")
                append("Message-ID: $msgId\r\n")
                append("From: Chat Online Security <$senderEmail>\r\n")
                append("To: <$toEmail>\r\n")
                append("Subject: $encodedSubject\r\n")
                append("MIME-Version: 1.0\r\n")
                append("Content-Type: text/html; charset=UTF-8\r\n")
                append("Content-Transfer-Encoding: base64\r\n")
                append("\r\n")
                append(encodedBody)
                if (!encodedBody.endsWith("\r\n")) append("\r\n")
                append(".")
            }

            sendCmd(mimePayload, 2)
            runCatching {
                writer.write("QUIT\r\n")
                writer.flush()
            }
        }
    }

    // =========================================================================
    // 2. HỒ SƠ BẢO MẬT NGƯỜI DÙNG (EMAIL, 2FA, LƯU ĐĂNG NHẬP)
    // =========================================================================

    fun observeUserSecurityMeta(userId: String): Flow<UserSecurityMeta> = callbackFlow {
        if (userId.isBlank()) {
            trySend(UserSecurityMeta())
            close()
            return@callbackFlow
        }
        val reg = db.collection("user_security_meta").document(userId)
            .addSnapshotListener { doc, _ ->
                if (doc != null && doc.exists()) {
                    trySend(
                        UserSecurityMeta(
                            userId = doc.id,
                            email = doc.getString("email").orEmpty(),
                            emailVerified = doc.getBoolean("emailVerified") ?: false,
                            twoFactorEnabled = doc.getBoolean("twoFactorEnabled") ?: false,
                            authenticatorEnabled = doc.getBoolean("authenticatorEnabled") ?: false,
                            authenticatorSecret = doc.getString("authenticatorSecret").orEmpty(),
                            savedLoginEnabled = doc.getBoolean("savedLoginEnabled") ?: true,
                            lastPasswordChangeAt = doc.getLong("lastPasswordChangeAt") ?: 0L,
                            updatedAt = doc.getLong("updatedAt") ?: 0L
                        )
                    )
                } else {
                    trySend(UserSecurityMeta(userId = userId))
                }
            }
        awaitClose { reg.remove() }
    }

    suspend fun getUserSecurityMetaOnce(userId: String): UserSecurityMeta {
        if (userId.isBlank()) return UserSecurityMeta()
        return runCatching {
            val doc = db.collection("user_security_meta").document(userId).get().await()
            if (!doc.exists()) return@runCatching UserSecurityMeta(userId = userId)
            UserSecurityMeta(
                userId = doc.id,
                email = doc.getString("email").orEmpty(),
                emailVerified = doc.getBoolean("emailVerified") ?: false,
                twoFactorEnabled = doc.getBoolean("twoFactorEnabled") ?: false,
                authenticatorEnabled = doc.getBoolean("authenticatorEnabled") ?: false,
                authenticatorSecret = doc.getString("authenticatorSecret").orEmpty(),
                savedLoginEnabled = doc.getBoolean("savedLoginEnabled") ?: true,
                lastPasswordChangeAt = doc.getLong("lastPasswordChangeAt") ?: 0L,
                updatedAt = doc.getLong("updatedAt") ?: 0L
            )
        }.getOrDefault(UserSecurityMeta(userId = userId))
    }

    suspend fun isEmailAlreadyUsed(email: String, excludeUserId: String = ""): Boolean {
        val clean = email.trim().lowercase()
        if (clean.isBlank()) return false
        return runCatching {
            val snap = db.collection("user_security_meta")
                .whereEqualTo("email", clean)
                .get()
                .await()
            snap.documents.any { it.id != excludeUserId }
        }.getOrDefault(false)
    }

    suspend fun bindUserEmail(
        userId: String,
        email: String,
        verified: Boolean
    ): Result<Unit> = runCatching {
        val clean = email.trim().lowercase()
        require(isValidEmail(clean)) { "Email không đúng định dạng" }
        require(!isEmailAlreadyUsed(clean, excludeUserId = userId)) {
            "Email này đã được sử dụng cho một tài khoản khác"
        }
        val now = System.currentTimeMillis()
        db.collection("user_security_meta").document(userId)
            .set(
                mapOf(
                    "userId" to userId,
                    "email" to clean,
                    "emailVerified" to verified,
                    "updatedAt" to now
                ),
                SetOptions.merge()
            ).await()

        runCatching {
            db.collection("users").document(userId)
                .set(mapOf("email" to clean, "emailVerified" to verified), SetOptions.merge())
                .await()
        }
    }

    suspend fun setTwoFactorEnabled(userId: String, enabled: Boolean): Result<Unit> = runCatching {
        db.collection("user_security_meta").document(userId)
            .set(
                mapOf(
                    "userId" to userId,
                    "twoFactorEnabled" to enabled,
                    "updatedAt" to System.currentTimeMillis()
                ),
                SetOptions.merge()
            ).await()
    }

    suspend fun enableAuthenticator2fa(
        userId: String,
        secret: String,
        inputCode: String
    ): Result<Unit> = runCatching {
        require(secret.isNotBlank()) { "Thiếu khóa bí mật Authenticator" }
        require(TotpHelper.verifyCode(secret, inputCode)) {
            "Mã 6 số từ Google Authenticator không đúng hoặc đã hết hạn. Vui lòng thử lại!"
        }
        db.collection("user_security_meta").document(userId)
            .set(
                mapOf(
                    "userId" to userId,
                    "authenticatorEnabled" to true,
                    "authenticatorSecret" to secret.trim().uppercase(),
                    "updatedAt" to System.currentTimeMillis()
                ),
                SetOptions.merge()
            ).await()
    }

    suspend fun disableAuthenticator2fa(userId: String): Result<Unit> = runCatching {
        db.collection("user_security_meta").document(userId)
            .set(
                mapOf(
                    "userId" to userId,
                    "authenticatorEnabled" to false,
                    "authenticatorSecret" to "",
                    "updatedAt" to System.currentTimeMillis()
                ),
                SetOptions.merge()
            ).await()
    }

    data class PasswordResetLookup(
        val userId: String,
        val username: String,
        val displayName: String,
        val email: String
    )

    /**
     * Tìm tài khoản theo Email hoặc Tên đăng nhập để gửi mã OTP khôi phục mật khẩu qua Email.
     */
    suspend fun findAccountForPasswordReset(identifierRaw: String): Result<PasswordResetLookup> = runCatching {
        val raw = identifierRaw.trim()
        require(raw.isNotBlank()) { "Vui lòng nhập Email hoặc Tên đăng nhập của bạn" }
        val lower = raw.lowercase()

        var foundUserId = ""
        var foundEmail = ""

        if (isValidEmail(lower)) {
            val secSnap = db.collection("user_security_meta")
                .whereEqualTo("email", lower)
                .limit(1)
                .get()
                .await()
            val secDoc = secSnap.documents.firstOrNull()
            if (secDoc != null) {
                foundUserId = secDoc.id
                foundEmail = secDoc.getString("email").orEmpty().trim().lowercase()
            } else {
                val uSnap = db.collection("users")
                    .whereEqualTo("email", lower)
                    .limit(1)
                    .get()
                    .await()
                val uDoc = uSnap.documents.firstOrNull()
                if (uDoc != null) {
                    foundUserId = uDoc.id
                    foundEmail = uDoc.getString("email").orEmpty().trim().lowercase()
                }
            }
            require(foundUserId.isNotBlank() && isValidEmail(foundEmail)) {
                "Không tìm thấy tài khoản nào liên kết với Email \"$lower\""
            }
        } else {
            val uSnap = db.collection("users")
                .whereEqualTo("username", lower)
                .limit(1)
                .get()
                .await()
            val uDoc = uSnap.documents.firstOrNull()
                ?: error("Không tìm thấy tài khoản có tên đăng nhập \"$raw\"")
            foundUserId = uDoc.id
            val secMeta = getUserSecurityMetaOnce(foundUserId)
            foundEmail = secMeta.email.trim().lowercase().ifBlank {
                uDoc.getString("email").orEmpty().trim().lowercase()
            }
            require(isValidEmail(foundEmail)) {
                "Tài khoản \"$raw\" chưa liên kết Email xác minh nên không thể nhận mã khôi phục qua mail."
            }
        }

        val userDoc = db.collection("users").document(foundUserId).get().await()
        require(userDoc.exists()) { "Tài khoản không còn tồn tại trong hệ thống" }
        PasswordResetLookup(
            userId = foundUserId,
            username = userDoc.getString("username").orEmpty(),
            displayName = userDoc.getString("displayName").orEmpty().ifBlank { userDoc.getString("username").orEmpty() },
            email = foundEmail
        )
    }

    suspend fun setSavedLoginEnabled(context: Context, userId: String, enabled: Boolean): Result<Unit> = runCatching {
        setLocalSavedLoginEnabled(context, enabled)
        db.collection("user_security_meta").document(userId)
            .set(
                mapOf(
                    "userId" to userId,
                    "savedLoginEnabled" to enabled,
                    "updatedAt" to System.currentTimeMillis()
                ),
                SetOptions.merge()
            ).await()
    }

    suspend fun markPasswordChanged(userId: String) {
        runCatching {
            db.collection("user_security_meta").document(userId)
                .set(
                    mapOf(
                        "userId" to userId,
                        "lastPasswordChangeAt" to System.currentTimeMillis(),
                        "updatedAt" to System.currentTimeMillis()
                    ),
                    SetOptions.merge()
                ).await()
        }
    }

    // =========================================================================
    // 3. NƠI BẠN ĐĂNG NHẬP (TÊN THIẾT BỊ + GIỜ) & LỊCH SỬ EMAIL HỆ THỐNG
    // =========================================================================

    suspend fun recordCurrentDeviceLogin(context: Context, userId: String) {
        if (userId.isBlank()) return
        runCatching {
            val sessionId = getOrCreateLocalSessionId(context)
            val deviceName = extractAccurateDeviceName(context)
            val androidVer = "Android ${Build.VERSION.RELEASE}"
            db.collection("user_login_sessions").document("${userId}_$sessionId")
                .set(
                    mapOf(
                        "id" to "${userId}_$sessionId",
                        "userId" to userId,
                        "deviceName" to deviceName,
                        "androidVersion" to androidVer,
                        "loginAt" to System.currentTimeMillis(),
                        "isActive" to true
                    ),
                    SetOptions.merge()
                ).await()
        }
    }

    fun observeLoginSessions(userId: String): Flow<List<LoginDeviceSession>> = callbackFlow {
        if (userId.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val reg = db.collection("user_login_sessions")
            .whereEqualTo("userId", userId)
            .addSnapshotListener { snap, error ->
                if (error != null || snap == null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap.documents.map { doc ->
                    LoginDeviceSession(
                        id = doc.id,
                        userId = doc.getString("userId").orEmpty(),
                        deviceName = doc.getString("deviceName") ?: "Thiết bị Android",
                        androidVersion = doc.getString("androidVersion").orEmpty(),
                        loginAt = doc.getLong("loginAt") ?: 0L,
                        isActive = doc.getBoolean("isActive") ?: true
                    )
                }.filter { it.isActive }.sortedByDescending { it.loginAt }
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun revokeLoginSession(sessionDocId: String): Result<Unit> = runCatching {
        db.collection("user_login_sessions").document(sessionDocId)
            .update("isActive", false)
            .await()
    }

    fun observeEmailLogs(userId: String): Flow<List<SecurityEmailLog>> = callbackFlow {
        if (userId.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val reg = db.collection("user_email_logs")
            .whereEqualTo("userId", userId)
            .addSnapshotListener { snap, error ->
                if (error != null || snap == null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap.documents.map { doc ->
                    SecurityEmailLog(
                        id = doc.id,
                        userId = doc.getString("userId").orEmpty(),
                        toEmail = doc.getString("toEmail").orEmpty(),
                        subject = doc.getString("subject").orEmpty(),
                        purpose = doc.getString("purpose").orEmpty(),
                        sentAt = doc.getLong("sentAt") ?: 0L
                    )
                }.sortedByDescending { it.sentAt }
                trySend(list)
            }
        awaitClose { reg.remove() }
    }
}
