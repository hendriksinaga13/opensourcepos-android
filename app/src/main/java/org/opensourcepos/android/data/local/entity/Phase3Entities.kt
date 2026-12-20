package org.opensourcepos.android.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

// ==================== 1. STOCK TRANSFERS ====================

@Entity(
    tableName = "ospos_stock_transfers",
    indices = [
        Index(value = ["from_location_id"]),
        Index(value = ["to_location_id"]),
        Index(value = ["status"])
    ]
)
data class StockTransferEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "transfer_id")
    val transferId: Long = 0,
    @ColumnInfo(name = "from_location_id")
    val fromLocationId: Long,
    @ColumnInfo(name = "to_location_id")
    val toLocationId: Long,
    @ColumnInfo(name = "employee_id")
    val employeeId: Long,
    @ColumnInfo(name = "received_by_employee_id")
    val receivedByEmployeeId: Long? = null,
    @ColumnInfo(name = "status")
    val status: Int = 0, // 0=IN_TRANSIT, 1=RECEIVED, 2=CANCELED
    @ColumnInfo(name = "created_at")
    val createdAt: Long = System.currentTimeMillis(),
    @ColumnInfo(name = "completed_at")
    val completedAt: Long? = null,
    @ColumnInfo(name = "note")
    val note: String = ""
)

@Entity(
    tableName = "ospos_stock_transfer_items",
    primaryKeys = ["transfer_id", "item_id"],
    foreignKeys = [
        ForeignKey(
            entity = StockTransferEntity::class,
            parentColumns = ["transfer_id"],
            childColumns = ["transfer_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["transfer_id"]),
        Index(value = ["item_id"])
    ]
)
data class StockTransferItemEntity(
    @ColumnInfo(name = "transfer_id")
    val transferId: Long,
    @ColumnInfo(name = "item_id")
    val itemId: Long,
    @ColumnInfo(name = "item_name")
    val itemName: String,
    @ColumnInfo(name = "quantity")
    val quantity: Double
)

// ==================== 2. STOCK OPNAME ====================

@Entity(
    tableName = "ospos_stock_opnames",
    indices = [
        Index(value = ["location_id"]),
        Index(value = ["status"])
    ]
)
data class StockOpnameEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "opname_id")
    val opnameId: Long = 0,
    @ColumnInfo(name = "location_id")
    val locationId: Long,
    @ColumnInfo(name = "employee_id")
    val employeeId: Long,
    @ColumnInfo(name = "status")
    val status: Int = 0, // 0=DRAFT, 1=FINALIZED
    @ColumnInfo(name = "created_at")
    val createdAt: Long = System.currentTimeMillis(),
    @ColumnInfo(name = "finalized_at")
    val finalizedAt: Long? = null,
    @ColumnInfo(name = "note")
    val note: String = ""
)

@Entity(
    tableName = "ospos_stock_opname_items",
    primaryKeys = ["opname_id", "item_id"],
    foreignKeys = [
        ForeignKey(
            entity = StockOpnameEntity::class,
            parentColumns = ["opname_id"],
            childColumns = ["opname_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["opname_id"]),
        Index(value = ["item_id"])
    ]
)
data class StockOpnameItemEntity(
    @ColumnInfo(name = "opname_id")
    val opnameId: Long,
    @ColumnInfo(name = "item_id")
    val itemId: Long,
    @ColumnInfo(name = "item_name")
    val itemName: String,
    @ColumnInfo(name = "system_quantity")
    val systemQuantity: Double,
    @ColumnInfo(name = "counted_quantity")
    val countedQuantity: Double,
    @ColumnInfo(name = "variance")
    val variance: Double
)

// ==================== 3. ACCOUNTS RECEIVABLE (PIUTANG TEMPO) ====================

@Entity(
    tableName = "ospos_receivables",
    indices = [
        Index(value = ["sale_id"], unique = true),
        Index(value = ["customer_id"]),
        Index(value = ["status"])
    ]
)
data class ReceivableEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "receivable_id")
    val receivableId: Long = 0,
    @ColumnInfo(name = "sale_id")
    val saleId: Long,
    @ColumnInfo(name = "customer_id")
    val customerId: Long? = null,
    @ColumnInfo(name = "invoice_number")
    val invoiceNumber: String,
    @ColumnInfo(name = "total_amount")
    val totalAmount: Double,
    @ColumnInfo(name = "paid_amount")
    val paidAmount: Double = 0.0,
    @ColumnInfo(name = "remaining_amount")
    val remainingAmount: Double,
    @ColumnInfo(name = "status")
    val status: Int = 0, // 0=UNPAID, 1=PARTIAL, 2=PAID
    @ColumnInfo(name = "due_date")
    val dueDate: Long? = null,
    @ColumnInfo(name = "created_at")
    val createdAt: Long = System.currentTimeMillis(),
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "ospos_receivable_payments",
    foreignKeys = [
        ForeignKey(
            entity = ReceivableEntity::class,
            parentColumns = ["receivable_id"],
            childColumns = ["receivable_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["receivable_id"]),
        Index(value = ["payment_time"])
    ]
)
data class ReceivablePaymentEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "payment_id")
    val paymentId: Long = 0,
    @ColumnInfo(name = "receivable_id")
    val receivableId: Long,
    @ColumnInfo(name = "amount")
    val amount: Double,
    @ColumnInfo(name = "payment_type")
    val paymentType: String,
    @ColumnInfo(name = "employee_id")
    val employeeId: Long,
    @ColumnInfo(name = "payment_time")
    val paymentTime: Long = System.currentTimeMillis(),
    @ColumnInfo(name = "note")
    val note: String = ""
)

// ==================== 4. KITCHEN ORDER TICKETS (DELTA KOT) ====================

@Entity(
    tableName = "ospos_kot_tickets",
    indices = [Index(value = ["sale_id"])]
)
data class KotTicketEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "kot_id")
    val kotId: Long = 0,
    @ColumnInfo(name = "sale_id")
    val saleId: Long? = null,
    @ColumnInfo(name = "dinner_table_name")
    val dinnerTableName: String? = null,
    @ColumnInfo(name = "cashier_name")
    val cashierName: String = "",
    @ColumnInfo(name = "printed_at")
    val printedAt: Long = System.currentTimeMillis(),
    @ColumnInfo(name = "note")
    val note: String = "",
    @ColumnInfo(name = "station")
    val station: String = "KITCHEN",
    @ColumnInfo(name = "kds_status")
    val kdsStatus: Int = 0, // 0=QUEUED, 1=PREPARING, 2=READY, 3=SERVED
    @ColumnInfo(name = "order_type")
    val orderType: String = "DINE_IN",
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "ospos_kot_items",
    foreignKeys = [
        ForeignKey(
            entity = KotTicketEntity::class,
            parentColumns = ["kot_id"],
            childColumns = ["kot_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["kot_id"]),
        Index(value = ["item_id"])
    ]
)
data class KotItemEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "kot_item_id")
    val kotItemId: Long = 0,
    @ColumnInfo(name = "kot_id")
    val kotId: Long,
    @ColumnInfo(name = "item_id")
    val itemId: Long,
    @ColumnInfo(name = "item_name")
    val itemName: String,
    @ColumnInfo(name = "quantity_printed")
    val quantityPrinted: Double,
    @ColumnInfo(name = "modifiers_summary")
    val modifiersSummary: String = "",
    @ColumnInfo(name = "item_note")
    val itemNote: String = ""
)
