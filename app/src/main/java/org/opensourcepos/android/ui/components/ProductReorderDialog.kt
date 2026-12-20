package org.opensourcepos.android.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import org.opensourcepos.android.data.local.dao.ItemWithStock
import org.opensourcepos.android.domain.calculator.ProductReorderCalculator
import org.opensourcepos.android.domain.calculator.ReceiptFormatter
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Dialog layar penuh untuk mengatur posisi produk secara Drag & Drop 2D di Kasir POS
 * serta menandai/melepas Produk Favorit (⭐).
 */
@Composable
fun ProductReorderDialog(
    items: List<ItemWithStock>,
    currencySymbol: String,
    onToggleFavorite: (itemId: Long, currentlyFavorite: Boolean) -> Unit,
    onSaveOrder: (orderedItemIds: List<Long>) -> Unit,
    onResetOrder: () -> Unit,
    onDismiss: () -> Unit
) {
    var localList by remember(items) { mutableStateOf(items) }
    var draggingIndex by remember { mutableIntStateOf(-1) }
    var dragOffsetX by remember { mutableFloatStateOf(0f) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var targetPreviewIndex by remember { mutableIntStateOf(-1) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Atur Posisi Produk (Drag & Drop)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Geser kartu ke posisi tujuan. Ketuk bintang ⭐ untuk menyematkan Produk Favorit.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Tutup")
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                ) {
                    val density = LocalDensity.current
                    val columns = if (maxWidth >= 520.dp) 3 else 2
                    val spacingDp = 10.dp
                    val cellWidthDp = (maxWidth - spacingDp * (columns - 1)) / columns
                    val cellHeightDp = 96.dp
                    val cellWidthPx = with(density) { (cellWidthDp + spacingDp).toPx() }
                    val cellHeightPx = with(density) { (cellHeightDp + spacingDp).toPx() }
                    val totalRows = ceil(localList.size / columns.toFloat()).toInt().coerceAtLeast(1)
                    val totalGridHeightDp = cellHeightDp * totalRows + spacingDp * (totalRows - 1).coerceAtLeast(0)

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(totalGridHeightDp)
                    ) {
                        localList.forEachIndexed { index, entry ->
                            val col = index % columns
                            val row = index / columns
                            val baseX = col * cellWidthPx
                            val baseY = row * cellHeightPx
                            val isDragging = draggingIndex == index
                            val isTarget = targetPreviewIndex == index && draggingIndex != -1 && draggingIndex != index
                            val isFav = entry.item.isFavorite == 1

                            val currentOffsetX = if (isDragging) baseX + dragOffsetX else baseX
                            val currentOffsetY = if (isDragging) baseY + dragOffsetY else baseY

                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = when {
                                    isDragging -> MaterialTheme.colorScheme.primaryContainer
                                    isTarget -> MaterialTheme.colorScheme.tertiaryContainer
                                    isFav -> Color(0xFFFFF8E1)
                                    else -> MaterialTheme.colorScheme.surfaceVariant
                                },
                                border = BorderStroke(
                                    width = if (isDragging || isTarget) 2.dp else 1.dp,
                                    color = when {
                                        isDragging -> MaterialTheme.colorScheme.primary
                                        isTarget -> MaterialTheme.colorScheme.tertiary
                                        isFav -> Color(0xFFFFB300)
                                        else -> MaterialTheme.colorScheme.outlineVariant
                                    }
                                ),
                                shadowElevation = if (isDragging) 10.dp else 1.dp,
                                modifier = Modifier
                                    .zIndex(if (isDragging) 10f else 0f)
                                    .offset {
                                        IntOffset(
                                            currentOffsetX.roundToInt(),
                                            currentOffsetY.roundToInt()
                                        )
                                    }
                                    .size(width = cellWidthDp, height = cellHeightDp)
                                    .pointerInput(entry.item.itemId, localList.size, columns) {
                                        detectDragGestures(
                                            onDragStart = {
                                                draggingIndex = index
                                                dragOffsetX = 0f
                                                dragOffsetY = 0f
                                                targetPreviewIndex = index
                                            },
                                            onDrag = { change, dragAmount ->
                                                change.consume()
                                                dragOffsetX += dragAmount.x
                                                dragOffsetY += dragAmount.y
                                                targetPreviewIndex = ProductReorderCalculator.computeTargetIndex(
                                                    fromIndex = index,
                                                    dragOffsetX = dragOffsetX,
                                                    dragOffsetY = dragOffsetY,
                                                    cellWidthPx = cellWidthPx,
                                                    cellHeightPx = cellHeightPx,
                                                    columns = columns,
                                                    itemCount = localList.size
                                                )
                                            },
                                            onDragEnd = {
                                                val from = draggingIndex
                                                val to = targetPreviewIndex
                                                draggingIndex = -1
                                                dragOffsetX = 0f
                                                dragOffsetY = 0f
                                                targetPreviewIndex = -1
                                                if (from != -1 && to != -1 && from != to) {
                                                    val newIds = ProductReorderCalculator.reorderIds(
                                                        currentIds = localList.map { it.item.itemId },
                                                        fromIndex = from,
                                                        toIndex = to
                                                    )
                                                    val byId = localList.associateBy { it.item.itemId }
                                                    localList = newIds.mapNotNull { byId[it] }
                                                    onSaveOrder(newIds)
                                                }
                                            },
                                            onDragCancel = {
                                                draggingIndex = -1
                                                dragOffsetX = 0f
                                                dragOffsetY = 0f
                                                targetPreviewIndex = -1
                                            }
                                        )
                                    }
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxSize().padding(8.dp),
                                    verticalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                Icons.Default.DragIndicator,
                                                contentDescription = "Geser",
                                                modifier = Modifier.size(16.dp),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                text = "#${index + 1}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        IconButton(
                                            onClick = { onToggleFavorite(entry.item.itemId, isFav) },
                                            modifier = Modifier.size(26.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (isFav) Icons.Default.Star else Icons.Default.StarBorder,
                                                contentDescription = if (isFav) "Hapus Favorit" else "Jadikan Favorit",
                                                tint = if (isFav) Color(0xFFFFA000) else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = entry.item.name,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = ReceiptFormatter.formatMoney(entry.item.unitPrice, currencySymbol),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onResetOrder,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Reset A-Z")
                    }
                    Button(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Selesai")
                    }
                }
            }
        }
    }
}
