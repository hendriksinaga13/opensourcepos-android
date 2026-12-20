package org.opensourcepos.android.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.opensourcepos.android.data.local.dao.RecipeComponentRow
import org.opensourcepos.android.data.local.entity.DeliveryChannelConfigEntity
import org.opensourcepos.android.data.local.entity.DinnerTableEntity
import org.opensourcepos.android.data.local.entity.ItemEntity
import org.opensourcepos.android.data.local.entity.ItemModifierGroupEntity
import org.opensourcepos.android.data.local.entity.SaleEntity
import org.opensourcepos.android.data.repository.CartLineDraft
import org.opensourcepos.android.data.repository.KdsTicketWithItems
import org.opensourcepos.android.data.repository.ModifierGroupWithOptions
import org.opensourcepos.android.di.AppContainer
import org.opensourcepos.android.domain.model.KdsStatus
import org.opensourcepos.android.domain.model.OrderType

// ==================== 1. CULINARY MENU VIEWMODEL (Modifiers, Recipes/BOM, Delivery Channels) ====================

class CulinaryMenuViewModel(private val container: AppContainer) : ViewModel() {

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    val modifierGroups: StateFlow<List<ModifierGroupWithOptions>> =
        container.modifierRepository.observeGroupsWithOptions()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val itemModifierLinks: StateFlow<List<ItemModifierGroupEntity>> =
        container.modifierRepository.observeAllItemLinks()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val ingredients: StateFlow<List<ItemEntity>> =
        container.recipeRepository.observeIngredients()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val deliveryChannels: StateFlow<List<DeliveryChannelConfigEntity>> =
        container.deliveryChannelRepository.observeChannels()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun observeRecipeForMenu(menuItemId: Long): Flow<List<RecipeComponentRow>> =
        container.recipeRepository.observeRecipeForMenu(menuItemId)

    fun consumeMessage() {
        _message.value = null
    }

    // --- Modifiers ---
    fun createModifierGroup(name: String, selectionType: String, required: Boolean) {
        viewModelScope.launch {
            runCatching { container.modifierRepository.createGroup(name, selectionType, required) }
                .onSuccess { _message.value = "Grup modifier '$name' ditambahkan" }
                .onFailure { _message.value = it.message ?: "Gagal menambah grup modifier" }
        }
    }

    fun addModifierOption(groupId: Long, name: String, priceDelta: Double) {
        viewModelScope.launch {
            runCatching { container.modifierRepository.addOption(groupId, name, priceDelta) }
                .onSuccess { _message.value = "Opsi '$name' ditambahkan" }
                .onFailure { _message.value = it.message ?: "Gagal menambah opsi" }
        }
    }

    fun deleteModifierGroup(groupId: Long) {
        viewModelScope.launch { container.modifierRepository.deleteGroup(groupId) }
    }

    fun deleteModifierOption(optionId: Long) {
        viewModelScope.launch { container.modifierRepository.deleteOption(optionId) }
    }

    fun linkModifiersToItem(itemId: Long, groupIds: List<Long>) {
        viewModelScope.launch {
            runCatching { container.modifierRepository.setItemModifierGroups(itemId, groupIds) }
                .onSuccess { _message.value = "Modifier menu diperbarui" }
                .onFailure { _message.value = it.message ?: "Gagal menautkan modifier" }
        }
    }

    // --- Recipes / BOM ---
    fun addRecipeIngredient(menuItemId: Long, ingredientItemId: Long, quantity: Double, unitNote: String) {
        viewModelScope.launch {
            runCatching {
                container.recipeRepository.upsertRecipeLine(menuItemId, ingredientItemId, quantity, unitNote)
            }
                .onSuccess { _message.value = "Bahan baku ditambahkan ke resep" }
                .onFailure { _message.value = it.message ?: "Gagal menambah bahan baku" }
        }
    }

    fun removeRecipeIngredient(menuItemId: Long, ingredientItemId: Long) {
        viewModelScope.launch {
            container.recipeRepository.deleteRecipeLine(menuItemId, ingredientItemId)
            _message.value = "Bahan baku dihapus dari resep"
        }
    }

    fun applyFoodCostToMenu(menuItemId: Long) {
        viewModelScope.launch {
            runCatching { container.recipeRepository.applyFoodCostToMenu(menuItemId) }
                .onSuccess { cost -> _message.value = "HPP menu diperbarui dari resep: Rp${cost.toInt()}" }
                .onFailure { _message.value = it.message ?: "Gagal memperbarui HPP" }
        }
    }

    // --- Delivery Channels & Indonesian Culinary Preset ---
    fun saveDeliveryChannel(channel: DeliveryChannelConfigEntity) {
        viewModelScope.launch {
            container.deliveryChannelRepository.saveChannel(channel)
            _message.value = "Channel ${channel.displayName} disimpan"
        }
    }

    fun applyIndonesianCulinaryPreset() {
        viewModelScope.launch {
            container.configRepository.applyIndonesianCulinaryPreset()
            _message.value = "Preset Resto Indonesia diterapkan (Service Charge 5% + PB1 10% Cascading)"
        }
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    CulinaryMenuViewModel(container) as T
            }
    }
}

// ==================== 2. KDS VIEWMODEL (Kitchen Display System) ====================

