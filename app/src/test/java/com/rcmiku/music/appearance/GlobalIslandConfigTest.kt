package com.rcmiku.music.appearance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GlobalIslandConfigTest {

    @Test
    fun transientOverlayHiddenWhenIdleOrDisabledOrLandscape() {
        // Hidden when disabled or missing overlay permission
        assertFalse(
            GlobalIslandConfigRules.shouldShowOverlay(
                enabled = false,
                hasOverlayPermission = true,
                isLandscape = false,
                hideInLandscape = true,
                isRecognizing = false,
                isMatchedShowing = false,
                isTrackFlashActive = true,
                isExpanded = false
            )
        )
        assertFalse(
            GlobalIslandConfigRules.shouldShowOverlay(
                enabled = true,
                hasOverlayPermission = false,
                isLandscape = false,
                hideInLandscape = true,
                isRecognizing = true,
                isMatchedShowing = false,
                isTrackFlashActive = false,
                isExpanded = false
            )
        )

        // 100% invisible when idle (no flash, no expanded card, no recognize)
        assertFalse(
            GlobalIslandConfigRules.shouldShowOverlay(
                enabled = true,
                hasOverlayPermission = true,
                isLandscape = false,
                hideInLandscape = true,
                isRecognizing = false,
                isMatchedShowing = false,
                isTrackFlashActive = false,
                isExpanded = false
            )
        )

        // Suppressed in landscape when hideInLandscape is enabled
        assertFalse(
            GlobalIslandConfigRules.shouldShowOverlay(
                enabled = true,
                hasOverlayPermission = true,
                isLandscape = true,
                hideInLandscape = true,
                isRecognizing = true,
                isMatchedShowing = true,
                isTrackFlashActive = true,
                isExpanded = true
            )
        )

        // Allowed in landscape if user explicitly disabled landscape suppression
        assertTrue(
            GlobalIslandConfigRules.shouldShowOverlay(
                enabled = true,
                hasOverlayPermission = true,
                isLandscape = true,
                hideInLandscape = false,
                isRecognizing = false,
                isMatchedShowing = false,
                isTrackFlashActive = true,
                isExpanded = false
            )
        )
    }

    @Test
    fun enforces4sFlash15sExpandedAnd6sMatchTimeouts() {
        assertEquals(
            4_000L,
            GlobalIslandConfigRules.remainingTimeoutMs(
                isExpanded = false,
                isMatchedShowing = false,
                isTrackFlashActive = true
            )
        )
        assertEquals(
            15_000L,
            GlobalIslandConfigRules.remainingTimeoutMs(
                isExpanded = true,
                isMatchedShowing = false,
                isTrackFlashActive = false
            )
        )
        assertEquals(
            6_000L,
            GlobalIslandConfigRules.remainingTimeoutMs(
                isExpanded = false,
                isMatchedShowing = true,
                isTrackFlashActive = false
            )
        )
        assertNull(
            GlobalIslandConfigRules.remainingTimeoutMs(
                isExpanded = false,
                isMatchedShowing = false,
                isTrackFlashActive = false
            )
        )
    }

    @Test
    fun protectsExpandedCardWith250msOutsideTouchLock() {
        assertFalse(
            GlobalIslandConfigRules.canDismissOnOutsideTouch(
                isExpanded = false,
                expandedAtElapsedMs = 1_000L,
                nowElapsedMs = 5_000L
            )
        )
        // Immediately after tap-to-expand: ignore ACTION_OUTSIDE
        assertFalse(
            GlobalIslandConfigRules.canDismissOnOutsideTouch(
                isExpanded = true,
                expandedAtElapsedMs = 1_000L,
                nowElapsedMs = 1_249L
            )
        )
        // After 250ms lock window: allow dismissal
        assertTrue(
            GlobalIslandConfigRules.canDismissOnOutsideTouch(
                isExpanded = true,
                expandedAtElapsedMs = 1_000L,
                nowElapsedMs = 1_250L
            )
        )
    }

    @Test
    fun exitAnimationConstantsAndAntiRaceDetachCancellation() {
        assertEquals(215L, GlobalIslandConfigRules.EXIT_ANIMATION_MS)
        assertEquals(190, GlobalIslandConfigRules.EXIT_TWEEN_MS)
        assertTrue(GlobalIslandConfigRules.EXIT_ANIMATION_MS >= GlobalIslandConfigRules.EXIT_TWEEN_MS.toLong())

        // New event arriving while exit detach is pending cancels detach
        assertTrue(
            GlobalIslandConfigRules.shouldCancelPendingDetach(
                hasPendingDetach = true,
                shouldShowNow = true
            )
        )
        // No cancellation needed if no detach pending or still hidden
        assertFalse(
            GlobalIslandConfigRules.shouldCancelPendingDetach(
                hasPendingDetach = false,
                shouldShowNow = true
            )
        )
        assertFalse(
            GlobalIslandConfigRules.shouldCancelPendingDetach(
                hasPendingDetach = true,
                shouldShowNow = false
            )
        )
    }

    @Test
    fun enforcesFixedTwoTierStaticWindowHeights() {
        assertEquals(104, GlobalIslandConfigRules.COMPACT_WINDOW_HEIGHT_DP)
        assertEquals(236, GlobalIslandConfigRules.EXPANDED_WINDOW_HEIGHT_DP)
        assertTrue(GlobalIslandConfigRules.COMPACT_WINDOW_HEIGHT_DP < GlobalIslandConfigRules.EXPANDED_WINDOW_HEIGHT_DP)
        assertEquals(104, GlobalIslandConfigRules.windowHeightDp(isExpanded = false))
        assertEquals(236, GlobalIslandConfigRules.windowHeightDp(isExpanded = true))
    }
}
