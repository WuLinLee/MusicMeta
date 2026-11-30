package com.wulinlee.musicmeta

import kotlinx.coroutines.withTimeout

/**
 * Data-source contract for loading NetEase public playlist metadata and a bounded track batch.
 *
 * Keeping this boundary independent from the UI lets repositories and ViewModels be tested with
 * deterministic fake sources without changing the existing provider protocol.
 */
interface PlaylistDataSource {
    suspend fun load(
        input: String,
        likedByUserId: Boolean = false,
        offset: Int = 0,
        limit: Int = 100,
    ): PublicPlaylist
}

/**
 * Coordinates playlist reads and applies one consistent request timeout for every caller.
 *
 * Network dispatch remains the responsibility of the data source. The current
 * [PublicPlaylistProvider] already performs its HTTP work on Dispatchers.IO.
 */
internal class PlaylistRepository(
    private val dataSource: PlaylistDataSource,
    private val requestTimeoutMillis: Long = DEFAULT_REQUEST_TIMEOUT_MILLIS,
) {
    init {
        require(requestTimeoutMillis > 0L) { "requestTimeoutMillis must be positive." }
    }

    suspend fun load(
        input: String,
        likedByUserId: Boolean = false,
        offset: Int = 0,
        limit: Int = 100,
    ): PublicPlaylist = withTimeout(requestTimeoutMillis) {
        dataSource.load(
            input = input,
            likedByUserId = likedByUserId,
            offset = offset,
            limit = limit,
        )
    }

    private companion object {
        const val DEFAULT_REQUEST_TIMEOUT_MILLIS = 28_000L
    }
}
