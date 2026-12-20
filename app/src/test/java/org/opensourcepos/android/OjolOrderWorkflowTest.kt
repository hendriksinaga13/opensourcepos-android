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
import org.opensourcepos.android.data.local.entity.DeliveryChannelConfigEntity
import org.opensourcepos.android.data.local.entity.ItemEntity
import org.opensourcepos.android.data.remote.OjolApiClient
import org.opensourcepos.android.data.remote.RemoteOjolOrderDto
import org.opensourcepos.android.data.remote.RemoteOjolOrderItemDto
import org.opensourcepos.android.data.repository.CatalogRepository
import org.opensourcepos.android.data.repository.ConfigRepository
import org.opensourcepos.android.data.repository.DeliveryChannelRepository
import org.opensourcepos.android.data.repository.DinnerTableRepository
import org.opensourcepos.android.data.repository.KdsRepository
import org.opensourcepos.android.data.repository.OjolOrderRepository
import org.opensourcepos.android.data.repository.RecipeRepository
import org.opensourcepos.android.data.repository.SalesRepository
import org.opensourcepos.android.domain.model.DeliveryChannel
import org.opensourcepos.android.domain.model.ItemKind
import org.opensourcepos.android.domain.model.KitchenStation
import org.opensourcepos.android.domain.model.OjolOrderStatus
import org.opensourcepos.android.domain.model.OjolRejectReason
import org.opensourcepos.android.domain.model.OrderType
import org.robolectric.RobolectricTestRunner

private class FakeOjolApiClient(
    var incomingOrdersByChannel: MutableMap<String, List<RemoteOjolOrderDto>> = mutableMapOf()
) : OjolApiClient {
    val acceptedExternalIds = mutableListOf<String>()
    val rejectedExternalIds = mutableListOf<Pair<String, String>>()
    val readyExternalIds = mutableListOf<String>()

    override suspend fun testConnection(config: DeliveryChannelConfigEntity): Result<String> =
        Result.success("OK")

    override suspend fun fetchIncomingOrders(
        config: DeliveryChannelConfigEntity,
        sinceMillis: Long
    ): Result<List<RemoteOjolOrderDto>> =
        Result.success(incomingOrdersByChannel[config.channelCode].orEmpty())

    override suspend fun acceptOrder(
        config: DeliveryChannelConfigEntity,
        externalOrderId: String,
        prepTimeMinutes: Int
    ): Result<Unit> {
        acceptedExternalIds += externalOrderId
        return Result.success(Unit)
    }

    override suspend fun rejectOrder(
        config: DeliveryChannelConfigEntity,
        externalOrderId: String,
        reasonCode: String,
        reasonText: String
    ): Result<Unit> {
        rejectedExternalIds += (externalOrderId to reasonCode)
        return Result.success(Unit)
    }

    override suspend fun markReadyForPickup(
        config: DeliveryChannelConfigEntity,
        externalOrderId: String
    ): Result<Unit> {
        readyExternalIds += externalOrderId
        return Result.success(Unit)
    }
}

@RunWith(RobolectricTestRunner::class)
class OjolOrderWorkflowTest {

    private lateinit var context: Context
    private lateinit var db: OsposDatabase
    private lateinit var configRepo: ConfigRepository
    private lateinit var catalogRepo: CatalogRepository
    private lateinit var deliveryChannelRepo: DeliveryChannelRepository
    private lateinit var recipeRepo: RecipeRepository
    private lateinit var kdsRepo: KdsRepository
    private lateinit var salesRepo: SalesRepository
    private lateinit var fakeApi: FakeOjolApiClient
    private lateinit var ojolRepo: OjolOrderRepository

