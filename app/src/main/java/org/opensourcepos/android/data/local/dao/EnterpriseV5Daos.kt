package org.opensourcepos.android.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow
import org.opensourcepos.android.data.local.entity.OneTimePinEntity
import org.opensourcepos.android.data.local.entity.PromoRuleEntity
import org.opensourcepos.android.data.local.entity.SecurityAuditLogEntity
import org.opensourcepos.android.data.local.entity.SelfOrderEntity
import org.opensourcepos.android.data.local.entity.SelfOrderItemEntity
import org.opensourcepos.android.data.local.entity.StaffShiftEntity
import org.opensourcepos.android.data.local.entity.TableReservationEntity
import org.opensourcepos.android.data.local.entity.WaitingListEntity

@Dao
interface SelfOrderDao {
    @Query("SELECT * FROM ospos_self_orders ORDER BY CASE status WHEN 'PENDING_APPROVAL' THEN 0 ELSE 1 END, created_at DESC LIMIT 100")
    fun observeAllOrders(): Flow<List<SelfOrderEntity>>

    @Query("SELECT * FROM ospos_self_order_items ORDER BY self_order_item_id ASC")
    fun observeAllOrderItems(): Flow<List<SelfOrderItemEntity>>

    @Query("SELECT * FROM ospos_self_orders WHERE self_order_id = :orderId LIMIT 1")
    suspend fun getOrderById(orderId: Long): SelfOrderEntity?

    @Query("SELECT * FROM ospos_self_order_items WHERE self_order_id = :orderId ORDER BY self_order_item_id ASC")
    suspend fun getItemsForOrder(orderId: Long): List<SelfOrderItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrder(order: SelfOrderEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrderItems(items: List<SelfOrderItemEntity>)

    @Query("UPDATE ospos_self_orders SET status = :status, linked_sale_id = :saleId, updated_at = :updatedAt WHERE self_order_id = :orderId")
    suspend fun updateStatusAndSale(
        orderId: Long,
        status: String,
        saleId: Long?,
        updatedAt: Long = System.currentTimeMillis()
    )
}

@Dao
interface WaitingListDao {
    @Query("SELECT * FROM ospos_waiting_list WHERE status IN ('WAITING', 'CALLED') ORDER BY created_at ASC")
    fun observeActiveWaitlist(): Flow<List<WaitingListEntity>>

    @Query("SELECT * FROM ospos_waiting_list ORDER BY created_at DESC LIMIT 100")
    fun observeAllWaitlist(): Flow<List<WaitingListEntity>>

    @Query("SELECT COUNT(*) FROM ospos_waiting_list WHERE created_at >= :dayStartMillis")
    suspend fun countSince(dayStartMillis: Long): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEntry(entry: WaitingListEntity): Long

    @Query("UPDATE ospos_waiting_list SET status = :status, updated_at = :updatedAt WHERE waitlist_id = :waitlistId")
    suspend fun updateStatus(waitlistId: Long, status: String, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE ospos_waiting_list SET status = 'SEATED', assigned_table_id = :tableId, updated_at = :updatedAt WHERE waitlist_id = :waitlistId")
    suspend fun seatGuest(waitlistId: Long, tableId: Long, updatedAt: Long = System.currentTimeMillis())
}

@Dao
interface ReservationDao {
    @Query("SELECT * FROM ospos_table_reservations WHERE status IN ('CONFIRMED', 'CHECKED_IN') ORDER BY reservation_time ASC")
    fun observeUpcomingReservations(): Flow<List<TableReservationEntity>>

    @Query("SELECT * FROM ospos_table_reservations ORDER BY reservation_time DESC LIMIT 100")
    fun observeAllReservations(): Flow<List<TableReservationEntity>>

    @Query("SELECT * FROM ospos_table_reservations WHERE table_id = :tableId AND status IN ('CONFIRMED', 'CHECKED_IN')")
    suspend fun getActiveForTable(tableId: Long): List<TableReservationEntity>

    @Query("SELECT * FROM ospos_table_reservations WHERE reservation_id = :reservationId LIMIT 1")
    suspend fun getById(reservationId: Long): TableReservationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReservation(reservation: TableReservationEntity): Long

