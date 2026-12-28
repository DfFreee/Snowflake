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

    const val CURRENT_VERSION_CODE: Int = 29
    const val CURRENT_VERSION_NAME: String = "1.5.6"

    val currentNotes: ReleaseNoteEntry = ReleaseNoteEntry(
        versionCode = CURRENT_VERSION_CODE,
        versionName = CURRENT_VERSION_NAME,
        title = "Snowflake v$CURRENT_VERSION_NAME 更新内容",
        highlights = listOf(
            "B 站多 P 视频支持完整选集：搜索页和换源弹窗点击多 P 视频时弹出清爽的「选择分 P」窗口（单 P 仍一键秒播不打扰），支持「全部连播（加入队列）」、15 P 以上自动出现筛选框、播放页一键切换分 P，还能按单个分 P 独立收藏进「我喜欢的音乐」",
            "恢复「听歌时被 B 站、抖音视频打断，看完退出自动续播」，同时死守「看视频前手动暂停绝不突然自己播放」；并在设置 → 播放与音源新增「外部播完自动恢复播放」子开关，可按需开启或关闭",
            "延续并保留了网页空音频防误暂停、歌单简介脏字符清洗与深浅壁纸高对比大标题修复",
            "支持系统杀后台后直接点桌面小组件原地复活续播，不再点死无反应"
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
