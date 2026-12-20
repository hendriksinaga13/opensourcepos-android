package org.opensourcepos.android.domain.calculator

import kotlin.math.roundToInt

/**
 * Pure Kotlin helper untuk mengatur ulang posisi kartu produk secara Drag & Drop
 * pada grid 2D kasir POS dan menormalisasi nilai sort_order di database.
 */
object ProductReorderCalculator {

    /**
     * Memindahkan elemen dari fromIndex ke toIndex dengan penjagaan batas aman.
     */
    fun reorderIds(currentIds: List<Long>, fromIndex: Int, toIndex: Int): List<Long> {
        if (currentIds.size <= 1) return currentIds
        if (fromIndex !in currentIds.indices) return currentIds
        val safeTo = toIndex.coerceIn(0, currentIds.lastIndex)
        if (fromIndex == safeTo) return currentIds
        val mutable = currentIds.toMutableList()
        val moved = mutable.removeAt(fromIndex)
        mutable.add(safeTo, moved)
        return mutable
    }

    /**
     * Menghitung indeks sel grid tujuan berdasarkan jarak geser (dx, dy) dalam piksel.
     */
    fun computeTargetIndex(
        fromIndex: Int,
        dragOffsetX: Float,
        dragOffsetY: Float,
        cellWidthPx: Float,
        cellHeightPx: Float,
        columns: Int,
        itemCount: Int
    ): Int {
        if (itemCount <= 1 || fromIndex !in 0 until itemCount) return fromIndex.coerceIn(0, (itemCount - 1).coerceAtLeast(0))
        val cols = columns.coerceAtLeast(1)
        val safeW = cellWidthPx.coerceAtLeast(1f)
        val safeH = cellHeightPx.coerceAtLeast(1f)

        val fromCol = fromIndex % cols
        val fromRow = fromIndex / cols
        val deltaCol = (dragOffsetX / safeW).roundToInt()
        val deltaRow = (dragOffsetY / safeH).roundToInt()

        val maxRow = (itemCount - 1) / cols
        val targetCol = (fromCol + deltaCol).coerceIn(0, cols - 1)
        val targetRow = (fromRow + deltaRow).coerceIn(0, maxRow)
        return (targetRow * cols + targetCol).coerceIn(0, itemCount - 1)
    }

    /**
     * Mengonversi daftar itemId terurut menjadi pasangan (itemId, sortOrder) berurutan 0..N-1.
     */
    fun normalizeSortOrders(orderedIds: List<Long>): List<Pair<Long, Int>> =
        orderedIds.distinct().mapIndexed { index, id -> id to index }
}
