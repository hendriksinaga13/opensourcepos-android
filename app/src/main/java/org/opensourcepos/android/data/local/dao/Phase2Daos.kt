package org.opensourcepos.android.data.local.dao

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import org.opensourcepos.android.data.local.entity.AttributeDefinitionEntity
import org.opensourcepos.android.data.local.entity.AttributeLinkEntity
import org.opensourcepos.android.data.local.entity.AttributeValueEntity
import org.opensourcepos.android.data.local.entity.CustomerPackageEntity
import org.opensourcepos.android.data.local.entity.CustomerPointsEntity
import org.opensourcepos.android.data.local.entity.DinnerTableEntity
import org.opensourcepos.android.data.local.entity.GiftcardEntity
import org.opensourcepos.android.data.local.entity.GiftcardTransactionEntity
import org.opensourcepos.android.data.local.entity.ItemEntity
import org.opensourcepos.android.data.local.entity.ItemKitEntity
import org.opensourcepos.android.data.local.entity.ItemKitItemEntity
import org.opensourcepos.android.data.local.entity.SyncQueueEntity
import org.opensourcepos.android.data.local.entity.TaxCategoryEntity
import org.opensourcepos.android.data.local.entity.TaxCodeEntity
import org.opensourcepos.android.data.local.entity.TaxJurisdictionEntity
import org.opensourcepos.android.data.local.entity.TaxRateEntity

// ==================== 1. ITEM KIT DAO ====================

data class KitComponentDetail(
    @Embedded val kitItem: ItemKitItemEntity,
    @Embedded(prefix = "i_") val item: ItemEntity
)

@Dao
interface ItemKitDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertKit(kit: ItemKitEntity): Long

    @Update
    suspend fun updateKit(kit: ItemKitEntity)

    @Query("UPDATE ospos_item_kits SET deleted = 1 WHERE item_kit_id = :kitId")
    suspend fun softDeleteKit(kitId: Long)

    @Query("SELECT * FROM ospos_item_kits WHERE deleted = 0 ORDER BY name ASC")
    fun observeKits(): Flow<List<ItemKitEntity>>

    @Query("SELECT * FROM ospos_item_kits WHERE item_kit_id = :kitId LIMIT 1")
    suspend fun getKitById(kitId: Long): ItemKitEntity?

    @Query("SELECT * FROM ospos_item_kits WHERE item_kit_number = :code AND deleted = 0 LIMIT 1")
    suspend fun getKitByNumber(code: String): ItemKitEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertKitItems(items: List<ItemKitItemEntity>)

    @Query("DELETE FROM ospos_item_kit_items WHERE item_kit_id = :kitId")
    suspend fun deleteKitItems(kitId: Long)

    @Query(
        """
        SELECT ki.*,
               i.item_id AS i_item_id,
               i.name AS i_name,
               i.category AS i_category,
               i.supplier_id AS i_supplier_id,
               i.item_number AS i_item_number,
               i.description AS i_description,
               i.cost_price AS i_cost_price,
               i.unit_price AS i_unit_price,
               i.reorder_level AS i_reorder_level,
               i.receiving_quantity AS i_receiving_quantity,
               i.deleted AS i_deleted,
               i.tax_category_id AS i_tax_category_id,
               i.kitchen_station AS i_kitchen_station,
               i.item_kind AS i_item_kind,
               i.unit_of_measure AS i_unit_of_measure
        FROM ospos_item_kit_items ki
        INNER JOIN ospos_items i ON ki.item_id = i.item_id
        WHERE ki.item_kit_id = :kitId
        ORDER BY ki.kit_sequence ASC
        """
    )
    suspend fun getKitComponents(kitId: Long): List<KitComponentDetail>

    @Query("SELECT * FROM ospos_item_kit_items")
    fun observeAllKitItems(): Flow<List<ItemKitItemEntity>>
}

// ==================== 2. ATTRIBUTE DAO ====================

