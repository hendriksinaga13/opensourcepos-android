package org.opensourcepos.android.data.repository

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject
import org.opensourcepos.android.data.local.ConfigKeys
import org.opensourcepos.android.data.local.OsposDatabase
import org.opensourcepos.android.data.local.dao.ItemAttributeView
import org.opensourcepos.android.data.local.dao.KitComponentDetail
import org.opensourcepos.android.data.local.entity.AppConfigEntity
import org.opensourcepos.android.data.local.entity.AttributeDefinitionEntity
import org.opensourcepos.android.data.local.entity.AttributeLinkEntity
import org.opensourcepos.android.data.local.entity.AttributeValueEntity
import org.opensourcepos.android.data.local.entity.CustomerEntity
import org.opensourcepos.android.data.local.entity.CustomerPackageEntity
import org.opensourcepos.android.data.local.entity.CustomerPointsEntity
import org.opensourcepos.android.data.local.entity.DinnerTableEntity
import org.opensourcepos.android.data.local.entity.GiftcardEntity
import org.opensourcepos.android.data.local.entity.GiftcardTransactionEntity
import org.opensourcepos.android.data.local.entity.ItemEntity
import org.opensourcepos.android.data.local.entity.ItemKitEntity
import org.opensourcepos.android.data.local.entity.ItemKitItemEntity
import org.opensourcepos.android.data.local.entity.ItemQuantityEntity
import org.opensourcepos.android.data.local.entity.PersonEntity
import org.opensourcepos.android.data.local.entity.SyncQueueEntity
import org.opensourcepos.android.data.local.entity.TaxCategoryEntity
import org.opensourcepos.android.data.local.entity.TaxCodeEntity
import org.opensourcepos.android.data.local.entity.TaxJurisdictionEntity
import org.opensourcepos.android.data.local.entity.TaxRateEntity
import org.opensourcepos.android.data.remote.OsposApiClient
import org.opensourcepos.android.domain.calculator.RewardsCalculator
import org.opensourcepos.android.domain.calculator.TaxAndDiscountCalculator
import org.opensourcepos.android.domain.calculator.TaxRateInput
import org.opensourcepos.android.domain.model.DinnerTableStatus
import org.opensourcepos.android.domain.model.DiscountType
import org.opensourcepos.android.domain.model.KitPriceOption
import org.opensourcepos.android.domain.model.SyncQueueStatus
import org.opensourcepos.android.domain.model.TaxRoundingCode

// ==================== 1. ITEM KIT REPOSITORY ====================

data class KitComponentInput(
    val itemId: Long,
    val quantity: Double
)

