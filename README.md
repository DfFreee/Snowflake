# Snowflake

> **免责声明 / Disclaimer**
>
> 本项目与网易云音乐（NetEase Cloud Music）及其关联公司无任何隶属、资助、授权或认可关系。
> Snowflake 仅供个人学习 Kotlin、Jetpack Compose、Media3 与 Android 16 原生开发技术交流使用，**严禁用于任何商业用途**。
> 请尊重音乐创作者版权，支持正版音乐。

Snowflake 是一款轻量化、零社交臃肿的 Android 原生 **Google Material 3** 音乐播放器，直连网易云接口（无需自建 Node.js 服务），面向 Android 16（API 36）深度打磨，兼顾 120Hz 丝滑手感、极简视觉美学与完整听歌体验。

---

## 核心特性

- **直连网易云 API（`:ncmapi`）**：内置纯 Kotlin `eapi` / `weapi` 请求与 Cookie 管理，无需额外部署 Node.js 服务。
- **扫码登录 & 网页登录**：默认本地 ZXing 渲染高对比二维码（支持 `801/802/803/800` 状态机），提供一键保存二维码至相册与跳转网易云客户端辅助扫码。
- **心动模式（Intelligence Mode）**：首页快捷卡片与「我喜欢的音乐」歌单页双入口，自动拉取心动推荐流并标记播放态。
- **碎心「不感兴趣」强过滤闭环**：
  - 统一碎心（`HeartBroken`）图标直达播放页、三点菜单、瞬时灵动提醒与 **系统媒体通知 / 锁屏控制卡片**；
  - 写入 DataStore 本地黑名单并异步上报网易云（心动模式同步报 `fmTrash`），推荐流与心动流实时强过滤 + 立即移除切歌 + 3 秒撤销；
  - 独立「屏蔽歌曲管理」二级页，支持搜索、排序、多选批量恢复与清空二次确认。
- **逐字歌词（YRC / LRC）**：接入 `/api/song/lyric/v1`，自研 `YrcParser` 支持逐字扫光插值、翻译/罗马音切换与无 YRC 无感降级。
- **本地音频扫描与在线混播**：基于 `MediaStore` 支持 FLAC / WAV / MP3 / AAC / M4A / OGG / OPUS，支持按全部/歌手/专辑/文件夹浏览、同名 `.lrc`（UTF-8/GBK）及内嵌歌词读取，在线与本地 `local:<id>` 严格隔离、同一队列无缝混播。
- **纯 Kotlin 听歌识曲（`shazam_v2` / AFP）**：零 NDK/WASM 运行时负担，支持 **麦克风** 与 **Android 16 手机内录（`AudioPlaybackCapture`）** 双音源、3s/6s/9s/12s 渐进匹配与识别历史持久化。
- **120Hz 预模糊玻璃 & 交互式全屏壁纸裁剪**：
  - 默认「丝滑凝光」降采样离线预模糊引擎（绕开实时全屏离屏模糊，保留可选 `REALTIME_HAZE` 模式）；
  - 三种全局背景（随封面流光 / 自定义图片 / 纯净 M3），内置 `WallpaperCropScreen` 全屏手势平移/双指捏合裁剪与亮度可读性自动遮罩。
- **瞬时灵动提醒（Floating Dynamic Island）**：
  - 主设置页一级入口开关，平时 100% 隐身零遮挡，仅在切歌（4 秒自动收起）或后台内录识曲时于挖孔下方弹出；
  - 采用两档静态定高（`104dp / 236dp`）+ GPU `graphicsLayer` 动画，零 `WindowManager` 逐帧重排卡顿，支持上滑扫走、点按展开（含实时歌词与播控）、横屏免打扰。
- **耳机断联三重防社死自动暂停**：结合 `setHandleAudioBecomingNoisy(true)`、音频焦点、`ACTION_AUDIO_BECOMING_NOISY` 广播及 `AudioDeviceCallback` 外接耳机断开监听，防止蓝牙/有线/USB-C 耳机断开时突然外放。
- **3 套应用图标随心切换**：外观页内置 `activity-alias` 一键无缝切换（萌袖涂鸦猫娘 / 治愈揪领猫娘 / 简约圆滑雪花），无需重启应用。
- **可选第三方匹配音源**：默认留空不启用，避免打爆公共节点；如有需要，可在设置页自行填写合规的自建服务地址。

---

## 环境与构建

### 开发环境要求
- **JDK**：21（Temurin / OpenJDK 21）
- **Android SDK**：`compileSdk = 36`、`targetSdk = 36`、`minSdk = 26`、`build-tools;36.0.0`
- **Gradle**：8.11.1（工程内自带 Gradle Wrapper）

### 构建步骤
1. 复制配置模板并填写你的本机 Android SDK 路径：
   ```bash
   cp local.properties.example local.properties
   ```
2. 运行单元测试并编译 Debug APK：
   ```bash
   ./gradlew testDebugUnitTest assembleDebug
   ```
   （Windows PowerShell 使用 `.\gradlew.bat testDebugUnitTest assembleDebug`）
3. 构建带 R8 压缩与资源裁剪的 Release 包（需先在 `local.properties` 取消注释并填入你自己的签名配置）：
   ```bash
   ./gradlew testDebugUnitTest assembleRelease
   ```
   - 切勿将 `local.properties`、`keystore/`、`*.jks` 或个人构建产物 `*.apk` 提交到仓库。

---

## 开源许可与致谢

本项目源代码遵循 **[GNU General Public License v3.0 (GPLv3)](./LICENSE)** 开源协议。

衷心感谢以下上游项目与开源组件：
- [kid-depress/Mooic](https://github.com/kid-depress/Mooic)（GPLv3）— 基础 Android 工程与 `:ncmapi` 直连架构
- [XiaoMengXinX/NeteaseCloudMusic-Audio-Recognize-Reverse](https://github.com/XiaoMengXinX/NeteaseCloudMusic-Audio-Recognize-Reverse)（GPLv3）— 网易云 `shazam_v2` AFP 指纹算法参考
- [rcmiku/JetMelo](https://github.com/rcmiku/JetMelo) — 原始界面与基础播放器参考
- [NeteaseCloudMusicApiEnhanced/api-enhanced](https://github.com/NeteaseCloudMusicApiEnhanced/api-enhanced) — 网易云接口协议参考
- [InnerTune](https://github.com/z-huang/InnerTune) — Material 3 播放器交互灵感
- [Haze](https://github.com/chrisbanes/haze)（Apache-2.0）— 实时背景模糊支持
- [ZXing](https://github.com/zxing/zxing)（Apache-2.0）— 二维码矩阵生成
- [Jetpack Compose](https://developer.android.com/compose)、[AndroidX Media3](https://developer.android.com/media/media3)、[Ktor](https://ktor.io/)、[Coil](https://coil-kt.github.io/coil/)、[Protobuf](https://protobuf.dev/)、[Reorderable](https://github.com/Calvin-LL/Reorderable)、[KSP](https://github.com/google/ksp)

---

## 美术与看板娘 OC 声明

- 本仓库源代码遵循 **GPLv3** 许可证。
- 项目内包含的原创「雪花猫娘」OC 应用图标素材为 **AI 辅助原创设计**，仅供 Snowflake 本项目展示与随应用分发使用，如需单独二创或再分发请注明来源。
