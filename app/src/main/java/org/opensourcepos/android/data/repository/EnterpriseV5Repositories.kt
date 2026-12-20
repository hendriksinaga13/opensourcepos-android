package org.opensourcepos.android.data.repository

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import org.opensourcepos.android.data.hardware.PrinterRouter
import org.opensourcepos.android.data.local.OsposDatabase
import org.opensourcepos.android.data.local.entity.ItemEntity
import org.opensourcepos.android.data.local.entity.PromoRuleEntity
import org.opensourcepos.android.data.local.entity.SelfOrderEntity
import org.opensourcepos.android.data.local.entity.SelfOrderItemEntity
import org.opensourcepos.android.data.local.entity.StaffShiftEntity
import org.opensourcepos.android.data.local.entity.TableReservationEntity
import org.opensourcepos.android.data.local.entity.WaitingListEntity
import org.opensourcepos.android.domain.calculator.CulinaryAnalyticsCalculator
import org.opensourcepos.android.domain.calculator.IngredientAvailability
import org.opensourcepos.android.domain.calculator.MenuEngineeringItem
import org.opensourcepos.android.domain.calculator.MenuPerformanceInput
import org.opensourcepos.android.domain.calculator.PromoCartLineInput
import org.opensourcepos.android.domain.calculator.PromoEngineCalculator
import org.opensourcepos.android.domain.calculator.PromoEvaluationResult
import org.opensourcepos.android.domain.calculator.PromoRuleInput
import org.opensourcepos.android.domain.calculator.ReservationCalculator
import org.opensourcepos.android.domain.calculator.StaffShiftCalculator
import org.opensourcepos.android.domain.calculator.TaxAndDiscountCalculator
import org.opensourcepos.android.domain.model.DinnerTableStatus
import org.opensourcepos.android.domain.model.ItemKind
import org.opensourcepos.android.domain.model.OrderType
import org.opensourcepos.android.domain.model.PromoType
import org.opensourcepos.android.domain.model.ReservationStatus
import org.opensourcepos.android.domain.model.SaleStatus
import org.opensourcepos.android.domain.model.SaleType
import org.opensourcepos.android.domain.model.SelfOrderStatus
import org.opensourcepos.android.domain.model.WaitingListStatus
import java.util.Calendar

// ==================== 1. SELF-ORDER REPOSITORY ====================

data class SelfOrderWithItems(
    val order: SelfOrderEntity,
    val items: List<SelfOrderItemEntity>
)

data class SelfOrderSubmitLine(
    val itemId: Long,
    val quantity: Double,
    val itemNote: String = ""
)

