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

    const val CURRENT_VERSION_CODE: Int = 30
    const val CURRENT_VERSION_NAME: String = "1.5.7"

    val currentNotes: ReleaseNoteEntry = ReleaseNoteEntry(
        versionCode = CURRENT_VERSION_CODE,
        versionName = CURRENT_VERSION_NAME,
        title = "Snowflake v$CURRENT_VERSION_NAME 更新内容",
        highlights = listOf(
            "心动模式全面升级：听歌剩最后 5 首时自动无缝续拉下一批新推荐，不再永远循环同一批歌",
            "新歌与红心老歌智能打散并按 2:1 穿插排布，重进时自动轮换种子（正在听红心歌时保留当前曲不强切、从下一首开始焕然一新）",
            "记住最近实际听过的 150 首心动曲目和 15 个种子（重启不丢，未播到的歌曲绝不白占名额），小歌单自动降权补齐不出现空列表",
            "修复从「我的」页进入心动模式后标识丢失、碎心不生效的问题，三个入口体验完全一致",
            "听歌统计 Top 20 支持「按时长 / 按次数」一键切换，榜单精确到秒并把当前排序项放在首位，同时自动合并大小写不同的 B 站记录",
            "听歌计时全面改用更准的分段计时：静音或媒体音量为 0 时不再计入时长，切歌与退后台结算更准确"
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
