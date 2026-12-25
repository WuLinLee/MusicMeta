# Phase 3 — 音源 Provider 插件化架构

> 本文对应 PR #71，基线为 Phase 2 收尾分支 `docs/phase-2-closeout` 的精确 HEAD
> `3ae46ffe1bc75c2d6723eda1b09d57cb20920484`。
>
> PR #71 只增加内置 Provider 契约、能力描述、精确注册表与单元测试；不注册实际适配器、不替换现有 DataSource、不改变任何运行时路由、请求、缓存、用户设置或诊断行为。

## 1. 已核对的当前源码边界

本次从上述基线直接读取了以下源码：

- `FlacMusicProvider.kt`
- `GdStudioApiClient.kt`
- `MusicSourceConfig.kt`
- `PublicPlaylistProvider.kt`
- `MusicSearchRepository.kt`
- `DownloadUrlRepository.kt`
- `DownloadMetadataRepository.kt`
- `PlaybackLyricsRepository.kt`
- `PlaybackCoverRepository.kt`

### 1.1 当前 Provider 门面与独立歌单边界

`FlacMusicProvider` 目前同时实现：

- `MusicSearchDataSource`
- `SourceLyricsDataSource`
- `SelectedSourceCoverDataSource`
- `DownloadUrlDataSource`

其中通过 `backend` 参数区分 GD Studio 与 hi.cn。它仍是当前运行时门面；PR #71 不拆它，也不更换任何调用点。

`PublicPlaylistProvider` 单独实现 `PlaylistDataSource`，负责网易云公开歌单与红心歌单。它按网易云 `trackIds` 重建原始顺序、分页和补齐曲目详情。GD Studio API 本身没有在当前源码中提供歌单接口。

因此，新 `MusicSourceProvider` 不包含 `getPlaylist` / `loadPlaylist` 方法。搜索、试听 URL、下载 URL、封面与歌词是可选的曲目能力；歌单加载继续属于独立的 `PlaylistDataSource` 边界。

### 1.2 现有 Repository 边界

| 当前边界 | 职责 | Provider 插件化后的方向 |
|---|---|---|
| `MusicSearchRepository` / `MusicSearchDataSource` | 当前选定 backend / platform 的搜索；28 秒请求上限 | 面向 `MusicSearchProvider` 能力接口 |
| `DownloadUrlRepository` / `DownloadUrlDataSource` | 为用户已选定的候选解析 URL；清理同源 URL 缓存 | 面向 `MusicUrlProvider`，不增加超时或跨 Provider fallback |
| `DownloadMetadataRepository` | 通用曲目信息资源与精确候选的源歌词分开处理 | 通用 Metadata Provider 与音源 Provider 分离 |
| `PlaybackLyricsRepository` | NetEase 歌词填充、已选来源歌词、LRCLIB 原词回退 | 歌词来源保持独立，不把 NetEase/LRCLIB 变成音频 Provider |
| `PlaybackCoverRepository` | 已选来源封面后，再使用独立 Metadata Cover 来源 | 封面能力与 Metadata Cover fallback 显式区分 |
| `PublicPlaylistProvider` | 网易云公开 / 红心歌单 | 独立保留，不纳入每个音源 Provider 的强制接口 |

源码中还有一个需在 PR #72 明确隔离的历史细节：`FlacMusicProvider.resolveCoverUrl` 在候选本身没有封面时，会按 GD Studio 的可用平台规则尝试封面查询；它属于封面补全，不是试听或下载 URL 路由。PR #71 不改变此行为。PR #72 拆分时必须把这条既有封面补全路径显式放入独立 Metadata Cover 边界，不能让音频 Provider 的错误处理或 URL 解析发生跨源回退，也不能悄悄删除当前封面补全语义。

## 2. 两个现有 Provider 的真实行为契约

### 2.1 GD Studio

稳定 Provider ID 使用现有 backend 值 `gdstudio`。其当前可见平台来自 `MusicSourceConfig.gdStudioPlatforms`：

| 规范平台 ID | 显示名称 |
|---|---|
| `netease` | 网易云 |
| `kuwo` | 酷我 |
| `joox` | JOOX |
| `bilibili` | Bilibili |

当前 `GdStudioApiClient` 的网络顺序和失败行为必须在 PR #72 原样保留：

