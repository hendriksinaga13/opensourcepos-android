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
import org.opensourcepos.android.data.local.entity.PromoRuleEntity
import org.opensourcepos.android.data.local.entity.TableReservationEntity
import org.opensourcepos.android.data.remote.LocalSelfOrderHttpServer
import org.opensourcepos.android.data.remote.WaiterMenuDto
import org.opensourcepos.android.data.remote.WaiterOrderLineInput
import org.opensourcepos.android.data.remote.WaiterReadyTicketDto
import org.opensourcepos.android.data.remote.WaiterSession
import org.opensourcepos.android.data.remote.WaiterTableDto
import org.opensourcepos.android.data.repository.LowStockIngredientItem
import org.opensourcepos.android.data.repository.SelfOrderSubmitLine
import org.opensourcepos.android.data.repository.SelfOrderWithItems
import org.opensourcepos.android.data.repository.StoreConfig
import org.opensourcepos.android.di.AppContainer
import org.opensourcepos.android.domain.calculator.MenuEngineeringItem
import org.opensourcepos.android.domain.model.ReservationStatus

// ==================== 1. SELF-ORDER & LAN SERVER VIEWMODEL ====================

class SelfOrderViewModel(private val container: AppContainer) : ViewModel() {
    val orders: StateFlow<List<SelfOrderWithItems>> = container.selfOrderRepository.observeOrdersWithItems()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val tables = container.dinnerTableRepository.observeTables()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val isServerRunning: StateFlow<Boolean> = container.localSelfOrderHttpServer.isRunning
    val serverPort: StateFlow<Int> = container.localSelfOrderHttpServer.boundPort

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun lanIp(): String = LocalSelfOrderHttpServer.detectLocalIpv4Address()

    fun toggleServer(port: Int) {
        if (isServerRunning.value) {
            container.localSelfOrderHttpServer.stop()
            _message.value = "Server LAN Wi-Fi dihentikan"
        } else {
            val res = container.localSelfOrderHttpServer.start(port)
            _message.value = res.fold(
                onSuccess = { "Server LAN aktif di $it" },
                onFailure = { "Gagal menyalakan server: ${it.message}" }
            )
        }
    }

    fun approveOrder(selfOrderId: Long, employeeId: Long, cashierName: String, locationId: Long) {
        viewModelScope.launch {
            runCatching { container.selfOrderRepository.approveOrder(selfOrderId, employeeId, cashierName, locationId) }
                .onSuccess { _message.value = "Self-Order disetujui & dikirim ke Dapur (KDS/Open Tab)" }
                .onFailure { _message.value = "Gagal menyetujui: ${it.message}" }
        }
    }

    fun rejectOrder(selfOrderId: Long) {
        viewModelScope.launch {
            container.selfOrderRepository.rejectOrder(selfOrderId)
            _message.value = "Self-Order ditolak"
        }
    }

    fun simulateSelfOrder(tableId: Long, firstItemId: Long, employeeId: Long, cashierName: String, locationId: Long) {
        viewModelScope.launch {
            runCatching {
                container.selfOrderRepository.submitCustomerOrder(
                    tableId = tableId,
                    customerName = "Tamu Simulasi QR",
                    orderNote = "Catatan simulasi dari HP",
                    lines = listOf(SelfOrderSubmitLine(firstItemId, 2.0, "Pedas")),
                    employeeId = employeeId,
                    cashierName = cashierName,
                    locationId = locationId
                )
            }.onSuccess { _message.value = "Simulasi QR Self-Order berhasil masuk!" }
                .onFailure { _message.value = it.message ?: "Gagal simulasi" }
        }
    }

    fun consumeMessage() { _message.value = null }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = SelfOrderViewModel(container) as T
        }
    }
}

// ==================== 2. WAITING LIST VIEWMODEL ====================

class WaitingListViewModel(private val container: AppContainer) : ViewModel() {
    val activeWaitlist = container.waitingListRepository.observeActiveWaitlist()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val tables = container.dinnerTableRepository.observeTables()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun addGuest(name: String, phone: String, partySize: Int, area: String, note: String) {
        viewModelScope.launch {
            runCatching { container.waitingListRepository.addGuest(name, phone, partySize, area, note) }
                .onSuccess { _message.value = "Antrean ${it.queueCode} (${it.guestName}) ditambahkan" }
                .onFailure { _message.value = it.message ?: "Gagal menambah antrean" }
        }
    }

    fun markCalled(waitlistId: Long) {
        viewModelScope.launch {
            container.waitingListRepository.markCalled(waitlistId)
            _message.value = "Status antrean diperbarui: Dipanggil"
        }
    }

    fun seatGuest(waitlistId: Long, tableId: Long) {
        viewModelScope.launch {
            runCatching { container.waitingListRepository.seatGuest(waitlistId, tableId) }
                .onSuccess { _message.value = "Tamu didudukkan & meja ditandai Terisi" }
                .onFailure { _message.value = it.message ?: "Gagal mendudukkan tamu" }
        }
    }

