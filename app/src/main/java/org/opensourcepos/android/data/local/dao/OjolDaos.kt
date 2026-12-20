package org.opensourcepos.android.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow
import org.opensourcepos.android.data.local.entity.OjolOrderEntity
import org.opensourcepos.android.data.local.entity.OjolOrderItemEntity

@Dao
interface OjolOrderDao {
    @Query(
        "SELECT * FROM ospos_ojol_orders " +
            "WHERE status IN ('NEW', 'ACCEPTED', 'READY_FOR_PICKUP') " +
            "ORDER BY CASE status WHEN 'NEW' THEN 0 WHEN 'ACCEPTED' THEN 1 ELSE 2 END, received_at ASC"
    )
    fun observeActiveOrders(): Flow<List<OjolOrderEntity>>

    @Query(
        "SELECT * FROM ospos_ojol_orders " +
            "WHERE status IN ('COMPLETED', 'REJECTED', 'CANCELED') " +
            "ORDER BY updated_at DESC LIMIT 100"
    )
    fun observeHistoryOrders(): Flow<List<OjolOrderEntity>>

    @Query("SELECT * FROM ospos_ojol_order_items ORDER BY ojol_item_id ASC")
    fun observeAllOrderItems(): Flow<List<OjolOrderItemEntity>>

    @Query("SELECT COUNT(*) FROM ospos_ojol_orders WHERE status = 'NEW'")
    fun observeNewOrderCount(): Flow<Int>

    @Query("SELECT * FROM ospos_ojol_orders WHERE ojol_order_id = :ojolOrderId LIMIT 1")
    suspend fun getOrderById(ojolOrderId: Long): OjolOrderEntity?

    @Query("SELECT * FROM ospos_ojol_orders WHERE external_order_id = :externalOrderId LIMIT 1")
    suspend fun getOrderByExternalId(externalOrderId: String): OjolOrderEntity?

    @Query("SELECT * FROM ospos_ojol_order_items WHERE ojol_order_id = :ojolOrderId ORDER BY ojol_item_id ASC")
    suspend fun getItemsForOrder(ojolOrderId: Long): List<OjolOrderItemEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertOrder(order: OjolOrderEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrderItems(items: List<OjolOrderItemEntity>)

    @Query(
        "UPDATE ospos_ojol_orders SET status = :status, reject_reason = :rejectReason, updated_at = :updatedAt " +
            "WHERE ojol_order_id = :ojolOrderId"
    )
    suspend fun updateOrderStatus(
        ojolOrderId: Long,
        status: String,
        rejectReason: String = "",
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query(
        "UPDATE ospos_ojol_orders SET status = 'COMPLETED', linked_sale_id = :saleId, updated_at = :updatedAt " +
            "WHERE ojol_order_id = :ojolOrderId"
    )
    suspend fun linkSaleAndComplete(
        ojolOrderId: Long,
        saleId: Long,
        updatedAt: Long = System.currentTimeMillis()
    )
}
