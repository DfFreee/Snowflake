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

    const val CURRENT_VERSION_CODE: Int = 28
    const val CURRENT_VERSION_NAME: String = "1.5.5"

    val currentNotes: ReleaseNoteEntry = ReleaseNoteEntry(
        versionCode = CURRENT_VERSION_CODE,
        versionName = CURRENT_VERSION_NAME,
        title = "Snowflake v$CURRENT_VERSION_NAME 更新内容",
        highlights = listOf(
            "播放页右上角更多菜单新增「歌曲信息」，可直接查看当前正在播放歌曲的音源、格式、采样率（精准保留 44.1 kHz 等小数）、码率、声道、位深与时长，缺少的信息会如实显示「未知」",
            "歌曲缓存上限支持自定义数值，不再局限于 2 GB：可自由切换 GB / MB 输入（支持一位小数，最高 64 GB），同时展示已用缓存与手机剩余可用空间；调小上限前会先提示预计自动清理的空间，避免误删",
            "「提取音轨」里的视频预览画面会根据视频原本的横屏或竖屏比例自动适配，不再出现黑边或比例拉扯",
            "重新调整了与其他软件的音频避让逻辑（参考网易云音乐体验）：手动暂停后看视频再退出不会突然自己播放；刷视频等长期抢占声音时暂停后不再自动续播，微信语音等短暂打断结束仍会自动恢复；同时拉长检测防抖，减少打开某些网页时莫名暂停音乐的情况"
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
