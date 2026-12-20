package org.opensourcepos.android.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.opensourcepos.android.domain.calculator.TableFloorLayoutCalculator
import org.opensourcepos.android.domain.model.TableShape

class TableFloorLayoutTest {

    @Test
    fun snapToGridRoundsToFivePercentAndClampsBounds() {
        assertEquals(0.15f, TableFloorLayoutCalculator.snapToGrid(0.14f), 0.0001f)
        assertEquals(0.20f, TableFloorLayoutCalculator.snapToGrid(0.18f), 0.0001f)
        assertEquals(TableFloorLayoutCalculator.MIN_POS, TableFloorLayoutCalculator.snapToGrid(-0.5f), 0.0001f)
        assertEquals(TableFloorLayoutCalculator.MAX_POS_X, TableFloorLayoutCalculator.snapToGrid(1.4f), 0.0001f)
    }

    @Test
    fun autoArrangePositionsProducesDistinctNonOverlappingCoordinates() {
        val positions = TableFloorLayoutCalculator.autoArrangePositions(6, columns = 3)
        assertEquals(6, positions.size)
        assertEquals(6, positions.distinct().size)
        positions.forEach { (x, y) ->
            assertTrue(x in TableFloorLayoutCalculator.MIN_POS..TableFloorLayoutCalculator.MAX_POS_X)
            assertTrue(y in TableFloorLayoutCalculator.MIN_POS..TableFloorLayoutCalculator.MAX_POS_Y)
        }
    }

    @Test
    fun nextAvailableSlotAvoidsOccupiedSlots() {
        val firstTwo = TableFloorLayoutCalculator.autoArrangePositions(2, columns = 3)
        val next = TableFloorLayoutCalculator.nextAvailableSlot(firstTwo, columns = 3)
        assertTrue(firstTwo.none { (ex, ey) -> kotlin.math.abs(ex - next.first) < 0.08f && kotlin.math.abs(ey - next.second) < 0.08f })
    }

    @Test
    fun tableShapeResolvesFromCode() {
        assertEquals(TableShape.ROUND, TableShape.fromCode("round"))
        assertEquals(TableShape.RECTANGLE, TableShape.fromCode("RECTANGLE"))
        assertEquals(TableShape.SQUARE, TableShape.fromCode("UNKNOWN"))
    }
}
