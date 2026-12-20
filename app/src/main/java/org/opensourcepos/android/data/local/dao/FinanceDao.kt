package org.opensourcepos.android.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import org.opensourcepos.android.data.local.entity.CashupEntity
import org.opensourcepos.android.data.local.entity.ExpenseCategoryEntity
import org.opensourcepos.android.data.local.entity.ExpenseEntity

data class ExpenseWithCategory(
    val expenseId: Long,
    val date: Long,
    val amount: Double,
    val paymentType: String,
    val expenseCategoryId: Long,
    val categoryName: String,
    val description: String,
    val employeeId: Long
)

@Dao
interface FinanceDao {

    // Expense Categories
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertExpenseCategory(category: ExpenseCategoryEntity): Long

    @Query("SELECT * FROM ospos_expense_categories WHERE deleted = 0 ORDER BY category_name ASC")
    fun observeExpenseCategories(): Flow<List<ExpenseCategoryEntity>>

    @Query("SELECT COUNT(*) FROM ospos_expense_categories")
    suspend fun countExpenseCategories(): Int

    // Expenses
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExpense(expense: ExpenseEntity): Long

    @Query("UPDATE ospos_expenses SET deleted = 1 WHERE expense_id = :expenseId")
    suspend fun softDeleteExpense(expenseId: Long)

    @Query(
        """
        SELECT e.expense_id AS expenseId,
               e.date AS date,
               e.amount AS amount,
               e.payment_type AS paymentType,
               e.expense_category_id AS expenseCategoryId,
               COALESCE(c.category_name, 'Umum') AS categoryName,
               e.description AS description,
               e.employee_id AS employeeId
        FROM ospos_expenses e
        LEFT JOIN ospos_expense_categories c ON e.expense_category_id = c.expense_category_id
        WHERE e.deleted = 0
        ORDER BY e.date DESC
        LIMIT 150
        """
    )
    fun observeExpenses(): Flow<List<ExpenseWithCategory>>

    @Query(
        """
        SELECT COALESCE(SUM(amount), 0.0)
        FROM ospos_expenses
        WHERE deleted = 0 AND payment_type = 'Cash' AND date BETWEEN :fromMillis AND :toMillis
        """
    )
    suspend fun sumCashExpensesBetween(fromMillis: Long, toMillis: Long): Double

    // Cashups
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCashup(cashup: CashupEntity): Long

    @Update
    suspend fun updateCashup(cashup: CashupEntity)

    @Query("SELECT * FROM ospos_cash_up WHERE deleted = 0 AND close_date IS NULL ORDER BY open_date DESC LIMIT 1")
    fun observeActiveCashup(): Flow<CashupEntity?>

    @Query("SELECT * FROM ospos_cash_up WHERE deleted = 0 AND close_date IS NULL ORDER BY open_date DESC LIMIT 1")
    suspend fun getActiveCashup(): CashupEntity?

    @Query("SELECT * FROM ospos_cash_up WHERE deleted = 0 ORDER BY open_date DESC LIMIT 50")
    fun observeCashupHistory(): Flow<List<CashupEntity>>
}
