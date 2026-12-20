package org.opensourcepos.android.data.local

import androidx.room.withTransaction
import org.opensourcepos.android.data.local.entity.AppConfigEntity
import org.opensourcepos.android.data.local.entity.CustomerPackageEntity
import org.opensourcepos.android.data.local.entity.DinnerTableEntity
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
import org.opensourcepos.android.data.local.entity.TaxCategoryEntity
import org.opensourcepos.android.data.local.entity.TaxCodeEntity
import org.opensourcepos.android.data.local.entity.TaxJurisdictionEntity
import org.opensourcepos.android.data.local.entity.TaxRateEntity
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

    // Phase 2 config keys
    const val BT_PRINTER_NAME = "bt_printer_name"
    const val BT_PRINTER_ADDRESS = "bt_printer_address"
    const val BT_PAPER_WIDTH_MM = "bt_paper_width_mm"
    const val REWARDS_ENABLED = "customer_reward_enable"
    const val REWARD_POINT_VALUE = "reward_point_value"
    const val DINNER_TABLES_ENABLED = "dinner_table_enable"
    const val SYNC_ENABLED = "sync_enabled"
    const val SYNC_BASE_URL = "sync_base_url"
    const val SYNC_API_TOKEN = "sync_api_token"
    const val SYNC_LAST_SUCCESS = "sync_last_success"

    // Phase 3 multi-printer keys
    const val RECEIPT_PRINTER_TYPE = "receipt_printer_type"
    const val RECEIPT_NET_HOST = "receipt_net_host"
    const val RECEIPT_NET_PORT = "receipt_net_port"
    const val KITCHEN_PRINTER_TYPE = "kitchen_printer_type"
    const val KITCHEN_BT_NAME = "kitchen_bt_name"
    const val KITCHEN_BT_ADDRESS = "kitchen_bt_address"
    const val KITCHEN_NET_HOST = "kitchen_net_host"
    const val KITCHEN_NET_PORT = "kitchen_net_port"
    const val KITCHEN_PAPER_WIDTH_MM = "kitchen_paper_width_mm"

    // Culinary F&B keys (v4)
    const val SERVICE_CHARGE_ENABLED = "service_charge_enabled"
    const val SERVICE_CHARGE_PERCENT = "service_charge_percent"
    const val SERVICE_CHARGE_DINE_IN_ONLY = "service_charge_dine_in_only"
    const val PB1_CASCADE_SERVICE_CHARGE = "pb1_cascade_service_charge"

    // QRIS Dynamic keys (v4.4)
    const val QRIS_STATIC_PAYLOAD = "qris_static_payload"
    const val QRIS_MERCHANT_NAME = "qris_merchant_name"
    const val QRIS_GATEWAY_STATUS_URL = "qris_gateway_status_url"
    const val QRIS_GATEWAY_TOKEN = "qris_gateway_token"

    // Enterprise v5.0 keys (Self-Order + One-Time PIN Security)
    const val SELF_ORDER_PORT = "self_order_port"
    const val SELF_ORDER_CLOUD_URL = "self_order_cloud_url"
    const val SELF_ORDER_AUTO_APPROVE = "self_order_auto_approve"
    const val SECURITY_PIN_ENABLED = "security_pin_enabled"
    const val SECURITY_TOTP_SECRET = "security_totp_secret"
    const val SECURITY_REQUIRE_VOID = "security_require_void"
    const val SECURITY_REQUIRE_REFUND = "security_require_refund"
    const val SECURITY_REQUIRE_DISCOUNT = "security_require_discount"
    const val SECURITY_MAX_FREE_DISCOUNT_PCT = "security_max_free_discount_pct"
    const val SECURITY_REQUIRE_PRICE_EDIT = "security_require_price_edit"
    const val SECURITY_REQUIRE_DRAWER = "security_require_drawer"
}

class DatabaseSeeder(private val db: OsposDatabase) {

