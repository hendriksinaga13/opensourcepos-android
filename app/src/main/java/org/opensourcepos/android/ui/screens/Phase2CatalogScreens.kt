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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Inventory
import androidx.compose.material.icons.filled.Percent
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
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
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import org.opensourcepos.android.data.local.dao.ItemWithStock
import org.opensourcepos.android.data.local.entity.ItemKitEntity
import org.opensourcepos.android.data.repository.KitComponentInput
import org.opensourcepos.android.data.repository.StoreConfig
import org.opensourcepos.android.domain.calculator.ReceiptFormatter
import org.opensourcepos.android.domain.model.AttributeType
import org.opensourcepos.android.domain.model.KitPriceOption
import org.opensourcepos.android.domain.model.TaxRoundingCode
import org.opensourcepos.android.ui.components.EmptyStateView
import org.opensourcepos.android.ui.components.OsposTopBar
import org.opensourcepos.android.ui.viewmodel.CatalogViewModel
import org.opensourcepos.android.ui.viewmodel.Phase2CatalogViewModel

// ==================== 1. ITEM KITS SCREEN ====================

@Composable
fun ItemKitsScreen(
    config: StoreConfig,
    catalogViewModel: CatalogViewModel,
    phase2ViewModel: Phase2CatalogViewModel,
    onBack: () -> Unit
) {
    val kits by phase2ViewModel.itemKits.collectAsState()
    val allKitItems by phase2ViewModel.allKitItems.collectAsState()
    val items by catalogViewModel.itemsWithStock.collectAsState()
    val message by phase2ViewModel.message.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    var showCreateDialog by remember { mutableStateOf(false) }

    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(it)
            phase2ViewModel.consumeMessage()
        }
    }

    Scaffold(
        topBar = { OsposTopBar(title = "Paket Produk (Item Kits)", onBack = onBack) },
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            FloatingActionButton(onClick = { showCreateDialog = true }) {
                Icon(Icons.Default.Add, contentDescription = "Tambah Paket")
            }
        }
    ) { padding ->
        if (kits.isEmpty()) {
            EmptyStateView(
                icon = Icons.Default.Inventory,
                message = "Belum ada paket produk. Tekan + untuk membuat paket bundling.",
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
                items(kits, key = { it.itemKitId }) { kit ->
                    val compCount = allKitItems.count { it.itemKitId == kit.itemKitId }
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(kit.name, fontWeight = FontWeight.SemiBold)
                                if (!kit.itemKitNumber.isNullOrBlank()) {
                                    Text("Kode: ${kit.itemKitNumber}", style = MaterialTheme.typography.labelSmall)
                                }
                                Text(
                                    "${KitPriceOption.fromCode(kit.priceOption).label} • $compCount komponen",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    "Harga Paket: ${ReceiptFormatter.formatMoney(kit.unitPrice, config.currencySymbol)}" +
                                        if (kit.kitDiscount > 0) " • Diskon ${kit.kitDiscount}%" else "",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            IconButton(onClick = { phase2ViewModel.deleteKit(kit.itemKitId) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Hapus Paket")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        ItemKitEditorDialog(
            availableItems = items,
            onDismiss = { showCreateDialog = false },
            onSave = { kit, components ->
                phase2ViewModel.saveKit(kit, components)
                showCreateDialog = false
            }
        )
    }
}

@Composable
private fun ItemKitEditorDialog(
    availableItems: List<ItemWithStock>,
    onDismiss: () -> Unit,
    onSave: (ItemKitEntity, List<KitComponentInput>) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var number by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var unitPrice by remember { mutableStateOf("0") }
    var kitDiscount by remember { mutableStateOf("0") }
    var priceOption by remember { mutableStateOf(KitPriceOption.KIT_ONLY) }
    val selectedQty = remember { mutableStateMapOf<Long, Double>() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Buat Paket Produk") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nama Paket*") }, singleLine = true)
                OutlinedTextField(value = number, onValueChange = { number = it }, label = { Text("Kode / Barcode Paket") }, singleLine = true)
                OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Deskripsi") }, singleLine = true)
                Text("Mode Harga:", style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(KitPriceOption.entries) { opt ->
                        FilterChip(
                            selected = priceOption == opt,
                            onClick = { priceOption = opt },
                            label = { Text(opt.label) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = unitPrice,
                        onValueChange = { unitPrice = it },
                        label = { Text("Harga Paket") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = kitDiscount,
                        onValueChange = { kitDiscount = it },
                        label = { Text("Diskon %") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                }
                HorizontalDivider()
                Text("Pilih Produk Komponen:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                availableItems.forEach { iws ->
                    val current = selectedQty[iws.item.itemId] ?: 0.0
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(iws.item.name, style = MaterialTheme.typography.bodyMedium)
                            Text("Qty: ${current.toInt()}", style = MaterialTheme.typography.labelSmall)
                        }
                        Row {
                            TextButton(onClick = {
                                if (current > 1.0) selectedQty[iws.item.itemId] = current - 1.0
                                else selectedQty.remove(iws.item.itemId)
                            }) { Text("-") }
                            TextButton(onClick = {
                                selectedQty[iws.item.itemId] = current + 1.0
                            }) { Text("+") }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank() && selectedQty.isNotEmpty(),
                onClick = {
                    val kit = ItemKitEntity(
                        name = name.trim(),
                        itemKitNumber = number.trim().ifBlank { null },
                        description = description.trim(),
                        priceOption = priceOption.code,
                        unitPrice = unitPrice.toDoubleOrNull() ?: 0.0,
                        kitDiscount = kitDiscount.toDoubleOrNull() ?: 0.0
                    )
                    val comps = selectedQty.map { (itemId, qty) -> KitComponentInput(itemId, qty) }
                    onSave(kit, comps)
                }
            ) { Text("Simpan") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } }
    )
}

// ==================== 2. DYNAMIC ATTRIBUTES SCREEN ====================

@Composable
fun AttributesScreen(
    phase2ViewModel: Phase2CatalogViewModel,
    onBack: () -> Unit
) {
    val definitions by phase2ViewModel.attributeDefinitions.collectAsState()
    val allValues by phase2ViewModel.attributeValues.collectAsState()
    val message by phase2ViewModel.message.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    var showCreateDialog by remember { mutableStateOf(false) }

    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(it)
            phase2ViewModel.consumeMessage()
        }
    }

    Scaffold(
        topBar = { OsposTopBar(title = "Atribut Dinamis Produk", onBack = onBack) },
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            FloatingActionButton(onClick = { showCreateDialog = true }) {
                Icon(Icons.Default.Add, contentDescription = "Tambah Atribut")
            }
        }
    ) { padding ->
        if (definitions.isEmpty()) {
            EmptyStateView(
                icon = Icons.Default.Tune,
                message = "Belum ada definisi atribut (mis. Ukuran, Warna, Expired Date).",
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
                items(definitions, key = { it.definitionId }) { def ->
                    val values = allValues.filter { it.definitionId == def.definitionId }.map { it.attributeValue }
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(def.definitionName, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "Tipe: ${AttributeType.fromCode(def.definitionType).label}" +
                                        if (def.definitionUnit.isNotBlank()) " (${def.definitionUnit})" else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (values.isNotEmpty()) {
                                    Text(
                                        "Nilai: ${values.joinToString(", ")}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            IconButton(onClick = { phase2ViewModel.deleteAttributeDefinition(def.definitionId) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Hapus Atribut")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        var name by remember { mutableStateOf("") }
        var type by remember { mutableStateOf(AttributeType.DROPDOWN) }
        var unit by remember { mutableStateOf("") }
        var optionsCsv by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("Tambah Definisi Atribut") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nama Atribut*") }, singleLine = true)
                    Text("Tipe Input:", style = MaterialTheme.typography.labelMedium)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(AttributeType.entries) { t ->
                            FilterChip(selected = type == t, onClick = { type = t }, label = { Text(t.label) })
                        }
                    }
                    OutlinedTextField(value = unit, onValueChange = { unit = it }, label = { Text("Satuan (opsional, mis. ml/kg)") }, singleLine = true)
                    if (type == AttributeType.DROPDOWN) {
                        OutlinedTextField(
                            value = optionsCsv,
                            onValueChange = { optionsCsv = it },
                            label = { Text("Opsi Dropdown (pisahkan koma)") },
                            placeholder = { Text("S, M, L, XL") }
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = name.isNotBlank(),
                    onClick = {
                        phase2ViewModel.saveAttributeDefinition(name, type.code, unit, optionsCsv)
                        showCreateDialog = false
                    }
                ) { Text("Simpan") }
            },
            dismissButton = { TextButton(onClick = { showCreateDialog = false }) { Text("Batal") } }
        )
    }
}

// ==================== 3. MULTI-TIER TAX CONFIG SCREEN ====================

@Composable
fun TaxConfigScreen(
    phase2ViewModel: Phase2CatalogViewModel,
    onBack: () -> Unit
) {
    val categories by phase2ViewModel.taxCategories.collectAsState()
    val jurisdictions by phase2ViewModel.taxJurisdictions.collectAsState()
    val taxCodes by phase2ViewModel.taxCodes.collectAsState()
    val taxRates by phase2ViewModel.taxRates.collectAsState()
    val message by phase2ViewModel.message.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    var selectedTab by remember { mutableIntStateOf(0) }

    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(it)
            phase2ViewModel.consumeMessage()
        }
    }

    val tabs = listOf("Tarif", "Kode Pajak", "Yurisdiksi", "Kategori")

    Scaffold(
        topBar = { OsposTopBar(title = "Pajak Multi-Tier / VAT / GST", onBack = onBack) },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            TabRow(selectedTabIndex = selectedTab) {
                tabs.forEachIndexed { idx, title ->
                    Tab(selected = selectedTab == idx, onClick = { selectedTab = idx }, text = { Text(title) })
                }
            }

            when (selectedTab) {
                0 -> TaxRatesTab(
                    taxRates = taxRates,
                    taxCodes = taxCodes,
                    categories = categories,
                    jurisdictions = jurisdictions,
                    onAdd = phase2ViewModel::addTaxRate,
                    onDelete = phase2ViewModel::deleteTaxRate
                )
                1 -> TaxCodesTab(
                    taxCodes = taxCodes,
                    onAdd = phase2ViewModel::addTaxCode,
                    onDelete = phase2ViewModel::deleteTaxCode
                )
                2 -> TaxJurisdictionsTab(
                    jurisdictions = jurisdictions,
                    onAdd = phase2ViewModel::addTaxJurisdiction,
                    onDelete = phase2ViewModel::deleteTaxJurisdiction
                )
                3 -> TaxCategoriesTab(
                    categories = categories,
                    onAdd = phase2ViewModel::addTaxCategory,
                    onDelete = phase2ViewModel::deleteTaxCategory
                )
            }
        }
    }
}

@Composable
private fun TaxRatesTab(
    taxRates: List<org.opensourcepos.android.data.local.entity.TaxRateEntity>,
    taxCodes: List<org.opensourcepos.android.data.local.entity.TaxCodeEntity>,
    categories: List<org.opensourcepos.android.data.local.entity.TaxCategoryEntity>,
    jurisdictions: List<org.opensourcepos.android.data.local.entity.TaxJurisdictionEntity>,
    onAdd: (Long, Long, Long, Double, TaxRoundingCode) -> Unit,
    onDelete: (Long) -> Unit
) {
    var selectedCodeId by remember(taxCodes) { mutableStateOf(taxCodes.firstOrNull()?.taxCodeId) }
    var selectedCatId by remember(categories) { mutableStateOf(categories.firstOrNull()?.taxCategoryId) }
    var selectedJurId by remember(jurisdictions) { mutableStateOf(jurisdictions.firstOrNull()?.jurisdictionId) }
    var rateText by remember { mutableStateOf("11") }
    var rounding by remember { mutableStateOf(TaxRoundingCode.HALF_UP) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Tambah Tarif Pajak Multi-Tier", fontWeight = FontWeight.SemiBold)
                    Text("Kode Pajak:", style = MaterialTheme.typography.labelSmall)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(taxCodes) { code ->
                            FilterChip(
                                selected = selectedCodeId == code.taxCodeId,
                                onClick = { selectedCodeId = code.taxCodeId },
                                label = { Text(code.taxCode) }
                            )
                        }
                    }
                    Text("Kategori Pajak:", style = MaterialTheme.typography.labelSmall)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(categories) { cat ->
                            FilterChip(
                                selected = selectedCatId == cat.taxCategoryId,
                                onClick = { selectedCatId = cat.taxCategoryId },
                                label = { Text(cat.taxCategory) }
                            )
                        }
                    }
                    Text("Yurisdiksi:", style = MaterialTheme.typography.labelSmall)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(jurisdictions) { jur ->
                            FilterChip(
                                selected = selectedJurId == jur.jurisdictionId,
                                onClick = { selectedJurId = jur.jurisdictionId },
                                label = { Text("${jur.taxGroup} (${jur.jurisdictionName})") }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = rateText,
                        onValueChange = { rateText = it },
                        label = { Text("Tarif (%)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        enabled = selectedCodeId != null && selectedCatId != null && selectedJurId != null,
                        onClick = {
                            onAdd(
                                selectedCodeId!!,
                                selectedCatId!!,
                                selectedJurId!!,
                                rateText.toDoubleOrNull() ?: 0.0,
                                rounding
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Simpan Tarif") }
                }
            }
        }
        items(taxRates, key = { it.taxRateId }) { rate ->
            val codeName = taxCodes.firstOrNull { it.taxCodeId == rate.rateTaxCodeId }?.taxCode ?: "#${rate.rateTaxCodeId}"
            val catName = categories.firstOrNull { it.taxCategoryId == rate.rateTaxCategoryId }?.taxCategory ?: "#${rate.rateTaxCategoryId}"
            val jur = jurisdictions.firstOrNull { it.jurisdictionId == rate.rateJurisdictionId }
            Card(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("$codeName • $catName", fontWeight = FontWeight.SemiBold)
                        Text(
                            "${jur?.taxGroup ?: "Pajak"} (${jur?.jurisdictionName ?: "-"}): ${rate.taxRate}%" +
                                if ((jur?.cascadeSequence ?: 0) > 0) " [Cascade #${jur?.cascadeSequence}]" else "",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    IconButton(onClick = { onDelete(rate.taxRateId) }) {
                        Icon(Icons.Default.Delete, contentDescription = "Hapus")
                    }
                }
            }
        }
    }
}

@Composable
private fun TaxCodesTab(
    taxCodes: List<org.opensourcepos.android.data.local.entity.TaxCodeEntity>,
    onAdd: (String, String, String, String) -> Unit,
    onDelete: (Long) -> Unit
) {
    var code by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var city by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Tambah Kode Pajak", fontWeight = FontWeight.SemiBold)
                    OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text("Kode (mis. ID-PB1)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nama Kode Pajak") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = city, onValueChange = { city = it }, label = { Text("Kota / Wilayah") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Button(
                        enabled = code.isNotBlank() && name.isNotBlank(),
                        onClick = {
                            onAdd(code, name, city, "")
                            code = ""; name = ""; city = ""
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Tambah Kode Pajak") }
                }
            }
        }
        items(taxCodes, key = { it.taxCodeId }) { item ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("${item.taxCode} — ${item.taxCodeName}", fontWeight = FontWeight.SemiBold)
                        if (item.city.isNotBlank()) Text(item.city, style = MaterialTheme.typography.bodySmall)
                    }
                    IconButton(onClick = { onDelete(item.taxCodeId) }) {
                        Icon(Icons.Default.Delete, contentDescription = "Hapus")
                    }
                }
            }
        }
    }
}