class SelfOrderRepository(
    private val db: OsposDatabase,
    private val configRepository: ConfigRepository,
    private val dinnerTableRepository: DinnerTableRepository,
    private val salesRepository: SalesRepository,
    private val kdsRepository: KdsRepository,
    private val printerRouter: PrinterRouter? = null
) {
    private val selfOrderDao = db.selfOrderDao()
    private val catalogDao = db.catalogDao()

    fun observeOrdersWithItems(): Flow<List<SelfOrderWithItems>> =
        combine(selfOrderDao.observeAllOrders(), selfOrderDao.observeAllOrderItems()) { orders, allItems ->
            val grouped = allItems.groupBy { it.selfOrderId }
            orders.map { o -> SelfOrderWithItems(o, grouped[o.selfOrderId].orEmpty()) }
        }

    fun buildTableOrderUrl(lanIp: String, port: Int, cloudUrl: String, tableId: Long): String {
        val base = cloudUrl.trim().trimEnd('/').ifBlank { "http://$lanIp:$port" }
        return "$base/table/$tableId"
    }

    suspend fun submitCustomerOrder(
        tableId: Long,
        customerName: String,
        orderNote: String,
        lines: List<SelfOrderSubmitLine>,
        employeeId: Long = 1L,
        cashierName: String = "Self-Order",
        locationId: Long = 1L
    ): Long {
        require(lines.isNotEmpty()) { "Pesanan tidak boleh kosong" }
        val table = dinnerTableRepository.getTableById(tableId)
            ?: throw IllegalArgumentException("Meja #$tableId tidak ditemukan")

        val resolvedItems = lines.mapNotNull { line ->
            val item = catalogDao.getItemById(line.itemId) ?: return@mapNotNull null
            SelfOrderItemEntity(
                selfOrderId = 0L,
                itemId = item.itemId,
                itemName = item.name,
                quantity = line.quantity.coerceAtLeast(1.0),
                unitPrice = item.unitPrice,
                itemNote = line.itemNote.trim(),
                kitchenStation = item.kitchenStation
            )
        }
        require(resolvedItems.isNotEmpty()) { "Menu pilihan tidak valid" }
        val subtotal = TaxAndDiscountCalculator.roundMoney(
            resolvedItems.sumOf { it.unitPrice * it.quantity }
        )

        val orderId = db.withTransaction {
            val id = selfOrderDao.insertOrder(
                SelfOrderEntity(
                    tableId = table.dinnerTableId,
                    tableName = table.name,
                    customerName = customerName.trim().ifBlank { "Tamu ${table.name}" },
                    orderNote = orderNote.trim(),
                    status = SelfOrderStatus.PENDING_APPROVAL.code,
                    subtotal = subtotal
                )
            )
            selfOrderDao.insertOrderItems(resolvedItems.map { it.copy(selfOrderId = id) })
            id
        }

        val cfg = configRepository.getStoreConfig()
        if (cfg.selfOrderAutoApprove) {
            approveOrder(orderId, employeeId, cashierName, locationId)
        }
        return orderId
    }

    /**
     * Menyetujui pesanan QR Self-Order -> otomatis menambah ke Open Tab meja (SUSPENDED)
     * dan mengirim tiket ke KDS Multi-Station (Dapur & Bar) + cetak KOT.
     */
    suspend fun approveOrder(
        selfOrderId: Long,
        employeeId: Long,
        cashierName: String,
        locationId: Long
    ): Long {
        val order = selfOrderDao.getOrderById(selfOrderId)
            ?: throw IllegalArgumentException("Self-Order #$selfOrderId tidak ditemukan")
        if (order.status == SelfOrderStatus.APPROVED.code && order.linkedSaleId != null) {
            return order.linkedSaleId
        }
        val items = selfOrderDao.getItemsForOrder(selfOrderId)
        require(items.isNotEmpty()) { "Item pesanan kosong" }

        val saleId = appendItemsToTableOpenTabAndKds(
            tableId = order.tableId,
            tableName = order.tableName,
            newItems = items.map {
                CartLineDraft(
                    itemId = it.itemId,
                    itemName = it.itemName,
                    quantity = it.quantity,
                    unitPrice = it.unitPrice,
                    costPrice = catalogDao.getItemById(it.itemId)?.costPrice ?: 0.0,
                    itemNote = it.itemNote,
                    kitchenStation = it.kitchenStation
                )
            },
            employeeId = employeeId,
            cashierName = cashierName,
            locationId = locationId,
            orderNote = "QR Self-Order (${order.customerName}) ${order.orderNote}".trim()
        )
        selfOrderDao.updateStatusAndSale(selfOrderId, SelfOrderStatus.APPROVED.code, saleId)
        return saleId
    }

    suspend fun rejectOrder(selfOrderId: Long) {
        selfOrderDao.updateStatusAndSale(selfOrderId, SelfOrderStatus.REJECTED.code, null)
    }

    /**
     * Helper terpadu untuk QR Self-Order & Waiter Handheld:
     * Menggabungkan item baru ke Open Tab meja yang sudah ada (atau membuat Open Tab baru)
     * lalu otomatis mengirim delta item ke KDS Dapur/Bar & Printer KOT.
     */
    suspend fun appendItemsToTableOpenTabAndKds(
        tableId: Long,
        tableName: String,
        newItems: List<CartLineDraft>,
        employeeId: Long,
        cashierName: String,
        locationId: Long,
        orderNote: String
    ): Long {
        val existingSuspended = salesRepository.observeSuspendedSales().first()
            .firstOrNull { it.dinnerTableId == tableId }

        val mergedDrafts = if (existingSuspended != null) {
            val prevItems = db.salesDao().getSaleItems(existingSuspended.saleId).map { si ->
                CartLineDraft(
                    itemId = si.itemId,
                    itemName = si.itemName,
                    quantity = kotlin.math.abs(si.quantityPurchased),
                    unitPrice = si.itemUnitPrice,
                    costPrice = si.itemCostPrice,
                    modifiersSummary = si.modifiersSummary,
                    itemNote = si.itemNote,
                    kitchenStation = catalogDao.getItemById(si.itemId)?.kitchenStation ?: "KITCHEN"
                )
            }
            prevItems + newItems
        } else {
            newItems
        }

        val saleId = salesRepository.saveSale(
            lines = mergedDrafts,
            payments = emptyList(),
            employeeId = employeeId,
            customerId = existingSuspended?.customerId,
            customerTaxable = true,
            locationId = locationId,
            saleStatus = SaleStatus.SUSPENDED,
            saleType = SaleType.POS,
            comment = orderNote,
            replacingSuspendedSaleId = existingSuspended?.saleId,
            dinnerTableId = tableId,
            orderType = OrderType.DINE_IN
        )

        val tickets = kdsRepository.dispatchMultiStationDeltaKot(
            saleId = saleId,
            dinnerTableName = tableName,
            cashierName = cashierName,
            orderType = OrderType.DINE_IN,
            cartLines = mergedDrafts,
            orderNote = orderNote
        )
        tickets.forEach { t -> runCatching { printerRouter?.printKot(t) } }
        return saleId
    }
}

