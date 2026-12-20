package org.opensourcepos.android.data.repository

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import org.opensourcepos.android.data.local.OsposDatabase
import org.opensourcepos.android.data.local.entity.InventoryEntity
import org.opensourcepos.android.data.local.entity.ItemQuantityEntity
import org.opensourcepos.android.data.local.entity.KotItemEntity
import org.opensourcepos.android.data.local.entity.KotTicketEntity
import org.opensourcepos.android.data.local.entity.ReceivableEntity
import org.opensourcepos.android.data.local.entity.ReceivablePaymentEntity
import org.opensourcepos.android.data.local.entity.StockOpnameEntity
import org.opensourcepos.android.data.local.entity.StockOpnameItemEntity
import org.opensourcepos.android.data.local.entity.StockTransferEntity
import org.opensourcepos.android.data.local.entity.StockTransferItemEntity
import org.opensourcepos.android.domain.calculator.KotLineItem
import org.opensourcepos.android.domain.calculator.KotTicketData
import org.opensourcepos.android.domain.calculator.TaxAndDiscountCalculator
import org.opensourcepos.android.domain.model.OpnameStatus
import org.opensourcepos.android.domain.model.ReceivableStatus
import org.opensourcepos.android.domain.model.TransferStatus

// ==================== 1. STOCK TRANSFER REPOSITORY ====================

data class TransferLineInput(
    val itemId: Long,
    val itemName: String,
    val quantity: Double
)

class StockTransferRepository(private val db: OsposDatabase) {
    private val transferDao = db.stockTransferDao()
    private val catalogDao = db.catalogDao()

    fun observeTransfers(): Flow<List<StockTransferEntity>> = transferDao.observeTransfers()

    suspend fun getTransferItems(transferId: Long): List<StockTransferItemEntity> =
        transferDao.getTransferItems(transferId)

    suspend fun createTransfer(
        fromLocationId: Long,
        toLocationId: Long,
        items: List<TransferLineInput>,
        employeeId: Long,
        completeImmediately: Boolean,
        note: String = ""
    ): Long = db.withTransaction {
        require(fromLocationId != toLocationId) { "Lokasi asal dan tujuan tidak boleh sama" }
        require(items.isNotEmpty()) { "Pilih minimal 1 produk untuk ditransfer" }

        val now = System.currentTimeMillis()
        val initialStatus = if (completeImmediately) TransferStatus.RECEIVED.code else TransferStatus.IN_TRANSIT.code
        val transferId = transferDao.insertTransfer(
            StockTransferEntity(
                fromLocationId = fromLocationId,
                toLocationId = toLocationId,
                employeeId = employeeId,
                receivedByEmployeeId = if (completeImmediately) employeeId else null,
                status = initialStatus,
                createdAt = now,
                completedAt = if (completeImmediately) now else null,
                note = note.trim()
            )
        )

        val itemEntities = items.map { line ->
            val qty = line.quantity.coerceAtLeast(0.01)
            // Deduct from source location immediately
            val srcQty = catalogDao.getItemQuantity(line.itemId, fromLocationId)?.quantity ?: 0.0
            catalogDao.upsertItemQuantity(
                ItemQuantityEntity(line.itemId, fromLocationId, srcQty - qty)
            )
            catalogDao.insertInventoryLog(
                InventoryEntity(
                    transItems = line.itemId,
                    transUser = employeeId,
                    transDate = now,
                    transComment = "Transfer Keluar #$transferId",
                    transLocation = fromLocationId,
                    transInventory = -qty
                )
            )

            // If 1-step immediate transfer, also add to destination
            if (completeImmediately) {
                val dstQty = catalogDao.getItemQuantity(line.itemId, toLocationId)?.quantity ?: 0.0
                catalogDao.upsertItemQuantity(
                    ItemQuantityEntity(line.itemId, toLocationId, dstQty + qty)
                )
                catalogDao.insertInventoryLog(
                    InventoryEntity(
                        transItems = line.itemId,
                        transUser = employeeId,
                        transDate = now,
                        transComment = "Transfer Masuk #$transferId",
                        transLocation = toLocationId,
                        transInventory = qty
                    )
                )
            }

            StockTransferItemEntity(
                transferId = transferId,
                itemId = line.itemId,
                itemName = line.itemName,
                quantity = qty
            )
        }
        transferDao.insertTransferItems(itemEntities)
        transferId
    }

    suspend fun receiveTransfer(transferId: Long, receiverEmployeeId: Long) = db.withTransaction {
        val transfer = transferDao.getTransferById(transferId)
            ?: throw IllegalArgumentException("Transfer #$transferId tidak ditemukan")
        require(transfer.status == TransferStatus.IN_TRANSIT.code) {
            "Hanya transfer berstatus Dalam Perjalanan yang dapat diterima"
        }
        val items = transferDao.getTransferItems(transferId)
        val now = System.currentTimeMillis()

        for (item in items) {
            val dstQty = catalogDao.getItemQuantity(item.itemId, transfer.toLocationId)?.quantity ?: 0.0
            catalogDao.upsertItemQuantity(
                ItemQuantityEntity(item.itemId, transfer.toLocationId, dstQty + item.quantity)
            )
            catalogDao.insertInventoryLog(
                InventoryEntity(
                    transItems = item.itemId,
                    transUser = receiverEmployeeId,
                    transDate = now,
                    transComment = "Transfer Masuk #$transferId",
                    transLocation = transfer.toLocationId,
                    transInventory = item.quantity
                )
            )
        }
        transferDao.updateTransfer(
            transfer.copy(
                status = TransferStatus.RECEIVED.code,
                receivedByEmployeeId = receiverEmployeeId,
                completedAt = now
            )
        )
    }