data class ItemAttributeView(
    val definitionId: Long,
    val definitionName: String,
    val definitionType: String,
    val definitionUnit: String,
    val attributeId: Long,
    val attributeValue: String
)

@Dao
interface AttributeDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDefinition(def: AttributeDefinitionEntity): Long

    @Update
    suspend fun updateDefinition(def: AttributeDefinitionEntity)

    @Query("UPDATE ospos_attribute_definitions SET deleted = 1 WHERE definition_id = :definitionId")
    suspend fun softDeleteDefinition(definitionId: Long)

    @Query("SELECT * FROM ospos_attribute_definitions WHERE deleted = 0 ORDER BY definition_name ASC")
    fun observeDefinitions(): Flow<List<AttributeDefinitionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertValue(value: AttributeValueEntity): Long

    @Query("SELECT * FROM ospos_attribute_values WHERE definition_id = :definitionId ORDER BY attribute_value ASC")
    suspend fun getValuesForDefinition(definitionId: Long): List<AttributeValueEntity>

    @Query("SELECT * FROM ospos_attribute_values WHERE definition_id = :definitionId AND attribute_value = :value LIMIT 1")
    suspend fun findValue(definitionId: Long, value: String): AttributeValueEntity?

    @Query("SELECT * FROM ospos_attribute_values ORDER BY attribute_value ASC")
    fun observeAllValues(): Flow<List<AttributeValueEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLink(link: AttributeLinkEntity): Long

    @Query("DELETE FROM ospos_attribute_links WHERE item_id = :itemId")
    suspend fun deleteLinksForItem(itemId: Long)

    @Query(
        """
        SELECT d.definition_id AS definitionId,
               d.definition_name AS definitionName,
               d.definition_type AS definitionType,
               d.definition_unit AS definitionUnit,
               v.attribute_id AS attributeId,
               v.attribute_value AS attributeValue
        FROM ospos_attribute_links l
        INNER JOIN ospos_attribute_definitions d ON l.definition_id = d.definition_id
        INNER JOIN ospos_attribute_values v ON l.attribute_id = v.attribute_id
        WHERE l.item_id = :itemId AND d.deleted = 0
        ORDER BY d.definition_name ASC
        """
    )
    suspend fun getAttributesForItem(itemId: Long): List<ItemAttributeView>

    @Query(
        """
        SELECT l.item_id
        FROM ospos_attribute_links l
        INNER JOIN ospos_attribute_values v ON l.attribute_id = v.attribute_id
        WHERE l.item_id IS NOT NULL AND l.definition_id = :definitionId AND v.attribute_value = :value
        """
    )
    suspend fun getItemIdsByAttribute(definitionId: Long, value: String): List<Long>
}

// ==================== 3. MULTI-TIER TAX DAO ====================

data class ResolvedTaxRateRow(
    val taxRateId: Long,
    val jurisdictionName: String,
    val taxGroup: String,
    val taxRate: Double,
    val cascadeSequence: Int,
    val taxGroupSequence: Int,
    val taxRoundingCode: Int
)

@Dao
interface TaxDao {
    // Categories
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCategory(entity: TaxCategoryEntity): Long

    @Query("UPDATE ospos_tax_categories SET deleted = 1 WHERE tax_category_id = :id")
    suspend fun softDeleteCategory(id: Long)

    @Query("SELECT * FROM ospos_tax_categories WHERE deleted = 0 ORDER BY tax_group_sequence ASC, tax_category ASC")
    fun observeCategories(): Flow<List<TaxCategoryEntity>>

    @Query("SELECT COUNT(*) FROM ospos_tax_categories WHERE deleted = 0")
    suspend fun countCategories(): Int

    // Jurisdictions
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertJurisdiction(entity: TaxJurisdictionEntity): Long

    @Query("UPDATE ospos_tax_jurisdictions SET deleted = 1 WHERE jurisdiction_id = :id")
    suspend fun softDeleteJurisdiction(id: Long)

