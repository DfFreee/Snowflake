# Snowflake

轻量化 Android 原生 Google Material 3 音乐播放器，基于上游开源项目 [kid-depress/Mooic](https://github.com/kid-depress/Mooic) 二次开发，保留 GPLv3 开源协议与全部既有核心能力。

## 工程信息（M1 基线）

- 应用显示名：`Snowflake`
- 包名（`applicationId`）：`com.snowflake.music`（Debug 构建为 `com.snowflake.music.debug`）
- SDK 基线：`minSdk = 26` / `compileSdk = 36` / `targetSdk = 36`
- 图标：原生矢量极简六角几何雪花 Adaptive Icon（含 Android 13–16 Monochrome 主题图标层）

## 开源许可与致谢

本项目遵循 [GNU General Public License v3.0 (GPLv3)](./LICENSE)。

特别致谢上游项目及依赖库：

- [Mooic](https://github.com/kid-depress/Mooic) — 上游基础工程与 `:ncmapi` 直连实现（上游提交 `e548964`）
- [NeteaseCloudMusic-Audio-Recognize-Reverse](https://github.com/XiaoMengXinX/NeteaseCloudMusic-Audio-Recognize-Reverse) — `shazam_v2` / AFP 纯算法音频指纹与匹配协议参考（GPLv3，纯 Kotlin 移植）
- [JetMelo](https://github.com/rcmiku/JetMelo)
- [api-enhanced](https://github.com/NeteaseCloudMusicApiEnhanced/api-enhanced)
- [InnerTune](https://github.com/z-huang/InnerTune)
- [Media3](https://developer.android.com/media/media3) / [Jetpack Compose](https://developer.android.com/compose) / [Ktor](https://ktor.io/) / [Coil](https://coil-kt.github.io/coil/) / [Protobuf](https://protobuf.dev/) / [Reorderable](https://github.com/Calvin-LL/Reorderable) / [KSP](https://github.com/google/ksp)

## 免责声明

本软件与网易云音乐、杭州网易云音乐科技有限公司及其任何关联公司不存在隶属、资助、授权或认可关系。仅供个人学习与交流使用，请勿用于商业用途。
