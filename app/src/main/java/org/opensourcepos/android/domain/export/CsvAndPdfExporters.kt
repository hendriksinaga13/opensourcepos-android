package org.opensourcepos.android.domain.export

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import org.opensourcepos.android.domain.calculator.ReceiptFormatter
import java.io.OutputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object BackupChecksumUtil {
    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun verifySha256(bytes: ByteArray, expectedHex: String): Boolean =
        sha256Hex(bytes).equals(expectedHex.trim(), ignoreCase = true)
}

object CsvExporter {

    fun escapeCsv(value: Any?): String {
        val raw = value?.toString().orEmpty()
        return if (raw.contains(',') || raw.contains('"') || raw.contains('\n') || raw.contains('\r')) {
            "\"${raw.replace("\"", "\"\"")}\""
        } else {
            raw
        }
    }

    fun buildCsv(headers: List<String>, rows: List<List<Any?>>): String {
        val sb = StringBuilder()
        sb.appendLine(headers.joinToString(",") { escapeCsv(it) })
        for (row in rows) {
            sb.appendLine(row.joinToString(",") { escapeCsv(it) })
        }
        return sb.toString()
    }
}

data class ReportPdfInput(
    val companyName: String,
    val periodLabel: String,
    val currencySymbol: String,
    val transactionCount: Int,
    val grossSales: Double,
    val totalDiscount: Double,
    val totalTax: Double,
    val totalCogs: Double,
    val grossProfit: Double,
    val totalExpenses: Double,
    val paymentRows: List<Pair<String, Double>>,
    val topItems: List<Triple<String, Double, Double>> // name, qty, revenue
)

object ReportPdfGenerator {

    fun generateSummaryPdf(input: ReportPdfInput, outputStream: OutputStream) {
        val doc = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create() // A4 portrait (72 dpi)
        val page = doc.startPage(pageInfo)
        val canvas: Canvas = page.canvas

        val titlePaint = Paint().apply {
            color = Color.BLACK
            textSize = 18f
            isFakeBoldText = true
        }
        val headingPaint = Paint().apply {
            color = Color.rgb(30, 58, 95)
            textSize = 13f
            isFakeBoldText = true
        }
        val bodyPaint = Paint().apply {
            color = Color.DKGRAY
            textSize = 11f
        }
        val linePaint = Paint().apply {
            color = Color.LTGRAY
            strokeWidth = 1f
        }

        val df = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
        var y = 44f
        val left = 36f
        val right = 559f

        canvas.drawText(input.companyName.uppercase(), left, y, titlePaint)
        y += 20f
        canvas.drawText("Laporan Ringkasan Penjualan — ${input.periodLabel}", left, y, bodyPaint)
        y += 16f
        canvas.drawText("Dicetak: ${df.format(Date())}", left, y, bodyPaint)
        y += 14f
        canvas.drawLine(left, y, right, y, linePaint)
        y += 22f

        fun drawRow(label: String, value: String) {
            canvas.drawText(label, left, y, bodyPaint)
            val w = bodyPaint.measureText(value)
            canvas.drawText(value, right - w, y, bodyPaint)
            y += 18f
        }

        canvas.drawText("1. Ringkasan Keuangan", left, y, headingPaint)
        y += 20f
        drawRow("Jumlah Transaksi", "${input.transactionCount}")
        drawRow("Total Penjualan (Omzet)", ReceiptFormatter.formatMoney(input.grossSales, input.currencySymbol))
        drawRow("Total Diskon", ReceiptFormatter.formatMoney(input.totalDiscount, input.currencySymbol))
        drawRow("Total Pajak", ReceiptFormatter.formatMoney(input.totalTax, input.currencySymbol))
        drawRow("Total HPP (COGS)", ReceiptFormatter.formatMoney(input.totalCogs, input.currencySymbol))
        drawRow("Laba Kotor", ReceiptFormatter.formatMoney(input.grossProfit, input.currencySymbol))
        drawRow("Total Pengeluaran", ReceiptFormatter.formatMoney(input.totalExpenses, input.currencySymbol))
        drawRow("Laba Bersih Estimasi", ReceiptFormatter.formatMoney(input.grossProfit - input.totalExpenses, input.currencySymbol))

        y += 10f
        canvas.drawLine(left, y, right, y, linePaint)
        y += 22f
        canvas.drawText("2. Rincian Metode Pembayaran", left, y, headingPaint)
        y += 20f
        if (input.paymentRows.isEmpty()) {
            canvas.drawText("Tidak ada transaksi pada periode ini.", left, y, bodyPaint)
            y += 18f
        } else {
            input.paymentRows.take(10).forEach { (method, amt) ->
                drawRow(method, ReceiptFormatter.formatMoney(amt, input.currencySymbol))
            }
        }

        y += 10f
        canvas.drawLine(left, y, right, y, linePaint)
        y += 22f
        canvas.drawText("3. Top Produk Terlaris", left, y, headingPaint)
        y += 20f
        if (input.topItems.isEmpty()) {
            canvas.drawText("Tidak ada data produk terjual.", left, y, bodyPaint)
        } else {
            input.topItems.take(12).forEach { (name, qty, rev) ->
                if (y < 800f) {
                    drawRow("${name.take(36)} (Qty: ${qty.toInt()})", ReceiptFormatter.formatMoney(rev, input.currencySymbol))
                }
            }
        }

        doc.finishPage(page)
        doc.writeTo(outputStream)
        doc.close()
    }
}
