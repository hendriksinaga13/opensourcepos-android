package org.opensourcepos.android.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

enum class QrisPaymentStatus(val code: String, val label: String) {
    PAID("PAID", "Lunas"),
    PENDING("PENDING", "Menunggu Pembayaran"),
    EXPIRED("EXPIRED", "Kedaluwarsa");

    companion object {
        fun fromCode(code: String): QrisPaymentStatus =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: PENDING
    }
}

interface QrisStatusApiClient {
    suspend fun checkPaymentStatus(
        statusUrl: String,
        token: String,
        referenceId: String,
        amount: Double
    ): Result<QrisPaymentStatus>
}

class OkHttpQrisStatusApiClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()
) : QrisStatusApiClient {

    override suspend fun checkPaymentStatus(
        statusUrl: String,
        token: String,
        referenceId: String,
        amount: Double
    ): Result<QrisPaymentStatus> = withContext(Dispatchers.IO) {
        runCatching {
            val base = statusUrl.trim().trimEnd('/')
            require(base.isNotBlank()) { "URL cek status gateway belum dikonfigurasi" }
            val sep = if (base.contains("?")) "&" else "?"
            val url = "${base}${sep}ref=$referenceId&amount=${amount.toLong()}"
            val reqBuilder = Request.Builder().url(url).get().header("Accept", "application/json")
            if (token.isNotBlank()) {
                reqBuilder.header("Authorization", "Bearer ${token.trim()}")
            }
            httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IOException("HTTP ${resp.code}: ${body.take(120)}")
                }
                val json = JSONObject(body)
                val statusStr = json.optString("status").ifBlank { json.optString("transaction_status") }
                when (statusStr.uppercase()) {
                    "PAID", "SETTLEMENT", "CAPTURE", "SUCCESS" -> QrisPaymentStatus.PAID
                    "EXPIRED", "CANCEL", "DENY" -> QrisPaymentStatus.EXPIRED
                    else -> QrisPaymentStatus.PENDING
                }
            }
        }
    }
}
