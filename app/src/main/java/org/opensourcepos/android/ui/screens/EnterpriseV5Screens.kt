package org.opensourcepos.android.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import org.opensourcepos.android.data.local.entity.PromoRuleEntity
import org.opensourcepos.android.data.local.entity.TableReservationEntity
import org.opensourcepos.android.data.repository.StoreConfig
import org.opensourcepos.android.domain.calculator.CulinaryAnalyticsCalculator
import org.opensourcepos.android.domain.calculator.QrMatrixEncoder
import org.opensourcepos.android.domain.calculator.ReceiptFormatter
import org.opensourcepos.android.domain.calculator.ReservationCalculator
import org.opensourcepos.android.domain.calculator.WhatsAppReceiptHelper
import org.opensourcepos.android.domain.model.DinnerTableStatus
import org.opensourcepos.android.domain.model.MenuEngineeringQuadrant
import org.opensourcepos.android.domain.model.PromoType
import org.opensourcepos.android.domain.model.ReservationStatus
import org.opensourcepos.android.domain.model.SelfOrderStatus
import org.opensourcepos.android.ui.components.EmptyStateView
import org.opensourcepos.android.ui.components.OsposHairlineCard
import org.opensourcepos.android.ui.components.OsposTopBar
import org.opensourcepos.android.ui.components.QrCodeCanvas
import org.opensourcepos.android.ui.viewmodel.CulinaryAnalyticsViewModel
import org.opensourcepos.android.ui.viewmodel.EnterpriseOpsViewModel
import org.opensourcepos.android.ui.viewmodel.ReservationAndCfdViewModel
import org.opensourcepos.android.ui.viewmodel.SelfOrderViewModel
import org.opensourcepos.android.ui.viewmodel.WaitingListViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// ==================== 1. QR SELF-ORDER & LAN HUB SCREEN ====================

