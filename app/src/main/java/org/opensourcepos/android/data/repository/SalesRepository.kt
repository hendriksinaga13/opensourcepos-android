package org.opensourcepos.android.data.repository

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import org.opensourcepos.android.data.local.OsposDatabase
import org.opensourcepos.android.data.local.entity.InventoryEntity
import org.opensourcepos.android.data.local.entity.ItemQuantityEntity
import org.opensourcepos.android.data.local.entity.SaleEntity
import org.opensourcepos.android.data.local.entity.SaleItemEntity
import org.opensourcepos.android.data.local.entity.SaleItemTaxEntity
import org.opensourcepos.android.data.local.entity.SalePaymentEntity
import org.opensourcepos.android.domain.calculator.LineCalculationInput
import org.opensourcepos.android.domain.calculator.ReceiptData
import org.opensourcepos.android.domain.calculator.ReceiptLineItem
import org.opensourcepos.android.domain.calculator.ReceiptPaymentItem
import org.opensourcepos.android.domain.calculator.TaxAndDiscountCalculator
import org.opensourcepos.android.domain.calculator.TaxRateInput
import org.opensourcepos.android.domain.model.DiscountType
import org.opensourcepos.android.domain.model.SaleStatus
import org.opensourcepos.android.domain.model.SaleType

data class CartLineDraft(
    val itemId: Long,
    val itemName: String,
    val quantity: Double,
    val unitPrice: Double,
    val costPrice: Double,
    val discount: Double = 0.0,
    val discountType: DiscountType = DiscountType.PERCENT,
    val taxes: List<TaxRateInput> = emptyList()
)

data class PaymentDraft(
    val paymentType: String,
    val amount: Double
)

data class SuspendedSaleDetail(
    val sale: SaleEntity,
    val items: List<SaleItemEntity>,
    val payments: List<SalePaymentEntity>
)

