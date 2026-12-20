package org.opensourcepos.android.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import org.opensourcepos.android.data.local.entity.KotItemEntity
import org.opensourcepos.android.data.local.entity.KotTicketEntity
import org.opensourcepos.android.data.local.entity.ReceivableEntity
import org.opensourcepos.android.data.local.entity.ReceivablePaymentEntity
import org.opensourcepos.android.data.local.entity.StockOpnameEntity
import org.opensourcepos.android.data.local.entity.StockOpnameItemEntity
import org.opensourcepos.android.data.local.entity.StockTransferEntity
import org.opensourcepos.android.data.local.entity.StockTransferItemEntity

// ==================== 1. STOCK TRANSFER DAO ====================

@Dao
interface StockTransferDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTransfer(entity: StockTransferEntity): Long

    @Update
    suspend fun updateTransfer(entity: StockTransferEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTransferItems(items: List<StockTransferItemEntity>)

    @Query("SELECT * FROM ospos_stock_transfers ORDER BY created_at DESC LIMIT 100")
    fun observeTransfers(): Flow<List<StockTransferEntity>>

    @Query("SELECT * FROM ospos_stock_transfers WHERE transfer_id = :transferId LIMIT 1")
    suspend fun getTransferById(transferId: Long): StockTransferEntity?

    @Query("SELECT * FROM ospos_stock_transfer_items WHERE transfer_id = :transferId")
    suspend fun getTransferItems(transferId: Long): List<StockTransferItemEntity>
}

// ==================== 2. STOCK OPNAME DAO ====================

@Dao
interface StockOpnameDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOpname(entity: StockOpnameEntity): Long

    @Update
    suspend fun updateOpname(entity: StockOpnameEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOpnameItems(items: List<StockOpnameItemEntity>)

    @Update
    suspend fun updateOpnameItem(item: StockOpnameItemEntity)

    @Query("SELECT * FROM ospos_stock_opnames ORDER BY created_at DESC LIMIT 50")
    fun observeOpnames(): Flow<List<StockOpnameEntity>>

    @Query("SELECT * FROM ospos_stock_opnames WHERE opname_id = :opnameId LIMIT 1")
    suspend fun getOpnameById(opnameId: Long): StockOpnameEntity?

    @Query("SELECT * FROM ospos_stock_opname_items WHERE opname_id = :opnameId ORDER BY item_name ASC")
    fun observeOpnameItems(opnameId: Long): Flow<List<StockOpnameItemEntity>>

    @Query("SELECT * FROM ospos_stock_opname_items WHERE opname_id = :opnameId ORDER BY item_name ASC")
    suspend fun getOpnameItems(opnameId: Long): List<StockOpnameItemEntity>

    @Query("SELECT * FROM ospos_stock_opname_items WHERE opname_id = :opnameId AND item_id = :itemId LIMIT 1")
    suspend fun getOpnameItem(opnameId: Long, itemId: Long): StockOpnameItemEntity?
}

// ==================== 3. ACCOUNTS RECEIVABLE DAO ====================

@Dao
interface ReceivableDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReceivable(entity: ReceivableEntity): Long

    @Update
    suspend fun updateReceivable(entity: ReceivableEntity)

    @Query("SELECT * FROM ospos_receivables ORDER BY status ASC, created_at DESC")
    fun observeAllReceivables(): Flow<List<ReceivableEntity>>

    @Query("SELECT * FROM ospos_receivables WHERE receivable_id = :id LIMIT 1")
    suspend fun getReceivableById(id: Long): ReceivableEntity?

    @Query("SELECT * FROM ospos_receivables WHERE sale_id = :saleId LIMIT 1")
    suspend fun getReceivableBySaleId(saleId: Long): ReceivableEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPayment(payment: ReceivablePaymentEntity): Long

    @Query("SELECT * FROM ospos_receivable_payments WHERE receivable_id = :receivableId ORDER BY payment_time DESC")
    fun observePayments(receivableId: Long): Flow<List<ReceivablePaymentEntity>>

    @Query(
        """
        SELECT COALESCE(SUM(amount), 0.0)
        FROM ospos_receivable_payments
        WHERE payment_type = 'Cash' AND payment_time BETWEEN :fromMillis AND :toMillis
        """
    )
    suspend fun sumCashReceivablePaymentsBetween(fromMillis: Long, toMillis: Long): Double
}

// ==================== 4. KOT DAO ====================

data class PrintedItemQtyRow(
    val itemId: Long,
    val totalPrinted: Double
)

@Dao
interface KotDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTicket(ticket: KotTicketEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItems(items: List<KotItemEntity>)

    @Query(
        """
        SELECT ki.item_id AS itemId,
               COALESCE(SUM(ki.quantity_printed), 0.0) AS totalPrinted
        FROM ospos_kot_items ki
        INNER JOIN ospos_kot_tickets kt ON ki.kot_id = kt.kot_id
        WHERE kt.sale_id = :saleId
        GROUP BY ki.item_id
        """
    )
    suspend fun getTotalPrintedQtyForSale(saleId: Long): List<PrintedItemQtyRow>

    @Query("SELECT * FROM ospos_kot_tickets WHERE sale_id = :saleId ORDER BY printed_at DESC")
    suspend fun getTicketsForSale(saleId: Long): List<KotTicketEntity>

    @Query("SELECT * FROM ospos_kot_tickets WHERE kds_status < 3 ORDER BY printed_at ASC")
    fun observeActiveKdsTickets(): Flow<List<KotTicketEntity>>

    @Query("SELECT * FROM ospos_kot_items ORDER BY kot_item_id ASC")
    fun observeAllKotItems(): Flow<List<KotItemEntity>>

    @Query("SELECT * FROM ospos_kot_items WHERE kot_id = :kotId ORDER BY kot_item_id ASC")
    suspend fun getItemsForTicket(kotId: Long): List<KotItemEntity>

    @Query("UPDATE ospos_kot_tickets SET kds_status = :status, updated_at = :updatedAt WHERE kot_id = :kotId")
    suspend fun updateKdsStatus(kotId: Long, status: Int, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE ospos_kot_tickets SET sale_id = :newSaleId, dinner_table_name = :newTableName WHERE sale_id = :oldSaleId")
    suspend fun reassignTicketsToSale(oldSaleId: Long, newSaleId: Long, newTableName: String?)
}
