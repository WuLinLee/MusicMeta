# GitHub 分支快照与阶段追加记录

## 当前状态（2026-12-06，优先于下方历史快照）

- **远程分支清理结果：已完成。** 本次重新读取 GitHub API `GET /repos/WuLinLee/MusicMeta/branches?per_page=100`，返回恰好 1 个分支：`main`。
- **当前远程分支总数：1；非 main 分支：0。** 远程分支清单：
  - `main` — HEAD `31f3b2029ec35b3951401ccb827ddc531665d99c`（提交：`fix: sync overlay hold accessibility text to 300ms`）。
- 此前首次盘点记录为 96 个远程分支；本次核验为 1 个，分支总数净减少 95 个。这里记录的是两次 API 快照之间的数量变化，不将全部删除归因于某一次操作。
- 删除远程分支不会删除对应的 Pull Request、Review 和讨论记录；这些仍可通过 GitHub PR 页面追溯。
- **提交保全说明：** 远程分支列表只能证明分支引用现状，不能证明已删除分支中的所有独有提交均已另行备份。当前文档不声称已生成 Git bundle 或其他离线备份；如需恢复某个已删除分支的独有提交，应先确认是否仍可从 PR、提交 SHA、Actions 工件或其他克隆中找回。
- `main` 是当前唯一远程分支，也是后续开发、修复和发布的唯一基线。新工作应从最新 `main` 创建短期分支；合并后按仓库流程清理工作分支。
- 下方 2026-12-04 / 2026-12-03 的分支数量、分支分类、PR 开放状态和“保留 / 待清理”建议均为历史快照，仅用于理解当时的开发过程；不得再作为当前远程分支清单或当前 PR 状态使用。
- 本次仅更新分支治理文档，不修改应用源码、不改动 `main` 代码、不创建 Release，也不更改 PR 状态。
- 本文档通过 PR #91 提交；合并并清理该临时文档分支后，应再次读取 GitHub 远程分支 API，确认远程列表恢复为仅 `main`。

## 当前唯一远程分支

| 分支 | HEAD | 用途 |
|---|---|---|
| `main` | `31f3b2029ec35b3951401ccb827ddc531665d99c` | 唯一集成分支 |

> `docs/refactor/BRANCHES.md` 在此前核验中不存在；本次不创建重复的分支清单文件。本文下方保留的旧清单仅作为历史档案。

---

## 2026-12-04 — Phase 3 / Phase 4 当前 PR 堆叠快照

> 本节是 2026-12-04 的增量快照，不覆盖下方旧分支分类历史，也不声称旧分支总数仍是当前值。PR 状态根据本次 GitHub 查询记录；所有下列阶段 PR 均为 Open / 未合并。

### Phase 3 Provider 架构

| PR | 分支 | 精确 HEAD | CI |
|---:|---|---|---|
| #71 | `refactor/phase-3-provider-contract` | `b9cfc66730c6d29ec874cd52d6dcc43b25af3bdb` | [Run #1027 Success](https://github.com/WuLinLee/MusicMeta/actions/runs/47264973733) |
| #72 | `refactor/phase-3-builtin-adapters` | `99f027c72fcc09ef37f3bb0dc56a6b668f6d94d5` | [Run #1030 Success](https://github.com/WuLinLee/MusicMeta/actions/runs/47278343455) |
| #73 | `refactor/phase-3-declarative-rules` | `474ca4f62887e5a7c0c1567df540bbf92f586727` | [Run #1037 Success](https://github.com/WuLinLee/MusicMeta/actions/runs/47279294137) |
| #74 | `docs/phase-3-closeout` | `f1b0f81449ee132de50e466ecb9d9ab8215f97d5` | [Run #1041 Success](https://github.com/WuLinLee/MusicMeta/actions/runs/47281214893) |

### Phase 4 后台下载任务

