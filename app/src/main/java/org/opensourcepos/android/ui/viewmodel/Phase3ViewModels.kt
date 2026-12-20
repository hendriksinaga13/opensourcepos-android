package org.opensourcepos.android.ui.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.opensourcepos.android.data.local.entity.ReceivableEntity
import org.opensourcepos.android.data.local.entity.ReceivablePaymentEntity
import org.opensourcepos.android.data.local.entity.StockOpnameEntity
import org.opensourcepos.android.data.local.entity.StockOpnameItemEntity
import org.opensourcepos.android.data.local.entity.StockTransferEntity
import org.opensourcepos.android.data.repository.TransferLineInput
import org.opensourcepos.android.di.AppContainer
import org.opensourcepos.android.domain.export.CsvExporter
import org.opensourcepos.android.domain.export.ReportPdfGenerator
import org.opensourcepos.android.domain.export.ReportPdfInput
import java.util.Calendar

// ==================== 1. INVENTORY OPS VIEWMODEL (Stock Transfer & Opname) ====================

class InventoryOpsViewModel(private val container: AppContainer) : ViewModel() {

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    val transfers: StateFlow<List<StockTransferEntity>> = container.stockTransferRepository.observeTransfers()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val opnames: StateFlow<List<StockOpnameEntity>> = container.stockOpnameRepository.observeOpnames()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun observeOpnameItems(opnameId: Long): Flow<List<StockOpnameItemEntity>> =
        container.stockOpnameRepository.observeOpnameItems(opnameId)

    fun consumeMessage() {
        _message.value = null
    }

    fun createTransfer(
        fromLocationId: Long,
        toLocationId: Long,
        items: List<TransferLineInput>,
        employeeId: Long,
        completeImmediately: Boolean,
        note: String
    ) {
        viewModelScope.launch {
            runCatching {
                container.stockTransferRepository.createTransfer(
                    fromLocationId = fromLocationId,
                    toLocationId = toLocationId,
                    items = items,
                    employeeId = employeeId,
                    completeImmediately = completeImmediately,
                    note = note
                )
            }
                .onSuccess { id ->
                    _message.value = if (completeImmediately) {
                        "Transfer #$id selesai dipindahkan"
                    } else {
                        "Transfer #$id dikirim (Dalam Perjalanan)"
                    }
                }
                .onFailure { _message.value = it.message ?: "Gagal membuat transfer stok" }
        }
    }

    fun receiveTransfer(transferId: Long, employeeId: Long) {
        viewModelScope.launch {
            runCatching { container.stockTransferRepository.receiveTransfer(transferId, employeeId) }
                .onSuccess { _message.value = "Transfer #$transferId berhasil diterima" }
                .onFailure { _message.value = it.message ?: "Gagal menerima transfer" }
        }
    }

    fun cancelTransfer(transferId: Long, employeeId: Long) {
        viewModelScope.launch {
            runCatching { container.stockTransferRepository.cancelTransfer(transferId, employeeId) }
                .onSuccess { _message.value = "Transfer #$transferId dibatalkan & stok dikembalikan" }
                .onFailure { _message.value = it.message ?: "Gagal membatalkan transfer" }
        }
    }

    fun startOpname(locationId: Long, employeeId: Long, note: String, onStarted: (Long) -> Unit = {}) {
        viewModelScope.launch {
            runCatching { container.stockOpnameRepository.startOpnameSession(locationId, employeeId, note) }
                .onSuccess { id ->
                    _message.value = "Sesi Stock Opname #$id dibuat"
                    onStarted(id)
                }
                .onFailure { _message.value = it.message ?: "Gagal memulai stock opname" }
        }
    }

    fun updateOpnameCount(opnameId: Long, itemId: Long, countedQty: Double) {
        viewModelScope.launch {
            runCatching { container.stockOpnameRepository.updateCountedQuantity(opnameId, itemId, countedQty) }
                .onFailure { _message.value = it.message ?: "Gagal mengubah hitungan" }
        }
    }

    fun finalizeOpname(opnameId: Long, employeeId: Long) {
        viewModelScope.launch {
            runCatching { container.stockOpnameRepository.finalizeOpname(opnameId, employeeId) }
                .onSuccess { adjusted ->
                    _message.value = "Opname #$opnameId selesai ($adjusted item disesuaikan)"
                }
                .onFailure { _message.value = it.message ?: "Gagal menyelesaikan opname" }
        }
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    InventoryOpsViewModel(container) as T
            }
    }
}

