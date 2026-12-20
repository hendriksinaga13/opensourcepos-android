package org.opensourcepos.android.domain.calculator

import org.opensourcepos.android.domain.model.DiscountType
import java.math.BigDecimal
import java.math.RoundingMode

data class TaxRateInput(
    val name: String,
    val percent: Double
)

data class LineCalculationInput(
    val itemId: Long,
    val name: String,
    val quantity: Double,
    val unitPrice: Double,
    val costPrice: Double = 0.0,
    val discount: Double = 0.0,
    val discountType: DiscountType = DiscountType.PERCENT,
    val taxes: List<TaxRateInput> = emptyList(),
    val customerTaxable: Boolean = true
)

data class ComputedTax(
    val name: String,
    val percent: Double,
    val amount: Double
)

data class LineCalculationResult(
    val grossSubtotal: Double,
    val discountAmount: Double,
    val netBeforeTax: Double,
    val totalTax: Double,
    val lineTotal: Double,
    val taxes: List<ComputedTax>
)

data class CartTotals(
    val subtotal: Double,
    val totalDiscount: Double,
    val totalTax: Double,
    val grandTotal: Double,
    val taxBreakdown: Map<String, Double>,
    val totalPaid: Double,
    val amountDue: Double,
    val changeDue: Double
)

object TaxAndDiscountCalculator {

    private val HUNDRED = BigDecimal("100")

    fun roundMoney(value: BigDecimal): Double =
        value.setScale(2, RoundingMode.HALF_UP).toDouble()

    fun roundMoney(value: Double): Double =
        BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).toDouble()

    fun calculateLine(
        input: LineCalculationInput,
        taxIncluded: Boolean
    ): LineCalculationResult {
        val qty = BigDecimal.valueOf(input.quantity)
        val unitPrice = BigDecimal.valueOf(input.unitPrice)
        val gross = unitPrice.multiply(qty)

        val rawDiscount = when (input.discountType) {
            DiscountType.PERCENT -> {
                val pct = BigDecimal.valueOf(input.discount.coerceIn(0.0, 100.0))
                gross.multiply(pct).divide(HUNDRED, 6, RoundingMode.HALF_UP)
            }
            DiscountType.FIXED -> {
                val fixed = BigDecimal.valueOf(input.discount.coerceAtLeast(0.0))
                val sign = if (gross < BigDecimal.ZERO) BigDecimal.ONE.negate() else BigDecimal.ONE
                val capped = fixed.min(gross.abs())
                capped.multiply(sign)
            }
        }

        val afterDiscount = gross.subtract(rawDiscount)
        val effectiveTaxes = if (input.customerTaxable) input.taxes else emptyList()

        val computedTaxes = mutableListOf<ComputedTax>()
        var totalTaxBd = BigDecimal.ZERO

        if (effectiveTaxes.isNotEmpty()) {
            if (taxIncluded) {
                val totalPercent = effectiveTaxes.fold(BigDecimal.ZERO) { acc, t ->
                    acc.add(BigDecimal.valueOf(t.percent))
                }
                val divisor = BigDecimal.ONE.add(totalPercent.divide(HUNDRED, 8, RoundingMode.HALF_UP))
                val baseNet = afterDiscount.divide(divisor, 6, RoundingMode.HALF_UP)
                for (tax in effectiveTaxes) {
                    val taxBd = baseNet
                        .multiply(BigDecimal.valueOf(tax.percent))
                        .divide(HUNDRED, 6, RoundingMode.HALF_UP)
                    val rounded = roundMoney(taxBd)
                    totalTaxBd = totalTaxBd.add(BigDecimal.valueOf(rounded))
                    computedTaxes += ComputedTax(tax.name, tax.percent, rounded)
                }
            } else {
                for (tax in effectiveTaxes) {
                    val taxBd = afterDiscount
                        .multiply(BigDecimal.valueOf(tax.percent))
                        .divide(HUNDRED, 6, RoundingMode.HALF_UP)
                    val rounded = roundMoney(taxBd)
                    totalTaxBd = totalTaxBd.add(BigDecimal.valueOf(rounded))
                    computedTaxes += ComputedTax(tax.name, tax.percent, rounded)
                }
            }
        }

        val netBeforeTax = if (taxIncluded) {
            afterDiscount.subtract(totalTaxBd)
        } else {
            afterDiscount
        }

        val lineTotal = if (taxIncluded) {
            afterDiscount
        } else {
            afterDiscount.add(totalTaxBd)
        }

        return LineCalculationResult(
            grossSubtotal = roundMoney(gross),
            discountAmount = roundMoney(rawDiscount),
            netBeforeTax = roundMoney(netBeforeTax),
            totalTax = roundMoney(totalTaxBd),
            lineTotal = roundMoney(lineTotal),
            taxes = computedTaxes
        )
    }

    fun calculateCart(
        lines: List<LineCalculationInput>,
        payments: List<Double>,
        taxIncluded: Boolean
    ): CartTotals {
        var subtotalBd = BigDecimal.ZERO
        var discountBd = BigDecimal.ZERO
        var taxBd = BigDecimal.ZERO
        var grandTotalBd = BigDecimal.ZERO
        val taxMap = linkedMapOf<String, BigDecimal>()

        for (line in lines) {
            val res = calculateLine(line, taxIncluded)
            subtotalBd = subtotalBd.add(BigDecimal.valueOf(res.netBeforeTax))
            discountBd = discountBd.add(BigDecimal.valueOf(res.discountAmount))
            taxBd = taxBd.add(BigDecimal.valueOf(res.totalTax))
            grandTotalBd = grandTotalBd.add(BigDecimal.valueOf(res.lineTotal))
            for (t in res.taxes) {
                val key = "${t.name} (${t.percent.stripTrailingZerosString()}%)"
                taxMap[key] = (taxMap[key] ?: BigDecimal.ZERO).add(BigDecimal.valueOf(t.amount))
            }
        }

        val paidBd = payments.fold(BigDecimal.ZERO) { acc, p -> acc.add(BigDecimal.valueOf(p)) }
        val diff = grandTotalBd.subtract(paidBd)
        val amountDue = if (diff > BigDecimal.ZERO) diff else BigDecimal.ZERO
        val changeDue = if (diff < BigDecimal.ZERO) diff.abs() else BigDecimal.ZERO

        return CartTotals(
            subtotal = roundMoney(subtotalBd),
            totalDiscount = roundMoney(discountBd),
            totalTax = roundMoney(taxBd),
            grandTotal = roundMoney(grandTotalBd),
            taxBreakdown = taxMap.mapValues { roundMoney(it.value) },
            totalPaid = roundMoney(paidBd),
            amountDue = roundMoney(amountDue),
            changeDue = roundMoney(changeDue)
        )
    }

    private fun Double.stripTrailingZerosString(): String {
        val bd = BigDecimal.valueOf(this).stripTrailingZeros()
        return bd.toPlainString()
    }
}
