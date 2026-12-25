package com.wulinlee.musicmeta

import java.io.IOException
import java.net.ConnectException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLHandshakeException
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.json.JSONObject
import org.junit.Test

class GdStudioApiTest {
    @Test
    fun publicGateway503FallsBackToCurrentSiteChecksumWithoutChangingProviderOrPlatform() {
        RecentOperationTrace.clearForTests()
        val attempted = mutableListOf<Pair<String, String>>()
        var signedSource: String? = null
        var signedKeyword: String? = null
        var signedSignature: String? = null
        val successBody = """{"code":0,"data":[{"id":"track-1"}]}"""
        val checksumScript = """
            function crc32(payload) {
                var xhr = new XMLHttpRequest();
                xhr.open("GET", "/time", false);
                xhr.send();
                return window.location.hostname === "music.gdstudio.org" &&
                    mkPlayer.version === "2026.11.22" &&
                    xhr.responseText === "1793255432" &&
                    payload === "private%20search%20keyword" ? "A1B2C3D4" : "00000000";
            }
        """.trimIndent()
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val request = chain.request()
                val host = request.url.host
                val path = request.url.encodedPath
                attempted += host to path
                val codeAndBody = when {
                    host == GdStudioApiClient.PUBLIC_API_HOST ||
                        host == GdStudioApiClient.OTTER_PROXY_HOST ->
                        503 to """{"msg":"upstream temporarily unavailable"}"""
                    host == "music.gdstudio.org" && path == "/" ->
                        200 to """<html><script src="/js/crc32.min.js?v=20261201"></script><script src="/js/player.js?v=20261201"></script></html>"""
                    host == "music.gdstudio.org" && path == "/js/crc32.min.js" ->
                        200 to checksumScript
                    host == "music.gdstudio.org" && path == "/js/player.js" ->
                        200 to """const mkPlayer = { version: "2026.11.22" };"""
                    host == "music.gdstudio.org" && path == "/time" ->
                        200 to "1793255432"
                    host == "music.gdstudio.org" && path == "/api.php" -> {
                        signedSource = request.url.queryParameter("source")
                        signedKeyword = request.url.queryParameter("name")
                        signedSignature = request.url.queryParameter("s")
                        200 to successBody
                    }
                    else -> 404 to """{"msg":"unexpected test request"}"""
                }
                val mediaType = when (path) {
                    "/", "/js/crc32.min.js", "/js/player.js", "/time" -> "text/plain".toMediaType()
                    else -> "application/json".toMediaType()
                }
                Response.Builder()
                    .request(request)
                    .protocol(Protocol.HTTP_1_1)
                    .code(codeAndBody.first)
                    .message(if (codeAndBody.first == 200) "OK" else "Test response")
                    .body(codeAndBody.second.toResponseBody(mediaType))
                    .build()
            }
            .build()
        val params = linkedMapOf(
            "types" to "search",
            "source" to "netease",
            "name" to "private search keyword",
            "count" to "20",
            "pages" to "1",
        )

        assertEquals(successBody, GdStudioApiClient.getText(client, params, ttlMillis = 0L))