    fun cancelEntry(waitlistId: Long) {
        viewModelScope.launch {
            container.waitingListRepository.cancelEntry(waitlistId)
            _message.value = "Antrean dibatalkan"
        }
    }

    fun consumeMessage() { _message.value = null }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = WaitingListViewModel(container) as T
        }
    }
}

// ==================== 3. CULINARY ANALYTICS VIEWMODEL ====================

class CulinaryAnalyticsViewModel(private val container: AppContainer) : ViewModel() {
    private val _menuEngineering = MutableStateFlow<List<MenuEngineeringItem>>(emptyList())
    val menuEngineering: StateFlow<List<MenuEngineeringItem>> = _menuEngineering.asStateFlow()

    private val _portionMap = MutableStateFlow<Map<Long, Int>>(emptyMap())
    val portionMap: StateFlow<Map<Long, Int>> = _portionMap.asStateFlow()

    private val _lowIngredients = MutableStateFlow<List<LowStockIngredientItem>>(emptyList())
    val lowIngredients: StateFlow<List<LowStockIngredientItem>> = _lowIngredients.asStateFlow()

    fun refresh(locationId: Long) {
        viewModelScope.launch {
            _menuEngineering.value = container.culinaryAnalyticsRepository.getMenuEngineeringReport(locationId)
            _portionMap.value = container.culinaryAnalyticsRepository.computePortionAvailabilityMap(locationId)
            _lowIngredients.value = container.culinaryAnalyticsRepository.getLowStockIngredients(locationId)
        }
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = CulinaryAnalyticsViewModel(container) as T
        }
    }
}

// ==================== 4. RESERVATION & CFD VIEWMODEL ====================

class ReservationAndCfdViewModel(private val container: AppContainer) : ViewModel() {
    val upcomingReservations = container.reservationRepository.observeUpcomingReservations()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val tables = container.dinnerTableRepository.observeTables()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val cfdSnapshot = container.customerDisplayStateHolder.snapshot
    val isServerRunning = container.localSelfOrderHttpServer.isRunning
    val serverPort = container.localSelfOrderHttpServer.boundPort

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun lanIp(): String = LocalSelfOrderHttpServer.detectLocalIpv4Address()

    fun createReservation(
        tableId: Long,
        guestName: String,
        phone: String,
        partySize: Int,
        reservationTimeMillis: Long,
        depositAmount: Double,
        note: String
    ) {
        viewModelScope.launch {
            runCatching {
                container.reservationRepository.createReservation(
                    tableId = tableId,
                    guestName = guestName,
                    phoneNumber = phone,
                    partySize = partySize,
                    reservationTimeMillis = reservationTimeMillis,
                    depositAmount = depositAmount,
                    note = note
                )
            }.onSuccess { _message.value = "Reservasi untuk $guestName tersimpan" }
                .onFailure { _message.value = it.message ?: "Gagal membuat reservasi" }
        }
    }

    fun checkIn(reservationId: Long, onCheckedIn: (TableReservationEntity) -> Unit) {
        viewModelScope.launch {
            runCatching { container.reservationRepository.checkInReservation(reservationId) }
                .onSuccess { res ->
                    _message.value = "Check-In ${res.guestName} berhasil!"
                    onCheckedIn(res)
                }
                .onFailure { _message.value = it.message ?: "Gagal Check-In" }
        }
    }

    fun updateStatus(reservationId: Long, status: ReservationStatus) {
        viewModelScope.launch {
            container.reservationRepository.updateStatus(reservationId, status)
            _message.value = "Status reservasi diperbarui: ${status.label}"
        }
    }

    fun consumeMessage() { _message.value = null }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = ReservationAndCfdViewModel(container) as T
        }
    }
}

// ==================== 5. PROMOS, STAFF SHIFTS & SECURITY VIEWMODEL ====================

class EnterpriseOpsViewModel(private val container: AppContainer) : ViewModel() {
    val promos = container.promoRepository.observePromos()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val activeShifts = container.staffShiftRepository.observeActiveShifts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val recentShifts = container.staffShiftRepository.observeRecentShifts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val unusedBatchPins = container.securityRepository.observeUnusedBatchPins()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val auditLogs = container.securityRepository.observeAuditLogs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _lastGeneratedPins = MutableStateFlow<List<String>>(emptyList())
    val lastGeneratedPins: StateFlow<List<String>> = _lastGeneratedPins.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun savePromo(promo: PromoRuleEntity) {
        viewModelScope.launch {
            runCatching { container.promoRepository.savePromo(promo) }
                .onSuccess { _message.value = "Promo '${promo.name}' tersimpan" }
                .onFailure { _message.value = it.message ?: "Gagal menyimpan promo" }
        }
    }

    fun togglePromoActive(promoId: Long, active: Boolean) {
        viewModelScope.launch { container.promoRepository.setActive(promoId, active) }
    }

    fun deletePromo(promoId: Long) {
        viewModelScope.launch {
            container.promoRepository.deletePromo(promoId)
            _message.value = "Promo dihapus"
        }
    }

