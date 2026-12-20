package org.opensourcepos.android.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import org.opensourcepos.android.data.repository.ReceivingLineDraft
import org.opensourcepos.android.data.repository.StoreConfig
import org.opensourcepos.android.domain.calculator.ReceiptFormatter
import org.opensourcepos.android.domain.model.PaymentType
import org.opensourcepos.android.domain.model.ReceivingMode
import org.opensourcepos.android.ui.components.EmptyStateView
import org.opensourcepos.android.ui.components.OsposTopBar
import org.opensourcepos.android.ui.components.formatDateTime
import org.opensourcepos.android.ui.viewmodel.CatalogViewModel
import org.opensourcepos.android.ui.viewmodel.OperationsViewModel

@Composable
fun ReceivingsScreen(
    employeeId: Long,
    config: StoreConfig,
    catalogViewModel: CatalogViewModel,
    operationsViewModel: OperationsViewModel,
    onBack: () -> Unit
) {
    val items by catalogViewModel.items.collectAsState()
    val suppliers by catalogViewModel.suppliers.collectAsState()
    val cart by operationsViewModel.receivingCart.collectAsState()
    val history by operationsViewModel.recentReceivings.collectAsState()
    val message by operationsViewModel.message.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    var mode by remember { mutableStateOf(ReceivingMode.RECEIVE) }
    var selectedSupplierId by remember { mutableStateOf<Long?>(null) }
    var reference by remember { mutableStateOf("") }
    var comment by remember { mutableStateOf("") }

    LaunchedEffect(message) {
        message?.let { snackbarHostState.showSnackbar(it); operationsViewModel.consumeMessage() }
    }

    Scaffold(
        topBar = { OsposTopBar(title = "Penerimaan Barang", onBack = onBack) },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ReceivingMode.entries.forEach { m ->
                        FilterChip(selected = mode == m, onClick = { mode = m }, label = { Text(m.label) })
                    }
                }
            }

            if (suppliers.isNotEmpty()) {
                item {
                    Text("Pemasok (opsional)", style = MaterialTheme.typography.labelLarge)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item {
                            FilterChip(
                                selected = selectedSupplierId == null,
                                onClick = { selectedSupplierId = null },
                                label = { Text("Umum") }
                            )
                        }
                        items(suppliers, key = { it.supplier.personId }) { sup ->
                            FilterChip(
                                selected = selectedSupplierId == sup.supplier.personId,
                                onClick = { selectedSupplierId = sup.supplier.personId },
                                label = { Text(sup.supplier.companyName) }
                            )
                        }
                    }
                }
            }

            item {
                Text("Pilih Produk untuk Diterima (+1)", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(items.take(25), key = { it.item.itemId }) { entry ->
                        Card(
                            modifier = Modifier.clickable {
                                operationsViewModel.addReceivingLine(
                                    ReceivingLineDraft(
                                        itemId = entry.item.itemId,
                                        itemName = entry.item.name,
                                        quantity = 1.0,
                                        costPrice = entry.item.costPrice,
                                        unitPrice = entry.item.unitPrice
                                    )
                                )
                            },
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(entry.item.name, fontWeight = FontWeight.SemiBold)
                                Text("HPP: ${ReceiptFormatter.formatMoney(entry.item.costPrice, config.currencySymbol)}", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }

            if (cart.isNotEmpty()) {
                item {
                    Text("Keranjang Penerimaan", fontWeight = FontWeight.SemiBold)
                }
                items(cart, key = { it.itemId }) { line ->
                    Card {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(line.itemName, fontWeight = FontWeight.SemiBold)
                                Text("Qty: ${line.quantity.toInt()} x ${ReceiptFormatter.formatMoney(line.costPrice, config.currencySymbol)}", style = MaterialTheme.typography.bodySmall)
                            }
                            IconButton(onClick = { operationsViewModel.removeReceivingLine(line.itemId) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Hapus")
                            }
                        }
                    }
                }
                item {
                    OutlinedTextField(reference, { reference = it }, label = { Text("No. Referensi / Surat Jalan") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(comment, { comment = it }, label = { Text("Catatan") }, modifier = Modifier.fillMaxWidth())
                    Button(
                        onClick = {
                            operationsViewModel.submitReceiving(
                                selectedSupplierId, employeeId, mode, PaymentType.CASH.code, reference, comment
                            )
                            reference = ""
                            comment = ""
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Simpan ${mode.label} & Update Stok")
                    }
                }
            }

            item {
                HorizontalDivider()
                Text("Riwayat Penerimaan Terakhir", fontWeight = FontWeight.SemiBold)
            }
            items(history, key = { it.receivingId }) { rec ->
                Card {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("#${rec.receivingId} (${rec.mode.uppercase()}) ${rec.reference}", fontWeight = FontWeight.SemiBold)
                            Text(formatDateTime(rec.receivingTime), style = MaterialTheme.typography.bodySmall)
                        }
                        Text(ReceiptFormatter.formatMoney(rec.totalAmount, config.currencySymbol), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun ExpensesScreen(
    employeeId: Long,
    config: StoreConfig,
    viewModel: OperationsViewModel,
    onBack: () -> Unit
) {
    val expenses by viewModel.expenses.collectAsState()
    val categories by viewModel.expenseCategories.collectAsState()
    val message by viewModel.message.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    var showAddDialog by remember { mutableStateOf(false) }

    LaunchedEffect(message) {
        message?.let { snackbarHostState.showSnackbar(it); viewModel.consumeMessage() }
    }

    Scaffold(
        topBar = { OsposTopBar(title = "Pengeluaran (Expenses)", onBack = onBack) },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            FloatingActionButton(onClick = { showAddDialog = true }) {
                Icon(Icons.Default.Add, contentDescription = "Catat Pengeluaran")
            }
        }
    ) { padding ->
        if (expenses.isEmpty()) {
            EmptyStateView(Icons.AutoMirrored.Filled.ReceiptLong, "Belum ada catatan pengeluaran", Modifier.padding(padding))
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(expenses, key = { it.expenseId }) { exp ->
                    Card {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(exp.categoryName, fontWeight = FontWeight.SemiBold)
                                Text(exp.description.ifBlank { "-" }, style = MaterialTheme.typography.bodySmall)
                                Text("${formatDateTime(exp.date)} • ${exp.paymentType}", style = MaterialTheme.typography.labelSmall)
                            }
                            Text(
                                ReceiptFormatter.formatMoney(exp.amount, config.currencySymbol),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.error
                            )
                            IconButton(onClick = { viewModel.deleteExpense(exp.expenseId) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Hapus")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var amount by remember { mutableStateOf("") }
        var description by remember { mutableStateOf("") }
        var selectedCatId by remember { mutableStateOf(categories.firstOrNull()?.expenseCategoryId ?: 1L) }
        var selectedPayment by remember { mutableStateOf(PaymentType.CASH) }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Catat Pengeluaran") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        amount, { amount = it },
                        label = { Text("Jumlah*") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(description, { description = it }, label = { Text("Keterangan") }, modifier = Modifier.fillMaxWidth())
                    Text("Kategori", style = MaterialTheme.typography.labelMedium)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(categories, key = { it.expenseCategoryId }) { cat ->
                            FilterChip(
                                selected = selectedCatId == cat.expenseCategoryId,
                                onClick = { selectedCatId = cat.expenseCategoryId },
                                label = { Text(cat.categoryName) }
                            )
                        }
                    }
                    Text("Pembayaran", style = MaterialTheme.typography.labelMedium)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf(PaymentType.CASH, PaymentType.TRANSFER_QRIS, PaymentType.DEBIT_CARD)) { p ->
                            FilterChip(selected = selectedPayment == p, onClick = { selectedPayment = p }, label = { Text(p.label) })
                        }
                    }
                }
            },
            confirmButton = {
                Button(enabled = (amount.toDoubleOrNull() ?: 0.0) > 0.0, onClick = {
                    viewModel.addExpense(amount.toDouble(), selectedPayment.code, selectedCatId, description, employeeId)
                    showAddDialog = false
                }) { Text("Simpan") }
            },
            dismissButton = { TextButton(onClick = { showAddDialog = false }) { Text("Batal") } }
        )
    }
}

@Composable
fun CashupScreen(
    employeeId: Long,
    config: StoreConfig,
    viewModel: OperationsViewModel,
    onBack: () -> Unit
) {
    val activeCashup by viewModel.activeCashup.collectAsState()
    val expected by viewModel.activeCashupExpected.collectAsState()
    val history by viewModel.cashupHistory.collectAsState()
    val message by viewModel.message.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    var openAmountText by remember { mutableStateOf("0") }
    var openNote by remember { mutableStateOf("") }
    var showCloseDialog by remember { mutableStateOf(false) }

    LaunchedEffect(activeCashup) {
        activeCashup?.let { viewModel.refreshCashupExpected(it) }
    }
    LaunchedEffect(message) {
        message?.let { snackbarHostState.showSnackbar(it); viewModel.consumeMessage() }
    }

    Scaffold(
        topBar = { OsposTopBar(title = "Cashup / Rekonsiliasi Shift", onBack = onBack) },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                val active = activeCashup
                if (active == null) {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Buka Shift Kasir Baru", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            OutlinedTextField(
                                openAmountText, { openAmountText = it },
                                label = { Text("Modal Awal Laci (Tunai)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(openNote, { openNote = it }, label = { Text("Catatan Shift") }, modifier = Modifier.fillMaxWidth())
                            Button(
                                onClick = {
                                    viewModel.openCashup(openAmountText.toDoubleOrNull() ?: 0.0, employeeId, openNote)
                                    openNote = ""
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Buka Shift") }
                        }
                    }
                } else {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Shift Aktif #${active.cashupId}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("Dibuka: ${formatDateTime(active.openDate)}", style = MaterialTheme.typography.bodySmall)
                            Text("Modal Awal: ${ReceiptFormatter.formatMoney(active.openAmountCash, config.currencySymbol)}")
                            expected?.let { exp ->
                                Text("Penjualan Tunai: ${ReceiptFormatter.formatMoney(exp.cashSales, config.currencySymbol)}")
                                Text("Kartu / Transfer: ${ReceiptFormatter.formatMoney(exp.cardSales + exp.transferSales, config.currencySymbol)}")
                                Text("Pengeluaran Tunai: -${ReceiptFormatter.formatMoney(exp.cashExpenses, config.currencySymbol)}")
                                Text(
                                    "Kas Diharapkan di Laci: ${ReceiptFormatter.formatMoney(exp.expectedCashInDrawer, config.currencySymbol)}",
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { viewModel.refreshCashupExpected(active) }) {
                                    Text("Muat Ulang")
                                }
                                Button(onClick = { showCloseDialog = true }) {
                                    Text("Tutup Shift")
                                }
                            }
                        }
                    }
                }
            }

            item {
                HorizontalDivider()
                Text("Riwayat Cashup", fontWeight = FontWeight.SemiBold)
            }
            items(history, key = { it.cashupId }) { item ->
                Card {
                    Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Shift #${item.cashupId}", fontWeight = FontWeight.SemiBold)
                            Text(
                                if (item.closeDate == null) "AKTIF" else "SELESAI",
                                color = if (item.closeDate == null) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text("Buka: ${formatDateTime(item.openDate)}", style = MaterialTheme.typography.bodySmall)
                        if (item.closeDate != null) {
                            Text("Tutup: ${formatDateTime(item.closeDate)}", style = MaterialTheme.typography.bodySmall)
                            Text("Kas Fisik: ${ReceiptFormatter.formatMoney(item.closedAmountCash, config.currencySymbol)} | Selisih: ${ReceiptFormatter.formatMoney(item.varianceCash, config.currencySymbol)}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }

    val active = activeCashup
    if (showCloseDialog && active != null) {
        var transferText by remember { mutableStateOf("0") }
        var cashText by remember { mutableStateOf((expected?.expectedCashInDrawer ?: 0.0).toString()) }
        var cardText by remember { mutableStateOf(((expected?.cardSales ?: 0.0) + (expected?.transferSales ?: 0.0)).toString()) }
        var checkText by remember { mutableStateOf((expected?.checkSales ?: 0.0).toString()) }
        var dueText by remember { mutableStateOf((expected?.dueSales ?: 0.0).toString()) }
        var desc by remember { mutableStateOf(active.description) }

        AlertDialog(
            onDismissRequest = { showCloseDialog = false },
            title = { Text("Tutup Shift #${active.cashupId}") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(transferText, { transferText = it }, label = { Text("Setoran / Transfer Kas") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(cashText, { cashText = it }, label = { Text("Uang Tunai Fisik di Laci") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(cardText, { cardText = it }, label = { Text("Total Kartu / QRIS") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(checkText, { checkText = it }, label = { Text("Total Cek") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(dueText, { dueText = it }, label = { Text("Total Tempo / Due") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(desc, { desc = it }, label = { Text("Catatan Penutupan") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.closeCashup(
                        active,
                        transferText.toDoubleOrNull() ?: 0.0,
                        cashText.toDoubleOrNull() ?: 0.0,
                        cardText.toDoubleOrNull() ?: 0.0,
                        checkText.toDoubleOrNull() ?: 0.0,
                        dueText.toDoubleOrNull() ?: 0.0,
                        desc,
                        employeeId
                    )
                    showCloseDialog = false
                }) { Text("Tutup Shift") }
            },
            dismissButton = { TextButton(onClick = { showCloseDialog = false }) { Text("Batal") } }
        )
    }
}