class ItemKitRepository(
    private val db: OsposDatabase,
    private val taxRepository: TaxRepository
) {
    private val kitDao = db.itemKitDao()

    fun observeKits(): Flow<List<ItemKitEntity>> = kitDao.observeKits()

    fun observeAllKitItems(): Flow<List<ItemKitItemEntity>> = kitDao.observeAllKitItems()

    suspend fun getKitComponents(kitId: Long): List<KitComponentDetail> = kitDao.getKitComponents(kitId)

    suspend fun getKitByNumber(code: String): ItemKitEntity? = kitDao.getKitByNumber(code.trim())

    suspend fun saveKit(
        kit: ItemKitEntity,
        components: List<KitComponentInput>
    ): Long = db.withTransaction {
        require(kit.name.isNotBlank()) { "Nama paket tidak boleh kosong" }
        require(components.isNotEmpty()) { "Paket harus memiliki minimal 1 produk komponen" }

        val kitId = if (kit.itemKitId == 0L) {
            kitDao.insertKit(kit)
        } else {
            kitDao.updateKit(kit)
            kit.itemKitId
        }
        kitDao.deleteKitItems(kitId)
        kitDao.insertKitItems(
            components.mapIndexed { idx, comp ->
                ItemKitItemEntity(
                    itemKitId = kitId,
                    itemId = comp.itemId,
                    quantity = comp.quantity.coerceAtLeast(0.01),
                    kitSequence = idx + 1
                )
            }
        )
        kitId
    }

    suspend fun deleteKit(kitId: Long) {
        kitDao.softDeleteKit(kitId)
    }

    /**
     * Mengurai Item Kit menjadi daftar CartLineDraft untuk keranjang POS
     * sesuai opsi harga (KIT_ONLY, ITEMS_ONLY, KIT_AND_ITEMS) sehingga stok komponen
     * tetap terpotong secara akurat saat checkout.
     */
    suspend fun expandKitToCartLines(
        kitId: Long,
        customerTaxCodeId: Long?,
        defaultDiscountPercent: Double = 0.0
    ): List<CartLineDraft> {
        val kit = kitDao.getKitById(kitId) ?: return emptyList()
        val components = kitDao.getKitComponents(kitId)
        if (components.isEmpty()) return emptyList()

        val option = KitPriceOption.fromCode(kit.priceOption)
        val totalComponentsValue = components.sumOf { it.item.unitPrice * it.kitItem.quantity }
        val discountType = DiscountType.fromCode(kit.kitDiscountType)

        return components.mapIndexed { idx, comp ->
            val taxes = taxRepository.resolveTaxesForItem(
                itemId = comp.item.itemId,
                itemTaxCategoryId = comp.item.taxCategoryId,
                customerTaxCodeId = customerTaxCodeId
            )
            val effectiveUnitPrice = when (option) {
                KitPriceOption.ITEMS_ONLY -> comp.item.unitPrice
                KitPriceOption.KIT_ONLY -> {
                    if (totalComponentsValue > 0.0) {
                        val share = (comp.item.unitPrice * comp.kitItem.quantity) / totalComponentsValue
                        TaxAndDiscountCalculator.roundMoney((kit.unitPrice * share) / comp.kitItem.quantity)
                    } else if (idx == 0) {
                        TaxAndDiscountCalculator.roundMoney(kit.unitPrice / comp.kitItem.quantity)
                    } else {
                        0.0
                    }
                }
                KitPriceOption.KIT_AND_ITEMS -> {
                    val bonusPerUnit = if (idx == 0) kit.unitPrice / comp.kitItem.quantity else 0.0
                    TaxAndDiscountCalculator.roundMoney(comp.item.unitPrice + bonusPerUnit)
                }
            }

            val lineDiscount = if (kit.kitDiscount > 0.0) {
                if (discountType == DiscountType.PERCENT) kit.kitDiscount
                else if (idx == 0) kit.kitDiscount else 0.0
            } else {
                defaultDiscountPercent
            }

            CartLineDraft(
                itemId = comp.item.itemId,
                itemName = "[${kit.name}] ${comp.item.name}",
                quantity = comp.kitItem.quantity,
                unitPrice = effectiveUnitPrice,
                costPrice = comp.item.costPrice,
                discount = lineDiscount,
                discountType = if (kit.kitDiscount > 0.0) discountType else DiscountType.PERCENT,
                taxes = taxes
            )
        }
    }
}

// ==================== 2. ATTRIBUTE REPOSITORY ====================

class AttributeRepository(private val db: OsposDatabase) {
    private val attrDao = db.attributeDao()

    fun observeDefinitions(): Flow<List<AttributeDefinitionEntity>> = attrDao.observeDefinitions()

    fun observeAllValues(): Flow<List<AttributeValueEntity>> = attrDao.observeAllValues()

    suspend fun saveDefinition(
        name: String,
        type: String,
        unit: String = "",
        dropdownOptions: List<String> = emptyList()
    ): Long = db.withTransaction {
        require(name.isNotBlank()) { "Nama atribut wajib diisi" }
        val defId = attrDao.insertDefinition(
            AttributeDefinitionEntity(
                definitionName = name.trim(),
                definitionType = type,
                definitionUnit = unit.trim()
            )
        )
        dropdownOptions.map { it.trim() }.filter { it.isNotBlank() }.distinct().forEach { opt ->
            attrDao.insertValue(AttributeValueEntity(definitionId = defId, attributeValue = opt))
        }
        defId
    }

