package com.rcmiku.music.update

data class ReleaseNoteEntry(
    val versionCode: Int,
    val versionName: String,
    val title: String,
    val highlights: List<String>
)

/**
 * Centralized in-app What's New catalog and pure upgrade-trigger policy.
 */
object ReleaseNotesCatalog {

    const val CURRENT_VERSION_CODE: Int = 25
    const val CURRENT_VERSION_NAME: String = "1.5.2"

    val currentNotes: ReleaseNoteEntry = ReleaseNoteEntry(
        versionCode = CURRENT_VERSION_CODE,
        versionName = CURRENT_VERSION_NAME,
        title = "Snowflake v$CURRENT_VERSION_NAME 更新内容",
        highlights = listOf(
            "支持中文 / 英文 / 日韩三语种独立自定义歌词字体，全屏歌词、悬浮歌词与灵动岛同步生效",
            "桌面悬浮歌词升级为按当前唱到的字精准平滑追字滚动，告别匀速跑马灯与省略号",
            "恢复播放页、歌词页与队列页之间的封面共享飞入动画，并优化歌词页顶栏为紧凑 28dp 圆钮",
            "「我喜欢的音乐」中的 B 站收藏改为按真实收藏时间与网易云混排，不再强制置顶",
            "修复歌词时间校准滞后与灵动岛不同步，支持长按歌词一键秒对齐当前进度"
        )
    )

    /**
     * Pure trigger rule ensuring:
     * - Brand-new installs NEVER get interrupted by a What's New dialog (silently record versionCode).
     * - Upgrades from any earlier version show the dialog exactly once.
     * - Re-opening the same version never repeats the dialog.
     */
    fun shouldShowWhatsNewDialog(
        currentVersionCode: Int,
        lastSeenVersionCode: Int,
        firstInstallTimeMs: Long,
        lastUpdateTimeMs: Long,
        hasExistingUserData: Boolean
    ): Boolean {
        if (lastSeenVersionCode >= currentVersionCode) return false
        if (lastSeenVersionCode in 1 until currentVersionCode) return true
        // lastSeenVersionCode <= 0 (never recorded yet, e.g., upgrading from <= v1.5.1 or fresh install)
        val isUpgrade = lastUpdateTimeMs > firstInstallTimeMs || hasExistingUserData
        return isUpgrade
    }
}
