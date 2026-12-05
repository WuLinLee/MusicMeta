package com.wulinlee.musicmeta

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.takeWhile
import java.util.UUID
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.net.URI

internal data class DownloadSourceRequest(
    val song: FlacSiteSong,
    val cookie: String?,
    val userAgent: String,
    val track: MusicTrack?,
    val namingFormat: String,
    val selectedQuality: String,
    val writeAudioTags: Boolean,
    val downloadLyrics: Boolean,
    val saveWordByWordLyrics: Boolean,
    val saveTranslatedLyrics: Boolean,
    val saveRomanizationLyrics: Boolean,
    val folderRule: String,
    val playlist: PublicPlaylist?,
    val destinationTreeUri: Uri?,
)

internal data class DownloadBatchWorkItem(
    val title: String,
    val request: DownloadSourceRequest? = null,
    val skippedReason: String? = null,
    val failedReason: String? = null,
)

internal enum class DownloadBatchStatus { QUEUED, RUNNING, SUCCESS, SKIPPED, FAILED, CANCELED }

internal data class DownloadBatchItemResult(
    val title: String,
    val status: DownloadBatchStatus,
    val message: String,
    val outputFileName: String? = null,
)

internal data class DownloadBatchUiState(
    val isRunning: Boolean = false,
    val total: Int = 0,
    val completed: Int = 0,
    val results: List<DownloadBatchItemResult> = emptyList(),
)

internal data class DownloadUiState(
    val isResolvingUrl: Boolean = false,
    val isDownloading: Boolean = false,
    val progressMessage: String? = null,
    val activeSourceKey: String? = null,
)

internal fun downloadTaskSourceRowKey(source: DownloadTaskSourceReference?): String? {
    source ?: return null
    val platform = when {
        source.providerId == MusicSourceConfig.BACKEND_GD_STUDIO -> "gd:" + source.platformId
        source.platformId == "netease" -> "wyy"
        else -> source.platformId
    }
    return platform + ":" + source.songId
}

internal sealed interface DownloadEvent {
    data class Completed(val result: DownloadWorkflowResult) : DownloadEvent
    data class Failed(val error: Exception) : DownloadEvent
    data class ResolutionFailed(val error: Exception) : DownloadEvent
    data class SourceResolved(val usedGdStudio: Boolean) : DownloadEvent
    data class MetadataWarning(val error: Exception) : DownloadEvent
    data class TaskQueued(val title: String, val isBatch: Boolean) : DownloadEvent
    data class TaskFinished(
        val taskId: String,
        val title: String,
        val stage: DownloadTaskStage,
        val errorCategory: DownloadTaskErrorCategory?,
        val isBatch: Boolean,
        val savedLocation: String? = null,
    ) : DownloadEvent
}

