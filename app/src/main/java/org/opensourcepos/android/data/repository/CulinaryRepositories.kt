package org.opensourcepos.android.data.repository

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import org.opensourcepos.android.data.local.OsposDatabase
import org.opensourcepos.android.data.local.dao.RecipeComponentRow
import org.opensourcepos.android.data.local.entity.DeliveryChannelConfigEntity
import org.opensourcepos.android.data.local.entity.InventoryEntity
import org.opensourcepos.android.data.local.entity.ItemEntity
import org.opensourcepos.android.data.local.entity.ItemModifierGroupEntity
import org.opensourcepos.android.data.local.entity.ItemQuantityEntity
import org.opensourcepos.android.data.local.entity.ItemRecipeEntity
import org.opensourcepos.android.data.local.entity.KotItemEntity
import org.opensourcepos.android.data.local.entity.KotTicketEntity
import org.opensourcepos.android.data.local.entity.ModifierGroupEntity
import org.opensourcepos.android.data.local.entity.ModifierOptionEntity
import org.opensourcepos.android.data.local.entity.SaleEntity
import org.opensourcepos.android.data.local.entity.SaleItemEntity
import org.opensourcepos.android.domain.calculator.CulinaryPricingCalculator
import org.opensourcepos.android.domain.calculator.KotLineItem
import org.opensourcepos.android.domain.calculator.KotTicketData
import org.opensourcepos.android.domain.calculator.RecipeIngredientCost
import org.opensourcepos.android.domain.calculator.TaxAndDiscountCalculator
import org.opensourcepos.android.domain.model.DinnerTableStatus
import org.opensourcepos.android.domain.model.DiscountType
import org.opensourcepos.android.domain.model.KdsStatus
import org.opensourcepos.android.domain.model.KitchenStation
import org.opensourcepos.android.domain.model.OrderType
import org.opensourcepos.android.domain.model.SaleStatus
import org.opensourcepos.android.domain.model.SaleType

// ==================== 1. MODIFIER REPOSITORY ====================

data class ModifierGroupWithOptions(
    val group: ModifierGroupEntity,
    val options: List<ModifierOptionEntity>
)

class ModifierRepository(private val db: OsposDatabase) {
    private val modifierDao = db.modifierDao()

    fun observeGroupsWithOptions(): Flow<List<ModifierGroupWithOptions>> =
        combine(modifierDao.observeGroups(), modifierDao.observeAllOptions()) { groups, options ->
            val byGroup = options.groupBy { it.groupId }
            groups.map { g -> ModifierGroupWithOptions(g, byGroup[g.groupId].orEmpty()) }
        }

    fun observeAllItemLinks(): Flow<List<ItemModifierGroupEntity>> = modifierDao.observeAllItemLinks()

    suspend fun getGroupsWithOptionsForItem(itemId: Long): List<ModifierGroupWithOptions> {
        val groups = modifierDao.getGroupsForItem(itemId)
        return groups.map { g ->
            ModifierGroupWithOptions(g, modifierDao.getOptionsForGroup(g.groupId))
        }
    }

    suspend fun createGroup(name: String, selectionType: String, required: Boolean): Long {
        require(name.isNotBlank()) { "Nama grup modifier wajib diisi" }
        return modifierDao.insertGroup(
            ModifierGroupEntity(
                name = name.trim(),
                selectionType = selectionType,
                required = if (required) 1 else 0
            )
        )
    }

    suspend fun addOption(groupId: Long, name: String, priceDelta: Double): Long {
        require(name.isNotBlank()) { "Nama opsi modifier wajib diisi" }
        return modifierDao.insertOption(
            ModifierOptionEntity(
                groupId = groupId,
                name = name.trim(),
                priceDelta = priceDelta.coerceAtLeast(0.0)
            )
        )
    }

    suspend fun deleteGroup(groupId: Long) = modifierDao.softDeleteGroup(groupId)

    suspend fun deleteOption(optionId: Long) = modifierDao.softDeleteOption(optionId)

