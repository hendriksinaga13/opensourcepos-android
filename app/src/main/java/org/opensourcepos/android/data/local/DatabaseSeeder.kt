package org.opensourcepos.android.data.local

import androidx.room.withTransaction
import org.opensourcepos.android.data.local.entity.AppConfigEntity
import org.opensourcepos.android.data.local.entity.EmployeeEntity
import org.opensourcepos.android.data.local.entity.ExpenseCategoryEntity
import org.opensourcepos.android.data.local.entity.GrantEntity
import org.opensourcepos.android.data.local.entity.InventoryEntity
import org.opensourcepos.android.data.local.entity.ItemEntity
import org.opensourcepos.android.data.local.entity.ItemQuantityEntity
import org.opensourcepos.android.data.local.entity.ItemTaxEntity
import org.opensourcepos.android.data.local.entity.PermissionEntity
import org.opensourcepos.android.data.local.entity.PersonEntity
import org.opensourcepos.android.data.local.entity.StockLocationEntity
import org.opensourcepos.android.domain.model.OsposPermission
import org.opensourcepos.android.domain.security.PasswordHasher

object ConfigKeys {
    const val COMPANY = "company"
    const val ADDRESS = "address"
    const val PHONE = "phone"
    const val CURRENCY_SYMBOL = "currency_symbol"
    const val TAX_INCLUDED = "tax_included"
    const val DEFAULT_TAX_NAME = "default_tax_1_name"
    const val DEFAULT_TAX_RATE = "default_tax_1_rate"
    const val RECEIPT_HEADER = "receipt_header"
    const val RECEIPT_FOOTER = "return_policy"
    const val INVOICE_PREFIX = "invoice_prefix"
}

class DatabaseSeeder(private val db: OsposDatabase) {

    suspend fun seedIfNeeded() {
        db.withTransaction {
            val coreDao = db.coreDao()
            val financeDao = db.financeDao()
            val catalogDao = db.catalogDao()

            // Always ensure permissions exist
            coreDao.insertPermissions(
                OsposPermission.entries.map { PermissionEntity(it.id, it.moduleId) }
            )

            // Seed default stock location
            val locations = coreDao.getStockLocations()
            val defaultLocationId = if (locations.isEmpty()) {
                coreDao.insertStockLocation(StockLocationEntity(locationId = 1, locationName = "Gudang Utama"))
            } else {
                locations.first().locationId
            }

            // Seed default admin account (admin / pointofsale) matching OSPOS demo
            if (coreDao.countEmployees() == 0) {
                val adminPersonId = coreDao.insertPerson(
                    PersonEntity(
                        firstName = "Admin",
                        lastName = "OSPOS",
                        phoneNumber = "0812-0000-0000",
                        email = "admin@opensourcepos.local",
                        address1 = "Toko Utama"
                    )
                )
                coreDao.insertEmployee(
                    EmployeeEntity(
                        personId = adminPersonId,
                        username = "admin",
                        passwordHash = PasswordHasher.hash("pointofsale")
                    )
                )
                coreDao.insertGrants(
                    OsposPermission.entries.map { GrantEntity(it.id, adminPersonId) }
                )

                // Seed default store config
                coreDao.upsertConfig(
                    listOf(
                        AppConfigEntity(ConfigKeys.COMPANY, "OpenSourcePOS Store"),
                        AppConfigEntity(ConfigKeys.ADDRESS, "Jl. Merdeka No. 1, Jakarta"),
                        AppConfigEntity(ConfigKeys.PHONE, "021-555-0123"),
                        AppConfigEntity(ConfigKeys.CURRENCY_SYMBOL, "Rp"),
                        AppConfigEntity(ConfigKeys.TAX_INCLUDED, "false"),
                        AppConfigEntity(ConfigKeys.DEFAULT_TAX_NAME, "PPN"),
                        AppConfigEntity(ConfigKeys.DEFAULT_TAX_RATE, "11"),
                        AppConfigEntity(ConfigKeys.RECEIPT_HEADER, "Selamat Berbelanja"),
                        AppConfigEntity(ConfigKeys.RECEIPT_FOOTER, "Terima kasih telah berbelanja!"),
                        AppConfigEntity(ConfigKeys.INVOICE_PREFIX, "POS")
                    )
                )

                // Seed starter sample items so POS can be tried immediately
                val starterItems = listOf(
                    Triple(
                        ItemEntity(
                            name = "Kopi Arabika 250g",
                            category = "Minuman",
                            itemNumber = "8991001000011",
                            description = "Biji kopi sangrai medium",
                            costPrice = 45000.0,
                            unitPrice = 65000.0,
                            reorderLevel = 5.0
                        ),
                        25.0,
                        11.0
                    ),
                    Triple(
                        ItemEntity(
                            name = "Teh Hijau Celup 25s",
                            category = "Minuman",
                            itemNumber = "8991001000028",
                            description = "Teh hijau alami",
                            costPrice = 14000.0,
                            unitPrice = 22000.0,
                            reorderLevel = 10.0
                        ),
                        40.0,
                        11.0
                    ),
                    Triple(
                        ItemEntity(
                            name = "Roti Gandum Tawar",
                            category = "Makanan",
                            itemNumber = "8991001000035",
                            description = "Roti gandum segar",
                            costPrice = 15000.0,
                            unitPrice = 24000.0,
                            reorderLevel = 5.0
                        ),
                        15.0,
                        0.0
                    )
                )

                for ((item, initialQty, taxRate) in starterItems) {
                    val itemId = catalogDao.insertItem(item)
                    if (taxRate > 0.0) {
                        catalogDao.insertItemTaxes(
                            listOf(ItemTaxEntity(itemId = itemId, name = "PPN", percent = taxRate))
                        )
                    }
                    catalogDao.upsertItemQuantity(
                        ItemQuantityEntity(
                            itemId = itemId,
                            locationId = defaultLocationId,
                            quantity = initialQty
                        )
                    )
                    catalogDao.insertInventoryLog(
                        InventoryEntity(
                            transItems = itemId,
                            transUser = adminPersonId,
                            transComment = "Stok Awal",
                            transLocation = defaultLocationId,
                            transInventory = initialQty
                        )
                    )
                }
            }

            // Seed default expense categories
            if (financeDao.countExpenseCategories() == 0) {
                listOf(
                    ExpenseCategoryEntity(categoryName = "Operasional", categoryDescription = "Biaya operasional harian"),
                    ExpenseCategoryEntity(categoryName = "Listrik & Air", categoryDescription = "Tagihan utilitas toko"),
                    ExpenseCategoryEntity(categoryName = "Perlengkapan", categoryDescription = "Kertas struk, plastik, ATK"),
                    ExpenseCategoryEntity(categoryName = "Lain-lain", categoryDescription = "Pengeluaran lain-lain")
                ).forEach { financeDao.insertExpenseCategory(it) }
            }
        }
    }
}
