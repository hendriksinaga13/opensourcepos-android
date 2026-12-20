package org.opensourcepos.android.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.opensourcepos.android.data.local.dao.CustomerWithPerson
import org.opensourcepos.android.data.local.dao.ItemWithStock
import org.opensourcepos.android.data.local.entity.DinnerTableEntity
import org.opensourcepos.android.data.local.entity.GiftcardEntity
import org.opensourcepos.android.data.local.entity.ItemKitEntity
import org.opensourcepos.android.data.local.entity.SaleEntity
import org.opensourcepos.android.data.repository.CartLineDraft
import org.opensourcepos.android.data.repository.PaymentDraft
import org.opensourcepos.android.di.AppContainer
import org.opensourcepos.android.domain.calculator.CartTotals
import org.opensourcepos.android.domain.calculator.LineCalculationInput
import org.opensourcepos.android.domain.calculator.ReceiptData
import org.opensourcepos.android.domain.calculator.RewardsCalculator
import org.opensourcepos.android.domain.calculator.TaxAndDiscountCalculator
import org.opensourcepos.android.domain.model.DiscountType
import org.opensourcepos.android.domain.model.PaymentType
import org.opensourcepos.android.domain.model.SaleStatus
import org.opensourcepos.android.domain.model.SaleType

data class PosUiState(
    val searchQuery: String = "",
    val saleType: SaleType = SaleType.POS,
    val orderType: org.opensourcepos.android.domain.model.OrderType = org.opensourcepos.android.domain.model.OrderType.DINE_IN,
    val deliveryChannel: String = "NONE",
    val deliveryMarkupPercent: Double = 0.0,
    val selectedCustomer: CustomerWithPerson? = null,
    val selectedTable: DinnerTableEntity? = null,
    val cartLines: List<CartLineDraft> = emptyList(),
    val payments: List<PaymentDraft> = emptyList(),
    val comment: String = "",
    val suspendedSaleId: Long? = null,
    val totals: CartTotals = CartTotals(0.0, 0.0, 0.0, 0.0, emptyMap(), 0.0, 0.0, 0.0),
    val serviceChargeAmount: Double = 0.0,
    val lastReceipt: ReceiptData? = null,
    val lookedUpGiftcard: GiftcardEntity? = null,
    val message: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class PosViewModel(
    private val container: AppContainer,
    private val locationIdFlow: StateFlow<Long>
) : ViewModel() {

    private val _uiState = MutableStateFlow(PosUiState())
    val uiState: StateFlow<PosUiState> = _uiState.asStateFlow()

    private val searchQueryFlow = MutableStateFlow("")

    val itemsWithStock: StateFlow<List<ItemWithStock>> = locationIdFlow
        .flatMapLatest { locId ->
            searchQueryFlow.flatMapLatest { query ->
                container.catalogRepository.searchItemsWithStock(locId, query)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val categories: StateFlow<List<String>> =
        container.catalogRepository.observeCategories()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val itemKits: StateFlow<List<ItemKitEntity>> =
        container.itemKitRepository.observeKits()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val customers: StateFlow<List<CustomerWithPerson>> =
        container.catalogRepository.observeCustomers()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val dinnerTables: StateFlow<List<DinnerTableEntity>> =
        container.dinnerTableRepository.observeTables()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val deliveryChannels: StateFlow<List<org.opensourcepos.android.data.local.entity.DeliveryChannelConfigEntity>> =
        container.deliveryChannelRepository.observeChannels()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val suspendedSales: StateFlow<List<SaleEntity>> =
        container.salesRepository.observeSuspendedSales()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val recentSales: StateFlow<List<SaleEntity>> =
        container.salesRepository.observeRecentCompletedSales()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private var taxIncluded: Boolean = false
    private var rewardPointValue: Double = 1000.0
    private var serviceChargeEnabled: Boolean = false
    private var serviceChargePercent: Double = 5.0
    private var serviceChargeDineInOnly: Boolean = true
    private var pb1CascadeServiceCharge: Boolean = true
    private var defaultTaxRate: Double = 10.0

    init {
        viewModelScope.launch {
            container.configRepository.observeStoreConfig().collect { cfg ->
                taxIncluded = cfg.taxIncluded
                rewardPointValue = cfg.rewardPointValue
                serviceChargeEnabled = cfg.serviceChargeEnabled
                serviceChargePercent = cfg.serviceChargePercent
                serviceChargeDineInOnly = cfg.serviceChargeDineInOnly
                pb1CascadeServiceCharge = cfg.pb1CascadeServiceCharge
                defaultTaxRate = cfg.defaultTaxRate
                recalculate()
            }
        }
    }

    fun updateSearch(query: String) {
        searchQueryFlow.value = query
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun toggleFavorite(itemId: Long, currentlyFavorite: Boolean) {
        viewModelScope.launch {
            container.catalogRepository.toggleFavorite(itemId, !currentlyFavorite)
            _uiState.update {
                it.copy(
                    message = if (!currentlyFavorite) "Ditambahkan ke Produk Favorit" else "Dihapus dari Produk Favorit"
                )
            }
        }
    }

    fun saveProductOrder(orderedItemIds: List<Long>) {
        viewModelScope.launch {
            runCatching { container.catalogRepository.saveProductOrder(orderedItemIds) }
                .onSuccess {
                    _uiState.update { it.copy(message = "Urutan posisi produk tersimpan") }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(message = err.message ?: "Gagal menyimpan urutan produk") }
                }
        }
    }

    fun resetProductOrder() {
        viewModelScope.launch {
            container.catalogRepository.resetProductOrder()
            _uiState.update { it.copy(message = "Urutan produk dikembalikan ke abjad (A-Z)") }
        }
    }

    fun setSaleType(type: SaleType) {
        _uiState.update { it.copy(saleType = type) }
        recalculate()
    }

    fun setOrderType(orderType: org.opensourcepos.android.domain.model.OrderType) {
        _uiState.update { state ->
            val clearChannel = orderType != org.opensourcepos.android.domain.model.OrderType.DELIVERY
            state.copy(
                orderType = orderType,
                deliveryChannel = if (clearChannel) "NONE" else state.deliveryChannel,
                deliveryMarkupPercent = if (clearChannel) 0.0 else state.deliveryMarkupPercent
            )
        }
        recalculate()
    }

    fun setDeliveryChannel(code: String, markupPercent: Double) {
        _uiState.update {
            it.copy(
                orderType = org.opensourcepos.android.domain.model.OrderType.DELIVERY,
                deliveryChannel = code,
                deliveryMarkupPercent = markupPercent
            )
        }
        recalculate()
    }

    fun selectDinnerTable(table: DinnerTableEntity?) {
        _uiState.update { it.copy(selectedTable = table) }
    }

    val billRequests = container.waiterLanStateManager.billRequests

    fun dismissBillRequest(tableId: Long) {
        container.waiterLanStateManager.dismissBillRequest(tableId)
    }

    fun applyReservationCheckIn(
        table: DinnerTableEntity?,
        reservation: org.opensourcepos.android.data.local.entity.TableReservationEntity
    ) {
        _uiState.update { state ->
            val withDp = if (reservation.depositAmount > 0.0) {
                state.payments + PaymentDraft("DP Reservasi", reservation.depositAmount)
            } else {
                state.payments
            }
            state.copy(
                orderType = org.opensourcepos.android.domain.model.OrderType.DINE_IN,
                selectedTable = table,
                payments = withDp,
                comment = "Reservasi ${reservation.guestName} (${reservation.partySize} org)".trim(),
                message = if (reservation.depositAmount > 0.0) {
                    "Check-In ${reservation.guestName}: DP otomatis diterapkan!"
                } else {
                    "Check-In ${reservation.guestName} di ${reservation.tableName}"
                }
            )
        }
        recalculate()
    }

    fun syncCfdSnapshot(companyName: String, currencySymbol: String) {
        val s = _uiState.value
        container.customerDisplayStateHolder.updateCart(
            org.opensourcepos.android.data.hardware.CustomerDisplaySnapshot(
                companyName = companyName,
                currencySymbol = currencySymbol,
                tableName = s.selectedTable?.name,
                orderTypeLabel = s.orderType.label,
                items = s.cartLines.map { l ->
                    org.opensourcepos.android.data.hardware.CustomerDisplayLineItem(
                        name = l.itemName,
                        quantity = l.quantity,
                        unitPrice = l.unitPrice,
                        lineTotal = l.unitPrice * l.quantity,
                        modifiersSummary = l.modifiersSummary
                    )
                },
                subtotal = s.totals.subtotal,
                totalDiscount = s.totals.totalDiscount,
                serviceCharge = s.serviceChargeAmount,
                totalTax = s.totals.totalTax,
                grandTotal = s.totals.grandTotal,
                totalPaid = s.totals.totalPaid,
                changeDue = s.totals.changeDue
            )
        )
    }

    fun verifySecurityPin(
        pinCode: String,
        actionType: org.opensourcepos.android.domain.model.SensitiveActionType,
        employeeId: Long,
        employeeName: String,
        reason: String,
        amountAffected: Double,
        onResult: (Result<String>) -> Unit
    ) {
        viewModelScope.launch {
            val res = container.securityRepository.verifyAndConsumePin(
                inputCode = pinCode,
                actionType = actionType,
                employeeId = employeeId,
                employeeName = employeeName,
                reason = reason,
                amountAffected = amountAffected
            )
            onResult(res)
        }
    }

    fun selectCustomer(customer: CustomerWithPerson?) {
        viewModelScope.launch {
            val defaultDiscount = customer?.customer?.discountPercent ?: 0.0
            val customerTaxCodeId = customer?.customer?.taxCodeId
            val currentLines = _uiState.value.cartLines
            val reTaxedLines = currentLines.map { line ->
                val itemEntity = container.database.catalogDao().getItemById(line.itemId)
                val taxes = container.taxRepository.resolveTaxesForItem(
                    itemId = line.itemId,
                    itemTaxCategoryId = itemEntity?.taxCategoryId,
                    customerTaxCodeId = customerTaxCodeId
                )
                val disc = if (defaultDiscount > 0.0 && line.discount == 0.0) defaultDiscount else line.discount
                line.copy(discount = disc, taxes = taxes)
            }
            _uiState.update { it.copy(selectedCustomer = customer, cartLines = reTaxedLines) }
            recalculate()
        }
    }

    fun addItemByBarcode(barcode: String) {
        viewModelScope.launch {
            val item = container.catalogRepository.getItemByBarcode(barcode)
            if (item != null) {
                addItemToCart(
                    itemId = item.itemId,
                    name = item.name,
                    unitPrice = item.unitPrice,
                    costPrice = item.costPrice,
                    taxCategoryId = item.taxCategoryId
                )
                return@launch
            }
            val kit = container.itemKitRepository.getKitByNumber(barcode)
            if (kit != null) {
                addItemKitToCart(kit.itemKitId)
            } else {
                _uiState.update { it.copy(message = "Barcode '$barcode' tidak ditemukan") }
            }
        }
    }

    fun addItemToCart(
        itemId: Long,
        name: String,
        unitPrice: Double,
        costPrice: Double,
        taxCategoryId: Long? = null
    ) {
        viewModelScope.launch {
            val customerTaxCodeId = _uiState.value.selectedCustomer?.customer?.taxCodeId
            val effectiveTaxCatId = taxCategoryId ?: container.database.catalogDao().getItemById(itemId)?.taxCategoryId
            val taxes = container.taxRepository.resolveTaxesForItem(
                itemId = itemId,
                itemTaxCategoryId = effectiveTaxCatId,
                customerTaxCodeId = customerTaxCodeId
            )
            val defaultDiscount = _uiState.value.selectedCustomer?.customer?.discountPercent ?: 0.0

            _uiState.update { state ->
                val existingIndex = state.cartLines.indexOfFirst { it.itemId == itemId && it.itemName == name }
                val newLines = state.cartLines.toMutableList()
                if (existingIndex >= 0) {
                    val existing = newLines[existingIndex]
                    newLines[existingIndex] = existing.copy(quantity = existing.quantity + 1.0)
                } else {
                    newLines += CartLineDraft(
                        itemId = itemId,
                        itemName = name,
                        quantity = 1.0,
                        unitPrice = unitPrice,
                        costPrice = costPrice,
                        discount = defaultDiscount,
                        discountType = DiscountType.PERCENT,
                        taxes = taxes
                    )
                }
                state.copy(cartLines = newLines)
            }
            recalculate()
        }
    }

    fun addItemKitToCart(kitId: Long) {
        viewModelScope.launch {
            val customerTaxCodeId = _uiState.value.selectedCustomer?.customer?.taxCodeId
            val defaultDiscount = _uiState.value.selectedCustomer?.customer?.discountPercent ?: 0.0
            val expanded = container.itemKitRepository.expandKitToCartLines(
                kitId = kitId,
                customerTaxCodeId = customerTaxCodeId,
                defaultDiscountPercent = defaultDiscount
            )
            if (expanded.isEmpty()) {
                _uiState.update { it.copy(message = "Paket tidak memiliki komponen produk") }
                return@launch
            }
            _uiState.update { state ->
                val newLines = state.cartLines.toMutableList()
                for (kitLine in expanded) {
                    val idx = newLines.indexOfFirst { it.itemId == kitLine.itemId && it.itemName == kitLine.itemName }
                    if (idx >= 0) {
                        newLines[idx] = newLines[idx].copy(quantity = newLines[idx].quantity + kitLine.quantity)
                    } else {
                        newLines += kitLine
                    }
                }
                state.copy(cartLines = newLines, message = "Paket ditambahkan ke keranjang")
            }
            recalculate()
        }
    }

    fun updateLineQuantity(itemId: Long, newQty: Double) {
        _uiState.update { state ->
            val updated = if (newQty <= 0.0) {
                state.cartLines.filterNot { it.itemId == itemId }
            } else {
                state.cartLines.map { if (it.itemId == itemId) it.copy(quantity = newQty) else it }
            }
            state.copy(cartLines = updated)
        }
        recalculate()
    }

    fun updateLinePricing(itemId: Long, unitPrice: Double, discount: Double, discountType: DiscountType) {
        _uiState.update { state ->
            val updated = state.cartLines.map {
                if (it.itemId == itemId) {
                    it.copy(unitPrice = unitPrice, discount = discount, discountType = discountType)
                } else it
            }
            state.copy(cartLines = updated)
        }
        recalculate()
    }

    fun addPayment(paymentType: String, amount: Double) {
        if (amount == 0.0) return
        _uiState.update { it.copy(payments = it.payments + PaymentDraft(paymentType, amount)) }
        recalculate()
    }

    fun lookupGiftcard(number: String) {
        viewModelScope.launch {
            val card = container.giftcardRepository.findByNumber(number)
            _uiState.update {
                it.copy(
                    lookedUpGiftcard = card,
                    message = if (card == null) "Giftcard '$number' tidak ditemukan" else null
                )
            }
        }
    }

    fun addGiftcardPayment(number: String, requestedAmount: Double) {
        viewModelScope.launch {
            val card = container.giftcardRepository.findByNumber(number)
            if (card == null) {
                _uiState.update { it.copy(message = "Giftcard '$number' tidak ditemukan") }
                return@launch
            }
            val amount = requestedAmount.coerceAtMost(card.value)
            if (amount <= 0.0) {
                _uiState.update { it.copy(message = "Saldo Giftcard kosong") }
                return@launch
            }
            _uiState.update {
                it.copy(
                    payments = it.payments + PaymentDraft(
                        paymentType = PaymentType.GIFTCARD.code,
                        amount = amount,
                        giftcardNumber = card.giftcardNumber
                    ),
                    lookedUpGiftcard = null
                )
            }
            recalculate()
        }
    }

    fun redeemCustomerPoints(requestedPoints: Double) {
        val state = _uiState.value
        val customer = state.selectedCustomer?.customer
        if (customer == null) {
            _uiState.update { it.copy(message = "Pilih pelanggan terlebih dahulu untuk tukar poin") }
            return
        }
        val alreadyRedeemed = state.payments.sumOf { it.rewardPointsUsed }
        val available = (customer.points - alreadyRedeemed).coerceAtLeast(0.0)
        val result = RewardsCalculator.calculateRedemption(
            availablePoints = available,
            requestedPoints = requestedPoints,
            pointCurrencyValue = rewardPointValue,
            maxAmountDue = state.totals.amountDue
        )
        if (result.currencyValue <= 0.0) {
            _uiState.update { it.copy(message = "Poin tidak mencukupi atau tagihan sudah lunas") }
            return
        }
        _uiState.update {
            it.copy(
                payments = it.payments + PaymentDraft(
                    paymentType = PaymentType.REWARD_POINTS.code,
                    amount = result.currencyValue,
                    rewardPointsUsed = result.pointsUsed
                )
            )
        }
        recalculate()
    }

    fun removePaymentAt(index: Int) {
        _uiState.update { state ->
            val list = state.payments.toMutableList()
            if (index in list.indices) list.removeAt(index)
            state.copy(payments = list)
        }
        recalculate()
    }

    fun updateComment(comment: String) {
        _uiState.update { it.copy(comment = comment) }
    }

    fun clearCart() {
        _uiState.update {
            PosUiState(searchQuery = it.searchQuery)
        }
    }

    fun completeSale(employeeId: Long) {
        val state = _uiState.value
        if (state.cartLines.isEmpty()) {
            _uiState.update { it.copy(message = "Keranjang masih kosong") }
            return
        }
        val effectivePayments = if (state.payments.isEmpty()) {
            listOf(PaymentDraft("Cash", state.totals.grandTotal))
        } else {
            state.payments
        }

        viewModelScope.launch {
            runCatching {
                val saleId = container.salesRepository.saveSale(
                    lines = state.cartLines,
                    payments = effectivePayments,
                    employeeId = employeeId,
                    customerId = state.selectedCustomer?.customer?.personId,
                    customerTaxable = state.selectedCustomer?.customer?.taxable != 0,
                    locationId = locationIdFlow.value,
                    saleStatus = SaleStatus.COMPLETED,
                    saleType = state.saleType,
                    comment = state.comment,
                    replacingSuspendedSaleId = state.suspendedSaleId,
                    dinnerTableId = state.selectedTable?.dinnerTableId,
                    orderType = state.orderType,
                    deliveryChannel = state.deliveryChannel
                )
                container.salesRepository.buildReceiptData(saleId)
            }.fold(
                onSuccess = { receipt ->
                    _uiState.update {
                        PosUiState(
                            searchQuery = it.searchQuery,
                            lastReceipt = receipt,
                            message = "Transaksi berhasil disimpan"
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update { it.copy(message = err.message ?: "Gagal menyimpan transaksi") }
                }
            )
        }
    }

    fun suspendSale(employeeId: Long) {
        val state = _uiState.value
        if (state.cartLines.isEmpty()) {
            _uiState.update { it.copy(message = "Keranjang masih kosong") }
            return
        }
        viewModelScope.launch {
            runCatching {
                container.salesRepository.saveSale(
                    lines = state.cartLines,
                    payments = state.payments,
                    employeeId = employeeId,
                    customerId = state.selectedCustomer?.customer?.personId,
                    customerTaxable = state.selectedCustomer?.customer?.taxable != 0,
                    locationId = locationIdFlow.value,
                    saleStatus = SaleStatus.SUSPENDED,
                    saleType = state.saleType,
                    comment = state.comment,
                    replacingSuspendedSaleId = state.suspendedSaleId,
                    dinnerTableId = state.selectedTable?.dinnerTableId,
                    orderType = state.orderType,
                    deliveryChannel = state.deliveryChannel
                )
            }.fold(
                onSuccess = {
                    _uiState.update {
                        PosUiState(
                            searchQuery = it.searchQuery,
                            message = "Transaksi ditahan (Open Tab / Suspended)"
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update { it.copy(message = err.message ?: "Gagal menahan transaksi") }
                }
            )
        }
    }

    fun resumeSuspendedSale(saleId: Long) {
        viewModelScope.launch {
            val detail = container.salesRepository.loadSuspendedSale(saleId) ?: return@launch
            val customer = detail.sale.customerId?.let { id ->
                customers.value.firstOrNull { it.customer.personId == id }
            }
            val table = detail.sale.dinnerTableId?.let { tid ->
                dinnerTables.value.firstOrNull { it.dinnerTableId == tid }
                    ?: container.dinnerTableRepository.getTableById(tid)
            }
            val restoredLines = detail.items.map { item ->
                val itemEntity = container.database.catalogDao().getItemById(item.itemId)
                val taxes = container.taxRepository.resolveTaxesForItem(
                    itemId = item.itemId,
                    itemTaxCategoryId = itemEntity?.taxCategoryId,
                    customerTaxCodeId = customer?.customer?.taxCodeId
                )
                CartLineDraft(
                    itemId = item.itemId,
                    itemName = item.itemName,
                    quantity = kotlin.math.abs(item.quantityPurchased),
                    unitPrice = item.itemUnitPrice,
                    costPrice = item.itemCostPrice,
                    discount = item.discount,
                    discountType = DiscountType.fromCode(item.discountType),
                    taxes = taxes,
                    modifiersSummary = item.modifiersSummary,
                    itemNote = item.itemNote,
                    kitchenStation = itemEntity?.kitchenStation ?: "KITCHEN"
                )
            }
            _uiState.update {
                it.copy(
                    saleType = SaleType.fromCode(detail.sale.saleType),
                    orderType = org.opensourcepos.android.domain.model.OrderType.fromCode(detail.sale.orderType),
                    deliveryChannel = detail.sale.deliveryChannel,
                    selectedCustomer = customer,
                    selectedTable = table,
                    cartLines = restoredLines,
                    payments = detail.payments.map { p -> PaymentDraft(p.paymentType, p.paymentAmount) },
                    comment = detail.sale.comment,
                    suspendedSaleId = detail.sale.saleId,
                    message = "Pesanan tertahan dimuat kembali"
                )
            }
            recalculate()
        }
    }

    fun openReceipt(saleId: Long) {
        viewModelScope.launch {
            val receipt = container.salesRepository.buildReceiptData(saleId)
            _uiState.update { it.copy(lastReceipt = receipt) }
        }
    }

    fun dismissReceipt() {
        _uiState.update { it.copy(lastReceipt = null) }
    }

    fun consumeMessage() {
        _uiState.update { it.copy(message = null) }
    }

    private fun recalculate() {
        val state = _uiState.value
        val isReturn = state.saleType == SaleType.RETURN
        val customerTaxable = state.selectedCustomer?.customer?.taxable != 0
        val calcLines = state.cartLines.map { line ->
            LineCalculationInput(
                itemId = line.itemId,
                name = line.itemName,
                quantity = if (isReturn) -kotlin.math.abs(line.quantity) else kotlin.math.abs(line.quantity),
                unitPrice = line.unitPrice,
                costPrice = line.costPrice,
                discount = line.discount,
                discountType = line.discountType,
                taxes = line.taxes,
                customerTaxable = customerTaxable
            )
        }
        val baseTotals = TaxAndDiscountCalculator.calculateCart(
            lines = calcLines,
            payments = state.payments.map { it.amount },
            taxIncluded = taxIncluded
        )
        val scResult = if (!isReturn) {
            org.opensourcepos.android.domain.calculator.CulinaryPricingCalculator.calculateServiceChargeAndPb1(
                netSubtotal = baseTotals.subtotal,
                baseTotalTax = baseTotals.totalTax,
                baseGrandTotal = baseTotals.grandTotal,
                orderType = state.orderType,
                serviceChargeEnabled = serviceChargeEnabled,
                serviceChargePercent = serviceChargePercent,
                serviceChargeDineInOnly = serviceChargeDineInOnly,
                pb1CascadeOnServiceCharge = pb1CascadeServiceCharge && customerTaxable,
                pb1Percent = defaultTaxRate
            )
        } else {
            org.opensourcepos.android.domain.calculator.CulinaryChargeResult(
                0.0, 0.0, baseTotals.totalTax, baseTotals.grandTotal
            )
        }

        val paid = baseTotals.totalPaid
        val diff = scResult.adjustedGrandTotal - paid
        val finalTotals = baseTotals.copy(
            totalTax = scResult.adjustedTotalTax,
            grandTotal = scResult.adjustedGrandTotal,
            amountDue = if (diff > 0.0) TaxAndDiscountCalculator.roundMoney(diff) else 0.0,
            changeDue = if (diff < 0.0) TaxAndDiscountCalculator.roundMoney(kotlin.math.abs(diff)) else 0.0
        )
        _uiState.update { it.copy(totals = finalTotals, serviceChargeAmount = scResult.serviceChargeAmount) }
    }

    companion object {
        fun factory(container: AppContainer, locationIdFlow: StateFlow<Long>): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    PosViewModel(container, locationIdFlow) as T
            }
    }
}