    suspend fun cancelTransfer(transferId: Long, employeeId: Long) = db.withTransaction {
        val transfer = transferDao.getTransferById(transferId)
            ?: throw IllegalArgumentException("Transfer #$transferId tidak ditemukan")
        require(transfer.status == TransferStatus.IN_TRANSIT.code) {
            "Hanya transfer Dalam Perjalanan yang dapat dibatalkan"
        }
        val items = transferDao.getTransferItems(transferId)
        val now = System.currentTimeMillis()

        // Return stock to source location
        for (item in items) {
            val srcQty = catalogDao.getItemQuantity(item.itemId, transfer.fromLocationId)?.quantity ?: 0.0
            catalogDao.upsertItemQuantity(
                ItemQuantityEntity(item.itemId, transfer.fromLocationId, srcQty + item.quantity)
            )
            catalogDao.insertInventoryLog(
                InventoryEntity(
                    transItems = item.itemId,
                    transUser = employeeId,
                    transDate = now,
                    transComment = "Batal Transfer #$transferId",
                    transLocation = transfer.fromLocationId,
                    transInventory = item.quantity
                )
            )
        }
        transferDao.updateTransfer(
            transfer.copy(
                status = TransferStatus.CANCELED.code,
                completedAt = now
            )
        )
    }
}

// ==================== 2. STOCK OPNAME REPOSITORY ====================

class StockOpnameRepository(private val db: OsposDatabase) {
    private val opnameDao = db.stockOpnameDao()
    private val catalogDao = db.catalogDao()

    fun observeOpnames(): Flow<List<StockOpnameEntity>> = opnameDao.observeOpnames()

    fun observeOpnameItems(opnameId: Long): Flow<List<StockOpnameItemEntity>> =
        opnameDao.observeOpnameItems(opnameId)

    suspend fun startOpnameSession(locationId: Long, employeeId: Long, note: String = ""): Long =
        db.withTransaction {
            val opnameId = opnameDao.insertOpname(
                StockOpnameEntity(
                    locationId = locationId,
                    employeeId = employeeId,
                    status = OpnameStatus.DRAFT.code,
                    note = note.trim()
                )
            )
            val snapshotItems = catalogDao.observeItemsWithStock(locationId).first()
            opnameDao.insertOpnameItems(
                snapshotItems.map { iws ->
                    StockOpnameItemEntity(
                        opnameId = opnameId,
                        itemId = iws.item.itemId,
                        itemName = iws.item.name,
                        systemQuantity = iws.stockQuantity,
                        countedQuantity = iws.stockQuantity,
                        variance = 0.0
                    )
                }
            )
            opnameId
        }

    suspend fun updateCountedQuantity(opnameId: Long, itemId: Long, countedQty: Double) {
        val opname = opnameDao.getOpnameById(opnameId) ?: return
        require(opname.status == OpnameStatus.DRAFT.code) { "Sesi opname sudah difinalisasi" }
        val existing = opnameDao.getOpnameItem(opnameId, itemId) ?: return
        val variance = TaxAndDiscountCalculator.roundMoney(countedQty - existing.systemQuantity)
        opnameDao.updateOpnameItem(
            existing.copy(countedQuantity = countedQty, variance = variance)
        )
    }

    suspend fun finalizeOpname(opnameId: Long, employeeId: Long): Int = db.withTransaction {
        val opname = opnameDao.getOpnameById(opnameId)
            ?: throw IllegalArgumentException("Sesi opname #$opnameId tidak ditemukan")
        require(opname.status == OpnameStatus.DRAFT.code) { "Sesi opname sudah difinalisasi" }

        val items = opnameDao.getOpnameItems(opnameId)
        val now = System.currentTimeMillis()
        var adjustedCount = 0

        for (line in items) {
            if (line.variance != 0.0) {
                catalogDao.upsertItemQuantity(
                    ItemQuantityEntity(line.itemId, opname.locationId, line.countedQuantity)
                )
                catalogDao.insertInventoryLog(
                    InventoryEntity(
                        transItems = line.itemId,
                        transUser = employeeId,
                        transDate = now,
                        transComment = "Stock Opname #$opnameId (Fisik: ${line.countedQuantity})",
                        transLocation = opname.locationId,
                        transInventory = line.variance
                    )
                )
                adjustedCount++
            }
        }

        opnameDao.updateOpname(
            opname.copy(
                status = OpnameStatus.FINALIZED.code,
                finalizedAt = now
            )
        )
        adjustedCount
    }
}

// ==================== 3. ACCOUNTS RECEIVABLE REPOSITORY ====================