1. 每个操作先请求 GD Studio 公共 API 直连 `music-api.gdstudio.xyz/api.php`。
2. 可回退到 Otter Music 的公开代理 `otter-music.pages.dev/music-api`；这是同一 GD Studio 请求的网络路径 fallback，不是切换音源 Provider。
3. 只有符合既有条件时才进入旧签名端点 `music.gdstudio.xyz` / `music.gdstudio.org`。
4. HTTP 429 / rate limit 必须停止，不请求 Otter。
5. 公共 API 返回业务错误也必须停止，不把 API 业务错误伪装为网络故障。
6. 公共路由遇到 5xx 时允许直连 → Otter 路径继续尝试；若公共路由链出现 5xx，最终不得再回退旧签名端点。下一个独立操作仍重新从直连开始。
7. 没有本地熔断器、冷却机制或本地 45 次请求限流。不得在 Provider 抽象层新增这些控制。
8. 旧签名请求使用实时 server-time 前缀与 player.js 版本；401 只在签名输入确实变化时额外重试一次。
9. `RecentOperationTrace` 记录直连 / Otter / 签名路线和脱敏结果；诊断不包含搜索关键词、曲目 ID 或签名值。

GD Studio 不使用 hi.cn 的 WebView Cookie；契约描述为 `ProviderSessionPolicy.NONE`。

### 2.2 hi.cn

稳定 Provider ID 使用现有 backend 值 `flac`，上游主页为 `https://flac.music.hi.cn/`。当前规范平台来自 `MusicSourceConfig.flacSitePlatforms`：

| 规范平台 ID | 搜索请求 `platform` | 搜索请求 `type` | 候选内部平台 | 显示名称 |
|---|---|---|---|---|
| `netease` | `myhkw` | `wy` | `wyy`（兼容别名） | 网易云 |
| `kuwo` | `kuwo` | 无 | `kuwo` | 酷我 |

`myhkw` / `type=wy` 是 hi.cn 上游协议字段，不是新的内部音源；候选内部仍保留 `wyy` 兼容别名，规范平台仍是 `netease`。不能把 `myhkw` 或 `wyy` 暴露成第二个音源，也不能把 hi.cn 的 `kuwo` 发送给 GD Studio 以外的默认平台。新注册表只接收规范平台 ID；旧别名仍由原 `MusicSourceConfig` 边界规范化。下载地址与歌词请求必须使用搜索返回的 `media_id`（旧酷我回退数字 ID）；缺少新版 `media_id` 时提示重新搜索，不发送数字 ID。

必须保留：

- Cookie **可选**。缺少 Cookie 本身不等于必须验证；首页 Cookie warm-up 是 best-effort，AJAX 响应才决定是否遇到验证。
- `sl-session` 与 `sl_jwt_session` 用于诊断是否完整；`sl_jwt_sign=` 的空值仍是有效 Cookie 值。错误报告只记录“未提供 / 不完整 / 完整”，不记录值。
- HTTP 468 独立识别为 SafeLine 挑战；HTTP 401 / 403 作为认证拒绝；503 等 5xx 保留原有单次短暂重试。
- API 业务码和 HTTP 状态码分开识别；SafeLine 页面与普通 HTML 页面分开识别。
- URL 解析可在同一平台内刷新候选并最多尝试 3 个匹配候选；候选标题需规范化精确匹配，歌手需兼容匹配。不得跨平台，也不得切换到 GD Studio。
- 下载 URL 缓存键包含平台、歌曲 ID、上游平台（`upstreamPlatform`）、上游媒体 ID（`upstreamMediaId`）、格式、码率、时间与 sign；TTL 仍为 50 分钟。
- `RecentOperationTrace` / `ErrorReportSummary` 的脱敏与错误摘要格式须保持稳定。

hi.cn 会话声明为 `ProviderSessionPolicy.OPTIONAL_WEBVIEW_COOKIE`，不是强制登录。

### 2.3 音质声明与上游映射

两个 Provider 当前路径都接受用户选择的 FLAC 与 MP3 128 / 320。它们的上游参数不同，必须由具体适配器转换，不能把某家上游的码值复用给另一家：

| 用户可见质量 | GD Studio | hi.cn |
|---|---|---|
| FLAC | `br=999` | `format=flac, bitrate=2000`（当前仅旧酷我可用；新版 myhkw 网易云返回“仅支持 MP3 音频”） |
| MP3 320 | `br=320` | `format=mp3, bitrate=320` |
| MP3 128 | `br=128` | `format=mp3, bitrate=128` |

