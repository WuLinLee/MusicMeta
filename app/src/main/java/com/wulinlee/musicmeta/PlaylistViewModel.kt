package com.wulinlee.musicmeta

import android.content.SharedPreferences
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import java.io.IOException

internal data class WholePlaylistLoadProgress(
    val mode: String,
    val playlistId: Long,
    val checkedCount: Int,
    val totalCount: Int,
)

internal data class PlaylistUiState(
    val publicPlaylist: PublicPlaylist? = null,
    val likedPlaylist: PublicPlaylist? = null,
    val pageCache: Map<String, List<MusicTrack>> = emptyMap(),
    val isSyncing: Boolean = false,
    val isLoadingPage: Boolean = false,
    val isFilteringTracks: Boolean = false,
    val wholePlaylistLoad: WholePlaylistLoadProgress? = null,
)

internal sealed interface PlaylistEvent {
    data class SyncCompleted(val mode: String, val playlist: PublicPlaylist) : PlaylistEvent
    data class SyncFailed(val mode: String, val error: Exception) : PlaylistEvent
    data class FilterProgress(
        val mode: String,
        val playlistId: Long,
        val query: String,
        val checkedCount: Int,
        val totalCount: Int,
    ) : PlaylistEvent
    data class FilterCompleted(
        val mode: String,
        val playlistId: Long,
        val query: String,
        val matchCount: Int,
    ) : PlaylistEvent
    data class FilterFailed(
        val mode: String,
        val playlistId: Long,
        val query: String,
        val error: Exception,
    ) : PlaylistEvent
    data class SortLoadProgress(
        val mode: String,
        val playlistId: Long,
        val checkedCount: Int,
        val totalCount: Int,
    ) : PlaylistEvent
    data class SortLoadCompleted(
        val mode: String,
        val playlistId: Long,
        val totalCount: Int,
    ) : PlaylistEvent
    data class SortLoadFailed(
        val mode: String,
        val playlistId: Long,
        val error: Exception,
    ) : PlaylistEvent
    data class CachePersistenceFailed(val error: Exception) : PlaylistEvent
}

internal interface PlaylistCacheDataSource {
    suspend fun savePlaylist(mode: String, playlist: PublicPlaylist)
    suspend fun savePageCache(cache: Map<String, List<MusicTrack>>)
}

/** Android preferences adapter. Context and persistence APIs do not leak into the repository. */
internal class SharedPreferencesPlaylistCacheDataSource(
    private val preferences: SharedPreferences,
) : PlaylistCacheDataSource {
    override suspend fun savePlaylist(mode: String, playlist: PublicPlaylist) {
        withContext(Dispatchers.IO) {
            MusicMetaPersistence.savePlaylist(preferences, mode, playlist)
        }
    }

    override suspend fun savePageCache(cache: Map<String, List<MusicTrack>>) {
        withContext(Dispatchers.IO) {
            MusicMetaPersistence.savePageCache(preferences, cache)
        }
    }
}

/**
 * Owns public/liked playlist snapshots, page batches and their network operation lifecycles.
 *
 * The provider and request timeout remain in PlaylistRepository. This state holder has no
 * Activity, Context, Compose state or UI dependency; preference writes are delegated through
 * PlaylistCacheDataSource.
 */