    suspend fun addDropdownValue(definitionId: Long, value: String): Long {
        val clean = value.trim()
        require(clean.isNotBlank()) { "Nilai atribut tidak boleh kosong" }
        val existing = attrDao.findValue(definitionId, clean)
        return existing?.attributeId ?: attrDao.insertValue(
            AttributeValueEntity(definitionId = definitionId, attributeValue = clean)
        )
    }

    suspend fun deleteDefinition(definitionId: Long) {
        attrDao.softDeleteDefinition(definitionId)
    }

    suspend fun getAttributesForItem(itemId: Long): List<ItemAttributeView> =
        attrDao.getAttributesForItem(itemId)

    suspend fun saveItemAttributes(itemId: Long, definitionToValue: Map<Long, String>) = db.withTransaction {
        attrDao.deleteLinksForItem(itemId)
        definitionToValue.forEach { (defId, rawVal) ->
            val value = rawVal.trim()
            if (value.isNotBlank()) {
                val existing = attrDao.findValue(defId, value)
                val attrId = existing?.attributeId ?: attrDao.insertValue(
                    AttributeValueEntity(definitionId = defId, attributeValue = value)
                )
                attrDao.insertLink(
                    AttributeLinkEntity(
                        attributeId = attrId,
                        definitionId = defId,
                        itemId = itemId
                    )
                )
            }
        }
    }

    suspend fun findItemIdsByAttribute(definitionId: Long, value: String): List<Long> =
        attrDao.getItemIdsByAttribute(definitionId, value.trim())
}

// ==================== 3. MULTI-TIER TAX REPOSITORY ====================

class TaxRepository(private val db: OsposDatabase) {
    private val taxDao = db.taxDao()
    private val catalogDao = db.catalogDao()

    fun observeCategories(): Flow<List<TaxCategoryEntity>> = taxDao.observeCategories()
    fun observeJurisdictions(): Flow<List<TaxJurisdictionEntity>> = taxDao.observeJurisdictions()
    fun observeTaxCodes(): Flow<List<TaxCodeEntity>> = taxDao.observeTaxCodes()
    fun observeTaxRates(): Flow<List<TaxRateEntity>> = taxDao.observeTaxRates()

    suspend fun addCategory(name: String, sequence: Int = 0): Long {
        require(name.isNotBlank()) { "Nama kategori pajak wajib diisi" }
        return taxDao.insertCategory(TaxCategoryEntity(taxCategory = name.trim(), taxGroupSequence = sequence))
    }

    suspend fun deleteCategory(id: Long) = taxDao.softDeleteCategory(id)

    suspend fun addJurisdiction(
        name: String,
        taxGroup: String,
        taxType: Int = 2,
        reportingAuthority: String = "",
        groupSequence: Int = 0,
        cascadeSequence: Int = 0
    ): Long {
        require(name.isNotBlank() && taxGroup.isNotBlank()) { "Nama yurisdiksi & grup pajak wajib diisi" }
        return taxDao.insertJurisdiction(
            TaxJurisdictionEntity(
                jurisdictionName = name.trim(),
                taxGroup = taxGroup.trim(),
                taxType = taxType,
                reportingAuthority = reportingAuthority.trim(),
                taxGroupSequence = groupSequence,
                cascadeSequence = cascadeSequence
            )
        )
    }

    suspend fun deleteJurisdiction(id: Long) = taxDao.softDeleteJurisdiction(id)

