package com.rcmiku.music.appearance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class GlassBackdropCropMathTest {

    @Test
    fun returnsNullOnZeroOrNegativeDimensions() {
        assertNull(GlassBackdropCropMath.computeTransformedBounds(0f, 100f, 500f, 1000f))
        assertNull(GlassBackdropCropMath.computeTransformedBounds(100f, -5f, 500f, 1000f))
        assertNull(GlassBackdropCropMath.computeTransformedBounds(100f, 100f, 0f, 1000f))
        assertNull(GlassBackdropCropMath.computeTransformedBounds(100f, 100f, 500f, -1f))
        assertNull(
            GlassBackdropCropMath.computeVisibleSourceRect(
                srcWidth = 400f,
                srcHeight = 800f,
                dstWidth = 1080f,
                dstHeight = 2400f,
                cardLeft = 0f,
                cardTop = 0f,
                cardWidth = 0f,
                cardHeight = 100f
            )
        )
    }

    @Test
    fun equalAspectRatioMapsOneToOneWithoutCropping() {
        val bounds = GlassBackdropCropMath.computeTransformedBounds(
            srcWidth = 200f,
            srcHeight = 400f,
            dstWidth = 1000f,
            dstHeight = 2000f
        )
        assertNotNull(bounds)
        bounds!!
        assertEquals(0f, bounds.left, 0.01f)
        assertEquals(0f, bounds.top, 0.01f)
        assertEquals(5f, bounds.scale, 0.001f)
        assertEquals(1000f, bounds.width, 0.01f)
        assertEquals(2000f, bounds.height, 0.01f)

        val srcRect = GlassBackdropCropMath.computeVisibleSourceRect(
            srcWidth = 200f,
            srcHeight = 400f,
            dstWidth = 1000f,
            dstHeight = 2000f,
            cardLeft = 100f,
            cardTop = 500f,
            cardWidth = 800f,
            cardHeight = 250f
        )
        assertNotNull(srcRect)
        srcRect!!
        assertEquals(20f, srcRect.left, 0.01f)
        assertEquals(100f, srcRect.top, 0.01f)
        assertEquals(180f, srcRect.right, 0.01f)
        assertEquals(150f, srcRect.bottom, 0.01f)
    }

    @Test
    fun landscapeImageOnPortraitScreenCenterCropsHorizontally() {
        val bounds = GlassBackdropCropMath.computeTransformedBounds(
            srcWidth = 1600f,
            srcHeight = 900f,
            dstWidth = 1000f,
            dstHeight = 1800f
        )
        assertNotNull(bounds)
        bounds!!
        // Height fits exactly: scale = 1800 / 900 = 2.0, width = 3200, left = (1000 - 3200) / 2 = -1100
        assertEquals(2f, bounds.scale, 0.001f)
        assertEquals(-1100f, bounds.left, 0.01f)
        assertEquals(0f, bounds.top, 0.01f)

        val centerCard = GlassBackdropCropMath.computeVisibleSourceRect(
            srcWidth = 1600f,
            srcHeight = 900f,
            dstWidth = 1000f,
            dstHeight = 1800f,
            cardLeft = 0f,
            cardTop = 0f,
            cardWidth = 1000f,
            cardHeight = 1800f
        )!!
        assertEquals(550f, centerCard.left, 0.01f)
        assertEquals(1050f, centerCard.right, 0.01f)
        assertEquals(0f, centerCard.top, 0.01f)
        assertEquals(900f, centerCard.bottom, 0.01f)
    }

    @Test
    fun portraitImageOnLandscapeScreenCenterCropsVertically() {
        val bounds = GlassBackdropCropMath.computeTransformedBounds(
            srcWidth = 1000f,
            srcHeight = 2000f,
            dstWidth = 1000f,
            dstHeight = 1000f
        )!!
        assertEquals(1f, bounds.scale, 0.001f)
        assertEquals(0f, bounds.left, 0.01f)
        assertEquals(-500f, bounds.top, 0.01f)

        val fullCard = GlassBackdropCropMath.computeVisibleSourceRect(
            srcWidth = 1000f,
            srcHeight = 2000f,
            dstWidth = 1000f,
            dstHeight = 1000f,
            cardLeft = 0f,
            cardTop = 0f,
            cardWidth = 1000f,
            cardHeight = 1000f
        )!!
        assertEquals(500f, fullCard.top, 0.01f)
        assertEquals(1500f, fullCard.bottom, 0.01f)
    }

    @Test
    fun scaleAndOffsetTransformMatchesGraphicsLayerTranslationAndClamping() {
        val bounds = GlassBackdropCropMath.computeTransformedBounds(
            srcWidth = 500f,
            srcHeight = 1000f,
            dstWidth = 1000f,
            dstHeight = 2000f,
            wallpaperScale = 1.5f,
            offsetX = 0.4f,
            offsetY = -0.2f
        )!!
        // baseScale = 2.0, totalScale = 3.0, width = 1500, height = 3000
        // tx = 0.4 * 1000 * 0.25 = 100, ty = -0.2 * 2000 * 0.25 = -100
        assertEquals(3.0f, bounds.scale, 0.001f)
        assertEquals(-150f, bounds.left, 0.01f)
        assertEquals(-600f, bounds.top, 0.01f)

        // Clamped out-of-range scale/offset
        val clamped = GlassBackdropCropMath.computeTransformedBounds(
            srcWidth = 500f,
            srcHeight = 1000f,
            dstWidth = 1000f,
            dstHeight = 2000f,
            wallpaperScale = 5.0f,
            offsetX = 3.0f,
            offsetY = -4.0f
        )!!
        assertEquals(4.0f, clamped.scale, 0.001f)
        assertEquals(-250f, clamped.left, 0.01f) // (1000-2000)/2 + 1*1000*0.25 = -500 + 250
        assertEquals(-1500f, clamped.top, 0.01f) // (2000-4000)/2 - 1*2000*0.25 = -1000 - 500
    }
}
