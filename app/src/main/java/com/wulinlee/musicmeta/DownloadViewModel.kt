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

internal enum class DownloadBatchStatus { SUCCESS, SKIPPED, FAILED, CANCELED }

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
)

internal sealed interface DownloadEvent {
    data class Completed(val result: DownloadWorkflowResult) : DownloadEvent
    data class Failed(val error: Exception) : DownloadEvent
    data class ResolutionFailed(val error: Exception) : DownloadEvent
    data class SourceResolved(val usedGdStudio: Boolean) : DownloadEvent
    data class MetadataWarning(val error: Exception) : DownloadEvent
}

/** Owns URL resolution and the complete download workflow independently of the Activity. */
internal class DownloadViewModel(
    private val workflow: DownloadWorkflow,
    private val downloadUrlRepository: DownloadUrlRepository? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {
    private val _state = MutableStateFlow(DownloadUiState())
    val state: StateFlow<DownloadUiState> = _state.asStateFlow()

    private val eventsChannel = Channel<DownloadEvent>(Channel.BUFFERED)
    val events = eventsChannel.receiveAsFlow()
    private val _batchState = MutableStateFlow(DownloadBatchUiState())
    val batchState: StateFlow<DownloadBatchUiState> = _batchState.asStateFlow()
    private var activeJob: Job? = null

    fun start(request: DownloadWorkflowRequest) {
        launchWorkflow(
            resolving = false,
            initialProgressMessage = "正在准备下载……",
        ) { request }
    }

    fun startFromSource(request: DownloadSourceRequest) {
        launchWorkflow(
            resolving = true,
            initialProgressMessage = "正在解析《" + request.song.title + "》的下载地址……",
        ) { resolveSourceRequest(request, emitSourceResolved = true) }
    }

    /** Serial batch execution through the same selected provider, URL resolver and coordinator. */
    fun startBatch(items: List<DownloadBatchWorkItem>) {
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
        createRequest: suspend () -> DownloadWorkflowRequest,
    ) {
        if (activeJob?.isActive == true || _batchState.value.isRunning || _state.value.isResolvingUrl || _state.value.isDownloading) return
        _state.update {
            it.copy(
                isResolvingUrl = resolving,
                isDownloading = !resolving,
                progressMessage = initialProgressMessage,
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
    }

    override fun onCleared() {
        activeJob?.cancel()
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
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (!modelClass.isAssignableFrom(DownloadViewModel::class.java)) {
            throw IllegalArgumentException("Unknown ViewModel class: " + modelClass.name)
        }
        return DownloadViewModel(workflow, downloadUrlRepository) as T
    }
}
