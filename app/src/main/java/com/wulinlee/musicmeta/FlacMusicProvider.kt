package com.wulinlee.musicmeta

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Adapter for flac.music.hi.cn's public AJAX interface.
 *
 * The site requires its own browser-generated SafeLine verification cookies on some
 * visits. The caller supplies cookies from the embedded WebView; this class does not
 * attempt to solve or bypass any verification challenge.
 */
data class PreviewLyrics(val original: String = "", val translated: String = "")

data class FlacSiteSong(
    val id: String,
    val platform: String,
    val title: String,
    val artist: String,
    val album: String,
    val sign: String,
    val time: String,
    val coverUrl: String,
    val coverId: String = "",
    val lyricId: String = id,
    val urlId: String = id,
    val durationMs: Long = 0L,
    val upstreamPlatform: String = "",
    val upstreamMediaId: String = "",
)

internal fun gdStudioUrlLookupId(song: FlacSiteSong): String =
    song.urlId.takeIf { it.isNotBlank() } ?: song.id

internal fun flacSiteDownloadUrlCacheKey(song: FlacSiteSong, format: String, bitrate: String): String =
    listOf(
        song.platform,
        song.id,
        song.upstreamPlatform,
        song.upstreamMediaId,
        format.lowercase(),
        bitrate,
        song.time,
        song.sign,
    ).joinToString("|")

