package org.opensourcepos.android.data.repository

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import org.opensourcepos.android.data.hardware.PrinterRouter
import org.opensourcepos.android.data.local.OsposDatabase
import org.opensourcepos.android.data.local.entity.DeliveryChannelConfigEntity
import org.opensourcepos.android.data.local.entity.ItemEntity
import org.opensourcepos.android.data.local.entity.OjolOrderEntity
import org.opensourcepos.android.data.local.entity.OjolOrderItemEntity
import org.opensourcepos.android.data.remote.OjolApiClient
import org.opensourcepos.android.data.remote.RemoteOjolOrderDto
import org.opensourcepos.android.domain.calculator.CulinaryPricingCalculator
import org.opensourcepos.android.domain.calculator.TaxAndDiscountCalculator
import org.opensourcepos.android.domain.model.DeliveryChannel
import org.opensourcepos.android.domain.model.ItemKind
import org.opensourcepos.android.domain.model.KitchenStation
import org.opensourcepos.android.domain.model.OjolOrderStatus
import org.opensourcepos.android.domain.model.OjolRejectReason
import org.opensourcepos.android.domain.model.OrderType
import org.opensourcepos.android.domain.model.PaymentType
import org.opensourcepos.android.domain.model.SaleStatus
import org.opensourcepos.android.domain.model.SaleType
import java.util.UUID
import kotlin.random.Random

data class OjolOrderWithItems(
    val order: OjolOrderEntity,
    val items: List<OjolOrderItemEntity>
)

data class OjolSyncSummary(
    val channelsChecked: Int,
    val newOrdersIngested: Int,
    val autoAcceptedCount: Int,
    val errors: List<String> = emptyList()
)

data class OjolAcceptResult(
    val ojolOrderId: Long,
    val kdsTicketsCreated: Int,
    val printNote: String? = null
)

