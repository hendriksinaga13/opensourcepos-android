package org.opensourcepos.android.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

data class RemoteItemDto(
    val name: String,
    val category: String,
    val itemNumber: String?,
    val description: String,
    val costPrice: Double,
    val unitPrice: Double,
    val reorderLevel: Double,
    val stockQuantity: Double?
)

data class RemoteCustomerDto(
    val firstName: String,
    val lastName: String,
    val phone: String,
    val email: String,
    val address: String,
    val companyName: String,
    val accountNumber: String?,
    val taxable: Boolean,
    val discountPercent: Double,
    val points: Double
)

/**
 * Kontrak klien REST API untuk sinkronisasi opsional ke server/middleware OSPOS.
 * Didefinisikan sebagai interface agar mudah diuji dengan fake/mock tanpa jaringan.
 */
interface OsposApiClient {
    suspend fun checkHealth(baseUrl: String, token: String): Result<String>
    suspend fun pushSale(baseUrl: String, token: String, payloadJson: String): Result<String>
    suspend fun pullItems(baseUrl: String, token: String, updatedSince: Long): Result<List<RemoteItemDto>>
    suspend fun pullCustomers(baseUrl: String, token: String, updatedSince: Long): Result<List<RemoteCustomerDto>>
}

class OkHttpOsposApiClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()
) : OsposApiClient {

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private fun cleanBaseUrl(baseUrl: String): String = baseUrl.trim().trimEnd('/')

    private fun Request.Builder.withAuth(token: String): Request.Builder {
        if (token.isNotBlank()) {
            header("Authorization", "Bearer ${token.trim()}")
        }
        header("Accept", "application/json")
        return this
    }

    override suspend fun checkHealth(baseUrl: String, token: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val url = "${cleanBaseUrl(baseUrl)}/api/v1/health"
                val request = Request.Builder().url(url).get().withAuth(token).build()
                httpClient.newCall(request).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        throw IOException("HTTP ${resp.code}: ${body.take(120)}")
                    }
                    body.ifBlank { "OK (${resp.code})" }
                }
            }
        }

    override suspend fun pushSale(baseUrl: String, token: String, payloadJson: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val url = "${cleanBaseUrl(baseUrl)}/api/v1/sales"
                val request = Request.Builder()
                    .url(url)
                    .post(payloadJson.toRequestBody(jsonMediaType))
                    .withAuth(token)
                    .build()
                httpClient.newCall(request).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        throw IOException("HTTP ${resp.code}: ${body.take(160)}")
                    }
                    runCatching {
                        val json = JSONObject(body)
                        json.optString("remote_id").ifBlank {
                            json.optString("sale_id").ifBlank { "REMOTE-${System.currentTimeMillis()}" }
                        }
                    }.getOrDefault("REMOTE-${System.currentTimeMillis()}")
                }
            }
        }

    override suspend fun pullItems(baseUrl: String, token: String, updatedSince: Long): Result<List<RemoteItemDto>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val url = "${cleanBaseUrl(baseUrl)}/api/v1/items?updated_since=$updatedSince"
                val request = Request.Builder().url(url).get().withAuth(token).build()
                httpClient.newCall(request).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        throw IOException("HTTP ${resp.code}: ${body.take(160)}")
                    }
                    parseItemsJson(body)
                }
            }
        }

    override suspend fun pullCustomers(baseUrl: String, token: String, updatedSince: Long): Result<List<RemoteCustomerDto>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val url = "${cleanBaseUrl(baseUrl)}/api/v1/customers?updated_since=$updatedSince"
                val request = Request.Builder().url(url).get().withAuth(token).build()
                httpClient.newCall(request).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        throw IOException("HTTP ${resp.code}: ${body.take(160)}")
                    }
                    parseCustomersJson(body)
                }
            }
        }

    companion object {
        fun parseItemsJson(raw: String): List<RemoteItemDto> {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return emptyList()
            val arr: JSONArray = if (trimmed.startsWith("[")) {
                JSONArray(trimmed)
            } else {
                JSONObject(trimmed).optJSONArray("items") ?: JSONArray()
            }
            val result = mutableListOf<RemoteItemDto>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                result += RemoteItemDto(
                    name = obj.optString("name", ""),
                    category = obj.optString("category", "Umum"),
                    itemNumber = obj.optString("item_number").ifBlank { null },
                    description = obj.optString("description", ""),
                    costPrice = obj.optDouble("cost_price", 0.0),
                    unitPrice = obj.optDouble("unit_price", 0.0),
                    reorderLevel = obj.optDouble("reorder_level", 0.0),
                    stockQuantity = if (obj.has("quantity") && !obj.isNull("quantity")) obj.optDouble("quantity") else null
                )
            }
            return result.filter { it.name.isNotBlank() }
        }

        fun parseCustomersJson(raw: String): List<RemoteCustomerDto> {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return emptyList()
            val arr: JSONArray = if (trimmed.startsWith("[")) {
                JSONArray(trimmed)
            } else {
                JSONObject(trimmed).optJSONArray("customers") ?: JSONArray()
            }
            val result = mutableListOf<RemoteCustomerDto>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                result += RemoteCustomerDto(
                    firstName = obj.optString("first_name", ""),
                    lastName = obj.optString("last_name", ""),
                    phone = obj.optString("phone_number", ""),
                    email = obj.optString("email", ""),
                    address = obj.optString("address_1", ""),
                    companyName = obj.optString("company_name", ""),
                    accountNumber = obj.optString("account_number").ifBlank { null },
                    taxable = obj.optInt("taxable", 1) != 0,
                    discountPercent = obj.optDouble("discount_percent", 0.0),
                    points = obj.optDouble("points", 0.0)
                )
            }
            return result.filter { it.firstName.isNotBlank() }
        }
    }
}