依赖链：PR #75 以 Phase 3 收尾分支的精确提交 `f1b0f81449ee132de50e466ecb9d9ab8215f97d5` 为基线；#76 堆叠在 #75；#77 堆叠在 #76；#78 堆叠在 #77 的精确成功 HEAD。已用 compare commits 核实 #78 相对 #77 正好有 2 个后续提交，未改写 #77 基线。

| PR | 分支 | 代码验收 HEAD | Base | CI |
|---:|---|---|---|---|
| #75 | `refactor/phase-4-download-architecture` | `2ddcafb0db96826044f3499af37634009ae32f98` | `docs/phase-3-closeout` | [Run #1044 Success](https://github.com/WuLinLee/MusicMeta/actions/runs/47305608798) |
| #76 | `refactor/phase-4-background-worker` | `3951149782ba4a424cabb398d24f862280aa2b24` | #75 | [Run #1047 Success](https://github.com/WuLinLee/MusicMeta/actions/runs/47317763843) |
| #77 | `refactor/phase-4-download-ui` | `70b979e6f916b80c6fe54da33c024822541d4725` | #76 | [Run #1063 Success](https://github.com/WuLinLee/MusicMeta/actions/runs/47321123946) |
| #78 | `refactor/phase-4-download-hardening` | `8ad481ec1614c81712920c172a3d0b756dace544` | #77 | [Run #1067 Success](https://github.com/WuLinLee/MusicMeta/actions/runs/47323176351) |

- PR #75–#78 均保持 Open / 未合并；没有移动 `main`、合并 PR、关闭 PR 或删除任何分支。
- `main` 仍是 1.72 / `versionCode = 76`；Phase 3 / Phase 4 变更尚未集成到 main。当前仓库 v1.73 Release 仍来自 Phase 1A 备份分支，不代表这些堆叠改动已发布。
- PR #78 Run #1067 的 Debug 工件：[MusicMeta-v1.72-debug](https://github.com/WuLinLee/MusicMeta/actions/runs/47323176351/artifacts/15834672016)，14,066,211 bytes；Release-build 工件为 CI 构建产物而非正式 Release。两者显示未过期，保留至 2027-01-03 UTC。
- Phase 4 的 JVM / Actions 验收通过，但进程死亡、重启恢复、MediaStore / SAF、通知权限、Android 14 / 15 后台限制和厂商 ROM 测试仍未完成；见 `docs/refactor/phase-4-device-regression-checklist.md`。

---

## 2026-12-04 — Phase 2 PR stack 当前状态追加

> 以下为 2026-12-04 对 PR #66–#70 及 Phase 2 收尾分支的再次核对记录。下方 2026-12-03 的 71 分支 / PR #47–#65 数据保留作历史快照，不把旧分支数量当作当前计数。此追加表只列本次核对过的 Phase 2 分支，不声称覆盖仓库所有远程分支。

| PR | 分支 | 精确 HEAD | Base | GitHub 状态 |
|---:|---|---|---|---|
| #66 | `refactor/phase-2-media3-foundation` | `b6296819a84d1f32ecffbc1110cfe76000b72382` | `docs/phase-1c-closeout` | Open / 未合并 |
| #67 | `refactor/phase-2-playback-service` | `d2e187fb39e1b290390fd5852de09d5f59f7bbfe` | #66 | Open / 未合并 |
| #68 | `refactor/phase-2-media-controller-connection` | `7174fe950a413265c44203f25be693548a9ad371` | #67 | Open / 未合并 |
| #69 | `refactor/phase-2-floating-overlay-bridge` | `415c72c17a8a1a7bfe43b8d9d5a45dcbc1ab2ba4` | #68 | Open / 未合并 |
| #70 | `docs/phase-2-closeout` | 见 [PR #70 当前 HEAD](https://github.com/WuLinLee/MusicMeta/pull/70) | #69 | Open / 未合并 |

### Phase 2 CI 记录