class OjolOrderRepository(
    private val db: OsposDatabase,
    private val ojolApiClient: OjolApiClient,
    private val deliveryChannelRepository: DeliveryChannelRepository,
    private val kdsRepository: KdsRepository,
    private val salesRepository: SalesRepository,
    private val printerRouter: PrinterRouter? = null
) {
    private val ojolDao = db.ojolOrderDao()
    private val catalogDao = db.catalogDao()

    fun observeActiveOrders(): Flow<List<OjolOrderWithItems>> =
        combine(ojolDao.observeActiveOrders(), ojolDao.observeAllOrderItems()) { orders, allItems ->
            val byOrder = allItems.groupBy { it.ojolOrderId }
            orders.map { o -> OjolOrderWithItems(o, byOrder[o.ojolOrderId].orEmpty()) }
        }

    fun observeHistoryOrders(): Flow<List<OjolOrderWithItems>> =
        combine(ojolDao.observeHistoryOrders(), ojolDao.observeAllOrderItems()) { orders, allItems ->
            val byOrder = allItems.groupBy { it.ojolOrderId }
            orders.map { o -> OjolOrderWithItems(o, byOrder[o.ojolOrderId].orEmpty()) }
        }

    fun observeNewOrderCount(): Flow<Int> = ojolDao.observeNewOrderCount()

    fun observeChannels(): Flow<List<DeliveryChannelConfigEntity>> =
        deliveryChannelRepository.observeChannels()

    suspend fun saveChannelConfig(config: DeliveryChannelConfigEntity) =
        deliveryChannelRepository.saveChannel(config)

    suspend fun testChannelConnection(config: DeliveryChannelConfigEntity): Result<String> =
        ojolApiClient.testConnection(config)

    /**
     * Menghitung komisi dan estimasi pencairan bersih (net payout) untuk order Ojol.
     */
    fun calculateCommissionAndNet(subtotal: Double, commissionPercent: Double): Pair<Double, Double> {
        val commission = TaxAndDiscountCalculator.roundMoney(subtotal * (commissionPercent.coerceAtLeast(0.0) / 100.0))
        val netPayout = TaxAndDiscountCalculator.roundMoney((subtotal - commission).coerceAtLeast(0.0))
        return commission to netPayout
    }

    /**
     * Mencocokkan item order Ojol dengan master katalog lokal berdasarkan SKU (item_number)
     * atau nama menu (case-insensitive).
     */
    private fun matchLocalItem(
        externalSku: String,
        itemName: String,
        localItems: List<ItemEntity>
    ): ItemEntity? {
        if (externalSku.isNotBlank()) {
            localItems.firstOrNull {
                it.itemNumber?.equals(externalSku.trim(), ignoreCase = true) == true
            }?.let { return it }
        }
        val cleanName = itemName.trim()
        localItems.firstOrNull { it.name.equals(cleanName, ignoreCase = true) }?.let { return it }
        return localItems.firstOrNull {
            cleanName.contains(it.name, ignoreCase = true) || it.name.contains(cleanName, ignoreCase = true)
        }
    }

    /**
     * Mengambil order baru dari seluruh channel Ojol aktif yang memiliki apiBaseUrl.
     * Channel dengan autoAccept=1 otomatis diterima & diteruskan ke KDS + Printer KOT.
     */
    suspend fun syncIncomingOrders(
        cashierName: String,
        sinceMillis: Long = 0L
    ): OjolSyncSummary {
        val channels = deliveryChannelRepository.observeChannels().first()
            .filter { it.enabled == 1 && it.apiBaseUrl.isNotBlank() && it.channelCode != DeliveryChannel.OWN_COURIER.code }

        var newCount = 0
        var autoAccepted = 0
        val errors = mutableListOf<String>()

        for (channel in channels) {
            val fetched = ojolApiClient.fetchIncomingOrders(channel, sinceMillis)
            fetched.onFailure { err ->
                errors += "${channel.displayName}: ${err.message ?: "Gagal sinkronisasi"}"
            }.onSuccess { dtos ->
                for (dto in dtos) {
                    val insertedId = ingestRemoteOrder(dto, channel, isSimulated = false)
                    if (insertedId != null) {
                        newCount++
                        if (channel.autoAccept == 1) {
                            runCatching {
                                acceptOrder(ojolOrderId = insertedId, cashierName = cashierName)
                                autoAccepted++
                            }.onFailure { err ->
                                errors += "Auto-accept ${dto.shortOrderCode}: ${err.message}"
                            }
                        }
                    }
                }
            }
        }
        return OjolSyncSummary(
            channelsChecked = channels.size,
            newOrdersIngested = newCount,
            autoAcceptedCount = autoAccepted,
            errors = errors
        )
    }

    /**
     * Menyimpan order Ojol ke database lokal secara idempoten (berbasis externalOrderId).
     * Mengembalikan ojolOrderId baru, atau null jika sudah pernah masuk.
     */
    suspend fun ingestRemoteOrder(
        dto: RemoteOjolOrderDto,
        channelConfig: DeliveryChannelConfigEntity?,
        isSimulated: Boolean = false
    ): Long? = db.withTransaction {
        if (ojolDao.getOrderByExternalId(dto.externalOrderId) != null) {
            return@withTransaction null
        }
        val localItems = catalogDao.observeActiveItems().first()
        val subtotal = TaxAndDiscountCalculator.roundMoney(
            dto.items.sumOf { it.unitPrice * it.quantity }
        )
        val commissionPct = channelConfig?.commissionPercent ?: 20.0
        val (commission, netPayout) = calculateCommissionAndNet(subtotal, commissionPct)
        val now = System.currentTimeMillis()

        val orderId = ojolDao.insertOrder(
            OjolOrderEntity(
                externalOrderId = dto.externalOrderId,
                channelCode = dto.channelCode,
                shortOrderCode = dto.shortOrderCode,
                status = OjolOrderStatus.NEW.code,
                customerName = dto.customerName.ifBlank { "Pelanggan Online" },
                driverName = dto.driverName,
                driverPhone = dto.driverPhone,
                pickupPin = dto.pickupPin,
                orderNote = dto.orderNote,
                subtotal = subtotal,
                commissionAmount = commission,
                netPayout = netPayout,
                isSimulated = if (isSimulated) 1 else 0,
                rawPayloadJson = dto.rawJson,
                receivedAt = dto.receivedAtMillis,
                updatedAt = now
            )
        )
        if (orderId <= 0L) return@withTransaction null

        val entityItems = dto.items.map { item ->
            val matched = matchLocalItem(item.externalSku, item.name, localItems)
            OjolOrderItemEntity(
                ojolOrderId = orderId,
                externalSku = item.externalSku,
                matchedItemId = matched?.itemId,
                itemName = item.name,
                quantity = item.quantity,
                unitPrice = item.unitPrice,
                modifiersSummary = item.modifiersSummary,
                itemNote = item.itemNote,
                kitchenStation = matched?.kitchenStation ?: KitchenStation.KITCHEN.code
            )
        }
        ojolDao.insertOrderItems(entityItems)
        orderId
    }

    /**
     * Mode Simulator Bawaan: membangkitkan order Ojol realistis dari katalog menu lokal
     * untuk pengujian end-to-end (Manual Confirm, Auto-Accept, KDS, KOT, dan Potong Resep/BOM).
     */
    suspend fun simulateIncomingOrder(
        channelCode: String,
        cashierName: String
    ): Long {
        val channel = deliveryChannelRepository.getChannel(channelCode)
            ?: DeliveryChannelConfigEntity(
                channelCode = channelCode,
                displayName = DeliveryChannel.fromCode(channelCode).label,
                markupPercent = 20.0,
                commissionPercent = 20.0
            )
        val activeMenus = catalogDao.observeActiveItems().first()
            .filter { it.itemKind == ItemKind.MENU_ITEM.code }
        val pool = activeMenus.ifEmpty { catalogDao.observeActiveItems().first() }
        require(pool.isNotEmpty()) { "Belum ada menu di katalog untuk disimulasikan" }

        val prefix = when (channelCode.uppercase()) {
            DeliveryChannel.GOFOOD.code -> "GF"
            DeliveryChannel.GRABFOOD.code -> "GR"
            DeliveryChannel.SHOPEEFOOD.code -> "SF"
            else -> "OJ"
        }
        val randNum = Random.nextInt(1000, 9999)
        val extId = "SIM-$prefix-${UUID.randomUUID().toString().take(8).uppercase()}"
        val shortCode = "$prefix-$randNum"

        val selectedMenus = pool.shuffled().take(minOf(2, pool.size))
        val sampleMods = listOf("Level Pedas: Sedang", "Es Sedikit", "Ekstra Telur", "")
        val sampleNotes = listOf("Sambal pisah", "Tanpa daun bawang", "Sendok garpu 1", "")
        val dtoItems = selectedMenus.mapIndexed { idx, menu ->
            val markedUpPrice = CulinaryPricingCalculator.calculateEffectiveUnitPrice(
                baseUnitPrice = menu.unitPrice,
                modifierPriceDeltas = emptyList(),
                deliveryMarkupPercent = channel.markupPercent
            )
            org.opensourcepos.android.data.remote.RemoteOjolOrderItemDto(
                externalSku = menu.itemNumber.orEmpty(),
                name = menu.name,
                quantity = if (idx == 0) 2.0 else 1.0,
                unitPrice = markedUpPrice,
                modifiersSummary = sampleMods.random(),
                itemNote = sampleNotes.random()
            )
        }
        val drivers = listOf("Budi Santoso", "Agus Pratama", "Rizky Hidayat", "Dedi Kurniawan")
        val customers = listOf("Andi W.", "Siti R.", "Rina P.", "Dimas K.")
        val dto = RemoteOjolOrderDto(
            externalOrderId = extId,
            channelCode = channel.channelCode,
            shortOrderCode = shortCode,
            customerName = customers.random(),
            driverName = drivers.random(),
            driverPhone = "0812-${Random.nextInt(1000, 9999)}-${Random.nextInt(1000, 9999)}",
            pickupPin = Random.nextInt(1000, 9999).toString(),
            orderNote = "Order simulasi ${channel.displayName}",
            receivedAtMillis = System.currentTimeMillis(),
            items = dtoItems,
            rawJson = "{\"simulated\":true,\"channel\":\"${channel.channelCode}\"}"
        )

        val orderId = ingestRemoteOrder(dto, channel, isSimulated = true)
            ?: throw IllegalStateException("Gagal membuat order simulasi")

        if (channel.autoAccept == 1) {
            acceptOrder(ojolOrderId = orderId, cashierName = cashierName)
        }
        return orderId
    }

    /**
     * Menerima order Ojol -> memanggil API remote (jika live), otomatis membuat tiket KDS
     * Multi-Station (Dapur & Bar), dan mencetak KOT jika autoPrintKot aktif.
     */
    suspend fun acceptOrder(
        ojolOrderId: Long,
        cashierName: String,
        prepTimeMinutes: Int = 15
    ): OjolAcceptResult {
        val order = ojolDao.getOrderById(ojolOrderId)
            ?: throw IllegalArgumentException("Order Ojol #$ojolOrderId tidak ditemukan")
        val items = ojolDao.getItemsForOrder(ojolOrderId)
        val channel = deliveryChannelRepository.getChannel(order.channelCode)

        if (order.isSimulated == 0 && channel != null && channel.apiBaseUrl.isNotBlank()) {
            ojolApiClient.acceptOrder(channel, order.externalOrderId, prepTimeMinutes).getOrThrow()
        }

        ojolDao.updateOrderStatus(ojolOrderId, OjolOrderStatus.ACCEPTED.code)

        // Dispatch otomatis ke KDS Multi-Station (Dapur vs Bar)
        val fallbackItemId = catalogDao.observeActiveItems().first().firstOrNull()?.itemId ?: 0L
        val cartDrafts = items.map { oi ->
            CartLineDraft(
                itemId = oi.matchedItemId ?: fallbackItemId,
                itemName = oi.itemName,
                quantity = oi.quantity,
                unitPrice = oi.unitPrice,
                costPrice = 0.0,
                modifiersSummary = oi.modifiersSummary,
                itemNote = oi.itemNote,
                kitchenStation = oi.kitchenStation
            )
        }
        val channelLabel = DeliveryChannel.fromCode(order.channelCode).label
        val tickets = kdsRepository.dispatchMultiStationDeltaKot(
            saleId = null,
            dinnerTableName = "$channelLabel #${order.shortOrderCode}",
            cashierName = cashierName,
            orderType = OrderType.DELIVERY,
            cartLines = cartDrafts,
            orderNote = buildString {
                if (order.pickupPin.isNotBlank()) append("PIN: ${order.pickupPin}. ")
                if (order.orderNote.isNotBlank()) append(order.orderNote)
            }.trim()
        )

        var printNote: String? = null
        if ((channel?.autoPrintKot ?: 1) == 1 && printerRouter != null && tickets.isNotEmpty()) {
            val printed = tickets.count { printerRouter.printKot(it).isSuccess }
            printNote = if (printed > 0) "$printed tiket KOT tercetak" else null
        }

        return OjolAcceptResult(
            ojolOrderId = ojolOrderId,
            kdsTicketsCreated = tickets.size,
            printNote = printNote
        )
    }

    /**
     * Menolak order Ojol dengan alasan terstruktur (tidak membuat tiket KDS / tidak memotong stok).
     */
    suspend fun rejectOrder(
        ojolOrderId: Long,
        reason: OjolRejectReason,
        customNote: String = ""
    ) {
        val order = ojolDao.getOrderById(ojolOrderId)
            ?: throw IllegalArgumentException("Order Ojol #$ojolOrderId tidak ditemukan")
        val channel = deliveryChannelRepository.getChannel(order.channelCode)
        val reasonText = customNote.trim().ifBlank { reason.label }

        if (order.isSimulated == 0 && channel != null && channel.apiBaseUrl.isNotBlank()) {
            ojolApiClient.rejectOrder(channel, order.externalOrderId, reason.code, reasonText).getOrThrow()
        }
        ojolDao.updateOrderStatus(
            ojolOrderId = ojolOrderId,
            status = OjolOrderStatus.REJECTED.code,
            rejectReason = reasonText
        )
    }

    /**
     * Menandai pesanan siap diambil oleh driver Ojol.
     */
    suspend fun markReadyForPickup(ojolOrderId: Long) {
        val order = ojolDao.getOrderById(ojolOrderId)
            ?: throw IllegalArgumentException("Order Ojol #$ojolOrderId tidak ditemukan")
        val channel = deliveryChannelRepository.getChannel(order.channelCode)

        if (order.isSimulated == 0 && channel != null && channel.apiBaseUrl.isNotBlank()) {
            ojolApiClient.markReadyForPickup(channel, order.externalOrderId).getOrThrow()
        }
        ojolDao.updateOrderStatus(ojolOrderId, OjolOrderStatus.READY_FOR_PICKUP.code)
    }

    /**
     * Menyelesaikan order Ojol saat diambil driver -> otomatis mencatat transaksi COMPLETED di SalesRepository
     * (beserta pemotongan stok bahan baku Resep/BOM atau stok menu). Idempoten!
     */
    suspend fun completeOrderAndRecordSale(
        ojolOrderId: Long,
        employeeId: Long,
        locationId: Long
    ): Long {
        val order = ojolDao.getOrderById(ojolOrderId)
            ?: throw IllegalArgumentException("Order Ojol #$ojolOrderId tidak ditemukan")
        if (order.linkedSaleId != null) {
            return order.linkedSaleId
        }
        val items = ojolDao.getItemsForOrder(ojolOrderId)
        require(items.isNotEmpty()) { "Order Ojol tidak memiliki item" }

        val fallbackItem = catalogDao.observeActiveItems().first().firstOrNull()
            ?: throw IllegalStateException("Katalog kosong, tidak dapat mencatat transaksi")

        val cartDrafts = items.map { oi ->
            val matchedEntity = oi.matchedItemId?.let { catalogDao.getItemById(it) } ?: fallbackItem
            CartLineDraft(
                itemId = matchedEntity.itemId,
                itemName = oi.itemName,
                quantity = oi.quantity,
                unitPrice = oi.unitPrice,
                costPrice = matchedEntity.costPrice,
                modifiersSummary = oi.modifiersSummary,
                itemNote = oi.itemNote,
                kitchenStation = oi.kitchenStation
            )
        }

        val channelLabel = DeliveryChannel.fromCode(order.channelCode).label
        val saleId = salesRepository.saveSale(
            lines = cartDrafts,
            payments = listOf(PaymentDraft(PaymentType.TRANSFER_QRIS.code, order.subtotal)),
            employeeId = employeeId,
            customerId = null,
            customerTaxable = false,
            locationId = locationId,
            saleStatus = SaleStatus.COMPLETED,
            saleType = SaleType.POS,
            comment = "Order $channelLabel #${order.shortOrderCode} (${order.customerName})",
            orderType = OrderType.DELIVERY,
            deliveryChannel = order.channelCode
        )

        ojolDao.linkSaleAndComplete(ojolOrderId = ojolOrderId, saleId = saleId)
        return saleId
    }
}
