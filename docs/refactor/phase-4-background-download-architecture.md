# Phase 4 — 后台下载任务体系架构设计

> 基线：Phase 3 最终候选分支 docs/phase-3-closeout，精确提交 f1b0f81449ee132de50e466ecb9d9ab8215f97d5。PR #75 只加入依赖、纯 Kotlin 调度 / 任务契约、状态机单测和本设计文档；不把下载接入 Worker，不改变 DownloadViewModel 现有 viewModelScope 行为。

## 1. 官方 WorkManager 版本与项目兼容性

截至 2026-12-04，AndroidX 官方发布页列出的最新稳定版为 WorkManager **2.12.0**，发布日期 2026-09-23。2.12.0 的 minSdk 已提升到 API 24，官方要求 compileSdk 33 或更高；项目 compileSdk 35 / minSdk 29 满足 SDK 门槛。官方 Kotlin 用法提供 work-runtime-ktx 2.12.0，测试辅助库为 work-testing 2.12.0。

本项目的构建基线为 AGP 8.7.3、Kotlin 2.0.21、Gradle 8.9、JDK 17。AndroidX 发布页没有给出该版本组合的明确插件最低版本承诺，因此不凭 compileSdk 条件推断 AGP / Kotlin 兼容性；本 PR 将用项目实际工具链解析依赖并运行最终精确 HEAD 的完整 Actions 作为兼容性验证。

依赖：
- implementation androidx.work:work-runtime-ktx:2.12.0
- androidTestImplementation androidx.work:work-testing:2.12.0

为了保持本 PR 零下载运行时变化，Manifest 移除 WorkManagerInitializer 自动启动元数据；未新增 Worker、通知、权限或前台服务。PR #76 必须显式初始化 WorkManager 后才能调度任务。

## 2. 真实源码现状

### 当前入口与生命周期

- DownloadViewModel 的单曲与批量任务均使用 viewModelScope。start() 接收完整 DownloadWorkflowRequest；startFromSource() 先经 DownloadUrlRepository 解析 URL，再构造完整工作流请求；startBatch() 在一个 ViewModel 协程内顺序执行歌曲。
- DownloadWorkflowRequest 当前在内存中含 URL、Cookie、User-Agent、Referer、完整 FlacSiteSong（含 hi.cn sign/time）及目标 SAF Tree URI。这些值不能被序列化到 WorkManager Data、任务表、错误日志或通知。
- AndroidDownloadWorkflowDataSource 并非独立文件；实际实现位于 DownloadCoordinator.kt 末尾，使用 Application Context 调用 AudioDownloader、DownloadedAudioPreparer、AudioTagWriter 和 MediaPublisher。
- MainActivity 还存在网站 / WebView 直链入口：只把 URL、User-Agent、Referer、Cookie、Content-Disposition 等临时信息交给 ViewModel，目前没有能在进程死亡后重建链接的非敏感资源 ID。未来 Worker 不得持久化这类 URL；需要单独的 worker-safe resolver，不能用“加密保存 URL”绕开红线。

### 当前下载链路

1. AudioDownloader.download() 获取音频。
2. DownloadedAudioPreparer.prepare() 校验所选 FLAC / MP3 质量并调用 AudioFileNamer 处理命名。
3. 如有匹配曲目，获取通用元数据与所选音源歌词，再经 DownloadLyricsComposer 合成。
4. 开启内嵌标签时，在私有准备文件上调用 AudioTagWriter.write()（jaudiotagger）。
5. MediaPublisher.publish() 发布音频，再按需 publishText() 发布 LRC。
6. DownloadCoordinator.finally 通过 NonCancellable 删除下载与准备临时文件。

必须保留的安全边界：

