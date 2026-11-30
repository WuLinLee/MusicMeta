# Phase 0 — MusicMeta 现状基线

> 基线只描述指定提交的源码与已取得的 CI / Release 证据，不把源码推断写成真机验收结论。
>
> 基线日期：2026-11-30  
> 仓库：[`WuLinLee/MusicMeta`](https://github.com/WuLinLee/MusicMeta)  
> 分支：`main`  
> commit：[`911fedab8d4e3e858179ce618c467c0e8176ea29`](https://github.com/WuLinLee/MusicMeta/commit/911fedab8d4e3e858179ce618c467c0e8176ea29)

## 版本与构建基线

| 项目 | 基线值 |
|---|---|
| `versionName` | `1.72` |
| `versionCode` | `76` |
| `applicationId` | `com.wulinlee.musicmeta` |
| `minSdk` | 29（Android 10） |
| `compileSdk / targetSdk` | 35 / 35 |
| Android Gradle Plugin | 8.7.3 |
| Kotlin | 2.0.21 |
| Java / CI JDK | 17 |
| Gradle（CI） | 8.9 |
| Compose BOM | 2025.02.00 |

主要依赖：AndroidX Core 1.15.0、Activity Compose 1.10.0、Lifecycle 2.8.7、Media 1.7.0、SavedState 1.2.1、Coroutines 1.9.0、OkHttp 4.12.0、Coil 2.7.0、jaudiotagger 3.0.1、JUnit 4.13.2。

## 发布证据

- 当前正式 Release：[`v1.72`](https://github.com/WuLinLee/MusicMeta/releases/tag/v1.72)。
- APK：`MusicMeta-v1.72.apk`，22,101,075 bytes。
- SHA-256：`3e589f7073845e12f51fef5a213cd7f50fc274a3028048b570b8364ff23f1f27`。
- 对应主线成功构建：[Actions run 40865645405](https://github.com/WuLinLee/MusicMeta/actions/runs/40865645405)，commit 与基线一致，结果为 success。
- 该记录证明 GitHub Actions 中的单元测试 / Release 构建 / APK 检查步骤成功；不证明第三方 API 当前可用，也不证明目标设备的播放器交互已经真机验收。

## 当前代码结构

- 单 Android `:app` 模块。
- 18 个主要业务 Kotlin 源文件；8 个 JVM 单元测试文件；当前没有 `app/src/androidTest` instrumentation 测试。
- `MainActivity.kt` 约 4.8k 行，承担 Compose 页面、状态编排、歌单 / 音源 / 下载 UI、试听播放器与 WebView 验证。
- `FloatingMiniPlayerService.kt` 约 1.4k 行，负责独立悬浮窗口。
- 已经抽离的模块包括歌单 Provider、音源 Provider、GD Studio API Client、元数据 Provider、下载 / 标签管线、本地扫描、持久化、歌词处理、排序和播放队列策略。

## 当前播放架构

- `MainActivity` 持有原生 `MediaPlayer`，也是当前播放队列与进度状态的主要所有者。
- `MediaPlaybackService` 使用 `MediaSessionCompat` / MediaStyle 发布系统媒体卡片，并将系统媒体控制转发给悬浮窗命令桥；它本身不拥有实际播放器。
- `FloatingMiniPlayerService` 是 `LifecycleService`，创建三个独立 `ComposeView` / WindowManager 窗口：封面窗口、上一首 / 下一首侧键窗口、歌词面板窗口。
- 悬浮服务通过 `ACTION_PROGRESS` 接收 Activity 的进度；悬浮服务不自建第二个播放计时器，避免歌词时间轴漂移。
- 现有随机播放不仅是 Player 默认 shuffle，还包括 `PlaybackQueuePolicy` 的最近播放历史和分页候选策略；迁移时必须保留。

## 悬浮窗行为不变量

以下内容来自当前源码；真机触控体验仍须在目标设备复测。

| 能力 | 当前源码行为 | 重构要求 |
|---|---|---|
| 窗口结构 | 三个独立 ComposeView / WindowManager 窗口 | Phase 1 不改结构和生命周期 |
| 封面 | 64dp 窗口宽度，单击播放 / 暂停，双击展开 / 收起歌词 | 保持 |
| 侧键 | 独立上一首 / 下一首触控窗口 | 保持 |
| 拖动 | Choreographer 帧回调批量更新窗口位置，保留小数像素余量 | 保持 |
| 坐标 | dp 坐标持久化，位置会按屏幕边界重新约束 | 保持 |
| 歌词窗 | 独立窗口，支持展开 / 收起动画、翻译开关和 Seek | 保持 |
| 长按 | 持续 5 秒触发彻底关闭 | 保持 |
| 画圈 | 要求累计旋转约 (6\pi) 且移动距离达到 360dp | 保持 |
| Seek 触摸区 | 歌词面板底部区域不参与拖动手势（当前配置阈值约 0.68） | 保持 |
| 进度 | 由 MainActivity 提供外部位置，悬浮服务不自行推进播放时间 | Phase 2 改由 MediaController 读同一服务状态 |

**注意：** 手势阈值、圆周轨迹检测、拖动累计和动画竞态属于高风险区域。不要在 Phase 1 中以“顺手重构”为由改写。

## 数据与音源边界

- 歌单通过网易云公开只读接口读取；红心歌单需要由用户 ID 解析到“我喜欢的音乐”列表，受隐私 / 授权限制时可能不可用。
- `MusicSourceConfig` 默认 GD Studio + 网易云。
- GD Studio 配置平台：网易云、酷我、JOOX、Bilibili。
- hi.cn 适配器配置平台：网易云、酷我。
- 用户选择的后端 / 平台是显式配置；GD Studio 的 `.xyz/.org` 镜像切换仍属于同一后端。
- hi.cn 的候选歌曲失效和 API `-1` 与 HTTP 访问验证是不同错误类型；有限重搜不能变成无限重试，也不能静默改用另一后端。
- WebView 产生的站点 Cookie 只能在对应站点需要时使用，不得转发到 GD Studio 或不相关域名。
- GD Studio 请求包含服务端时间与版本化签名；主线当前实现读取 `player.js` 版本，并在签名拒绝时按逻辑刷新时间 / 版本再判断是否重试。
- 错误日志不得输出 Cookie、Token、完整签名或含凭据的 URL。

## 下载、标签与存储边界

- `AudioPipeline.kt` 使用 OkHttp，限制跳转策略并自行验证重定向目标。
- 下载响应需通过 HTTP、内容类型和音频文件头检查；HTML / JSON 错误页不能伪装成音频落盘。
- 当前音频大小上限为 1.5GB。
- 标签和封面由 jaudiotagger 等现有逻辑处理；不要让下载失败留下最终媒体文件或泄漏临时文件。
- 保存路径支持 MediaStore 与用户授权的 SAF 目录；用户的持久化 URI 权限和已选目录不能被迁移代码清除。
- 目前下载 / 标签尚未统一为可持久恢复的后台任务；不要在 Phase 1 先改执行机制。

## 持久化和用户偏好

当前 `MusicMetaPersistence` 持久化歌单快照、分页缓存和本地曲库快照；其他用户偏好通过 SharedPreferences 保存。重构必须先列出所有 Preference key、默认值和迁移行为。任何迁移都须：

- 幂等：重复启动不会重复覆盖。
- 保留用户自定义值，只迁移已知旧默认值。
- 保留目标目录 URI 和持久化授权。
- 为旧版本配置建立纯函数迁移测试；未经确认不得删除旧 key。

## 当前测试覆盖

8 个 JVM 测试文件覆盖：

- GD Studio URL 签名、编码、版本 / 时间桶重试判断。
- hi.cn 错误分类与音源配置。
- LRC / YRC 合并、内嵌双语歌词拆分、歌词时间轴。
- 悬浮窗位置和布局计算。
- 本地音乐排序。
- 播放队列、随机候选与最近播放历史。

未覆盖或不能由当前 JVM 测试证明：

- Android WindowManager / ComposeView 真机手势。
- MediaPlayer 生命周期、真实后台持续播放和系统媒体卡片跨进程重连。
- GD Studio / hi.cn 当前线上可用性、音源匹配正确性。
- 真实 HTTP 下载、跳转链和下载取消。
- jaudiotagger 对真实 MP3 / FLAC 文件的标签兼容性。
- MediaStore / SAF 在各厂商系统上的写入和恢复。
- Activity 被系统回收时的完整恢复流程。

## Phase 0 回归清单

下面的勾选表示已写入验收范围，不代表已经真机通过。

### 歌单与本地曲库

- [ ] 公开歌单加载、刷新、分页和缓存恢复。
- [ ] 红心歌单用户 ID 解析、受限 / 私密列表报错不清空旧数据。
- [ ] 本地音乐 MediaStore / SAF 扫描、排序和刷新。
- [ ] 本地曲目从悬浮窗画圈定位到当前显示列表位置。

### 搜索与下载

- [ ] GD Studio + 网易云 / 酷我 / JOOX / Bilibili 搜索与 URL 解析。
- [ ] hi.cn + 网易云 / 酷我搜索与 URL 解析。
- [ ] 用户切换音源服务后不发生静默自动回退。
- [ ] HTML 验证页、HTTP 错误、API 业务错误、候选失效被分别诊断。
- [ ] 音频校验、标签、封面、原文 / 译文和文件名。
- [ ] MediaStore 与 SAF 保存、失败清理、取消下载。

### 播放器与悬浮窗

- [ ] 顺序、乱序、单曲循环；随机历史和分页队列规则。
- [ ] 上一首 / 下一首、播放 / 暂停、Seek、歌曲结束行为。
- [ ] 通知栏、锁屏、耳机 / 蓝牙媒体控制。
- [ ] 三窗口布局、左右切换、屏幕旋转和边界约束。
- [ ] 单击、双击、拖动、画圈定位、5 秒长按关闭。
- [ ] 歌词原文 / 译文切换、时间轴、Seek 区域触摸保护。
- [ ] 悬浮窗权限撤销和重新授权。

### 配置和升级

- [ ] 下载目录、SAF 持久授权和音质偏好在升级后保留。
- [ ] 音源服务 / 平台选项在升级后保留。
- [ ] 歌词字号及自定义悬浮窗位置在升级后保留。
- [ ] 缓存损坏时安全恢复，不清除用户下载文件。

## 结论

Phase 0 只建立基线和校正文档，不改运行时代码。完成该阶段后，从 Phase 1A 的一个小功能切片开始迁移；任何涉及播放器或悬浮窗的代码变更都应在 Phase 2 专门处理。
