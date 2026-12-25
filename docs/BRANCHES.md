# GitHub 分支与清理记录

最后核对：2026-12-26

## 当前规则

- `main` 是唯一集成分支和发布基线。
- 新功能、修复和重构从最新 `main` 创建短期工作分支，通过 PR 和 Actions 验收后合并。
- 分支名按用途使用 `feat/`、`fix/`、`refactor/`、`docs/`、`release/` 或 `preview/`。
- PR 已合并的分支只用于追溯历史，不代表尚未合入的代码。
- 删除远程分支前必须核对 PR 状态和提交关系，不得删除仍包含独有提交的工作。

## 2026-12-26 清理结果

清理前 GitHub 远程有 9 个分支。除 `main` 外，下面 8 个分支经 GitHub compare 核对均为 `ahead_by = 0`，即分支 HEAD 已被 `main` 完全包含；提交和 PR 讨论仍保留在集成历史与 GitHub 中。

| 已删除的远程分支 | 清理前 HEAD | 处理依据 |
| --- | --- | --- |
| `docs/branches-main-only-20261206` | `283f7c4cd57d88b1d56c379951e47fe540005f8e` | PR #91 已合并，分支已被 `main` 包含 |
| `feat/compact-infinite-list-feedback` | `efefb9977315c39e0d1065c1f7c54675fc3d3df7` | PR #93 已合并，分支已被 `main` 包含 |
| `feat/v1.83-compact-now-playing-controls` | `e9ed58be7b53a1aa4063aaa6feb1065a989a3cbe` | PR #95 已合并，分支已被 `main` 包含 |
| `fix/gdstudio-signed-fallback-on-5xx` | `17d41db2315e7fc364ebdaa7a75d8aee142d21b1` | PR #94 已合并，分支已被 `main` 包含 |
| `fix/hicn-media-id-protocol` | `6b64c9e833068ff328c3b334fb9ba91d6448a9e8` | 分支已被 `main` 包含 |
| `fix/playback-session-ownership` | `973bab1d909280e3faa090f0ef58a6e69034ccdd` | 分支已被 `main` 包含 |
| `refactor/source-cleanup` | `9d1fa7ff61e0d80057d753e91d74cd08a1af6a54` | 分支已被 `main` 包含 |
| `release/v1.80` | `2e8aa9aa461fa99da240a3378a3bc2666f8f107a` | PR #92 已合并，分支已被 `main` 包含 |

清理完成后远程分支只保留 `main`。清理分支不会删除版本 tag、正式 Release、PR 记录或已合入的提交。

## 历史记录

2026-12-03 至 2026-12-06 的分支数量、PR 堆叠和开放状态快照已从当前文档移除，需要追溯时查看 Git 历史；实时分支和 PR 状态以 GitHub 为准。2026-12-25 之前的 Phase 设计状态见 [重构记录](refactor/README.md)，该目录属于历史实施资料。