/** hi.cn search result field used by the upgraded request signature in place of a numeric song id. */
internal fun flacSiteMediaId(song: JSONObject): String =
    listOf("media_id", "mediaId")
        .map { song.optString(it).trim() }
        .firstOrNull { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
        .orEmpty()

/** Normalize the platform returned by search to the value getUrl/getLyric must send back. */
internal fun hiCnUpstreamPlatform(responsePlatform: String?, requestPlatform: String): String {
    fun normalizeMyhkw(value: String): String =
        value.trim().lowercase().let { if (it.startsWith("myhkw:")) "myhkw" else it }

    val response = normalizeMyhkw(responsePlatform.orEmpty())
    val requested = normalizeMyhkw(requestPlatform)
    return if (response == "myhkw") "myhkw" else requested
}

/**
 * Resolve the exact hi.cn (platform, songid) pair for getUrl/getLyric.
 * The upgraded myhkw adapter requires media_id; legacy Kuwo keeps using its numeric id.
 */
internal fun hiCnRequestPlatformAndId(song: FlacSiteSong): Pair<String, String> {
    val upstreamPlatform = song.upstreamPlatform.trim().ifBlank {
        when (song.platform.trim().lowercase()) {
            "wyy", "netease" -> "myhkw"
            else -> song.platform.trim().lowercase()
        }
    }
    val upstreamSongId = if (upstreamPlatform == "myhkw") {
        song.upstreamMediaId.trim().ifBlank {
            throw IOException("缺少新版 hi.cn media_id；请重新搜索该歌曲后再试。")
        }
    } else {
        song.upstreamMediaId.trim().ifBlank { song.id }
    }
    return upstreamPlatform to upstreamSongId
}

internal fun hiCnSearchFormBody(
    keyword: String,
    requestPlatform: String,
    searchType: String?,
): FormBody = FormBody.Builder()
    .add("platform", requestPlatform)
    .apply {
        if (searchType != null) add("type", searchType)
    }
    .add("keyword", keyword.trim())
    .add("page", "1")
    .add("size", "20")
    .build()

internal fun hiCnUrlFormBody(
    requestPlatform: String,
    requestSongId: String,
    format: String,
    bitrate: String,
    time: String,
    sign: String,
): FormBody = FormBody.Builder()
    .add("platform", requestPlatform)
    .add("songid", requestSongId)
    .add("format", format)
    .add("bitrate", bitrate)
    .add("time", time)
    .add("sign", sign)
    .build()

internal fun hiCnLyricFormBody(
    requestPlatform: String,
    requestSongId: String,
    time: String,
    sign: String,
): FormBody = FormBody.Builder()
    .add("platform", requestPlatform)
    .add("songid", requestSongId)
    .add("time", time)
    .add("sign", sign)
    .build()

internal fun sameRestoredSourcePlatform(left: String, right: String): Boolean {
    fun canonical(value: String): String = when (value.trim().lowercase()) {
        "wyy", "netease", "myhkw" -> "netease"
        else -> value.trim().lowercase()
    }
    return canonical(left) == canonical(right)
}

/** Pick the fresh hi.cn candidate that still represents the service-restored track. */
internal fun selectRestoredSourceCandidate(
    restored: FlacSiteSong,
    candidates: List<FlacSiteSong>,
): FlacSiteSong? {
    val restoredId = restored.id.trim()
    if (restoredId.isBlank()) return null
    return candidates.firstOrNull { candidate ->
        candidate.id.trim() == restoredId &&
            sameRestoredSourcePlatform(candidate.platform, restored.platform)
    }
}

/**
 * Parse one hi.cn search row. `platform` is the internal marker stored on the candidate
 * (NetEase keeps the legacy `wyy` alias); `requestUpstreamPlatform` is the platform value
 * the search request used, and the response `platform` / `media_id` are retained in memory
 * for the upgraded getUrl/getLyric protocol.
 */
internal fun parseHiCnSong(
    song: JSONObject?,
    platform: String,
    requestUpstreamPlatform: String,
): FlacSiteSong? {
    if (song == null) return null
    val mediaId = flacSiteMediaId(song)
    val id = flacSiteSongId(song).ifBlank { mediaId }
    val title = song.optString("name").ifBlank { song.optString("title") }
    if (id.isBlank() || title.isBlank()) return null
    val artistValue = song.opt("artist")
    val artist = when (artistValue) {
        is JSONArray -> (0 until artistValue.length()).mapNotNull { i ->
            when (val a = artistValue.opt(i)) {
                is JSONObject -> a.optString("name").ifBlank { null }
                is String -> a.trim().ifBlank { null }
                else -> null
            }
        }.joinToString(" / ")
        is JSONObject -> artistValue.optString("name")
        is String -> artistValue
        else -> song.optString("artists")
            .ifBlank { song.optString("singer") }
            .ifBlank { song.optString("artistName") }
    }
    return FlacSiteSong(
        id = id,
        platform = platform,
        title = title,
        artist = artist.ifBlank { "未知歌手" },
        album = song.optString("album_name")
            .ifBlank { song.optString("album") }
            .ifBlank { song.optString("albumName") },
        sign = song.optString("sign"),
        time = song.optString("time"),
        coverUrl = normalizeCoverUrl(
            listOf(
                song.optString("pic_url"),
                song.optString("coverUrl"),
                song.optString("cover"),
                song.optString("pic"),
                song.optString("picurl"),
                song.optString("album_img"),
            ).firstOrNull { it.isNotBlank() && !it.equals("null", ignoreCase = true) }.orEmpty()
        ),
        coverId = listOf(song.optString("pic_id"), song.optString("picId"), song.optString("picture_id"))
            .firstOrNull { it.isNotBlank() && !it.equals("null", ignoreCase = true) }.orEmpty(),
        lyricId = song.optString("lyric_id").ifBlank { song.optString("lyricId") }.ifBlank { id },
        urlId = song.optString("url_id").ifBlank { id },
        durationMs = parseFlacSongDurationMs(song),
        upstreamPlatform = hiCnUpstreamPlatform(song.optString("platform"), requestUpstreamPlatform),
        upstreamMediaId = mediaId,
    )
}

internal fun parseFlacSongDurationMs(song: JSONObject): Long {
    val raw = listOf("dt", "duration_ms", "duration", "length")
        .asSequence()
        .mapNotNull { key ->
            song.optString(key).trim().takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
        }
        .mapNotNull { value ->
            value.toDoubleOrNull()?.takeIf { it > 0.0 }?.let { number ->
                if (number < 10_000.0) (number * 1_000.0).toLong() else number.toLong()
            } ?: run {
                val parts = value.split(':').mapNotNull { it.toLongOrNull() }
                when (parts.size) {
                    2 -> (parts[0] * 60L + parts[1]) * 1_000L
                    3 -> (parts[0] * 3_600L + parts[1] * 60L + parts[2]) * 1_000L
                    else -> null
                }
            }
        }
        .firstOrNull()
    return raw?.takeIf { it > 0L } ?: 0L
}

internal fun normalizeCoverUrl(raw: String?): String {
    val value = raw?.trim().orEmpty()
    return when {
        value.isBlank() || value.equals("null", ignoreCase = true) -> ""
        value.startsWith("//") -> "https:$value"
        value.startsWith("http://", ignoreCase = true) -> "https://" + value.substringAfter("://")
        value.startsWith("https://", ignoreCase = true) -> value
        else -> ""
    }
}

/** The hi.cn contract defines `id` as the track identifier; use legacy aliases only if absent. */
internal fun flacSiteSongId(song: JSONObject): String =
    flacSiteSongId(
        mapOf(
            "id" to runCatching { song.get("id").toString().takeUnless { it == "null" } }.getOrNull(),
            "rid" to runCatching { song.get("rid").toString().takeUnless { it == "null" } }.getOrNull(),
            "songid" to runCatching { song.get("songid").toString().takeUnless { it == "null" } }.getOrNull(),
        ),
    )

internal fun flacSiteSongId(song: Map<String, String?>): String =
    song["id"].orEmpty().ifBlank { song["rid"].orEmpty() }.ifBlank { song["songid"].orEmpty() }

/** Check for the two browser session cookies; sl_jwt_sign may legitimately be empty. */
internal fun hasRequiredFlacSiteCookies(cookieHeader: String?): Boolean {
    val cookies = linkedMapOf<String, String>()
    cookieHeader.orEmpty().split(';').forEach { part ->
        val separator = part.indexOf('=')
        if (separator <= 0) return@forEach
        val name = part.substring(0, separator).trim()
        val value = part.substring(separator + 1).trim()
        if (name.isNotBlank()) cookies[name] = value
    }
    return !cookies["sl-session"].isNullOrBlank() &&
        !cookies["sl_jwt_session"].isNullOrBlank()
}

/** Safe diagnostic only: never expose Cookie values in an error report. */
internal fun flacSiteSessionCookieState(cookieHeader: String?): String = when {
    cookieHeader.isNullOrBlank() -> "未提供"
    hasRequiredFlacSiteCookies(cookieHeader) -> "完整"
    else -> "不完整"
}

/** True when the API body is an HTML document rather than JSON. */
internal fun isFlacSiteHtmlDocument(body: String): Boolean {
    val trimmed = body.trimStart().removePrefix("\uFEFF").trimStart()
    return trimmed.startsWith("<!doctype html", ignoreCase = true) ||
        trimmed.startsWith("<html", ignoreCase = true)
}

/** True only for HTML responses carrying recognizable SafeLine / challenge markers. */
internal fun isFlacSiteHtmlResponse(body: String): Boolean {
    if (!isFlacSiteHtmlDocument(body)) return false
    val sample = body.take(64 * 1024).lowercase()
    return listOf("safeline", "sl-challenge", "sl_challenge", "captcha", "人机验证", "访问验证")
        .any { marker -> sample.contains(marker) }
}

internal fun formatFlacSiteHtmlResponseError(body: String): String =
    if (isFlacSiteHtmlResponse(body)) {
        "下载站返回了 SafeLine 访问验证页面（HTTP 200 HTML），并非搜索结果。可打开下载站页面，让 WebView 自动获取会话后重试。"
    } else {
        "下载站接口返回 HTML 而不是 JSON；未检测到访问拦截标记，可能是接口重定向到首页或站点异常。"
    }

/** Open the hi.cn page only when the response explicitly identifies an interactive challenge. */
internal fun shouldOpenFlacSessionPage(
    errorMessage: String,
    backend: String = MusicSourceConfig.BACKEND_FLAC_SITE,
): Boolean =
    backend == MusicSourceConfig.BACKEND_FLAC_SITE &&
        (
            errorMessage.contains("HTTP 468", ignoreCase = true) ||
                errorMessage.contains("SafeLine", ignoreCase = true) ||
                errorMessage.contains("challenge", ignoreCase = true)
        )

internal fun flacSiteCookieHeaderForRequest(cookieHeader: String?): String? =
    cookieHeader?.takeIf { it.isNotBlank() }

/** Merge Set-Cookie response pairs into the WebView Cookie header without copying attributes. */
internal fun mergeFlacSiteCookieHeader(
    existingCookie: String?,
    setCookieHeaders: List<String>,
): String? {
    val cookies = linkedMapOf<String, String>()
    existingCookie.orEmpty().split(';').forEach { part ->
        val separator = part.indexOf('=')
        if (separator <= 0) return@forEach
        val name = part.substring(0, separator).trim()
        val value = part.substring(separator + 1).trim()
        // An empty cookie value is still a cookie (for example, sl_jwt_sign=).
        if (name.isNotBlank()) cookies[name] = value
    }
    setCookieHeaders.forEach { header ->
        val pair = header.substringBefore(';').trim()
        val separator = pair.indexOf('=')
        if (separator <= 0) return@forEach
        val name = pair.substring(0, separator).trim()
        val value = pair.substring(separator + 1).trim()
        if (name.isBlank()) return@forEach
        if (isExpiredFlacSetCookie(header)) cookies.remove(name) else cookies[name] = value
    }
    return cookies.entries.joinToString("; ") { (name, value) -> "$name=$value" }
        .takeIf(String::isNotBlank)
}

/** Only explicit Max-Age / Expires directives remove a cookie during Set-Cookie merging. */
private fun isExpiredFlacSetCookie(header: String): Boolean =
    header.split(';').drop(1).any { rawAttribute ->
        val attribute = rawAttribute.trim()
        when {
            attribute.startsWith("max-age=", ignoreCase = true) ->
                attribute.substringAfter('=').trim().toLongOrNull()?.let { it <= 0L } == true
            attribute.startsWith("expires=", ignoreCase = true) ->
                runCatching {
                    java.time.ZonedDateTime.parse(
                        attribute.substringAfter('=').trim(),
                        java.time.format.DateTimeFormatter.RFC_1123_DATE_TIME,
                    ).toInstant().isBefore(java.time.Instant.now())
                }.getOrDefault(false)
            else -> false
        }
    }

/** Short-lived, bounded cache for direct URLs returned by flac.music.hi.cn. */
internal object FlacSiteDownloadUrlCache {
    const val TTL_MILLIS = 50 * 60 * 1000L
    private const val MAX_ENTRIES = 100

    private data class Entry(val url: String, val expiresAt: Long)
    private val cache = object : LinkedHashMap<String, Entry>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Entry>?): Boolean =
            size > MAX_ENTRIES
    }

    @Synchronized
    fun get(key: String): String? {
        val entry = cache[key] ?: return null
        if (System.nanoTime() / 1_000_000L >= entry.expiresAt) {
            cache.remove(key)
            return null
        }
        return entry.url
    }

    @Synchronized
    fun put(key: String, url: String) {
        if (url.startsWith("https://") || url.startsWith("http://")) {
            cache[key] = Entry(url, System.nanoTime() / 1_000_000L + TTL_MILLIS)
        }
    }

    @Synchronized
    fun remove(key: String) {
        cache.remove(key)
    }
}

