package org.opensourcepos.android.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.opensourcepos.android.data.hardware.PairedBluetoothDevice
import org.opensourcepos.android.data.local.dao.ItemAttributeView
import org.opensourcepos.android.data.local.dao.KitComponentDetail
import org.opensourcepos.android.data.local.entity.AttributeDefinitionEntity
import org.opensourcepos.android.data.local.entity.AttributeValueEntity
import org.opensourcepos.android.data.local.entity.CustomerPackageEntity
import org.opensourcepos.android.data.local.entity.CustomerPointsEntity
import org.opensourcepos.android.data.local.entity.DinnerTableEntity
import org.opensourcepos.android.data.local.entity.GiftcardEntity
import org.opensourcepos.android.data.local.entity.GiftcardTransactionEntity
import org.opensourcepos.android.data.local.entity.ItemKitEntity
import org.opensourcepos.android.data.local.entity.ItemKitItemEntity
import org.opensourcepos.android.data.local.entity.SyncQueueEntity
import org.opensourcepos.android.data.local.entity.TaxCategoryEntity
import org.opensourcepos.android.data.local.entity.TaxCodeEntity
import org.opensourcepos.android.data.local.entity.TaxJurisdictionEntity
import org.opensourcepos.android.data.local.entity.TaxRateEntity
import org.opensourcepos.android.data.repository.KitComponentInput
import org.opensourcepos.android.data.repository.SyncRunSummary
import org.opensourcepos.android.data.sync.SyncScheduler
import org.opensourcepos.android.di.AppContainer
import org.opensourcepos.android.domain.calculator.EscPosCommandBuilder
import org.opensourcepos.android.domain.calculator.ReceiptData
import org.opensourcepos.android.domain.model.DinnerTableStatus
import org.opensourcepos.android.domain.model.TaxRoundingCode

// ==================== 1. PHASE 2 CATALOG VIEWMODEL (Kits, Attributes, Multi-Tier Tax) ====================

class Phase2CatalogViewModel(private val container: AppContainer) : ViewModel() {

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    val itemKits: StateFlow<List<ItemKitEntity>> = container.itemKitRepository.observeKits()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val allKitItems: StateFlow<List<ItemKitItemEntity>> = container.itemKitRepository.observeAllKitItems()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val attributeDefinitions: StateFlow<List<AttributeDefinitionEntity>> = container.attributeRepository.observeDefinitions()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val attributeValues: StateFlow<List<AttributeValueEntity>> = container.attributeRepository.observeAllValues()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val taxCategories: StateFlow<List<TaxCategoryEntity>> = container.taxRepository.observeCategories()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val taxJurisdictions: StateFlow<List<TaxJurisdictionEntity>> = container.taxRepository.observeJurisdictions()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val taxCodes: StateFlow<List<TaxCodeEntity>> = container.taxRepository.observeTaxCodes()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val taxRates: StateFlow<List<TaxRateEntity>> = container.taxRepository.observeTaxRates()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _selectedKitComponents = MutableStateFlow<List<KitComponentDetail>>(emptyList())
    val selectedKitComponents: StateFlow<List<KitComponentDetail>> = _selectedKitComponents.asStateFlow()

    private val _itemAttributes = MutableStateFlow<List<ItemAttributeView>>(emptyList())
    val itemAttributes: StateFlow<List<ItemAttributeView>> = _itemAttributes.asStateFlow()

    fun consumeMessage() {
        _message.value = null
    }

    // --- Item Kits ---
    fun loadKitComponents(kitId: Long) {
        viewModelScope.launch {
            _selectedKitComponents.value = container.itemKitRepository.getKitComponents(kitId)
        }
    }

    fun saveKit(kit: ItemKitEntity, components: List<KitComponentInput>) {
        viewModelScope.launch {
            runCatching { container.itemKitRepository.saveKit(kit, components) }
                .onSuccess { _message.value = "Paket '${kit.name}' disimpan" }
                .onFailure { _message.value = it.message ?: "Gagal menyimpan paket" }
        }
    }

    fun deleteKit(kitId: Long) {
        viewModelScope.launch {
            container.itemKitRepository.deleteKit(kitId)
            _message.value = "Paket dihapus"
        }
    }

    // --- Dynamic Attributes ---
    fun saveAttributeDefinition(name: String, type: String, unit: String, optionsCsv: String) {
        viewModelScope.launch {
            val opts = optionsCsv.split(",").map { it.trim() }.filter { it.isNotBlank() }
            runCatching { container.attributeRepository.saveDefinition(name, type, unit, opts) }
                .onSuccess { _message.value = "Atribut '$name' disimpan" }
                .onFailure { _message.value = it.message ?: "Gagal menyimpan atribut" }
        }
    }

