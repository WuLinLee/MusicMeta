package com.wulinlee.musicmeta

import java.io.IOException
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PreviewPlayerTest {
    @Test
    fun mediaPlayerWhatAndExtraCodesHaveReadableChineseDescriptions() {
        assertEquals("未知播放错误", describeMediaPlayerWhat(1))
        assertEquals("媒体服务异常", describeMediaPlayerWhat(100))
        assertEquals("未识别播放错误", describeMediaPlayerWhat(999))

        assertEquals("网络 I/O 错误", describeMediaPlayerExtra(-1004))
        assertEquals("音频格式或数据异常", describeMediaPlayerExtra(-1007))
        assertEquals("不支持的音频格式", describeMediaPlayerExtra(-1010))
        assertEquals("连接超时", describeMediaPlayerExtra(-110))
        assertEquals(
            "底层流读取失败，链接可能已失效或被拦截",
            describeMediaPlayerExtra(Int.MIN_VALUE),
        )
    }

    @Test
    fun streamingErrorIncludesRawCodesAndSelectedServiceAndPlatformOnly() {
        val message = formatPreviewPlayerError(
            what = 1,
            extra = Int.MIN_VALUE,
            isLocalFile = false,
            backend = MusicSourceConfig.BACKEND_GD_STUDIO,
            platform = "netease",
        )

        assertTrue(message.contains("what=1（未知播放错误）"))
        assertTrue(message.contains("extra=-2147483648（底层流读取失败"))
        assertTrue(message.contains("来源类型=在线试听流"))
        assertTrue(message.contains("音源服务=GD Studio"))
        assertTrue(message.contains("平台=网易云"))
        assertFalse(message.contains("https://"))
        assertFalse(message.contains("Cookie"))
        assertFalse(message.contains("Token"))
    }

    @Test
    fun localFileErrorIsIdentifiedWithoutClaimingAnOnlineSource() {
        val message = formatPreviewPlayerError(
            what = 100,
            extra = -1007,
            isLocalFile = true,
            backend = MusicSourceConfig.BACKEND_FLAC_SITE,
            platform = "kuwo",
        )

        assertTrue(message.contains("来源类型=本地文件"))
        assertTrue(message.contains("音源服务=本地文件"))
        assertTrue(message.contains("平台=本地"))
        assertFalse(message.contains("flac.music.hi.cn"))
        assertFalse(message.contains("酷我"))
    }

    @Test
    fun hiCnPlatformLabelIsUsedForSelectedStreamingService() {
        val message = formatPreviewPlayerError(
            what = 1,
            extra = -1004,
            isLocalFile = false,
            backend = MusicSourceConfig.BACKEND_FLAC_SITE,
            platform = "kuwo",
        )

        assertTrue(message.contains("音源服务=flac.music.hi.cn"))
        assertTrue(message.contains("平台=酷我"))
    }

    @Test
    fun repeatedSameCodeAndSourceErrorsStillMergeWithoutSongIdentity() {
        val firstMessage = formatPreviewPlayerError(
            what = 1,
            extra = Int.MIN_VALUE,
            isLocalFile = false,
            backend = MusicSourceConfig.BACKEND_GD_STUDIO,
            platform = "netease",
        )
        val secondMessage = formatPreviewPlayerError(
            what = 1,
            extra = Int.MIN_VALUE,
            isLocalFile = false,
            backend = MusicSourceConfig.BACKEND_GD_STUDIO,
            platform = "netease",
        )

        assertEquals(firstMessage, secondMessage)
        var entries = emptyList<ErrorReportSummary>()
        entries = addErrorReportSummary(entries, "试听音源", IOException(firstMessage))
        entries = addErrorReportSummary(entries, "试听音源", IOException(secondMessage))

        assertEquals(1, entries.size)
        assertEquals(2, entries.single().count)
        assertFalse(entries.single().message.contains("song-title"))
        assertFalse(entries.single().message.contains("https://"))
    }

    @Test
    fun onlineStreamNetworkReadFailureRefreshesUrlOnlyOnceAndNeverForLocalFiles() {
        assertTrue(shouldRetryOnlineStreamWithFreshUrl(1, Int.MIN_VALUE, false, 0))
        assertTrue(shouldRetryOnlineStreamWithFreshUrl(1, -1004, false, 0))
        assertFalse(shouldRetryOnlineStreamWithFreshUrl(1, Int.MIN_VALUE, false, 1))
        assertFalse(shouldRetryOnlineStreamWithFreshUrl(1, -1004, true, 0))
        assertFalse(shouldRetryOnlineStreamWithFreshUrl(100, Int.MIN_VALUE, false, 0))
        assertFalse(shouldRetryOnlineStreamWithFreshUrl(1, -1007, false, 0))
    }

    @Test
    fun remotePreviewHeadersAlwaysHaveUserAgentAndDoNotLeakCookiesAcrossHosts() {
        val crossHost = previewHttpRequestHeaders(
            scheme = "https",
            host = "cdn.example.net",
            suppliedHeaders = mapOf(
                "User-Agent" to "MusicMeta-Test/1.72",
                "Referer" to "https://flac.music.hi.cn/",
                "Cookie" to "session=private-cookie",
            ),
        )
        assertEquals("MusicMeta-Test/1.72", crossHost["User-Agent"])
        assertTrue(crossHost["Accept"].orEmpty().startsWith("audio/"))
        assertEquals("https://flac.music.hi.cn/", crossHost["Referer"])
        assertFalse(crossHost.containsKey("Cookie"))

        val sameHost = previewHttpRequestHeaders(
            scheme = "https",
            host = "flac.music.hi.cn",
            suppliedHeaders = mapOf(
                "Referer" to "https://flac.music.hi.cn/",
                "Cookie" to "session=private-cookie",
            ),
        )
        assertEquals(DEFAULT_PREVIEW_STREAM_USER_AGENT, sameHost["User-Agent"])
        assertEquals("session=private-cookie", sameHost["Cookie"])
        assertTrue(previewHttpRequestHeaders("content", null, emptyMap()).isEmpty())
    }

    @Test
    fun netEasePlaylistCoverIsReusedBeforeResolvingSourcePicId() {
        val sourceSong = FlacSiteSong(
            id = "gd-song-id",
            platform = "gd:netease",
            title = "示例歌曲",
            artist = "示例歌手",
            album = "示例专辑",
            sign = "",
            time = "",
            coverUrl = "",
            coverId = "pic-id",
        )
        val playlistCover = "https://music.163.com/cover/playlist-track.jpg"
        val artworkSong = preferPlaylistTrackCover(sourceSong, playlistCover)
        assertEquals(playlistCover, artworkSong.coverUrl)
        assertEquals(sourceSong.id, artworkSong.id)
        assertEquals(sourceSong.platform, artworkSong.platform)
        assertEquals(sourceSong, preferPlaylistTrackCover(sourceSong, ""))
    }


    @Test
    fun finalOnlineStreamFailureIsProbedOnlyAfterTheSingleAutomaticRetry() {
        assertTrue(shouldProbePreviewAudioFailure(1, Int.MIN_VALUE, false, 1))
        assertTrue(shouldProbePreviewAudioFailure(1, -1004, false, 1))
        assertFalse(shouldProbePreviewAudioFailure(1, Int.MIN_VALUE, false, 0))
        assertFalse(shouldProbePreviewAudioFailure(1, -1004, true, 1))
        assertFalse(shouldProbePreviewAudioFailure(100, Int.MIN_VALUE, false, 1))
        assertFalse(shouldProbePreviewAudioFailure(1, -1007, false, 1))
        assertEquals("mp3", PREVIEW_AUDIO_FORMAT)
        assertEquals("320", PREVIEW_AUDIO_BITRATE)
    }

    @Test
    fun audioProbeUsesHeadThenOneByteRangeGetWhenHeadIsUnsupported() {
        val methods = mutableListOf<String>()
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val request = chain.request()
                methods += request.method
                assertEquals("MusicMeta-Probe-Test", request.header("User-Agent"))
                assertEquals(null, request.header("Cookie"))
                if (request.method == "HEAD") {
                    Response.Builder()
                        .request(request)
                        .protocol(Protocol.HTTP_1_1)
                        .code(405)
                        .message("Method Not Allowed")
                        .header("Content-Type", "text/html; charset=UTF-8")
                        .body("".toResponseBody("text/html".toMediaType()))
                        .build()
                } else {
                    assertEquals("bytes=0-0", request.header("Range"))
                    Response.Builder()
                        .request(request)
                        .protocol(Protocol.HTTP_1_1)
                        .code(206)
                        .message("Partial Content")
                        .header("Content-Type", "text/html; charset=UTF-8")
                        .body("x".toResponseBody("text/html".toMediaType()))
                        .build()
                }
            }
            .build()

        val result = probePreviewAudioStream(
            audioUrl = "https://cdn.example.net/audio-path?token=never-log-this",
            suppliedHeaders = mapOf(
                "User-Agent" to "MusicMeta-Probe-Test",
                "Referer" to "https://flac.music.hi.cn/",
                "Cookie" to "private-cookie",
            ),
            client = client,
        )

        assertEquals(listOf("HEAD", "GET"), methods)
        assertEquals(206, result.httpStatus)
        assertEquals("text/html", result.contentType)
        assertTrue(result.safeSummary().contains("HTTP 206"))
        assertTrue(result.safeSummary().contains("text/html"))
        assertFalse(result.safeSummary().contains("cdn.example.net"))
        assertFalse(result.safeSummary().contains("token"))
        assertFalse(result.safeSummary().contains("private-cookie"))
    }

    @Test
    fun audioProbeReturnsForbiddenJsonWithoutRetryingTheProbe() {
        var requests = 0
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                requests++
                val request = chain.request()
                Response.Builder()
                    .request(request)
                    .protocol(Protocol.HTTP_1_1)
                    .code(403)
                    .message("Forbidden")
                    .header("Content-Type", "application/json; charset=utf-8")
                    .body("{}".toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()
        val probe = probePreviewAudioStream(
            "https://cdn.example.net/audio",
            mapOf("Referer" to "https://music.gdstudio.xyz/"),
            client,
        )
        assertEquals(1, requests)
        assertEquals(403, probe.httpStatus)
        assertEquals("application/json", probe.contentType)
        assertEquals("HTTP 403；Content-Type=application/json", formatPreviewAudioProbeResult(probe))

        val message = formatPreviewPlayerError(
            what = 1,
            extra = Int.MIN_VALUE,
            isLocalFile = false,
            backend = MusicSourceConfig.BACKEND_GD_STUDIO,
            platform = "netease",
            probeResult = probe,
        )
        assertTrue(message.contains("HTTP 403"))
        assertTrue(message.contains("Content-Type=application/json"))
        assertFalse(message.contains("cdn.example.net"))
    }

    @Test
    fun audioProbeFormatsOtherHttpStatusesWithoutIncludingAudioUrls() {
        assertEquals(
            "HTTP 404",
            formatPreviewAudioProbeResult(PreviewAudioProbeResult(httpStatus = 404, contentType = "audio/mpeg")),
        )
        assertEquals(
            "HTTP 503；Content-Type=text/html",
            formatPreviewAudioProbeResult(PreviewAudioProbeResult(httpStatus = 503, contentType = "text/html")),
        )
    }

    @Test
    fun audioProbeNetworkFailuresAreClassifiedWithoutExceptionMessages() {
        val client = OkHttpClient.Builder()
            .addInterceptor { throw java.net.SocketTimeoutException("timeout https://private.example?token=secret") }
            .build()
        val result = probePreviewAudioStream(
            "https://cdn.example.net/audio",
            emptyMap(),
            client,
        )
        assertEquals("超时", result.networkError)
        assertEquals("网络异常=超时", formatPreviewAudioProbeResult(result))
        assertFalse(formatPreviewAudioProbeResult(result).contains("private.example"))
        assertFalse(formatPreviewAudioProbeResult(result).contains("secret"))
    }


}
