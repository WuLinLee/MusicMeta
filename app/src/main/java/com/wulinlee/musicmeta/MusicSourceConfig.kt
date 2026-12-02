package com.wulinlee.musicmeta

import java.io.IOException
import org.json.JSONObject
import java.util.LinkedHashMap
import okhttp3.OkHttpClient
import okhttp3.Request

internal data class MusicPlatformOption(val id: String, val label: String)

internal object MusicSourceConfig {
    const val BACKEND_GD_STUDIO = "gdstudio"
    const val BACKEND_FLAC_SITE = "flac"
    const val DEFAULT_BACKEND = BACKEND_GD_STUDIO
    const val DEFAULT_PLATFORM = "netease"

    // Keep this list aligned with GD Studio's published stable-source list.
    // The API docs currently list NetEase, Kuwo, JOOX, and Bilibili.
    val gdStudioPlatforms = listOf(
        MusicPlatformOption("netease", "网易云"),
        MusicPlatformOption("kuwo", "酷我"),
        MusicPlatformOption("joox", "JOOX"),
        MusicPlatformOption("bilibili", "Bilibili"),
    )
    // The flac.music.hi.cn adapter currently implements only NetEase and Kuwo.
    val flacSitePlatforms = listOf(
        MusicPlatformOption("netease", "网易云"),
        MusicPlatformOption("kuwo", "酷我"),
    )

    fun normalizeBackend(value: String?): String = when (value?.trim()?.lowercase()) {
        BACKEND_FLAC_SITE, "flac.music.hi.cn", "flac_site" -> BACKEND_FLAC_SITE
        else -> BACKEND_GD_STUDIO
    }

    fun normalizePlatform(value: String?): String {
        val candidate = value?.trim()?.lowercase().orEmpty()
        // v1.21 and earlier used "wyy" for NetEase.
        val normalized = if (candidate == "wyy") "netease" else candidate
        return (gdStudioPlatforms + flacSitePlatforms).firstOrNull { it.id == normalized }?.id ?: DEFAULT_PLATFORM
    }

    fun platformForBackend(backend: String, value: String?): String {
        val normalized = normalizePlatform(value)
        return platformsFor(backend).firstOrNull { it.id == normalized }?.id ?: DEFAULT_PLATFORM
    }

    fun platformsFor(backend: String): List<MusicPlatformOption> =
        if (normalizeBackend(backend) == BACKEND_FLAC_SITE) flacSitePlatforms else gdStudioPlatforms

    fun platformPreferenceKey(backend: String): String =
        if (normalizeBackend(backend) == BACKEND_FLAC_SITE) "source_platform_flac" else "source_platform_gdstudio"

    fun labelForPlatform(value: String): String =
        (gdStudioPlatforms + flacSitePlatforms)
            .firstOrNull { it.id == normalizePlatform(value) }?.label ?: value

    fun toFlacSitePlatform(value: String): String = when (normalizePlatform(value)) {
        "netease" -> "wyy"
        "kuwo" -> "kuwo"
        else -> throw IOException("flac.music.hi.cn 当前适配器只支持网易云和酷我；请切换到 GD Studio 使用其他平台。")
    }
}

/** Formats a sanitized explanation for non-successful GD Studio HTTP responses. */
internal fun formatGdStudioHttpErrorMessage(statusCode: Int, responseBody: String): String {
    val prefix = "GD Studio API 请求失败：HTTP $statusCode"
    val body = responseBody.trim()
    if (body.isBlank() || body.startsWith("<!doctype html", true) || body.startsWith("<html", true)) {
        return prefix
    }
    val json = runCatching { JSONObject(body) }.getOrNull()
    val detail = listOf(
        json?.optString("msg"),
        json?.optString("message"),
        json?.optString("error"),
        json?.optString("detail"),
    ).firstOrNull { !it.isNullOrBlank() && !it.equals("null", ignoreCase = true) }
        ?: body.takeUnless { it.startsWith("{") || it.startsWith("[") }.orEmpty()
    val safeDetail = detail
        .replace(Regex("(?i)https?://\\S+"), "[网址已隐藏]")
        .replace(Regex("(?i)(cookie|authorization|token|api[_-]?key|signature|sign)\\s*[:=]\\s*[^\\s,;]+"), "\\$1=[敏感值已隐藏]")
        .replace(Regex("(?i)([?&](?:s|sign|signature|token|key)=)[^&\\s]+")) { it.groupValues[1] + "[已隐藏]" }
        .replace(Regex("[\\r\\n\\t]+"), " ")
        .replace(Regex("<[^>]*>"), " ")
        .trim()
        .take(180)
    return if (safeDetail.isBlank()) prefix else "$prefix（$safeDetail）"
}


/** Public GD Studio gateways report business failures with either a non-zero code or a detail field. */
internal fun isGdStudioApiErrorBody(body: String): Boolean = runCatching {
    val json = JSONObject(body)
    val codeError = json.has("code") && json.optInt("code", 0) !in setOf(0, 200)
    val detailError = json.opt("detail")?.toString()
        ?.let { it.isNotBlank() && !it.equals("null", ignoreCase = true) } == true
    codeError || detailError
}.getOrDefault(false)

