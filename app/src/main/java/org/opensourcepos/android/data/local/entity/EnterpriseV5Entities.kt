package org.opensourcepos.android.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

// ==================== 1. QR SELF-ORDER ====================

@Entity(
    tableName = "ospos_self_orders",
    indices = [
        Index(value = ["table_id"]),
        Index(value = ["status"]),
        Index(value = ["created_at"])
    ]
)
data class SelfOrderEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "self_order_id")
    val selfOrderId: Long = 0,
    @ColumnInfo(name = "table_id")
    val tableId: Long,
    @ColumnInfo(name = "table_name")
    val tableName: String,
    @ColumnInfo(name = "customer_name")
    val customerName: String = "Tamu Meja",
    @ColumnInfo(name = "order_note")
    val orderNote: String = "",
    @ColumnInfo(name = "status")
    val status: String = "PENDING_APPROVAL",
    @ColumnInfo(name = "subtotal")
    val subtotal: Double = 0.0,
    @ColumnInfo(name = "linked_sale_id")
    val linkedSaleId: Long? = null,
    @ColumnInfo(name = "created_at")
    val createdAt: Long = System.currentTimeMillis(),
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "ospos_self_order_items",
    foreignKeys = [
        ForeignKey(
            entity = SelfOrderEntity::class,
            parentColumns = ["self_order_id"],
            childColumns = ["self_order_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["self_order_id"]),
        Index(value = ["item_id"])
    ]
)
data class SelfOrderItemEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "self_order_item_id")
    val selfOrderItemId: Long = 0,
    @ColumnInfo(name = "self_order_id")
    val selfOrderId: Long,
    @ColumnInfo(name = "item_id")
    val itemId: Long,
    @ColumnInfo(name = "item_name")
    val itemName: String,
    @ColumnInfo(name = "quantity")
    val quantity: Double,
    @ColumnInfo(name = "unit_price")
    val unitPrice: Double,
    @ColumnInfo(name = "item_note")
    val itemNote: String = "",
    @ColumnInfo(name = "kitchen_station")
    val kitchenStation: String = "KITCHEN"
)

// ==================== 2. WAITING LIST ====================

@Entity(
    tableName = "ospos_waiting_list",
    indices = [
        Index(value = ["status"]),
        Index(value = ["created_at"])
    ]
)
data class WaitingListEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "waitlist_id")
    val waitlistId: Long = 0,
    @ColumnInfo(name = "queue_code")
    val queueCode: String,
    @ColumnInfo(name = "guest_name")
    val guestName: String,
    @ColumnInfo(name = "phone_number")
    val phoneNumber: String = "",
    @ColumnInfo(name = "party_size")
    val partySize: Int = 2,
    @ColumnInfo(name = "preferred_area")
    val preferredArea: String = "Indoor",
    @ColumnInfo(name = "note")
    val note: String = "",
    @ColumnInfo(name = "status")
    val status: String = "WAITING",
    @ColumnInfo(name = "assigned_table_id")
    val assignedTableId: Long? = null,
    @ColumnInfo(name = "created_at")
    val createdAt: Long = System.currentTimeMillis(),
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long = System.currentTimeMillis()
)

// ==================== 3. TABLE RESERVATIONS ====================

@Entity(
    tableName = "ospos_table_reservations",
    indices = [
        Index(value = ["table_id"]),
        Index(value = ["reservation_time"]),
        Index(value = ["status"])
    ]
)
data class TableReservationEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "reservation_id")
    val reservationId: Long = 0,
    @ColumnInfo(name = "table_id")
    val tableId: Long,
    @ColumnInfo(name = "table_name")
    val tableName: String,
    @ColumnInfo(name = "guest_name")
    val guestName: String,
    @ColumnInfo(name = "phone_number")
    val phoneNumber: String = "",
    @ColumnInfo(name = "party_size")
    val partySize: Int = 4,
    @ColumnInfo(name = "reservation_time")
    val reservationTime: Long,
    @ColumnInfo(name = "duration_minutes")
    val durationMinutes: Int = 120,
    @ColumnInfo(name = "deposit_amount")
    val depositAmount: Double = 0.0,
    @ColumnInfo(name = "deposit_payment_type")
    val depositPaymentType: String = "Transfer/QRIS",
    @ColumnInfo(name = "status")
    val status: String = "CONFIRMED",
    @ColumnInfo(name = "note")
    val note: String = "",
    @ColumnInfo(name = "created_at")
    val createdAt: Long = System.currentTimeMillis(),
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long = System.currentTimeMillis()
)