    suspend fun addTaxCode(code: String, name: String, city: String = "", state: String = ""): Long {
        require(code.isNotBlank() && name.isNotBlank()) { "Kode dan nama pajak wajib diisi" }
        return taxDao.insertTaxCode(
            TaxCodeEntity(
                taxCode = code.trim().uppercase(),
                taxCodeName = name.trim(),
                city = city.trim(),
                state = state.trim()
            )
        )
    }

    suspend fun deleteTaxCode(id: Long) = taxDao.softDeleteTaxCode(id)

    suspend fun addTaxRate(
        taxCodeId: Long,
        taxCategoryId: Long,
        jurisdictionId: Long,
        ratePercent: Double,
        roundingCode: TaxRoundingCode = TaxRoundingCode.HALF_UP
    ): Long {
        return taxDao.insertTaxRate(
            TaxRateEntity(
                rateTaxCodeId = taxCodeId,
                rateTaxCategoryId = taxCategoryId,
                rateJurisdictionId = jurisdictionId,
                taxRate = ratePercent.coerceAtLeast(0.0),
                taxRoundingCode = roundingCode.code
            )
        )
    }

    suspend fun deleteTaxRate(id: Long) = taxDao.deleteTaxRate(id)

    /**
     * Resolusi pajak multi-tier:
     * 1) Jika item memiliki taxCategoryId, cari tarif berdasarkan (customerTaxCodeId ?: defaultTaxCodeId, taxCategoryId).
     * 2) Jika tidak ada tarif multi-tier yang cocok, fallback ke pajak per-item Fase 1 (ospos_items_taxes).
     */
    suspend fun resolveTaxesForItem(
        itemId: Long,
        itemTaxCategoryId: Long?,
        customerTaxCodeId: Long?
    ): List<TaxRateInput> {
        if (itemTaxCategoryId != null) {
            val effectiveCodeId = customerTaxCodeId ?: taxDao.getDefaultTaxCode()?.taxCodeId
            if (effectiveCodeId != null) {
                val resolved = taxDao.resolveTaxRates(effectiveCodeId, itemTaxCategoryId)
                if (resolved.isNotEmpty()) {
                    return resolved.map { row ->
                        TaxRateInput(
                            name = "${row.taxGroup} (${row.jurisdictionName})",
                            percent = row.taxRate,
                            cascadeSequence = row.cascadeSequence,
                            roundingCode = TaxRoundingCode.fromCode(row.taxRoundingCode)
                        )
                    }
                }
            }
        }
        return catalogDao.getTaxesForItem(itemId).map { TaxRateInput(it.name, it.percent) }
    }
}

// ==================== 4. GIFTCARD REPOSITORY ====================

class GiftcardRepository(private val db: OsposDatabase) {
    private val giftcardDao = db.giftcardDao()

    fun observeGiftcards(): Flow<List<GiftcardEntity>> = giftcardDao.observeGiftcards()

    fun observeTransactions(giftcardId: Long): Flow<List<GiftcardTransactionEntity>> =
        giftcardDao.observeTransactions(giftcardId)

    suspend fun findByNumber(number: String): GiftcardEntity? = giftcardDao.getByNumber(number.trim())

    suspend fun createOrTopUpGiftcard(
        number: String,
        amount: Double,
        personId: Long? = null,
        note: String = "Saldo Awal / Top-Up"
    ): Long = db.withTransaction {
        val clean = number.trim()
        require(clean.isNotBlank()) { "Nomor giftcard wajib diisi" }
        require(amount > 0.0) { "Nominal giftcard harus lebih dari 0" }

        val existing = giftcardDao.getByNumber(clean)
        if (existing == null) {
            val newId = giftcardDao.insertGiftcard(
                GiftcardEntity(
                    giftcardNumber = clean,
                    value = amount,
                    personId = personId
                )
            )
            giftcardDao.insertTransaction(
                GiftcardTransactionEntity(
                    giftcardId = newId,
                    amountDelta = amount,
                    balanceAfter = amount,
                    note = note
                )
            )
            newId
        } else {
            val newBalance = TaxAndDiscountCalculator.roundMoney(existing.value + amount)
            giftcardDao.updateGiftcard(existing.copy(value = newBalance, personId = personId ?: existing.personId))
            giftcardDao.insertTransaction(
                GiftcardTransactionEntity(
                    giftcardId = existing.giftcardId,
                    amountDelta = amount,
                    balanceAfter = newBalance,
                    note = note
                )
            )
            existing.giftcardId
        }
    }

