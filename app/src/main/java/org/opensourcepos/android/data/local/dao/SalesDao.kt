package org.opensourcepos.android.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow
import org.opensourcepos.android.data.local.entity.SaleEntity
import org.opensourcepos.android.data.local.entity.SaleItemEntity
import org.opensourcepos.android.data.local.entity.SaleItemTaxEntity
import org.opensourcepos.android.data.local.entity.SalePaymentEntity

@Dao
interface SalesDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSale(sale: SaleEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSaleItems(items: List<SaleItemEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSaleItemTaxes(taxes: List<SaleItemTaxEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSalePayments(payments: List<SalePaymentEntity>)

    @Query("SELECT * FROM ospos_sales WHERE sale_id = :saleId LIMIT 1")
    suspend fun getSaleById(saleId: Long): SaleEntity?

    @Query("SELECT * FROM ospos_sales_items WHERE sale_id = :saleId ORDER BY line ASC")
    suspend fun getSaleItems(saleId: Long): List<SaleItemEntity>

    @Query("SELECT * FROM ospos_sales_items_taxes WHERE sale_id = :saleId")
    suspend fun getSaleItemTaxes(saleId: Long): List<SaleItemTaxEntity>

    @Query("SELECT * FROM ospos_sales_payments WHERE sale_id = :saleId")
    suspend fun getSalePayments(saleId: Long): List<SalePaymentEntity>

    @Query("SELECT * FROM ospos_sales WHERE sale_status = 1 ORDER BY sale_time DESC")
    fun observeSuspendedSales(): Flow<List<SaleEntity>>

    @Query("SELECT * FROM ospos_sales WHERE sale_status = 0 ORDER BY sale_time DESC LIMIT 100")
    fun observeRecentCompletedSales(): Flow<List<SaleEntity>>

    @Query("SELECT * FROM ospos_sales WHERE customer_id = :customerId AND sale_status = 0 ORDER BY sale_time DESC")
    fun observeSalesForCustomer(customerId: Long): Flow<List<SaleEntity>>

    @Query("UPDATE ospos_sales SET reward_points_earned = :earned WHERE sale_id = :saleId")
    suspend fun updateRewardPointsEarned(saleId: Long, earned: Double)

    @Query("UPDATE ospos_sales SET dinner_table_id = :tableId WHERE sale_id = :saleId")
    suspend fun updateSaleDinnerTable(saleId: Long, tableId: Long?)

    @Query(
        """
        UPDATE ospos_sales
        SET subtotal = :subtotal, total_discount = :totalDiscount, total_tax = :totalTax,
            service_charge = :serviceCharge, grand_total = :grandTotal
        WHERE sale_id = :saleId
        """
    )
    suspend fun updateSaleTotals(
        saleId: Long,
        subtotal: Double,
        totalDiscount: Double,
        totalTax: Double,
        serviceCharge: Double,
        grandTotal: Double
    )

    @Query("DELETE FROM ospos_sales WHERE sale_id = :saleId")
    suspend fun deleteSaleById(saleId: Long)
}
