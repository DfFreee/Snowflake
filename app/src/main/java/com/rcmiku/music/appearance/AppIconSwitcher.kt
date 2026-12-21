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
    CATGIRL(
        aliasClassName = "com.rcmiku.music.launcher.CatgirlLauncherAlias",
        label = "雪花猫娘",
        subtitle = "天蓝音符星芒",
        defaultEnabled = true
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
 * Snowflake's two launcher activity-aliases without killing the app or leaving zero launchers.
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
        return AppIconStyle.CATGIRL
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
