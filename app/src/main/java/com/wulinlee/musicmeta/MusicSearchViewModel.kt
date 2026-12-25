package com.wulinlee.musicmeta

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

internal data class MusicSearchRequest(
    val keyword: String,
    val platform: String,
    val backend: String,
    val cookie: String?,
    val userAgent: String,
    val fallbackKeyword: String? = null,
    val forceRefresh: Boolean = false,
    val allowSecondaryKeyword: Boolean = true,
)

internal data class MusicSearchUiState(
    val results: List<FlacSiteSong> = emptyList(),
    val isSearching: Boolean = false,
    val errorMessage: String? = null,
)

internal class MusicSearchViewModel(
    private val repository: MusicSearchRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(MusicSearchUiState())
    val state: StateFlow<MusicSearchUiState> = _state.asStateFlow()

    private var requestGeneration = 0L
    private var activeSearch: Deferred<List<FlacSiteSong>>? = null

    /**
     * Executes a search in the ViewModel scope so its loading/results survive a Compose
     * configuration change. The returned Deferred lets playback/queue callers consume the
     * exact result while the StateFlow remains the single source for visible candidates.
     */
    fun search(request: MusicSearchRequest): Deferred<List<FlacSiteSong>> {
        activeSearch?.cancel()
        val generation = ++requestGeneration
        _state.update { it.copy(isSearching = true, errorMessage = null) }

        val operation = viewModelScope.async(start = CoroutineStart.LAZY) {
            try {
                val results = repository.search(
                    keyword = request.keyword,
                    platform = request.platform,
                    cookie = request.cookie,
                    userAgent = request.userAgent,
                    backend = request.backend,
                    fallbackKeyword = request.fallbackKeyword,
                    forceRefresh = request.forceRefresh,
                    allowSecondaryKeyword = request.allowSecondaryKeyword,
                ).take(MAX_RESULTS)
                if (generation == requestGeneration) {
                    _state.update { it.copy(results = results) }
                }
                results
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                if (generation == requestGeneration) {
                    _state.update {
                        it.copy(
                            errorMessage = error.message?.takeIf(String::isNotBlank)
                                ?: "音源服务暂不可用",
                        )
                    }
                }
                throw error
            } finally {
                if (generation == requestGeneration) {
                    _state.update { it.copy(isSearching = false) }
                    activeSearch = null
                }
            }
        }
        activeSearch = operation
        operation.start()
        return operation
    }

    /** Clears visible candidates and invalidates any older request before the next context. */
    fun clearResults() {
        requestGeneration += 1L
        activeSearch?.cancel()
        activeSearch = null
        _state.update {
            it.copy(results = emptyList(), isSearching = false, errorMessage = null)
        }
    }

    override fun onCleared() {
        requestGeneration += 1L
        activeSearch?.cancel()
        activeSearch = null
        super.onCleared()
    }

    private companion object {
        // GD Studio searches 20 rows. Keep the complete first page so exact source-ID matches
        // near the end are not discarded before the playlist matcher can inspect them.
        const val MAX_RESULTS = 20
    }
}

internal class MusicSearchViewModelFactory(
    private val repository: MusicSearchRepository,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (!modelClass.isAssignableFrom(MusicSearchViewModel::class.java)) {
            throw IllegalArgumentException("Unknown ViewModel class: " + modelClass.name)
        }
        return MusicSearchViewModel(repository) as T
    }
}
