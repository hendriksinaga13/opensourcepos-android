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
import org.opensourcepos.android.data.local.dao.EmployeeWithPerson
import org.opensourcepos.android.data.local.dao.ExpenseWithCategory
import org.opensourcepos.android.data.local.entity.CashupEntity
import org.opensourcepos.android.data.local.entity.ExpenseCategoryEntity
import org.opensourcepos.android.data.local.entity.ReceivingEntity
import org.opensourcepos.android.data.repository.FullReportSnapshot
import org.opensourcepos.android.data.repository.ReceivingLineDraft
import org.opensourcepos.android.data.repository.StoreConfig
import org.opensourcepos.android.di.AppContainer
import org.opensourcepos.android.domain.calculator.CashupExpectedSummary
import org.opensourcepos.android.domain.model.OsposPermission
import org.opensourcepos.android.domain.model.ReceivingMode
import java.util.Calendar

class OperationsViewModel(
    private val container: AppContainer,
    private val locationIdFlow: StateFlow<Long>
) : ViewModel() {

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    // Receivings
    val recentReceivings: StateFlow<List<ReceivingEntity>> =
        container.receivingRepository.observeRecentReceivings()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _receivingCart = MutableStateFlow<List<ReceivingLineDraft>>(emptyList())
    val receivingCart: StateFlow<List<ReceivingLineDraft>> = _receivingCart.asStateFlow()

    // Expenses
    val expenseCategories: StateFlow<List<ExpenseCategoryEntity>> =
        container.financeAndReportRepository.observeExpenseCategories()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val expenses: StateFlow<List<ExpenseWithCategory>> =
        container.financeAndReportRepository.observeExpenses()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    // Cashup
    val activeCashup: StateFlow<CashupEntity?> =
        container.financeAndReportRepository.observeActiveCashup()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val cashupHistory: StateFlow<List<CashupEntity>> =
        container.financeAndReportRepository.observeCashupHistory()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _activeCashupExpected = MutableStateFlow<CashupExpectedSummary?>(null)
    val activeCashupExpected: StateFlow<CashupExpectedSummary?> = _activeCashupExpected.asStateFlow()

    // Reports
    private val _reportSnapshot = MutableStateFlow<FullReportSnapshot?>(null)
    val reportSnapshot: StateFlow<FullReportSnapshot?> = _reportSnapshot.asStateFlow()

    // Employees
    val employees: StateFlow<List<EmployeeWithPerson>> =
        container.authRepository.observeEmployees()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun addReceivingLine(line: ReceivingLineDraft) {
        val current = _receivingCart.value.toMutableList()
        val idx = current.indexOfFirst { it.itemId == line.itemId }
        if (idx >= 0) {
            current[idx] = current[idx].copy(quantity = current[idx].quantity + line.quantity)
        } else {
            current += line
        }
        _receivingCart.value = current
    }

    fun removeReceivingLine(itemId: Long) {
        _receivingCart.value = _receivingCart.value.filterNot { it.itemId == itemId }
    }

    fun submitReceiving(
        supplierId: Long?,
        employeeId: Long,
        mode: ReceivingMode,
        paymentType: String,
        reference: String,
        comment: String
    ) {
        val lines = _receivingCart.value
        if (lines.isEmpty()) {
            _message.value = "Tambahkan minimal satu barang"
            return
        }
        viewModelScope.launch {
            runCatching {
                container.receivingRepository.saveReceiving(
                    lines = lines,
                    supplierId = supplierId,
                    employeeId = employeeId,
                    locationId = locationIdFlow.value,
                    mode = mode,
                    paymentType = paymentType,
                    reference = reference,
                    comment = comment
                )
            }.fold(
                onSuccess = {
                    _receivingCart.value = emptyList()
                    _message.value = "Penerimaan barang disimpan & stok diperbarui"
                },
                onFailure = { _message.value = it.message ?: "Gagal menyimpan penerimaan" }
            )
        }
    }

    fun addExpenseCategory(name: String, description: String) {
        viewModelScope.launch {
            container.financeAndReportRepository.addExpenseCategory(name, description)
            _message.value = "Kategori pengeluaran ditambahkan"
        }
    }

    fun addExpense(amount: Double, paymentType: String, categoryId: Long, description: String, employeeId: Long) {
        viewModelScope.launch {
            container.financeAndReportRepository.addExpense(amount, paymentType, categoryId, description, employeeId)
            _message.value = "Pengeluaran dicatat"
        }
    }

    fun deleteExpense(expenseId: Long) {
        viewModelScope.launch {
            container.financeAndReportRepository.deleteExpense(expenseId)
            _message.value = "Pengeluaran dihapus"
        }
    }

    fun refreshCashupExpected(cashup: CashupEntity, transferAmountCash: Double = 0.0) {
        viewModelScope.launch {
            _activeCashupExpected.value =
                container.financeAndReportRepository.computeExpectedForCashup(cashup, transferAmountCash)
        }
    }

    fun openCashup(openAmountCash: Double, employeeId: Long, description: String) {
        viewModelScope.launch {
            runCatching {
                container.financeAndReportRepository.openCashup(openAmountCash, employeeId, description)
            }.fold(
                onSuccess = { _message.value = "Shift kasir berhasil dibuka" },
                onFailure = { _message.value = it.message ?: "Gagal membuka shift" }
            )
        }
    }

    fun closeCashup(
        cashup: CashupEntity,
        transferAmountCash: Double,
        countedCash: Double,
        countedCard: Double,
        countedCheck: Double,
        countedDue: Double,
        description: String,
        employeeId: Long
    ) {
        viewModelScope.launch {
            container.financeAndReportRepository.closeCashup(
                cashup, transferAmountCash, countedCash, countedCard,
                countedCheck, countedDue, description, employeeId
            )
            _activeCashupExpected.value = null
            _message.value = "Shift kasir berhasil ditutup"
        }
    }

    fun loadReport(daysBack: Int) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val cal = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                if (daysBack > 0) add(Calendar.DAY_OF_YEAR, -daysBack)
            }
            _reportSnapshot.value = container.financeAndReportRepository.loadFullReport(
                fromMillis = cal.timeInMillis,
                toMillis = now,
                locationId = locationIdFlow.value
            )
        }
    }

    fun observeEmployeeGrants(personId: Long) = container.authRepository.observePermissionIds(personId)

    fun saveEmployee(
        existingPersonId: Long?,
        firstName: String,
        lastName: String,
        phone: String,
        email: String,
        username: String,
        newPassword: String?,
        permissions: Set<OsposPermission>
    ) {
        viewModelScope.launch {
            val res = container.authRepository.saveEmployee(
                existingPersonId, firstName, lastName, phone, email,
                username, newPassword, permissions
            )
            _message.value = res.fold(
                onSuccess = { "Karyawan & hak akses disimpan" },
                onFailure = { it.message ?: "Gagal menyimpan karyawan" }
            )
        }
    }

    fun deleteEmployee(personId: Long) {
        viewModelScope.launch {
            container.authRepository.deleteEmployee(personId)
            _message.value = "Karyawan dihapus"
        }
    }

    fun saveStoreConfig(config: StoreConfig) {
        viewModelScope.launch {
            container.configRepository.saveStoreConfig(config)
            _message.value = "Konfigurasi toko disimpan"
        }
    }

    fun addStockLocation(name: String) {
        viewModelScope.launch {
            container.configRepository.addStockLocation(name)
            _message.value = "Lokasi stok ditambahkan"
        }
    }

    fun deleteStockLocation(locationId: Long) {
        viewModelScope.launch {
            container.configRepository.deleteStockLocation(locationId)
            _message.value = "Lokasi stok dihapus"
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
                    OperationsViewModel(container, locationIdFlow) as T
            }
    }
}