// ==================== 4. PROMOS & VOUCHERS ====================

@Entity(
    tableName = "ospos_promo_rules",
    indices = [
        Index(value = ["voucher_code"]),
        Index(value = ["active"])
    ]
)
data class PromoRuleEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "promo_id")
    val promoId: Long = 0,
    @ColumnInfo(name = "name")
    val name: String,
    @ColumnInfo(name = "promo_type")
    val promoType: String, // HAPPY_HOUR, BUY_X_GET_Y, MIN_SPEND, VOUCHER_CODE
    @ColumnInfo(name = "voucher_code")
    val voucherCode: String = "",
    @ColumnInfo(name = "discount_percent")
    val discountPercent: Double = 0.0,
    @ColumnInfo(name = "discount_amount")
    val discountAmount: Double = 0.0,
    @ColumnInfo(name = "min_spend")
    val minSpend: Double = 0.0,
    @ColumnInfo(name = "start_hour")
    val startHour: Int = 0,
    @ColumnInfo(name = "end_hour")
    val endHour: Int = 23,
    @ColumnInfo(name = "buy_qty")
    val buyQty: Int = 1,
    @ColumnInfo(name = "free_qty")
    val freeQty: Int = 1,
    @ColumnInfo(name = "target_category")
    val targetCategory: String = "",
    @ColumnInfo(name = "active")
    val active: Int = 1,
    @ColumnInfo(name = "deleted")
    val deleted: Int = 0
)

// ==================== 5. STAFF SHIFTS & TIPS ====================

@Entity(
    tableName = "ospos_staff_shifts",
    indices = [
        Index(value = ["employee_id"]),
        Index(value = ["status"]),
        Index(value = ["clock_in"])
    ]
)
data class StaffShiftEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "shift_id")
    val shiftId: Long = 0,
    @ColumnInfo(name = "employee_id")
    val employeeId: Long,
    @ColumnInfo(name = "employee_name")
    val employeeName: String,
    @ColumnInfo(name = "clock_in")
    val clockIn: Long = System.currentTimeMillis(),
    @ColumnInfo(name = "clock_out")
    val clockOut: Long? = null,
    @ColumnInfo(name = "duration_minutes")
    val durationMinutes: Long = 0L,
    @ColumnInfo(name = "tips_share")
    val tipsShare: Double = 0.0,
    @ColumnInfo(name = "note")
    val note: String = "",
    @ColumnInfo(name = "status")
    val status: String = "CLOCKED_IN"
)

// ==================== 6. ONE-TIME PIN & SECURITY AUDIT LOG ====================

@Entity(
    tableName = "ospos_one_time_pins",
    indices = [
        Index(value = ["pin_hash"], unique = true),
        Index(value = ["used"])
    ]
)
data class OneTimePinEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "pin_id")
    val pinId: Long = 0,
    @ColumnInfo(name = "pin_hash")
    val pinHash: String,
    @ColumnInfo(name = "pin_preview")
    val pinPreview: String = "",
    @ColumnInfo(name = "pin_type")
    val pinType: String = "BATCH_PIN", // BATCH_PIN, TOTP_CONSUMED
    @ColumnInfo(name = "used")
    val used: Int = 0,
    @ColumnInfo(name = "used_by_employee_name")
    val usedByEmployeeName: String = "",
    @ColumnInfo(name = "used_for_action")
    val usedForAction: String = "",
    @ColumnInfo(name = "created_at")
    val createdAt: Long = System.currentTimeMillis(),
    @ColumnInfo(name = "used_at")
    val usedAt: Long? = null
)

@Entity(
    tableName = "ospos_security_audit_logs",
    indices = [
        Index(value = ["action_type"]),
        Index(value = ["created_at"])
    ]
)
data class SecurityAuditLogEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "log_id")
    val logId: Long = 0,
    @ColumnInfo(name = "action_type")
    val actionType: String,
    @ColumnInfo(name = "employee_id")
    val employeeId: Long,
    @ColumnInfo(name = "employee_name")
    val employeeName: String,
    @ColumnInfo(name = "reason")
    val reason: String,
    @ColumnInfo(name = "amount_affected")
    val amountAffected: Double = 0.0,
    @ColumnInfo(name = "approval_method")
    val approvalMethod: String, // BATCH_PIN, TOTP
    @ColumnInfo(name = "reference_note")
    val referenceNote: String = "",
    @ColumnInfo(name = "created_at")
    val createdAt: Long = System.currentTimeMillis()
)
