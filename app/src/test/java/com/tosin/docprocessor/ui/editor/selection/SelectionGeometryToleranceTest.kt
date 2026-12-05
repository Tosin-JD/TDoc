package com.tosin.docprocessor.ui.editor.selection

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** TODO10E E.3/E.5 — pure-JVM checks for the shared conformance tolerances. */
class SelectionGeometryToleranceTest {

    @Test
    fun heightMatchesWithinTolerance() {
        assertTrue(SelectionGeometryTolerance.heightMatches(100f, 101.9f))
        assertTrue(SelectionGeometryTolerance.heightMatches(100f, 98.1f))
        assertFalse(SelectionGeometryTolerance.heightMatches(100f, 103f))
        assertFalse(SelectionGeometryTolerance.heightMatches(100f, 97f))
    }

    @Test
    fun xMatchesWithinTolerance() {
        assertTrue(SelectionGeometryTolerance.xMatches(50f, 51.4f))
        assertFalse(SelectionGeometryTolerance.xMatches(50f, 52f))
    }

    @Test
    fun tolerancesAreSubPixelOrSmall() {
        // Guard against accidental loosening: these must stay tight enough
        // to catch real metric drift (line-height changes are several px).
        assertTrue(SelectionGeometryTolerance.MAX_HEIGHT_DELTA_PX <= 4f)
        assertTrue(SelectionGeometryTolerance.MAX_LINE_DELTA_PX <= 2f)
        assertTrue(SelectionGeometryTolerance.MAX_OFFSET_X_DRIFT_PX <= 3f)
        assertTrue(SelectionGeometryTolerance.MAX_CARET_DRIFT_PX <= 4f)
    }
}
