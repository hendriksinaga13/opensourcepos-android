package org.opensourcepos.android.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import org.opensourcepos.android.data.remote.WaiterOrderLineInput
import org.opensourcepos.android.domain.calculator.ReceiptFormatter
import org.opensourcepos.android.ui.components.OsposHairlineCard
import org.opensourcepos.android.ui.components.OsposTopBar
import org.opensourcepos.android.ui.viewmodel.WaiterClientViewModel

@Composable
fun WaiterClientScreen(
    viewModel: WaiterClientViewModel,
    onBack: () -> Unit
) {
    val session by viewModel.session.collectAsState()
    val hostUrl by viewModel.hostUrl.collectAsState()
    val tables by viewModel.tables.collectAsState()
    val menu by viewModel.menu.collectAsState()
    val readyTickets by viewModel.readyTickets.collectAsState()
    val message by viewModel.message.collectAsState()
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(message) { message?.let { snackbar.showSnackbar(it); viewModel.consumeMessage() } }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            OsposTopBar(
                title = "Mode Pelayan (Waiter LAN)",
                subtitle = session?.let { "${it.staffName} • $hostUrl" } ?: "Sambung ke Kasir Utama via Wi-Fi",
                onBack = {
                    viewModel.disconnect()
                    onBack()
                },
                actions = {
                    if (session != null) {
                        IconButton(onClick = viewModel::refreshAll) {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh")
                        }
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        if (session == null) {
            var hostInput by remember { mutableStateOf(hostUrl) }
            var username by remember { mutableStateOf("admin") }
            var password by remember { mutableStateOf("") }
            Column(modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OsposHairlineCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Hubungkan ke POS Kasir Utama", fontWeight = FontWeight.Bold)
                        OutlinedTextField(hostInput, { hostInput = it }, label = { Text("URL Host Kasir (http://192.168.x.x:8088)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(username, { username = it }, label = { Text("Username Staf") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(password, { password = it }, label = { Text("Password") }, visualTransformation = PasswordVisualTransformation(), singleLine = true, modifier = Modifier.fillMaxWidth())
                        Button(
                            enabled = hostInput.isNotBlank() && username.isNotBlank() && password.isNotBlank(),
                            onClick = { viewModel.login(hostInput, username, password) },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Masuk Mode Pelayan") }
                    }
                }
            }
        } else {
            var tab by remember { mutableIntStateOf(0) }
            var selectedTableId by remember { mutableStateOf<Long?>(null) }
            var orderNote by remember { mutableStateOf("") }
            val draftQty = remember { mutableStateMapOf<Long, Int>() }

            Column(modifier = Modifier.fillMaxSize().padding(padding)) {
                TabRow(selectedTabIndex = tab, containerColor = MaterialTheme.colorScheme.surface) {
                    Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Meja (${tables.size})") })
                    Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Ambil Order") })
                    Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text("Siap Saji (${readyTickets.size})") })
                }
                when (tab) {
                    0 -> LazyColumn(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(tables, key = { it.tableId }) { tbl ->
                            OsposHairlineCard(modifier = Modifier.fillMaxWidth()) {
                                Row(modifier = Modifier.padding(14.dp).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column {
                                        Text("${tbl.name} (${tbl.areaName})", fontWeight = FontWeight.Bold)
                                        Text(
                                            if (tbl.occupied) "Terisi • ${ReceiptFormatter.formatMoney(tbl.openTotal)}" else "Kosong • ${tbl.seats} kursi",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (tbl.occupied) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Button(onClick = { selectedTableId = tbl.tableId; tab = 1 }) { Text("Pesan") }
                                        if (tbl.occupied) {
                                            OutlinedButton(onClick = { viewModel.requestBill(tbl.tableId) }) { Text("Bill") }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    1 -> Column(modifier = Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val tblName = tables.firstOrNull { it.tableId == selectedTableId }?.name ?: "Pilih meja di tab Meja"
                        Text("Meja Aktif: $tblName", fontWeight = FontWeight.Bold)
                        OutlinedTextField(orderNote, { orderNote = it }, label = { Text("Catatan Order (opsional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(menu, key = { it.itemId }) { item ->
                                val qty = draftQty[item.itemId] ?: 0
                                val soldOut = item.availablePortions != null && item.availablePortions <= 0
                                OsposHairlineCard(modifier = Modifier.fillMaxWidth()) {
                                    Row(modifier = Modifier.padding(12.dp).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(item.name, fontWeight = FontWeight.SemiBold)
                                            Text(ReceiptFormatter.formatMoney(item.unitPrice) + (item.availablePortions?.let { " • Sisa $it" } ?: ""), style = MaterialTheme.typography.bodySmall)
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            if (qty > 0) OutlinedButton(onClick = { draftQty[item.itemId] = qty - 1 }) { Text("-") }
                                            if (qty > 0) Text("$qty", fontWeight = FontWeight.Bold)
                                            Button(enabled = !soldOut, onClick = { draftQty[item.itemId] = qty + 1 }) { Text(if (soldOut) "Habis" else "+") }
                                        }
                                    }
                                }
                            }
                        }
                        Button(
                            enabled = selectedTableId != null && draftQty.values.any { it > 0 },
                            onClick = {
                                val lines = draftQty.filterValues { it > 0 }.map { (id, q) -> WaiterOrderLineInput(id, q.toDouble()) }
                                viewModel.submitOrder(selectedTableId!!, lines, orderNote)
                                draftQty.clear()
                                orderNote = ""
                                tab = 0
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Kirim Order ke Dapur (KDS/Open Tab)") }
                    }
                    2 -> LazyColumn(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(readyTickets, key = { it.kotId }) { t ->
                            OsposHairlineCard(modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("SIAP SAJI • ${t.tableName} (${t.station})", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.tertiary)
                                    Text(t.itemsSummary, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
