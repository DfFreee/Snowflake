# Snowflake

本项目基于开源项目Mooic进行二次开发，本人对Mooic进行了部分ui重构以及功能增减，由我向Gemini neon和Gemini helium许愿完成，所以可能并不是一个完美的项目，毕竟只是自己用的。衷心感谢各位开源作者的开源和维护。

> **免责声明 / Disclaimer**
>
> 本项目与网易云音乐（NetEase Cloud Music）及其关联公司无任何隶属、资助、授权或认可关系。
> Snowflake 仅供个人学习 Kotlin、Jetpack Compose、Media3 与 Android 16 原生开发技术交流使用，**严禁用于任何商业用途**。
> 请尊重音乐创作者版权，支持正版音乐。

**Snowflake** 是一款轻量化（~6 MB）、零社交臃肿的 Android 原生音乐播放器（基于 [Mooic](https://github.com/kid-depress/Mooic) 与 [JetMelo](https://github.com/rcmiku/JetMelo) · GNU GPLv3 二开演进），提供 **纯净 Material 3 / 完整液态玻璃** 双纯粹 UI，直连网易云接口（无需自建 Node.js 服务），目标适配 Android 16（`targetSdk 36`），主力在 120Hz 高刷真机自测维护。

当前版本：**v1.5.7** · [![Android CI](https://github.com/DfFreee/Snowflake/actions/workflows/android-ci.yml/badge.svg)](https://github.com/DfFreee/Snowflake/actions/workflows/android-ci.yml)

---

## 实机界面预览

### 双纯粹 UI 风格对比（纯净 Material 3 ↔ 完整液态玻璃）

<table>
  <tr>
    <td align="center" width="33%">
      <img src="docs/screenshots/m3-01-home.jpg" alt="纯净 Material 3 主页" width="240" /><br />
      <sub><b>纯净 Material 3 · 主页</b></sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/m3-02-mine.jpg" alt="纯净 Material 3 我的" width="240" /><br />
      <sub><b>纯净 Material 3 · 我的与听歌统计</b></sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/m3-03-wallpaper.jpg" alt="纯净 Material 3 复杂壁纸自适应" width="240" /><br />
      <sub><b>纯净 Material 3 · 复杂暗壁纸自动翻深</b></sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="33%">
      <img src="docs/screenshots/glass-01-home.jpg" alt="完整液态玻璃 主页" width="240" /><br />
      <sub><b>完整液态玻璃 · 主页</b></sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/glass-02-mine.jpg" alt="完整液态玻璃 我的与实时穿透模糊" width="240" /><br />
      <sub><b>完整液态玻璃 · 实时穿透模糊</b></sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/glass-03-wallpaper.jpg" alt="完整液态玻璃 复杂壁纸自适应" width="240" /><br />
      <sub><b>完整液态玻璃 · 复杂暗壁纸自动翻深</b></sub>
    </td>
  </tr>
</table>

### 浅色液态玻璃实机一览

<table>
  <tr>
    <td align="center" width="33%">
      <img src="docs/screenshots/light-01-home.jpg" alt="浅色液态玻璃 主页" width="240" /><br />
      <sub><b>主页 · 每日推荐与快捷入口</b></sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/light-02-explore.jpg" alt="浅色液态玻璃 探索排行榜" width="240" /><br />
      <sub><b>探索 · 排行榜与悬浮玻璃托盘</b></sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/light-03-mine.jpg" alt="浅色液态玻璃 我的" width="240" /><br />
      <sub><b>我的 · 曲库与听歌统计</b></sub>
    </td>
  </tr>
</table>

### 核心功能预览

<table>
  <tr>
    <td align="center" width="25%">
      <img src="docs/screenshots/02-player.jpg" alt="全屏播放页与换源" width="200" /><br />
      <sub><b>播放页 · 柔雾磨砂与五键播控</b></sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/04-recognize.jpg" alt="双源听歌识曲" width="200" /><br />
      <sub><b>听歌识曲 · 麦克风与手机内录</b></sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/05-playlist-bili.jpg" alt="我喜欢的音乐融合B站源与续播定位" width="200" /><br />
      <sub><b>红心歌单 · 续播定位与B站混排</b></sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/06-extractor.jpg" alt="提取音轨工具页" width="200" /><br />
      <sub><b>提取音轨 · 双端分段与截帧封面</b></sub>
    </td>
  </tr>
</table>

---

## 核心亮点

- **网易云直连与完整听歌闭环**：无需自建代理服务，支持扫码（含保存相册跳转）、网页与 Cookie 三种登录方式，内置日推、心动模式、完整歌单管理、多选批量操作、碎心「不感兴趣」屏蔽歌曲与歌手（3 秒可撤销）、以及播客订阅与 0.75× ~ 2.0× 倍速播放。
- **B 站双源搜索、多 P 选集连播与按时间混排红心**：搜索栏一键切换「网易云 / B站」（支持多页翻页加载与粘贴 BV 号直达），多 P 视频支持选集播放、全部连播、播放页快捷切 P 与单 P 独立收藏；网易云无版权或仅试听时可按需开启 B 站公开音频流兜底或手动换源；B 站红心收藏与「我喜欢的音乐」按真实收藏时间倒序混排。
- **双纯粹 UI 与双引擎模糊**：一键切换「纯净 Material 3」或「完整液态玻璃」，两种风格均可自由搭配「跟随封面 / 自定义壁纸（全屏手势裁剪） / 纯色默认」；支持省电流畅预模糊与旗舰实时模糊，并内置「白描猫娘 / 水彩猫娘 / 极简雪花」三套桌面图标。
- **复杂壁纸自动可读性护盾**：根据壁纸明暗自动调整深浅主题、遮罩与顶/中/底三区文字对比度，也可单独开启列表柔雾底托，换任何壁纸都能看清歌名与按钮。
- **双源听歌识曲**：内置纯本地音频指纹引擎直连网易云曲库，同时支持「麦克风环境识曲」与 Android 10+「手机内录识曲」，渐进快出并平铺展示前 5 个候选结果。
- **全屏 / 悬浮 / 灵动岛歌词**：支持逐字卡拉 OK 高亮、翻译/罗马音、手动搜词与导入 `.lrc`、按曲时间校准与长按一键对齐，以及 **中文 / 英文 / 日韩三语种独立自定义歌词字体（`.ttf` / `.otf` / `.ttc`）** 同步生效；桌面悬浮歌词默认纯透明无底框，按当前唱到的字精准平滑追字滚动不截断。
- **本地无损、极速「提取音轨」与自定义封面**：自动扫描 FLAC/WAV/MP3/AAC/M4A/OGG/OPUS 与在线歌曲混播，内置文件夹屏蔽（默认排除手机录音目录）、仅隐藏/系统确认删文件与本地歌曲自定义封面，并消除首次进入瞬闪空态；提供独立高速「提取音轨」工具页（纯 Kotlin 进程内 MP4 直剥引擎 0 Binder IPC 秒级完成、可视化双端分段轴、截取视频当前画面作封面、多段无损合并/分首导出、片段试听与后台保活可取消）；杀后台重开自动还原队列与进度；自带纯本地听歌时间统计、近 7 日柱状图与 Top 20 榜单（不上传任何数据）。
- **多风格桌面小组件**：提供「Snowflake 迷你条」与「Snowflake 音乐卡片」，支持 **3 套旗舰视觉风格（跟随应用主题·自动同步应用深浅极性与主题色及液态玻璃折射 / 封面柔雾·专辑封面强模糊云雾底 / 自定义图片·4 种小组件尺寸独立构图防拉伸缩放与背景模糊度滑块）**、完整 `0% ~ 100%` 不透明度调节、交互式双指缩放与焦点拖动取景、以及多尺寸自适应圆角排版。
- **前台托管瞬时提醒与防社死体验（风味灵动岛）**：平时 100% 隐身零遮挡，切歌 4 秒与后台内录识曲期间自适应挖孔位置弹出（横屏自动隐藏）；锁屏/控制中心媒体卡片自带红心与碎心按钮；耳机断联或打开其他视频/媒体/游戏应用时自动礼貌暂停，对方播完自动恢复，手动点续播即进入共存模式不再二次掐断。
- **轻量安全工具箱**：支持直连 GitHub 检查更新（更新后首次打开自动展示本版亮点，可随时在设置回看）、无敏感信息的 JSON 备份恢复与本地闪退日志查看导出。

---

<details>
<summary><b>使用说明（快速上手指南）</b></summary>

1. **安装与升级**：支持 Android 8.0+（推荐 Android 13 ~ 16）；同签名 Release 包直接覆盖升级，不会丢失登录态、屏蔽列表、识别历史、壁纸与自定义字体。
2. **登录账号**：默认推荐「扫码登录」（单机可保存二维码到相册后跳网易云扫码）；如遇环境异常提示，可切换「网页登录」或「Cookie 登录」。
3. **外观、壁纸与图标**：前往 **设置 → 界面外观 → 外观风格、壁纸与小组件**，切换「纯净 Material 3 / 完整液态玻璃」、背景来源、壁纸/卡片模糊度、小组件风格以及三套图标（**白描猫娘 / 水彩猫娘 / 极简雪花**）。
4. **灵动岛、悬浮歌词与自定义字体**：前往 **设置 → 灵动岛与歌词**，按需授权悬浮窗权限并开启灵动岛或桌面悬浮歌词；可直接导入 `.ttf` / `.otf` / `.ttc` 歌词字体（全屏歌词页底部「调整」面板也可随时换字体与调字号/校准）。
5. **播放与音源**：前往 **设置 → 播放与音源**，管理音质、B 站无版权兜底、点上一首直切、其他软件出声自动暂停以及可选的自建解灰接口（开源版默认留空不启用）。
6. **听歌识曲与本地音乐**：从首页快捷区进入「听歌识曲」（切换麦克风 / 手机内录）；从曲库进入「本地音乐」授予读取音频权限即可扫描混播，支持「继续播放上次位置」、定位目标行脉冲高亮与跨歌单跳转、自定义封面、文件夹屏蔽管理，以及独立高速「提取音轨」工具页（可视化双端分段轴、截当前画面作封面、多段无损合并/试听、后台保活可取消）。
7. **备份、排错与更新**：在 **设置 → 备份与排错** 一键导出/恢复 JSON 配置或查看闪退日志；在 **设置 → 更新与关于** 检查新版本或点击 **本版更新内容（v1.5.7）** 回看亮点。

</details>

<details>
<summary><b>权限说明</b></summary>

| 权限 | 用途说明 | 是否必须 | 隐私与释放机制 |
| --- | --- | --- | --- |
| **通知权限**（`POST_NOTIFICATIONS`） | 展示系统媒体控制卡片（含红心/碎心按钮）及识曲前台提示 | 推荐开启 | 仅用于本地播控与状态展示，无广告推送 |
| **读取本地音频**（`READ_MEDIA_AUDIO` / 旧版存储读取） | 扫描本地音乐与同目录 `.lrc` 歌词 | 可选（仅本地音乐） | 仅本地读取元数据，绝不上传文件 |
| **麦克风**（`RECORD_AUDIO`） | 麦克风环境识曲 | 可选（仅环境识曲） | 仅识别期间本地算指纹，结束/取消即释放 |
| **悬浮窗**（`SYSTEM_ALERT_WINDOW`） | 瞬时灵动岛与桌面悬浮歌词 | 可选 | 灵动岛空闲时完全卸载视图，不采集其他应用画面 |
| **单次媒体投影**（`FOREGROUND_SERVICE_MEDIA_PROJECTION`） | 手机内录识曲捕获其他应用媒体声音（Android 10+） | 可选（仅内录识曲） | 每次手动授权，仅本地提取音频算指纹，结束即停 |

</details>

<details>
<summary><b>常见问题（FAQ）</b></summary>

- **扫码登录提示「当前设备环境异常」怎么办？** 直接切换登录页的「网页登录（手机版 / 官网版）」或使用「Cookie 登录」粘贴 `MUSIC_U` 即可。
- **后台切歌偶尔不弹灵动岛？** 灵动岛已由前台播放服务托管，如定制系统限制后台运行，请在系统应用信息中将 Snowflake 电池优化设为「无限制」。
- **手机内录识曲提示未捕获到声音？** 部分应用受 DRM 保护禁止内录，或当前处于静音状态，切回「麦克风识曲」即可。
- **为什么默认留空第三方解灰接口地址？** 出于开源合规与保护公共节点考虑，默认不内置任何外部解锁服务地址，留空时不会发起相关请求。
- **覆盖升级会丢数据吗？** 使用同一签名安装包覆盖安装会完整保留登录状态、屏蔽列表、歌单配置、统计数据、壁纸与歌词字体。
- **厂商系统岛（vivo 原子岛 / OPPO 流体云）能用吗？** 厂商系统对第三方应用有包名白名单限制，未 Root 设备建议直接开启内置的「顶部灵动岛」或「桌面悬浮歌词」替代。

</details>

<details>
<summary><b>环境与构建</b></summary>

- **JDK**：21（Temurin / OpenJDK 21）
- **Android SDK**：`compileSdk = 36`、`targetSdk = 36`、`minSdk = 26`、`build-tools;36.0.0`
- **Gradle**：8.11.1（工程自带 Gradle Wrapper）

```bash
# 1. 复制本机配置模板并填入 Android SDK 路径
cp local.properties.example local.properties

# 2. 运行单测并构建 Debug 包
./gradlew testDebugUnitTest assembleDebug

# 3. 构建带 R8 压缩的 Release 包（需在 local.properties 配置签名）
./gradlew testDebugUnitTest assembleRelease
```

请勿提交 `local.properties`、`keystore/`、`*.jks` 或本地构建产物 `*.apk`。

</details>

---

## 当前状态与已知限制

- 本项目由个人兴趣驱动维护，核心功能已在 Android 16 真机验证通过，但并非商业级全机型覆盖产品。
- 在线播放、歌词、识曲与 B 站兜底依赖第三方非官方公开接口，若上游接口策略或风控变化，部分功能可能需要随版本更新适配。
- vivo 原子岛、OPPO 流体云等厂商系统岛受包名白名单限制，未 Root 机型请使用内置的「顶部灵动岛」或「桌面悬浮歌词」替代。
- 已全局禁用明文 HTTP 流量（已知网易云/B 站媒体与封面地址会自动升级为 HTTPS），自建解灰接口与更新代理均要求使用 `https://`。

## 隐私说明

- **零统计、零埋点、零广告**：不接入任何第三方数据分析、崩溃上报或广告 SDK。
- **登录态仅存本机**：网易云 Cookie（如 `MUSIC_U`）仅保存在应用私有 DataStore 中，已关闭系统自动云备份（`allowBackup=false`），应用内 JSON 备份亦不包含 Cookie 与敏感接口地址。
- **权限按需申请**：仅在进入对应功能时申请读取本地音频、麦克风、悬浮窗或单次媒体投影权限，绝不上传本地音频或录屏内容。

## 验证下载的 APK

官方正式 Release 包使用固定签名证书构建，下载后可通过 Android SDK `apksigner` 核验签名指纹：

```bash
apksigner verify --print-certs Snowflake-v1.5.7-release.apk
```

预期签名证书 SHA-256 指纹：

```text
cc62de96847a42cbba63fcdb966c15d97073d3a5bd87a523a93d795564054fbd
```

应用内更新亦会在安装前自动校验下载文件的 SHA-256（若 Release 提供）以及与当前安装版本完全一致的包名与签名证书，任一不符立即自动删除。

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

- 本仓库源代码遵循 **[GNU General Public License v3.0 (GPLv3)](./LICENSE)** 开源协议，你可以自由学习、修改与基于 GPLv3 再分发代码。
- 项目内包含的「雪花猫娘」OC 角色插画与应用图标素材为作者原创形象（AI 辅助绘制）。为避免混淆原版形象，**二次分发或发布修改衍生版时，请替换掉相关猫娘 OC 图标素材并保留原作者署名**，谢谢理解与支持。
