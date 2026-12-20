package org.opensourcepos.android.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

// ==================== 1. ITEM KITS ====================

@Entity(
    tableName = "ospos_item_kits",
    indices = [Index(value = ["item_kit_number"])]
)
data class ItemKitEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "item_kit_id")
    val itemKitId: Long = 0,
    @ColumnInfo(name = "item_kit_number")
    val itemKitNumber: String? = null,
    @ColumnInfo(name = "name")
    val name: String,
    @ColumnInfo(name = "description")
    val description: String = "",
    @ColumnInfo(name = "price_option")
    val priceOption: Int = 1, // 0=KIT_AND_ITEMS, 1=KIT_ONLY, 2=ITEMS_ONLY
    @ColumnInfo(name = "kit_discount")
    val kitDiscount: Double = 0.0,
    @ColumnInfo(name = "kit_discount_type")
    val kitDiscountType: Int = 0, // 0=PERCENT, 1=FIXED
    @ColumnInfo(name = "unit_price")
    val unitPrice: Double = 0.0,
    @ColumnInfo(name = "deleted")
    val deleted: Int = 0
)

@Entity(
    tableName = "ospos_item_kit_items",
    primaryKeys = ["item_kit_id", "item_id"],
    foreignKeys = [
        ForeignKey(
            entity = ItemKitEntity::class,
            parentColumns = ["item_kit_id"],
            childColumns = ["item_kit_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = ItemEntity::class,
            parentColumns = ["item_id"],
            childColumns = ["item_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["item_kit_id"]),
        Index(value = ["item_id"])
    ]
)
data class ItemKitItemEntity(
    @ColumnInfo(name = "item_kit_id")
    val itemKitId: Long,
    @ColumnInfo(name = "item_id")
    val itemId: Long,
    @ColumnInfo(name = "quantity")
    val quantity: Double = 1.0,
    @ColumnInfo(name = "kit_sequence")
    val kitSequence: Int = 0
)

// ==================== 2. DYNAMIC ATTRIBUTES ====================

@Entity(tableName = "ospos_attribute_definitions")
data class AttributeDefinitionEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "definition_id")
    val definitionId: Long = 0,
    @ColumnInfo(name = "definition_name")
    val definitionName: String,
    @ColumnInfo(name = "definition_type")
    val definitionType: String = "TEXT", // TEXT, DROPDOWN, DECIMAL, DATE, CHECKBOX
    @ColumnInfo(name = "definition_unit")
    val definitionUnit: String = "",
    @ColumnInfo(name = "definition_flags")
    val definitionFlags: Int = 1,
    @ColumnInfo(name = "deleted")
    val deleted: Int = 0
)

@Entity(
    tableName = "ospos_attribute_values",
    foreignKeys = [
        ForeignKey(
            entity = AttributeDefinitionEntity::class,
            parentColumns = ["definition_id"],
            childColumns = ["definition_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["definition_id"])]
)
data class AttributeValueEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "attribute_id")
    val attributeId: Long = 0,
    @ColumnInfo(name = "definition_id")
    val definitionId: Long,
    @ColumnInfo(name = "attribute_value")
    val attributeValue: String
)

@Entity(
    tableName = "ospos_attribute_links",
    foreignKeys = [
        ForeignKey(
            entity = AttributeDefinitionEntity::class,
            parentColumns = ["definition_id"],
            childColumns = ["definition_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = AttributeValueEntity::class,
            parentColumns = ["attribute_id"],
            childColumns = ["attribute_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["definition_id"]),
        Index(value = ["attribute_id"]),
        Index(value = ["item_id"])
    ]
)
data class AttributeLinkEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "link_id")
    val linkId: Long = 0,
    @ColumnInfo(name = "attribute_id")
    val attributeId: Long,
    @ColumnInfo(name = "definition_id")
    val definitionId: Long,
    @ColumnInfo(name = "item_id")
    val itemId: Long? = null,
    @ColumnInfo(name = "sale_id")
    val saleId: Long? = null,
    @ColumnInfo(name = "receiving_id")
    val receivingId: Long? = null
)

// ==================== 3. MULTI-TIER TAX / VAT / GST ====================

@Entity(tableName = "ospos_tax_categories")
data class TaxCategoryEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "tax_category_id")
    val taxCategoryId: Long = 0,
    @ColumnInfo(name = "tax_category")
    val taxCategory: String,
    @ColumnInfo(name = "tax_group_sequence")
    val taxGroupSequence: Int = 0,
    @ColumnInfo(name = "deleted")
    val deleted: Int = 0
)

@Entity(tableName = "ospos_tax_jurisdictions")
data class TaxJurisdictionEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "jurisdiction_id")
    val jurisdictionId: Long = 0,
    @ColumnInfo(name = "jurisdiction_name")
    val jurisdictionName: String,
    @ColumnInfo(name = "tax_group")
    val taxGroup: String,
    @ColumnInfo(name = "tax_type")
    val taxType: Int = 1, // 1=Sales Tax, 2=VAT/GST
    @ColumnInfo(name = "reporting_authority")
    val reportingAuthority: String = "",
    @ColumnInfo(name = "tax_group_sequence")
    val taxGroupSequence: Int = 0,
    @ColumnInfo(name = "cascade_sequence")
    val cascadeSequence: Int = 0,
    @ColumnInfo(name = "deleted")
    val deleted: Int = 0
)

