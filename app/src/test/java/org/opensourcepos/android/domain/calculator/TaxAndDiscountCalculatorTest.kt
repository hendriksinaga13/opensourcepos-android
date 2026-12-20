package org.opensourcepos.android.domain.calculator

import org.junit.Assert.assertEquals
import org.junit.Test
import org.opensourcepos.android.domain.model.DiscountType

class TaxAndDiscountCalculatorTest {

    @Test
    fun calculateLine_taxExclusiveWithPercentDiscount() {
        val input = LineCalculationInput(
            itemId = 1L,
            name = "Kopi Arabika",
            quantity = 2.0,
            unitPrice = 50_000.0,
            discount = 10.0,
            discountType = DiscountType.PERCENT,
            taxes = listOf(TaxRateInput("PPN", 11.0)),
            customerTaxable = true
        )
        val result = TaxAndDiscountCalculator.calculateLine(input, taxIncluded = false)
        assertEquals(100_000.0, result.grossSubtotal, 0.01)
        assertEquals(10_000.0, result.discountAmount, 0.01)
        assertEquals(90_000.0, result.netBeforeTax, 0.01)
        assertEquals(9_900.0, result.totalTax, 0.01)
        assertEquals(99_900.0, result.lineTotal, 0.01)
    }

    @Test
    fun calculateLine_taxInclusive() {
        val input = LineCalculationInput(
            itemId = 1L,
            name = "Teh Hijau",
            quantity = 1.0,
            unitPrice = 11_100.0,
            taxes = listOf(TaxRateInput("PPN", 11.0)),
            customerTaxable = true
        )
        val result = TaxAndDiscountCalculator.calculateLine(input, taxIncluded = true)
        assertEquals(10_000.0, result.netBeforeTax, 0.01)
        assertEquals(1_100.0, result.totalTax, 0.01)
        assertEquals(11_100.0, result.lineTotal, 0.01)
    }

    @Test
    fun calculateLine_nonTaxableCustomerSkipsTax() {
        val input = LineCalculationInput(
            itemId = 2L,
            name = "Roti",
            quantity = 2.0,
            unitPrice = 20_000.0,
            discount = 5_000.0,
            discountType = DiscountType.FIXED,
            taxes = listOf(TaxRateInput("PPN", 11.0)),
            customerTaxable = false
        )
        val result = TaxAndDiscountCalculator.calculateLine(input, taxIncluded = false)
        assertEquals(5_000.0, result.discountAmount, 0.01)
        assertEquals(0.0, result.totalTax, 0.01)
        assertEquals(35_000.0, result.lineTotal, 0.01)
    }

    @Test
    fun calculateCart_splitPaymentsAndChangeDue() {
        val lines = listOf(
            LineCalculationInput(1L, "A", 2.0, 25_000.0),
            LineCalculationInput(2L, "B", 1.0, 30_000.0)
        )
        val totals = TaxAndDiscountCalculator.calculateCart(
            lines = lines,
            payments = listOf(50_000.0, 50_000.0),
            taxIncluded = false
        )
        assertEquals(80_000.0, totals.grandTotal, 0.01)
        assertEquals(100_000.0, totals.totalPaid, 0.01)
        assertEquals(0.0, totals.amountDue, 0.01)
        assertEquals(20_000.0, totals.changeDue, 0.01)
    }

    @Test
    fun calculateLine_returnNegativeQuantity() {
        val input = LineCalculationInput(
            itemId = 1L,
            name = "Retur Barang",
            quantity = -2.0,
            unitPrice = 10_000.0,
            taxes = listOf(TaxRateInput("PPN", 10.0))
        )
        val result = TaxAndDiscountCalculator.calculateLine(input, taxIncluded = false)
        assertEquals(-20_000.0, result.netBeforeTax, 0.01)
        assertEquals(-2_000.0, result.totalTax, 0.01)
        assertEquals(-22_000.0, result.lineTotal, 0.01)
    }
}
