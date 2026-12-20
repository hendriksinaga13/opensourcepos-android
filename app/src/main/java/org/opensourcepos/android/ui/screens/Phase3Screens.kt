package org.opensourcepos.android.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.RequestQuote
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import org.opensourcepos.android.data.local.dao.ItemWithStock
import org.opensourcepos.android.data.local.entity.ReceivableEntity
import org.opensourcepos.android.data.local.entity.StockLocationEntity
import org.opensourcepos.android.data.repository.StoreConfig
import org.opensourcepos.android.data.repository.TransferLineInput
import org.opensourcepos.android.domain.calculator.ReceiptFormatter
import org.opensourcepos.android.domain.model.OpnameStatus
import org.opensourcepos.android.domain.model.PaymentType
import org.opensourcepos.android.domain.model.ReceivableStatus
import org.opensourcepos.android.domain.model.TransferStatus
import org.opensourcepos.android.ui.components.EmptyStateView
import org.opensourcepos.android.ui.components.OsposTopBar
import org.opensourcepos.android.ui.components.formatDateTime
import org.opensourcepos.android.ui.viewmodel.BackupExportViewModel
import org.opensourcepos.android.ui.viewmodel.CatalogViewModel
import org.opensourcepos.android.ui.viewmodel.CsvExportTarget
import org.opensourcepos.android.ui.viewmodel.InventoryOpsViewModel
import org.opensourcepos.android.ui.viewmodel.ReceivablesViewModel

// ==================== 1. STOCK TRANSFERS SCREEN ====================

