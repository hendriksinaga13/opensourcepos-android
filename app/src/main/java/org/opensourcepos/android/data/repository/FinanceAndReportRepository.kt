package org.opensourcepos.android.data.repository

import kotlinx.coroutines.flow.Flow
import org.opensourcepos.android.data.local.OsposDatabase
import org.opensourcepos.android.data.local.dao.DailySalesTrendRow
import org.opensourcepos.android.data.local.dao.ExpenseSummaryRow
import org.opensourcepos.android.data.local.dao.ExpenseWithCategory
import org.opensourcepos.android.data.local.dao.LowStockRow
import org.opensourcepos.android.data.local.dao.PaymentBreakdownRow
import org.opensourcepos.android.data.local.dao.SalesSummaryRow
import org.opensourcepos.android.data.local.dao.TopItemRow
import org.opensourcepos.android.data.local.entity.CashupEntity
import org.opensourcepos.android.data.local.entity.ExpenseCategoryEntity
import org.opensourcepos.android.data.local.entity.ExpenseEntity
import org.opensourcepos.android.domain.calculator.CashupCalculator
import org.opensourcepos.android.domain.calculator.CashupExpectedSummary
import org.opensourcepos.android.domain.model.PaymentType

data class FullReportSnapshot(
    val salesSummary: SalesSummaryRow,
    val totalCogs: Double,
    val grossProfit: Double,
    val topItems: List<TopItemRow>,
    val paymentBreakdown: List<PaymentBreakdownRow>,
    val lowStockItems: List<LowStockRow>,
    val inventoryCostValuation: Double,
    val inventoryRetailValuation: Double,
    val expenseSummary: List<ExpenseSummaryRow>,
    val totalExpenses: Double,
    val dailyTrend: List<DailySalesTrendRow> = emptyList()
)

class FinanceAndReportRepository(private val db: OsposDatabase) {

    private val financeDao = db.financeDao()
    private val reportDao = db.reportDao()
    private val receivableDao = db.receivableDao()

    // --- Expenses ---
    fun observeExpenseCategories(): Flow<List<ExpenseCategoryEntity>> =
        financeDao.observeExpenseCategories()

    fun observeExpenses(): Flow<List<ExpenseWithCategory>> = financeDao.observeExpenses()

    suspend fun addExpenseCategory(name: String, description: String): Long =
        financeDao.insertExpenseCategory(
            ExpenseCategoryEntity(categoryName = name.trim(), categoryDescription = description.trim())
        )

    suspend fun addExpense(
        amount: Double,
        paymentType: String,
        categoryId: Long,
        description: String,
        employeeId: Long
    ): Long = financeDao.insertExpense(
        ExpenseEntity(
            amount = amount,
            paymentType = paymentType,
            expenseCategoryId = categoryId,
            description = description.trim(),
            employeeId = employeeId
        )
    )

    suspend fun deleteExpense(expenseId: Long) {
        financeDao.softDeleteExpense(expenseId)
    }

    // --- Cashups ---
    fun observeActiveCashup(): Flow<CashupEntity?> = financeDao.observeActiveCashup()

    fun observeCashupHistory(): Flow<List<CashupEntity>> = financeDao.observeCashupHistory()

    suspend fun openCashup(openAmountCash: Double, employeeId: Long, description: String): Long {
        val existing = financeDao.getActiveCashup()
        require(existing == null) { "Masih ada shift cashup yang terbuka" }
        return financeDao.insertCashup(
            CashupEntity(
                openDate = System.currentTimeMillis(),
                openAmountCash = openAmountCash,
                description = description.trim(),
                openEmployeeId = employeeId
            )
        )
    }