- PR #68：精确 HEAD `7174fe950a413265c44203f25be693548a9ad371`，PR Actions Run [#998 / 47168800428](https://github.com/WuLinLee/MusicMeta/actions/runs/47168800428) — Success。
- PR #69：精确 HEAD `415c72c17a8a1a7bfe43b8d9d5a45dcbc1ab2ba4`，PR Actions Run [#1012 / 47170313697](https://github.com/WuLinLee/MusicMeta/actions/runs/47170313697) — Success。
- PR #66 / #67：其精确 HEAD 的 CI 已在各自 PR 记录中核实为 Success；Phase 2 的所有 PR 仍保持 Open / 未合并。
- Phase 2 真机回归尚未执行；清单位于 `docs/refactor/phase-2-device-regression-checklist.md`。CI Success 不能视为设备验收。

---



> 数据来源：本次直接读取 GitHub 的 `branches?per_page=100` 和 PR #47–#64。以下状态是本次读取时的快照，不代表日后仍会保持不变。旧的阶段性快照保留在本文后续部分作为历史记录。

- **仓库分支总数：71**（包含 `main`）；非 main 分支：70。
- **PR #47–#65：19 个全部 Open、全部未合并**。Phase 1B / 1C 堆叠依赖链仍完整。
- **Phase 1C 当前四条功能分支：**
  - #61 `refactor/phase-1c-shared-app-state` — HEAD `b44d8fdbeb70549bc6621b181ebc6d2d908c950b` — Open / unmerged
  - #62 `refactor/phase-1c-three-tab-navigation` — HEAD `3513d9170b548002554c382a7ccc294581a1b5b7` — Open / unmerged
  - #63 `refactor/phase-1c-mini-player-and-sheet` — HEAD `e3e7cde91e82ff850144fd853c6e104ee3a6b07f` — Open / unmerged
  - #64 `refactor/phase-1c-batch-operations` — HEAD `68fdb522ab5f2c43e234906d94fdb52836b75b7d` — Open / unmerged

## 当前开放 PR 与分支映射

| PR | 分支 | Base | 状态 |
|---:|---|---|---|
| #47 | `fix/music-source-search-resilience` | `main` | Open / 未合并 |
| #48 | `refactor/phase-1b-theme-foundation` | #47 分支 | Open / 未合并 |
| #49 | `refactor/phase-1b-navigation-skeleton` | #48 分支 | Open / 未合并 |
| #50 | `refactor/phase-1b-local-content-boundary` | #49 分支 | Open / 未合并 |
| #51 | `refactor/phase-1b-playlist-header-boundary` | #50 分支 | Open / 未合并 |
| #52 | `refactor/phase-1b-playlist-track-row` | #51 分支 | Open / 未合并 |
| #53 | `refactor/phase-1b-playlist-list-content` | #52 分支 | Open / 未合并 |
| #54 | `refactor/phase-1b-inline-source-results` | #53 分支 | Open / 未合并 |
| #55 | `refactor/phase-1b-input-section` | #54 分支 | Open / 未合并 |
| #56 | `refactor/phase-1b-scaffold-dialogs` | #55 分支 | Open / 未合并 |
| #57 | `refactor/phase-1b-state-ownership` | #56 分支 | Open / 未合并 |
| #58 | `refactor/phase-1b-main-destination` | #57 分支 | Open / 未合并 |
| #59 | `refactor/phase-1b-closeout` | #58 分支 | Open / 未合并 |
| #60 | `fix/debug-coexist-phase1b` | #59 分支 | Open / 未合并 |
| #61 | `refactor/phase-1c-shared-app-state` | #60 分支 | Open / 未合并 |
| #62 | `refactor/phase-1c-three-tab-navigation` | #61 分支 | Open / 未合并 |
| #63 | `refactor/phase-1c-mini-player-and-sheet` | #62 分支 | Open / 未合并 |
| #64 | `refactor/phase-1c-batch-operations` | #63 分支 | Open / 未合并 |
| #65 | `docs/phase-1c-closeout` | #64 分支 | Open / 未合并 |

## Phase 1C 新增分支（与历史非 PR 分支区分）

本次新建的四个 Phase 1C 功能分支各自对应独立 PR，依次堆叠，不覆盖前序分支：

