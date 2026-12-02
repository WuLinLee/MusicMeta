# Phase 1B 状态所有权与生命周期审计

> 审计基线：PR #56 分支 `refactor/phase-1b-scaffold-dialogs`，应用代码提交 `6f7918072b0cf96e0b336cc843d01bca54110540`；文档同步 head `2c0e7538c69eb072d7a778b9109819a23f2e9df9)。  
> 范围：`MainActivity`、`MusicMetaNavigation`、四个 ViewModel、`MusicMetaPersistence`、SAF URI 授权、`PreviewPlayer`、`MediaPlaybackService` 和 `FloatingMiniPlayerService`。  
> 本 PR 只记录所有权和恢复边界，不迁移业务状态，不改变运行行为。

## 1. 总体结构

| 层 / 所有者 | 当前实际职责 | 生命周期边界 |
|---|---|---|
| `MainActivity` | 创建四个 Activity-scoped ViewModel、播放器工厂、接收悬浮播放器命令广播，并把它们传给 Compose 根界面 | ViewModelStore 与 Activity 关联；配置变化时 ViewModel 保留，进程死亡后重建 |
| `MusicMetaNavigation` | `rememberNavController()` + 一个 `main` route；当前没有第二个实际 destination | Navigation 保存当前导航状态；目前只有单页面，没有内部目的地返回栈 |
| `MusicMetaApp` | 作为现有 main 页面状态容器，持有 Compose UI state、输入状态、筛选状态、选中项、播放器引用、弹窗开关和动作回调 | 大部分是 `remember`，不等于持久化；具体由下文分类 |
| ViewModels | 通过 `StateFlow` 暴露本地曲库、歌单 / 分页缓存、搜源候选、下载进度；网络 / 扫描 / 下载任务放入 `viewModelScope` | 同一 Activity 的配置变化可继续；不等于进程死亡后可恢复 |
| SharedPreferences + `MusicMetaPersistence` | 保存明确选择的设置、输入、页码与歌单 / 本地曲库缓存 | 进程重启后可读取；不保存正在运行的协程或播放器对象 |
| Android services | `MediaPlaybackService` 发布 MediaSession / 通知状态并转发媒体命令；`FloatingMiniPlayerService` 管理系统悬浮窗 UI 与相关状态 | 与 Compose 页面分开运行；本审计不改变其生命周期或协议 |

四个 ViewModel 均在 `MainActivity.onCreate` 中通过 `ViewModelProvider(this, factory)` 创建，因此是 Activity-scoped，而不是由某个 LazyList item 或单独弹窗创建。

## 2. ViewModel 状态所有权

| ViewModel | StateFlow 内容 | 操作生命周期 | 配置变化 | 进程死亡 / 再启动 |
|---|---|---|---|---|
| `PlaylistViewModel` | public / liked playlist、pageCache、sync / page-load / filter flags | `viewModelScope` 中执行同步、分页、整歌单过滤；pageCache 通过 `PlaylistCacheDataSource` 防抖写入 | 保留 ViewModel 与运行中的任务 | StateFlow 重建；`MusicMetaPersistence.loadCaches` 后由 `restoreCachedData` 重新灌入歌单与分页缓存 |
| `LocalMusicViewModel` | tracks、isScanning | `viewModelScope` 执行扫描；仓库扫描后写本地曲库缓存 | 保留 ViewModel 与扫描任务 | StateFlow 重建；由 `loadCaches` + `restoreCachedTracks` 恢复已缓存曲目 |
| `MusicSearchViewModel` | results、isSearching | 搜索 Deferred / activeSearch 属于 `viewModelScope` | 保留搜索结果与正在执行的搜索 | 搜索结果与关键词不是持久缓存；进程死亡后从空结果开始 |
| `DownloadViewModel` | isResolvingUrl、isDownloading、progressMessage | activeJob 与完整 `DownloadCoordinator` 工作流由 `viewModelScope` 管理；`onCleared` 取消 activeJob | ViewModel 不因普通配置变化而清除，任务继续 | 没有持久化的活动 Job / SavedStateHandle；进程死亡后不能恢复原下载任务，只有已写入文件和持久设置仍在 |