    suspend fun computeExpectedForCashup(cashup: CashupEntity, transferAmountCash: Double = 0.0): CashupExpectedSummary {
        val toMillis = cashup.closeDate ?: System.currentTimeMillis()
        val breakdown = reportDao.getPaymentBreakdown(cashup.openDate, toMillis)
        val cashSales = breakdown
            .filter { it.paymentType.equals(PaymentType.CASH.code, ignoreCase = true) }
            .sumOf { it.totalAmount }
        val cardSales = breakdown
            .filter {
                it.paymentType.equals(PaymentType.DEBIT_CARD.code, ignoreCase = true) ||
                    it.paymentType.equals(PaymentType.CREDIT_CARD.code, ignoreCase = true)
            }
            .sumOf { it.totalAmount }
        val transferSales = breakdown
            .filter { it.paymentType.equals(PaymentType.TRANSFER_QRIS.code, ignoreCase = true) }
            .sumOf { it.totalAmount }
        val checkSales = breakdown
            .filter { it.paymentType.equals(PaymentType.CHECK.code, ignoreCase = true) }
            .sumOf { it.totalAmount }
        val dueSales = breakdown
            .filter { it.paymentType.equals(PaymentType.DUE.code, ignoreCase = true) }
            .sumOf { it.totalAmount }
        val cashExpenses = financeDao.sumCashExpensesBetween(cashup.openDate, toMillis)
        val arCashCollections = receivableDao.sumCashReceivablePaymentsBetween(cashup.openDate, toMillis)

        return CashupCalculator.computeExpected(
            openAmountCash = cashup.openAmountCash,
            cashSales = cashSales,
            cardSales = cardSales,
            transferSales = transferSales,
            checkSales = checkSales,
            dueSales = dueSales,
            cashExpenses = cashExpenses,
            transferAmountCash = transferAmountCash,
            arCashCollections = arCashCollections
        )
    }

    suspend fun closeCashup(
        cashup: CashupEntity,
        transferAmountCash: Double,
        countedCash: Double,
        countedCard: Double,
        countedCheck: Double,
        countedDue: Double,
        description: String,
        employeeId: Long
    ): CashupEntity {
        val expected = computeExpectedForCashup(cashup, transferAmountCash)
        val variance = CashupCalculator.computeCloseVariance(
            expectedCash = expected.expectedCashInDrawer,
            countedCash = countedCash,
            countedCard = countedCard,
            countedCheck = countedCheck,
            countedDue = countedDue
        )
        val updated = cashup.copy(
            closeDate = System.currentTimeMillis(),
            transferAmountCash = transferAmountCash,
            closedAmountCash = countedCash,
            closedAmountCard = countedCard,
            closedAmountCheck = countedCheck,
            closedAmountDue = countedDue,
            closedAmountTotal = variance.closedTotal,
            expectedAmountCash = expected.expectedCashInDrawer,
            varianceCash = variance.cashVariance,
            description = description.trim(),
            closeEmployeeId = employeeId
        )
        financeDao.updateCashup(updated)
        return updated
    }

    // --- Reports ---
    suspend fun loadFullReport(
        fromMillis: Long,
        toMillis: Long,
        locationId: Long
    ): FullReportSnapshot {
        val salesSummary = reportDao.getSalesSummary(fromMillis, toMillis)
        val cogs = reportDao.getTotalCogs(fromMillis, toMillis)
        val topItems = reportDao.getTopSellingItems(fromMillis, toMillis)
        val paymentBreakdown = reportDao.getPaymentBreakdown(fromMillis, toMillis)
        val lowStock = reportDao.getLowStockItems(locationId)
        val costVal = reportDao.getInventoryCostValuation(locationId)
        val retailVal = reportDao.getInventoryRetailValuation(locationId)
        val expenseSummary = reportDao.getExpenseSummary(fromMillis, toMillis)
        val dailyTrend = reportDao.getDailySalesTrend(fromMillis, toMillis)

        return FullReportSnapshot(
            salesSummary = salesSummary,
            totalCogs = cogs,
            grossProfit = salesSummary.subtotal - cogs,
            topItems = topItems,
            paymentBreakdown = paymentBreakdown,
            lowStockItems = lowStock,
            inventoryCostValuation = costVal,
            inventoryRetailValuation = retailVal,
            expenseSummary = expenseSummary,
            totalExpenses = expenseSummary.sumOf { it.totalAmount },
            dailyTrend = dailyTrend
        )
    }
}
