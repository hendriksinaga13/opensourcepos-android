package org.opensourcepos.android.domain.calculator

import org.opensourcepos.android.domain.model.OrderType
import java.math.BigDecimal
import java.math.RoundingMode

data class CulinaryChargeResult(
    val serviceChargeAmount: Double,
    val pb1ExtraTaxOnServiceCharge: Double,
    val adjustedTotalTax: Double,
    val adjustedGrandTotal: Double
)

data class RecipeIngredientCost(
    val ingredientCostPrice: Double,
    val quantityRequired: Double
)

object CulinaryPricingCalculator {

    private val HUNDRED = BigDecimal("100")

    /**
     * Menghitung harga satuan efektif menu setelah menambahkan harga modifier/topping
     * dan markup persentase channel delivery (mis. GoFood +20%).
     */
    fun calculateEffectiveUnitPrice(
        baseUnitPrice: Double,
        modifierPriceDeltas: List<Double>,
        deliveryMarkupPercent: Double = 0.0
    ): Double {
        val modSum = modifierPriceDeltas.fold(BigDecimal.ZERO) { acc, d -> acc.add(BigDecimal.valueOf(d)) }
        val preMarkup = BigDecimal.valueOf(baseUnitPrice).add(modSum)
        val effective = if (deliveryMarkupPercent > 0.0) {
            val factor = BigDecimal.ONE.add(
                BigDecimal.valueOf(deliveryMarkupPercent).divide(HUNDRED, 6, RoundingMode.HALF_UP)
            )
            preMarkup.multiply(factor)
        } else {
            preMarkup
        }
        return TaxAndDiscountCalculator.roundMoney(effective)
    }

    /**
     * Menghitung Service Charge restoran (mis. 5%) & PB1 cascading di atas Service Charge (mis. 10%).
     */
    fun calculateServiceChargeAndPb1(
        netSubtotal: Double,
        baseTotalTax: Double,
        baseGrandTotal: Double,
        orderType: OrderType,
        serviceChargeEnabled: Boolean,
        serviceChargePercent: Double,
        serviceChargeDineInOnly: Boolean,
        pb1CascadeOnServiceCharge: Boolean,
        pb1Percent: Double = 10.0
    ): CulinaryChargeResult {
        val applies = serviceChargeEnabled &&
            serviceChargePercent > 0.0 &&
            netSubtotal > 0.0 &&
            (!serviceChargeDineInOnly || orderType == OrderType.DINE_IN)

        if (!applies) {
            return CulinaryChargeResult(
                serviceChargeAmount = 0.0,
                pb1ExtraTaxOnServiceCharge = 0.0,
                adjustedTotalTax = baseTotalTax,
                adjustedGrandTotal = baseGrandTotal
            )
        }

        val scBd = BigDecimal.valueOf(netSubtotal)
            .multiply(BigDecimal.valueOf(serviceChargePercent))
            .divide(HUNDRED, 6, RoundingMode.HALF_UP)
        val scRounded = TaxAndDiscountCalculator.roundMoney(scBd)

        val extraPb1 = if (pb1CascadeOnServiceCharge && pb1Percent > 0.0) {
            val pb1Bd = BigDecimal.valueOf(scRounded)
                .multiply(BigDecimal.valueOf(pb1Percent))
                .divide(HUNDRED, 6, RoundingMode.HALF_UP)
            TaxAndDiscountCalculator.roundMoney(pb1Bd)
        } else {
            0.0
        }

        val newTax = TaxAndDiscountCalculator.roundMoney(baseTotalTax + extraPb1)
        val newGrand = TaxAndDiscountCalculator.roundMoney(baseGrandTotal + scRounded + extraPb1)

        return CulinaryChargeResult(
            serviceChargeAmount = scRounded,
            pb1ExtraTaxOnServiceCharge = extraPb1,
            adjustedTotalTax = newTax,
            adjustedGrandTotal = newGrand
        )
    }

    /**
     * Menghitung total Food Cost (HPP) suatu menu berdasarkan daftar bahan baku di resep.
     */
    fun calculateRecipeFoodCost(ingredients: List<RecipeIngredientCost>): Double {
        val total = ingredients.fold(BigDecimal.ZERO) { acc, item ->
            acc.add(BigDecimal.valueOf(item.ingredientCostPrice).multiply(BigDecimal.valueOf(item.quantityRequired)))
        }
        return TaxAndDiscountCalculator.roundMoney(total)
    }

    /**
     * Memecah tagihan (Split Bill Bagi Rata) ke N bagian tanpa selisih pembulatan.
     */
    fun splitBillEvenly(grandTotal: Double, peopleCount: Int): List<Double> {
        val n = peopleCount.coerceAtLeast(1)
        val totalBd = BigDecimal.valueOf(grandTotal).setScale(2, RoundingMode.HALF_UP)
        val baseShare = totalBd.divide(BigDecimal.valueOf(n.toLong()), 2, RoundingMode.DOWN)
        val remainder = totalBd.subtract(baseShare.multiply(BigDecimal.valueOf(n.toLong())))
        return List(n) { idx ->
            if (idx == 0) baseShare.add(remainder).toDouble() else baseShare.toDouble()
        }
    }
}
