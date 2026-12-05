package com.wulinlee.musicmeta

import java.io.IOException

/**
 * Compatibility boundary for the pre-Phase-3 implementation.
 *
 * The legacy HTTP implementation remains intact during this migration so request parameters,
 * caches, diagnostics, Cookie warm-up, retry rules, and error messages do not get reimplemented.
 * Each adapter below pins one backend and validates the provider/platform boundary before
 * delegating. The facade at the end preserves the old Repository-facing interfaces.
 */
internal interface LegacyMusicProviderOperations :
    MusicSearchDataSource,
    SourceLyricsDataSource,
    SelectedSourceCoverDataSource,
    DownloadUrlDataSource {
    suspend fun resolveDownloadUrl(
        song: FlacSiteSong,
        format: String,
        bitrate: String,
        cookie: String?,
        userAgent: String,
    ): String
}

internal class GdStudioMusicProvider(
    private val legacy: LegacyMusicProviderOperations,
) : MusicSearchProvider, MusicUrlProvider, MusicCoverProvider, MusicLyricsProvider {
    override val descriptor: ProviderDescriptor = BuiltInProviderDescriptors.gdStudio

    override suspend fun search(request: ProviderSearchRequest): List<FlacSiteSong> {
        requireSupportedPlatform(request.platformId)
        return legacy.search(
            keyword = request.keyword,
            platform = request.platformId,
            cookie = request.session.cookieHeaderFor(descriptor),
            userAgent = request.userAgent,
            backend = MusicSourceConfig.BACKEND_GD_STUDIO,
            fallbackKeyword = request.fallbackKeyword,
            forceRefresh = request.forceRefresh,
            allowSecondaryKeyword = request.allowSecondaryKeyword,
        )
    }

    override suspend fun resolveUrl(request: ProviderUrlRequest): ProviderResolvedUrl {
        val source = gdStudioSource(request.song)
        requireSupportedPlatform(source)
        require(request.quality in descriptor.supportedQualities) {
            "GD Studio does not support quality ${request.quality}."
        }
        val (format, bitrate) = request.quality.toLegacyFormatAndBitrate()
        val (url, resolvedByGdStudio) = legacy.resolveDownloadUrlForSource(
            song = request.song,
            format = format,
            bitrate = bitrate,
            cookie = request.session.cookieHeaderFor(descriptor),
            userAgent = request.userAgent,
        )
        if (!resolvedByGdStudio) {
            throw IOException("GD Studio adapter received a URL result from another provider.")
        }
        return ProviderResolvedUrl(url)
    }

    override fun invalidateUrl(request: ProviderUrlRequest) {
        val source = gdStudioSource(request.song)
        requireSupportedPlatform(source)
        val (format, bitrate) = request.quality.toLegacyFormatAndBitrate()
        legacy.invalidateDownloadUrlForSource(request.song, format, bitrate)
    }

    override suspend fun resolveCoverUrl(request: ProviderCoverRequest): String {
        requireSupportedPlatform(gdStudioSource(request.song))
        return legacy.resolveCoverUrl(request.song)
    }

    override suspend fun resolveLyrics(request: ProviderLyricsRequest): PreviewLyrics {
        requireSupportedPlatform(gdStudioSource(request.song))
        return legacy.fetchLyrics(
            song = request.song,
            cookie = request.session.cookieHeaderFor(descriptor),
            userAgent = request.userAgent,
        )
    }

    private fun gdStudioSource(song: FlacSiteSong): String {
        if (!song.platform.startsWith("gd:")) {
            throw IOException("GD Studio adapter rejected a song not created by GD Studio.")
        }
        return song.platform.removePrefix("gd:").ifBlank { MusicSourceConfig.DEFAULT_PLATFORM }
    }

    private fun requireSupportedPlatform(platformId: String) {
        if (!descriptor.supportsPlatform(platformId)) {
            throw IOException("GD Studio does not support platform: $platformId.")
        }
    }
}