    fun addDropdownOption(definitionId: Long, option: String) {
        viewModelScope.launch {
            runCatching { container.attributeRepository.addDropdownValue(definitionId, option) }
                .onSuccess { _message.value = "Opsi '$option' ditambahkan" }
                .onFailure { _message.value = it.message ?: "Gagal menambah opsi" }
        }
    }

    fun deleteAttributeDefinition(definitionId: Long) {
        viewModelScope.launch {
            container.attributeRepository.deleteDefinition(definitionId)
            _message.value = "Atribut dihapus"
        }
    }

    fun loadAttributesForItem(itemId: Long) {
        viewModelScope.launch {
            _itemAttributes.value = container.attributeRepository.getAttributesForItem(itemId)
        }
    }

    fun saveAttributesForItem(itemId: Long, valuesByDefId: Map<Long, String>) {
        viewModelScope.launch {
            runCatching { container.attributeRepository.saveItemAttributes(itemId, valuesByDefId) }
                .onSuccess { _message.value = "Atribut produk diperbarui" }
                .onFailure { _message.value = it.message ?: "Gagal menyimpan atribut produk" }
        }
    }

    // --- Multi-Tier Tax ---
    fun addTaxCategory(name: String, sequence: Int) {
        viewModelScope.launch {
            runCatching { container.taxRepository.addCategory(name, sequence) }
                .onSuccess { _message.value = "Kategori pajak '$name' ditambahkan" }
                .onFailure { _message.value = it.message ?: "Gagal menambah kategori pajak" }
        }
    }

    fun deleteTaxCategory(id: Long) {
        viewModelScope.launch { container.taxRepository.deleteCategory(id) }
    }

    fun addTaxJurisdiction(name: String, group: String, authority: String, groupSeq: Int, cascadeSeq: Int) {
        viewModelScope.launch {
            runCatching {
                container.taxRepository.addJurisdiction(
                    name = name,
                    taxGroup = group,
                    reportingAuthority = authority,
                    groupSequence = groupSeq,
                    cascadeSequence = cascadeSeq
                )
            }
                .onSuccess { _message.value = "Yurisdiksi '$name' ditambahkan" }
                .onFailure { _message.value = it.message ?: "Gagal menambah yurisdiksi" }
        }
    }

    fun deleteTaxJurisdiction(id: Long) {
        viewModelScope.launch { container.taxRepository.deleteJurisdiction(id) }
    }

    fun addTaxCode(code: String, name: String, city: String, state: String) {
        viewModelScope.launch {
            runCatching { container.taxRepository.addTaxCode(code, name, city, state) }
                .onSuccess { _message.value = "Kode pajak '$code' ditambahkan" }
                .onFailure { _message.value = it.message ?: "Gagal menambah kode pajak" }
        }
    }

    fun deleteTaxCode(id: Long) {
        viewModelScope.launch { container.taxRepository.deleteTaxCode(id) }
    }

    fun addTaxRate(codeId: Long, categoryId: Long, jurisdictionId: Long, ratePercent: Double, roundingCode: TaxRoundingCode) {
        viewModelScope.launch {
            runCatching {
                container.taxRepository.addTaxRate(codeId, categoryId, jurisdictionId, ratePercent, roundingCode)
            }
                .onSuccess { _message.value = "Tarif pajak ${ratePercent}% disimpan" }
                .onFailure { _message.value = it.message ?: "Gagal menyimpan tarif pajak" }
        }
    }

    fun deleteTaxRate(id: Long) {
        viewModelScope.launch { container.taxRepository.deleteTaxRate(id) }
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    Phase2CatalogViewModel(container) as T
            }
    }
}

// ==================== 2. LOYALTY & DINNER TABLE VIEWMODEL ====================

class LoyaltyAndTableViewModel(private val container: AppContainer) : ViewModel() {

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    val giftcards: StateFlow<List<GiftcardEntity>> = container.giftcardRepository.observeGiftcards()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val rewardPackages: StateFlow<List<CustomerPackageEntity>> = container.rewardsRepository.observePackages()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val dinnerTables: StateFlow<List<DinnerTableEntity>> = container.dinnerTableRepository.observeTables()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun observeGiftcardTransactions(giftcardId: Long) =
        container.giftcardRepository.observeTransactions(giftcardId)

