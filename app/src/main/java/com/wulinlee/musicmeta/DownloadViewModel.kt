package com.wulinlee.musicmeta

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class DownloadUiState(
    val isDownloading: Boolean = false,
    val progressMessage: String? = null,
)

internal sealed interface DownloadEvent {
    data class Completed(val result: DownloadWorkflowResult) : DownloadEvent
    data class Failed(val error: Exception) : DownloadEvent
    data class MetadataWarning(val error: Exception) : DownloadEvent
}

/** Owns one user-initiated download workflow independently of the Activity lifetime. */
internal class DownloadViewModel(
    private val workflow: DownloadWorkflow,
) : ViewModel() {
    private val _state = MutableStateFlow(DownloadUiState())
    val state: StateFlow<DownloadUiState> = _state.asStateFlow()

    private val eventsChannel = Channel<DownloadEvent>(Channel.BUFFERED)
    val events = eventsChannel.receiveAsFlow()
    private var activeJob: Job? = null

    fun start(request: DownloadWorkflowRequest) {
        if (_state.value.isDownloading) return
        _state.update {
            it.copy(isDownloading = true, progressMessage = "正在准备下载……")
        }

        val job = viewModelScope.launch(start = CoroutineStart.LAZY) {
            var terminalEvent: DownloadEvent? = null
            try {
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
            } catch (error: Exception) {
                terminalEvent = DownloadEvent.Failed(error)
            } finally {
                _state.update { it.copy(isDownloading = false, progressMessage = null) }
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
}

internal class DownloadViewModelFactory(
    private val workflow: DownloadWorkflow,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (!modelClass.isAssignableFrom(DownloadViewModel::class.java)) {
            throw IllegalArgumentException("Unknown ViewModel class: " + modelClass.name)
        }
        return DownloadViewModel(workflow) as T
    }
}
