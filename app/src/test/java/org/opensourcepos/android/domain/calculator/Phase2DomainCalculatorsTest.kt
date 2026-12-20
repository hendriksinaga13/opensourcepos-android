package org.opensourcepos.android.domain.calculator

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.opensourcepos.android.domain.model.TaxRoundingCode

class Phase2DomainCalculatorsTest {

    @Test
    fun multiTierCascadingTaxExclusiveComputesCompoundTax() {
        // Base 100.000 -> Tier 1 (PPN 10%, cascade 0) = 10.000
        // Tier 2 (Pajak Daerah 5%, cascade 1) applies on 110.000 = 5.500
        val result = TaxAndDiscountCalculator.calculateLine(
            input = LineCalculationInput(
                itemId = 1L,
                name = "Menu Spesial",
                quantity = 1.0,
                unitPrice = 100_000.0,
                taxes = listOf(
                    TaxRateInput("PPN", 10.0, cascadeSequence = 0, roundingCode = TaxRoundingCode.HALF_UP),
                    TaxRateInput("PB1", 5.0, cascadeSequence = 1, roundingCode = TaxRoundingCode.HALF_UP)
                )
            ),
            taxIncluded = false
        )
        assertEquals(100_000.0, result.netBeforeTax, 0.01)
        assertEquals(15_500.0, result.totalTax, 0.01)
        assertEquals(115_500.0, result.lineTotal, 0.01)
        assertEquals(2, result.taxes.size)
        assertEquals(10_000.0, result.taxes[0].amount, 0.01)
        assertEquals(5_500.0, result.taxes[1].amount, 0.01)
    }

    @Test
    fun multiTierCascadingTaxInclusiveExtractsBaseAndTaxes() {
        // Reverse of above: total = 115.500 with 10% + cascading 5% -> base = 100.000, tax1 = 10.000, tax2 = 5.500
        val result = TaxAndDiscountCalculator.calculateLine(
            input = LineCalculationInput(
                itemId = 1L,
                name = "Menu Spesial",
                quantity = 1.0,
                unitPrice = 115_500.0,
                taxes = listOf(
                    TaxRateInput("PPN", 10.0, cascadeSequence = 0),
                    TaxRateInput("PB1", 5.0, cascadeSequence = 1)
                )
            ),
            taxIncluded = true
        )
        assertEquals(100_000.0, result.netBeforeTax, 0.01)
        assertEquals(15_500.0, result.totalTax, 0.01)
        assertEquals(115_500.0, result.lineTotal, 0.01)
    }

    @Test
    fun rewardsCalculatorComputesEarnAndCappedRedemption() {
        // Grand total Rp200.000, package 5%, 1 point = Rp1.000 -> reward money Rp10.000 -> 10 points
        val earned = RewardsCalculator.calculateEarnedPoints(
            grandTotal = 200_000.0,
            pointsPercent = 5.0,
            pointCurrencyValue = 1_000.0
        )
        assertEquals(10.0, earned, 0.01)

        // Customer has 15 points (Rp15.000), tries to redeem 20 points against Rp12.000 due -> capped at 12 points / Rp12.000
        val redemption = RewardsCalculator.calculateRedemption(
            availablePoints = 15.0,
            requestedPoints = 20.0,
            pointCurrencyValue = 1_000.0,
            maxAmountDue = 12_000.0
        )
        assertEquals(12.0, redemption.pointsUsed, 0.01)
        assertEquals(12_000.0, redemption.currencyValue, 0.01)
    }

    @Test
    fun escPosCommandBuilderContainsInitCutAndReceiptFields() {
        val receipt = ReceiptData(
            companyName = "Toko Kopi Nusantara",
            companyAddress = "Jl. Sudirman 10",
            companyPhone = "021-123456",
            receiptHeader = "Halo",
            receiptFooter = "Terima Kasih",
            currencySymbol = "Rp",
            saleId = 7L,
            invoiceNumber = "POS-7",
            saleTimeMillis = 1_700_000_000_000L,
            cashierName = "Admin",
            customerName = "Budi",
            saleTypeLabel = "Penjualan",
            items = listOf(ReceiptLineItem("Kopi Latte", 2.0, 25_000.0, 0.0, 50_000.0)),
            subtotal = 50_000.0,
            totalDiscount = 0.0,
            totalTax = 5_500.0,
            grandTotal = 55_500.0,
            payments = listOf(ReceiptPaymentItem("Cash", 60_000.0)),
            changeDue = 4_500.0,
            amountDue = 0.0,
            dinnerTableName = "Meja 3",
            taxBreakdown = mapOf("PPN (11.0%)" to 5_500.0),
            rewardPointsEarned = 2.0,
            rewardPointsBalance = 12.0
        )

        val bytes58 = EscPosCommandBuilder.buildReceiptBytes(receipt, paperWidthMm = 58)
        val bytes80 = EscPosCommandBuilder.buildReceiptBytes(receipt, paperWidthMm = 80)

        // Starts with ESC @ (0x1B 0x40)
        assertEquals(0x1B.toByte(), bytes58[0])
        assertEquals(0x40.toByte(), bytes58[1])

        // Ends with GS V 66 0 (partial cut)
        val cut = EscPosCommandBuilder.CMD_PARTIAL_CUT
        assertEquals(cut[0], bytes58[bytes58.size - 4])
        assertEquals(cut[1], bytes58[bytes58.size - 3])
        assertEquals(cut[2], bytes58[bytes58.size - 2])
        assertEquals(cut[3], bytes58[bytes58.size - 1])

        val decoded = String(bytes58, Charsets.UTF_8)
        assertTrue(decoded.contains("TOKO KOPI NUSANTARA"))
        assertTrue(decoded.contains("Meja 3"))
        assertTrue(decoded.contains("Poin Didapat"))
        assertTrue(bytes80.size > bytes58.size)
    }
}
