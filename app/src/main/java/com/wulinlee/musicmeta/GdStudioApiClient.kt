package com.wulinlee.musicmeta

import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.ThreadLocalRandom
import javax.net.ssl.SSLException
import javax.net.ssl.SSLHandshakeException
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import kotlinx.coroutines.CancellationException

/**
 * GD Studio API adapter.
 *
 * Prefer the public music-api.gdstudio.xyz endpoint used by maintained clients.
 * Use Otter Music's public Cloudflare proxy if direct access fails, then retain the
 * signed music.gdstudio.* web endpoints as a last in-provider fallback.
 */
internal object GdStudioApiClient {
    const val PUBLIC_API_HOST = "music-api.gdstudio.xyz"
    const val OTTER_PROXY_HOST = "otter-music.pages.dev"
    const val PRIMARY_HOST = "music.gdstudio.xyz"
    // The .org host is the domestic GD Studio site and responded from this device;
    // try it before the slower international mirror.
    internal val API_HOSTS = listOf("music.gdstudio.org", PRIMARY_HOST)
    internal const val DEFAULT_USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/149.0.0.0 Safari/537.36"
    internal const val PUBLIC_API_CALL_TIMEOUT_SECONDS = 35L
    private const val OTTER_PROXY_CALL_TIMEOUT_SECONDS = 12L
    private const val LEGACY_CALL_TIMEOUT_SECONDS = 10L

    private data class PublicApiEndpoint(
        val label: String,
        val url: HttpUrl,
        val referer: String,
        val timeoutSeconds: Long,
    )

    internal data class PublicEndpointFailure(
        val label: String,
        val error: IOException,
    )

