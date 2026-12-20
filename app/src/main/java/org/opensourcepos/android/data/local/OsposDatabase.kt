package org.opensourcepos.android.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import org.opensourcepos.android.data.local.dao.CatalogDao
import org.opensourcepos.android.data.local.dao.CoreDao
import org.opensourcepos.android.data.local.dao.FinanceDao
import org.opensourcepos.android.data.local.dao.ReceivingDao
import org.opensourcepos.android.data.local.dao.ReportDao
import org.opensourcepos.android.data.local.dao.SalesDao
import org.opensourcepos.android.data.local.entity.AppConfigEntity
import org.opensourcepos.android.data.local.entity.CashupEntity
import org.opensourcepos.android.data.local.entity.CustomerEntity
import org.opensourcepos.android.data.local.entity.EmployeeEntity
import org.opensourcepos.android.data.local.entity.ExpenseCategoryEntity
import org.opensourcepos.android.data.local.entity.ExpenseEntity
import org.opensourcepos.android.data.local.entity.GrantEntity
import org.opensourcepos.android.data.local.entity.InventoryEntity
import org.opensourcepos.android.data.local.entity.ItemEntity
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
        CashupEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class OsposDatabase : RoomDatabase() {
    abstract fun coreDao(): CoreDao
    abstract fun catalogDao(): CatalogDao
    abstract fun salesDao(): SalesDao
    abstract fun receivingDao(): ReceivingDao
    abstract fun financeDao(): FinanceDao
    abstract fun reportDao(): ReportDao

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
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
    }
}
