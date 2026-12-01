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
}