// ==================== 2. RECEIVABLES VIEWMODEL (Piutang Tempo / AR) ====================

class ReceivablesViewModel(private val container: AppContainer) : ViewModel() {

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    val receivables: StateFlow<List<ReceivableEntity>> = container.receivableRepository.observeAllReceivables()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun observePayments(receivableId: Long): Flow<List<ReceivablePaymentEntity>> =
        container.receivableRepository.observePayments(receivableId)

    fun consumeMessage() {
        _message.value = null
    }

    fun recordPayment(
        receivableId: Long,
        amount: Double,
        paymentType: String,
        employeeId: Long,
        note: String
    ) {
        viewModelScope.launch {
            runCatching {
                container.receivableRepository.recordInstallmentPayment(
                    receivableId = receivableId,
                    amount = amount,
                    paymentType = paymentType,
                    employeeId = employeeId,
                    note = note
                )
            }
                .onSuccess { updated ->
                    _message.value = if (updated.remainingAmount <= 0.0) {
                        "Faktur ${updated.invoiceNumber} LUNAS!"
                    } else {
                        "Cicilan dicatat. Sisa: ${updated.remainingAmount}"
                    }
                }
                .onFailure { _message.value = it.message ?: "Gagal mencatat cicilan" }
        }
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    ReceivablesViewModel(container) as T
            }
    }
}

// ==================== 3. BACKUP & EXPORT VIEWMODEL ====================

enum class CsvExportTarget(val fileName: String, val label: String) {
    ITEMS("ospos_items.csv", "Master Produk & Stok"),
    SALES("ospos_sales.csv", "Riwayat Penjualan"),
    CUSTOMERS("ospos_customers.csv", "Daftar Pelanggan"),
    EXPENSES("ospos_expenses.csv", "Daftar Pengeluaran"),
    RECEIVABLES("ospos_receivables.csv", "Daftar Piutang Tempo")
}

class BackupExportViewModel(private val container: AppContainer) : ViewModel() {

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    fun consumeMessage() {
        _message.value = null
    }

    fun backupDatabaseToUri(uri: Uri) {
        viewModelScope.launch {
            _busy.value = true
            val result = runCatching {
                val out = container.appContext.contentResolver.openOutputStream(uri)
                    ?: throw IllegalStateException("Tidak dapat membuka berkas tujuan")
                out.use { stream ->
                    container.backupRestoreRepository.createVerifiedBackupZip(stream).getOrThrow()
                }
            }
            result.fold(
                onSuccess = { meta ->
                    _message.value = "Backup ZIP berhasil (v${meta.schemaVersion}, SHA-256: ${meta.sha256.take(10)}...)"
                },
                onFailure = { err -> _message.value = "Backup gagal: ${err.message}" }
            )
            _busy.value = false
        }
    }

    fun restoreDatabaseFromUri(uri: Uri) {
        viewModelScope.launch {
            _busy.value = true
            val result = runCatching {
                val inp = container.appContext.contentResolver.openInputStream(uri)
                    ?: throw IllegalStateException("Tidak dapat membaca berkas backup")
                inp.use { stream ->
                    container.backupRestoreRepository.verifyAndRestoreBackupZip(stream).getOrThrow()
                }
            }
            result.fold(
                onSuccess = { meta ->
                    _message.value = "Restore berhasil (${meta.companyName}, v${meta.schemaVersion}). Silakan buka ulang aplikasi."
                },
                onFailure = { err -> _message.value = "Restore ditolak: ${err.message}" }
            )
            _busy.value = false
        }
    }