- `refactor/phase-1c-shared-app-state` → PR #61
- `refactor/phase-1c-three-tab-navigation` → PR #62
- `refactor/phase-1c-mini-player-and-sheet` → PR #63
- `refactor/phase-1c-batch-operations` → PR #64

历史分支和历史快照仍保留在下文；这里没有删除、重命名或改写它们。文档收尾分支 `docs/phase-1c-closeout` 对应 PR #65。任何分支的清理都需要单独审计与授权。

---

# 分支分类与维护清单

> **快照日期：** 2026-12-03  
> **快照基准：** `main` — `4140fea6c3bd48ee277e7597713d7b74131789f6`（PR #46 合并后；PR #47 是 Phase 1A 修复，PR #48 / #49 / #50 / #51 / #52 / #53 / #54 / #55 / #56 / #57 / #58 依次堆叠推进 Phase 1B）  
> **快照分支数：** 65 个分支引用，包含 `main`；其中 64 个非 main 分支。  
> **当前分类：** 44 个与已合并 PR head 对齐的历史分支、13 个开放 PR 分支（PR #47 / #48 / #49 / #50 / #51 / #52 / #53 / #54 / #55 / #56 / #57 / #58 / #59）、1 个已关闭但未合并的 PR 分支（PR #11）、4 个无 PR 的旧实验分支、2 个 Phase 1A 源码 / 发布快照。另有 `main`。  
> **快照时点：** 以 2026-12-03 查询到的 GitHub 远程分支和 PR 状态为准；包含 PR #45 / #46 历史分支、PR #47 / #48 / #49 / #50 / #51 / #52 / #53 / #54 / #55 / #56 / #57 / #58 / #59 活动分支，以及两个 Phase 1A 备份快照。
> 本文件是时间点快照，不会自动随 GitHub 分支变化；新增、合并、关闭或清理分支后应更新它。

## 先记住这几条

1. **只有 `main` 代表当前集成源码。** 历史分支即使名为 `release/v1.72`、`fix/v1.31` 或 `refactor/phase-1a-...`，也不代表它的代码仍是当前版本。
2. **PR 是判断分支是否完成的主要依据。** 已合并 PR 的 head 分支即使仍留在仓库，也只是历史工作分支；不能把它再次合并。
3. **Squash merge 会改变提交图。** 已合并分支的原始 head SHA 可能不在 main 的祖先链上。判断是否已进入 main 时，要看 PR 的 `merged_at`、`merge_commit_sha` 和实际文件差异，不能只看 ahead / behind。
4. **没有 PR 的旧分支不自动等于废弃分支。** 先核对独有提交和涉及文件；只提取仍需要的提交，不要直接把整条旧分支合进 main。
5. **分支保留不等于功能待合并。** 目前没有必要为了减少分支数字而冒险合入旧实验。

## 命名规范（新分支从现在起统一执行）

| 前缀 | 用途 | 命名示例 |
|---|---|---|
| `feat/` | 新功能 | `feat/batch-download` |
| `fix/` | 缺陷修复 | `fix/gdstudio-request-signature` |
| `refactor/` | 不改变外部行为的职责拆分 | `refactor/phase-1a-download-writer` |
| `docs/` | README、架构和维护文档 | `docs/branch-inventory` |
| `release/` | 明确版本的发布准备 | `release/v1.73-final` |
| `preview/` | 短期验证的实验方案 | `preview/system-lyrics-metadata` |

历史上的 `work/`、`ui-v*` 分支只保留作追溯，不再创建同类新分支。

### 每个新分支的生命周期

1. 从最新 `main` 创建，不从其他功能分支接着开发；确实需要堆叠 PR 时，必须在 PR 描述里明确依赖关系。
2. 一个分支只做一个可验收的主题；PR 描述写清改动范围、保留行为、测试和未完成的真机验证。
3. PR CI 通过后核对实际 diff 和 head SHA，再标记 Ready、squash merge。
4. 合并后核对 main CI。之后把 head 分支视为历史分支；没有备份需要时可删除远程 head branch，PR 页面仍作为审计入口。
5. `preview/` 实验结束后应尽快决定保留、提取提交或删除，不要长期伪装成活动开发分支。

