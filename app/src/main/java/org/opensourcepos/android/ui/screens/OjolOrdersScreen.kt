package org.opensourcepos.android.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import org.opensourcepos.android.data.local.entity.DeliveryChannelConfigEntity
import org.opensourcepos.android.data.repository.OjolOrderWithItems
import org.opensourcepos.android.data.repository.StoreConfig
import org.opensourcepos.android.domain.calculator.ReceiptFormatter
import org.opensourcepos.android.domain.model.DeliveryChannel
import org.opensourcepos.android.domain.model.OjolOrderStatus
import org.opensourcepos.android.domain.model.OjolRejectReason
import org.opensourcepos.android.ui.components.EmptyStateView
import org.opensourcepos.android.ui.components.OsposTopBar
import org.opensourcepos.android.ui.viewmodel.OjolViewModel

@Composable
fun OjolOrdersScreen(
    employeeId: Long,
    cashierName: String,
    activeLocationId: Long,
    config: StoreConfig,
    ojolViewModel: OjolViewModel,
    onBack: () -> Unit
) {
    val activeOrders by ojolViewModel.activeOrders.collectAsState()
    val historyOrders by ojolViewModel.historyOrders.collectAsState()
    val channels by ojolViewModel.channels.collectAsState()
    val isSyncing by ojolViewModel.isSyncing.collectAsState()
    val message by ojolViewModel.message.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    var selectedTab by remember { mutableIntStateOf(0) }
    var showSimMenu by remember { mutableStateOf(false) }
    var rejectTargetOrderId by remember { mutableStateOf<Long?>(null) }

    LaunchedEffect(message) {
        message?.let {
            snackbarHostState.showSnackbar(it)
            ojolViewModel.clearMessage()
        }
    }

    // Foreground polling ringan saat ada channel dengan Base URL API aktif
    LaunchedEffect(channels) {
        val liveChannels = channels.filter { it.enabled == 1 && it.apiBaseUrl.isNotBlank() }
        if (liveChannels.isNotEmpty()) {
            val intervalMs = (liveChannels.minOf { it.pollingIntervalSec }.coerceAtLeast(10)) * 1000L
            while (true) {
                delay(intervalMs)
                ojolViewModel.syncNow(cashierName)
            }
        }
    }

    Scaffold(
        topBar = {
            OsposTopBar(
                title = "Order Ojol (API Hub)",
                onBack = onBack,
                actions = {
                    if (isSyncing) {
                        CircularProgressIndicator(
                            modifier = Modifier.padding(end = 8.dp).width(20.dp).height(20.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        IconButton(onClick = { ojolViewModel.syncNow(cashierName) }) {
                            Icon(Icons.Default.Refresh, contentDescription = "Sync Order Ojol")
                        }
                    }
                    IconButton(onClick = { showSimMenu = true }) {
                        Icon(Icons.Default.Add, contentDescription = "Simulasi Order Ojol")
                    }
                    DropdownMenu(expanded = showSimMenu, onDismissRequest = { showSimMenu = false }) {
                        DropdownMenuItem(
                            text = { Text("Simulasi Order GoFood") },
                            onClick = {
                                showSimMenu = false
                                ojolViewModel.simulateOrder(DeliveryChannel.GOFOOD.code, cashierName)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Simulasi Order GrabFood") },
                            onClick = {
                                showSimMenu = false
                                ojolViewModel.simulateOrder(DeliveryChannel.GRABFOOD.code, cashierName)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Simulasi Order ShopeeFood") },
                            onClick = {
                                showSimMenu = false
                                ojolViewModel.simulateOrder(DeliveryChannel.SHOPEEFOOD.code, cashierName)
                            }
                        )
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Aktif (${activeOrders.size})") }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Riwayat (${historyOrders.size})") }
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    text = { Text("Pengaturan API") }
                )
            }

            when (selectedTab) {
                0 -> ActiveOjolOrdersTab(
                    orders = activeOrders,
                    currencySymbol = config.currencySymbol,
                    onSimulate = { ch -> ojolViewModel.simulateOrder(ch, cashierName) },
                    onAccept = { id -> ojolViewModel.acceptOrder(id, cashierName) },
                    onReject = { id -> rejectTargetOrderId = id },
                    onReady = { id -> ojolViewModel.markReadyForPickup(id) },
                    onComplete = { id ->
                        ojolViewModel.completeOrderAndRecordSale(id, employeeId, activeLocationId)
                    }
                )
                1 -> HistoryOjolOrdersTab(
                    orders = historyOrders,
                    currencySymbol = config.currencySymbol
                )
                2 -> OjolChannelSettingsTab(
                    channels = channels.filter { it.channelCode != DeliveryChannel.OWN_COURIER.code },
                    onSave = ojolViewModel::saveChannelConfig,
                    onTest = ojolViewModel::testConnection
                )
            }
        }
    }

    rejectTargetOrderId?.let { targetId ->
        RejectOjolOrderDialog(
            onDismiss = { rejectTargetOrderId = null },
            onConfirm = { reason, note ->
                ojolViewModel.rejectOrder(targetId, reason, note)
                rejectTargetOrderId = null
            }
        )
    }
}

@Composable
private fun ActiveOjolOrdersTab(
    orders: List<OjolOrderWithItems>,
    currencySymbol: String,
    onSimulate: (String) -> Unit,
    onAccept: (Long) -> Unit,
    onReject: (Long) -> Unit,
    onReady: (Long) -> Unit,
    onComplete: (Long) -> Unit
) {
    if (orders.isEmpty()) {
        Column(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            EmptyStateView(
                title = "Belum ada order Ojol masuk",
                subtitle = "Hubungkan Bridge API di tab Pengaturan API atau klik tombol simulasi di bawah untuk mencoba alur GoFood / GrabFood / ShopeeFood."
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { onSimulate(DeliveryChannel.GOFOOD.code) }) { Text("+ GoFood") }
                Button(onClick = { onSimulate(DeliveryChannel.GRABFOOD.code) }) { Text("+ GrabFood") }
                OutlinedButton(onClick = { onSimulate(DeliveryChannel.SHOPEEFOOD.code) }) { Text("+ Shopee") }
            }
        }
        return
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(orders, key = { it.order.ojolOrderId }) { entry ->
            OjolOrderCard(
                entry = entry,
                currencySymbol = currencySymbol,
                onAccept = { onAccept(entry.order.ojolOrderId) },
                onReject = { onReject(entry.order.ojolOrderId) },
                onReady = { onReady(entry.order.ojolOrderId) },
                onComplete = { onComplete(entry.order.ojolOrderId) }
            )
        }
    }
}

@Composable
private fun OjolOrderCard(
    entry: OjolOrderWithItems,
    currencySymbol: String,
    onAccept: () -> Unit,
    onReject: () -> Unit,
    onReady: () -> Unit,
    onComplete: () -> Unit
) {
    val order = entry.order
    val status = OjolOrderStatus.fromCode(order.status)
    val channelLabel = DeliveryChannel.fromCode(order.channelCode).label
    val badgeColor = when (order.channelCode.uppercase()) {
        DeliveryChannel.GOFOOD.code -> Color(0xFF00AA13)
        DeliveryChannel.GRABFOOD.code -> Color(0xFF00B14F)
        DeliveryChannel.SHOPEEFOOD.code -> Color(0xFFEE4D2D)
        else -> MaterialTheme.colorScheme.primary
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (status == OjolOrderStatus.NEW) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            }
        )
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "$channelLabel • #${order.shortOrderCode}" +
                            if (order.isSimulated == 1) " (SIMULASI)" else "",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = badgeColor
                    )
                    Text(
                        text = "Pelanggan: ${order.customerName}" +
                            if (order.pickupPin.isNotBlank()) " • PIN: ${order.pickupPin}" else "",
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (order.driverName.isNotBlank()) {
                        Text(
                            text = "Driver: ${order.driverName} (${order.driverPhone})",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
                Text(
                    text = status.label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            HorizontalDivider()

            entry.items.forEach { item ->
                val qtyStr = if (item.quantity % 1.0 == 0.0) item.quantity.toInt().toString() else item.quantity.toString()
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${qtyStr}x ${item.itemName}", fontWeight = FontWeight.SemiBold)
                        if (item.modifiersSummary.isNotBlank()) {
                            Text("  + ${item.modifiersSummary}", style = MaterialTheme.typography.bodySmall)
                        }
                        if (item.itemNote.isNotBlank()) {
                            Text("  Catatan: ${item.itemNote}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Text(
                        ReceiptFormatter.formatMoney(item.unitPrice * item.quantity, currencySymbol),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }

            if (order.orderNote.isNotBlank()) {
                Text(
                    "Catatan Order: ${order.orderNote}",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium
                )
            }

            HorizontalDivider()
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    "Subtotal: ${ReceiptFormatter.formatMoney(order.subtotal, currencySymbol)}",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    "Est. Net: ${ReceiptFormatter.formatMoney(order.netPayout, currencySymbol)}",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                when (status) {
                    OjolOrderStatus.NEW -> {
                        Button(onClick = onAccept, modifier = Modifier.weight(1f)) {
                            Text("Terima (+KDS/KOT)")
                        }
                        OutlinedButton(
                            onClick = onReject,
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            )
                        ) {
                            Text("Tolak")
                        }
                    }
                    OjolOrderStatus.ACCEPTED -> {
                        Button(onClick = onReady, modifier = Modifier.weight(1f)) {
                            Text("Siap Diambil Driver")
                        }
                        OutlinedButton(onClick = onComplete) {
                            Text("Selesai & Catat")
                        }
                    }
                    OjolOrderStatus.READY_FOR_PICKUP -> {
                        Button(onClick = onComplete, modifier = Modifier.weight(1f)) {
                            Text("Selesai & Catat Penjualan")
                        }
                    }
                    else -> Unit
                }
            }
        }
    }
}

@Composable
private fun HistoryOjolOrdersTab(
    orders: List<OjolOrderWithItems>,
    currencySymbol: String
) {
    if (orders.isEmpty()) {
        EmptyStateView(
            title = "Belum ada riwayat order Ojol",
            subtitle = "Order yang sudah selesai atau ditolak akan tampil di sini."
        )
        return
    }
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(orders, key = { it.order.ojolOrderId }) { entry ->
            val o = entry.order
            val st = OjolOrderStatus.fromCode(o.status)
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            "${DeliveryChannel.fromCode(o.channelCode).label} #${o.shortOrderCode}",
                            fontWeight = FontWeight.Bold
                        )
                        Text(st.label, style = MaterialTheme.typography.labelMedium)
                    }
                    Text("Pelanggan: ${o.customerName} • ${entry.items.size} item", style = MaterialTheme.typography.bodySmall)
                    Text(
                        "Gross: ${ReceiptFormatter.formatMoney(o.subtotal, currencySymbol)} | " +
                            "Komisi: ${ReceiptFormatter.formatMoney(o.commissionAmount, currencySymbol)} | " +
                            "Net: ${ReceiptFormatter.formatMoney(o.netPayout, currencySymbol)}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    o.linkedSaleId?.let { sid ->
                        Text(
                            "Tercatat di Penjualan: POS-$sid",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (o.rejectReason.isNotBlank()) {
                        Text(
                            "Alasan Tolak: ${o.rejectReason}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OjolChannelSettingsTab(
    channels: List<DeliveryChannelConfigEntity>,
    onSave: (DeliveryChannelConfigEntity) -> Unit,
    onTest: (DeliveryChannelConfigEntity) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(channels, key = { it.channelCode }) { ch ->
            var baseUrl by remember(ch.channelCode, ch.apiBaseUrl) { mutableStateOf(ch.apiBaseUrl) }
            var token by remember(ch.channelCode, ch.apiToken) { mutableStateOf(ch.apiToken) }
            var outletId by remember(ch.channelCode, ch.outletId) { mutableStateOf(ch.outletId) }
            var markup by remember(ch.channelCode, ch.markupPercent) { mutableStateOf(ch.markupPercent.toString()) }
            var commission by remember(ch.channelCode, ch.commissionPercent) { mutableStateOf(ch.commissionPercent.toString()) }
            var autoAccept by remember(ch.channelCode, ch.autoAccept) { mutableStateOf(ch.autoAccept == 1) }
            var autoPrintKot by remember(ch.channelCode, ch.autoPrintKot) { mutableStateOf(ch.autoPrintKot == 1) }

            fun currentDraft() = ch.copy(
                apiBaseUrl = baseUrl.trim(),
                apiToken = token.trim(),
                outletId = outletId.trim(),
                markupPercent = markup.toDoubleOrNull() ?: ch.markupPercent,
                commissionPercent = commission.toDoubleOrNull() ?: ch.commissionPercent,
                autoAccept = if (autoAccept) 1 else 0,
                autoPrintKot = if (autoPrintKot) 1 else 0
            )

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(ch.displayName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    OutlinedTextField(
                        value = baseUrl,
                        onValueChange = { baseUrl = it },
                        label = { Text("Base URL Bridge API (opsional)") },
                        placeholder = { Text("https://bridge.tokoanda.com") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = outletId,
                            onValueChange = { outletId = it },
                            label = { Text("Outlet ID") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = token,
                            onValueChange = { token = it },
                            label = { Text("Bearer Token") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = markup,
                            onValueChange = { markup = it },
                            label = { Text("Markup Harga (%)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = commission,
                            onValueChange = { commission = it },
                            label = { Text("Komisi Ojol (%)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Auto-Accept Order Masuk", fontWeight = FontWeight.Medium)
                            Text(
                                if (autoAccept) "Otomatis terima & kirim ke KDS" else "Manual konfirmasi oleh kasir",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Switch(checked = autoAccept, onCheckedChange = { autoAccept = it })
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Auto-Print KOT saat Diterima", fontWeight = FontWeight.Medium)
                        Switch(checked = autoPrintKot, onCheckedChange = { autoPrintKot = it })
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { onSave(currentDraft()) }, modifier = Modifier.weight(1f)) {
                            Text("Simpan")
                        }
                        OutlinedButton(onClick = { onTest(currentDraft()) }) {
                            Text("Test Koneksi")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RejectOjolOrderDialog(
    onDismiss: () -> Unit,
    onConfirm: (OjolRejectReason, String) -> Unit
) {
    var selectedReason by remember { mutableStateOf(OjolRejectReason.OUT_OF_STOCK) }
    var customNote by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tolak Order Ojol") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Pilih alasan penolakan:")
                OjolRejectReason.entries.forEach { reason ->
                    FilterChip(
                        selected = selectedReason == reason,
                        onClick = { selectedReason = reason },
                        label = { Text(reason.label) }
                    )
                }
                OutlinedTextField(
                    value = customNote,
                    onValueChange = { customNote = it },
                    label = { Text("Catatan tambahan (opsional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(selectedReason, customNote) }) {
                Text("Tolak Order")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}
