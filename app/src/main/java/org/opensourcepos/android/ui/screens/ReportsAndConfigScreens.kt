package org.opensourcepos.android.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Card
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import org.opensourcepos.android.data.local.entity.StockLocationEntity
import org.opensourcepos.android.data.repository.StoreConfig
import org.opensourcepos.android.domain.calculator.ReceiptFormatter
import org.opensourcepos.android.ui.components.DailyTrendBarChart
import org.opensourcepos.android.ui.components.KpiCard
import org.opensourcepos.android.ui.components.OsposTopBar
import org.opensourcepos.android.ui.components.PaymentDonutChart
import org.opensourcepos.android.ui.components.TopItemsHorizontalBarChart
import org.opensourcepos.android.ui.viewmodel.OperationsViewModel

@Composable
fun ReportsScreen(
    config: StoreConfig,
    viewModel: OperationsViewModel,
    onBack: () -> Unit
) {
    val report by viewModel.reportSnapshot.collectAsState()
    var daysBack by remember { mutableIntStateOf(0) }

    LaunchedEffect(daysBack) {
        viewModel.loadReport(daysBack)
    }

    Scaffold(
        topBar = { OsposTopBar(title = "Laporan (Reports)", onBack = onBack) }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = daysBack == 0, onClick = { daysBack = 0 }, label = { Text("Hari Ini") })
                    FilterChip(selected = daysBack == 7, onClick = { daysBack = 7 }, label = { Text("7 Hari") })
                    FilterChip(selected = daysBack == 30, onClick = { daysBack = 30 }, label = { Text("30 Hari") })
                }
            }

            report?.let { snap ->
                item {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        KpiCard("Omzet (Total)", ReceiptFormatter.formatMoney(snap.salesSummary.grandTotal, config.currencySymbol), Modifier.weight(1f))
                        KpiCard("Laba Kotor", ReceiptFormatter.formatMoney(snap.grossProfit, config.currencySymbol), Modifier.weight(1f), MaterialTheme.colorScheme.tertiary)
                    }
                }
                item {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        KpiCard("Transaksi / Pajak", "${snap.salesSummary.transactionCount} trx | ${ReceiptFormatter.formatMoney(snap.salesSummary.totalTax, config.currencySymbol)}", Modifier.weight(1f))
                        KpiCard("Pengeluaran", ReceiptFormatter.formatMoney(snap.totalExpenses, config.currencySymbol), Modifier.weight(1f), MaterialTheme.colorScheme.error)
                    }
                }
                item {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        KpiCard("Valuasi Stok (HPP)", ReceiptFormatter.formatMoney(snap.inventoryCostValuation, config.currencySymbol), Modifier.weight(1f))
                        KpiCard("Valuasi Stok (Jual)", ReceiptFormatter.formatMoney(snap.inventoryRetailValuation, config.currencySymbol), Modifier.weight(1f))
                    }
                }

                // Phase 3 Native Compose Canvas Charts
                item {
                    DailyTrendBarChart(data = snap.dailyTrend, currencySymbol = config.currencySymbol)
                }
                item {
                    PaymentDonutChart(data = snap.paymentBreakdown, currencySymbol = config.currencySymbol)
                }
                item {
                    TopItemsHorizontalBarChart(data = snap.topItems, currencySymbol = config.currencySymbol)
                }

                item {
                    HorizontalDivider()
                    Text("Rincian Metode Pembayaran", fontWeight = FontWeight.SemiBold)
                }
                items(snap.paymentBreakdown) { p ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${p.paymentType} (${p.paymentCount}x)")
                        Text(ReceiptFormatter.formatMoney(p.totalAmount, config.currencySymbol), fontWeight = FontWeight.SemiBold)
                    }
                }

                item {
                    HorizontalDivider()
                    Text("Produk Terlaris", fontWeight = FontWeight.SemiBold)
                }
                items(snap.topItems) { item ->
                    Card {
                        Row(Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.itemName, fontWeight = FontWeight.SemiBold)
                                Text("Terjual: ${item.totalQuantity}", style = MaterialTheme.typography.bodySmall)
                            }
                            Text(ReceiptFormatter.formatMoney(item.totalRevenue, config.currencySymbol), fontWeight = FontWeight.Bold)
                        }
                    }
                }

                if (snap.lowStockItems.isNotEmpty()) {
                    item {
                        HorizontalDivider()
                        Text("Peringatan Stok Menipis", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.error)
                    }
                    items(snap.lowStockItems) { low ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${low.name} (${low.category})")
                            Text("Sisa ${low.stockQuantity} / Min ${low.reorderLevel}", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ConfigScreen(
    config: StoreConfig,
    locations: List<StockLocationEntity>,
    activeLocationId: Long,
    viewModel: OperationsViewModel,
    syncAndPrinterViewModel: org.opensourcepos.android.ui.viewmodel.SyncAndPrinterViewModel? = null,
    loyaltyAndTableViewModel: org.opensourcepos.android.ui.viewmodel.LoyaltyAndTableViewModel? = null,
    culinaryMenuViewModel: org.opensourcepos.android.ui.viewmodel.CulinaryMenuViewModel? = null,
    onSelectLocation: (Long) -> Unit,
    onBack: () -> Unit
) {
    val message by viewModel.message.collectAsState()
    val culinaryMsg = culinaryMenuViewModel?.message?.collectAsState()?.value
    val snackbarHostState = remember { SnackbarHostState() }

    var companyName by remember(config) { mutableStateOf(config.companyName) }
    var address by remember(config) { mutableStateOf(config.address) }
    var phone by remember(config) { mutableStateOf(config.phone) }
    var currency by remember(config) { mutableStateOf(config.currencySymbol) }
    var taxIncluded by remember(config) { mutableStateOf(config.taxIncluded) }
    var defaultTaxName by remember(config) { mutableStateOf(config.defaultTaxName) }
    var defaultTaxRate by remember(config) { mutableStateOf(config.defaultTaxRate.toString()) }
    var header by remember(config) { mutableStateOf(config.receiptHeader) }
    var footer by remember(config) { mutableStateOf(config.receiptFooter) }
    var prefix by remember(config) { mutableStateOf(config.invoicePrefix) }
    var rewardsEnabled by remember(config) { mutableStateOf(config.rewardsEnabled) }
    var rewardPointValueText by remember(config) { mutableStateOf(config.rewardPointValue.toString()) }
    var dinnerTablesEnabled by remember(config) { mutableStateOf(config.dinnerTablesEnabled) }
    var serviceChargeEnabled by remember(config) { mutableStateOf(config.serviceChargeEnabled) }
    var serviceChargePercentText by remember(config) { mutableStateOf(config.serviceChargePercent.toString()) }
    var serviceChargeDineInOnly by remember(config) { mutableStateOf(config.serviceChargeDineInOnly) }
    var pb1CascadeSc by remember(config) { mutableStateOf(config.pb1CascadeServiceCharge) }
    var newLocationName by remember { mutableStateOf("") }

    LaunchedEffect(message) {
        message?.let { snackbarHostState.showSnackbar(it); viewModel.consumeMessage() }
    }
    LaunchedEffect(culinaryMsg) {
        culinaryMsg?.let { snackbarHostState.showSnackbar(it); culinaryMenuViewModel?.consumeMessage() }
    }

    Scaffold(
        topBar = { OsposTopBar(title = "Konfigurasi Toko Kuliner", onBack = onBack) },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (culinaryMenuViewModel != null) {
                Button(
                    onClick = { culinaryMenuViewModel.applyIndonesianCulinaryPreset() },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Terapkan Preset Resto Indonesia (SC 5% + PB1 10% Cascading)") }
            }

            Text("Profil Toko & Struk", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            OutlinedTextField(companyName, { companyName = it }, label = { Text("Nama Toko / Restoran") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(address, { address = it }, label = { Text("Alamat") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(phone, { phone = it }, label = { Text("Telepon") }, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(currency, { currency = it }, label = { Text("Simbol Mata Uang") }, modifier = Modifier.weight(1f))
                OutlinedTextField(prefix, { prefix = it }, label = { Text("Prefix Invoice") }, modifier = Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(defaultTaxName, { defaultTaxName = it }, label = { Text("Pajak (PB1/PPN)") }, modifier = Modifier.weight(1f))
                OutlinedTextField(
                    defaultTaxRate, { defaultTaxRate = it },
                    label = { Text("Tarif %") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f)
                )
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Harga Sudah Termasuk Pajak (Tax Inclusive)")
                Switch(checked = taxIncluded, onCheckedChange = { taxIncluded = it })
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Aktifkan Service Charge Restoran")
                Switch(checked = serviceChargeEnabled, onCheckedChange = { serviceChargeEnabled = it })
            }
            if (serviceChargeEnabled) {
                OutlinedTextField(
                    value = serviceChargePercentText,
                    onValueChange = { serviceChargePercentText = it },
                    label = { Text("Tarif Service Charge (%)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Service Charge Khusus Dine-In")
                    Switch(checked = serviceChargeDineInOnly, onCheckedChange = { serviceChargeDineInOnly = it })
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("PB1 Dihitung di Atas Service Charge (Cascading)")
                    Switch(checked = pb1CascadeSc, onCheckedChange = { pb1CascadeSc = it })
                }
            }
            OutlinedTextField(header, { header = it }, label = { Text("Header Struk") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(footer, { footer = it }, label = { Text("Footer Struk") }, modifier = Modifier.fillMaxWidth())

            HorizontalDivider()
            var qrisStaticPayload by remember(config.qrisStaticPayload) { mutableStateOf(config.qrisStaticPayload) }
            var qrisMerchantName by remember(config.qrisMerchantName) { mutableStateOf(config.qrisMerchantName) }
            var qrisGatewayUrl by remember(config.qrisGatewayStatusUrl) { mutableStateOf(config.qrisGatewayStatusUrl) }
            var qrisGatewayToken by remember(config.qrisGatewayToken) { mutableStateOf(config.qrisGatewayToken) }
            var showQrisScanner by remember { mutableStateOf(false) }

            Text("Pengaturan QRIS Dinamis (EMVCo)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            val isQrisValid = remember(qrisStaticPayload) {
                qrisStaticPayload.isNotBlank() &&
                    org.opensourcepos.android.domain.calculator.QrisDynamicGenerator.isValidQrisPayload(qrisStaticPayload)
            }
            OutlinedTextField(
                value = qrisStaticPayload,
                onValueChange = { raw ->
                    qrisStaticPayload = raw
                    org.opensourcepos.android.domain.calculator.QrisDynamicGenerator.extractMerchantName(raw)?.let {
                        if (qrisMerchantName.isBlank()) qrisMerchantName = it
                    }
                },
                label = { Text("Payload QRIS Statis Toko (000201...)") },
                maxLines = 3,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = { showQrisScanner = true },
                    modifier = Modifier.weight(1f)
                ) { Text("Scan QRIS Statis (Kamera)") }
                if (qrisStaticPayload.isNotBlank()) {
                    Text(
                        text = if (isQrisValid) "CRC16 Valid" else "Format QRIS Belum Valid",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isQrisValid) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                    )
                }
            }
            OutlinedTextField(
                value = qrisMerchantName,
                onValueChange = { qrisMerchantName = it },
                label = { Text("Nama Merchant QRIS (otomatis dari Tag 59)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = qrisGatewayUrl,
                onValueChange = { qrisGatewayUrl = it },
                label = { Text("URL Cek Status Gateway/Bridge (Opsional)") },
                placeholder = { Text("https://bridge.tokoanda.com/api/v1/qris/status") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            if (qrisGatewayUrl.isNotBlank()) {
                OutlinedTextField(
                    value = qrisGatewayToken,
                    onValueChange = { qrisGatewayToken = it },
                    label = { Text("Bearer Token Gateway (Opsional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (showQrisScanner) {
                org.opensourcepos.android.ui.components.BarcodeScannerDialog(
                    onBarcodeDetected = { scanned ->
                        qrisStaticPayload = scanned
                        org.opensourcepos.android.domain.calculator.QrisDynamicGenerator.extractMerchantName(scanned)?.let {
                            qrisMerchantName = it
                        }
                        showQrisScanner = false
                    },
                    onDismiss = { showQrisScanner = false }
                )
            }

            Button(
                onClick = {
                    viewModel.saveStoreConfig(
                        config.copy(
                            companyName = companyName,
                            address = address,
                            phone = phone,
                            currencySymbol = currency,
                            taxIncluded = taxIncluded,
                            defaultTaxName = defaultTaxName,
                            defaultTaxRate = defaultTaxRate.toDoubleOrNull() ?: 0.0,
                            receiptHeader = header,
                            receiptFooter = footer,
                            invoicePrefix = prefix,
                            rewardsEnabled = rewardsEnabled,
                            rewardPointValue = rewardPointValueText.toDoubleOrNull() ?: 1000.0,
                            dinnerTablesEnabled = dinnerTablesEnabled,
                            serviceChargeEnabled = serviceChargeEnabled,
                            serviceChargePercent = serviceChargePercentText.toDoubleOrNull() ?: 5.0,
                            serviceChargeDineInOnly = serviceChargeDineInOnly,
                            pb1CascadeServiceCharge = pb1CascadeSc,
                            qrisStaticPayload = qrisStaticPayload,
                            qrisMerchantName = qrisMerchantName,
                            qrisGatewayStatusUrl = qrisGatewayUrl,
                            qrisGatewayToken = qrisGatewayToken
                        )
                    )
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Simpan Konfigurasi") }

            HorizontalDivider()
            Text("Fitur Fase 2 (Rewards & Meja)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Aktifkan Poin Reward Pelanggan")
                Switch(checked = rewardsEnabled, onCheckedChange = { rewardsEnabled = it })
            }
            if (rewardsEnabled) {
                OutlinedTextField(
                    value = rewardPointValueText,
                    onValueChange = { rewardPointValueText = it },
                    label = { Text("Nilai Tukar 1 Poin (${config.currencySymbol})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Aktifkan Meja / Dinner Tables di POS")
                Switch(checked = dinnerTablesEnabled, onCheckedChange = { dinnerTablesEnabled = it })
            }

            if (syncAndPrinterViewModel != null) {
                HorizontalDivider()
                val pairedDevices by syncAndPrinterViewModel.pairedDevices.collectAsState()
                val btMsg by syncAndPrinterViewModel.message.collectAsState()
                var paperWidth by remember(config.btPaperWidthMm) { mutableStateOf(config.btPaperWidthMm) }

                LaunchedEffect(btMsg) {
                    btMsg?.let {
                        snackbarHostState.showSnackbar(it)
                        syncAndPrinterViewModel.consumeMessage()
                    }
                }

                Text("Printer Thermal Bluetooth ESC/POS", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    text = if (config.btPrinterAddress.isNotBlank()) {
                        "Terpilih: ${config.btPrinterName} (${config.btPrinterAddress}) • ${config.btPaperWidthMm}mm"
                    } else {
                        "Belum ada printer Bluetooth dipilih"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = paperWidth == 58,
                        onClick = {
                            paperWidth = 58
                            if (config.btPrinterAddress.isNotBlank()) {
                                syncAndPrinterViewModel.selectBluetoothPrinter(config.btPrinterName, config.btPrinterAddress, 58)
                            }
                        },
                        label = { Text("58mm (32 col)") }
                    )
                    FilterChip(
                        selected = paperWidth == 80,
                        onClick = {
                            paperWidth = 80
                            if (config.btPrinterAddress.isNotBlank()) {
                                syncAndPrinterViewModel.selectBluetoothPrinter(config.btPrinterName, config.btPrinterAddress, 80)
                            }
                        },
                        label = { Text("80mm (48 col)") }
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { syncAndPrinterViewModel.refreshPairedPrinters() },
                        modifier = Modifier.weight(1f)
                    ) { Text("Cari Printer Paired") }
                    Button(
                        enabled = config.btPrinterAddress.isNotBlank(),
                        onClick = { syncAndPrinterViewModel.testPrintBluetooth() },
                        modifier = Modifier.weight(1f)
                    ) { Text("Test Print") }
                }
                pairedDevices.forEach { dev ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        FilterChip(
                            selected = dev.address == config.btPrinterAddress,
                            onClick = {
                                syncAndPrinterViewModel.selectBluetoothPrinter(dev.name, dev.address, paperWidth)
                            },
                            label = { Text("${dev.name} (${dev.address})") }
                        )
                    }
                }

                // Phase 3: Network TCP/IP Receipt Printer & Kitchen Printer Profile
                var receiptNetHost by remember(config.receiptNetHost) { mutableStateOf(config.receiptNetHost) }
                var receiptNetPort by remember(config.receiptNetPort) { mutableStateOf(config.receiptNetPort.toString()) }
                var kitchenType by remember(config.kitchenPrinterType) { mutableStateOf(config.kitchenPrinterType) }
                var kitchenNetHost by remember(config.kitchenNetHost) { mutableStateOf(config.kitchenNetHost) }
                var kitchenNetPort by remember(config.kitchenNetPort) { mutableStateOf(config.kitchenNetPort.toString()) }

                HorizontalDivider()
                Text("Printer Struk Jaringan (TCP/IP 9100)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = receiptNetHost,
                        onValueChange = { receiptNetHost = it },
                        label = { Text("IP Printer Struk") },
                        singleLine = true,
                        modifier = Modifier.weight(1.4f)
                    )
                    OutlinedTextField(
                        value = receiptNetPort,
                        onValueChange = { receiptNetPort = it },
                        label = { Text("Port") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(0.6f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        enabled = receiptNetHost.isNotBlank(),
                        onClick = {
                            syncAndPrinterViewModel.saveReceiptNetworkPrinter(
                                receiptNetHost,
                                receiptNetPort.toIntOrNull() ?: 9100,
                                paperWidth
                            )
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("Pakai TCP/IP Struk") }
                    OutlinedButton(
                        enabled = config.receiptNetHost.isNotBlank() || config.btPrinterAddress.isNotBlank(),
                        onClick = { syncAndPrinterViewModel.testPrintBluetooth() },
                        modifier = Modifier.weight(1f)
                    ) { Text("Test Struk") }
                }

                HorizontalDivider()
                Text("Printer Dapur / Bar (KOT)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = kitchenType == "NONE", onClick = { kitchenType = "NONE" }, label = { Text("Nonaktif") })
                    FilterChip(selected = kitchenType == "NETWORK_TCP", onClick = { kitchenType = "NETWORK_TCP" }, label = { Text("TCP/IP") })
                    FilterChip(selected = kitchenType == "BLUETOOTH", onClick = { kitchenType = "BLUETOOTH" }, label = { Text("Bluetooth") })
                }
                if (kitchenType == "NETWORK_TCP") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = kitchenNetHost,
                            onValueChange = { kitchenNetHost = it },
                            label = { Text("IP Printer Dapur") },
                            singleLine = true,
                            modifier = Modifier.weight(1.4f)
                        )
                        OutlinedTextField(
                            value = kitchenNetPort,
                            onValueChange = { kitchenNetPort = it },
                            label = { Text("Port") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(0.6f)
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            syncAndPrinterViewModel.saveKitchenPrinter(
                                type = kitchenType,
                                btName = config.btPrinterName,
                                btAddress = config.btPrinterAddress,
                                netHost = kitchenNetHost,
                                netPort = kitchenNetPort.toIntOrNull() ?: 9100,
                                paperWidthMm = paperWidth
                            )
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("Simpan Printer Dapur") }
                    OutlinedButton(
                        enabled = kitchenType != "NONE",
                        onClick = { syncAndPrinterViewModel.testPrintKitchen() },
                        modifier = Modifier.weight(1f)
                    ) { Text("Test Dapur") }
                }
            }

            HorizontalDivider()
            Text("Lokasi Stok (Stock Locations)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            locations.forEach { loc ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    FilterChip(
                        selected = loc.locationId == activeLocationId,
                        onClick = { onSelectLocation(loc.locationId) },
                        label = { Text("${loc.locationName}${if (loc.locationId == activeLocationId) " (Aktif)" else ""}") }
                    )
                    if (locations.size > 1 && loc.locationId != activeLocationId) {
                        IconButton(onClick = { viewModel.deleteStockLocation(loc.locationId) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Hapus Lokasi")
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    newLocationName, { newLocationName = it },
                    label = { Text("Tambah Lokasi Baru") },
                    modifier = Modifier.weight(1f)
                )
                Button(enabled = newLocationName.isNotBlank(), onClick = {
                    viewModel.addStockLocation(newLocationName)
                    newLocationName = ""
                }) { Text("Tambah") }
            }
        }
    }
}
