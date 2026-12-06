package com.wulinlee.musicmeta

import java.io.IOException
import java.util.concurrent.TimeUnit
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.mozilla.javascript.ClassShutter
import org.mozilla.javascript.Context

/**
 * Runs GD Studio's own checksum script instead of copying a version-specific hash implementation.
 *
 * The page's crc32.min.js reads window.location.hostname, mkPlayer.version and /time.
 * We provide those exact inputs in an isolated Rhino scope; the script cannot access Android
 * objects, files, app preferences or network APIs.
 */
internal object GdStudioSigner {
    private const val SIGNER_CACHE_TTL_MILLIS = 5 * 60 * 1000L
    private const val SERVER_TIME_CACHE_TTL_MILLIS = 5 * 60 * 1000L
    private const val ASSET_LOAD_BUDGET_MILLIS = 8_000L
    private const val MAX_SCRIPT_BYTES = 2 * 1024 * 1024
    private val allowedHosts = setOf("music.gdstudio.org", GdStudioApiClient.PRIMARY_HOST)
    private val versionPattern = Regex(
        """\bversion\s*[:=]\s*["']?((?:20\d{2}\.\d{1,2}\.\d{1,2}))""",
        RegexOption.IGNORE_CASE,
    )
    private val scriptTagPattern = Regex(
        """<script\b[^>]*?\bsrc\s*=\s*["']([^"']+)["'][^>]*>""",
        RegexOption.IGNORE_CASE,
    )

    internal data class Signature(
        val value: String,
        val version: String,
        val timePrefix: String,
    )

    private data class SignerAssets(
        val checksumScript: String,
        val version: String,
        val expiresAtElapsedMs: Long,
    )

    private data class ServerTime(
        val epochSeconds: Long,
        val fetchedAtElapsedMs: Long,
        val expiresAtElapsedMs: Long,
    )

    private val signerLock = Any()
    private val timeLock = Any()
    private val signerCache = mutableMapOf<String, SignerAssets>()
    private val timeCache = mutableMapOf<String, ServerTime>()

    fun sign(
        client: OkHttpClient,
        host: String,
        encodedPayload: String,
        forceRefresh: Boolean = false,
    ): Signature {
        require(host in allowedHosts) { "Unsupported GD Studio signing host." }
        require(encodedPayload.matches(Regex("[A-Za-z0-9._~%\\-]*"))) {
            "GD Studio signing payload must already be URI encoded."
        }
        val deadline = elapsedRealtimeMillis() + ASSET_LOAD_BUDGET_MILLIS
        val assets = loadSignerAssets(client, host, forceRefresh, deadline)
        val serverSeconds = currentServerSeconds(client, host, forceRefresh, deadline)
        val signature = runOfficialScript(
            checksumScript = assets.checksumScript,
            host = host,
            version = assets.version,
            serverSeconds = serverSeconds,
            encodedPayload = encodedPayload,
        )
        return Signature(
            value = signature,
            version = assets.version,
            timePrefix = serverSeconds.toString().take(9),
        )
    }

    fun invalidate(host: String) {
        synchronized(signerLock) { signerCache.remove(host) }
        synchronized(timeLock) { timeCache.remove(host) }
    }

    internal fun parseVersionFromPlayerScript(script: String): String? =
        versionPattern.find(script)?.groupValues?.getOrNull(1)

    internal fun findSiteScriptUrl(
        html: String,
        pageUrl: HttpUrl,
        expectedPath: String,
    ): HttpUrl? {
        for (match in scriptTagPattern.findAll(html)) {
            val rawSource = match.groupValues[1].replace("&amp;", "&")
            val resolved = pageUrl.resolve(rawSource) ?: continue
            if (resolved.scheme == "https" &&
                resolved.host == pageUrl.host &&
                resolved.encodedPath == expectedPath
            ) {
                return resolved
            }
        }
        return null
    }

    internal fun runOfficialScript(
        checksumScript: String,
        host: String,
        version: String,
        serverSeconds: Long,
        encodedPayload: String,
    ): String {
        if (checksumScript.isBlank() || checksumScript.length > MAX_SCRIPT_BYTES) {
            throw IOException("GD Studio 官方签名脚本为空或超出大小限制。")
        }
        val jsHost = quoteJavaScript(host)
        val jsVersion = quoteJavaScript(version)
        val jsTime = quoteJavaScript(serverSeconds.toString())
        val jsPayload = quoteJavaScript(encodedPayload)
        val bootstrap = """
            var window = { location: { hostname: $jsHost } };
            var location = window.location;
            var mkPlayer = { version: $jsVersion };
            var __gdStudioServerTime = $jsTime;
            function XMLHttpRequest() {
                this.status = 200;
                this.readyState = 4;
                this.responseText = "";
                this.open = function(method, path) {
                    if (method !== "GET" || path !== "/time") {
                        throw new Error("Unsupported GD Studio signer request");
                    }
                };
                this.send = function() {
                    this.responseText = __gdStudioServerTime;
                    this.readyState = 4;
                };
                this.abort = function() {};
            }
            var self = this;
            self.window = window;
            self.mkPlayer = mkPlayer;
            self.XMLHttpRequest = XMLHttpRequest;
            var fetch = undefined;
            var WebSocket = undefined;
            var importScripts = undefined;
            function setTimeout(callback) { return 1; }
            function clearTimeout(timer) {}
        """.trimIndent()

        val context = Context.enter()
        try {
            context.optimizationLevel = -1
            context.languageVersion = Context.VERSION_ES6
            context.setClassShutter(ClassShutter { false })
            val scope = context.initStandardObjects()
            context.evaluateString(scope, bootstrap, "gdstudio-signer-environment", 1, null)
            context.evaluateString(scope, checksumScript, "gdstudio-crc32.min.js", 1, null)
            val result = context.evaluateString(
                scope,
                "crc32($jsPayload)",
                "gdstudio-signature",
                1,
                null,
            ).toString().uppercase()
            if (!result.matches(Regex("[0-9A-F]{8}"))) {
                throw IOException("GD Studio 官方签名脚本返回了无效签名。")
            }
            return result
        } catch (error: Exception) {
            if (error is IOException) throw error
            throw IOException("GD Studio 官方签名脚本执行失败：${error.javaClass.simpleName}", error)
        } finally {
            Context.exit()
        }
    }