    suspend fun seedIfNeeded() {
        db.withTransaction {
            val coreDao = db.coreDao()
            val financeDao = db.financeDao()
            val catalogDao = db.catalogDao()
            val taxDao = db.taxDao()
            val rewardsDao = db.rewardsDao()
            val tableDao = db.dinnerTableDao()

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
                        AppConfigEntity(ConfigKeys.INVOICE_PREFIX, "POS"),
                        AppConfigEntity(ConfigKeys.BT_PAPER_WIDTH_MM, "58"),
                        AppConfigEntity(ConfigKeys.REWARDS_ENABLED, "true"),
                        AppConfigEntity(ConfigKeys.REWARD_POINT_VALUE, "1000"),
                        AppConfigEntity(ConfigKeys.DINNER_TABLES_ENABLED, "true"),
                        AppConfigEntity(ConfigKeys.SYNC_ENABLED, "false")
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
            } else {
                // Ensure existing admin user receives any newly added Phase 2 permissions on upgrade
                coreDao.getEmployeeByUsername("admin")?.let { admin ->
                    coreDao.insertGrants(
                        OsposPermission.entries.map { GrantEntity(it.id, admin.personId) }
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

            // Seed default Phase 2 multi-tier tax starter data
            if (taxDao.countCategories() == 0) {
                val catId = taxDao.insertCategory(TaxCategoryEntity(taxCategory = "Standar", taxGroupSequence = 1))
                val jurId = taxDao.insertJurisdiction(
                    TaxJurisdictionEntity(
                        jurisdictionName = "Nasional",
                        taxGroup = "PPN",
                        taxType = 2,
                        reportingAuthority = "DJP",
                        taxGroupSequence = 1,
                        cascadeSequence = 0
                    )
                )
                val codeId = taxDao.insertTaxCode(
                    TaxCodeEntity(taxCode = "ID-STD", taxCodeName = "Indonesia Standar", city = "Jakarta", state = "DKI")
                )
                taxDao.insertTaxRate(
                    TaxRateEntity(
                        rateTaxCodeId = codeId,
                        rateTaxCategoryId = catId,
                        rateJurisdictionId = jurId,
                        taxRate = 11.0,
                        taxRoundingCode = 1
                    )
                )
            }

            // Seed default Phase 2 reward packages
            if (rewardsDao.countPackages() == 0) {
                rewardsDao.insertPackage(CustomerPackageEntity(packageName = "Reguler", pointsPercent = 1.0))
                rewardsDao.insertPackage(CustomerPackageEntity(packageName = "Silver", pointsPercent = 2.0))
                rewardsDao.insertPackage(CustomerPackageEntity(packageName = "Gold", pointsPercent = 5.0))
            }

            // Seed default Phase 2 & Floor Plan dinner tables
            if (tableDao.countTables() == 0) {
                val positions = org.opensourcepos.android.domain.calculator.TableFloorLayoutCalculator
                    .autoArrangePositions(4, columns = 2)
                for (i in 1..4) {
                    val (px, py) = positions[i - 1]
                    tableDao.insertTable(
                        DinnerTableEntity(
                            name = "Meja $i",
                            status = 0,
                            areaName = "Indoor",
                            shape = if (i % 2 == 0) "ROUND" else "SQUARE",
                            seats = 4,
                            posX = px,
                            posY = py
                        )
                    )
                }
                tableDao.insertTable(
                    DinnerTableEntity(
                        name = "Teras 1",
                        status = 0,
                        areaName = "Outdoor",
                        shape = "ROUND",
                        seats = 2,
                        posX = 0.05f,
                        posY = 0.05f
                    )
                )
                tableDao.insertTable(
                    DinnerTableEntity(
                        name = "VIP 1",
                        status = 0,
                        areaName = "VIP",
                        shape = "RECTANGLE",
                        seats = 8,
                        posX = 0.05f,
                        posY = 0.05f
                    )
                )
            }

            // Seed default Culinary F&B starter modifiers
            val modifierDao = db.modifierDao()
            if (modifierDao.countGroups() == 0) {
                val spicyId = modifierDao.insertGroup(
                    org.opensourcepos.android.data.local.entity.ModifierGroupEntity(
                        name = "Level Pedas",
                        selectionType = "SINGLE",
                        required = 0
                    )
                )
                listOf("Tidak Pedas", "Sedang", "Pedas", "Extra Pedas").forEachIndexed { idx, label ->
                    modifierDao.insertOption(
                        org.opensourcepos.android.data.local.entity.ModifierOptionEntity(
                            groupId = spicyId, name = label, priceDelta = 0.0, sortOrder = idx
                        )
                    )
                }

                val iceId = modifierDao.insertGroup(
                    org.opensourcepos.android.data.local.entity.ModifierGroupEntity(
                        name = "Suhu & Es",
                        selectionType = "SINGLE",
                        required = 0
                    )
                )
                listOf("Panas", "Es Normal", "Less Ice", "No Ice").forEachIndexed { idx, label ->
                    modifierDao.insertOption(
                        org.opensourcepos.android.data.local.entity.ModifierOptionEntity(
                            groupId = iceId, name = label, priceDelta = 0.0, sortOrder = idx
                        )
                    )
                }

                val toppingId = modifierDao.insertGroup(
                    org.opensourcepos.android.data.local.entity.ModifierGroupEntity(
                        name = "Topping Tambahan",
                        selectionType = "MULTIPLE",
                        required = 0
                    )
                )
                listOf(
                    "Extra Keju" to 5000.0,
                    "Extra Telur" to 4000.0,
                    "Extra Espresso Shot" to 6000.0
                ).forEachIndexed { idx, (label, delta) ->
                    modifierDao.insertOption(
                        org.opensourcepos.android.data.local.entity.ModifierOptionEntity(
                            groupId = toppingId, name = label, priceDelta = delta, sortOrder = idx
                        )
                    )
                }
            }

            // Seed default Culinary F&B delivery channels (Ojol Indonesia)
            val channelDao = db.deliveryChannelDao()
            if (channelDao.countChannels() == 0) {
                channelDao.upsertChannels(
                    listOf(
                        org.opensourcepos.android.data.local.entity.DeliveryChannelConfigEntity("GOFOOD", "GoFood", 20.0, 20.0, 1),
                        org.opensourcepos.android.data.local.entity.DeliveryChannelConfigEntity("GRABFOOD", "GrabFood", 20.0, 20.0, 1),
                        org.opensourcepos.android.data.local.entity.DeliveryChannelConfigEntity("SHOPEEFOOD", "ShopeeFood", 15.0, 15.0, 1),
                        org.opensourcepos.android.data.local.entity.DeliveryChannelConfigEntity("OWN_COURIER", "Kurir Toko", 0.0, 0.0, 1)
                    )
                )
            }

            // Seed starter v5 promos & initial TOTP secret
            val promoDao = db.promoDao()
            if (promoDao.countPromos() == 0) {
                promoDao.upsertPromo(
                    org.opensourcepos.android.data.local.entity.PromoRuleEntity(
                        name = "Happy Hour Sore (14:00-17:00)",
                        promoType = "HAPPY_HOUR",
                        discountPercent = 15.0,
                        startHour = 14,
                        endHour = 17,
                        targetCategory = "Minuman",
                        active = 0
                    )
                )
                promoDao.upsertPromo(
                    org.opensourcepos.android.data.local.entity.PromoRuleEntity(
                        name = "Voucher Hemat Rp10.000",
                        promoType = "VOUCHER_CODE",
                        voucherCode = "HEMAT10",
                        discountAmount = 10_000.0,
                        minSpend = 50_000.0,
                        active = 1
                    )
                )
            }
            if (coreDao.getConfigValue(ConfigKeys.SECURITY_TOTP_SECRET).isNullOrBlank()) {
                val secret = org.opensourcepos.android.domain.calculator.OneTimePinEngine.generateBase32Secret()
                coreDao.upsertConfig(listOf(AppConfigEntity(ConfigKeys.SECURITY_TOTP_SECRET, secret)))
            }
        }
    }
}
