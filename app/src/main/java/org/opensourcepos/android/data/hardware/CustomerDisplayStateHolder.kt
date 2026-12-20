package org.opensourcepos.android.data.hardware

import android.content.Context
import android.hardware.display.DisplayManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.opensourcepos.android.domain.calculator.QrMatrixEncoder
import org.opensourcepos.android.domain.calculator.ReservationCalculator

data class CustomerDisplayLineItem(
    val name: String,
    val quantity: Double,
    val unitPrice: Double,
    val lineTotal: Double,
    val modifiersSummary: String = ""
)

data class CustomerDisplaySnapshot(
    val companyName: String = "OpenSourcePOS",
    val currencySymbol: String = "Rp",
    val tableName: String? = null,
    val orderTypeLabel: String = "Dine-In",
    val items: List<CustomerDisplayLineItem> = emptyList(),
    val subtotal: Double = 0.0,
    val totalDiscount: Double = 0.0,
    val serviceCharge: Double = 0.0,
    val totalTax: Double = 0.0,
    val grandTotal: Double = 0.0,
    val totalPaid: Double = 0.0,
    val changeDue: Double = 0.0,
    val activeQrisPayload: String = "",
    val activeQrisAmount: Double = 0.0,
    val activeQrisSvg: String = "",
    val welcomeMessage: String = "Selamat Datang! Terima kasih telah berkunjung.",
    val updatedAtMillis: Long = System.currentTimeMillis()
)

/**
 * Shared state holder untuk Customer-Facing Display (CFD) baik melalui
 * Web Wi-Fi (/cfd) maupun Android Dual-Screen Presentation (Sunmi/iMin).
 */
class CustomerDisplayStateHolder {
    private val _snapshot = MutableStateFlow(CustomerDisplaySnapshot())
    val snapshot: StateFlow<CustomerDisplaySnapshot> = _snapshot.asStateFlow()

    fun updateCart(snapshot: CustomerDisplaySnapshot) {
        _snapshot.value = snapshot.copy(
            activeQrisPayload = _snapshot.value.activeQrisPayload,
            activeQrisAmount = _snapshot.value.activeQrisAmount,
            activeQrisSvg = _snapshot.value.activeQrisSvg,
            updatedAtMillis = System.currentTimeMillis()
        )
    }

    fun showActiveQris(dynamicPayload: String, amount: Double) {
        val svg = runCatching {
            val matrix = QrMatrixEncoder.encode(dynamicPayload)
            ReservationCalculator.renderQrMatrixToSvg(matrix)
        }.getOrDefault("")
        _snapshot.value = _snapshot.value.copy(
            activeQrisPayload = dynamicPayload,
            activeQrisAmount = amount,
            activeQrisSvg = svg,
            updatedAtMillis = System.currentTimeMillis()
        )
    }

    fun clearActiveQris() {
        _snapshot.value = _snapshot.value.copy(
            activeQrisPayload = "",
            activeQrisAmount = 0.0,
            activeQrisSvg = "",
            updatedAtMillis = System.currentTimeMillis()
        )
    }

    fun detectSecondaryPresentationDisplayCount(context: Context): Int = runCatching {
        val dm = context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
        dm?.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION)?.size ?: 0
    }.getOrDefault(0)
}
