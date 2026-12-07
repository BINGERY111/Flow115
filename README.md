# Flow115

一款面向 **115 网盘** 的高颜值、极速秒开、抖音式上下滑动 Android 原生视频客户端（Kotlin + Jetpack Compose + Material 3 + AndroidX Media3）。

## 核心特性

- **账号密码直连登录**：支持 115 RSA/SSO 加密登录、内置汉字点选图形验证码弹窗与短信/安全令二次验证，并保留网页辅助登录与 Cookie 导入作为风控兜底。
- **默认视频优先视图**：进入任意文件夹或原版收藏夹，默认过滤并呈现双列电影级暗黑海报墙（封面缩略图、画质角标、时长、观看进度条、115 星标状态），子文件夹以竖向通栏卡片与下方视频统一上下顺滑滚动（支持一键折叠/展开），随时可切换「显示全部文件」。
- **115 原版收藏夹**：直接读取并同步 115 官方星标（`star=1`），在海报卡片或短视频流中双击/点星实时同步回云端。
- **极速秒开 + 抖音式上下滑动**：
  - 基于 `VerticalPager` + **3 实例 Media3 ExoPlayer 复用池**（当前页播放、`N+1` 静默预热、`N-1` 短暂保活），0.6s 极速起播缓冲；
  - 默认直拼 `115.com/api/video/m3u8/{pickCode}.m3u8` 零等待秒开，异常时自动回退至 `115vod` 接口与 `proapi` 原画直链；
  - 支持播放中一键无损切换 **极速 M3U8 ↔ 原画直链**（保留当前播放进度）；
  - 单击暂停、双击同步 115 收藏、长按 2.0x 快进、倍速切换、适应/铺满、单集循环/自动连播、清屏、横屏全屏与选集抽屉；
  - 离开视频时自动同步观看进度至 115 云端历史记录。

## 本地编译 APK

1. 确保已安装 JDK 17+ 与 Android SDK (API 35)。
2. 在项目根目录执行：
   ```bash
   ./gradlew testDebugUnitTest assembleDebug assembleRelease
   ```
3. 生成的 APK 位于：
   - `app/build/outputs/apk/debug/app-debug.apk`
   - `app/build/outputs/apk/release/app-release.apk`
