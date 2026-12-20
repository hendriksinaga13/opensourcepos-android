package org.opensourcepos.android.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import org.opensourcepos.android.domain.calculator.ProductReorderCalculator

class ProductReorderCalculatorTest {

    @Test
    fun reorderIdsMovesElementsForwardAndBackwardSafely() {
        val ids = listOf(10L, 20L, 30L, 40L, 50L)
        assertEquals(listOf(20L, 30L, 10L, 40L, 50L), ProductReorderCalculator.reorderIds(ids, 0, 2))
        assertEquals(listOf(10L, 50L, 20L, 30L, 40L), ProductReorderCalculator.reorderIds(ids, 4, 1))
        assertEquals(ids, ProductReorderCalculator.reorderIds(ids, 2, 2))
        assertEquals(ids, ProductReorderCalculator.reorderIds(ids, -1, 2))
    }

    @Test
    fun computeTargetIndexCalculates2DGridMovesAndClampsBounds() {
        // 3 columns, 6 items (2 rows of 3), cell 100x100 px
        // Drag item 0 (row 0, col 0) right 2 cells & down 1 cell -> row 1, col 2 = index 5
        assertEquals(
            5,
            ProductReorderCalculator.computeTargetIndex(
                fromIndex = 0,
                dragOffsetX = 200f,
                dragOffsetY = 100f,
                cellWidthPx = 100f,
                cellHeightPx = 100f,
                columns = 3,
                itemCount = 6
            )
        )
        // Drag item 4 (row 1, col 1) far left & far up -> clamps to index 0
        assertEquals(
            0,
            ProductReorderCalculator.computeTargetIndex(
                fromIndex = 4,
                dragOffsetX = -500f,
                dragOffsetY = -500f,
                cellWidthPx = 100f,
                cellHeightPx = 100f,
                columns = 3,
                itemCount = 6
            )
        )
    }

    @Test
    fun normalizeSortOrdersProducesSequentialZeroBasedIndices() {
        val normalized = ProductReorderCalculator.normalizeSortOrders(listOf(99L, 12L, 45L, 12L))
        assertEquals(listOf(99L to 0, 12L to 1, 45L to 2), normalized)
    }
}
