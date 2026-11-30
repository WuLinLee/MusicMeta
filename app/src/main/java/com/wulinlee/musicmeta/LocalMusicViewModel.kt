package com.wulinlee.musicmeta

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class LocalMusicUiState(
    val tracks: List<LocalAudioTrack> = emptyList(),
    val isScanning: Boolean = false,
)

internal sealed interface LocalMusicEvent {
    data class ScanCompleted(val trackCount: Int) : LocalMusicEvent
    data class ScanFailed(val error: Exception) : LocalMusicEvent
}

/**
 * Owns the local-library snapshot and scan lifecycle independently of the Activity.
 *
 * The Activity remains responsible for Android permission and folder-picker UI. The repository
 * retains the existing scanner and cache-file format; this ViewModel only coordinates the
 * screen state and one-shot scan results.
 */
internal class LocalMusicViewModel(
    private val repository: LocalMusicRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(LocalMusicUiState())
    val state: StateFlow<LocalMusicUiState> = _state.asStateFlow()

    private val eventsChannel = Channel<LocalMusicEvent>(Channel.BUFFERED)
    val events = eventsChannel.receiveAsFlow()
    private var hasInitializedTracks = false

    fun restoreCachedTracks(tracks: List<LocalAudioTrack>) {
        if (hasInitializedTracks) return
        hasInitializedTracks = true
        _state.update { current -> current.copy(tracks = tracks) }
    }

    fun scan(selectedTree: Uri?) {
        if (_state.value.isScanning) return
        _state.update { current -> current.copy(isScanning = true) }

        viewModelScope.launch {
            try {
                val result = repository.scanAndPersist(selectedTree)
                hasInitializedTracks = true
                _state.update { current -> current.copy(tracks = result.tracks) }
                result.persistenceError?.let { throw it }
                eventsChannel.send(LocalMusicEvent.ScanCompleted(result.tracks.size))
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                eventsChannel.send(LocalMusicEvent.ScanFailed(error))
            } finally {
                _state.update { current -> current.copy(isScanning = false) }
            }
        }
    }
}

internal class LocalMusicViewModelFactory(
    private val repository: LocalMusicRepository,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (!modelClass.isAssignableFrom(LocalMusicViewModel::class.java)) {
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
        return LocalMusicViewModel(repository) as T
    }
}
