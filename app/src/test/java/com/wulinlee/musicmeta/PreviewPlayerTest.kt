package com.wulinlee.musicmeta

import java.io.IOException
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
}