        assertEquals(
            listOf(
                GdStudioApiClient.PUBLIC_API_HOST to "/api.php",
                GdStudioApiClient.PUBLIC_API_HOST to "/api.php",
                GdStudioApiClient.OTTER_PROXY_HOST to "/music-api",
            ),
            attempted.take(3),
        )
        assertTrue(attempted.contains("music.gdstudio.org" to "/"))
        assertTrue(attempted.contains("music.gdstudio.org" to "/js/crc32.min.js"))
        assertTrue(attempted.contains("music.gdstudio.org" to "/js/player.js"))
        assertTrue(attempted.contains("music.gdstudio.org" to "/time"))
        assertTrue(attempted.contains("music.gdstudio.org" to "/api.php"))
        assertFalse(attempted.any { it.first == GdStudioApiClient.PRIMARY_HOST })
        assertEquals("netease", signedSource)
        assertEquals("private search keyword", signedKeyword)
        assertEquals("A1B2C3D4", signedSignature)
        assertTrue(attempted.all {
            it.first in setOf(
                GdStudioApiClient.PUBLIC_API_HOST,
                GdStudioApiClient.OTTER_PROXY_HOST,
                "music.gdstudio.org",
            )
        })
        assertEquals(
            listOf(1, 2),
            RecentOperationTrace.snapshot()
                .filter { it.route == "直连" && it.result == "HTTP 503" }
                .take(2)
                .map { it.attempt },
        )
        RecentOperationTrace.clearForTests()
    }

    @Test
    fun publicGatewayRetriesOneImmediate503AndStopsAfterSuccess() {
        RecentOperationTrace.clearForTests()
        val attemptedHosts = mutableListOf<String>()
        var attempts = 0
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                attempts++
                attemptedHosts += chain.request().url.host
                val code = if (attempts == 1) 503 else 200
                val body = if (code == 200) {
                    """{"code":0,"data":[]}"""
                } else {
                    """{"detail":"upstream unavailable"}"""
                }
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(code)
                    .message(if (code == 200) "OK" else "Service Unavailable")
                    .body(body.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        val body = GdStudioApiClient.getText(
            client,
            linkedMapOf(
                "types" to "search",
                "source" to "netease",
                "name" to "private keyword",
            ),
        )

        assertEquals("""{"code":0,"data":[]}""", body)
        assertEquals(2, attempts)
        assertEquals(
            listOf(
                GdStudioApiClient.PUBLIC_API_HOST,
                GdStudioApiClient.PUBLIC_API_HOST,
            ),
            attemptedHosts,
        )
        assertEquals(
            listOf(1, 2),
            RecentOperationTrace.snapshot().map { it.attempt },
        )
        assertFalse(formatRecentOperationTrace().contains("private keyword"))
        RecentOperationTrace.clearForTests()
    }

    @Test
    fun publicGatewayRetryPolicyAcceptsOnlyImmediateTransientServerStatuses() {
        assertEquals(35L, GdStudioApiClient.PUBLIC_API_CALL_TIMEOUT_SECONDS)
        assertTrue(GdStudioApiClient.shouldRetryPublicGateway(IOException("HTTP 502")))
        assertTrue(GdStudioApiClient.shouldRetryPublicGateway(IOException("HTTP 503")))
        assertTrue(GdStudioApiClient.shouldRetryPublicGateway(IOException("HTTP 521")))
        assertFalse(GdStudioApiClient.shouldRetryPublicGateway(IOException("HTTP 429")))
        assertFalse(GdStudioApiClient.shouldRetryPublicGateway(IOException("HTTP 400")))
        assertFalse(
            GdStudioApiClient.shouldRetryPublicGateway(
                SocketTimeoutException("read timed out"),
            ),
        )
    }

    @Test
    fun search503DiagnosticNotesSameProviderSignedFallbackAndSeparatePlaylistSync() {
        val message = GdStudioApiClient.formatPublicGatewayServerError(
            listOf(
                GdStudioApiClient.PublicEndpointFailure("直连", IOException("HTTP 503")),
                GdStudioApiClient.PublicEndpointFailure("Otter代理", IOException("HTTP 503")),
            ),
            linkedMapOf("types" to "search", "source" to "netease"),
        )

        assertTrue(message.contains("GD Studio 公开接口失败"))
        assertTrue(message.contains("操作=search"))
        assertTrue(message.contains("平台=netease"))
        assertTrue(message.contains("同一 GD Studio 的旧签名接口"))
        assertFalse(message.contains("手动切换 API"))
        assertTrue(message.contains("歌单同步仍走网易云接口"))
    }

    @Test
    fun publicGatewayRequestsAreNotStoppedByTheFormerLocalFortyFiveRequestCap() {
        var attempted = 0
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                attempted++
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body("""{"code":0,"data":[]}""".toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()
        val request = Request.Builder()
            .url(
                GdStudioApiClient.buildPublicApiUrl(
                    linkedMapOf("types" to "search", "source" to "netease", "name" to "test"),
                ),
            )
            .build()

        repeat(50) {
            assertEquals(
                """{"code":0,"data":[]}""",
                GdStudioApiSupport.getText(client, request, ttlMillis = 0L),
            )
        }
        assertEquals(50, attempted)
    }

    @Test
    fun proxyNetworkErrorsHaveSpecificSafeDescriptionsWithoutLeakingRequestDetails() {
        val privateUrl = "https://private.example/path?token=hidden"
        assertEquals(
            "超时(SocketTimeoutException)",
            GdStudioApiClient.describePublicEndpointFailure(SocketTimeoutException(privateUrl)),
        )
        assertEquals(
            "无法解析域名(UnknownHostException)",
            GdStudioApiClient.describePublicEndpointFailure(UnknownHostException(privateUrl)),
        )
        assertEquals(
            "SSL 握手失败(SSLHandshakeException)",
            GdStudioApiClient.describePublicEndpointFailure(SSLHandshakeException(privateUrl)),
        )
        assertEquals(
            "连接重置(SocketException)",
            GdStudioApiClient.describePublicEndpointFailure(SocketException("Connection reset by peer: $privateUrl")),
        )
        assertEquals(
            "连接被拒绝(ConnectException)",
            GdStudioApiClient.describePublicEndpointFailure(ConnectException("Connection refused: $privateUrl")),
        )

        val message = GdStudioApiClient.formatPublicGatewayServerError(
            listOf(
                GdStudioApiClient.PublicEndpointFailure(
                    "Otter代理",
                    SocketTimeoutException(privateUrl),
                ),
            ),
            linkedMapOf("types" to "url", "source" to "netease", "id" to "private-track-id"),
        )
        assertTrue(message.contains("Otter代理= 超时(SocketTimeoutException)"))
        assertFalse(message.contains("private.example"))
        assertFalse(message.contains("token=hidden"))
        assertFalse(message.contains("private-track-id"))
    }

    @Test
    fun http429DoesNotAttemptOtterProxy() {
        val attemptedHosts = mutableListOf<String>()
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val request = chain.request()
                attemptedHosts += request.url.host
                Response.Builder()
                    .request(request)
                    .protocol(Protocol.HTTP_1_1)
                    .code(429)
                    .message("Too Many Requests")
                    .body("""{"msg":"rate limited"}""".toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()
        val error = runCatching {
            GdStudioApiClient.getText(
                client,
                linkedMapOf("types" to "search", "source" to "netease", "name" to "test"),
                ttlMillis = 0L,
            )
        }.exceptionOrNull()
        assertTrue(error is IOException)
        assertEquals(listOf(GdStudioApiClient.PUBLIC_API_HOST), attemptedHosts)
    }

    @Test
    fun httpFiveHundredResponsesAreRecognizedAsTemporaryServerErrors() {
        assertTrue(GdStudioApiClient.isTemporaryServerError(IOException("GD Studio API 请求失败：HTTP 503")))
        assertTrue(GdStudioApiClient.isTemporaryServerError(IOException("HTTP 502")))
        assertFalse(GdStudioApiClient.isTemporaryServerError(IOException("HTTP 401")))
        assertFalse(GdStudioApiClient.isTemporaryServerError(IOException("连接超时")))
    }


    @Test
    fun publicGatewayFailureIncludesOnlySafeOperationAndSourceContext() {
        val message = GdStudioApiClient.formatPublicGatewayServerError(
            listOf(
                GdStudioApiClient.PublicEndpointFailure(
                    "直连",
                    IOException("GD Studio API 请求失败：HTTP 503；请求主机=music-api.gdstudio.xyz"),
                ),
                GdStudioApiClient.PublicEndpointFailure(
                    "Otter代理",
                    IOException("GD Studio API 请求失败：HTTP 502"),
                ),
            ),
            linkedMapOf(
                "types" to "search",
                "source" to "kuwo",
                "name" to "private search keyword",
            ),
        )
        assertTrue(message.contains("HTTP 503"))
        assertTrue(message.contains("HTTP 502"))
        assertTrue(message.contains("直连= HTTP 503"))
        assertTrue(message.contains("Otter代理= HTTP 502"))
        assertTrue(message.contains("操作=search"))
        assertTrue(message.contains("平台=kuwo"))
        assertFalse(message.contains("private search keyword"))
    }

    @Test
    fun publicEndpointDiagnosticsIdentifyTimeoutAndDnsFailureWithoutLeakingHostnames() {
        val timeout = GdStudioApiClient.describePublicEndpointFailure(
            IOException("request failed", java.net.SocketTimeoutException("timeout")),
        )
        val dns = GdStudioApiClient.describePublicEndpointFailure(
            IOException("request failed", java.net.UnknownHostException("private.internal.host")),
        )

        assertEquals("超时(SocketTimeoutException)", timeout)
        assertEquals("无法解析域名(UnknownHostException)", dns)
        assertFalse(dns.contains("private.internal.host"))
    }

    @Test
    fun publicApiUsesUnsignedGetQueryOnDedicatedGatewayHost() {
        val url = GdStudioApiClient.buildPublicApiUrl(
            linkedMapOf(
                "types" to "search",
                "source" to "netease",
                "name" to "涙が ほお&x",
                "count" to "20",
                "pages" to "1",
            ),
        )

        assertEquals("https", url.scheme)
        assertEquals("music-api.gdstudio.xyz", url.host)
        assertEquals("/api.php", url.encodedPath)
        assertEquals("search", url.queryParameter("types"))
        assertEquals("netease", url.queryParameter("source"))
        assertEquals("涙が ほお&x", url.queryParameter("name"))
        assertEquals(null, url.queryParameter("s"))
    }

    @Test
    fun otterMusicProxyUsesTheSameUnsignedGetParameters() {
        val url = GdStudioApiClient.buildOtterProxyApiUrl(
            linkedMapOf(
                "types" to "search",
                "source" to "netease",
                "name" to "涙が ほお&x",
                "count" to "20",
                "pages" to "1",
            ),
        )

        assertEquals("https", url.scheme)
        assertEquals("otter-music.pages.dev", url.host)
        assertEquals("/music-api", url.encodedPath)
        assertEquals("search", url.queryParameter("types"))
        assertEquals("netease", url.queryParameter("source"))
        assertEquals("涙が ほお&x", url.queryParameter("name"))
        assertEquals("20", url.queryParameter("count"))
        assertEquals("1", url.queryParameter("pages"))
        assertEquals(null, url.queryParameter("s"))
    }

    @Test
    fun transportErrorsUseOtterFallbackButRateLimitsAndApiBusinessErrorsDoNot() {
        assertTrue(GdStudioApiClient.shouldTryOtterProxy(IOException("HTTP 503")))
        assertTrue(GdStudioApiClient.shouldTryOtterProxy(IOException("连接超时")))
        assertFalse(GdStudioApiClient.shouldTryOtterProxy(IOException("HTTP 429 Too Many Requests")))
        assertFalse(
            GdStudioApiClient.shouldTryOtterProxy(
                IOException("GD Studio 公开 API 返回错误：source temporarily unavailable"),
            ),
        )
    }

    @Test
    fun dualGatewayOutageReportsBothStatusesWithoutSearchKeyword() {
        val message = GdStudioApiClient.formatPublicGatewayServerError(
            listOf(
                GdStudioApiClient.PublicEndpointFailure(
                    "直连",
                    IOException("GD Studio API 请求失败：HTTP 503"),
                ),
                GdStudioApiClient.PublicEndpointFailure(
                    "Otter代理",
                    IOException("GD Studio API 请求失败：HTTP 502"),
                ),
            ),
            linkedMapOf(
                "types" to "search",
                "source" to "netease",
                "name" to "private search keyword",
            ),
        )

        assertTrue(message.contains("HTTP 503"))
        assertTrue(message.contains("HTTP 502"))
        assertTrue(message.contains("直连= HTTP 503"))
        assertTrue(message.contains("Otter代理= HTTP 502"))
        assertTrue(message.contains("操作=search"))
        assertTrue(message.contains("平台=netease"))
        assertTrue(message.contains("Otter代理= HTTP 502"))
        assertFalse(message.contains("private search keyword"))

        val summary = addErrorReportSummary(
            emptyList(),
            "搜索音源",
            IOException(message, IOException("HTTP 503")),
        ).single().message
        assertTrue(summary.contains("HTTP 503"))
        assertTrue(summary.contains("HTTP 502"))
        assertTrue(summary.contains("操作=search"))
        assertTrue(summary.contains("Otter代理= HTTP 502"))
    }

    @Test
    fun publicApiGatewayDetailIsRecognizedAsBusinessError() {
        assertEquals(
            "source temporarily unavailable",
            GdStudioApiClient.apiPayloadError("""{"detail":"source temporarily unavailable"}"""),
        )
        assertEquals(null, GdStudioApiClient.apiPayloadError("""{"code":0,"data":[]}"""))
    }

    @Test
    fun signedGetUrlUsesTheOfficialSignatureWithoutChangingOriginalQueryParameters() {
        val params = linkedMapOf(
            "types" to "search",
            "source" to "netease",
            "name" to "涙が ほお&x",
            "count" to "20",
            "pages" to "1",
        )
        val url = GdStudioApiClient.apiUrl(GdStudioApiClient.PRIMARY_HOST)
        val signedUrl = GdStudioApiClient.buildSignedUrl(
            "music.gdstudio.org",
            params,
            "A1B2C3D4",
        )

        assertEquals("music.gdstudio.xyz", url.host)
        assertEquals("/api.php", url.encodedPath)
        assertEquals("https", signedUrl.scheme)
        assertEquals("music.gdstudio.org", signedUrl.host)
        assertEquals("/api.php", signedUrl.encodedPath)
        assertEquals("search", signedUrl.queryParameter("types"))
        assertEquals("netease", signedUrl.queryParameter("source"))
        assertEquals("涙が ほお&x", signedUrl.queryParameter("name"))
        assertEquals("A1B2C3D4", signedUrl.queryParameter("s"))
    }

    @Test
    fun signedGetUrlRejectsMalformedSignatureInsteadOfSendingIt() {
        val params = linkedMapOf("types" to "search", "source" to "netease", "name" to "test")
        val error = runCatching {
            GdStudioApiClient.buildSignedUrl("music.gdstudio.org", params, "not-a-signature")
        }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
    }

    @Test
    fun signatureRejectionRetriesOnlyWhenVersionOrTimeBucketChanged() {
        assertEquals(
            false,
            GdStudioApiClient.shouldRetryAfterSignatureRejection(
                "2026.09.25",
                "179326946",
                "2026.09.25",
                "179326946",
            ),
        )
        assertEquals(
            true,
            GdStudioApiClient.shouldRetryAfterSignatureRejection(
                "2026.09.25",
                "179326946",
                "2026.10.29",
                "179326946",
            ),
        )
        assertEquals(
            true,
            GdStudioApiClient.shouldRetryAfterSignatureRejection(
                "2026.09.25",
                "179326946",
                "2026.09.25",
                "179326947",
            ),
        )
    }

    @Test
    fun differentSearchPayloadsProduceDifferentEncodedSignerInputs() {
        assertNotEquals(
            GdStudioApiClient.encodeURIComponent("涙がほおを流れても"),
            GdStudioApiClient.encodeURIComponent("あさきゆめみし"),
        )
    }

    @Test
    fun officialChecksumScriptRunsWithTheRequestedHostVersionAndServerTime() {
        val script = """
            function crc32(payload) {
                var xhr = new XMLHttpRequest();
                xhr.open("GET", "/time", false);
                xhr.send();
                return payload === "%E4%B8%AD%E6%96%87" &&
                    window.location.hostname === "music.gdstudio.org" &&
                    mkPlayer.version === "2026.11.30" &&
                    xhr.status === 200 &&
                    xhr.responseText === "1796111504" &&
                    typeof fetch === "undefined" &&
                    typeof WebSocket === "undefined" ? "B7EC3762" : "00000000";
            }
        """.trimIndent()

        assertEquals(
            "B7EC3762",
            GdStudioSigner.runOfficialScript(
                checksumScript = script,
                host = "music.gdstudio.org",
                version = "2026.11.30",
                serverSeconds = 1796111504L,
                encodedPayload = "%E4%B8%AD%E6%96%87",
            ),
        )
    }

    @Test
    fun officialPageScriptDiscoveryKeepsCacheBustQueryAndRejectsThirdPartyHosts() {
        val pageUrl = okhttp3.HttpUrl.Builder()
            .scheme("https")
            .host("music.gdstudio.org")
            .build()
        val html = """
            <script src="/js/player.js?v=20261201"></script>
            <script src="https://cdn.example.invalid/js/crc32.min.js?v=1"></script>
            <script src="/js/crc32.min.js?v=20261201&amp;lang=zh"></script>
        """.trimIndent()

        val scriptUrl = GdStudioSigner.findSiteScriptUrl(html, pageUrl, "/js/crc32.min.js")
        assertEquals("music.gdstudio.org", scriptUrl?.host)
        assertEquals("/js/crc32.min.js", scriptUrl?.encodedPath)
        assertEquals("v=20261201&lang=zh", scriptUrl?.encodedQuery)
        assertEquals(
            null,
            GdStudioSigner.findSiteScriptUrl(
                """<script src="https://cdn.example.invalid/js/player.js"></script>""",
                pageUrl,
                "/js/player.js",
            ),
        )
    }

    @Test
    fun gdstudioAudioLookupUsesUrlIdWhenAvailable() {
        val song = FlacSiteSong(
            id = "track-id",
            platform = "gd:netease",
            title = "测试曲",
            artist = "测试歌手",
            album = "",
            sign = "",
            time = "",
            coverUrl = "",
            urlId = "url-id",
        )
        assertEquals("url-id", gdStudioUrlLookupId(song))
        assertEquals("track-id", gdStudioUrlLookupId(song.copy(urlId = "")))
    }

    @Test
    fun encodeURIComponentMatchesJavascriptEncodingForJapaneseAndPunctuation() {
        assertEquals(
            "%E6%B6%99%E3%81%8C%20%E3%81%BB%E3%81%8A%26x",
            GdStudioApiClient.encodeURIComponent("涙が ほお&x"),
        )
        assertEquals("%21%27%28%29%2A", GdStudioApiClient.encodeURIComponent("!'()*"))
    }

    @Test
    fun flacSongNotFoundIsNotClassifiedAsWebVerification() {
        val message = formatFlacSiteApiError(
            -1,
            "接口请求失败：Song not found or invalid response",
            "下载地址解析",
        )
        assertTrue(message.orEmpty().contains("候选歌曲"))
        assertTrue(isFlacInvalidCandidateError(java.io.IOException(message)))
    }

    @Test
    fun playerVersionIsReadFromTheCurrentlyFetchedSiteScript() {
        assertEquals(
            "2026.10.29",
            GdStudioApiClient.parseVersionFromPlayerScript(
                """const mkPlayer = { version: "2026.10.29" };""",
            ),
        )
        assertEquals(
            "2026.11.03",
            GdStudioApiClient.parseVersionFromPlayerScript(
                """window.mkPlayer = { name: "player", version: '2026.11.03' };""",
            ),
        )
        assertEquals(null, GdStudioApiClient.parseVersionFromPlayerScript("const player = {};"))
    }

    @Test
    fun hiCnTrackIdPrefersDocumentedIdOverLegacyAliases() {
        val documented = mapOf("id" to "official-id", "rid" to "legacy-id", "songid" to "old-id")
        assertEquals("official-id", flacSiteSongId(documented))

        val legacy = mapOf("rid" to "legacy-id", "songid" to "old-id")
        assertEquals("legacy-id", flacSiteSongId(legacy))
    }

    @Test
    fun genericHiCnMinusOneErrorsAreRetriedWithoutAssumingWebVerification() {
        assertTrue(
            isFlacRetryableResolutionError(
                java.io.IOException("下载站接口暂时无法处理请求（-1）。请重新搜索并重试。"),
            ),
        )
        assertTrue(
            isFlacRetryableResolutionError(
                java.io.IOException("下载站无法解析该候选歌曲的下载地址。"),
            ),
        )
        assertEquals(
            false,
            isFlacRetryableResolutionError(
                java.io.IOException("下载站访问验证未通过（HTTP 468）。"),
            ),
        )
    }


    @Test
    fun publicGateway503CauseChainKeepsOperationAndSourceInCopiedSummary() {
        val inner = IOException(
            "GD Studio API 请求失败：HTTP 503；请求主机=music-api.gdstudio.xyz",
        )
        val params = linkedMapOf(
            "types" to "search",
            "source" to "netease",
            "name" to "private search keyword",
        )
        val outer = IOException(
            GdStudioApiClient.formatPublicGatewayServerError(
                listOf(GdStudioApiClient.PublicEndpointFailure("直连", inner)),
                params,
            ),
            inner,
        )

        val summary = addErrorReportSummary(emptyList(), "搜索音源", outer).single().message

        assertTrue(outer.cause === inner)
        assertTrue(summary.contains("HTTP 503"))
        assertTrue(summary.contains("操作=search"))
        assertTrue(summary.contains("平台=netease"))
        assertFalse(summary.contains("请求主机="))
        assertFalse(summary.contains("private search keyword"))
    }


    @Test
    fun userCanceledOkHttpRequestIsNotRetriedThroughOtterButRealTimeoutIs() {
        val attemptedHosts = mutableListOf<String>()
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                attemptedHosts += chain.request().url.host
                throw java.io.InterruptedIOException("Canceled")
            }
            .build()
        val error = runCatching {
            GdStudioApiClient.getText(
                client,
                linkedMapOf("types" to "search", "source" to "netease", "name" to "cancel-test"),
            )
        }.exceptionOrNull()

        assertTrue(error is java.io.InterruptedIOException)
        assertEquals(listOf(GdStudioApiClient.PUBLIC_API_HOST), attemptedHosts)
        assertTrue(GdStudioApiClient.isRequestCancellation(error as IOException))
        assertFalse(GdStudioApiClient.shouldTryOtterProxy(IOException("Canceled")))
        assertFalse(GdStudioApiClient.isRequestCancellation(SocketTimeoutException("timeout")))
        assertTrue(GdStudioApiClient.shouldTryOtterProxy(SocketTimeoutException("timeout")))
        assertEquals(
            "超时(SocketTimeoutException)",
            GdStudioApiClient.describePublicEndpointFailure(SocketTimeoutException("timeout")),
        )
    }

    @Test
    fun userCancellationDoesNotEnterErrorSummaryButSocketTimeoutDoes() {
        var entries = emptyList<ErrorReportSummary>()
        entries = addErrorReportSummary(
            entries,
            "解析试听音源",
            kotlinx.coroutines.CancellationException("用户切歌，取消上一首"),
        )
        entries = addErrorReportSummary(
            entries,
            "解析试听音源",
            java.io.InterruptedIOException("Canceled"),
        )
        assertTrue(entries.isEmpty())

        entries = addErrorReportSummary(
            entries,
            "解析试听音源",
            SocketTimeoutException("timeout"),
        )
        assertEquals(1, entries.size)
        assertEquals("SocketTimeoutException", entries.single().exceptionType)
        assertFalse(isUserInitiatedCancellation(SocketTimeoutException("timeout")))
        assertTrue(isUserInitiatedCancellation(java.io.InterruptedIOException("canceled")))
    }

    @Test
    fun typesUrlCacheIsBriefAndCanBeClearedForOneTrack() {
        assertTrue(GdStudioApiSupport.DOWNLOAD_URL_TTL_MILLIS in 1L..5_000L)
        var requests = 0
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                requests++
                val request = chain.request()
                Response.Builder()
                    .request(request)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body("https://cdn.example/audio-$requests.mp3".toResponseBody("text/plain".toMediaType()))
                    .build()
            }
            .build()
        val params = linkedMapOf(
            "types" to "url",
            "source" to "netease",
            "id" to "cache-clear-track",
            "br" to "320",
        )

        val first = GdStudioApiClient.getText(client, params, GdStudioApiSupport.DOWNLOAD_URL_TTL_MILLIS)
        val cached = GdStudioApiClient.getText(client, params, GdStudioApiSupport.DOWNLOAD_URL_TTL_MILLIS)
        assertEquals(first, cached)
        assertEquals(1, requests)

        GdStudioApiClient.clearDownloadUrlCache("netease", "cache-clear-track", "320")
        val refreshed = GdStudioApiClient.getText(client, params, GdStudioApiSupport.DOWNLOAD_URL_TTL_MILLIS)
        assertNotEquals(first, refreshed)
        assertEquals(2, requests)
    }



    @Test
    fun recentOperationTraceRecordsDirectCacheAndOtterFailureWithoutSearchPayloads() {
        RecentOperationTrace.clearForTests()
        var successfulRequests = 0
        val successClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                successfulRequests++
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body("""{"code":0,"data":[]}""".toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()
        val params = linkedMapOf(
            "types" to "search",
            "source" to "netease",
            "name" to "private song name must not enter the trail",
        )
        repeat(2) {
            assertEquals(
                """{"code":0,"data":[]}""",
                GdStudioApiClient.getText(successClient, params, ttlMillis = 60_000L),
            )
        }
        assertEquals(1, successfulRequests)
        val successEvents = RecentOperationTrace.snapshot()
        assertTrue(successEvents.any { it.route == "直连" && it.result == "HTTP 200" })
        assertTrue(successEvents.any { it.route == "缓存" && it.result == "HTTP 200" })

        val failingClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(503)
                    .message("Service Unavailable")
                    .body("upstream unavailable".toResponseBody("text/plain".toMediaType()))
                    .build()
            }
            .build()
        runCatching {
            GdStudioApiClient.getText(
                failingClient,
                linkedMapOf(
                    "types" to "url",
                    "source" to "netease",
                    "id" to "private-track-id",
                    "br" to "320",
                ),
                ttlMillis = 0L,
            )
        }

        val report = formatRecentOperationTrace()
        assertTrue(report.contains("Otter代理"))
        assertTrue(report.contains("HTTP 503"))
        assertFalse(report.contains("private song name"))
        assertFalse(report.contains("private-track-id"))
        assertFalse(report.contains("https://"))
        assertFalse(report.contains("Cookie"))
        assertFalse(report.contains("Token"))
        RecentOperationTrace.clearForTests()
    }

    @Test
    fun gdStudioSearchUrlPicAndLyricOperationsAreAllTraced() {
        RecentOperationTrace.clearForTests()
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body("""{"code":0,"data":[]}""".toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        val requests = listOf(
            linkedMapOf("types" to "search", "source" to "netease", "name" to "private-keyword"),
            linkedMapOf("types" to "url", "source" to "netease", "id" to "private-track", "br" to "320"),
            linkedMapOf("types" to "pic", "source" to "netease", "id" to "private-pic"),
            linkedMapOf("types" to "lyric", "source" to "netease", "id" to "private-lyric"),
        )
        requests.forEach { GdStudioApiClient.getText(client, it, ttlMillis = 0L) }

        val events = RecentOperationTrace.snapshot()
        assertEquals(listOf("search", "url", "pic", "lyric"), events.map { it.operation })
        assertTrue(events.all { it.service == "GD Studio" && it.platform == "网易云" })
        assertTrue(events.all { it.result == "HTTP 200" && it.route == "直连" })
        val report = formatRecentOperationTrace(events)
        assertFalse(report.contains("private-keyword"))
        assertFalse(report.contains("private-track"))
        assertFalse(report.contains("private-pic"))
        assertFalse(report.contains("private-lyric"))
        RecentOperationTrace.clearForTests()
    }

    @Test
    fun gdStudioApiCodeFailureIsRecordedAsCodeRatherThanRawMessage() {
        RecentOperationTrace.clearForTests()
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body("""{"code":-1,"msg":"private song and token=secret"}""".toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()
        runCatching {
            GdStudioApiClient.getText(
                client,
                linkedMapOf("types" to "url", "source" to "netease", "id" to "private-track"),
            )
        }

        val report = formatRecentOperationTrace()
        assertTrue(report.contains("API code=-1"))
        assertFalse(report.contains("private song"))
        assertFalse(report.contains("private-track"))
        assertFalse(report.contains("secret"))
        RecentOperationTrace.clearForTests()
    }



    @Test
    fun previewResolutionRetryAllowsOnlyTransientTransportAndFiveHundredErrors() {
        assertTrue(
            GdStudioApiClient.isTransientPreviewResolutionFailure(
                IOException("GD Studio 公开接口暂时不可用（HTTP 503）"),
            ),
        )
        assertTrue(
            GdStudioApiClient.isTransientPreviewResolutionFailure(
                SocketTimeoutException("read timeout"),
            ),
        )
        assertFalse(
            GdStudioApiClient.isTransientPreviewResolutionFailure(IOException("HTTP 401 Invalid request")),
        )
        assertFalse(
            GdStudioApiClient.isTransientPreviewResolutionFailure(IOException("HTTP 429 Too Many Requests")),
        )
        assertFalse(
            GdStudioApiClient.isTransientPreviewResolutionFailure(IOException("HTTP 468 Policy")),
        )
        assertFalse(
            GdStudioApiClient.isTransientPreviewResolutionFailure(IOException("Song not found")),
        )
    }

}