- AudioDownloader 使用 context.cacheDir/incoming-audio 私有目录，大小上限为 1,500 × 1024 × 1024 bytes；保留现有手动重定向、响应 MIME / 长度检查和请求头策略。Cookie 仅发送到原 Referer 对应的相同 HTTPS host，不随重定向泄漏。
- AudioDownloadFileWriter 使用 64 KiB 缓冲，拒绝空文件、超大小文件和音频文件头签名不匹配，并在失败时删除写入中的临时文件。
- DownloadedAudioPreparer 不转码：选择 FLAC 就必须得到 FLAC，选择 MP3 就必须得到 MP3；不符合选择时失败，不偷偷降级。
- AudioFileNamer 保留用户现有命名格式、清理规则、150 字符上限和同名追加序号。
- AudioTagWriter 仅对应用私有准备文件执行 jaudiotagger；不能直接对 SAF / MediaStore URI 写标签。
- MediaPublisher 对 MediaStore 先创建 IS_PENDING=1 项，复制完成后更新为 0；失败删除新建项。SAF 使用 DocumentFile.fromTreeUri() 检查原目录权限、创建目标文档并在失败时删除本次文档。不得撤销或替换用户现有持久 URI 授权。
- 原 DownloadCoordinator / DownloadViewModel / AudioTagWriter / MediaPublisher 单测必须继续通过。

## 3. 目标结构

UI / DownloadViewModel
  → DownloadScheduler
     → DownloadTaskStore（持久任务记录与 Flow）
     → WorkManager（WorkRequest Data 只含 taskId）
        → AudioDownloadWorker
           → Provider / Metadata / DownloadWorkflow
           → 私有临时音频 → prepare → jaudiotagger
           → MediaStore pending → visible，或 SAF DocumentFile → final

### DownloadScheduler

DownloadScheduler 是 UI 与 WorkManager 的唯一调度边界，不暴露 Activity、ViewModel、WorkManager 或 Worker 类型。enqueue(submission) 应先创建 task record，再使用 taskId 建立唯一工作名，避免重复点击导致重复任务；批量任务用 batchId 组织。WorkRequest Data、Input、Output、Progress、Tags 和日志不放 URL、Cookie、Token、Referer、sign/time 或完整 FlacSiteSong。

WorkInfo 的 ENQUEUED / RUNNING / SUCCEEDED / FAILED / CANCELLED 是调度状态，与任务表中的业务阶段分开保存。取消任务 / 批次时，调度器、任务表和 Worker 清理必须一致；只有完成清理后才向 UI 记录 CANCELLED。

### DownloadTaskStore

DownloadTaskStore 是 ViewModel 重建和进程死亡后的持久数据源。第 2 步优先使用事务式 SQLite 表及 compare-and-set 阶段更新；当前项目没有 Room / DI 基础，不额外扩大依赖面。

允许保存：
- taskId、batchId、创建 / 更新时间、重试次数；
- 曲目标题 / 歌手 / 专辑等显示元数据；
- Provider ID、规范 platform ID、歌曲稳定 ID（不保存 FlacSiteSong 本体）；
- 音质、文件命名、标签 / 歌词选项；
- 业务阶段、阶段进度、固定错误类别；
- 目的地类型；SAF 模式下保存指向已有持久授权的 Tree URI 引用；
- 应用私有 incoming-audio 目录中的临时文件路径；
- 本任务创建的 MediaStore / SAF 发布回执，供崩溃恢复。

禁止保存 URL / CDN 直链、Cookie、Token、Referer、包含会话材料的 User-Agent、hi.cn sign/time、原始异常全文或完整 DownloadWorkflowRequest。模型和日志 toString() 对 Tree URI、临时路径、发布 URI 脱敏。

### 来源重新解析与网站直链限制

Provider 下载只保存 providerId + platformId + songId；Worker 在运行时重新搜索 / 核对同一服务与平台候选，取得新鲜 sign/time 并在内存解析短期 URL。Cookie 如需要，应从现有 WebView CookieManager 在 Worker 运行时尽力读取；不进入 TaskStore / WorkRequest。候选失效或平台不支持时显式失败，不跨 Provider / 平台回退。

网站 WebView 直链目前没有稳定的非敏感 resolver ID。后续必须设计 DownloadTaskSourceResolver 以非敏感站点资源 ID 重新取得链接；未实现前，不能声称这类直链任务可在进程死亡后恢复，也不能把原始 URL 填入数据库或 WorkRequest Data。