@Composable
private fun TaxJurisdictionsTab(
    jurisdictions: List<org.opensourcepos.android.data.local.entity.TaxJurisdictionEntity>,
    onAdd: (String, String, String, Int, Int) -> Unit,
    onDelete: (Long) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var group by remember { mutableStateOf("") }
    var cascadeSeq by remember { mutableStateOf("0") }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Tambah Yurisdiksi Pajak", fontWeight = FontWeight.SemiBold)
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nama Yurisdiksi (mis. Pemda DKI)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = group, onValueChange = { group = it }, label = { Text("Nama Pajak / Grup (mis. PB1 / GST)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(
                        value = cascadeSeq,
                        onValueChange = { cascadeSeq = it },
                        label = { Text("Urutan Cascade (0=Paralel, >0=Bertingkat)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        enabled = name.isNotBlank() && group.isNotBlank(),
                        onClick = {
                            onAdd(name, group, "", 1, cascadeSeq.toIntOrNull() ?: 0)
                            name = ""; group = ""; cascadeSeq = "0"
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Tambah Yurisdiksi") }
                }
            }
        }
        items(jurisdictions, key = { it.jurisdictionId }) { jur ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("${jur.taxGroup} — ${jur.jurisdictionName}", fontWeight = FontWeight.SemiBold)
                        Text(
                            if (jur.cascadeSequence > 0) "Cascade Urutan #${jur.cascadeSequence}" else "Paralel (Non-Cascade)",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    IconButton(onClick = { onDelete(jur.jurisdictionId) }) {
                        Icon(Icons.Default.Delete, contentDescription = "Hapus")
                    }
                }
            }
        }
    }
}

@Composable
private fun TaxCategoriesTab(
    categories: List<org.opensourcepos.android.data.local.entity.TaxCategoryEntity>,
    onAdd: (String, Int) -> Unit,
    onDelete: (Long) -> Unit
) {
    var name by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Kategori Pajak Baru (mis. Mewah/Zero-Rated)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    enabled = name.isNotBlank(),
                    onClick = { onAdd(name, categories.size + 1); name = "" }
                ) { Text("Tambah") }
            }
        }
        items(categories, key = { it.taxCategoryId }) { cat ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(cat.taxCategory, fontWeight = FontWeight.SemiBold)
                    IconButton(onClick = { onDelete(cat.taxCategoryId) }) {
                        Icon(Icons.Default.Delete, contentDescription = "Hapus")
                    }
                }
            }
        }
    }
}
