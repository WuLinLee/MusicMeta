# Phase 1B 收尾状态与真机验收清单

> 记录基线：PR #58 当前 head `f517d9ad38555fbea84c970afcafc7ae8353f3fe`；它包含 main Navigation destination 拆分提交及 Activity 职责说明。  
> 本文是收尾记录与验收清单，不代表真机测试已经完成，也不授权合并 PR。

## 1. Phase 1B 结构性工作

- [x] PR #48：Material 3 主题基础。
- [x] PR #49：Navigation Compose 单路由骨架。
- [x] PR #50：本地曲库内容 UI 边界。
- [x] PR #51：歌单摘要卡片边界。
- [x] PR #52：歌单曲目行边界。
- [x] PR #53：歌单 LazyList 内容边界。
- [x] PR #54：内联音源候选面板与空歌单卡片。
- [x] PR #55：顶部介绍区与四模式输入区。
- [x] PR #56：Scaffold 顶栏、分页底栏与四个弹窗。
- [x] PR #57：状态所有权、配置变化、进程死亡和 Back 行为审计。
- [x] PR #58：将当前唯一真实 Navigation Compose `main` destination 显式抽到 `MainScreenDestination.kt`。

当前没有其它真实 Navigation destination。公开歌单 / 红心 / 直接搜歌 / 本地是同一个 destination 内的模式；设置 / 帮助 / 缓存确认 / 下载站 WebView 是弹窗，不把它们人为变成导航页面。

## 2. 自动化验证状态

| PR | 应用代码 / 最终文档基线 | 已核实的 GitHub Actions 结果 |
|---|---|---|
| #53 | 应用代码 `f37bac3`；后续只增加文档同步 | Run #766 `46933457136` Success |
| #54 | 应用代码 `603ad64`；最终 PR head `02e317b` | Run `46935029196` 与最终 head Run `46935212470` Success；PR Run `46938744253` Success |
| #55 | 修正后的应用代码 `7fba641`；后续仅文档同步 | push Run #772 `46936405179`、PR Run #773 `46937532190` 均 Success |
| #56 | 应用代码 `6f79180`；最终文档 head `2c0e753` | PR Run #783 `46941801876`、最终 head push Run #786 `46942866687` 与 PR Run #785 `46942809125` 均 Success |
| #57 | 文档审计 head `d9c7a87` | 文档-only；截至本记录未取得独立 Actions 结果 |
| #58 | 当前 destination head `88b0a0d` | 代码已提交；截至本记录未取得独立 Actions 结果 |

通过的全量 Android 构建流程包括 `:app:testDebugUnitTest`、Debug / Release APK 构建、APK 对齐签名、包元数据检查、side-by-side Debug 检查和工件上传。CI 成功不等于真机回归成功。

PR #58 的应用变更是把当前主页面实现移动到独立 destination 文件，并将导航从 content lambda 改为 typed destination 参数注入；没有新增第二个 route，也没有更改页面 state owner。由于截至本记录没有 PR #58 的 check-run，不能宣称这项最新拆分已通过 CI。后续若在其堆叠下的 PR 执行全量 CI，也必须把验证结果归属到实际执行的精确 HEAD，而不是倒写到未运行的旧 SHA。

## 3. 真机回归清单

请使用当前堆叠 PR 的最新可安装 Debug APK，在真实 Android 设备逐项验证。每项需要记录通过 / 失败与复现说明；仅看到 UI 能打开不算完整通过。

### A. 应用入口、模式和返回行为
- [ ] 冷启动、热启动、从后台返回；默认与已记住的输入模式一致。
- [ ] 在公开歌单、红心歌单、直接搜歌、本地四种模式之间切换；空闲和任务运行时的禁用条件一致。
- [ ] 横向滑动切换模式与 chips 点击结果一致。
- [ ] 返回键在主页面、设置、帮助、清缓存确认、下载站连接弹窗中的行为与当前版本一致。
- [ ] 旋转屏幕、调整窗口尺寸 / 分屏、键盘弹出收起时页面不丢状态、不出现布局错位；Manifest 当前声明由 Activity 处理 `orientation|screenSize|keyboardHidden`。

