package org.opensourcepos.android.domain.calculator

import java.math.BigDecimal
import java.math.RoundingMode

data class RewardRedemptionResult(
    val pointsUsed: Double,
    val currencyValue: Double
)

object RewardsCalculator {

    private val HUNDRED = BigDecimal("100")

    /**
     * Menghitung jumlah poin yang diperoleh pelanggan berdasarkan nilai belanja
     * dan persentase poin paket pelanggan (e.g. 2% dari Rp100.000 dengan nilai 1 poin = Rp1.000 -> 2 poin,
     * atau jika pointCurrencyValue <= 0 maka langsung grandTotal * pointsPercent / 100).
     */
    fun calculateEarnedPoints(
        grandTotal: Double,
        pointsPercent: Double,
        pointCurrencyValue: Double = 1.0
    ): Double {
        if (grandTotal <= 0.0 || pointsPercent <= 0.0) return 0.0
        val rewardMoney = BigDecimal.valueOf(grandTotal)
            .multiply(BigDecimal.valueOf(pointsPercent))
            .divide(HUNDRED, 6, RoundingMode.HALF_UP)
        val points = if (pointCurrencyValue > 0.0) {
            rewardMoney.divide(BigDecimal.valueOf(pointCurrencyValue), 2, RoundingMode.HALF_UP)
        } else {
            rewardMoney.setScale(2, RoundingMode.HALF_UP)
        }
        return points.toDouble().coerceAtLeast(0.0)
    }

    /**
     * Menghitung nilai tukar poin reward terhadap sisa tagihan (amountDue).
     */
    fun calculateRedemption(
        availablePoints: Double,
        requestedPoints: Double,
        pointCurrencyValue: Double,
        maxAmountDue: Double
    ): RewardRedemptionResult {
        if (availablePoints <= 0.0 || requestedPoints <= 0.0 || pointCurrencyValue <= 0.0 || maxAmountDue <= 0.0) {
            return RewardRedemptionResult(0.0, 0.0)
        }
        val cappedPoints = requestedPoints.coerceAtMost(availablePoints)
        val maxPointsForDue = BigDecimal.valueOf(maxAmountDue)
            .divide(BigDecimal.valueOf(pointCurrencyValue), 2, RoundingMode.DOWN)
            .toDouble()
        val effectivePoints = cappedPoints.coerceAtMost(maxPointsForDue)
        val currencyVal = BigDecimal.valueOf(effectivePoints)
            .multiply(BigDecimal.valueOf(pointCurrencyValue))
            .setScale(2, RoundingMode.HALF_UP)
            .toDouble()
            .coerceAtMost(maxAmountDue)
        return RewardRedemptionResult(
            pointsUsed = TaxAndDiscountCalculator.roundMoney(effectivePoints),
            currencyValue = TaxAndDiscountCalculator.roundMoney(currencyVal)
        )
    }
}