    fun clockIn(employeeId: Long, employeeName: String, note: String = "") {
        viewModelScope.launch {
            runCatching { container.staffShiftRepository.clockIn(employeeId, employeeName, note) }
                .onSuccess { _message.value = "$employeeName berhasil Clock-In" }
                .onFailure { _message.value = it.message ?: "Gagal Clock-In" }
        }
    }

    fun clockOut(shiftId: Long) {
        viewModelScope.launch {
            runCatching { container.staffShiftRepository.clockOut(shiftId) }
                .onSuccess { mins -> _message.value = "Clock-Out berhasil (durasi $mins menit)" }
                .onFailure { _message.value = it.message ?: "Gagal Clock-Out" }
        }
    }

    fun distributeTips(totalPool: Double) {
        viewModelScope.launch {
            runCatching { container.staffShiftRepository.distributeTipsForToday(totalPool) }
                .onSuccess { map -> _message.value = "Tips dibagi ke ${map.size} shift staf hari ini" }
                .onFailure { _message.value = it.message ?: "Gagal membagi tips" }
        }
    }

    fun generateBatchPins(count: Int = 5) {
        viewModelScope.launch {
            val pins = container.securityRepository.generateBatchOneTimePins(count)
            _lastGeneratedPins.value = pins
            _message.value = "${pins.size} PIN Sekali Pakai baru dibuat — simpan/salin sekarang"
        }
    }

    fun rotateTotpSecret() {
        viewModelScope.launch {
            container.securityRepository.rotateTotpSecret()
            _message.value = "Secret key TOTP diperbarui — scan ulang di Google Authenticator"
        }
    }

    fun saveSecurityPolicy(config: StoreConfig) {
        viewModelScope.launch {
            container.configRepository.saveStoreConfig(config)
            _message.value = "Kebijakan keamanan PIN tersimpan"
        }
    }

    fun consumeMessage() { _message.value = null }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = EnterpriseOpsViewModel(container) as T
        }
    }
}

// ==================== 6. NATIVE WAITER CLIENT VIEWMODEL ====================

class WaiterClientViewModel(private val container: AppContainer) : ViewModel() {
    private val api = container.waiterLanApiClient

    private val _session = MutableStateFlow<WaiterSession?>(null)
    val session: StateFlow<WaiterSession?> = _session.asStateFlow()

    private val _hostUrl = MutableStateFlow("http://192.168.1.10:8088")
    val hostUrl: StateFlow<String> = _hostUrl.asStateFlow()

    private val _tables = MutableStateFlow<List<WaiterTableDto>>(emptyList())
    val tables: StateFlow<List<WaiterTableDto>> = _tables.asStateFlow()

    private val _menu = MutableStateFlow<List<WaiterMenuDto>>(emptyList())
    val menu: StateFlow<List<WaiterMenuDto>> = _menu.asStateFlow()

    private val _readyTickets = MutableStateFlow<List<WaiterReadyTicketDto>>(emptyList())
    val readyTickets: StateFlow<List<WaiterReadyTicketDto>> = _readyTickets.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun updateHostUrl(url: String) { _hostUrl.value = url }

    fun login(host: String, username: String, password: String) {
        viewModelScope.launch {
            _hostUrl.value = host.trim()
            api.login(host, username, password).fold(
                onSuccess = { s ->
                    _session.value = s
                    _message.value = "Terhubung sebagai ${s.staffName}"
                    refreshAll()
                },
                onFailure = { _message.value = it.message ?: "Gagal terhubung ke Host Kasir" }
            )
        }
    }

    fun refreshAll() {
        val s = _session.value ?: return
        val host = _hostUrl.value
        viewModelScope.launch {
            api.fetchTables(host, s.token).onSuccess { _tables.value = it }
            api.fetchMenu(host, s.token).onSuccess { _menu.value = it }
            api.fetchReadyTickets(host, s.token).onSuccess { _readyTickets.value = it }
        }
    }

    fun submitOrder(tableId: Long, lines: List<WaiterOrderLineInput>, note: String) {
        val s = _session.value ?: return
        viewModelScope.launch {
            api.submitTableOrder(_hostUrl.value, s.token, tableId, lines, note).fold(
                onSuccess = {
                    _message.value = it
                    refreshAll()
                },
                onFailure = { _message.value = it.message ?: "Gagal kirim order" }
            )
        }
    }

    fun requestBill(tableId: Long) {
        val s = _session.value ?: return
        viewModelScope.launch {
            api.requestBill(_hostUrl.value, s.token, tableId).fold(
                onSuccess = { _message.value = it },
                onFailure = { _message.value = it.message ?: "Gagal meminta bill" }
            )
        }
    }

    fun disconnect() {
        _session.value = null
        _tables.value = emptyList()
        _menu.value = emptyList()
        _readyTickets.value = emptyList()
    }

    fun consumeMessage() { _message.value = null }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = WaiterClientViewModel(container) as T
        }
    }
}
