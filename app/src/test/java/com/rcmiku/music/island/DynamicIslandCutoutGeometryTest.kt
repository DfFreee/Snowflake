package com.rcmiku.music.island

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DynamicIslandCutoutGeometryTest {

    private val screenW = 1080
    private val windowW = screenW * 0.94f
    private val windowLeft = (screenW - windowW) * 0.5f
    private val cardW = screenW * 0.84f
    private val cardH = 174f
    private val belowCutoutTop = 128f

    @Test
    fun centeredPunchHoleMorphology() {
        val anchor = DynamicIslandCutoutGeometry.computeAnchor(
            screenWidthPx = screenW,
            windowLeftPx = windowLeft,
            windowWidthPx = windowW,
            belowCutoutTopPx = belowCutoutTop,
            compactCardWidthPx = cardW,
            compactCardHeightPx = cardH,
            cutoutRect = DynamicIslandCutoutGeometry.CutoutRect(504, 24, 576, 96)
        )
        assertTrue(anchor.hasCutout)
        assertEquals(0.50f, anchor.pivotFractionX, 0.01f)
        assertTrue(anchor.hiddenTranslationYPx < 0f)
        assertTrue(anchor.hiddenScaleX in 0.10f..0.28f)
        assertTrue(anchor.hiddenScaleY in 0.22f..0.44f)
    }

    @Test
    fun topLeftCornerPunchHoleMorphology() {
        val anchor = DynamicIslandCutoutGeometry.computeAnchor(
            screenWidthPx = screenW,
            windowLeftPx = windowLeft,
            windowWidthPx = windowW,
            belowCutoutTopPx = belowCutoutTop,
            compactCardWidthPx = cardW,
            compactCardHeightPx = cardH,
            cutoutRect = DynamicIslandCutoutGeometry.CutoutRect(40, 20, 112, 92)
        )
        assertTrue(anchor.hasCutout)
        assertTrue("Expected left-biased pivot", anchor.pivotFractionX <= 0.12f)
        assertTrue(anchor.pivotFractionX >= 0.06f)
        assertTrue(anchor.hiddenTranslationYPx < 0f)
        assertTrue(anchor.hiddenScaleX in 0.10f..0.28f)
        assertTrue(anchor.hiddenScaleY in 0.22f..0.44f)
    }

    @Test
    fun topRightCornerPunchHoleMorphology() {
        val anchor = DynamicIslandCutoutGeometry.computeAnchor(
            screenWidthPx = screenW,
            windowLeftPx = windowLeft,
            windowWidthPx = windowW,
            belowCutoutTopPx = belowCutoutTop,
            compactCardWidthPx = cardW,
            compactCardHeightPx = cardH,
            cutoutRect = DynamicIslandCutoutGeometry.CutoutRect(968, 20, 1040, 92)
        )
        assertTrue(anchor.hasCutout)
        assertTrue("Expected right-biased pivot", anchor.pivotFractionX >= 0.88f)
        assertTrue(anchor.pivotFractionX <= 0.94f)
        assertTrue(anchor.hiddenTranslationYPx < 0f)
        assertTrue(anchor.hiddenScaleX in 0.10f..0.28f)
        assertTrue(anchor.hiddenScaleY in 0.22f..0.44f)
    }

    @Test
    fun widePillOrNotchMorphologyClampsScaleGracefully() {
        val anchor = DynamicIslandCutoutGeometry.computeAnchor(
            screenWidthPx = screenW,
            windowLeftPx = windowLeft,
            windowWidthPx = windowW,
            belowCutoutTopPx = 140f,
            compactCardWidthPx = cardW,
            compactCardHeightPx = cardH,
            cutoutRect = DynamicIslandCutoutGeometry.CutoutRect(360, 0, 720, 110)
        )
        assertTrue(anchor.hasCutout)
        assertEquals(0.50f, anchor.pivotFractionX, 0.01f)
        assertEquals(0.28f, anchor.hiddenScaleX, 0.001f)
        assertEquals(0.44f, anchor.hiddenScaleY, 0.001f)
        assertTrue(anchor.hiddenTranslationYPx < 0f)
    }

    @Test
    fun cutoutFreeUnderDisplayOrTabletSlidesCleanlyFromTopEdge() {
        val nullAnchor = DynamicIslandCutoutGeometry.computeAnchor(
            screenWidthPx = screenW,
            windowLeftPx = windowLeft,
            windowWidthPx = windowW,
            belowCutoutTopPx = 96f,
            compactCardWidthPx = cardW,
            compactCardHeightPx = cardH,
            cutoutRect = null
        )
        assertFalse(nullAnchor.hasCutout)
        assertEquals(0.50f, nullAnchor.pivotFractionX, 0.001f)
        assertEquals(-96f, nullAnchor.hiddenTranslationYPx, 0.001f)
        assertEquals(0.72f, nullAnchor.hiddenScaleX, 0.001f)
        assertEquals(0.42f, nullAnchor.hiddenScaleY, 0.001f)

        val emptyAnchor = DynamicIslandCutoutGeometry.computeAnchor(
            screenWidthPx = screenW,
            windowLeftPx = windowLeft,
            windowWidthPx = windowW,
            belowCutoutTopPx = 96f,
            compactCardWidthPx = cardW,
            compactCardHeightPx = cardH,
            cutoutRect = DynamicIslandCutoutGeometry.CutoutRect(0, 0, 0, 0)
        )
        assertFalse(emptyAnchor.hasCutout)
        assertEquals(-96f, emptyAnchor.hiddenTranslationYPx, 0.001f)
    }
}