## 4. 阶段状态机

QUEUED → RESOLVING → DOWNLOADING → TAGGING → PUBLISHING → COMPLETED

任意非终态可以转到 FAILED 或 CANCELLED；终态不能重新打开，也不能跳过阶段。WorkManager 重试等待是独立调度状态，不是业务阶段。Worker 只从任务表记录的恢复边界继续；重试前必须清理或复用本任务已登记的临时文件 / 发布回执。

| 阶段 | 职责 |
|---|---|
| QUEUED | 任务入库、等待唯一 WorkRequest |
| RESOLVING | 同一 Provider / platform 重查候选，内存解析短期 URL |
| DOWNLOADING | 现有 HTTP、重定向、同 host Cookie、大小 / MIME / 文件头校验 |
| TAGGING | 质量 / 命名校验、封面歌词、歌词合成、私有文件上的 jaudiotagger |
| PUBLISHING | 记录发布回执，写 MediaStore pending 或 SAF 新建文档并完成提交 |
| COMPLETED | 音频发布成功，记录安全结果 |
| FAILED | 不可重试错误或重试预算耗尽；只存固定错误分类 |
| CANCELLED | Worker 停止且私有临时 / pending 条目已清理 |

## 5. 重试、取消与发布幂等性

建议最多 3 次重试（首次执行之外），指数退避初始 30 秒。WorkManager 官方 backoff 下限 10 秒，默认初始退避 30 秒；本项目选择 30 秒而非平台强制值。

只对暂时无网络、网络超时和可确认的 HTTP 5xx 传输故障重试。HTTP 429、401 / 403、SafeLine 468、签名 / 文件头校验失败、HTML / JSON / 非音频响应、重定向拒绝、音质不匹配、SAF 授权失败、用户取消均直接失败或取消，不返回 Result.retry()。

取消或 Worker stop 时停止网络 / 文件操作，并在 NonCancellable 中清除本任务临时音频、准备文件和未提交 MediaStore pending / SAF 临时文档。不能扫描删除其他任务文件、已完成音乐文件、歌单 / 本地曲库缓存或 SAF 授权。

发布必须幂等。第 2 步需要在拷贝前把新建的 MediaStore / SAF URI 回执写入 TaskStore；进程在复制 / commit / 更新 COMPLETED 之间中断时，先检查本任务回执，再选择完成、清理或重试，避免一次成功发布被重跑成第二个同名文件。

## 6. Android 10–15 的 WorkManager / FGS / UIDT 选择

| API | 常规任务 | 长时、用户主动传输 |
|---|---|---|
| Android 10–12（29–32） | 普通 OneTimeWorkRequest + 网络约束 | 必要时 WorkManager foreground worker / 通知；不从后台任意启动独立 FGS |
| Android 13（33） | 同上；POST_NOTIFICATIONS 由系统运行时授权 | 用户拒绝通知权限时仍允许任务入队；FGS 相关信息仍在系统 Task Manager 可见 |
| Android 14（34） | 同上；target 34+ 长时 Worker 要声明实际 FGS type / 权限 | 可评估 UIDT JobScheduler：需应用可见时启动、RUN_USER_INITIATED_JOBS 权限和持续通知；普通 WorkRequest 不会自动变 UIDT |
| Android 15（35） | WorkManager 用于可延迟 / 可中断下载 | dataSync FGS target 35 有每 24 小时累计 6 小时限制；处理 timeout 或为确实需要的长时用户下载评估 UIDT |

Expedited Work 适合应尽快执行的短任务且受配额限制；不将 1.5 GiB 长下载默认设为 expedited。确实需要用户可见持续进度时才用 CoroutineWorker.setForeground()、ForegroundInfo、通知渠道与 dataSync service type；API 34+ 声明 FGS type / 权限，API 35 遵守 dataSync 6 小时累计限制。UIDT 是单独 JobScheduler 路径，不能写成 WorkManager 的一个开关。

