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
import org.opensourcepos.android.ui.components.KpiCard
import org.opensourcepos.android.ui.components.OsposTopBar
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
    onSelectLocation: (Long) -> Unit,
    onBack: () -> Unit
) {
    val message by viewModel.message.collectAsState()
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
    var newLocationName by remember { mutableStateOf("") }

    LaunchedEffect(message) {
        message?.let { snackbarHostState.showSnackbar(it); viewModel.consumeMessage() }
    }

    Scaffold(
        topBar = { OsposTopBar(title = "Konfigurasi Toko", onBack = onBack) },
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
            Text("Profil Toko & Struk", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            OutlinedTextField(companyName, { companyName = it }, label = { Text("Nama Toko") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(address, { address = it }, label = { Text("Alamat") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(phone, { phone = it }, label = { Text("Telepon") }, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(currency, { currency = it }, label = { Text("Simbol Mata Uang") }, modifier = Modifier.weight(1f))
                OutlinedTextField(prefix, { prefix = it }, label = { Text("Prefix Invoice") }, modifier = Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(defaultTaxName, { defaultTaxName = it }, label = { Text("Pajak Default") }, modifier = Modifier.weight(1f))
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
            OutlinedTextField(header, { header = it }, label = { Text("Header Struk") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(footer, { footer = it }, label = { Text("Footer Struk") }, modifier = Modifier.fillMaxWidth())

            Button(
                onClick = {
                    viewModel.saveStoreConfig(
                        StoreConfig(
                            companyName = companyName,
                            address = address,
                            phone = phone,
                            currencySymbol = currency,
                            taxIncluded = taxIncluded,
                            defaultTaxName = defaultTaxName,
                            defaultTaxRate = defaultTaxRate.toDoubleOrNull() ?: 0.0,
                            receiptHeader = header,
                            receiptFooter = footer,
                            invoicePrefix = prefix
                        )
                    )
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Simpan Konfigurasi") }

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
