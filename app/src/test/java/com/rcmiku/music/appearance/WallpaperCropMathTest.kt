package com.rcmiku.music.appearance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WallpaperCropMathTest {

    @Test
    fun landscape16x9And21x9CoverPortraitFrameWithoutBlackBorders() {
        val frameW = 1220f
        val frameH = 2712f

        // 16:9 landscape (1920x1080)
        val scale16x9 = WallpaperCropMath.baseCoverScale(1920f, 1080f, frameW, frameH)
        assertTrue(1920f * scale16x9 >= frameW)
        assertTrue(1080f * scale16x9 >= frameH - 0.1f)

        // 21:9 ultrawide (2520x1080)
        val rect21x9 = WallpaperCropMath.computeSourceCropRect(
            imageWidth = 2520,
            imageHeight = 1080,
            frameWidth = frameW,
            frameHeight = frameH,
            userZoom = 1f,
            offsetX = 0f,
            offsetY = 0f
        )
        assertEquals(1080, rect21x9.height)
        assertTrue(rect21x9.left >= 0 && rect21x9.right <= 2520)
        assertTrue(rect21x9.width in 450..520)
    }

    @Test
    fun panClampingAllowsHorizontalScrollOnLandscapeAndPreventsEdges() {
        val frameW = 1000f
        val frameH = 2000f
        val (maxX, maxY) = WallpaperCropMath.maxPanOffset(1920f, 1080f, frameW, frameH, userZoom = 1f)
        assertTrue("Expected horizontal pan slack on 16:9 image", maxX > 1000f)
        assertEquals(0f, maxY, 0.01f)

        val (clampedRightX, clampedY) = WallpaperCropMath.clampPan(
            offsetX = 99999f,
            offsetY = 99999f,
            imageWidth = 1920f,
            imageHeight = 1080f,
            frameWidth = frameW,
            frameHeight = frameH,
            userZoom = 1f
        )
        assertEquals(maxX, clampedRightX, 0.01f)
        assertEquals(0f, clampedY, 0.01f)

        val rectRightEdge = WallpaperCropMath.computeSourceCropRect(
            imageWidth = 1920,
            imageHeight = 1080,
            frameWidth = frameW,
            frameHeight = frameH,
            userZoom = 1f,
            offsetX = -99999f,
            offsetY = 0f
        )
        assertEquals(1920, rectRightEdge.right)
    }

    @Test
    fun handlesSquareAndPortraitImagesWithZoomClamping() {
        assertEquals(1f, WallpaperCropMath.clampUserZoom(0.2f), 0.001f)
        assertEquals(4f, WallpaperCropMath.clampUserZoom(9.9f), 0.001f)

        val squareRect = WallpaperCropMath.computeSourceCropRect(
            imageWidth = 1000,
            imageHeight = 1000,
            frameWidth = 500f,
            frameHeight = 1000f,
            userZoom = 2f,
            offsetX = 0f,
            offsetY = 0f
        )
        assertEquals(250, squareRect.width)
        assertEquals(500, squareRect.height)
    }
}