建议在 GitHub 仓库设置中启用 **Automatically delete head branches**。本轮已清理 3 个确定过期 / 重复的远程分支；其余已合并 PR head 可在确认无需长期保留后逐步清理，4 个未完成实验分支继续保留。

## 当前分支总览

### A. 已合并 PR 的历史分支（44 个当前 head）

这些分支的对应 PR 已合并。代码应以 main 为准，分支只供追溯 PR 原始实现和审核记录。

#### 早期功能、修复与版本分支

| 分支 | PR | 已完成主题 |
|---|---:|---|
| `ui-v1-02` | #1 | v1.02 导航与分页 |
| `work/v1.21-persistence-shuffle` | #2 | v1.21 持久化与随机播放 |
| `work/v1.23-api-limit-fix` | #3 | v1.23 API 限流修正 |
| `release/v1.30-marquee-toggle` | #4 | v1.30 滚动文字、半透明面板与全局开关 |
| `fix/v1.63-gdstudio-signature-hicn-retry` | #5 | GD Studio 签名与 hi.cn 重试 |
| `fix/gdstudio-md5-signature` | #6 | GD Studio MD5 签名 |
| `fix/source-provider-fallback` | #7 | 音源服务错误和回退修正 |
| `fix/gdstudio-post-no-auto-switch` | #8 | GD Studio POST 协议；禁止静默切换音源 |
| `fix/audio-source-diagnostics-v1.71` | #9 | v1.71 音源诊断增强 |
| `release/v1.72-diagnostics` | #10 | v1.72 发布准备与诊断改进 |

#### Phase 0 / Phase 1A 重构分支

| 分支 | PR | 已完成主题 |
|---|---:|---|
| `refactor/phase-0-baseline` | #12 | Phase 0 行为基线与重构路线 |
| `refactor/phase-1a-playlist-boundary` | #13 | 歌单读取 Repository 边界 |
| `refactor/phase-1a-local-music-repository-ci` | #15 | 本地曲库扫描与快照持久化 |
| `refactor/phase-1a-music-search-repository` | #16 | 音源搜索 Repository |
| `refactor/phase-1a-download-metadata-repository` | #17 | 下载元数据 / 歌词组合 |
| `refactor/phase-1a-playback-lyrics-repository` | #18 | 试听歌词解析 |
| `refactor/phase-1a-playback-cover-repository` | #19 | 试听封面解析 |
| `refactor/phase-1a-download-url-repository` | #20 | 下载 URL 解析 |
| `refactor/phase-1a-download-lyrics-composer` | #21 | 下载歌词组装 |
| `refactor/phase-1a-downloaded-audio-preparer` | #22 | 下载完成后的音频准备 |
| `refactor/phase-1a-download-folder-resolver` | #23 | 下载子目录规则 |
| `refactor/phase-1a-media-publisher` | #24 | MediaStore / SAF 媒体发布 |
| `refactor/phase-1a-audio-tag-writer` | #25 | 音频标签写入 |
| `fix/actions-concurrency-per-ref` | #26 | PR / main Actions 并发隔离 |
| `refactor/audio-file-namer-separation` | #27 | 音频文件命名 |
| `refactor/extract-audio-file-signature` | #28 | 音频文件头签名校验 |
| `refactor/extract-audio-format-resolver` | #29 | MIME 与扩展名解析 |
| `refactor/extract-audio-request-header-policy` | #30 | Cookie / Referer 请求头策略 |
| `refactor/extract-download-redirect-target-policy` | #31 | 下载重定向目标地址校验 |
| `refactor/extract-download-redirect-policy` | #32 | 重定向状态码与跳转次数 |
| `refactor/extract-download-response-policy` | #33 | HTTP 下载响应预检 |
| `refactor/extract-download-file-writer` | #34 | 临时文件写入、大小限制、签名校验和失败清理 |

