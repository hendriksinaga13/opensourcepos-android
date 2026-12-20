package org.opensourcepos.android.data.local.dao

import androidx.room.Dao
import androidx.room.Query

data class SalesSummaryRow(
    val transactionCount: Int,
    val subtotal: Double,
    val totalDiscount: Double,
    val totalTax: Double,
    val grandTotal: Double
)

data class TopItemRow(
    val itemId: Long,
    val itemName: String,
    val totalQuantity: Double,
    val totalRevenue: Double,
    val totalCost: Double
)

data class PaymentBreakdownRow(
    val paymentType: String,
    val totalAmount: Double,
    val paymentCount: Int
)

data class LowStockRow(
    val itemId: Long,
    val name: String,
    val category: String,
    val stockQuantity: Double,
    val reorderLevel: Double,
    val costPrice: Double,
    val unitPrice: Double
)

data class ExpenseSummaryRow(
    val categoryName: String,
    val totalAmount: Double,
    val expenseCount: Int
)

@Dao
interface ReportDao {

    @Query(
        """
        SELECT COUNT(*) AS transactionCount,
               COALESCE(SUM(subtotal), 0.0) AS subtotal,
               COALESCE(SUM(total_discount), 0.0) AS totalDiscount,
               COALESCE(SUM(total_tax), 0.0) AS totalTax,
               COALESCE(SUM(grand_total), 0.0) AS grandTotal
        FROM ospos_sales
        WHERE sale_status = 0 AND sale_time BETWEEN :fromMillis AND :toMillis
        """
    )
    suspend fun getSalesSummary(fromMillis: Long, toMillis: Long): SalesSummaryRow

    @Query(
        """
        SELECT COALESCE(SUM(si.quantity_purchased * si.item_cost_price), 0.0)
        FROM ospos_sales_items si
        INNER JOIN ospos_sales s ON si.sale_id = s.sale_id
        WHERE s.sale_status = 0 AND s.sale_time BETWEEN :fromMillis AND :toMillis
        """
    )
    suspend fun getTotalCogs(fromMillis: Long, toMillis: Long): Double

    @Query(
        """
        SELECT si.item_id AS itemId,
               si.item_name AS itemName,
               COALESCE(SUM(si.quantity_purchased), 0.0) AS totalQuantity,
               COALESCE(SUM(si.line_total), 0.0) AS totalRevenue,
               COALESCE(SUM(si.quantity_purchased * si.item_cost_price), 0.0) AS totalCost
        FROM ospos_sales_items si
        INNER JOIN ospos_sales s ON si.sale_id = s.sale_id
        WHERE s.sale_status = 0 AND s.sale_time BETWEEN :fromMillis AND :toMillis
        GROUP BY si.item_id, si.item_name
        ORDER BY totalRevenue DESC
        LIMIT 25
        """
    )
    suspend fun getTopSellingItems(fromMillis: Long, toMillis: Long): List<TopItemRow>

    @Query(
        """
        SELECT p.payment_type AS paymentType,
               COALESCE(SUM(p.payment_amount), 0.0) AS totalAmount,
               COUNT(*) AS paymentCount
        FROM ospos_sales_payments p
        INNER JOIN ospos_sales s ON p.sale_id = s.sale_id
        WHERE s.sale_status = 0 AND s.sale_time BETWEEN :fromMillis AND :toMillis
        GROUP BY p.payment_type
        ORDER BY totalAmount DESC
        """
    )
    suspend fun getPaymentBreakdown(fromMillis: Long, toMillis: Long): List<PaymentBreakdownRow>

    @Query(
        """
        SELECT i.item_id AS itemId,
               i.name AS name,
               i.category AS category,
               COALESCE(q.quantity, 0.0) AS stockQuantity,
               i.reorder_level AS reorderLevel,
               i.cost_price AS costPrice,
               i.unit_price AS unitPrice
        FROM ospos_items i
        LEFT JOIN ospos_item_quantities q
            ON i.item_id = q.item_id AND q.location_id = :locationId
        WHERE i.deleted = 0 AND COALESCE(q.quantity, 0.0) <= i.reorder_level
        ORDER BY stockQuantity ASC
        """
    )
    suspend fun getLowStockItems(locationId: Long): List<LowStockRow>

    @Query(
        """
        SELECT COALESCE(SUM(COALESCE(q.quantity, 0.0) * i.cost_price), 0.0)
        FROM ospos_items i
        LEFT JOIN ospos_item_quantities q
            ON i.item_id = q.item_id AND q.location_id = :locationId
        WHERE i.deleted = 0
        """
    )
    suspend fun getInventoryCostValuation(locationId: Long): Double

    @Query(
        """
        SELECT COALESCE(SUM(COALESCE(q.quantity, 0.0) * i.unit_price), 0.0)
        FROM ospos_items i
        LEFT JOIN ospos_item_quantities q
            ON i.item_id = q.item_id AND q.location_id = :locationId
        WHERE i.deleted = 0
        """
    )
    suspend fun getInventoryRetailValuation(locationId: Long): Double

    @Query(
        """
        SELECT COALESCE(c.category_name, 'Umum') AS categoryName,
               COALESCE(SUM(e.amount), 0.0) AS totalAmount,
               COUNT(*) AS expenseCount
        FROM ospos_expenses e
        LEFT JOIN ospos_expense_categories c ON e.expense_category_id = c.expense_category_id
        WHERE e.deleted = 0 AND e.date BETWEEN :fromMillis AND :toMillis
        GROUP BY c.category_name
        ORDER BY totalAmount DESC
        """
    )
    suspend fun getExpenseSummary(fromMillis: Long, toMillis: Long): List<ExpenseSummaryRow>

    @Query(
        """
        SELECT strftime('%Y-%m-%d', s.sale_time / 1000, 'unixepoch', 'localtime') AS dayKey,
               COALESCE(SUM(s.grand_total), 0.0) AS revenue,
               COALESCE((
                   SELECT SUM(si.quantity_purchased * si.item_cost_price)
                   FROM ospos_sales_items si
                   INNER JOIN ospos_sales s2 ON si.sale_id = s2.sale_id
                   WHERE s2.sale_status = 0
                     AND strftime('%Y-%m-%d', s2.sale_time / 1000, 'unixepoch', 'localtime') =
                         strftime('%Y-%m-%d', s.sale_time / 1000, 'unixepoch', 'localtime')
                     AND s2.sale_time BETWEEN :fromMillis AND :toMillis
               ), 0.0) AS cogs,
               COUNT(*) AS transactionCount
        FROM ospos_sales s
        WHERE s.sale_status = 0 AND s.sale_time BETWEEN :fromMillis AND :toMillis
        GROUP BY dayKey
        ORDER BY dayKey ASC
        """
    )
    suspend fun getDailySalesTrend(fromMillis: Long, toMillis: Long): List<DailySalesTrendRow>
}

data class DailySalesTrendRow(
    val dayKey: String,
    val revenue: Double,
    val cogs: Double,
    val transactionCount: Int
)
