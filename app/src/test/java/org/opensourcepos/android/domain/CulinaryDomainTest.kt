package org.opensourcepos.android.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.opensourcepos.android.domain.calculator.CulinaryPricingCalculator
import org.opensourcepos.android.domain.calculator.EscPosCommandBuilder
import org.opensourcepos.android.domain.calculator.KotLineItem
import org.opensourcepos.android.domain.calculator.KotTicketData
import org.opensourcepos.android.domain.calculator.ReceiptData
import org.opensourcepos.android.domain.calculator.ReceiptFormatter
import org.opensourcepos.android.domain.calculator.ReceiptLineItem
import org.opensourcepos.android.domain.calculator.ReceiptPaymentItem
import org.opensourcepos.android.domain.calculator.RecipeIngredientCost
import org.opensourcepos.android.domain.model.OrderType

class CulinaryDomainTest {

    @Test
    fun effectiveUnitPriceAddsModifiersAndOjolMarkup() {
        // Base Rp25.000 + Topping Keju Rp5.000 + Telur Rp3.000 = Rp33.000; GoFood +20% = Rp39.600
        val effective = CulinaryPricingCalculator.calculateEffectiveUnitPrice(
            baseUnitPrice = 25_000.0,
            modifierPriceDeltas = listOf(5_000.0, 3_000.0),
            deliveryMarkupPercent = 20.0
        )
        assertEquals(39_600.0, effective, 0.01)

        // Dine-In without markup
        val dineInPrice = CulinaryPricingCalculator.calculateEffectiveUnitPrice(
            baseUnitPrice = 25_000.0,
            modifierPriceDeltas = listOf(5_000.0),
            deliveryMarkupPercent = 0.0
        )
        assertEquals(30_000.0, dineInPrice, 0.01)
    }

    @Test
    fun serviceChargeAndCascadingPb1AppliesForDineInAndSkipsTakeaway() {
        // Subtotal 100.000, base PB1 10% = 10.000, baseGrand = 110.000
        // Service Charge 5% = 5.000, cascading PB1 10% on SC = 500
        // Adjusted total tax = 10.500, adjusted grand total = 115.500
        val dineIn = CulinaryPricingCalculator.calculateServiceChargeAndPb1(
            netSubtotal = 100_000.0,
            baseTotalTax = 10_000.0,
            baseGrandTotal = 110_000.0,
            orderType = OrderType.DINE_IN,
            serviceChargeEnabled = true,
            serviceChargePercent = 5.0,
            serviceChargeDineInOnly = true,
            pb1CascadeOnServiceCharge = true,
            pb1Percent = 10.0
        )
        assertEquals(5_000.0, dineIn.serviceChargeAmount, 0.01)
        assertEquals(500.0, dineIn.pb1ExtraTaxOnServiceCharge, 0.01)
        assertEquals(10_500.0, dineIn.adjustedTotalTax, 0.01)
        assertEquals(115_500.0, dineIn.adjustedGrandTotal, 0.01)

        // Takeaway with dineInOnly = true -> SC = 0, no extra PB1
        val takeaway = CulinaryPricingCalculator.calculateServiceChargeAndPb1(
            netSubtotal = 100_000.0,
            baseTotalTax = 10_000.0,
            baseGrandTotal = 110_000.0,
            orderType = OrderType.TAKEAWAY,
            serviceChargeEnabled = true,
            serviceChargePercent = 5.0,
            serviceChargeDineInOnly = true,
            pb1CascadeOnServiceCharge = true,
            pb1Percent = 10.0
        )
        assertEquals(0.0, takeaway.serviceChargeAmount, 0.01)
        assertEquals(0.0, takeaway.pb1ExtraTaxOnServiceCharge, 0.01)
        assertEquals(10_000.0, takeaway.adjustedTotalTax, 0.01)
        assertEquals(110_000.0, takeaway.adjustedGrandTotal, 0.01)
    }

    @Test
    fun recipeFoodCostCalculatesAccurately() {
        val foodCost = CulinaryPricingCalculator.calculateRecipeFoodCost(
            listOf(
                RecipeIngredientCost(ingredientCostPrice = 18_000.0, quantityRequired = 0.25), // 4.500
                RecipeIngredientCost(ingredientCostPrice = 2_500.0, quantityRequired = 1.0),   // 2.500
                RecipeIngredientCost(ingredientCostPrice = 12_000.0, quantityRequired = 0.1)   // 1.200
            )
        )
        assertEquals(8_200.0, foodCost, 0.01)
    }

    @Test
    fun splitBillEvenlyPreservesTotalWithoutRoundingLoss() {
        val shares = CulinaryPricingCalculator.splitBillEvenly(100_000.0, 3)
        assertEquals(3, shares.size)
        assertEquals(100_000.0, shares.sum(), 0.001)
        assertEquals(33_333.34, shares[0], 0.001)
        assertEquals(33_333.33, shares[1], 0.001)
        assertEquals(33_333.33, shares[2], 0.001)
    }

    @Test
    fun receiptAndKotIncludeModifiersNotesOrderTypeAndServiceCharge() {
        val receipt = ReceiptData(
            companyName = "Warung Nusantara",
            companyAddress = "Jl. Merdeka 10",
            companyPhone = "08123456789",
            receiptHeader = "",
            receiptFooter = "Terima kasih",
            currencySymbol = "Rp",
            saleId = 10L,
            invoiceNumber = "POS-10",
            saleTimeMillis = 1_700_000_000_000L,
            cashierName = "Kasir",
            customerName = null,
            saleTypeLabel = "Penjualan",
            items = listOf(
                ReceiptLineItem(
                    name = "Nasi Goreng Spesial",
                    quantity = 1.0,
                    unitPrice = 30_000.0,
                    discountAmount = 0.0,
                    lineTotal = 30_000.0,
                    modifiersSummary = "Pedas, Ekstra Telur",
                    itemNote = "Tanpa daun bawang"
                )
            ),
            subtotal = 30_000.0,
            totalDiscount = 0.0,
            totalTax = 3_150.0,
            grandTotal = 34_650.0,
            payments = listOf(ReceiptPaymentItem("Tunai", 50_000.0)),
            changeDue = 15_350.0,
            amountDue = 0.0,
            dinnerTableName = "Meja 3",
            orderTypeLabel = "Dine-In",
            deliveryChannelLabel = "Langsung",
            serviceChargeAmount = 1_500.0
        )

        val plainText = ReceiptFormatter.formatPlainText(receipt)
        assertTrue(plainText.contains("Dine-In"))
        assertTrue(plainText.contains("Pedas, Ekstra Telur"))
        assertTrue(plainText.contains("Tanpa daun bawang"))
        assertTrue(plainText.contains("Service Charge"))

        val kotBytes = EscPosCommandBuilder.buildKotBytes(
            KotTicketData(
                kotNumber = 7L,
                dinnerTableName = "Meja 3",
                cashierName = "Kasir",
                items = listOf(
                    KotLineItem(
                        itemId = 1L,
                        name = "Nasi Goreng Spesial",
                        quantity = 1.0,
                        note = "Tanpa daun bawang",
                        modifiersSummary = "Pedas, Ekstra Telur"
                    )
                ),
                stationLabel = "Dapur",
                orderTypeLabel = "Dine-In"
            )
        )
        val kotString = kotBytes.toString(Charsets.UTF_8)
        assertTrue(kotString.contains("Nasi Goreng Spesial"))
        assertTrue(kotString.contains("Pedas, Ekstra Telur"))
        assertTrue(kotString.contains("Tanpa daun bawang"))
    }
}
