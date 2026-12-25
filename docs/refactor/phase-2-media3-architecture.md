# Phase 2：Media3 播放服务架构与迁移契约

> 本文是 Phase 2 的架构约束与实施顺序。PR #66 已完成依赖与文档基础；当前 `refactor/phase-2-playback-service` 正在实现并行 Media3 Service（PR #67），尚未接管 UI，也未进行真机播放验证。
>
> **本阶段分支基线：** `docs/phase-1c-closeout`，精确 commit `1357bd56e8d0d6428434fa2bbb31cd8dd9554063`（PR #65）。
>
> **PR #66 范围：** 只新增本文件、更新重构路线进度、接入同版本 Media3 依赖；不改播放器实现、Service、Manifest、队列、悬浮窗、音源解析或通知运行逻辑。现有 `AndroidPreviewPlayerFactory` 仍然是运行时默认工厂。

## 1. 当前基线：状态在哪里，播放器是谁

以下是对 commit `1357bd5` 源码的盘点，不以旧版本印象代替实际实现。

| 组件 | 当前职责 | Phase 2 目标 |
|---|---|---|
| `MainActivity` | 创建 Activity-scoped ViewModel；接收 `EXTRA_OPEN_APP_AND_LOCATE` 并创建曲目定位请求；注册悬浮窗控制广播接收器 | 保留 Android Activity / Intent / 权限入口；不持有 Player，不是播放状态权威来源 |
| `MusicMetaNavigation` | 在 NavHost 上方创建 `MusicMetaAppState`；注册 `FloatingMiniPlayerBridge` 根级回调；Compose 释放时调用 `releasePreviewPlayer()` | 保留 UI 连接生命周期，但改为持有可重连的 `PlayerConnection`，通过 MediaController 观察和发送播放命令 |
| `MusicMetaAppState` | 目前集中持有 PreviewPlayer、队列、queued-next、当前曲目 / 歌单、播放世代、试听位置 / 时长、歌词和解析 Job 等状态 | 只保留 UI 临时状态（例如 Sheet 是否展开、歌词显示选项、页面提示）；服务端播放事实通过连接层观察，不在 Compose 中保留第二份权威状态 |
| `MusicMetaAppStateEffects` | 根级副作用；同步 MediaSessionCompat / `MediaPlaybackService`、三窗口悬浮窗及封面歌词；每 250ms 读取 PreviewPlayer 进度 | 作为 PlayerConnection / 媒体元数据 / 悬浮窗快照的 UI 桥接层；不能再轮询或持有第二条播放时钟 |
| `PreviewPlayer.kt` | `PreviewPlayer` 抽象与 `AndroidPreviewPlayer` 适配器；后者直接委托 Android `MediaPlayer`；包含试听请求头、音频探测、错误诊断和最多一次失效 URL 重试策略 | 完成迁移并经过回归后才退休；迁移前继续是默认运行实现。纯策略可先独立提取并由新旧适配器共用 |
| `MediaPlaybackService` | 旧 `Service` 持有 `MediaSessionCompat` 和唯一通知 ID 1201；Activity 播放器仍是实际播放引擎；媒体按钮经悬浮窗广播桥接回 Activity | 最终由唯一 `MediaSessionService` 负责 Player / Session / 媒体通知；不得与旧媒体通知并存 |
| `PlaybackQueuePolicy` | 最近播放曲目 / 位置历史、排除最近播放项的随机候选、分页位置映射与曲目定位 | 迁入 Service 侧队列协调器并继续调用同一策略；随机候选由策略计算，不能交给 ExoPlayer 内建 Shuffle 代替 |
| `FloatingMiniPlayerService` | 自己持有三组 WindowManager 窗口与展示快照；仅通过命令桥接控制 Activity 播放状态 | 继续只负责悬浮窗 UI / 手势 / 坐标；快照改由 PlayerConnection 提供，命令发往 MediaController / Service |

当前 `MusicMetaAppState` 虽然已经被提升到 NavHost 上方，但仍由 Compose 根节点创建和释放；这不等于 Android Service 所拥有的进程级播放状态。Phase 2 的核心是将 Player 和唯一时间轴的所有权迁出 Activity / Compose，而不是仅仅再抽一个 ViewModel。

## 2. Media3 官方版本与当前工具链

### 2.1 版本决定（2026-12-03 核实）

当前项目固定：

- AGP `8.7.3`
- Kotlin Android / Compose 插件 `2.0.21`
- compileSdk / targetSdk `35`
- minSdk `29`
- GitHub Actions 使用 Gradle `8.9`、JDK 17 和 Android SDK 35

