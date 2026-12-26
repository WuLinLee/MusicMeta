package com.wulinlee.musicmeta

import android.content.Context
import android.os.Bundle
import android.webkit.CookieManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.IOException
import kotlin.random.Random

internal const val PLAYBACK_MODE_SEQUENTIAL = 0
internal const val PLAYBACK_MODE_SHUFFLE = 1
internal const val PLAYBACK_MODE_REPEAT_ONE = 2

internal fun automaticAdvanceNeedsQueueNavigation(playbackMode: Int): Boolean =
    playbackMode != PLAYBACK_MODE_REPEAT_ONE

internal data class PlaybackPlaylistNavigation(
    val mode: String,
    val playlistId: Long,
    val totalCount: Int,
    val currentPosition: Int,
)

/**
 * The in-memory playback context submitted by the app.
 *
 * Provider signatures are needed to resolve a selected candidate, but this object, resolved URLs
 * and request headers are never persisted, logged or copied to public media metadata.
 */
internal data class PlaybackNavigationContext(
    val backend: String,
    val platform: String,
    val currentSongKey: String,
    val sourceCandidates: List<FlacSiteSong> = emptyList(),
    val playlist: PlaybackPlaylistNavigation? = null,
) {
    fun toBundle(): Bundle = Bundle().apply {
        putString(NAV_EXTRA_BACKEND, backend)
        putString(NAV_EXTRA_PLATFORM, platform)
        putString(NAV_EXTRA_CURRENT_SONG, currentSongKey)
        playlist?.let { value ->
            putString(NAV_EXTRA_PLAYLIST_MODE, value.mode)
            putLong(NAV_EXTRA_PLAYLIST_ID, value.playlistId)
            putInt(NAV_EXTRA_PLAYLIST_TOTAL, value.totalCount)
            putInt(NAV_EXTRA_PLAYLIST_POSITION, value.currentPosition)
        }
        putParcelableArrayList(
            NAV_EXTRA_SONGS,
            ArrayList(sourceCandidates.map { song ->
                Bundle().apply {
                    putString(NAV_EXTRA_SONG_ID, song.id)
                    putString(NAV_EXTRA_SONG_PLATFORM, song.platform)
                    putString(NAV_EXTRA_SONG_TITLE, song.title)
                    putString(NAV_EXTRA_SONG_ARTIST, song.artist)
                    putString(NAV_EXTRA_SONG_ALBUM, song.album)
                    putString(NAV_EXTRA_SONG_SIGN, song.sign)
                    putString(NAV_EXTRA_SONG_TIME, song.time)
                    putString(NAV_EXTRA_SONG_COVER, song.coverUrl)
                    putString(NAV_EXTRA_SONG_COVER_ID, song.coverId)
                    putString(NAV_EXTRA_SONG_LYRIC_ID, song.lyricId)
                    putString(NAV_EXTRA_SONG_URL_ID, song.urlId)
                    putLong(NAV_EXTRA_SONG_DURATION, song.durationMs)
                    putString(NAV_EXTRA_SONG_UPSTREAM_PLATFORM, song.upstreamPlatform)
                    putString(NAV_EXTRA_SONG_UPSTREAM_MEDIA_ID, song.upstreamMediaId)
                }
            }),
        )
    }
}