注意：ViewModel 的配置变化保留不等于 Android 进程被杀后仍保留。当前四个 ViewModel 都没有使用 `SavedStateHandle` 持久化运行中任务或 UI 状态。

## 3. Compose 页面状态分类

### 3.1 写入 SharedPreferences 后重新读取的状态

这些值由 `MusicMetaApp` 持有当前 Compose 值，但实际恢复来源是 `music_meta_settings`：

- 页面模式与输入：`input_mode`、`last_public_playlist_input`、`last_liked_user_id_input`。
- 页码与分页：`public_current_page`、`liked_current_page`、`local_current_page`、`songs_per_page`。
- 音源选择：`source_provider`、`source_platform`、`source_platform_gdstudio`、`source_platform_flac`。
- 下载设置：`quality`、`naming_format`、`folder_rule`、`download_lyrics`、`write_audio_tags`、`save_translated_lyrics`、`save_romanization_lyrics`、`save_word_by_word_lyrics`。
- 播放 / 悬浮窗偏好：`playback_mode`、`floating_overlay_enabled`、`floating_lyrics_expanded_by_default`、`floating_lyrics_translated_by_default`、`floating_lyrics_font_size_sp`。
- 本地曲库偏好：`local_music_sort_mode`、`local_music_tree_uri`。
- SAF 下载目标：`destination_tree_uri`。

输入模式、公开歌单 / 红心用户 ID、页码、每页数量、音源和下载偏好在 setter 中同步写入 Preferences；它们不是 `remember` 自身具备持久化能力。

### 3.2 由 `MusicMetaPersistence` 保存并在启动后重建的数据

- public / liked playlist snapshot 与 pageCache。
- 已扫描的本地音频曲目快照。

启动时 `LaunchedEffect(folderPreferences)` 在 IO dispatcher 调用 `MusicMetaPersistence.loadCaches`，再分别调用 `PlaylistViewModel.restoreCachedData` 和 `LocalMusicViewModel.restoreCachedTracks`。这条路径负责进程重启后的数据重建，不恢复请求协程本身。

### 3.3 Compose / 页面临时状态

以下状态目前主要以 `remember { mutableStateOf(...) }` 保存，不写 Preferences，也没有独立 SavedStateHandle：

- 当前选中歌曲 `selectedTrack`；直接搜歌关键词 `manualSearchQuery`；public / liked filter 文本。
- 页面状态提示 `status`、页面错误摘要列表 `errorReports`。
- 页码输入框文本 `jumpPageInput`、焦点标记、活动下载显示用的目标目录快照。
- 对话框开关：下载设置、交互帮助、清缓存确认、下载站 WebView 会话。
- 本地排序 / 页面高亮 / 最近播放选择相关的临时快照：`highlightedPlaylistMode`、`highlightedPlaylistTrackId`、`highlightedLocalTrackUri`、`recentlyPlayedKeys`、`recentPlaylistPositions`，以及当前本地 filter 文本。
- WebView 会话界面状态：`verificationOpen`、`verificationCookieStatus`、`verificationCookiePollRequest`、`verificationPageLoaded`。

其中，`rememberLazyListState()` 采用 Compose 提供的 Saver 保存列表滚动位置；它与普通的 `remember { mutableStateOf(...) }` 不同。但列表位置保存不代表筛选文本、选中项、播放器或下载任务也会被保存。

### 3.4 播放器 / 队列所有权

- Activity 传入的 `PreviewPlayerFactory` 创建实际预览播放器；`MusicMetaApp` 通过 `remember { mutableStateOf<PreviewPlayer?>(null) }` 持有播放器实例。
- 当前预览歌曲、当前歌单 / 曲目、预览队列、下一首候选、歌词、封面、播放 / 缓冲状态、播放进度、重试标记和相关协程 Job 都在 `MusicMetaApp` 的 Compose state / remember 引用中。
- `DisposableEffect(Unit)` 在页面组合被销毁时调用 `previewPlayer.value?.release()`。这意味着播放器对象本身不是 ViewModel / Service 托管状态；如果未来有真实 Activity 重建场景，必须专门验证播放是否按预期停止或恢复，不能假设 Compose state 会重建播放器。
- `MediaPlaybackService` 管理 MediaSession / 通知元数据、进度状态与媒体按键命令，并将命令转给 `FloatingMiniPlayerService`；它不持有此页面创建的 `PreviewPlayer` 实例。
- `FloatingMiniPlayerService` 有自己的悬浮窗 Compose state 和位置恢复逻辑。本审计只记录其边界，不修改该服务、手势、位置协议或播放器生命周期。