private fun sanitizeFlacSiteApiDetail(detail: String): String =
    detail
        .replace(Regex("""(?i)https?://\S+"""), "[网址已隐藏]")
        .replace(Regex("""(?i)\b(set-cookie|cookie)\s*[:=]\s*[^,;；\r\n]+""")) {
            it.groupValues[1] + "=[敏感值已隐藏]"
        }
        .replace(Regex("""(?i)\b(authorization|token|api[_-]?key|sign|signature)\s*[:=]\s*[^\s,;；]+""")) {
            it.groupValues[1] + "=[敏感值已隐藏]"
        }
        .replace(Regex("""<[^>]*>"""), " ")
        .replace(Regex("""[\r\n\t]+"""), " ")
        .trim()
        .take(320)

internal fun formatFlacSiteApiError(
    code: Int,
    detail: String,
    operation: String,
    diagnosticContext: String? = null,
): String? {
    if (code == 0 || code == 200) return null
    fun withContext(message: String): String {
        val extra = diagnosticContext?.trim()?.takeIf { it.isNotBlank() }?.let { "，$it" }.orEmpty()
        return "下载站接口业务错误（HTTP 2xx，API code=$code，操作=$operation$extra）：$message"
    }
    // Preserve available server details while redacting request URLs and credentials.
    val safeDetail = sanitizeFlacSiteApiDetail(detail)
    if (code == -1 && safeDetail.contains("仅支持", ignoreCase = true) &&
        safeDetail.contains("MP3", ignoreCase = true)
    ) {
        return withContext(
            "当前 hi.cn 新版 myhkw 上游仅支持 MP3 音频，无法提供 FLAC；应用不会自动降级，请改选 MP3，或手动切换到仍支持 FLAC 的音源。",
        )
    }
    // Prefer the precise per-track error over the generic "-1" wrapper. Otherwise users are
    // incorrectly sent to the verification WebView for songs the endpoint simply cannot resolve.
    if (code == -1 && (
            safeDetail.contains("Song not found", ignoreCase = true) ||
                safeDetail.contains("invalid response", ignoreCase = true)
        )
    ) {
        return withContext(if (operation.contains("下载地址")) {
            "下载站无法解析该候选歌曲的下载地址：曲目可能已失效，或此版本在当前平台暂不可用。请重新搜索并选择其他候选；如果仍失败，可切换 API 服务或稍后重试。"
        } else {
            "下载站暂时无法处理这次$operation；该平台或候选可能暂不可用，请稍后重试。"
        })
    }
    if (code == 468 || safeDetail.contains("验证") || safeDetail.contains("challenge", ignoreCase = true)) {
        return withContext("下载站要求网页访问验证。请先在下方网站页面完成验证，再重新搜索。")
    }
    if (code == -1 && safeDetail.contains("接口请求失败")) {
        val serverDetail = safeDetail.ifBlank { "接口请求失败" }
        return withContext(
            "$serverDetail。服务器没有提供明确的拦截原因；可能是下载站接口或所选音源暂时不可用，请稍后重试。",
        )
    }
    val message = safeDetail.ifBlank { "请稍后重试" }
    return withContext("下载站接口返回错误 $code：$message")
}

internal fun isFlacInvalidCandidateError(error: Throwable): Boolean {
    val messages = throwableTree(error)
        .mapNotNull { it.message }
        .joinToString(" ")
    return messages.contains("Song not found", ignoreCase = true) ||
        messages.contains("invalid response", ignoreCase = true) ||
        messages.contains("无法解析该候选歌曲")
}

/** Generic HiCN code -1 errors may be transient or candidate-specific; retry once in-provider. */
internal fun isFlacRetryableResolutionError(error: Throwable): Boolean {
    if (isFlacInvalidCandidateError(error)) return true
    val messages = throwableTree(error).mapNotNull { it.message }
    return messages.any { message ->
        message.contains("下载站接口暂时无法处理请求（-1）") ||
            (message.contains("接口请求失败", ignoreCase = true) &&
                message.contains("-1", ignoreCase = true))
    }
}


