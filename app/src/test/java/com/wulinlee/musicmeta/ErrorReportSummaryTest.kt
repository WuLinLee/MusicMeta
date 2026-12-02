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
            "GD Studio 公开接口暂时不可用（HTTP 503；操作=search；音源=kuwo）；" +
                "已停止无效的备用接口重试，请稍后再试。",
            inner,
        )

        val summary = addErrorReportSummary(emptyList(), "搜索音源", outer).single().message

        assertTrue(summary.contains("操作=search"))
        assertTrue(summary.contains("音源=kuwo"))
        assertFalse(summary.contains("请求主机="))
    }

    @Test
    fun wrappedGdStudioUrlOutagesMergeAcrossDifferentSongTitles() {
        val gatewayMessage =
            "GD Studio 公开接口失败：直连= HTTP 503；Otter代理= HTTP 503；操作=url；音源=netease"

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
        assertTrue(entries.single().message.contains("音源=netease"))
        assertTrue(entries.single().message.contains("HTTP 503"))
        assertFalse(entries.single().message.contains("sweet sweet everytime sweet"))
        assertFalse(entries.single().message.contains("5センチ先の夢"))
        assertFalse(entries.single().message.contains("涙がほおを流れても"))
    }

}
