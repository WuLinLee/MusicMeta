# 音笺 MusicMeta

MusicMeta（音笺）是一款以歌单整理和本地音乐管理为核心的 Android 应用：读取可公开访问的网易云歌单，搜索并核对音源，下载音频，并尽可能补齐封面、歌词和音频标签。

> **主线集成记录（2026-12-06）：** PR [#90](https://github.com/WuLinLee/MusicMeta/pull/90) 已以普通 Merge 合入 `main`（merge commit `d6af863df10972223db97ea58fcf3bed4ced2c71`），完整保留 PR #47–#90 的 482 个提交。Phase 1A、1B、1C、Phase 2、3、4，以及 Phase 5 / 6 和后续播放、通知、悬浮窗、列表体验修复均已进入主线；旧 PR #47–#89 已关闭并备注随 #90 集成。封面长按显隐控制区的阈值为 300ms。PR #90 精确 HEAD 的构建验证见 [Actions Run #47546874803](https://github.com/WuLinLee/MusicMeta/actions/runs/47546874803)。v1.82 已合入并正式发布；随后 PR [#95](https://github.com/WuLinLee/MusicMeta/pull/95) 的播放器五键同排、歌词语言切换修正与进度时间轴压缩已合入 main，并于 [Actions Run #1328](https://github.com/WuLinLee/MusicMeta/actions/runs/47625720179) 完成正式构建和 v1.83 发布。  
> **当前 main 源码版本：1.86** · `versionCode = 84`
>
> **最新正式发布：** [v1.86 Release](https://github.com/WuLinLee/MusicMeta/releases/tag/v1.86) · 从当前 main 集成源码构建；不再使用 Phase 1A 独立备份分支
> 应用 ID：`com.wulinlee.musicmeta` · 最低 Android：10（API 29）· `compileSdk/targetSdk = 35`  
> Phase 0 原始行为基线（重构前）：[`911fedab8d`](https://github.com/WuLinLee/MusicMeta/commit/911fedab8d4e3e858179ce618c467c0e8176ea29)

- **最新正式 APK：** [MusicMeta-v1.86.apk](https://github.com/WuLinLee/MusicMeta/releases/download/v1.86/MusicMeta-v1.86.apk)（以 GitHub Release 附件为准）
- **上一正式版：** [MusicMeta-v1.85.apk](https://github.com/WuLinLee/MusicMeta/releases/download/v1.85/MusicMeta-v1.85.apk)（v1.85 源码清理与安装包精简维护版）
- **v1.72 APK SHA-256：** `3e589f7073845e12f51fef5a213cd7f50fc274a3028048b570b8364ff23f1f27`
- **v1.72 对应成功构建：** [GitHub Actions run 40865645405](https://github.com/WuLinLee/MusicMeta/actions/runs/40865645405)
- **签名提醒：** 仓库未配置持久 Release 签名 Secrets；已核实的 Preview 构建与 v1.86 正式构建都会使用临时密钥，v1.86 不能直接覆盖 v1.85。安装 v1.86 前先备份可导出数据，再卸载 v1.85；卸载可能清除应用私有数据。
- **所有正式版本：** [GitHub Releases](https://github.com/WuLinLee/MusicMeta/releases)
- **本版 Debug 包隔离说明：** `applicationIdSuffix = ".debug.phase1b"`，Debug 与正式版使用独立应用数据目录，不共享偏好设置或 WebView Cookie。
- **技术栈：** Kotlin、Jetpack Compose、Material 3、Coroutines、OkHttp、Coil、jaudiotagger。

### 当前实现边界

- **歌单：** 使用网易云公开只读接口读取歌单元数据、曲目 ID 和分批歌曲详情；不承诺私密歌单或必须登录授权的内容可用。
- **音源：** 用户明确选择 GD Studio 或 flac.music.hi.cn。GD Studio 当前配置网易云、酷我、JOOX、Bilibili；hi.cn 适配器当前只实现网易云和酷我。GD Studio 的 `.xyz/.org` 主机切换仍属于同一服务，不代表跨服务自动切换。hi.cn 对网易云使用 `platform=myhkw&type=wy` 搜索，并通过响应中的 `media_id/time/sign` 解析地址和歌词；内部平台仍归一为 `netease`（hi.cn 候选保留兼容别名 `wyy`）。当前新版 `myhkw` 上游只支持 MP3，选择 FLAC 会明确报错且不会自动降级；酷我旧接口仍支持 FLAC。
- **下载：** 先解析下载地址，再检查 HTTP 响应和音频内容，之后可选写入标签、封面和歌词，并保存到 MediaStore 或用户授权的 SAF 目录。
- **播放器（Phase 2 已合入 main）：** `MusicMetaPlaybackService` 独占一个 Media3 ExoPlayer 和 MediaSession，并持有当前在线歌单 / 候选队列、播放模式、随机历史和下一首解析；`PlayerConnection` 通过 MediaController 将唯一播放状态与时间轴提供给 MiniPlayer、NowPlayingSheet 和悬浮窗。在线 / 本地 URI 使用相应 Media3 DataSource，沿用同域 Cookie、User-Agent、Referer 安全策略；队列随机候选继续由 `PlaybackQueuePolicy` 决定，ExoPlayer 内建 Shuffle 不作为策略来源。Activity / Compose 被销毁后，歌曲结束、通知栏和悬浮窗仍由服务直接续播或切歌，不再把命令绕回界面。旧 `PreviewPlayer` / Android `MediaPlayer` 及 `MediaSessionCompat` 服务已从主线清理。Phase 2 的 PR #66–#70 已随 PR #90 合入 main；v1.80 正式 Release 已包含 Phase 2 主线集成。
- **自动化验收：** 当前 CI 执行 JVM 单元测试、Release 构建、APK 对齐、签名和包信息检查；CI 成功不等于第三方音源和 Android 真机交互已完成端到端验收。

### GD Studio 请求策略与无线诊断

- GD Studio 公开入口仍以官方文档公布的 `https://music-api.gdstudio.xyz/api.php` 为准，不切换到未公开或需要网页会话的接口。公开请求等待时间按实测慢响应调整为 35 秒。
- 公开入口对立即返回的 HTTP 502、503、521 最多等待短暂抖动后重试一次；HTTP 400、429 和请求超时不盲目重试。Otter 代理与旧签名站点仍只作为同一 GD Studio 服务内的备用路线，失败后不会静默切换到 hi.cn。
- 设置页的“查看最近诊断时间线”可查看最近 24 条安全操作记录、重试序号、缓存命中及 DNS、TCP、TLS、首包、响应体和总计耗时；GD Studio 公开请求与 hi.cn 的搜索、取地址和歌词请求都记录安全阶段耗时，超时或连接失败时也会收尾仍在等待的阶段。可复制错误摘要或清空内存记录。
- 直接搜索失败时会保留明确错误提示，不会把服务失败误显示为“没有找到匹配音源”。
- Debug 与 Preview 构建输出标签为 `MusicMetaDiag` 的 Logcat 记录，Release 不启用额外日志。时间线不保存 URL、搜索词、曲目 ID、请求头、Cookie、响应体、真实播放地址或签名参数。



### Phase 3 Provider 架构（已合入 main）

Phase 3 已建立 Provider 能力契约、GD Studio / hi.cn 内置适配器和签名声明式 JSON 校验边界；PR #71–#74 已随 PR #90 合入 main。远程音源规则默认关闭，当前未配置生产签名公钥或远程主机白名单。v1.80 正式 Release 已包含 Phase 2 / Phase 3 主线集成；本版继续保留这些架构更新。各阶段细节见 [Phase 3 收尾记录](docs/refactor/phase-3-closeout.md) 和 [真机回归清单](docs/refactor/phase-3-device-regression-checklist.md)。

### Phase 4 后台下载任务（已合入 main）

Phase 4 的 PR #75–#78 已随 PR #90 合入 main，包含持久化下载任务、WorkManager 串行队列、恢复 / 重试、MediaStore / SAF 暂存发布与崩溃恢复。PR #79 继续完善 Media3 通知、封面和悬浮窗控制，也已进入 main。v1.80 是主线集成基线；v1.81 纳入 PR #93 的列表、排序、弹窗与提示反馈改进；v1.82 精简应用内播放器和歌词排版；v1.83 将循环模式、上一首、播放 / 暂停、下一首、定位合并为同排图标；v1.84 加固 GD Studio 请求回退规则，修复 hi.cn 网易云 `myhkw` / `media_id` 协议，增加安全网络阶段诊断与明确搜索失败提示；v1.86 将在线下一首解析、乱序历史与播放模式收口到播放服务，修复后台自动续播、通知栏和悬浮窗切歌以及乱序退化为顺序。自动化测试通过不代表所有 Android 版本、SAF Provider 和厂商 ROM 场景均已完成现场验证。

| 步骤 | PR / 分支 | 代码验收 HEAD | Actions |
|---|---|---|---|
| 任务架构与契约 | [#75](https://github.com/WuLinLee/MusicMeta/pull/75) / `refactor/phase-4-download-architecture` | `2ddcafb0db96826044f3499af37634009ae32f98` | [Run #1044 Success](https://github.com/WuLinLee/MusicMeta/actions/runs/47305608798) |
| SQLite / WorkManager Worker | [#76](https://github.com/WuLinLee/MusicMeta/pull/76) / `refactor/phase-4-background-worker` | `3951149782ba4a424cabb398d24f862280aa2b24` | [Run #1047 Success](https://github.com/WuLinLee/MusicMeta/actions/runs/47317763843) |
| 单曲 / 批量队列接入 | [#77](https://github.com/WuLinLee/MusicMeta/pull/77) / `refactor/phase-4-download-ui` | `70b979e6f916b80c6fe54da33c024822541d4725` | [Run #1063 Success](https://github.com/WuLinLee/MusicMeta/actions/runs/47321123946) |
| 发布恢复 / 临时文件清理 | [#78](https://github.com/WuLinLee/MusicMeta/pull/78) / `refactor/phase-4-download-hardening` | `8ad481ec1614c81712920c172a3d0b756dace544` | [Run #1067 Success](https://github.com/WuLinLee/MusicMeta/actions/runs/47323176351) |

实现包括 SQLite 持久任务记录、taskId-only WorkRequest Data、WorkManager 串行批量链、同 Provider / 平台重新解析、状态恢复、取消与退避重试，以及 MediaStore / SAF 暂存回执和崩溃恢复。清理任务只处理应用私有 `incoming-audio` 根目录内超过 24 小时且无活动引用的普通文件，终态任务记录保留 30 天。

边界仍需明确：网站 WebView 任意直链没有稳定且非敏感的 resolver ID，继续使用旧前台流程；不把 URL、Cookie、Referer、User-Agent、签名或 Token 持久化。SAF Provider 不支持重命名时 fail closed，不创建第二份可见文件。

PR #78 的 Debug 构建工件：[MusicMeta-v1.72-debug（14,066,211 bytes）](https://github.com/WuLinLee/MusicMeta/actions/runs/47323176351/artifacts/15834672016)。同一 Run 的 Release 构建工件只是 CI 工件，不是正式发布。设备验收仍未完成，逐项清单见 [Phase 4 真机回归验收清单](docs/refactor/phase-4-device-regression-checklist.md)。

### 悬浮播放器历史演进（v1.42–v1.55）

v1.55 将系统悬浮歌词与应用内备用播放器的歌词栏黑色背景不透明度统一调整为 70%，保留半透明效果。v1.52 修复应用内备用播放器歌词栏垂直偏移：歌词卡片改为相对播放器组顶部定位，保持与封面顶部对齐；v1.47 在保留薄荷绿歌词颜色（#9FF0C9）的前提下，提高复杂背景上的可读性。默认歌词字号调整为 17.28sp，歌词栏高度调整为 70dp。v1.46 的无权限备用播放器拖动、歌单归属上一首 / 下一首导航，以及 v1.45 的五秒彻底关闭与画圈定位行为继续保留；v1.44 引入时间轴歌词与本地内嵌双语歌词保守解析；v1.43 将侧键与歌词卡片拆成独立窗口，修复展开 / 收起时的布局闪烁；v1.42 修复收起歌词后透明窗口遮挡后方触摸的问题。具体当前行为以本 README 的“悬浮迷你播放器”章节和当前源码为准。

### v1.62–v1.63 音源 API 历史记录（非当前版本说明）

- GD Studio 搜索、试听地址、封面和歌词请求统一采用维护中的客户端协议：先读取对应主机的服务端时间，再按当前 API 版本生成签名，并向 `music.gdstudio.xyz` 请求；该主机不可用或返回接口错误时再尝试 `music.gdstudio.org`。备用主机仍属于 GD Studio，不会悄悄切换到另一家 API。
- 搜索结果解析同时保留曲目 `id` 与音频解析用的 `url_id`；hi.cn 兼容多种公开返回结构及 `rid` 字段，并读取新版 `myhkw` 的 `media_id`、响应 `platform`、`time` 与 `sign`，减少服务端响应格式变化造成的空结果或无效下载 ID。
- hi.cn 网易云搜索请求 `platform=myhkw&type=wy`，酷我继续请求 `platform=kuwo`；解析后的内部平台仍为 `wyy` / `kuwo`。下载地址与歌词请求使用 `media_id`（旧酷我回退数字 ID）；缺少新版 `media_id` 时提示重新搜索，不发送数字 ID。新版 `myhkw` 返回“仅支持 MP3 音频”时明确提示无法提供 FLAC、不会自动降级；酷我 FLAC 继续可用。
- hi.cn 返回 `Song not found / invalid response` 时优先作为当前候选无效处理，不再一概误报为网页验证；可重新搜索一次并仅在曲名精确、歌手兼容且新签名/时间等元数据确实更新时重试。
- GD Studio 主机切换时保留两个主机各自的 API 错误链（包括 suppressed exceptions），因此备用主机网络故障不会吞掉首个主机明确返回的“source 不支持”信息；只有收到明确平台拒绝时才尝试其他已配置的稳定平台。
- 使用需要授权或验证的站点时，应用只提示用户手动在网页完成验证，不绕过网站的访问控制。

## 目录

- [功能](#功能)
- [使用说明](#使用说明)
- [悬浮迷你播放器](#悬浮迷你播放器)
- [技术架构与源码地图](#技术架构与源码地图)
- [重构路线与基线](docs/refactor/README.md)
- [Phase 3 Provider 插件化收尾](docs/refactor/phase-3-closeout.md)
- [Phase 3 Provider 真机回归清单](docs/refactor/phase-3-device-regression-checklist.md)
- [Phase 4 后台下载真机回归验收清单](docs/refactor/phase-4-device-regression-checklist.md)
- [Phase 2 真机回归验收清单](docs/refactor/phase-2-device-regression-checklist.md)
- [分支管理与分支清单](docs/BRANCHES.md)
- [数据源与使用边界](#数据源与使用边界)
- [开发环境与构建](#开发环境与构建)
- [测试与发布验收](#测试与发布验收)
- [版本与签名](#版本与签名)
- [当前限制](#当前限制)
- [许可与第三方服务](#许可与第三方服务)

## 功能

- **歌单导入：** 读取网易云公开歌单；可尝试通过用户 ID 定位“我喜欢的音乐”。私密、受限或要求登录授权的歌单不保证可访问。
- **连续列表、排序与筛选：** 歌单向下滚动时自动追加后续曲目；可按加入时间新到旧、旧到新或歌曲名 A–Z 排序。旧缓存缺少加入时间时可重新同步刷新；上游仍未提供时间的曲目会保留在日期排序结果末尾。本地曲库采用虚拟滚动列表。歌单和本地列表向下滚动后都会出现小型回到顶部按钮，不再提供每页数量或手动跳页控件。
- **直接搜歌与音源候选：** 可按歌名 / 歌手搜索候选音源。GD Studio 当前配置网易云、酷我、JOOX、Bilibili；flac.music.hi.cn 当前适配网易云、酷我。应用按用户选择的后端和平台工作，不应静默跨服务切换；GD Studio 的 `.xyz/.org` 镜像切换仍属于 GD Studio。hi.cn 网易云使用 `myhkw + type=wy` 新协议且当前仅提供 MP3，酷我仍可提供 FLAC，不会静默降级。候选可能存在同名翻唱、现场版、重制版或不同母带，下载前应核对曲名、歌手、专辑和版本。
- **快速查找并播放：** 每首歌曲“找音源”按钮旁边的纯图标按钮会搜索并尝试播放第一个匹配结果。
- **本地曲库：** 扫描常见音乐目录（包括 `Download/-07-MusicMeta` 和 `Music`），也可以选择有权访问的本地音乐文件夹；点击歌曲可开始试听。
- **歌曲信息与文件整理：** 在来源可提供的范围内补充封面、原文歌词、翻译、罗马音或逐字歌词；可写入音频标签并按设置另存 LRC 文件。
- **音频格式：** 支持选择 MP3 128 kbps、MP3 320 kbps 或 FLAC 来源。应用不把低规格音频转码或伪装成无损；实际质量取决于音源本身。
- **本地信息复制：** 长按本地歌曲可复制歌曲名和艺人名。
- **错误报告：** 页面上的错误报告入口可复制最近捕获的错误信息；生成的报告会隐藏 URL 及可能的敏感字段。
- **锁屏与通知栏媒体控制：** 系统媒体卡片正常显示歌曲标题与艺人，提供上一首 / 播放暂停 / 下一首和悬浮窗开关。开关直接修改全局悬浮窗设置，不影响当前播放状态；通知栏只保留系统媒体卡片。歌词继续在应用界面和悬浮歌词面板显示，不替代系统卡片标题。系统卡片的具体排版由 Android / 设备厂商决定。
- **站点验证：** 需要时可在应用内 WebView 手动完成来源站要求的验证；应用不绕过验证码、登录限制或其他访问控制。

## 使用说明

1. 从 [GitHub Releases](https://github.com/WuLinLee/MusicMeta/releases) 下载正式 APK。安装更新时如果 Android 提示签名不一致，请先核对本次 Release 的构建日志和签名证书，不要直接卸载以外的方式尝试绕过系统校验。
2. 进入“歌单”页，输入可访问的歌单链接 / ID；使用红心歌单功能时输入网易云用户 ID。需要直接搜歌时切换到“直接搜歌”入口。
3. 从候选结果中检查歌名、歌手、专辑与版本。确认候选后再下载，避免把同名曲目误认为同一录音。
4. 在“本地”页点击“扫描”读取设备允许访问的音乐文件。歌曲会在同一列表中连续显示；需要扫描其他目录时，通过应用提供的文件夹选择器授权。
5. 在设置中选择 API 服务（GD Studio 或 flac.music.hi.cn）、次级音乐源、音质、保存目录及悬浮歌词偏好。

首次使用跨应用悬浮播放器时，需要在 Android 系统设置中授予“显示在其他应用上层”权限。撤销权限后，跨应用浮层不可用。

## v1.42 本次修正
- **收起后允许滑动后方画面：** 收起动画结束后，将系统歌词悬浮窗缩为侧键所在的 28×64dp 小窗口，透明歌词区域不再遮住其他应用的触摸。
- **侧键继续可用：** 上下键仍可分别点击；展开时先放大窗口，收起时动画结束再缩小。左右方向保持镜像一致。

## v1.41 历史版本
- **收起后只有封面负责拖动：** 删除歌词区域透明拖动手势，封面仍可拖动；侧键照常点击。



## v1.40 历史版本
- **保留原本封面：** 恢复封面四角 18dp 圆角，不再为贴侧键而削平封面一侧。
- **简洁独立侧键：** 上下两个独立点击区域分别显示居中的箭头，不使用深绿色背景；每个区域 31dp 高，中间 2dp 分界。
- **歌词栏独立：** 保留完整圆角，与侧键触控区域间隔 4dp；布局左右镜像一致。
- **定位回归测试：** 覆盖组合宽度、窗口原点、窄屏和边缘约束。



## v1.39 历史版本
- **两个独立按键：** 上下键分别绘制成独立按钮，各自有背景和圆角，中间留 2dp 间隔，不再显示为一整条控制栏。
- **封面边缘对齐：** 按键组贴合封面一侧，上键顶边、下键底边分别与封面上下边缘齐平；歌词栏独立并保留间距。



## v1.38 本次修正
- **侧键与封面连体：** 封面靠近侧键一侧改为平边，侧键条用相同底色直接贴合封面，形成封面附属控制区。
- **歌词栏保持独立：** 歌词栏恢复四角圆角；侧键与歌词栏之间留 4dp 视觉间隔，避免把按键和歌词栏误做成一整块。
- **左右布局一致：** 歌词在封面左侧或右侧时，按键始终贴在封面与歌词之间；上箭头图形贴近封面上沿，下箭头图形贴近封面下沿。

## v1.37 本次修复

- **侧键与封面连体：** 控制区与封面之间不留缝，两个空心箭头分别占据上、下 32dp，顶边与封面顶边齐平、底边与封面底边齐平；歌词栏无额外空隙地贴在侧键另一侧。
- **默认字号：** 新安装默认 15.04sp；升级时仅将旧默认 17.28sp 迁移到 15.04sp，其他自定义字号保留。
- **本地定位与拖动：** 画圈定位按当前实际显示排序后的 URI 列表计算滚动位置；歌词栏收起后仍保留透明拖动热区。
- **权限回退一致：** 没有悬浮窗权限时的应用内播放器使用同样的侧键、歌词字号和进度条布局。
- **版本号：** 1.37，`versionCode = 41`。

## v1.36 历史改动

- **常驻侧键：** 改为更醒目的空心上／下箭头，28dp 触控区、1dp 间隔；侧键栏缩至 28dp，并将封面与侧栏的间距缩小到 2dp，保持左右位置一致。
- **歌词与进度条位置：** 歌词栏整体下移 4dp，进度条在歌词栏内再下移 2dp；侧键与歌词栏保持垂直对齐。
- **版本号：** 1.36，`versionCode = 40`。

## v1.35 历史改动

- **恢复歌词栏宽度：** 位置按封面、侧边切歌区和歌词栏的整体组合居中，歌词宽度尽可能利用屏幕可用空间；升级后只迁移仍处于旧版默认居中的位置，明显手动摆放的位置保留。
- **调整侧边切歌键：** 使用无圆圈、无底色的上下三角。侧边控制区固定在封面与歌词栏之间，歌词栏在左右两侧时分别把控制区放在靠封面的一边。
- **版本号：** 1.35，`versionCode = 39`。

## v1.34 历史改动

- 保留常驻侧边切歌控制、可拖动进度条、翻译行同步和本地排序图标等改进。此次修复针对侧栏位置、圆形按钮样式以及侧栏挤占歌词栏宽度的问题。

## v1.33 本次改动

- **歌词同步：** 原文与译文分别解析自身时间戳；无时间戳译文只有在行数严格匹配原文时才复用原文时间轴，无法对应时提示缺少同步信息。保留包括作曲、编曲在内的歌词原文。
- **本地排序按钮：** 在“扫描”右侧新增标准 Material 3 按钮，按“新→旧”→“旧→新”→“A–Z”循环；默认新到旧，排序偏好会保留。
- **文件时间：** MediaStore 与选定目录扫描均记录文件修改时间，升级后可在具备权限时刷新旧曲库缓存。
- **版本号：** 1.33，`versionCode = 37`。

## v1.32 本次改动

- **恢复系统卡片标题：** Android 下拉通知栏和锁屏媒体卡片恢复显示正常歌曲标题与艺人；MediaSessionCompat 的 TITLE / ARTIST / DISPLAY_TITLE / DISPLAY_SUBTITLE 均不再使用歌词字段。
- **清理无用歌词桥接：** 移除系统媒体服务接收和保存当前歌词的 extra / 状态，并移除对应测试；歌词变化不再重复刷新系统媒体卡片。
- **悬浮窗保持不变：** 不修改悬浮播放器、歌词面板布局和交互；系统媒体卡片的播放控制、封面、全局悬浮窗开关保持原样。
- **版本号：** 1.32，`versionCode = 36`。

## v1.31 本次改动

- **回退范围：** 悬浮窗封面、歌词栏布局、展开 / 收起及左右侧位置计算恢复到 v1.29 的已发布源码。
- **保留范围：** 下拉栏 / 锁屏媒体卡片继续使用 v1.30 的 `MediaPlaybackService`，包含当前歌词元数据、全局悬浮窗开关和同一播放器控制。
- **兼容桥接：** 保留 v1.29 悬浮窗会话级关闭语义，同时独立处理系统媒体卡片的全局开关；没有回滚 MediaSession / MediaStyle 文件。
- **版本号：** 1.31，`versionCode = 35`。

## v1.30 本次改进

- **展开悬浮窗整体对齐：** 歌词面板宽度比例提升到 1.35，并设为 88dp 高；它的上沿与 64dp 封面顶部对齐，下沿与封面下方三合一播放模式 / 时间 / 播放暂停控制行的底部齐平。首次显示时按整个组合宽度计算位置，窄屏尽量占满可用宽度；旧版保存位置若只是默认居中，会迁移到新布局位置，手动拖到其他位置的坐标仍会保留。歌词与进度条间隔 4dp，进度条触控高度由 8dp 提高到 16dp。
- **悬浮歌词不再省略：** 歌词行使用 Compose `basicMarquee` 平滑慢速横向滚动，长句会慢慢滑过而不是用省略号截断；展开栏采用约 72% 不透明度的深色半透明底、细亮边框与较亮的半透明歌词内层，保留背景层次但维持文字对比度。
- **媒体按钮变成全局开关：** 使用 Lucide `toggle-left` / `toggle-right` 开源图标，并将图形缩小到标准 24dp 图标画布约一半；点击会直接切换 `floating_overlay_enabled` 全局设置，播放继续不受影响。系统媒体卡片按钮状态跟随设置更新。
- **系统歌词元数据：** 持续向 `MediaSession` 提供完整当前歌词作为标题；系统 UI 的滚动 / 截断由 Android 和 OEM 决定，不使用高频伪滚动来制造闪烁。
- **代码逻辑检查：** 删除 v1.29 临时的会话级隐藏状态，避免它与全局设置出现两套真值；新增长歌词元数据与开关标签回归测试。
- **文档与版本：** 更新 README、第三方图标声明及正式 Release 记录；版本号 `1.30` / `versionCode = 34`。

## v1.29 本次改进

- **唯一系统媒体通知：** 移除悬浮窗服务重复的“正在播放试听 / 悬浮播放器已开启”常驻通知；通知栏与锁屏只保留系统媒体播放卡片。
- **媒体标题显示歌词：** 系统媒体卡片优先使用当前活动歌词作为显示标题，遵循全局“优先显示翻译歌词”设置；没有可用歌词时回退到歌曲名，并在描述字段保留曲名与艺人信息。
- **关闭悬浮窗而不停止播放：** 将媒体卡片原来的静音操作替换为“关闭悬浮窗”，只关闭悬浮窗口，不暂停或销毁当前试听；本次会话内不会因进度同步或播放状态变化自动重新弹出。通过设置关闭再开启悬浮窗可恢复显示。
- **代码清理：** 移除未再使用的静音状态与命令、媒体服务闲置的控制辅助函数和悬浮服务重复通知构建逻辑；新增媒体标题回归测试。
- **文档校准：** 更正 README 中的旧版本号、媒体架构说明、发布检查版本和当前限制，更新 Release 保留策略。
- **版本号：** 1.29，`versionCode = 33`。

## v1.28 本次改进

- **系统媒体卡片：** 新增 MediaSessionCompat 与 MediaStyle 前台媒体服务，锁屏及下拉通知栏显示封面、曲名、艺人、当前歌词和系统播放控制；支持兼容的蓝牙耳机 / 车机上一首、下一首、播放和暂停按钮。系统根据 Android 版本与设备厂商排版，不自定义系统锁屏 UI。
- **共同控制状态：** 通知栏、锁屏和悬浮窗控制同一播放器与队列；静音只放在系统媒体通知中，不新增悬浮窗按钮。
- **GD Studio 临时故障回退：** 网易云搜索遇到 HTTP 5xx 时自动尝试 flac.music.hi.cn；若某个候选地址失效，尝试当前结果队列中的下一个候选。

## v1.27 本次修复

- **悬浮封面不再跟歌词栏一起重排：** 封面与歌词栏使用各自的 WindowManager 窗口；展开 / 收起仅动画歌词窗口，不再调整封面窗口的 X 坐标或尺寸。歌词窗口关闭时移除，不会留一个透明的宽窗口挡住其他应用。
- **歌词双行布局：** 减少歌词区域的垂直内边距与进度条高度，让默认字号及更小字号有足够高度显示两行；只有实际空间不足时才出现省略。
- **本地原文 / 译文切换：** 读取多个内嵌 LYRICS 字段；当原文和译文被合并在同一份 LRC 中、时间戳重复时拆分为两份，歌词栏点击可切换。
- **统一歌词显示偏好：** “优先显示翻译歌词”设置应用于本地曲目与在线音源；存在译文时按偏好选择，仍支持点击歌词手动切换。
- **版本号：** 1.27，`versionCode = 31`。

## v1.24 本次改进

- **GD Studio 错误诊断：** HTTP 400 等响应会显示服务端简短原因并隐藏网址；可选平台暂按官方文档当前标注的稳定源显示为网易云、JOOX 和 Bilibili。第三方可用源会动态变化。
- **下载地址失效提示：** 对 flac.music.hi.cn 的 Song not found or invalid response 提示重新搜索、改选候选或切换 API 服务 / 平台。
- **悬浮歌词方向：** 封面位于屏幕左侧时，歌词栏向右展开；封面位于右侧时，歌词栏向左展开。
- **服务偏好校验：** 切换 API 服务时只保留该服务支持的平台选择。
- **版本号：** 1.24，`versionCode = 28`。


## v1.23 历史记录（当时的实现）

- **修正请求量放大：** 搜索候选列表不再为每一行自动请求封面地址；缺失封面的候选先显示应用默认封面，开始试听时再解析当前歌曲封面。
- **优化 GD Studio 请求预算体验：** 本地保护预算调整为每安装实例最多 50 次 / 5 分钟，不再额外预留 5 次；达到预算时显示可恢复提示，不作为异常报告上传。
- **减少歌词补全请求：** 网易云已返回原文歌词但没有翻译时，不再为了补一个可能不存在的译文额外请求 GD Studio；只有原文缺失时才尝试 GD Studio 歌词补全。
- **区分服务职责：** 将旧的“默认音源”常量改名为 flac.music.hi.cn 站点地址，GD Studio 请求不再读取或附带该站 Cookie；下载地址解析函数与界面提示不再把 GD Studio 描述成无条件“兜底”。
- **切歌失败保护：** 上一首 / 下一首因 GD Studio 冷却而无法搜索时，保留当前正在播放的音频，并显示预计可重试时间及可切换服务的提示。
- **版本号：** 1.23，versionCode 27。

请求额度是服务端限制，不是播放次数限制；一首歌曲仍可能涉及搜索、播放链接、歌词和封面等独立接口。请求缓存会减少重复访问，但客户端无法知道同一公网 IP 上其他设备已使用的额度。

第三方 API 使用提示：GD Studio 文档要求注明“GD音乐台 (music.gdstudio.xyz)”出处，并遵守其 CC BY-NC 4.0 / 非商业使用限制。

## v1.22 历史记录（当时的实现）

- **两级音源配置：** 先选择 API 服务入口（GD Studio / flac.music.hi.cn），再选择音乐平台；默认 GD Studio + 网易云（netease）。两种服务分别记住平台选择。
- **GD Studio 请求控制：** 同一 GET URL 使用带过期时间的响应缓存；把最近 5 分钟的请求时间写入应用私有设置，限流预算在进程重启后仍保留（每个安装实例最多 45 次 / 5 分钟），并避免 HTTP 429 自动重试。共享公网 IP 上的其他设备仍会消耗服务端额度。
- **API 选择透明：** 所选服务决定主要搜索和下载地址解析入口；失败时提示用户切换，不再静默触发额外备用搜索。
- **歌单接口可靠性：** 移除未在已提供 GD Studio 文档中列出的歌单 API 调用；歌单仍使用网易云公开只读接口，失败不会清空已有快照。
- **分页缓存优化：** 使用每 100 首为底层缓存批次，25 / 50 / 100 首页面复用同一批数据。缓存格式升级后分页缓存会重新建立，不影响歌单快照、本地曲库或已下载歌曲。
- **服务条款提示：** GD Studio 要求注明“GD音乐台 (music.gdstudio.xyz)”出处，并遵守 CC BY-NC 4.0 / 非商业使用限制。服务端开放平台可能动态变化。

自动化验收与真实设备验收是两件事：CI 成功不会自动证明所有来源都开放、每首音源匹配正确或所有设备上的播放交互正常。

## 悬浮迷你播放器

### 当前行为（main 源码版本 v1.86）

封面、上下侧键和歌词卡片仍分开管理；系统悬浮窗的窗口位置更新会保留歌词面板的真实高度，不再把它意外压回 64dp。默认歌词面板恢复紧凑的 70dp 高度，正文可用高度约 48dp，正常字号下长句自动折为最多两行，底部 18dp 进度区域独立保留。用户主动增大歌词字号时，面板才按两行所需高度自适应增长。无悬浮窗权限的应用内备用播放器使用相同高度规则，歌词面板顶部与封面顶部对齐，播放模式 / 时间 / 播放按钮跟随封面移动，不再叠到进度线上。原有 1.587 宽度比例、4dp 侧键间距、半透明暗底、薄荷绿文字和轻微阴影保持不变。

### 手势

| 操作 | 行为 |
|---|---|
| 单击封面 | 播放 / 暂停当前歌曲 |
| 双击封面 | 展开 / 收起歌词栏 |
| 长按封面或歌词正文满 5 秒 | 彻底关闭音笺、停止播放并移除最近任务 |
| 拖动封面或歌词卡片 | 移动悬浮播放器 |
| 拖动时画圈 | 打开音笺并定位当前播放曲目 |
| 点击歌词正文 | 在已加载的原文 / 译文间切换 |
| 点击或拖动进度条 | 跳转到对应播放位置 |
| 点击上下侧键 | 尝试切换上一首 / 下一首 |
| 点击播放模式图标 | 在顺序、乱序和单曲循环模式间切换 |

画圈识别要求足够的移动距离和约三整圈的累计旋转；设备触控采样可能影响识别。画圈会打开音笺并尝试滚动定位到当前歌曲，不关闭播放器。没有悬浮窗权限时，应用内备用播放器使用相同的画圈定位动作。连续按住封面或歌词正文满 5 秒会关闭音笺自身的播放器、媒体服务和通知，并从最近任务移除音笺；Android 最终回收进程的时机由系统管理。

### 歌词和本地标签

- 若歌词有有效的 LRC 时间戳，悬浮歌词按时间轴显示当前句；明确标注的作曲、编曲、翻译者等署名资料（不论是否带时间戳）不会抢占当前歌词。原始标签不被改写；无法识别为资料的内容仍原样保留。
- 点击歌词可切换已加载的原文和译文。对于音频标签中同时间戳交错保存的两种语言，只有解析器能够可靠配对时才拆开。
- 如果本地歌词格式无法可靠识别原文与译文，应用保留原始歌词文本而不擅自丢弃内容；没有可用时间轴的译文无法同步时，回退显示其第一行。
- 收起歌词栏后，歌词卡片窗口会被移除；封面仍可拖动，上下侧键仍可点击，卡片原本覆盖的透明区域会让出给后方应用。

播放进度由 `MusicMetaPlaybackService` 中唯一的 ExoPlayer / MediaSession 时间轴提供，`PlayerConnection` 将同一快照交给应用内播放器和悬浮窗；悬浮服务不另行递增进度，也不持有第二个播放器。悬浮窗的播放、模式、上一首和下一首按钮直接控制进程级 `PlayerConnection` 与播放服务，不依赖 Activity 存活；歌词、展开和翻译等展示偏好仍可由界面增量更新。**CI 成功不代表已经完成真实设备端到端验收**，尤其应在设备上核验展开歌词栏双向拖动、透明背景和进度轨道、上一首/下一首是否保持原歌单、长按 5 秒彻底关闭以及画圈定位。


## 技术架构与源码地图

项目当前为单 Android 应用模块。主要业务状态仍集中在 `MainActivity.kt`，修改时应优先做可验证的小步重构。

| 文件 | 主要职责 |
|---|---|
| `MainActivity.kt` | Activity 生命周期、ViewModel 创建与根导航入口；处理悬浮窗定位 Intent 和系统控制广播 |
| `MainScreenDestination.kt` | 歌单 / 本地 / 设置主界面的状态与操作、连续列表加载、筛选，以及播放器和下载界面连接 |
| `MainScreenChrome.kt` | 顶部栏与歌单 / 本地 / 设置三个主导航入口 |
| `PublicPlaylistProvider.kt` | 网易云公开歌单、红心歌单 ID 查询与曲目分批读取 |
| `PlaylistRepository.kt` | 歌单数据源抽象与统一请求超时；UI 不直接依赖具体 HTTP Provider |
| `FlacMusicProvider.kt` | 用户选定音源服务内的候选搜索、下载地址解析、来源封面和歌词；不应擅自切换用户选择的服务 |
| `DownloadUrlRepository.kt` | 当前所选音源候选的下载地址解析边界；同平台重试和 GD Studio 标记继续由 Provider 决定 |
| `MusicSearchRepository.kt` | 候选搜索的 DataSource 契约与统一 28 秒请求超时；只代理搜索，不接管歌词 / 封面 / 下载解析 |
| `PlaylistViewModel.kt` | 歌单与红心歌单状态、同步、100 首数据批次、全歌单筛选、防抖和缓存持久化事件 |
| `LocalMusicViewModel.kt` | 本地曲库快照、扫描状态和扫描结果事件；系统权限与 SAF 目录选择仍由 Activity 处理 |
| `MusicSearchViewModel.kt` | 候选列表、搜索 loading、请求取消和过期结果隔离 |
| `DownloadViewModel.kt` | 下载状态、音源 URL 解析、HTTP(S) URL 校验和下载结果一次性事件 |
| `DownloadCoordinator.kt` | 下载阶段编排；组合现有下载、元数据、标签、歌词、文件夹解析与媒体发布组件，Android Context / IO / MediaStore / SAF 操作由同文件内的 `AndroidDownloadWorkflowDataSource` 适配 |
| `GdStudioApiClient.kt` | GD Studio 服务端时间、签名版本、请求签名、主机切换和错误处理 |
| `MusicSourceConfig.kt` | 音源服务 / 平台配置、请求缓存和歌单 100 首批次缓存键 |
| `MetadataProvider.kt` | 歌词、封面补全与第三方响应解析 |
| `PlaybackCoverRepository.kt` | 试听 / 列表封面 URL 的所选音源优先、通用元数据回退；不接管图片下载或显示缓存 |
| `DownloadMetadataRepository.kt` | 下载时组合通用元数据与当前选中音源歌词；保留原文优先级、翻译回退与错误上报 |
| `PlaybackLyricsRepository.kt` | 流媒体试听歌词的网易云优先、选中音源补缺与 LRCLIB 最后回退；本地内嵌歌词读取仍留在本地路径 |
| `AudioPipeline.kt` | 执行 HTTP 下载、手动重定向和音频发布前编排；复用独立的 URL、重定向、响应预检、文件写入、MIME 和请求 Header 策略 |
| `AudioTagWriter.kt` | 使用 jaudiotagger 写入标题、歌手、专辑、歌词和封面等内嵌标签 |
| `AudioFileNamer.kt` | 集中处理音频文件重命名及文件名 / 发布子目录组件清理；不负责网络下载或媒体发布 |
| `AudioFileSignature.kt` | 对已读取的音频文件头字节做格式签名校验；不访问文件系统或网络 |
| `AudioFormatResolver.kt` | 纯 Kotlin 音频 MIME 到扩展名映射、平台 MIME 回退和可用扩展名优先级选择 |
| `AudioDownloadRequestHeaderPolicy.kt` | 纯 Kotlin 计算请求 Cookie / Referer 头，限制 Cookie 仅发往原始 HTTPS host，并保留跨主机 Referer 降级 |
| `AudioDownloadRedirectTargetPolicy.kt` | 纯 Kotlin 判断下载 / 重定向目标是否为带 host 的 HTTP 或 HTTPS 地址；不解析 URI 或执行网络请求 |
| `AudioDownloadRedirectPolicy.kt` | 纯 Kotlin 判断 HTTP 重定向状态码并限制最多跟随 5 次；不解析 Location 或执行网络请求 |
| `AudioDownloadResponsePolicy.kt` | 纯 Kotlin 校验下载响应状态、响应体、长度上限与 HTML / JSON 类型，并规范化 Content-Type；不执行网络或文件 IO |
| `AudioDownloadFileWriter.kt` | 将下载输入流写入临时文件，执行传输大小限制、空文件与签名校验，并在失败时清理临时文件 |
| `MediaPublisher.kt` | 将音频与 LRC 文件发布到 MediaStore 或用户选择的 SAF 目录；负责同名处理与子目录创建 |
| `DownloadedAudioPreparer.kt` | 下载完成后的扩展名 / 所选音质核验与文件命名；不负责下载、标签、发布或清理 |
| `DownloadFolderResolver.kt` | 根据用户规则、歌单和歌曲信息计算可选子文件夹名；不创建目录或执行媒体发布 |
| `DownloadLyricsComposer.kt` | 下载时 YRC / LRC 规范化、翻译筛选合并和罗马音拼接；纯内容组装，不执行文件 IO |
| `LocalMusicRepository.kt` | 本地音乐扫描与快照保存的编排边界；Android DataSource 复用现有 Scanner / Persistence |
| `LocalMusicScanner.kt` | MediaStore / SAF 本地音乐扫描与元数据读取 |
| `MusicMetaPersistence.kt` | 歌单快照、曲目批次缓存、本地曲库快照和临时缓存管理 |
| `PlaybackQueuePolicy.kt` | 最近播放历史、随机播放候选与歌单曲目位置定位 |
| `PlaybackRequestHeaderPolicy.kt` | Media3 在线试听的请求头、同域 Cookie 过滤与单次重试常量 |
| `PlayerConnection.kt` | 唯一 MediaController 连接、重连、播放快照与应用侧控制 |
| `PlaybackNavigationCoordinator.kt` | 服务侧在线顺序 / 乱序历史、单曲模式边界、歌单分批定位、同源搜索匹配与试听地址解析；上下文和直链只保存在内存 |
| `MusicMetaPlaybackService.kt` / `Media3PlaybackDataSource.kt` / `Media3PlaybackQueue.kt` | 唯一 ExoPlayer / MediaSession、HTTP 与 SAF 数据源、本地队列与在线导航的 PlaybackQueuePolicy 服务端适配 |
| `LyricsTimeline.kt` / `LrcMerger.kt` / `EmbeddedLyricsParser.kt` | 时间轴歌词、YRC / LRC 规范化、原文 / 译文合并和内嵌歌词保守拆分 |
| `FloatingMiniPlayerService.kt` | 三个独立 ComposeView 悬浮窗口、拖动 / 画圈 / 长按手势、窗口布局，以及进程级播放快照和直接控制 |
| `MusicModels.kt` / `LocalMusicSort.kt` / `PlaylistTrackSort.kt` / `MusicSourceSearchCache.kt` | 数据模型、本地文件修改时间排序、歌单加入时间 / 标题排序和短期搜索缓存 |
| `StatusFeedbackPolicy.kt` | 统一用户提示策略：可操作错误 1 秒、简短确认 0.5 秒、普通进度静默 |
| `app/src/test/java/com/wulinlee/musicmeta/` | JVM 单元测试：音源协议 / 配置、歌词、队列、本地排序和悬浮窗布局 |
| `app/src/main/AndroidManifest.xml` | 应用组件、权限和 Android 网络安全策略 |
| `app/build.gradle.kts` | SDK、依赖、版本号及 Kotlin / Java 编译设置 |
| `.github/workflows/android.yml` | CI 测试、Release APK 构建 / 签名、上传和正式发布 |

### 主要数据流

**歌单：** 输入歌单链接 / ID → Provider 读取歌单和曲目 ID → 按 100 首内部批次读取并更新缓存 → LazyColumn 显示已载入曲目 → 滚动接近底部时顺序追加下一批；全歌单筛选会依次读取剩余批次。

**下载：** 页面把网站地址或所选音源候选请求交给 `DownloadViewModel`；候选先按当前选定服务解析下载 URL，再由 `DownloadCoordinator` 调用既有下载、元数据、歌词、标签、文件夹和媒体发布组件。流程仍为 URL 解析 → HTTP 响应与音频内容校验 → 临时文件下载 → 可选写标签 / 封面 / LRC → 发布到 MediaStore 或用户授权目录。网络或文件操作失败 / 取消时按原规则清理临时文件。

**播放器（Phase 2 重构分支）：** 用户首次点播仍由原 Provider / Repository 路径解析试听 URL；解析成功后将 URI、逐请求 headers、非敏感曲目元数据以及内存中的歌单 / 候选导航上下文提交给 `MusicMetaPlaybackService`。服务独占一个 ExoPlayer / MediaSession，并独立解析后续顺序 / 乱序曲目；解析失败时保留当前曲目，不跨 Provider 或平台切换。`PlayerConnection` 通过 MediaController 向 UI 和悬浮窗提供同一播放快照与时间轴。通知 / 锁屏 / 蓝牙 / 应用 / 悬浮窗按钮都控制同一 Session；随机候选继续遵循 `PlaybackQueuePolicy`，手动 queued-next 优先级保留。悬浮窗仍是独立三窗口 UI，不拥有 Player 或独立播放时钟。

### 当前依赖

- Android Gradle Plugin 8.7.3、Kotlin 2.0.21、JDK 17、Gradle 8.9。
- Jetpack Compose、Material 3、AndroidX Activity / Core / Lifecycle / DocumentFile，以及 Media3 1.9.4（common / exoplayer / session / datasource-okhttp）。
- Kotlin Coroutines、OkHttp 4.12.0、Coil 2.7.0、jaudiotagger 3.0.1。
- JUnit 4 与 Kotlin Coroutines Test；JVM 测试覆盖 Repository 参数转发、ViewModel 状态 / 取消 / 事件、下载策略、音源配置与签名、歌词、悬浮窗布局、本地排序和播放队列。当前没有覆盖真实 `MediaPlayer` 输出、SAF / MediaStore 端到端下载的 Android instrumentation / 真机测试。

项目目前没有集成 Room 或 DI 框架。当前 main 使用 Media3 1.9.4 的 MediaSessionService / ExoPlayer / MediaController；服务是唯一 Player、播放时间轴与在线导航上下文所有者，应用 UI 和三窗口悬浮层只消费 Controller 快照并发送控制指令。旧 MediaPlayer / MediaSessionCompat 文件及依赖已移除。Phase 2 已随 PR #90 合入 main，并包含在 v1.80 及之后的主线正式版中；当前正式版为 v1.86，历史 v1.73 备份 Release 不再代表当前主线源码。

## 数据源与使用边界

项目从第三方服务获取可访问的歌单、候选音源、歌词和封面。歌单元数据与曲目详情由网易云公开只读接口提供；音源服务由用户在 GD Studio API 与 flac.music.hi.cn 之间明确选择。当前 GD Studio 配置网易云、酷我、JOOX、Bilibili；hi.cn 适配器只实现网易云与酷我。hi.cn 网易云使用 `myhkw + type=wy` 新协议与 `media_id`，当前仅支持 MP3；酷我旧协议仍支持 FLAC，失败时不自动降级或切换音源。GD Studio 的主机故障切换（music.gdstudio.xyz / music.gdstudio.org）仍属于 GD Studio 服务内部；候选失效时的有限重搜也只在当前选定服务内进行，不应静默跨服务切换。GD Studio 搜索、试听地址、封面和歌词请求使用各自的缓存；服务端仍可能限流并返回 HTTP 429 / 403。LRCLIB 和 iTunes Search 用于部分歌词 / 封面补全。接口、域名和访问策略可能改变，实际使用以当前 Provider 实现和服务条款为准。

- 不承诺私密歌单、受限资源或需要登录授权的内容可用。
- 不保证第三方音源长期可访问，也不保证每首歌曲都能找到完全匹配的录音版本。
- 不把站点 Cookie 发送给无关域名；不绕过验证码、登录限制或其他访问控制。
- 不生成不存在的封面、歌词或翻译。缺少译文时只展示可用原文或提示无歌词。
- 请遵守相关服务条款、版权法规及所在地法律。下载和使用的权利由用户自行确认。

## 分支管理

- **`main` 是当前源码唯一基准。** 新工作分支必须从最新 `main` 创建；不要因为某个旧分支名称带有版本号或仍然存在，就把它当成当前实现。
- **按用途命名：** 新功能用 `feat/`，缺陷修复用 `fix/`，职责拆分用 `refactor/`，文档用 `docs/`，发布准备用 `release/`，短期实验用 `preview/`。历史上的 `work/`、`ui-v*` 命名不再作为新分支规范。
- **以 PR 状态识别生命周期。** PR 已合并的分支是历史记录，不是待合并工作；开放 PR 才是当前待审工作；没有 PR 的分叉分支必须先审查独有提交，不能整体合入。
- **Squash merge 特别注意：** 合并后分支提交不一定是 `main` 的祖先，因此不能只看 ahead / behind 判断是否已合并，应同时核对 PR 的 merged 状态、合并提交和文件差异。

完整的分支快照、PR 对应关系、重复分支、旧实验分支及建议清理顺序见 [分支管理与分支清单](docs/BRANCHES.md)。

## 开发环境与构建

### 环境要求

- JDK 17
- Android SDK Platform 35
- Android SDK Build Tools 35.0.0
- Gradle 8.9（与当前 CI 一致）

在仓库根目录执行：

```bash
gradle --no-daemon :app:testDebugUnitTest :app:assembleRelease
```

Release 未签名 APK 的默认输出路径：

```text
app/build/outputs/apk/release/app-release-unsigned.apk
```

CI 会另外执行 APK 对齐、签名、签名证书验证和包名检查。构建成功只证明对应自动化步骤成功，并不等于网络音源、真实下载、标签写入和所有设备上的播放器交互均已完成端到端验收。

## 测试与发布验收

每次修改至少确认以下事项：

1. 单元测试和 Release 构建：`gradle --no-daemon :app:testDebugUnitTest :app:assembleRelease`。
2. GitHub Actions 对应提交的 `testDebugUnitTest`、`assembleRelease`、APK 签名、包信息检查和发布步骤结论。
3. APK 资产名称、大小、SHA-256、Release 的 tag 指向和 commit SHA。
4. 如改动播放器，在真实设备上测试封面 / 歌词栏拖动、画圈定位、单击 / 双击 / 长按、歌词切换、播放进度、歌曲结束、上一首 / 下一首、展开 / 收起、前后台切换及权限撤销。
5. 如改动下载，验证无效音频响应、HTML 验证页、HTTP 错误、重定向、大小限制和失败清理。

真实设备验收需要设备或用户提供的测试反馈；不能只根据 CI 通过就声称悬浮窗不再闪动。

## 版本与签名

- 当前 main 源码版本名：`1.86`
- 当前 main 源码版本号：`versionCode = 84`
- 当前 main 源码及正式 Release：`v1.86`，发行资产以对应 GitHub Release 为准。版本元数据以 `app/build.gradle.kts` 为准。
- Gradle 版本元数据位于 `app/build.gradle.kts`；用户可见变更记录位于 `RELEASE_NOTES.md`。

GitHub Actions 工作流会设置 JDK 17 和 Gradle 8.9，检查资源后运行 JVM 单元测试、构建 Release、对 APK 执行 zipalign / 签名 / 校验，再上传 APK 并创建 Release。常规 `main` push 会创建预览发布；提交信息以 `release:` 开头时走正式发布逻辑。已有同名 Release 默认不会覆盖，只有明确的 `release: refresh v...` 提交才允许刷新现有版本。

正式发布前应检查：
- `main` 的 `versionName/versionCode` 与准备发布的 tag / APK 文件名一致；tag 指向本次已验证的提交；
- 对应 Actions run 为 `completed / success`；
- Release 不是草稿或预发布；
- 对应版本 APK 资产已上传，SHA-256、签名证书和 package metadata 检查通过。

### APK 签名注意事项

工作流使用以下 GitHub Actions Secrets 配置长期签名密钥：

- `MUSICMETA_KEYSTORE_BASE64`
- `MUSICMETA_KEYSTORE_PASSWORD`
- `MUSICMETA_KEY_ALIAS`
- `MUSICMETA_KEY_PASSWORD`

如果四项密钥未完整配置，工作流会发出警告并生成临时签名密钥。临时密钥不会在运行间持久保存，因此这种 APK 可能无法覆盖安装在使用其他签名证书的旧版应用之上。**请以该次 Actions 日志中的签名分支和证书指纹为准**；不要假定所有 Release 都使用同一把证书，也不要把 keystore 或密码提交到仓库。

## 当前限制

- 主线已包含 Media3 ExoPlayer / MediaSessionService / MediaController 播放架构、Phase 3 Provider、Phase 4 下载任务，以及后续播放器 / 悬浮窗 / 列表体验修复。真实设备回归仍需按设备和场景分别验证，包括长时间熄屏播放、蓝牙 / 锁屏、FLAC 解码、SAF、进程重建与悬浮窗手势；CI 通过不代表这些全部完成。
- 自动化测试仍不能替代真实设备验收；第三方网络接口变化、音源匹配、真实下载与设备厂商差异需要额外验证。
- 悬浮窗需要系统权限；系统回收进程或用户撤销权限后，不保证跨应用显示和播放持续。
- 歌单、本地曲库、音源搜索和下载继续由既有 Repository / ViewModel / Coordinator 负责。当前 main 中，Activity / Compose 不持有 Player；Service 持有播放队列、在线导航上下文、播放状态和时间轴，UI 只通过 Controller 提交首次上下文并展示快照。直链、请求头和 Provider 签名参数不写入持久存储、公开 MediaMetadata、日志或错误报告。下载与 SAF 目录授权仍保持既有业务边界。

## 许可与第三方服务

- 本项目根目录采用 MIT License，见 [LICENSE](LICENSE)。
- 第三方库与服务请遵循各自的许可和服务条款；服务可用性不由本项目控制。
- 项目与网易云音乐、GD Studio、LRCLIB、Apple 或其他音源服务均无官方关联。
- 第三方依赖和声明见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。


### GD Studio API attribution and usage

When the selected service is GD Studio, MusicMeta uses its published search, URL, album-art and lyric endpoints where available. The documentation asks clients to credit **GD音乐台 (music.gdstudio.xyz)** and states CC BY-NC 4.0 / non-commercial study-use restrictions. These API terms do not automatically grant permission to download or redistribute every recording; users remain responsible for permissions and applicable law. The provider's currently supported source list may change.
