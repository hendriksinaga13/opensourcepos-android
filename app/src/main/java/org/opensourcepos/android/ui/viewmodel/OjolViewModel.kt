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
import org.opensourcepos.android.data.local.entity.DeliveryChannelConfigEntity
import org.opensourcepos.android.data.repository.OjolOrderRepository
import org.opensourcepos.android.data.repository.OjolOrderWithItems
import org.opensourcepos.android.di.AppContainer
import org.opensourcepos.android.domain.model.OjolRejectReason

class OjolViewModel(
    private val ojolOrderRepository: OjolOrderRepository
) : ViewModel() {

    val activeOrders: StateFlow<List<OjolOrderWithItems>> =
        ojolOrderRepository.observeActiveOrders()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val historyOrders: StateFlow<List<OjolOrderWithItems>> =
        ojolOrderRepository.observeHistoryOrders()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val newOrderCount: StateFlow<Int> =
        ojolOrderRepository.observeNewOrderCount()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val channels: StateFlow<List<DeliveryChannelConfigEntity>> =
        ojolOrderRepository.observeChannels()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun syncNow(cashierName: String) {
        if (_isSyncing.value) return
        viewModelScope.launch {
            _isSyncing.value = true
            runCatching {
                ojolOrderRepository.syncIncomingOrders(cashierName = cashierName)
            }.onSuccess { summary ->
                _message.value = when {
                    summary.channelsChecked == 0 ->
                        "Belum ada channel Ojol dengan Base URL API. Gunakan tab Pengaturan API atau tombol Simulasi Order."
                    summary.errors.isNotEmpty() ->
                        "Sync selesai (${summary.newOrdersIngested} order baru, ${summary.autoAcceptedCount} auto-accept). Catatan: ${summary.errors.first()}"
                    else ->
                        "Sync selesai: ${summary.newOrdersIngested} order baru, ${summary.autoAcceptedCount} auto-accept"
                }
            }.onFailure { err ->
                _message.value = "Gagal sync Ojol: ${err.message}"
            }
            _isSyncing.value = false
        }
    }

    fun simulateOrder(channelCode: String, cashierName: String) {
        viewModelScope.launch {
            runCatching {
                ojolOrderRepository.simulateIncomingOrder(channelCode, cashierName)
            }.onSuccess {
                _message.value = "Order simulasi $channelCode berhasil masuk!"
            }.onFailure { err ->
                _message.value = "Gagal membuat simulasi: ${err.message}"
            }
        }
    }

    fun acceptOrder(ojolOrderId: Long, cashierName: String, prepTimeMinutes: Int = 15) {
        viewModelScope.launch {
            runCatching {
                ojolOrderRepository.acceptOrder(ojolOrderId, cashierName, prepTimeMinutes)
            }.onSuccess { res ->
                val printInfo = res.printNote?.let { " ($it)" } ?: ""
                _message.value = "Order diterima! ${res.kdsTicketsCreated} tiket dikirim ke KDS$printInfo"
            }.onFailure { err ->
                _message.value = "Gagal menerima order: ${err.message}"
            }
        }
    }

    fun rejectOrder(ojolOrderId: Long, reason: OjolRejectReason, customNote: String = "") {
        viewModelScope.launch {
            runCatching {
                ojolOrderRepository.rejectOrder(ojolOrderId, reason, customNote)
            }.onSuccess {
                _message.value = "Order ditolak (${reason.label})"
            }.onFailure { err ->
                _message.value = "Gagal menolak order: ${err.message}"
            }
        }
    }

    fun markReadyForPickup(ojolOrderId: Long) {
        viewModelScope.launch {
            runCatching {
                ojolOrderRepository.markReadyForPickup(ojolOrderId)
            }.onSuccess {
                _message.value = "Status order diperbarui: Siap Diambil Driver"
            }.onFailure { err ->
                _message.value = "Gagal memperbarui status: ${err.message}"
            }
        }
    }

    fun completeOrderAndRecordSale(ojolOrderId: Long, employeeId: Long, locationId: Long) {
        viewModelScope.launch {
            runCatching {
                ojolOrderRepository.completeOrderAndRecordSale(ojolOrderId, employeeId, locationId)
            }.onSuccess { saleId ->
                _message.value = "Order selesai! Tercatat di Penjualan #POS-$saleId & stok/resep terpotong"
            }.onFailure { err ->
                _message.value = "Gagal mencatat penjualan: ${err.message}"
            }
        }
    }

    fun saveChannelConfig(config: DeliveryChannelConfigEntity) {
        viewModelScope.launch {
            runCatching {
                ojolOrderRepository.saveChannelConfig(config)
            }.onSuccess {
                _message.value = "Konfigurasi ${config.displayName} tersimpan"
            }.onFailure { err ->
                _message.value = "Gagal menyimpan konfigurasi: ${err.message}"
            }
        }
    }

    fun testConnection(config: DeliveryChannelConfigEntity) {
        viewModelScope.launch {
            val res = ojolOrderRepository.testChannelConnection(config)
            _message.value = res.fold(
                onSuccess = { "Koneksi ${config.displayName} berhasil: $it" },
                onFailure = { "Koneksi ${config.displayName} gagal: ${it.message}" }
            )
        }
    }

    fun clearMessage() {
        _message.value = null
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    OjolViewModel(container.ojolOrderRepository) as T
            }
    }
}
