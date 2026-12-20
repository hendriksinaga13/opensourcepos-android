package org.opensourcepos.android.domain.calculator

import java.math.BigDecimal
import java.math.RoundingMode

data class CashupExpectedSummary(
    val openAmountCash: Double,
    val cashSales: Double,
    val cardSales: Double,
    val transferSales: Double,
    val checkSales: Double,
    val dueSales: Double,
    val cashExpenses: Double,
    val transferAmountCash: Double,
    val expectedCashInDrawer: Double,
    val expectedTotal: Double,
    val arCashCollections: Double = 0.0
)

data class CashupVarianceResult(
    val expectedCash: Double,
    val countedCash: Double,
    val cashVariance: Double,
    val closedTotal: Double
)

object CashupCalculator {

    private fun round(bd: BigDecimal): Double = bd.setScale(2, RoundingMode.HALF_UP).toDouble()

    fun computeExpected(
        openAmountCash: Double,
        cashSales: Double,
        cardSales: Double,
        transferSales: Double,
        checkSales: Double,
        dueSales: Double,
        cashExpenses: Double,
        transferAmountCash: Double = 0.0,
        arCashCollections: Double = 0.0
    ): CashupExpectedSummary {
        val expectedCash = BigDecimal.valueOf(openAmountCash)
            .add(BigDecimal.valueOf(cashSales))
            .add(BigDecimal.valueOf(arCashCollections))
            .subtract(BigDecimal.valueOf(cashExpenses))
            .subtract(BigDecimal.valueOf(transferAmountCash))

        val expectedTotal = expectedCash
            .add(BigDecimal.valueOf(cardSales))
            .add(BigDecimal.valueOf(transferSales))
            .add(BigDecimal.valueOf(checkSales))
            .add(BigDecimal.valueOf(dueSales))

        return CashupExpectedSummary(
            openAmountCash = round(BigDecimal.valueOf(openAmountCash)),
            cashSales = round(BigDecimal.valueOf(cashSales)),
            cardSales = round(BigDecimal.valueOf(cardSales)),
            transferSales = round(BigDecimal.valueOf(transferSales)),
            checkSales = round(BigDecimal.valueOf(checkSales)),
            dueSales = round(BigDecimal.valueOf(dueSales)),
            cashExpenses = round(BigDecimal.valueOf(cashExpenses)),
            transferAmountCash = round(BigDecimal.valueOf(transferAmountCash)),
            expectedCashInDrawer = round(expectedCash),
            expectedTotal = round(expectedTotal),
            arCashCollections = round(BigDecimal.valueOf(arCashCollections))
        )
    }

    fun computeCloseVariance(
        expectedCash: Double,
        countedCash: Double,
        countedCard: Double,
        countedCheck: Double,
        countedDue: Double
    ): CashupVarianceResult {
        val variance = BigDecimal.valueOf(countedCash).subtract(BigDecimal.valueOf(expectedCash))
        val total = BigDecimal.valueOf(countedCash)
            .add(BigDecimal.valueOf(countedCard))
            .add(BigDecimal.valueOf(countedCheck))
            .add(BigDecimal.valueOf(countedDue))

        return CashupVarianceResult(
            expectedCash = round(BigDecimal.valueOf(expectedCash)),
            countedCash = round(BigDecimal.valueOf(countedCash)),
            cashVariance = round(variance),
            closedTotal = round(total)
        )
    }
}
