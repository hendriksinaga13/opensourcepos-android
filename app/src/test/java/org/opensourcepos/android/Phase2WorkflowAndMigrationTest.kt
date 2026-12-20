package org.opensourcepos.android

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.opensourcepos.android.data.local.DatabaseSeeder
import org.opensourcepos.android.data.local.OsposDatabase
import org.opensourcepos.android.data.local.OsposMigrations
import org.opensourcepos.android.data.local.entity.ItemEntity
import org.opensourcepos.android.data.local.entity.ItemKitEntity
import org.opensourcepos.android.data.remote.OsposApiClient
import org.opensourcepos.android.data.remote.RemoteCustomerDto
import org.opensourcepos.android.data.remote.RemoteItemDto
import org.opensourcepos.android.data.repository.AttributeRepository
import org.opensourcepos.android.data.repository.CartLineDraft
import org.opensourcepos.android.data.repository.CatalogRepository
import org.opensourcepos.android.data.repository.ConfigRepository
import org.opensourcepos.android.data.repository.DinnerTableRepository
import org.opensourcepos.android.data.repository.GiftcardRepository
import org.opensourcepos.android.data.repository.ItemKitRepository
import org.opensourcepos.android.data.repository.KitComponentInput
import org.opensourcepos.android.data.repository.PaymentDraft
import org.opensourcepos.android.data.repository.RewardsRepository
import org.opensourcepos.android.data.repository.SalesRepository
import org.opensourcepos.android.data.repository.SyncRepository
import org.opensourcepos.android.data.repository.TaxRepository
import org.opensourcepos.android.domain.model.DinnerTableStatus
import org.opensourcepos.android.domain.model.KitPriceOption
import org.opensourcepos.android.domain.model.PaymentType
import org.opensourcepos.android.domain.model.SaleStatus
import org.opensourcepos.android.domain.model.SaleType
import org.opensourcepos.android.domain.model.SyncQueueStatus
import org.robolectric.RobolectricTestRunner
import java.io.IOException

private class FakeOsposApiClient(
    var failPush: Boolean = false,
    var itemsToPull: List<RemoteItemDto> = emptyList(),
    var customersToPull: List<RemoteCustomerDto> = emptyList()
) : OsposApiClient {
    val pushedPayloads = mutableListOf<String>()

    override suspend fun checkHealth(baseUrl: String, token: String): Result<String> = Result.success("OK")

    override suspend fun pushSale(baseUrl: String, token: String, payloadJson: String): Result<String> {
        if (failPush) return Result.failure(IOException("Server 503"))
        pushedPayloads += payloadJson
        return Result.success("SRV-SALE-${pushedPayloads.size}")
    }

    override suspend fun pullItems(baseUrl: String, token: String, updatedSince: Long): Result<List<RemoteItemDto>> =
        Result.success(itemsToPull)

    override suspend fun pullCustomers(baseUrl: String, token: String, updatedSince: Long): Result<List<RemoteCustomerDto>> =
        Result.success(customersToPull)
}

@RunWith(RobolectricTestRunner::class)
class Phase2WorkflowAndMigrationTest {

    private lateinit var context: Context
    private lateinit var db: OsposDatabase
    private lateinit var configRepo: ConfigRepository
    private lateinit var catalogRepo: CatalogRepository
    private lateinit var taxRepo: TaxRepository
    private lateinit var kitRepo: ItemKitRepository
    private lateinit var attrRepo: AttributeRepository
    private lateinit var giftcardRepo: GiftcardRepository
    private lateinit var rewardsRepo: RewardsRepository
    private lateinit var tableRepo: DinnerTableRepository
    private lateinit var fakeApi: FakeOsposApiClient
    private lateinit var syncRepo: SyncRepository
    private lateinit var salesRepo: SalesRepository