@Entity(
    tableName = "ospos_tax_codes",
    indices = [Index(value = ["tax_code"], unique = true)]
)
data class TaxCodeEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "tax_code_id")
    val taxCodeId: Long = 0,
    @ColumnInfo(name = "tax_code")
    val taxCode: String,
    @ColumnInfo(name = "tax_code_name")
    val taxCodeName: String,
    @ColumnInfo(name = "city")
    val city: String = "",
    @ColumnInfo(name = "state")
    val state: String = "",
    @ColumnInfo(name = "deleted")
    val deleted: Int = 0
)

@Entity(
    tableName = "ospos_tax_rates",
    foreignKeys = [
        ForeignKey(
            entity = TaxCodeEntity::class,
            parentColumns = ["tax_code_id"],
            childColumns = ["rate_tax_code_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = TaxCategoryEntity::class,
            parentColumns = ["tax_category_id"],
            childColumns = ["rate_tax_category_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = TaxJurisdictionEntity::class,
            parentColumns = ["jurisdiction_id"],
            childColumns = ["rate_jurisdiction_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["rate_tax_code_id"]),
        Index(value = ["rate_tax_category_id"]),
        Index(value = ["rate_jurisdiction_id"])
    ]
)
data class TaxRateEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "tax_rate_id")
    val taxRateId: Long = 0,
    @ColumnInfo(name = "rate_tax_code_id")
    val rateTaxCodeId: Long,
    @ColumnInfo(name = "rate_tax_category_id")
    val rateTaxCategoryId: Long,
    @ColumnInfo(name = "rate_jurisdiction_id")
    val rateJurisdictionId: Long,
    @ColumnInfo(name = "tax_rate")
    val taxRate: Double,
    @ColumnInfo(name = "tax_rounding_code")
    val taxRoundingCode: Int = 1
)

// ==================== 4. GIFTCARDS ====================

@Entity(
    tableName = "ospos_giftcards",
    indices = [Index(value = ["giftcard_number"], unique = true)]
)
data class GiftcardEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "giftcard_id")
    val giftcardId: Long = 0,
    @ColumnInfo(name = "record_time")
    val recordTime: Long = System.currentTimeMillis(),
    @ColumnInfo(name = "giftcard_number")
    val giftcardNumber: String,
    @ColumnInfo(name = "value")
    val value: Double,
    @ColumnInfo(name = "deleted")
    val deleted: Int = 0,
    @ColumnInfo(name = "person_id")
    val personId: Long? = null
)