    suspend fun deleteGiftcard(giftcardId: Long) {
        giftcardDao.softDeleteGiftcard(giftcardId)
    }

    /**
     * Memotong (amountDelta < 0) atau mengembalikan (amountDelta > 0) saldo giftcard secara atomik.
     */
    suspend fun applyGiftcardDelta(
        giftcardNumber: String,
        amountDelta: Double,
        saleId: Long?,
        note: String
    ): Double {
        val card = giftcardDao.getByNumber(giftcardNumber.trim())
            ?: throw IllegalArgumentException("Giftcard '$giftcardNumber' tidak ditemukan")
        val newBalance = TaxAndDiscountCalculator.roundMoney(card.value + amountDelta)
        if (newBalance < 0.0) {
            throw IllegalStateException("Saldo Giftcard '${card.giftcardNumber}' tidak mencukupi (Sisa: ${card.value})")
        }
        giftcardDao.updateGiftcard(card.copy(value = newBalance))
        giftcardDao.insertTransaction(
            GiftcardTransactionEntity(
                giftcardId = card.giftcardId,
                saleId = saleId,
                amountDelta = amountDelta,
                balanceAfter = newBalance,
                note = note
            )
        )
        return newBalance
    }
}

// ==================== 5. CUSTOMER REWARDS REPOSITORY ====================

class RewardsRepository(private val db: OsposDatabase) {
    private val rewardsDao = db.rewardsDao()
    private val catalogDao = db.catalogDao()

    fun observePackages(): Flow<List<CustomerPackageEntity>> = rewardsDao.observePackages()

    fun observePointsHistory(personId: Long): Flow<List<CustomerPointsEntity>> =
        rewardsDao.observePointsHistory(personId)

    suspend fun savePackage(name: String, pointsPercent: Double, existingId: Long = 0L): Long {
        require(name.isNotBlank()) { "Nama paket reward wajib diisi" }
        val entity = CustomerPackageEntity(
            packageId = existingId,
            packageName = name.trim(),
            pointsPercent = pointsPercent.coerceIn(0.0, 100.0)
        )
        return if (existingId == 0L) rewardsDao.insertPackage(entity) else {
            rewardsDao.updatePackage(entity)
            existingId
        }
    }

    suspend fun deletePackage(packageId: Long) = rewardsDao.softDeletePackage(packageId)

    suspend fun applySaleRewards(
        customerId: Long,
        saleId: Long,
        grandTotal: Double,
        pointsRedeemed: Double,
        pointCurrencyValue: Double,
        isReturn: Boolean
    ): Pair<Double, Double> {
        val customer = catalogDao.getCustomerById(customerId)?.customer ?: return 0.0 to 0.0
        var currentPoints = customer.points

        if (pointsRedeemed > 0.0 && !isReturn) {
            if (pointsRedeemed > currentPoints + 0.001) {
                throw IllegalStateException("Saldo poin pelanggan tidak mencukupi (Saldo: $currentPoints)")
            }
            currentPoints = TaxAndDiscountCalculator.roundMoney((currentPoints - pointsRedeemed).coerceAtLeast(0.0))
            rewardsDao.insertPointsLog(
                CustomerPointsEntity(
                    personId = customerId,
                    packageId = customer.packageId,
                    saleId = saleId,
                    pointsEarned = -pointsRedeemed,
                    note = "Penukaran poin POS #$saleId"
                )
            )
        }

        val pkg = customer.packageId?.let { rewardsDao.getPackageById(it) }
        val earned = if (!isReturn && pkg != null && grandTotal > 0.0) {
            RewardsCalculator.calculateEarnedPoints(grandTotal, pkg.pointsPercent, pointCurrencyValue)
        } else {
            0.0
        }

        if (earned > 0.0) {
            currentPoints = TaxAndDiscountCalculator.roundMoney(currentPoints + earned)
            rewardsDao.insertPointsLog(
                CustomerPointsEntity(
                    personId = customerId,
                    packageId = pkg?.packageId,
                    saleId = saleId,
                    pointsEarned = earned,
                    note = "Poin transaksi POS #$saleId (${pkg?.packageName})"
                )
            )
        }

        rewardsDao.updateCustomerPoints(customerId, currentPoints)
        return earned to currentPoints
    }
}

