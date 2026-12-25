# Phase 3 音源 Provider 真机回归验收清单

> 状态：**待真实 Android 设备验收**。Phase 3 的 JVM 测试和 GitHub Actions 只验证代码层契约、单元测试与 APK 构建，不代表上游 API 当前可用，也不代表 Android 真机功能已通过。本表中所有设备项初始均为“未验证”。

## 1. 设备与构建记录

| 项目 | 实测记录 |
|---|---|
| 设备型号 / SoC | 待填写 |
| Android 版本 / API | 待填写 |
| MusicMeta APK 版本 / package ID | 待填写 |
| 安装包对应 commit SHA | 待填写 |
| GitHub Actions Run | 待填写 |
| 网络环境 / DNS / VPN | 待填写 |
| 当前音源服务 / 平台 / 音质 | 待填写 |
| 测试日期 | 待填写 |

## 2. 用户选择与配置保留

| 状态 | 测试项 | 操作步骤 | 预期结果 | 实测结果 |
|---|---|---|---|---|
| ☐ 待验收 | 默认设置 | 首次安装后进入下载与音源设置 | 默认仍为 GD Studio + 网易云；音质沿用现有默认值 | 未验证 |
| ☐ 待验收 | 独立平台偏好 | 分别为 GD Studio、hi.cn 选择不同平台后重启应用 | source_platform_gdstudio 与 source_platform_flac 独立保存，不相互覆盖 | 未验证 |
| ☐ 待验收 | 旧平台别名 | 用升级前已保存的旧 wyy 偏好启动 | 仍在原配置边界规范化为 NetEase；不把 wyy 变成新平台或新 Provider | 未验证 |
| ☐ 待验收 | 音质偏好 | 分别切换 FLAC、MP3 320、MP3 128 并重启 | 偏好保留；实际能否返回该音质以源响应为准，不自动降级或切源 | 未验证 |
| ☐ 待验收 | 设置能力展示 | 打开设置页查看内置音源能力 | 展示内容与描述符一致；仅展示，不更改当前服务、平台、音质或 Cookie | 未验证 |

## 3. GD Studio 内置适配器

| 状态 | 测试项 | 操作步骤 | 预期结果 | 实测结果 |
|---|---|---|---|---|
| ☐ 待验收 | 网易云搜索 | 选择 GD Studio / 网易云并搜索公开歌曲 | 搜索只发往 GD Studio；候选 platform 带 gd: 来源标记 | 未验证 |
| ☐ 待验收 | 酷我搜索 | 选择 GD Studio / 酷我并搜索 | 使用 GD Studio 的 Kuwo 平台，不误入 hi.cn | 未验证 |
| ☐ 待验收 | JOOX 搜索 | 选择 GD Studio / JOOX 并搜索 | 仅 GD Studio 接收 JOOX 请求 | 未验证 |
| ☐ 待验收 | Bilibili 搜索 | 选择 GD Studio / Bilibili 并搜索 | 仅 GD Studio 接收 Bilibili 请求 | 未验证 |
| ☐ 待验收 | 试听与下载 | 分别解析试听和下载地址 | 保持当前 GD Studio br=999/320/128 映射，不把 Cookie 发送给 GD Studio | 未验证 |
| ☐ 待验收 | 封面与歌词 | 选取有对应资料的候选 | 封面、歌词请求仍在 GD Studio 范围；不触发 hi.cn 音频回退 | 未验证 |
| ☐ 待验收 | 公共 API 路由 | 在可控环境模拟直连故障 / 429 / API 业务错误 / 5xx | 直连 → Otter 规则保持；429 与业务错误按原规则停止；公共 5xx 不再转旧签名端点；下一操作仍从直连开始 | 未验证 |
| ☐ 待验收 | Cookie 隔离 | 在应用 WebView 产生 hi.cn Cookie 后请求 GD Studio | GD Studio 请求不带 hi.cn WebView Cookie | 未验证 |
| ☐ 待验收 | 请求频率 | 正常连续搜索和切歌，检查轨迹 | 不出现新加的本地 45 次限制、熔断器或冷却时间 | 未验证 |

## 4. hi.cn 内置适配器

| 状态 | 测试项 | 操作步骤 | 预期结果 | 实测结果 |
|---|---|---|---|---|
| ☐ 待验收 | 网易云映射 | 选择 hi.cn / 网易云并搜索 | UI / Registry 使用 netease，hi.cn 搜索请求使用 `platform=myhkw&type=wy`，候选内部平台保留 `wyy` 兼容别名并携带 `media_id/time/sign` | 未验证 |
| ☐ 待验收 | 酷我搜索 | 选择 hi.cn / 酷我并搜索 | hi.cn 请求使用 kuwo，不得发送给 GD Studio | 未验证 |
| ☐ 待验收 | Cookie 可选 | 清空 WebView Cookie 后尝试一次正常搜索 | 不因为 Cookie 缺失就预先阻止 AJAX；由真实 HTTP / API 响应决定 | 未验证 |
| ☐ 待验收 | 首页 warm-up | 在 WebView 有会话时打开站点，再搜索 | warm-up best-effort；正确合并 Set-Cookie，空值 Cookie 仍被保留 | 未验证 |
| ☐ 待验收 | SafeLine 468 | 使用上游明确返回的挑战状态测试 | 单独识别访问挑战并提示网页完成验证；不尝试破解或绕过 | 未验证 |
| ☐ 待验收 | 401 / 403 | 使用可控拒绝响应测试 | 与 468 分开分类为认证拒绝；诊断不泄露 Cookie | 未验证 |
| ☐ 待验收 | 5xx 重试 | 使用可控服务端 5xx 响应 | 保留一次短暂重试，不无限重试 | 未验证 |
| ☐ 待验收 | 业务 API 错误 | 用可控 HTTP 2xx + 非成功 API code 测试 | 与 HTTP 错误和 SafeLine 挑战分开报告 | 未验证 |
| ☐ 待验收 | 同平台候选刷新 | 选取有失效直链的测试候选并重新解析 | 只在同一平台刷新，曲名规范化精确匹配、歌手兼容匹配，最多尝试 3 个候选 | 未验证 |
| ☐ 待验收 | 不跨平台 / Provider | 在平台不支持或候选来源标记不匹配时解析 | 显式失败，不改成另一平台或另一服务 | 未验证 |
| ☐ 待验收 | URL 缓存失效 | 使用测试候选请求同一地址并触发失效 | 缓存键包含平台、歌曲 ID、`upstreamPlatform`、`upstreamMediaId`、格式、码率、time、sign；只失效该条目，TTL 仍为 50 分钟 | 未验证 |