internal class HiCnMusicProvider(
    private val legacy: LegacyMusicProviderOperations,
) : MusicSearchProvider, MusicUrlProvider, MusicCoverProvider, MusicLyricsProvider {
    override val descriptor: ProviderDescriptor = BuiltInProviderDescriptors.hiCn

    override suspend fun search(request: ProviderSearchRequest): List<FlacSiteSong> {
        requireSupportedPlatform(request.platformId)
        return legacy.search(
            keyword = request.keyword,
            platform = request.platformId,
            cookie = request.session.cookieHeaderFor(descriptor),
            userAgent = request.userAgent,
            backend = MusicSourceConfig.BACKEND_FLAC_SITE,
            fallbackKeyword = request.fallbackKeyword,
            forceRefresh = request.forceRefresh,
            allowSecondaryKeyword = request.allowSecondaryKeyword,
        )
    }

    override suspend fun resolveUrl(request: ProviderUrlRequest): ProviderResolvedUrl {
        requireSupportedSong(request.song)
        require(request.quality in descriptor.supportedQualities) {
            "hi.cn does not support quality ${request.quality}."
        }
        val (format, bitrate) = request.quality.toLegacyFormatAndBitrate()
        val (url, resolvedByGdStudio) = legacy.resolveDownloadUrlForSource(
            song = request.song,
            format = format,
            bitrate = bitrate,
            cookie = request.session.cookieHeaderFor(descriptor),
            userAgent = request.userAgent,
        )
        if (resolvedByGdStudio) {
            throw IOException("hi.cn adapter received a URL result from another provider.")
        }
        return ProviderResolvedUrl(url)
    }

    override fun invalidateUrl(request: ProviderUrlRequest) {
        requireSupportedSong(request.song)
        val (format, bitrate) = request.quality.toLegacyFormatAndBitrate()
        legacy.invalidateDownloadUrlForSource(request.song, format, bitrate)
    }

    override suspend fun resolveCoverUrl(request: ProviderCoverRequest): String {
        requireSupportedSong(request.song)
        // Preserve the historical artwork-only GD Studio lookup when hi.cn supplies no cover.
        // This is not an audio URL fallback and does not change the selected audio provider.
        return legacy.resolveCoverUrl(request.song)
    }

    override suspend fun resolveLyrics(request: ProviderLyricsRequest): PreviewLyrics {
        requireSupportedSong(request.song)
        return legacy.fetchLyrics(
            song = request.song,
            cookie = request.session.cookieHeaderFor(descriptor),
            userAgent = request.userAgent,
        )
    }

    private fun requireSupportedSong(song: FlacSiteSong) {
        if (song.platform.startsWith("gd:")) {
            throw IOException("hi.cn adapter rejected a song created by GD Studio.")
        }
        val platform = canonicalHiCnPlatform(song.platform)
        requireSupportedPlatform(platform)
    }

    private fun requireSupportedPlatform(platformId: String) {
        if (!descriptor.supportsPlatform(platformId)) {
            throw IOException("hi.cn does not support platform: $platformId.")
        }
    }

    private fun canonicalHiCnPlatform(platform: String): String = when (platform.trim().lowercase()) {
        "wyy", "netease" -> "netease"
        else -> platform.trim().lowercase()
    }
}

private fun ProviderAudioQuality.toLegacyFormatAndBitrate(): Pair<String, String> = when (this) {
    ProviderAudioQuality.FLAC -> "flac" to "320"
    ProviderAudioQuality.MP3_320 -> "mp3" to "320"
    ProviderAudioQuality.MP3_128 -> "mp3" to "128"
}

/**
 * Stable compatibility facade used by the current ViewModels and Repositories.
 *
 * All operations are routed through ProviderRegistry and one of the source-specific adapters.
 * The selected provider is resolved once from the song's immutable source marker; failures are
 * returned to the caller rather than routed to a different provider or platform.
 */