@Composable
fun SelfOrderHubScreen(
    employeeId: Long,
    cashierName: String,
    activeLocationId: Long,
    firstMenuItemId: Long,
    config: StoreConfig,
    viewModel: SelfOrderViewModel,
    onSaveConfig: (StoreConfig) -> Unit,
    onBack: () -> Unit
) {
    val orders by viewModel.orders.collectAsState()
    val tables by viewModel.tables.collectAsState()
    val running by viewModel.isServerRunning.collectAsState()
    val port by viewModel.serverPort.collectAsState()
    val message by viewModel.message.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    var selectedTab by remember { mutableIntStateOf(0) }
    val lanIp = remember { viewModel.lanIp() }

    LaunchedEffect(message) {
        message?.let { snackbar.showSnackbar(it); viewModel.consumeMessage() }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { OsposTopBar(title = "QR Self-Order & LAN Server", onBack = onBack) },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            TabRow(selectedTabIndex = selectedTab, containerColor = MaterialTheme.colorScheme.surface) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Order QR (${orders.count { it.order.status == SelfOrderStatus.PENDING_APPROVAL.code }})") })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("QR Meja") })
                Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("Server LAN") })
            }
            when (selectedTab) {
                0 -> {
                    if (orders.isEmpty()) {
                        Column(
                            modifier = Modifier.fillMaxSize().padding(16.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            EmptyStateView(icon = Icons.Default.Refresh, message = "Belum ada pesanan masuk dari QR Meja.")
                            if (tables.isNotEmpty() && firstMenuItemId > 0L) {
                                Spacer(Modifier.height(12.dp))
                                Button(onClick = {
                                    viewModel.simulateSelfOrder(tables.first().dinnerTableId, firstMenuItemId, employeeId, cashierName, activeLocationId)
                                }) { Text("+ Simulasi Order QR Meja") }
                            }
                        }
                    } else {
                        LazyColumn(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(orders, key = { it.order.selfOrderId }) { entry ->
                                val st = SelfOrderStatus.fromCode(entry.order.status)
                                OsposHairlineCard(modifier = Modifier.fillMaxWidth()) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text("${entry.order.tableName} • ${entry.order.customerName}", fontWeight = FontWeight.Bold)
                                            Text(st.label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.tertiary)
                                        }
                                        entry.items.forEach { it ->
                                            Text("• ${it.quantity.toInt()}x ${it.itemName} ${if (it.itemNote.isNotBlank()) "(${it.itemNote})" else ""}", style = MaterialTheme.typography.bodySmall)
                                        }
                                        Text("Subtotal: ${ReceiptFormatter.formatMoney(entry.order.subtotal, config.currencySymbol)}", fontWeight = FontWeight.SemiBold)
                                        if (st == SelfOrderStatus.PENDING_APPROVAL) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Button(onClick = { viewModel.approveOrder(entry.order.selfOrderId, employeeId, cashierName, activeLocationId) }, modifier = Modifier.weight(1f)) {
                                                    Text("Setujui → Dapur/KDS")
                                                }
                                                OutlinedButton(onClick = { viewModel.rejectOrder(entry.order.selfOrderId) }) { Text("Tolak") }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                1 -> {
                    val base = config.selfOrderCloudUrl.trim().trimEnd('/').ifBlank { "http://$lanIp:$port" }
                    LazyColumn(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        item {
                            val waiterUrl = "http://$lanIp:$port/waiter"
                            val waiterQr = remember(waiterUrl) { runCatching { QrMatrixEncoder.encode(waiterUrl) }.getOrNull() }
                            OsposHairlineCard(modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("QR Akses Waiter Handheld (Pelayan LAN)", fontWeight = FontWeight.Bold)
                                    Text(waiterUrl, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    waiterQr?.let { QrCodeCanvas(matrix = it, modifier = Modifier.size(160.dp)) }
                                }
                            }
                        }
                        items(tables, key = { it.dinnerTableId }) { tbl ->
                            val url = "$base/table/${tbl.dinnerTableId}"
                            val matrix = remember(url) { runCatching { QrMatrixEncoder.encode(url) }.getOrNull() }
                            OsposHairlineCard(modifier = Modifier.fillMaxWidth()) {
                                Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    matrix?.let { QrCodeCanvas(matrix = it, modifier = Modifier.size(110.dp)) }
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text("${tbl.name} (${tbl.areaName})", fontWeight = FontWeight.Bold)
                                        Text(url, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        if (firstMenuItemId > 0L) {
                                            OutlinedButton(onClick = {
                                                viewModel.simulateSelfOrder(tbl.dinnerTableId, firstMenuItemId, employeeId, cashierName, activeLocationId)
                                            }) { Text("Simulasi Pesan") }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                2 -> {
                    var cloudUrl by remember(config.selfOrderCloudUrl) { mutableStateOf(config.selfOrderCloudUrl) }
                    var autoApprove by remember(config.selfOrderAutoApprove) { mutableStateOf(config.selfOrderAutoApprove) }
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        OsposHairlineCard(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Embedded Local Wi-Fi HTTP Server", fontWeight = FontWeight.Bold)
                                Text("Status: ${if (running) "AKTIF di http://$lanIp:$port" else "NONAKTIF"}", color = if (running) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error)
                                Text("Endpoint aktif: /table/{id}, /cfd, /waiter", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Button(onClick = { viewModel.toggleServer(config.selfOrderPort) }, modifier = Modifier.fillMaxWidth()) {
                                    Text(if (running) "Matikan Server LAN" else "Nyalakan Server LAN (:$port)")
                                }
                            }
                        }
                        OutlinedTextField(value = cloudUrl, onValueChange = { cloudUrl = it }, label = { Text("Cloud / Bridge Base URL (Opsional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Auto-Approve Order QR ke Dapur/KDS")
                            Switch(checked = autoApprove, onCheckedChange = { autoApprove = it })
                        }
                        Button(
                            onClick = { onSaveConfig(config.copy(selfOrderCloudUrl = cloudUrl, selfOrderAutoApprove = autoApprove)) },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Simpan Pengaturan Self-Order") }
                    }
                }
            }
        }
    }
}

// ==================== 2. WAITING LIST SCREEN ====================

@Composable
fun WaitingListScreen(
    config: StoreConfig,
    viewModel: WaitingListViewModel,
    onBack: () -> Unit
) {
    val waitlist by viewModel.activeWaitlist.collectAsState()
    val tables by viewModel.tables.collectAsState()
    val message by viewModel.message.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current

    var showAddDialog by remember { mutableStateOf(false) }
    var seatingWaitlistId by remember { mutableStateOf<Pair<Long, Int>?>(null) }

    LaunchedEffect(message) { message?.let { snackbar.showSnackbar(it); viewModel.consumeMessage() } }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            OsposTopBar(
                title = "Antrean / Waiting List",
                onBack = onBack,
                actions = {
                    IconButton(onClick = { showAddDialog = true }) {
                        Icon(Icons.Default.Add, contentDescription = "Tambah Antrean")
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        if (waitlist.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                EmptyStateView(icon = Icons.Default.Add, message = "Belum ada tamu dalam antrean.")
                Spacer(Modifier.height(12.dp))
                Button(onClick = { showAddDialog = true }) { Text("+ Tambah Antrean Tamu") }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(waitlist, key = { it.waitlistId }) { entry ->
                    OsposHairlineCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${entry.queueCode} • ${entry.guestName}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text("${entry.partySize} org • ${entry.preferredArea}", style = MaterialTheme.typography.labelMedium)
                            }
                            if (entry.phoneNumber.isNotBlank()) Text("HP: ${entry.phoneNumber}", style = MaterialTheme.typography.bodySmall)
                            if (entry.note.isNotBlank()) Text("Catatan: ${entry.note}", style = MaterialTheme.typography.bodySmall)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = {
                                    viewModel.markCalled(entry.waitlistId)
                                    val msg = CulinaryAnalyticsCalculator.buildWaitlistCallMessage(config.companyName, entry.guestName, entry.queueCode)
                                    val url = WhatsAppReceiptHelper.buildWhatsAppUri(entry.phoneNumber, msg)
                                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                                }) { Text("Panggil WA") }
                                Button(onClick = { seatingWaitlistId = entry.waitlistId to entry.partySize }, modifier = Modifier.weight(1f)) {
                                    Text("Dudukkan ke Meja")
                                }
                                TextButton(onClick = { viewModel.cancelEntry(entry.waitlistId) }) { Text("Batal") }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var name by remember { mutableStateOf("") }
        var phone by remember { mutableStateOf("") }
        var party by remember { mutableStateOf("2") }
        var area by remember { mutableStateOf("Indoor") }
        var note by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Tambah Antrean Tamu") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text("Nama Tamu*") }, singleLine = true)
                    OutlinedTextField(phone, { phone = it }, label = { Text("Nomor WhatsApp (08...)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), singleLine = true)
                    OutlinedTextField(party, { party = it.filter(Char::isDigit) }, label = { Text("Jumlah Orang") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Indoor", "Outdoor", "VIP").forEach { a ->
                            FilterChip(selected = area == a, onClick = { area = a }, label = { Text(a) })
                        }
                    }
                    OutlinedTextField(note, { note = it }, label = { Text("Catatan (opsional)") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(enabled = name.isNotBlank(), onClick = {
                    viewModel.addGuest(name, phone, party.toIntOrNull() ?: 2, area, note)
                    showAddDialog = false
                }) { Text("Simpan") }
            },
            dismissButton = { TextButton(onClick = { showAddDialog = false }) { Text("Batal") } }
        )
    }

    seatingWaitlistId?.let { (wid, partySize) ->
        val freeTables = tables.filter { it.status == DinnerTableStatus.AVAILABLE.code }
        AlertDialog(
            onDismissRequest = { seatingWaitlistId = null },
            title = { Text("Pilih Meja Kosong ($partySize orang)") },
            text = {
                if (freeTables.isEmpty()) {
                    Text("Semua meja sedang terisi.")
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        freeTables.sortedByDescending { it.seats >= partySize }.forEach { tbl ->
                            OutlinedButton(
                                onClick = {
                                    viewModel.seatGuest(wid, tbl.dinnerTableId)
                                    seatingWaitlistId = null
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("${tbl.name} (${tbl.areaName} • ${tbl.seats} kursi)") }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { seatingWaitlistId = null }) { Text("Tutup") } }
        )
    }
}

// ==================== 3. CULINARY ANALYTICS & BOM SMART STOCK SCREEN ====================

@Composable
fun CulinaryAnalyticsScreen(
    activeLocationId: Long,
    config: StoreConfig,
    viewModel: CulinaryAnalyticsViewModel,
    onBack: () -> Unit
) {
    val menuEng by viewModel.menuEngineering.collectAsState()
    val portionMap by viewModel.portionMap.collectAsState()
    val lowIngredients by viewModel.lowIngredients.collectAsState()
    var tab by remember { mutableIntStateOf(0) }

    LaunchedEffect(activeLocationId) { viewModel.refresh(activeLocationId) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            OsposTopBar(
                title = "Analitik Kuliner & Stok BOM",
                onBack = onBack,
                actions = {
                    IconButton(onClick = { viewModel.refresh(activeLocationId) }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh")
                    }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            TabRow(selectedTabIndex = tab, containerColor = MaterialTheme.colorScheme.surface) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Menu Engineering") })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Sisa Porsi (${portionMap.size})") })
                Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text("Bahan Menipis (${lowIngredients.size})") })
            }
            when (tab) {
                0 -> LazyColumn(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(menuEng, key = { it.itemId }) { item ->
                        val color = when (item.quadrant) {
                            MenuEngineeringQuadrant.STAR -> MaterialTheme.colorScheme.tertiary
                            MenuEngineeringQuadrant.DOG -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.primary
                        }
                        OsposHairlineCard(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(item.itemName, fontWeight = FontWeight.Bold)
                                    Text(item.quadrant.label, color = color, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelMedium)
                                }
                                Text("Terjual: ${item.quantitySold.toInt()} • Margin/porsi: ${ReceiptFormatter.formatMoney(item.unitMargin, config.currencySymbol)} • Total Margin: ${ReceiptFormatter.formatMoney(item.totalContribution, config.currencySymbol)}", style = MaterialTheme.typography.bodySmall)
                                Text(item.quadrant.advice, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
                1 -> LazyColumn(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(menuEng.filter { portionMap.containsKey(it.itemId) }, key = { it.itemId }) { item ->
                        val rem = portionMap[item.itemId] ?: 0
                        OsposHairlineCard(modifier = Modifier.fillMaxWidth()) {
                            Row(modifier = Modifier.padding(14.dp).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column {
                                    Text(item.itemName, fontWeight = FontWeight.Bold)
                                    Text(item.category, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text(
                                    text = if (rem <= 0) "HABIS (0 porsi)" else "Sisa $rem porsi",
                                    fontWeight = FontWeight.Bold,
                                    color = if (rem <= 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary
                                )
                            }
                        }
                    }
                }
                2 -> LazyColumn(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(lowIngredients, key = { it.item.itemId }) { low ->
                        OsposHairlineCard(modifier = Modifier.fillMaxWidth()) {
                            Row(modifier = Modifier.padding(14.dp).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column {
                                    Text(low.item.name, fontWeight = FontWeight.Bold)
                                    Text("Min. Reorder: ${low.item.reorderLevel} ${low.item.unitOfMeasure}", style = MaterialTheme.typography.bodySmall)
                                }
                                Text("${low.currentStock} ${low.item.unitOfMeasure}", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }
}

// ==================== 4. RESERVATIONS & CUSTOMER-FACING DISPLAY (CFD) SCREEN ====================

@Composable
fun ReservationsAndCfdScreen(
    config: StoreConfig,
    viewModel: ReservationAndCfdViewModel,
    onCheckInToPos: (TableReservationEntity) -> Unit,
    onBack: () -> Unit
) {
    val reservations by viewModel.upcomingReservations.collectAsState()
    val tables by viewModel.tables.collectAsState()
    val cfdSnap by viewModel.cfdSnapshot.collectAsState()
    val running by viewModel.isServerRunning.collectAsState()
    val port by viewModel.serverPort.collectAsState()
    val message by viewModel.message.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    val df = remember { SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()) }

    var tab by remember { mutableIntStateOf(0) }
    var showAddDialog by remember { mutableStateOf(false) }

    LaunchedEffect(message) { message?.let { snackbar.showSnackbar(it); viewModel.consumeMessage() } }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            OsposTopBar(
                title = "Reservasi Meja & CFD",
                onBack = onBack,
                actions = {
                    if (tab == 0) {
                        IconButton(onClick = { showAddDialog = true }) { Icon(Icons.Default.Add, contentDescription = "Tambah Reservasi") }
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            TabRow(selectedTabIndex = tab, containerColor = MaterialTheme.colorScheme.surface) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Reservasi (${reservations.size})") })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Layar Pelanggan (CFD)") })
            }
            if (tab == 0) {
                if (reservations.isEmpty()) {
                    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                        EmptyStateView(icon = Icons.Default.Add, message = "Belum ada reservasi meja aktif.")
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = { showAddDialog = true }) { Text("+ Buat Reservasi Meja") }
                    }
                } else {
                    LazyColumn(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(reservations, key = { it.reservationId }) { res ->
                            OsposHairlineCard(modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("${res.tableName} • ${res.guestName}", fontWeight = FontWeight.Bold)
                                        Text(ReservationStatus.fromCode(res.status).label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.tertiary)
                                    }
                                    Text("${df.format(Date(res.reservationTime))} • ${res.partySize} orang", style = MaterialTheme.typography.bodySmall)
                                    if (res.depositAmount > 0.0) {
                                        Text("DP: ${ReceiptFormatter.formatMoney(res.depositAmount, config.currencySymbol)} (otomatis potong tagihan saat Check-In)", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(onClick = {
                                            val waMsg = ReservationCalculator.buildReservationWhatsAppMessage(
                                                config.companyName, res.guestName, res.tableName, df.format(Date(res.reservationTime)),
                                                res.partySize, res.depositAmount, config.currencySymbol
                                            )
                                            val uri = WhatsAppReceiptHelper.buildWhatsAppUri(res.phoneNumber, waMsg)
                                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(uri))) }
                                        }) { Text("WA") }
                                        if (res.status == ReservationStatus.CONFIRMED.code) {
                                            Button(onClick = { viewModel.checkIn(res.reservationId, onCheckInToPos) }, modifier = Modifier.weight(1f)) {
                                                Text("Check-In → Kasir")
                                            }
                                            TextButton(onClick = { viewModel.updateStatus(res.reservationId, ReservationStatus.NO_SHOW) }) { Text("No-Show") }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                val cfdUrl = "http://${viewModel.lanIp()}:$port/cfd"
                val qr = remember(cfdUrl) { runCatching { QrMatrixEncoder.encode(cfdUrl) }.getOrNull() }
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    OsposHairlineCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Customer-Facing Display (CFD) via Wi-Fi", fontWeight = FontWeight.Bold)
                            Text("Status Server LAN: ${if (running) "AKTIF" else "BELUM AKTIF (nyalakan di menu QR Self-Order)"}", style = MaterialTheme.typography.bodySmall)
                            Text(cfdUrl, fontWeight = FontWeight.SemiBold)
                            qr?.let { QrCodeCanvas(matrix = it, modifier = Modifier.size(180.dp)) }
                            Text("Scan QR atau buka URL di tablet/HP kedua menghadap pelanggan untuk menampilkan live keranjang & QRIS Dinamis.", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    OsposHairlineCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Pratinjau Live CFD", fontWeight = FontWeight.Bold)
                            Text("Total Aktif: ${ReceiptFormatter.formatMoney(cfdSnap.grandTotal, config.currencySymbol)}")
                            Text("Item di Keranjang: ${cfdSnap.items.size}")
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog && tables.isNotEmpty()) {
        var selectedTableId by remember { mutableStateOf(tables.first().dinnerTableId) }
        var guestName by remember { mutableStateOf("") }
        var phone by remember { mutableStateOf("") }
        var party by remember { mutableStateOf("4") }
        var hoursFromNow by remember { mutableStateOf("2") }
        var deposit by remember { mutableStateOf("100000") }
        var note by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Buat Reservasi Meja") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        tables.take(4).forEach { tbl ->
                            FilterChip(selected = selectedTableId == tbl.dinnerTableId, onClick = { selectedTableId = tbl.dinnerTableId }, label = { Text(tbl.name) })
                        }
                    }
                    OutlinedTextField(guestName, { guestName = it }, label = { Text("Nama Tamu*") }, singleLine = true)
                    OutlinedTextField(phone, { phone = it }, label = { Text("No. WhatsApp") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(party, { party = it.filter(Char::isDigit) }, label = { Text("Org") }, modifier = Modifier.weight(1f), singleLine = true)
                        OutlinedTextField(hoursFromNow, { hoursFromNow = it.filter(Char::isDigit) }, label = { Text("+Jam dr skrg") }, modifier = Modifier.weight(1f), singleLine = true)
                    }
                    OutlinedTextField(deposit, { deposit = it.filter(Char::isDigit) }, label = { Text("Nominal DP (${config.currencySymbol})") }, singleLine = true)
                    OutlinedTextField(note, { note = it }, label = { Text("Catatan") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(enabled = guestName.isNotBlank(), onClick = {
                    val hrs = (hoursFromNow.toLongOrNull() ?: 2L).coerceAtLeast(1L)
                    viewModel.createReservation(
                        tableId = selectedTableId,
                        guestName = guestName,
                        phone = phone,
                        partySize = party.toIntOrNull() ?: 4,
                        reservationTimeMillis = System.currentTimeMillis() + hrs * 3_600_000L,
                        depositAmount = deposit.toDoubleOrNull() ?: 0.0,
                        note = note
                    )
                    showAddDialog = false
                }) { Text("Simpan") }
            },
            dismissButton = { TextButton(onClick = { showAddDialog = false }) { Text("Batal") } }
        )
    }
}

// ==================== 5. PROMOS & VOUCHERS SCREEN ====================

@Composable
fun PromosScreen(
    config: StoreConfig,
    viewModel: EnterpriseOpsViewModel,
    onBack: () -> Unit
) {
    val promos by viewModel.promos.collectAsState()
    val message by viewModel.message.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    var showAdd by remember { mutableStateOf(false) }

    LaunchedEffect(message) { message?.let { snackbar.showSnackbar(it); viewModel.consumeMessage() } }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            OsposTopBar(
                title = "Promo, Voucher & Happy Hour",
                onBack = onBack,
                actions = { IconButton(onClick = { showAdd = true }) { Icon(Icons.Default.Add, contentDescription = "Tambah Promo") } }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        LazyColumn(modifier = Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(promos, key = { it.promoId }) { p ->
                OsposHairlineCard(modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.padding(14.dp).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(p.name, fontWeight = FontWeight.Bold)
                            Text(
                                PromoType.fromCode(p.promoType).label +
                                    if (p.voucherCode.isNotBlank()) " • Kode: ${p.voucherCode}" else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                if (p.discountPercent > 0) "Diskon ${p.discountPercent}%"
                                else if (p.discountAmount > 0) "Potongan ${ReceiptFormatter.formatMoney(p.discountAmount, config.currencySymbol)}"
                                else "Beli ${p.buyQty} Gratis ${p.freeQty}",
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                        Switch(checked = p.active == 1, onCheckedChange = { viewModel.togglePromoActive(p.promoId, it) })
                        IconButton(onClick = { viewModel.deletePromo(p.promoId) }) { Icon(Icons.Default.Delete, contentDescription = "Hapus") }
                    }
                }
            }
        }
    }

    if (showAdd) {
        var name by remember { mutableStateOf("") }
        var type by remember { mutableStateOf(PromoType.HAPPY_HOUR) }
        var code by remember { mutableStateOf("") }
        var pct by remember { mutableStateOf("10") }
        var amt by remember { mutableStateOf("0") }
        var minSpend by remember { mutableStateOf("0") }
        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text("Buat Promo / Voucher Baru") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text("Nama Promo*") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        PromoType.entries.take(2).forEach { t -> FilterChip(selected = type == t, onClick = { type = t }, label = { Text(t.code) }) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        PromoType.entries.drop(2).forEach { t -> FilterChip(selected = type == t, onClick = { type = t }, label = { Text(t.code) }) }
                    }
                    if (type == PromoType.VOUCHER_CODE) {
                        OutlinedTextField(code, { code = it.uppercase() }, label = { Text("Kode Voucher (mis. NGOPI20)") }, singleLine = true)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(pct, { pct = it }, label = { Text("Diskon %") }, modifier = Modifier.weight(1f), singleLine = true)
                        OutlinedTextField(amt, { amt = it }, label = { Text("Potongan Rp") }, modifier = Modifier.weight(1f), singleLine = true)
                    }
                    OutlinedTextField(minSpend, { minSpend = it }, label = { Text("Min. Belanja (${config.currencySymbol})") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(enabled = name.isNotBlank(), onClick = {
                    viewModel.savePromo(
                        PromoRuleEntity(
                            name = name.trim(),
                            promoType = type.code,
                            voucherCode = code.trim(),
                            discountPercent = pct.toDoubleOrNull() ?: 0.0,
                            discountAmount = amt.toDoubleOrNull() ?: 0.0,
                            minSpend = minSpend.toDoubleOrNull() ?: 0.0,
                            active = 1
                        )
                    )
                    showAdd = false
                }) { Text("Simpan") }
            },
            dismissButton = { TextButton(onClick = { showAdd = false }) { Text("Batal") } }
        )
    }
}

// ==================== 6. STAFF SHIFTS & TIPS DISTRIBUTION SCREEN ====================

@Composable
fun StaffShiftsScreen(
    employeeId: Long,
    employeeName: String,
    config: StoreConfig,
    viewModel: EnterpriseOpsViewModel,
    onBack: () -> Unit
) {
    val activeShifts by viewModel.activeShifts.collectAsState()
    val recentShifts by viewModel.recentShifts.collectAsState()
    val message by viewModel.message.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    val df = remember { SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()) }
    var tipsPoolText by remember { mutableStateOf("") }

    LaunchedEffect(message) { message?.let { snackbar.showSnackbar(it); viewModel.consumeMessage() } }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { OsposTopBar(title = "Absensi Shift & Pembagian Tips", onBack = onBack) },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        LazyColumn(modifier = Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                val myActive = activeShifts.firstOrNull { it.employeeId == employeeId }
                OsposHairlineCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Absensi: $employeeName", fontWeight = FontWeight.Bold)
                        if (myActive == null) {
                            Button(onClick = { viewModel.clockIn(employeeId, employeeName) }, modifier = Modifier.fillMaxWidth()) {
                                Text("Clock-In Mulai Shift")
                            }
                        } else {
                            Text("Sedang bekerja sejak ${df.format(Date(myActive.clockIn))}", color = MaterialTheme.colorScheme.tertiary)
                            OutlinedButton(onClick = { viewModel.clockOut(myActive.shiftId) }, modifier = Modifier.fillMaxWidth()) {
                                Text("Clock-Out Selesai Shift")
                            }
                        }
                    }
                }
            }
            item {
                OsposHairlineCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Pembagian Pool Tips / Service Charge Hari Ini", fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = tipsPoolText,
                                onValueChange = { tipsPoolText = it.filter(Char::isDigit) },
                                label = { Text("Total Pool (${config.currencySymbol})") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                enabled = (tipsPoolText.toDoubleOrNull() ?: 0.0) > 0.0,
                                onClick = {
                                    viewModel.distributeTips(tipsPoolText.toDoubleOrNull() ?: 0.0)
                                    tipsPoolText = ""
                                }
                            ) { Text("Bagi") }
                        }
                    }
                }
            }
            item {
                HorizontalDivider()
                Text("RIWAYAT SHIFT STAF", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items(recentShifts, key = { it.shiftId }) { s ->
                OsposHairlineCard(modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.padding(12.dp).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text(s.employeeName, fontWeight = FontWeight.Bold)
                            Text("Masuk: ${df.format(Date(s.clockIn))} • Durasi: ${s.durationMinutes} mnt", style = MaterialTheme.typography.bodySmall)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(s.status, style = MaterialTheme.typography.labelSmall)
                            if (s.tipsShare > 0.0) {
                                Text("Tips: ${ReceiptFormatter.formatMoney(s.tipsShare, config.currencySymbol)}", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.tertiary)
                            }
                        }
                    }
                }
            }
        }
    }
}
