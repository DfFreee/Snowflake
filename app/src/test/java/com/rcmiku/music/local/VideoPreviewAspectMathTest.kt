package com.rcmiku.music.local

import org.junit.Assert.assertEquals
import org.junit.Test

class VideoPreviewAspectMathTest {

    @Test
    fun computesTrueDisplayAspectForLandscapeSquarePortraitUltrawide() {
        assertEquals(16f / 9f, VideoPreviewAspectMath.computeDisplayAspectRatio(1920, 1080), 0.001f)
        assertEquals(1f, VideoPreviewAspectMath.computeDisplayAspectRatio(1080, 1080), 0.001f)
        assertEquals(9f / 16f, VideoPreviewAspectMath.computeDisplayAspectRatio(1080, 1920), 0.001f)
        assertEquals(21f / 9f, VideoPreviewAspectMath.computeDisplayAspectRatio(2520, 1080), 0.001f)
    }

    @Test
    fun swapsDimensionsForQuarterTurnRotationsAndHandlesSarAndInvalidMetadata() {
        // 1920x1080 with 90 / 270 / -90 rotation -> vertical 9:16
        assertEquals(9f / 16f, VideoPreviewAspectMath.computeDisplayAspectRatio(1920, 1080, rotationDegrees = 90), 0.001f)
        assertEquals(9f / 16f, VideoPreviewAspectMath.computeDisplayAspectRatio(1920, 1080, rotationDegrees = 270), 0.001f)
        assertEquals(9f / 16f, VideoPreviewAspectMath.computeDisplayAspectRatio(1920, 1080, rotationDegrees = -90), 0.001f)
        assertEquals(16f / 9f, VideoPreviewAspectMath.computeDisplayAspectRatio(1920, 1080, rotationDegrees = 180), 0.001f)

        // Non-1.0 pixelWidthHeightRatio (SAR)
        assertEquals(1.5f, VideoPreviewAspectMath.computeDisplayAspectRatio(720, 720, pixelWidthHeightRatio = 1.5f), 0.001f)
        assertEquals(1f, VideoPreviewAspectMath.computeDisplayAspectRatio(720, 720, pixelWidthHeightRatio = 0f), 0.001f)
        assertEquals(1f, VideoPreviewAspectMath.computeDisplayAspectRatio(720, 720, pixelWidthHeightRatio = Float.NaN), 0.001f)

        // Invalid / zero dimensions -> fallback to 16:9
        assertEquals(VideoPreviewAspectMath.DEFAULT_ASPECT_RATIO, VideoPreviewAspectMath.computeDisplayAspectRatio(0, 1080), 0.001f)
        assertEquals(VideoPreviewAspectMath.DEFAULT_ASPECT_RATIO, VideoPreviewAspectMath.computeDisplayAspectRatio(1920, -1), 0.001f)

        // Extreme metadata clamped into [0.45f, 2.5f]
        assertEquals(VideoPreviewAspectMath.MIN_ASPECT_RATIO, VideoPreviewAspectMath.computeDisplayAspectRatio(100, 1000), 0.001f)
        assertEquals(VideoPreviewAspectMath.MAX_ASPECT_RATIO, VideoPreviewAspectMath.computeDisplayAspectRatio(5000, 500), 0.001f)
    }

    @Test
    fun fitsContainerTightlyForLandscapeSquareAndCapsTallPortraitHeight() {
        val landscape = VideoPreviewAspectMath.computeAdaptivePreviewSize(
            maxWidthDp = 320f,
            maxHeightDp = 360f,
            aspectRatio = 16f / 9f
        )
        assertEquals(320f, landscape.widthDp, 0.01f)
        assertEquals(180f, landscape.heightDp, 0.01f)

        val square = VideoPreviewAspectMath.computeAdaptivePreviewSize(
            maxWidthDp = 320f,
            maxHeightDp = 360f,
            aspectRatio = 1f
        )
        assertEquals(320f, square.widthDp, 0.01f)
        assertEquals(320f, square.heightDp, 0.01f)

        val portrait = VideoPreviewAspectMath.computeAdaptivePreviewSize(
            maxWidthDp = 320f,
            maxHeightDp = 360f,
            aspectRatio = 9f / 16f
        )
        assertEquals(360f, portrait.heightDp, 0.01f)
        assertEquals(202.5f, portrait.widthDp, 0.01f)

        val ultrawide = VideoPreviewAspectMath.computeAdaptivePreviewSize(
            maxWidthDp = 350f,
            maxHeightDp = 360f,
            aspectRatio = 21f / 9f
        )
        assertEquals(350f, ultrawide.widthDp, 0.01f)
        assertEquals(150f, ultrawide.heightDp, 0.01f)
    }
}