    fun observeCustomerPoints(personId: Long): StateFlow<List<CustomerPointsEntity>> =
        container.rewardsRepository.observePointsHistory(personId)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun consumeMessage() {
        _message.value = null
    }

    fun createOrTopUpGiftcard(number: String, amount: Double, personId: Long? = null) {
        viewModelScope.launch {
            runCatching { container.giftcardRepository.createOrTopUpGiftcard(number, amount, personId) }
                .onSuccess { _message.value = "Giftcard #$number berhasil disimpan" }
                .onFailure { _message.value = it.message ?: "Gagal menyimpan giftcard" }
        }
    }

    fun deleteGiftcard(giftcardId: Long) {
        viewModelScope.launch {
            container.giftcardRepository.deleteGiftcard(giftcardId)
            _message.value = "Giftcard dihapus"
        }
    }

    fun saveRewardPackage(name: String, pointsPercent: Double) {
        viewModelScope.launch {
            runCatching { container.rewardsRepository.savePackage(name, pointsPercent) }
                .onSuccess { _message.value = "Paket reward '$name' (${pointsPercent}%) disimpan" }
                .onFailure { _message.value = it.message ?: "Gagal menyimpan paket reward" }
        }
    }

    fun deleteRewardPackage(packageId: Long) {
        viewModelScope.launch {
            container.rewardsRepository.deletePackage(packageId)
            _message.value = "Paket reward dihapus"
        }
    }

    fun addDinnerTable(name: String) {
        viewModelScope.launch {
            runCatching { container.dinnerTableRepository.addTable(name) }
                .onSuccess { _message.value = "Meja '$name' ditambahkan" }
                .onFailure { _message.value = it.message ?: "Gagal menambah meja" }
        }
    }

    fun toggleTableStatus(table: DinnerTableEntity) {
        viewModelScope.launch {
            val next = if (table.status == DinnerTableStatus.AVAILABLE.code) {
                DinnerTableStatus.OCCUPIED
            } else {
                DinnerTableStatus.AVAILABLE
            }
            container.dinnerTableRepository.setStatus(table.dinnerTableId, next)
            _message.value = "${table.name} ditandai ${next.label}"
        }
    }

    fun deleteDinnerTable(tableId: Long) {
        viewModelScope.launch {
            container.dinnerTableRepository.deleteTable(tableId)
            _message.value = "Meja dihapus"
        }
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    LoyaltyAndTableViewModel(container) as T
            }
    }
}

// ==================== 3. SYNC & BLUETOOTH PRINTER VIEWMODEL ====================

class SyncAndPrinterViewModel(private val container: AppContainer) : ViewModel() {

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private val _pairedDevices = MutableStateFlow<List<PairedBluetoothDevice>>(emptyList())
    val pairedDevices: StateFlow<List<PairedBluetoothDevice>> = _pairedDevices.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _lastSyncSummary = MutableStateFlow<SyncRunSummary?>(null)
    val lastSyncSummary: StateFlow<SyncRunSummary?> = _lastSyncSummary.asStateFlow()

    val syncQueue: StateFlow<List<SyncQueueEntity>> = container.syncRepository.observeQueue()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val pendingSyncCount: StateFlow<Int> = container.syncRepository.observePendingCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    fun consumeMessage() {
        _message.value = null
    }

    // --- Bluetooth ESC/POS Printer ---
    fun refreshPairedPrinters() {
        container.bluetoothPrinter.getPairedDevices().fold(
            onSuccess = { devices ->
                _pairedDevices.value = devices
                if (devices.isEmpty()) {
                    _message.value = "Belum ada perangkat Bluetooth yang dipasangkan (paired)"
                }
            },
            onFailure = { err ->
                _message.value = err.message ?: "Gagal membaca perangkat Bluetooth"
            }
        )
    }

    fun selectBluetoothPrinter(name: String, address: String, paperWidthMm: Int) {
        viewModelScope.launch {
            container.configRepository.saveBluetoothPrinter(name, address, paperWidthMm)
            _message.value = "Printer Struk BT '$name' (${paperWidthMm}mm) disimpan"
        }
    }

    fun saveReceiptNetworkPrinter(host: String, port: Int, paperWidthMm: Int) {
        viewModelScope.launch {
            container.configRepository.saveReceiptNetworkPrinter(host, port, paperWidthMm)
            _message.value = "Printer Struk Network $host:$port disimpan"
        }
    }