#### 分支治理文档

| 分支 | PR | 已完成主题 |
|---|---:|---|
| `docs/branch-inventory` | #35 | README 分支管理入口、完整分支分类、命名规范与清理策略 |
| `docs/refresh-branch-inventory` | #36 | PR #35 合并后刷新分支快照；当前分支 head 就是 PR #36 已合并的原始 head `6d06097563b318bec7756136df27f2879b85e611`，对应 squash merge commit `7c75826687602d81b01ab738da37bd69ab049e2b` |
| `docs/phase-1a-acceptance-and-branch-refresh` | #43 | README 架构源码地图、Phase 1A 状态和 PR #41 / #42 后的分支快照；squash merge commit `159464d8b946e4987c08258deaaba319ed1d033e` |
| `docs/post-pr43-branch-snapshot` | #44 | 清理三个已确认过期 / 重复分支，更新 PR #43 合并后的分支清单；squash merge commit `85668ef63d477443b3eaee5308fe1341261de72f` |
| `docs/close-outdated-pr11-proposal` | #45 | 记录 PR #11 审查结论并说明不合并原因 |
| `test/gdstudio-host-specific-signature` | #46 | 为 GD Studio 镜像 host 特定签名增加回归测试 |

#### Phase 1A ViewModel / Coordinator / 播放器边界

| 分支 | PR | 已完成主题 |
|---|---:|---|
| `refactor/phase-1a-local-music-viewmodel` | #37 | 本地曲库扫描状态与一次性事件迁入 ViewModel |
| `refactor/phase-1a-playlist-viewmodel` | #38 | 歌单、分页、缓存与筛选状态迁入 ViewModel |
| `refactor/phase-1a-music-search-viewmodel` | #39 | 音源候选搜索状态、请求取消与过期结果隔离 |
| `refactor/phase-1a-download-coordinator` | #40 | 下载完整工作流编排与下载状态层 |
| `refactor/phase-1a-wire-download-viewmodel` | #41 | DownloadViewModel 接入现有 UI，移除 Activity 下载流程编排 |
| `refactor/phase-1a-preview-player-interface` | #42 | PreviewPlayer API 与 Android MediaPlayer adapter；不迁移播放队列或服务生命周期 |

### B. 已关闭但未合并的 PR 分支（1 个）

| 分支 | PR | 现状 | 处理建议 |
|---|---:|---|---|
| `fix/gdstudio-signature-v1.73` | #11 | 2026-12-01 已关闭、未合并；原补丁把自定义 MD5 / GET query 改成标准 MD5 / POST，并固定旧版本号，和核对到的上游协议不符；还删除当前 main 已有的动态版本读取与签名刷新重试 | 保留 PR 与分支作审计记录，不从该分支提取代码；后续如有真实 401 证据，从最新 main 另开最小修复 |

### C. 旧基线与未完成实验（4 个）

这些分支不是当前开放功能 PR 的 head。部分已对应关闭或合并的 PR，但远程分支当前指向较旧或新增的提交；不得据此整支合入 main。

| 分支 | 识别结果 | 建议 |
|---|---|---|
| `fix/v1.31-restore-floating-ui` | 旧悬浮 UI 恢复实验；相对当前 main 已分叉（7 个独有提交、228 个 main 侧提交未包含），涉及悬浮服务、构建配置、工作流和说明 | 保留作实验档案；禁止整支合并。将来真要恢复某项行为，应逐项审查并单独 cherry-pick |
| `preview/system-lyrics-description` | 系统媒体卡片歌词描述 / 元数据回退实验；已分叉（8 个独有提交、219 个 main 侧提交未包含），涉及 MediaPlaybackService、Manifest、测试和发布配置 | 保留作实验档案；禁止整支合并，只能在确认需求后提取独立改动 |
| `refactor/phase-1a-playlist-repository` | 早期歌单 Repository 替代实现；相对当前 main 已分叉（11 个独有提交、30 个 main 侧提交未包含），涉及 MainActivity、PlaylistRepository、Provider 和文档 | 与 #13 已合入实现不是同一个 PR 分支。先审查独有差异，不应因名字相似就删除或合并 |
| `refactor/phase-1a-preview-player-boundary` | 旧播放器隔离分支，未创建 PR；相对 main 已分叉（4 个独有提交、2 个 main 侧提交未包含），还携带旧版 PR #41 下载代码差异。正确播放器接口已从该分支重新提取到 PR #42 并合并 | 保留作审计记录；严禁整支合并，实际有效播放器改动以 PR #42 为准 |


