package org.opensourcepos.android.domain.calculator

import java.io.ByteArrayOutputStream
import java.nio.charset.Charset
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Pure Kotlin ESC/POS binary command builder untuk printer thermal Bluetooth 58mm (32 kolom)
 * dan 80mm (48 kolom).
 */
object EscPosCommandBuilder {

    val CMD_INIT = byteArrayOf(0x1B, 0x40)                  // ESC @
    val CMD_ALIGN_LEFT = byteArrayOf(0x1B, 0x61, 0x00)      // ESC a 0
    val CMD_ALIGN_CENTER = byteArrayOf(0x1B, 0x61, 0x01)    // ESC a 1
    val CMD_ALIGN_RIGHT = byteArrayOf(0x1B, 0x61, 0x02)     // ESC a 2
    val CMD_BOLD_ON = byteArrayOf(0x1B, 0x45, 0x01)         // ESC E 1
    val CMD_BOLD_OFF = byteArrayOf(0x1B, 0x45, 0x00)        // ESC E 0
    val CMD_DOUBLE_HEIGHT_ON = byteArrayOf(0x1D, 0x21, 0x01)// GS ! 1
    val CMD_NORMAL_SIZE = byteArrayOf(0x1D, 0x21, 0x00)     // GS ! 0
    val CMD_FEED_4_LINES = byteArrayOf(0x1B, 0x64, 0x04)    // ESC d 4
    val CMD_PARTIAL_CUT = byteArrayOf(0x1D, 0x56, 0x42, 0x00) // GS V 66 0

    private val CHARSET: Charset = Charsets.UTF_8

    fun columnsForWidthMm(paperWidthMm: Int): Int = if (paperWidthMm >= 80) 48 else 32

    fun buildTestPrintBytes(companyName: String, paperWidthMm: Int = 58): ByteArray {
        val cols = columnsForWidthMm(paperWidthMm)
        val sep = "-".repeat(cols)
        val out = ByteArrayOutputStream()
        out.write(CMD_INIT)
        out.write(CMD_ALIGN_CENTER)
        out.write(CMD_BOLD_ON)
        out.write(CMD_DOUBLE_HEIGHT_ON)
        out.writeLine(companyName.uppercase().take(cols))
        out.write(CMD_NORMAL_SIZE)
        out.write(CMD_BOLD_OFF)
        out.writeLine("TEST PRINT ESC/POS (${paperWidthMm}mm)")
        out.writeLine(sep)
        out.write(CMD_ALIGN_LEFT)
        out.writeLine(formatRow("Lebar Kertas", "${paperWidthMm}mm ($cols col)", cols))
        out.writeLine(formatRow("Status", "OK", cols))
        out.writeLine(sep)
        out.write(CMD_ALIGN_CENTER)
        out.writeLine("OpenSourcePOS Android v2")
        out.write(CMD_FEED_4_LINES)
        out.write(CMD_PARTIAL_CUT)
        return out.toByteArray()
    }

    fun buildReceiptBytes(data: ReceiptData, paperWidthMm: Int = 58): ByteArray {
        val cols = columnsForWidthMm(paperWidthMm)
        val sep = "-".repeat(cols)
        val df = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
        val out = ByteArrayOutputStream()

        out.write(CMD_INIT)

        // Header
        out.write(CMD_ALIGN_CENTER)
        out.write(CMD_BOLD_ON)
        out.write(CMD_DOUBLE_HEIGHT_ON)
        out.writeLine(data.companyName.uppercase().take(cols))
        out.write(CMD_NORMAL_SIZE)
        out.write(CMD_BOLD_OFF)
        if (data.companyAddress.isNotBlank()) out.writeLine(data.companyAddress.take(cols))
        if (data.companyPhone.isNotBlank()) out.writeLine("Telp: ${data.companyPhone}".take(cols))
        if (data.receiptHeader.isNotBlank()) out.writeLine(data.receiptHeader.take(cols))
        out.writeLine(sep)

        // Meta
        out.write(CMD_ALIGN_LEFT)
        out.writeLine(formatRow("No. Struk", data.invoiceNumber ?: "POS-${data.saleId}", cols))
        out.writeLine(formatRow("Tanggal", df.format(Date(data.saleTimeMillis)), cols))
        out.writeLine(formatRow("Kasir", data.cashierName, cols))
        out.writeLine(formatRow("Tipe", data.saleTypeLabel, cols))
        if (!data.dinnerTableName.isNullOrBlank()) {
            out.writeLine(formatRow("Meja", data.dinnerTableName, cols))
        }
        if (!data.customerName.isNullOrBlank()) {
            out.writeLine(formatRow("Pelanggan", data.customerName, cols))
        }
        out.writeLine(sep)

        // Line items
        for (item in data.items) {
            out.writeLine(item.name.take(cols))
            val qtyStr = if (item.quantity % 1.0 == 0.0) item.quantity.toInt().toString() else item.quantity.toString()
            val detail = " $qtyStr x ${ReceiptFormatter.formatMoney(item.unitPrice, data.currencySymbol)}"
            val totalStr = ReceiptFormatter.formatMoney(item.lineTotal, data.currencySymbol)
            out.writeLine(formatRow(detail, totalStr, cols))
            if (item.discountAmount != 0.0) {
                out.writeLine(
                    formatRow(
                        " Diskon",
                        "-${ReceiptFormatter.formatMoney(kotlin.math.abs(item.discountAmount), data.currencySymbol)}",
                        cols
                    )
                )
            }
        }

        out.writeLine(sep)
        out.writeLine(formatRow("Subtotal", ReceiptFormatter.formatMoney(data.subtotal, data.currencySymbol), cols))
        if (data.totalDiscount != 0.0) {
            out.writeLine(
                formatRow(
                    "Diskon",
                    "-${ReceiptFormatter.formatMoney(kotlin.math.abs(data.totalDiscount), data.currencySymbol)}",
                    cols
                )
            )
        }
        if (data.taxBreakdown.isNotEmpty()) {
            data.taxBreakdown.forEach { (taxLabel, taxAmt) ->
                out.writeLine(formatRow(taxLabel, ReceiptFormatter.formatMoney(taxAmt, data.currencySymbol), cols))
            }
        } else if (data.totalTax != 0.0) {
            out.writeLine(formatRow("Pajak", ReceiptFormatter.formatMoney(data.totalTax, data.currencySymbol), cols))
        }

        out.write(CMD_BOLD_ON)
        out.writeLine(formatRow("TOTAL", ReceiptFormatter.formatMoney(data.grandTotal, data.currencySymbol), cols))
        out.write(CMD_BOLD_OFF)
        out.writeLine(sep)

        // Payments
        for (p in data.payments) {
            out.writeLine(formatRow(p.paymentType, ReceiptFormatter.formatMoney(p.amount, data.currencySymbol), cols))
        }
        if (data.changeDue > 0.0) {
            out.writeLine(formatRow("Kembalian", ReceiptFormatter.formatMoney(data.changeDue, data.currencySymbol), cols))
        }
        if (data.amountDue > 0.0) {
            out.writeLine(formatRow("Sisa", ReceiptFormatter.formatMoney(data.amountDue, data.currencySymbol), cols))
        }
        if (data.rewardPointsEarned > 0.0 || data.rewardPointsBalance != null) {
            out.writeLine(sep)
            if (data.rewardPointsEarned > 0.0) {
                out.writeLine(formatRow("Poin Didapat", "+${data.rewardPointsEarned}", cols))
            }
            if (data.rewardPointsBalance != null) {
                out.writeLine(formatRow("Saldo Poin", "${data.rewardPointsBalance}", cols))
            }
        }

        out.writeLine(sep)
        out.write(CMD_ALIGN_CENTER)
        if (data.receiptFooter.isNotBlank()) {
            out.writeLine(data.receiptFooter.take(cols))
        }
        out.write(CMD_FEED_4_LINES)
        out.write(CMD_PARTIAL_CUT)
        return out.toByteArray()
    }