    @Query("SELECT * FROM ospos_tax_jurisdictions WHERE deleted = 0 ORDER BY tax_group_sequence ASC, cascade_sequence ASC")
    fun observeJurisdictions(): Flow<List<TaxJurisdictionEntity>>

    // Tax Codes
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTaxCode(entity: TaxCodeEntity): Long

    @Query("UPDATE ospos_tax_codes SET deleted = 1 WHERE tax_code_id = :id")
    suspend fun softDeleteTaxCode(id: Long)

    @Query("SELECT * FROM ospos_tax_codes WHERE deleted = 0 ORDER BY tax_code ASC")
    fun observeTaxCodes(): Flow<List<TaxCodeEntity>>

    @Query("SELECT * FROM ospos_tax_codes WHERE deleted = 0 ORDER BY tax_code_id ASC LIMIT 1")
    suspend fun getDefaultTaxCode(): TaxCodeEntity?

    // Tax Rates
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTaxRate(entity: TaxRateEntity): Long

    @Query("DELETE FROM ospos_tax_rates WHERE tax_rate_id = :id")
    suspend fun deleteTaxRate(id: Long)

    @Query("SELECT * FROM ospos_tax_rates ORDER BY tax_rate_id ASC")
    fun observeTaxRates(): Flow<List<TaxRateEntity>>

    @Query(
        """
        SELECT r.tax_rate_id AS taxRateId,
               j.jurisdiction_name AS jurisdictionName,
               j.tax_group AS taxGroup,
               r.tax_rate AS taxRate,
               j.cascade_sequence AS cascadeSequence,
               j.tax_group_sequence AS taxGroupSequence,
               r.tax_rounding_code AS taxRoundingCode
        FROM ospos_tax_rates r
        INNER JOIN ospos_tax_jurisdictions j ON r.rate_jurisdiction_id = j.jurisdiction_id
        WHERE r.rate_tax_code_id = :taxCodeId
          AND r.rate_tax_category_id = :taxCategoryId
          AND j.deleted = 0
        ORDER BY j.tax_group_sequence ASC, j.cascade_sequence ASC
        """
    )
    suspend fun resolveTaxRates(taxCodeId: Long, taxCategoryId: Long): List<ResolvedTaxRateRow>
}

// ==================== 4. GIFTCARD DAO ====================

@Dao
interface GiftcardDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGiftcard(entity: GiftcardEntity): Long

    @Update
    suspend fun updateGiftcard(entity: GiftcardEntity)

    @Query("UPDATE ospos_giftcards SET deleted = 1 WHERE giftcard_id = :giftcardId")
    suspend fun softDeleteGiftcard(giftcardId: Long)

    @Query("SELECT * FROM ospos_giftcards WHERE deleted = 0 ORDER BY record_time DESC")
    fun observeGiftcards(): Flow<List<GiftcardEntity>>

    @Query("SELECT * FROM ospos_giftcards WHERE giftcard_number = :number AND deleted = 0 LIMIT 1")
    suspend fun getByNumber(number: String): GiftcardEntity?

    @Query("SELECT * FROM ospos_giftcards WHERE giftcard_id = :id LIMIT 1")
    suspend fun getById(id: Long): GiftcardEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTransaction(tx: GiftcardTransactionEntity): Long

    @Query("SELECT * FROM ospos_giftcard_transactions WHERE giftcard_id = :giftcardId ORDER BY trans_time DESC")
    fun observeTransactions(giftcardId: Long): Flow<List<GiftcardTransactionEntity>>
}

// ==================== 5. REWARDS DAO ====================