internal fun gdStudioSearchKeywords(
    keyword: String,
    fallbackKeyword: String?,
    allowSecondaryKeyword: Boolean = true,
): List<String> {
    val primary = keyword.trim()
    val fallback = fallbackKeyword?.trim().orEmpty()
    val candidates = if (allowSecondaryKeyword) listOf(primary, fallback) else listOf(primary)
    return candidates
        .filter { it.isNotBlank() }
        .distinctBy { value -> value.lowercase().filter { it.isLetterOrDigit() } }
}

internal fun formatGdStudioNoCandidatesMessage(): String =
    "GD Studio 没有搜索到候选歌曲：可能是当前平台暂无此版本，或关键词不匹配。请改用歌名搜索或稍后重试；如需换源，请在设置中手动选择。"

/**
 * Inspect both cause and suppressed exception chains. The GD Studio host failover adapter may
 * suppress an earlier failure when the second host fails at the transport layer; retaining the
 * chain helps report the actual failure without changing the user's selected source.
 */
private fun throwableTree(root: Throwable): Sequence<Throwable> = sequence {
    val queue = java.util.ArrayDeque<Throwable>()
    val seen = java.util.Collections.newSetFromMap(
        java.util.IdentityHashMap<Throwable, Boolean>(),
    )
    queue.addLast(root)
    while (queue.isNotEmpty()) {
        val current = queue.removeFirst()
        if (!seen.add(current)) continue
        yield(current)
        current.cause?.let { queue.addLast(it) }
        current.suppressed.forEach { queue.addLast(it) }
    }
}

internal fun isGdStudioNoCandidatesError(error: Throwable): Boolean =
    throwableTree(error).any {
        it.message?.contains("GD Studio 没有搜索到候选歌曲") == true
    }

/** Require exact normalized titles and compatible artists when retrying candidates on the same platform. */
internal fun samePlatformCandidateMatches(
    requestedTitle: String,
    requestedArtist: String,
    candidateTitle: String,
    candidateArtist: String,
): Boolean {
    fun normalize(value: String): String = value.trim().lowercase().filter { it.isLetterOrDigit() }
    val requestedTitleKey = normalize(requestedTitle)
    if (requestedTitleKey.isBlank() || requestedTitleKey != normalize(candidateTitle)) return false
    val requestedArtistKey = normalize(requestedArtist.substringBefore(" / "))
    val candidateArtistKey = normalize(candidateArtist.substringBefore(" / "))
    return requestedArtistKey.isBlank() || candidateArtistKey.isBlank() ||
        candidateArtistKey.contains(requestedArtistKey) || requestedArtistKey.contains(candidateArtistKey)
}

internal class LegacyFlacMusicProviderEngine : LegacyMusicProviderOperations {
    private val client = OkHttpClient.Builder()
        .followRedirects(true)
        .callTimeout(25, TimeUnit.SECONDS)
        .build()

    private data class HiCnCookieWarmupEntry(
        val inputCookie: String,
        val resultCookie: String?,
        val expiresAtElapsedMs: Long,
    )

    @Volatile
    private var hiCnCookieWarmupEntry: HiCnCookieWarmupEntry? = null

    /**
     * Warm up the public site when practical and reuse any browser-issued session cookies.
     *
     * Do not require SafeLine cookies before calling the AJAX API: other working clients
     * send the same POST endpoints with Origin/Referer and no explicit Cookie header.
     * The API response, not a missing-cookie guess, decides whether a challenge is present.
     */
    @Synchronized
    private fun prepareHiCnCookie(cookie: String?, userAgent: String): String? {
        val inputCookie = cookie.orEmpty()
        val now = System.nanoTime() / 1_000_000L
        if (inputCookie.isBlank()) {
            hiCnCookieWarmupEntry = HiCnCookieWarmupEntry(
                inputCookie = inputCookie,
                resultCookie = null,
                expiresAtElapsedMs = now + 60 * 1000L,
            )
            return null
        }
        hiCnCookieWarmupEntry?.let { cached ->
            if (cached.inputCookie == inputCookie && now < cached.expiresAtElapsedMs) {
                return cached.resultCookie
            }
        }

        val request = Request.Builder()
            .url("https://flac.music.hi.cn/")
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("User-Agent", userAgent.ifBlank { fallbackUserAgent })
            .header("Referer", "https://flac.music.hi.cn/")
            .apply {
                if (inputCookie.isNotBlank()) header("Cookie", inputCookie)
            }
            .get()
            .build()

        val preparedCookie = try {
            client.newBuilder()
                .callTimeout(10, TimeUnit.SECONDS)
                .build()
                .newCall(request)
                .execute()
                .use { response ->
                    if (!response.isSuccessful) cookie
                    else mergeFlacSiteCookieHeader(cookie, response.headers("Set-Cookie"))
                }
        } catch (error: IOException) {
            if (error.message.orEmpty().contains("HTTP 468")) throw error
            // Homepage warm-up is best-effort. A normal AJAX request must still be attempted
            // even when the homepage does not issue cookies or is temporarily unavailable.
            cookie
        }

        hiCnCookieWarmupEntry = HiCnCookieWarmupEntry(
            inputCookie = inputCookie,
            resultCookie = preparedCookie,
            expiresAtElapsedMs = now + 60 * 1000L,
        )
        return preparedCookie
    }

    private fun searchGdStudioCandidates(
        keyword: String,
        fallbackKeyword: String?,
        source: String,
        allowSecondaryKeyword: Boolean,
    ): List<FlacSiteSong> {
        var candidates: List<FlacSiteSong> = emptyList()
        for (searchKeyword in gdStudioSearchKeywords(keyword, fallbackKeyword, allowSecondaryKeyword)) {
            candidates = searchGdStudio(searchKeyword, source)
            if (candidates.isNotEmpty()) break
        }
        if (candidates.isEmpty()) throw IOException(formatGdStudioNoCandidatesMessage())
        return candidates
    }