### B. 歌单、搜索和分页
- [ ] 公开歌单链接 / ID、红心用户 ID 输入与同步均正常。
- [ ] 搜索框键盘 Search 与搜索按钮都能触发同样的直接搜歌。
- [ ] 25 / 50 / 100 每页数量、上一页 / 下一页、数字页码、键盘 Done 和跳转按钮一致。
- [ ] 分页底栏状态提示、忙碌进度条和回到顶部按钮位置正确。
- [ ] 筛选、清除筛选、跨页缓存、选中歌曲、音源候选面板和空歌单卡片正常。

### C. 本地曲库和 SAF
- [ ] 首次音频读取授权、拒绝权限、重新授权路径正确。
- [ ] 选择本地音乐目录、持久 URI grant、重新扫描和启动后恢复缓存正常。
- [ ] 本地排序、筛选、分页、播放和空列表提示正常。
- [ ] 选择下载目录的读写授权与重启后恢复正确。

### D. 下载设置与四个弹窗
- [ ] 顶栏错误摘要、下载站连接、跨应用悬浮窗开关、设置入口均正常。
- [ ] 设置中主音源、平台、默认音质、文件命名、目录规则、歌词与标签选项写入并在重启后保持。
- [ ] 悬浮歌词默认展开、优先译文与字号调节即时生效并持久化。
- [ ] 本地目录选择 / 扫描、下载目录选择、缓存清理确认和取消均正常。
- [ ] 帮助弹窗内容、关闭按钮与系统返回关闭正常。
- [ ] 下载站 WebView 能正常打开；页面加载、Cookie 自动检查、重新检查、关闭和网站下载回调正常。

### E. 播放器与悬浮窗（保护区）
- [ ] 试听开始 / 暂停 / 恢复 / 上下首 / 进度跳转正常。
- [ ] 无跨应用悬浮窗时，应用内兜底迷你播放器显示、拖动、收起和关闭正常。
- [ ] 开启跨应用悬浮窗后，系统窗口显示、拖动、歌词展开 / 收起、画圈定位与关闭行为正常。
- [ ] 系统 MediaSession / 通知播放、暂停、上一首、下一首、Seek 与悬浮窗命令保持一致。
- [ ] Activity 配置变化或任务重建时，按状态审计中记录的边界验证播放器是否按预期继续 / 停止；不得假设进程死亡后自动恢复正在播放的 MediaPlayer。

### F. 错误诊断
- [ ] 复制错误摘要能包含错误分类和脱敏操作轨迹。
- [ ] 重复错误合并、取消错误过滤、最近操作轨迹数量上限和敏感信息脱敏均正常。
- [ ] 进程重启后错误摘要与进程内操作轨迹重置符合状态审计记录。


## 5.1 Destination move static equivalence

The latest PR #58 destination source was compared against the PR #57 baseline:
- The complete `MusicMetaApp` implementation body matches the baseline byte-for-byte after the intentional composable rename to `MainScreenDestination`.
- The application fallback mini-player block matches the baseline byte-for-byte.
- `MusicMetaNavigation` still declares exactly one `composable` route (`main`).
- The follow-up commit `f517d9a` removes duplicate shared declarations that were initially copied from the Activity preamble; the shared declarations remain once in `MainActivity.kt`, while the destination keeps only the file-local FLAC site URL constant it needs.
- PR #59's current comparison against PR #58 contains only `docs/BRANCHES.md`, `docs/refactor/README.md` and this closeout document. It no longer changes `MainScreenDestination.kt`.

These are source-level comparisons, not a substitute for a successful Android build or device regression.

## 5. 合并与 Phase 1C 的门槛

- 所有 PR #47–#59 保持 Open、未合并；不删除任何分支，不 retarget 早期 PR，不发布正式 Release。
- 真机清单由使用者实际测试并记录；本仓库 CI 不替代真机验收。
- 只有真机回归完成且使用者明确授权后，才按 PR 依赖顺序合并；不得为了“清空 PR 列表”自行合并。
- Phase 1C 另行规划 UI 体验重构：歌单 / 本地 / 设置入口、MiniPlayer / NowPlayingSheet、多选与批量操作。Phase 1C 不属于本次 PR #59。