    fun saveKitchenPrinter(
        type: String,
        btName: String = "",
        btAddress: String = "",
        netHost: String = "",
        netPort: Int = 9100,
        paperWidthMm: Int = 58
    ) {
        viewModelScope.launch {
            container.configRepository.saveKitchenPrinter(type, btName, btAddress, netHost, netPort, paperWidthMm)
            _message.value = "Konfigurasi Printer Dapur ($type) disimpan"
        }
    }

    fun testPrintBluetooth() {
        viewModelScope.launch {
            container.printerRouter.testPrintReceipt().fold(
                onSuccess = { _message.value = it },
                onFailure = { err -> _message.value = "Gagal test print struk: ${err.message}" }
            )
        }
    }

    fun testPrintKitchen() {
        viewModelScope.launch {
            container.printerRouter.testPrintKitchen().fold(
                onSuccess = { _message.value = it },
                onFailure = { err -> _message.value = "Gagal test print dapur: ${err.message}" }
            )
        }
    }

    fun printReceiptBluetooth(receipt: ReceiptData) {
        viewModelScope.launch {
            container.printerRouter.printReceipt(receipt).fold(
                onSuccess = { _message.value = it },
                onFailure = { err -> _message.value = "Gagal cetak thermal: ${err.message}" }
            )
        }
    }

    fun sendDeltaKot(
        saleId: Long?,
        dinnerTableName: String?,
        cashierName: String,
        cartLines: List<org.opensourcepos.android.data.repository.CartLineDraft>,
        note: String = ""
    ) {
        viewModelScope.launch {
            runCatching {
                val (delta, isAddition) = container.kotRepository.computeDeltaLines(saleId, cartLines)
                if (delta.isEmpty()) {
                    throw IllegalStateException("Semua item pada pesanan ini sudah dicetak ke dapur")
                }
                val ticket = container.kotRepository.recordKotTicket(
                    saleId = saleId,
                    dinnerTableName = dinnerTableName,
                    cashierName = cashierName,
                    deltaItems = delta,
                    note = note,
                    isAddition = isAddition
                )
                container.printerRouter.printKot(ticket).getOrElse {
                    "KOT #${ticket.kotNumber} tercatat (${delta.size} item), printer dapur: ${it.message}"
                }
            }.fold(
                onSuccess = { _message.value = it },
                onFailure = { err -> _message.value = err.message ?: "Gagal mengirim KOT" }
            )
        }
    }

    // --- REST API Sync ---
    fun saveSyncSettings(enabled: Boolean, baseUrl: String, token: String) {
        viewModelScope.launch {
            container.configRepository.saveSyncConfig(enabled, baseUrl, token)
            if (enabled && baseUrl.isNotBlank()) {
                SyncScheduler.schedulePeriodicSync(container.appContext)
                _message.value = "Konfigurasi sinkronisasi disimpan & penjadwalan otomatis aktif"
            } else {
                SyncScheduler.cancelPeriodicSync(container.appContext)
                _message.value = "Sinkronisasi dinonaktifkan"
            }
        }
    }

    fun testSyncConnection(baseUrl: String, token: String) {
        viewModelScope.launch {
            _isSyncing.value = true
            container.syncRepository.testConnection(baseUrl, token).fold(
                onSuccess = { _message.value = "Koneksi berhasil: $it" },
                onFailure = { _message.value = "Koneksi gagal: ${it.message}" }
            )
            _isSyncing.value = false
        }
    }

    fun syncNow(locationId: Long = 1L) {
        viewModelScope.launch {
            _isSyncing.value = true
            val summary = container.syncRepository.syncNow(defaultLocationId = locationId)
            _lastSyncSummary.value = summary
            _message.value = if (summary.errorMessage != null) {
                "Sync selesai dengan catatan: ${summary.errorMessage}"
            } else {
                "Sync sukses: ${summary.pushedCount} jual terkirim, ${summary.pulledItems} produk, ${summary.pulledCustomers} pelanggan"
            }
            _isSyncing.value = false
        }
    }

    fun retryFailedQueue() {
        viewModelScope.launch {
            container.syncRepository.retryFailed()
            _message.value = "Antrean gagal dijadwalkan ulang"
        }
    }

    fun clearSyncedQueue() {
        viewModelScope.launch {
            container.syncRepository.clearSynced()
            _message.value = "Riwayat tersinkron dibersihkan"
        }
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    SyncAndPrinterViewModel(container) as T
            }
    }
}
