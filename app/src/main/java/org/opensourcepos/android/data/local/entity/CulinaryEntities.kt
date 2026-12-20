package org.opensourcepos.android.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

// ==================== 1. MENU MODIFIERS & ADD-ONS ====================

@Entity(tableName = "ospos_modifier_groups")
data class ModifierGroupEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "group_id")
    val groupId: Long = 0,
    @ColumnInfo(name = "name")
    val name: String,
    @ColumnInfo(name = "selection_type")
    val selectionType: String = "SINGLE", // SINGLE, MULTIPLE
    @ColumnInfo(name = "required")
    val required: Int = 0, // 0=Optional, 1=Required
    @ColumnInfo(name = "deleted")
    val deleted: Int = 0
)

@Entity(
    tableName = "ospos_modifier_options",
    foreignKeys = [
        ForeignKey(
            entity = ModifierGroupEntity::class,
            parentColumns = ["group_id"],
            childColumns = ["group_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["group_id"])]
)
data class ModifierOptionEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "option_id")
    val optionId: Long = 0,
    @ColumnInfo(name = "group_id")
    val groupId: Long,
    @ColumnInfo(name = "name")
    val name: String,
    @ColumnInfo(name = "price_delta")
    val priceDelta: Double = 0.0,
    @ColumnInfo(name = "sort_order")
    val sortOrder: Int = 0,
    @ColumnInfo(name = "deleted")
    val deleted: Int = 0
)

@Entity(
    tableName = "ospos_item_modifier_groups",
    primaryKeys = ["item_id", "group_id"],
    foreignKeys = [
        ForeignKey(
            entity = ItemEntity::class,
            parentColumns = ["item_id"],
            childColumns = ["item_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = ModifierGroupEntity::class,
            parentColumns = ["group_id"],
            childColumns = ["group_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["item_id"]),
        Index(value = ["group_id"])
    ]
)
data class ItemModifierGroupEntity(
    @ColumnInfo(name = "item_id")
    val itemId: Long,
    @ColumnInfo(name = "group_id")
    val groupId: Long
)

// ==================== 2. RECIPES / BOM (BILL OF MATERIALS) ====================

@Entity(
    tableName = "ospos_item_recipes",
    primaryKeys = ["menu_item_id", "ingredient_item_id"],
    foreignKeys = [
        ForeignKey(
            entity = ItemEntity::class,
            parentColumns = ["item_id"],
            childColumns = ["menu_item_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = ItemEntity::class,
            parentColumns = ["item_id"],
            childColumns = ["ingredient_item_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["menu_item_id"]),
        Index(value = ["ingredient_item_id"])
    ]
)
data class ItemRecipeEntity(
    @ColumnInfo(name = "menu_item_id")
    val menuItemId: Long,
    @ColumnInfo(name = "ingredient_item_id")
    val ingredientItemId: Long,
    @ColumnInfo(name = "quantity_required")
    val quantityRequired: Double,
    @ColumnInfo(name = "unit_note")
    val unitNote: String = ""
)

// ==================== 3. DELIVERY CHANNELS (OJOL) ====================

@Entity(tableName = "ospos_delivery_channels")
data class DeliveryChannelConfigEntity(
    @PrimaryKey
    @ColumnInfo(name = "channel_code")
    val channelCode: String, // GOFOOD, GRABFOOD, SHOPEEFOOD, OWN_COURIER
    @ColumnInfo(name = "display_name")
    val displayName: String,
    @ColumnInfo(name = "markup_percent")
    val markupPercent: Double = 0.0,
    @ColumnInfo(name = "commission_percent")
    val commissionPercent: Double = 0.0,
    @ColumnInfo(name = "enabled")
    val enabled: Int = 1,
    @ColumnInfo(name = "api_base_url")
    val apiBaseUrl: String = "",
    @ColumnInfo(name = "api_token")
    val apiToken: String = "",
    @ColumnInfo(name = "outlet_id")
    val outletId: String = "",
    @ColumnInfo(name = "auto_accept")
    val autoAccept: Int = 0, // 0=Manual Confirm, 1=Auto-Accept
    @ColumnInfo(name = "auto_print_kot")
    val autoPrintKot: Int = 1, // 1=Auto cetak KOT saat diterima
    @ColumnInfo(name = "polling_interval_sec")
    val pollingIntervalSec: Int = 15
)
