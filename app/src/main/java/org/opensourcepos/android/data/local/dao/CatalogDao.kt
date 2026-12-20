package org.opensourcepos.android.data.local.dao

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import org.opensourcepos.android.data.local.entity.CustomerEntity
import org.opensourcepos.android.data.local.entity.InventoryEntity
import org.opensourcepos.android.data.local.entity.ItemEntity
import org.opensourcepos.android.data.local.entity.ItemQuantityEntity
import org.opensourcepos.android.data.local.entity.ItemTaxEntity
import org.opensourcepos.android.data.local.entity.PersonEntity
import org.opensourcepos.android.data.local.entity.SupplierEntity

data class ItemWithStock(
    @Embedded val item: ItemEntity,
    val stockQuantity: Double
)

data class CustomerWithPerson(
    @Embedded val customer: CustomerEntity,
    @Embedded(prefix = "p_") val person: PersonEntity
)

data class SupplierWithPerson(
    @Embedded val supplier: SupplierEntity,
    @Embedded(prefix = "p_") val person: PersonEntity
)

@Dao
interface CatalogDao {

    // Items
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItem(item: ItemEntity): Long

    @Update
    suspend fun updateItem(item: ItemEntity)

    @Query("UPDATE ospos_items SET deleted = 1 WHERE item_id = :itemId")
    suspend fun softDeleteItem(itemId: Long)

    @Query("SELECT * FROM ospos_items WHERE item_id = :itemId LIMIT 1")
    suspend fun getItemById(itemId: Long): ItemEntity?

    @Query("SELECT * FROM ospos_items WHERE item_number = :barcode AND deleted = 0 LIMIT 1")
    suspend fun getItemByBarcode(barcode: String): ItemEntity?

    @Query(
        """
        SELECT i.*, COALESCE(q.quantity, 0.0) AS stockQuantity
        FROM ospos_items i
        LEFT JOIN ospos_item_quantities q
            ON i.item_id = q.item_id AND q.location_id = :locationId
        WHERE i.deleted = 0
        ORDER BY i.is_favorite DESC, i.sort_order ASC, i.name ASC
        """
    )
    fun observeItemsWithStock(locationId: Long): Flow<List<ItemWithStock>>

    @Query(
        """
        SELECT i.*, COALESCE(q.quantity, 0.0) AS stockQuantity
        FROM ospos_items i
        LEFT JOIN ospos_item_quantities q
            ON i.item_id = q.item_id AND q.location_id = :locationId
        WHERE i.deleted = 0
          AND (i.name LIKE '%' || :query || '%'
               OR i.category LIKE '%' || :query || '%'
               OR COALESCE(i.item_number, '') LIKE '%' || :query || '%')
        ORDER BY i.is_favorite DESC, i.sort_order ASC, i.name ASC
        """
    )
    fun searchItemsWithStock(locationId: Long, query: String): Flow<List<ItemWithStock>>

    @Query("UPDATE ospos_items SET is_favorite = :isFavorite WHERE item_id = :itemId")
    suspend fun updateFavorite(itemId: Long, isFavorite: Int)

    @Query("UPDATE ospos_items SET sort_order = :sortOrder WHERE item_id = :itemId")
    suspend fun updateSortOrder(itemId: Long, sortOrder: Int)

    @Query("UPDATE ospos_items SET sort_order = 0")
    suspend fun resetAllSortOrders()

    @Query("SELECT DISTINCT category FROM ospos_items WHERE deleted = 0 ORDER BY category ASC")
    fun observeCategories(): Flow<List<String>>

    // Item Taxes
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItemTaxes(taxes: List<ItemTaxEntity>)

    @Query("DELETE FROM ospos_items_taxes WHERE item_id = :itemId")
    suspend fun deleteItemTaxes(itemId: Long)

    @Query("SELECT * FROM ospos_items_taxes WHERE item_id = :itemId")
    suspend fun getTaxesForItem(itemId: Long): List<ItemTaxEntity>

    @Query("SELECT * FROM ospos_items_taxes")
    fun observeAllItemTaxes(): Flow<List<ItemTaxEntity>>

    // Item Quantities & Inventory
    @Query("SELECT * FROM ospos_item_quantities WHERE item_id = :itemId AND location_id = :locationId LIMIT 1")
    suspend fun getItemQuantity(itemId: Long, locationId: Long): ItemQuantityEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertItemQuantity(entity: ItemQuantityEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertInventoryLog(log: InventoryEntity): Long

    @Query("SELECT * FROM ospos_inventory WHERE trans_items = :itemId ORDER BY trans_date DESC LIMIT 50")
    fun observeInventoryLogsForItem(itemId: Long): Flow<List<InventoryEntity>>

    @Query("SELECT * FROM ospos_inventory WHERE trans_items = :itemId ORDER BY trans_date DESC")
    suspend fun getInventoryLogsForItem(itemId: Long): List<InventoryEntity>

    // Customers
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCustomer(customer: CustomerEntity)

    @Update
    suspend fun updateCustomer(customer: CustomerEntity)

    @Query("UPDATE ospos_customers SET deleted = 1 WHERE person_id = :personId")
    suspend fun softDeleteCustomer(personId: Long)

    @Query(
        """
        SELECT c.*,
               p.person_id AS p_person_id,
               p.first_name AS p_first_name,
               p.last_name AS p_last_name,
               p.phone_number AS p_phone_number,
               p.email AS p_email,
               p.address_1 AS p_address_1,
               p.city AS p_city,
               p.comments AS p_comments
        FROM ospos_customers c
        INNER JOIN ospos_people p ON c.person_id = p.person_id
        WHERE c.deleted = 0
        ORDER BY p.first_name ASC
        """
    )
    fun observeCustomers(): Flow<List<CustomerWithPerson>>

    @Query(
        """
        SELECT c.*,
               p.person_id AS p_person_id,
               p.first_name AS p_first_name,
               p.last_name AS p_last_name,
               p.phone_number AS p_phone_number,
               p.email AS p_email,
               p.address_1 AS p_address_1,
               p.city AS p_city,
               p.comments AS p_comments
        FROM ospos_customers c
        INNER JOIN ospos_people p ON c.person_id = p.person_id
        WHERE c.person_id = :personId LIMIT 1
        """
    )
    suspend fun getCustomerById(personId: Long): CustomerWithPerson?

    // Suppliers
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSupplier(supplier: SupplierEntity)

    @Update
    suspend fun updateSupplier(supplier: SupplierEntity)

    @Query("UPDATE ospos_suppliers SET deleted = 1 WHERE person_id = :personId")
    suspend fun softDeleteSupplier(personId: Long)

    @Query(
        """
        SELECT s.*,
               p.person_id AS p_person_id,
               p.first_name AS p_first_name,
               p.last_name AS p_last_name,
               p.phone_number AS p_phone_number,
               p.email AS p_email,
               p.address_1 AS p_address_1,
               p.city AS p_city,
               p.comments AS p_comments
        FROM ospos_suppliers s
        INNER JOIN ospos_people p ON s.person_id = p.person_id
        WHERE s.deleted = 0
        ORDER BY s.company_name ASC
        """
    )
    fun observeSuppliers(): Flow<List<SupplierWithPerson>>
}