// ==================== 2. WAITING LIST REPOSITORY ====================

class WaitingListRepository(
    private val db: OsposDatabase,
    private val dinnerTableRepository: DinnerTableRepository
) {
    private val dao = db.waitingListDao()

    fun observeActiveWaitlist(): Flow<List<WaitingListEntity>> = dao.observeActiveWaitlist()

    fun observeAllWaitlist(): Flow<List<WaitingListEntity>> = dao.observeAllWaitlist()

    suspend fun addGuest(
        guestName: String,
        phoneNumber: String,
        partySize: Int,
        preferredArea: String = "Indoor",
        note: String = ""
    ): WaitingListEntity {
        require(guestName.isNotBlank()) { "Nama tamu wajib diisi" }
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        val seq = dao.countSince(cal.timeInMillis) + 1
        val code = CulinaryAnalyticsCalculator.formatQueueCode(seq)
        val entry = WaitingListEntity(
            queueCode = code,
            guestName = guestName.trim(),
            phoneNumber = phoneNumber.trim(),
            partySize = partySize.coerceIn(1, 30),
            preferredArea = preferredArea.trim().ifBlank { "Indoor" },
            note = note.trim(),
            status = WaitingListStatus.WAITING.code
        )
        val id = dao.insertEntry(entry)
        return entry.copy(waitlistId = id)
    }

    suspend fun markCalled(waitlistId: Long) =
        dao.updateStatus(waitlistId, WaitingListStatus.CALLED.code)

    suspend fun cancelEntry(waitlistId: Long) =
        dao.updateStatus(waitlistId, WaitingListStatus.CANCELED.code)

    suspend fun seatGuest(waitlistId: Long, tableId: Long) = db.withTransaction {
        dao.seatGuest(waitlistId, tableId)
        dinnerTableRepository.setStatus(tableId, DinnerTableStatus.OCCUPIED)
    }
}

// ==================== 3. CULINARY ANALYTICS & BOM SMART STOCK REPOSITORY ====================

data class LowStockIngredientItem(
    val item: ItemEntity,
    val currentStock: Double
)

class CulinaryAnalyticsRepository(private val db: OsposDatabase) {
    private val catalogDao = db.catalogDao()
    private val recipeDao = db.recipeDao()
    private val salesDao = db.salesDao()

    /**
     * Menghitung peta <menuItemId -> estimasi sisa porsi> berdasarkan stok bahan baku BOM.
     */
    suspend fun computePortionAvailabilityMap(locationId: Long): Map<Long, Int> {
        val allItems = catalogDao.observeItemsWithStock(locationId).first()
        val stockById = allItems.associate { it.item.itemId to it.stockQuantity }
        val result = linkedMapOf<Long, Int>()
        for (entry in allItems) {
            if (entry.item.itemKind != ItemKind.MENU_ITEM.code) continue
            val recipe = recipeDao.getRecipeForMenu(entry.item.itemId)
            if (recipe.isEmpty()) continue
            val avail = recipe.map { comp ->
                IngredientAvailability(
                    ingredientItemId = comp.ingredientItemId,
                    ingredientName = comp.ingredientName,
                    availableQuantity = stockById[comp.ingredientItemId] ?: 0.0,
                    requiredPerPortion = comp.quantityRequired
                )
            }
            CulinaryAnalyticsCalculator.estimateAvailablePortions(avail)?.let { portions ->
                result[entry.item.itemId] = portions
            }
        }
        return result
    }

