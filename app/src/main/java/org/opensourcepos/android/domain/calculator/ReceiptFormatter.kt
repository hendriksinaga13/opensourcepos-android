package org.opensourcepos.android.domain.calculator

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ReceiptLineItem(
    val name: String,
    val quantity: Double,
    val unitPrice: Double,
    val discountAmount: Double,
    val lineTotal: Double,
    val modifiersSummary: String = "",
    val itemNote: String = ""
)

data class ReceiptPaymentItem(
    val paymentType: String,
    val amount: Double
)

data class ReceiptData(
    val companyName: String,
    val companyAddress: String,
    val companyPhone: String,
    val receiptHeader: String,
    val receiptFooter: String,
    val currencySymbol: String,
    val saleId: Long,
    val invoiceNumber: String?,
    val saleTimeMillis: Long,
    val cashierName: String,
    val customerName: String?,
    val saleTypeLabel: String,
    val items: List<ReceiptLineItem>,
    val subtotal: Double,
    val totalDiscount: Double,
    val totalTax: Double,
    val grandTotal: Double,
    val payments: List<ReceiptPaymentItem>,
    val changeDue: Double,
    val amountDue: Double,
    val dinnerTableName: String? = null,
    val taxBreakdown: Map<String, Double> = emptyMap(),
    val rewardPointsEarned: Double = 0.0,
    val rewardPointsBalance: Double? = null,
    val orderTypeLabel: String? = null,
    val deliveryChannelLabel: String? = null,
    val serviceChargeAmount: Double = 0.0
)

object ReceiptFormatter {

    fun formatMoney(amount: Double, currencySymbol: String = "Rp"): String {
        val symbols = DecimalFormatSymbols(Locale.forLanguageTag("id-ID")).apply {
            groupingSeparator = '.'
            decimalSeparator = ','
        }
        val hasFraction = amount % 1.0 != 0.0
        val pattern = if (hasFraction) "#,##0.00" else "#,##0"
        val formatted = DecimalFormat(pattern, symbols).format(amount)
        return "$currencySymbol$formatted"
    }

    fun formatPlainText(data: ReceiptData, width: Int = 36): String {
        val sep = "-".repeat(width)
        val sb = StringBuilder()
        val df = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())

        fun center(text: String): String {
            if (text.length >= width) return text
            val pad = (width - text.length) / 2
            return " ".repeat(pad) + text
        }

        fun row(left: String, right: String): String {
            val space = (width - left.length - right.length).coerceAtLeast(1)
            return left + " ".repeat(space) + right
        }

        sb.appendLine(center(data.companyName.uppercase()))
        if (data.companyAddress.isNotBlank()) sb.appendLine(center(data.companyAddress))
        if (data.companyPhone.isNotBlank()) sb.appendLine(center("Telp: ${data.companyPhone}"))
        if (data.receiptHeader.isNotBlank()) sb.appendLine(center(data.receiptHeader))
        sb.appendLine(sep)
        sb.appendLine(row("No. Struk", data.invoiceNumber ?: "POS-${data.saleId}"))
        sb.appendLine(row("Tanggal", df.format(Date(data.saleTimeMillis))))
        sb.appendLine(row("Kasir", data.cashierName))
        val orderInfo = buildString {
            append(data.orderTypeLabel ?: data.saleTypeLabel)
            if (!data.deliveryChannelLabel.isNullOrBlank() && data.deliveryChannelLabel != "Langsung") {
                append(" (${data.deliveryChannelLabel})")
            }
        }
        sb.appendLine(row("Pesanan", orderInfo))
        if (!data.dinnerTableName.isNullOrBlank()) {
            sb.appendLine(row("Meja", data.dinnerTableName))
        }
        if (!data.customerName.isNullOrBlank()) {
            sb.appendLine(row("Pelanggan", data.customerName))
        }
        sb.appendLine(sep)

        for (item in data.items) {
            sb.appendLine(item.name.take(width))
            if (item.modifiersSummary.isNotBlank()) {
                sb.appendLine("  + ${item.modifiersSummary}".take(width))
            }
            if (item.itemNote.isNotBlank()) {
                sb.appendLine("  * ${item.itemNote}".take(width))
            }
            val qtyStr = if (item.quantity % 1.0 == 0.0) item.quantity.toInt().toString() else item.quantity.toString()
            val detail = "  $qtyStr x ${formatMoney(item.unitPrice, data.currencySymbol)}"
            val totalStr = formatMoney(item.lineTotal, data.currencySymbol)
            sb.appendLine(row(detail, totalStr))
            if (item.discountAmount != 0.0) {
                sb.appendLine(row("  Diskon", "-${formatMoney(kotlin.math.abs(item.discountAmount), data.currencySymbol)}"))
            }
        }

        sb.appendLine(sep)
        sb.appendLine(row("Subtotal", formatMoney(data.subtotal, data.currencySymbol)))
        if (data.totalDiscount != 0.0) {
            sb.appendLine(row("Total Diskon", "-${formatMoney(kotlin.math.abs(data.totalDiscount), data.currencySymbol)}"))
        }
        if (data.serviceChargeAmount > 0.0) {
            sb.appendLine(row("Service Charge", formatMoney(data.serviceChargeAmount, data.currencySymbol)))
        }
        if (data.taxBreakdown.isNotEmpty()) {
            data.taxBreakdown.forEach { (taxName, taxAmt) ->
                sb.appendLine(row(taxName, formatMoney(taxAmt, data.currencySymbol)))
            }
        } else if (data.totalTax != 0.0) {
            sb.appendLine(row("Pajak", formatMoney(data.totalTax, data.currencySymbol)))
        }
        sb.appendLine(row("TOTAL", formatMoney(data.grandTotal, data.currencySymbol)))
        sb.appendLine(sep)

        for (p in data.payments) {
            sb.appendLine(row(p.paymentType, formatMoney(p.amount, data.currencySymbol)))
        }
        if (data.changeDue > 0.0) {
            sb.appendLine(row("Kembalian", formatMoney(data.changeDue, data.currencySymbol)))
        }
        if (data.amountDue > 0.0) {
            sb.appendLine(row("Sisa Tagihan", formatMoney(data.amountDue, data.currencySymbol)))
        }
        if (data.rewardPointsEarned > 0.0 || data.rewardPointsBalance != null) {
            sb.appendLine(sep)
            if (data.rewardPointsEarned > 0.0) {
                sb.appendLine(row("Poin Didapat", "+${data.rewardPointsEarned}"))
            }
            if (data.rewardPointsBalance != null) {
                sb.appendLine(row("Saldo Poin", "${data.rewardPointsBalance}"))
            }
        }

        sb.appendLine(sep)
        if (data.receiptFooter.isNotBlank()) {
            sb.appendLine(center(data.receiptFooter))
        }
        return sb.toString()
    }

    fun formatHtml(data: ReceiptData): String {
        val escaped = formatPlainText(data, width = 42)
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
        return """
            <!DOCTYPE html>
            <html>
            <head>
                <meta charset="UTF-8"/>
                <style>
                    body { font-family: monospace; font-size: 12px; padding: 12px; }
                    pre { white-space: pre-wrap; margin: 0; }
                </style>
            </head>
            <body><pre>$escaped</pre></body>
            </html>
        """.trimIndent()
    }
}
