package com.calendar.io.util

import java.net.URLEncoder
import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Hỗ trợ mã xác thực 2 yếu tố TOTP (RFC 6238) tương thích hoàn toàn với Google Authenticator,
 * Microsoft Authenticator, Authy...
 */
object TotpHelper {
    private const val BASE32_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"
    private const val TIME_STEP_SECONDS = 30L
    private const val DIGITS = 6

    fun generateSecret(byteLength: Int = 20): String {
        val bytes = ByteArray(byteLength)
        SecureRandom().nextBytes(bytes)
        return encodeBase32(bytes)
    }

    fun formatSecretForDisplay(secret: String): String {
        val clean = secret.uppercase().filter { it in BASE32_ALPHABET }
        return clean.chunked(4).joinToString(" ")
    }

    fun buildOtpAuthUri(
        accountName: String,
        secret: String,
        issuer: String = "Chat Online"
    ): String {
        val cleanIssuer = URLEncoder.encode(issuer, "UTF-8").replace("+", "%20")
        val cleanAccount = URLEncoder.encode(accountName.ifBlank { "user" }, "UTF-8").replace("+", "%20")
        val cleanSecret = secret.uppercase().filter { it in BASE32_ALPHABET }
        return "otpauth://totp/$cleanIssuer:$cleanAccount?secret=$cleanSecret&issuer=$cleanIssuer&algorithm=SHA1&digits=$DIGITS&period=$TIME_STEP_SECONDS"
    }

    fun verifyCode(
        secret: String,
        inputCode: String,
        timeMillis: Long = System.currentTimeMillis(),
        windowSteps: Int = 1
    ): Boolean {
        val cleanInput = inputCode.trim()
        if (cleanInput.length != DIGITS || !cleanInput.all { it.isDigit() }) return false
        val keyBytes = decodeBase32(secret)
        if (keyBytes.isEmpty()) return false
        val currentCounter = (timeMillis / 1000L) / TIME_STEP_SECONDS
        for (offset in -windowSteps..windowSteps) {
            val expected = generateCodeForCounter(keyBytes, currentCounter + offset)
            if (expected == cleanInput) return true
        }
        return false
    }

    fun generateCode(
        secret: String,
        timeMillis: Long = System.currentTimeMillis()
    ): String {
        val keyBytes = decodeBase32(secret)
        if (keyBytes.isEmpty()) return "000000"
        val counter = (timeMillis / 1000L) / TIME_STEP_SECONDS
        return generateCodeForCounter(keyBytes, counter)
    }

    private fun generateCodeForCounter(keyBytes: ByteArray, counter: Long): String {
        val data = ByteBuffer.allocate(8).putLong(counter).array()
        val mac = Mac.getInstance("HmacSHA1")
        mac.init(SecretKeySpec(keyBytes, "HmacSHA1"))
        val hash = mac.doFinal(data)
        val offset = hash[hash.size - 1].toInt() and 0x0F
        val binary =
            ((hash[offset].toInt() and 0x7F) shl 24) or
                ((hash[offset + 1].toInt() and 0xFF) shl 16) or
                ((hash[offset + 2].toInt() and 0xFF) shl 8) or
                (hash[offset + 3].toInt() and 0xFF)
        val otp = binary % 1_000_000
        return otp.toString().padStart(DIGITS, '0')
    }

    private fun encodeBase32(data: ByteArray): String {
        val out = StringBuilder((data.size * 8 + 4) / 5)
        var buffer = 0
        var bitsLeft = 0
        for (b in data) {
            buffer = (buffer shl 8) or (b.toInt() and 0xFF)
            bitsLeft += 8
            while (bitsLeft >= 5) {
                val idx = (buffer shr (bitsLeft - 5)) and 0x1F
                bitsLeft -= 5
                out.append(BASE32_ALPHABET[idx])
            }
        }
        if (bitsLeft > 0) {
            val idx = (buffer shl (5 - bitsLeft)) and 0x1F
            out.append(BASE32_ALPHABET[idx])
        }
        return out.toString()
    }

    private fun decodeBase32(encoded: String): ByteArray {
        val clean = encoded.uppercase().filter { it in BASE32_ALPHABET }
        if (clean.isEmpty()) return ByteArray(0)
        val out = ByteArray((clean.length * 5) / 8)
        var buffer = 0
        var bitsLeft = 0
        var outIdx = 0
        for (ch in clean) {
            val value = BASE32_ALPHABET.indexOf(ch)
            if (value < 0) continue
            buffer = (buffer shl 5) or value
            bitsLeft += 5
            if (bitsLeft >= 8) {
                bitsLeft -= 8
                if (outIdx < out.size) {
                    out[outIdx++] = ((buffer shr bitsLeft) and 0xFF).toByte()
                }
            }
        }
        return if (outIdx == out.size) out else out.copyOf(outIdx)
    }
}
