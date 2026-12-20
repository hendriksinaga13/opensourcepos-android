package org.opensourcepos.android.ui.screens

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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.TableRestaurant
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import org.opensourcepos.android.data.repository.StoreConfig
import org.opensourcepos.android.domain.calculator.ReceiptFormatter
import org.opensourcepos.android.domain.model.DinnerTableStatus
import org.opensourcepos.android.domain.model.SyncQueueStatus
import org.opensourcepos.android.ui.components.BarcodeScannerDialog
import org.opensourcepos.android.ui.components.EmptyStateView
import org.opensourcepos.android.ui.components.OsposTopBar
import org.opensourcepos.android.ui.components.formatDateTime
import org.opensourcepos.android.ui.viewmodel.LoyaltyAndTableViewModel
import org.opensourcepos.android.ui.viewmodel.SyncAndPrinterViewModel

// ==================== 1. GIFTCARDS SCREEN ====================

@Composable
fun GiftcardsScreen(
    config: StoreConfig,
    viewModel: LoyaltyAndTableViewModel,
    onBack: () -> Unit
) {
    val giftcards by viewModel.giftcards.collectAsState()
    val message by viewModel.message.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    var showCreateDialog by remember { mutableStateOf(false) }

    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(it)
            viewModel.consumeMessage()
        }
    }

    Scaffold(
        topBar = { OsposTopBar(title = "Giftcards / Kartu Hadiah", onBack = onBack) },
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            FloatingActionButton(onClick = { showCreateDialog = true }) {
                Icon(Icons.Default.Add, contentDescription = "Tambah / Top-Up Giftcard")
            }
        }
    ) { padding ->
        if (giftcards.isEmpty()) {
            EmptyStateView(
                icon = Icons.Default.CardGiftcard,
                message = "Belum ada giftcard. Tekan + untuk menerbitkan atau top-up kartu hadiah.",
                modifier = Modifier.padding(padding)
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(giftcards, key = { it.giftcardId }) { card ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("No: ${card.giftcardNumber}", fontWeight = FontWeight.SemiBold)
                                Text(
                                    "Saldo: ${ReceiptFormatter.formatMoney(card.value, config.currencySymbol)}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    "Dibuat: ${formatDateTime(card.recordTime)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { viewModel.deleteGiftcard(card.giftcardId) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Hapus Giftcard")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        var number by remember { mutableStateOf("") }
        var amount by remember { mutableStateOf("100000") }
        var showScanner by remember { mutableStateOf(false) }

        if (showScanner) {
            BarcodeScannerDialog(
                onBarcodeDetected = { code ->
                    number = code
                    showScanner = false
                },
                onDismiss = { showScanner = false }
            )
        }

        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("Terbitkan / Top-Up Giftcard") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = number,
                            onValueChange = { number = it },
                            label = { Text("Nomor Kartu*") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { showScanner = true }) {
                            Icon(Icons.Default.QrCodeScanner, contentDescription = "Scan")
                        }
                    }
                    OutlinedTextField(
                        value = amount,
                        onValueChange = { amount = it },
                        label = { Text("Nominal Saldo / Top-Up*") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = number.isNotBlank() && (amount.toDoubleOrNull() ?: 0.0) > 0.0,
                    onClick = {
                        viewModel.createOrTopUpGiftcard(number, amount.toDoubleOrNull() ?: 0.0)
                        showCreateDialog = false
                    }
                ) { Text("Simpan") }
            },
            dismissButton = { TextButton(onClick = { showCreateDialog = false }) { Text("Batal") } }
        )
    }
}

// ==================== 2. DINNER TABLES SCREEN ====================

@Composable
fun DinnerTablesScreen(
    viewModel: LoyaltyAndTableViewModel,
    onOpenTableInPos: (Long) -> Unit,
    onBack: () -> Unit
) {
    val tables by viewModel.dinnerTables.collectAsState()
    val message by viewModel.message.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    var newTableName by remember { mutableStateOf("") }

    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(it)
            viewModel.consumeMessage()
        }
    }

    Scaffold(
        topBar = { OsposTopBar(title = "Meja / Dinner Tables", onBack = onBack) },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = newTableName,
                    onValueChange = { newTableName = it },
                    label = { Text("Nama Meja Baru (mis. Meja VIP 1)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    enabled = newTableName.isNotBlank(),
                    onClick = {
                        viewModel.addDinnerTable(newTableName)
                        newTableName = ""
                    }
                ) { Text("Tambah") }
            }

            if (tables.isEmpty()) {
                EmptyStateView(icon = Icons.Default.TableRestaurant, message = "Belum ada meja terdaftar.")
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 156.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(tables, key = { it.dinnerTableId }) { table ->
                        val status = DinnerTableStatus.fromCode(table.status)
                        val isOccupied = status == DinnerTableStatus.OCCUPIED
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenTableInPos(table.dinnerTableId) },
                            colors = CardDefaults.cardColors(
                                containerColor = if (isOccupied) {
                                    MaterialTheme.colorScheme.errorContainer
                                } else {
                                    MaterialTheme.colorScheme.secondaryContainer
                                }
                            )
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(table.name, fontWeight = FontWeight.Bold)
                                    IconButton(onClick = { viewModel.deleteDinnerTable(table.dinnerTableId) }) {
                                        Icon(Icons.Default.Delete, contentDescription = "Hapus Meja")
                                    }
                                }
                                Text(
                                    status.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isOccupied) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    TextButton(onClick = { viewModel.toggleTableStatus(table) }) {
                                        Text(if (isOccupied) "Kosongkan" else "Tandai Terisi")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ==================== 3. REST SYNC SCREEN ====================

@Composable
fun SyncScreen(
    config: StoreConfig,
    activeLocationId: Long,
    viewModel: SyncAndPrinterViewModel,
    onBack: () -> Unit
) {
    val queue by viewModel.syncQueue.collectAsState()
    val isSyncing by viewModel.isSyncing.collectAsState()
    val message by viewModel.message.collectAsState()
    val snackbar = remember { SnackbarHostState() }

    var syncEnabled by remember(config) { mutableStateOf(config.syncEnabled) }
    var baseUrl by remember(config) { mutableStateOf(config.syncBaseUrl) }
    var apiToken by remember(config) { mutableStateOf(config.syncApiToken) }

    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(it)
            viewModel.consumeMessage()
        }
    }

    Scaffold(
        topBar = { OsposTopBar(title = "Sinkronisasi Server OSPOS", onBack = onBack) },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Aktifkan Sinkronisasi REST API", fontWeight = FontWeight.SemiBold)
                            Switch(checked = syncEnabled, onCheckedChange = { syncEnabled = it })
                        }
                        OutlinedTextField(
                            value = baseUrl,
                            onValueChange = { baseUrl = it },
                            label = { Text("URL Server OSPOS (mis. https://pos.toko.com)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = apiToken,
                            onValueChange = { apiToken = it },
                            label = { Text("API Token (Bearer)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (config.syncLastSuccess > 0L) {
                            Text(
                                "Sinkron terakhir: ${formatDateTime(config.syncLastSuccess)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { viewModel.saveSyncSettings(syncEnabled, baseUrl, apiToken) },
                                modifier = Modifier.weight(1f)
                            ) { Text("Simpan") }
                            OutlinedButton(
                                enabled = !isSyncing && baseUrl.isNotBlank(),
                                onClick = { viewModel.testSyncConnection(baseUrl, apiToken) },
                                modifier = Modifier.weight(1f)
                            ) { Text("Uji Koneksi") }
                        }
                        Button(
                            enabled = !isSyncing && syncEnabled && baseUrl.isNotBlank(),
                            onClick = { viewModel.syncNow(activeLocationId) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (isSyncing) {
                                CircularProgressIndicator(modifier = Modifier.height(18.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Default.CloudSync, contentDescription = null)
                                Spacer(Modifier.padding(horizontal = 4.dp))
                                Text("Sync Sekarang (Push Outbox & Pull Master)")
                            }
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Antrean Outbox (${queue.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Row {
                        TextButton(onClick = viewModel::retryFailedQueue) { Text("Ulangi Gagal") }
                        TextButton(onClick = viewModel::clearSyncedQueue) { Text("Bersihkan") }
                    }
                }
            }

            if (queue.isEmpty()) {
                item {
                    EmptyStateView(icon = Icons.Default.Refresh, message = "Antrean sinkronisasi kosong.")
                }
            } else {
                items(queue, key = { it.queueId }) { item ->
                    val status = SyncQueueStatus.fromCode(item.status)
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("${item.entityType} #${item.entityId}", fontWeight = FontWeight.SemiBold)
                                Text(
                                    status.label,
                                    color = when (status) {
                                        SyncQueueStatus.SYNCED -> MaterialTheme.colorScheme.tertiary
                                        SyncQueueStatus.FAILED -> MaterialTheme.colorScheme.error
                                        SyncQueueStatus.PENDING -> MaterialTheme.colorScheme.primary
                                    },
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            Text(
                                "Dibuat: ${formatDateTime(item.createdAt)} • Percobaan: ${item.retryCount}",
                                style = MaterialTheme.typography.labelSmall
                            )
                            if (!item.lastError.isNullOrBlank()) {
                                Text(
                                    "Error: ${item.lastError}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