    suspend fun setItemModifierGroups(itemId: Long, groupIds: List<Long>) = db.withTransaction {
        modifierDao.clearGroupsForItem(itemId)
        groupIds.distinct().forEach { gid ->
            modifierDao.linkItemToGroup(ItemModifierGroupEntity(itemId = itemId, groupId = gid))
        }
    }
}

// ==================== 2. RECIPE / BOM REPOSITORY ====================

class RecipeRepository(private val db: OsposDatabase) {
    private val recipeDao = db.recipeDao()
    private val catalogDao = db.catalogDao()

    fun observeIngredients(): Flow<List<ItemEntity>> = recipeDao.observeIngredients()

    fun observeRecipeForMenu(menuItemId: Long): Flow<List<RecipeComponentRow>> =
        recipeDao.observeRecipeForMenu(menuItemId)

    suspend fun getRecipeForMenu(menuItemId: Long): List<RecipeComponentRow> =
        recipeDao.getRecipeForMenu(menuItemId)

    suspend fun upsertRecipeLine(
        menuItemId: Long,
        ingredientItemId: Long,
        quantityRequired: Double,
        unitNote: String = ""
    ) {
        require(menuItemId != ingredientItemId) { "Menu tidak boleh menjadi bahan baku dirinya sendiri" }
        require(quantityRequired > 0.0) { "Takaran bahan baku harus lebih dari 0" }
        recipeDao.upsertRecipeLine(
            ItemRecipeEntity(
                menuItemId = menuItemId,
                ingredientItemId = ingredientItemId,
                quantityRequired = quantityRequired,
                unitNote = unitNote.trim()
            )
        )
    }

    suspend fun deleteRecipeLine(menuItemId: Long, ingredientItemId: Long) =
        recipeDao.deleteRecipeLine(menuItemId, ingredientItemId)

    suspend fun calculateFoodCost(menuItemId: Long): Double {
        val rows = recipeDao.getRecipeForMenu(menuItemId)
        return CulinaryPricingCalculator.calculateRecipeFoodCost(
            rows.map { RecipeIngredientCost(it.ingredientCostPrice, it.quantityRequired) }
        )
    }

    suspend fun applyFoodCostToMenu(menuItemId: Long): Double {
        val foodCost = calculateFoodCost(menuItemId)
        recipeDao.updateItemCostPrice(menuItemId, foodCost)
        return foodCost
    }

    /**
     * Memotong (atau mengembalikan jika retur) stok bahan baku sesuai resep (BOM).
     * Mengembalikan true jika menu memiliki resep & stok bahan baku telah diproses.
     */
    suspend fun deductOrReturnIngredientsIfRecipeExists(
        menuItemId: Long,
        signedSaleQuantity: Double,
        locationId: Long,
        employeeId: Long,
        saleId: Long,
        isReturn: Boolean,
        nowMillis: Long
    ): Boolean {
        val recipe = recipeDao.getRecipeForMenu(menuItemId)
        if (recipe.isEmpty()) return false

        for (comp in recipe) {
            val delta = -(signedSaleQuantity * comp.quantityRequired)
            val current = catalogDao.getItemQuantity(comp.ingredientItemId, locationId)?.quantity ?: 0.0
            catalogDao.upsertItemQuantity(
                ItemQuantityEntity(
                    itemId = comp.ingredientItemId,
                    locationId = locationId,
                    quantity = TaxAndDiscountCalculator.roundMoney(current + delta)
                )
            )
            catalogDao.insertInventoryLog(
                InventoryEntity(
                    transItems = comp.ingredientItemId,
                    transUser = employeeId,
                    transDate = nowMillis,
                    transComment = if (isReturn) "Retur Resep POS #$saleId" else "Pemakaian Resep POS #$saleId",
                    transLocation = locationId,
                    transInventory = TaxAndDiscountCalculator.roundMoney(delta)
                )
            )
        }
        return true
    }
}

// ==================== 3. DELIVERY CHANNEL REPOSITORY ====================