@Suppress("DEPRECATION")
internal fun playbackNavigationContextFromBundle(bundle: Bundle?): PlaybackNavigationContext? {
    if (bundle == null) return null
    val backend = MusicSourceConfig.normalizeBackend(bundle.getString(NAV_EXTRA_BACKEND).orEmpty())
    val platform = bundle.getString(NAV_EXTRA_PLATFORM).orEmpty().trim()
    val currentSongKey = bundle.getString(NAV_EXTRA_CURRENT_SONG).orEmpty().trim()
    if (platform.isBlank() || currentSongKey.isBlank()) return null

    val playlist = bundle.getString(NAV_EXTRA_PLAYLIST_MODE)?.let { mode ->
        val playlistId = bundle.getLong(NAV_EXTRA_PLAYLIST_ID, 0L)
        val totalCount = bundle.getInt(NAV_EXTRA_PLAYLIST_TOTAL, 0)
        val currentPosition = bundle.getInt(NAV_EXTRA_PLAYLIST_POSITION, -1)
        if (playlistId <= 0L || totalCount <= 0 || currentPosition !in 0 until totalCount) {
            null
        } else {
            PlaybackPlaylistNavigation(
                mode = mode,
                playlistId = playlistId,
                totalCount = totalCount,
                currentPosition = currentPosition,
            )
        }
    }
    val songs = bundle.getParcelableArrayList<Bundle>(NAV_EXTRA_SONGS).orEmpty().mapNotNull { song ->
        val id = song.getString(NAV_EXTRA_SONG_ID).orEmpty()
        val songPlatform = song.getString(NAV_EXTRA_SONG_PLATFORM).orEmpty()
        if (id.isBlank() || songPlatform.isBlank()) return@mapNotNull null
        FlacSiteSong(
            id = id,
            platform = songPlatform,
            title = song.getString(NAV_EXTRA_SONG_TITLE).orEmpty(),
            artist = song.getString(NAV_EXTRA_SONG_ARTIST).orEmpty(),
            album = song.getString(NAV_EXTRA_SONG_ALBUM).orEmpty(),
            sign = song.getString(NAV_EXTRA_SONG_SIGN).orEmpty(),
            time = song.getString(NAV_EXTRA_SONG_TIME).orEmpty(),
            coverUrl = song.getString(NAV_EXTRA_SONG_COVER).orEmpty(),
            coverId = song.getString(NAV_EXTRA_SONG_COVER_ID).orEmpty(),
            lyricId = song.getString(NAV_EXTRA_SONG_LYRIC_ID).orEmpty(),
            urlId = song.getString(NAV_EXTRA_SONG_URL_ID).orEmpty(),
            durationMs = song.getLong(NAV_EXTRA_SONG_DURATION, 0L),
            upstreamPlatform = song.getString(NAV_EXTRA_SONG_UPSTREAM_PLATFORM).orEmpty(),
            upstreamMediaId = song.getString(NAV_EXTRA_SONG_UPSTREAM_MEDIA_ID).orEmpty(),
        )
    }
    if (playlist == null && songs.isEmpty()) return null
    return PlaybackNavigationContext(
        backend = backend,
        platform = platform,
        currentSongKey = currentSongKey,
        sourceCandidates = songs,
        playlist = playlist,
    )
}

internal fun playbackNavigationContextForPlaylist(
    backend: String,
    platform: String,
    playlist: PublicPlaylist,
    playlistMode: String,
    currentTrack: MusicTrack,
    currentSongKey: String,
    pageCache: Map<String, List<MusicTrack>>,
): PlaybackNavigationContext? {
    val position = findPlaylistTrackPosition(
        trackId = currentTrack.id,
        playlist = playlist,
        pageCache = pageCache,
        mode = playlistMode,
    ) ?: return null
    if (position !in 0 until playlist.totalTrackCount) return null
    return PlaybackNavigationContext(
        backend = backend,
        platform = platform,
        currentSongKey = currentSongKey,
        playlist = PlaybackPlaylistNavigation(
            mode = playlistMode,
            playlistId = playlist.id,
            totalCount = playlist.totalTrackCount,
            currentPosition = position,
        ),
    )
}

internal fun playbackNavigationContextForSources(
    backend: String,
    platform: String,
    songs: List<FlacSiteSong>,
    currentSongKey: String,
): PlaybackNavigationContext? =
    if (songs.any { playbackSongKey(it) == currentSongKey }) {
        PlaybackNavigationContext(
            backend = backend,
            platform = platform,
            currentSongKey = currentSongKey,
            sourceCandidates = songs.distinctBy(::playbackSongKey),
        )
    } else null

