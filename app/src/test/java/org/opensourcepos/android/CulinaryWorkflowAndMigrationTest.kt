package org.opensourcepos.android

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.opensourcepos.android.data.local.DatabaseSeeder
import org.opensourcepos.android.data.local.OsposDatabase
import org.opensourcepos.android.data.local.entity.ItemEntity
import org.opensourcepos.android.data.repository.CartLineDraft
import org.opensourcepos.android.data.repository.CatalogRepository
import org.opensourcepos.android.data.repository.ConfigRepository
import org.opensourcepos.android.data.repository.DeliveryChannelRepository
import org.opensourcepos.android.data.repository.DinnerTableRepository
import org.opensourcepos.android.data.repository.KdsRepository
import org.opensourcepos.android.data.repository.ModifierRepository
import org.opensourcepos.android.data.repository.PaymentDraft
import org.opensourcepos.android.data.repository.RecipeRepository
import org.opensourcepos.android.data.repository.SalesRepository
import org.opensourcepos.android.data.repository.TableOperationsRepository
import org.opensourcepos.android.domain.calculator.TaxRateInput
import org.opensourcepos.android.domain.model.DinnerTableStatus
import org.opensourcepos.android.domain.model.ItemKind
import org.opensourcepos.android.domain.model.KdsStatus
import org.opensourcepos.android.domain.model.KitchenStation
import org.opensourcepos.android.domain.model.OrderType
import org.opensourcepos.android.domain.model.PaymentType
import org.opensourcepos.android.domain.model.SaleStatus
import org.opensourcepos.android.domain.model.SaleType
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CulinaryWorkflowAndMigrationTest {

    private lateinit var context: Context
    private lateinit var db: OsposDatabase
    private lateinit var configRepo: ConfigRepository
    private lateinit var catalogRepo: CatalogRepository
    private lateinit var tableRepo: DinnerTableRepository
    private lateinit var modifierRepo: ModifierRepository
    private lateinit var recipeRepo: RecipeRepository
    private lateinit var deliveryChannelRepo: DeliveryChannelRepository
    private lateinit var kdsRepo: KdsRepository
    private lateinit var salesRepo: SalesRepository
    private lateinit var tableOpsRepo: TableOperationsRepository

    @Before
    fun setup() = runTest {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, OsposDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        DatabaseSeeder(db).seedIfNeeded()
        configRepo = ConfigRepository(db)
        catalogRepo = CatalogRepository(db)
        tableRepo = DinnerTableRepository(db)
        modifierRepo = ModifierRepository(db)
        recipeRepo = RecipeRepository(db)
        deliveryChannelRepo = DeliveryChannelRepository(db)
        kdsRepo = KdsRepository(db)
        salesRepo = SalesRepository(
            db = db,
            configRepository = configRepo,
            dinnerTableRepository = tableRepo,
            recipeRepository = recipeRepo
        )
        tableOpsRepo = TableOperationsRepository(db, salesRepo, tableRepo)
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun modifiersCrudLinksToItemAndPersistsInSaleAndReceipt() = runTest {
        // Seeded starter modifier groups & delivery channels exist
        val seededGroups = modifierRepo.observeGroupsWithOptions().first()
        assertTrue(seededGroups.size >= 3)
        val seededChannels = deliveryChannelRepo.observeChannels().first()
        assertTrue(seededChannels.any { it.channelCode == "GOFOOD" })

        val itemId = catalogRepo.observeItemsWithStock(1L).first().first().item.itemId
        val customGroupId = modifierRepo.createGroup("Ukuran Porsi", "SINGLE", required = true)
        modifierRepo.addOption(customGroupId, "Regular", 0.0)
        modifierRepo.addOption(customGroupId, "Jumbo", 8_000.0)
        modifierRepo.setItemModifierGroups(itemId, listOf(customGroupId))

        val itemGroups = modifierRepo.getGroupsWithOptionsForItem(itemId)
        assertEquals(1, itemGroups.size)
        assertEquals(2, itemGroups[0].options.size)

        val saleId = salesRepo.saveSale(
            lines = listOf(
                CartLineDraft(
                    itemId = itemId,
                    itemName = "Ayam Bakar",
                    quantity = 1.0,
                    unitPrice = 38_000.0,
                    costPrice = 15_000.0,
                    modifiersSummary = "Jumbo, Pedas",
                    itemNote = "Sambal pisah"
                )
            ),
            payments = listOf(PaymentDraft(PaymentType.CASH.code, 50_000.0)),
            employeeId = 1L,
            customerId = null,
            customerTaxable = false,
            locationId = 1L,
            saleStatus = SaleStatus.COMPLETED,
            saleType = SaleType.POS,
            orderType = OrderType.DELIVERY,
            deliveryChannel = "GOFOOD"
        )

        val receipt = salesRepo.buildReceiptData(saleId)
        assertNotNull(receipt)
        assertEquals("Jumbo, Pedas", receipt!!.items[0].modifiersSummary)
        assertEquals("Sambal pisah", receipt.items[0].itemNote)
        assertEquals("Delivery / Ojol", receipt.orderTypeLabel)
        assertEquals("GoFood", receipt.deliveryChannelLabel)
    }

    @Test
    fun recipeBomDeductsIngredientStockLogsInventoryAndUpdatesFoodCost() = runTest {
        val coffeeBeansId = catalogRepo.saveItem(
            item = ItemEntity(
                name = "Biji Kopi Arabika (kg)",
                category = "Bahan Baku",
                costPrice = 200_000.0,
                unitPrice = 0.0,
                itemKind = ItemKind.INGREDIENT.code,
                unitOfMeasure = "kg",
                kitchenStation = KitchenStation.NONE.code
            ),
            taxName = null,
            taxPercent = 0.0,
            initialOrAdjustedQty = 5.0,
            locationId = 1L,
            employeeId = 1L
        )
        val milkId = catalogRepo.saveItem(
            item = ItemEntity(
                name = "Susu Segar (liter)",
                category = "Bahan Baku",
                costPrice = 20_000.0,
                unitPrice = 0.0,
                itemKind = ItemKind.INGREDIENT.code,
                unitOfMeasure = "liter",
                kitchenStation = KitchenStation.NONE.code
            ),
            taxName = null,
            taxPercent = 0.0,
            initialOrAdjustedQty = 10.0,
            locationId = 1L,
            employeeId = 1L
        )
        val latteId = catalogRepo.saveItem(
            item = ItemEntity(
                name = "Caffe Latte",
                category = "Minuman",
                costPrice = 0.0,
                unitPrice = 32_000.0,
                itemKind = ItemKind.MENU_ITEM.code,
                unitOfMeasure = "cup",
                kitchenStation = KitchenStation.BAR.code
            ),
            taxName = null,
            taxPercent = 0.0,
            initialOrAdjustedQty = 0.0,
            locationId = 1L,
            employeeId = 1L
        )

        // 1 cup Latte = 0.02 kg beans (Rp4.000) + 0.20 liter milk (Rp4.000) -> Food Cost = Rp8.000
        recipeRepo.upsertRecipeLine(latteId, coffeeBeansId, 0.02, "kg")
        recipeRepo.upsertRecipeLine(latteId, milkId, 0.20, "liter")

        val appliedCost = recipeRepo.applyFoodCostToMenu(latteId)
        assertEquals(8_000.0, appliedCost, 0.01)
        assertEquals(8_000.0, db.catalogDao().getItemById(latteId)!!.costPrice, 0.01)

        // Sell 2 cups of Caffe Latte -> beans -0.04 kg, milk -0.40 liter
        salesRepo.saveSale(
            lines = listOf(CartLineDraft(latteId, "Caffe Latte", 2.0, 32_000.0, 8_000.0)),
            payments = listOf(PaymentDraft(PaymentType.CASH.code, 70_000.0)),
            employeeId = 1L,
            customerId = null,
            customerTaxable = false,
            locationId = 1L,
            saleStatus = SaleStatus.COMPLETED,
            saleType = SaleType.POS
        )

        val beansQty = db.catalogDao().getItemQuantity(coffeeBeansId, 1L)!!.quantity
        val milkQty = db.catalogDao().getItemQuantity(milkId, 1L)!!.quantity
        assertEquals(4.96, beansQty, 0.001)
        assertEquals(9.60, milkQty, 0.001)

        val beansLogs = db.catalogDao().observeInventoryLogsForItem(coffeeBeansId).first()
        assertTrue(beansLogs.any { it.transComment.contains("Pemakaian Resep") && it.transInventory == -0.04 })
    }

    @Test
    fun tableOperationsSupportMoveMergeAndSplitBillByItem() = runTest {
        val tables = tableRepo.observeTables().first()
        val table1 = tables[0]
        val table2 = tables[1]
        val table3 = tables[2]
        val itemId = catalogRepo.observeItemsWithStock(1L).first().first().item.itemId

        // Open Tab on Table 1
        val sale1Id = salesRepo.saveSale(
            lines = listOf(
                CartLineDraft(itemId, "Nasi Goreng", 1.0, 30_000.0, 12_000.0),
                CartLineDraft(itemId, "Es Teh", 1.0, 10_000.0, 3_000.0)
            ),
            payments = emptyList(),
            employeeId = 1L,
            customerId = null,
            customerTaxable = false,
            locationId = 1L,
            saleStatus = SaleStatus.SUSPENDED,
            saleType = SaleType.POS,
            dinnerTableId = table1.dinnerTableId
        )

        // 1. Move Table 1 -> Table 2
        tableOpsRepo.moveTable(sale1Id, table2.dinnerTableId)
        assertEquals(DinnerTableStatus.AVAILABLE.code, tableRepo.getTableById(table1.dinnerTableId)!!.status)
        assertEquals(DinnerTableStatus.OCCUPIED.code, tableRepo.getTableById(table2.dinnerTableId)!!.status)
        assertEquals(table2.dinnerTableId, db.salesDao().getSaleById(sale1Id)!!.dinnerTableId)

        // 2. Open Tab on Table 3, then Merge Table 3 into Table 2
        val sale3Id = salesRepo.saveSale(
            lines = listOf(CartLineDraft(itemId, "Mie Goreng", 1.0, 25_000.0, 10_000.0)),
            payments = emptyList(),
            employeeId = 1L,
            customerId = null,
            customerTaxable = false,
            locationId = 1L,
            saleStatus = SaleStatus.SUSPENDED,
            saleType = SaleType.POS,
            dinnerTableId = table3.dinnerTableId
        )
        tableOpsRepo.mergeTables(primarySaleId = sale1Id, secondarySaleId = sale3Id)
        assertNull(db.salesDao().getSaleById(sale3Id))
        assertEquals(DinnerTableStatus.AVAILABLE.code, tableRepo.getTableById(table3.dinnerTableId)!!.status)
        val mergedItems = db.salesDao().getSaleItems(sale1Id)
        assertEquals(3, mergedItems.size)
        assertEquals(65_000.0, db.salesDao().getSaleById(sale1Id)!!.grandTotal, 0.01)

        // 3. Split Bill: pay line 1 (Nasi Goreng Rp30.000), leave lines 2 & 3 suspended on Table 2
        val firstLineNum = mergedItems.first().line
        val completedSplitId = tableOpsRepo.splitBillByLineNumbers(
            suspendedSaleId = sale1Id,
            selectedLineNumbers = setOf(firstLineNum),
            payments = listOf(PaymentDraft(PaymentType.CASH.code, 30_000.0)),
            employeeId = 1L,
            locationId = 1L
        )
        val completedSplitSale = db.salesDao().getSaleById(completedSplitId)!!
        assertEquals(SaleStatus.COMPLETED.code, completedSplitSale.saleStatus)
        assertEquals(30_000.0, completedSplitSale.grandTotal, 0.01)

        val remainingSuspended = salesRepo.observeSuspendedSales().first()
            .firstOrNull { it.dinnerTableId == table2.dinnerTableId }
        assertNotNull(remainingSuspended)
        assertEquals(2, db.salesDao().getSaleItems(remainingSuspended!!.saleId).size)
        assertEquals(35_000.0, remainingSuspended.grandTotal, 0.01)
    }

    @Test
    fun kdsDispatchesMultiStationTicketsAndAdvancesLifecycle() = runTest {
        val foodId = catalogRepo.saveItem(
            item = ItemEntity(
                name = "Sate Ayam",
                category = "Makanan",
                costPrice = 15_000.0,
                unitPrice = 35_000.0,
                kitchenStation = KitchenStation.KITCHEN.code
            ),
            taxName = null,
            taxPercent = 0.0,
            initialOrAdjustedQty = 20.0,
            locationId = 1L,
            employeeId = 1L
        )
        val drinkId = catalogRepo.saveItem(
            item = ItemEntity(
                name = "Es Jeruk",
                category = "Minuman",
                costPrice = 4_000.0,
                unitPrice = 12_000.0,
                kitchenStation = KitchenStation.BAR.code
            ),
            taxName = null,
            taxPercent = 0.0,
            initialOrAdjustedQty = 20.0,
            locationId = 1L,
            employeeId = 1L
        )
        val tissueId = catalogRepo.saveItem(
            item = ItemEntity(
                name = "Air Mineral Botol",
                category = "Retail",
                costPrice = 2_000.0,
                unitPrice = 5_000.0,
                kitchenStation = KitchenStation.NONE.code
            ),
            taxName = null,
            taxPercent = 0.0,
            initialOrAdjustedQty = 20.0,
            locationId = 1L,
            employeeId = 1L
        )

        val tickets = kdsRepo.dispatchMultiStationDeltaKot(
            saleId = null,
            dinnerTableName = "Meja 5",
            cashierName = "Kasir",
            orderType = OrderType.DINE_IN,
            cartLines = listOf(
                CartLineDraft(foodId, "Sate Ayam", 2.0, 35_000.0, 15_000.0, kitchenStation = KitchenStation.KITCHEN.code),
                CartLineDraft(drinkId, "Es Jeruk", 1.0, 12_000.0, 4_000.0, kitchenStation = KitchenStation.BAR.code),
                CartLineDraft(tissueId, "Air Mineral Botol", 1.0, 5_000.0, 2_000.0, kitchenStation = KitchenStation.NONE.code)
            )
        )

        // Expect 2 tickets (KITCHEN + BAR); NONE item skipped
        assertEquals(2, tickets.size)
        val active = kdsRepo.observeActiveKdsTickets().first()
        assertEquals(2, active.size)
        assertTrue(active.any { it.ticket.station == KitchenStation.KITCHEN.code })
        assertTrue(active.any { it.ticket.station == KitchenStation.BAR.code })

        // Advance KITCHEN ticket: QUEUED -> PREPARING -> READY -> SERVED (removed from active queue)
        val kitchenTicketId = active.first { it.ticket.station == KitchenStation.KITCHEN.code }.ticket.kotId
        kdsRepo.advanceStatus(kitchenTicketId, KdsStatus.QUEUED)
        assertEquals(KdsStatus.PREPARING.code, kdsRepo.observeActiveKdsTickets().first().first { it.ticket.kotId == kitchenTicketId }.ticket.kdsStatus)

        kdsRepo.advanceStatus(kitchenTicketId, KdsStatus.PREPARING)
        assertEquals(KdsStatus.READY.code, kdsRepo.observeActiveKdsTickets().first().first { it.ticket.kotId == kitchenTicketId }.ticket.kdsStatus)

        kdsRepo.advanceStatus(kitchenTicketId, KdsStatus.READY)
        val afterServed = kdsRepo.observeActiveKdsTickets().first()
        assertEquals(1, afterServed.size)
        assertEquals(KitchenStation.BAR.code, afterServed[0].ticket.station)
    }

    @Test
    fun indonesianRestaurantPresetAppliesServiceCharge5PercentAndCascadingPb1() = runTest {
        configRepo.applyIndonesianCulinaryPreset()
        val itemId = catalogRepo.observeItemsWithStock(1L).first().first().item.itemId

        val saleId = salesRepo.saveSale(
            lines = listOf(
                CartLineDraft(
                    itemId = itemId,
                    itemName = "Rendang Sapi",
                    quantity = 2.0,
                    unitPrice = 50_000.0,
                    costPrice = 25_000.0,
                    taxes = listOf(TaxRateInput("PB1", 10.0))
                )
            ),
            payments = listOf(PaymentDraft(PaymentType.CASH.code, 120_000.0)),
            employeeId = 1L,
            customerId = null,
            customerTaxable = true,
            locationId = 1L,
            saleStatus = SaleStatus.COMPLETED,
            saleType = SaleType.POS,
            orderType = OrderType.DINE_IN
        )

        val sale = db.salesDao().getSaleById(saleId)!!
        assertEquals(100_000.0, sale.subtotal, 0.01)
        assertEquals(5_000.0, sale.serviceCharge, 0.01)
        assertEquals(10_500.0, sale.totalTax, 0.01)
        assertEquals(115_500.0, sale.grandTotal, 0.01)
    }

    @Test
    fun tableFloorPlanDragDropAndAutoArrangePersistsLayout() = runTest {
        val vip2Id = tableRepo.addTable(
            name = "VIP 2",
            areaName = "VIP",
            shape = "RECTANGLE",
            seats = 10
        )
        // Simulate drag & drop to (0.42, 0.37) -> snaps to (0.40, 0.35)
        tableRepo.updatePosition(vip2Id, 0.42f, 0.37f)
        val afterDrag = tableRepo.getTableById(vip2Id)!!
        assertEquals(0.40f, afterDrag.posX, 0.001f)
        assertEquals(0.35f, afterDrag.posY, 0.001f)

        // Update metadata
        tableRepo.updateMetadata(vip2Id, "VIP Lounge", "VIP", "ROUND", 12)
        val afterMeta = tableRepo.getTableById(vip2Id)!!
        assertEquals("VIP Lounge", afterMeta.name)
        assertEquals("ROUND", afterMeta.shape)
        assertEquals(12, afterMeta.seats)

        // Auto-arrange VIP area
        tableRepo.autoArrangeArea("VIP")
        val vipTables = tableRepo.observeTables().first().filter { it.areaName == "VIP" }
        assertEquals(vipTables.size, vipTables.map { it.posX to it.posY }.distinct().size)
    }

    @Test
    fun productFavoritesAndCustomDragDropOrderPersistsInCatalog() = runTest {
        val initial = catalogRepo.observeItemsWithStock(1L).first()
        assertTrue(initial.size >= 3)
        val firstId = initial[0].item.itemId
        val secondId = initial[1].item.itemId
        val thirdId = initial[2].item.itemId

        // Drag & drop custom order: put thirdId first, then firstId, then secondId
        catalogRepo.saveProductOrder(listOf(thirdId, firstId, secondId))
        val afterReorder = catalogRepo.observeItemsWithStock(1L).first()
        assertEquals(thirdId, afterReorder[0].item.itemId)

        // Pin secondId as favorite -> jumps to very top regardless of sortOrder
        catalogRepo.toggleFavorite(secondId, true)
        val afterFav = catalogRepo.observeItemsWithStock(1L).first()
        assertEquals(secondId, afterFav[0].item.itemId)
        assertEquals(1, afterFav[0].item.isFavorite)

        // Reset sort order & unpin favorite
        catalogRepo.toggleFavorite(secondId, false)
        catalogRepo.resetProductOrder()
        val afterReset = catalogRepo.observeItemsWithStock(1L).first()
        assertEquals(0, afterReset.first { it.item.itemId == thirdId }.item.sortOrder)
    }
}