class KdsViewModel(private val container: AppContainer) : ViewModel() {

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    val activeTickets: StateFlow<List<KdsTicketWithItems>> =
        container.kdsRepository.observeActiveKdsTickets()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun consumeMessage() {
        _message.value = null
    }

    fun advanceTicketStatus(kotId: Long, currentStatus: KdsStatus) {
        viewModelScope.launch {
            container.kdsRepository.advanceStatus(kotId, currentStatus)
            _message.value = "KOT #$kotId → ${currentStatus.next().label}"
        }
    }

    fun dispatchToKdsAndKitchenPrinter(
        saleId: Long?,
        dinnerTableName: String?,
        cashierName: String,
        orderType: OrderType,
        cartLines: List<CartLineDraft>,
        orderNote: String = ""
    ) {
        viewModelScope.launch {
            runCatching {
                val tickets = container.kdsRepository.dispatchMultiStationDeltaKot(
                    saleId = saleId,
                    dinnerTableName = dinnerTableName,
                    cashierName = cashierName,
                    orderType = orderType,
                    cartLines = cartLines,
                    orderNote = orderNote
                )
                if (tickets.isEmpty()) {
                    throw IllegalStateException("Tidak ada item baru untuk dikirim ke Dapur/Bar")
                }
                tickets.forEach { t -> container.printerRouter.printKot(t) }
                "Berhasil kirim ${tickets.size} tiket ke KDS (${tickets.joinToString { it.stationLabel }})"
            }.fold(
                onSuccess = { _message.value = it },
                onFailure = { err -> _message.value = err.message ?: "Gagal mengirim ke KDS" }
            )
        }
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    KdsViewModel(container) as T
            }
    }
}

// ==================== 3. TABLE OPS VIEWMODEL (Open Tab, Move, Merge) ====================

data class TableWithOpenTab(
    val table: DinnerTableEntity,
    val openSale: SaleEntity?
)

class TableOpsViewModel(private val container: AppContainer) : ViewModel() {

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    val tablesWithOpenTabs: StateFlow<List<TableWithOpenTab>> = combine(
        container.dinnerTableRepository.observeTables(),
        container.salesRepository.observeSuspendedSales()
    ) { tables, suspended ->
        val byTable = suspended.filter { it.dinnerTableId != null }.associateBy { it.dinnerTableId!! }
        tables.map { tbl -> TableWithOpenTab(tbl, byTable[tbl.dinnerTableId]) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun consumeMessage() {
        _message.value = null
    }

    fun moveTable(suspendedSaleId: Long, targetTableId: Long) {
        viewModelScope.launch {
            runCatching { container.tableOperationsRepository.moveTable(suspendedSaleId, targetTableId) }
                .onSuccess { _message.value = "Pesanan berhasil dipindah meja" }
                .onFailure { _message.value = it.message ?: "Gagal pindah meja" }
        }
    }

    fun mergeTables(primarySaleId: Long, secondarySaleId: Long) {
        viewModelScope.launch {
            runCatching { container.tableOperationsRepository.mergeTables(primarySaleId, secondarySaleId) }
                .onSuccess { _message.value = "Pesanan kedua meja berhasil digabung" }
                .onFailure { _message.value = it.message ?: "Gagal gabung meja" }
        }
    }

    fun addTable(name: String, areaName: String, shape: String, seats: Int) {
        viewModelScope.launch {
            runCatching { container.dinnerTableRepository.addTable(name, areaName, shape, seats) }
                .onSuccess { _message.value = "Meja '$name' ditambahkan di area $areaName" }
                .onFailure { _message.value = it.message ?: "Gagal menambah meja" }
        }
    }

    fun updateTablePosition(tableId: Long, posX: Float, posY: Float) {
        viewModelScope.launch {
            runCatching { container.dinnerTableRepository.updatePosition(tableId, posX, posY) }
                .onFailure { _message.value = it.message ?: "Gagal menyimpan posisi meja" }
        }
    }

    fun updateTableMetadata(tableId: Long, name: String, areaName: String, shape: String, seats: Int) {
        viewModelScope.launch {
            runCatching {
                container.dinnerTableRepository.updateMetadata(tableId, name, areaName, shape, seats)
            }.onSuccess { _message.value = "Properti meja '$name' diperbarui" }
                .onFailure { _message.value = it.message ?: "Gagal memperbarui meja" }
        }
    }

    fun autoArrangeArea(areaName: String?) {
        viewModelScope.launch {
            runCatching { container.dinnerTableRepository.autoArrangeArea(areaName) }
                .onSuccess { _message.value = "Denah meja dirapikan otomatis" }
                .onFailure { _message.value = it.message ?: "Gagal merapikan denah" }
        }
    }

    fun toggleTableStatus(table: DinnerTableEntity) {
        viewModelScope.launch {
            val next = if (table.status == 0) {
                org.opensourcepos.android.domain.model.DinnerTableStatus.OCCUPIED
            } else {
                org.opensourcepos.android.domain.model.DinnerTableStatus.AVAILABLE
            }
            container.dinnerTableRepository.setStatus(table.dinnerTableId, next)
            _message.value = "${table.name} ditandai ${next.label}"
        }
    }

    fun deleteTable(tableId: Long) {
        viewModelScope.launch {
            container.dinnerTableRepository.deleteTable(tableId)
            _message.value = "Meja dihapus dari denah"
        }
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    TableOpsViewModel(container) as T
            }
    }
}