## 5. 封面、歌词与歌单边界

| 状态 | 测试项 | 操作步骤 | 预期结果 | 实测结果 |
|---|---|---|---|---|
| ☐ 待验收 | hi.cn 候选自带封面 | 播放封面 URL 有效的 hi.cn 候选 | 使用候选封面，不额外查询音频地址 | 未验证 |
| ☐ 待验收 | hi.cn 缺失封面 | 选择没有封面 URL / coverId 的 hi.cn 候选 | 保留历史封面补全语义；只补封面，不切换试听 / 下载源 | 未验证 |
| ☐ 待验收 | GD 歌词 | 播放或下载 GD Studio 候选 | 继续使用 GD Studio lyricId / 原有歌词缓存 | 未验证 |
| ☐ 待验收 | hi.cn 歌词 | 播放或下载 hi.cn 候选 | 新版 myhkw 使用 `platform=myhkw&songid=<media_id>&time&sign`，旧酷我使用 `platform=kuwo&songid=<数字 ID>&time&sign`；可用时按旧逻辑补齐翻译 | 未验证 |
| ☐ 待验收 | 独立歌单 Provider | 导入公开歌单及红心歌单并翻页 | PublicPlaylistProvider 仍独立工作；曲目 ID 顺序、重复项、分页和缺失详情回退不变 | 未验证 |
| ☐ 待验收 | 歌词来源优先级 | 对照在线预览和下载歌词 | NetEase / 所选来源 / LRCLIB 与 Metadata 各自原优先级保持，不误变成音频 Provider | 未验证 |

## 6. 诊断与隐私

| 状态 | 测试项 | 操作步骤 | 预期结果 | 实测结果 |
|---|---|---|---|---|
| ☐ 待验收 | RecentOperationTrace | 分别执行搜索、试听地址和下载地址请求 | Provider、平台、操作、路线、结果均正确；不记录 Cookie、搜索词、签名 URL | 未验证 |
| ☐ 待验收 | ErrorReportSummary | 触发网络错误、无效候选和验证挑战，复制错误摘要 | 旧字段结构和脱敏继续有效；不暴露 Cookie、Token、hi.cn sign/time 或完整签名 URL | 未验证 |
| ☐ 待验收 | 请求对象脱敏 | 在 Debug 检查请求对象字符串 | keyword、User-Agent、曲目 ID、time/sign、Cookie 均为省略或脱敏值 | 未验证 |
| ☐ 待验收 | 上游授权提示 | 查看 Provider 说明 / 设置 | 商业授权状态明确标记未核实，不误称上游已授予商用许可 | 未验证 |

## 7. 声明式远程规则（当前默认关闭）

| 状态 | 测试项 | 操作步骤 | 预期结果 | 实测结果 |
|---|---|---|---|---|
| ☐ 待验收 | 默认拒绝 | 使用未配置公钥 / host allowlist 的默认 parser | 所有远程规则被拒绝；内置 Provider 仍是唯一有效数据源 | 未验证 |
| ☐ 待验收 | 有效签名 | 单元测试或受控测试密钥签发规则 | 仅生成惰性描述对象；不注册 Provider、不发请求 | 未验证 |
| ☐ 待验收 | 错误签名 / 未知 key | 输入错误签名或未知 keyId | 拒绝规则且不写入 revision 状态 | 未验证 |
| ☐ 待验收 | host 白名单 | 输入非 HTTPS 或未 allowlist host | 拒绝规则 | 未验证 |
| ☐ 待验收 | 未知字段 | 添加 script、javascript、headers、cookie 或其他字段 | exact-key schema 拒绝规则 | 未验证 |
| ☐ 待验收 | 版本回滚 | 先接受高 revision，再提供低 revision | 拒绝回滚；已记录状态不变 | 未验证 |
| ☐ 待验收 | 隐私字段隔离 | 尝试声明 Cookie、Token、SAF URI、歌单或本地路径 | 字段无法通过白名单，不向远程规则暴露 | 未验证 |

## 8. 结论与未覆盖范围

- CI / JVM：以 PR #71–#74 各自最终 HEAD 对应的 Actions 记录为准；不能拿中间提交或早期失败 Run 代替最终 HEAD。
- 真机：本清单必须由真实设备填写。缺失设备 / 上游证据时保持“未验证”。
- 远程规则：本阶段只验证解析器安全边界；没有生产公钥、白名单、下载流程或执行器，远程 Provider 功能不启用。
- Phase 4 后台下载任务不属于 Phase 3。本清单不表示 Phase 4 已开始或完成。