/** Owns URL resolution and the complete download workflow independently of the Activity. */
internal class DownloadViewModel(
    private val workflow: DownloadWorkflow,
    private val downloadUrlRepository: DownloadUrlRepository? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val taskStore: DownloadTaskStore? = null,
    private val downloadScheduler: DownloadScheduler? = null,
) : ViewModel() {
    private val _state = MutableStateFlow(DownloadUiState())
    val state: StateFlow<DownloadUiState> = _state.asStateFlow()

    private val eventsChannel = Channel<DownloadEvent>(Channel.BUFFERED)
    val events = eventsChannel.receiveAsFlow()
    private val _batchState = MutableStateFlow(DownloadBatchUiState())
    val batchState: StateFlow<DownloadBatchUiState> = _batchState.asStateFlow()
    private var activeJob: Job? = null
    private var activeScheduledTaskId: String? = null
    private var activeScheduledBatchId: String? = null
    private val durableWatchJobs = mutableMapOf<String, Job>()
    private val sessionTaskIds = mutableSetOf<String>()

    init {
        if (taskStore != null) viewModelScope.launch {
            taskStore.observeTasks().collect { records ->
                val active = records.filterNot { it.stage.isTerminal }
                val singles = active.filter { it.submission.batchId == null }
                if (singles.isNotEmpty() && activeJob?.isActive != true) {
                    val latest = singles.maxByOrNull { it.updatedAtEpochMillis }!!
                    activeScheduledTaskId = latest.submission.taskId
                    _state.update { it.copy(
                        isResolvingUrl = latest.stage == DownloadTaskStage.QUEUED || latest.stage == DownloadTaskStage.RESOLVING,
                        isDownloading = true,
                        progressMessage = durableStageMessage(latest),
                        activeSourceKey = it.activeSourceKey ?: downloadTaskSourceRowKey(latest.submission.source),
                    ) }
                } else if (singles.isEmpty() && activeScheduledTaskId != null && activeJob?.isActive != true) {
                    activeScheduledTaskId = null
                    _state.update { it.copy(isResolvingUrl = false, isDownloading = false, progressMessage = null, activeSourceKey = null) }
                }
                val latestBatch = records.mapNotNull { it.submission.batchId }.distinct().lastOrNull()
                if (latestBatch != null) {
                    val batchRecords = records.filter { it.submission.batchId == latestBatch }
                    _batchState.value = batchUiState(latestBatch, batchRecords)
                    activeScheduledBatchId = latestBatch.takeIf { batchRecords.any { record -> !record.stage.isTerminal } }
                }
                active.forEach { record -> watchDurableTask(record.submission.taskId) }
            }
        }
    }

    fun start(request: DownloadWorkflowRequest) {
        launchWorkflow(
            resolving = false,
            initialProgressMessage = "正在准备下载……",
        ) { request }
    }

    fun startFromSource(request: DownloadSourceRequest) {
        if (taskStore != null && downloadScheduler != null) {
            startDurableSource(request)
            return
        }
        launchWorkflow(
            resolving = true,
            initialProgressMessage = "正在解析《" + request.song.title + "》的下载地址……",
            activeSourceKey = request.song.platform + ":" + request.song.id,
        ) { resolveSourceRequest(request, emitSourceResolved = true) }
    }

    /** Serial batch execution through the same selected provider, URL resolver and coordinator. */
    fun startBatch(items: List<DownloadBatchWorkItem>) {
        if (taskStore != null && downloadScheduler != null) {
            startDurableBatch(items)
            return
        }
        if (items.isEmpty() || activeJob?.isActive == true || _state.value.isResolvingUrl || _state.value.isDownloading) return
        _batchState.value = DownloadBatchUiState(isRunning = true, total = items.size)

        val job = viewModelScope.launch(start = CoroutineStart.LAZY) {
            val results = mutableListOf<DownloadBatchItemResult>()
            try {
                for ((index, item) in items.withIndex()) {
                    currentCoroutineContext().ensureActive()
                    if (item.failedReason != null) {
                        results += DownloadBatchItemResult(
                            title = item.title,
                            status = DownloadBatchStatus.FAILED,
                            message = item.failedReason,
                        )
                        _batchState.value = DownloadBatchUiState(
                            isRunning = true,
                            total = items.size,
                            completed = results.size,
                            results = results.toList(),
                        )
                        continue
                    }
                    if (item.skippedReason != null || item.request == null) {
                        results += DownloadBatchItemResult(
                            title = item.title,
                            status = DownloadBatchStatus.SKIPPED,
                            message = item.skippedReason ?: "没有唯一匹配的音源。",
                        )
                        _batchState.value = DownloadBatchUiState(
                            isRunning = true,
                            total = items.size,
                            completed = results.size,
                            results = results.toList(),
                        )
                        continue
                    }

                    try {
                        _state.update {
                            it.copy(
                                isResolvingUrl = true,
                                isDownloading = false,
                                progressMessage = "批量下载 ${index + 1}/${items.size}：正在解析《${item.title}》……",
                            )
                        }
                        val workflowRequest = resolveSourceRequest(item.request, emitSourceResolved = false)
                        _state.update {
                            it.copy(
                                isResolvingUrl = false,
                                isDownloading = true,
                                progressMessage = "批量下载 ${index + 1}/${items.size}：正在准备《${item.title}》……",
                            )
                        }
                        val result = workflow.execute(
                            request = workflowRequest,
                            onProgress = { message ->
                                _state.update {
                                    it.copy(progressMessage = "批量下载 ${index + 1}/${items.size}：$message")
                                }
                            },
                            onMetadataError = { error ->
                                eventsChannel.trySend(DownloadEvent.MetadataWarning(error))
                            },
                        )
                        results += DownloadBatchItemResult(
                            title = item.title,
                            status = DownloadBatchStatus.SUCCESS,
                            message = "已保存 ${result.outputFileName}" +
                                if (result.writeAudioTags && !result.tagWriteSucceeded) "（标签写入失败）" else "",
                            outputFileName = result.outputFileName,
                        )
                    } catch (error: CancellationException) {
                        results += DownloadBatchItemResult(
                            title = item.title,
                            status = DownloadBatchStatus.CANCELED,
                            message = "已取消；当前文件清理已完成。",
                        )
                        items.drop(index + 1).forEach { remaining ->
                            results += DownloadBatchItemResult(
                                title = remaining.title,
                                status = DownloadBatchStatus.CANCELED,
                                message = "批量任务已取消，尚未开始。",
                            )
                        }
                        break
                    } catch (error: Exception) {
                        results += DownloadBatchItemResult(
                            title = item.title,
                            status = DownloadBatchStatus.FAILED,
                            message = error.message?.takeIf { it.isNotBlank() } ?: "下载或解析失败。",
                        )
                    } finally {
                        _state.update {
                            it.copy(isResolvingUrl = false, isDownloading = false)
                        }
                    }
                    _batchState.value = DownloadBatchUiState(
                        isRunning = true,
                        total = items.size,
                        completed = results.size,
                        results = results.toList(),
                    )
                }
            } catch (error: CancellationException) {
                items.drop(results.size).forEach { remaining ->
                    results += DownloadBatchItemResult(
                        title = remaining.title,
                        status = DownloadBatchStatus.CANCELED,
                        message = "批量任务已取消，尚未开始。",
                    )
                }
            } finally {
                _state.update {
                    it.copy(isResolvingUrl = false, isDownloading = false, progressMessage = null)
                }
                _batchState.value = DownloadBatchUiState(
                    isRunning = false,
                    total = items.size,
                    completed = results.size,
                    results = results.toList(),
                )
                activeJob = null
            }
        }
        activeJob = job
        job.start()
    }


    private fun startDurableSource(request: DownloadSourceRequest) {
        if (activeJob?.isActive == true || _state.value.isResolvingUrl || _state.value.isDownloading || _batchState.value.isRunning) return
        _state.update { it.copy(isResolvingUrl = true, isDownloading = false, progressMessage = "正在加入后台下载队列……", activeSourceKey = request.song.platform + ":" + request.song.id) }
        val job = viewModelScope.launch {
            var createdTaskId: String? = null
            var pendingSessionTaskId: String? = null
            try {
                val submission = createTaskSubmission(request, UUID.randomUUID().toString(), null)
                val now = System.currentTimeMillis()
                pendingSessionTaskId = submission.taskId
                sessionTaskIds += submission.taskId
                val created = try {
                    taskStore?.create(
                        DownloadTaskRecord(submission, createdAtEpochMillis = now, updatedAtEpochMillis = now),
                    ) == true
                } catch (error: Throwable) {
                    sessionTaskIds.remove(submission.taskId)
                    pendingSessionTaskId = null
                    throw error
                }
                if (!created) {
                    sessionTaskIds.remove(submission.taskId)
                    pendingSessionTaskId = null
                    throw IllegalStateException("无法创建下载任务记录。")
                }
                createdTaskId = submission.taskId
                pendingSessionTaskId = null
                activeScheduledTaskId = submission.taskId
                downloadScheduler?.enqueue(submission) ?: throw IllegalStateException("后台下载调度器不可用。")
                activeScheduledTaskId = submission.taskId
                eventsChannel.trySend(DownloadEvent.TaskQueued(taskTitle(submission), false))
                watchDurableTask(submission.taskId)
            } catch (error: CancellationException) {
                pendingSessionTaskId?.let(sessionTaskIds::remove)
                createdTaskId?.let {
                    sessionTaskIds.remove(it)
                    taskStore?.markCancelled(it, System.currentTimeMillis())
                }
                throw error
            } catch (error: Exception) {
                pendingSessionTaskId?.let(sessionTaskIds::remove)
                createdTaskId?.let {
                    sessionTaskIds.remove(it)
                    taskStore?.markFailed(it, DownloadTaskErrorCategory.UNKNOWN, System.currentTimeMillis())
                }
                _state.update { it.copy(isResolvingUrl = false, isDownloading = false, progressMessage = null, activeSourceKey = null) }
                eventsChannel.trySend(DownloadEvent.ResolutionFailed(error))
            } finally {
                activeJob = null
            }
        }
        activeJob = job
    }

    private fun startDurableBatch(items: List<DownloadBatchWorkItem>) {
        if (items.isEmpty() || activeJob?.isActive == true || _state.value.isResolvingUrl || _state.value.isDownloading || _batchState.value.isRunning) return
        val batchId = UUID.randomUUID().toString()
        activeScheduledBatchId = batchId
        _batchState.value = DownloadBatchUiState(isRunning = true, total = items.size)
        val job = viewModelScope.launch {
            val results = MutableList<DownloadBatchItemResult?>(items.size) { null }
            val taskIndexes = linkedMapOf<String, Int>()
            try {
                for ((index, item) in items.withIndex()) {
                    currentCoroutineContext().ensureActive()
                    if (item.failedReason != null) {
                        results[index] = DownloadBatchItemResult(item.title, DownloadBatchStatus.FAILED, item.failedReason)
                        publishBatchProgress(items.size, results)
                        continue
                    }
                    val request = item.request
                    if (item.skippedReason != null || request == null) {
                        results[index] = DownloadBatchItemResult(item.title, DownloadBatchStatus.SKIPPED, item.skippedReason ?: "没有唯一匹配的音源。")
                        publishBatchProgress(items.size, results)
                        continue
                    }
                    val submission = createTaskSubmission(request, UUID.randomUUID().toString(), batchId)
                    val now = System.currentTimeMillis()
                    sessionTaskIds += submission.taskId
                    val created = try {
                        taskStore?.create(
                            DownloadTaskRecord(submission, createdAtEpochMillis = now, updatedAtEpochMillis = now),
                        ) == true
                    } catch (error: Throwable) {
                        sessionTaskIds.remove(submission.taskId)
                        throw error
                    }
                    if (!created) {
                        sessionTaskIds.remove(submission.taskId)
                        results[index] = DownloadBatchItemResult(item.title, DownloadBatchStatus.FAILED, "无法创建持久下载任务。")
                        publishBatchProgress(items.size, results)
                        continue
                    }
                    try {
                        downloadScheduler?.enqueue(submission) ?: throw IllegalStateException("后台下载调度器不可用。")
                        taskIndexes[submission.taskId] = index
                        results[index] = DownloadBatchItemResult(item.title, DownloadBatchStatus.QUEUED, "已加入后台队列。")
                        eventsChannel.trySend(DownloadEvent.TaskQueued(item.title, true))
                        watchDurableTask(submission.taskId)
                    } catch (error: Exception) {
                        sessionTaskIds.remove(submission.taskId)
                        taskStore?.markFailed(submission.taskId, DownloadTaskErrorCategory.UNKNOWN, System.currentTimeMillis())
                        results[index] = DownloadBatchItemResult(item.title, DownloadBatchStatus.FAILED, error.message ?: "加入后台队列失败。")
                    }
                    publishBatchProgress(items.size, results)
                }
                observeDurableBatch(batchId, items, taskIndexes, results)
            } catch (cancelled: CancellationException) {
                results.indices.filter { results[it] == null || results[it]?.status == DownloadBatchStatus.QUEUED }
                    .forEach { index -> results[index] = DownloadBatchItemResult(items[index].title, DownloadBatchStatus.CANCELED, "批量任务已取消。") }
                publishBatchProgress(items.size, results, running = false)
                throw cancelled
            } finally {
                activeJob = null
            }
        }
        activeJob = job
    }

    private suspend fun observeDurableBatch(
        batchId: String,
        items: List<DownloadBatchWorkItem>,
        taskIndexes: Map<String, Int>,
        results: MutableList<DownloadBatchItemResult?>,
    ) {
        val store = taskStore ?: return
        var finished = taskIndexes.isEmpty()
        while (!finished) {
            val records = store.observeTasks(batchId).first()
            records.forEach { record ->
                val index = taskIndexes[record.submission.taskId] ?: return@forEach
                results[index] = DownloadBatchItemResult(
                    title = items[index].title,
                    status = when (record.stage) {
                        DownloadTaskStage.COMPLETED -> DownloadBatchStatus.SUCCESS
                        DownloadTaskStage.FAILED -> DownloadBatchStatus.FAILED
                        DownloadTaskStage.CANCELLED -> DownloadBatchStatus.CANCELED
                        DownloadTaskStage.QUEUED -> DownloadBatchStatus.QUEUED
                        else -> DownloadBatchStatus.RUNNING
                    },
                    message = if (record.stage.isTerminal) taskTerminalMessage(record) else durableStageMessage(record),
                )
            }
            publishBatchProgress(items.size, results)
            finished = records.count { it.submission.taskId in taskIndexes } >= taskIndexes.size &&
                records.filter { it.submission.taskId in taskIndexes }.all { it.stage.isTerminal }
            if (!finished) kotlinx.coroutines.delay(500)
        }
        publishBatchProgress(items.size, results, running = false)
        if (activeScheduledBatchId == batchId) activeScheduledBatchId = null
    }

    private fun publishBatchProgress(total: Int, results: List<DownloadBatchItemResult?>, running: Boolean = true) {
        val completed = results.count { it != null && it.status !in setOf(DownloadBatchStatus.QUEUED, DownloadBatchStatus.RUNNING) }
        _batchState.value = DownloadBatchUiState(
            isRunning = running && completed < total,
            total = total,
            completed = completed,
            results = results.filterNotNull(),
        )
    }

    private fun watchDurableTask(taskId: String) {
        val store = taskStore ?: return
        if (durableWatchJobs[taskId]?.isActive == true) return
        val job = viewModelScope.launch {
            var observedActiveStage = false
            store.observeTask(taskId).filterNotNull().onEach { record ->
                if (!record.stage.isTerminal) observedActiveStage = true
                if (record.submission.batchId == null) _state.update {
                    it.copy(
                        isResolvingUrl = record.stage == DownloadTaskStage.QUEUED || record.stage == DownloadTaskStage.RESOLVING,
                        isDownloading = !record.stage.isTerminal,
                        progressMessage = if (record.stage.isTerminal) null else durableStageMessage(record),
                        activeSourceKey = if (record.stage.isTerminal) null else it.activeSourceKey ?: downloadTaskSourceRowKey(record.submission.source),
                    )
                }
            }.takeWhile { !it.stage.isTerminal }.collect { }
            val record = store.get(taskId) ?: return@launch
            val title = taskTitle(record.submission)
            if (record.submission.batchId == null) {
                _state.update { it.copy(isResolvingUrl = false, isDownloading = false, progressMessage = null, activeSourceKey = null) }
                if (activeScheduledTaskId == taskId) activeScheduledTaskId = null
            }
            val createdInThisSession = sessionTaskIds.remove(taskId)
            val completedDuringThisSession = createdInThisSession || observedActiveStage
            if (record.stage != DownloadTaskStage.COMPLETED || completedDuringThisSession) {
                eventsChannel.trySend(
                    DownloadEvent.TaskFinished(
                        taskId = taskId,
                        title = title,
                        stage = record.stage,
                        errorCategory = record.errorCategory,
                        isBatch = record.submission.batchId != null,
                        savedLocation = downloadTaskSavedLocation(record.submission),
                    ),
                )
            }
        }
        durableWatchJobs[taskId] = job
    }

    private fun createTaskSubmission(request: DownloadSourceRequest, taskId: String, batchId: String?): DownloadTaskSubmission {
        val isGd = request.song.platform.startsWith("gd:")
        val providerId = if (isGd) MusicSourceConfig.BACKEND_GD_STUDIO else MusicSourceConfig.BACKEND_FLAC_SITE
        val rawPlatform = if (isGd) request.song.platform.removePrefix("gd:") else request.song.platform
        val track = request.track
        val trackMetadata = track?.let {
            DownloadTaskTrackMetadata(it.title, it.artists, it.album, it.id, it.coverUrl, it.durationMs)
        }
        val destination = request.destinationTreeUri?.let { DownloadTaskDestination.safTree(it.toString()) }
            ?: DownloadTaskDestination.mediaStore()
        return DownloadTaskSubmission(
            taskId = taskId,
            batchId = batchId,
            source = DownloadTaskSourceReference(
                providerId = providerId,
                platformId = MusicSourceConfig.normalizePlatform(rawPlatform),
                songId = request.song.id,
                searchTitle = request.song.title,
                searchArtist = request.song.artist,
            ),
            track = trackMetadata,
            selectedQuality = request.selectedQuality,
            namingFormat = request.namingFormat,
            subfolderName = DownloadFolderResolver.resolve(request.folderRule, request.playlist, track),
            writeAudioTags = request.writeAudioTags,
            downloadLyrics = request.downloadLyrics,
            saveWordByWordLyrics = request.saveWordByWordLyrics,
            saveTranslatedLyrics = request.saveTranslatedLyrics,
            saveRomanizationLyrics = request.saveRomanizationLyrics,
            destination = destination,
        )
    }

    private fun taskTitle(submission: DownloadTaskSubmission): String =
        submission.track?.title?.ifBlank { null } ?: submission.source?.searchTitle ?: "下载任务"

    private fun durableStageMessage(record: DownloadTaskRecord): String = when (record.stage) {
        DownloadTaskStage.QUEUED -> "已加入后台下载队列：" + taskTitle(record.submission)
        DownloadTaskStage.RESOLVING -> "正在重新解析音源：" + taskTitle(record.submission)
        DownloadTaskStage.DOWNLOADING -> "正在后台下载：" + taskTitle(record.submission)
        DownloadTaskStage.TAGGING -> "正在写入歌曲信息：" + taskTitle(record.submission)
        DownloadTaskStage.PUBLISHING -> "正在保存歌曲：" + taskTitle(record.submission)
        DownloadTaskStage.COMPLETED -> "后台下载完成：" + taskTitle(record.submission)
        DownloadTaskStage.FAILED -> taskTerminalMessage(record)
        DownloadTaskStage.CANCELLED -> "已取消：" + taskTitle(record.submission)
    }

    private fun taskTerminalMessage(record: DownloadTaskRecord): String = when (record.stage) {
        DownloadTaskStage.COMPLETED -> "已保存：" + taskTitle(record.submission)
        DownloadTaskStage.CANCELLED -> "已取消：" + taskTitle(record.submission)
        else -> "后台下载失败：" + taskTitle(record.submission) + "（" +
            (record.errorCategory ?: DownloadTaskErrorCategory.UNKNOWN) + "）"
    }

    private fun batchUiState(batchId: String, records: List<DownloadTaskRecord>): DownloadBatchUiState {
        val batch = records.filter { it.submission.batchId == batchId }.sortedBy { it.createdAtEpochMillis }
        return DownloadBatchUiState(
            isRunning = batch.any { !it.stage.isTerminal },
            total = batch.size,
            completed = batch.count { it.stage.isTerminal },
            results = batch.map { record ->
                DownloadBatchItemResult(
                    title = taskTitle(record.submission),
                    status = when (record.stage) {
                        DownloadTaskStage.COMPLETED -> DownloadBatchStatus.SUCCESS
                        DownloadTaskStage.FAILED -> DownloadBatchStatus.FAILED
                        DownloadTaskStage.CANCELLED -> DownloadBatchStatus.CANCELED
                        DownloadTaskStage.QUEUED -> DownloadBatchStatus.QUEUED
                        else -> DownloadBatchStatus.RUNNING
                    },
                    message = if (record.stage.isTerminal) taskTerminalMessage(record) else durableStageMessage(record),
                )
            },
        )
    }

    private suspend fun resolveSourceRequest(
        request: DownloadSourceRequest,
        emitSourceResolved: Boolean,
    ): DownloadWorkflowRequest {
        val repository = downloadUrlRepository
            ?: throw IllegalStateException("Download URL resolver is not configured.")
        val format = if (request.selectedQuality == "FLAC") "flac" else "mp3"
        val bitrate = when (request.selectedQuality) {
            "128k" -> "128"
            "320k" -> "320"
            else -> "2000"
        }
        val (directUrl, usedGdStudio) = withContext(ioDispatcher) {
            repository.resolveDownloadUrl(
                song = request.song,
                format = format,
                bitrate = bitrate,
                cookie = request.cookie,
                userAgent = request.userAgent,
            )
        }
        val directUri = runCatching { URI(directUrl) }.getOrNull()
        require(
            directUri != null &&
                directUri.scheme?.lowercase() in setOf("http", "https") &&
                !directUri.host.isNullOrBlank()
        ) {
            "这不是有效的音频下载地址，请重新获取音源。"
        }
        if (emitSourceResolved) eventsChannel.trySend(DownloadEvent.SourceResolved(usedGdStudio))

        return DownloadWorkflowRequest(
            url = directUrl,
            userAgent = request.userAgent,
            disposition = null,
            mimeTypeHint = if (format == "flac") "audio/flac" else "audio/mpeg",
            referer = if (usedGdStudio) GD_STUDIO_HOME else FLAC_SITE_HOME,
            cookie = if (usedGdStudio) null else request.cookie,
            fallbackUserAgent = request.userAgent,
            track = request.track,
            sourceSong = request.song,
            namingFormat = request.namingFormat,
            selectedQuality = request.selectedQuality,
            writeAudioTags = request.writeAudioTags,
            downloadLyrics = request.downloadLyrics,
            saveWordByWordLyrics = request.saveWordByWordLyrics,
            saveTranslatedLyrics = request.saveTranslatedLyrics,
            saveRomanizationLyrics = request.saveRomanizationLyrics,
            folderRule = request.folderRule,
            playlist = request.playlist,
            destinationTreeUri = request.destinationTreeUri,
        )
    }

    private fun launchWorkflow(
        resolving: Boolean,
        initialProgressMessage: String,
        activeSourceKey: String? = null,
        createRequest: suspend () -> DownloadWorkflowRequest,
    ) {
        if (activeJob?.isActive == true || _batchState.value.isRunning || _state.value.isResolvingUrl || _state.value.isDownloading) return
        _state.update {
            it.copy(
                isResolvingUrl = resolving,
                isDownloading = !resolving,
                progressMessage = initialProgressMessage,
                activeSourceKey = activeSourceKey,
            )
        }

        val job = viewModelScope.launch(start = CoroutineStart.LAZY) {
            var terminalEvent: DownloadEvent? = null
            try {
                val request = try {
                    createRequest()
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    throw DownloadResolutionException(error)
                }
                _state.update {
                    it.copy(
                        isResolvingUrl = false,
                        isDownloading = true,
                        progressMessage = "正在准备下载……",
                    )
                }
                val result = workflow.execute(
                    request = request,
                    onProgress = { message ->
                        _state.update { it.copy(progressMessage = message) }
                    },
                    onMetadataError = { error ->
                        eventsChannel.trySend(DownloadEvent.MetadataWarning(error))
                    },
                )
                terminalEvent = DownloadEvent.Completed(result)
            } catch (error: CancellationException) {
                throw error
            } catch (error: DownloadResolutionException) {
                terminalEvent = DownloadEvent.ResolutionFailed(error.cause as Exception)
            } catch (error: Exception) {
                terminalEvent = DownloadEvent.Failed(error)
            } finally {
                _state.update {
                    it.copy(
                        isResolvingUrl = false,
                        isDownloading = false,
                        progressMessage = null,
                        activeSourceKey = null,
                    )
                }
                activeJob = null
            }
            terminalEvent?.let { eventsChannel.trySend(it) }
        }
        activeJob = job
        job.start()
    }

    fun cancel() {
        activeJob?.cancel()
        val batchId = activeScheduledBatchId
        val taskId = activeScheduledTaskId
        val store = taskStore
        val scheduler = downloadScheduler
        if (batchId != null && store != null && scheduler != null) {
            viewModelScope.launch {
                scheduler.cancelBatch(batchId)
                store.observeTasks(batchId).first().filterNot { it.stage.isTerminal }.forEach {
                    store.markCancelled(it.submission.taskId, System.currentTimeMillis())
                }
                _batchState.value = batchUiState(batchId, store.observeTasks(batchId).first())
            }
            activeScheduledBatchId = null
        } else if (taskId != null && store != null && scheduler != null) {
            viewModelScope.launch {
                scheduler.cancel(taskId)
                store.markCancelled(taskId, System.currentTimeMillis())
            }
            activeScheduledTaskId = null
        }
    }

    override fun onCleared() {
        activeJob?.cancel()
        durableWatchJobs.values.forEach { it.cancel() }
        durableWatchJobs.clear()
        eventsChannel.close()
        super.onCleared()
    }

    private class DownloadResolutionException(cause: Exception) : Exception(cause)

    private companion object {
        const val FLAC_SITE_HOME = "https://flac.music.hi.cn/"
        const val GD_STUDIO_HOME = "https://music.gdstudio.xyz/"
    }
}

internal class DownloadViewModelFactory(
    private val workflow: DownloadWorkflow,
    private val downloadUrlRepository: DownloadUrlRepository,
    private val taskStore: DownloadTaskStore? = null,
    private val downloadScheduler: DownloadScheduler? = null,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (!modelClass.isAssignableFrom(DownloadViewModel::class.java)) {
            throw IllegalArgumentException("Unknown ViewModel class: " + modelClass.name)
        }
        return DownloadViewModel(workflow, downloadUrlRepository, taskStore = taskStore, downloadScheduler = downloadScheduler) as T
    }
}