Android 13+ 的 POST_NOTIFICATIONS 拒绝不应阻断任务本身。前台服务仍按系统要求提交通知；权限被拒时通知抽屉可能不展示该通知，但 FGS 信息仍在 Task Manager 里显示。通知只含曲目显示元数据、阶段、进度、取消动作和固定错误文案，不包含任何敏感网络材料。

## 7. 四个 PR 的实施边界

### PR #75（本 PR）

加入 WorkManager 2.12.0 依赖、纯 Kotlin DownloadScheduler / DownloadTaskStore 契约、阶段状态机 / 重试分类测试和架构文档。不开 Worker、不改 ViewModel、不加前台服务 / 通知 / 权限。禁用 WorkManager 默认 Startup auto-init，保持零下载运行时变化。

### PR #76

实现 SQLite TaskStore、CoroutineWorker、唯一任务调度、taskId-only WorkRequest Data、Provider 安全重新解析、有限重试、前台通知、NonCancellable 清理、MediaStore / SAF 发布回执与崩溃恢复。用 work-testing 的 TestListenableWorkerBuilder / WorkManagerTestInitHelper 和 MockWebServer 测试。

### PR #77

单曲 / 批量入口迁移到 DownloadScheduler；UI 通过 TaskStore Flow 和 WorkInfo 恢复进度、逐项结果；ViewModel 销毁不取消任务，保留防重入、批量顺序和取消剩余项。网站 WebView 直链只有在有安全 resolver ID 后才能进入可恢复队列。

### PR #78

只清理 app 私有 incoming-audio 目录中过期且无活动任务引用的孤立临时文件；只处理本任务的 pending 发布回执。更新 README、重构路线、真实 PR / branch 快照和 Phase 4 真机验收清单。

## 8. 未验证边界

PR #75 的最终 CI 只能证明依赖解析、单元测试和 APK 构建通过。Worker 调度、进程死亡恢复、真实通知、锁屏继续下载、系统重启、MediaStore / SAF、jaudiotagger 和厂商 ROM 行为必须在 PR #76–#78 后通过真实 Android 10–15 设备验收。


## 官方依据

