# Phase 3 收尾记录 — 音源 Provider 插件化

> 历史阶段记录：本文保留 Phase 3 当时的验收上下文；hi.cn 协议之后已升级，当前实现以 README 与 `phase-3-provider-architecture.md` 为准。

## 当前结论

Phase 3 的目标是让内置音源通过清晰的 Kotlin 能力契约与精确注册表接入，并为未来远程源规则建立安全边界；本阶段不要求启用任何远程 Provider。

- Provider 合约与能力目录：PR #71。
- GD Studio / hi.cn 内置适配器与兼容门面：PR #72。
- 签名 JSON 规则校验器：PR #73。
- 设置页能力展示、设备回归矩阵与文档收尾：PR #74。
- 所有 PR 均为堆叠式开放 PR，不应合并、关闭或删除分支。当前 main 源码仍为 1.72（main HEAD 快照 `4140fea6c3bd48ee277e7597713d7b74131789f6`）；仓库另有最新正式 Release v1.73，它来自 `backup/phase-1a-final` commit `34efc5bba3e443ae6dd738691bec8ddc46027c8f`，不是 main 集成分支。PR #71–#74 均不包含在当前 main 或该 v1.73 备份 Release 中。
- JVM 测试 / GitHub Actions 成功只代表自动化测试与构建通过，不等同于真实 Android 设备验收。
- 本阶段不执行远程 Provider 规则：没有配置生产签名公钥或远程 host allowlist，默认拒绝所有规则。

## PR 与 CI 记录

