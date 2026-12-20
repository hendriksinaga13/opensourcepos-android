package org.opensourcepos.android.domain.calculator

import java.net.URLEncoder
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Pure Kotlin Offline One-Time PIN Engine:
 * - TOTP 6-digit sesuai RFC-6238 (HMAC-SHA1, interval 60 detik, kompatibel Google Authenticator)
 * - Generator Batch PIN 6-digit sekali pakai (burn-after-use) + SHA-256 hashing
 */
object OneTimePinEngine {

    private const val BASE32_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"
    private val secureRandom = SecureRandom()

    fun generateBase32Secret(length: Int = 16): String {
        val sb = StringBuilder(length)
        repeat(length) {
            sb.append(BASE32_ALPHABET[secureRandom.nextInt(BASE32_ALPHABET.length)])
        }
        return sb.toString()
    }

    fun generateRandom6DigitPin(): String =
        secureRandom.nextInt(1_000_000).toString().padStart(6, '0')

    fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun decodeBase32(base32: String): ByteArray {
        val clean = base32.uppercase().filter { it in BASE32_ALPHABET }
        if (clean.isEmpty()) return ByteArray(0)
        val out = ByteArray((clean.length * 5) / 8)
        var buffer = 0
        var bitsLeft = 0
        var idx = 0
        for (ch in clean) {
            val value = BASE32_ALPHABET.indexOf(ch)
            buffer = (buffer shl 5) or value
            bitsLeft += 5
            if (bitsLeft >= 8) {
                bitsLeft -= 8
                out[idx++] = ((buffer ushr bitsLeft) and 0xFF).toByte()
            }
        }
        return out
    }

    /**
     * Menghasilkan kode TOTP 6-digit standar RFC-6238 (HMAC-SHA1).
     */
    fun generateTotp(
        base32Secret: String,
        epochSeconds: Long,
        stepSeconds: Long = 60L
    ): String {
        val counter = epochSeconds / stepSeconds.coerceAtLeast(1L)
        return generateHotp(decodeBase32(base32Secret), counter)
    }

    private fun generateHotp(key: ByteArray, counter: Long): String {
        require(key.isNotEmpty()) { "Secret key TOTP kosong" }
        val data = ByteBuffer.allocate(8).putLong(counter).array()
        val mac = Mac.getInstance("HmacSHA1")
        mac.init(SecretKeySpec(key, "HmacSHA1"))
        val hash = mac.doFinal(data)
        val offset = hash[hash.lastIndex].toInt() and 0x0F
        val binary = ((hash[offset].toInt() and 0x7F) shl 24) or
            ((hash[offset + 1].toInt() and 0xFF) shl 16) or
            ((hash[offset + 2].toInt() and 0xFF) shl 8) or
            (hash[offset + 3].toInt() and 0xFF)
        val otp = binary % 1_000_000
        return otp.toString().padStart(6, '0')
    }

    /**
     * Memverifikasi input TOTP pada jendela slot waktu saat ini ±1 (toleransi selisih jam).
     * Mengembalikan timeStep yang cocok (untuk anti-replay), atau null jika tidak valid.
     */
    fun verifyTotpWithWindow(
        base32Secret: String,
        inputCode: String,
        epochSeconds: Long,
        stepSeconds: Long = 60L
    ): Long? {
        val clean = inputCode.trim()
        if (clean.length != 6 || clean.any { !it.isDigit() } || base32Secret.isBlank()) return null
        val key = decodeBase32(base32Secret)
        if (key.isEmpty()) return null
        val currentStep = epochSeconds / stepSeconds.coerceAtLeast(1L)
        for (delta in longArrayOf(0L, -1L, 1L)) {
            val step = currentStep + delta
            if (step >= 0L && generateHotp(key, step) == clean) {
                return step
            }
        }
        return null
    }

    fun buildOtpAuthUri(storeName: String, base32Secret: String, stepSeconds: Long = 60L): String {
        val issuer = URLEncoder.encode(storeName.ifBlank { "OpenSourcePOS" }, "UTF-8")
        return "otpauth://totp/$issuer:Supervisor?secret=${base32Secret.trim()}&issuer=$issuer&period=$stepSeconds&digits=6"
    }
}