class DeliveryChannelRepository(private val db: OsposDatabase) {
    private val dao = db.deliveryChannelDao()

    fun observeChannels(): Flow<List<DeliveryChannelConfigEntity>> = dao.observeChannels()

    suspend fun getChannel(code: String): DeliveryChannelConfigEntity? = dao.getChannel(code)

    suspend fun saveChannel(channel: DeliveryChannelConfigEntity) = dao.upsertChannel(channel)
}

// ==================== 4. TABLE OPERATIONS REPOSITORY (Move, Merge, Split Bill) ====================

class TableOperationsRepository(
    private val db: OsposDatabase,
    private val salesRepository: SalesRepository,
    private val dinnerTableRepository: DinnerTableRepository
) {
    private val salesDao = db.salesDao()
    private val kotDao = db.kotDao()
    private val catalogDao = db.catalogDao()

    /**
     * Memindahkan pesanan tertahan (Open Tab) dari satu meja ke meja tujuan yang kosong.
     */
    suspend fun moveTable(suspendedSaleId: Long, targetTableId: Long) = db.withTransaction {
        val sale = salesDao.getSaleById(suspendedSaleId)
            ?: throw IllegalArgumentException("Pesanan tertahan #$suspendedSaleId tidak ditemukan")
        require(sale.saleStatus == SaleStatus.SUSPENDED.code) { "Hanya pesanan tertahan yang bisa dipindah meja" }
        val targetTable = dinnerTableRepository.getTableById(targetTableId)
            ?: throw IllegalArgumentException("Meja tujuan tidak ditemukan")

        val oldTableId = sale.dinnerTableId
        salesDao.updateSaleDinnerTable(suspendedSaleId, targetTableId)
        kotDao.reassignTicketsToSale(suspendedSaleId, suspendedSaleId, targetTable.name)
        if (oldTableId != null && oldTableId != targetTableId) {
            dinnerTableRepository.setStatus(oldTableId, DinnerTableStatus.AVAILABLE)
        }
        dinnerTableRepository.setStatus(targetTableId, DinnerTableStatus.OCCUPIED)
    }

    /**
     * Menggabungkan pesanan tertahan sekunder ke pesanan utama (Gabung Meja).
     */
    suspend fun mergeTables(primarySaleId: Long, secondarySaleId: Long) = db.withTransaction {
        require(primarySaleId != secondarySaleId) { "Pilih 2 pesanan meja yang berbeda" }
        val primary = salesDao.getSaleById(primarySaleId)
            ?: throw IllegalArgumentException("Pesanan meja utama tidak ditemukan")
        val secondary = salesDao.getSaleById(secondarySaleId)
            ?: throw IllegalArgumentException("Pesanan meja kedua tidak ditemukan")
        require(primary.saleStatus == SaleStatus.SUSPENDED.code && secondary.saleStatus == SaleStatus.SUSPENDED.code) {
            "Kedua pesanan harus berstatus tertahan (Open Tab)"
        }

        val primaryItems = salesDao.getSaleItems(primarySaleId)
        val secondaryItems = salesDao.getSaleItems(secondarySaleId)
        var nextLine = (primaryItems.maxOfOrNull { it.line } ?: 0) + 1

        val mergedItems = secondaryItems.map { item ->
            item.copy(saleId = primarySaleId, line = nextLine++)
        }
        if (mergedItems.isNotEmpty()) {
            salesDao.insertSaleItems(mergedItems)
        }

        val primaryTableName = primary.dinnerTableId?.let { dinnerTableRepository.getTableById(it)?.name }
        kotDao.reassignTicketsToSale(secondarySaleId, primarySaleId, primaryTableName)

        // Update totals on primary sale
        val newSubtotal = TaxAndDiscountCalculator.roundMoney(primary.subtotal + secondary.subtotal)
        val newDiscount = TaxAndDiscountCalculator.roundMoney(primary.totalDiscount + secondary.totalDiscount)
        val newTax = TaxAndDiscountCalculator.roundMoney(primary.totalTax + secondary.totalTax)
        val newSc = TaxAndDiscountCalculator.roundMoney(primary.serviceCharge + secondary.serviceCharge)
        val newGrand = TaxAndDiscountCalculator.roundMoney(primary.grandTotal + secondary.grandTotal)
        salesDao.updateSaleTotals(primarySaleId, newSubtotal, newDiscount, newTax, newSc, newGrand)

        // Delete secondary sale & free secondary table
        salesDao.deleteSaleById(secondarySaleId)
        secondary.dinnerTableId?.let { secTableId ->
            if (secTableId != primary.dinnerTableId) {
                dinnerTableRepository.setStatus(secTableId, DinnerTableStatus.AVAILABLE)
            }
        }
    }

    /**
     * Split Bill per Item: membayar sebagian baris item dari pesanan tertahan sebagai transaksi COMPLETED,
     * sementara item sisanya tetap terbuka (SUSPENDED) di meja yang sama.
     */
    suspend fun splitBillByLineNumbers(
        suspendedSaleId: Long,
        selectedLineNumbers: Set<Int>,
        payments: List<PaymentDraft>,
        employeeId: Long,
        locationId: Long
    ): Long = db.withTransaction {
        require(selectedLineNumbers.isNotEmpty()) { "Pilih minimal 1 item untuk Split Bill" }
        val sale = salesDao.getSaleById(suspendedSaleId)
            ?: throw IllegalArgumentException("Pesanan tertahan tidak ditemukan")
        val allItems = salesDao.getSaleItems(suspendedSaleId)
        val splitItems = allItems.filter { it.line in selectedLineNumbers }
        val remainingItems = allItems.filterNot { it.line in selectedLineNumbers }
        require(splitItems.isNotEmpty()) { "Item pilihan tidak ditemukan" }

        val toCartDraft: suspend (SaleItemEntity) -> CartLineDraft = { si ->
            val taxes = catalogDao.getTaxesForItem(si.itemId)
                .map { org.opensourcepos.android.domain.calculator.TaxRateInput(it.name, it.percent) }
            CartLineDraft(
                itemId = si.itemId,
                itemName = si.itemName,
                quantity = kotlin.math.abs(si.quantityPurchased),
                unitPrice = si.itemUnitPrice,
                costPrice = si.itemCostPrice,
                discount = si.discount,
                discountType = DiscountType.fromCode(si.discountType),
                taxes = taxes,
                modifiersSummary = si.modifiersSummary,
                itemNote = si.itemNote
            )
        }

        val splitDrafts = splitItems.map { toCartDraft(it) }
        val completedSaleId = salesRepository.saveSale(
            lines = splitDrafts,
            payments = payments,
            employeeId = employeeId,
            customerId = sale.customerId,
            customerTaxable = true,
            locationId = locationId,
            saleStatus = SaleStatus.COMPLETED,
            saleType = SaleType.POS,
            comment = "Split Bill dari #${sale.saleId}",
            dinnerTableId = if (remainingItems.isEmpty()) sale.dinnerTableId else null,
            orderType = OrderType.fromCode(sale.orderType),
            deliveryChannel = sale.deliveryChannel
        )

        if (remainingItems.isEmpty()) {
            salesDao.deleteSaleById(suspendedSaleId)
            sale.dinnerTableId?.let { dinnerTableRepository.setStatus(it, DinnerTableStatus.AVAILABLE) }
        } else {
            val remainingDrafts = remainingItems.map { toCartDraft(it) }
            salesRepository.saveSale(
                lines = remainingDrafts,
                payments = emptyList(),
                employeeId = employeeId,
                customerId = sale.customerId,
                customerTaxable = true,
                locationId = locationId,
                saleStatus = SaleStatus.SUSPENDED,
                saleType = SaleType.POS,
                comment = sale.comment,
                replacingSuspendedSaleId = suspendedSaleId,
                dinnerTableId = sale.dinnerTableId,
                orderType = OrderType.fromCode(sale.orderType),
                deliveryChannel = sale.deliveryChannel
            )
        }
        completedSaleId
    }
}

