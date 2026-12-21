package com.rcmiku.music.appearance

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

enum class AppIconStyle(
    val aliasClassName: String,
    val label: String,
    val subtitle: String,
    val defaultEnabled: Boolean
) {
    /**
     * Reuses the existing V1.1.2 default alias name so in-place upgrades to V1.1.3
     * seamlessly swap the home-screen icon without losing the user's shortcut.
     */
    DOODLE_CATGIRL(
        aliasClassName = "com.rcmiku.music.launcher.CatgirlLauncherAlias",
        label = "萌袖涂鸦",
        subtitle = "纯白铅笔风",
        defaultEnabled = true
    ),
    COLLAR_CATGIRL(
        aliasClassName = "com.rcmiku.music.launcher.CollarCatgirlLauncherAlias",
        label = "治愈揪领",
        subtitle = "冰蓝柔光头像",
        defaultEnabled = false
    ),
    MINIMAL_SNOWFLAKE(
        aliasClassName = "com.rcmiku.music.launcher.MinimalLauncherAlias",
        label = "简约雪花",
        subtitle = "浅蓝圆滑雪花",
        defaultEnabled = false
    )
}

/**
 * Pure switch-plan calculator & Android PackageManager driver for toggling between
 * Snowflake's three launcher activity-aliases without killing the app or leaving zero launchers.
 */
object AppIconSwitcher {

    data class AliasUpdateOp(
        val aliasClassName: String,
        val enable: Boolean
    )

    /**
     * Always emits the target ENABLE operation FIRST, followed by DISABLE operations for every
     * other alias so Android never observes zero active LAUNCHER entry points.
     */
    fun buildSwitchPlan(target: AppIconStyle): List<AliasUpdateOp> {
        val enableOp = AliasUpdateOp(target.aliasClassName, enable = true)
        val disableOps = AppIconStyle.entries
            .filter { it != target }
            .map { AliasUpdateOp(it.aliasClassName, enable = false) }
        return listOf(enableOp) + disableOps
    }

    fun resolveCurrentStyle(enabledStates: Map<AppIconStyle, Int>): AppIconStyle {
        for (style in AppIconStyle.entries) {
            when (enabledStates[style]) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> return style
                PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> if (style.defaultEnabled) return style
            }
        }
        return AppIconStyle.DOODLE_CATGIRL
    }

    fun getCurrentStyle(context: Context): AppIconStyle {
        val pm = context.packageManager
        val states = AppIconStyle.entries.associateWith { style ->
            runCatching {
                pm.getComponentEnabledSetting(ComponentName(context, style.aliasClassName))
            }.getOrDefault(PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)
        }
        return resolveCurrentStyle(states)
    }

    fun switchTo(context: Context, target: AppIconStyle): Boolean {
        val pm = context.packageManager
        return runCatching {
            val plan = buildSwitchPlan(target)
            for (op in plan) {
                val component = ComponentName(context, op.aliasClassName)
                val newState = if (op.enable) {
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                } else {
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                }
                pm.setComponentEnabledSetting(
                    component,
                    newState,
                    PackageManager.DONT_KILL_APP
                )
            }
        }.isSuccess
    }
}