### 3.5 错误诊断

- `errorReports` 是页面 `remember` 状态：页面重建或进程死亡后会重新开始。
- `RecentOperationTrace` 是进程内同步单例，最多保留 12 条脱敏操作轨迹；在同一进程内 Activity 配置变化后通常仍存在，但进程结束后丢失。
- 复制错误摘要时把页面错误摘要和操作轨迹合并；两者目前都不是跨进程持久化日志。

## 4. 配置变化、进程重建与返回行为

### 配置变化

`AndroidManifest.xml` 对 MainActivity 声明了 `configChanges="orientation|screenSize|keyboardHidden"`。因此常见的屏幕旋转、尺寸变化和键盘显隐变化由 Activity 接收，而不是默认走一次完整 Activity 重建。不要把这几类变化直接等同于进程死亡；仍应在设备上验证 Compose 布局、列表位置和弹窗行为。

如果发生 Manifest 未接管的配置变化或系统要求 Activity 重建，Activity-scoped ViewModel 可保留，但普通 Compose `remember` 状态是否重建取决于 Activity / Composition 实际生命周期；页面当前没有集中使用 `rememberSaveable` 或 SavedStateHandle 保存上述临时 UI 状态。

### 进程死亡 / 冷启动

- ViewModel StateFlow、运行中的搜索 / 同步 / 扫描 / 下载 Job、PreviewPlayer、播放器队列和 Compose remember 状态均不能视作可恢复存储。
- 可恢复数据来自 Preferences、SAF 持久 URI grant、`MusicMetaPersistence` 的歌单 / 分页 / 本地曲库缓存，以及服务各自明确保存的数据。
- 当前没有“恢复上次正在播放歌曲并重新建立 MediaPlayer”的完整持久化流程，也没有“从进程死亡时的下载任务断点续传”的 ViewModel 状态恢复流程。

### 返回键与 Navigation

- `MusicMetaNavigation` 当前只有 `main` destination；没有其它页面 route、嵌套导航图或自定义 `BackHandler`。
- 普通系统返回键按当前 Activity / 系统默认行为处理；目前不存在需要跨多个应用页面回退的导航栈。
- 四个对话框分别使用 `onDismissRequest`；返回键关闭当前可取消弹窗，不是导航到另一个 destination。
- 本阶段不把模式 chips、分页、帮助弹窗、设置弹窗或 WebView dialog 伪装成 Navigation destination。

## 5. PR #58 的边界与后续原则

目前仓库里唯一真实 Navigation Compose destination 是 `main`。PR #58 应只把这一 destination 对应的现有完整页面移入独立的 destination 文件，并让 `MusicMetaNavigation` 明确调用它：

- MainActivity 继续创建并注入现有 Activity-scoped ViewModel 与播放器工厂。
- destination 接收同一批依赖；本 PR 不创建第二份 ViewModel，不移动 Preferences / SAF / download / player 所有权。
- 保留现有单 route、转场关闭、屏幕行为与所有 callback。
- 不因为“未来可能有 Tab”而提前添加 playlist / local / settings route；只有真实独立页面存在时才单独创建 destination。

## 6. 本审计刻意不做的事情

- 不把 Compose state 批量搬进 ViewModel 或新状态容器。
- 不新增 SavedStateHandle 或修改 SharedPreferences 键 / cache 格式。
- 不重写 PreviewPlayer、MediaPlaybackService、FloatingMiniPlayerService、MediaSession 或悬浮窗。
- 不改变搜索 / 匹配 / 分页 / 下载 / SAF / 权限语义。
- 不合并或关闭前序 PR。

上述状态迁移和播放恢复问题应在单独、可验收的后续任务中处理，避免与 Phase 1B 的 UI / Navigation 边界抽取混在同一个 PR。