internal fun playbackSongKey(song: FlacSiteSong): String = song.platform + ":" + song.id

internal class PlaybackNavigationFailure(
    val kind: String,
    message: String,
) : IOException(message)

internal interface PlaybackNavigationResolver {
    suspend fun loadPlaylistTrack(
        context: PlaybackNavigationContext,
        position: Int,
    ): MusicTrack?

    suspend fun resolvePlaylistTrack(
        context: PlaybackNavigationContext,
        track: MusicTrack,
        automaticAdvance: Boolean,
        playlistPosition: Int,
    ): Media3PlaybackItem

    suspend fun resolveSourceCandidate(
        context: PlaybackNavigationContext,
        song: FlacSiteSong,
    ): Media3PlaybackItem
}

/**
 * Resolves one service-owned navigation request without changing provider, platform or quality.
 * The only retry is the existing one-shot transient retry against the same selected source.
 */
internal class AndroidPlaybackNavigationResolver(
    context: Context,
) : PlaybackNavigationResolver {
    private val appContext = context.applicationContext
    private val searchRepository = MusicSearchRepository(FlacMusicProvider())
    private val downloadUrlRepository = DownloadUrlRepository(FlacMusicProvider())
    private val playlistRepository = PlaylistRepository(PublicPlaylistProvider())

    override suspend fun loadPlaylistTrack(
        context: PlaybackNavigationContext,
        position: Int,
    ): MusicTrack? {
        val playlist = context.playlist ?: return null
        if (position !in 0 until playlist.totalCount) return null
        val offset = (position / PLAYLIST_PAGE_SIZE) * PLAYLIST_PAGE_SIZE
        val limit = minOf(PLAYLIST_PAGE_SIZE, playlist.totalCount - offset)
        return try {
            val page = playlistRepository.load(
                input = playlist.playlistId.toString(),
                likedByUserId = false,
                offset = offset,
                limit = limit.coerceAtLeast(1),
            )
            page.tracks.getOrNull(position - offset)
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            throw PlaybackNavigationFailure(
                "PLAYLIST_LOAD_FAILED",
                "读取歌单中的目标曲目失败，当前播放保持不变。",
            )
        }
    }

    override suspend fun resolvePlaylistTrack(
        context: PlaybackNavigationContext,
        track: MusicTrack,
        automaticAdvance: Boolean,
        playlistPosition: Int,
    ): Media3PlaybackItem {
        val candidates = try {
            searchRepository.search(
                keyword = listOf(track.title, track.artists)
                    .filter(String::isNotBlank)
                    .joinToString(" "),
                platform = context.platform,
                cookie = readPlaybackCookie(),
                userAgent = FALLBACK_USER_AGENT,
                backend = context.backend,
                fallbackKeyword = track.title,
                allowSecondaryKeyword = !automaticAdvance,
            )
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            throw PlaybackNavigationFailure(
                "SOURCE_SEARCH_FAILED",
                "当前音源未能完成《${track.title}》的搜索，当前播放保持不变。",
            )
        }
        val match = bestFlacTrackMatch(track, candidates)
        if (match == null) {
            val kind = if (candidates.isEmpty()) "NO_SOURCE_CANDIDATE" else "AMBIGUOUS_SOURCE_MATCH"
            val message = if (candidates.isEmpty()) {
                "当前音源没有《${track.title}》的可用候选，当前播放保持不变。"
            } else {
                "《${track.title}》有多个候选但无法可靠确认唯一匹配项，当前播放保持不变。"
            }
            throw PlaybackNavigationFailure(kind, message)
        }
        return resolveSelectedSong(context, match.song, track, playlistPosition)
    }

    override suspend fun resolveSourceCandidate(
        context: PlaybackNavigationContext,
        song: FlacSiteSong,
    ): Media3PlaybackItem = resolveSelectedSong(context, song, targetTrack = null, playlistPosition = null)

    private suspend fun resolveSelectedSong(
        context: PlaybackNavigationContext,
        song: FlacSiteSong,
        targetTrack: MusicTrack?,
        playlistPosition: Int?,
    ): Media3PlaybackItem {
        val cookie = readPlaybackCookie()
        var resolution: Pair<String, Boolean>? = null
        var retryAttempt = 0
        while (resolution == null) {
            try {
                resolution = withContext(Dispatchers.IO) {
                    downloadUrlRepository.resolveDownloadUrl(
                        song = song,
                        format = PREVIEW_AUDIO_FORMAT,
                        bitrate = PREVIEW_AUDIO_BITRATE,
                        cookie = cookie,
                        userAgent = FALLBACK_USER_AGENT,
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                val ioFailure = generateSequence(error as Throwable?) { it.cause }
                    .filterIsInstance<IOException>()
                    .firstOrNull()
                if (retryAttempt >= 1 || ioFailure == null ||
                    !GdStudioApiClient.isTransientPreviewResolutionFailure(ioFailure)
                ) {
                    throw PlaybackNavigationFailure(
                        "URL_RESOLUTION_FAILED",
                        "当前音源暂时无法解析《${song.title}》的试听地址，当前播放保持不变。",
                    )
                }
                retryAttempt++
                downloadUrlRepository.invalidateDownloadUrl(
                    song,
                    PREVIEW_AUDIO_FORMAT,
                    PREVIEW_AUDIO_BITRATE,
                )
                delay(TRANSIENT_RETRY_DELAY_MS)
            }
        }
        val (audioUrl, usedGdStudio) = resolution
            ?: throw PlaybackNavigationFailure(
                "URL_RESOLUTION_FAILED",
                "当前音源没有返回《${song.title}》的试听地址。",
            )
        val headers = mutableMapOf(
            "User-Agent" to FALLBACK_USER_AGENT,
            "Referer" to if (usedGdStudio) GD_STUDIO_HOME else FLAC_SITE_HOME,
        )
        if (!cookie.isNullOrBlank() && !usedGdStudio) headers["Cookie"] = cookie
        val songKey = playbackSongKey(song)
        val playlist = context.playlist
        return Media3PlaybackItem(
            mediaId = songKey,
            uri = audioUrl,
            sourceKey = songKey,
            title = song.title,
            artist = song.artist,
            album = song.album,
            coverUrl = song.coverUrl.ifBlank { targetTrack?.coverUrl.orEmpty() },
            durationMs = song.durationMs.takeIf { it > 0L } ?: targetTrack?.durationMs ?: 0L,
            platform = song.platform,
            requestHeaders = headers,
            playlistMode = playlist?.mode,
            playlistId = playlist?.playlistId,
            trackId = targetTrack?.id,
            playlistPosition = playlistPosition,
            retryCount = retryAttempt,
        )
    }

    private fun readPlaybackCookie(): String? {
        val manager = CookieManager.getInstance()
        manager.flush()
        return manager.getCookie(FLAC_SITE_HOME)
    }

    private companion object {
        const val PLAYLIST_PAGE_SIZE = 100
        const val TRANSIENT_RETRY_DELAY_MS = 650L
        const val FLAC_SITE_HOME = "https://flac.music.hi.cn/"
        const val GD_STUDIO_HOME = "https://music.gdstudio.xyz/"
        const val FALLBACK_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/124.0 Mobile Safari/537.36"
    }
}

internal sealed interface PlaybackNavigationOutcome {
    data class Playing(
        val item: Media3PlaybackItem,
        val target: String,
    ) : PlaybackNavigationOutcome

    data class AtBoundary(val message: String) : PlaybackNavigationOutcome
    data class Failed(val kind: String, val message: String) : PlaybackNavigationOutcome
}

/**
 * Service-side queue position and history owner for online playback.
 *
 * ExoPlayer keeps owning the audio clock. This coordinator only decides which online item to
 * resolve next, then the service replaces the active item after resolution succeeds.
 */
internal class PlaybackNavigationCoordinator(
    private val resolver: PlaybackNavigationResolver,
    private val random: Random = Random.Default,
) {
    private var context: PlaybackNavigationContext? = null
    private var currentPosition: Int = -1
    private var currentKey: String = ""
    private var recentPositions: List<Int> = emptyList()
    private var recentKeys: List<String> = emptyList()
    private var knownPlaylistKeys: MutableMap<Int, String> = mutableMapOf()
    private var history: List<Int> = emptyList()

    fun setContext(value: PlaybackNavigationContext?) {
        context = value
        currentPosition = -1
        currentKey = value?.currentSongKey.orEmpty()
        recentPositions = emptyList()
        recentKeys = emptyList()
        history = emptyList()
        knownPlaylistKeys = mutableMapOf()
        if (value == null) return
        val playlist = value.playlist
        if (playlist != null) {
            currentPosition = playlist.currentPosition
        } else {
            currentPosition = value.sourceCandidates.indexOfFirst {
                playbackSongKey(it) == value.currentSongKey
            }
            currentKey = value.sourceCandidates.getOrNull(currentPosition)
                ?.let(::playbackSongKey)
                .orEmpty()
        }
        rememberCurrent()
    }

    fun currentTarget(): String = currentKey

    suspend fun navigate(
        direction: Int,
        playbackMode: Int,
        automaticAdvance: Boolean,
    ): PlaybackNavigationOutcome {
        val activeContext = context ?: return PlaybackNavigationOutcome.Failed(
            "NO_NAVIGATION_CONTEXT",
            "播放服务没有当前歌单或候选队列，无法自动选择下一首。",
        )
        if (direction != -1 && direction != 1) {
            return PlaybackNavigationOutcome.Failed("INVALID_DIRECTION", "无法识别切歌方向。")
        }
        val playlist = activeContext.playlist
        val totalCount = playlist?.totalCount ?: activeContext.sourceCandidates.size
        if (currentPosition !in 0 until totalCount) {
            return PlaybackNavigationOutcome.Failed(
                "CURRENT_TRACK_NOT_LOCATED",
                "当前曲目不在播放服务持有的歌单或候选队列中。",
            )
        }

        val historyBack = playbackMode == PLAYBACK_MODE_SHUFFLE && direction < 0
        val targetPosition = when {
            historyBack -> history.lastOrNull()
            playbackMode == PLAYBACK_MODE_SHUFFLE -> shuffleCandidatePositions(
                totalCount = totalCount,
                currentIndex = currentPosition,
                recentPositions = recentPositions.toSet(),
                recentTrackKeys = recentKeys.toSet(),
                trackKeyAt = ::playlistTrackKeyAt,
            ).takeIf { it.isNotEmpty() }?.random(random)
            else -> (currentPosition + direction).takeIf { it in 0 until totalCount }
        }
        if (targetPosition == null) {
            val message = when {
                historyBack -> "乱序播放历史中没有可返回的上一首。"
                direction < 0 -> "已经是当前列表的第一首。"
                else -> "已经是当前列表的最后一首。"
            }
            return PlaybackNavigationOutcome.AtBoundary(message)
        }

        val targetKey: String
        val item: Media3PlaybackItem
        try {
            if (playlist != null) {
                val track = resolver.loadPlaylistTrack(activeContext, targetPosition)
                    ?: return PlaybackNavigationOutcome.Failed(
                        "PLAYLIST_TARGET_MISSING",
                        "歌单没有返回目标位置的曲目，当前播放保持不变。",
                    )
                targetKey = playlistTrackKey(playlist, track.id)
                item = resolver.resolvePlaylistTrack(activeContext, track, automaticAdvance, targetPosition)
            } else {
                val song = activeContext.sourceCandidates.getOrNull(targetPosition)
                    ?: return PlaybackNavigationOutcome.Failed(
                        "SOURCE_CANDIDATE_MISSING",
                        "当前候选队列没有目标位置的音源，当前播放保持不变。",
                    )
                targetKey = playbackSongKey(song)
                item = resolver.resolveSourceCandidate(activeContext, song)
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: PlaybackNavigationFailure) {
            return PlaybackNavigationOutcome.Failed(error.kind, error.message.orEmpty())
        } catch (_: Exception) {
            return PlaybackNavigationOutcome.Failed(
                "NAVIGATION_RESOLUTION_FAILED",
                "解析下一首时发生错误，当前播放保持不变。",
            )
        }

        if (historyBack) {
            history = history.dropLast(1)
        } else if (direction > 0 && targetPosition != currentPosition) {
            history = rememberPlayedQueuePosition(history, currentPosition)
        }
        currentPosition = targetPosition
        currentKey = targetKey
        rememberCurrent()
        return PlaybackNavigationOutcome.Playing(item, targetKey)
    }

    private fun rememberCurrent() {
        if (currentPosition < 0) return
        recentPositions = (recentPositions.filterNot { it == currentPosition } + currentPosition)
            .takeLast(RECENT_WINDOW)
        val key = currentKey.takeIf(String::isNotBlank)
        if (key != null) {
            recentKeys = (recentKeys.filterNot { it == key } + key).takeLast(RECENT_WINDOW)
        }
        knownPlaylistKeys[currentPosition] = key.orEmpty()
    }

    private fun playlistTrackKeyAt(position: Int): String? {
        val activeContext = context ?: return null
        val playlist = activeContext.playlist ?: return knownPlaylistKeys[position]
        return knownPlaylistKeys[position]?.takeIf(String::isNotBlank)
            ?: activeContext.sourceCandidates.getOrNull(position)?.let(::playbackSongKey)
            ?: "playlist:${playlist.mode}:${playlist.playlistId}:position:$position"
    }

    private fun playlistTrackKey(
        playlist: PlaybackPlaylistNavigation,
        trackId: Long,
    ): String = MusicMetaPersistence.playlistTrackKey(
        playlist.mode,
        playlist.playlistId,
        trackId,
    )

    private companion object {
        const val RECENT_WINDOW = 12
    }
}

private const val NAV_EXTRA_BACKEND = "navigation_backend"
private const val NAV_EXTRA_PLATFORM = "navigation_platform"
private const val NAV_EXTRA_CURRENT_SONG = "navigation_current_song"
private const val NAV_EXTRA_PLAYLIST_MODE = "navigation_playlist_mode"
private const val NAV_EXTRA_PLAYLIST_ID = "navigation_playlist_id"
private const val NAV_EXTRA_PLAYLIST_TOTAL = "navigation_playlist_total"
private const val NAV_EXTRA_PLAYLIST_POSITION = "navigation_playlist_position"
private const val NAV_EXTRA_SONGS = "navigation_songs"
private const val NAV_EXTRA_SONG_ID = "navigation_song_id"
private const val NAV_EXTRA_SONG_PLATFORM = "navigation_song_platform"
private const val NAV_EXTRA_SONG_TITLE = "navigation_song_title"
private const val NAV_EXTRA_SONG_ARTIST = "navigation_song_artist"
private const val NAV_EXTRA_SONG_ALBUM = "navigation_song_album"
private const val NAV_EXTRA_SONG_SIGN = "navigation_song_sign"
private const val NAV_EXTRA_SONG_TIME = "navigation_song_time"
private const val NAV_EXTRA_SONG_COVER = "navigation_song_cover"
private const val NAV_EXTRA_SONG_COVER_ID = "navigation_song_cover_id"
private const val NAV_EXTRA_SONG_LYRIC_ID = "navigation_song_lyric_id"
private const val NAV_EXTRA_SONG_URL_ID = "navigation_song_url_id"
private const val NAV_EXTRA_SONG_DURATION = "navigation_song_duration"
private const val NAV_EXTRA_SONG_UPSTREAM_PLATFORM = "navigation_song_upstream_platform"
private const val NAV_EXTRA_SONG_UPSTREAM_MEDIA_ID = "navigation_song_upstream_media_id"
