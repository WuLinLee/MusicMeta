@file:OptIn(androidx.media3.common.util.UnstableApi::class)

package com.wulinlee.musicmeta

import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.ContentDataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.FileDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import java.io.File
import java.io.IOException
import java.io.InterruptedIOException
import java.net.URI
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/**
 * In-memory playback description. Request headers are carried in MediaItem's local tag only;
 * they are not copied into public MediaMetadata extras or persisted.
 */
internal data class Media3PlaybackItem(
    val mediaId: String,
    val uri: String,
    val sourceKey: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val coverUrl: String = "",
    val durationMs: Long = 0L,
    val platform: String = "",
    val requestHeaders: Map<String, String> = emptyMap(),
    val playlistMode: String? = null,
    val playlistId: Long? = null,
    val trackId: Long? = null,
    val playlistPosition: Int? = null,
    val retryCount: Int = 0,
) {
    fun playlistPositionForMetadata(): Int? = playlistPosition?.takeIf { it >= 0 }

    fun toMediaItem(): MediaItem {
        val metadataExtras = android.os.Bundle().apply {
            putString(EXTRA_METADATA_MEDIA_ID, mediaId)
            putString(EXTRA_METADATA_SOURCE_KEY, sourceKey)
            putString(EXTRA_METADATA_PLATFORM, platform)
            putString(EXTRA_METADATA_ALBUM, album)
            putString(EXTRA_METADATA_COVER_URL, coverUrl)
            putLong(EXTRA_METADATA_DURATION_MS, durationMs.coerceAtLeast(0L))
            putString(EXTRA_METADATA_PLAYLIST_MODE, playlistMode)
            playlistId?.let { putLong(EXTRA_METADATA_PLAYLIST_ID, it) }
            trackId?.let { putLong(EXTRA_METADATA_TRACK_ID, it) }
            playlistPositionForMetadata()?.let { putInt(EXTRA_METADATA_PLAYLIST_POSITION, it) }
        }
        val playbackUri = normalizePlaybackUri(uri) ?: uri
        val artworkUri = coverUrl.takeIf(String::isNotBlank)
            ?.let { runCatching { Uri.parse(it) }.getOrNull() }
            ?.takeIf { uri ->
                uri.scheme.equals("https", true) ||
                    uri.scheme.equals("http", true) ||
                    uri.scheme.equals("content", true) ||
                    uri.scheme.equals("file", true)
            }
        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setAlbumTitle(album)
            .setArtworkUri(artworkUri)
            .setExtras(metadataExtras)
            .build()
        return MediaItem.Builder()
            .setMediaId(mediaId)
            .setUri(playbackUri)
            .setMediaMetadata(metadata)
            .setTag(Media3RequestTag(requestHeaders.toMap(), sourceKey, isLocalPlaybackUri(playbackUri), retryCount))
            .build()
    }
}

/**
 * Validates playback URLs without rejecting normal Android document/file paths containing
 * unescaped Unicode, whitespace, brackets or '#'. Remote URLs retain strict URI/host checks.
 */
internal fun normalizePlaybackUri(rawUri: String): String? {
    val value = rawUri.trim()
    if (value.isBlank()) return null

    val schemeMatch = Regex("^([A-Za-z][A-Za-z0-9+.-]*):").find(value)
    val scheme = schemeMatch?.groupValues?.get(1)?.lowercase()
    if (scheme == null) {
        if (!value.startsWith("/")) return null
        return runCatching { File(value).toURI().toASCIIString() }.getOrNull()
    }

    return when (scheme) {
        "content", "file" -> normalizeLocalPlaybackUri(value, scheme)
        "http", "https" -> {
            val parsed = runCatching { URI(value) }.getOrNull() ?: return null
            value.takeIf {
                parsed.scheme.equals(scheme, ignoreCase = true) && !parsed.host.isNullOrBlank()
            }
        }
        else -> null
    }
}

