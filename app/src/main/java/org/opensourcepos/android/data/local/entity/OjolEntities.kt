package org.opensourcepos.android.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "ospos_ojol_orders",
    indices = [
        Index(value = ["external_order_id"], unique = true),
        Index(value = ["channel_code"]),
        Index(value = ["status"]),
        Index(value = ["received_at"])
    ]
)
data class OjolOrderEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "ojol_order_id")
    val ojolOrderId: Long = 0,
    @ColumnInfo(name = "external_order_id")
    val externalOrderId: String,
    @ColumnInfo(name = "channel_code")
    val channelCode: String, // GOFOOD, GRABFOOD, SHOPEEFOOD
    @ColumnInfo(name = "short_order_code")
    val shortOrderCode: String,
    @ColumnInfo(name = "status")
    val status: String = "NEW", // NEW, ACCEPTED, READY_FOR_PICKUP, COMPLETED, REJECTED, CANCELED
    @ColumnInfo(name = "customer_name")
    val customerName: String = "",
    @ColumnInfo(name = "driver_name")
    val driverName: String = "",
    @ColumnInfo(name = "driver_phone")
    val driverPhone: String = "",
    @ColumnInfo(name = "pickup_pin")
    val pickupPin: String = "",
    @ColumnInfo(name = "order_note")
    val orderNote: String = "",
    @ColumnInfo(name = "subtotal")
    val subtotal: Double = 0.0,
    @ColumnInfo(name = "commission_amount")
    val commissionAmount: Double = 0.0,
    @ColumnInfo(name = "net_payout")
    val netPayout: Double = 0.0,
    @ColumnInfo(name = "linked_sale_id")
    val linkedSaleId: Long? = null,
    @ColumnInfo(name = "reject_reason")
    val rejectReason: String = "",
    @ColumnInfo(name = "is_simulated")
    val isSimulated: Int = 0,
    @ColumnInfo(name = "raw_payload_json")
    val rawPayloadJson: String = "",
    @ColumnInfo(name = "received_at")
    val receivedAt: Long = System.currentTimeMillis(),
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "ospos_ojol_order_items",
    foreignKeys = [
        ForeignKey(
            entity = OjolOrderEntity::class,
            parentColumns = ["ojol_order_id"],
            childColumns = ["ojol_order_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["ojol_order_id"]),
        Index(value = ["matched_item_id"])
    ]
)
data class OjolOrderItemEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "ojol_item_id")
    val ojolItemId: Long = 0,
    @ColumnInfo(name = "ojol_order_id")
    val ojolOrderId: Long,
    @ColumnInfo(name = "external_sku")
    val externalSku: String = "",
    @ColumnInfo(name = "matched_item_id")
    val matchedItemId: Long? = null,
    @ColumnInfo(name = "item_name")
    val itemName: String,
    @ColumnInfo(name = "quantity")
    val quantity: Double,
    @ColumnInfo(name = "unit_price")
    val unitPrice: Double,
    @ColumnInfo(name = "modifiers_summary")
    val modifiersSummary: String = "",
    @ColumnInfo(name = "item_note")
    val itemNote: String = "",
    @ColumnInfo(name = "kitchen_station")
    val kitchenStation: String = "KITCHEN"
)