- [WorkManager release notes](https://developer.android.com/jetpack/androidx/releases/work/) — 稳定版 2.12.0、minSdk 与 compileSdk 要求、Kotlin / 测试依赖坐标。
- [Define WorkManager requests](https://developer.android.com/develop/background-work/background-tasks/persistent/getting-started/define-work) — WorkManager 最小 backoff、指数 / 线性退避和 Result.retry()。
- [Support for long-running workers](https://developer.android.com/develop/background-work/background-tasks/persistent/how-to/long-running) — CoroutineWorker.setForeground()、ForegroundInfo 和长时任务 FGS type。
- [Foreground service types](https://developer.android.com/develop/background-work/services/fgs/service-types) — dataSync 类型与 FOREGROUND_SERVICE_DATA_SYNC 权限。
- [Android 15 behavior changes](https://developer.android.com/about/versions/15/behavior-changes-15) — targetSdk 35 的 dataSync 每 24 小时累计 6 小时限制。
- [User-initiated data transfer](https://developer.android.com/develop/background-work/background-tasks/uidt) — API 34+ UIDT 的 JobScheduler、RUN_USER_INITIATED_JOBS 和通知要求。
- [Notification runtime permission](https://developer.android.com/develop/ui/compose/notifications/notification-permission) — Android 13+ 拒绝 POST_NOTIFICATIONS 后前台服务任务管理器展示行为。
- [WorkManager integration testing](https://developer.android.com/develop/background-work/background-tasks/testing/persistent/integration-testing) — work-testing 使用 androidTestImplementation 和 WorkManagerTestInitHelper。


## PR #76 implementation status

PR #76 adds the first durable execution layer:

- SQLite task persistence with compare-and-set stage transitions, retry count, progress, private temporary paths, safe submission serialization, and 500 ms Flow snapshots.
- WorkManager scheduler: only `taskId` is placed in WorkRequest Data. Batch work is appended to a unique serial chain; individual work uses unique task work.
- Explicit `Configuration.Provider` initialization, connected-network constraint, exponential retry backoff, and a `dataSync` foreground notification.
- A source worker refreshes the selected item from the same backend and platform before resolving a fresh audio URL. hi.cn Cookie is read ephemerally from the WebView CookieManager; sign/time, URL, Cookie, Referer and User-Agent are not written to SQLite or WorkRequest Data.
- DownloadCoordinator reports durable stage boundaries and temporary private files to the task worker. Temporary paths are restricted to app-private `cacheDir/incoming-audio`.

**Important safety boundary:** the legacy WebView arbitrary-URL entry is not eligible for durable scheduling because it has no stable, non-secret resolver identity. It remains on the existing in-process route until such a resolver exists. If a process is lost while a task is already in `PUBLISHING`, the worker fails closed for manual destination inspection rather than blindly publishing a duplicate. True pending-row / SAF-URI receipt-based publication replay remains a follow-up requirement and is not claimed complete by this PR.

CI runs JVM tests and Debug / Release builds. It does not execute Android instrumentation, process-death tests, or device OEM background-policy tests.


## PR #77 implementation status

- `DownloadViewModel.startFromSource` now writes a minimal stable task submission to SQLite and queues WorkManager instead of holding the resolved URL inside the ViewModel.
- Source batches keep the existing candidate matching / skip / failed decisions, then append each safe task to one unique WorkManager chain so downloads remain serial and ordered.
- The Activity-scoped ViewModel observes durable stage snapshots and restores active task / batch status when the app is reopened. A ViewModel being cleared no longer cancels a WorkManager task.
- The existing website / WebView direct URL entry remains on the legacy in-process workflow because it does not have a non-secret resolver ID. No URL, Cookie, User-Agent, Referer, `sign`, or `time` is copied into task input or SQLite.
- Batch cancellation cancels its WorkManager chain and marks queued task records cancelled. Individual source-task cancellation addresses only that task's work tag.
- JVM tests verify source task queuing, stable provider/platform/song identity, exclusion of transient credentials/signature fields, and preservation of skipped/failed batch entries in the active UI session.

The batch's valid source tasks persist independently. Skip/failure explanations generated during the initial playlist matching pass remain session-level UI results rather than separate durable task records; a process restart restores the queued/downloaded task records, not the explanatory text for candidates that were never queued.


## PR #78 implementation status

- Durable Worker publication now uses deterministic hidden staging names. MediaStore rows are inserted with `IS_PENDING=1`; the row URI is committed to SQLite before audio bytes are copied, and the display name / `IS_PENDING=0` transition commits the visible file.
- SAF publication uses a deterministic hidden staging document, persists its URI before writing, and renames only after the file copy completes. A provider that refuses rename fails closed and leaves the tracked staging item for cleanup rather than creating a second final file.
- On Worker restart in `PUBLISHING`, the app inspects the persisted receipt and underlying MediaStore / SAF item. A committed receipt is finalized without a second write; a pending receipt resumes from the app-private prepared file; when the process died after MediaStore insert but before the receipt write, the deterministic staging name is queried and reused.
- On WorkManager cancellation during publication, the prepared private file is retained so a system stop can resume safely. Explicit user cancellation marks the task terminal; the cleanup worker later removes only app-owned pending publication artifacts.
- Daily cleanup runs through a unique periodic WorkManager job. It deletes only old, unreferenced regular files immediately inside `cacheDir/incoming-audio`, preserves files referenced by active tasks, and never traverses Music, MediaStore, SAF trees or other app caches. Terminal task records are retained for 30 days; receipts for pending items must be resolved before pruning.
- JVM coverage verifies the orphan cleaner's path / age / active-reference boundaries and deterministic staging-name normalization.

### Real-device acceptance still required

CI cannot simulate Android process death, scoped-storage provider differences or OEM background policies. Before declaring the feature device-validated, test at least: MediaStore and SAF destinations; process kill before and after pending receipt persistence; process kill during copy and after commit; Android 13 notification permission denied; Android 14/15 foreground-service enforcement; WorkManager retries under network loss; explicit task/batch cancel; reboot with queued work; and SAF providers with rename support and unsupported rename. The code deliberately fails closed for SAF providers which do not support rename.
package com.wulinlee.musicmeta

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first

/**
 * Only removes aged, unreferenced files directly below cacheDir/incoming-audio.
 * It never walks user folders, Music, MediaStore or SAF trees.
 */
internal object DownloadOrphanTempCleaner {
    fun deleteOrphans(
        incomingAudioDirectory: File,
        protectedPaths: Set<String>,
        olderThanEpochMillis: Long,
    ): List<File> {
        val root = runCatching { incomingAudioDirectory.canonicalFile }.getOrNull() ?: return emptyList()
        if (!root.exists() || !root.isDirectory) return emptyList()
        val protected = protectedPaths.mapNotNullTo(mutableSetOf()) {
            runCatching { File(it).canonicalPath }.getOrNull()
        }
        return root.listFiles().orEmpty().mapNotNull { candidate ->
            val canonical = runCatching { candidate.canonicalFile }.getOrNull() ?: return@mapNotNull null
            if (!canonical.isFile || canonical.parentFile != root) return@mapNotNull null
            if (canonical.path in protected || canonical.lastModified() >= olderThanEpochMillis) {
                return@mapNotNull null
            }
            if (canonical.delete()) canonical else null
        }
    }

    suspend fun run(context: Context, store: DownloadTaskStore, nowEpochMillis: Long = System.currentTimeMillis()): Int {
        val records = store.observeTasks().first()
        val protectedPaths = records
            .filterNot { it.stage.isTerminal }
            .flatMap { listOfNotNull(it.incomingAudioPath, it.preparedAudioPath) }
            .toSet()

        val deletedFiles = deleteOrphans(
            incomingAudioDirectory = File(context.cacheDir, "incoming-audio"),
            protectedPaths = protectedPaths,
            olderThanEpochMillis = nowEpochMillis - TEMP_FILE_MAX_AGE_MILLIS,
        ).size

        records.filter { it.stage.isTerminal }.forEach { record ->
            val receipt = record.publicationReceipt
            val cleaned = when {
                receipt?.isPending == true -> TaskMediaPublisher.deletePendingPublication(context, receipt)
                receipt == null -> TaskMediaPublisher.deleteUnreceiptedStaging(context, record.submission)
                else -> true
            }
            if (cleaned && receipt != null) {
                store.savePublicationReceipt(record.submission.taskId, null, nowEpochMillis)
            }
        }

        store.pruneTerminalTasks(nowEpochMillis - TERMINAL_TASK_RETENTION_MILLIS)
        return deletedFiles
    }

    const val TEMP_FILE_MAX_AGE_MILLIS = 24L * 60L * 60L * 1000L
    const val TERMINAL_TASK_RETENTION_MILLIS = 30L * 24L * 60L * 60L * 1000L
}

internal class DownloadOrphanCleanupWorker(
    context: Context,
    parameters: WorkerParameters,
) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        return runCatching {
            DownloadOrphanTempCleaner.run(
                context = applicationContext,
                store = SqliteDownloadTaskStore(applicationContext),
            )
        }.fold(
            onSuccess = { Result.success() },
            onFailure = { Result.retry() },
        )
    }
}

internal object DownloadOrphanCleanupScheduler {
    const val UNIQUE_WORK_NAME = "musicmeta-download-orphan-cleanup"

    fun schedule(context: Context) {
        val request = androidx.work.PeriodicWorkRequestBuilder<DownloadOrphanCleanupWorker>(
            24,
            TimeUnit.HOURS,
        ).build()
        androidx.work.WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
            UNIQUE_WORK_NAME,
            androidx.work.ExistingPeriodicWorkPolicy.KEEP,
            request,
        )
    }
}
