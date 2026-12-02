package com.wulinlee.musicmeta

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import java.net.URI
import java.io.IOException
import java.net.ConnectException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * Narrow platform boundary for the existing preview player.
 *
 * This interface intentionally mirrors only the MediaPlayer operations used by MusicMeta.
 * It does not own queue state, callbacks' business decisions, playback generation, service
 * lifecycle or floating-window state.
 */
internal interface PreviewPlayer {
    val isPlaying: Boolean
    val currentPosition: Int
    val duration: Int

    fun setAudioAttributes(attributes: AudioAttributes)
    fun setOnPreparedListener(listener: (PreviewPlayer) -> Unit)
    fun setOnCompletionListener(listener: (PreviewPlayer) -> Unit)
    fun setOnErrorListener(listener: (PreviewPlayer, what: Int, extra: Int) -> Boolean)

    fun setDataSource(context: Context, uri: Uri)
    fun setDataSource(context: Context, uri: Uri, headers: Map<String, String>)

    fun prepareAsync()
    fun start()
    fun pause()
    fun stop()
    fun seekTo(position: Int)
    fun release()
}

internal fun interface PreviewPlayerFactory {
    fun create(): PreviewPlayer
}

/** Human-readable mapping for Android MediaPlayer's public error constants. */
internal fun describeMediaPlayerWhat(what: Int): String = when (what) {
    1 -> "未知播放错误"
    100 -> "媒体服务异常"
    else -> "未识别播放错误"
}

/** Human-readable mapping for Android MediaPlayer's common extra error constants. */
internal fun describeMediaPlayerExtra(extra: Int): String = when (extra) {
    0 -> "无额外错误信息"
    -1004 -> "网络 I/O 错误"
    -1007 -> "音频格式或数据异常"
    -1010 -> "不支持的音频格式"
    -110 -> "连接超时"
    Int.MIN_VALUE -> "底层流读取失败，链接可能已失效或被拦截"
    else -> "未识别的底层错误"
}

/**
 * Stable diagnostic for the in-app preview player.
 *
 * It deliberately accepts only source context and numeric MediaPlayer codes. Song metadata,
 * playback URLs and request headers can therefore never enter the copied error summary.
 */
internal fun formatPreviewPlayerError(
    what: Int,
    extra: Int,
    isLocalFile: Boolean,
    backend: String,
    platform: String,
    probeResult: PreviewAudioProbeResult? = null,
): String {
    val sourceType = if (isLocalFile) "本地文件" else "在线试听流"
    val service = if (isLocalFile) {
        "本地文件"
    } else {
        when (MusicSourceConfig.normalizeBackend(backend)) {
            MusicSourceConfig.BACKEND_FLAC_SITE -> "flac.music.hi.cn"
            else -> "GD Studio"
        }
    }
    val platformLabel = if (isLocalFile) "本地" else MusicSourceConfig.labelForPlatform(platform)
    return "MediaPlayer 播放失败：what=$what（${describeMediaPlayerWhat(what)}）；" +
        "extra=$extra（${describeMediaPlayerExtra(extra)}）；" +
        "来源类型=$sourceType；音源服务=$service；平台=$platformLabel" +
        (probeResult?.let { "；音频流探测=${it.safeSummary()}" } ?: "")
}


internal const val PREVIEW_AUDIO_FORMAT = "mp3"
internal const val PREVIEW_AUDIO_BITRATE = "320"

internal data class PreviewAudioProbeResult(
    val httpStatus: Int? = null,
    val contentType: String? = null,
    val networkError: String? = null,
) {
    fun safeSummary(): String = formatPreviewAudioProbeResult(this)
}

internal val previewAudioProbeClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
        .followRedirects(false)
        .followSslRedirects(false)
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .callTimeout(6, TimeUnit.SECONDS)
        .build()
}

internal fun shouldProbePreviewAudioFailure(
    what: Int,
    extra: Int,
    isLocalFile: Boolean,
    retryCount: Int,
): Boolean =
    !isLocalFile &&
        retryCount >= MAX_AUTOMATIC_PREVIEW_URL_RETRIES &&
        what == 1 &&
        extra in setOf(Int.MIN_VALUE, -1004)

