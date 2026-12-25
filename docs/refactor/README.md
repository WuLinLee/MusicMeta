# MusicMeta 渐进式重构路线

> **历史状态说明（2026-12-26）：** 本目录保存 Phase 0–4 的设计、PR 和验收快照，当前产品状态以仓库 [README](../../README.md) 与 [版本记录](../../RELEASE_NOTES.md) 为准。PR [#90](https://github.com/WuLinLee/MusicMeta/pull/90) 已将 Phase 1A / 1B / 1C、Phase 2 Media3、Phase 3 Provider、Phase 4 下载任务及相关体验修复合入 `main`；当前正式版为 v1.86。下文出现的“PR 未合并”“main 仍为 1.72”“分支仍开放”等表述均只描述当时快照，不代表当前 GitHub 或源码状态；真实分支与 PR 状态以 GitHub 为准。

> 本文件定义后续重构的顺序、边界和验收方式。它是计划，不代表尚未实施的阶段已经完成。
>
> **Phase 0 原始基线（历史记录，非当前 main）：** MusicMeta 1.72 · `versionCode = 76` · commit `911fedab8d4e3e858179ce618c467c0e8176ea29`。
>
> **本次文档核对基线 main：** `d1f7ef34a885a0291a8c605dfad41a708836fa44`（2026-12-01，PR #46 合并后、PR #45 文档更新前）。PR #43 / #44 仅更新文档；PR #46 仅新增 GD Studio 镜像 host 签名单元测试，均未改变生产代码。本次架构盘点所依据的生产代码仍为 `ac9eb6dafd2bd432ec9d6ea836408551bc2cbc7e`（PR #42 合并后），应用版本为 1.72 / `versionCode = 76`。下方 Phase 1A 只将已合并进 main 的工作标记为完成；代码实施与真机验收分开说明。

## 目标

把 MusicMeta 从“Activity 持有大部分业务状态”的单体 Compose 应用，渐进演进为具备清晰数据层、屏幕状态层、独立播放服务、可维护音源适配器和可靠后台下载任务的 Android 应用。

重构不以文件数量或 `MainActivity.kt` 行数作为成功标准。成功标准是职责边界清晰、行为可测试、功能不回归、用户数据不丢失。

## 不可破坏的规则

1. **保护用户数据。** 不清除已有歌单缓存、本地曲库、下载目录 URI、持久化 SAF 授权、用户音源选择、音质和文件命名设置。任何设置迁移必须是幂等的，并有旧配置测试。
2. **保护悬浮窗。** 在 Phase 2 之前不改三窗口的 WindowManager / ComposeView 生命周期、坐标、布局、帧同步和手势识别。迁移播放连接时只替换数据与命令通道。
3. **尊重手动选源。** 搜索、解析、错误重试均在用户当前选择的服务范围内。GD Studio 的主机镜像切换只属于 GD Studio；不能把服务切换或平台切换伪装成“重试”。
4. **保留音源诊断。** 区分 DNS / 连接 / HTTP / API 业务错误 / 无效候选 / 访问验证；错误信息必须继续隐藏 Cookie、Token、签名、URL 中敏感查询参数。
5. **不绕过访问控制。** 不加入验证码破解、登录限制绕过、付费资源解锁或无关域名 Cookie 传递。
6. **每个 PR 只推进一个可验收的行为组。** 先提交接口和测试，再迁移调用方；禁止一次性大规模格式化或重写。
7. **不因为重构随意升级全套依赖。** 新依赖按阶段加入，版本以实施时官方稳定版和现有 AGP / Kotlin 兼容性为准；不为追新而把 RC / Beta 用到正式版。
8. **MIT 许可边界。** 外部项目可以用来研究交互、架构和 API 设计；未完成许可证兼容性审查前，不复制 GPL / AGPL 项目的实现代码。

## 阶段顺序

### Phase 0 — 基线与功能锁定

**状态：已完成。**

- 记录正式源码版本、Release 资产、构建记录和依赖基线。
- 修复 README 中过期的版本号、平台清单、源码地图与播放器描述。
- 建立悬浮窗、播放、歌单、音源、下载、存储和配置迁移的行为清单。
- 区分“源码可确认”“JVM 测试覆盖”“CI 已通过”和“真机尚待验收”，不能把它们混为一谈。

**验收：** 文档与当前 `main` 源码一致；基线提交和 Release 可追溯；不改变运行时行为。

### Phase 1A — 业务边界拆分，不改 UI 外观

- 从 `MainActivity` 中逐步分离歌单、音源搜索、本地曲库、元数据和下载编排。
- 优先复用已存在的 `PublicPlaylistProvider`、`FlacMusicProvider`、`MetadataProvider`、`AudioPipeline`、`LocalMusicScanner` 和 `MusicMetaPersistence`，避免新建一套重复数据源。
- 建立 Repository 接口与实现，再引入屏幕级 ViewModel / `StateFlow`。
- 统一操作结果、加载状态、错误状态和取消语义；不要把 Android Context 或 Compose 状态散落到 Repository。
- 播放器先通过边界接口隔离；本阶段不更换 MediaPlayer，不改悬浮窗实现。
- 先迁移一个纵向功能切片（歌单读取 / 分页 / 缓存），通过测试后再迁移本地曲库与搜索；每个切片只改变一个数据边界，不一次性搬走页面状态。
- **已合入 main：** `PlaylistDataSource` / `PlaylistRepository` 统一歌单读取边界，4 处加载调用改经 Repository，保持 28 秒请求超时，并通过参数转发与超时取消 JVM 测试。
- **已合入 main：** `LocalMusicRepository` 统一本地音乐扫描与快照保存；现有 `LocalMusicScanner`、`MusicMetaPersistence` 格式和文件名不变，并用 JVM 测试验证正常保存、扫描失败不写缓存及保存失败仍返回已扫描结果。
- **已合入 main：** `MusicSearchDataSource` / `MusicSearchRepository` 把候选搜索从页面中隔离，四处搜索调用改经 Repository；保留 28 秒超时、所选服务与平台、Cookie、UA、fallback keyword、forceRefresh 和结果缓存语义。歌词、封面与下载地址仍直接走既有 Provider。
- **已合入 main：** `DownloadMetadataRepository` 组合下载所需的通用封面 / 歌词资产与当前选中音源歌词；保持原文优先级、翻译回退、元数据失败后继续下载，以及原有错误报告顺序。
- **已合入 main：** `PlaybackLyricsRepository` 统筹流媒体试听歌词的网易云优先、所选音源补缺和 LRCLIB 原文兜底；本地歌曲继续直接读取内嵌歌词，试听状态与播放器不变。
- **已合入 main：** `PlaybackCoverRepository` 统一封面 URL 的所选音源优先与通用元数据回退；保留空值 / 异常触发回退的旧语义，不搬迁图片下载、缓存和 Compose 显示。
- **已合入 main：** `DownloadUrlRepository` 为三个下载 / 试听地址解析入口提供统一边界；hi.cn 同平台重试、GD Studio 标记、错误上下文与取消仍由既有 Provider 负责，不增加超时或跨源回退。
- **已合入 main：** `DownloadLyricsComposer` 把下载歌词的 YRC 规范化、翻译启用判断、定时 LRC 合并和罗马音附加抽为纯内容组装；下载、标签写入与 sidecar 发布仍留在原流程。
- **已合入 main：** `DownloadedAudioPreparer` 统一本地下载结果的扩展名 / 所选音质核验与文件命名；不更改音频字节、不覆盖同名文件，并继续由原下载流程负责临时文件清理。
- **已合入 main：** `DownloadFolderResolver` 把用户下载文件夹规则转换为可选子目录名称；目录创建与 MediaStore / SAF 发布仍留在原流程。
- **已合入 main：** `MediaPublisher` 从 `AudioPipeline.kt` 拆出独立文件，并把音频扩展名到 MIME 类型的映射抽为可测试函数；MediaStore / SAF 写入、冲突命名和清理语义保持不变。
- **已合入 main：** `AudioTagWriter` 从 `AudioPipeline.kt` 拆到独立文件；保留 jaudiotagger 的读写顺序、字段跳过规则、封面识别及错误语义，新增封面 MIME 识别的 JVM 测试。
- **已合入 main：** 将 `AudioFileNamer` 从 `AudioPipeline.kt` 拆到独立的 `AudioFileNamer.kt`；原样保留命名格式、音质标签、非法字符清理、150 字符限制、同名追加序号和重命名失败后的复制校验 / 清理语义。新增覆盖命名格式、目录组件清理、同名不覆盖和音频字节一致性的 JVM 测试，并验证下载准备、文件夹规则与媒体发布继续复用该工具。
- **已合入 main：** 将 `AudioDownloader` 的音频文件头签名判断抽到独立的 `AudioFileSignature.kt`；下载器仍负责读取临时文件前 16 字节，签名规则按原逻辑逐项迁移。用 JVM 测试覆盖 MP3（ID3 / 帧同步）、FLAC、M4A、AAC、OGG、Opus、WAV、WMA、短文件头和未知扩展名兼容；HTTP、重定向、Cookie / Referer、1.5 GB 限制、写盘和失败清理不变。
- **已合入 main：** 将下载响应 MIME 到音频扩展名的映射、平台 `MimeTypeMap` 回退和允许扩展名优先级抽到纯 Kotlin `AudioFormatResolver.kt`；保留文件名扩展名优先、已知 MIME 映射、未知 MIME 的平台回退（仍传原始 MIME 字符串）、小写化和不可识别格式错误。新增 JVM 测试覆盖 MIME 别名 / 参数、平台回退调用、扩展名优先与拒绝情况；HTTP、重定向、下载 Header、超时、临时文件和失败清理不变。
- **已合入 main：** 将 `AudioDownloader` 的 Cookie / Referer 头决策抽到纯 Kotlin `AudioDownloadRequestHeaderPolicy.kt`；只返回允许设置的 Header 值，HTTP 请求仍由原下载器执行。用 JVM 测试锁定同一 HTTPS host 才发送 Cookie、跨主机跳转不发送 Cookie、Referer 跨主机时只保留来源站根地址，以及无效 / 非 HTTPS Referer 的旧行为；请求 User-Agent、Accept、重定向、超时和传输实现不变。
- **已合入 main：** 将下载 URL / 重定向目标的协议与 host 合法性判断抽到纯 Kotlin `AudioDownloadRedirectTargetPolicy.kt`。原始 URL、每一跳请求 URL 和解析后的 Location 均复用同一规则；新增 JVM 测试覆盖 HTTP / HTTPS、大小写协议、缺失或空 host，以及 file / data / blob / ftp 等不支持协议。保留 Android `Uri` 解析、OkHttp 相对 Location 解析、重定向状态码、最多 5 次跳转和原错误文案。
- **已合入 main：** 将手动重定向的状态码集合与最大跳转次数抽到纯 Kotlin `AudioDownloadRedirectPolicy.kt`。保持只跟随 300 / 301 / 302 / 303 / 307 / 308，最多跟随 5 次，超过后仍在原检查位置抛出原错误；新增 JVM 测试覆盖状态码边界和跳转次数边界，不改变 Location 解析、响应关闭或请求顺序。
- **已合入 main：** 将下载响应预检抽到纯 Kotlin `AudioDownloadResponsePolicy.kt`。集中处理 HTTP 状态、响应体缺失、已知 Content-Length 上限和 HTML / JSON 响应拒绝，并返回规范化 Content-Type；保留现有检查顺序、错误文案、未知长度（-1）行为及 MIME hint 回退。新增 10 组 JVM 测试覆盖状态码、空响应体、大小边界、HTML / JSON 识别、Content-Type 规范化、MIME hint 回退和检查顺序。
- **已合入 main：** 将音频响应流写入临时文件、下载过程大小上限、空文件检查、音频签名校验和失败文件删除抽到 `AudioDownloadFileWriter.kt`。由原下载器提供 OkHttp body stream 工厂；不改变文件名冲突处理、64 KiB 复制缓冲、错误文案和文件发布流程。新增 8 组 JVM 临时文件测试覆盖成功写入、大小边界、空文件、无效签名、未知扩展名兼容和读取异常后的清理。

- **已合入 main（PR #37）：** `LocalMusicViewModel` 持有本地曲库快照、扫描 loading 和一次性事件；Activity 继续负责权限、SAF 目录选择与持久授权，不改变本地缓存格式和旧快照保留行为。
- **已合入 main（PR #38）：** `PlaylistViewModel` 持有公开 / 红心歌单、分页批次缓存、同步、筛选和缓存保存状态；保留 100 首底层批次、350ms 防抖、旧请求取消和持久化键 / JSON 结构。
- **已合入 main（PR #39）：** `MusicSearchViewModel` 持有候选搜索状态和请求生命周期；保留用户所选 backend / platform、Cookie、UA、fallback keyword、forceRefresh、候选顺序、超时与过期结果隔离。
- **已合入 main（PR #40）：** 建立 `DownloadCoordinator` / `DownloadViewModel`、工作流请求 / 结果和 Android DataSource；下载、元数据、歌词、标签、文件夹和 MediaStore / SAF 发布按现有顺序编排，取消时重新抛出并清理临时文件。
- **已合入 main（PR #41）：** 把 DownloadViewModel 接入 Activity；网站下载和音源候选下载统一进入 ViewModel，页面不再编排完整下载流程或重复启动 URL 解析协程。保留 GD Studio 与 hi.cn 的 Cookie / Referer 隔离、音质映射、解析失败时保留候选面板及下载状态文案。失败测试中移除了 Throwable 引用身份断言，改为断言异常类型 / 消息、工作流未启动及 loading 复位。
- **已合入 main（PR #42）：** 新增 `PreviewPlayer` / `PreviewPlayerFactory` 和 `AndroidPreviewPlayer` adapter；MainActivity 不再直接引用或实例化 Android `MediaPlayer` 类型。Adapter 仍一对一委托给 MediaPlayer；本次没有迁移播放队列、generation、进度时间轴、悬浮窗或 MediaSession 生命周期，也没有迁移 Media3。
- **已合入 main（PR #41 CI run 611、PR #42 CI run 613）：** 两个 PR 的 `:app:testDebugUnitTest`、`:app:assembleRelease`、APK 对齐 / 签名 / 包信息检查和 Artifact 上传均成功。两次 CI 均因未配置长期签名 Secrets 使用临时签名证书；对应工件仅用于构建验证，不代表可无缝覆盖安装正式签名版本。
- **MainActivity 当前剩余职责：** Compose 页面组成、用户输入 / 选择 / 分页 / 筛选 / 滚动等 UI 状态；Android 权限、SAF 目录选择与持久 URI 授权；WebView 站点验证；试听曲目、播放队列、queued-next、播放状态 / 进度以及 FloatingMiniPlayerService / MediaPlaybackService 的状态桥接。试听 URL / 本地 URI 播放通过 `PreviewPlayer` 接口调用 Android adapter。Activity 不再直接执行下载网络请求，也不再负责下载工作流阶段编排。
- **刻意不在 Phase 1A 搬迁：** 不把试听队列和播放世代迁入新 ViewModel，不改播放服务、三窗口悬浮窗、MediaSessionCompat 或后台播放架构；这些变化会涉及生命周期和用户可见行为，应另立阶段和回归计划。
- **PR 与 main push CI 已核实：** PR #41（PR CI run 611、main push run 612）、PR #42（PR CI run 613、main push run 614）的单测、Release 构建、APK 对齐 / 签名 / 包信息检查与工件上传均成功；PR #43 的 main push run 622、PR #44 的文档 main push run 624、PR #46 的 PR CI run 626 与合并后 main push run 628 也成功。PR #43 / #44 仅改文档，PR #46 仅新增测试，没有改变生产代码。临时签名工件仅用于构建验证，不能保证覆盖正式签名安装。
- **Phase 1A 仍未全部验收：** 真实 Android 设备上的 MediaPlayer 网络 / 本地 URI 播放、SAF / MediaStore 下载发布、标签 / sidecar 和悬浮窗交互仍未取得实测结果。CI 成功不能替代这些真机回归。

**Phase 1A 实施状态：代码职责拆分切片已完成并合入 main；PR CI 与合并后 main push CI 均已通过，完整验收仍待真实设备回归。**

### Phase 1B — Material 3 设计系统与导航骨架

**实施原则：先统一设计基础，再引入导航，最后迁移屏幕。** 每一步只改一个可验收边界，不同时重写交互或状态持有。

实施顺序：
1. **主题基础提取（当前第一小步）：** 将现有深色配色及 Material 3 Typography / Shapes 入口集中到 `ui/theme`；首轮颜色值、组件形状和默认排版保持不变，只移动定义位置。间距 token 先建立，不批量替换现有 dp 常量。
2. **导航骨架：** 采用稳定版 Navigation Compose；先把当前完整主界面作为单一旧屏幕接入 NavHost，不拆状态、不增加底部 Tab。为从其他入口进入应用定位播放曲目的 Intent 保留明确路由处理。
3. **屏幕拆分：** 将“歌单 / 本地 / 设置”逐个抽成独立屏幕；诊断入口并入设置。每个屏幕继续使用现有 PlaylistViewModel、LocalMusicViewModel、MusicSearchViewModel 与 DownloadViewModel，避免重复创建状态容器。
4. **返回栈与状态恢复：** 明确歌单、筛选词、分页位置和选中项的保存范围；旋转、进程重建和导航返回分别验证，不能把 ViewModel 已持有的共享状态搬成第二份 UI 真值。
5. **视觉收口：** 只有导航和屏幕职责稳定后，才调整组件样式、间距、Typography 和交互布局；每项可见变化单独列回归检查。

本阶段保护范围：
- 不修改 MediaPlayer / PreviewPlayer、播放队列、MediaSessionCompat、FloatingMiniPlayerService 或三个悬浮窗的 WindowManager 生命周期。
- 不更改 SharedPreferences 键、缓存 JSON、SAF URI 持久授权、下载目录、音源选择、Cookie 与 API 请求。
- 第一小步不增加导航依赖、不改变页面层级、不新增主 Tab，确保可直接与当前界面对比。

验收：
- 所有现有入口和操作仍可到达；主题切换前后颜色值一致。
- 页面旋转、返回栈、歌单分页与筛选状态恢复行为有自动化测试或明确的真机检查项。
- 不产生第二套播放状态，也不触碰 Phase 2 的播放器迁移。

- 将当前写在 `MainActivity` / Composable 文件中的颜色和样式集中为 `ui/theme`。
- 建立统一的 Typography、Shape、ColorScheme、间距和组件样式。
- 再引入导航依赖和页面边界，先搬迁旧 UI，不在此时同时重做所有交互。
- 页面状态由对应 ViewModel 提供，避免导航返回后丢失正在使用的歌单和筛选状态。

**验收：** 原功能可从新导航入口到达；旋转、进程重建和返回栈行为有测试或明确限制；不出现重复的播放器状态。



**当前进度（2026-12-03）：** Phase 1B 主题基础（PR #48）和单路由 Navigation Compose 骨架（PR #49）已通过 GitHub Actions。PR #50 本地曲库 UI 边界（最终 head `406a199`）CI 已通过，真机回归仍未验收。PR #51 歌单摘要 UI 边界（head `95376ba`，Actions Run [46931152880](https://github.com/WuLinLee/MusicMeta/actions/runs/46931152880)）CI 已通过。PR #52 歌单歌曲行 UI 边界（head `4a52dca`，Actions Run [46931903873](https://github.com/WuLinLee/MusicMeta/actions/runs/46931903873)）CI 已通过。PR #53 歌单 LazyList 内容边界：代码提交 `f37bac3` 的 Actions Run [46933457136](https://github.com/WuLinLee/MusicMeta/actions/runs/46933457136)（Run #766）单测、Debug/Release、APK 签名 / 元数据和 Artifact 上传全部 Success；当前分支 head `8c21f3b` 只比该成功提交多一笔文档同步提交。PR #54 已完成内联搜源候选面板和空歌单卡片提取到 `ui/screens/playlist/InlineSourceResultsContent.kt`。应用代码提交 `603ad64` 的 Actions Run [46935029196](https://github.com/WuLinLee/MusicMeta/actions/runs/46935029196) 和最终文档 head `02e317b` 的 Run [46935212470](https://github.com/WuLinLee/MusicMeta/actions/runs/46935212470) 均 Success；单元测试、Debug/Release、APK 对齐签名、包元数据、side-by-side 检查和两个 Artifact 上传全部通过，发布步骤跳过，没有创建 Release。平台选择、音质、试听、复制、下载状态和业务回调仍由 `MusicMetaApp` 管理；`SourceCoverImage` / `PlayGlyph` / `CopyGlyph` 只开放模块内可见性，函数体未改。**PR #54 是纯 UI 内容边界，不是导航页面。**

PR #55 已提取顶部介绍区和四模式输入卡片到 `ui/screens/playlist/PlaylistInputSection.kt`，保留 `intro` / `playlist-input` 两个 LazyList key。公开歌单、红心歌单、直接搜歌、本地四个模式的现有标签、布局、输入控件、启用条件、键盘动作和加载提示均保留；`inputMode`、输入状态、模式切换与偏好写入、帮助弹窗状态、GitHub 跳转失败反馈、搜歌和歌单同步回调继续由 `MusicMetaApp` 管理。UI 文件没有 ViewModel、SharedPreferences、Repository 或请求 / 播放 / 下载执行逻辑。代码提交 `7fba641` 的 Actions push Run [46936405179](https://github.com/WuLinLee/MusicMeta/actions/runs/46936405179) 与 PR Run [46937532190](https://github.com/WuLinLee/MusicMeta/actions/runs/46937532190) 均对该精确 HEAD 返回 Success；单元测试、Debug/Release、APK 对齐签名、包元数据、side-by-side 检查与 Debug / Release Artifact 上传均通过。工件是 Actions 临时构建产物，不是正式 Release。 Debug 工件 [MusicMeta-v1.72-debug（10,363,115 字节）](https://github.com/WuLinLee/MusicMeta/actions/runs/46937532190/artifacts/15639330678)，Release 构建工件 [MusicMeta-v1.72（8,507,341 字节）](https://github.com/WuLinLee/MusicMeta/actions/runs/46937532190/artifacts/15638680923)，均保留至 2027-01-01（GitHub Actions 30 天工件保留期）。旧代码提交 `8dcff00` 因遗漏 `contentDescription` import 导致编译失败；已在 `7fba641` 修正并对修正后的 HEAD 完整验收。真机回归仍未完成。

当前 PR 链 #47 → #48 → #49 → #50 → #51 → #52 → #53 → #54 → #55 → #56 → #57 → #58 全部保持开放、未合并。PR #56 已把 Scaffold 顶栏、分页底栏和四个弹窗分别抽到 `ui/components`；分页选择、设置持久化、SAF 目录选择、本地扫描、缓存清理、Cookie 轮询和 WebView 下载回调仍由 `MusicMetaApp` 持有。兜底迷你播放器代码块与 PR #55 基线逐字一致，跨应用悬浮窗服务、MediaSession 和播放器生命周期均未移动。PR #56 应用代码 head `6f79180` 的 PR Actions Run [46941801876](https://github.com/WuLinLee/MusicMeta/actions/runs/46941801876) 已返回 Success：单元测试、Debug / Release、APK 对齐签名、包元数据、side-by-side Debug 和两个工件上传均通过；无正式 Release。Debug 工件 [MusicMeta-v1.72-debug](https://github.com/WuLinLee/MusicMeta/actions/runs/46941801876/artifacts/15639969082)（10,385,972 字节），Release 构建工件 [MusicMeta-v1.72](https://github.com/WuLinLee/MusicMeta/actions/runs/46941801876/artifacts/15640480464)（8,514,020 字节），均保留至 2027-01-01。第一版和重跑版分别暴露 Gradle metadata 环境异常与 `Dialog` 错误导入；已修正导入并对最终 head 做完整 CI。PR #57 已完成状态所有权与生命周期审计，新增 `docs/refactor/phase-1b-state-ownership.md`；只记录现状与恢复边界，不改运行行为。PR #58 将当前唯一真实 Navigation Compose destination（`main`）显式抽到 `MainScreenDestination.kt`，MainActivity 继续创建并注入原 ViewModel / 播放器工厂，所有 Compose state 仍由该 destination 原样持有。仓库当前没有第二个真实 Navigation destination；不为了凑数量人为创建页面。PR #58 后进行 Phase 1B 自动化与真机回归收尾，再进入 Phase 1C。 PR #58 应用代码提交 `a863b3d` 将 `MusicMetaApp` 整段页面实现移入独立 destination 文件；后续修正提交 `f517d9a` 移除了从 Activity 复制进 destination 的重复内部声明。当前 PR #58 HEAD `f517d9a` 尚无独立 Actions 检查结果，PR #59 的收尾分支已同步这一修正。 PR #59 将记录 Phase 1B 结构性收尾、自动化验证证据与完整真机回归矩阵；不能以 CI 替代真机验收。不得在 Phase 1B 重写跨应用悬浮窗或应用内兜底迷你播放器。

PR #57 完成状态所有权与生命周期审计，新增 `docs/refactor/phase-1b-state-ownership.md`。审计区分 Activity-scoped ViewModel、Preferences / MusicMetaPersistence / SAF grant、Compose remember、PreviewPlayer、MediaSession / 悬浮窗 service 和进程内错误轨迹；明确配置变化与进程死亡的差异、当前单 destination 返回行为及不可恢复的播放器 / 活动任务状态。此 PR 不移动状态、不改变业务行为。


### Phase 1C — 主界面体验重构

- 规划“歌单 / 本地 / 设置”三个主入口；诊断归入设置内，不单独占用一个主 Tab。
- 使用同一播放状态构建底部 MiniPlayer 和 NowPlayingSheet。
- 加入长按多选、全选 / 取消、批量下载和标签补全；批量写入前展示目标与覆盖风险。
- 歌词 UI 复用现有 `LyricsTimeline`，不复制或重新发明时间轴逻辑。
- 新 UI 不改变下载、匹配、音质和权限底层语义。

**验收：** 三个主入口功能完整；批量操作可取消并反馈逐项结果；旧用户配置不变。

**实施状态（2026-12-03）：** Phase 1C 的四个功能切片 PR #61–#64 与文档收尾 PR #65 均已建立，保持 Open / 未合并；对应最终提交的 Actions Run #810、#815、#829、#875、#876 均 Success。PR #65 精确 HEAD 为 `1357bd56e8d0d6428434fa2bbb31cd8dd9554063`。代码 / CI 收尾已完成，但真实 Android 设备回归仍未执行；逐项清单见 `phase-1c-device-regression-checklist.md`。详细 SHA、Run 和改动范围见文末 Phase 1C 收尾表。

### Phase 2 — Media3 播放服务与悬浮窗连接改造

- 以 Media3 ExoPlayer + MediaSessionService 作为目标播放底座；依赖版本必须按实施时官方发布页与 AAR compileSdk 要求核实，不能只按最新版本号选取。
- 本次核查（2026-12-03）：官方最新稳定版为 1.11.1，1.12.0-rc01 仍是候选版；1.11.x 工具链要求 compileSdk 36 / Kotlin 2.2，而项目保持 compileSdk 35 / Kotlin 2.0.21，因此 Phase 2 使用已核实支持 compileSdk 35 的稳定版 1.9.4。依据与细节见 `phase-2-media3-architecture.md`。
- 播放服务拥有唯一 Player、队列、当前曲目、播放状态和进度；Activity 不再拥有 Player。
- UI 和悬浮窗通过 MediaController / 统一播放控制抽象连接服务。
- 保留 `PlaybackQueuePolicy` 的最近播放历史和随机候选策略，不直接用 ExoPlayer 默认 Shuffle 替换。
- 保留三窗口结构、WindowManager 布局、`FloatingOverlayPlacement`、`Choreographer`、小数拖动余量、画圈定位、5 秒长按关闭、Seek 区域触摸屏蔽和歌词显示提前量。
- MediaSession 自定义动作须继续支持悬浮窗开关；通知栏 / 锁屏只保留一条媒体通知。


**实施状态（2026-12-04）：** PR #66（Media3 1.9.4 依赖与架构基线）与 PR #67（独立 `MusicMetaPlaybackService` / ExoPlayer / MediaSession、OkHttp / SAF 数据源、同 host Cookie 保护、错误分类与 `PlaybackQueuePolicy` 适配）均已完成精确 HEAD 的 CI。PR #68（`refactor/phase-2-media-controller-connection`）基于 #67 HEAD `d2e187fb39e1b290390fd5852de09d5f59f7bbfe`，最终 HEAD `7174fe950a413265c44203f25be693548a9ad371` 的 PR Actions Run #998（`47168800428`）Success；UI / MiniPlayer / NowPlayingSheet / Seek 已通过 MediaController 连接，音源选择、歧义候选手选和 URL 解析仍在原 Provider 路径，在线 / 本地下一首由 `QUEUE_NEXT` 提交给服务，随机策略仍由 `PlaybackQueuePolicy` 决定。PR #69（`refactor/phase-2-floating-overlay-bridge`）基于 #68 的精确成功 HEAD，最终 HEAD `415c72c17a8a1a7bfe43b8d9d5a45dcbc1ab2ba4` 的 PR Actions Run #1012（`47170313697`）Success；悬浮窗更新 / 进度都使用 `platform:id#playbackGeneration` 实例标识，旧世代迟到进度会被丢弃；五秒彻底关闭停止 Media3 Service。三窗口、WindowManager、Choreographer、小数拖动、定位、Seek 屏蔽和 180ms 歌词提前量保持原实现。[PR #70](https://github.com/WuLinLee/MusicMeta/pull/70)（`docs/phase-2-closeout`）已建立并保持 Open / 未合并，基于 #69 的精确成功 HEAD 收尾：共享请求头策略独立提取；旧 `PreviewPlayer` / `MediaPlayer`、`MediaPlaybackService` / `MediaSessionCompat`、旧 Manifest 服务与依赖已清理；新增 Phase 2 真机回归清单。PR #70 的代码 / 构建验收以 [PR 页面](https://github.com/WuLinLee/MusicMeta/pull/70) 中与最新 HEAD 匹配的 PR Actions 结果为准；CI 不替代设备验收。PR #66–#70 均须保持 Open / 未合并；所有真实设备播放、蓝牙、通知、SAF 与悬浮窗验收仍待设备完成。

**验收：** Activity 重建或退到后台不丢播放；系统媒体卡片、蓝牙控制、进度 Seek、上下曲、循环 / 随机和悬浮窗使用同一队列；真机长时间播放与服务重连通过。

### Phase 3 — 音源 Provider 插件化（先内置，后声明式配置）

- 首先建立内置 Kotlin Provider 接口与能力声明；歌单能力独立于曲目搜索能力，不强迫每个 Provider 实现 `getPlaylist`。
- GD Studio 与 hi.cn 先作为内置适配器迁移，保留各自的认证、Cookie、签名、时间、缓存、错误类型和重试限制。
- 远程更新先限于声明式 JSON：字段映射、API 地址、平台能力和版本元数据。
- 配置必须使用可信签名验证；限制 HTTPS、目标 host allowlist、参数白名单、响应大小、超时和重定向；不把用户 Cookie / Token 暴露给规则内容。
- 默认不下载和执行远程 JavaScript、DEX 或任意可执行代码。若未来确实需要脚本运行时，必须单独做沙箱、权限边界、签名、审计和法律政策评估。

**验收：** 新旧 Provider 行为一致；用户选择不会被覆盖；远程规则无法调用任意文件、Cookie 或网络目标；签名 / 版本回滚有测试。

### Phase 4 — 下载与标签后台任务

- `AudioPipeline`、`MetadataProvider`、`LrcMerger`、标签写入和存储发布由 UI 生命周期中解耦。
- 定义 `DownloadCoordinator` / `DownloadScheduler` 接口；不要让音频解析器直接依赖 WorkManager。
- 可延迟、可重试的任务使用 WorkManager；用户主动开始、需要持续进度的长时间传输，按 Android 版本评估 User-Initiated Data Transfer Job 等合适机制。
- 下载、标签、封面、歌词、存储发布分成可重试阶段；记录任务状态，支持取消、恢复和失败清理。
- MediaStore 使用 pending 发布语义；SAF 保留用户持久授权，写入失败时清理临时文档。
- `jaudiotagger` 的标签写入先在应用私有临时文件完成，再提交到目标 URI；不要假设它能直接编辑任意 `content://` URI。

**验收：** 任务不依赖 Activity 存活；取消 / 重试 / 重启恢复可预测；文件无半成品泄漏；MediaStore 和 SAF 均完成真实设备验收。

## 开源项目参考与许可边界

以下仓库用于研究架构、组件分工和交互，不把它们的源文件复制到 MIT 项目中。各项目许可与维护状态可能变化，引用前仍应在实施时复查对应 LICENSE 和目标分支。

| 项目 | 观察到的设计 | MusicMeta 采用方式 |
|---|---|---|
| [Gramophone](https://github.com/FoedusProgramme/Gramophone) | Media3 播放服务、MediaController / ViewModel 连接；当前活跃分支使用 Media3 | Phase 2 的主要架构参考。仓库标注 GPL-3.0，只借鉴边界，不复制源码 |
| [InnerTune](https://github.com/z-huang/InnerTune) | `PlayerConnection` 暴露播放状态 Flow，ViewModel 按屏幕组织 | Phase 1A / 2 的状态连接参考。GPL-3.0，只借鉴结构 |
| [Rhythm](https://github.com/cromaguy/Rhythm) | Repository 分层、队列状态和多选状态持有器 | Phase 1A / 1C 参考。GPL-3.0，只借鉴设计 |
| [SimpMusic](https://github.com/maxrave-dev/SimpMusic) | 多页面 Compose Navigation、模块化页面结构 | Phase 1B / 1C 参考。GPL-3.0，只借鉴导航与 UI 组织 |
| [MusicFree](https://github.com/maotoumao/MusicFree) | 插件能力契约和 Provider 解耦；插件可执行 JavaScript | Phase 3 只研究接口契约；其 AGPL-3.0 代码和远程可执行插件模型不直接移植 |
| [OuterTune](https://github.com/OuterTune/OuterTune) | Material 3 音乐 UI 历史设计 | README 已说明项目不再积极开发，只作历史视觉参考，不作为当前架构依据 |
| [MusicPlayer-JetpackCompose](https://github.com/DawinderGill/MusicPlayer-JetpackCompose) | 小型 Repository / ViewModel 示例 | 代码较旧（最近推送为 2023 年），仓库未检测到 SPDX 许可证声明；只作概念参考，不复制代码 |

## 官方 Android 文档参考

- [Guide to app architecture](https://developer.android.com/topic/architecture)：UI / data / 可选 domain 分层、UDF、状态持有器和 Repository 的职责。
- [Data layer](https://developer.android.com/topic/architecture/data-layer)：Repository 作为 UI 层访问数据的入口；各 DataSource 只负责单一数据源。
- [UI layer](https://developer.android.com/topic/architecture/ui-layer)：ViewModel 接收 UI 意图、暴露可观察状态，Compose 使用 StateFlow 观察状态变化。
- [Background playback with MediaSessionService](https://developer.android.com/media/media3/session/background-playback)：Player 与 MediaSession 放入独立服务，由 MediaController 连接 UI。
- [User-initiated data transfer](https://developer.android.com/develop/background-work/background-tasks/uidt)：Android 14+ 用户主动发起的长时间下载 / 传输任务。
- [Support for long-running workers](https://developer.android.com/develop/background-work/background-tasks/persistent/how-to/long-running)：Android 16 上，长时间 Worker 可能消耗 JobScheduler 配额，应按任务类型选择执行机制。
- [Media3 release notes](https://developer.android.com/jetpack/androidx/releases/media3)：2026-12-03 核实最新稳定版 1.11.1、候选版 1.12.0-rc01；本项目因 compileSdk 35 / Kotlin 2.0.21 固定，当前选择兼容稳定版 1.9.4。详细兼容证据见 [Phase 2 架构文档](phase-2-media3-architecture.md)。

## 每个 PR 的交付格式

每个重构 PR 必须说明：

1. 基于哪个 `main` commit，改了哪些文件。
2. 改变了什么职责边界，为什么不直接进行更大重写。
3. 哪些既有行为明确保持不变。
4. 新增 / 调整了哪些测试，测试结果是什么。
5. 对应 GitHub Actions 的测试、构建和签名结果。
6. 哪些项目仍需要真机验收；没有真机证据时明确写“未验证”。

禁止仅凭“能编译”宣称功能已经通过验收。


---

## Phase 1C — 实施收尾进度（2026-12-03）

**四个功能 PR 与一个文档收尾 PR 均已完成，各自最终精确 HEAD 的 GitHub Actions 均 Success；真机回归仍待执行。** PR #47–#65 在本次收尾快照中保持 Open / 未合并，本轮没有创建或更新 Release；仓库原有 v1.73 备份 Release 保持不变。

| 步骤 | PR / 分支 | 最终 HEAD | PR Actions | 内容 |
|---|---|---|---|---|
| 1. 跨页面共享播放与全局会话状态 | [#61](https://github.com/WuLinLee/MusicMeta/pull/61) / `refactor/phase-1c-shared-app-state` | `b44d8fdbeb70549bc6621b181ebc6d2d908c950b` | [Run #810 Success](https://github.com/WuLinLee/MusicMeta/actions/runs/47040466440) | `MusicMetaAppState` 位于 NavHost 上方；播放器、队列、播放世代、会话回调、错误摘要、状态提示、SAF 下载目标与系统媒体/悬浮窗同步由根生命周期持有 |
| 2. 歌单 / 本地 / 设置三入口 | [#62](https://github.com/WuLinLee/MusicMeta/pull/62) / `refactor/phase-1c-three-tab-navigation` | `3513d9170b548002554c382a7ccc294581a1b5b7` | [Run #815 Success](https://github.com/WuLinLee/MusicMeta/actions/runs/47041688236) | 三个真实 destination；设置包含诊断；父级屏幕壳和 Activity-scoped ViewModel 保持常驻 |
| 3. MiniPlayer / NowPlayingSheet | [#63](https://github.com/WuLinLee/MusicMeta/pull/63) / `refactor/phase-1c-mini-player-and-sheet` | `e3e7cde91e82ff850144fd853c6e104ee3a6b07f` | [Run #829 Success](https://github.com/WuLinLee/MusicMeta/actions/runs/47043066095) | 共享播放状态驱动 MiniPlayer 与正在播放面板；歌词时间轴复用 `LyricsTimeline.kt` 的 LRC parser / 当前行映射 |
| 4. 多选 / 批量下载 / 批量标签 | [#64](https://github.com/WuLinLee/MusicMeta/pull/64) / `refactor/phase-1c-batch-operations` | `68fdb522ab5f2c43e234906d94fdb52836b75b7d` | [Run #875 Success](https://github.com/WuLinLee/MusicMeta/actions/runs/47047101286) | 歌单 / 本地 / 搜源多选；逐首唯一匹配下载；SAF/MediaStore 授权、私有临时副本、回滚、取消与逐项反馈 |
| 5. Phase 1C 文档收尾 | [#65](https://github.com/WuLinLee/MusicMeta/pull/65) / `docs/phase-1c-closeout` | `1357bd56e8d0d6428434fa2bbb31cd8dd9554063` | [Run #876 Success](https://github.com/WuLinLee/MusicMeta/actions/runs/47047818697) | 记录 #61–#64 最终状态、71 个分支快照和完整真机回归清单；纯文档改动 |

- PR #61–#65 在该快照全部 Open / 未合并；#65 是纯文档收尾，不改变应用代码，也不替代真机验收。

### Debug 工件

- Phase 1C 最终功能 PR #64 的 Debug 工件：[MusicMeta-v1.72-debug ZIP](https://github.com/WuLinLee/MusicMeta/actions/runs/47047101286/artifacts/15691605416)（10,502,313 字节）。
- CI 已确认 Debug 包名为 `com.wulinlee.musicmeta.debug.phase1b`，可与旧 Debug（`com.wulinlee.musicmeta.debug`）及 Release（`com.wulinlee.musicmeta`）共存。它使用 Actions 临时签名，仅为测试构建工件，不是正式发行版；工件按 GitHub Actions 保留期在 2027-01-02 到期。
- 下载 ZIP 后解压，安装其中 APK。新版应用数据独立，不会自动继承旧 Debug 的私有数据。

### 真机验收状态

CI 成功不代表真实设备验收。Phase 1C 尚未获得实际设备回归结果；完整逐项清单见 [Phase 1C 真机回归清单](phase-1c-device-regression-checklist.md)。未验证项目包括三入口切换时播放持续、筛选/列表滚动保留、MiniPlayer/Sheet Seek 与歌词同步、系统媒体卡片/蓝牙控制、跨应用悬浮窗、批量下载取消、SAF 同目录写权限、MediaStore 系统授权与标签写入回滚。

### Phase 1C 保护边界复核

- PR #47–#65 全部保持 Open、未合并；任何合并 / 关闭 / 分支删除仍须单独授权。
- 没有更改 Navigation Compose 2.9.8；没有切换 Provider、平台、音质、歌单顺序/匹配、下载命名或底层下载协调器。
- `FloatingMiniPlayerService` 三窗口、手势、放置和五秒长按未改；`FloatingMiniPlayerBridge` 协议与 `MediaPlaybackService` / MediaSession 未改；没有把 MediaPlayer 替换为 Media3。
- 没有清除 SharedPreferences、缓存或既有 SAF 持久授权。批量标签写入只有在确认弹窗及系统写入授权后才尝试替换文件。


---

## Phase 3 — Provider 插件化实施状态

Phase 3 的四个堆叠 PR 分别推进契约、内置适配器、声明式 JSON 安全门和设置 / 文档收尾。它们保持 Open / 未合并；当前 main 源码仍为 1.72。仓库现存 v1.73 正式 Release 来自 Phase 1A 备份分支 `backup/phase-1a-final`（commit `34efc5bba3e443ae6dd738691bec8ddc46027c8f`），也不包含 Phase 2 / Phase 3 堆叠改动。

| 步骤 | PR / 分支 | 最终 HEAD | Actions | 说明 |
|---|---|---|---|---|
| Provider 合约 | [#71](https://github.com/WuLinLee/MusicMeta/pull/71) / refactor/phase-3-provider-contract | b9cfc66730c6d29ec874cd52d6dcc43b25af3bdb | [Run #1027 Success](https://github.com/WuLinLee/MusicMeta/actions/runs/47264973733) | 能力接口、静态描述符、精确注册表和脱敏测试 |
| 内置适配器 | [#72](https://github.com/WuLinLee/MusicMeta/pull/72) / refactor/phase-3-builtin-adapters | 99f027c72fcc09ef37f3bb0dc56a6b668f6d94d5 | [Run #1030 Success](https://github.com/WuLinLee/MusicMeta/actions/runs/47278343455) | GD Studio / hi.cn 适配器，旧网络实现兼容迁移 |
| 声明式规则 | [#73](https://github.com/WuLinLee/MusicMeta/pull/73) / refactor/phase-3-declarative-rules | 474ca4f62887e5a7c0c1567df540bbf92f586727 | [Run #1037 Success](https://github.com/WuLinLee/MusicMeta/actions/runs/47279294137) | ECDSA 签名、严格 JSON、HTTPS host allowlist、隐私与 revision 防回滚 |
| 设置与收尾 | [#74](https://github.com/WuLinLee/MusicMeta/pull/74) / docs/phase-3-closeout | 实施提交 18273ab9891728fc2a1b93f97300860a0497901c | [Run #1038 Success](https://github.com/WuLinLee/MusicMeta/actions/runs/47279496586) | 只读展示内置能力、文档和真机回归清单 |

PR #73 的 Debug / Release-build 工件见 [Run #1037](https://github.com/WuLinLee/MusicMeta/actions/runs/47279294137)；PR #74 实施提交的工件见 [Run #1038](https://github.com/WuLinLee/MusicMeta/actions/runs/47279496586)。这些均为 Actions 构建工件，不是正式 Release。

### 当前运行与授权边界

- ProviderRegistry 以 Provider ID + 规范 platform ID 精确路由；无默认 fallback、无跨 Provider / 平台 fallback。
- PublicPlaylistProvider 仍是独立的网易云公开 / 红心歌单数据源。
- GD Studio 与 hi.cn 继续保留各自 Cookie、签名、请求、错误分类、缓存和重试边界。
- 远程规则默认不接受：当前没有生产公钥或 allowlist；规则也不会被注册为 Kotlin Provider。
- 没有远程下载、JS、DEX、脚本、反射或任意代码执行入口；不移植 GPL / AGPL 项目代码。
- Provider 商业授权状态在仓库中标记为未核实；在获得上游明确许可前按非商业用途处理。

### 设备验收

JVM / Actions 不是 Android 真机验收。Phase 3 当前仍需实际设备验证音源选择保存、GD Studio 平台矩阵、hi.cn Cookie / SafeLine / 同平台候选重试、缓存、错误脱敏、封面 / 歌词优先级和公开歌单顺序。完整测试项见 [Phase 3 真机回归清单](phase-3-device-regression-checklist.md)。

## Phase 4 — 下载与标签后台任务实施状态（2026-12-04）

**代码实现与自动化 CI：四个堆叠 PR #75–#78 均已完成，精确 HEAD 的 Actions 均 Success。真机设备验收仍未完成；PR 均保持 Open / 未合并，当前 main 与正式 Release 未改变。**

| 步骤 | PR / 分支 | 代码验收 HEAD | Actions | 实施结果 |
|---|---|---|---|---|
| 1. 任务架构与契约 | [#75](https://github.com/WuLinLee/MusicMeta/pull/75) / `refactor/phase-4-download-architecture` | `2ddcafb0db96826044f3499af37634009ae32f98` | [Run #1044 Success](https://github.com/WuLinLee/MusicMeta/actions/runs/47305608798) | WorkManager 2.12.0、纯 Kotlin task / scheduler 契约、状态机和重试分类测试；此 PR 不改变下载运行时 |
| 2. 持久任务与 Worker | [#76](https://github.com/WuLinLee/MusicMeta/pull/76) / `refactor/phase-4-background-worker` | `3951149782ba4a424cabb398d24f862280aa2b24` | [Run #1047 Success](https://github.com/WuLinLee/MusicMeta/actions/runs/47317763843) | SQLite TaskStore、taskId-only Worker 输入、唯一任务调度、网络约束、有限重试、前台通知和私有临时文件阶段 |
| 3. 单曲 / 批量接入 | [#77](https://github.com/WuLinLee/MusicMeta/pull/77) / `refactor/phase-4-download-ui` | `70b979e6f916b80c6fe54da33c024822541d4725` | [Run #1063 Success](https://github.com/WuLinLee/MusicMeta/actions/runs/47321123946) | DownloadViewModel 接入持久队列，批量串行，重新打开恢复状态；ViewModel 清理不取消 WorkManager |
| 4. 发布恢复与清理 | [#78](https://github.com/WuLinLee/MusicMeta/pull/78) / `refactor/phase-4-download-hardening` | `8ad481ec1614c81712920c172a3d0b756dace544` | [Run #1067 Success](https://github.com/WuLinLee/MusicMeta/actions/runs/47323176351) | MediaStore / SAF 持久发布回执、确定性 staging、崩溃恢复、每日孤立文件清理及终态记录保留 |

### 已落实的保护边界

- WorkRequest Data 只存 taskId；任务记录不存 URL、Cookie、Token、Referer、User-Agent、签名或临时 Provider 响应对象。
- Worker 以 Provider ID / platform ID / song ID 重新定位曲目；不跨 Provider 或平台静默回退。
- 网站 WebView 任意直链仍使用原前台流程；没有安全且稳定的 resolver ID 前不进入可恢复队列。
- MediaStore 使用 pending 行与持久化回执；SAF 使用 staging document，不能安全重命名的 Provider fail closed。
- 清理器只处理 `cacheDir/incoming-audio` 根目录内超过 24 小时、且不被活动任务引用的普通文件；不遍历用户音乐目录、MediaStore、SAF 或其他缓存。终态任务保留 30 天，pending 回执不能直接 prune。
- 不清除既有歌单 / 曲库缓存、设置或 SAF 持久授权；没有合并 PR、删除分支或创建正式 Release。

### 自动化与真机验收边界

PR #78 精确 HEAD 的 Run #1067 已通过 JVM 测试、Debug / Release APK 构建、对齐签名、包元数据、side-by-side Debug 检查和两个 Artifact 上传；正式发布步骤跳过。Debug 工件见 [MusicMeta-v1.72-debug](https://github.com/WuLinLee/MusicMeta/actions/runs/47323176351/artifacts/15834672016)。

CI 不会模拟 Android 进程死亡、真实 WorkManager 调度、系统重启、Android 13 通知权限、Android 14 / 15 前台服务限制、不同 SAF Provider 的重命名行为或厂商 ROM 省电策略。上述项目全部保持“未验证”，清单见 [Phase 4 真机回归验收清单](phase-4-device-regression-checklist.md)。
