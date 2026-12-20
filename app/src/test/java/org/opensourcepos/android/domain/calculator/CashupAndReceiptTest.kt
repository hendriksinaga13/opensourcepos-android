package org.opensourcepos.android.domain.calculator

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.opensourcepos.android.domain.security.PasswordHasher

class CashupAndReceiptTest {

    @Test
    fun cashupCalculator_computesExpectedAndVariance() {
        val expected = CashupCalculator.computeExpected(
            openAmountCash = 500_000.0,
            cashSales = 1_200_000.0,
            cardSales = 400_000.0,
            transferSales = 300_000.0,
            checkSales = 0.0,
            dueSales = 50_000.0,
            cashExpenses = 150_000.0,
            transferAmountCash = 200_000.0
        )
        // 500k + 1200k - 150k - 200k = 1350k
        assertEquals(1_350_000.0, expected.expectedCashInDrawer, 0.01)
        assertEquals(2_100_000.0, expected.expectedTotal, 0.01)

        val close = CashupCalculator.computeCloseVariance(
            expectedCash = expected.expectedCashInDrawer,
            countedCash = 1_340_000.0,
            countedCard = 700_000.0,
            countedCheck = 0.0,
            countedDue = 50_000.0
        )
        assertEquals(-10_000.0, close.cashVariance, 0.01)
        assertEquals(2_090_000.0, close.closedTotal, 0.01)
    }

    @Test
    fun receiptFormatter_containsHeaderItemsAndTotals() {
        val receipt = ReceiptData(
            companyName = "OpenSourcePOS Store",
            companyAddress = "Jl. Merdeka 1",
            companyPhone = "021-555",
            receiptHeader = "Selamat Datang",
            receiptFooter = "Terima Kasih",
            currencySymbol = "Rp",
            saleId = 10L,
            invoiceNumber = "POS-10",
            saleTimeMillis = 1_700_000_000_000L,
            cashierName = "Admin OSPOS",
            customerName = "Budi",
            saleTypeLabel = "Penjualan",
            items = listOf(ReceiptLineItem("Kopi Arabika", 2.0, 50_000.0, 0.0, 100_000.0)),
            subtotal = 100_000.0,
            totalDiscount = 0.0,
            totalTax = 11_000.0,
            grandTotal = 111_000.0,
            payments = listOf(ReceiptPaymentItem("Cash", 120_000.0)),
            changeDue = 9_000.0,
            amountDue = 0.0
        )
        val text = ReceiptFormatter.formatPlainText(receipt)
        assertTrue(text.contains("OPENSOURCEPOS STORE"))
        assertTrue(text.contains("POS-10"))
        assertTrue(text.contains("Kopi Arabika"))
        assertTrue(text.contains("Kembalian"))
        assertTrue(text.contains("Terima Kasih"))
    }

    @Test
    fun passwordHasher_hashesAndVerifies() {
        val hash = PasswordHasher.hash("pointofsale")
        assertTrue(PasswordHasher.verify("pointofsale", hash))
        assertFalse(PasswordHasher.verify("wrongpass", hash))
    }
}