@Entity(
    tableName = "ospos_giftcard_transactions",
    foreignKeys = [
        ForeignKey(
            entity = GiftcardEntity::class,
            parentColumns = ["giftcard_id"],
            childColumns = ["giftcard_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["giftcard_id"])]
)
data class GiftcardTransactionEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "trans_id")
    val transId: Long = 0,
    @ColumnInfo(name = "giftcard_id")
    val giftcardId: Long,
    @ColumnInfo(name = "sale_id")
    val saleId: Long? = null,
    @ColumnInfo(name = "amount_delta")
    val amountDelta: Double,
    @ColumnInfo(name = "balance_after")
    val balanceAfter: Double,
    @ColumnInfo(name = "trans_time")
    val transTime: Long = System.currentTimeMillis(),
    @ColumnInfo(name = "note")
    val note: String = ""
)

// ==================== 5. CUSTOMER REWARDS ====================

@Entity(tableName = "ospos_customers_packages")
data class CustomerPackageEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "package_id")
    val packageId: Long = 0,
    @ColumnInfo(name = "package_name")
    val packageName: String,
    @ColumnInfo(name = "points_percent")
    val pointsPercent: Double = 1.0,
    @ColumnInfo(name = "deleted")
    val deleted: Int = 0
)

@Entity(
    tableName = "ospos_customers_points",
    indices = [
        Index(value = ["person_id"]),
        Index(value = ["sale_id"])
    ]
)
data class CustomerPointsEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0,
    @ColumnInfo(name = "person_id")
    val personId: Long,
    @ColumnInfo(name = "package_id")
    val packageId: Long? = null,
    @ColumnInfo(name = "sale_id")
    val saleId: Long? = null,
    @ColumnInfo(name = "points_earned")
    val pointsEarned: Double,
    @ColumnInfo(name = "record_time")
    val recordTime: Long = System.currentTimeMillis(),
    @ColumnInfo(name = "note")
    val note: String = ""
)

// ==================== 6. DINNER TABLES ====================

@Entity(tableName = "ospos_dinner_tables")
data class DinnerTableEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "dinner_table_id")
    val dinnerTableId: Long = 0,
    @ColumnInfo(name = "name")
    val name: String,
    @ColumnInfo(name = "status")
    val status: Int = 0, // 0=AVAILABLE, 1=OCCUPIED
    @ColumnInfo(name = "deleted")
    val deleted: Int = 0,
    @ColumnInfo(name = "area_name")
    val areaName: String = "Indoor",
    @ColumnInfo(name = "shape")
    val shape: String = "SQUARE", // SQUARE, ROUND, RECTANGLE
    @ColumnInfo(name = "seats")
    val seats: Int = 4,
    @ColumnInfo(name = "pos_x")
    val posX: Float = 0.05f,
    @ColumnInfo(name = "pos_y")
    val posY: Float = 0.05f
)

// ==================== 7. SYNC OUTBOX QUEUE ====================

@Entity(
    tableName = "ospos_sync_queue",
    indices = [
        Index(value = ["status"]),
        Index(value = ["entity_type", "entity_id"])
    ]
)
data class SyncQueueEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "queue_id")
    val queueId: Long = 0,
    @ColumnInfo(name = "entity_type")
    val entityType: String, // SALE, ITEM, CUSTOMER
    @ColumnInfo(name = "entity_id")
    val entityId: Long,
    @ColumnInfo(name = "operation")
    val operation: String = "UPSERT",
    @ColumnInfo(name = "payload_json")
    val payloadJson: String,
    @ColumnInfo(name = "status")
    val status: Int = 0, // 0=PENDING, 1=SYNCED, 2=FAILED
    @ColumnInfo(name = "retry_count")
    val retryCount: Int = 0,
    @ColumnInfo(name = "last_error")
    val lastError: String? = null,
    @ColumnInfo(name = "created_at")
    val createdAt: Long = System.currentTimeMillis(),
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long = System.currentTimeMillis()
)