private fun normalizeLocalPlaybackUri(value: String, scheme: String): String? {
    val schemeSpecificPart = value.substringAfter(':')
    if (scheme == "content" && !schemeSpecificPart.startsWith("//")) return null
    if (scheme == "file" && !schemeSpecificPart.startsWith("/")) return null

    val encoded = encodeUnsafeLocalUriCharacters(value)
    val parsed = runCatching { URI(encoded) }.getOrNull() ?: return null
    if (!parsed.scheme.equals(scheme, ignoreCase = true) ||
        parsed.isOpaque ||
        parsed.rawPath.isNullOrBlank() ||
        !parsed.rawPath.startsWith("/")
    ) return null
    if (scheme == "content" && parsed.rawAuthority.isNullOrBlank()) return null
    return encoded
}

private fun encodeUnsafeLocalUriCharacters(value: String): String = buildString {
    val allowed = ":/?@!\u0024&'()*+,;=-._~"
    val hex = "0123456789ABCDEF"
    var index = 0
    while (index < value.length) {
        val codePoint = Character.codePointAt(value, index)
        val charCount = Character.charCount(codePoint)
        val chunk = String(Character.toChars(codePoint))
        if (codePoint < 128) {
            val char = codePoint.toChar()
            val validEscape = char == '%' && index + 2 < value.length &&
                value[index + 1].digitToIntOrNull(16) != null &&
                value[index + 2].digitToIntOrNull(16) != null
            if ((char in 'a'..'z') || (char in 'A'..'Z') || (char in '0'..'9') ||
                char in allowed || validEscape
            ) {
                append(char)
            } else {
                chunk.toByteArray(Charsets.UTF_8).forEach { byte ->
                    val unsigned = byte.toInt() and 0xff
                    append('%').append(hex[unsigned ushr 4]).append(hex[unsigned and 0x0f])
                }
            }
        } else {
            chunk.toByteArray(Charsets.UTF_8).forEach { byte ->
                val unsigned = byte.toInt() and 0xff
                append('%').append(hex[unsigned ushr 4]).append(hex[unsigned and 0x0f])
            }
        }
        index += charCount
    }
}

internal enum class LocalMediaDataSourceKind { CONTENT_URI, FILE_URI }

internal fun localMediaDataSourceKind(uri: String): LocalMediaDataSourceKind? {
    val normalized = normalizePlaybackUri(uri) ?: return null
    return when (normalized.substringBefore(':').lowercase()) {
        "content" -> LocalMediaDataSourceKind.CONTENT_URI
        "file" -> LocalMediaDataSourceKind.FILE_URI
        else -> null
    }
}

internal fun isLocalPlaybackUri(uri: String): Boolean = localMediaDataSourceKind(uri) != null

internal fun localMediaPlaybackFailureSummary(error: Throwable): String {
    val causes = generateSequence(error) { it.cause }.take(16).toList()
    return when {
        causes.any { it is SecurityException } ->
            "本地文件访问权限已失效，请重新授权音乐目录或重新选择本地文件夹。"
        causes.any { it is java.io.FileNotFoundException } ->
            "本地文件不存在或已移动，请重新扫描本地音乐并检查文件夹授权。"
        causes.any { it is IOException } ->
            "本地文件读取失败，请检查文件是否可读，以及本地音乐目录访问权限是否仍有效。"
        else ->
            "本地文件播放失败，请检查文件是否存在且可读取，并重新授权本地音乐目录。"
    }
}

internal const val EXTRA_METADATA_MEDIA_ID = "musicmeta_media_id"
internal const val EXTRA_METADATA_SOURCE_KEY = "musicmeta_source_key"
internal const val EXTRA_METADATA_PLATFORM = "musicmeta_platform"
internal const val EXTRA_METADATA_ALBUM = "musicmeta_album"
internal const val EXTRA_METADATA_COVER_URL = "musicmeta_cover_url"
internal const val EXTRA_METADATA_DURATION_MS = "musicmeta_duration_ms"
internal const val EXTRA_METADATA_PLAYLIST_MODE = "musicmeta_playlist_mode"
internal const val EXTRA_METADATA_PLAYLIST_ID = "musicmeta_playlist_id"
internal const val EXTRA_METADATA_TRACK_ID = "musicmeta_track_id"
internal const val EXTRA_METADATA_PLAYLIST_POSITION = "musicmeta_playlist_position"

internal data class Media3RequestTag(
    val headers: Map<String, String>,
    val sourceKey: String,
    val isLocalMedia: Boolean,
    val retryCount: Int,
)

