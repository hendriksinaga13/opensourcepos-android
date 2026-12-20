package org.opensourcepos.android.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesomeMosaic
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.TableRestaurant
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import org.opensourcepos.android.data.local.entity.DinnerTableEntity
import org.opensourcepos.android.data.repository.StoreConfig
import org.opensourcepos.android.domain.calculator.ReceiptFormatter
import org.opensourcepos.android.domain.calculator.TableFloorLayoutCalculator
import org.opensourcepos.android.domain.model.DinnerTableStatus
import org.opensourcepos.android.domain.model.TableShape
import org.opensourcepos.android.ui.components.EmptyStateView
import org.opensourcepos.android.ui.components.OsposTopBar
import org.opensourcepos.android.ui.viewmodel.TableOpsViewModel
import org.opensourcepos.android.ui.viewmodel.TableWithOpenTab
import kotlin.math.roundToInt

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TableFloorPlanScreen(
    config: StoreConfig,
    tableOpsViewModel: TableOpsViewModel,
    onOpenTableInPos: (Long) -> Unit,
    onBack: () -> Unit
) {
    val tablesWithTabs by tableOpsViewModel.tablesWithOpenTabs.collectAsState()
    val message by tableOpsViewModel.message.collectAsState()
    val snackbar = remember { SnackbarHostState() }

    var isEditMode by remember { mutableStateOf(false) }
    var isGridView by remember { mutableStateOf(false) }
    var selectedArea by remember { mutableStateOf("Indoor") }

    var showAddDialog by remember { mutableStateOf(false) }
    var editingTable by remember { mutableStateOf<DinnerTableEntity?>(null) }
    var actionTable by remember { mutableStateOf<TableWithOpenTab?>(null) }

    val availableAreas = remember(tablesWithTabs) {
        val defaults = listOf("Indoor", "Outdoor", "VIP")
        val custom = tablesWithTabs.map { it.table.areaName }.filter { it.isNotBlank() }
        (listOf("Semua") + (defaults + custom).distinct())
    }

    val filteredTables = remember(tablesWithTabs, selectedArea) {
        if (selectedArea == "Semua") {
            tablesWithTabs
        } else {
            tablesWithTabs.filter { it.table.areaName.equals(selectedArea, ignoreCase = true) }
        }
    }

    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(it)
            tableOpsViewModel.consumeMessage()
        }
    }

    Scaffold(
        topBar = {
            OsposTopBar(
                title = if (isEditMode) "Edit Denah Meja (Drag & Drop)" else "Denah Meja & Open Tab",
                onBack = onBack,
                actions = {
                    if (isEditMode) {
                        IconButton(onClick = { tableOpsViewModel.autoArrangeArea(selectedArea) }) {
                            Icon(Icons.Default.AutoAwesomeMosaic, contentDescription = "Rapikan Otomatis")
                        }
                        IconButton(onClick = { showAddDialog = true }) {
                            Icon(Icons.Default.Add, contentDescription = "Tambah Meja")
                        }
                    } else {
                        IconButton(onClick = { isGridView = !isGridView }) {
                            Icon(
                                if (isGridView) Icons.Default.Map else Icons.Default.GridView,
                                contentDescription = "Ganti Tampilan Denah / Grid"
                            )
                        }
                    }
                    IconButton(onClick = {
                        isEditMode = !isEditMode
                        if (isEditMode) isGridView = false
                    }) {
                        Icon(
                            if (isEditMode) Icons.Default.Check else Icons.Default.Edit,
                            contentDescription = if (isEditMode) "Selesai Edit Denah" else "Edit Denah"
                        )
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // Area selector chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                availableAreas.forEach { area ->
                    FilterChip(
                        selected = selectedArea == area,
                        onClick = { selectedArea = area },
                        label = { Text(area) }
                    )
                }
            }

            // Hint banner
            Surface(
                color = if (isEditMode) {
                    MaterialTheme.colorScheme.tertiaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (isEditMode) {
                        "Mode Edit: Geser (drag & drop) meja untuk mengatur posisi. Ketuk meja untuk ubah nama/bentuk/kursi."
                    } else {
                        "Mode Kasir: Ketuk meja untuk buka/lanjutkan Open Tab. Tekan lama meja untuk Pindah/Gabung Meja."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }

            if (filteredTables.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(16.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    EmptyStateView(
                        icon = Icons.Default.TableRestaurant,
                        message = "Belum ada meja di area $selectedArea."
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(onClick = { showAddDialog = true }) {
                        Text("+ Tambah Meja di $selectedArea")
                    }
                }
            } else if (isGridView && !isEditMode) {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 156.dp),
                    contentPadding = PaddingValues(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(filteredTables, key = { it.table.dinnerTableId }) { item ->
                        val isOccupied = item.table.status == DinnerTableStatus.OCCUPIED.code || item.openSale != null
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .combinedClickable(
                                    onClick = { onOpenTableInPos(item.table.dinnerTableId) },
                                    onLongClick = { actionTable = item }
                                ),
                            colors = CardDefaults.cardColors(
                                containerColor = if (isOccupied) {
                                    MaterialTheme.colorScheme.errorContainer
                                } else {
                                    MaterialTheme.colorScheme.secondaryContainer
                                }
                            )
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(item.table.name, fontWeight = FontWeight.Bold)
                                Text(
                                    "${item.table.areaName} • ${item.table.seats} kursi",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Text(
                                    if (isOccupied) "Terisi" else "Tersedia",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isOccupied) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                                )
                                item.openSale?.let { sale ->
                                    Text(
                                        ReceiptFormatter.formatMoney(sale.grandTotal, config.currencySymbol),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                // Interactive Drag & Drop Floor Plan Canvas
                FloorPlanCanvas(
                    tables = filteredTables,
                    currencySymbol = config.currencySymbol,
                    isEditMode = isEditMode,
                    onTableTap = { entry ->
                        if (isEditMode) {
                            editingTable = entry.table
                        } else {
                            onOpenTableInPos(entry.table.dinnerTableId)
                        }
                    },
                    onTableLongPress = { entry ->
                        if (!isEditMode) {
                            actionTable = entry
                        }
                    },
                    onTableDropped = { tableId, normX, normY ->
                        tableOpsViewModel.updateTablePosition(tableId, normX, normY)
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(12.dp)
                )
            }
        }
    }

    if (showAddDialog) {
        TableFormDialog(
            title = "Tambah Meja Baru",
            initialName = "",
            initialArea = if (selectedArea == "Semua") "Indoor" else selectedArea,
            initialShape = TableShape.SQUARE,
            initialSeats = 4,
            onDismiss = { showAddDialog = false },
            onSave = { name, area, shape, seats ->
                tableOpsViewModel.addTable(name, area, shape.code, seats)
                showAddDialog = false
            }
        )
    }

    editingTable?.let { tbl ->
        TableFormDialog(
            title = "Edit Meja",
            initialName = tbl.name,
            initialArea = tbl.areaName,
            initialShape = TableShape.fromCode(tbl.shape),
            initialSeats = tbl.seats,
            onDelete = {
                tableOpsViewModel.deleteTable(tbl.dinnerTableId)
                editingTable = null
            },
            onDismiss = { editingTable = null },
            onSave = { name, area, shape, seats ->
                tableOpsViewModel.updateTableMetadata(tbl.dinnerTableId, name, area, shape.code, seats)
                editingTable = null
            }
        )
    }

    actionTable?.let { entry ->
        TableQuickActionDialog(
            entry = entry,
            allTables = tablesWithTabs,
            currencySymbol = config.currencySymbol,
            onDismiss = { actionTable = null },
            onOpenPos = {
                actionTable = null
                onOpenTableInPos(entry.table.dinnerTableId)
            },
            onToggleStatus = {
                tableOpsViewModel.toggleTableStatus(entry.table)
                actionTable = null
            },
            onMoveTable = { targetTableId ->
                entry.openSale?.let { sale ->
                    tableOpsViewModel.moveTable(sale.saleId, targetTableId)
                }
                actionTable = null
            },
            onMergeWith = { secondarySaleId ->
                entry.openSale?.let { primarySale ->
                    tableOpsViewModel.mergeTables(primarySale.saleId, secondarySaleId)
                }
                actionTable = null
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FloorPlanCanvas(
    tables: List<TableWithOpenTab>,
    currencySymbol: String,
    isEditMode: Boolean,
    onTableTap: (TableWithOpenTab) -> Unit,
    onTableLongPress: (TableWithOpenTab) -> Unit,
    onTableDropped: (tableId: Long, normX: Float, normY: Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isEditMode) 0.6f else 0.25f)

    BoxWithConstraints(
        modifier = modifier
            .background(
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                shape = RoundedCornerShape(16.dp)
            )
    ) {
        val canvasWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val canvasHeightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)

        // Grid guidelines
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stepX = size.width * TableFloorLayoutCalculator.DEFAULT_GRID_STEP
            val stepY = size.height * TableFloorLayoutCalculator.DEFAULT_GRID_STEP
            var x = stepX
            while (x < size.width) {
                drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
                x += stepX
            }
            var y = stepY
            while (y < size.height) {
                drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                y += stepY
            }
        }

        tables.forEach { entry ->
            val table = entry.table
            val shapeEnum = TableShape.fromCode(table.shape)
            val widthDp = (maxWidth * shapeEnum.defaultWidthRatio).coerceIn(72.dp, 160.dp)
            val heightDp = (maxHeight * shapeEnum.defaultHeightRatio).coerceIn(64.dp, 120.dp)
            val widthPx = with(density) { widthDp.toPx() }
            val heightPx = with(density) { heightDp.toPx() }

            var offsetX by remember(table.dinnerTableId, table.posX, canvasWidthPx) {
                mutableFloatStateOf(table.posX * canvasWidthPx)
            }
            var offsetY by remember(table.dinnerTableId, table.posY, canvasHeightPx) {
                mutableFloatStateOf(table.posY * canvasHeightPx)
            }
            var isDragging by remember(table.dinnerTableId) { mutableStateOf(false) }

            val isOccupied = table.status == DinnerTableStatus.OCCUPIED.code || entry.openSale != null
            val containerColor = when {
                isDragging -> MaterialTheme.colorScheme.primaryContainer
                isOccupied -> Color(0xFFFFE5E5)
                else -> Color(0xFFE6F6EC)
            }
            val borderColor = when {
                isDragging -> MaterialTheme.colorScheme.primary
                isEditMode -> MaterialTheme.colorScheme.tertiary
                isOccupied -> Color(0xFFD32F2F)
                else -> Color(0xFF2E7D32)
            }
            val composeShape = when (shapeEnum) {
                TableShape.ROUND -> CircleShape
                TableShape.SQUARE -> RoundedCornerShape(14.dp)
                TableShape.RECTANGLE -> RoundedCornerShape(12.dp)
            }

            val dragModifier = if (isEditMode) {
                Modifier.pointerInput(table.dinnerTableId, canvasWidthPx, canvasHeightPx) {
                    detectDragGestures(
                        onDragStart = { isDragging = true },
                        onDragEnd = {
                            isDragging = false
                            val normX = (offsetX / canvasWidthPx)
                            val normY = (offsetY / canvasHeightPx)
                            val snappedX = TableFloorLayoutCalculator.snapToGrid(normX)
                            val snappedY = TableFloorLayoutCalculator.snapToGrid(
                                normY,
                                maxVal = TableFloorLayoutCalculator.MAX_POS_Y
                            )
                            offsetX = snappedX * canvasWidthPx
                            offsetY = snappedY * canvasHeightPx
                            onTableDropped(table.dinnerTableId, snappedX, snappedY)
                        },
                        onDragCancel = { isDragging = false },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            val maxX = (canvasWidthPx - widthPx).coerceAtLeast(0f)
                            val maxY = (canvasHeightPx - heightPx).coerceAtLeast(0f)
                            offsetX = (offsetX + dragAmount.x).coerceIn(0f, maxX)
                            offsetY = (offsetY + dragAmount.y).coerceIn(0f, maxY)
                        }
                    )
                }
            } else {
                Modifier
            }

            Surface(
                shape = composeShape,
                color = containerColor,
                border = BorderStroke(if (isDragging) 3.dp else 2.dp, borderColor),
                shadowElevation = if (isDragging) 8.dp else 2.dp,
                modifier = Modifier
                    .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
                    .size(width = widthDp, height = heightDp)
                    .then(dragModifier)
                    .combinedClickable(
                        onClick = { onTableTap(entry) },
                        onLongClick = { onTableLongPress(entry) }
                    )
            ) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(6.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = table.name,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        color = Color(0xFF1C1B1F)
                    )
                    Text(
                        text = "${table.seats} kursi",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF49454F)
                    )
                    entry.openSale?.let { sale ->
                        Text(
                            text = ReceiptFormatter.formatMoney(sale.grandTotal, currencySymbol),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFB71C1C),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TableFormDialog(
    title: String,
    initialName: String,
    initialArea: String,
    initialShape: TableShape,
    initialSeats: Int,
    onDelete: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    onSave: (name: String, area: String, shape: TableShape, seats: Int) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    var area by remember { mutableStateOf(initialArea) }
    var shape by remember { mutableStateOf(initialShape) }
    var seatsText by remember { mutableStateOf(initialSeats.toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nama Meja (mis. Meja 7 / VIP 2)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = area,
                    onValueChange = { area = it },
                    label = { Text("Area / Lantai (Indoor, Outdoor, VIP)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = seatsText,
                    onValueChange = { seatsText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Kapasitas Kursi") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Bentuk Meja:", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TableShape.entries.forEach { s ->
                        FilterChip(
                            selected = shape == s,
                            onClick = { shape = s },
                            label = { Text(s.label) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank(),
                onClick = {
                    val seats = seatsText.toIntOrNull()?.coerceIn(1, 24) ?: 4
                    onSave(name, area, shape, seats)
                }
            ) { Text("Simpan") }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (onDelete != null) {
                    OutlinedButton(
                        onClick = onDelete,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Hapus")
                    }
                }
                TextButton(onClick = onDismiss) { Text("Batal") }
            }
        }
    )
}

@Composable
private fun TableQuickActionDialog(
    entry: TableWithOpenTab,
    allTables: List<TableWithOpenTab>,
    currencySymbol: String,
    onDismiss: () -> Unit,
    onOpenPos: () -> Unit,
    onToggleStatus: () -> Unit,
    onMoveTable: (targetTableId: Long) -> Unit,
    onMergeWith: (secondarySaleId: Long) -> Unit
) {
    val emptyTargets = allTables.filter {
        it.table.dinnerTableId != entry.table.dinnerTableId &&
            it.openSale == null &&
            it.table.status == DinnerTableStatus.AVAILABLE.code
    }
    val otherOpenTables = allTables.filter {
        it.table.dinnerTableId != entry.table.dinnerTableId && it.openSale != null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${entry.table.name} (${entry.table.areaName})") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                entry.openSale?.let { sale ->
                    Text(
                        "Open Tab Aktif: ${ReceiptFormatter.formatMoney(sale.grandTotal, currencySymbol)}",
                        fontWeight = FontWeight.Bold
                    )
                }
                Button(onClick = onOpenPos, modifier = Modifier.fillMaxWidth()) {
                    Text(if (entry.openSale != null) "Lanjutkan Open Tab di Kasir" else "Buka Pesanan di Kasir")
                }
                if (entry.openSale != null && emptyTargets.isNotEmpty()) {
                    Text("Pindah Meja ke:", style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        emptyTargets.forEach { target ->
                            OutlinedButton(onClick = { onMoveTable(target.table.dinnerTableId) }) {
                                Text(target.table.name)
                            }
                        }
                    }
                }
                if (entry.openSale != null && otherOpenTables.isNotEmpty()) {
                    Text("Gabung Tagihan dengan:", style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        otherOpenTables.forEach { other ->
                            OutlinedButton(onClick = { onMergeWith(other.openSale!!.saleId) }) {
                                Text(other.table.name)
                            }
                        }
                    }
                }
                OutlinedButton(onClick = onToggleStatus, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        if (entry.table.status == DinnerTableStatus.OCCUPIED.code) "Tandai Kosong" else "Tandai Terisi"
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Tutup") }
        }
    )
}