class SalesRepository(
    private val db: OsposDatabase,
    private val configRepository: ConfigRepository
) {

    private val salesDao = db.salesDao()
    private val catalogDao = db.catalogDao()
    private val coreDao = db.coreDao()

    fun observeSuspendedSales(): Flow<List<SaleEntity>> = salesDao.observeSuspendedSales()

    fun observeRecentCompletedSales(): Flow<List<SaleEntity>> = salesDao.observeRecentCompletedSales()

    fun observeSalesForCustomer(customerId: Long): Flow<List<SaleEntity>> =
        salesDao.observeSalesForCustomer(customerId)

    suspend fun saveSale(
        lines: List<CartLineDraft>,
        payments: List<PaymentDraft>,
        employeeId: Long,
        customerId: Long?,
        customerTaxable: Boolean,
        locationId: Long,
        saleStatus: SaleStatus,
        saleType: SaleType,
        comment: String = "",
        replacingSuspendedSaleId: Long? = null
    ): Long = db.withTransaction {
        require(lines.isNotEmpty()) { "Keranjang belanja tidak boleh kosong" }

        val config = configRepository.getStoreConfig()
        val isReturn = saleType == SaleType.RETURN
        val signedLines = lines.map { line ->
            val signedQty = if (isReturn) -kotlin.math.abs(line.quantity) else kotlin.math.abs(line.quantity)
            line.copy(quantity = signedQty)
        }

        val calcInputs = signedLines.map { line ->
            LineCalculationInput(
                itemId = line.itemId,
                name = line.itemName,
                quantity = line.quantity,
                unitPrice = line.unitPrice,
                costPrice = line.costPrice,
                discount = line.discount,
                discountType = line.discountType,
                taxes = line.taxes,
                customerTaxable = customerTaxable
            )
        }

        val cartTotals = TaxAndDiscountCalculator.calculateCart(
            lines = calcInputs,
            payments = payments.map { it.amount },
            taxIncluded = config.taxIncluded
        )

        if (replacingSuspendedSaleId != null) {
            salesDao.deleteSaleById(replacingSuspendedSaleId)
        }

        val now = System.currentTimeMillis()
        val tempSaleId = salesDao.insertSale(
            SaleEntity(
                saleTime = now,
                customerId = customerId,
                employeeId = employeeId,
                comment = comment.trim(),
                invoiceNumber = "${config.invoicePrefix}-$now",
                saleStatus = saleStatus.code,
                saleType = saleType.code,
                subtotal = cartTotals.subtotal,
                totalDiscount = cartTotals.totalDiscount,
                totalTax = cartTotals.totalTax,
                grandTotal = cartTotals.grandTotal
            )
        )

        val saleItems = mutableListOf<SaleItemEntity>()
        val saleItemTaxes = mutableListOf<SaleItemTaxEntity>()

        signedLines.forEachIndexed { index, line ->
            val lineNum = index + 1
            val calc = TaxAndDiscountCalculator.calculateLine(calcInputs[index], config.taxIncluded)
            saleItems += SaleItemEntity(
                saleId = tempSaleId,
                itemId = line.itemId,
                line = lineNum,
                itemName = line.itemName,
                quantityPurchased = line.quantity,
                itemCostPrice = line.costPrice,
                itemUnitPrice = line.unitPrice,
                discount = line.discount,
                discountType = line.discountType.code,
                lineTotal = calc.lineTotal,
                itemLocation = locationId
            )
            calc.taxes.forEach { t ->
                saleItemTaxes += SaleItemTaxEntity(
                    saleId = tempSaleId,
                    itemId = line.itemId,
                    line = lineNum,
                    name = t.name,
                    percent = t.percent,
                    itemTaxAmount = t.amount
                )
            }

            // Deduct/return stock only for COMPLETED sales
            if (saleStatus == SaleStatus.COMPLETED) {
                val currentQty = catalogDao.getItemQuantity(line.itemId, locationId)?.quantity ?: 0.0
                val delta = -line.quantity // positive sale -> negative delta; return (-qty) -> positive delta
                catalogDao.upsertItemQuantity(
                    ItemQuantityEntity(
                        itemId = line.itemId,
                        locationId = locationId,
                        quantity = currentQty + delta
                    )
                )
                catalogDao.insertInventoryLog(
                    InventoryEntity(
                        transItems = line.itemId,
                        transUser = employeeId,
                        transDate = now,
                        transComment = if (isReturn) "Retur POS #$tempSaleId" else "Penjualan POS #$tempSaleId",
                        transLocation = locationId,
                        transInventory = delta
                    )
                )
            }
        }

        salesDao.insertSaleItems(saleItems)
        if (saleItemTaxes.isNotEmpty()) {
            salesDao.insertSaleItemTaxes(saleItemTaxes)
        }
        if (payments.isNotEmpty()) {
            salesDao.insertSalePayments(
                payments.map { p ->
                    SalePaymentEntity(
                        saleId = tempSaleId,
                        paymentType = p.paymentType,
                        paymentAmount = p.amount,
                        paymentTime = now
                    )
                }
            )
        }

        tempSaleId
    }

    suspend fun loadSuspendedSale(saleId: Long): SuspendedSaleDetail? {
        val sale = salesDao.getSaleById(saleId) ?: return null
        val items = salesDao.getSaleItems(saleId)
        val payments = salesDao.getSalePayments(saleId)
        return SuspendedSaleDetail(sale, items, payments)
    }

    suspend fun deleteSuspendedSale(saleId: Long) {
        salesDao.deleteSaleById(saleId)
    }

    suspend fun buildReceiptData(saleId: Long): ReceiptData? {
        val sale = salesDao.getSaleById(saleId) ?: return null
        val items = salesDao.getSaleItems(saleId)
        val payments = salesDao.getSalePayments(saleId)
        val config = configRepository.getStoreConfig()
        val cashier = coreDao.getPersonById(sale.employeeId)?.fullName ?: "Kasir"
        val customer = sale.customerId?.let { coreDao.getPersonById(it)?.fullName }
        val totalPaid = payments.sumOf { it.paymentAmount }
        val diff = sale.grandTotal - totalPaid

        return ReceiptData(
            companyName = config.companyName,
            companyAddress = config.address,
            companyPhone = config.phone,
            receiptHeader = config.receiptHeader,
            receiptFooter = config.receiptFooter,
            currencySymbol = config.currencySymbol,
            saleId = sale.saleId,
            invoiceNumber = sale.invoiceNumber,
            saleTimeMillis = sale.saleTime,
            cashierName = cashier,
            customerName = customer,
            saleTypeLabel = SaleType.fromCode(sale.saleType).label,
            items = items.map { item ->
                val gross = item.quantityPurchased * item.itemUnitPrice
                val disc = if (item.discountType == DiscountType.PERCENT.code) {
                    gross * item.discount / 100.0
                } else {
                    item.discount
                }
                ReceiptLineItem(
                    name = item.itemName,
                    quantity = item.quantityPurchased,
                    unitPrice = item.itemUnitPrice,
                    discountAmount = disc,
                    lineTotal = item.lineTotal
                )
            },
            subtotal = sale.subtotal,
            totalDiscount = sale.totalDiscount,
            totalTax = sale.totalTax,
            grandTotal = sale.grandTotal,
            payments = payments.map { ReceiptPaymentItem(it.paymentType, it.paymentAmount) },
            changeDue = if (diff < 0) kotlin.math.abs(diff) else 0.0,
            amountDue = if (diff > 0) diff else 0.0
        )
    }
}