/** Sliding-window guard for GD Studio's published limit of 50 API requests per five minutes. */
internal class GdStudioRequestWindowBudget(
    private val maximumRequests: Int = 45,
    private val windowMillis: Long = 5 * 60 * 1000L,
) {
    private val requestTimes = java.util.ArrayDeque<Long>()

    @Synchronized
    fun tryAcquire(nowMillis: Long): Boolean {
        while (requestTimes.isNotEmpty() && nowMillis - requestTimes.peekFirst() >= windowMillis) {
            requestTimes.removeFirst()
        }
        if (requestTimes.size >= maximumRequests) return false
        requestTimes.addLast(nowMillis)
        return true
    }
}

internal object GdStudioApiRequestBudget {
    private val budget = GdStudioRequestWindowBudget()

    fun reserve() {
        if (!budget.tryAcquire(System.nanoTime() / 1_000_000L)) {
            throw IOException(
                "GD Studio 请求过于频繁：已达到本地安全上限（5 分钟 45 次），请稍后重试。",
            )
        }
    }
}

/** Shared expiring GET-response cache for GD Studio API calls. */
internal object GdStudioApiSupport {
    const val SEARCH_TTL_MILLIS = 5 * 60 * 1000L
    const val DOWNLOAD_URL_TTL_MILLIS = 15 * 1000L
    const val COVER_URL_TTL_MILLIS = 12 * 60 * 60 * 1000L
    const val LYRIC_TTL_MILLIS = 12 * 60 * 60 * 1000L

    private data class Entry(val body: String, val expiresAt: Long)
    private val cache = object : LinkedHashMap<String, Entry>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Entry>?): Boolean = size > 180
    }

    @Synchronized
    private fun cached(key: String): String? {
        val entry = cache[key] ?: return null
        if (System.nanoTime() / 1_000_000L >= entry.expiresAt) {
            cache.remove(key)
            return null
        }
        return entry.body
    }

    @Synchronized
    private fun store(key: String, body: String, ttlMillis: Long) {
        if (ttlMillis > 0L && body.isNotBlank()) {
            cache[key] = Entry(body, System.nanoTime() / 1_000_000L + ttlMillis)
        }
    }

    /** Low-level HTTP/cache primitive. Build signed API calls with GdStudioApiClient. */
    fun getText(client: OkHttpClient, request: Request, ttlMillis: Long = 0L): String {
        val cacheUrl = request.url.newBuilder().removeAllQueryParameters("s").build().toString()
        val formBody = request.body as? okhttp3.FormBody
        val formKey = formBody?.let { form ->
            (0 until form.size)
                .filter { form.encodedName(it) != "s" }
                .joinToString("&") { index ->
                    "${form.encodedName(index)}=${form.encodedValue(index)}"
                }
        }.orEmpty()
        // POST parameters live in the body, not the URL. Include them in the cache key so
        // different search terms / track IDs can never receive each other's cached response.
        val key = "${request.method}:$cacheUrl:$formKey"
        if (ttlMillis > 0L) cached(key)?.let { return it }

        val isOtterMusicProxy = request.url.host == GdStudioApiClient.OTTER_PROXY_HOST &&
            request.url.encodedPath == "/music-api"
        if (request.url.encodedPath.endsWith("/api.php") || isOtterMusicProxy) {
            GdStudioApiRequestBudget.reserve()
        }
        val body = client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                val errorBody = runCatching { response.body?.string().orEmpty() }.getOrDefault("")
                val message = formatGdStudioHttpErrorMessage(response.code, errorBody)
                val endpointContext = if (request.url.encodedPath.endsWith("/api.php")) {
                    "；请求主机=${request.url.host}, 实际响应主机=${response.request.url.host}, " +
                        "hostChanged=${request.url.host != response.request.url.host}"
                } else {
                    ""
                }
                throw IOException(message + endpointContext)
            }
            val content = response.body?.string() ?: throw IOException("GD Studio API 返回空内容。")
            val trimmed = content.trimStart()
            if (trimmed.startsWith("<!doctype html", true) || trimmed.startsWith("<html", true)) {
                throw IOException("GD Studio 返回了网页而不是 API 数据，可能暂时不可用或需要稍后重试。")
            }
            content
        }
        if (!isGdStudioApiErrorBody(body)) store(key, body, ttlMillis)
        return body
    }
}

/** All page sizes share one cached 100-track batch. */
internal fun playlistBatchCacheKey(mode: String, playlistId: String, pageSize: Int, page: Int): String {
    val safeSize = pageSize.coerceAtLeast(1)
    val safePage = page.coerceAtLeast(1)
    val firstTrackOffset = (safePage - 1) * safeSize
    val batch = firstTrackOffset / 100 + 1
    return "$mode:$playlistId:100:$batch"
}