class FlacMusicProvider internal constructor(
    legacy: LegacyMusicProviderOperations = LegacyFlacMusicProviderEngine(),
) : MusicSearchDataSource, SourceLyricsDataSource, SelectedSourceCoverDataSource, DownloadUrlDataSource {
    private val registry = ProviderRegistry(
        listOf(
            GdStudioMusicProvider(legacy),
            HiCnMusicProvider(legacy),
        ),
    )

    override suspend fun search(
        keyword: String,
        platform: String,
        cookie: String?,
        userAgent: String,
        backend: String,
        fallbackKeyword: String?,
        forceRefresh: Boolean,
        allowSecondaryKeyword: Boolean,
    ): List<FlacSiteSong> {
        if (keyword.isBlank()) throw IOException("请输入要搜索的歌名或歌手。")
        val selectedBackend = MusicSourceConfig.normalizeBackend(backend)
        val canonicalPlatform = MusicSourceConfig.platformForBackend(selectedBackend, platform)
        val provider = registry.requireProvider(selectedBackend, canonicalPlatform) as MusicSearchProvider
        return provider.search(
            ProviderSearchRequest(
                keyword = keyword,
                platformId = canonicalPlatform,
                userAgent = userAgent,
                fallbackKeyword = fallbackKeyword,
                forceRefresh = forceRefresh,
                allowSecondaryKeyword = allowSecondaryKeyword,
                session = ProviderSessionContext.optionalWebViewCookie(cookie),
            ),
        )
    }

    suspend fun resolveDownloadUrl(
        song: FlacSiteSong,
        format: String,
        bitrate: String,
        cookie: String?,
        userAgent: String,
    ): String {
        val provider = providerForSong(song) as MusicUrlProvider
        return provider.resolveUrl(
            ProviderUrlRequest(
                song = song,
                purpose = ProviderUrlPurpose.DOWNLOAD,
                quality = format.toProviderQuality(bitrate),
                userAgent = userAgent,
                session = ProviderSessionContext.optionalWebViewCookie(cookie),
            ),
        ).url
    }

    override suspend fun resolveDownloadUrlForSource(
        song: FlacSiteSong,
        format: String,
        bitrate: String,
        cookie: String?,
        userAgent: String,
    ): Pair<String, Boolean> {
        val provider = providerForSong(song) as MusicUrlProvider
        val url = provider.resolveUrl(
            ProviderUrlRequest(
                song = song,
                purpose = ProviderUrlPurpose.DOWNLOAD,
                quality = format.toProviderQuality(bitrate),
                userAgent = userAgent,
                session = ProviderSessionContext.optionalWebViewCookie(cookie),
            ),
        )
        return url.url to (provider.descriptor.id == MusicSourceConfig.BACKEND_GD_STUDIO)
    }

    override fun invalidateDownloadUrlForSource(
        song: FlacSiteSong,
        format: String,
        bitrate: String,
    ) {
        val provider = providerForSong(song) as MusicUrlProvider
        provider.invalidateUrl(
            ProviderUrlRequest(
                song = song,
                purpose = ProviderUrlPurpose.DOWNLOAD,
                quality = format.toProviderQuality(bitrate),
                userAgent = "",
            ),
        )
    }

    override suspend fun fetchLyrics(
        song: FlacSiteSong,
        cookie: String?,
        userAgent: String,
    ): PreviewLyrics {
        val provider = providerForSong(song) as MusicLyricsProvider
        return provider.resolveLyrics(
            ProviderLyricsRequest(
                song = song,
                userAgent = userAgent,
                session = ProviderSessionContext.optionalWebViewCookie(cookie),
            ),
        )
    }

    override suspend fun resolveCoverUrl(song: FlacSiteSong): String {
        val provider = providerForSong(song) as MusicCoverProvider
        return provider.resolveCoverUrl(ProviderCoverRequest(song)).orEmpty()
    }

    private fun providerForSong(song: FlacSiteSong): MusicSourceProvider {
        return if (song.platform.startsWith("gd:")) {
            val source = song.platform.removePrefix("gd:").ifBlank { MusicSourceConfig.DEFAULT_PLATFORM }
            registry.requireProvider(MusicSourceConfig.BACKEND_GD_STUDIO, source)
        } else {
            val platform = when (song.platform.trim().lowercase()) {
                "wyy" -> MusicSourceConfig.DEFAULT_PLATFORM
                else -> song.platform.trim().lowercase()
            }
            registry.requireProvider(MusicSourceConfig.BACKEND_FLAC_SITE, platform)
        }
    }

    private fun String.toProviderQuality(bitrate: String): ProviderAudioQuality {
        if (equals("flac", ignoreCase = true)) return ProviderAudioQuality.FLAC
        if (!equals("mp3", ignoreCase = true)) throw IOException("不支持的下载格式。")
        return if (bitrate == "128") ProviderAudioQuality.MP3_128 else ProviderAudioQuality.MP3_320
    }
}