/**
 * Perform a bounded HEAD probe; servers that reject HEAD get a one-byte ranged GET.
 * The same origin-aware header filter as MediaPlayer is used, so cookies are not forwarded
 * to a CDN host that differs from the Referer host.
 */
internal fun probePreviewAudioStream(
    audioUrl: String,
    suppliedHeaders: Map<String, String>,
    client: OkHttpClient = previewAudioProbeClient,
): PreviewAudioProbeResult {
    return try {
        val uri = Uri.parse(audioUrl)
        val probeClient = client.newBuilder()
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
        val safeHeaders = previewHttpRequestHeaders(uri.scheme, uri.host, suppliedHeaders)
        if (safeHeaders.isEmpty() || uri.host.isNullOrBlank()) {
            return PreviewAudioProbeResult(networkError = "无效试听地址")
        }
        fun requestBuilder(method: String): Request.Builder {
            val builder = Request.Builder().url(audioUrl)
            safeHeaders.forEach { (name, value) -> builder.header(name, value) }
            return if (method == "HEAD") builder.head() else builder.get().header("Range", "bytes=0-0")
        }

        val useRangeGet = probeClient.newCall(requestBuilder("HEAD").build()).execute().use { response ->
            if (response.code == 405 || response.code == 501) {
                true
            } else {
                return PreviewAudioProbeResult(
                    httpStatus = response.code,
                    contentType = previewResponseContentType(response.header("Content-Type"), response.body?.contentType()?.toString()),
                )
            }
        }
        if (useRangeGet) {
            probeClient.newCall(requestBuilder("GET").build()).execute().use { response ->
                PreviewAudioProbeResult(
                    httpStatus = response.code,
                    contentType = previewResponseContentType(response.header("Content-Type"), response.body?.contentType()?.toString()),
                )
            }
        } else {
            PreviewAudioProbeResult(networkError = "探测失败")
        }
    } catch (error: Exception) {
        PreviewAudioProbeResult(networkError = classifyPreviewProbeFailure(error))
    }
}

private fun previewResponseContentType(headerValue: String?, bodyValue: String?): String? {
    val value = (headerValue ?: bodyValue).orEmpty().substringBefore(';').trim().lowercase()
    return value.takeIf {
        Regex("""^[a-z0-9!#internal const val MAX_AUTOMATIC_PREVIEW_URL_RETRIES = 1^_.+-]+/[a-z0-9!#internal const val MAX_AUTOMATIC_PREVIEW_URL_RETRIES = 1^_.+-]+$""").matches(it)
    }
}

private fun classifyPreviewProbeFailure(error: Throwable): String {
    val causes = generateSequence(error as Throwable?) { it.cause }.take(12).toList()
    val messages = causes.mapNotNull { it.message }.joinToString(" ").lowercase()
    return when {
        causes.any { it is SocketTimeoutException } || messages.contains("timeout") -> "超时"
        causes.any { it is UnknownHostException } -> "DNS 失败"
        causes.any { it is SSLException } -> "SSL 失败"
        causes.any { it is ConnectException } -> "连接被拒绝"
        causes.any { it is SocketException } || messages.contains("reset") -> "连接重置"
        else -> "网络 I/O 错误"
    }
}

internal fun formatPreviewAudioProbeResult(result: PreviewAudioProbeResult): String {
    val status = result.httpStatus?.let { "HTTP $it" }
    val mime = result.contentType?.takeIf {
        !it.startsWith("audio/") && it != "application/octet-stream"
    }?.let { "；Content-Type=$it" }.orEmpty()
    val network = result.networkError?.let { "网络异常=$it" }
    return listOfNotNull(status?.plus(mime), network).joinToString("；")
        .ifBlank { "未取得 HTTP 响应" }
}

