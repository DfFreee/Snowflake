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
            "歌单详情页与本地音乐页新增一键「定位当前歌曲」，自动清除临时搜索筛选并柔和突出高亮正在播放的行",
            "本地音乐新增文件夹管理（默认自动屏蔽手机录音目录）、单曲/多选「仅从曲库隐藏」或调用系统确认彻底删除，以及文件夹一键连播",
            "新增零依赖原生「从视频无损提取音频」小工具，支持常见的 AAC / Opus 等音轨直接剥离入库 Music/Snowflake",
            "修复跟随封面模式下切歌背景短暂透明透出下层页面的问题，同时修复首次进入「我的」页错滚到底部",
            "播放队列拖动排序去抖动并新增直观单曲移出按钮；关闭「其他软件出声自动暂停」时同步释放音频焦点控制",
            "优化设置页三语种歌词字体副标题防截断显示"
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
