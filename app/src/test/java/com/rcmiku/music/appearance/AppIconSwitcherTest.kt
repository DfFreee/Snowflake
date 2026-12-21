package com.rcmiku.music.appearance

import android.content.pm.PackageManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppIconSwitcherTest {

    @Test
    fun switchPlanAlwaysEnablesTargetBeforeDisablingOthers() {
        val toMinimal = AppIconSwitcher.buildSwitchPlan(AppIconStyle.MINIMAL_SNOWFLAKE)
        assertEquals(2, toMinimal.size)
        assertEquals(AppIconStyle.MINIMAL_SNOWFLAKE.aliasClassName, toMinimal[0].aliasClassName)
        assertTrue(toMinimal[0].enable)
        assertEquals(AppIconStyle.CATGIRL.aliasClassName, toMinimal[1].aliasClassName)
        assertFalse(toMinimal[1].enable)

        val toCatgirl = AppIconSwitcher.buildSwitchPlan(AppIconStyle.CATGIRL)
        assertEquals(2, toCatgirl.size)
        assertEquals(AppIconStyle.CATGIRL.aliasClassName, toCatgirl[0].aliasClassName)
        assertTrue(toCatgirl[0].enable)
        assertEquals(AppIconStyle.MINIMAL_SNOWFLAKE.aliasClassName, toCatgirl[1].aliasClassName)
        assertFalse(toCatgirl[1].enable)
    }

    @Test
    fun resolvesCurrentStyleFromPackageManagerStates() {
        // Default manifest state: CATGIRL enabled by default, MINIMAL disabled
        assertEquals(
            AppIconStyle.CATGIRL,
            AppIconSwitcher.resolveCurrentStyle(
                mapOf(
                    AppIconStyle.CATGIRL to PackageManager.COMPONENT_ENABLED_STATE_DEFAULT,
                    AppIconStyle.MINIMAL_SNOWFLAKE to PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
                )
            )
        )

        // Explicitly switched to MINIMAL
        assertEquals(
            AppIconStyle.MINIMAL_SNOWFLAKE,
            AppIconSwitcher.resolveCurrentStyle(
                mapOf(
                    AppIconStyle.CATGIRL to PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    AppIconStyle.MINIMAL_SNOWFLAKE to PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                )
            )
        )

        // Explicitly switched back to CATGIRL
        assertEquals(
            AppIconStyle.CATGIRL,
            AppIconSwitcher.resolveCurrentStyle(
                mapOf(
                    AppIconStyle.CATGIRL to PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                    AppIconStyle.MINIMAL_SNOWFLAKE to PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                )
            )
        )
    }

    @Test
    fun aliasNamesAreDistinctAndOnlyCatgirlIsDefaultEnabled() {
        assertEquals(1, AppIconStyle.entries.count { it.defaultEnabled })
        assertTrue(AppIconStyle.CATGIRL.defaultEnabled)
        assertFalse(AppIconStyle.MINIMAL_SNOWFLAKE.defaultEnabled)
        assertEquals(2, AppIconStyle.entries.map { it.aliasClassName }.toSet().size)
    }
}
