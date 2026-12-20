package org.opensourcepos.android.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "ospos_sales",
    indices = [
        Index(value = ["sale_time"]),
        Index(value = ["customer_id"]),
        Index(value = ["employee_id"]),
        Index(value = ["sale_status"])
    ]
)
data class SaleEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "sale_id")
    val saleId: Long = 0,
    @ColumnInfo(name = "sale_time")
    val saleTime: Long = System.currentTimeMillis(),
    @ColumnInfo(name = "customer_id")
    val customerId: Long? = null,
    @ColumnInfo(name = "employee_id")
    val employeeId: Long,
    @ColumnInfo(name = "comment")
    val comment: String = "",
    @ColumnInfo(name = "invoice_number")
    val invoiceNumber: String? = null,
    @ColumnInfo(name = "sale_status")
    val saleStatus: Int = 0, // 0=COMPLETED, 1=SUSPENDED, 2=CANCELED
    @ColumnInfo(name = "sale_type")
    val saleType: Int = 0, // 0=POS, 1=INVOICE, 2=WORK_ORDER, 3=QUOTE, 4=RETURN
    @ColumnInfo(name = "subtotal")
    val subtotal: Double = 0.0,
    @ColumnInfo(name = "total_discount")
    val totalDiscount: Double = 0.0,
    @ColumnInfo(name = "total_tax")
    val totalTax: Double = 0.0,
    @ColumnInfo(name = "grand_total")
    val grandTotal: Double = 0.0,
    @ColumnInfo(name = "dinner_table_id")
    val dinnerTableId: Long? = null,
    @ColumnInfo(name = "reward_points_earned")
    val rewardPointsEarned: Double = 0.0,
    @ColumnInfo(name = "reward_points_redeemed")
    val rewardPointsRedeemed: Double = 0.0,
    @ColumnInfo(name = "sync_status")
    val syncStatus: Int = 0,
    @ColumnInfo(name = "remote_id")
    val remoteId: String? = null,
    @ColumnInfo(name = "order_type")
    val orderType: String = "DINE_IN",
    @ColumnInfo(name = "delivery_channel")
    val deliveryChannel: String = "NONE",
    @ColumnInfo(name = "service_charge")
    val serviceCharge: Double = 0.0
)