    /**
     * Try GD Studio's public API first. Several active clients use this unsigned endpoint,
     * which avoids the short-lived player.js signature that currently rejects the legacy host.
     * If direct access fails, try Otter Music's shared GET proxy, then the signed website
     * endpoints even after HTTP 5xx; never silently switch the user's selected provider.
     */
    fun getText(
        client: OkHttpClient,
        params: Map<String, String>,
        ttlMillis: Long = 0L,
    ): String {
        // Every operation starts with the public endpoint; a previous 5xx never blocks a later
        // request. Otter remains an immediate network-path fallback.
        val endpoints = listOf(
            PublicApiEndpoint(
                label = "直连",
                url = buildPublicApiUrl(params),
                referer = "https://music.gdstudio.xyz/",
                timeoutSeconds = PUBLIC_API_CALL_TIMEOUT_SECONDS,
            ),
            PublicApiEndpoint(
                label = "Otter代理",
                url = buildOtterProxyApiUrl(params),
                referer = "https://otter-music.pages.dev/",
                timeoutSeconds = OTTER_PROXY_CALL_TIMEOUT_SECONDS,
            ),
        )

        val endpointErrors = mutableListOf<PublicEndpointFailure>()
        for (endpoint in endpoints) {
            val requestForTrace = Request.Builder().url(endpoint.url).get().build()
            val wasCached = ttlMillis > 0L && GdStudioApiSupport.isGetResponseCached(requestForTrace)
            val route = if (wasCached) "缓存" else endpoint.label
            val maximumAttempts = if (endpoint.label == "直连" && !wasCached) 2 else 1
            var finalError: IOException? = null
            for (attempt in 1..maximumAttempts) {
                val startedAtNanos = RecentOperationTrace.start()
                val phaseProbe = NetworkPhaseProbe()
                try {
                    val body = executePublicRequest(client, endpoint, ttlMillis, phaseProbe)
                    RecentOperationTrace.record(
                        startedAtNanos,
                        "GD Studio",
                        params["source"].orEmpty(),
                        params["types"].orEmpty(),
                        route,
                        describeGatewayBodyResult(body),
                        attempt = attempt,
                        networkPhases = phaseProbe.snapshot(),
                    )
                    return body
                } catch (error: IOException) {
                    if (isRequestCancellation(error)) throw error
                    RecentOperationTrace.record(
                        startedAtNanos,
                        "GD Studio",
                        params["source"].orEmpty(),
                        params["types"].orEmpty(),
                        route,
                        describeGatewayTraceFailure(error),
                        attempt = attempt,
                        networkPhases = phaseProbe.snapshot(),
                    )
                    finalError = error
                    if (attempt < maximumAttempts && shouldRetryPublicGateway(error)) {
                        if (!waitBeforePublicRetry()) {
                            throw InterruptedIOException("Canceled while waiting to retry")
                        }
                        continue
                    }
                    break
                }
            }
            val error = checkNotNull(finalError)
            endpointErrors += PublicEndpointFailure(endpoint.label, error)
            if (!shouldTryOtterProxy(error)) {
                if (endpointErrors.size == 1) throw error
                val failure = IOException(
                    formatPublicGatewayServerError(endpointErrors, params),
                    error,
                )
                endpointErrors.filterNot { it.error === error }
                    .forEach { failure.addSuppressed(it.error) }
                throw failure
            }
        }

        // If both public routes fail, continue through GD Studio's legacy signed endpoints.
        // They are an alternate route to the same selected provider, not a provider switch.

        val errors = mutableListOf<IOException>()
        val legacyClient = client.newBuilder()
            .callTimeout(LEGACY_CALL_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .build()
        for (host in API_HOSTS) {
            val startedAtNanos = RecentOperationTrace.start()
            var route = "旧签名镜像"
            try {
                val payloadKey = if (params["types"] == "search") "name" else "id"
                val payload = params[payloadKey]?.takeIf { it.isNotBlank() }
                    ?: throw IOException("GD Studio 签名参数为空。")
                val encodedPayload = encodeURIComponent(payload)
                val signature = GdStudioSigner.sign(legacyClient, host, encodedPayload)
                val signedUrl = buildSignedUrl(host, params, signature.value)
                if (ttlMillis > 0L &&
                    GdStudioApiSupport.isGetResponseCached(Request.Builder().url(signedUrl).get().build())
                ) {
                    route = "缓存"
                }
                try {
                    val body = executeSignedRequest(legacyClient, host, params, ttlMillis, signature)
                    RecentOperationTrace.record(
                        startedAtNanos, "GD Studio", params["source"].orEmpty(),
                        params["types"].orEmpty(), route, describeGatewayBodyResult(body),
                    )
                    return body
                } catch (error: IOException) {
                    if (!isSignatureRejection(error)) throw error

                    // Refresh the actual site script and server time after a 401. The
                    // signature itself is compared too, because the checksum script can rotate
                    // without changing the displayed player.js version.
                    GdStudioSigner.invalidate(host)
                    val refreshed = GdStudioSigner.sign(
                        legacyClient,
                        host,
                        encodedPayload,
                        forceRefresh = true,
                    )
                    if (refreshed.value == signature.value &&
                        !shouldRetryAfterSignatureRejection(
                            signature.version,
                            signature.timePrefix,
                            refreshed.version,
                            refreshed.timePrefix,
                        )
                    ) {
                        error.addSuppressed(
                            IOException(
                                "401 后官网签名脚本、签名版本和时间桶均未变化；已跳过重复签名请求。",
                            ),
                        )
                        throw error
                    }

                    try {
                        val body = executeSignedRequest(legacyClient, host, params, ttlMillis, refreshed)
                        RecentOperationTrace.record(
                            startedAtNanos, "GD Studio", params["source"].orEmpty(),
                            params["types"].orEmpty(), route, describeGatewayBodyResult(body),
                        )
                        return body
                    } catch (retryError: IOException) {
                        retryError.addSuppressed(error)
                        throw retryError
                    }
                }
            } catch (error: Exception) {
                if (error is CancellationException ||
                    (error is IOException && isRequestCancellation(error))
                ) {
                    throw error
                }
                val io = if (error is IOException) error else IOException(
                    "GD Studio 请求主机 $host 失败。",
                    error,
                )
                RecentOperationTrace.record(
                    startedAtNanos, "GD Studio", params["source"].orEmpty(),
                    params["types"].orEmpty(), route, describeGatewayTraceFailure(io),
                )
                errors += io
            }
        }
        val failure = errors.lastOrNull() ?: IOException("GD Studio API 当前不可用。")
        endpointErrors.forEach { failure.addSuppressed(it.error) }
        errors.filterNot { it === failure }.forEach(failure::addSuppressed)
        throw failure
    }

    private fun describeGatewayBodyResult(body: String): String {
        val json = runCatching { org.json.JSONObject(body) }.getOrNull()
        if (json != null && json.has("code")) {
            val code = json.optInt("code", 0)
            if (code != 0 && code != 200) return "API code=$code"
        }
        return "HTTP 200"
    }

    private fun describeGatewayTraceFailure(error: IOException): String =
        safeOperationFailureResult(error)

    internal fun isRequestCancellation(error: IOException): Boolean {
        if (error is SocketTimeoutException) return false
        return isUserInitiatedCancellation(error) ||
            Thread.currentThread().isInterrupted
    }

    internal fun shouldRetryPublicGateway(error: IOException): Boolean {
        if (isRequestCancellation(error) || isRateLimitError(error)) return false
        val causes = generateSequence(error as Throwable?) { it.cause }.take(12).toList()
        if (causes.any { it is SocketTimeoutException }) return false
        val message = causes.mapNotNull { it.message }.joinToString(" ")
        val status = Regex("""(?i)\bHTTP\s+(\d{3})\b""")
            .find(message)
            ?.groupValues
            ?.getOrNull(1)
            ?.toIntOrNull()
        return status != null && status in setOf(502, 503, 521)
    }

    internal fun shouldTryOtterProxy(error: IOException): Boolean =
        !isRequestCancellation(error) &&
            !isRateLimitError(error) &&
            !error.message.orEmpty().contains("GD Studio 公开 API 返回错误", ignoreCase = true)

    private fun waitBeforePublicRetry(): Boolean = try {
        Thread.sleep(ThreadLocalRandom.current().nextLong(150L, 351L))
        true
    } catch (_: InterruptedException) {
        Thread.currentThread().interrupt()
        false
    }

    /** Remove all cached route variants of one exact GD Studio audio URL lookup. */
    internal fun clearDownloadUrlCache(source: String, id: String, bitrate: String) {
        val params = linkedMapOf(
            "types" to "url",
            "source" to source,
            "id" to id,
            "br" to bitrate,
        )
        val urls = buildList {
            add(buildPublicApiUrl(params))
            add(buildOtterProxyApiUrl(params))
            API_HOSTS.forEach { host ->
                add(apiUrl(host).newBuilder().apply {
                    params.forEach { (key, value) -> addQueryParameter(key, value) }
                }.build())
            }
        }
        urls.forEach { url ->
            GdStudioApiSupport.removeCachedGetResponse(
                Request.Builder().url(url).get().build(),
            )
        }
    }

    internal fun buildPublicApiUrl(params: Map<String, String>): HttpUrl =
        HttpUrl.Builder()
            .scheme("https")
            .host(PUBLIC_API_HOST)
            .addPathSegment("api.php")
            .apply {
                params.forEach { (key, value) ->
                    if (key != "s") addQueryParameter(key, value)
                }
            }
            .build()

    /** Otter Music's public Cloudflare Pages fallback, which forwards the same GET query to GD Studio. */
    internal fun buildOtterProxyApiUrl(params: Map<String, String>): HttpUrl =
        HttpUrl.Builder()
            .scheme("https")
            .host(OTTER_PROXY_HOST)
            .addPathSegment("music-api")
            .apply {
                params.forEach { (key, value) ->
                    if (key != "s") addQueryParameter(key, value)
                }
            }
            .build()

    private fun executePublicRequest(
        client: OkHttpClient,
        endpoint: PublicApiEndpoint,
        ttlMillis: Long,
        phaseProbe: NetworkPhaseProbe,
    ): String {
        val request = Request.Builder()
            .url(endpoint.url)
            .header("User-Agent", DEFAULT_USER_AGENT)
            .header("Referer", endpoint.referer)
            .header("Accept", "application/json, text/javascript, */*; q=0.01")
            .get()
            .build()
        val gatewayClient = client.newBuilder()
            .callTimeout(endpoint.timeoutSeconds, TimeUnit.SECONDS)
            .eventListener(phaseProbe)
            .build()
        val body = GdStudioApiSupport.getText(gatewayClient, request, ttlMillis).trim()
        // A successful HTTP response means the upstream is responding again, even when
        // its JSON body contains a normal API-level error for this particular request.
        apiPayloadError(body)?.let { detail ->
            val apiCode = runCatching { org.json.JSONObject(body).optInt("code", Int.MIN_VALUE) }
                .getOrNull()?.takeUnless { it == Int.MIN_VALUE }
            val codeLabel = apiCode?.let { "API code=$it；" }.orEmpty()
            throw IOException(codeLabel + "GD Studio 公开 API 返回错误：$detail")
        }
        return body
    }

    private fun executeSignedRequest(
        client: OkHttpClient,
        host: String,
        params: Map<String, String>,
        ttlMillis: Long,
        signature: GdStudioSigner.Signature,
    ): String {
        val url = buildSignedUrl(host, params, signature.value)
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", DEFAULT_USER_AGENT)
            .header("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
            .header("Origin", "https://$host")
            .header("Referer", "https://$host/")
            .header("X-Requested-With", "XMLHttpRequest")
            .header("Accept", "application/json, text/javascript, */*; q=0.01")
            .get()
            .build()
        val body = try {
            GdStudioApiSupport.getText(client, request, ttlMillis).trim()
        } catch (error: IOException) {
            val payloadKey = if (params["types"] == "search") "name" else "id"
            val payloadLength = encodeURIComponent(params[payloadKey].orEmpty()).length
            val context = "GD Studio 请求诊断：host=" + host +
                ", types=" + params["types"].orEmpty() +
                ", source=" + params["source"].orEmpty() +
                ", signatureVersion=" + signature.version +
                ", signatureTimePrefix=" + signature.timePrefix +
                ", signaturePayloadLength=" + payloadLength +
                ", signatureAlgorithm=official-crc32.min.js"
            throw IOException(context + "；" + error.message.orEmpty(), error)
        }
        apiPayloadError(body)?.let { detail ->
            val apiCode = runCatching { org.json.JSONObject(body).optInt("code", Int.MIN_VALUE) }
                .getOrNull()?.takeUnless { it == Int.MIN_VALUE }
            throw IOException(
                (apiCode?.let { "API code=$it；" }.orEmpty()) +
                    "GD Studio 请求诊断：host=" + host +
                    ", types=" + params["types"].orEmpty() +
                    ", source=" + params["source"].orEmpty() +
                    ", signatureVersion=" + signature.version + "；" + detail,
            )
        }
        return body
    }

    internal fun isTemporaryServerError(error: IOException): Boolean =
        Regex("""HTTP 5\d{2}""", RegexOption.IGNORE_CASE)
            .containsMatchIn(error.message.orEmpty())

    /** One retry is allowed only for transport failures or HTTP 5xx; never retry denial / rate limits. */
    internal fun isTransientPreviewResolutionFailure(error: IOException): Boolean {
        if (isRequestCancellation(error) || isRateLimitError(error) || isSignatureRejection(error)) return false
        val causes = generateSequence(error as Throwable?) { it.cause }.take(12).toList()
        val message = causes.mapNotNull { it.message }.joinToString(" ")
        val status = Regex("""(?i)\bHTTP\s+(\d{3})\b""").find(message)
            ?.groupValues?.getOrNull(1)?.toIntOrNull()
        if (status != null) return status in 500..599
        return causes.any {
            it is UnknownHostException ||
                it is SocketTimeoutException ||
                it is ConnectException ||
                it is SocketException ||
                it is SSLException
        }
    }

    internal fun describePublicEndpointFailure(error: IOException): String {
        val causes = mutableListOf<Throwable>()
        val pending = java.util.ArrayDeque<Throwable>()
        val seen = java.util.Collections.newSetFromMap(
            java.util.IdentityHashMap<Throwable, Boolean>(),
        )
        pending.addLast(error)
        while (pending.isNotEmpty() && causes.size < 12) {
            val current = pending.removeFirst()
            if (!seen.add(current)) continue
            causes += current
            current.cause?.let { pending.addLast(it) }
            current.suppressed.forEach { pending.addLast(it) }
        }
        val status = causes.asSequence()
            .mapNotNull { cause ->
                Regex("""HTTP\s+(\d{3})""", RegexOption.IGNORE_CASE)
                    .find(cause.message.orEmpty())
                    ?.groupValues
                    ?.getOrNull(1)
            }
            .firstOrNull()
        if (status != null) return "HTTP $status"

        // Messages are inspected only to classify a known failure. They are never emitted,
        // because OkHttp exception text can include request URLs, hosts or query parameters.
        val safeHints = causes.mapNotNull { it.message }
            .joinToString(" ")
            .lowercase(Locale.ROOT)
        return when {
            causes.any { it is SocketTimeoutException } -> "超时(SocketTimeoutException)"
            isUserInitiatedCancellation(error) -> "请求已取消(InterruptedIOException)"
            causes.any { it is UnknownHostException } -> "无法解析域名(UnknownHostException)"
            causes.any { it is SSLHandshakeException } -> "SSL 握手失败(SSLHandshakeException)"
            causes.any { it is SSLException } -> "SSL/TLS 连接失败(SSLException)"
            // ConnectException subclasses SocketException, so classify it first.
            causes.any { it is ConnectException } && safeHints.contains("refused") ->
                "连接被拒绝(ConnectException)"
            causes.any { it is ConnectException } -> "连接失败(ConnectException)"
            causes.any { it is SocketException } &&
                (safeHints.contains("connection reset") ||
                    safeHints.contains("reset by peer") ||
                    safeHints.contains("econnreset")) ->
                "连接重置(SocketException)"
            causes.any { it is SocketException } && safeHints.contains("broken pipe") ->
                "连接已中断(SocketException)"
            causes.any { it is SocketException } -> "网络连接中断(SocketException)"
            causes.any { it is InterruptedIOException } -> "请求中断(InterruptedIOException)"
            error.message.orEmpty().contains("GD Studio 公开 API 返回错误") ->
                "API 返回业务错误（详情已隐藏）"
            error.message.orEmpty().contains("返回了网页") -> "返回了网页而非 API 数据"
            error.message.orEmpty().contains("返回空内容") -> "API 返回空内容"
            safeHints.contains("unexpected end of stream") ->
                "连接提前关闭(IOException)"
            safeHints.contains("timeout") -> "超时(IOException)"
            safeHints.contains("connection reset") || safeHints.contains("reset by peer") ->
                "连接重置(IOException)"
            else -> {
                val specificCause = causes.firstOrNull {
                    it !== error && it.javaClass != IOException::class.java
                } ?: error
                val causeType = specificCause.javaClass.simpleName.ifBlank { "IOException" }
                "网络 I/O 错误($causeType)"
            }
        }
    }

    internal fun formatPublicGatewayServerError(
        failures: List<PublicEndpointFailure>,
        params: Map<String, String>,
    ): String {
        val operation = params["types"]?.takeIf { it.isNotBlank() } ?: "request"
        val source = params["source"]?.takeIf { it.isNotBlank() } ?: "default"
        val endpointResults = failures.joinToString("；") { failure ->
            "${failure.label}= ${describePublicEndpointFailure(failure.error)}"
        }.ifBlank { "端点结果未知" }
        val bothPublicRoutesUnavailable = failures.size >= 2 &&
            failures.all { isTemporaryServerError(it.error) }
        val recoveryHint = if (operation == "search" && bothPublicRoutesUnavailable) {
            "；接下来将尝试同一 GD Studio 的旧签名接口；歌单同步仍走网易云接口"
        } else {
            ""
        }
        return "GD Studio 公开接口失败：$endpointResults；操作=$operation；平台=$source$recoveryHint"
    }

    private fun isRateLimitError(error: IOException): Boolean {
        val message = buildString {
            append(error.message.orEmpty())
            error.cause?.message?.let { append(' ').append(it) }
        }
        return message.contains("HTTP 429", ignoreCase = true) ||
            message.contains("rate limit", ignoreCase = true) ||
            message.contains("too many requests", ignoreCase = true) ||
            message.contains("请求过于频繁")
    }

    private fun isSignatureRejection(error: IOException): Boolean {
        val text = buildString {
            append(error.message.orEmpty())
            error.cause?.message?.let { append(' ').append(it) }
            error.suppressed.forEach { append(' ').append(it.message.orEmpty()) }
        }
        return text.contains("HTTP 401", ignoreCase = true) ||
            text.contains("Invalid request", ignoreCase = true)
    }

    internal fun parseVersionFromPlayerScript(script: String): String? =
        GdStudioSigner.parseVersionFromPlayerScript(script)

    /** Build the GD Studio API endpoint. The maintained client uses signed GET query parameters. */
    internal fun apiUrl(host: String): HttpUrl {
        require(host in API_HOSTS) { "Unsupported GD Studio API host." }
        return HttpUrl.Builder()
            .scheme("https")
            .host(host)
            .addPathSegment("api.php")
            .build()
    }

    /** Build a signed GET URL with the checksum returned by GD Studio's current script. */
    internal fun buildSignedUrl(
        host: String,
        params: Map<String, String>,
        signature: String,
    ): HttpUrl {
        require(host in API_HOSTS) { "Unsupported GD Studio API host." }
        require(signature.matches(Regex("[A-Fa-f0-9]{8}"))) {
            "GD Studio signature must be an 8-character hexadecimal value."
        }
        return apiUrl(host).newBuilder().apply {
            params.forEach { (key, value) ->
                if (key != "s") addQueryParameter(key, value)
            }
            addQueryParameter("s", signature.uppercase(Locale.US))
        }.build()
    }

    internal fun encodeURIComponent(value: String): String {
        val bytes = value.toByteArray(Charsets.UTF_8)
        val out = StringBuilder(bytes.size * 3)
        val hex = "0123456789ABCDEF"
        for (byte in bytes) {
            val b = byte.toInt() and 0xff
            val safe = (b in 'a'.code..'z'.code) ||
                (b in 'A'.code..'Z'.code) ||
                (b in '0'.code..'9'.code) ||
                b == '-'.code || b == '_'.code || b == '.'.code || b == '~'.code
            if (safe) {
                out.append(b.toChar())
            } else {
                out.append('%').append(hex[b ushr 4]).append(hex[b and 0x0f])
            }
        }
        return out.toString()
            .replace("!", "%21")
            .replace("'", "%27")
            .replace("(", "%28")
            .replace(")", "%29")
            .replace("*", "%2A")
    }

    internal fun shouldRetryAfterSignatureRejection(
        previousVersion: String,
        previousTimePrefix: String,
        refreshedVersion: String,
        refreshedTimePrefix: String,
    ): Boolean =
        previousVersion != refreshedVersion ||
            previousTimePrefix != refreshedTimePrefix

    internal fun apiPayloadError(body: String): String? {
        val json = runCatching { org.json.JSONObject(body) }.getOrNull() ?: return null
        if (json.has("code")) {
            val code = json.optInt("code", 0)
            if (code != 0 && code != 200) {
                val detail = listOf(
                    json.optString("msg"),
                    json.optString("message"),
                    json.optString("error"),
                    json.optString("detail"),
                ).firstOrNull { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
                return detail ?: "API 返回错误代码 $code。"
            }
        }
        // music-api.gdstudio.xyz reports gateway errors using {"detail":"..."}.
        return json.opt("detail")?.toString()
            ?.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
    }


}