    override suspend fun search(
        keyword: String,
        platform: String,
        cookie: String?,
        userAgent: String,
        backend: String,
        fallbackKeyword: String?,
        forceRefresh: Boolean,
        allowSecondaryKeyword: Boolean,
    ): List<FlacSiteSong> = withContext(Dispatchers.IO) {
        if (keyword.isBlank()) throw IOException("请输入要搜索的歌名或歌手。")
        val selectedBackend = MusicSourceConfig.normalizeBackend(backend)
        // Normalize against the selected backend, not the union of all known platform IDs.
        // A stale saved value such as Kuwo must never be sent to GD Studio as an unsupported source.
        val source = MusicSourceConfig.platformForBackend(selectedBackend, platform)
        val cacheKey = "$selectedBackend:$source:${keyword.trim().lowercase()}"
        if (forceRefresh) MusicSourceSearchCache.invalidate(cacheKey)
        else MusicSourceSearchCache.get(cacheKey)?.let {
            RecentOperationTrace.record(
                RecentOperationTrace.start(),
                if (selectedBackend == MusicSourceConfig.BACKEND_GD_STUDIO) "GD Studio" else "hi.cn",
                source, "search", "缓存", "HTTP 200",
            )
            return@withContext it
        }

        val songs = if (selectedBackend == MusicSourceConfig.BACKEND_GD_STUDIO) {
            // Respect the backend and platform selected by the user. GD Studio failures must
            // remain visible instead of silently searching hi.cn or another music catalogue.
            searchGdStudioCandidates(keyword, fallbackKeyword, source, allowSecondaryKeyword)
        } else {
            val traceStartedAt = RecentOperationTrace.start()
            val phaseProbe = NetworkPhaseProbe()
            try {
                val candidates = searchFlacSite(keyword, source, cookie, userAgent, phaseProbe)
                if (candidates.isEmpty()) throw IOException("flac.music.hi.cn 没有搜索到歌曲。")
                RecentOperationTrace.record(
                    traceStartedAt, "hi.cn", source, "search", "直连", "HTTP 200",
                    networkPhases = phaseProbe.snapshot(),
                )
                candidates
            } catch (error: Exception) {
                if (error !is CancellationException) {
                    RecentOperationTrace.record(
                        traceStartedAt, "hi.cn", source, "search", "直连",
                        safeOperationFailureResult(error),
                        networkPhases = phaseProbe.snapshot(),
                    )
                }
                throw error
            }
        }
        if (songs.isEmpty()) throw IOException("没有搜索到歌曲。")
        MusicSourceSearchCache.put(cacheKey, songs)
        songs
    }

    override suspend fun resolveDownloadUrl(
        song: FlacSiteSong,
        format: String,
        bitrate: String,
        cookie: String?,
        userAgent: String,
    ): String = withContext(Dispatchers.IO) {
        val normalizedFormat = format.lowercase().takeIf { it in setOf("flac", "mp3") }
            ?: throw IOException("不支持的下载格式。")
        val actualBitrate = when (normalizedFormat) {
            "flac" -> "2000"
            else -> bitrate.takeIf { it in setOf("128", "320") } ?: "320"
        }
        if (song.platform.startsWith("gd:")) {
            val gdBitrate = if (normalizedFormat == "flac") "999" else actualBitrate
            return@withContext resolveGdStudioUrl(song, gdBitrate, userAgent)
        }
        // The open-source FlacMusic client documents these direct URLs as valid for about
        // one hour. Reuse them for 50 minutes to avoid repeatedly hitting getUrl for the
        // same track/quality, while leaving a safety margin before expiry.
        val cacheKey = flacSiteDownloadUrlCacheKey(song, normalizedFormat, actualBitrate)
        FlacSiteDownloadUrlCache.get(cacheKey)?.let {
            RecentOperationTrace.record(
                RecentOperationTrace.start(), "hi.cn", song.platform, "url", "缓存", "HTTP 200",
            )
            return@withContext it
        }
        val traceStartedAt = RecentOperationTrace.start()
        val phaseProbe = NetworkPhaseProbe()
        try {
        val (requestPlatform, requestSongId) = hiCnRequestPlatformAndId(song)
        val request = baseRequest(apiUrl("getUrl"), prepareHiCnCookie(cookie, userAgent), userAgent)
            .post(
                hiCnUrlFormBody(
                    requestPlatform = requestPlatform,
                    requestSongId = requestSongId,
                    format = normalizedFormat,
                    bitrate = actualBitrate,
                    time = song.time,
                    sign = song.sign,
                ),
            )
            .build()
        val body = executeBody(request, phaseProbe).trim()
        val direct = if (body.startsWith("http://") || body.startsWith("https://")) {
            body
        } else {
            val root = try {
                JSONObject(body)
            } catch (e: Exception) {
                throw IOException("下载站没有返回有效的下载地址；可能需要先在网页中完成访问验证。", e)
            }
            try {
                checkApiCode(
                    root,
                    "下载地址解析",
                    "平台=$requestPlatform，会话Cookie=${flacSiteSessionCookieState(cookie)}",
                )
            } catch (error: IOException) {
                throw IOException(
                    "hi.cn getUrl 请求诊断：platform=$requestPlatform, " +
                        "songidKind=${if (requestPlatform == "myhkw") "media_id" else "legacy_id"}, " +
                        "format=$normalizedFormat, bitrate=$actualBitrate, " +
                        "hasTime=${song.time.isNotBlank()}, hasSign=${song.sign.isNotBlank()}；" +
                        error.message.orEmpty(),
                    error,
                )
            }
            root.optString("url")
                .ifBlank { root.optJSONObject("data")?.optString("url").orEmpty() }
        }
        val uri = runCatching { android.net.Uri.parse(direct) }.getOrNull()
        if (uri == null || uri.scheme?.lowercase() !in setOf("http", "https") || uri.host.isNullOrBlank()) {
            throw IOException("下载站没有返回有效的 HTTP/HTTPS 音频地址。")
        }
        FlacSiteDownloadUrlCache.put(cacheKey, direct)
        RecentOperationTrace.record(
            traceStartedAt, "hi.cn", song.platform, "url", "直连", "HTTP 200",
            networkPhases = phaseProbe.snapshot(),
        )
        direct
        } catch (error: Exception) {
            if (error !is CancellationException) {
                RecentOperationTrace.record(
                    traceStartedAt, "hi.cn", song.platform, "url", "直连",
                    safeOperationFailureResult(error),
                    networkPhases = phaseProbe.snapshot(),
                )
            }
            throw error
        }
    }

    override fun invalidateDownloadUrlForSource(
        song: FlacSiteSong,
        format: String,
        bitrate: String,
    ) {
        if (song.platform.startsWith("gd:")) {
            val normalizedFormat = format.lowercase()
            val actualBitrate = when (normalizedFormat) {
                "flac" -> "999"
                else -> bitrate.takeIf { it in setOf("128", "320") } ?: "320"
            }
            GdStudioApiClient.clearDownloadUrlCache(
                source = song.platform.removePrefix("gd:").ifBlank { "netease" },
                id = gdStudioUrlLookupId(song),
                bitrate = actualBitrate,
            )
        } else {
            val normalizedFormat = format.lowercase().let { if (it == "flac") "flac" else "mp3" }
            val actualBitrate = when (normalizedFormat) {
                "flac" -> "2000"
                else -> bitrate.takeIf { it in setOf("128", "320") } ?: "320"
            }
            FlacSiteDownloadUrlCache.remove(
                flacSiteDownloadUrlCacheKey(song, normalizedFormat, actualBitrate),
            )
        }
    }

