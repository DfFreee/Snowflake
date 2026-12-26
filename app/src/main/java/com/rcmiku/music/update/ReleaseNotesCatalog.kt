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

    const val CURRENT_VERSION_CODE: Int = 27
    const val CURRENT_VERSION_NAME: String = "1.5.4"

    val currentNotes: ReleaseNoteEntry = ReleaseNoteEntry(
        versionCode = CURRENT_VERSION_CODE,
        versionName = CURRENT_VERSION_NAME,
        title = "Snowflake v$CURRENT_VERSION_NAME 更新内容",
        highlights = listOf(
            "桌面小组件焕新为 3 套旗舰视觉风格：跟随应用主题（零权限感知手机壁纸明暗色调与液态玻璃折射质感）/ 封面柔雾（真·专辑封面强高斯云雾底）/ 自定义图片（新增背景模糊度 0%–100% 滑块）；旧版透明风格自动无损迁移，不透明度解锁完整 0% ~ 100%",
            "小组件自定义图片采用三重防拉伸架构（等比 centerCrop + 高清原图按焦点动态裁切 + 响应缩放重绘），设置页支持 4×2 / 4×1 / 2×2 交互式预览、双指缩放、单指拖动构图与重置居中",
            "播放页升级为网易云式单按钮三态播放模式（列表循环 → 随机播放 → 单曲循环）并采用黄金五键对称布局，播放队列顶栏同步合并为带文字的单按钮",
            "B 站换源搜索扩容至 25 条/页并支持翻页、快捷词条、原曲优先排序与粘贴 BV 号直达",
            "修复歌词页自动滚动被自身动画打断及反复弹出「回到当前」的问题，补齐边界保护",
            "完成底层模块化拆分、网络与 UI 契约测试及内部命名规范整理，整体运行更稳健"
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