新契约的 `ProviderAudioQuality` 表达用户可选质量；上游参数映射不放进全局 UI 或注册表。解析结果是否真的提供该质量仍以所选 Provider 的实际响应为准，不做自动降级或跨源补偿。hi.cn 仍声明 FLAC 能力，因为酷我旧协议仍支持；新版 `myhkw` 网易云请求 FLAC 时必须明确报错，不能静默改为 MP3。

## 3. 设置、缓存、诊断与用户数据不变量

PR #71 只读取并描述当前设置，不更改任何偏好键或缓存键：

- `MusicSourceConfig.DEFAULT_BACKEND` 仍为 `gdstudio`；`DEFAULT_PLATFORM` 仍为 `netease`。
- `platformPreferenceKey(gdstudio)` 仍为 `source_platform_gdstudio`；hi.cn 仍为 `source_platform_flac`。
- `wyy` 是旧版 NetEase platform alias，由原 `MusicSourceConfig` 规范化；注册表本身不会扩展别名。
- 搜索缓存仍包含 backend + platform + keyword；GD Studio / hi.cn 的 URL 与响应缓存保持原位置和原键。
- `DownloadUrlRepository` 不添加超时、跨源重试或默认 Provider 回退。
- `RecentOperationTrace`、`safeOperationFailureResult`、`formatFlacSiteApiError` 与 `ErrorReportSummary` 的脱敏和展示格式不由 Provider descriptor 改写。
- SAF URI、歌单内容、Cookie、Token、下载路径与 SharedPreferences 值不是 Provider 能力描述的一部分。

## 4. PR #71 新契约

新增 `MusicSourceProvider.kt`，只定义接口和静态描述，不注册任何实际网络适配器。

### 4.1 能力接口可组合

- `MusicSourceProvider`：只要求 `descriptor`，不要求实现歌单或任何特定曲目功能。
- `MusicSearchProvider`：可选搜索能力。
- `MusicUrlProvider`：按 `PREVIEW` / `DOWNLOAD` 用途解析 URL，并支持按原请求清理缓存。
- `MusicCoverProvider`：可选封面 URL 能力。
- `MusicLyricsProvider`：可选歌词能力。

Descriptor 中声明 `SEARCH`、`PREVIEW_URL`、`DOWNLOAD_URL`、`COVER_URL`、`LYRICS`。注册表会校验声明的能力与对应 Kotlin 接口是否一致。没有声明某项能力的 Provider 不需要实现该接口。

### 4.2 ProviderDescriptor 字段

- 稳定 `id` / 显示名称。
- 支持平台列表（规范小写 ID 与显示名称）。
- 支持的用户音质集合；具体 API 参数由适配器处理。
- 能力集合。
- 会话策略：无会话、可选 WebView Cookie、必需 WebView Cookie。
- 来源归属：上游名称、主页、API host 列表、商业使用状态和使用提示。

GD Studio 与 hi.cn 的商业授权范围在当前源码中没有得到可证明的许可结论，因此 catalog 将它们标记为 `UNVERIFIED`，并明确提示默认按非商业用途处理；不把这一提示误写成上游已授予或已验证的许可证。

### 4.3 ProviderRegistry 精确路由

`ProviderRegistry` 以 Provider ID 建唯一索引，并以 Provider ID + platform ID 做精确查询：

- 未知 Provider 返回 null / `require` 失败；不会默认回退到 GD Studio 或 hi.cn。
- 不支持的平台返回 null；例如 `flac + joox` 不会改路由到 GD Studio。
- 注册表仅做 ID 大小写规范化，不把 `wyy` 自动变成 `netease`；旧 alias 留在现有配置边界。
- 重复 Provider ID 或“声明能力但没有对应接口”的注册项会 fail-fast。
- PR #71 不创建真实网络 Provider 实例；PR #72 才把内置适配器注册进来。

### 4.4 会话 Cookie 隔离

`ProviderSessionContext` 不是 data class；Cookie 不参与生成的 `toString`，日志字符串固定为 `[REDACTED]`。只有 descriptor 声明可选 / 必需 WebView Cookie 的内置 Provider 才能从上下文读取该值；GD Studio 的 `NONE` 策略得到 null。