@Entity(
    tableName = "ospos_sales_items",
    primaryKeys = ["sale_id", "item_id", "line"],
    foreignKeys = [
        ForeignKey(
            entity = SaleEntity::class,
            parentColumns = ["sale_id"],
            childColumns = ["sale_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["sale_id"]),
        Index(value = ["item_id"])
    ]
)
data class SaleItemEntity(
    @ColumnInfo(name = "sale_id")
    val saleId: Long,
    @ColumnInfo(name = "item_id")
    val itemId: Long,
    @ColumnInfo(name = "line")
    val line: Int,
    @ColumnInfo(name = "item_name")
    val itemName: String,
    @ColumnInfo(name = "description")
    val description: String = "",
    @ColumnInfo(name = "quantity_purchased")
    val quantityPurchased: Double,
    @ColumnInfo(name = "item_cost_price")
    val itemCostPrice: Double,
    @ColumnInfo(name = "item_unit_price")
    val itemUnitPrice: Double,
    @ColumnInfo(name = "discount")
    val discount: Double = 0.0,
    @ColumnInfo(name = "discount_type")
    val discountType: Int = 0, // 0=PERCENT, 1=FIXED
    @ColumnInfo(name = "line_total")
    val lineTotal: Double = 0.0,
    @ColumnInfo(name = "item_location")
    val itemLocation: Long,
    @ColumnInfo(name = "modifiers_summary")
    val modifiersSummary: String = "",
    @ColumnInfo(name = "item_note")
    val itemNote: String = ""
)

@Entity(
    tableName = "ospos_sales_items_taxes",
    primaryKeys = ["sale_id", "item_id", "line", "name", "percent"],
    foreignKeys = [
        ForeignKey(
            entity = SaleEntity::class,
            parentColumns = ["sale_id"],
            childColumns = ["sale_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["sale_id"])]
)
data class SaleItemTaxEntity(
    @ColumnInfo(name = "sale_id")
    val saleId: Long,
    @ColumnInfo(name = "item_id")
    val itemId: Long,
    @ColumnInfo(name = "line")
    val line: Int,
    @ColumnInfo(name = "name")
    val name: String,
    @ColumnInfo(name = "percent")
    val percent: Double,
    @ColumnInfo(name = "item_tax_amount")
    val itemTaxAmount: Double
)

@Entity(
    tableName = "ospos_sales_payments",
    foreignKeys = [
        ForeignKey(
            entity = SaleEntity::class,
            parentColumns = ["sale_id"],
            childColumns = ["sale_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["sale_id"])]
)
data class SalePaymentEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "payment_id")
    val paymentId: Long = 0,
    @ColumnInfo(name = "sale_id")
    val saleId: Long,
    @ColumnInfo(name = "payment_type")
    val paymentType: String,
    @ColumnInfo(name = "payment_amount")
    val paymentAmount: Double,
    @ColumnInfo(name = "payment_time")
    val paymentTime: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "ospos_receivings",
    indices = [
        Index(value = ["receiving_time"]),
        Index(value = ["supplier_id"])
    ]
)
data class ReceivingEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "receiving_id")
    val receivingId: Long = 0,
    @ColumnInfo(name = "receiving_time")
    val receivingTime: Long = System.currentTimeMillis(),
    @ColumnInfo(name = "supplier_id")
    val supplierId: Long? = null,
    @ColumnInfo(name = "employee_id")
    val employeeId: Long,
    @ColumnInfo(name = "comment")
    val comment: String = "",
    @ColumnInfo(name = "payment_type")
    val paymentType: String = "Cash",
    @ColumnInfo(name = "reference")
    val reference: String = "",
    @ColumnInfo(name = "mode")
    val mode: String = "receive", // receive or return
    @ColumnInfo(name = "total_amount")
    val totalAmount: Double = 0.0
)

@Entity(
    tableName = "ospos_receivings_items",
    primaryKeys = ["receiving_id", "item_id", "line"],
    foreignKeys = [
        ForeignKey(
            entity = ReceivingEntity::class,
            parentColumns = ["receiving_id"],
            childColumns = ["receiving_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["receiving_id"]),
        Index(value = ["item_id"])
    ]
)
data class ReceivingItemEntity(
    @ColumnInfo(name = "receiving_id")
    val receivingId: Long,
    @ColumnInfo(name = "item_id")
    val itemId: Long,
    @ColumnInfo(name = "line")
    val line: Int,
    @ColumnInfo(name = "item_name")
    val itemName: String,
    @ColumnInfo(name = "quantity_purchased")
    val quantityPurchased: Double,
    @ColumnInfo(name = "item_cost_price")
    val itemCostPrice: Double,
    @ColumnInfo(name = "item_unit_price")
    val itemUnitPrice: Double,
    @ColumnInfo(name = "discount_percent")
    val discountPercent: Double = 0.0,
    @ColumnInfo(name = "item_location")
    val itemLocation: Long,
    @ColumnInfo(name = "receiving_quantity")
    val receivingQuantity: Double = 1.0
)

@Entity(
    tableName = "ospos_expense_categories",
    indices = [Index(value = ["category_name"], unique = true)]
)
data class ExpenseCategoryEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "expense_category_id")
    val expenseCategoryId: Long = 0,
    @ColumnInfo(name = "category_name")
    val categoryName: String,
    @ColumnInfo(name = "category_description")
    val categoryDescription: String = "",
    @ColumnInfo(name = "deleted")
    val deleted: Int = 0
)

@Entity(
    tableName = "ospos_expenses",
    indices = [
        Index(value = ["date"]),
        Index(value = ["expense_category_id"]),
        Index(value = ["employee_id"])
    ]
)
data class ExpenseEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "expense_id")
    val expenseId: Long = 0,
    @ColumnInfo(name = "date")
    val date: Long = System.currentTimeMillis(),
    @ColumnInfo(name = "amount")
    val amount: Double,
    @ColumnInfo(name = "payment_type")
    val paymentType: String,
    @ColumnInfo(name = "expense_category_id")
    val expenseCategoryId: Long,
    @ColumnInfo(name = "supplier_id")
    val supplierId: Long? = null,
    @ColumnInfo(name = "description")
    val description: String = "",
    @ColumnInfo(name = "employee_id")
    val employeeId: Long,
    @ColumnInfo(name = "deleted")
    val deleted: Int = 0
)

@Entity(
    tableName = "ospos_cash_up",
    indices = [Index(value = ["open_date"])]
)
data class CashupEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "cashup_id")
    val cashupId: Long = 0,
    @ColumnInfo(name = "open_date")
    val openDate: Long = System.currentTimeMillis(),
    @ColumnInfo(name = "close_date")
    val closeDate: Long? = null,
    @ColumnInfo(name = "open_amount_cash")
    val openAmountCash: Double = 0.0,
    @ColumnInfo(name = "transfer_amount_cash")
    val transferAmountCash: Double = 0.0,
    @ColumnInfo(name = "closed_amount_cash")
    val closedAmountCash: Double = 0.0,
    @ColumnInfo(name = "closed_amount_card")
    val closedAmountCard: Double = 0.0,
    @ColumnInfo(name = "closed_amount_check")
    val closedAmountCheck: Double = 0.0,
    @ColumnInfo(name = "closed_amount_due")
    val closedAmountDue: Double = 0.0,
    @ColumnInfo(name = "closed_amount_total")
    val closedAmountTotal: Double = 0.0,
    @ColumnInfo(name = "expected_amount_cash")
    val expectedAmountCash: Double = 0.0,
    @ColumnInfo(name = "variance_cash")
    val varianceCash: Double = 0.0,
    @ColumnInfo(name = "description")
    val description: String = "",
    @ColumnInfo(name = "open_employee_id")
    val openEmployeeId: Long,
    @ColumnInfo(name = "close_employee_id")
    val closeEmployeeId: Long? = null,
    @ColumnInfo(name = "deleted")
    val deleted: Int = 0
)