    private fun loadSignerAssets(
        client: OkHttpClient,
        host: String,
        forceRefresh: Boolean,
        deadline: Long,
    ): SignerAssets {
        synchronized(signerLock) {
            val now = elapsedRealtimeMillis()
            val cached = signerCache[host]
            if (!forceRefresh && cached != null && now < cached.expiresAtElapsedMs) {
                return cached
            }

            val pageRequest = siteRequest(host, "https://$host/", "text/html, */*")
            val html = executeText(client, pageRequest, deadline, "官网首页")
            val checksumUrl = findSiteScriptUrl(html, pageRequest.url, "/js/crc32.min.js")
                ?: throw IOException("GD Studio 官网没有提供 crc32.min.js 签名脚本。")
            val playerUrl = findSiteScriptUrl(html, pageRequest.url, "/js/player.js")
                ?: throw IOException("GD Studio 官网没有提供 player.js 版本脚本。")
            val checksumScript = executeText(
                client,
                siteRequest(host, checksumUrl.toString(), "text/javascript, application/javascript, */*"),
                deadline,
                "crc32.min.js",
            )
            val playerScript = executeText(
                client,
                siteRequest(host, playerUrl.toString(), "text/javascript, application/javascript, */*"),
                deadline,
                "player.js",
            )
            val version = parseVersionFromPlayerScript(playerScript)
                ?: throw IOException("无法从 GD Studio 当前 player.js 读取签名版本。")
            val result = SignerAssets(
                checksumScript = checksumScript,
                version = version,
                expiresAtElapsedMs = elapsedRealtimeMillis() + SIGNER_CACHE_TTL_MILLIS,
            )
            signerCache[host] = result
            return result
        }
    }

    private fun currentServerSeconds(
        client: OkHttpClient,
        host: String,
        forceRefresh: Boolean,
        deadline: Long,
    ): Long {
        synchronized(timeLock) {
            val now = elapsedRealtimeMillis()
            val cached = timeCache[host]
            if (!forceRefresh && cached != null && now < cached.expiresAtElapsedMs) {
                return cached.epochSeconds + ((now - cached.fetchedAtElapsedMs) / 1000L)
            }

            val request = siteRequest(host, "https://$host/time", "text/plain, */*")
            val rawTime = executeText(
                client,
                request,
                deadline,
                "时间接口",
            ).trim()
            if (!rawTime.matches(Regex("""\d{10}"""))) {
                throw IOException("GD Studio 时间接口返回了无效的签名时间。")
            }
            val result = ServerTime(
                epochSeconds = rawTime.toLong(),
                fetchedAtElapsedMs = elapsedRealtimeMillis(),
                expiresAtElapsedMs = elapsedRealtimeMillis() + SERVER_TIME_CACHE_TTL_MILLIS,
            )
            timeCache[host] = result
            return result.epochSeconds
        }
    }

    private fun siteRequest(host: String, url: String, accept: String): Request =
        Request.Builder()
            .url(url)
            .header("User-Agent", GdStudioApiClient.DEFAULT_USER_AGENT)
            .header("Origin", "https://$host")
            .header("Referer", "https://$host/")
            .header("Accept", accept)
            .header("Cache-Control", "no-cache")
            .get()
            .build()

    private fun executeText(
        client: OkHttpClient,
        request: Request,
        deadlineElapsedMs: Long,
        resourceLabel: String,
    ): String {
        val remaining = deadlineElapsedMs - elapsedRealtimeMillis()
        if (remaining <= 0L) {
            throw java.net.SocketTimeoutException("GD Studio $resourceLabel 读取超时。")
        }
        val boundedClient = client.newBuilder()
            .callTimeout(remaining, TimeUnit.MILLISECONDS)
            .build()
        return boundedClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("GD Studio $resourceLabel HTTP ${response.code}。")
            }
            val body = response.body?.string().orEmpty()
            if (body.length > MAX_SCRIPT_BYTES) {
                throw IOException("GD Studio $resourceLabel 超出大小限制。")
            }
            body
        }
    }

    private fun quoteJavaScript(value: String): String =
        "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

    private fun elapsedRealtimeMillis(): Long = System.nanoTime() / 1_000_000L
}