    fun buildKotBytes(data: KotTicketData, paperWidthMm: Int = 58): ByteArray {
        val cols = columnsForWidthMm(paperWidthMm)
        val sep = "=".repeat(cols)
        val dash = "-".repeat(cols)
        val df = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
        val out = ByteArrayOutputStream()

        out.write(CMD_INIT)
        out.write(CMD_ALIGN_CENTER)
        out.write(CMD_BOLD_ON)
        out.write(CMD_DOUBLE_HEIGHT_ON)
        out.writeLine("*** TIKET DAPUR (KOT) ***".take(cols))
        out.write(CMD_NORMAL_SIZE)
        out.writeLine("KOT #${data.kotNumber}${if (data.isAddition) " (TAMBAHAN)" else ""}")
        out.write(CMD_BOLD_OFF)
        out.writeLine(sep)

        out.write(CMD_ALIGN_LEFT)
        if (!data.dinnerTableName.isNullOrBlank()) {
            out.write(CMD_BOLD_ON)
            out.writeLine(formatRow("MEJA", data.dinnerTableName, cols))
            out.write(CMD_BOLD_OFF)
        }
        out.writeLine(formatRow("Waktu", df.format(Date(data.printedAtMillis)), cols))
        out.writeLine(formatRow("Kasir", data.cashierName, cols))
        out.writeLine(dash)

        for (item in data.items) {
            val qtyStr = if (item.quantity % 1.0 == 0.0) item.quantity.toInt().toString() else item.quantity.toString()
            out.write(CMD_BOLD_ON)
            out.writeLine("+${qtyStr}x ${item.name}".take(cols))
            out.write(CMD_BOLD_OFF)
            if (item.modifiersSummary.isNotBlank()) {
                out.writeLine("   + ${item.modifiersSummary}".take(cols))
            }
            if (item.note.isNotBlank()) {
                out.writeLine("   Catatan: ${item.note}".take(cols))
            }
        }

        if (data.orderNote.isNotBlank()) {
            out.writeLine(dash)
            out.writeLine("Catatan Order: ${data.orderNote}".take(cols))
        }

        out.writeLine(sep)
        out.write(CMD_FEED_4_LINES)
        out.write(CMD_PARTIAL_CUT)
        return out.toByteArray()
    }

    private fun formatRow(left: String, right: String, width: Int): String {
        val cleanLeft = left.take((width - right.length - 1).coerceAtLeast(1))
        val space = (width - cleanLeft.length - right.length).coerceAtLeast(1)
        return cleanLeft + " ".repeat(space) + right
    }

    private fun ByteArrayOutputStream.writeLine(text: String) {
        write(text.toByteArray(CHARSET))
        write('\n'.code)
    }
}

data class KotLineItem(
    val itemId: Long,
    val name: String,
    val quantity: Double,
    val note: String = "",
    val modifiersSummary: String = ""
)

data class KotTicketData(
    val kotNumber: Long,
    val dinnerTableName: String?,
    val cashierName: String,
    val printedAtMillis: Long = System.currentTimeMillis(),
    val items: List<KotLineItem>,
    val orderNote: String = "",
    val isAddition: Boolean = false,
    val stationLabel: String = "Dapur",
    val orderTypeLabel: String = "Dine-In"
)