// ==================== 5. KDS & MULTI-STATION ROUTING REPOSITORY ====================

data class KdsTicketWithItems(
    val ticket: KotTicketEntity,
    val items: List<KotItemEntity>
)

class KdsRepository(private val db: OsposDatabase) {
    private val kotDao = db.kotDao()
    private val catalogDao = db.catalogDao()

    fun observeActiveKdsTickets(): Flow<List<KdsTicketWithItems>> =
        combine(kotDao.observeActiveKdsTickets(), kotDao.observeAllKotItems()) { tickets, allItems ->
            val grouped = allItems.groupBy { it.kotId }
            tickets.map { t -> KdsTicketWithItems(t, grouped[t.kotId].orEmpty()) }
        }

    suspend fun advanceStatus(kotId: Long, currentStatus: KdsStatus) {
        kotDao.updateKdsStatus(kotId, currentStatus.next().code)
    }

    suspend fun setStatus(kotId: Long, status: KdsStatus) {
        kotDao.updateKdsStatus(kotId, status.code)
    }

    /**
     * Mengirim pesanan ke KDS & Delta KOT secara otomatis dipisah per stasiun (KITCHEN vs BAR).
     * Item berstasiun NONE dilewati.
     */
    suspend fun dispatchMultiStationDeltaKot(
        saleId: Long?,
        dinnerTableName: String?,
        cashierName: String,
        orderType: OrderType,
        cartLines: List<CartLineDraft>,
        orderNote: String = ""
    ): List<KotTicketData> = db.withTransaction {
        val printedMap = if (saleId != null) {
            kotDao.getTotalPrintedQtyForSale(saleId).associate { it.itemId to it.totalPrinted }
        } else {
            emptyMap()
        }
        val isAddition = printedMap.isNotEmpty()

        val stationBuckets = linkedMapOf<String, MutableList<KotLineItem>>()
        for (line in cartLines) {
            val alreadyPrinted = printedMap[line.itemId] ?: 0.0
            val diff = TaxAndDiscountCalculator.roundMoney(line.quantity - alreadyPrinted)
            if (diff <= 0.0) continue

            val station = line.kitchenStation.ifBlank {
                catalogDao.getItemById(line.itemId)?.kitchenStation ?: KitchenStation.KITCHEN.code
            }
            if (station.equals(KitchenStation.NONE.code, ignoreCase = true)) continue

            stationBuckets.getOrPut(station) { mutableListOf() }.add(
                KotLineItem(
                    itemId = line.itemId,
                    name = line.itemName,
                    quantity = diff,
                    note = line.itemNote,
                    modifiersSummary = line.modifiersSummary
                )
            )
        }

        val createdTickets = mutableListOf<KotTicketData>()
        val now = System.currentTimeMillis()
        for ((station, items) in stationBuckets) {
            val kotId = kotDao.insertTicket(
                KotTicketEntity(
                    saleId = saleId,
                    dinnerTableName = dinnerTableName,
                    cashierName = cashierName,
                    printedAt = now,
                    note = orderNote.trim(),
                    station = station,
                    kdsStatus = KdsStatus.QUEUED.code,
                    orderType = orderType.code,
                    updatedAt = now
                )
            )
            kotDao.insertItems(
                items.map { item ->
                    KotItemEntity(
                        kotId = kotId,
                        itemId = item.itemId,
                        itemName = item.name,
                        quantityPrinted = item.quantity,
                        modifiersSummary = item.modifiersSummary,
                        itemNote = item.note
                    )
                }
            )
            createdTickets += KotTicketData(
                kotNumber = kotId,
                dinnerTableName = dinnerTableName,
                cashierName = cashierName,
                printedAtMillis = now,
                items = items,
                orderNote = orderNote,
                isAddition = isAddition,
                stationLabel = KitchenStation.fromCode(station).label,
                orderTypeLabel = orderType.label
            )
        }
        createdTickets
    }
}