    @Before
    fun setup() = runTest {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, OsposDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        DatabaseSeeder(db).seedIfNeeded()
        configRepo = ConfigRepository(db)
        catalogRepo = CatalogRepository(db)
        taxRepo = TaxRepository(db)
        kitRepo = ItemKitRepository(db, taxRepo)
        attrRepo = AttributeRepository(db)
        giftcardRepo = GiftcardRepository(db)
        rewardsRepo = RewardsRepository(db)
        tableRepo = DinnerTableRepository(db)
        fakeApi = FakeOsposApiClient()
        syncRepo = SyncRepository(db, configRepo, fakeApi)
        salesRepo = SalesRepository(db, configRepo, giftcardRepo, rewardsRepo, tableRepo, syncRepo)
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun itemKitsExpandAndDeductComponentStockAtomically() = runTest {
        val items = catalogRepo.observeItemsWithStock(1L).first()
        val coffee = items.first { it.item.name.contains("Kopi") }
        val bread = items.first { it.item.name.contains("Roti") }
        val initialCoffeeQty = coffee.stockQuantity
        val initialBreadQty = bread.stockQuantity

        val kitId = kitRepo.saveKit(
            kit = ItemKitEntity(
                name = "Paket Sarapan",
                itemKitNumber = "KIT-001",
                priceOption = KitPriceOption.KIT_ONLY.code,
                unitPrice = 75_000.0
            ),
            components = listOf(
                KitComponentInput(coffee.item.itemId, 1.0),
                KitComponentInput(bread.item.itemId, 2.0)
            )
        )

        val cartLines = kitRepo.expandKitToCartLines(kitId, customerTaxCodeId = null)
        assertEquals(2, cartLines.size)

        salesRepo.saveSale(
            lines = cartLines,
            payments = listOf(PaymentDraft(PaymentType.CASH.code, 100_000.0)),
            employeeId = 1L,
            customerId = null,
            customerTaxable = false,
            locationId = 1L,
            saleStatus = SaleStatus.COMPLETED,
            saleType = SaleType.POS
        )

        val updated = catalogRepo.observeItemsWithStock(1L).first()
        assertEquals(initialCoffeeQty - 1.0, updated.first { it.item.itemId == coffee.item.itemId }.stockQuantity, 0.01)
        assertEquals(initialBreadQty - 2.0, updated.first { it.item.itemId == bread.item.itemId }.stockQuantity, 0.01)
    }

    @Test
    fun dynamicAttributesLinkAndQueryItems() = runTest {
        val itemId = catalogRepo.observeItemsWithStock(1L).first().first().item.itemId
        val sizeDefId = attrRepo.saveDefinition("Ukuran", "DROPDOWN", "", listOf("S", "M", "L"))
        attrRepo.saveItemAttributes(itemId, mapOf(sizeDefId to "M"))

        val attrs = attrRepo.getAttributesForItem(itemId)
        assertEquals(1, attrs.size)
        assertEquals("Ukuran", attrs[0].definitionName)
        assertEquals("M", attrs[0].attributeValue)

        val matchingIds = attrRepo.findItemIdsByAttribute(sizeDefId, "M")
        assertTrue(matchingIds.contains(itemId))
    }

    @Test
    fun multiTierTaxResolvesCascadingJurisdictions() = runTest {
        val catId = taxRepo.addCategory("F&B Resto", 1)
        val jur1 = taxRepo.addJurisdiction("Nasional", "PPN", 2, "DJP", groupSequence = 1, cascadeSequence = 0)
        val jur2 = taxRepo.addJurisdiction("Pemda", "PB1", 1, "Bapenda", groupSequence = 2, cascadeSequence = 1)
        val codeId = taxRepo.addTaxCode("ID-RESTO", "Restoran", "Jakarta", "DKI")
        taxRepo.addTaxRate(codeId, catId, jur1, 10.0)
        taxRepo.addTaxRate(codeId, catId, jur2, 5.0)

        val itemId = catalogRepo.saveItem(
            item = ItemEntity(
                name = "Nasi Goreng",
                category = "Makanan",
                costPrice = 20_000.0,
                unitPrice = 50_000.0,
                taxCategoryId = catId
            ),
            taxName = null,
            taxPercent = 0.0,
            initialOrAdjustedQty = 10.0,
            locationId = 1L,
            employeeId = 1L
        )

        val resolved = taxRepo.resolveTaxesForItem(itemId, catId, codeId)
        assertEquals(2, resolved.size)

        val saleId = salesRepo.saveSale(
            lines = listOf(CartLineDraft(itemId, "Nasi Goreng", 2.0, 50_000.0, 20_000.0, taxes = resolved)),
            payments = listOf(PaymentDraft(PaymentType.CASH.code, 120_000.0)),
            employeeId = 1L,
            customerId = null,
            customerTaxable = true,
            locationId = 1L,
            saleStatus = SaleStatus.COMPLETED,
            saleType = SaleType.POS
        )

        val receipt = salesRepo.buildReceiptData(saleId)
        assertNotNull(receipt)
        assertEquals(100_000.0, receipt!!.subtotal, 0.01)
        assertEquals(15_500.0, receipt.totalTax, 0.01)
        assertEquals(115_500.0, receipt.grandTotal, 0.01)
        assertEquals(2, receipt.taxBreakdown.size)
    }

    @Test
    fun giftcardPaymentDeductsRejectsInsufficientAndRefundsOnReturn() = runTest {
        giftcardRepo.createOrTopUpGiftcard("GC-100", 50_000.0)
        val itemId = catalogRepo.observeItemsWithStock(1L).first().first().item.itemId

        // 1. Reject insufficient balance
        val failed = runCatching {
            salesRepo.saveSale(
                lines = listOf(CartLineDraft(itemId, "Produk", 1.0, 60_000.0, 30_000.0)),
                payments = listOf(PaymentDraft(PaymentType.GIFTCARD.code, 60_000.0, giftcardNumber = "GC-100")),
                employeeId = 1L,
                customerId = null,
                customerTaxable = false,
                locationId = 1L,
                saleStatus = SaleStatus.COMPLETED,
                saleType = SaleType.POS
            )
        }
        assertTrue(failed.isFailure)
        assertEquals(50_000.0, giftcardRepo.findByNumber("GC-100")!!.value, 0.01)

        // 2. Valid purchase deducts Rp30.000 -> remaining Rp20.000
        salesRepo.saveSale(
            lines = listOf(CartLineDraft(itemId, "Produk", 1.0, 30_000.0, 15_000.0)),
            payments = listOf(PaymentDraft(PaymentType.GIFTCARD.code, 30_000.0, giftcardNumber = "GC-100")),
            employeeId = 1L,
            customerId = null,
            customerTaxable = false,
            locationId = 1L,
            saleStatus = SaleStatus.COMPLETED,
            saleType = SaleType.POS
        )
        assertEquals(20_000.0, giftcardRepo.findByNumber("GC-100")!!.value, 0.01)

        // 3. Return refunds Rp30.000 -> back to Rp50.000
        salesRepo.saveSale(
            lines = listOf(CartLineDraft(itemId, "Produk", 1.0, 30_000.0, 15_000.0)),
            payments = listOf(PaymentDraft(PaymentType.GIFTCARD.code, -30_000.0, giftcardNumber = "GC-100")),
            employeeId = 1L,
            customerId = null,
            customerTaxable = false,
            locationId = 1L,
            saleStatus = SaleStatus.COMPLETED,
            saleType = SaleType.RETURN
        )
        assertEquals(50_000.0, giftcardRepo.findByNumber("GC-100")!!.value, 0.01)
    }

    @Test
    fun customerRewardsEarnAndRedeemAndDinnerTableLifecycle() = runTest {
        val goldPkg = rewardsRepo.observePackages().first().first { it.packageName == "Gold" } // 5%
        val customerId = catalogRepo.saveCustomer(
            existingPersonId = null,
            firstName = "Siti",
            lastName = "Rahma",
            phone = "081111",
            email = "siti@test.local",
            address = "Bandung",
            companyName = "",
            accountNumber = null,
            taxable = false,
            discountPercent = 0.0,
            packageId = goldPkg.packageId
        )
        val table = tableRepo.observeTables().first().first()
        val itemId = catalogRepo.observeItemsWithStock(1L).first().first().item.itemId

        // 1. Suspend sale on table -> table becomes OCCUPIED
        val suspendedId = salesRepo.saveSale(
            lines = listOf(CartLineDraft(itemId, "Kopi", 2.0, 100_000.0, 50_000.0)),
            payments = emptyList(),
            employeeId = 1L,
            customerId = customerId,
            customerTaxable = false,
            locationId = 1L,
            saleStatus = SaleStatus.SUSPENDED,
            saleType = SaleType.POS,
            dinnerTableId = table.dinnerTableId
        )
        assertEquals(DinnerTableStatus.OCCUPIED.code, tableRepo.getTableById(table.dinnerTableId)!!.status)

        // 2. Complete suspended sale -> table becomes AVAILABLE, customer earns 5% of Rp200.000 / Rp1.000 = 10 points
        val saleId = salesRepo.saveSale(
            lines = listOf(CartLineDraft(itemId, "Kopi", 2.0, 100_000.0, 50_000.0)),
            payments = listOf(PaymentDraft(PaymentType.CASH.code, 200_000.0)),
            employeeId = 1L,
            customerId = customerId,
            customerTaxable = false,
            locationId = 1L,
            saleStatus = SaleStatus.COMPLETED,
            saleType = SaleType.POS,
            replacingSuspendedSaleId = suspendedId,
            dinnerTableId = table.dinnerTableId
        )
        assertEquals(DinnerTableStatus.AVAILABLE.code, tableRepo.getTableById(table.dinnerTableId)!!.status)
        val custAfterEarn = db.catalogDao().getCustomerById(customerId)!!.customer
        assertEquals(10.0, custAfterEarn.points, 0.01)

        // Verify receipt still has items (no REPLACE cascade delete bug!) and reward points info
        val receipt = salesRepo.buildReceiptData(saleId)!!
        assertEquals(1, receipt.items.size)
        assertEquals(table.name, receipt.dinnerTableName)
        assertEquals(10.0, receipt.rewardPointsEarned, 0.01)

        // 3. Redeem 4 points (Rp4.000) on a Rp20.000 sale -> earns 1 point (5% of 20k / 1k), net points = 10 - 4 + 1 = 7
        salesRepo.saveSale(
            lines = listOf(CartLineDraft(itemId, "Teh", 1.0, 20_000.0, 10_000.0)),
            payments = listOf(
                PaymentDraft(PaymentType.REWARD_POINTS.code, 4_000.0, rewardPointsUsed = 4.0),
                PaymentDraft(PaymentType.CASH.code, 16_000.0)
            ),
            employeeId = 1L,
            customerId = customerId,
            customerTaxable = false,
            locationId = 1L,
            saleStatus = SaleStatus.COMPLETED,
            saleType = SaleType.POS
        )
        val custAfterRedeem = db.catalogDao().getCustomerById(customerId)!!.customer
        assertEquals(7.0, custAfterRedeem.points, 0.01)
    }

    @Test
    fun syncOutboxPushesSalesHandlesRetryAndPullsMasterData() = runTest {
        configRepo.saveSyncConfig(enabled = true, baseUrl = "https://pos.example.test", apiToken = "tok-123")
        val itemId = catalogRepo.observeItemsWithStock(1L).first().first().item.itemId

        val saleId = salesRepo.saveSale(
            lines = listOf(CartLineDraft(itemId, "Kopi", 1.0, 50_000.0, 30_000.0)),
            payments = listOf(PaymentDraft(PaymentType.CASH.code, 50_000.0)),
            employeeId = 1L,
            customerId = null,
            customerTaxable = false,
            locationId = 1L,
            saleStatus = SaleStatus.COMPLETED,
            saleType = SaleType.POS
        )

        // Enqueued as PENDING
        val initialQueue = syncRepo.observeQueue().first()
        assertEquals(1, initialQueue.size)
        assertEquals(SyncQueueStatus.PENDING.code, initialQueue[0].status)

        // Simulate failure first
        fakeApi.failPush = true
        val failedSummary = syncRepo.syncNow()
        assertEquals(0, failedSummary.pushedCount)
        assertEquals(1, failedSummary.failedPushCount)
        assertEquals(SyncQueueStatus.FAILED.code, syncRepo.observeQueue().first()[0].status)

        // Now succeed and pull 1 remote item + 1 remote customer
        fakeApi.failPush = false
        fakeApi.itemsToPull = listOf(
            RemoteItemDto("Matcha Powder", "Minuman", "REMOTE-888", "Matcha", 30_000.0, 55_000.0, 5.0, 12.0)
        )
        fakeApi.customersToPull = listOf(
            RemoteCustomerDto("Andi", "Wijaya", "08999", "andi@test.local", "Surabaya", "", "ACC-9", true, 5.0, 20.0)
        )
        val okSummary = syncRepo.syncNow(defaultLocationId = 1L)
        assertEquals(1, okSummary.pushedCount)
        assertEquals(1, okSummary.pulledItems)
        assertEquals(1, okSummary.pulledCustomers)
        assertEquals(SyncQueueStatus.SYNCED.code, syncRepo.observeQueue().first()[0].status)
        assertEquals("SRV-SALE-1", db.salesDao().getSaleById(saleId)!!.remoteId)
        assertNotNull(catalogRepo.getItemByBarcode("REMOTE-888"))
    }

    @Test
    fun roomMigration1To2PreservesPhase1DataAndCreatesPhase2Tables() = runTest {
        val dbName = "migration_test_ospos.db"
        context.deleteDatabase(dbName)
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()

        // Create a raw v1 SQLite database mirroring Phase 1 tables
        val rawDb = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        rawDb.version = 1
        rawDb.execSQL("CREATE TABLE ospos_people (person_id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, first_name TEXT NOT NULL, last_name TEXT NOT NULL, phone_number TEXT NOT NULL, email TEXT NOT NULL, address_1 TEXT NOT NULL, city TEXT NOT NULL, comments TEXT NOT NULL)")
        rawDb.execSQL("CREATE TABLE ospos_employees (person_id INTEGER PRIMARY KEY NOT NULL, username TEXT NOT NULL, password_hash TEXT NOT NULL, deleted INTEGER NOT NULL, FOREIGN KEY(person_id) REFERENCES ospos_people(person_id) ON DELETE CASCADE)")
        rawDb.execSQL("CREATE UNIQUE INDEX index_ospos_employees_username ON ospos_employees (username)")
        rawDb.execSQL("CREATE TABLE ospos_permissions (permission_id TEXT PRIMARY KEY NOT NULL, module_id TEXT NOT NULL)")
        rawDb.execSQL("CREATE TABLE ospos_grants (permission_id TEXT NOT NULL, person_id INTEGER NOT NULL, PRIMARY KEY(permission_id, person_id), FOREIGN KEY(permission_id) REFERENCES ospos_permissions(permission_id) ON DELETE CASCADE, FOREIGN KEY(person_id) REFERENCES ospos_employees(person_id) ON DELETE CASCADE)")
        rawDb.execSQL("CREATE INDEX index_ospos_grants_person_id ON ospos_grants (person_id)")
        rawDb.execSQL("CREATE TABLE ospos_app_config (`key` TEXT PRIMARY KEY NOT NULL, `value` TEXT NOT NULL)")
        rawDb.execSQL("CREATE TABLE ospos_stock_locations (location_id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, location_name TEXT NOT NULL, deleted INTEGER NOT NULL)")
        rawDb.execSQL("CREATE TABLE ospos_customers (person_id INTEGER PRIMARY KEY NOT NULL, company_name TEXT NOT NULL, account_number TEXT, taxable INTEGER NOT NULL, discount_percent REAL NOT NULL, deleted INTEGER NOT NULL, FOREIGN KEY(person_id) REFERENCES ospos_people(person_id) ON DELETE CASCADE)")
        rawDb.execSQL("CREATE TABLE ospos_suppliers (person_id INTEGER PRIMARY KEY NOT NULL, company_name TEXT NOT NULL, agency_name TEXT NOT NULL, account_number TEXT, category INTEGER NOT NULL, deleted INTEGER NOT NULL, FOREIGN KEY(person_id) REFERENCES ospos_people(person_id) ON DELETE CASCADE)")
        rawDb.execSQL("CREATE TABLE ospos_items (item_id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, category TEXT NOT NULL, supplier_id INTEGER, item_number TEXT, description TEXT NOT NULL, cost_price REAL NOT NULL, unit_price REAL NOT NULL, reorder_level REAL NOT NULL, receiving_quantity REAL NOT NULL, deleted INTEGER NOT NULL)")
        rawDb.execSQL("CREATE INDEX index_ospos_items_item_number ON ospos_items (item_number)")
        rawDb.execSQL("CREATE INDEX index_ospos_items_category ON ospos_items (category)")
        rawDb.execSQL("CREATE INDEX index_ospos_items_supplier_id ON ospos_items (supplier_id)")
        rawDb.execSQL("CREATE TABLE ospos_items_taxes (item_id INTEGER NOT NULL, name TEXT NOT NULL, percent REAL NOT NULL, PRIMARY KEY(item_id, name, percent), FOREIGN KEY(item_id) REFERENCES ospos_items(item_id) ON DELETE CASCADE)")
        rawDb.execSQL("CREATE INDEX index_ospos_items_taxes_item_id ON ospos_items_taxes (item_id)")
        rawDb.execSQL("CREATE TABLE ospos_item_quantities (item_id INTEGER NOT NULL, location_id INTEGER NOT NULL, quantity REAL NOT NULL, PRIMARY KEY(item_id, location_id), FOREIGN KEY(item_id) REFERENCES ospos_items(item_id) ON DELETE CASCADE, FOREIGN KEY(location_id) REFERENCES ospos_stock_locations(location_id) ON DELETE CASCADE)")
        rawDb.execSQL("CREATE INDEX index_ospos_item_quantities_item_id ON ospos_item_quantities (item_id)")
        rawDb.execSQL("CREATE INDEX index_ospos_item_quantities_location_id ON ospos_item_quantities (location_id)")
        rawDb.execSQL("CREATE TABLE ospos_inventory (trans_id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, trans_items INTEGER NOT NULL, trans_user INTEGER NOT NULL, trans_date INTEGER NOT NULL, trans_comment TEXT NOT NULL, trans_location INTEGER NOT NULL, trans_inventory REAL NOT NULL)")
        rawDb.execSQL("CREATE INDEX index_ospos_inventory_trans_items ON ospos_inventory (trans_items)")
        rawDb.execSQL("CREATE INDEX index_ospos_inventory_trans_location ON ospos_inventory (trans_location)")
        rawDb.execSQL("CREATE INDEX index_ospos_inventory_trans_date ON ospos_inventory (trans_date)")
        rawDb.execSQL("CREATE TABLE ospos_sales (sale_id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, sale_time INTEGER NOT NULL, customer_id INTEGER, employee_id INTEGER NOT NULL, comment TEXT NOT NULL, invoice_number TEXT, sale_status INTEGER NOT NULL, sale_type INTEGER NOT NULL, subtotal REAL NOT NULL, total_discount REAL NOT NULL, total_tax REAL NOT NULL, grand_total REAL NOT NULL)")
        rawDb.execSQL("CREATE INDEX index_ospos_sales_sale_time ON ospos_sales (sale_time)")
        rawDb.execSQL("CREATE INDEX index_ospos_sales_customer_id ON ospos_sales (customer_id)")
        rawDb.execSQL("CREATE INDEX index_ospos_sales_employee_id ON ospos_sales (employee_id)")
        rawDb.execSQL("CREATE INDEX index_ospos_sales_sale_status ON ospos_sales (sale_status)")
        rawDb.execSQL("CREATE TABLE ospos_sales_items (sale_id INTEGER NOT NULL, item_id INTEGER NOT NULL, line INTEGER NOT NULL, item_name TEXT NOT NULL, description TEXT NOT NULL, quantity_purchased REAL NOT NULL, item_cost_price REAL NOT NULL, item_unit_price REAL NOT NULL, discount REAL NOT NULL, discount_type INTEGER NOT NULL, line_total REAL NOT NULL, item_location INTEGER NOT NULL, PRIMARY KEY(sale_id, item_id, line), FOREIGN KEY(sale_id) REFERENCES ospos_sales(sale_id) ON DELETE CASCADE)")
        rawDb.execSQL("CREATE INDEX index_ospos_sales_items_sale_id ON ospos_sales_items (sale_id)")
        rawDb.execSQL("CREATE INDEX index_ospos_sales_items_item_id ON ospos_sales_items (item_id)")
        rawDb.execSQL("CREATE TABLE ospos_sales_items_taxes (sale_id INTEGER NOT NULL, item_id INTEGER NOT NULL, line INTEGER NOT NULL, name TEXT NOT NULL, percent REAL NOT NULL, item_tax_amount REAL NOT NULL, PRIMARY KEY(sale_id, item_id, line, name, percent), FOREIGN KEY(sale_id) REFERENCES ospos_sales(sale_id) ON DELETE CASCADE)")
        rawDb.execSQL("CREATE INDEX index_ospos_sales_items_taxes_sale_id ON ospos_sales_items_taxes (sale_id)")
        rawDb.execSQL("CREATE TABLE ospos_sales_payments (payment_id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, sale_id INTEGER NOT NULL, payment_type TEXT NOT NULL, payment_amount REAL NOT NULL, payment_time INTEGER NOT NULL, FOREIGN KEY(sale_id) REFERENCES ospos_sales(sale_id) ON DELETE CASCADE)")
        rawDb.execSQL("CREATE INDEX index_ospos_sales_payments_sale_id ON ospos_sales_payments (sale_id)")
        rawDb.execSQL("CREATE TABLE ospos_receivings (receiving_id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, receiving_time INTEGER NOT NULL, supplier_id INTEGER, employee_id INTEGER NOT NULL, comment TEXT NOT NULL, payment_type TEXT NOT NULL, reference TEXT NOT NULL, mode TEXT NOT NULL, total_amount REAL NOT NULL)")
        rawDb.execSQL("CREATE INDEX index_ospos_receivings_receiving_time ON ospos_receivings (receiving_time)")
        rawDb.execSQL("CREATE INDEX index_ospos_receivings_supplier_id ON ospos_receivings (supplier_id)")
        rawDb.execSQL("CREATE TABLE ospos_receivings_items (receiving_id INTEGER NOT NULL, item_id INTEGER NOT NULL, line INTEGER NOT NULL, item_name TEXT NOT NULL, quantity_purchased REAL NOT NULL, item_cost_price REAL NOT NULL, item_unit_price REAL NOT NULL, discount_percent REAL NOT NULL, item_location INTEGER NOT NULL, receiving_quantity REAL NOT NULL, PRIMARY KEY(receiving_id, item_id, line), FOREIGN KEY(receiving_id) REFERENCES ospos_receivings(receiving_id) ON DELETE CASCADE)")
        rawDb.execSQL("CREATE INDEX index_ospos_receivings_items_receiving_id ON ospos_receivings_items (receiving_id)")
        rawDb.execSQL("CREATE INDEX index_ospos_receivings_items_item_id ON ospos_receivings_items (item_id)")
        rawDb.execSQL("CREATE TABLE ospos_expense_categories (expense_category_id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, category_name TEXT NOT NULL, category_description TEXT NOT NULL, deleted INTEGER NOT NULL)")
        rawDb.execSQL("CREATE UNIQUE INDEX index_ospos_expense_categories_category_name ON ospos_expense_categories (category_name)")
        rawDb.execSQL("CREATE TABLE ospos_expenses (expense_id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, date INTEGER NOT NULL, amount REAL NOT NULL, payment_type TEXT NOT NULL, expense_category_id INTEGER NOT NULL, supplier_id INTEGER, description TEXT NOT NULL, employee_id INTEGER NOT NULL, deleted INTEGER NOT NULL)")
        rawDb.execSQL("CREATE INDEX index_ospos_expenses_date ON ospos_expenses (date)")
        rawDb.execSQL("CREATE INDEX index_ospos_expenses_expense_category_id ON ospos_expenses (expense_category_id)")
        rawDb.execSQL("CREATE INDEX index_ospos_expenses_employee_id ON ospos_expenses (employee_id)")
        rawDb.execSQL("CREATE TABLE ospos_cash_up (cashup_id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, open_date INTEGER NOT NULL, close_date INTEGER, open_amount_cash REAL NOT NULL, transfer_amount_cash REAL NOT NULL, closed_amount_cash REAL NOT NULL, closed_amount_card REAL NOT NULL, closed_amount_check REAL NOT NULL, closed_amount_due REAL NOT NULL, closed_amount_total REAL NOT NULL, expected_amount_cash REAL NOT NULL, variance_cash REAL NOT NULL, description TEXT NOT NULL, open_employee_id INTEGER NOT NULL, close_employee_id INTEGER, deleted INTEGER NOT NULL)")
        rawDb.execSQL("CREATE INDEX index_ospos_cash_up_open_date ON ospos_cash_up (open_date)")

        // Insert a v1 item
        rawDb.execSQL("INSERT INTO ospos_items (item_id, name, category, item_number, description, cost_price, unit_price, reorder_level, receiving_quantity, deleted) VALUES (99, 'Legacy V1 Kopi', 'Minuman', 'V1-99', 'From v1', 10000.0, 20000.0, 2.0, 1.0, 0)")
        rawDb.close()

        // Open with Room v8 + MIGRATION_1_2 .. MIGRATION_7_8 (Room validates full schema!)
        val migratedDb = Room.databaseBuilder(context, OsposDatabase::class.java, dbName)
            .addMigrations(
                OsposMigrations.MIGRATION_1_2,
                OsposMigrations.MIGRATION_2_3,
                OsposMigrations.MIGRATION_3_4,
                OsposMigrations.MIGRATION_4_5,
                OsposMigrations.MIGRATION_5_6,
                OsposMigrations.MIGRATION_6_7,
                OsposMigrations.MIGRATION_7_8
            )
            .allowMainThreadQueries()
            .build()

        try {
            val legacyItem = migratedDb.catalogDao().getItemById(99L)
            assertNotNull(legacyItem)
            assertEquals("Legacy V1 Kopi", legacyItem!!.name)

            // Verify v7 product favorites & sort_order columns work on migrated v1 item
            migratedDb.catalogDao().updateFavorite(99L, 1)
            migratedDb.catalogDao().updateSortOrder(99L, 5)
            val updatedLegacy = migratedDb.catalogDao().getItemById(99L)!!
            assertEquals(1, updatedLegacy.isFavorite)
            assertEquals(5, updatedLegacy.sortOrder)

            // Verify v8 tables are writable after v7 -> v8 migration
            val promoId = migratedDb.promoDao().upsertPromo(
                org.opensourcepos.android.data.local.entity.PromoRuleEntity(
                    name = "Migrasi Promo",
                    promoType = "VOUCHER_CODE",
                    voucherCode = "MIG10",
                    discountAmount = 10_000.0
                )
            )
            assertTrue(promoId > 0L)

            // Verify Phase 2 & v6 Floor Plan table columns are writable after migration
            val tableId = migratedDb.dinnerTableDao().insertTable(
                org.opensourcepos.android.data.local.entity.DinnerTableEntity(
                    name = "Meja Migrasi",
                    areaName = "VIP",
                    shape = "ROUND",
                    seats = 6,
                    posX = 0.25f,
                    posY = 0.30f
                )
            )
            assertTrue(tableId > 0L)
            migratedDb.dinnerTableDao().updatePosition(tableId, 0.50f, 0.45f)
            assertEquals(0.50f, migratedDb.dinnerTableDao().getTableById(tableId)!!.posX, 0.001f)

            // Verify Phase 4 Culinary tables are writable after v3 -> v4 migration
            val modGroupId = migratedDb.modifierDao().insertGroup(
                org.opensourcepos.android.data.local.entity.ModifierGroupEntity(name = "Migrasi Pedas")
            )
            assertTrue(modGroupId > 0L)

            // Verify v5 Ojol tables are writable after v4 -> v5 migration
            val ojolOrderId = migratedDb.ojolOrderDao().insertOrder(
                org.opensourcepos.android.data.local.entity.OjolOrderEntity(
                    externalOrderId = "MIG-GF-1",
                    channelCode = "GOFOOD",
                    shortOrderCode = "GF-MIG1"
                )
            )
            assertTrue(ojolOrderId > 0L)
        } finally {
            migratedDb.close()
            context.deleteDatabase(dbName)
        }
    }
}
