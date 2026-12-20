package org.opensourcepos.android.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "ospos_customers",
    foreignKeys = [
        ForeignKey(
            entity = PersonEntity::class,
            parentColumns = ["person_id"],
            childColumns = ["person_id"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class CustomerEntity(
    @PrimaryKey
    @ColumnInfo(name = "person_id")
    val personId: Long,
    @ColumnInfo(name = "company_name")
    val companyName: String = "",
    @ColumnInfo(name = "account_number")
    val accountNumber: String? = null,
    @ColumnInfo(name = "taxable")
    val taxable: Int = 1,
    @ColumnInfo(name = "discount_percent")
    val discountPercent: Double = 0.0,
    @ColumnInfo(name = "deleted")
    val deleted: Int = 0,
    @ColumnInfo(name = "points")
    val points: Double = 0.0,
    @ColumnInfo(name = "tax_code_id")
    val taxCodeId: Long? = null,
    @ColumnInfo(name = "package_id")
    val packageId: Long? = null
)

@Entity(
    tableName = "ospos_suppliers",
    foreignKeys = [
        ForeignKey(
            entity = PersonEntity::class,
            parentColumns = ["person_id"],
            childColumns = ["person_id"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class SupplierEntity(
    @PrimaryKey
    @ColumnInfo(name = "person_id")
    val personId: Long,
    @ColumnInfo(name = "company_name")
    val companyName: String,
    @ColumnInfo(name = "agency_name")
    val agencyName: String = "",
    @ColumnInfo(name = "account_number")
    val accountNumber: String? = null,
    @ColumnInfo(name = "category")
    val category: Int = 0, // 0 = Goods, 1 = Cost
    @ColumnInfo(name = "deleted")
    val deleted: Int = 0
)

@Entity(
    tableName = "ospos_items",
    indices = [
        Index(value = ["item_number"]),
        Index(value = ["category"]),
        Index(value = ["supplier_id"])
    ]
)
data class ItemEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "item_id")
    val itemId: Long = 0,
    @ColumnInfo(name = "name")
    val name: String,
    @ColumnInfo(name = "category")
    val category: String,
    @ColumnInfo(name = "supplier_id")
    val supplierId: Long? = null,
    @ColumnInfo(name = "item_number")
    val itemNumber: String? = null, // Barcode / SKU
    @ColumnInfo(name = "description")
    val description: String = "",
    @ColumnInfo(name = "cost_price")
    val costPrice: Double,
    @ColumnInfo(name = "unit_price")
    val unitPrice: Double,
    @ColumnInfo(name = "reorder_level")
    val reorderLevel: Double = 0.0,
    @ColumnInfo(name = "receiving_quantity")
    val receivingQuantity: Double = 1.0,
    @ColumnInfo(name = "deleted")
    val deleted: Int = 0,
    @ColumnInfo(name = "tax_category_id")
    val taxCategoryId: Long? = null,
    @ColumnInfo(name = "kitchen_station")
    val kitchenStation: String = "KITCHEN", // KITCHEN, BAR, NONE
    @ColumnInfo(name = "item_kind")
    val itemKind: Int = 0, // 0=MENU_ITEM, 1=INGREDIENT
    @ColumnInfo(name = "unit_of_measure")
    val unitOfMeasure: String = "pcs",
    @ColumnInfo(name = "is_favorite")
    val isFavorite: Int = 0, // 0=Biasa, 1=Favorit
    @ColumnInfo(name = "sort_order")
    val sortOrder: Int = 0,
    @ColumnInfo(name = "image_path")
    val imagePath: String = ""
)

@Entity(
    tableName = "ospos_items_taxes",
    primaryKeys = ["item_id", "name", "percent"],
    foreignKeys = [
        ForeignKey(
            entity = ItemEntity::class,
            parentColumns = ["item_id"],
            childColumns = ["item_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["item_id"])]
)
data class ItemTaxEntity(
    @ColumnInfo(name = "item_id")
    val itemId: Long,
    @ColumnInfo(name = "name")
    val name: String,
    @ColumnInfo(name = "percent")
    val percent: Double
)

@Entity(
    tableName = "ospos_item_quantities",
    primaryKeys = ["item_id", "location_id"],
    foreignKeys = [
        ForeignKey(
            entity = ItemEntity::class,
            parentColumns = ["item_id"],
            childColumns = ["item_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = StockLocationEntity::class,
            parentColumns = ["location_id"],
            childColumns = ["location_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["item_id"]),
        Index(value = ["location_id"])
    ]
)
data class ItemQuantityEntity(
    @ColumnInfo(name = "item_id")
    val itemId: Long,
    @ColumnInfo(name = "location_id")
    val locationId: Long,
    @ColumnInfo(name = "quantity")
    val quantity: Double = 0.0
)

@Entity(
    tableName = "ospos_inventory",
    indices = [
        Index(value = ["trans_items"]),
        Index(value = ["trans_location"]),
        Index(value = ["trans_date"])
    ]
)
data class InventoryEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "trans_id")
    val transId: Long = 0,
    @ColumnInfo(name = "trans_items")
    val transItems: Long,
    @ColumnInfo(name = "trans_user")
    val transUser: Long,
    @ColumnInfo(name = "trans_date")
    val transDate: Long = System.currentTimeMillis(),
    @ColumnInfo(name = "trans_comment")
    val transComment: String = "",
    @ColumnInfo(name = "trans_location")
    val transLocation: Long,
    @ColumnInfo(name = "trans_inventory")
    val transInventory: Double
)