Android Developers Media3 发布页在本次核实时列出的最新稳定版是 **1.11.1**，`1.12.0-rc01` 仍是 Release Candidate，不能当作稳定版使用。AndroidX Media 官方 `1.10.0` 与 `1.10.1` 发布源码的 `constants.gradle` 已将 `compileSdkVersion` 设为 `36`；Media3 1.11.0 的官方发布记录又注明 Kotlin 升级至 `2.2.0`。所以 1.10.x / 1.11.x 均不适合在“不升级项目 SDK / Kotlin”前提下直接接入。

本项目采用 **Media3 1.9.4** 作为 Phase 2 当前兼容稳定基线：

| 项目 | 官方 / 项目核对结果 |
|---|---|
| 最新 Media3 稳定版 | `1.11.1`（不作为本项目当前依赖） |
| 预览版 | `1.12.0-rc01`（不使用） |
| 选择的稳定版 | `1.9.4` |
| Media3 1.9.4 官方发布源码的 compileSdk | `35` |
| Media3 1.9.4 官方发布源码的 minSdk | `23` |
| Media3 1.10.0 / 1.10.1 官方发布源码的 compileSdk | `36`（不兼容本项目 compileSdk 35） |
| Media3 1.9.4 发布源码使用的 Kotlin Gradle 插件 | `2.0.20` |
| 本项目 | compileSdk 35 / minSdk 29 / Kotlin 2.0.21 / AGP 8.7.3 / Gradle 8.9 |

1.9.4 的发布源码在 `constants.gradle` 中明确记录 releaseVersion、compileSdk 和 minSdk；其 Kotlin 2.0.20 与本项目 Kotlin 2.0.21 同属 2.0 系列。AGP / Gradle 消费端能否与现有仓库工作流完整配合，最终以 PR #66 精确 HEAD 的真实 CI 为准，不凭库源码构建时使用的 AGP 版本猜测。

官方核查入口：

