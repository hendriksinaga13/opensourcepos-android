package org.opensourcepos.android.data.remote

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

data class WaiterSession(
    val token: String,
    val employeeId: Long,
    val staffName: String,
    val loginAtMillis: Long = System.currentTimeMillis()
)

data class BillRequestAlert(
    val requestId: String = UUID.randomUUID().toString().take(8),
    val tableId: Long,
    val tableName: String,
    val requestedBy: String,
    val requestedAtMillis: Long = System.currentTimeMillis()
)

data class WaiterTableDto(
    val tableId: Long,
    val name: String,
    val areaName: String,
    val seats: Int,
    val occupied: Boolean,
    val openSaleId: Long? = null,
    val openTotal: Double = 0.0
)

data class WaiterMenuDto(
    val itemId: Long,
    val name: String,
    val category: String,
    val unitPrice: Double,
    val availablePortions: Int? = null,
    val hasImage: Boolean = false
)

data class WaiterReadyTicketDto(
    val kotId: Long,
    val tableName: String,
    val station: String,
    val itemsSummary: String
)

data class WaiterOrderLineInput(
    val itemId: Long,
    val quantity: Double,
    val itemNote: String = ""
)

/**
 * Manajemen sesi pelayan (in-memory token) & antrean notifikasi "Minta Bill" di Host POS.
 */
class WaiterLanStateManager {
    private val sessions = ConcurrentHashMap<String, WaiterSession>()
    private val _billRequests = MutableStateFlow<List<BillRequestAlert>>(emptyList())
    val billRequests: StateFlow<List<BillRequestAlert>> = _billRequests.asStateFlow()

    fun createSession(employeeId: Long, staffName: String): WaiterSession {
        val token = "WTR-${UUID.randomUUID().toString().replace("-", "").take(16).uppercase()}"
        val session = WaiterSession(token, employeeId, staffName)
        sessions[token] = session
        return session
    }

    fun validateToken(token: String?): WaiterSession? {
        if (token.isNullOrBlank()) return null
        return sessions[token.trim()]
    }

    fun revokeSession(token: String) {
        sessions.remove(token.trim())
    }

    fun requestBill(tableId: Long, tableName: String, requestedBy: String): BillRequestAlert {
        val current = _billRequests.value.filterNot { it.tableId == tableId }
        val alert = BillRequestAlert(tableId = tableId, tableName = tableName, requestedBy = requestedBy)
        _billRequests.value = listOf(alert) + current
        return alert
    }

    fun dismissBillRequest(tableId: Long) {
        _billRequests.value = _billRequests.value.filterNot { it.tableId == tableId }
    }
}