/** Pure request-header policy used by the Media3 adapter and its tests. */
internal fun media3RequestHeaders(
    scheme: String?,
    host: String?,
    suppliedHeaders: Map<String, String>,
): Map<String, String> = previewHttpRequestHeaders(scheme, host, suppliedHeaders)

/**
 * Network interceptors see each HTTP exchange, including redirect follow-up exchanges. This
 * removes a Referer-scoped Cookie whenever the current hop has moved to a different host.
 */
internal class SameOriginCookieNetworkInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): okhttp3.Response {
        val request = chain.request()
        if (request.header("Cookie") == null) return chain.proceed(request)

        val refererHost = request.header("Referer")
            ?.let { value -> runCatching { URI(value).host }.getOrNull() }
        val safeRequest = if (refererHost.isNullOrBlank() ||
            !refererHost.equals(request.url.host, ignoreCase = true)
        ) {
            request.newBuilder().removeHeader("Cookie").build()
        } else {
            request
        }
        return chain.proceed(safeRequest)
    }
}

/** Build per-item data sources without putting credentials in a process-wide default header map. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
internal class MusicMetaMediaSourceFactory(
    context: Context,
    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .addNetworkInterceptor(SameOriginCookieNetworkInterceptor())
        .build(),
) : MediaSource.Factory {
    private val appContext = context.applicationContext
    private var drmSessionManagerProvider: DrmSessionManagerProvider? = null
    private var loadErrorHandlingPolicy: LoadErrorHandlingPolicy? = null
    private val supportedTypes = DefaultMediaSourceFactory(appContext).supportedTypes

    override fun getSupportedTypes(): IntArray = supportedTypes

    override fun setDrmSessionManagerProvider(
        drmSessionManagerProvider: DrmSessionManagerProvider,
    ): MediaSource.Factory {
        this.drmSessionManagerProvider = drmSessionManagerProvider
        return this
    }

    override fun setLoadErrorHandlingPolicy(
        loadErrorHandlingPolicy: LoadErrorHandlingPolicy,
    ): MediaSource.Factory {
        this.loadErrorHandlingPolicy = loadErrorHandlingPolicy
        return this
    }

    override fun createMediaSource(mediaItem: MediaItem): MediaSource {
        val uri = mediaItem.localConfiguration?.uri
        val localDataSourceKind = uri?.toString()?.let(::localMediaDataSourceKind)
        val sourceFactory: DataSource.Factory = when (localDataSourceKind) {
            LocalMediaDataSourceKind.CONTENT_URI -> DataSource.Factory { ContentDataSource(appContext) }
            LocalMediaDataSourceKind.FILE_URI -> DataSource.Factory { FileDataSource() }
            null -> {
                val suppliedHeaders = (mediaItem.localConfiguration?.tag as? Media3RequestTag)?.headers.orEmpty()
                val resolvingFactory = ResolvingDataSource.Factory(
                    OkHttpDataSource.Factory(okHttpClient),
                ) { dataSpec: DataSpec ->
                    val safeHeaders = media3RequestHeaders(dataSpec.uri.scheme, dataSpec.uri.host, suppliedHeaders)
                    if (safeHeaders.isEmpty()) dataSpec else dataSpec.withRequestHeaders(safeHeaders)
                }
                DefaultDataSource.Factory(appContext, resolvingFactory)
            }
        }
        val delegate = DefaultMediaSourceFactory(sourceFactory)
        drmSessionManagerProvider?.let(delegate::setDrmSessionManagerProvider)
        loadErrorHandlingPolicy?.let(delegate::setLoadErrorHandlingPolicy)
        return delegate.createMediaSource(mediaItem)
    }
}

internal enum class Media3PlaybackFailureKind {
    HTTP_FORBIDDEN,
    HTTP_NOT_FOUND,
    HTTP_UNAVAILABLE,
    NON_AUDIO_RESPONSE,
    NETWORK,
    DECODER,
    UNKNOWN,
}

internal data class Media3PlaybackFailure(
    val kind: Media3PlaybackFailureKind,
    val httpStatus: Int? = null,
    val contentType: String? = null,
) {
    fun safeSummary(): String = when (kind) {
        Media3PlaybackFailureKind.HTTP_FORBIDDEN -> "HTTP 403：试听地址被拒绝"
        Media3PlaybackFailureKind.HTTP_NOT_FOUND -> "HTTP 404：试听地址不存在或已失效"
        Media3PlaybackFailureKind.HTTP_UNAVAILABLE -> "HTTP ${httpStatus ?: 503}：远端服务暂不可用"
        Media3PlaybackFailureKind.NON_AUDIO_RESPONSE -> "远端返回非音频内容（${contentType.orEmpty()}）"
        Media3PlaybackFailureKind.NETWORK -> "网络连接或流读取失败"
        Media3PlaybackFailureKind.DECODER -> "音频格式或解码器不支持"
        Media3PlaybackFailureKind.UNKNOWN -> "未知播放错误"
    }
}

/** Classify Media3 failures without including source URLs, query tokens, cookies or header values. */
internal fun classifyMedia3PlaybackFailure(
    httpStatus: Int? = null,
    contentType: String? = null,
    isNetworkFailure: Boolean = false,
    isDecoderFailure: Boolean = false,
): Media3PlaybackFailure {
    val normalizedType = contentType?.substringBefore(';')?.trim()?.lowercase()
    val kind = when {
        httpStatus == 403 -> Media3PlaybackFailureKind.HTTP_FORBIDDEN
        httpStatus == 404 -> Media3PlaybackFailureKind.HTTP_NOT_FOUND
        httpStatus != null && httpStatus in 500..599 -> Media3PlaybackFailureKind.HTTP_UNAVAILABLE
        normalizedType != null &&
            !normalizedType.startsWith("audio/") &&
            normalizedType != "application/octet-stream" -> Media3PlaybackFailureKind.NON_AUDIO_RESPONSE
        isNetworkFailure -> Media3PlaybackFailureKind.NETWORK
        isDecoderFailure -> Media3PlaybackFailureKind.DECODER
        else -> Media3PlaybackFailureKind.UNKNOWN
    }
    return Media3PlaybackFailure(kind, httpStatus, normalizedType)
}

