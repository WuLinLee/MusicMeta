package com.wulinlee.musicmeta

import org.junit.Assert.assertEquals
import org.junit.Test

class LyricsTimelineTest {
    @Test
    fun followsTranslationTimestampInsteadOfStickingToFirstLine() {
        val translated = "[00:01.00]第一句\n[00:05.00]第二句"
        assertEquals("第一句", currentLyricLine(translated, "", 2_000, isTranslation = true))
        assertEquals("第二句", currentLyricLine(translated, "", 6_000, isTranslation = true))
    }

    @Test
    fun borrowsOriginalTimelineOnlyWhenUntimedTranslationHasMatchingLineCount() {
        val original = "[00:01.00]First\n[00:05.00]Second\n[00:09.00]Third"
        val translated = "第一句\n第二句\n第三句"
        assertEquals("第一句", currentLyricLine(translated, original, 2_000, isTranslation = true))
        assertEquals("第二句", currentLyricLine(translated, original, 6_000, isTranslation = true))
        assertEquals("第三句", currentLyricLine(translated, original, 10_000, isTranslation = true))
    }

    @Test
    fun mapsUntimedTranslationAcrossOriginalTimelineEvenWhenRowCountsDiffer() {
        val original = "[00:01.00]作曲：张三\n[00:05.00]原文第二行\n[00:09.00]原文第三行\n[00:13.00]编曲：李四"
        val translated = "译文第一行\n译文第二行"
        assertEquals("译文第一行", currentLyricLine(translated, original, 6_000, isTranslation = true))
        assertEquals("译文第二行", currentLyricLine(translated, original, 10_000, isTranslation = true))
        assertEquals("原文第二行", currentLyricLine(original, original, 2_000))
        assertEquals("原文第三行", currentLyricLine(original, original, 14_000))
        assertEquals("译文一", currentLyricLine("译文一\n译文二", "无时间戳原文\n第二行", 6_000, isTranslation = true))
        assertEquals("第二行", currentLyricLine("[00:01.00]第一行\n[00:05.00]第二行", "", 6_000))
    }

    @Test
    fun skipsUntimedCreditsWhenTimestampedLyricRowsAreAvailable() {
        val lyrics = "[00:01.00]歌曲第一句\n作曲：张三\n[00:05.00]歌曲第二句\n编曲：李四"
        assertEquals("歌曲第一句", currentLyricLine(lyrics, lyrics, 3_000))
        assertEquals("歌曲第二句", currentLyricLine(lyrics, lyrics, 7_000))
    }

    @Test
    fun fallsBackToFirstUntimedTranslationLineWhenNoTimelineCanBeUsed() {
        val translated = "译文第一句\n译文第二句"
        assertEquals("译文第一句", currentLyricLine(translated, "没有可用时间轴", 6_000, isTranslation = true))
    }

    @Test
    fun skipsClearlyLabeledTimedCreditsAndContinuesShowingTimedLyrics() {
        val lyrics = "[00:01.00]作曲：张三\n[00:04.00]真正第一句\n[00:05.00]编曲：李四\n[00:08.00]第二句"
        assertEquals("真正第一句", currentLyricLine(lyrics, lyrics, 2_000))
        assertEquals("第二句", currentLyricLine(lyrics, lyrics, 9_000))
    }

    @Test
    fun retainsCreditLinesAsNormalTimedLyrics() {
        val parsed = parseTimedLyricLines("[00:01.00]作曲：张三\n[00:05.00]编曲：李四")
        assertEquals(listOf("作曲：张三", "编曲：李四"), parsed.map { it.text })
    }

    @Test
    fun timelineUsesOriginalLrcTimesForUntimedTranslationRows() {
        val original = "[00:01.00]First\\n[00:05.00]Second\\n[00:09.00]Third\\n[00:13.00]Fourth"
        val translated = "译文一\\n译文二"
        val rows = lyricsTimelineLines(translated, original, isTranslation = true)
        assertEquals(listOf("译文一", "译文二"), rows.map { it.text })
        assertEquals(listOf(1_000, 9_000), rows.map { it.timeMs })
    }

    @Test
    fun timelineRetainsTimestampRowsFromSelectedTranslation() {
        val translated = "[00:02.00]译文一\\n[00:06.00]译文二"
        val rows = lyricsTimelineLines(translated, "", isTranslation = true)
        assertEquals(listOf(2_000, 6_000), rows.map { it.timeMs })
    }

    @Test
    fun timelineKeepsPlainLyricsReadableWithoutInventingTimestamps() {
        val rows = lyricsTimelineLines("First line\\nSecond line", "", isTranslation = false)
        assertEquals(listOf("First line", "Second line"), rows.map { it.text })
        assertEquals(listOf(-1, -1), rows.map { it.timeMs })
    }
}