    @Query("UPDATE ospos_table_reservations SET status = :status, updated_at = :updatedAt WHERE reservation_id = :reservationId")
    suspend fun updateStatus(reservationId: Long, status: String, updatedAt: Long = System.currentTimeMillis())
}

@Dao
interface PromoDao {
    @Query("SELECT * FROM ospos_promo_rules WHERE deleted = 0 ORDER BY promo_id DESC")
    fun observePromos(): Flow<List<PromoRuleEntity>>

    @Query("SELECT * FROM ospos_promo_rules WHERE deleted = 0 AND active = 1")
    suspend fun getActivePromos(): List<PromoRuleEntity>

    @Query("SELECT COUNT(*) FROM ospos_promo_rules WHERE deleted = 0")
    suspend fun countPromos(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPromo(promo: PromoRuleEntity): Long

    @Query("UPDATE ospos_promo_rules SET active = :active WHERE promo_id = :promoId")
    suspend fun setActive(promoId: Long, active: Int)

    @Query("UPDATE ospos_promo_rules SET deleted = 1 WHERE promo_id = :promoId")
    suspend fun softDelete(promoId: Long)
}

@Dao
interface StaffShiftDao {
    @Query("SELECT * FROM ospos_staff_shifts WHERE status = 'CLOCKED_IN' ORDER BY clock_in ASC")
    fun observeActiveShifts(): Flow<List<StaffShiftEntity>>

    @Query("SELECT * FROM ospos_staff_shifts ORDER BY clock_in DESC LIMIT 100")
    fun observeRecentShifts(): Flow<List<StaffShiftEntity>>

    @Query("SELECT * FROM ospos_staff_shifts WHERE employee_id = :employeeId AND status = 'CLOCKED_IN' LIMIT 1")
    suspend fun getActiveShiftForEmployee(employeeId: Long): StaffShiftEntity?

    @Query("SELECT * FROM ospos_staff_shifts WHERE shift_id = :shiftId LIMIT 1")
    suspend fun getShiftById(shiftId: Long): StaffShiftEntity?

    @Query("SELECT * FROM ospos_staff_shifts WHERE clock_in >= :dayStartMillis")
    suspend fun getShiftsSince(dayStartMillis: Long): List<StaffShiftEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertShift(shift: StaffShiftEntity): Long

    @Query(
        "UPDATE ospos_staff_shifts SET clock_out = :clockOut, duration_minutes = :durationMinutes, " +
            "status = 'CLOCKED_OUT' WHERE shift_id = :shiftId"
    )
    suspend fun clockOut(shiftId: Long, clockOut: Long, durationMinutes: Long)

    @Query("UPDATE ospos_staff_shifts SET tips_share = :tipsShare WHERE shift_id = :shiftId")
    suspend fun updateTipsShare(shiftId: Long, tipsShare: Double)
}

@Dao
interface SecurityAuditDao {
    @Query("SELECT * FROM ospos_one_time_pins WHERE pin_type = 'BATCH_PIN' AND used = 0 ORDER BY created_at DESC")
    fun observeUnusedBatchPins(): Flow<List<OneTimePinEntity>>

    @Query("SELECT * FROM ospos_one_time_pins WHERE pin_hash = :pinHash LIMIT 1")
    suspend fun findPinByHash(pinHash: String): OneTimePinEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertPin(pin: OneTimePinEntity): Long

    @Query(
        "UPDATE ospos_one_time_pins SET used = 1, used_by_employee_name = :employeeName, " +
            "used_for_action = :actionType, used_at = :usedAt WHERE pin_id = :pinId"
    )
    suspend fun markPinUsed(
        pinId: Long,
        employeeName: String,
        actionType: String,
        usedAt: Long = System.currentTimeMillis()
    )

    @Query("SELECT * FROM ospos_security_audit_logs ORDER BY created_at DESC LIMIT 200")
    fun observeAuditLogs(): Flow<List<SecurityAuditLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAuditLog(log: SecurityAuditLogEntity): Long
}
