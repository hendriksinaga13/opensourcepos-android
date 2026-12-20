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

interface WaiterLanApiClient {
    suspend fun login(hostUrl: String, username: String, password: String): Result<WaiterSession>
    suspend fun fetchTables(hostUrl: String, token: String): Result<List<WaiterTableDto>>
    suspend fun fetchMenu(hostUrl: String, token: String): Result<List<WaiterMenuDto>>
    suspend fun fetchReadyTickets(hostUrl: String, token: String): Result<List<WaiterReadyTicketDto>>
    suspend fun submitTableOrder(
        hostUrl: String,
        token: String,
        tableId: Long,
        lines: List<WaiterOrderLineInput>,
        orderNote: String
    ): Result<String>
    suspend fun requestBill(hostUrl: String, token: String, tableId: Long): Result<String>
}

class OkHttpWaiterLanApiClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()
) : WaiterLanApiClient {

    private val jsonType = "application/json; charset=utf-8".toMediaType()
    private fun cleanHost(hostUrl: String): String = hostUrl.trim().trimEnd('/')

    override suspend fun login(hostUrl: String, username: String, password: String): Result<WaiterSession> =
        withContext(Dispatchers.IO) {
            runCatching {
                val body = JSONObject().put("username", username.trim()).put("password", password).toString()
                val req = Request.Builder()
                    .url("${cleanHost(hostUrl)}/api/waiter/login")
                    .post(body.toRequestBody(jsonType))
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) throw IOException("Login gagal (HTTP ${resp.code}): $raw")
                    val json = JSONObject(raw)
                    WaiterSession(
                        token = json.getString("token"),
                        employeeId = json.optLong("employee_id", 1L),
                        staffName = json.optString("staff_name", username)
                    )
                }
            }
        }

    override suspend fun fetchTables(hostUrl: String, token: String): Result<List<WaiterTableDto>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val req = Request.Builder()
                    .url("${cleanHost(hostUrl)}/api/waiter/tables")
                    .header("X-Waiter-Token", token)
                    .get().build()
                httpClient.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
                    parseTablesJson(raw)
                }
            }
        }

    override suspend fun fetchMenu(hostUrl: String, token: String): Result<List<WaiterMenuDto>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val req = Request.Builder()
                    .url("${cleanHost(hostUrl)}/api/waiter/menu")
                    .header("X-Waiter-Token", token)
                    .get().build()
                httpClient.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
                    parseMenuJson(raw)
                }
            }
        }

    override suspend fun fetchReadyTickets(hostUrl: String, token: String): Result<List<WaiterReadyTicketDto>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val req = Request.Builder()
                    .url("${cleanHost(hostUrl)}/api/waiter/ready")
                    .header("X-Waiter-Token", token)
                    .get().build()
                httpClient.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
                    parseReadyJson(raw)
                }
            }
        }

    override suspend fun submitTableOrder(
        hostUrl: String,
        token: String,
        tableId: Long,
        lines: List<WaiterOrderLineInput>,
        orderNote: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val itemsArr = JSONArray()
            lines.forEach { l ->
                itemsArr.put(
                    JSONObject()
                        .put("item_id", l.itemId)
                        .put("quantity", l.quantity)
                        .put("note", l.itemNote)
                )
            }
            val payload = JSONObject()
                .put("table_id", tableId)
                .put("order_note", orderNote)
                .put("items", itemsArr)
                .toString()
            val req = Request.Builder()
                .url("${cleanHost(hostUrl)}/api/waiter/order")
                .header("X-Waiter-Token", token)
                .post(payload.toRequestBody(jsonType))
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}: $raw")
                JSONObject(raw).optString("message", "Order terkirim ke Dapur!")
            }
        }
    }

    override suspend fun requestBill(hostUrl: String, token: String, tableId: Long): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val payload = JSONObject().put("table_id", tableId).toString()
                val req = Request.Builder()
                    .url("${cleanHost(hostUrl)}/api/waiter/request-bill")
                    .header("X-Waiter-Token", token)
                    .post(payload.toRequestBody(jsonType))
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}: $raw")
                    JSONObject(raw).optString("message", "Permintaan bill dikirim ke kasir")
                }
            }
        }

    companion object {
        fun parseTablesJson(raw: String): List<WaiterTableDto> {
            val arr = JSONArray(raw.trim().ifEmpty { "[]" })
            return (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                WaiterTableDto(
                    tableId = o.getLong("table_id"),
                    name = o.optString("name", "Meja"),
                    areaName = o.optString("area_name", "Indoor"),
                    seats = o.optInt("seats", 4),
                    occupied = o.optBoolean("occupied", false),
                    openSaleId = if (o.has("open_sale_id") && !o.isNull("open_sale_id")) o.optLong("open_sale_id") else null,
                    openTotal = o.optDouble("open_total", 0.0)
                )
            }
        }

        fun parseMenuJson(raw: String): List<WaiterMenuDto> {
            val arr = JSONArray(raw.trim().ifEmpty { "[]" })
            return (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                WaiterMenuDto(
                    itemId = o.getLong("item_id"),
                    name = o.optString("name", ""),
                    category = o.optString("category", ""),
                    unitPrice = o.optDouble("unit_price", 0.0),
                    availablePortions = if (o.has("available_portions") && !o.isNull("available_portions")) o.optInt("available_portions") else null,
                    hasImage = o.optBoolean("has_image", false)
                )
            }
        }

        fun parseReadyJson(raw: String): List<WaiterReadyTicketDto> {
            val arr = JSONArray(raw.trim().ifEmpty { "[]" })
            return (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                WaiterReadyTicketDto(
                    kotId = o.getLong("kot_id"),
                    tableName = o.optString("table_name", "Order"),
                    station = o.optString("station", "Dapur"),
                    itemsSummary = o.optString("items_summary", "")
                )
            }
        }
    }
}