internal fun classifyMedia3PlaybackException(error: Throwable): Media3PlaybackFailure {
    val causes = generateSequence(error) { it.cause }.take(16).toList()
    val response = causes.filterIsInstance<HttpDataSource.InvalidResponseCodeException>().firstOrNull()
    val content = causes.filterIsInstance<HttpDataSource.InvalidContentTypeException>().firstOrNull()
    val status = response?.responseCode
    val contentType = content?.contentType ?: response?.headerFields
        ?.entries?.firstOrNull { it.key.equals("Content-Type", ignoreCase = true) }
        ?.value?.firstOrNull()
    // InvalidResponseCodeException is also an IOException. Do not classify HTTP 401 / 429 /
    // 468 as a transient stream read failure and accidentally retry denied or rate-limited URLs.
    val networkFailure = response == null && causes.any {
        it is UnknownHostException || it is SocketTimeoutException ||
            it is ConnectException || (it is IOException && it !is InterruptedIOException)
    }
    val errorCode = causes.filterIsInstance<PlaybackException>().firstOrNull()?.errorCode
    val decoderFailure = errorCode in setOf(
        PlaybackException.ERROR_CODE_DECODING_FAILED,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
        PlaybackException.ERROR_CODE_DECODING_RESOURCES_RECLAIMED,
    )
    return classifyMedia3PlaybackFailure(
        httpStatus = status,
        contentType = contentType,
        isNetworkFailure = networkFailure,
        isDecoderFailure = decoderFailure,
    )
}

/** The existing preview URL refresh remains strictly one-shot and online-only. */
internal fun shouldRetryMedia3OnlineStream(
    failure: Media3PlaybackFailure,
    isLocalMedia: Boolean,
    retryCount: Int,
): Boolean = !isLocalMedia &&
    retryCount < MAX_AUTOMATIC_PREVIEW_URL_RETRIES &&
    when (failure.httpStatus) {
        null -> failure.kind == Media3PlaybackFailureKind.NETWORK
        else -> failure.httpStatus in 500..599
    }
