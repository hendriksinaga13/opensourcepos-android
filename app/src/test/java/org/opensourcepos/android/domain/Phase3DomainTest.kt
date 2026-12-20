package org.opensourcepos.android.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.opensourcepos.android.domain.calculator.CashupCalculator
import org.opensourcepos.android.domain.calculator.EscPosCommandBuilder
import org.opensourcepos.android.domain.calculator.KotLineItem
import org.opensourcepos.android.domain.calculator.KotTicketData
import org.opensourcepos.android.domain.export.BackupChecksumUtil
import org.opensourcepos.android.domain.export.CsvExporter

class Phase3DomainTest {

    @Test
    fun escPosKotBuilderFormatsKitchenTicketWithoutPricesAndWithCut() {
        val ticket = KotTicketData(
            kotNumber = 12L,
            dinnerTableName = "Meja 5",
            cashierName = "Rina",
            items = listOf(
                KotLineItem(1L, "Nasi Goreng Spesial", 2.0, "Pedas"),
                KotLineItem(2L, "Es Teh Manis", 1.0)
            ),
            orderNote = "Segera sajikan",
            isAddition = true
        )

        val bytes = EscPosCommandBuilder.buildKotBytes(ticket, paperWidthMm = 58)
        assertEquals(0x1B.toByte(), bytes[0])
        assertEquals(0x40.toByte(), bytes[1])

        val cut = EscPosCommandBuilder.CMD_PARTIAL_CUT
        assertEquals(cut[0], bytes[bytes.size - 4])
        assertEquals(cut[1], bytes[bytes.size - 3])
        assertEquals(cut[2], bytes[bytes.size - 2])
        assertEquals(cut[3], bytes[bytes.size - 1])

        val decoded = String(bytes, Charsets.UTF_8)
        assertTrue(decoded.contains("TIKET DAPUR"))
        assertTrue(decoded.contains("(TAMBAHAN)"))
        assertTrue(decoded.contains("Meja 5"))
        assertTrue(decoded.contains("+2x Nasi Goreng Spesial"))
        assertTrue(decoded.contains("Pedas"))
        assertFalse(decoded.contains("Rp"))
    }

    @Test
    fun csvExporterEscapesCommasQuotesAndNewlinesRfc4180() {
        val csv = CsvExporter.buildCsv(
            headers = listOf("Name", "Note"),
            rows = listOf(
                listOf("Kopi, Arabika", "Rasa \"Asam\" Segar"),
                listOf("Teh\nHijau", "Normal")
            )
        )
        assertTrue(csv.contains("\"Kopi, Arabika\",\"Rasa \"\"Asam\"\" Segar\""))
        assertTrue(csv.contains("\"Teh\nHijau\",Normal"))
    }

    @Test
    fun backupChecksumDetectsTamperedBytes() {
        val payload = "SQLite format 3 sample payload".toByteArray(Charsets.UTF_8)
        val hex = BackupChecksumUtil.sha256Hex(payload)
        assertEquals(64, hex.length)
        assertTrue(BackupChecksumUtil.verifySha256(payload, hex))

        val tampered = payload.copyOf().also { it[0] = (it[0].toInt() xor 0xFF).toByte() }
        assertFalse(BackupChecksumUtil.verifySha256(tampered, hex))
    }

    @Test
    fun cashupCalculatorIncludesArCashCollections() {
        val summary = CashupCalculator.computeExpected(
            openAmountCash = 100_000.0,
            cashSales = 250_000.0,
            cardSales = 50_000.0,
            transferSales = 0.0,
            checkSales = 0.0,
            dueSales = 75_000.0,
            cashExpenses = 20_000.0,
            transferAmountCash = 30_000.0,
            arCashCollections = 40_000.0
        )
        // Expected cash = 100k + 250k + 40k - 20k - 30k = 340k
        assertEquals(340_000.0, summary.expectedCashInDrawer, 0.01)
        assertEquals(40_000.0, summary.arCashCollections, 0.01)
    }
}
