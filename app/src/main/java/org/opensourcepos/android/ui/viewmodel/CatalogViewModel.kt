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
import kotlinx.coroutines.launch
import org.opensourcepos.android.data.local.dao.CustomerWithPerson
import org.opensourcepos.android.data.local.dao.ItemWithStock
import org.opensourcepos.android.data.local.dao.SupplierWithPerson
import org.opensourcepos.android.data.local.entity.InventoryEntity
import org.opensourcepos.android.data.local.entity.ItemEntity
import org.opensourcepos.android.data.local.entity.ItemTaxEntity
import org.opensourcepos.android.di.AppContainer

@OptIn(ExperimentalCoroutinesApi::class)
class CatalogViewModel(
    private val container: AppContainer,
    private val locationIdFlow: StateFlow<Long>
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    val items: StateFlow<List<ItemWithStock>> = locationIdFlow
        .flatMapLatest { locId ->
            _searchQuery.flatMapLatest { query ->
                container.catalogRepository.searchItemsWithStock(locId, query)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val itemsWithStock: StateFlow<List<ItemWithStock>> get() = items

    val allTaxes: StateFlow<List<ItemTaxEntity>> =
        container.catalogRepository.observeAllItemTaxes()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val customers: StateFlow<List<CustomerWithPerson>> =
        container.catalogRepository.observeCustomers()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val suppliers: StateFlow<List<SupplierWithPerson>> =
        container.catalogRepository.observeSuppliers()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun updateSearch(query: String) {
        _searchQuery.value = query
    }

    fun observeInventoryLogs(itemId: Long) = container.catalogRepository.observeInventoryLogs(itemId)

    fun saveItem(
        item: ItemEntity,
        taxName: String?,
        taxPercent: Double,
        quantity: Double?,
        employeeId: Long
    ) {
        viewModelScope.launch {
            runCatching {
                container.catalogRepository.saveItem(
                    item = item,
                    taxName = taxName,
                    taxPercent = taxPercent,
                    initialOrAdjustedQty = quantity,
                    locationId = locationIdFlow.value,
                    employeeId = employeeId
                )
            }.fold(
                onSuccess = { _message.value = "Produk berhasil disimpan" },
                onFailure = { _message.value = it.message ?: "Gagal menyimpan produk" }
            )
        }
    }

    fun adjustStock(itemId: Long, delta: Double, employeeId: Long, comment: String) {
        viewModelScope.launch {
            container.catalogRepository.adjustStock(
                itemId = itemId,
                locationId = locationIdFlow.value,
                delta = delta,
                employeeId = employeeId,
                comment = comment
            )
            _message.value = "Stok diperbarui"
        }
    }

    fun deleteItem(itemId: Long) {
        viewModelScope.launch {
            container.catalogRepository.deleteItem(itemId)
            _message.value = "Produk dihapus"
        }
    }

    fun saveCustomer(
        existingPersonId: Long?,
        firstName: String,
        lastName: String,
        phone: String,
        email: String,
        address: String,
        companyName: String,
        accountNumber: String?,
        taxable: Boolean,
        discountPercent: Double
    ) {
        viewModelScope.launch {
            container.catalogRepository.saveCustomer(
                existingPersonId, firstName, lastName, phone, email, address,
                companyName, accountNumber, taxable, discountPercent
            )
            _message.value = "Pelanggan disimpan"
        }
    }

    fun deleteCustomer(personId: Long) {
        viewModelScope.launch {
            container.catalogRepository.deleteCustomer(personId)
            _message.value = "Pelanggan dihapus"
        }
    }

    fun saveSupplier(
        existingPersonId: Long?,
        companyName: String,
        agencyName: String,
        firstName: String,
        lastName: String,
        phone: String,
        email: String,
        address: String,
        category: Int
    ) {
        viewModelScope.launch {
            container.catalogRepository.saveSupplier(
                existingPersonId, companyName, agencyName, firstName, lastName,
                phone, email, address, category
            )
            _message.value = "Pemasok disimpan"
        }
    }

    fun deleteSupplier(personId: Long) {
        viewModelScope.launch {
            container.catalogRepository.deleteSupplier(personId)
            _message.value = "Pemasok dihapus"
        }
    }

    fun consumeMessage() {
        _message.value = null
    }

    companion object {
        fun factory(container: AppContainer, locationIdFlow: StateFlow<Long>): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    CatalogViewModel(container, locationIdFlow) as T
            }
    }
}
