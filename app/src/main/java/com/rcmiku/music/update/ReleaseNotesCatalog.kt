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

    const val CURRENT_VERSION_CODE: Int = 26
    const val CURRENT_VERSION_NAME: String = "1.5.3"

    val currentNotes: ReleaseNoteEntry = ReleaseNoteEntry(
        versionCode = CURRENT_VERSION_CODE,
        versionName = CURRENT_VERSION_NAME,
        title = "Snowflake v$CURRENT_VERSION_NAME 更新内容",
        highlights = listOf(
            "独立高速「从视频提取音频」工具页：底层直通加速 + 零拷贝封包（速度提升 10~30 倍），支持多音轨选择、片段截取、顺手配封面与提取后立即播放",
            "歌单与本地音乐新增「继续播放：上次播放位置」卡片条，支持一键回到上次位置并呼吸闪烁提醒",
            "定位当前播放歌曲改为仅目标行柔和脉冲闪两下（整屏稳如磐石）；不在当前歌单时可一键「前往所在歌单 / 本地音乐」并自动定位",
            "本地音乐新增自定义歌曲封面（支持裁剪 512px 方图，实时同步至播放页、歌词页、灵动岛、锁屏与桌面小组件）",
            "本地音乐文件夹管理（默认自动屏蔽手机录音目录）、单曲/多选仅隐藏或系统确认删除，以及文件夹一键连播",
            "修复跟随封面模式切歌背景短暂透明、首次进入「我的」页错滚到底部、播放队列拖动抖动并同步释放音频焦点"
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
