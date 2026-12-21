package com.rcmiku.music.appearance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PreblurredWallpaperTest {

    @Test
    fun downsamplesLargeImageToMaxEdgePreservingAspect() {
        val dims = PreblurredWallpaper.computeDownsampledSize(1220, 2712, maxEdge = 420)
        assertEquals(420, dims.height)
        assertTrue(dims.width in 185..195)

        val small = PreblurredWallpaper.computeDownsampledSize(300, 200, maxEdge = 420)
        assertEquals(300, small.width)
        assertEquals(200, small.height)
    }

    @Test
    fun boxBlurSmoothsSharpContrastEdgeAndPreservesAlpha() {
        val w = 20
        val h = 20
        val pixels = IntArray(w * h) { idx ->
            val x = idx % w
            if (x < 10) 0xFFFFFFFF.toInt() else 0xFF000000.toInt()
        }
        val blurred = PreblurredWallpaper.boxBlurArgb(pixels, w, h, radius = 3, passes = 3)
        assertEquals(pixels.size, blurred.size)

        // Center boundary should now be a smooth mid-grey rather than hard 255/0 edge
        val edgePixel = blurred[10 * w + 9]
        val alpha = (edgePixel ushr 24) and 0xFF
        val red = (edgePixel ushr 16) and 0xFF
        assertEquals(255, alpha)
        assertTrue("Expected smoothed mid-tone near edge, got r=$red", red in 60..200)
    }

    @Test
    fun radiusMappingHandlesZeroAndMax() {
        assertEquals(0, PreblurredWallpaper.radiusForDownsampled(0f))
        assertTrue(PreblurredWallpaper.radiusForDownsampled(14f) in 6..12)
        assertTrue(PreblurredWallpaper.radiusForDownsampled(32f) in 16..24)
    }
}
