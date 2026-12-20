package org.opensourcepos.android.domain.calculator

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Pure Kotlin helper untuk koordinat ternormalisasi (0.0f..1.0f) denah meja restoran
 * agar konsisten di berbagai ukuran layar HP maupun tablet.
 */
object TableFloorLayoutCalculator {

    const val DEFAULT_GRID_STEP = 0.05f
    const val MIN_POS = 0.02f
    const val MAX_POS_X = 0.76f
    const val MAX_POS_Y = 0.80f

    /**
     * Membulatkan posisi (rasio 0..1) ke grid terdekat dan membatasi agar tidak keluar kanvas.
     */
    fun snapToGrid(
        value: Float,
        step: Float = DEFAULT_GRID_STEP,
        minVal: Float = MIN_POS,
        maxVal: Float = MAX_POS_X
    ): Float {
        val clamped = value.coerceIn(minVal, maxVal)
        if (step <= 0f) return clamped
        val snapped = (clamped / step).roundToInt() * step
        return snapped.coerceIn(minVal, maxVal)
    }

    /**
     * Menyusun N meja secara rapi dalam grid (default 3 kolom) pada kanvas ternormalisasi.
     */
    fun autoArrangePositions(count: Int, columns: Int = 3): List<Pair<Float, Float>> {
        if (count <= 0) return emptyList()
        val cols = columns.coerceAtLeast(1)
        val colStep = 0.30f
        val rowStep = 0.22f
        val startX = 0.05f
        val startY = 0.05f
        return List(count) { idx ->
            val col = idx % cols
            val row = idx / cols
            val x = snapToGrid(startX + col * colStep, maxVal = MAX_POS_X)
            val y = snapToGrid(startY + row * rowStep, maxVal = MAX_POS_Y)
            x to y
        }
    }

    /**
     * Mencari slot grid kosong pertama untuk meja baru di sebuah area.
     */
    fun nextAvailableSlot(existing: List<Pair<Float, Float>>, columns: Int = 3): Pair<Float, Float> {
        val candidates = autoArrangePositions(existing.size + 6, columns)
        for ((cx, cy) in candidates) {
            val occupied = existing.any { (ex, ey) -> abs(ex - cx) < 0.08f && abs(ey - cy) < 0.08f }
            if (!occupied) return cx to cy
        }
        return snapToGrid(0.05f + (existing.size % 5) * 0.15f, maxVal = MAX_POS_X) to
            snapToGrid(0.05f + (existing.size / 5) * 0.18f, maxVal = MAX_POS_Y)
    }
}