internal const val MAX_AUTOMATIC_PREVIEW_URL_RETRIES = 1
internal const val DEFAULT_PREVIEW_STREAM_USER_AGENT =
    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/131.0.0.0 Mobile Safari/537.36"

/** Retry only one network/stream-read failure for a remote preview, never for local media. */
internal fun shouldRetryOnlineStreamWithFreshUrl(
    what: Int,
    extra: Int,
    isLocalFile: Boolean,
    retryCount: Int,
): Boolean =
    !isLocalFile &&
        retryCount < MAX_AUTOMATIC_PREVIEW_URL_RETRIES &&
        what == 1 &&
        extra in setOf(Int.MIN_VALUE, -1004)

/**
 * MediaPlayer follows redirects itself; credentials are limited to the exact host of the
 * supplied Referer and are never forwarded to a different CDN host.
 */
internal fun previewHttpRequestHeaders(
    scheme: String?,
    host: String?,
    suppliedHeaders: Map<String, String>,
): Map<String, String> {
    if (scheme?.lowercase() !in setOf("http", "https") || host.isNullOrBlank()) return emptyMap()
    fun supplied(name: String): String? =
        suppliedHeaders.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }
            ?.value?.takeIf { it.isNotBlank() }
    val result = linkedMapOf(
        "User-Agent" to (supplied("User-Agent") ?: DEFAULT_PREVIEW_STREAM_USER_AGENT),
        "Accept" to (supplied("Accept") ?: "audio/*,application/octet-stream;q=0.9,*/*;q=0.8"),
    )
    val referer = supplied("Referer")
    if (referer != null) {
        result["Referer"] = referer
        val refererHost = runCatching { URI(referer).host }.getOrNull()
        val cookie = supplied("Cookie")
        if (!cookie.isNullOrBlank() && refererHost.equals(host, ignoreCase = true)) {
            result["Cookie"] = cookie
        }
    }
    return result
}

/** Production adapter; the underlying engine remains Android MediaPlayer in Phase 1A. */
internal class AndroidPreviewPlayerFactory : PreviewPlayerFactory {
    override fun create(): PreviewPlayer = AndroidPreviewPlayer(MediaPlayer())
}

private class AndroidPreviewPlayer(
    private val delegate: MediaPlayer,
) : PreviewPlayer {
    override val isPlaying: Boolean
        get() = delegate.isPlaying

    override val currentPosition: Int
        get() = delegate.currentPosition

    override val duration: Int
        get() = delegate.duration

    override fun setAudioAttributes(attributes: AudioAttributes) {
        delegate.setAudioAttributes(attributes)
    }

    override fun setOnPreparedListener(listener: (PreviewPlayer) -> Unit) {
        delegate.setOnPreparedListener { listener(this) }
    }

    override fun setOnCompletionListener(listener: (PreviewPlayer) -> Unit) {
        delegate.setOnCompletionListener { listener(this) }
    }

    override fun setOnErrorListener(listener: (PreviewPlayer, what: Int, extra: Int) -> Boolean) {
        delegate.setOnErrorListener { _, what, extra -> listener(this, what, extra) }
    }

    override fun setDataSource(context: Context, uri: Uri) {
        val headers = previewHttpRequestHeaders(uri.scheme, uri.host, emptyMap())
        if (headers.isEmpty()) delegate.setDataSource(context, uri)
        else delegate.setDataSource(context, uri, headers)
    }

    override fun setDataSource(context: Context, uri: Uri, headers: Map<String, String>) {
        val safeHeaders = previewHttpRequestHeaders(uri.scheme, uri.host, headers)
        if (safeHeaders.isEmpty()) delegate.setDataSource(context, uri)
        else delegate.setDataSource(context, uri, safeHeaders)
    }

    override fun prepareAsync() {
        delegate.prepareAsync()
    }

    override fun start() {
        delegate.start()
    }

    override fun pause() {
        delegate.pause()
    }

    override fun stop() {
        delegate.stop()
    }

    override fun seekTo(position: Int) {
        delegate.seekTo(position)
    }

    override fun release() {
        delegate.release()
    }
}
