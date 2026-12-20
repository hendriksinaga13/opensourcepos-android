package org.opensourcepos.android.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import kotlinx.coroutines.launch
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import org.opensourcepos.android.data.local.dao.ItemWithStock
import org.opensourcepos.android.data.local.entity.ItemEntity
import org.opensourcepos.android.data.repository.StoreConfig
import org.opensourcepos.android.domain.calculator.ReceiptFormatter
import org.opensourcepos.android.ui.components.BarcodeScannerDialog
import org.opensourcepos.android.ui.components.EmptyStateView
import org.opensourcepos.android.ui.components.OsposTopBar
import org.opensourcepos.android.ui.components.formatDateTime
import org.opensourcepos.android.ui.viewmodel.CatalogViewModel

@Composable
fun ItemsScreen(
    employeeId: Long,
    config: StoreConfig,
    viewModel: CatalogViewModel,
    onBack: () -> Unit
) {
    val items by viewModel.items.collectAsState()
    val allTaxes by viewModel.allTaxes.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val message by viewModel.message.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    var showEditor by remember { mutableStateOf(false) }
    var editingItem by remember { mutableStateOf<ItemWithStock?>(null) }
    var adjustingItem by remember { mutableStateOf<ItemWithStock?>(null) }
    var historyItem by remember { mutableStateOf<ItemWithStock?>(null) }

    LaunchedEffect(message) {
        message?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.consumeMessage()
        }
    }

    Scaffold(
        topBar = { OsposTopBar(title = "Master Produk & Stok", onBack = onBack) },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            FloatingActionButton(onClick = {
                editingItem = null
                showEditor = true
            }) {
                Icon(Icons.Default.Add, contentDescription = "Tambah Produk")
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = viewModel::updateSearch,
                label = { Text("Cari nama, kategori, atau barcode") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            if (items.isEmpty()) {
                EmptyStateView(
                    icon = Icons.Default.Inventory2,
                    message = "Belum ada produk. Tekan + untuk menambah."
                )
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(items, key = { it.item.itemId }) { entry ->
                        val isLow = entry.stockQuantity <= entry.item.reorderLevel
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(entry.item.name, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "${entry.item.category} • SKU: ${entry.item.itemNumber ?: "-"}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        "Jual: ${ReceiptFormatter.formatMoney(entry.item.unitPrice, config.currencySymbol)} | Beli: ${ReceiptFormatter.formatMoney(entry.item.costPrice, config.currencySymbol)}",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    Text(
                                        "Stok: ${entry.stockQuantity} (Min: ${entry.item.reorderLevel})",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (isLow) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                IconButton(onClick = { adjustingItem = entry }) {
                                    Icon(Icons.Default.Tune, contentDescription = "Sesuaikan Stok")
                                }
                                IconButton(onClick = { historyItem = entry }) {
                                    Icon(Icons.Default.History, contentDescription = "Riwayat Stok")
                                }
                                IconButton(onClick = {
                                    editingItem = entry
                                    showEditor = true
                                }) {
                                    Icon(Icons.Default.Edit, contentDescription = "Edit")
                                }
                                IconButton(onClick = { viewModel.deleteItem(entry.item.itemId) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Hapus")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEditor) {
        val existingTax = editingItem?.let { e -> allTaxes.firstOrNull { it.itemId == e.item.itemId } }
        ItemEditorDialog(
            existing = editingItem,
            defaultTaxName = existingTax?.name ?: config.defaultTaxName,
            defaultTaxRate = existingTax?.percent ?: config.defaultTaxRate,
            onDismiss = { showEditor = false },
            onSave = { item, taxName, taxRate, qty ->
                viewModel.saveItem(item, taxName, taxRate, qty, employeeId)
                showEditor = false
            }
        )
    }

    adjustingItem?.let { entry ->
        StockAdjustDialog(
            itemName = entry.item.name,
            currentQty = entry.stockQuantity,
            onDismiss = { adjustingItem = null },
            onConfirm = { delta, comment ->
                viewModel.adjustStock(entry.item.itemId, delta, employeeId, comment)
                adjustingItem = null
            }
        )
    }

    historyItem?.let { entry ->
        val logs by viewModel.observeInventoryLogs(entry.item.itemId).collectAsState(initial = emptyList())
        AlertDialog(
            onDismissRequest = { historyItem = null },
            title = { Text("Mutasi Stok: ${entry.item.name}") },
            text = {
                if (logs.isEmpty()) {
                    Text("Belum ada riwayat mutasi.")
                } else {
                    LazyColumn(modifier = Modifier.height(260.dp)) {
                        items(logs, key = { it.transId }) { log ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(log.transComment, fontWeight = FontWeight.Medium)
                                    Text(formatDateTime(log.transDate), style = MaterialTheme.typography.bodySmall)
                                }
                                Text(
                                    text = if (log.transInventory >= 0) "+${log.transInventory}" else "${log.transInventory}",
                                    fontWeight = FontWeight.Bold,
                                    color = if (log.transInventory >= 0) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error
                                )
                            }
                            HorizontalDivider()
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { historyItem = null }) { Text("Tutup") }
            }
        )
    }
}

@Composable
private fun ItemEditorDialog(
    existing: ItemWithStock?,
    defaultTaxName: String,
    defaultTaxRate: Double,
    onDismiss: () -> Unit,
    onSave: (ItemEntity, String?, Double, Double?) -> Unit
) {
    var name by remember { mutableStateOf(existing?.item?.name ?: "") }
    var category by remember { mutableStateOf(existing?.item?.category ?: "Umum") }
    var barcode by remember { mutableStateOf(existing?.item?.itemNumber ?: "") }
    var costPrice by remember { mutableStateOf(existing?.item?.costPrice?.toString() ?: "") }
    var unitPrice by remember { mutableStateOf(existing?.item?.unitPrice?.toString() ?: "") }
    var reorderLevel by remember { mutableStateOf(existing?.item?.reorderLevel?.toString() ?: "5") }
    var quantity by remember { mutableStateOf(existing?.stockQuantity?.toString() ?: "0") }
    var taxName by remember { mutableStateOf(defaultTaxName) }
    var taxPercent by remember { mutableStateOf(defaultTaxRate.toString()) }
    var imagePath by remember { mutableStateOf(existing?.item?.imagePath ?: "") }
    var showScanner by remember { mutableStateOf(false) }

    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val galleryLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    org.opensourcepos.android.data.local.ProductImageStorage.saveFromUri(context, uri)
                }.onSuccess { savedPath -> imagePath = savedPath }
            }
        }
    }
    val cameraLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.TakePicturePreview()
    ) { bmp ->
        if (bmp != null) {
            scope.launch {
                runCatching {
                    org.opensourcepos.android.data.local.ProductImageStorage.saveFromBitmap(context, bmp)
                }.onSuccess { savedPath -> imagePath = savedPath }
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Tambah Produk" else "Edit Produk") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    org.opensourcepos.android.ui.components.ProductThumbnailImage(
                        imagePath = imagePath,
                        fallbackName = name.ifBlank { "Menu" },
                        modifier = Modifier.size(64.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.weight(1f)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            androidx.compose.material3.OutlinedButton(
                                onClick = { galleryLauncher.launch("image/*") },
                                modifier = Modifier.weight(1f)
                            ) { Text("Galeri") }
                            androidx.compose.material3.OutlinedButton(
                                onClick = { cameraLauncher.launch(null) },
                                modifier = Modifier.weight(1f)
                            ) { Text("Kamera") }
                        }
                        if (imagePath.isNotBlank()) {
                            TextButton(onClick = {
                                org.opensourcepos.android.data.local.ProductImageStorage.deleteImage(imagePath)
                                imagePath = ""
                            }) { Text("Hapus Foto", color = MaterialTheme.colorScheme.error) }
                        }
                    }
                }
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nama Produk*") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("Kategori*") }, modifier = Modifier.fillMaxWidth())
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = barcode,
                        onValueChange = { barcode = it },
                        label = { Text("Barcode / SKU") },
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { showScanner = true }) {
                        Icon(Icons.Default.QrCodeScanner, contentDescription = "Scan Barcode")
                    }
                }
                OutlinedTextField(
                    value = costPrice,
                    onValueChange = { costPrice = it },
                    label = { Text("Harga Beli / HPP") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = unitPrice,
                    onValueChange = { unitPrice = it },
                    label = { Text("Harga Jual*") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = quantity,
                    onValueChange = { quantity = it },
                    label = { Text("Jumlah Stok") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = reorderLevel,
                    onValueChange = { reorderLevel = it },
                    label = { Text("Batas Stok Minimum") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = taxName,
                        onValueChange = { taxName = it },
                        label = { Text("Nama Pajak") },
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = taxPercent,
                        onValueChange = { taxPercent = it },
                        label = { Text("Tarif %") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank() && unitPrice.toDoubleOrNull() != null,
                onClick = {
                    val base = existing?.item
                    val entity = ItemEntity(
                        itemId = base?.itemId ?: 0L,
                        name = name.trim(),
                        category = category.trim().ifBlank { "Umum" },
                        itemNumber = barcode.trim().ifBlank { null },
                        costPrice = costPrice.toDoubleOrNull() ?: 0.0,
                        unitPrice = unitPrice.toDoubleOrNull() ?: 0.0,
                        reorderLevel = reorderLevel.toDoubleOrNull() ?: 0.0,
                        taxCategoryId = base?.taxCategoryId,
                        kitchenStation = base?.kitchenStation ?: "KITCHEN",
                        itemKind = base?.itemKind ?: 0,
                        unitOfMeasure = base?.unitOfMeasure ?: "pcs",
                        isFavorite = base?.isFavorite ?: 0,
                        sortOrder = base?.sortOrder ?: 0,
                        imagePath = imagePath
                    )
                    onSave(entity, taxName, taxPercent.toDoubleOrNull() ?: 0.0, quantity.toDoubleOrNull())
                }
            ) { Text("Simpan") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )

    if (showScanner) {
        BarcodeScannerDialog(
            onBarcodeDetected = {
                barcode = it
                showScanner = false
            },
            onDismiss = { showScanner = false }
        )
    }
}

@Composable
private fun StockAdjustDialog(
    itemName: String,
    currentQty: Double,
    onDismiss: () -> Unit,
    onConfirm: (Double, String) -> Unit
) {
    var deltaText by remember { mutableStateOf("") }
    var comment by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Sesuaikan Stok: $itemName") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Stok saat ini: $currentQty")
                OutlinedTextField(
                    value = deltaText,
                    onValueChange = { deltaText = it },
                    label = { Text("Perubahan (+/- misal 10 atau -2)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = comment,
                    onValueChange = { comment = it },
                    label = { Text("Alasan / Catatan") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = deltaText.toDoubleOrNull() != null && deltaText.toDoubleOrNull() != 0.0,
                onClick = { onConfirm(deltaText.toDouble(), comment) }
            ) { Text("Simpan") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}
