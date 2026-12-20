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
    val taxes: List<TaxRateInput> = emptyList(),
    val modifiersSummary: String = "",
    val itemNote: String = "",
    val kitchenStation: String = "KITCHEN"
)

data class PaymentDraft(
    val paymentType: String,
    val amount: Double,
    val giftcardNumber: String? = null,
    val rewardPointsUsed: Double = 0.0
)

data class SuspendedSaleDetail(
    val sale: SaleEntity,
    val items: List<SaleItemEntity>,
    val payments: List<SalePaymentEntity>
)

class SalesRepository(
    private val db: OsposDatabase,
    private val configRepository: ConfigRepository,
    private val giftcardRepository: GiftcardRepository = GiftcardRepository(db),
    private val rewardsRepository: RewardsRepository = RewardsRepository(db),
    private val dinnerTableRepository: DinnerTableRepository = DinnerTableRepository(db),
    private val syncRepository: SyncRepository? = null,
    private val receivableRepository: ReceivableRepository = ReceivableRepository(db),
    private val recipeRepository: RecipeRepository = RecipeRepository(db)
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
        replacingSuspendedSaleId: Long? = null,
        dinnerTableId: Long? = null,
        orderType: org.opensourcepos.android.domain.model.OrderType = org.opensourcepos.android.domain.model.OrderType.DINE_IN,
        deliveryChannel: String = "NONE"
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

        // Culinary Service Charge + cascading PB1 on Service Charge
        val culinaryCharges = if (!isReturn) {
            org.opensourcepos.android.domain.calculator.CulinaryPricingCalculator.calculateServiceChargeAndPb1(
                netSubtotal = cartTotals.subtotal,
                baseTotalTax = cartTotals.totalTax,
                baseGrandTotal = cartTotals.grandTotal,
                orderType = orderType,
                serviceChargeEnabled = config.serviceChargeEnabled,
                serviceChargePercent = config.serviceChargePercent,
                serviceChargeDineInOnly = config.serviceChargeDineInOnly,
                pb1CascadeOnServiceCharge = config.pb1CascadeServiceCharge && customerTaxable,
                pb1Percent = config.defaultTaxRate
            )
        } else {
            org.opensourcepos.android.domain.calculator.CulinaryChargeResult(
                0.0, 0.0, cartTotals.totalTax, cartTotals.grandTotal
            )
        }

        val finalTotalTax = culinaryCharges.adjustedTotalTax
        val finalGrandTotal = culinaryCharges.adjustedGrandTotal

        val previousSuspended = replacingSuspendedSaleId?.let { salesDao.getSaleById(it) }
        if (replacingSuspendedSaleId != null) {
            salesDao.deleteSaleById(replacingSuspendedSaleId)
        }

        val totalRewardPointsRedeemed = payments.sumOf { it.rewardPointsUsed }
        val now = System.currentTimeMillis()
        val invoiceNo = "${config.invoicePrefix}-$now"
        val tempSaleId = salesDao.insertSale(
            SaleEntity(
                saleTime = now,
                customerId = customerId,
                employeeId = employeeId,
                comment = comment.trim(),
                invoiceNumber = invoiceNo,
                saleStatus = saleStatus.code,
                saleType = saleType.code,
                subtotal = cartTotals.subtotal,
                totalDiscount = cartTotals.totalDiscount,
                totalTax = finalTotalTax,
                grandTotal = finalGrandTotal,
                dinnerTableId = dinnerTableId,
                rewardPointsRedeemed = totalRewardPointsRedeemed,
                orderType = orderType.code,
                deliveryChannel = deliveryChannel,
                serviceCharge = culinaryCharges.serviceChargeAmount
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
                itemLocation = locationId,
                modifiersSummary = line.modifiersSummary,
                itemNote = line.itemNote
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

            // Deduct/return stock only for COMPLETED sales (use BOM Recipe ingredients if configured)
            if (saleStatus == SaleStatus.COMPLETED) {
                val usedRecipe = recipeRepository.deductOrReturnIngredientsIfRecipeExists(
                    menuItemId = line.itemId,
                    signedSaleQuantity = line.quantity,
                    locationId = locationId,
                    employeeId = employeeId,
                    saleId = tempSaleId,
                    isReturn = isReturn,
                    nowMillis = now
                )
                if (!usedRecipe) {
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
        }

        salesDao.insertSaleItems(saleItems)
        if (saleItemTaxes.isNotEmpty()) {
            salesDao.insertSaleItemTaxes(saleItemTaxes)
        }
        if (payments.isNotEmpty()) {
            salesDao.insertSalePayments(
                payments.map { p ->
                    val displayType = if (!p.giftcardNumber.isNullOrBlank()) {
                        "${p.paymentType} #${p.giftcardNumber}"
                    } else {
                        p.paymentType
                    }
                    SalePaymentEntity(
                        saleId = tempSaleId,
                        paymentType = displayType,
                        paymentAmount = p.amount,
                        paymentTime = now
                    )
                }
            )
        }

        // Phase 2 transactional side-effects
        if (saleStatus == SaleStatus.COMPLETED) {
            // 1. Giftcard redemption / return refund
            for (p in payments) {
                if (!p.giftcardNumber.isNullOrBlank() && p.amount != 0.0) {
                    val delta = if (isReturn) kotlin.math.abs(p.amount) else -kotlin.math.abs(p.amount)
                    giftcardRepository.applyGiftcardDelta(
                        giftcardNumber = p.giftcardNumber,
                        amountDelta = delta,
                        saleId = tempSaleId,
                        note = if (isReturn) "Retur POS #$tempSaleId" else "Pembayaran POS #$tempSaleId"
                    )
                }
            }

            // 2. Customer Rewards (redeem & earn)
            if (config.rewardsEnabled && customerId != null) {
                val (earned, _) = rewardsRepository.applySaleRewards(
                    customerId = customerId,
                    saleId = tempSaleId,
                    grandTotal = cartTotals.grandTotal,
                    pointsRedeemed = totalRewardPointsRedeemed,
                    pointCurrencyValue = config.rewardPointValue,
                    isReturn = isReturn
                )
                if (earned > 0.0) {
                    salesDao.updateRewardPointsEarned(tempSaleId, earned)
                }
            }

            // 3. Free Dinner Table on completion
            val tableToFree = dinnerTableId ?: previousSuspended?.dinnerTableId
            if (tableToFree != null) {
                dinnerTableRepository.setStatus(tableToFree, org.opensourcepos.android.domain.model.DinnerTableStatus.AVAILABLE)
            }

            // 4. Enqueue to Sync Outbox Queue if sync is enabled
            if (config.syncEnabled && syncRepository != null) {
                val payload = SyncRepository.buildSalePayloadJson(
                    saleId = tempSaleId,
                    invoiceNumber = invoiceNo,
                    saleTime = now,
                    employeeId = employeeId,
                    customerId = customerId,
                    dinnerTableId = dinnerTableId,
                    subtotal = cartTotals.subtotal,
                    totalDiscount = cartTotals.totalDiscount,
                    totalTax = cartTotals.totalTax,
                    grandTotal = cartTotals.grandTotal,
                    lines = signedLines,
                    payments = payments
                )
                syncRepository.enqueueSalePayload(tempSaleId, payload)
            }

            // 5. Phase 3: Auto-create Accounts Receivable (Piutang Tempo) for Due payments or unpaid balance
            if (!isReturn) {
                val duePaymentSum = payments
                    .filter { it.paymentType.equals(org.opensourcepos.android.domain.model.PaymentType.DUE.code, ignoreCase = true) }
                    .sumOf { it.amount }
                val totalReceivable = TaxAndDiscountCalculator.roundMoney(duePaymentSum + cartTotals.amountDue)
                if (totalReceivable > 0.0) {
                    receivableRepository.createReceivableForSale(
                        saleId = tempSaleId,
                        customerId = customerId,
                        invoiceNumber = invoiceNo,
                        totalDue = totalReceivable
                    )
                }
            }
        } else if (saleStatus == SaleStatus.SUSPENDED) {
            // Mark dinner table as OCCUPIED while suspended
            if (dinnerTableId != null) {
                dinnerTableRepository.setStatus(dinnerTableId, org.opensourcepos.android.domain.model.DinnerTableStatus.OCCUPIED)
            }
        }

        tempSaleId
    }

    suspend fun loadSuspendedSale(saleId: Long): SuspendedSaleDetail? {
        val sale = salesDao.getSaleById(saleId) ?: return null
        val items = salesDao.getSaleItems(saleId)
        val payments = salesDao.getSalePayments(saleId)
        return SuspendedSaleDetail(sale, items, payments)
    }

    suspend fun deleteSuspendedSale(saleId: Long) = db.withTransaction {
        val sale = salesDao.getSaleById(saleId)
        salesDao.deleteSaleById(saleId)
        sale?.dinnerTableId?.let { tableId ->
            dinnerTableRepository.setStatus(tableId, org.opensourcepos.android.domain.model.DinnerTableStatus.AVAILABLE)
        }
    }

    suspend fun buildReceiptData(saleId: Long): ReceiptData? {
        val sale = salesDao.getSaleById(saleId) ?: return null
        val items = salesDao.getSaleItems(saleId)
        val itemTaxes = salesDao.getSaleItemTaxes(saleId)
        val payments = salesDao.getSalePayments(saleId)
        val config = configRepository.getStoreConfig()
        val cashier = coreDao.getPersonById(sale.employeeId)?.fullName ?: "Kasir"
        val customerWithPerson = sale.customerId?.let { catalogDao.getCustomerById(it) }
        val customer = customerWithPerson?.person?.fullName
        val tableName = sale.dinnerTableId?.let { dinnerTableRepository.getTableById(it)?.name }
        val totalPaid = payments.sumOf { it.paymentAmount }
        val diff = sale.grandTotal - totalPaid

        val taxBreakdown = linkedMapOf<String, Double>()
        itemTaxes.forEach { t ->
            val key = "${t.name} (${t.percent}%)"
            taxBreakdown[key] = TaxAndDiscountCalculator.roundMoney((taxBreakdown[key] ?: 0.0) + t.itemTaxAmount)
        }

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
                    lineTotal = item.lineTotal,
                    modifiersSummary = item.modifiersSummary,
                    itemNote = item.itemNote
                )
            },
            subtotal = sale.subtotal,
            totalDiscount = sale.totalDiscount,
            totalTax = sale.totalTax,
            grandTotal = sale.grandTotal,
            payments = payments.map { ReceiptPaymentItem(it.paymentType, it.paymentAmount) },
            changeDue = if (diff < 0) kotlin.math.abs(diff) else 0.0,
            amountDue = if (diff > 0) diff else 0.0,
            dinnerTableName = tableName,
            taxBreakdown = taxBreakdown,
            rewardPointsEarned = sale.rewardPointsEarned,
            rewardPointsBalance = customerWithPerson?.customer?.points,
            orderTypeLabel = org.opensourcepos.android.domain.model.OrderType.fromCode(sale.orderType).label,
            deliveryChannelLabel = org.opensourcepos.android.domain.model.DeliveryChannel.fromCode(sale.deliveryChannel).label,
            serviceChargeAmount = sale.serviceCharge
        )
    }
}
