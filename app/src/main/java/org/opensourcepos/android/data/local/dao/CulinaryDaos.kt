package org.opensourcepos.android.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import org.opensourcepos.android.data.local.entity.DeliveryChannelConfigEntity
import org.opensourcepos.android.data.local.entity.ItemEntity
import org.opensourcepos.android.data.local.entity.ItemModifierGroupEntity
import org.opensourcepos.android.data.local.entity.ItemRecipeEntity
import org.opensourcepos.android.data.local.entity.ModifierGroupEntity
import org.opensourcepos.android.data.local.entity.ModifierOptionEntity

// ==================== 1. MODIFIER DAO ====================

@Dao
interface ModifierDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGroup(group: ModifierGroupEntity): Long

    @Update
    suspend fun updateGroup(group: ModifierGroupEntity)

    @Query("UPDATE ospos_modifier_groups SET deleted = 1 WHERE group_id = :groupId")
    suspend fun softDeleteGroup(groupId: Long)

    @Query("SELECT * FROM ospos_modifier_groups WHERE deleted = 0 ORDER BY name ASC")
    fun observeGroups(): Flow<List<ModifierGroupEntity>>

    @Query("SELECT COUNT(*) FROM ospos_modifier_groups WHERE deleted = 0")
    suspend fun countGroups(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOption(option: ModifierOptionEntity): Long

    @Query("UPDATE ospos_modifier_options SET deleted = 1 WHERE option_id = :optionId")
    suspend fun softDeleteOption(optionId: Long)

    @Query("SELECT * FROM ospos_modifier_options WHERE deleted = 0 ORDER BY sort_order ASC, name ASC")
    fun observeAllOptions(): Flow<List<ModifierOptionEntity>>

    @Query("SELECT * FROM ospos_modifier_options WHERE group_id = :groupId AND deleted = 0 ORDER BY sort_order ASC, name ASC")
    suspend fun getOptionsForGroup(groupId: Long): List<ModifierOptionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun linkItemToGroup(link: ItemModifierGroupEntity)

    @Query("DELETE FROM ospos_item_modifier_groups WHERE item_id = :itemId")
    suspend fun clearGroupsForItem(itemId: Long)

    @Query("SELECT * FROM ospos_item_modifier_groups")
    fun observeAllItemLinks(): Flow<List<ItemModifierGroupEntity>>

    @Query(
        """
        SELECT g.*
        FROM ospos_modifier_groups g
        INNER JOIN ospos_item_modifier_groups l ON g.group_id = l.group_id
        WHERE l.item_id = :itemId AND g.deleted = 0
        ORDER BY g.name ASC
        """
    )
    suspend fun getGroupsForItem(itemId: Long): List<ModifierGroupEntity>
}

// ==================== 2. RECIPE / BOM DAO ====================

data class RecipeComponentRow(
    val menuItemId: Long,
    val ingredientItemId: Long,
    val ingredientName: String,
    val ingredientCostPrice: Double,
    val ingredientUnit: String,
    val quantityRequired: Double,
    val unitNote: String
)

@Dao
interface RecipeDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRecipeLine(line: ItemRecipeEntity)

    @Query("DELETE FROM ospos_item_recipes WHERE menu_item_id = :menuItemId AND ingredient_item_id = :ingredientItemId")
    suspend fun deleteRecipeLine(menuItemId: Long, ingredientItemId: Long)

    @Query("DELETE FROM ospos_item_recipes WHERE menu_item_id = :menuItemId")
    suspend fun clearRecipe(menuItemId: Long)

    @Query(
        """
        SELECT r.menu_item_id AS menuItemId,
               r.ingredient_item_id AS ingredientItemId,
               i.name AS ingredientName,
               i.cost_price AS ingredientCostPrice,
               i.unit_of_measure AS ingredientUnit,
               r.quantity_required AS quantityRequired,
               r.unit_note AS unitNote
        FROM ospos_item_recipes r
        INNER JOIN ospos_items i ON r.ingredient_item_id = i.item_id
        WHERE r.menu_item_id = :menuItemId AND i.deleted = 0
        ORDER BY i.name ASC
        """
    )
    fun observeRecipeForMenu(menuItemId: Long): Flow<List<RecipeComponentRow>>

    @Query(
        """
        SELECT r.menu_item_id AS menuItemId,
               r.ingredient_item_id AS ingredientItemId,
               i.name AS ingredientName,
               i.cost_price AS ingredientCostPrice,
               i.unit_of_measure AS ingredientUnit,
               r.quantity_required AS quantityRequired,
               r.unit_note AS unitNote
        FROM ospos_item_recipes r
        INNER JOIN ospos_items i ON r.ingredient_item_id = i.item_id
        WHERE r.menu_item_id = :menuItemId AND i.deleted = 0
        ORDER BY i.name ASC
        """
    )
    suspend fun getRecipeForMenu(menuItemId: Long): List<RecipeComponentRow>

    @Query("SELECT * FROM ospos_items WHERE deleted = 0 AND item_kind = 1 ORDER BY name ASC")
    fun observeIngredients(): Flow<List<ItemEntity>>

    @Query("UPDATE ospos_items SET cost_price = :newCostPrice WHERE item_id = :itemId")
    suspend fun updateItemCostPrice(itemId: Long, newCostPrice: Double)
}

// ==================== 3. DELIVERY CHANNELS DAO ====================

@Dao
interface DeliveryChannelDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertChannels(channels: List<DeliveryChannelConfigEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertChannel(channel: DeliveryChannelConfigEntity)

    @Query("SELECT * FROM ospos_delivery_channels ORDER BY display_name ASC")
    fun observeChannels(): Flow<List<DeliveryChannelConfigEntity>>

    @Query("SELECT * FROM ospos_delivery_channels WHERE channel_code = :code LIMIT 1")
    suspend fun getChannel(code: String): DeliveryChannelConfigEntity?

    @Query("SELECT COUNT(*) FROM ospos_delivery_channels")
    suspend fun countChannels(): Int
}