| 步骤 | PR / 分支 | 最终 HEAD | Actions | 当前范围 |
|---|---|---|---|---|
| 1. Provider 合约 | [#71](https://github.com/WuLinLee/MusicMeta/pull/71) / refactor/phase-3-provider-contract | b9cfc66730c6d29ec874cd52d6dcc43b25af3bdb | [Run #1027 Success](https://github.com/WuLinLee/MusicMeta/actions/runs/47264973733) | 能力接口、描述符、精确注册表、Cookie 和请求字符串脱敏；零运行时改动 |
| 2. 内置 Provider 适配器 | [#72](https://github.com/WuLinLee/MusicMeta/pull/72) / refactor/phase-3-builtin-adapters | 99f027c72fcc09ef37f3bb0dc56a6b668f6d94d5 | [Run #1030 Success](https://github.com/WuLinLee/MusicMeta/actions/runs/47278343455) | GD Studio / hi.cn typed adapters、ProviderRegistry 路由、兼容门面、适配器测试 |
| 3. 声明式 JSON 安全门 | [#73](https://github.com/WuLinLee/MusicMeta/pull/73) / refactor/phase-3-declarative-rules | 474ca4f62887e5a7c0c1567df540bbf92f586727 | 待补最终 HEAD 对应的 Actions 结果 | ECDSA 签名、精确 schema、HTTPS host allowlist、参数/响应白名单、revision 防回滚 |
| 4. 设置与文档收尾 | [#74](https://github.com/WuLinLee/MusicMeta/pull/74) / docs/phase-3-closeout | 实施提交 18273ab9891728fc2a1b93f97300860a0497901c | [Run #1038 Success](https://github.com/WuLinLee/MusicMeta/actions/runs/47279496586) | 设置页只读能力说明、真机回归清单、项目文档和阶段快照 |

PR #71 的 Artifacts：
- [MusicMeta-v1.72-debug](https://github.com/WuLinLee/MusicMeta/actions/runs/47264973733/artifacts/15807479942)（13,449,887 bytes）。
- [MusicMeta-v1.72 Release-build artifact](https://github.com/WuLinLee/MusicMeta/actions/runs/47264973733/artifacts/15807559663)（11,122,458 bytes；不是正式 Release）。

PR #73 的 Artifacts：
- [MusicMeta-v1.72-debug](https://github.com/WuLinLee/MusicMeta/actions/runs/47279294137/artifacts/15814368928)（13,470,048 bytes）。
- [MusicMeta-v1.72 Release-build artifact](https://github.com/WuLinLee/MusicMeta/actions/runs/47279294137/artifacts/15814314156)（11,138,577 bytes；不是正式 Release）。

PR #74 实施提交的 Artifacts：
- [MusicMeta-v1.72-debug](https://github.com/WuLinLee/MusicMeta/actions/runs/47279496586/artifacts/15815335711)（13,473,904 bytes）。
- [MusicMeta-v1.72 Release-build artifact](https://github.com/WuLinLee/MusicMeta/actions/runs/47279496586/artifacts/15814437213)（11,142,099 bytes；不是正式 Release）。

PR #72 的 Artifacts：
- [MusicMeta-v1.72-debug](https://github.com/WuLinLee/MusicMeta/actions/runs/47278343455/artifacts/15814153176)（13,453,025 bytes）。
- [MusicMeta-v1.72 Release-build artifact](https://github.com/WuLinLee/MusicMeta/actions/runs/47278343455/artifacts/15814407796)（11,123,324 bytes；不是正式 Release）。

两组工件在检查时均显示未过期。最终下载期限以 Actions Artifact 页面为准。PR #73 / #74 的上述工件也均显示未过期，预期保留至 2027-01-03 UTC。工作流发布步骤对这些非 main 分支均跳过，没有发布正式版。

## Phase 3 已建立的架构

### Built-in Provider

- MusicSourceProvider 只表示 Provider 身份 / 描述符；Search、URL、Cover、Lyrics 是可组合能力，不强迫每个 Provider 处理 Playlist。
- ProviderRegistry 按 Provider ID + 规范平台 ID 精确路由，不存在默认源、未知平台替代或跨 Provider 自动 fallback。
- GD Studio、hi.cn 使用独立适配器；现有 HTTP 网络核心在本轮作为兼容引擎保留，避免重写签名、Cookie warm-up、错误分类、缓存、重试、候选匹配与诊断链路。
- FlacMusicProvider 暂时保留为旧 ViewModel / Repository 接口的兼容门面；后续可以在单独的、具备回归证据的 PR 中移除，不在本阶段扩大范围。
- PublicPlaylistProvider 继续独立承担网易云公开歌单和红心歌单分页 / 曲目顺序处理。

### Behavior invariants

- GD Studio 平台为 NetEase、Kuwo、JOOX、Bilibili；hi.cn 为 NetEase、Kuwo。hi.cn 请求 NetEase 当前使用 `myhkw + type=wy`，通过 `media_id/time/sign` 解析地址与歌词；候选内部保留 `wyy` 兼容别名。当前新版 `myhkw` 仅支持 MP3，旧酷我仍支持 FLAC，不自动降级。
- GD Studio 不接收 WebView Cookie；hi.cn Cookie 仍可选。
- GD Studio direct → Otter 同服务路径、429 / API business error stop、公共 5xx 限制和签名参数继续交给旧网络核心。
- hi.cn SafeLine 468 与 HTTP 401 / 403 分开分类，5xx 单次重试、同平台最多三个匹配候选规则继续保留。
- 下载 URL 缓存键、搜索缓存、SharedPreferences 偏好键、RecentOperationTrace、ErrorReportSummary 脱敏格式不在 Provider 适配器层改写。
- hi.cn 缺封面时的历史 GD Studio artwork-only 补图保持在封面路径，不表示试听或下载音频 fallback。
- 歌词来源优先级、网易云歌单数据源与排序不变。

### Declarative rules

- 本地验证器只接受签名 envelope 与受限 JSON payload；先验签，再解析。
- 默认没有生产公钥及主机白名单，所以任何远程规则均不被接受。
- 即使以后注入信任配置，通过校验的规则也只是惰性数据，不是 MusicSourceProvider，不会自动注册到 ProviderRegistry。
- 本阶段没有远程规则下载器、网络执行器、模板求值、脚本运行时或动态类加载。
- 允许的输入值来源仅 keyword、platform、song_id、quality；Cookie、Token、SAF URI、歌单 ID、本地路径、任意 HTTP headers 和执行代码不在 schema 中。
- 仅允许 HTTPS 精确 host allowlist、固定 HTTP method、参数名称白名单、固定响应映射、尺寸上限与单调版本存储。
- 不复制 MusicFree 等 GPL / AGPL 项目的代码，也不移植其远程 JavaScript 插件模型。

## 真机回归状态

完整逐项清单见 [Phase 3 音源 Provider 真机回归验收清单](phase-3-device-regression-checklist.md)。当前没有本轮真实 Android 设备实测结果，因此所有设备项均保持“未验证”。

应至少验证：
1. 用户选择的 backend、平台、质量分别保存，重启应用后不互相覆盖。
2. GD Studio 四个平台搜索 / 试听 / 下载 / 封面 / 歌词路径及 Cookie 隔离。
3. hi.cn 网易云 `myhkw + type=wy`（内部 `wyy` 兼容别名）与 `media_id/time/sign`、Kuwo、无 Cookie、可选 Cookie、468、401/403、5xx 单次重试和同平台最多三候选；新版 `myhkw` 选 FLAC 明确报错，酷我 FLAC 继续可用。
4. URL / 搜索缓存、候选标记、错误摘要与最近操作轨迹脱敏。
5. 歌词、封面补全及独立 PublicPlaylistProvider 行为。
6. 设置页显示能力与描述符一致，且不更改用户选择。
7. 远程规则默认关闭；签名 / schema / host / revision 安全门通过单元测试，但设备运行中没有远程规则执行入口。

测试者需记录设备型号、SoC、Android/API、APK package ID、安装包 SHA、Actions Run、网络环境和日期。不能仅凭 CI 成功标记真机通过。

## 不属于本阶段的事项

- PR #71–#74 不合并、不关闭，分支不删除。PR #73 的最终测试提交和 PR #74 当前实施提交均已有对应 PR Actions Success；收尾文档快照提交仍须以其自身最终 HEAD 的 CI 结果为准。
- 不创建正式 Release，不覆盖现有 v1.73 Phase 1A 备份 Release 或历史 v1.72 Release。
- 不改 versionName / versionCode、包名、签名配置或发布策略。
- 不启用远程源、不配置生产信任根、不允许远程执行。
- 不更改音源偏好、平台、音质、Cookie、搜索 / 下载缓存、歌单数据或 SAF 授权。
- Phase 4 后台下载任务未在此处实施；仍需独立规划、分步开发与真机验收。
