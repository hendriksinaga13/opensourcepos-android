package org.opensourcepos.android.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Kitchen
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.RestaurantMenu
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
import org.opensourcepos.android.domain.calculator.CulinaryPricingCalculator
import org.opensourcepos.android.domain.calculator.ReceiptFormatter
import org.opensourcepos.android.domain.calculator.RecipeIngredientCost
import org.opensourcepos.android.domain.model.KdsStatus
import org.opensourcepos.android.domain.model.KitchenStation
import org.opensourcepos.android.domain.model.OrderType
import org.opensourcepos.android.ui.components.EmptyStateView
import org.opensourcepos.android.ui.components.OsposTopBar
import org.opensourcepos.android.ui.components.formatDateTime
import org.opensourcepos.android.ui.viewmodel.CatalogViewModel
import org.opensourcepos.android.ui.viewmodel.CulinaryMenuViewModel
import org.opensourcepos.android.ui.viewmodel.KdsViewModel

// ==================== 1. KITCHEN DISPLAY SYSTEM (KDS) SCREEN ====================

@Composable
fun KdsScreen(
    kdsViewModel: KdsViewModel,
    onBack: () -> Unit
) {
    val tickets by kdsViewModel.activeTickets.collectAsState()
    val message by kdsViewModel.message.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    var stationFilter by remember { mutableStateOf("ALL") }

    LaunchedEffect(message) {
        message?.let { snackbar.showSnackbar(it); kdsViewModel.consumeMessage() }
    }

    val filtered = remember(tickets, stationFilter) {
        if (stationFilter == "ALL") tickets
        else tickets.filter { it.ticket.station.equals(stationFilter, ignoreCase = true) }
    }

    Scaffold(
        topBar = { OsposTopBar(title = "Layar Dapur & Bar (KDS)", onBack = onBack) },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = stationFilter == "ALL", onClick = { stationFilter = "ALL" }, label = { Text("Semua (${tickets.size})") })
                FilterChip(
                    selected = stationFilter == KitchenStation.KITCHEN.code,
                    onClick = { stationFilter = KitchenStation.KITCHEN.code },
                    label = { Text("Dapur") }
                )
                FilterChip(
                    selected = stationFilter == KitchenStation.BAR.code,
                    onClick = { stationFilter = KitchenStation.BAR.code },
                    label = { Text("Bar / Minuman") }
                )
            }

            if (filtered.isEmpty()) {
                EmptyStateView(
                    icon = Icons.Default.Kitchen,
                    message = "Tidak ada antrean pesanan aktif di dapur/bar."
                )
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                    items(filtered, key = { it.ticket.kotId }) { entry ->
                        val t = entry.ticket
                        val status = KdsStatus.fromCode(t.kdsStatus)
                        val containerColor = when (status) {
                            KdsStatus.QUEUED -> MaterialTheme.colorScheme.secondaryContainer
                            KdsStatus.PREPARING -> MaterialTheme.colorScheme.primaryContainer
                            KdsStatus.READY -> MaterialTheme.colorScheme.tertiaryContainer
                            KdsStatus.SERVED -> MaterialTheme.colorScheme.surfaceVariant
                        }
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = containerColor)
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(
                                        "KOT #${t.kotId} • ${KitchenStation.fromCode(t.station).label}",
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(status.label, fontWeight = FontWeight.Bold)
                                }
                                Text(
                                    "${OrderType.fromCode(t.orderType).label}" +
                                        (t.dinnerTableName?.let { " • $it" } ?: "") +
                                        " • ${formatDateTime(t.printedAt)}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                HorizontalDivider()
                                entry.items.forEach { item ->
                                    Column {
                                        Text(
                                            "${item.quantityPrinted.toInt()}x ${item.itemName}",
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        if (item.modifiersSummary.isNotBlank()) {
                                            Text("   + ${item.modifiersSummary}", style = MaterialTheme.typography.bodySmall)
                                        }
                                        if (item.itemNote.isNotBlank()) {
                                            Text(
                                                "   * ${item.itemNote}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.error
                                            )
                                        }
                                    }
                                }
                                if (t.note.isNotBlank()) {
                                    Text("Catatan Order: ${t.note}", style = MaterialTheme.typography.bodySmall)
                                }
                                Button(
                                    onClick = { kdsViewModel.advanceTicketStatus(t.kotId, status) },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    val actionLabel = when (status) {
                                        KdsStatus.QUEUED -> "Mulai Masak"
                                        KdsStatus.PREPARING -> "Tandai Siap Saji"
                                        KdsStatus.READY -> "Selesai Disajikan"
                                        KdsStatus.SERVED -> "Selesai"
                                    }
                                    Text(actionLabel)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ==================== 2. MODIFIERS & TOPPINGS SCREEN ====================

@Composable
fun ModifiersScreen(
    config: StoreConfig,
    catalogViewModel: CatalogViewModel,
    culinaryViewModel: CulinaryMenuViewModel,
    onBack: () -> Unit
) {
    val groups by culinaryViewModel.modifierGroups.collectAsState()
    val items by catalogViewModel.itemsWithStock.collectAsState()
    val links by culinaryViewModel.itemModifierLinks.collectAsState()
    val message by culinaryViewModel.message.collectAsState()
    val snackbar = remember { SnackbarHostState() }

    var showAddGroup by remember { mutableStateOf(false) }
    var addingOptionForGroupId by remember { mutableStateOf<Long?>(null) }
    var linkingItemId by remember { mutableStateOf<Long?>(null) }

    LaunchedEffect(message) {
        message?.let { snackbar.showSnackbar(it); culinaryViewModel.consumeMessage() }
    }

    Scaffold(
        topBar = { OsposTopBar(title = "Modifier & Topping Menu", onBack = onBack) },
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            FloatingActionButton(onClick = { showAddGroup = true }) {
                Icon(Icons.Default.Add, contentDescription = "Tambah Grup Modifier")
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Text("Tautkan Modifier ke Menu:", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(items.filter { it.item.itemKind == 0 }.take(25), key = { it.item.itemId }) { iws ->
                        val count = links.count { it.itemId == iws.item.itemId }
                        FilterChip(
                            selected = count > 0,
                            onClick = { linkingItemId = iws.item.itemId },
                            label = { Text("${iws.item.name} ($count)") }
                        )
                    }
                }
                HorizontalDivider(modifier = Modifier.padding(top = 8.dp))
            }

            if (groups.isEmpty()) {
                item {
                    EmptyStateView(icon = Icons.Default.RestaurantMenu, message = "Belum ada grup modifier.")
                }
            } else {
                items(groups, key = { it.group.groupId }) { entry ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(entry.group.name, fontWeight = FontWeight.Bold)
                                    Text(
                                        "${if (entry.group.selectionType == "MULTIPLE") "Pilih Banyak" else "Pilih Satu"} • ${if (entry.group.required == 1) "Wajib" else "Opsional"}",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                                Row {
                                    TextButton(onClick = { addingOptionForGroupId = entry.group.groupId }) { Text("+ Opsi") }
                                    IconButton(onClick = { culinaryViewModel.deleteModifierGroup(entry.group.groupId) }) {
                                        Icon(Icons.Default.Delete, contentDescription = "Hapus Grup")
                                    }
                                }
                            }
                            entry.options.forEach { opt ->
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "• ${opt.name}" +
                                            if (opt.priceDelta > 0) " (+${ReceiptFormatter.formatMoney(opt.priceDelta, config.currencySymbol)})" else "",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    IconButton(onClick = { culinaryViewModel.deleteModifierOption(opt.optionId) }) {
                                        Icon(Icons.Default.Delete, contentDescription = "Hapus Opsi")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddGroup) {
        var name by remember { mutableStateOf("") }
        var isMultiple by remember { mutableStateOf(false) }
        var required by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showAddGroup = false },
            title = { Text("Grup Modifier Baru") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nama Grup (mis. Level Gula)") }, singleLine = true)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Bisa Pilih Banyak (Topping)")
                        Switch(checked = isMultiple, onCheckedChange = { isMultiple = it })
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Wajib Dipilih")
                        Switch(checked = required, onCheckedChange = { required = it })
                    }
                }
            },
            confirmButton = {
                Button(enabled = name.isNotBlank(), onClick = {
                    culinaryViewModel.createModifierGroup(name, if (isMultiple) "MULTIPLE" else "SINGLE", required)
                    showAddGroup = false
                }) { Text("Simpan") }
            },
            dismissButton = { TextButton(onClick = { showAddGroup = false }) { Text("Batal") } }
        )
    }

    addingOptionForGroupId?.let { gid ->
        var optName by remember { mutableStateOf("") }
        var priceDelta by remember { mutableStateOf("0") }
        AlertDialog(
            onDismissRequest = { addingOptionForGroupId = null },
            title = { Text("Tambah Opsi Modifier") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = optName, onValueChange = { optName = it }, label = { Text("Nama Opsi*") }, singleLine = true)
                    OutlinedTextField(
                        value = priceDelta,
                        onValueChange = { priceDelta = it },
                        label = { Text("Tambahan Harga (${config.currencySymbol})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(enabled = optName.isNotBlank(), onClick = {
                    culinaryViewModel.addModifierOption(gid, optName, priceDelta.toDoubleOrNull() ?: 0.0)
                    addingOptionForGroupId = null
                }) { Text("Tambah") }
            },
            dismissButton = { TextButton(onClick = { addingOptionForGroupId = null }) { Text("Batal") } }
        )
    }

    linkingItemId?.let { itemId ->
        val itemName = items.firstOrNull { it.item.itemId == itemId }?.item?.name ?: "Menu"
        val currentIds = links.filter { it.itemId == itemId }.map { it.groupId }.toSet()
        var selectedIds by remember(itemId) { mutableStateOf(currentIds) }

        AlertDialog(
            onDismissRequest = { linkingItemId = null },
            title = { Text("Modifier untuk: $itemName") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    groups.forEach { g ->
                        val checked = g.group.groupId in selectedIds
                        FilterChip(
                            selected = checked,
                            onClick = {
                                selectedIds = if (checked) selectedIds - g.group.groupId else selectedIds + g.group.groupId
                            },
                            label = { Text(g.group.name) }
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    culinaryViewModel.linkModifiersToItem(itemId, selectedIds.toList())
                    linkingItemId = null
                }) { Text("Simpan") }
            },
            dismissButton = { TextButton(onClick = { linkingItemId = null }) { Text("Batal") } }
        )
    }
}

// ==================== 3. RECIPES / BOM SCREEN ====================

@Composable
fun RecipesScreen(
    config: StoreConfig,
    catalogViewModel: CatalogViewModel,
    culinaryViewModel: CulinaryMenuViewModel,
    onBack: () -> Unit
) {
    val allItems by catalogViewModel.itemsWithStock.collectAsState()
    val message by culinaryViewModel.message.collectAsState()
    val snackbar = remember { SnackbarHostState() }

    val menuItems = remember(allItems) { allItems.filter { it.item.itemKind == 0 } }
    var selectedMenuId by remember(menuItems) { mutableStateOf(menuItems.firstOrNull()?.item?.itemId) }
    var selectedIngredientId by remember(allItems) { mutableStateOf(allItems.lastOrNull()?.item?.itemId) }
    var qtyText by remember { mutableStateOf("0.1") }
    var unitNote by remember { mutableStateOf("porsi/takaran") }

    LaunchedEffect(message) {
        message?.let { snackbar.showSnackbar(it); culinaryViewModel.consumeMessage() }
    }

    Scaffold(
        topBar = { OsposTopBar(title = "Resep & Bahan Baku (BOM)", onBack = onBack) },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Pilih Menu Jual:", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(menuItems, key = { it.item.itemId }) { m ->
                    FilterChip(
                        selected = selectedMenuId == m.item.itemId,
                        onClick = { selectedMenuId = m.item.itemId },
                        label = { Text(m.item.name) }
                    )
                }
            }

            val activeMenuId = selectedMenuId
            if (activeMenuId == null) {
                EmptyStateView(icon = Icons.Default.MenuBook, message = "Tambahkan produk terlebih dahulu di Master Produk.")
            } else {
                val recipeRows by culinaryViewModel.observeRecipeForMenu(activeMenuId).collectAsState(initial = emptyList())
                val foodCost = remember(recipeRows) {
                    CulinaryPricingCalculator.calculateRecipeFoodCost(
                        recipeRows.map { RecipeIngredientCost(it.ingredientCostPrice, it.quantityRequired) }
                    )
                }

                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "Estimasi Food Cost (HPP): ${ReceiptFormatter.formatMoney(foodCost, config.currencySymbol)}",
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        OutlinedButton(
                            enabled = recipeRows.isNotEmpty(),
                            onClick = { culinaryViewModel.applyFoodCostToMenu(activeMenuId) },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Terapkan HPP ke Menu Ini") }

                        HorizontalDivider()
                        Text("Tambah Bahan Baku ke Resep:", style = MaterialTheme.typography.labelMedium)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(allItems.filter { it.item.itemId != activeMenuId }, key = { it.item.itemId }) { ing ->
                                FilterChip(
                                    selected = selectedIngredientId == ing.item.itemId,
                                    onClick = { selectedIngredientId = ing.item.itemId },
                                    label = { Text("${ing.item.name} (${ing.item.unitOfMeasure})") }
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = qtyText,
                                onValueChange = { qtyText = it },
                                label = { Text("Takaran") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = unitNote,
                                onValueChange = { unitNote = it },
                                label = { Text("Catatan Satuan") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Button(
                            enabled = selectedIngredientId != null && selectedIngredientId != activeMenuId,
                            onClick = {
                                culinaryViewModel.addRecipeIngredient(
                                    menuItemId = activeMenuId,
                                    ingredientItemId = selectedIngredientId!!,
                                    quantity = qtyText.toDoubleOrNull() ?: 0.0,
                                    unitNote = unitNote
                                )
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Simpan Bahan ke Resep") }
                    }
                }

                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                    items(recipeRows, key = { it.ingredientItemId }) { row ->
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(row.ingredientName, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "Takaran: ${row.quantityRequired} ${row.ingredientUnit} • Biaya: ${ReceiptFormatter.formatMoney(row.ingredientCostPrice * row.quantityRequired, config.currencySymbol)}",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                                IconButton(onClick = {
                                    culinaryViewModel.removeRecipeIngredient(activeMenuId, row.ingredientItemId)
                                }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Hapus Bahan")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