    override suspend fun resolveDownloadUrlForSource(
        song: FlacSiteSong,
        format: String,
        bitrate: String,
        cookie: String?,
        userAgent: String,
    ): Pair<String, Boolean> = withContext(Dispatchers.IO) {
        val requestedFromGdStudio = song.platform.startsWith("gd:")
        var didRetryFlacResolution = false
        try {
            resolveDownloadUrl(song, format, bitrate, cookie, userAgent) to requestedFromGdStudio
        } catch (error: CancellationException) {
            throw error
        } catch (primaryError: Exception) {
            // Retry only within the same hi.cn platform. Never switch the selected backend or
            // platform automatically; the user controls source changes in Settings.
            if (!requestedFromGdStudio && isFlacRetryableResolutionError(primaryError)) {
                didRetryFlacResolution = true
                val refreshKeywords = gdStudioSearchKeywords(
                    listOf(song.title, song.artist).filter { it.isNotBlank() }.joinToString(" "),
                    song.title,
                )
                val refreshedCandidates = mutableListOf<FlacSiteSong>()
                for (keyword in refreshKeywords) {
                    try {
                        val freshCandidates = search(
                            keyword = keyword,
                            platform = song.platform,
                            cookie = cookie,
                            userAgent = userAgent,
                            backend = MusicSourceConfig.BACKEND_FLAC_SITE,
                            forceRefresh = true,
                        )
                        refreshedCandidates += freshCandidates.filter { candidate ->
                            samePlatformCandidateMatches(
                                song.title,
                                song.artist,
                                candidate.title,
                                candidate.artist,
                            )
                        }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (refreshError: Exception) {
                        primaryError.addSuppressed(refreshError)
                    }
                }

                val retryCandidates = refreshedCandidates
                    .distinctBy {
                        listOf(it.id, it.upstreamPlatform, it.upstreamMediaId, it.time, it.sign)
                            .joinToString("|")
                    }
                    .sortedBy { candidate ->
                        when {
                            candidate.id == song.id &&
                                (candidate.time != song.time || candidate.sign != song.sign) -> 0
                            candidate.id != song.id -> 1
                            else -> 2
                        }
                    }
                    .take(3)

                for (candidate in retryCandidates) {
                    try {
                        val url = resolveDownloadUrl(candidate, format, bitrate, cookie, userAgent)
                        return@withContext url to false
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (retryError: Exception) {
                        // Preserve which same-platform candidate failed so the copied report
                        // can distinguish stale IDs from a general endpoint failure.
                        val candidateContext = IOException(
                            "hi.cn 同平台候选重试失败：平台=${candidate.platform}，歌曲=${candidate.title}，曲目ID=${candidate.id}；原因=${retryError.message.orEmpty()}",
                            retryError,
                        )
                        primaryError.addSuppressed(candidateContext)
                    }
                }
            }

            val provider = if (requestedFromGdStudio) "GD Studio" else "flac.music.hi.cn"
            val guidance = when {
                requestedFromGdStudio ->
                    "未自动切换 API 服务或音乐平台；请检查 GD Studio 接口状态，或由你在设置中手动选择其他服务后重试。"
                didRetryFlacResolution ->
                    "已在 hi.cn 的同一音乐平台内刷新搜索并尝试匹配候选，仍未取得地址；请稍后重试，或由你手动切换音源。只有网页明确显示访问验证要求时，才需要先在网页中完成验证。"
                else ->
                    "请重新搜索或由你手动切换音源；只有网页明确显示访问验证要求时，才需要先在网页中完成验证。"
            }
            throw IOException(
                "$provider 解析《${song.title}》的下载地址失败（${primaryError.message ?: "未知错误"}）。$guidance",
                primaryError,
            )
        }
    }

    override suspend fun resolveCoverUrl(song: FlacSiteSong): String = withContext(Dispatchers.IO) {
        val suppliedCover = normalizeCoverUrl(song.coverUrl)
        if (suppliedCover.isNotBlank()) return@withContext suppliedCover

        val source = when {
            song.platform.startsWith("gd:") -> song.platform.removePrefix("gd:").ifBlank { "netease" }
            song.platform == "wyy" || song.platform == "netease" -> "netease"
            else -> song.platform
        }
        // Do not query GD Studio with a secondary-site-only catalog (e.g. Kuwo).
        // Returning blank lets the caller use its independent metadata-cover fallback.
        if (MusicSourceConfig.platformsFor(MusicSourceConfig.BACKEND_GD_STUDIO).none { it.id == source }) {
            return@withContext ""
        }

        var picId = song.coverId
        if (picId.isBlank() || picId == "0" || picId.equals("null", ignoreCase = true)) {
            val match = runCatching {
                searchGdStudio(song.title + " " + song.artist, source)
                    .firstOrNull {
                        normalizeMatch(it.title) == normalizeMatch(song.title) &&
                            (normalizeMatch(it.artist).contains(normalizeMatch(song.artist.substringBefore(" / "))) ||
                                normalizeMatch(song.artist).contains(normalizeMatch(it.artist)))
                    }
            }.getOrNull()
            picId = match?.coverId.orEmpty()
        }
        if (picId.isBlank() || picId == "0" || picId.equals("null", ignoreCase = true)) {
            return@withContext ""
        }

        val body = GdStudioApiClient.getText(
            client,
            linkedMapOf("types" to "pic", "source" to source, "id" to picId, "size" to "500"),
            GdStudioApiSupport.COVER_URL_TTL_MILLIS,
        ).trim()
        val direct = if (body.startsWith("http://") || body.startsWith("https://")) {
            body
        } else {
            val json = runCatching { JSONObject(body) }.getOrNull()
            json?.optString("url").orEmpty()
                .ifBlank { json?.optJSONObject("data")?.optString("url").orEmpty() }
        }
        normalizeCoverUrl(direct)
    }

    override suspend fun fetchLyrics(
        song: FlacSiteSong,
        cookie: String?,
        userAgent: String,
    ): PreviewLyrics = withContext(Dispatchers.IO) {
        val isGdStudioSong = song.platform.startsWith("gd:")
        val primaryBody = if (isGdStudioSong) {
            fetchGdStudioLyricsBody(
                source = song.platform.removePrefix("gd:").ifBlank { "netease" },
                lyricId = song.lyricId.ifBlank { song.id },
            )
        } else {
            val traceStartedAt = RecentOperationTrace.start()
            val phaseProbe = NetworkPhaseProbe()
            val (requestPlatform, requestSongId) = hiCnRequestPlatformAndId(song)
            val request = baseRequest(apiUrl("getLyric"), prepareHiCnCookie(cookie, userAgent), userAgent)
                .post(
                    hiCnLyricFormBody(
                        requestPlatform = requestPlatform,
                        requestSongId = requestSongId,
                        time = song.time,
                        sign = song.sign,
                    ),
                )
                .build()
            try {
                executeBody(request, phaseProbe).trim().also { body ->
                    RecentOperationTrace.record(
                        traceStartedAt, "hi.cn", song.platform, "lyric", "直连",
                        safeOperationBodyResult(body),
                        networkPhases = phaseProbe.snapshot(),
                    )
                }
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                RecentOperationTrace.record(
                    traceStartedAt, "hi.cn", song.platform, "lyric", "直连",
                    safeOperationFailureResult(error),
                    networkPhases = phaseProbe.snapshot(),
                )
                ""
            }
        }
        val primary = parsePreviewLyricsPayload(primaryBody)
        if (isGdStudioSong || (primary.original.isNotBlank() && primary.translated.isNotBlank())) {
            primary
        } else {
            // The FLAC search endpoint often supplies only the original LRC.
            // GD Studio documents an optional tlyric field, so use it as a translation fallback.
            val source = when (song.platform.lowercase()) {
                "wyy" -> "netease"
                "netease" -> "netease"
                "kuwo" -> "kuwo"
                else -> song.platform.lowercase()
            }
            // Do not send legacy/secondary-site IDs such as "kuwo" to a GD Studio
            // source that is currently unsupported; its API responds with HTTP 400.
            val fallback = if (MusicSourceConfig.platformsFor(MusicSourceConfig.BACKEND_GD_STUDIO)
                    .any { it.id == source }
            ) {
                runCatching {
                    parsePreviewLyricsPayload(
                        fetchGdStudioLyricsBody(
                            source = source,
                            lyricId = song.lyricId.ifBlank { song.id },
                        )
                    )
                }.getOrDefault(PreviewLyrics())
            } else {
                PreviewLyrics()
            }
            PreviewLyrics(
                original = primary.original.ifBlank { fallback.original },
                translated = primary.translated.ifBlank { fallback.translated },
            )
        }
    }

    private fun fetchGdStudioLyricsBody(source: String, lyricId: String): String =
        GdStudioApiClient.getText(
            client,
            linkedMapOf("types" to "lyric", "source" to source, "id" to lyricId),
            GdStudioApiSupport.LYRIC_TTL_MILLIS,
        ).trim()

    private fun parsePreviewLyricsPayload(body: String): PreviewLyrics {
        val text = body.trim()
        if (text.isBlank()) return PreviewLyrics()
        if (!text.startsWith("{")) return PreviewLyrics(original = text)
        val root = runCatching { JSONObject(text) }.getOrNull() ?: return PreviewLyrics(original = text)
        val data = root.opt("data")
        val dataObject = data as? JSONObject
        fun pick(vararg candidates: String?): String = candidates
            .firstOrNull { !it.isNullOrBlank() && !it.equals("null", ignoreCase = true) }
            ?.trim().orEmpty()
        val original = pick(
            root.optString("lyric"), root.optString("lrc"),
            dataObject?.optString("lyric"), dataObject?.optString("lrc"),
            data as? String,
        )
        val translated = pick(
            root.optString("tlyric"), root.optString("trans"),
            root.optString("translated_lyric"), root.optString("translation"),
            dataObject?.optString("tlyric"), dataObject?.optString("trans"),
            dataObject?.optString("translated_lyric"), dataObject?.optString("translation"),
        )
        return PreviewLyrics(original = original, translated = translated)
    }
    private fun searchFlacSite(
        keyword: String,
        normalizedPlatform: String,
        cookie: String?,
        userAgent: String,
        phaseProbe: NetworkPhaseProbe? = null,
    ): List<FlacSiteSong> {
        val requestPlatform = MusicSourceConfig.toFlacSitePlatform(normalizedPlatform)
        val searchType = MusicSourceConfig.toFlacSiteSearchType(normalizedPlatform)
        val resultPlatform = MusicSourceConfig.toFlacSiteResultPlatform(normalizedPlatform)
        val requestCookie = prepareHiCnCookie(cookie, userAgent)
        val form = hiCnSearchFormBody(keyword, requestPlatform, searchType)
        val request = baseRequest(apiUrl("search"), requestCookie, userAgent)
            .post(form)
            .build()
        val body = executeJson(request, phaseProbe).trim()
        val list = if (body.startsWith("[")) {
            JSONArray(body)
        } else {
            val root = JSONObject(body)
            checkApiCode(
                root,
                "搜索",
                "平台=$requestPlatform，会话Cookie=${flacSiteSessionCookieState(requestCookie)}",
            )
            val data = root.optJSONObject("data")
            data?.optJSONArray("list")
                ?: root.optJSONArray("list")
                ?: root.optJSONArray("result")
                ?: root.optJSONArray("songs")
                ?: JSONArray()
        }
        return (0 until list.length()).mapNotNull { index ->
            parseHiCnSong(list.optJSONObject(index), resultPlatform, requestPlatform)
        }
    }

    private fun searchGdStudio(keyword: String, normalizedPlatform: String): List<FlacSiteSong> {
        // This private helper is also used for artwork/lyrics fallback; normalize there too
        // so a legacy "kuwo" value cannot reach GD Studio from a non-search call site.
        val source = MusicSourceConfig.platformForBackend(
            MusicSourceConfig.BACKEND_GD_STUDIO,
            normalizedPlatform,
        )
        val body = GdStudioApiClient.getText(
            client,
            linkedMapOf(
                "types" to "search",
                "source" to source,
                "name" to keyword.trim(),
                "count" to "20",
                "pages" to "1",
            ),
            GdStudioApiSupport.SEARCH_TTL_MILLIS,
        ).trim()
        val root = runCatching { JSONObject(body) }.getOrNull()
        if (root != null && root.has("code") && root.optInt("code") != 0 && root.optInt("code") != 200) {
            throw IOException("GD Studio 搜索返回错误：" + root.optString("msg").ifBlank { root.optString("message") })
        }
        val list = if (body.startsWith("[")) {
            JSONArray(body)
        } else {
            root?.optJSONArray("data")
                ?: root?.optJSONObject("data")?.optJSONArray("list")
                ?: root?.optJSONArray("result")
                ?: root?.optJSONArray("list")
                ?: root?.optJSONArray("songs")
                ?: JSONArray()
        }
        val songs = (0 until list.length()).mapNotNull { index ->
            val item = list.optJSONObject(index) ?: return@mapNotNull null
            val id = item.optString("id").ifBlank { item.optString("track_id") }
            val title = item.optString("name").ifBlank { item.optString("title") }
            if (id.isBlank() || title.isBlank()) return@mapNotNull null
            val artistValue = item.opt("artist")
            val artist = when (artistValue) {
                is JSONArray -> (0 until artistValue.length()).mapNotNull { i ->
                    when (val a = artistValue.opt(i)) {
                        is JSONObject -> a.optString("name").ifBlank { null }
                        is String -> a.trim().ifBlank { null }
                        else -> null
                    }
                }.joinToString(" / ")
                is JSONObject -> artistValue.optString("name")
                is String -> artistValue
                else -> item.optString("artists")
            }
            val cover = normalizeCoverUrl(
                listOf(
                    item.optString("pic_url"),
                    item.optString("coverUrl"),
                    item.optString("cover"),
                    item.optString("pic"),
                ).firstOrNull { it.isNotBlank() && !it.equals("null", ignoreCase = true) }.orEmpty()
            )
            FlacSiteSong(
                id = id,
                urlId = item.optString("url_id").ifBlank { id },
                platform = "gd:" + source,
                title = title,
                artist = artist.ifBlank { "未知歌手" },
                album = item.optString("album"),
                sign = "",
                time = "",
                coverUrl = cover,
                coverId = listOf(item.optString("pic_id"), item.optString("picId"), item.optString("picture_id"))
                    .firstOrNull { it.isNotBlank() && !it.equals("null", ignoreCase = true) }.orEmpty(),
                lyricId = item.optString("lyric_id").ifBlank { item.optString("lyricId") }.ifBlank { id },
                durationMs = parseFlacSongDurationMs(item),
            )
        }
        return songs
    }

    private fun resolveGdStudioUrl(song: FlacSiteSong, bitrate: String, userAgent: String): String {
        val source = song.platform.removePrefix("gd:").ifBlank { "netease" }
        val urlLookupId = gdStudioUrlLookupId(song)
        val body = GdStudioApiClient.getText(
            client,
            linkedMapOf(
                "types" to "url",
                "source" to source,
                "id" to urlLookupId,
                "br" to bitrate,
            ),
            GdStudioApiSupport.DOWNLOAD_URL_TTL_MILLIS,
        ).trim()
        val direct = if (body.startsWith("http://") || body.startsWith("https://")) {
            body
        } else {
            val json = runCatching { JSONObject(body) }.getOrElse {
                throw IOException("GD Studio 没有返回有效的下载地址。", it)
            }
            val code = json.optInt("code", 0)
            if (code != 0 && code != 200) {
                throw IOException("GD Studio 下载接口返回错误：" + json.optString("msg").ifBlank { json.optString("message") })
            }
            json.optString("url")
                .ifBlank { json.optJSONObject("data")?.optString("url").orEmpty() }
        }
        val uri = runCatching { android.net.Uri.parse(direct) }.getOrNull()
        if (uri == null || uri.scheme?.lowercase() !in setOf("http", "https") || uri.host.isNullOrBlank()) {
            throw IOException("GD Studio 没有返回有效的 HTTP/HTTPS 音频地址。")
        }
        return direct
    }

    private fun apiUrl(action: String) = HttpUrl.Builder()
        .scheme("https")
        .host("flac.music.hi.cn")
        .addPathSegments("ajax.php")
        .addQueryParameter("act", action)
        .build()

    private fun baseRequest(url: HttpUrl, cookie: String?, userAgent: String): Request.Builder {
        val builder = Request.Builder()
            .url(url)
            .header("Accept", "application/json, text/javascript, */*; q=0.01")
            .header("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
            .header("Origin", "https://flac.music.hi.cn")
            .header("Referer", "https://flac.music.hi.cn/")
            .header("X-Requested-With", "XMLHttpRequest")
            .header("User-Agent", userAgent.ifBlank { fallbackUserAgent })
        flacSiteCookieHeaderForRequest(cookie)?.let { builder.header("Cookie", it) }
        return builder
    }

    private fun normalizeMatch(value: String): String =
        value.trim().lowercase().filter { it.isLetterOrDigit() }

    private fun checkApiCode(
        root: JSONObject,
        operation: String = "请求",
        diagnosticContext: String? = null,
    ) {
        if (!root.has("code")) return
        val code = root.optInt("code")
        // Different deployments use different error fields. Preserve every short, non-empty
        // server-provided detail so generic -1 errors are diagnosable without logging cookies,
        // request URLs, or the search keyword.
        val detail = listOf("msg", "message", "error", "detail")
            .map { key -> root.optString(key).trim() }
            .filter { value -> value.isNotBlank() && !value.equals("null", ignoreCase = true) }
            .distinct()
            .joinToString("；")
        val message = formatFlacSiteApiError(code, detail, operation, diagnosticContext) ?: return
        throw IOException(message)
    }

    private fun executeJson(request: Request, phaseProbe: NetworkPhaseProbe? = null): String {
        val body = executeBody(request, phaseProbe)
        if (isFlacSiteHtmlDocument(body)) {
            throw IOException(formatFlacSiteHtmlResponseError(body))
        }
        return body
    }

    private fun executeBody(request: Request, phaseProbe: NetworkPhaseProbe? = null): String {
        val requestClient = phaseProbe?.let {
            client.newBuilder().eventListener(it).build()
        } ?: client
        for (attempt in 0..1) {
            val response = requestClient.newCall(request).execute()
            try {
                if (response.code == 468) {
                    throw IOException("下载站访问验证未通过（HTTP 468）。请在下方网页中完成验证后重试。")
                }
                if (!response.isSuccessful) {
                    val error = IOException("下载站请求失败：HTTP ${response.code}")
                    if (attempt == 0 && response.code in 500..599) {
                        // Upstream endpoints sometimes return a transient 503; retry once only.
                        Thread.sleep(350L)
                        continue
                    }
                    throw error
                }
                return response.body?.string() ?: throw IOException("下载站返回空内容。")
            } finally {
                response.close()
            }
        }
        throw IOException("下载站请求失败：临时服务不可用，重试后仍失败。")
    }

    private companion object {
        const val fallbackUserAgent = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/124.0 Mobile Safari/537.36"
    }
}