@Composable
fun StockTransfersScreen(
    employeeId: Long,
    locations: List<StockLocationEntity>,
    catalogViewModel: CatalogViewModel,
    inventoryOpsViewModel: InventoryOpsViewModel,
    onBack: () -> Unit
) {
    val transfers by inventoryOpsViewModel.transfers.collectAsState()
    val items by catalogViewModel.itemsWithStock.collectAsState()
    val message by inventoryOpsViewModel.message.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    var showCreate by remember { mutableStateOf(false) }

    LaunchedEffect(message) {
        message?.let { snackbar.showSnackbar(it); inventoryOpsViewModel.consumeMessage() }
    }

    Scaffold(
        topBar = { OsposTopBar(title = "Transfer Stok Antar Lokasi", onBack = onBack) },
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            FloatingActionButton(onClick = { showCreate = true }) {
                Icon(Icons.Default.Add, contentDescription = "Buat Transfer")
            }
        }
    ) { padding ->
        if (transfers.isEmpty()) {
            EmptyStateView(
                icon = Icons.Default.SwapHoriz,
                message = "Belum ada transfer stok. Pastikan minimal ada 2 lokasi stok di Konfigurasi.",
                modifier = Modifier.padding(padding)
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(transfers, key = { it.transferId }) { tr ->
                    val fromName = locations.firstOrNull { it.locationId == tr.fromLocationId }?.locationName ?: "Loc #${tr.fromLocationId}"
                    val toName = locations.firstOrNull { it.locationId == tr.toLocationId }?.locationName ?: "Loc #${tr.toLocationId}"
                    val status = TransferStatus.fromCode(tr.status)
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Transfer #${tr.transferId}", fontWeight = FontWeight.Bold)
                                Text(
                                    status.label,
                                    color = when (status) {
                                        TransferStatus.RECEIVED -> MaterialTheme.colorScheme.tertiary
                                        TransferStatus.CANCELED -> MaterialTheme.colorScheme.error
                                        TransferStatus.IN_TRANSIT -> MaterialTheme.colorScheme.primary
                                    },
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Text("$fromName → $toName", style = MaterialTheme.typography.bodyMedium)
                            Text("Dibuat: ${formatDateTime(tr.createdAt)}", style = MaterialTheme.typography.labelSmall)
                            if (tr.note.isNotBlank()) Text("Catatan: ${tr.note}", style = MaterialTheme.typography.bodySmall)
                            if (status == TransferStatus.IN_TRANSIT) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = { inventoryOpsViewModel.receiveTransfer(tr.transferId, employeeId) }) {
                                        Text("Terima Barang")
                                    }
                                    OutlinedButton(onClick = { inventoryOpsViewModel.cancelTransfer(tr.transferId, employeeId) }) {
                                        Text("Batalkan")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreate) {
        CreateStockTransferDialog(
            locations = locations,
            items = items,
            onDismiss = { showCreate = false },
            onSubmit = { fromId, toId, lines, immediate, note ->
                inventoryOpsViewModel.createTransfer(fromId, toId, lines, employeeId, immediate, note)
                showCreate = false
            }
        )
    }
}

@Composable
private fun CreateStockTransferDialog(
    locations: List<StockLocationEntity>,
    items: List<ItemWithStock>,
    onDismiss: () -> Unit,
    onSubmit: (Long, Long, List<TransferLineInput>, Boolean, String) -> Unit
) {
    var fromId by remember { mutableStateOf(locations.firstOrNull()?.locationId ?: 1L) }
    var toId by remember { mutableStateOf(locations.getOrNull(1)?.locationId ?: fromId) }
    var immediate by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf("") }
    val qtyMap = remember { mutableStateMapOf<Long, Double>() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Buat Transfer Stok") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Lokasi Asal:", style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(locations) { loc ->
                        FilterChip(selected = fromId == loc.locationId, onClick = { fromId = loc.locationId }, label = { Text(loc.locationName) })
                    }
                }
                Text("Lokasi Tujuan:", style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(locations) { loc ->
                        FilterChip(selected = toId == loc.locationId, onClick = { toId = loc.locationId }, label = { Text(loc.locationName) })
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Langsung Selesai (1-Tahap)")
                    Switch(checked = immediate, onCheckedChange = { immediate = it })
                }
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Catatan") }, singleLine = true)
                HorizontalDivider()
                Text("Pilih Produk:", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelMedium)
                items.forEach { iws ->
                    val q = qtyMap[iws.item.itemId] ?: 0.0
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(iws.item.name, style = MaterialTheme.typography.bodySmall)
                            Text("Qty: ${q.toInt()}", style = MaterialTheme.typography.labelSmall)
                        }
                        Row {
                            TextButton(onClick = {
                                if (q > 1.0) qtyMap[iws.item.itemId] = q - 1.0 else qtyMap.remove(iws.item.itemId)
                            }) { Text("-") }
                            TextButton(onClick = { qtyMap[iws.item.itemId] = q + 1.0 }) { Text("+") }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = fromId != toId && qtyMap.isNotEmpty(),
                onClick = {
                    val lines = qtyMap.mapNotNull { (id, qty) ->
                        val name = items.firstOrNull { it.item.itemId == id }?.item?.name ?: return@mapNotNull null
                        TransferLineInput(id, name, qty)
                    }
                    onSubmit(fromId, toId, lines, immediate, note)
                }
            ) { Text("Kirim") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } }
    )
}

// ==================== 2. STOCK OPNAME SCREEN ====================

@Composable
fun StockOpnameScreen(
    employeeId: Long,
    activeLocationId: Long,
    inventoryOpsViewModel: InventoryOpsViewModel,
    onBack: () -> Unit
) {
    val opnames by inventoryOpsViewModel.opnames.collectAsState()
    val message by inventoryOpsViewModel.message.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    var activeOpnameId by remember { mutableStateOf<Long?>(null) }

    LaunchedEffect(message) {
        message?.let { snackbar.showSnackbar(it); inventoryOpsViewModel.consumeMessage() }
    }

    Scaffold(
        topBar = {
            OsposTopBar(
                title = if (activeOpnameId == null) "Stock Opname" else "Sesi Opname #$activeOpnameId",
                onBack = {
                    if (activeOpnameId != null) activeOpnameId = null else onBack()
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            if (activeOpnameId == null) {
                FloatingActionButton(onClick = {
                    inventoryOpsViewModel.startOpname(activeLocationId, employeeId, "Opname Berkala") { id ->
                        activeOpnameId = id
                    }
                }) {
                    Icon(Icons.Default.Add, contentDescription = "Mulai Sesi Opname")
                }
            }
        }
    ) { padding ->
        val currentId = activeOpnameId
        if (currentId == null) {
            if (opnames.isEmpty()) {
                EmptyStateView(
                    icon = Icons.Default.FactCheck,
                    message = "Belum ada sesi Stock Opname. Tekan + untuk memulai audit stok.",
                    modifier = Modifier.padding(padding)
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(opnames, key = { it.opnameId }) { op ->
                        val st = OpnameStatus.fromCode(op.status)
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { activeOpnameId = op.opnameId }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text("Opname #${op.opnameId}", fontWeight = FontWeight.Bold)
                                    Text(formatDateTime(op.createdAt), style = MaterialTheme.typography.labelSmall)
                                }
                                Text(
                                    st.label,
                                    color = if (st == OpnameStatus.FINALIZED) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
        } else {
            val opname = opnames.firstOrNull { it.opnameId == currentId }
            val isDraft = opname?.status == OpnameStatus.DRAFT.code
            val lines by inventoryOpsViewModel.observeOpnameItems(currentId).collectAsState(initial = emptyList())

            Column(
                modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (isDraft) {
                    Button(
                        onClick = { inventoryOpsViewModel.finalizeOpname(currentId, employeeId) },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Finalize & Sesuaikan Stok Sekarang") }
                }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                    items(lines, key = { it.itemId }) { line ->
                        var countText by remember(line.countedQuantity) { mutableStateOf(line.countedQuantity.toString()) }
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(line.itemName, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "Sistem: ${line.systemQuantity} | Selisih: ${if (line.variance > 0) "+${line.variance}" else "${line.variance}"}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (line.variance != 0.0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (isDraft) {
                                    OutlinedTextField(
                                        value = countText,
                                        onValueChange = {
                                            countText = it
                                            it.toDoubleOrNull()?.let { v ->
                                                inventoryOpsViewModel.updateOpnameCount(currentId, line.itemId, v)
                                            }
                                        },
                                        label = { Text("Fisik") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        modifier = Modifier.weight(0.55f)
                                    )
                                } else {
                                    Text("Fisik: ${line.countedQuantity}", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ==================== 3. RECEIVABLES SCREEN (PIUTANG TEMPO / AR) ====================

@Composable
fun ReceivablesScreen(
    employeeId: Long,
    config: StoreConfig,
    viewModel: ReceivablesViewModel,
    onBack: () -> Unit
) {
    val receivables by viewModel.receivables.collectAsState()
    val message by viewModel.message.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    var payingTarget by remember { mutableStateOf<ReceivableEntity?>(null) }

    LaunchedEffect(message) {
        message?.let { snackbar.showSnackbar(it); viewModel.consumeMessage() }
    }

    Scaffold(
        topBar = { OsposTopBar(title = "Piutang Tempo (AR)", onBack = onBack) },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        if (receivables.isEmpty()) {
            EmptyStateView(
                icon = Icons.Default.RequestQuote,
                message = "Tidak ada piutang tempo. Transaksi dengan metode Tempo / Due akan muncul di sini.",
                modifier = Modifier.padding(padding)
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(receivables, key = { it.receivableId }) { rec ->
                    val st = ReceivableStatus.fromCode(rec.status)
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(rec.invoiceNumber, fontWeight = FontWeight.Bold)
                                Text(
                                    st.label,
                                    color = when (st) {
                                        ReceivableStatus.PAID -> MaterialTheme.colorScheme.tertiary
                                        ReceivableStatus.PARTIAL -> MaterialTheme.colorScheme.primary
                                        ReceivableStatus.UNPAID -> MaterialTheme.colorScheme.error
                                    },
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Text(
                                "Total: ${ReceiptFormatter.formatMoney(rec.totalAmount, config.currencySymbol)} • Dibayar: ${ReceiptFormatter.formatMoney(rec.paidAmount, config.currencySymbol)}",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                "Sisa Piutang: ${ReceiptFormatter.formatMoney(rec.remainingAmount, config.currencySymbol)}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (rec.remainingAmount > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary
                            )
                            if (st != ReceivableStatus.PAID) {
                                Button(onClick = { payingTarget = rec }) { Text("Catat Cicilan / Pelunasan") }
                            }
                        }
                    }
                }
            }
        }
    }

    payingTarget?.let { target ->
        var amountText by remember(target) { mutableStateOf(target.remainingAmount.toString()) }
        var method by remember { mutableStateOf(PaymentType.CASH) }
        var note by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { payingTarget = null },
            title = { Text("Bayar Piutang ${target.invoiceNumber}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Sisa: ${ReceiptFormatter.formatMoney(target.remainingAmount, config.currencySymbol)}", fontWeight = FontWeight.Bold)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf(PaymentType.CASH, PaymentType.TRANSFER_QRIS, PaymentType.DEBIT_CARD, PaymentType.CHECK)) { m ->
                            FilterChip(selected = method == m, onClick = { method = m }, label = { Text(m.label) })
                        }
                    }
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it },
                        label = { Text("Nominal Cicilan") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                    OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Catatan") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    val amt = amountText.toDoubleOrNull() ?: 0.0
                    viewModel.recordPayment(target.receivableId, amt, method.code, employeeId, note)
                    payingTarget = null
                }) { Text("Simpan Pembayaran") }
            },
            dismissButton = { TextButton(onClick = { payingTarget = null }) { Text("Batal") } }
        )
    }
}

// ==================== 4. BACKUP & EXPORT SCREEN ====================

@Composable
fun BackupExportScreen(
    activeLocationId: Long,
    viewModel: BackupExportViewModel,
    onBack: () -> Unit
) {
    val message by viewModel.message.collectAsState()
    val busy by viewModel.busy.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    var pendingCsvTarget by remember { mutableStateOf<CsvExportTarget?>(null) }

    LaunchedEffect(message) {
        message?.let { snackbar.showSnackbar(it); viewModel.consumeMessage() }
    }

    val backupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri -> uri?.let { viewModel.backupDatabaseToUri(it) } }

    val restoreLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let { viewModel.restoreDatabaseFromUri(it) } }

    val csvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        val tgt = pendingCsvTarget
        if (uri != null && tgt != null) {
            viewModel.exportCsvToUri(tgt, activeLocationId, uri)
        }
        pendingCsvTarget = null
    }

    val pdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri -> uri?.let { viewModel.exportReportPdfToUri(activeLocationId, daysBack = 30, uri = it) } }

    Scaffold(
        topBar = { OsposTopBar(title = "Backup, Restore & Export", onBack = onBack) },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (busy) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CircularProgressIndicator(modifier = Modifier.height(20.dp), strokeWidth = 2.dp)
                    Text("Memproses berkas...")
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Backup, contentDescription = null)
                        Text("Backup & Restore Database (ZIP + SHA-256)", fontWeight = FontWeight.Bold)
                    }
                    Text(
                        "Backup mencakup snapshot penuh database SQLite beserta manifest & checksum SHA-256 via Storage Access Framework.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            enabled = !busy,
                            onClick = { backupLauncher.launch("ospos_backup_${System.currentTimeMillis()}.zip") },
                            modifier = Modifier.weight(1f)
                        ) { Text("Buat Backup ZIP") }
                        OutlinedButton(
                            enabled = !busy,
                            onClick = { restoreLauncher.launch(arrayOf("application/zip", "application/octet-stream")) },
                            modifier = Modifier.weight(1f)
                        ) { Text("Restore ZIP") }
                    }
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Export Laporan PDF", fontWeight = FontWeight.Bold)
                    Button(
                        enabled = !busy,
                        onClick = { pdfLauncher.launch("ospos_laporan_30hari.pdf") },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Export PDF Ringkasan 30 Hari") }
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Export Data ke CSV (Excel)", fontWeight = FontWeight.Bold)
                    CsvExportTarget.entries.forEach { target ->
                        OutlinedButton(
                            enabled = !busy,
                            onClick = {
                                pendingCsvTarget = target
                                csvLauncher.launch(target.fileName)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Export CSV: ${target.label}") }
                    }
                }
            }
        }
    }
}
