package org.opensourcepos.android.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import org.opensourcepos.android.data.local.entity.DeliveryChannelConfigEntity
import java.io.IOException
import java.util.concurrent.TimeUnit

data class RemoteOjolOrderItemDto(
    val externalSku: String = "",
    val name: String,
    val quantity: Double,
    val unitPrice: Double,
    val modifiersSummary: String = "",
    val itemNote: String = ""
)

data class RemoteOjolOrderDto(
    val externalOrderId: String,
    val channelCode: String,
    val shortOrderCode: String,
    val customerName: String = "",
    val driverName: String = "",
    val driverPhone: String = "",
    val pickupPin: String = "",
    val orderNote: String = "",
    val receivedAtMillis: Long = System.currentTimeMillis(),
    val items: List<RemoteOjolOrderItemDto>,
    val rawJson: String = ""
)

/**
 * Kontrak klien Unified Ojol Bridge REST API untuk GoFood, GrabFood, dan ShopeeFood.
 * Berbentuk interface agar dapat diuji dengan FakeOjolApiClient tanpa jaringan.
 */
interface OjolApiClient {
    suspend fun testConnection(config: DeliveryChannelConfigEntity): Result<String>
    suspend fun fetchIncomingOrders(
        config: DeliveryChannelConfigEntity,
        sinceMillis: Long = 0L
    ): Result<List<RemoteOjolOrderDto>>

    suspend fun acceptOrder(
        config: DeliveryChannelConfigEntity,
        externalOrderId: String,
        prepTimeMinutes: Int = 15
    ): Result<Unit>

    suspend fun rejectOrder(
        config: DeliveryChannelConfigEntity,
        externalOrderId: String,
        reasonCode: String,
        reasonText: String
    ): Result<Unit>

    suspend fun markReadyForPickup(
        config: DeliveryChannelConfigEntity,
        externalOrderId: String
    ): Result<Unit>
}

class OkHttpOjolApiClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()
) : OjolApiClient {

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private fun cleanBaseUrl(baseUrl: String): String = baseUrl.trim().trimEnd('/')

    private fun channelSlug(channelCode: String): String = channelCode.trim().lowercase()

    private fun Request.Builder.withChannelAuth(config: DeliveryChannelConfigEntity): Request.Builder {
        if (config.apiToken.isNotBlank()) {
            header("Authorization", "Bearer ${config.apiToken.trim()}")
        }
        if (config.outletId.isNotBlank()) {
            header("X-Outlet-Id", config.outletId.trim())
        }
        header("Accept", "application/json")
        return this
    }

    override suspend fun testConnection(config: DeliveryChannelConfigEntity): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(config.apiBaseUrl.isNotBlank()) { "Base URL API ${config.displayName} belum diisi" }
                val url = "${cleanBaseUrl(config.apiBaseUrl)}/api/v1/ojol/${channelSlug(config.channelCode)}/health"
                val request = Request.Builder().url(url).get().withChannelAuth(config).build()
                httpClient.newCall(request).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        throw IOException("HTTP ${resp.code}: ${body.take(120)}")
                    }
                    body.ifBlank { "OK (${resp.code})" }
                }
            }
        }

    override suspend fun fetchIncomingOrders(
        config: DeliveryChannelConfigEntity,
        sinceMillis: Long
    ): Result<List<RemoteOjolOrderDto>> = withContext(Dispatchers.IO) {
        runCatching {
            require(config.apiBaseUrl.isNotBlank()) { "Base URL API ${config.displayName} belum diisi" }
            val url = "${cleanBaseUrl(config.apiBaseUrl)}/api/v1/ojol/${channelSlug(config.channelCode)}/orders?since=$sinceMillis"
            val request = Request.Builder().url(url).get().withChannelAuth(config).build()
            httpClient.newCall(request).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IOException("HTTP ${resp.code}: ${body.take(160)}")
                }
                parseOrdersJson(body, defaultChannelCode = config.channelCode)
            }
        }
    }

    override suspend fun acceptOrder(
        config: DeliveryChannelConfigEntity,
        externalOrderId: String,
        prepTimeMinutes: Int
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            require(config.apiBaseUrl.isNotBlank()) { "Base URL API ${config.displayName} belum diisi" }
            val url = "${cleanBaseUrl(config.apiBaseUrl)}/api/v1/ojol/${channelSlug(config.channelCode)}/orders/$externalOrderId/accept"
            val payload = JSONObject().apply {
                put("prep_time_minutes", prepTimeMinutes)
                put("outlet_id", config.outletId.trim())
            }.toString()
            val request = Request.Builder()
                .url(url)
                .post(payload.toRequestBody(jsonMediaType))
                .withChannelAuth(config)
                .build()
            httpClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) {
                    val body = resp.body?.string().orEmpty()
                    throw IOException("HTTP ${resp.code}: ${body.take(160)}")
                }
            }
        }
    }

    override suspend fun rejectOrder(
        config: DeliveryChannelConfigEntity,
        externalOrderId: String,
        reasonCode: String,
        reasonText: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            require(config.apiBaseUrl.isNotBlank()) { "Base URL API ${config.displayName} belum diisi" }
            val url = "${cleanBaseUrl(config.apiBaseUrl)}/api/v1/ojol/${channelSlug(config.channelCode)}/orders/$externalOrderId/reject"
            val payload = JSONObject().apply {
                put("reason_code", reasonCode)
                put("reason_text", reasonText)
                put("outlet_id", config.outletId.trim())
            }.toString()
            val request = Request.Builder()
                .url(url)
                .post(payload.toRequestBody(jsonMediaType))
                .withChannelAuth(config)
                .build()
            httpClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) {
                    val body = resp.body?.string().orEmpty()
                    throw IOException("HTTP ${resp.code}: ${body.take(160)}")
                }
            }
        }
    }

    override suspend fun markReadyForPickup(
        config: DeliveryChannelConfigEntity,
        externalOrderId: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            require(config.apiBaseUrl.isNotBlank()) { "Base URL API ${config.displayName} belum diisi" }
            val url = "${cleanBaseUrl(config.apiBaseUrl)}/api/v1/ojol/${channelSlug(config.channelCode)}/orders/$externalOrderId/ready"
            val payload = JSONObject().apply {
                put("outlet_id", config.outletId.trim())
            }.toString()
            val request = Request.Builder()
                .url(url)
                .post(payload.toRequestBody(jsonMediaType))
                .withChannelAuth(config)
                .build()
            httpClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) {
                    val body = resp.body?.string().orEmpty()
                    throw IOException("HTTP ${resp.code}: ${body.take(160)}")
                }
            }
        }
    }

    companion object {
        fun parseOrdersJson(raw: String, defaultChannelCode: String = "GOFOOD"): List<RemoteOjolOrderDto> {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return emptyList()
            val arr: JSONArray = if (trimmed.startsWith("[")) {
                JSONArray(trimmed)
            } else {
                val root = JSONObject(trimmed)
                root.optJSONArray("orders") ?: root.optJSONArray("data") ?: JSONArray()
            }
            val result = mutableListOf<RemoteOjolOrderDto>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val extId = obj.optString("external_order_id").ifBlank { obj.optString("order_id") }
                if (extId.isBlank()) continue
                val channel = obj.optString("channel_code").ifBlank { defaultChannelCode }.uppercase()
                val shortCode = obj.optString("short_order_code").ifBlank { extId.takeLast(6).uppercase() }
                val itemsArr = obj.optJSONArray("items") ?: JSONArray()
                val items = mutableListOf<RemoteOjolOrderItemDto>()
                for (j in 0 until itemsArr.length()) {
                    val itObj = itemsArr.getJSONObject(j)
                    val itemName = itObj.optString("name").ifBlank { itObj.optString("item_name") }
                    if (itemName.isBlank()) continue
                    val modArr = itObj.optJSONArray("modifiers")
                    val modsText = if (modArr != null) {
                        (0 until modArr.length()).mapNotNull { idx ->
                            val elem = modArr.opt(idx)
                            when (elem) {
                                is JSONObject -> elem.optString("name").takeIf { it.isNotBlank() }
                                is String -> elem.takeIf { it.isNotBlank() }
                                else -> null
                            }
                        }.joinToString(", ")
                    } else {
                        itObj.optString("modifiers_summary", "")
                    }
                    items += RemoteOjolOrderItemDto(
                        externalSku = itObj.optString("external_sku").ifBlank { itObj.optString("sku", "") },
                        name = itemName,
                        quantity = itObj.optDouble("quantity", 1.0).coerceAtLeast(1.0),
                        unitPrice = itObj.optDouble("unit_price", 0.0).coerceAtLeast(0.0),
                        modifiersSummary = modsText,
                        itemNote = itObj.optString("note").ifBlank { itObj.optString("item_note", "") }
                    )
                }
                if (items.isEmpty()) continue
                result += RemoteOjolOrderDto(
                    externalOrderId = extId,
                    channelCode = channel,
                    shortOrderCode = shortCode,
                    customerName = obj.optString("customer_name", "Pelanggan Online"),
                    driverName = obj.optString("driver_name", ""),
                    driverPhone = obj.optString("driver_phone", ""),
                    pickupPin = obj.optString("pickup_pin", ""),
                    orderNote = obj.optString("order_note", ""),
                    receivedAtMillis = obj.optLong("received_at", System.currentTimeMillis()),
                    items = items,
                    rawJson = obj.toString()
                )
            }
            return result
        }
    }
}
