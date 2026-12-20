package org.opensourcepos.android.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import org.opensourcepos.android.data.local.dao.AttributeDao
import org.opensourcepos.android.data.local.dao.CatalogDao
import org.opensourcepos.android.data.local.dao.CoreDao
import org.opensourcepos.android.data.local.dao.DinnerTableDao
import org.opensourcepos.android.data.local.dao.FinanceDao
import org.opensourcepos.android.data.local.dao.GiftcardDao
import org.opensourcepos.android.data.local.dao.ItemKitDao
import org.opensourcepos.android.data.local.dao.ReceivingDao
import org.opensourcepos.android.data.local.dao.ReportDao
import org.opensourcepos.android.data.local.dao.RewardsDao
import org.opensourcepos.android.data.local.dao.SalesDao
import org.opensourcepos.android.data.local.dao.SyncDao
import org.opensourcepos.android.data.local.dao.TaxDao
import org.opensourcepos.android.data.local.entity.AppConfigEntity
import org.opensourcepos.android.data.local.entity.AttributeDefinitionEntity
import org.opensourcepos.android.data.local.entity.AttributeLinkEntity
import org.opensourcepos.android.data.local.entity.AttributeValueEntity
import org.opensourcepos.android.data.local.entity.CashupEntity
import org.opensourcepos.android.data.local.entity.CustomerEntity
import org.opensourcepos.android.data.local.entity.CustomerPackageEntity
import org.opensourcepos.android.data.local.entity.CustomerPointsEntity
import org.opensourcepos.android.data.local.entity.DinnerTableEntity
import org.opensourcepos.android.data.local.entity.EmployeeEntity
import org.opensourcepos.android.data.local.entity.ExpenseCategoryEntity
import org.opensourcepos.android.data.local.entity.ExpenseEntity
import org.opensourcepos.android.data.local.entity.GiftcardEntity
import org.opensourcepos.android.data.local.entity.GiftcardTransactionEntity
import org.opensourcepos.android.data.local.entity.GrantEntity
import org.opensourcepos.android.data.local.entity.InventoryEntity
import org.opensourcepos.android.data.local.entity.ItemEntity
import org.opensourcepos.android.data.local.entity.ItemKitEntity
import org.opensourcepos.android.data.local.entity.ItemKitItemEntity
import org.opensourcepos.android.data.local.entity.ItemQuantityEntity
import org.opensourcepos.android.data.local.entity.ItemTaxEntity
import org.opensourcepos.android.data.local.entity.PermissionEntity
import org.opensourcepos.android.data.local.entity.PersonEntity
import org.opensourcepos.android.data.local.entity.ReceivingEntity
import org.opensourcepos.android.data.local.entity.ReceivingItemEntity
import org.opensourcepos.android.data.local.entity.SaleEntity
import org.opensourcepos.android.data.local.entity.SaleItemEntity
import org.opensourcepos.android.data.local.entity.SaleItemTaxEntity
import org.opensourcepos.android.data.local.entity.SalePaymentEntity
import org.opensourcepos.android.data.local.entity.StockLocationEntity
import org.opensourcepos.android.data.local.entity.SupplierEntity
import org.opensourcepos.android.data.local.dao.DeliveryChannelDao
import org.opensourcepos.android.data.local.dao.KotDao
import org.opensourcepos.android.data.local.dao.ModifierDao
import org.opensourcepos.android.data.local.dao.OjolOrderDao
import org.opensourcepos.android.data.local.dao.PromoDao
import org.opensourcepos.android.data.local.dao.ReceivableDao
import org.opensourcepos.android.data.local.dao.RecipeDao
import org.opensourcepos.android.data.local.dao.ReservationDao
import org.opensourcepos.android.data.local.dao.SecurityAuditDao
import org.opensourcepos.android.data.local.dao.SelfOrderDao
import org.opensourcepos.android.data.local.dao.StaffShiftDao
import org.opensourcepos.android.data.local.dao.StockOpnameDao
import org.opensourcepos.android.data.local.dao.StockTransferDao
import org.opensourcepos.android.data.local.dao.WaitingListDao
import org.opensourcepos.android.data.local.entity.DeliveryChannelConfigEntity
import org.opensourcepos.android.data.local.entity.ItemModifierGroupEntity
import org.opensourcepos.android.data.local.entity.ItemRecipeEntity
import org.opensourcepos.android.data.local.entity.KotItemEntity
import org.opensourcepos.android.data.local.entity.KotTicketEntity
import org.opensourcepos.android.data.local.entity.ModifierGroupEntity
import org.opensourcepos.android.data.local.entity.ModifierOptionEntity
import org.opensourcepos.android.data.local.entity.OjolOrderEntity
import org.opensourcepos.android.data.local.entity.OjolOrderItemEntity
import org.opensourcepos.android.data.local.entity.OneTimePinEntity
import org.opensourcepos.android.data.local.entity.PromoRuleEntity
import org.opensourcepos.android.data.local.entity.ReceivableEntity
import org.opensourcepos.android.data.local.entity.ReceivablePaymentEntity
import org.opensourcepos.android.data.local.entity.SecurityAuditLogEntity
import org.opensourcepos.android.data.local.entity.SelfOrderEntity
import org.opensourcepos.android.data.local.entity.SelfOrderItemEntity
import org.opensourcepos.android.data.local.entity.StaffShiftEntity
import org.opensourcepos.android.data.local.entity.StockOpnameEntity
import org.opensourcepos.android.data.local.entity.StockOpnameItemEntity
import org.opensourcepos.android.data.local.entity.StockTransferEntity
import org.opensourcepos.android.data.local.entity.StockTransferItemEntity
import org.opensourcepos.android.data.local.entity.SyncQueueEntity
import org.opensourcepos.android.data.local.entity.TableReservationEntity
import org.opensourcepos.android.data.local.entity.TaxCategoryEntity
import org.opensourcepos.android.data.local.entity.TaxCodeEntity
import org.opensourcepos.android.data.local.entity.TaxJurisdictionEntity
import org.opensourcepos.android.data.local.entity.TaxRateEntity
import org.opensourcepos.android.data.local.entity.WaitingListEntity