@Dao
interface RewardsDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPackage(pkg: CustomerPackageEntity): Long

    @Update
    suspend fun updatePackage(pkg: CustomerPackageEntity)

    @Query("UPDATE ospos_customers_packages SET deleted = 1 WHERE package_id = :packageId")
    suspend fun softDeletePackage(packageId: Long)

    @Query("SELECT * FROM ospos_customers_packages WHERE deleted = 0 ORDER BY points_percent ASC")
    fun observePackages(): Flow<List<CustomerPackageEntity>>

    @Query("SELECT * FROM ospos_customers_packages WHERE package_id = :packageId LIMIT 1")
    suspend fun getPackageById(packageId: Long): CustomerPackageEntity?

    @Query("SELECT COUNT(*) FROM ospos_customers_packages WHERE deleted = 0")
    suspend fun countPackages(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPointsLog(entry: CustomerPointsEntity): Long

    @Query("SELECT * FROM ospos_customers_points WHERE person_id = :personId ORDER BY record_time DESC")
    fun observePointsHistory(personId: Long): Flow<List<CustomerPointsEntity>>

    @Query("UPDATE ospos_customers SET points = :newPoints WHERE person_id = :personId")
    suspend fun updateCustomerPoints(personId: Long, newPoints: Double)
}

// ==================== 6. DINNER TABLE DAO ====================

@Dao
interface DinnerTableDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTable(table: DinnerTableEntity): Long

    @Update
    suspend fun updateTable(table: DinnerTableEntity)

    @Query("UPDATE ospos_dinner_tables SET deleted = 1 WHERE dinner_table_id = :tableId")
    suspend fun softDeleteTable(tableId: Long)

    @Query("UPDATE ospos_dinner_tables SET status = :status WHERE dinner_table_id = :tableId")
    suspend fun updateStatus(tableId: Long, status: Int)

    @Query("UPDATE ospos_dinner_tables SET pos_x = :posX, pos_y = :posY WHERE dinner_table_id = :tableId")
    suspend fun updatePosition(tableId: Long, posX: Float, posY: Float)

    @Query(
        "UPDATE ospos_dinner_tables SET name = :name, area_name = :areaName, shape = :shape, seats = :seats " +
            "WHERE dinner_table_id = :tableId"
    )
    suspend fun updateMetadata(
        tableId: Long,
        name: String,
        areaName: String,
        shape: String,
        seats: Int
    )

    @Query("SELECT * FROM ospos_dinner_tables WHERE deleted = 0 ORDER BY dinner_table_id ASC")
    fun observeTables(): Flow<List<DinnerTableEntity>>

    @Query("SELECT * FROM ospos_dinner_tables WHERE dinner_table_id = :tableId LIMIT 1")
    suspend fun getTableById(tableId: Long): DinnerTableEntity?

    @Query("SELECT COUNT(*) FROM ospos_dinner_tables WHERE deleted = 0")
    suspend fun countTables(): Int
}

// ==================== 7. SYNC QUEUE DAO ====================

@Dao
interface SyncDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun enqueue(item: SyncQueueEntity): Long

    @Query("SELECT * FROM ospos_sync_queue ORDER BY created_at DESC LIMIT 200")
    fun observeQueue(): Flow<List<SyncQueueEntity>>

    @Query("SELECT * FROM ospos_sync_queue WHERE status IN (0, 2) ORDER BY created_at ASC")
    suspend fun getPendingOrFailed(): List<SyncQueueEntity>

    @Query("SELECT COUNT(*) FROM ospos_sync_queue WHERE status = 0")
    fun observePendingCount(): Flow<Int>

    @Query(
        """
        UPDATE ospos_sync_queue
        SET status = :status, retry_count = :retryCount, last_error = :lastError, updated_at = :updatedAt
        WHERE queue_id = :queueId
        """
    )
    suspend fun updateStatus(
        queueId: Long,
        status: Int,
        retryCount: Int,
        lastError: String?,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("UPDATE ospos_sync_queue SET status = 0, last_error = NULL, updated_at = :now WHERE status = 2")
    suspend fun retryAllFailed(now: Long = System.currentTimeMillis())

    @Query("DELETE FROM ospos_sync_queue WHERE status = 1")
    suspend fun clearSynced()

    @Query("UPDATE ospos_sales SET sync_status = :syncStatus, remote_id = :remoteId WHERE sale_id = :saleId")
    suspend fun markSaleSynced(saleId: Long, syncStatus: Int, remoteId: String?)
}
