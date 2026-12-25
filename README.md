# 音笺 MusicMeta

MusicMeta（音笺）是一款面向 Android 的歌单整理、音源搜索与本地音乐管理应用。它可以读取可公开访问的网易云歌单，搜索并试听音源，下载音频，并在来源允许时补齐封面、歌词和音频标签。

## 当前版本

- 当前源码与正式版：`v1.86`，`versionCode = 84`
- 最新 APK：[MusicMeta-v1.86.apk](https://github.com/WuLinLee/MusicMeta/releases/download/v1.86/MusicMeta-v1.86.apk)
- APK 大小：`32,458,645` 字节
- APK SHA-256：`9b7fd711a61e6c741d5dadb7183f605057b6608bc2382f63c73f930eacb5808b`
- 应用 ID：`com.wulinlee.musicmeta`
- 系统范围：最低 Android 10（API 29）；`compileSdk / targetSdk = 35`
- 全部版本：[GitHub Releases](https://github.com/WuLinLee/MusicMeta/releases)

> **签名提醒：** 当前仓库没有配置长期 Release 签名密钥，正式工作流会用临时密钥签名。v1.86 不能直接覆盖 v1.85；安装前先备份可导出的数据，再卸载旧版。卸载可能删除应用私有数据。不要假定不同 Release 使用同一张证书。

Debug 构建使用独立应用 ID 后缀 `.debug.phase1b`，Preview 构建使用 `.preview`，不会与正式版共享应用私有数据。

## 主要功能

- **歌单读取：** 支持网易云公开歌单及可访问的“我喜欢的音乐”；私密、受限或要求登录授权的内容不保证可读。
- **直接搜歌：** 搜索网易云、酷我、JOOX、Bilibili 等候选音源，具体范围由当前音源服务和平台决定。
- **本地曲库：** 扫描常见音乐目录或用户授权的 SAF 目录，支持虚拟滚动、排序和快速定位。
- **下载与元数据：** 先校验下载地址、HTTP 响应和音频内容，再保存音频；可按设置写入标签、封面和歌词。
- **音频质量：** 可选 MP3 128 kbps、MP3 320 kbps 或 FLAC。应用不会把低规格音频转码或伪装成无损，实际质量由上游音源决定。
- **Media3 后台播放：** `MusicMetaPlaybackService` 独占 ExoPlayer 和 MediaSession；应用内播放器、通知栏、锁屏、蓝牙媒体键和悬浮窗共享同一播放状态、队列和导航上下文。
- **悬浮播放器：** 支持系统悬浮窗和应用内备用播放器，提供封面、歌词、进度、播放模式和上下曲控制。
- **安全诊断：** Debug / Preview 可查看最近 24 条非敏感操作记录、网络阶段耗时和错误摘要；Release 不启用额外诊断日志。

## 使用说明

1. 从 [GitHub Releases](https://github.com/WuLinLee/MusicMeta/releases) 下载正式 APK。
2. 在“歌单”页输入可公开访问的歌单链接或 ID；也可以进入“直接搜歌”。
3. 核对候选结果的歌名、歌手、专辑和版本后再试听或下载，避免把同名翻唱、现场版或重制版当成目标录音。
4. 在“本地”页扫描音乐目录；需要其他目录时，通过系统选择器授予访问权限。
5. 在设置中选择音源服务、平台、音质、保存位置、封面 / 歌词和悬浮歌词偏好。

首次使用跨应用悬浮窗时，需要在系统设置中授予“显示在其他应用上层”权限。撤销权限后，跨应用悬浮窗不可用。

## 音源选择与失败边界

用户在 **GD Studio** 与 **flac.music.hi.cn** 之间明确选择服务。应用不会因为一个服务失败而静默切到另一家，也不会静默更改音乐平台或音质。

- **GD Studio：** 当前配置网易云、酷我、JOOX、Bilibili；公开 API 慢响应等待时间为 35 秒。仅对明确的瞬时服务端错误执行有限重试；`music.gdstudio.xyz` 与 `music.gdstudio.org` 仍属于同一服务内部路线。
- **flac.music.hi.cn：** 当前实现网易云和酷我。网易云使用 `myhkw + type=wy` 和响应中的 `media_id`，当前只提供 MP3；选择 FLAC 时会明确报错，不会要求重新搜索时不带 ID 的旧路线或自动降级。
- **无结果与失败分离：** 服务不可用、传输 / 解析 / 鉴权错误、正常无结果和用户取消是不同状态。失败不会伪装成“没有找到音源”。
- **补全服务：** LRCLIB 和 iTunes Search 用于部分歌词、封面补全；它们不被当作新的音乐下载源。
- **访问边界：** 不绕过验证码、登录限制、付费墙或其他访问控制。网站需要验证时，只提示用户在网页中手动完成。

第三方 API、域名和服务策略会变化，项目不保证任何歌曲或平台长期可用。下载和使用受相关服务条款、版权法规及所在地法律约束。

## 播放与悬浮播放器

播放服务和界面之间的边界以当前源码为准：

- 初次点播由 Provider / Repository 解析地址；解析成功后只把必要 URI、逐请求 Header、非敏感元数据和内存中的歌单 / 候选上下文交给播放服务。
- `MusicMetaPlaybackService` 持有唯一 ExoPlayer、MediaSession、在线导航上下文、播放模式、乱序历史和下一首解析。
- `PlayerConnection` 通过 MediaController 向 MiniPlayer、NowPlayingSheet、通知栏和悬浮窗提供同一快照。
- 顺序、乱序和单曲循环由服务侧队列策略执行；上一首 / 下一首、通知栏、悬浮窗和歌曲自然结束使用同一套导航逻辑，不依赖 Activity 是否存活。
- 请求 URL、Cookie、签名和真实播放地址不写入持久任务、公开媒体元数据、诊断记录或普通日志。

悬浮窗手势：

| 操作 | 行为 |
| --- | --- |
| 单击封面 | 播放 / 暂停 |
| 双击封面 | 展开 / 收起歌词 |
| 长按封面或歌词正文满 5 秒 | 关闭音笺自身的播放、媒体服务、通知并从最近任务移除 |
| 拖动封面或歌词卡片 | 移动悬浮播放器 |
| 拖动时画圈 | 打开音笺并定位当前歌曲 |
| 点击歌词正文 | 切换已加载的原文 / 译文 |
| 点击或拖动进度条 | 跳转播放位置 |
| 点击上下侧键 | 上一首 / 下一首 |
| 点击模式图标 | 切换顺序、乱序和单曲循环 |

无悬浮窗权限时，应用内备用播放器使用相同的主要布局和定位动作。Android 最终回收进程的时机仍由系统决定。

## 技术架构与源码地图

| 范围 | 主要文件 | 职责 |
| --- | --- | --- |
| 界面入口 | `MainActivity.kt`、`MainScreenDestination.kt`、`MainScreenChrome.kt` | Activity 生命周期、根导航、歌单 / 本地 / 设置入口和界面状态 |
| 歌单 | `PublicPlaylistProvider.kt`、`PlaylistRepository.kt`、`PlaylistViewModel.kt` | 网易云公开歌单、分批读取、筛选、缓存和排序 |
| 音源 | `GdStudioApiClient.kt`、`FlacMusicProvider.kt`、Provider 契约实现 | 服务选择、平台能力、搜索、下载地址、歌词、封面、重试和错误分类 |
| 播放 | `MusicMetaPlaybackService.kt`、`PlayerConnection.kt`、`PlaybackNavigationCoordinator.kt`、`PlaybackQueuePolicy.kt` | 唯一 ExoPlayer / MediaSession、服务侧导航、顺序与乱序历史 |
| 悬浮窗 | `FloatingMiniPlayerService.kt` | 三窗口布局、手势、定位和直接控制服务侧播放器 |
| 下载 | `DownloadViewModel.kt`、`DownloadCoordinator.kt`、`AudioPipeline.kt`、WorkManager Worker / TaskStore | 任务持久化、串行队列、恢复、重试、音频校验、标签与发布 |
| 存储 | `MediaPublisher.kt`、`MusicMetaPersistence.kt`、`LocalMusicRepository.kt` | MediaStore / SAF、歌单和本地曲库缓存、本地扫描 |
| 歌词 | `LyricsTimeline.kt`、`LrcMerger.kt`、`EmbeddedLyricsParser.kt` | 时间轴、翻译、罗马音和内嵌歌词的保守解析 |
| 诊断 | `ServiceDiagnostics`、`ErrorSummary`、`docs/service-diagnostics.md` | 固定字段白名单、内存环形缓冲、网络阶段探针和脱敏 |
| 测试 | `app/src/test/java/com/wulinlee/musicmeta/` | 音源协议、状态、队列、下载策略、歌词、布局与排序的 JVM 单元测试 |

主要数据流：

1. **歌单：** 输入链接 / ID → Provider 分页读取 → 缓存与排序 → Compose 连续列表。
2. **下载：** 候选或 URL → 当前 Provider 解析 → HTTP / 音频内容校验 → 私有暂存 → 可选标签、封面、歌词 → MediaStore 或 SAF 发布。
3. **播放：** 首次解析 → 播放服务接管队列和后续导航 → Controller 向所有控制界面同步快照。

当前依赖包括 Kotlin 2.0.21、Android Gradle Plugin 8.7.3、Gradle 8.9、Jetpack Compose、Material 3、Media3 1.9.4、Coroutines、OkHttp 4.12.0、Coil 2.7.0、jaudiotagger 3.0.1，以及 WorkManager 下载队列。项目没有集成 Room 或 DI 框架。

## 诊断与隐私

诊断字段和生命周期由 [服务诊断实现规范](docs/service-diagnostics.md) 约束：

- 最近操作时间线只保存在内存中，最多 24 条，可复制错误摘要或清空。
- 记录限于时间、服务类别、平台、来源、操作、路线、结果、耗时、重试次数和网络阶段。
- 不记录 URL、搜索词、曲目 ID、请求头、Cookie、鉴权信息、响应体、签名参数、真实播放地址或带凭据的跳转地址。
- 每次请求或重试都新建阶段探针；成功、超时、连接失败和取消都必须收尾仍在进行的阶段。
- `MusicMetaDiag` Logcat 标签只在 Debug / Preview 启用，Release 不输出额外诊断日志。

HTTP 2xx、响应结构解析成功、界面显示正确和第三方服务实际可用必须分别验证。CI 通过不代表外部音源已经恢复，也不代表所有 Android 设备交互已经完成实机验收。

## 开发环境与构建

环境要求：

- JDK 17
- Android SDK Platform 35
- Android SDK Build Tools 35.0.0
- Gradle 8.9

在仓库根目录运行：

```bash
gradle --no-daemon :app:testDebugUnitTest :app:assembleDebug :app:assemblePreview :app:assembleRelease
```

常用输出：

- Debug：`app/build/outputs/apk/debug/app-debug.apk`
- Preview：`app/build/outputs/apk/preview/app-preview.apk`
- Release 未签名包：`app/build/outputs/apk/release/app-release-unsigned.apk`

工作流位于 [.github/workflows/android.yml](.github/workflows/android.yml)，负责测试、构建、APK 对齐、签名、包信息检查和 Release 上传。正式发布提交必须同步更新 `app/build.gradle.kts`、README 当前版本信息和 `RELEASE_NOTES.md`。

## 测试、发布与签名

自动化验收不能替代真实设备验收。涉及第三方服务时，应分别报告客户端行为、自动化结果和外部服务实时状态。

正式版核对项：

1. GitHub Actions 对应提交为 `completed / success`。
2. Release 不是草稿或预发布，tag 指向目标提交。
3. APK 名称、大小、SHA-256、包名、`versionName / versionCode` 与源码一致。
4. 核对本次签名分支和证书指纹。
5. 如修改播放、下载或存储，补充对应 Android 真机验收；未验证项目必须明确保留为“未验证”。

工作流使用以下可选 Secrets 判断是否存在长期签名密钥：

- `MUSICMETA_KEYSTORE_BASE64`
- `MUSICMETA_KEYSTORE_PASSWORD`
- `MUSICMETA_KEY_ALIAS`
- `MUSICMETA_KEY_PASSWORD`

四项未完整配置时，工作流会生成临时证书。密钥、keystore 和密码不得写入源码或文档。

## 项目文档

现行文档：

- [版本记录](RELEASE_NOTES.md)
- [服务诊断实现规范](docs/service-diagnostics.md)
- [GitHub 分支与清理记录](docs/BRANCHES.md)
- [第三方资源与许可](THIRD_PARTY_NOTICES.md)
- [工程协作边界](AGENTS.md)

历史实施资料：

- [渐进式重构路线与阶段索引](docs/refactor/README.md)
- [Phase 2 Media3 架构记录](docs/refactor/phase-2-media3-architecture.md)
- [Phase 3 Provider 收尾记录](docs/refactor/phase-3-closeout.md)
- [Phase 4 后台下载架构](docs/refactor/phase-4-background-download-architecture.md)

`docs/refactor/` 记录的是当时的设计、PR 和验收状态。Phase 0–4 已经随 PR #90 合入主线；其中“PR 未合并”“main 仍为某旧版本”等表述属于历史快照，不代表当前仓库状态。

## 当前限制

- 不保证私密歌单、受限资源或必须登录授权的内容可用。
- 不保证第三方音源长期可访问，也不保证每首歌都能找到目标录音版本。
- 自动化测试不能覆盖所有 Android 版本、厂商 ROM、SAF Provider、蓝牙设备、进程回收和长时间后台播放场景。
- 悬浮窗依赖系统授权；系统回收进程或用户撤销权限后，跨应用显示和播放不保证持续。
- 封面临时签名版本不能覆盖其他证书签名的旧版；更新前必须核实签名和备份数据。
- Provider 和第三方服务的商业授权状态不由本项目保证；接口条款、服务可用性和平台范围可能变化。

## 许可与第三方服务

- 项目源码采用 MIT License，见 [LICENSE](LICENSE)。
- 第三方组件和图标许可见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。
- 项目与网易云音乐、GD Studio、LRCLIB、Apple 或其他音源服务没有官方关联。
- 使用 GD Studio 时需注明“GD音乐台 (music.gdstudio.xyz)”，并遵守其 CC BY-NC 4.0 / 非商业使用限制及服务条款。接口许可不授予下载或再分发任何录音的权利。