    suspend fun getLowStockIngredients(locationId: Long): List<LowStockIngredientItem> {
        val allItems = catalogDao.observeItemsWithStock(locationId).first()
        return allItems
            .filter {
                it.item.itemKind == ItemKind.INGREDIENT.code &&
                    it.stockQuantity <= it.item.reorderLevel.coerceAtLeast(1.0)
            }
            .map { LowStockIngredientItem(it.item, it.stockQuantity) }
            .sortedBy { it.currentStock }
    }

    suspend fun getMenuEngineeringReport(locationId: Long): List<MenuEngineeringItem> {
        val allItems = catalogDao.observeItemsWithStock(locationId).first()
            .filter { it.item.itemKind == ItemKind.MENU_ITEM.code }
        val completedSales = salesDao.observeRecentCompletedSales().first()
        val qtySoldByItem = mutableMapOf<Long, Double>()
        for (sale in completedSales) {
            salesDao.getSaleItems(sale.saleId).forEach { si ->
                qtySoldByItem[si.itemId] = (qtySoldByItem[si.itemId] ?: 0.0) + si.quantityPurchased
            }
        }
        val inputs = allItems.map { entry ->
            MenuPerformanceInput(
                itemId = entry.item.itemId,
                itemName = entry.item.name,
                category = entry.item.category,
                quantitySold = qtySoldByItem[entry.item.itemId] ?: 0.0,
                unitPrice = entry.item.unitPrice,
                foodCost = entry.item.costPrice
            )
        }
        return CulinaryAnalyticsCalculator.classifyMenuEngineering(inputs)
    }
}

// ==================== 4. RESERVATION REPOSITORY ====================

class ReservationRepository(
    private val db: OsposDatabase,
    private val dinnerTableRepository: DinnerTableRepository
) {
    private val dao = db.reservationDao()

    fun observeUpcomingReservations(): Flow<List<TableReservationEntity>> =
        dao.observeUpcomingReservations()

    fun observeAllReservations(): Flow<List<TableReservationEntity>> =
        dao.observeAllReservations()

    suspend fun createReservation(
        tableId: Long,
        guestName: String,
        phoneNumber: String,
        partySize: Int,
        reservationTimeMillis: Long,
        durationMinutes: Int = 120,
        depositAmount: Double = 0.0,
        depositPaymentType: String = "Transfer/QRIS",
        note: String = ""
    ): Long {
        require(guestName.isNotBlank()) { "Nama tamu reservasi wajib diisi" }
        val table = dinnerTableRepository.getTableById(tableId)
            ?: throw IllegalArgumentException("Meja tidak ditemukan")
        val existing = dao.getActiveForTable(tableId)
        val conflict = existing.firstOrNull {
            ReservationCalculator.hasTimeOverlap(
                it.reservationTime, it.durationMinutes,
                reservationTimeMillis, durationMinutes
            )
        }
        require(conflict == null) {
            "Jadwal bentrok dengan reservasi ${conflict!!.guestName} di ${table.name}"
        }
        return dao.insertReservation(
            TableReservationEntity(
                tableId = tableId,
                tableName = table.name,
                guestName = guestName.trim(),
                phoneNumber = phoneNumber.trim(),
                partySize = partySize.coerceIn(1, 30),
                reservationTime = reservationTimeMillis,
                durationMinutes = durationMinutes.coerceIn(30, 480),
                depositAmount = depositAmount.coerceAtLeast(0.0),
                depositPaymentType = depositPaymentType,
                status = ReservationStatus.CONFIRMED.code,
                note = note.trim()
            )
        )
    }

    suspend fun checkInReservation(reservationId: Long): TableReservationEntity = db.withTransaction {
        val res = dao.getById(reservationId)
            ?: throw IllegalArgumentException("Reservasi #$reservationId tidak ditemukan")
        dao.updateStatus(reservationId, ReservationStatus.CHECKED_IN.code)
        dinnerTableRepository.setStatus(res.tableId, DinnerTableStatus.OCCUPIED)
        res.copy(status = ReservationStatus.CHECKED_IN.code)
    }

    suspend fun updateStatus(reservationId: Long, status: ReservationStatus) {
        dao.updateStatus(reservationId, status.code)
    }
}