    fun exportCsvToUri(target: CsvExportTarget, locationId: Long, uri: Uri) {
        viewModelScope.launch {
            _busy.value = true
            val result = runCatching {
                val csv = when (target) {
                    CsvExportTarget.ITEMS -> {
                        val rows = container.catalogRepository.observeItemsWithStock(locationId).first()
                        CsvExporter.buildCsv(
                            listOf("item_id", "name", "category", "barcode", "cost_price", "unit_price", "stock_qty", "reorder_level"),
                            rows.map {
                                listOf(
                                    it.item.itemId, it.item.name, it.item.category,
                                    it.item.itemNumber.orEmpty(), it.item.costPrice, it.item.unitPrice,
                                    it.stockQuantity, it.item.reorderLevel
                                )
                            }
                        )
                    }
                    CsvExportTarget.SALES -> {
                        val rows = container.salesRepository.observeRecentCompletedSales().first()
                        CsvExporter.buildCsv(
                            listOf("sale_id", "invoice_number", "sale_time", "subtotal", "discount", "tax", "grand_total"),
                            rows.map {
                                listOf(it.saleId, it.invoiceNumber.orEmpty(), it.saleTime, it.subtotal, it.totalDiscount, it.totalTax, it.grandTotal)
                            }
                        )
                    }
                    CsvExportTarget.CUSTOMERS -> {
                        val rows = container.catalogRepository.observeCustomers().first()
                        CsvExporter.buildCsv(
                            listOf("person_id", "full_name", "phone", "email", "company", "discount_percent", "points"),
                            rows.map {
                                listOf(
                                    it.customer.personId, it.person.fullName, it.person.phoneNumber,
                                    it.person.email, it.customer.companyName, it.customer.discountPercent, it.customer.points
                                )
                            }
                        )
                    }
                    CsvExportTarget.EXPENSES -> {
                        val rows = container.financeAndReportRepository.observeExpenses().first()
                        CsvExporter.buildCsv(
                            listOf("expense_id", "date", "category", "payment_type", "amount", "description"),
                            rows.map { listOf(it.expenseId, it.date, it.categoryName, it.paymentType, it.amount, it.description) }
                        )
                    }
                    CsvExportTarget.RECEIVABLES -> {
                        val rows = container.receivableRepository.observeAllReceivables().first()
                        CsvExporter.buildCsv(
                            listOf("receivable_id", "invoice_number", "total_amount", "paid_amount", "remaining_amount", "status"),
                            rows.map { listOf(it.receivableId, it.invoiceNumber, it.totalAmount, it.paidAmount, it.remainingAmount, it.status) }
                        )
                    }
                }
                val out = container.appContext.contentResolver.openOutputStream(uri)
                    ?: throw IllegalStateException("Gagal membuka berkas CSV")
                out.use { it.write(csv.toByteArray(Charsets.UTF_8)) }
            }
            result.fold(
                onSuccess = { _message.value = "Export CSV ${target.label} berhasil" },
                onFailure = { err -> _message.value = "Gagal export CSV: ${err.message}" }
            )
            _busy.value = false
        }
    }

    fun exportReportPdfToUri(locationId: Long, daysBack: Int, uri: Uri) {
        viewModelScope.launch {
            _busy.value = true
            val result = runCatching {
                val cfg = container.configRepository.getStoreConfig()
                val now = System.currentTimeMillis()
                val cal = Calendar.getInstance().apply {
                    add(Calendar.DAY_OF_YEAR, -daysBack)
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                val snapshot = container.financeAndReportRepository.loadFullReport(cal.timeInMillis, now, locationId)
                val period = when (daysBack) {
                    0 -> "Hari Ini"
                    7 -> "7 Hari Terakhir"
                    else -> "$daysBack Hari Terakhir"
                }
                val pdfInput = ReportPdfInput(
                    companyName = cfg.companyName,
                    periodLabel = period,
                    currencySymbol = cfg.currencySymbol,
                    transactionCount = snapshot.salesSummary.transactionCount,
                    grossSales = snapshot.salesSummary.grandTotal,
                    totalDiscount = snapshot.salesSummary.totalDiscount,
                    totalTax = snapshot.salesSummary.totalTax,
                    totalCogs = snapshot.totalCogs,
                    grossProfit = snapshot.grossProfit,
                    totalExpenses = snapshot.totalExpenses,
                    paymentRows = snapshot.paymentBreakdown.map { it.paymentType to it.totalAmount },
                    topItems = snapshot.topItems.map { Triple(it.itemName, it.totalQuantity, it.totalRevenue) }
                )
                val out = container.appContext.contentResolver.openOutputStream(uri)
                    ?: throw IllegalStateException("Gagal membuka berkas PDF")
                out.use { ReportPdfGenerator.generateSummaryPdf(pdfInput, it) }
            }
            result.fold(
                onSuccess = { _message.value = "Export PDF Laporan berhasil disimpan" },
                onFailure = { err -> _message.value = "Gagal export PDF: ${err.message}" }
            )
            _busy.value = false
        }
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    BackupExportViewModel(container) as T
            }
    }
}