// ==================== 6. DINNER TABLE REPOSITORY ====================

class DinnerTableRepository(private val db: OsposDatabase) {
    private val tableDao = db.dinnerTableDao()

    fun observeTables(): Flow<List<DinnerTableEntity>> = tableDao.observeTables()

    suspend fun getTableById(tableId: Long): DinnerTableEntity? = tableDao.getTableById(tableId)

    suspend fun addTable(
        name: String,
        areaName: String = "Indoor",
        shape: String = "SQUARE",
        seats: Int = 4
    ): Long {
        require(name.isNotBlank()) { "Nama meja wajib diisi" }
        val cleanArea = areaName.trim().ifBlank { "Indoor" }
        val existingInArea = tableDao.observeTables().first()
            .filter { it.areaName.equals(cleanArea, ignoreCase = true) }
            .map { it.posX to it.posY }
        val (nx, ny) = org.opensourcepos.android.domain.calculator.TableFloorLayoutCalculator
            .nextAvailableSlot(existingInArea)
        return tableDao.insertTable(
            DinnerTableEntity(
                name = name.trim(),
                status = DinnerTableStatus.AVAILABLE.code,
                areaName = cleanArea,
                shape = shape.uppercase(),
                seats = seats.coerceIn(1, 24),
                posX = nx,
                posY = ny
            )
        )
    }

    suspend fun updatePosition(tableId: Long, posX: Float, posY: Float) {
        val sx = org.opensourcepos.android.domain.calculator.TableFloorLayoutCalculator.snapToGrid(
            posX,
            maxVal = org.opensourcepos.android.domain.calculator.TableFloorLayoutCalculator.MAX_POS_X
        )
        val sy = org.opensourcepos.android.domain.calculator.TableFloorLayoutCalculator.snapToGrid(
            posY,
            maxVal = org.opensourcepos.android.domain.calculator.TableFloorLayoutCalculator.MAX_POS_Y
        )
        tableDao.updatePosition(tableId, sx, sy)
    }

    suspend fun updateMetadata(
        tableId: Long,
        name: String,
        areaName: String,
        shape: String,
        seats: Int
    ) {
        require(name.isNotBlank()) { "Nama meja wajib diisi" }
        tableDao.updateMetadata(
            tableId = tableId,
            name = name.trim(),
            areaName = areaName.trim().ifBlank { "Indoor" },
            shape = shape.uppercase(),
            seats = seats.coerceIn(1, 24)
        )
    }

    suspend fun autoArrangeArea(areaName: String? = null) = db.withTransaction {
        val allTables = tableDao.observeTables().first()
        val targetTables = if (areaName.isNullOrBlank() || areaName == "Semua") {
            allTables
        } else {
            allTables.filter { it.areaName.equals(areaName, ignoreCase = true) }
        }
        val positions = org.opensourcepos.android.domain.calculator.TableFloorLayoutCalculator
            .autoArrangePositions(targetTables.size, columns = 3)
        targetTables.forEachIndexed { idx, tbl ->
            val (px, py) = positions[idx]
            tableDao.updatePosition(tbl.dinnerTableId, px, py)
        }
    }

