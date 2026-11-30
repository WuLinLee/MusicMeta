package com.wulinlee.musicmeta

/** NetEase / LRCLIB lyric operations used by streamed-track preview. */
interface PlaybackLyricsDataSource {
    suspend fun resolveNetEaseLyrics(
        title: String,
        artist: String,
        album: String = "",
        durationMs: Long = 0L,
        neteaseId: Long = 0L,
    ): PreviewLyrics

    suspend fun resolveSourceLyrics(song: FlacSiteSong): String
}

/**
 * Resolves preview lyrics for a streamed track, preferring NetEase and filling missing fields
 * from the exact selected audio source. LRCLIB remains the final original-lyric fallback.
 *
 * Local embedded lyrics intentionally stay in the UI's existing local-file path.
 */
internal class PlaybackLyricsRepository(
    private val playbackLyricsDataSource: PlaybackLyricsDataSource,
    private val selectedSourceLyricsDataSource: SourceLyricsDataSource,
) {
    suspend fun resolveStreamLyrics(
        song: FlacSiteSong,
        nativeNetEaseId: Long,
        cookie: String?,
        userAgent: String,
    ): PreviewLyrics {
        var tracks = runCatching {
            playbackLyricsDataSource.resolveNetEaseLyrics(
                title = song.title,
                artist = song.artist,
                album = song.album,
                durationMs = 0L,
                neteaseId = nativeNetEaseId,
            )
        }.getOrDefault(PreviewLyrics())

        if (tracks.original.isBlank() || tracks.translated.isBlank()) {
            val sourceLyrics = runCatching {
                selectedSourceLyricsDataSource.fetchLyrics(
                    song = song,
                    cookie = cookie,
                    userAgent = userAgent,
                )
            }.getOrDefault(PreviewLyrics())
            tracks = PreviewLyrics(
                original = tracks.original.ifBlank { sourceLyrics.original },
                translated = tracks.translated.ifBlank { sourceLyrics.translated },
            )
        }

        if (tracks.original.isBlank()) {
            tracks = tracks.copy(
                original = runCatching {
                    playbackLyricsDataSource.resolveSourceLyrics(song)
                }.getOrDefault("").trim(),
            )
        }
        return tracks
    }
}