internal class PlaylistViewModel(
    private val repository: PlaylistRepository,
    private val cacheDataSource: PlaylistCacheDataSource,
) : ViewModel() {
    private val _state = MutableStateFlow(PlaylistUiState())
    val state: StateFlow<PlaylistUiState> = _state.asStateFlow()

    private val eventsChannel = Channel<PlaylistEvent>(Channel.BUFFERED)
    val events = eventsChannel.receiveAsFlow()

    private var hasRestoredCache = false
    private var filterGeneration = 0L
    private var filterJob: Job? = null
    private var sortLoadGeneration = 0L
    private var sortLoadJob: Job? = null
    private var pageCachePersistenceJob: Job? = null
    private val pageLoadMutex = Mutex()

    fun restoreCachedData(
        publicPlaylist: PublicPlaylist?,
        likedPlaylist: PublicPlaylist?,
        pageCache: Map<String, List<MusicTrack>>,
    ) {
        if (hasRestoredCache) return
        hasRestoredCache = true
        _state.update { current ->
            current.copy(
                publicPlaylist = publicPlaylist,
                likedPlaylist = likedPlaylist,
                pageCache = pageCache,
            )
        }
    }

    fun syncPlaylist(mode: String, input: String) {
        if (mode !in setOf("playlist", "liked") || _state.value.isSyncing) return
        cancelWholePlaylistSortLoad()
        _state.update { it.copy(isSyncing = true) }

        viewModelScope.launch {
            var event: PlaylistEvent? = null
            try {
                val loaded = repository.load(
                    input = input,
                    likedByUserId = mode == "liked",
                    offset = 0,
                    limit = 100,
                )
                cacheDataSource.savePlaylist(mode, loaded)
                cancelWholePlaylistFilter()
                val nextCache = _state.value.pageCache.filterKeys { !it.startsWith("$mode:") }
                _state.update { current ->
                    current.copy(
                        publicPlaylist = if (mode == "playlist") loaded else current.publicPlaylist,
                        likedPlaylist = if (mode == "liked") loaded else current.likedPlaylist,
                        pageCache = nextCache,
                    )
                }
                schedulePageCachePersistence(nextCache)
                event = PlaylistEvent.SyncCompleted(mode, loaded)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                event = PlaylistEvent.SyncFailed(mode, error)
            } finally {
                _state.update { it.copy(isSyncing = false) }
            }
            event?.let { eventsChannel.trySend(it) }
        }
    }

    /** The returned Deferred lets playback navigation use batch tracks immediately. */
    fun loadBatch(
        mode: String,
        playlistId: Long,
        offset: Int,
        limit: Int = 100,
        cacheResult: Boolean = true,
    ): Deferred<PublicPlaylist> = viewModelScope.async {
        require(mode == "playlist" || mode == "liked")
        require(offset >= 0)
        require(limit in 1..100)
        if (!pageLoadMutex.tryLock()) {
            throw CancellationException("Another playlist batch is already loading.")
        }

        _state.update { it.copy(isLoadingPage = true) }
        try {
            val loaded = repository.load(
                input = playlistId.toString(),
                likedByUserId = false,
                offset = offset,
                limit = limit,
            )
            if (cacheResult && activePlaylist(mode)?.id == playlistId) {
                storePageBatch(mode, playlistId, offset, loaded.tracks)
            }
            loaded
        } finally {
            _state.update { it.copy(isLoadingPage = false) }
            pageLoadMutex.unlock()
        }
    }

    fun storePageBatch(
        mode: String,
        playlistId: Long,
        offset: Int,
        tracks: List<MusicTrack>,
    ) {
        if (mode !in setOf("playlist", "liked") || offset < 0) return
        val batchNumber = offset / 100 + 1
        val key = playlistBatchCacheKey(mode, playlistId.toString(), 100, batchNumber)
        val nextCache = _state.value.pageCache + (key to tracks)
        _state.update { it.copy(pageCache = nextCache) }
        schedulePageCachePersistence(nextCache)
    }

    fun filterWholePlaylist(mode: String, playlist: PublicPlaylist?, rawQuery: String) {
        cancelWholePlaylistSortLoad()
        cancelWholePlaylistFilter()
        val query = rawQuery.trim()
        if (mode !in setOf("playlist", "liked") || playlist == null || query.isBlank()) return

        val generation = filterGeneration
        filterJob = viewModelScope.launch {
            delay(FILTER_DEBOUNCE_MILLIS)
            if (generation != filterGeneration) return@launch
            _state.update { it.copy(isFilteringTracks = true) }

            try {
                val batchCount = (playlist.totalTrackCount + 99) / 100
                for (batch in 1..batchCount) {
                    val offset = (batch - 1) * 100
                    val expectedCount = minOf(100, playlist.totalTrackCount - offset)
                    val key = playlistBatchCacheKey(mode, playlist.id.toString(), 100, batch)
                    val currentCache = _state.value.pageCache
                    val hasWholeFirstBatch = batch == 1 && playlist.tracks.size >= expectedCount
                    if (currentCache[key].orEmpty().size >= expectedCount || hasWholeFirstBatch) continue

                    val loaded = repository.load(
                        input = playlist.id.toString(),
                        likedByUserId = false,
                        offset = offset,
                        limit = 100,
                    )
                    if (generation != filterGeneration || activePlaylist(mode)?.id != playlist.id) {
                        return@launch
                    }

                    storePageBatch(mode, playlist.id, offset, loaded.tracks)
                    eventsChannel.trySend(
                        PlaylistEvent.FilterProgress(
                            mode = mode,
                            playlistId = playlist.id,
                            query = query,
                            checkedCount = minOf(offset + loaded.tracks.size, playlist.totalTrackCount),
                            totalCount = playlist.totalTrackCount,
                        ),
                    )
                }

                if (generation == filterGeneration && activePlaylist(mode)?.id == playlist.id) {
                    val prefix = mode + ":" + playlist.id + ":"
                    val allTracks = (
                        playlist.tracks +
                            _state.value.pageCache.filterKeys { it.startsWith(prefix) }.values.flatten()
                        ).distinctBy { it.id }
                    val count = allTracks.count {
                        it.title.contains(query, ignoreCase = true) ||
                            it.artists.contains(query, ignoreCase = true) ||
                            it.album.contains(query, ignoreCase = true)
                    }
                    eventsChannel.trySend(
                        PlaylistEvent.FilterCompleted(mode, playlist.id, query, count),
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                if (generation == filterGeneration && activePlaylist(mode)?.id == playlist.id) {
                    eventsChannel.trySend(
                        PlaylistEvent.FilterFailed(mode, playlist.id, query, error),
                    )
                }
            } finally {
                if (generation == filterGeneration) {
                    _state.update { it.copy(isFilteringTracks = false) }
                }
            }
        }
    }

    fun cancelWholePlaylistFilter() {
        filterGeneration += 1L
        filterJob?.cancel()
        filterJob = null
        _state.update { it.copy(isFilteringTracks = false) }
    }

    /**
     * Reads the remaining 100-track batches before sorting the displayed playlist. The playlist's
     * own order stays authoritative for playback; this only completes the data used for display.
     */
    fun loadWholePlaylistForSort(mode: String, playlist: PublicPlaylist) {
        if (mode !in setOf("playlist", "liked")) return
        cancelWholePlaylistSortLoad()
        val total = playlist.totalTrackCount
        if (total <= 0) return
        val generation = sortLoadGeneration
        var checked = continuousPlaylistTracks(mode, playlist, _state.value.pageCache).size
            .coerceAtMost(total)
        if (checked >= total) return
        _state.update {
            it.copy(
                wholePlaylistLoad = WholePlaylistLoadProgress(mode, playlist.id, checked, total),
            )
        }
        sortLoadJob = viewModelScope.launch {
            try {
                val batchCount = (total + 99) / 100
                for (batch in 1..batchCount) {
                    val offset = (batch - 1) * 100
                    val expectedCount = minOf(100, total - offset)
                    val key = playlistBatchCacheKey(mode, playlist.id.toString(), 100, batch)
                    val currentCache = _state.value.pageCache
                    val hasWholeFirstBatch = batch == 1 && playlist.tracks.size >= expectedCount
                    if (currentCache[key].orEmpty().size >= expectedCount || hasWholeFirstBatch) {
                        checked = minOf(total, maxOf(checked, offset + expectedCount))
                        continue
                    }

                    val loaded = repository.load(
                        input = playlist.id.toString(),
                        likedByUserId = false,
                        offset = offset,
                        limit = 100,
                    )
                    if (generation != sortLoadGeneration || activePlaylist(mode)?.id != playlist.id) {
                        return@launch
                    }
                    if (loaded.totalTrackCount != total) {
                        throw IOException(
                            "歌单数量已从 $total 变为 ${loaded.totalTrackCount}，请重新同步歌单后再排序。",
                        )
                    }
                    if (loaded.tracks.size != expectedCount) {
                        throw IOException(
                            "网易云歌单第 $batch 批应有 $expectedCount 首，实际只返回 ${loaded.tracks.size} 首，无法完成整份排序。",
                        )
                    }
                    storePageBatch(mode, playlist.id, offset, loaded.tracks)
                    checked = minOf(total, maxOf(checked, offset + loaded.tracks.size))
                    _state.update {
                        it.copy(
                            wholePlaylistLoad = WholePlaylistLoadProgress(mode, playlist.id, checked, total),
                        )
                    }
                    eventsChannel.trySend(
                        PlaylistEvent.SortLoadProgress(mode, playlist.id, checked, total),
                    )
                }

                if (generation == sortLoadGeneration && activePlaylist(mode)?.id == playlist.id) {
                    eventsChannel.trySend(PlaylistEvent.SortLoadCompleted(mode, playlist.id, total))
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                if (generation == sortLoadGeneration && activePlaylist(mode)?.id == playlist.id) {
                    eventsChannel.trySend(PlaylistEvent.SortLoadFailed(mode, playlist.id, error))
                }
            } finally {
                if (generation == sortLoadGeneration) {
                    sortLoadJob = null
                    _state.update { it.copy(wholePlaylistLoad = null) }
                }
            }
        }
    }

    fun cancelWholePlaylistSortLoad() {
        sortLoadGeneration += 1L
        sortLoadJob?.cancel()
        sortLoadJob = null
        _state.update { it.copy(wholePlaylistLoad = null) }
    }

    private fun activePlaylist(mode: String): PublicPlaylist? =
        if (mode == "liked") _state.value.likedPlaylist else _state.value.publicPlaylist

    private fun schedulePageCachePersistence(snapshot: Map<String, List<MusicTrack>>) {
        pageCachePersistenceJob?.cancel()
        pageCachePersistenceJob = viewModelScope.launch {
            delay(CACHE_SAVE_DEBOUNCE_MILLIS)
            try {
                cacheDataSource.savePageCache(snapshot)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                eventsChannel.trySend(PlaylistEvent.CachePersistenceFailed(error))
            }
        }
    }

    override fun onCleared() {
        filterJob?.cancel()
        sortLoadJob?.cancel()
        pageCachePersistenceJob?.cancel()
        eventsChannel.close()
        super.onCleared()
    }

    private companion object {
        const val FILTER_DEBOUNCE_MILLIS = 350L
        const val CACHE_SAVE_DEBOUNCE_MILLIS = 350L
    }
}

internal class PlaylistViewModelFactory(
    private val repository: PlaylistRepository,
    private val cacheDataSource: PlaylistCacheDataSource,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (!modelClass.isAssignableFrom(PlaylistViewModel::class.java)) {
            throw IllegalArgumentException("Unknown ViewModel class: " + modelClass.name)
        }
        return PlaylistViewModel(repository, cacheDataSource) as T
    }
}
