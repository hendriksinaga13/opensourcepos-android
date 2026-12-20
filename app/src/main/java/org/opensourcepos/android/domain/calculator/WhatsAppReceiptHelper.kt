package org.opensourcepos.android.domain.calculator

import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Helper pemformatan Struk Digital ramah WhatsApp dan normalisasi nomor HP Indonesia.
 */
object WhatsAppReceiptHelper {

    /**
     * Menormalisasi nomor HP Indonesia menjadi format internasional tanpa '+':
     * - "0812-3456-789" -> "628123456789"
     * - "+62 812 3456 789" -> "628123456789"
     * - "8123456789" -> "628123456789"
     */
    fun normalizeIndonesianPhone(raw: String): String {
        val digits = raw.filter { it.isDigit() }
        if (digits.isEmpty()) return ""
        return when {
            digits.startsWith("62") -> digits
            digits.startsWith("0") -> "62" + digits.drop(1)
            digits.startsWith("8") -> "62$digits"
            else -> digits
        }
    }

    fun formatWhatsAppText(data: ReceiptData): String {
        val df = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
        val sb = StringBuilder()
        sb.appendLine("*${data.companyName.uppercase()}*")
        if (data.companyAddress.isNotBlank()) sb.appendLine(data.companyAddress)
        if (data.companyPhone.isNotBlank()) sb.appendLine("Telp: ${data.companyPhone}")
        sb.appendLine("------------------------------")
        sb.appendLine("No. Struk: *${data.invoiceNumber ?: "POS-${data.saleId}"}*")
        sb.appendLine("Tanggal: ${df.format(Date(data.saleTimeMillis))}")
        sb.appendLine("Kasir: ${data.cashierName}")
        val orderInfo = buildString {
            append(data.orderTypeLabel ?: data.saleTypeLabel)
            if (!data.deliveryChannelLabel.isNullOrBlank() && data.deliveryChannelLabel != "Langsung") {
                append(" (${data.deliveryChannelLabel})")
            }
        }
        sb.appendLine("Pesanan: $orderInfo")
        if (!data.dinnerTableName.isNullOrBlank()) sb.appendLine("Meja: ${data.dinnerTableName}")
        if (!data.customerName.isNullOrBlank()) sb.appendLine("Pelanggan: ${data.customerName}")
        sb.appendLine("------------------------------")

        for (item in data.items) {
            val qtyStr = if (item.quantity % 1.0 == 0.0) item.quantity.toInt().toString() else item.quantity.toString()
            sb.appendLine("• ${item.name} (${qtyStr}x) — ${ReceiptFormatter.formatMoney(item.lineTotal, data.currencySymbol)}")
            if (item.modifiersSummary.isNotBlank()) sb.appendLine("  _+ ${item.modifiersSummary}_")
            if (item.itemNote.isNotBlank()) sb.appendLine("  _Catatan: ${item.itemNote}_")
        }

        sb.appendLine("------------------------------")
        sb.appendLine("Subtotal: ${ReceiptFormatter.formatMoney(data.subtotal, data.currencySymbol)}")
        if (data.totalDiscount != 0.0) {
            sb.appendLine("Diskon: -${ReceiptFormatter.formatMoney(kotlin.math.abs(data.totalDiscount), data.currencySymbol)}")
        }
        if (data.serviceChargeAmount > 0.0) {
            sb.appendLine("Service Charge: ${ReceiptFormatter.formatMoney(data.serviceChargeAmount, data.currencySymbol)}")
        }
        if (data.totalTax != 0.0) {
            sb.appendLine("Pajak/PB1: ${ReceiptFormatter.formatMoney(data.totalTax, data.currencySymbol)}")
        }
        sb.appendLine("*TOTAL: ${ReceiptFormatter.formatMoney(data.grandTotal, data.currencySymbol)}*")
        data.payments.forEach { p ->
            sb.appendLine("Bayar (${p.paymentType}): ${ReceiptFormatter.formatMoney(p.amount, data.currencySymbol)}")
        }
        if (data.changeDue > 0.0) {
            sb.appendLine("Kembalian: ${ReceiptFormatter.formatMoney(data.changeDue, data.currencySymbol)}")
        }
        if (data.receiptFooter.isNotBlank()) {
            sb.appendLine()
            sb.appendLine("_${data.receiptFooter}_")
        }
        return sb.toString().trim()
    }

    fun buildWhatsAppUri(rawPhone: String, message: String): String {
        val phone = normalizeIndonesianPhone(rawPhone)
        val encoded = URLEncoder.encode(message, "UTF-8")
        return if (phone.isNotBlank()) {
            "https://wa.me/$phone?text=$encoded"
        } else {
            "https://wa.me/?text=$encoded"
        }
    }
}
