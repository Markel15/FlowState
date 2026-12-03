package com.markel.flowstate.feature.calendar.calendarview.collapsible

import com.markel.flowstate.feature.calendar.components.calendarview.collapsible.FoldGeometry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure-geometry tests for the collapsible calendar's fold math (no Compose
 * or Android dependencies required).
 */
class FoldGeometryTest {

    private val rowPx = 100f

    private fun geometry(rows: Int, anchorRow: Int) = FoldGeometry(rowPx, rows, anchorRow)

    @Test
    fun `expanded height is the full grid height`() {
        val g = geometry(rows = 6, anchorRow = 2)
        assertEquals(600f, g.heightAt(0f), 0f)
    }

    @Test
    fun `collapsed height is exactly one row regardless of the anchor`() {
        for (anchor in 0..5) {
            assertEquals(100f, geometry(rows = 6, anchorRow = anchor).heightAt(1f), 0f)
        }
    }

    @Test
    fun `height decreases monotonically with progress`() {
        val g = geometry(rows = 5, anchorRow = 3)
        var previous = g.heightAt(0f)
        for (step in 1..100) {
            val height = g.heightAt(step / 100f)
            assertTrue("step $step", height <= previous)
            previous = height
        }
    }

    @Test
    fun `height stays within one row and the full grid at any progress`() {
        val g = geometry(rows = 6, anchorRow = 1)
        for (step in 0..100) {
            val height = g.heightAt(step / 100f)
            assertTrue(height >= g.minHeight)
            assertTrue(height <= g.maxHeight)
        }
    }

    @Test
    fun `progressAt inverts heightAt`() {
        val g = geometry(rows = 6, anchorRow = 1)
        for (step in 0..20) {
            val p = step / 20f
            assertEquals(p, g.progressAt(g.heightAt(p)), 1e-4f)
        }
    }

    @Test
    fun `anchor row is fully pinned at full collapse`() {
        for (anchor in 0..5) {
            assertEquals(anchor * rowPx, geometry(rows = 6, anchorRow = anchor).shiftAt(1f), 0f)
        }
    }

    @Test
    fun `shift is zero while expanded`() {
        assertEquals(0f, geometry(rows = 6, anchorRow = 4).shiftAt(0f), 0f)
    }

    @Test
    fun `anchor row slide fits inside the grid at any progress`() {
        // The slide can never push the grid's top below the window's top.
        for (anchor in 0..5) {
            val g = geometry(rows = 6, anchorRow = anchor)
            for (step in 0..20) {
                val shift = g.shiftAt(step / 20f)
                assertTrue(shift >= 0f)
                assertTrue(shift <= g.maxHeight - g.minHeight)
            }
        }
    }

    @Test
    fun `upward fling velocity maps to positive progress velocity`() {
        val g = geometry(rows = 6, anchorRow = 2)
        val v = g.progressVelocity(-1000f)
        assertTrue(v > 0f)
        assertEquals(1000f / g.span, v, 1e-4f)
    }

    @Test
    fun `downward fling velocity maps to negative progress velocity`() {
        val g = geometry(rows = 6, anchorRow = 2)
        assertTrue(g.progressVelocity(1000f) < 0f)
    }

    @Test
    fun `degenerate single row month never divides by zero`() {
        val g = geometry(rows = 1, anchorRow = 0)
        assertEquals(100f, g.heightAt(0.5f), 0f)
        assertEquals(1f, g.progressAt(100f), 0f)
        assertEquals(0f, g.progressVelocity(-500f), 0f)
    }
}