    @Before
    fun setup() = runTest {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, OsposDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        DatabaseSeeder(db).seedIfNeeded()
        configRepo = ConfigRepository(db)
        catalogRepo = CatalogRepository(db)
        deliveryChannelRepo = DeliveryChannelRepository(db)
        recipeRepo = RecipeRepository(db)
        kdsRepo = KdsRepository(db)
        salesRepo = SalesRepository(
            db = db,
            configRepository = configRepo,
            dinnerTableRepository = DinnerTableRepository(db),
            recipeRepository = recipeRepo
        )
        fakeApi = FakeOjolApiClient()
        ojolRepo = OjolOrderRepository(
            db = db,
            ojolApiClient = fakeApi,
            deliveryChannelRepository = deliveryChannelRepo,
            kdsRepository = kdsRepo,
            salesRepository = salesRepo,
            printerRouter = null
        )
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun manualConfirmFlowDispatchesMultiStationKdsAndDeductsRecipeStockOnComplete() = runTest {
        // Setup ingredient + menu with recipe (BOM) + bar drink
        val riceId = catalogRepo.saveItem(
            item = ItemEntity(
                name = "Beras (kg)",
                category = "Bahan Baku",
                costPrice = 15_000.0,
                unitPrice = 0.0,
                itemKind = ItemKind.INGREDIENT.code,
                unitOfMeasure = "kg",
                kitchenStation = KitchenStation.NONE.code
            ),
            taxName = null,
            taxPercent = 0.0,
            initialOrAdjustedQty = 10.0,
            locationId = 1L,
            employeeId = 1L
        )
        val nasgorId = catalogRepo.saveItem(
            item = ItemEntity(
                name = "Nasi Goreng Kampung",
                category = "Makanan",
                itemNumber = "SKU-NASGOR",
                costPrice = 10_000.0,
                unitPrice = 30_000.0,
                itemKind = ItemKind.MENU_ITEM.code,
                kitchenStation = KitchenStation.KITCHEN.code
            ),
            taxName = null,
            taxPercent = 0.0,
            initialOrAdjustedQty = 0.0,
            locationId = 1L,
            employeeId = 1L
        )
        val esTehId = catalogRepo.saveItem(
            item = ItemEntity(
                name = "Es Teh Manis",
                category = "Minuman",
                itemNumber = "SKU-ESTEH",
                costPrice = 3_000.0,
                unitPrice = 10_000.0,
                itemKind = ItemKind.MENU_ITEM.code,
                kitchenStation = KitchenStation.BAR.code
            ),
            taxName = null,
            taxPercent = 0.0,
            initialOrAdjustedQty = 50.0,
            locationId = 1L,
            employeeId = 1L
        )
        recipeRepo.upsertRecipeLine(nasgorId, riceId, 0.25, "kg")

        // Configure GoFood with Bridge API URL & manual confirm (autoAccept = 0)
        val gofood = deliveryChannelRepo.getChannel(DeliveryChannel.GOFOOD.code)!!
        deliveryChannelRepo.saveChannel(
            gofood.copy(apiBaseUrl = "https://bridge.test.local", apiToken = "tok-gf", autoAccept = 0)
        )

        fakeApi.incomingOrdersByChannel[DeliveryChannel.GOFOOD.code] = listOf(
            RemoteOjolOrderDto(
                externalOrderId = "GF-LIVE-101",
                channelCode = DeliveryChannel.GOFOOD.code,
                shortOrderCode = "GF-101",
                customerName = "Rina",
                driverName = "Budi",
                pickupPin = "9912",
                items = listOf(
                    RemoteOjolOrderItemDto("SKU-NASGOR", "Nasi Goreng Kampung", 2.0, 36_000.0, "Pedas"),
                    RemoteOjolOrderItemDto("SKU-ESTEH", "Es Teh Manis", 1.0, 12_000.0, "Es Sedikit")
                )
            )
        )

        // 1. Sync incoming orders -> ingested as NEW (manual confirm), idempotent on 2nd sync
        val sync1 = ojolRepo.syncIncomingOrders(cashierName = "Kasir")
        assertEquals(1, sync1.newOrdersIngested)
        assertEquals(0, sync1.autoAcceptedCount)
        val sync2 = ojolRepo.syncIncomingOrders(cashierName = "Kasir")
        assertEquals(0, sync2.newOrdersIngested) // Deduplicated!

        val activeOrder = ojolRepo.observeActiveOrders().first().single()
        assertEquals(OjolOrderStatus.NEW.code, activeOrder.order.status)
        assertEquals(84_000.0, activeOrder.order.subtotal, 0.01)

        // 2. Cashier accepts -> remote accept called + 2 KDS tickets (KITCHEN + BAR) created
        val acceptRes = ojolRepo.acceptOrder(activeOrder.order.ojolOrderId, cashierName = "Kasir")
        assertEquals(2, acceptRes.kdsTicketsCreated)
        assertTrue(fakeApi.acceptedExternalIds.contains("GF-LIVE-101"))
        val kdsTickets = kdsRepo.observeActiveKdsTickets().first()
        assertEquals(2, kdsTickets.size)

        // 3. Mark ready for pickup
        ojolRepo.markReadyForPickup(activeOrder.order.ojolOrderId)
        assertTrue(fakeApi.readyExternalIds.contains("GF-LIVE-101"))
        assertEquals(
            OjolOrderStatus.READY_FOR_PICKUP.code,
            db.ojolOrderDao().getOrderById(activeOrder.order.ojolOrderId)!!.status
        )

        // 4. Complete & record sale -> BOM ingredient deducted (2 * 0.25 = 0.5 kg rice) & idempotent
        val saleId = ojolRepo.completeOrderAndRecordSale(activeOrder.order.ojolOrderId, employeeId = 1L, locationId = 1L)
        val saleIdAgain = ojolRepo.completeOrderAndRecordSale(activeOrder.order.ojolOrderId, employeeId = 1L, locationId = 1L)
        assertEquals(saleId, saleIdAgain)

        val sale = db.salesDao().getSaleById(saleId)!!
        assertEquals(OrderType.DELIVERY.code, sale.orderType)
        assertEquals(DeliveryChannel.GOFOOD.code, sale.deliveryChannel)
        assertEquals(9.5, db.catalogDao().getItemQuantity(riceId, 1L)!!.quantity, 0.001)
        assertEquals(49.0, db.catalogDao().getItemQuantity(esTehId, 1L)!!.quantity, 0.001)
    }

    @Test
    fun autoAcceptChannelAutomaticallyAcceptsAndDispatchesKds() = runTest {
        val grab = deliveryChannelRepo.getChannel(DeliveryChannel.GRABFOOD.code)!!
        deliveryChannelRepo.saveChannel(grab.copy(autoAccept = 1))

        val orderId = ojolRepo.simulateIncomingOrder(DeliveryChannel.GRABFOOD.code, cashierName = "Kasir")
        val order = db.ojolOrderDao().getOrderById(orderId)!!
        assertEquals(OjolOrderStatus.ACCEPTED.code, order.status)
        assertTrue(kdsRepo.observeActiveKdsTickets().first().isNotEmpty())
    }

    @Test
    fun rejectOrderRecordsReasonWithoutCreatingKdsOrSale() = runTest {
        val shopee = deliveryChannelRepo.getChannel(DeliveryChannel.SHOPEEFOOD.code)!!
        deliveryChannelRepo.saveChannel(shopee.copy(autoAccept = 0))

        val orderId = ojolRepo.simulateIncomingOrder(DeliveryChannel.SHOPEEFOOD.code, cashierName = "Kasir")
        ojolRepo.rejectOrder(orderId, OjolRejectReason.OUT_OF_STOCK)

        val order = db.ojolOrderDao().getOrderById(orderId)!!
        assertEquals(OjolOrderStatus.REJECTED.code, order.status)
        assertEquals(OjolRejectReason.OUT_OF_STOCK.label, order.rejectReason)
        assertNull(order.linkedSaleId)
        assertTrue(kdsRepo.observeActiveKdsTickets().first().isEmpty())
    }
}