`ProviderSearchRequest`、`ProviderUrlRequest`、`ProviderCoverRequest` 与 `ProviderLyricsRequest` 也覆盖 `toString`：不输出搜索词、User-Agent、完整歌曲对象、hi.cn `sign` / `time` 或 Cookie。意外记录请求对象时不应把上游签名或用户会话写进日志。

此会话对象只服务于未来的内置 Kotlin 适配器。PR #73 的远程规则引擎只接收经过筛选的普通请求参数 / 响应映射，不会取得 `ProviderSessionContext`，也不能读取或外传 Cookie、Token、SAF URI、歌单数据。

## 5. 远程规则安全边界（Phase 3 第 3 步）

远程 Provider 不是 Kotlin `MusicSourceProvider` 实例，也不加载远程类。PR #73 只允许受约束声明式 JSON：

- 可信 Ed25519 / ECDSA 签名验签，验签失败拒绝。
- 仅 HTTPS + host allowlist；参数名白名单；响应体积、连接 / 读取超时和重定向次数上限。
- Cookie 不跨 host，也不暴露给规则模板；不向规则提供用户 Cookie、Token、SAF URI、歌单或本地路径。
- 规则版本单调升级；阻止降级覆盖；校验失败仅回退到已验证的内置 Provider。
- 默认和永久禁止远程 JS、DEX、脚本、动态类加载或任意可执行代码。MusicFree 仅供研究接口契约思路；不复制任何 GPL / AGPL 代码，也不移植其远程可执行插件模型。

## 6. 分步实施顺序与验收

| 步骤 | PR / 分支 | 范围 | 必须保持的行为 |
|---|---|---|---|
| 1 | #71 `refactor/phase-3-provider-contract` | 本文、接口、descriptor、注册表、单测 | 零运行时改动；当前门面和所有设置 / 缓存 / 诊断不动 |
| 2 | #72 `refactor/phase-3-builtin-adapters` | 拆分 GD Studio / hi.cn 内置适配器；Repositories 面向能力接口 | 两 Provider 规则 100% 等价；无跨 Provider / 平台路由；同平台最多 3 候选重试 |
| 3 | #73 `refactor/phase-3-declarative-rules` | 本地 JSON 解析、签名、白名单、隐私与回滚校验 | 无远程可执行代码；未验证规则绝不生效 |
| 4 | #74 `docs/phase-3-closeout` | 设置页能力展示、文档、分支快照、真机清单 | 不更改用户选中的 backend / platform / quality / Cookie |

每一步都必须使用对应最终 HEAD 的 GitHub Actions PR Run 核验 JVM tests、Debug / Release、APK 签名 / 元数据与 Artifacts。CI 不等于真机验收。

PR #71 的测试覆盖：

- GD Studio 与 hi.cn 的平台清单、质量、能力和 session policy。
- 精确 Provider + platform 查询；不支持的平台不回退。
- search-only provider 无需 Playlist 方法。
- 重复 ID 和能力接口不匹配 fail-fast。
- GD Studio 不接收 WebView Cookie；hi.cn 可选接收，错误字符串不泄露 Cookie。
- 短时签名音频 URL 的 `toString` 脱敏。

## 7. PR #71 本步明确不做的事

- 不更改 `FlacMusicProvider`、`GdStudioApiClient`、`MusicSourceConfig` 或任何已有 Repository 的方法体。
- 不改变 SharedPreferences 键、缓存键、用户默认服务 / 平台 / 音质。
- 不修改 `PublicPlaylistProvider`、网易云歌单 / 红心歌单分页、顺序或数据语义。
- 不改变 Provider 网络请求、Cookie warm-up、Otter fallback、签名、HTTP / SafeLine 错误分类、重试次数、速率限制或 RecentOperationTrace。
- 不执行任何远程规则；本 PR 没有远程下载、动态配置、脚本或代码执行路径。


---

## PR #72 — 内置 Provider 适配器与兼容门面

PR #72 从 PR #71 的精确 HEAD `b9cfc66730c6d29ec874cd52d6dcc43b25af3bdb` 继续。

### 运行时路由