    suspend fun setStatus(tableId: Long, status: DinnerTableStatus) {
        tableDao.updateStatus(tableId, status.code)
    }

    suspend fun deleteTable(tableId: Long) {
        tableDao.softDeleteTable(tableId)
    }
}

// ==================== 7. SYNC REPOSITORY ====================

data class SyncRunSummary(
    val pushedCount: Int = 0,
    val failedPushCount: Int = 0,
    val pulledItems: Int = 0,
    val pulledCustomers: Int = 0,
    val errorMessage: String? = null
)

class SyncRepository(
    private val db: OsposDatabase,
    private val configRepository: ConfigRepository,
    private val apiClient: OsposApiClient
) {
    private val syncDao = db.syncDao()
    private val catalogDao = db.catalogDao()
    private val coreDao = db.coreDao()

    fun observeQueue(): Flow<List<SyncQueueEntity>> = syncDao.observeQueue()

    fun observePendingCount(): Flow<Int> = syncDao.observePendingCount()

    suspend fun enqueueSalePayload(saleId: Long, payloadJson: String) {
        syncDao.enqueue(
            SyncQueueEntity(
                entityType = "SALE",
                entityId = saleId,
                operation = "CREATE",
                payloadJson = payloadJson,
                status = SyncQueueStatus.PENDING.code
            )
        )
    }

    suspend fun retryFailed() = syncDao.retryAllFailed()

    suspend fun clearSynced() = syncDao.clearSynced()

    suspend fun testConnection(baseUrl: String, token: String): Result<String> {
        if (baseUrl.isBlank()) return Result.failure(IllegalArgumentException("URL server belum diisi"))
        return apiClient.checkHealth(baseUrl, token)
    }

    suspend fun syncNow(defaultLocationId: Long = 1L): SyncRunSummary {
        val config = configRepository.getStoreConfig()
        if (!config.syncEnabled || config.syncBaseUrl.isBlank()) {
            return SyncRunSummary(errorMessage = "Sinkronisasi belum diaktifkan atau URL server kosong")
        }

        var pushed = 0
        var failed = 0
        var pulledItemsCount = 0
        var pulledCustomersCount = 0
        var lastErr: String? = null

        // 1. Push pending/failed outbox entries
        val pending = syncDao.getPendingOrFailed()
        for (entry in pending) {
            if (entry.entityType == "SALE") {
                val res = apiClient.pushSale(config.syncBaseUrl, config.syncApiToken, entry.payloadJson)
                res.fold(
                    onSuccess = { remoteId ->
                        syncDao.updateStatus(
                            queueId = entry.queueId,
                            status = SyncQueueStatus.SYNCED.code,
                            retryCount = entry.retryCount,
                            lastError = null
                        )
                        syncDao.markSaleSynced(entry.entityId, SyncQueueStatus.SYNCED.code, remoteId)
                        pushed++
                    },
                    onFailure = { err ->
                        val msg = err.message ?: "Gagal mengirim data"
                        syncDao.updateStatus(
                            queueId = entry.queueId,
                            status = SyncQueueStatus.FAILED.code,
                            retryCount = entry.retryCount + 1,
                            lastError = msg
                        )
                        syncDao.markSaleSynced(entry.entityId, SyncQueueStatus.FAILED.code, null)
                        failed++
                        lastErr = msg
                    }
                )
            }
        }

        // 2. Pull master items
        apiClient.pullItems(config.syncBaseUrl, config.syncApiToken, config.syncLastSuccess).fold(
            onSuccess = { remoteItems ->
                db.withTransaction {
                    for (r in remoteItems) {
                        val existing = r.itemNumber?.let { catalogDao.getItemByBarcode(it) }
                        val itemId = if (existing != null) {
                            catalogDao.updateItem(
                                existing.copy(
                                    name = r.name,
                                    category = r.category,
                                    description = r.description,
                                    costPrice = r.costPrice,
                                    unitPrice = r.unitPrice,
                                    reorderLevel = r.reorderLevel
                                )
                            )
                            existing.itemId
                        } else {
                            catalogDao.insertItem(
                                ItemEntity(
                                    name = r.name,
                                    category = r.category,
                                    itemNumber = r.itemNumber,
                                    description = r.description,
                                    costPrice = r.costPrice,
                                    unitPrice = r.unitPrice,
                                    reorderLevel = r.reorderLevel
                                )
                            )
                        }
                        if (r.stockQuantity != null) {
                            catalogDao.upsertItemQuantity(
                                ItemQuantityEntity(itemId = itemId, locationId = defaultLocationId, quantity = r.stockQuantity)
                            )
                        }
                        pulledItemsCount++
                    }
                }
            },
            onFailure = { err -> lastErr = err.message ?: lastErr }
        )

        // 3. Pull master customers
        apiClient.pullCustomers(config.syncBaseUrl, config.syncApiToken, config.syncLastSuccess).fold(
            onSuccess = { remoteCustomers ->
                db.withTransaction {
                    for (rc in remoteCustomers) {
                        val personId = coreDao.insertPerson(
                            PersonEntity(
                                firstName = rc.firstName,
                                lastName = rc.lastName,
                                phoneNumber = rc.phone,
                                email = rc.email,
                                address1 = rc.address
                            )
                        )
                        catalogDao.insertCustomer(
                            CustomerEntity(
                                personId = personId,
                                companyName = rc.companyName,
                                accountNumber = rc.accountNumber,
                                taxable = if (rc.taxable) 1 else 0,
                                discountPercent = rc.discountPercent,
                                points = rc.points
                            )
                        )
                        pulledCustomersCount++
                    }
                }
            },
            onFailure = { err -> lastErr = err.message ?: lastErr }
        )

        if (lastErr == null) {
            coreDao.upsertConfig(listOf(AppConfigEntity(ConfigKeys.SYNC_LAST_SUCCESS, System.currentTimeMillis().toString())))
        }

        return SyncRunSummary(
            pushedCount = pushed,
            failedPushCount = failed,
            pulledItems = pulledItemsCount,
            pulledCustomers = pulledCustomersCount,
            errorMessage = lastErr
        )
    }

    companion object {
        fun buildSalePayloadJson(
            saleId: Long,
            invoiceNumber: String?,
            saleTime: Long,
            employeeId: Long,
            customerId: Long?,
            dinnerTableId: Long?,
            subtotal: Double,
            totalDiscount: Double,
            totalTax: Double,
            grandTotal: Double,
            lines: List<CartLineDraft>,
            payments: List<PaymentDraft>
        ): String {
            val root = JSONObject().apply {
                put("local_sale_id", saleId)
                put("invoice_number", invoiceNumber ?: "POS-$saleId")
                put("sale_time", saleTime)
                put("employee_id", employeeId)
                if (customerId != null) put("customer_id", customerId)
                if (dinnerTableId != null) put("dinner_table_id", dinnerTableId)
                put("subtotal", subtotal)
                put("total_discount", totalDiscount)
                put("total_tax", totalTax)
                put("grand_total", grandTotal)
                put("items", JSONArray().apply {
                    lines.forEach { l ->
                        put(JSONObject().apply {
                            put("item_id", l.itemId)
                            put("name", l.itemName)
                            put("quantity", l.quantity)
                            put("unit_price", l.unitPrice)
                            put("discount", l.discount)
                        })
                    }
                })
                put("payments", JSONArray().apply {
                    payments.forEach { p ->
                        put(JSONObject().apply {
                            put("payment_type", p.paymentType)
                            put("amount", p.amount)
                        })
                    }
                })
            }
            return root.toString()
        }
    }
}