- [Media3 release notes](https://developer.android.com/jetpack/androidx/releases/media3)：最新稳定 / RC 版本及 Kotlin 升级记录。
- [AndroidX Media 1.9.4 constants.gradle](https://github.com/androidx/media/blob/1.9.4/constants.gradle)：官方发布源码中的 `releaseVersion = 1.9.4`、`compileSdkVersion = 35`、`minSdkVersion = 23`。
- [AndroidX Media 1.10.0 constants.gradle](https://github.com/androidx/media/blob/1.10.0/constants.gradle) 与 [1.10.1 constants.gradle](https://github.com/androidx/media/blob/1.10.1/constants.gradle)：两个稳定补丁版本的官方发布源码均要求 `compileSdkVersion = 36`。
- [Media3 依赖声明](https://developer.android.com/jetpack/androidx/releases/media3#declaring_dependencies)：统一版本声明方式。

### 2.2 本阶段依赖清单

PR #66 统一使用版本变量 `media3Version = "1.9.4"`，接入：

- `androidx.media3:media3-common`
- `androidx.media3:media3-exoplayer`
- `androidx.media3:media3-session`
- `androidx.media3:media3-datasource-okhttp`

不额外升级 AGP、Kotlin、compileSdk、Gradle、Navigation Compose 或 OkHttp；不引入 FFmpeg decoder 扩展。依赖本身不会创建或启动 ExoPlayer；在后续 PR 明确切换之前，`AndroidPreviewPlayerFactory` 仍为默认实现，现有 MediaPlayer 播放路径保持不变。

## 3. 格式、SAF 和 HTTP 数据源边界

### 3.1 FLAC

Media3 默认 progressive extractor 可以识别 FLAC 并输出 FLAC 音频帧；使用 Android 平台 FLAC MediaCodec 解码器时，平台最低 API 要求为 27。本项目 minSdk 29 满足平台 API 门槛，无需为常见 FLAC 播放先加入单独的 FFmpeg 扩展或下载额外解码二进制。

但“系统 API 门槛满足”不等于每一台设备的硬件 / 软件 codec 均实测成功。Phase 2 真机验收仍需覆盖 FLAC 文件与在线 FLAC 流、音频输出、seek、长时间播放和错误回退；若特定设备确实缺少可用解码器，再用单独 PR 评估可许可的纯软件解码方案。

### 3.2 本地文件与 SAF URI

- HTTP(S) 试听流使用 `OkHttpDataSource`。
- 本地文件与 `content://` SAF URI 通过 `DefaultDataSource.Factory` 分发；Media3 的 ContentDataSource 可以读取 content URI。
- SAF 的实际读取权限仍以当前应用保存的持久 URI grant 为准。迁移不得重选目录、重新授权、改 URI、清除授权或修改 SharedPreferences / 缓存。
- 若 URI 已撤销授权或文件已不存在，应返回可诊断的本地读取错误；不得静默改成其他音源或网络匹配。

### 3.3 试听请求头和重定向安全

现有 `previewHttpRequestHeaders(scheme, host, suppliedHeaders)` 是语义基准：

1. 只接受 HTTP / HTTPS 地址。
2. 保留原有 User-Agent（未提供时使用既有默认 UA）、Accept 和 Referer。
3. Cookie 只有在 Referer host 与当前请求资源 host 相同（大小写不敏感）时才允许发送。
4. 不能把 Cookie 放在所有 DataSource 共用的全局默认请求头中；不同歌曲可能有不同的 UA / Referer / Cookie。
5. 不能向不同 CDN / 重定向目标 host 转发 Cookie。不能把“不工作”处理成跨平台、跨 Provider 或任意 host 回退。

Media3 官方支持通过 `ResolvingDataSource` 针对每个 `DataSpec` 注入请求头；`OkHttpDataSource` 的请求头优先级为 DataSpec、单次 DataSource request properties、Factory 默认 properties。后续实现应将每首音源候选的请求头绑定到该条 MediaItem / DataSpec，而不是修改全局共享 Header 状态。

重定向是独立网络交换。#67 应在 OkHttp network interceptor 层对每一跳的实际请求重新核对当前 URL host 与 Referer host；跨 host 时移除 Cookie，User-Agent / Referer 按原策略保留。该行为需要用 MockWebServer 覆盖同 host、跨 host、大小写 host、无 Referer、无 Cookie、重定向链与多个并发请求，不能只测试首个 URL。

错误处理继续沿用现有语义：保留 HTTP 403 / 404 / 503 分类、非音频 Content-Type 识别、网络错误安全摘要；链接失效时仍只允许现有的一次清缓存 / 重新解析尝试。诊断不得记录 Cookie、Token、完整敏感 URL 或其查询签名。

PR #67 将分类结果、无敏感内容的摘要、当前曲目 sourceKey 与 `retryRecommended` 写入 MediaSession extras。远端网络流错误只有在非本地曲目且 `retryCount < 1` 时才建议刷新；本地 SAF 不触发刷新。实际清缓存 / 复用当前 Provider 重新解析由 #68 的 app-side resolver 消费该一次性信号完成，Service 本身不选择音源、不改变平台，也不会向其他 Provider 回退。

## 4. 目标状态所有权和 Service 架构

### 4.1 唯一播放器

目标结构：

```text
Playlist / Local / MiniPlayer / NowPlayingSheet
                    |
              PlayerConnection
          (MediaController + StateFlow)
                    |
          MusicMetaPlaybackService
             MediaSessionService
                    |
               one ExoPlayer
                    |
           Media3 DataSource layer
          /           |            \
      HTTP(S)      content://     file://
      OkHttp       SAF grant       local
```

`MusicMetaPlaybackService` 是唯一 ExoPlayer 的创建者和释放者，至少拥有：

- 当前 MediaItem / 曲目元数据、唯一播放队列与 queued-next。
- 播放 / buffering / ended 状态、唯一 Position / Duration 时间轴、播放速度（若将来支持）。
- 音频焦点、播放时的前台 Service 生命周期、耳机拔出暂停。
- `MediaSession`、系统媒体按键、通知和自定义会话命令。
- `PlaybackQueuePolicy` 与最近播放历史的运行期状态。

Activity / Compose / UI ViewModel 不得再创建 Player 或以独立 timer 维护 position。UI 观察 Controller 状态；Seek / play / pause / next / previous / stop 通过 Controller 发送。Service 销毁时释放 ExoPlayer 与 MediaSession；Controller 断开后允许连接层重连并重新读取服务快照。

### 4.2 音源解析与播放分离

音源搜索、候选排序、用户手动选择、歌曲匹配及试听 URL 解析继续属于现有 Provider / Repository / ViewModel 路径，不迁入 Service，也不改变当前 Provider 或平台选择：

1. 用户从歌单 / 本地 / 直接搜索发起播放。
2. 当前选定的 Provider 搜索并解析试听地址；现有匹配规则和歧义候选弹窗保留。
3. 只有唯一匹配或用户明确选择候选后，才把已经解析好的媒体请求 DTO（URI、逐请求 headers、必要的本地 SAF URI、展示元数据和稳定曲目 key）交给 PlayerConnection / Service。
4. Service 只负责播放已确定的 MediaItem，不偷偷搜索其他音源、不猜测候选、不切换平台。
5. 解析取消、过期响应隔离、失效 URL 一次性重试和错误归属按现有规则保留。

Provider 不需要获得 Service Context；Service 也不应依赖 Compose、Activity 或音源 UI。

### 4.3 队列与随机策略

`PlaybackQueuePolicy.kt` 的下列行为必须继续是随机决策的权威：

- `shuffleCandidates` 与 `shuffleCandidatePositions` 排除最近播放曲目 / 位置，并保留队列过短时的安全回退。
- `rememberRecentTrackKeys` 保留有界、仅内存的历史语义，不因迁移悄悄写入持久化存储。
- `findPlaylistTrackPosition`、`playlistTrackAtPosition` 和 `previewPlaylistModeForTrack` 保留歌单 / 分页定位语义。

Service 的队列协调器先通过该策略决定下一首，再按明确的顺序更新 ExoPlayer playlist / current index。ExoPlayer 内建 `shuffleModeEnabled` 不得用于替换 MusicMeta 的候选选择、最近历史或分页定位。媒体会话上的随机 / 循环 UI 命令只调用自有队列协调器；单曲循环、顺序播放、下一首排队沿用当前应用行为。

## 5. MediaSession、通知、AudioFocus 与系统控制

- 使用一个 `MediaSession` 绑定唯一 ExoPlayer；MediaController、蓝牙 / 耳机媒体按键、通知栏和锁屏控制都指向该 Session。
- Media3 `MediaSessionService` 提供的媒体通知是唯一系统媒体通知来源。旧 `MediaPlaybackService` / MediaSessionCompat 的通知必须在新 Service 接管时协调退出，不能出现新旧两条媒体通知同时展示。
- 悬浮窗开关继续作为可见自定义 SessionCommand / 自定义通知动作保留；命令最终修改悬浮窗设置并通知现有 FloatingMiniPlayerService，不另建播放器。
- ExoPlayer 设置合适的 AudioAttributes 并启用自动音频焦点管理；启用 BecomingNoisy 处理，使耳机 / 音频输出拔出时按既有预期暂停。焦点变化与拔出耳机行为要有测试或设备验收项。
- `MediaSessionService` 前台服务类型、通知权限、Android 版本行为和 MediaButtonReceiver / Controller 连接配置应在 #67 依据官方指南一次核对；#66 不提前更改 Manifest 或通知代码。

## 6. FloatingMiniPlayerService：必须保留的精确桥接契约

悬浮窗服务不是播放器，也不负责维护第二条时间轴。迁移时只替换状态来源和命令终点；以下实现不得重写、删减或“顺便优化”：

| 必须保留的不变量 | 当前实现依据 / 目标 |
|---|---|
| 三窗口 | 封面 `overlayView`、独立固定尺寸侧键 `lyricsOverlayView`、歌词卡片 `lyricsPanelOverlayView` 各自的 WindowManager window / LayoutParams |
| 布局 | `FloatingOverlayPlacement` 的左右镜像、边距 / 间距 / 展开宽度与窗口坐标计算 |
| 帧同步 | `Choreographer.FrameCallback` 合并 WindowManager 坐标更新 |
| 拖动精度 | `dragRemainderX` / `dragRemainderY` 保存小数拖动余量；不得每个触摸样本先取整 |
| 画圈定位 | `EXTRA_OPEN_APP_AND_LOCATE`、mode / trackId / playlistId / title / artist 的 Intent 契约及 `MainActivity.acceptOverlayOpenIntent` 处理 |
| 5 秒关闭 | `FLOATING_PLAYER_CLOSE_HOLD_DURATION_MS = 5_000L`；取消的按压或拖动不得误触发；完整关闭还要结束当前播放、Session / Service 和唯一通知 |
| Seek 触摸屏蔽 | 歌词卡片底部 Seek 区域不得被父层拖动手势吞掉；当前 `ignoreDragBelowFraction = 0.68f` 与 tap / drag Seek 交互需保持 |
| 歌词提前量 | 当前歌词定位使用 `positionMs + 180`，需保持 180ms 提前量 |

目标数据契约：

- PlayerConnection 产生唯一的不可变 `PlaybackSnapshot`：media key、title、artist、cover、duration、position、isPlaying / buffering、队列 / 播放模式和当前歌词 / 翻译展示数据。
- FloatingMiniPlayerService 只接收 snapshot 和偏好设置，按当前方式绘制三窗口；进度来源必须是 Service / MediaController 的同一 Position。悬浮窗自身不得再启动一个会漂移的播放时钟。
- 点击、Seek、上一首 / 下一首、播放 / 暂停、模式切换、展开 / 翻译、关闭等命令由同一个桥接接口投递给 PlayerConnection，再到 MediaController / Service。
- 保留根级桥接而非让某个 Tab 单独注册命令接收器；切换 Tab、Activity 重建时不得丢命令路由或生成第二个连接。
- #69 只改这条数据 / 命令连接，不能更改窗口创建销毁顺序、LayoutParams、GestureDetector / pointerInput、坐标存储、偏好键或 ComposeView TreeOwner 生命周期。

## 7. 分步 PR 顺序与各步退出条件

| PR | 分支 | 单一目标 | 退出条件 |
|---|---|---|---|
| #66 | `refactor/phase-2-media3-foundation` | 本架构文件、路线图进度、Media3 1.9.4 依赖；零播放器运行时改动 | 最终 HEAD 的单测 / Debug / Release CI 全绿；确认默认仍为 AndroidPreviewPlayer |
| #67 | `refactor/phase-2-playback-service` | 新建并行 `MusicMetaPlaybackService`（MediaSessionService + ExoPlayer）、OkHttp / SAF 数据源、同 host Cookie 保护、错误恢复信号与 PlaybackQueuePolicy adapter | 最终 HEAD 的单测与 Debug / Release CI 全绿；服务可由系统发现；标准媒体按键与悬浮窗自定义动作保留；当前 UI 仍默认走旧播放器，无双通知 |
| #68 | `refactor/phase-2-media-controller-connection` | PlayerConnection / MediaController；MiniPlayer、NowPlayingSheet、Playlist / Local UI 接入 | Activity 不再持有 Player；连接、断开、重连、seek、异步候选解析与歧义选择测试通过 |
| #69 | `refactor/phase-2-floating-overlay-bridge` | 悬浮窗读取 Service Snapshot 并把命令发给 Service | 逐条对照本文件第 6 节不变量；三窗口视觉 / 交互真机回归 |
| #70 | `docs/phase-2-closeout` | 安全删除旧 MediaPlayer / MediaPlaybackService 胶水、文档和分支快照收口 | 全套 CI、无旧 Player 引用 / 重复通知；Phase 2 真机清单完整且设备结果单列 |

每一 PR 必须建立在前一 Phase 2 PR 的精确最终 HEAD 上；所有 PR 保持 Open / 未合并，除非用户明确另行授权。每个 PR 的 CI 必须对应最终 `head_sha`，不能拿旧提交、push 重跑的另一 SHA 或基础分支 CI 冒充当前提交验证。

## 8. 测试、设备验收与许可边界

自动化覆盖至少包括：

- 队列：最近播放排除、过短队列回退、分页定位、queued-next、手动前后曲目和循环 / 随机状态。
- Header / 重定向：Cookie 同 host 才发送、跨 host 删除 Cookie、UA / Referer 保留、并发请求间头信息隔离。
- Media3 数据源：每个 MediaItem 独立请求头、MockWebServer 跨 host 重定向、SAF ContentDataSource 路径保留、403 / 404 / 503 与非音频响应分类、网络失败只建议一次远端重新解析。
- DataSource：HTTP 200 / 403 / 404 / 503、HTML / JSON / 非音频 Content-Type、FLAC MIME、content URI、SAF 授权失效、取消与资源释放。
- Service / Controller：连接生命周期、断开重连、单一 Session / Notification、play / pause / seek / next / previous / stop、自定义悬浮窗动作、AudioFocus 与 BecomingNoisy。
- 试听源衔接：当前选定 Provider、唯一匹配、歧义时必须用户手动选择、失效 URL 最多一次重新解析。

真实 Android 设备仍须独立验收：熄屏 / 长时后台播放、蓝牙与锁屏控制、通知唯一性、在线 FLAC / MP3、SAF 本地 URI、音频焦点 / 拔出耳机、旋转与进程重建重连、三个悬浮窗所有手势和 5 秒关闭。CI / Robolectric / JVM 单测不能代替设备回归。

Gramophone、InnerTune、Rhythm 等项目只用于比较架构 / 生命周期思路；本项目 MIT 许可，不复制它们的 GPL / AGPL 源代码、片段、资源或衍生实现。只按 AndroidX / Media3 官方 API 自行实现。

## 9. 分 PR 代码范围审计

### PR #66

只变更 `app/build.gradle.kts`、`docs/refactor/README.md` 与本文：接入 Media3 1.9.4 四个模块并记录架构。没有触碰 Kotlin 源码、Manifest、Service 或 CI workflow。

### PR #67

预期仅变更以下内容：

- `MusicMetaPlaybackService.kt`：MediaSessionService 与唯一 ExoPlayer；MediaSession 标准上一首 / 播放暂停 / 下一首及悬浮窗自定义动作；本应用 UID 才能提交播放队列。
- `Media3PlaybackDataSource.kt`：每个 MediaItem 独立请求头、OkHttp 重定向 Cookie host 检查、HTTP / Content URI DataSource 适配及无敏感信息错误分类。
- `Media3PlaybackQueue.kt`：由现有 PlaybackQueuePolicy 驱动的随机候选、最近历史和 ForwardingSimpleBasePlayer 命令适配。
- `AndroidManifest.xml`：声明 Media3 SessionService，保留旧 MediaPlaybackService 与 FloatingMiniPlayerService 声明。
- `app/build.gradle.kts`：只增加 MockWebServer 测试依赖；Media3 版本仍锁定 1.9.4。
- 两个新增 JVM 测试文件：请求头 / 重定向 / 错误恢复与队列策略测试。

不改 `PreviewPlayer`、`MediaPlaybackService`、`FloatingMiniPlayerService`、`MusicMetaAppState`、`MusicMetaAppStateEffects`、Provider、SharedPreferences、SAF 授权或下载管道。新 Service 未被 UI 选用，故不会与旧服务并行显示第二条运行中媒体通知。CI 只证明代码可编译和测试通过；仍需 #68 控制器接入及真机回归。


## 10. PR #68 — MediaController 与应用 UI 连接边界

PR #68 在 PR #67 精确 HEAD 上增加根级 `PlayerConnection`，由 `MusicMetaNavigation` 创建并负责连接 / 释放。它只持有 `MediaController`、连接生命周期和不可变播放快照；不创建 Player，不解析 Provider URL，也不持有 Cookie / Token。唯一 ExoPlayer 仍由 `MusicMetaPlaybackService` 创建、持有和释放。

- `MainActivity` 不再创建 / 注入 `AndroidPreviewPlayerFactory`；`MusicMetaAppState` 不再持有 `PreviewPlayer`。歌单曲目匹配、歧义候选手动选择、下载站 Cookie 读取、同一已选 Provider 的试听 URL 解析仍由原 UI / Repository 流程完成。
- 解析成功后，UI 将该曲目的 URI、原请求头、标题 / 歌手 / 专辑 / 封面、源平台和现有歌单定位信息封装为 `Media3PlaybackItem`，通过仅允许本应用 UID 使用的 `PLAY_QUEUE` 自定义 SessionCommand 发给 Service。敏感请求头只保存在 MediaItem 本地 tag / DataSource 路径，不放入公开 MediaMetadata extras。
- MiniPlayer、NowPlayingSheet、播放 / 暂停 / Seek、播放状态与进度均通过 MediaController 执行或读取。播放进度快照从 Controller 的当前位置采样；没有另建独立播放时钟。歌词仍沿用原 `LyricsTimeline`，180ms 提前量保持不变。
- MediaSession 的系统上一首 / 下一首请求经 `onPlayerCommandRequest` 转发给本应用 MediaController；如果 Service 队列已有对应前后项，系统 / 应用 / 悬浮窗控制直接操作服务队列，否则回退到原有歌单 / 本地 / 搜源队列导航。
- UI 的顺序 / 乱序 / 单曲循环模式通过 MediaController 的 `repeatMode` / `shuffleModeEnabled` 命令同步。Service 侧 `MusicMetaQueueAwarePlayer` 把随机模式状态映射到 `PlaybackQueuePolicy` 候选协调器，真实 ExoPlayer delegate 仍保持内建 Shuffle 关闭；手动 `QUEUE_NEXT` 的待播项优先于随机候选，不会被随机选择跳过。
- Service 错误摘要、来源 key 与单次重试建议通过 Session extras 回传。UI 只在当前 source key 匹配时消费；刷新失败 URL 仍调用既有 `DownloadUrlRepository.invalidateDownloadUrl`，并保持原平台 / Provider，不跨源重试。重试次数随 MediaItem tag 传递，Service 不负责重新选择音源。
- MediaItem 的非敏感展示元数据可随 MediaController 快照恢复。Activity / Compose 重建后，若 Service 仍有有效当前曲目，UI 从媒体 ID 与 metadata extras 恢复歌曲展示和进度；用户显式停止时清空当前 media item，避免下次重建复活已停止曲目。
- “下一首排队”现在也经 MediaController 的 `QUEUE_NEXT` 自定义命令提交：Provider 搜索与唯一候选匹配仍在原 UI / Repository 流程完成；在线候选继续通过当前选定 Provider 解析试听 URL 并携带同一请求头策略，本地候选直接使用原 SAF / MediaStore URI。Service 把已解析 MediaItem 放到当前曲目之后，并替换旧的单个 queued-next；切歌时 Controller 快照驱动 UI 更新当前曲目、歌词与悬浮窗状态。
- 应用内及系统上一首 / 下一首在 Service 队列已有前后项时直接操作 MediaController 队列；不存在 Service 队列项时，通知 / 蓝牙请求再转发给根级 UI 导航，由原 `PlaybackQueuePolicy` 决定下一首并按原流程解析。不会把 Provider 匹配或随机候选决策迁入 ExoPlayer。
- 旧 `MediaPlaybackService` 的 UI 更新路径不再运行，避免与 Media3 Session 同时发布媒体通知；悬浮窗三窗口服务本身没有在 #68 修改，继续通过根级 AppState 的同一 Controller 快照更新显示与发送操作。
- PR #68 自动化覆盖重复 / 随机模式映射、恢复条件与服务队列 queued-next 替换 / 优先级。Controller 异步连接完成后会重新应用当前播放模式。最终 HEAD 的 CI 仍需单独核验；MediaController 重连、系统通知 / 蓝牙实体设备行为、旋转与进程死亡、真实 FLAC / MP3 / SAF 播放均不能仅凭 JVM CI 判定通过。


## 11. PR #69 — 悬浮窗与 MediaController 播放实例桥接

PR #69 基于 PR #68 的精确 CI 成功 HEAD `7174fe950a413265c44203f25be693548a9ad371`。本 PR 不创建 Player、不增加进度时钟，也不重构悬浮窗窗口和手势实现。

- 根级 `MusicMetaAppStateEffects` 继续接收唯一 `PlayerConnection` 快照，并把当前歌曲信息 / 歌词 / 播放状态 / 时间轴送入 `FloatingMiniPlayerService.showOrUpdate`；位置只通过 `updatePosition` 增量更新。
- 传递给悬浮窗的播放实例标识为当前 `platform:id` 加 `previewPlaybackGeneration`。这样不仅区分不同歌曲，也区分同一首歌曲的重新播放 / URL 重试 / 服务队列切歌。
- `ACTION_UPDATE` 更新当前播放实例标识；`ACTION_PROGRESS` 必须携带完全相同的实例标识才允许更新位置。旧歌曲、旧播放世代或空标识的迟到进度被丢弃，避免切歌或同曲重播后悬浮窗进度倒退。
- 五秒长按彻底关闭现在直接停止 `MusicMetaPlaybackService`（释放唯一 ExoPlayer / MediaSession / 系统媒体通知）并移除悬浮窗窗口；Activity 命令桥仍负责退出应用和清理 UI 状态。普通“关闭悬浮窗”动作仍不停止播放。
- `FloatingMiniPlayerService` 的三窗口结构、三个独立 WindowManager 窗口、`FloatingOverlayPlacement`、左右镜像、Choreographer 帧同步、小数拖动余量、画圈定位 Intent、5 秒长按时长、歌词卡片 Seek 触摸屏蔽阈值、180ms 歌词提前量均未改动。进度 ticker 仍只检查权限，不推进播放时间。
- 新增纯 Kotlin 测试覆盖当前实例匹配、不同曲目 / 空标识拒绝，以及同一 media ID 的不同 playback generation 不相等。
- 自动化测试不能证明真机的三窗口绘制、跨应用手势、显示层坐标或通知服务关闭行为；这些项目仍需在 PR #70 的设备清单中逐项实测。


## 12. PR #70 — 旧播放器 / 旧通知服务清理与 Phase 2 收口

[PR #70](https://github.com/WuLinLee/MusicMeta/pull/70) 基于 PR #69 的精确 CI 成功 HEAD `415c72c17a8a1a7bfe43b8d9d5a45dcbc1ab2ba4`，目标是只删除已退出运行时路径的兼容胶水，并保留 Media3 仍在使用的请求 / 重试策略。

- 将 `PREVIEW_AUDIO_FORMAT`、`PREVIEW_AUDIO_BITRATE`、`MAX_AUTOMATIC_PREVIEW_URL_RETRIES`、默认 User-Agent 和 `previewHttpRequestHeaders` 从旧 `PreviewPlayer.kt` 提取到 `PlaybackRequestHeaderPolicy.kt`。Media3 的 `Media3PlaybackDataSource.media3RequestHeaders` 继续调用同一策略，same-host Cookie 过滤、User-Agent、Accept、Referer 和仅 HTTP(S) 的边界不变。
- 删除 `PreviewPlayer.kt` / `PreviewPlayerTest.kt`。它们包含的 Android MediaPlayer adapter、MediaPlayer 错误码与 HEAD 探测已不再是实际播放路径；保留的通用请求头策略通过独立 `PlaybackRequestHeaderPolicyTest` 覆盖。
- 删除旧 `MediaPlaybackService.kt`、Manifest 中旧服务声明、AndroidX `androidx.media:media`（MediaSessionCompat）依赖及旧服务启动 / 停止调用。新 `MusicMetaPlaybackService` 仍是唯一 MediaSessionService 与 ExoPlayer owner；`FloatingMiniPlayerService` 五秒关闭直接停止该新服务。
- 更新 README 源码地图、依赖说明和播放器架构，明确 PR #66–#70 是尚未合并的重构分支；正式 main / v1.72 并不会因本 PR 自动变化。
- 新增 `docs/refactor/phase-2-device-regression-checklist.md`，逐项列出在线 FLAC / MP3、请求头与重定向、403 / 404 / 503、同 Provider 一次重试、本地 SAF、音频焦点、锁屏 / 蓝牙、旋转 / 进程重连、唯一通知、三窗口手势 / Seek / 5 秒关闭和下载 / 用户数据回归。清单全部标记“待验收 / 未验证”，需真实 Android 设备逐项填写。
- PR #70 的 CI 必须对最终 HEAD 独立通过 JVM 单元测试、Debug / Release、APK 签名 / 包信息和 Artifact 上传。CI 不代表真机验收；Phase 2 的设备回归仍未完成时，不得宣称完整验收或发布正式版。

## 13. 播放会话所有权收口：服务直接导航

第 10、11 节记录了初始迁移阶段“Service 队列没有目标时再请求根级 UI 导航”的过渡实现。该路径已经由当前实现取代，不能再把 Activity / Compose 当作切歌的必要参与者。

- `MusicMetaPlaybackService` 现在是顺序、乱序、单曲循环和在线队列上下文的运行期所有者。首次点播通过 `PLAY_QUEUE` 同时提交已解析的当前曲目与内存中的导航上下文；后续歌曲结束、通知栏、锁屏、媒体按键、应用按钮和悬浮窗上一首 / 下一首都先使用服务队列，再由 `PlaybackNavigationCoordinator` 在同 Provider、同平台、同音质内定位与解析目标。
- `PlaybackNavigationCoordinator` 保存当前歌单 / 候选位置、最近位置与来源键、实际播放历史和已定位的分页批次。顺序模式按位置前进；乱序模式排除当前与最近曲目并返回实际乱序历史；单曲循环的自动结束由 ExoPlayer 留在当前项，手动上一首 / 下一首仍正常定位；歌单目标每批最多读取 100 首，再执行已有唯一匹配规则。队列边界、没有上下文和解析失败分别报告，解析失败不会提前替换当前曲目。
- Provider 搜索、唯一匹配、试听 URL 解析及现有的一次瞬时重试移入 `AndroidPlaybackNavigationResolver`，但不会静默更换 Provider、平台、音质或跨源重试。上下文 Bundle、Provider 签名参数、已解析直链和请求头只在同进程内存中流转，不写入 SharedPreferences、公开 MediaMetadata、普通日志或错误报告。
- `PlayerConnection` 改为 `MusicMetaApplication` 持有的进程级实例，并由 `MusicMetaNavigation` 与 `FloatingMiniPlayerService` 复用。Compose 销毁只结束界面观察，不再释放服务连接；`playQueuedNext` / `playQueuedPrevious` 在服务命令可用时总是把标准切歌请求交给 Session，使单曲在线队列也能进入服务侧导航。快照增加真实 `playbackMode` 和独立的导航事件；导航错误不会伪装成当前音频播放失败。
- 悬浮窗从进程级 `PlayerConnection` 直接收集标题、封面、播放状态、时间轴与模式，播放 / 暂停、模式切换、Seek、上一首和下一首直接控制同一 Session。`ACTION_UPDATE` 仅补充歌词、译文和窗口偏好；Activity 不存在时旧歌词会在媒体项切换后清空。系统媒体卡片的关闭悬浮窗动作在悬浮服务存活时直接更新全局开关并停止浮层，不再依赖 Activity 广播接收器。
- 自动化由 `PlaybackNavigationCoordinatorTest` 覆盖顺序与边界、乱序最近排除和历史返回、100 首分页位置、解析失败不改变当前状态以及单曲循环不触发自动导航。它不调用真实 Provider；第三方服务实时状态、通知栏 / 蓝牙实体按钮、后台长播与三窗口手势仍须真机和 Preview / 正式 APK 分别验证。