// ==================== 5. PROMO & VOUCHER REPOSITORY ====================

class PromoRepository(private val db: OsposDatabase) {
    private val dao = db.promoDao()

    fun observePromos(): Flow<List<PromoRuleEntity>> = dao.observePromos()

    suspend fun savePromo(promo: PromoRuleEntity): Long {
        require(promo.name.isNotBlank()) { "Nama promo wajib diisi" }
        return dao.upsertPromo(promo)
    }

    suspend fun setActive(promoId: Long, active: Boolean) =
        dao.setActive(promoId, if (active) 1 else 0)

    suspend fun deletePromo(promoId: Long) = dao.softDelete(promoId)

    suspend fun evaluateBestAutoPromo(
        lines: List<PromoCartLineInput>,
        currentHourOfDay: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    ): PromoEvaluationResult? {
        val active = dao.getActivePromos().map { it.toInput() }
        return PromoEngineCalculator.evaluateBestAutoPromo(lines, active, currentHourOfDay)
    }

    suspend fun evaluateVoucherCode(cartSubtotal: Double, code: String): PromoEvaluationResult? {
        val active = dao.getActivePromos().map { it.toInput() }
        return PromoEngineCalculator.evaluateVoucherCode(cartSubtotal, code, active)
    }

    private fun PromoRuleEntity.toInput() = PromoRuleInput(
        promoId = promoId,
        name = name,
        promoType = PromoType.fromCode(promoType),
        voucherCode = voucherCode,
        discountPercent = discountPercent,
        discountAmount = discountAmount,
        minSpend = minSpend,
        startHour = startHour,
        endHour = endHour,
        buyQty = buyQty,
        freeQty = freeQty,
        targetCategory = targetCategory,
        active = active == 1
    )
}

// ==================== 6. STAFF SHIFT & TIPS REPOSITORY ====================

class StaffShiftRepository(private val db: OsposDatabase) {
    private val dao = db.staffShiftDao()

    fun observeActiveShifts(): Flow<List<StaffShiftEntity>> = dao.observeActiveShifts()

    fun observeRecentShifts(): Flow<List<StaffShiftEntity>> = dao.observeRecentShifts()

    suspend fun clockIn(employeeId: Long, employeeName: String, note: String = ""): Long {
        val active = dao.getActiveShiftForEmployee(employeeId)
        require(active == null) { "$employeeName sudah Clock-In sebelumnya" }
        return dao.insertShift(
            StaffShiftEntity(
                employeeId = employeeId,
                employeeName = employeeName,
                note = note.trim()
            )
        )
    }

    suspend fun clockOut(shiftId: Long, nowMillis: Long = System.currentTimeMillis()): Long {
        val shift = dao.getShiftById(shiftId)
            ?: throw IllegalArgumentException("Shift #$shiftId tidak ditemukan")
        val mins = StaffShiftCalculator.calculateDurationMinutes(shift.clockIn, nowMillis)
        dao.clockOut(shiftId, nowMillis, mins)
        return mins
    }

    suspend fun distributeTipsForToday(totalTipsPool: Double): Map<Long, Double> = db.withTransaction {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        val shifts = dao.getShiftsSince(cal.timeInMillis)
        val now = System.currentTimeMillis()
        val staffMins = shifts.map { s ->
            val mins = if (s.durationMinutes > 0L) s.durationMinutes
            else StaffShiftCalculator.calculateDurationMinutes(s.clockIn, now).coerceAtLeast(1L)
            s.shiftId to mins
        }
        val shares = StaffShiftCalculator.distributeTipsByMinutes(totalTipsPool, staffMins)
        shares.forEach { (sid, amount) -> dao.updateTipsShare(sid, amount) }
        shares
    }
}
