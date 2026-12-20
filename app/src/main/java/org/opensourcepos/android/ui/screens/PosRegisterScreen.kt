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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PauseCircleOutline
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import org.opensourcepos.android.ui.components.ProductReorderDialog
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import org.opensourcepos.android.data.repository.CartLineDraft
import org.opensourcepos.android.data.repository.StoreConfig
import org.opensourcepos.android.domain.calculator.ReceiptData
import org.opensourcepos.android.domain.calculator.ReceiptFormatter
import org.opensourcepos.android.domain.model.DiscountType
import org.opensourcepos.android.domain.model.PaymentType
import org.opensourcepos.android.domain.model.SaleType
import org.opensourcepos.android.ui.components.BarcodeScannerDialog
import org.opensourcepos.android.ui.components.EmptyStateView
import org.opensourcepos.android.ui.components.OsposTopBar
import org.opensourcepos.android.ui.components.ReceiptPrintHelper
import org.opensourcepos.android.ui.components.formatDateTime
import org.opensourcepos.android.ui.viewmodel.PosViewModel

@Composable
fun PosRegisterScreen(
    employeeId: Long,
    cashierName: String = "Kasir",
    config: StoreConfig,
    viewModel: PosViewModel,
    syncAndPrinterViewModel: org.opensourcepos.android.ui.viewmodel.SyncAndPrinterViewModel? = null,
    kdsViewModel: org.opensourcepos.android.ui.viewmodel.KdsViewModel? = null,
    onBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val items by viewModel.itemsWithStock.collectAsState()
    val categories by viewModel.categories.collectAsState()
    val itemKits by viewModel.itemKits.collectAsState()
    val customers by viewModel.customers.collectAsState()
    val dinnerTables by viewModel.dinnerTables.collectAsState()
    val deliveryChannels by viewModel.deliveryChannels.collectAsState()
    val suspendedSales by viewModel.suspendedSales.collectAsState()
    val recentSales by viewModel.recentSales.collectAsState()
    val btMessage = syncAndPrinterViewModel?.message?.collectAsState()?.value
    val kdsMessage = kdsViewModel?.message?.collectAsState()?.value

    val snackbarHostState = remember { SnackbarHostState() }
    var showScanner by remember { mutableStateOf(false) }
    var showCustomerPicker by remember { mutableStateOf(false) }
    var showTablePicker by remember { mutableStateOf(false) }
    var showKitsTab by remember { mutableStateOf(false) }
    var selectedCatalogFilter by remember { mutableStateOf("ALL") } // ALL, FAVORITES, or category name
    var showReorderDialog by remember { mutableStateOf(false) }
    var showSuspendedDialog by remember { mutableStateOf(false) }
    var showHistoryDialog by remember { mutableStateOf(false) }
    var showCheckoutDialog by remember { mutableStateOf(false) }
    var editingLine by remember { mutableStateOf<CartLineDraft?>(null) }

    LaunchedEffect(uiState.message) {
        uiState.message?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.consumeMessage()
        }
    }
    LaunchedEffect(btMessage) {
        btMessage?.let {
            snackbarHostState.showSnackbar(it)
            syncAndPrinterViewModel?.consumeMessage()
        }
    }
    LaunchedEffect(kdsMessage) {
        kdsMessage?.let {
            snackbarHostState.showSnackbar(it)
            kdsViewModel?.consumeMessage()
        }
    }
    LaunchedEffect(uiState.cartLines, uiState.totals, uiState.selectedTable, uiState.orderType) {
        viewModel.syncCfdSnapshot(config.companyName, config.currencySymbol)
    }

    val customerLabel = uiState.selectedCustomer?.person?.fullName ?: "Pelanggan Umum"
    val tableLabel = uiState.selectedTable?.name?.let { " • $it" } ?: ""
    val orderLabel = " • ${uiState.orderType.label}"

    Scaffold(
        topBar = {
            OsposTopBar(
                title = "Kasir Kuliner",
                subtitle = "$customerLabel$orderLabel$tableLabel",
                onBack = onBack,
                actions = {
                    IconButton(onClick = { showCustomerPicker = true }) {
                        Icon(Icons.Default.Person, contentDescription = "Pilih Pelanggan")
                    }
                    IconButton(onClick = { showSuspendedDialog = true }) {
                        Icon(Icons.Default.PauseCircleOutline, contentDescription = "Transaksi Tertahan")
                    }
                    IconButton(onClick = { showHistoryDialog = true }) {
                        Icon(Icons.Default.History, contentDescription = "Riwayat Struk")
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Order Type (Dine-In / Takeaway / Delivery) + Table + Kits + KDS/KOT
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(org.opensourcepos.android.domain.model.OrderType.entries) { ot ->
                    FilterChip(
                        selected = uiState.orderType == ot,
                        onClick = { viewModel.setOrderType(ot) },
                        label = { Text(ot.label) }
                    )
                }
                if (config.dinnerTablesEnabled && dinnerTables.isNotEmpty() && uiState.orderType == org.opensourcepos.android.domain.model.OrderType.DINE_IN) {
                    item {
                        FilterChip(
                            selected = uiState.selectedTable != null,
                            onClick = { showTablePicker = true },
                            label = { Text(uiState.selectedTable?.name ?: "Pilih Meja") }
                        )
                    }
                }
                if (itemKits.isNotEmpty()) {
                    item {
                        FilterChip(
                            selected = showKitsTab,
                            onClick = { showKitsTab = !showKitsTab },
                            label = { Text(if (showKitsTab) "Paket (${itemKits.size})" else "Paket") }
                        )
                    }
                }
                if (uiState.cartLines.isNotEmpty() && (kdsViewModel != null || syncAndPrinterViewModel != null)) {
                    item {
                        FilterChip(
                            selected = false,
                            onClick = {
                                if (kdsViewModel != null) {
                                    kdsViewModel.dispatchToKdsAndKitchenPrinter(
                                        saleId = uiState.suspendedSaleId,
                                        dinnerTableName = uiState.selectedTable?.name,
                                        cashierName = cashierName,
                                        orderType = uiState.orderType,
                                        cartLines = uiState.cartLines,
                                        orderNote = uiState.comment
                                    )
                                } else {
                                    syncAndPrinterViewModel?.sendDeltaKot(
                                        saleId = uiState.suspendedSaleId,
                                        dinnerTableName = uiState.selectedTable?.name,
                                        cashierName = cashierName,
                                        cartLines = uiState.cartLines,
                                        note = uiState.comment
                                    )
                                }
                            },
                            label = { Text("Kirim Dapur (KDS/KOT)") }
                        )
                    }
                }
                item {
                    FilterChip(
                        selected = uiState.saleType == SaleType.RETURN,
                        onClick = {
                            viewModel.setSaleType(if (uiState.saleType == SaleType.RETURN) SaleType.POS else SaleType.RETURN)
                        },
                        label = { Text("Retur") }
                    )
                }
                if (suspendedSales.isNotEmpty()) {
                    item {
                        TextButton(onClick = { showSuspendedDialog = true }) {
                            Text("Open Tab (${suspendedSales.size})")
                        }
                    }
                }
            }

            if (uiState.orderType == org.opensourcepos.android.domain.model.OrderType.DELIVERY && deliveryChannels.isNotEmpty()) {
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(deliveryChannels.filter { it.enabled == 1 }, key = { it.channelCode }) { ch ->
                        FilterChip(
                            selected = uiState.deliveryChannel == ch.channelCode,
                            onClick = { viewModel.setDeliveryChannel(ch.channelCode, ch.markupPercent) },
                            label = {
                                Text(ch.displayName + if (ch.markupPercent > 0) " (+${ch.markupPercent.toInt()}%)" else "")
                            }
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = uiState.searchQuery,
                    onValueChange = viewModel::updateSearch,
                    label = { Text("Cari nama produk / barcode") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { showScanner = true }) {
                    Icon(Icons.Default.QrCodeScanner, contentDescription = "Scan Barcode")
                }
            }

            // Filter Cepat: Favorit, Semua, Kategori + Tombol Atur Posisi (Drag & Drop)
            if (!showKitsTab) {
                val favCount = items.count { it.item.isFavorite == 1 }
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    item {
                        FilterChip(
                            selected = selectedCatalogFilter == "FAVORITES",
                            onClick = { selectedCatalogFilter = "FAVORITES" },
                            leadingIcon = {
                                Icon(
                                    Icons.Default.Star,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = Color(0xFFFFA000)
                                )
                            },
                            label = { Text("Favorit ($favCount)") }
                        )
                    }
                    item {
                        FilterChip(
                            selected = selectedCatalogFilter == "ALL",
                            onClick = { selectedCatalogFilter = "ALL" },
                            label = { Text("Semua") }
                        )
                    }
                    items(categories) { cat ->
                        FilterChip(
                            selected = selectedCatalogFilter == cat,
                            onClick = { selectedCatalogFilter = cat },
                            label = { Text(cat) }
                        )
                    }
                    item {
                        FilterChip(
                            selected = false,
                            onClick = { showReorderDialog = true },
                            leadingIcon = {
                                Icon(
                                    Icons.Default.DragIndicator,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text("Atur Posisi") }
                        )
                    }
                }
            }

            val displayedItems = remember(items, selectedCatalogFilter) {
                when (selectedCatalogFilter) {
                    "FAVORITES" -> items.filter { it.item.isFavorite == 1 }
                    "ALL" -> items
                    else -> items.filter { it.item.category.equals(selectedCatalogFilter, ignoreCase = true) }
                }
            }

            // Quick Catalog Horizontal / Compact Picker (Items or Item Kits)
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (showKitsTab) {
                    items(itemKits, key = { it.itemKitId }) { kit ->
                        Card(
                            modifier = Modifier
                                .width(164.dp)
                                .clickable { viewModel.addItemKitToCart(kit.itemKitId) },
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = kit.name,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                                Text(
                                    text = ReceiptFormatter.formatMoney(kit.unitPrice, config.currencySymbol),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Paket / Bundling",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                    }
                } else {
                    items(displayedItems.take(30), key = { it.item.itemId }) { entry ->
                        val isFav = entry.item.isFavorite == 1
                        Card(
                            modifier = Modifier
                                .width(164.dp)
                                .clickable {
                                    viewModel.addItemToCart(
                                        itemId = entry.item.itemId,
                                        name = entry.item.name,
                                        unitPrice = entry.item.unitPrice,
                                        costPrice = entry.item.costPrice,
                                        taxCategoryId = entry.item.taxCategoryId
                                    )
                                },
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                            border = androidx.compose.foundation.BorderStroke(
                                width = 1.dp,
                                color = if (isFav) Color(0xFFD97706) else MaterialTheme.colorScheme.outlineVariant
                            ),
                            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    org.opensourcepos.android.ui.components.ProductThumbnailImage(
                                        imagePath = entry.item.imagePath,
                                        fallbackName = entry.item.name,
                                        modifier = Modifier.size(36.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = entry.item.name,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = ReceiptFormatter.formatMoney(entry.item.unitPrice, config.currencySymbol),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    IconButton(
                                        onClick = { viewModel.toggleFavorite(entry.item.itemId, isFav) },
                                        modifier = Modifier.size(22.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isFav) Icons.Default.Star else Icons.Default.StarBorder,
                                            contentDescription = if (isFav) "Hapus Favorit" else "Favoritkan",
                                            tint = if (isFav) Color(0xFFD97706) else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "Stok: ${entry.stockQuantity.toInt()}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            if (showReorderDialog) {
                ProductReorderDialog(
                    items = displayedItems.ifEmpty { items },
                    currencySymbol = config.currencySymbol,
                    onToggleFavorite = viewModel::toggleFavorite,
                    onSaveOrder = viewModel::saveProductOrder,
                    onResetOrder = viewModel::resetProductOrder,
                    onDismiss = { showReorderDialog = false }
                )
            }

            HorizontalDivider()

            // Cart Lines
            if (uiState.cartLines.isEmpty()) {
                EmptyStateView(
                    icon = Icons.Default.ShoppingCart,
                    message = "Pilih produk di atas atau scan barcode untuk memulai transaksi",
                    modifier = Modifier.weight(1f)
                )
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(uiState.cartLines, key = { it.itemId }) { line ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { editingLine = line },
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(line.itemName, fontWeight = FontWeight.SemiBold)
                                    val discLabel = if (line.discount > 0) {
                                        " | Diskon: ${line.discount}${line.discountType.symbol}"
                                    } else ""
                                    Text(
                                        text = "${ReceiptFormatter.formatMoney(line.unitPrice, config.currencySymbol)}$discLabel",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = { viewModel.updateLineQuantity(line.itemId, line.quantity - 1) }) {
                                    Icon(Icons.Default.Remove, contentDescription = "Kurangi")
                                }
                                Text(
                                    text = "${line.quantity.toInt()}",
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 4.dp)
                                )
                                IconButton(onClick = { viewModel.updateLineQuantity(line.itemId, line.quantity + 1) }) {
                                    Icon(Icons.Default.Add, contentDescription = "Tambah")
                                }
                            }
                        }
                    }
                }
            }

            // Summary & Action Bar
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Subtotal", style = MaterialTheme.typography.bodySmall)
                        Text(ReceiptFormatter.formatMoney(uiState.totals.subtotal, config.currencySymbol))
                    }
                    if (uiState.totals.totalDiscount != 0.0) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Diskon", style = MaterialTheme.typography.bodySmall)
                            Text("-${ReceiptFormatter.formatMoney(kotlin.math.abs(uiState.totals.totalDiscount), config.currencySymbol)}")
                        }
                    }
                    if (uiState.totals.totalTax != 0.0) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Pajak", style = MaterialTheme.typography.bodySmall)
                            Text(ReceiptFormatter.formatMoney(uiState.totals.totalTax, config.currencySymbol))
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("TOTAL", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                        Text(
                            ReceiptFormatter.formatMoney(uiState.totals.grandTotal, config.currencySymbol),
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { viewModel.suspendSale(employeeId) },
                            enabled = uiState.cartLines.isNotEmpty(),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Tahan")
                        }
                        Button(
                            onClick = { showCheckoutDialog = true },
                            enabled = uiState.cartLines.isNotEmpty(),
                            modifier = Modifier.weight(2f)
                        ) {
                            Text("Bayar / Selesai")
                        }
                    }
                }
            }
        }
    }

    if (showScanner) {
        BarcodeScannerDialog(
            onBarcodeDetected = { barcode ->
                showScanner = false
                viewModel.addItemByBarcode(barcode)
            },
            onDismiss = { showScanner = false }
        )
    }

    if (showCustomerPicker) {
        AlertDialog(
            onDismissRequest = { showCustomerPicker = false },
            title = { Text("Pilih Pelanggan") },
            text = {
                LazyColumn(modifier = Modifier.height(280.dp)) {
                    item {
                        TextButton(
                            onClick = {
                                viewModel.selectCustomer(null)
                                showCustomerPicker = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Pelanggan Umum (Tanpa Akun)")
                        }
                    }
                    items(customers, key = { it.customer.personId }) { cust ->
                        TextButton(
                            onClick = {
                                viewModel.selectCustomer(cust)
                                showCustomerPicker = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("${cust.person.fullName} (Disc ${cust.customer.discountPercent.toInt()}%)")
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCustomerPicker = false }) { Text("Tutup") }
            }
        )
    }

    editingLine?.let { line ->
        EditCartLineDialog(
            line = line,
            onDismiss = { editingLine = null },
            onSave = { price, discount, type ->
                viewModel.updateLinePricing(line.itemId, price, discount, type)
                editingLine = null
            }
        )
    }

    if (showTablePicker) {
        AlertDialog(
            onDismissRequest = { showTablePicker = false },
            title = { Text("Pilih Meja / Dinner Table") },
            text = {
                LazyColumn(modifier = Modifier.height(260.dp)) {
                    item {
                        TextButton(
                            onClick = {
                                viewModel.selectDinnerTable(null)
                                showTablePicker = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Tanpa Meja (Takeaway)") }
                    }
                    items(dinnerTables, key = { it.dinnerTableId }) { tbl ->
                        val statusLabel = org.opensourcepos.android.domain.model.DinnerTableStatus.fromCode(tbl.status).label
                        TextButton(
                            onClick = {
                                viewModel.selectDinnerTable(tbl)
                                showTablePicker = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("${tbl.name} ($statusLabel)") }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showTablePicker = false }) { Text("Tutup") }
            }
        )
    }

    if (showCheckoutDialog) {
        CheckoutPaymentDialog(
            config = config,
            uiState = uiState,
            onAddPayment = viewModel::addPayment,
            onLookupGiftcard = viewModel::lookupGiftcard,
            onAddGiftcardPayment = viewModel::addGiftcardPayment,
            onRedeemPoints = viewModel::redeemCustomerPoints,
            onRemovePayment = viewModel::removePaymentAt,
            onUpdateComment = viewModel::updateComment,
            onComplete = {
                showCheckoutDialog = false
                viewModel.completeSale(employeeId)
            },
            onDismiss = { showCheckoutDialog = false }
        )
    }

    if (showSuspendedDialog) {
        AlertDialog(
            onDismissRequest = { showSuspendedDialog = false },
            title = { Text("Transaksi Tertahan") },
            text = {
                if (suspendedSales.isEmpty()) {
                    Text("Tidak ada transaksi tertahan.")
                } else {
                    LazyColumn(modifier = Modifier.height(260.dp)) {
                        items(suspendedSales, key = { it.saleId }) { sale ->
                            val tableName = sale.dinnerTableId?.let { tid ->
                                dinnerTables.firstOrNull { it.dinnerTableId == tid }?.name
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        viewModel.resumeSuspendedSale(sale.saleId)
                                        showSuspendedDialog = false
                                    }
                                    .padding(vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(
                                        "ID #${sale.saleId}" + if (tableName != null) " • $tableName" else "",
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(formatDateTime(sale.saleTime), style = MaterialTheme.typography.bodySmall)
                                }
                                Text(
                                    ReceiptFormatter.formatMoney(sale.grandTotal, config.currencySymbol),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            HorizontalDivider()
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSuspendedDialog = false }) { Text("Tutup") }
            }
        )
    }

    if (showHistoryDialog) {
        AlertDialog(
            onDismissRequest = { showHistoryDialog = false },
            title = { Text("Riwayat Penjualan") },
            text = {
                if (recentSales.isEmpty()) {
                    Text("Belum ada transaksi.")
                } else {
                    LazyColumn(modifier = Modifier.height(300.dp)) {
                        items(recentSales, key = { it.saleId }) { sale ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        showHistoryDialog = false
                                        viewModel.openReceipt(sale.saleId)
                                    }
                                    .padding(vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(sale.invoiceNumber ?: "POS-${sale.saleId}", fontWeight = FontWeight.SemiBold)
                                    Text(formatDateTime(sale.saleTime), style = MaterialTheme.typography.bodySmall)
                                }
                                Text(
                                    ReceiptFormatter.formatMoney(sale.grandTotal, config.currencySymbol),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            HorizontalDivider()
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showHistoryDialog = false }) { Text("Tutup") }
            }
        )
    }

    uiState.lastReceipt?.let { receipt ->
        val hasThermal = syncAndPrinterViewModel != null &&
            (config.btPrinterAddress.isNotBlank() || config.receiptNetHost.isNotBlank())
        ReceiptPreviewDialog(
            receipt = receipt,
            initialCustomerPhone = uiState.selectedCustomer?.person?.phoneNumber.orEmpty(),
            hasBtPrinter = hasThermal,
            onPrintBluetooth = { syncAndPrinterViewModel?.printReceiptBluetooth(receipt) },
            onDismiss = viewModel::dismissReceipt
        )
    }
}

@Composable
private fun EditCartLineDialog(
    line: CartLineDraft,
    onDismiss: () -> Unit,
    onSave: (Double, Double, DiscountType) -> Unit
) {
    var priceText by remember { mutableStateOf(line.unitPrice.toString()) }
    var discountText by remember { mutableStateOf(line.discount.toString()) }
    var discountType by remember { mutableStateOf(line.discountType) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Ubah Harga & Diskon: ${line.itemName}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = priceText,
                    onValueChange = { priceText = it },
                    label = { Text("Harga Satuan") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = discountText,
                    onValueChange = { discountText = it },
                    label = { Text("Diskon") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = discountType == DiscountType.PERCENT,
                        onClick = { discountType = DiscountType.PERCENT },
                        label = { Text("Persen (%)") }
                    )
                    FilterChip(
                        selected = discountType == DiscountType.FIXED,
                        onClick = { discountType = DiscountType.FIXED },
                        label = { Text("Nominal") }
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(
                    priceText.toDoubleOrNull() ?: line.unitPrice,
                    discountText.toDoubleOrNull() ?: 0.0,
                    discountType
                )
            }) { Text("Simpan") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}

@Composable
private fun CheckoutPaymentDialog(
    config: StoreConfig,
    uiState: org.opensourcepos.android.ui.viewmodel.PosUiState,
    onAddPayment: (String, Double) -> Unit,
    onLookupGiftcard: (String) -> Unit,
    onAddGiftcardPayment: (String, Double) -> Unit,
    onRedeemPoints: (Double) -> Unit,
    onRemovePayment: (Int) -> Unit,
    onUpdateComment: (String) -> Unit,
    onComplete: () -> Unit,
    onDismiss: () -> Unit
) {
    var selectedMethod by remember { mutableStateOf(PaymentType.CASH) }
    var giftcardNumber by remember { mutableStateOf("") }
    var pointsToRedeemText by remember { mutableStateOf("") }
    var amountText by remember(uiState.totals.amountDue) {
        mutableStateOf(
            if (uiState.totals.amountDue > 0) uiState.totals.amountDue.toString()
            else uiState.totals.grandTotal.toString()
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pembayaran") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "Total Tagihan: ${ReceiptFormatter.formatMoney(uiState.totals.grandTotal, config.currencySymbol)}",
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleMedium
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(PaymentType.entries) { method ->
                        FilterChip(
                            selected = selectedMethod == method,
                            onClick = { selectedMethod = method },
                            label = { Text(method.label) }
                        )
                    }
                }

                when (selectedMethod) {
                    PaymentType.GIFTCARD -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedTextField(
                                value = giftcardNumber,
                                onValueChange = { giftcardNumber = it },
                                label = { Text("Nomor Giftcard") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedButton(
                                enabled = giftcardNumber.isNotBlank(),
                                onClick = { onLookupGiftcard(giftcardNumber) }
                            ) { Text("Cek") }
                        }
                        uiState.lookedUpGiftcard?.let { card ->
                            Text(
                                "Saldo #${card.giftcardNumber}: ${ReceiptFormatter.formatMoney(card.value, config.currencySymbol)}",
                                color = MaterialTheme.colorScheme.primary,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = amountText,
                                onValueChange = { amountText = it },
                                label = { Text("Nominal Giftcard") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                enabled = giftcardNumber.isNotBlank(),
                                onClick = {
                                    amountText.toDoubleOrNull()?.let { onAddGiftcardPayment(giftcardNumber, it) }
                                }
                            ) { Text("Pakai") }
                        }
                    }
                    PaymentType.REWARD_POINTS -> {
                        val custPoints = uiState.selectedCustomer?.customer?.points ?: 0.0
                        Text(
                            "Saldo Poin: $custPoints (1 poin = ${ReceiptFormatter.formatMoney(config.rewardPointValue, config.currencySymbol)})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = pointsToRedeemText,
                                onValueChange = { pointsToRedeemText = it },
                                label = { Text("Jumlah Poin") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                enabled = custPoints > 0.0,
                                onClick = {
                                    val pts = pointsToRedeemText.toDoubleOrNull() ?: custPoints
                                    onRedeemPoints(pts)
                                    pointsToRedeemText = ""
                                }
                            ) { Text("Tukar") }
                        }
                    }
                    else -> {
                        if (selectedMethod == PaymentType.CASH) {
                            val exactNominal = if (uiState.totals.amountDue > 0) uiState.totals.amountDue else uiState.totals.grandTotal
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                item {
                                    FilterChip(
                                        selected = false,
                                        onClick = {
                                            amountText = exactNominal.toLong().toString()
                                            onAddPayment(PaymentType.CASH.code, exactNominal)
                                        },
                                        label = { Text("Uang Pas") }
                                    )
                                }
                                items(listOf(20_000.0, 50_000.0, 100_000.0)) { bill ->
                                    FilterChip(
                                        selected = false,
                                        onClick = {
                                            amountText = bill.toLong().toString()
                                            onAddPayment(PaymentType.CASH.code, bill)
                                        },
                                        label = { Text(ReceiptFormatter.formatMoney(bill, config.currencySymbol)) }
                                    )
                                }
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = amountText,
                                onValueChange = { amountText = it },
                                label = { Text("Jumlah Bayar") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.weight(1f)
                            )
                            Button(onClick = {
                                amountText.toDoubleOrNull()?.let { onAddPayment(selectedMethod.code, it) }
                            }) {
                                Text("Tambah")
                            }
                        }
                    }
                }

                // QRIS Dinamis 1-ketuk (mendukung bayar penuh maupun sisa Split Payment)
                var showQrisDialog by remember { mutableStateOf(false) }
                val qrisNominal = (amountText.toDoubleOrNull()
                    ?: if (uiState.totals.amountDue > 0) uiState.totals.amountDue else uiState.totals.grandTotal)
                    .coerceAtLeast(0.0)
                if (config.qrisStaticPayload.isNotBlank() && qrisNominal > 0.0 &&
                    (selectedMethod == PaymentType.TRANSFER_QRIS || uiState.totals.amountDue > 0.0)
                ) {
                    val qrisBtnLabel = if (uiState.payments.isNotEmpty() && uiState.totals.amountDue > 0.0) {
                        "Split QRIS Sisa (${ReceiptFormatter.formatMoney(uiState.totals.amountDue, config.currencySymbol)})"
                    } else {
                        "Tampilkan QRIS Dinamis (${ReceiptFormatter.formatMoney(qrisNominal, config.currencySymbol)})"
                    }
                    OutlinedButton(
                        onClick = { showQrisDialog = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(qrisBtnLabel)
                    }
                }
                if (showQrisDialog) {
                    val targetAmount = if (uiState.payments.isNotEmpty() && uiState.totals.amountDue > 0.0) {
                        uiState.totals.amountDue
                    } else {
                        qrisNominal
                    }
                    org.opensourcepos.android.ui.components.QrisDynamicPaymentDialog(
                        config = config,
                        amount = targetAmount,
                        onPaymentConfirmed = {
                            onAddPayment(PaymentType.TRANSFER_QRIS.code, targetAmount)
                            showQrisDialog = false
                        },
                        onDismiss = { showQrisDialog = false }
                    )
                }

                if (uiState.payments.isNotEmpty()) {
                    HorizontalDivider()
                    uiState.payments.forEachIndexed { idx, p ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val label = if (!p.giftcardNumber.isNullOrBlank()) {
                                "${p.paymentType} #${p.giftcardNumber}"
                            } else {
                                p.paymentType
                            }
                            Text("$label: ${ReceiptFormatter.formatMoney(p.amount, config.currencySymbol)}")
                            IconButton(onClick = { onRemovePayment(idx) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Hapus Pembayaran")
                            }
                        }
                    }
                }

                HorizontalDivider()
                Text("Dibayar: ${ReceiptFormatter.formatMoney(uiState.totals.totalPaid, config.currencySymbol)}")
                if (uiState.totals.changeDue > 0) {
                    Text(
                        "Kembalian: ${ReceiptFormatter.formatMoney(uiState.totals.changeDue, config.currencySymbol)}",
                        color = MaterialTheme.colorScheme.tertiary,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (uiState.totals.amountDue > 0) {
                    Text(
                        "Sisa Tagihan: ${ReceiptFormatter.formatMoney(uiState.totals.amountDue, config.currencySymbol)}",
                        color = MaterialTheme.colorScheme.error
                    )
                }
                OutlinedTextField(
                    value = uiState.comment,
                    onValueChange = onUpdateComment,
                    label = { Text("Catatan (opsional)") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = onComplete) { Text("Selesaikan Transaksi") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}

@Composable
private fun ReceiptPreviewDialog(
    receipt: ReceiptData,
    initialCustomerPhone: String = "",
    hasBtPrinter: Boolean = false,
    onPrintBluetooth: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val receiptText = remember(receipt) { ReceiptFormatter.formatPlainText(receipt) }
    var waPhone by remember(initialCustomerPhone) { mutableStateOf(initialCustomerPhone) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Struk Transaksi") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = receiptText,
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.bodySmall
                )
                HorizontalDivider()
                OutlinedTextField(
                    value = waPhone,
                    onValueChange = { waPhone = it },
                    label = { Text("Nomor WhatsApp Pelanggan (08...)") },
                    placeholder = { Text("0812xxxxxxxx") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(
                    onClick = {
                        val waText = org.opensourcepos.android.domain.calculator.WhatsAppReceiptHelper
                            .formatWhatsAppText(receipt)
                        val waUrl = org.opensourcepos.android.domain.calculator.WhatsAppReceiptHelper
                            .buildWhatsAppUri(waPhone, waText)
                        val intent = android.content.Intent(
                            android.content.Intent.ACTION_VIEW,
                            android.net.Uri.parse(waUrl)
                        )
                        runCatching { context.startActivity(intent) }
                            .onFailure { ReceiptPrintHelper.shareReceiptText(context, receipt) }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Share, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Kirim Struk WhatsApp")
                }
                if (hasBtPrinter) {
                    OutlinedButton(
                        onClick = onPrintBluetooth,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Print, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("Cetak Thermal BT")
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { ReceiptPrintHelper.shareReceiptText(context, receipt) }) {
                        Icon(Icons.Default.Share, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("Bagikan")
                    }
                    OutlinedButton(onClick = { ReceiptPrintHelper.printReceiptHtml(context, receipt) }) {
                        Icon(Icons.Default.Print, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("Cetak PDF")
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Tutup") }
        }
    )
}