### D. 当前活动分支与 Phase 1A 快照（11 个）

| 分支 | PR / 标记 | 当前用途 | 处理 |
|---|---|---|---|
| `main` | 集成分支，head `4140fea6` | 当前主线；PR #47 尚未合入 | 保留 |
| `fix/music-source-search-resilience` | PR #47 开放；当前 head `4e9ba39e` | Phase 1A 最后修复；head 后续只增加了分支 CI 触发配置 | 保持开放，不合并、不关闭，待单独验收 |
| `refactor/phase-1b-theme-foundation` | PR #48 开放；当前 head `5d2e925` | Material 3 主题基础已完成并通过 PR CI | 保留；PR #48 以 PR #47 为 base |
| `backup/phase-1a-source-f85621e` | 源码快照 | 精确指向 1.72-debug 构建提交 `f85621e`；完整 Git tree SHA 与构建提交一致 | 只读保留，不在其上继续开发 |
| `backup/phase-1a-final` | Release `v1.73` | 独立正式发布快照，head `34efc5bb`，tag `v1.73` 指向同一提交 | 只读保留，不在其上继续开发 |
| `refactor/phase-1b-navigation-skeleton` | PR #49 开放；当前 head `c2f0961` | Navigation Compose 单路由骨架；完整旧界面仍是唯一 destination | 保留；PR #49 以 PR #48 为 base |
| `refactor/phase-1b-local-content-boundary` | PR #50 开放；实现提交 `3d8b010` | 将本地曲库 LazyList 内容抽离为独立 UI 文件；状态仍由 MusicMetaApp 持有 | 保留；PR #50 以 PR #49 为 base |
| `refactor/phase-1b-playlist-header-boundary` | PR #51 开放；实现提交 `951fe31` | 抽离歌单摘要卡片 UI；歌单状态仍由 MusicMetaApp 持有 | 保留；PR #51 以 PR #50 为 base |
| `refactor/phase-1b-playlist-track-row` | PR #52 开放；实现提交 `40c4ad7` | 抽离歌单曲目行 UI；筛选、分页、选中状态和行为回调仍由 MusicMetaApp 持有 | 保留；PR #52 以 PR #51 为 base |
| `refactor/phase-1b-playlist-list-content` | PR #53 开放；base 为 PR #52 精确 HEAD `4a52dca` | 提取歌单 LazyList 列表内容；分页推导、筛选、选中状态和内联音源面板仍由 MusicMetaApp 持有 | 保留；PR #53 以 PR #52 为 base |
| `refactor/phase-1b-inline-source-results` | PR #54 开放；base 为 PR #53 当前 HEAD `8c21f3b` | 提取内联搜源候选面板和空歌单卡片；搜索 / 下载业务状态仍由 MusicMetaApp 持有 | 保留；PR #54 以 PR #53 为 base |
| `refactor/phase-1b-input-section` | PR #55 开放；base 为 PR #54 精确 HEAD `02e317b` | 提取顶部介绍区和四模式输入区；输入状态、模式切换、偏好持久化、搜歌与同步逻辑仍由 MusicMetaApp 持有 | 保留；PR #55 以 PR #54 为 base |
| `refactor/phase-1b-scaffold-dialogs` | PR #56 开放；base 为 PR #55 当前 HEAD `f8ae6f5` | 提取 Scaffold 顶栏、分页底栏及四个弹窗；状态、偏好写入、SAF、Cookie 轮询和执行回调仍由 MusicMetaApp 持有 | 保留；PR #56 以 PR #55 为 base |
| `refactor/phase-1b-state-ownership` | PR #57 开放；base 为 PR #56 最终文档 HEAD `2c0e753` | 文档审计 ViewModel / Compose / Preferences / SAF / player / error 状态所有权与配置变化、进程死亡、返回恢复边界；不改运行行为 | 保留；PR #57 以 PR #56 为 base |
| `refactor/phase-1b-main-destination` | PR #58 开放；base 为 PR #57 状态审计 HEAD `d9c7a87` | 将当前唯一真实 Navigation Compose `main` destination 显式抽到 `MainScreenDestination.kt`；Activity 继续注入原有 ViewModel 与播放器工厂 | 保留；PR #58 以 PR #57 为 base |
| `refactor/phase-1b-closeout` | PR #59 开放；base 为 PR #58 当前 HEAD `f517d9a` | Phase 1B 结构性成果清单、自动化 CI 证据、真机回归矩阵与合并门槛；不合并 PR、不发布 Release | 保留；PR #59 以 PR #58 为 base |

