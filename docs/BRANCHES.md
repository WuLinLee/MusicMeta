# 分支分类与维护清单

> **快照日期：** 2026-12-01  
> **快照基准：** `main` — `85668ef63d477443b3eaee5308fe1341261de72f`（PR #44 合并后；PR #43 / #44 均仅更新文档，应用代码基准仍为 `ac9eb6d`）  
> **快照分支数：** 48 个分支引用，包含 `main`；其中 47 个非 main 分支。  
> **当前分类：** 42 个与已合并 PR head 对齐的历史分支、0 个开放 PR 分支、1 个已关闭但未合并的 PR 分支、4 个旧实验分支。PR #11（GD Studio 签名提案）已复核并关闭；PR #41–#44 均已合并。  
> **快照时点：** 以 PR #11 关闭后、创建后续跟进分支之前的远程引用为准；48 个引用不包含随后创建的 `docs/close-outdated-pr11-proposal`（PR #45）和 `test/gdstudio-host-specific-signature`（PR #46）。  
> 本文件是时间点快照，不会自动随 GitHub 分支变化；新增、合并、关闭或清理分支后应更新它。
> **新增长期备份分支（2026-12-02）：** `backup/phase-1a-final` 保存 Phase 1A 的最终可验证源码快照，并以 Release `v1.73` 固定发布。此分支仅作源码档案，不作为日常开发分支；不要自动删除或直接合并到 `main`。PR #47 仍独立保持开放。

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

### A. 已合并 PR 的历史分支（42 个当前 head）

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
3. **对已合并 PR 的 42 个当前 head 分支：** 可在启用自动删除或完成确认后逐步清理；PR 仍保留每次审核的记录。不要把这些分支重新合并。
4. **以后每次合并：** 核对 PR 合并状态和 main CI 后删除普通工作分支；只有明确需要维护的长期分支才保留，并在本清单说明原因。

**本轮已删除上述 3 个过期 / 重复分支；PR #11 已关闭但未合并，其分支仍保留作审计；其余 4 个旧实验分支仍按各自差异保留，未做整支合并。**
