package com.rcmiku.music.appearance

import android.content.pm.PackageManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppIconSwitcherTest {

    @Test
    fun switchPlanAlwaysEnablesTargetBeforeDisablingAllOthers() {
        for (target in AppIconStyle.entries) {
            val plan = AppIconSwitcher.buildSwitchPlan(target)
            assertEquals(3, plan.size)
            assertEquals(target.aliasClassName, plan.first().aliasClassName)
            assertTrue(plan.first().enable)
            val rest = plan.drop(1)
            assertTrue(rest.none { it.enable })
            assertEquals(
                AppIconStyle.entries.filter { it != target }.map { it.aliasClassName }.toSet(),
                rest.map { it.aliasClassName }.toSet()
            )
        }
    }

    @Test
    fun resolvesCurrentStyleFromPackageManagerStates() {
        assertEquals(
            AppIconStyle.DOODLE_CATGIRL,
            AppIconSwitcher.resolveCurrentStyle(
                mapOf(
                    AppIconStyle.DOODLE_CATGIRL to PackageManager.COMPONENT_ENABLED_STATE_DEFAULT,
                    AppIconStyle.COLLAR_CATGIRL to PackageManager.COMPONENT_ENABLED_STATE_DEFAULT,
                    AppIconStyle.MINIMAL_SNOWFLAKE to PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
                )
            )
        )

        assertEquals(
            AppIconStyle.COLLAR_CATGIRL,
            AppIconSwitcher.resolveCurrentStyle(
                mapOf(
                    AppIconStyle.DOODLE_CATGIRL to PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    AppIconStyle.COLLAR_CATGIRL to PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                    AppIconStyle.MINIMAL_SNOWFLAKE to PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                )
            )
        )

        assertEquals(
            AppIconStyle.MINIMAL_SNOWFLAKE,
            AppIconSwitcher.resolveCurrentStyle(
                mapOf(
                    AppIconStyle.DOODLE_CATGIRL to PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    AppIconStyle.COLLAR_CATGIRL to PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    AppIconStyle.MINIMAL_SNOWFLAKE to PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                )
            )
        )
    }

    @Test
    fun preservesV112DefaultAliasForSeamlessUpgradeAndUniqueThreeAliases() {
        assertEquals(3, AppIconStyle.entries.size)
        assertEquals(3, AppIconStyle.entries.map { it.aliasClassName }.toSet().size)
        assertEquals(1, AppIconStyle.entries.count { it.defaultEnabled })
        assertTrue(AppIconStyle.DOODLE_CATGIRL.defaultEnabled)
        assertEquals(
            "com.rcmiku.music.launcher.CatgirlLauncherAlias",
            AppIconStyle.DOODLE_CATGIRL.aliasClassName
        )
        assertFalse(AppIconStyle.COLLAR_CATGIRL.defaultEnabled)
        assertFalse(AppIconStyle.MINIMAL_SNOWFLAKE.defaultEnabled)
    }
}