### E. 已合并历史分支的清理建议

当前 44 个已合并 PR head 分支均有对应 PR 审计记录；删除远程分支不会删除 PR、review 或 diff。它们是后续清理候选，不应重新合并。四个无 PR 的旧实验、PR #11 审计分支、两个 Phase 1A 备份和当前活动分支不属于这批清理对象。

本次检查使用的 GitHub API 连接未提供删除远程 branch ref 的操作，因此这里只更新清单和分类，不声称已删除任何分支。可在 GitHub Branches 页面逐一删除这 44 个已合并 head，或开启仓库的自动删除已合并 PR 分支设置。

## 本轮已清理的分支引用（3 个）

| 已删除分支 | 删除前核验结果 | 保留的审计入口 |
|---|---|---|
| `fix/v1.29-media-card-cleanup` | PR #4 的历史基底；相对 main 为 0 ahead / 229 behind，没有独有后续提交 | [PR #4](https://github.com/WuLinLee/MusicMeta/pull/4) |
| `work/v1.22-api-settings` | v1.22 API 设置 / 限流的前序分支；相对 main 为 0 ahead / 312 behind | [PR #3](https://github.com/WuLinLee/MusicMeta/pull/3) |
| `refactor/phase-1a-local-music-repository` | 与保留的 `refactor/phase-1a-local-music-repository-ci` 指向完全相同的 commit；旧 PR #14 未合并 | [PR #14](https://github.com/WuLinLee/MusicMeta/pull/14)、[PR #15](https://github.com/WuLinLee/MusicMeta/pull/15) |

删除分支引用不会删除 PR 审核记录，也不影响仍保留的 `refactor/phase-1a-local-music-repository-ci`。

## 清理顺序建议

1. **保留并审查剩余 4 个独有实验：** `fix/v1.31-restore-floating-ui`、`preview/system-lyrics-description`、`refactor/phase-1a-playlist-repository`、`refactor/phase-1a-preview-player-boundary`。不整支合入；只有确认其中某项行为仍需要时，才逐文件审查并提取最小改动。
2. **PR #11 已关闭、未合并：** 其签名 / 请求方案已核验为不符合上游实现；保留远程分支与 PR 审计记录，不要合并或 cherry-pick。
3. **对已合并 PR 的 44 个当前 head 分支：** 可在启用自动删除或完成确认后逐步清理；PR 仍保留每次审核的记录。不要把这些分支重新合并。
4. **以后每次合并：** 核对 PR 合并状态和 main CI 后删除普通工作分支；只有明确需要维护的长期分支才保留，并在本清单说明原因。

**本轮已删除上述 3 个过期 / 重复分支；PR #11 已关闭但未合并，其分支仍保留作审计；其余 4 个旧实验分支仍按各自差异保留，未做整支合并。**