@Database(
    entities = [
        PersonEntity::class,
        EmployeeEntity::class,
        PermissionEntity::class,
        GrantEntity::class,
        AppConfigEntity::class,
        StockLocationEntity::class,
        CustomerEntity::class,
        SupplierEntity::class,
        ItemEntity::class,
        ItemTaxEntity::class,
        ItemQuantityEntity::class,
        InventoryEntity::class,
        SaleEntity::class,
        SaleItemEntity::class,
        SaleItemTaxEntity::class,
        SalePaymentEntity::class,
        ReceivingEntity::class,
        ReceivingItemEntity::class,
        ExpenseCategoryEntity::class,
        ExpenseEntity::class,
        CashupEntity::class,
        // Phase 2 entities
        ItemKitEntity::class,
        ItemKitItemEntity::class,
        AttributeDefinitionEntity::class,
        AttributeValueEntity::class,
        AttributeLinkEntity::class,
        TaxCategoryEntity::class,
        TaxJurisdictionEntity::class,
        TaxCodeEntity::class,
        TaxRateEntity::class,
        GiftcardEntity::class,
        GiftcardTransactionEntity::class,
        CustomerPackageEntity::class,
        CustomerPointsEntity::class,
        DinnerTableEntity::class,
        SyncQueueEntity::class,
        // Phase 3 entities
        StockTransferEntity::class,
        StockTransferItemEntity::class,
        StockOpnameEntity::class,
        StockOpnameItemEntity::class,
        ReceivableEntity::class,
        ReceivablePaymentEntity::class,
        KotTicketEntity::class,
        KotItemEntity::class,
        // Culinary F&B entities (v4)
        ModifierGroupEntity::class,
        ModifierOptionEntity::class,
        ItemModifierGroupEntity::class,
        ItemRecipeEntity::class,
        DeliveryChannelConfigEntity::class,
        // Ojol API entities (v5)
        OjolOrderEntity::class,
        OjolOrderItemEntity::class,
        // Enterprise Culinary v5.0 entities (v8)
        SelfOrderEntity::class,
        SelfOrderItemEntity::class,
        WaitingListEntity::class,
        TableReservationEntity::class,
        PromoRuleEntity::class,
        StaffShiftEntity::class,
        OneTimePinEntity::class,
        SecurityAuditLogEntity::class
    ],
    version = 8,
    exportSchema = false
)
abstract class OsposDatabase : RoomDatabase() {
    abstract fun coreDao(): CoreDao
    abstract fun catalogDao(): CatalogDao
    abstract fun salesDao(): SalesDao
    abstract fun receivingDao(): ReceivingDao
    abstract fun financeDao(): FinanceDao
    abstract fun reportDao(): ReportDao

    // Phase 2 DAOs
    abstract fun itemKitDao(): ItemKitDao
    abstract fun attributeDao(): AttributeDao
    abstract fun taxDao(): TaxDao
    abstract fun giftcardDao(): GiftcardDao
    abstract fun rewardsDao(): RewardsDao
    abstract fun dinnerTableDao(): DinnerTableDao
    abstract fun syncDao(): SyncDao

    // Phase 3 DAOs
    abstract fun stockTransferDao(): StockTransferDao
    abstract fun stockOpnameDao(): StockOpnameDao
    abstract fun receivableDao(): ReceivableDao
    abstract fun kotDao(): KotDao

    // Culinary F&B DAOs (v4)
    abstract fun modifierDao(): ModifierDao
    abstract fun recipeDao(): RecipeDao
    abstract fun deliveryChannelDao(): DeliveryChannelDao

    // Ojol API DAOs (v5)
    abstract fun ojolOrderDao(): OjolOrderDao

    // Enterprise Culinary v5.0 DAOs (v8)
    abstract fun selfOrderDao(): SelfOrderDao
    abstract fun waitingListDao(): WaitingListDao
    abstract fun reservationDao(): ReservationDao
    abstract fun promoDao(): PromoDao
    abstract fun staffShiftDao(): StaffShiftDao
    abstract fun securityAuditDao(): SecurityAuditDao

    companion object {
        @Volatile
        private var INSTANCE: OsposDatabase? = null

        fun getInstance(context: Context): OsposDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    OsposDatabase::class.java,
                    "ospos.db"
                )
                    .addMigrations(
                        OsposMigrations.MIGRATION_1_2,
                        OsposMigrations.MIGRATION_2_3,
                        OsposMigrations.MIGRATION_3_4,
                        OsposMigrations.MIGRATION_4_5,
                        OsposMigrations.MIGRATION_5_6,
                        OsposMigrations.MIGRATION_6_7,
                        OsposMigrations.MIGRATION_7_8
                    )
                    .build()
                    .also { INSTANCE = it }
            }

        fun resetInstance() {
            synchronized(this) {
                INSTANCE?.close()
                INSTANCE = null
            }
        }
    }
}