- 新增 `GdStudioMusicProvider` 与 `HiCnMusicProvider`，分别实现搜索、音频 URL、封面和歌词能力接口。
- `ProviderRegistry` 现在注册这两个内置适配器；每次操作先按当前选定的 Provider ID + 规范平台 ID 精确路由。
- GD Studio 适配器拒绝非 `gd:<platform>` 曲目；hi.cn 适配器拒绝 GD Studio 曲目，并仅接受网易云 / 酷我。
- GD Studio 的 session policy 为 NONE；即使调用方提供 Cookie，适配器也不会把它传给旧实现。hi.cn 仍允许可选 WebView Cookie。
- 试听和下载通过相同 URL 能力接口区分用途；音质由适配器转换为现有音源实现可识别的 FLAC / MP3 值。
- `FlacMusicProvider` 保留为当前 ViewModel / Repository 的兼容门面，内部只做 ProviderRegistry 路由；旧 Repository 接口、偏好键和调用签名暂不变化。

### 旧网络实现的保留边界

为了避免“重构”本身更改真实网络行为，PR #72 将原 `FlacMusicProvider` 网络实现原样保留为内部兼容引擎。适配器通过一个窄接口委托它，不复制或重写网络客户端。因此，hi.cn Cookie warm-up / Set-Cookie 合并 / SafeLine 468 / 401-403 / 单次 5xx retry / 同平台最多三个候选，以及 GD Studio 直连 → Otter → 符合条件的签名端点、429 / API 业务错误停止规则、实时签名输入、缓存和 RecentOperationTrace 均继续由原实现负责。

hi.cn 歌曲缺少封面时原有的 GD Studio artwork-only 查询仍保留在封面路径；这不是试听或下载地址回退，不会改变选中的音频 Provider。歌词原有补齐语义也继续保留。网易云公开 / 红心歌单仍由独立 `PublicPlaylistProvider` 处理，不进入 ProviderRegistry。

### 验收边界

新增适配器单测验证选中服务、平台门禁、Cookie 隔离、音质映射、结果来源标记和失败不跨源。旧网络相关测试继续验证具体 HTTP 行为。CI 只证明 JVM 测试与 APK 构建通过；实际上游服务状态、WebView challenge 和设备播放仍需要 Android 真机验证。


---

## PR #73 — 签名 JSON 规则校验（不执行）

PR #73 从 #72 的最终候选提交继续。此步骤只增加本地 envelope / JSON 校验器和版本存储，不增加规则下载、HTTP 执行或远程 Provider 注册。

### 安全边界

- Envelope 仅接受 `keyId`、Base64 payload 和 Base64 signature 三个字段；验签算法为 ECDSA + SHA-256。生产构造默认没有内置信任公钥，空 keyring 会拒绝全部签名。
- 签名覆盖 payload 的原始 UTF-8 字节；先验签，再解析 JSON。验签失败不解析、不写入版本状态。
- Payload、操作、参数、响应映射都采用 exact-key schema；未知字段拒绝，因此 `javascript`、`headers`、`script` 等额外属性不能混入。
- Endpoint 只允许 HTTPS、精确匹配的 lowercase host allowlist、默认 HTTPS 端口；拒绝 user-info、query、fragment、路径回退段与非允许 host。
- HTTP 方法限制为 GET / POST；参数名和取值来源均为枚举白名单。允许来源只有 keyword、platform、song_id、quality；没有 Cookie、Token、签名头、SAF URI、本地路径、歌单 ID 或任意头部模板。
- 响应字段映射只允许固定字段名到最多 6 层 JSON object key 的路径；不允许 JSONPath 表达式、数组脚本、代码或任意转换函数。
- JSON envelope 最大 64 KiB、payload 最大 48 KiB、平台最多 12、操作最多 5、每操作参数最多 12；预留的未来网络策略上限为响应 256 KiB、连接 5 秒、读取 10 秒、重定向 0 次。当前没有网络 executor，因此这些值只是不可由远程规则放宽的上限。
- SharedPreferences 只保存 ruleId 对应的单调 revision 和 payload SHA-256。revision 降低拒绝；同 revision 不同 payload 拒绝；相同 revision + 相同 digest 幂等接受；持久化损坏时 fail closed。
- `VerifiedRemoteProviderRule` 只是惰性数据模型，不实现 `MusicSourceProvider`，不会被放入 `ProviderRegistry`。没有远程规则动态执行、反射、ClassLoader、JS / DEX 或脚本入口。

### 默认状态

本仓库目前没有配置远程规则签名公钥或远程 API host allowlist，因此生产默认无法接受任何远程规则。新解析器由测试注入临时 P-256 ECDSA 密钥与示例 host，仅用于验证验签、结构校验、白名单和回滚逻辑，不是生产信任根。
