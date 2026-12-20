package org.opensourcepos.android.data.repository

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import org.opensourcepos.android.data.local.OsposDatabase
import org.opensourcepos.android.data.local.entity.InventoryEntity
import org.opensourcepos.android.data.local.entity.ItemQuantityEntity
import org.opensourcepos.android.data.local.entity.ReceivingEntity
import org.opensourcepos.android.data.local.entity.ReceivingItemEntity
import org.opensourcepos.android.domain.model.ReceivingMode

data class ReceivingLineDraft(
    val itemId: Long,
    val itemName: String,
    val quantity: Double,
    val costPrice: Double,
    val unitPrice: Double,
    val discountPercent: Double = 0.0
)

class ReceivingRepository(private val db: OsposDatabase) {

    private val receivingDao = db.receivingDao()
    private val catalogDao = db.catalogDao()

    fun observeRecentReceivings(): Flow<List<ReceivingEntity>> =
        receivingDao.observeRecentReceivings()

    suspend fun saveReceiving(
        lines: List<ReceivingLineDraft>,
        supplierId: Long?,
        employeeId: Long,
        locationId: Long,
        mode: ReceivingMode,
        paymentType: String,
        reference: String,
        comment: String
    ): Long = db.withTransaction {
        require(lines.isNotEmpty()) { "Daftar barang penerimaan tidak boleh kosong" }
        val now = System.currentTimeMillis()
        val isReturn = mode == ReceivingMode.RETURN

        val totalAmount = lines.sumOf { line ->
            val signedQty = if (isReturn) -kotlin.math.abs(line.quantity) else kotlin.math.abs(line.quantity)
            val gross = signedQty * line.costPrice
            gross * (1.0 - line.discountPercent.coerceIn(0.0, 100.0) / 100.0)
        }

        val receivingId = receivingDao.insertReceiving(
            ReceivingEntity(
                receivingTime = now,
                supplierId = supplierId,
                employeeId = employeeId,
                comment = comment.trim(),
                paymentType = paymentType,
                reference = reference.trim(),
                mode = mode.code,
                totalAmount = totalAmount
            )
        )

        val receivingItems = mutableListOf<ReceivingItemEntity>()
        lines.forEachIndexed { index, line ->
            val signedQty = if (isReturn) -kotlin.math.abs(line.quantity) else kotlin.math.abs(line.quantity)
            receivingItems += ReceivingItemEntity(
                receivingId = receivingId,
                itemId = line.itemId,
                line = index + 1,
                itemName = line.itemName,
                quantityPurchased = signedQty,
                itemCostPrice = line.costPrice,
                itemUnitPrice = line.unitPrice,
                discountPercent = line.discountPercent,
                itemLocation = locationId
            )

            // Update item stock quantity atomically
            val currentQty = catalogDao.getItemQuantity(line.itemId, locationId)?.quantity ?: 0.0
            catalogDao.upsertItemQuantity(
                ItemQuantityEntity(
                    itemId = line.itemId,
                    locationId = locationId,
                    quantity = currentQty + signedQty
                )
            )
            catalogDao.insertInventoryLog(
                InventoryEntity(
                    transItems = line.itemId,
                    transUser = employeeId,
                    transDate = now,
                    transComment = if (isReturn) "Retur Pemasok #$receivingId" else "Penerimaan #$receivingId",
                    transLocation = locationId,
                    transInventory = signedQty
                )
            )
        }

        receivingDao.insertReceivingItems(receivingItems)
        receivingId
    }
}
