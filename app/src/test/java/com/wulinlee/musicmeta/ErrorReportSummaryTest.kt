package com.wulinlee.musicmeta

import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ErrorReportSummaryTest {
    @Test
    fun repeatedUnderlyingHttpErrorsAreMergedAcrossDifferentStages() {
        var entries = emptyList<ErrorReportSummary>()
        repeat(4) {
            entries = addErrorReportSummary(
                entries,
                "搜索音源",
                IOException(
                    "GD Studio 公开接口暂时不可用（HTTP 503）",
                    IOException("GD Studio API 请求失败：HTTP 503；请求主机=music-api.gdstudio.xyz"),
                ),
            )
        }
        entries = addErrorReportSummary(
            entries,
            "解析试听音源",
            IOException(
                "解析歌曲试听地址失败",
                IOException(
                    "GD Studio 公开接口暂时不可用（HTTP 503）",
                    IOException("GD Studio API 请求失败：HTTP 503；请求主机=music-api.gdstudio.xyz"),
                ),
            ),
        )

        assertEquals(1, entries.size)
        assertEquals(5, entries.single().count)
        assertEquals(4, entries.single().stageCounts["搜索音源"])
        assertEquals(1, entries.single().stageCounts["解析试听音源"])
    }

    @Test
    fun differentUnderlyingFailuresRemainSeparate() {
        var entries = emptyList<ErrorReportSummary>()
        entries = addErrorReportSummary(
            entries,
            "搜索音源",
            IOException("下载站验证 Cookie 尚未就绪"),
        )
        entries = addErrorReportSummary(
            entries,
            "搜索音源",
            IOException("GD Studio 公开接口暂时不可用（HTTP 503）"),
        )

        assertEquals(2, entries.size)
        assertEquals(2, entries.sumOf { it.count })
    }

    @Test
    fun copiedReportIsShortAndKeepsOccurrenceCounts() {
        var entries = emptyList<ErrorReportSummary>()
        repeat(7) {
            entries = addErrorReportSummary(entries, "搜索音源", IOException("HTTP 503"))
        }
        val report = formatErrorReportSummary(entries, "1.72-debug", "Xiaomi 22041216C", "14 (API 34)")

        assertTrue(report.contains("问题类型: 1"))
        assertTrue(report.contains("发生次数: 7"))
        assertTrue(report.contains("搜索音源 ×7"))
        assertFalse(report.contains("异常详情（含原因、抑制异常和调用栈）"))
    }
    @Test
    fun hiCnSessionCookieStateLabelsArePreservedButSecretsStayRedacted() {
        val error = IOException(
            "平台=wyy，会话Cookie=未提供；会话Cookie=完整；会话Cookie=不完整；" +
                "Cookie=raw-cookie-value; token=raw-token-value; sign=raw-sign-value; " +
                "authorization=raw-auth-value; https://example.test/path?token=raw-url-token",
        )

        val summary = addErrorReportSummary(emptyList(), "搜索音源", error).single().message

        assertTrue(summary.contains("会话Cookie=未提供"))
        assertTrue(summary.contains("会话Cookie=完整"))
        assertTrue(summary.contains("会话Cookie=不完整"))
        assertFalse(summary.contains("raw-cookie-value"))
        assertFalse(summary.contains("raw-token-value"))
        assertFalse(summary.contains("raw-sign-value"))
        assertFalse(summary.contains("raw-auth-value"))
        assertFalse(summary.contains("raw-url-token"))
        assertFalse(summary.contains("https://example.test"))
    }

    @Test
    fun actualHiCnSessionCookieValueIsStillRedacted() {
        val summary = addErrorReportSummary(
            emptyList(),
            "搜索音源",
            IOException("平台=wyy，会话Cookie=real-session-secret"),
        ).single().message

        assertFalse(summary.contains("real-session-secret"))
        assertTrue(summary.contains("<敏感字段已隐藏>"))
    }

    @Test
    fun contextualGdStudioGatewayCauseIsPreferredOverDeepestHttpCause() {
        val inner = IOException(
            "GD Studio API 请求失败：HTTP 503；请求主机=music-api.gdstudio.xyz",
        )
        val outer = IOException(
            "GD Studio 公开接口暂时不可用（HTTP 503；操作=search；平台=kuwo）；" +
                "已停止无效的备用接口重试，请稍后再试。",
            inner,
        )

        val summary = addErrorReportSummary(emptyList(), "搜索音源", outer).single().message

        assertTrue(summary.contains("操作=search"))
        assertTrue(summary.contains("平台=kuwo"))
        assertFalse(summary.contains("请求主机="))
    }

    @Test
    fun wrappedGdStudioUrlOutagesMergeAcrossDifferentSongTitles() {
        val gatewayMessage =
            "GD Studio 公开接口失败：直连= HTTP 503；Otter代理= HTTP 503；操作=url；平台=netease"

        fun wrapped(songTitle: String): IOException {
            val gatewayCause = IOException(gatewayMessage, IOException("GD Studio API 请求失败：HTTP 503"))
            return IOException(
                "GD Studio 解析《$songTitle》的下载地址失败（${gatewayCause.message}）。",
                gatewayCause,
            )
        }

        var entries = emptyList<ErrorReportSummary>()
        entries = addErrorReportSummary(entries, "解析试听音源", wrapped("sweet sweet everytime sweet"))
        entries = addErrorReportSummary(entries, "解析试听音源", wrapped("5センチ先の夢"))
        entries = addErrorReportSummary(entries, "解析试听音源", wrapped("涙がほおを流れても"))

        assertEquals(1, entries.size)
        assertEquals(3, entries.single().count)
        assertTrue(entries.single().message.contains("操作=url"))
        assertTrue(entries.single().message.contains("平台=netease"))
        assertTrue(entries.single().message.contains("HTTP 503"))
        assertFalse(entries.single().message.contains("sweet sweet everytime sweet"))
        assertFalse(entries.single().message.contains("5センチ先の夢"))
        assertFalse(entries.single().message.contains("涙がほおを流れても"))
    }


    @Test
    fun recentOperationTraceKeepsLastTwentyFourEventsInChronologicalOrderWithTimeAndDuration() {
        RecentOperationTrace.clearForTests()
        repeat(30) { index ->
            RecentOperationTrace.record(
                startedAtNanos = System.nanoTime() - index * 1_000_000L,
                service = "GD Studio",
                platform = "netease",
                operation = "search",
                route = "直连",
                result = "HTTP ${200 + index}",
            )
        }

        val events = RecentOperationTrace.snapshot()
        assertEquals(24, events.size)
        assertEquals("HTTP 206", events.first().result)
        assertEquals("HTTP 229", events.last().result)
        assertTrue(events.all { Regex("""^\d{2}:\d{2}:\d{2}$""").matches(it.time) })
        assertTrue(events.all { it.elapsedMillis >= 0L })

        val report = formatErrorReportSummary(
            entries = emptyList(),
            appVersion = "1.72-debug",
            device = "test-device",
            androidVersion = "14",
            recentOperations = events,
        )
        assertTrue(report.contains("最近操作轨迹（最多 24 条，已脱敏）"))
        assertTrue(report.indexOf("HTTP 206") < report.indexOf("HTTP 229"))
        RecentOperationTrace.clearForTests()
    }

    @Test
    fun networkPhaseCollectorKeepsOnlyFixedTimingsAndTotal() {
        var now = 0L
        val collector = NetworkPhaseCollector { now }
        collector.callStarted()
        now += 1_000_000L
        collector.beginPhase("DNS")
        now += 5_000_000L
        collector.endPhase("DNS")
        collector.beginPhase("TCP")
        now += 7_000_000L
        collector.endPhase("TCP")
        collector.callFinished()

        assertEquals(
            listOf(
                NetworkPhaseTiming("DNS", 5L),
                NetworkPhaseTiming("TCP", 7L),
                NetworkPhaseTiming("总计", 13L),
            ),
            collector.snapshot(),
        )
    }

    @Test
    fun networkPhaseCollectorFinalizesInterruptedPhaseAndResetsReusedProbe() {
        var now = 0L
        val collector = NetworkPhaseCollector { now }
        collector.callStarted()
        now += 3_000_000L
        collector.beginPhase("首包")
        now += 10_000_000L
        collector.callFinished()

        assertEquals(
            listOf(
                NetworkPhaseTiming("首包", 10L),
                NetworkPhaseTiming("总计", 13L),
            ),
            collector.snapshot(),
        )

        collector.callStarted()
        now += 2_000_000L
        collector.beginPhase("DNS")
        now += 4_000_000L
        collector.endPhase("DNS")
        collector.callFinished()

        assertEquals(
            listOf(
                NetworkPhaseTiming("DNS", 4L),
                NetworkPhaseTiming("总计", 6L),
            ),
            collector.snapshot(),
        )
    }

    @Test
    fun recentOperationEventFormatsRetryAndRejectsUnknownPhaseLabels() {
        RecentOperationTrace.clearForTests()
        RecentOperationTrace.record(
            startedAtNanos = System.nanoTime(),
            service = "GD Studio",
            platform = "netease",
            operation = "url",
            route = "直连",
            result = "HTTP 503",
            attempt = 2,
            networkPhases = listOf(
                NetworkPhaseTiming("DNS", 12L),
                NetworkPhaseTiming("private-song-title", 99L),
            ),
        )

        val line = formatRecentOperationEvent(RecentOperationTrace.snapshot().single())
        assertTrue(line.contains("重试#2"))
        assertTrue(line.contains("DNS=12ms"))
        assertFalse(line.contains("private-song-title"))

        RecentOperationTrace.clear()
        assertTrue(RecentOperationTrace.snapshot().isEmpty())
    }

    @Test
    fun recentOperationTraceStrictlyRedactsNamesKeywordsUrlsCookiesTokensAndSignatures() {
        RecentOperationTrace.clearForTests()
        val secretTitle = "私密歌名-Blue-Sky"
        val secretArtist = "私密歌手-Artist"
        val secretKeyword = "search-keyword-never-copy"
        val secretUrl = "https://cdn.private.example/audio.mp3?token=private-token"
        val secretCookie = "Cookie=private-cookie"
        val secretSign = "sign=private-signature"
        RecentOperationTrace.record(
            System.nanoTime(),
            service = "https://api.private.example/$secretTitle",
            platform = "$secretArtist $secretKeyword",
            operation = "search $secretKeyword",
            route = "$secretUrl $secretCookie",
            result = "$secretTitle $secretUrl $secretCookie $secretSign HTTP 403 $secretUrl",
        )

        val report = formatErrorReportSummary(
            entries = emptyList(),
            appVersion = "1.72-debug",
            device = "test-device",
            androidVersion = "14",
        )
        listOf(secretTitle, secretArtist, secretKeyword, secretUrl, "private-token", "private-cookie", "private-signature")
            .forEach { assertFalse("Leaked value: $it", report.contains(it)) }
        assertTrue(report.contains("未知服务"))
        assertTrue(report.contains("其他平台"))
        assertTrue(report.contains("其他操作"))
        assertTrue(report.contains("其他通路"))
        RecentOperationTrace.clearForTests()
    }

    @Test
    fun recentPreviewTraceLabelsOnlineStreamAndLocalFileExplicitly() {
        RecentOperationTrace.clearForTests()
        val startedAt = RecentOperationTrace.start()
        RecentOperationTrace.record(
            startedAt, "GD Studio", "netease", "试听", "MediaPlayer", "播放开始",
            sourceType = "在线试听流",
        )
        RecentOperationTrace.record(
            startedAt, "本地文件", "local", "试听", "MediaPlayer", "播放开始",
            sourceType = "本地文件",
        )

        val report = formatRecentOperationTrace()
        assertTrue(report.contains("在线试听流"))
        assertTrue(report.contains("本地文件"))
        RecentOperationTrace.clearForTests()
    }

    @Test
    fun safeOperationBodyResultRecognizesApiErrorsInsideHttp200Responses() {
        assertEquals("API code=-1", safeOperationBodyResult("""{"code":-1,"msg":"private title"}"""))
        assertEquals("HTTP 200", safeOperationBodyResult("LRC content"))
    }

    @Test
    fun safeOperationFailureResultKeepsOnlyHttpOrApiCodeClassification() {
        val http = safeOperationFailureResult(
            IOException("request https://secret.example/audio?token=private HTTP 503; title=private-song"),
        )
        val api = safeOperationFailureResult(
            IOException("API code=-1; keyword=private-keyword; Cookie=private-cookie"),
        )

        assertEquals("HTTP 503", http)
        assertEquals("API code=-1", api)
        assertFalse(http.contains("secret.example"))
        assertFalse(api.contains("private-cookie"))
    }



    @Test
    fun recentPreviewTraceLabelsMedia3StartAndFailureExplicitly() {
        RecentOperationTrace.clearForTests()
        val started = RecentOperationTrace.start()
        RecentOperationTrace.record(
            started, "GD Studio", "netease", "试听", "Media3", "开始播放",
            sourceType = "在线试听流",
        )
        val failed = RecentOperationTrace.start()
        RecentOperationTrace.record(
            failed, "GD Studio", "netease", "试听", "MediaController", "播放失败",
            sourceType = "在线试听流",
        )

        val events = RecentOperationTrace.snapshot()
        assertEquals("Media3", events[0].route)
        assertEquals("播放开始", events[0].result)
        assertEquals("Media3", events[1].route)
        assertEquals("播放失败", events[1].result)
        RecentOperationTrace.clearForTests()
    }

}