class ReceivableRepository(private val db: OsposDatabase) {
    private val receivableDao = db.receivableDao()

    fun observeAllReceivables(): Flow<List<ReceivableEntity>> = receivableDao.observeAllReceivables()

    fun observePayments(receivableId: Long): Flow<List<ReceivablePaymentEntity>> =
        receivableDao.observePayments(receivableId)

    suspend fun getReceivableBySaleId(saleId: Long): ReceivableEntity? =
        receivableDao.getReceivableBySaleId(saleId)

    suspend fun createReceivableForSale(
        saleId: Long,
        customerId: Long?,
        invoiceNumber: String,
        totalDue: Double,
        dueDate: Long? = null
    ): Long {
        val rounded = TaxAndDiscountCalculator.roundMoney(totalDue)
        require(rounded > 0.0) { "Nominal piutang harus lebih dari 0" }
        return receivableDao.insertReceivable(
            ReceivableEntity(
                saleId = saleId,
                customerId = customerId,
                invoiceNumber = invoiceNumber,
                totalAmount = rounded,
                paidAmount = 0.0,
                remainingAmount = rounded,
                status = ReceivableStatus.UNPAID.code,
                dueDate = dueDate
            )
        )
    }

    suspend fun recordInstallmentPayment(
        receivableId: Long,
        amount: Double,
        paymentType: String,
        employeeId: Long,
        note: String = ""
    ): ReceivableEntity = db.withTransaction {
        val rec = receivableDao.getReceivableById(receivableId)
            ?: throw IllegalArgumentException("Data piutang tidak ditemukan")
        require(rec.status != ReceivableStatus.PAID.code && rec.remainingAmount > 0.0) {
            "Piutang faktur ${rec.invoiceNumber} sudah lunas"
        }
        val payAmt = TaxAndDiscountCalculator.roundMoney(amount)
        require(payAmt > 0.0) { "Nominal cicilan harus lebih dari 0" }
        require(payAmt <= rec.remainingAmount + 0.01) {
            "Nominal cicilan ($payAmt) melebihi sisa piutang (${rec.remainingAmount})"
        }

        val now = System.currentTimeMillis()
        receivableDao.insertPayment(
            ReceivablePaymentEntity(
                receivableId = receivableId,
                amount = payAmt,
                paymentType = paymentType,
                employeeId = employeeId,
                paymentTime = now,
                note = note.trim()
            )
        )

        val newPaid = TaxAndDiscountCalculator.roundMoney(rec.paidAmount + payAmt)
        val newRemaining = TaxAndDiscountCalculator.roundMoney((rec.totalAmount - newPaid).coerceAtLeast(0.0))
        val newStatus = if (newRemaining <= 0.0) ReceivableStatus.PAID.code else ReceivableStatus.PARTIAL.code

        val updated = rec.copy(
            paidAmount = newPaid,
            remainingAmount = newRemaining,
            status = newStatus,
            updatedAt = now
        )
        receivableDao.updateReceivable(updated)
        updated
    }
}

// ==================== 4. DELTA KOT REPOSITORY ====================

class KotRepository(private val db: OsposDatabase) {
    private val kotDao = db.kotDao()

    suspend fun computeDeltaLines(
        saleId: Long?,
        currentLines: List<CartLineDraft>
    ): Pair<List<KotLineItem>, Boolean> {
        if (saleId == null) {
            return currentLines.map { KotLineItem(it.itemId, it.itemName, it.quantity) } to false
        }
        val printedMap = kotDao.getTotalPrintedQtyForSale(saleId)
            .associate { it.itemId to it.totalPrinted }
        val isAddition = printedMap.isNotEmpty()
        val delta = currentLines.mapNotNull { line ->
            val alreadyPrinted = printedMap[line.itemId] ?: 0.0
            val diff = TaxAndDiscountCalculator.roundMoney(line.quantity - alreadyPrinted)
            if (diff > 0.0) KotLineItem(line.itemId, line.itemName, diff) else null
        }
        return delta to isAddition
    }

    suspend fun recordKotTicket(
        saleId: Long?,
        dinnerTableName: String?,
        cashierName: String,
        deltaItems: List<KotLineItem>,
        note: String = "",
        isAddition: Boolean = false
    ): KotTicketData = db.withTransaction {
        require(deltaItems.isNotEmpty()) { "Tidak ada item baru untuk dicetak ke dapur" }
        val now = System.currentTimeMillis()
        val kotId = kotDao.insertTicket(
            KotTicketEntity(
                saleId = saleId,
                dinnerTableName = dinnerTableName,
                cashierName = cashierName,
                printedAt = now,
                note = note.trim()
            )
        )
        kotDao.insertItems(
            deltaItems.map { item ->
                KotItemEntity(
                    kotId = kotId,
                    itemId = item.itemId,
                    itemName = item.name,
                    quantityPrinted = item.quantity
                )
            }
        )
        KotTicketData(
            kotNumber = kotId,
            dinnerTableName = dinnerTableName,
            cashierName = cashierName,
            printedAtMillis = now,
            items = deltaItems,
            orderNote = note,
            isAddition = isAddition
        )
    }
}
