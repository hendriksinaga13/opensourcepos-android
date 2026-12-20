package org.opensourcepos.android.domain.calculator

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Generator QRIS Dinamis sesuai standar EMVCo Merchant-Presented QR (Indonesia QRIS):
 * - Mengubah Tag 01 (Point of Initiation Method) dari 11 (Statis) -> 12 (Dinamis)
 * - Menyisipkan / mengganti Tag 54 (Transaction Amount)
 * - Menghitung ulang checksum CRC-16/CCITT-FALSE pada Tag 63
 */
object QrisDynamicGenerator {

    fun parseTlv(payload: String): List<Pair<String, String>> {
        val clean = payload.trim()
        val result = mutableListOf<Pair<String, String>>()
        var i = 0
        while (i + 4 <= clean.length) {
            val tag = clean.substring(i, i + 2)
            val lenStr = clean.substring(i + 2, i + 4)
            val len = lenStr.toIntOrNull() ?: break
            val valueStart = i + 4
            val valueEnd = valueStart + len
            if (valueEnd > clean.length) break
            val value = clean.substring(valueStart, valueEnd)
            result += (tag to value)
            i = valueEnd
        }
        return result
    }

    /**
     * Menghitung CRC-16/CCITT-FALSE (polynomial 0x1021, init 0xFFFF) -> 4 hex uppercase.
     */
    fun crc16Ccitt(data: String): String {
        var crc = 0xFFFF
        val bytes = data.toByteArray(Charsets.UTF_8)
        for (b in bytes) {
            crc = crc xor ((b.toInt() and 0xFF) shl 8)
            for (bit in 0 until 8) {
                crc = if ((crc and 0x8000) != 0) {
                    ((crc shl 1) xor 0x1021) and 0xFFFF
                } else {
                    (crc shl 1) and 0xFFFF
                }
            }
        }
        return crc.toString(16).uppercase().padStart(4, '0')
    }

    fun isValidQrisPayload(payload: String): Boolean {
        val clean = payload.trim()
        if (clean.length < 24 || !clean.startsWith("000201")) return false
        val crcTagIdx = clean.lastIndexOf("6304")
        if (crcTagIdx < 0 || crcTagIdx + 8 != clean.length) return false
        val bodyWithCrcHeader = clean.substring(0, crcTagIdx + 4)
        val providedCrc = clean.substring(crcTagIdx + 4, crcTagIdx + 8).uppercase()
        return crc16Ccitt(bodyWithCrcHeader) == providedCrc
    }

    fun extractMerchantName(payload: String): String? =
        parseTlv(payload).firstOrNull { it.first == "59" }?.second?.takeIf { it.isNotBlank() }

    /**
     * Mengonversi payload QRIS Statis menjadi QRIS Dinamis bernominal exact.
     */
    fun generateDynamicQris(staticPayload: String, amount: Double): String {
        val clean = staticPayload.trim()
        require(clean.startsWith("000201")) { "Format QRIS tidak valid (harus diawali 000201)" }
        require(amount > 0.0) { "Nominal transaksi QRIS harus lebih dari 0" }

        val tags = parseTlv(clean)
        require(tags.isNotEmpty()) { "Payload TLV QRIS tidak dapat dibaca" }

        val amountBd = BigDecimal.valueOf(amount).setScale(2, RoundingMode.HALF_UP)
        val amountStr = if (amountBd.stripTrailingZeros().scale() <= 0) {
            amountBd.toBigInteger().toString()
        } else {
            amountBd.toPlainString()
        }

        val rebuilt = StringBuilder()
        var inserted54 = false
        for ((tag, value) in tags) {
            when (tag) {
                "63" -> continue // CRC akan dihitung ulang di akhir
                "54" -> continue // Nominal lama diganti nominal baru
                "01" -> {
                    rebuilt.append("010212") // Point of Initiation: 12 = Dynamic QR
                }
                "58" -> {
                    // Standar EMVCo: Tag 54 (Transaction Amount) diletakkan sebelum Tag 58 (Country Code)
                    if (!inserted54) {
                        rebuilt.append(formatTlv("54", amountStr))
                        inserted54 = true
                    }
                    rebuilt.append(formatTlv(tag, value))
                }
                else -> {
                    rebuilt.append(formatTlv(tag, value))
                }
            }
        }
        if (!inserted54) {
            rebuilt.append(formatTlv("54", amountStr))
        }
        rebuilt.append("6304")
        val crc = crc16Ccitt(rebuilt.toString())
        rebuilt.append(crc)
        return rebuilt.toString()
    }

    private fun formatTlv(tag: String, value: String): String =
        "$tag${value.length.toString().padStart(2, '0')}$value"
}
