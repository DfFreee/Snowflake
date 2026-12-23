package com.rcmiku.music.update

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleaseNotesTriggerPolicyTest {

    @Test
    fun freshInstallNeverShowsWhatsNewDialog() {
        assertFalse(
            ReleaseNotesCatalog.shouldShowWhatsNewDialog(
                currentVersionCode = 25,
                lastSeenVersionCode = -1,
                firstInstallTimeMs = 1_000_000L,
                lastUpdateTimeMs = 1_000_000L,
                hasExistingUserData = false
            )
        )
    }

    @Test
    fun upgradeFromEarlierRecordedVersionShowsOnceThenNeverRepeats() {
        assertTrue(
            ReleaseNotesCatalog.shouldShowWhatsNewDialog(
                currentVersionCode = 25,
                lastSeenVersionCode = 24,
                firstInstallTimeMs = 1_000_000L,
                lastUpdateTimeMs = 2_000_000L,
                hasExistingUserData = true
            )
        )
        assertFalse(
            ReleaseNotesCatalog.shouldShowWhatsNewDialog(
                currentVersionCode = 25,
                lastSeenVersionCode = 25,
                firstInstallTimeMs = 1_000_000L,
                lastUpdateTimeMs = 2_000_000L,
                hasExistingUserData = true
            )
        )
        // Future version 26 triggers again cleanly
        assertTrue(
            ReleaseNotesCatalog.shouldShowWhatsNewDialog(
                currentVersionCode = 26,
                lastSeenVersionCode = 25,
                firstInstallTimeMs = 1_000_000L,
                lastUpdateTimeMs = 3_000_000L,
                hasExistingUserData = true
            )
        )
    }

    @Test
    fun upgradeFromLegacyVersionWithoutSavedKeyStillShowsDialog() {
        assertTrue(
            ReleaseNotesCatalog.shouldShowWhatsNewDialog(
                currentVersionCode = 25,
                lastSeenVersionCode = -1,
                firstInstallTimeMs = 1_000_000L,
                lastUpdateTimeMs = 5_000_000L,
                hasExistingUserData = false
            )
        )
        assertTrue(
            ReleaseNotesCatalog.shouldShowWhatsNewDialog(
                currentVersionCode = 25,
                lastSeenVersionCode = -1,
                firstInstallTimeMs = 1_000_000L,
                lastUpdateTimeMs = 1_000_000L,
                hasExistingUserData = true
            )
        )
    }
}
