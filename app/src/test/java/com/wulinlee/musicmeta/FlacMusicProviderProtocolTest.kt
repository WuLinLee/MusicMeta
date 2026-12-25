package com.wulinlee.musicmeta

import java.io.IOException
import okhttp3.FormBody
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class FlacMusicProviderProtocolTest {
    @Test
    fun myhkwSearchResultKeepsInternalWyyAliasAndUpstreamFields() {
        val json = JSONObject(
            """
            {
              "id": "12345",
              "media_id": "myhkw:wy:track-abc",
              "platform": "myhkw",
              "name": "晴天",
              "artist": {"name": "周杰伦"},
              "album_name": "叶惠美",
              "time": "1700000000",
              "sign": "signed-value"
            }
            """.trimIndent(),
        )

        val song = parseHiCnSong(json, platform = "wyy", requestUpstreamPlatform = "myhkw")

        assertNotNull(song)
        assertEquals("wyy", song!!.platform)
        assertEquals("12345", song.id)
        assertEquals("myhkw", song.upstreamPlatform)
        assertEquals("myhkw:wy:track-abc", song.upstreamMediaId)
        assertEquals("1700000000", song.time)
        assertEquals("signed-value", song.sign)
    }

    @Test
    fun myhkwSearchResultWithoutLegacyIdFallsBackToMediaId() {
        val json = JSONObject(
            """
            {
              "media_id": "myhkw:wy:track-abc",
              "platform": "myhkw:wy",
              "name": "晴天",
              "artist": "周杰伦"
            }
            """.trimIndent(),
        )

        val song = parseHiCnSong(json, platform = "wyy", requestUpstreamPlatform = "myhkw")

        assertNotNull(song)
        assertEquals("myhkw:wy:track-abc", song!!.id)
        assertEquals("myhkw", song.upstreamPlatform)
        assertEquals("myhkw:wy:track-abc", song.upstreamMediaId)
    }

    @Test
    fun myhkwRequestsUseUpstreamPlatformAndMediaId() {
        val song = sampleSong(
            id = "12345",
            platform = "wyy",
            upstreamPlatform = "myhkw",
            upstreamMediaId = "myhkw:wy:track-abc",
        )

        assertEquals("myhkw" to "myhkw:wy:track-abc", hiCnRequestPlatformAndId(song))
    }

    @Test
    fun searchFormUsesMyhkwAndSearchType() {
        val fields = formFields(
            hiCnSearchFormBody(
                keyword = "  晴天  ",
                requestPlatform = "myhkw",
                searchType = "wy",
            ),
        )

        assertEquals("myhkw", fields["platform"])
        assertEquals("wy", fields["type"])
        assertEquals("晴天", fields["keyword"])
        assertEquals("1", fields["page"])
        assertEquals("20", fields["size"])
    }

    @Test
    fun urlAndLyricFormsUseMediaIdInsteadOfNumericId() {
        val song = sampleSong(
            id = "12345",
            platform = "wyy",
            upstreamPlatform = "myhkw",
            upstreamMediaId = "myhkw:wy:track-abc",
        )
        val (requestPlatform, requestSongId) = hiCnRequestPlatformAndId(song)

        val urlFields = formFields(
            hiCnUrlFormBody(
                requestPlatform = requestPlatform,
                requestSongId = requestSongId,
                format = "mp3",
                bitrate = "320",
                time = song.time,
                sign = song.sign,
            ),
        )
        val lyricFields = formFields(
            hiCnLyricFormBody(
                requestPlatform = requestPlatform,
                requestSongId = requestSongId,
                time = song.time,
                sign = song.sign,
            ),
        )

        assertEquals("myhkw", urlFields["platform"])
        assertEquals("myhkw:wy:track-abc", urlFields["songid"])
        assertEquals("mp3", urlFields["format"])
        assertEquals("320", urlFields["bitrate"])
        assertEquals("myhkw", lyricFields["platform"])
        assertEquals("myhkw:wy:track-abc", lyricFields["songid"])
        assertFalse(urlFields.values.contains("12345"))
        assertFalse(lyricFields.values.contains("12345"))
    }

    @Test
    fun legacyKuwoStillUsesNumericId() {
        val song = sampleSong(id = "98765", platform = "kuwo", upstreamPlatform = "kuwo")
        val (requestPlatform, requestSongId) = hiCnRequestPlatformAndId(song)
        val fields = formFields(
            hiCnUrlFormBody(
                requestPlatform = requestPlatform,
                requestSongId = requestSongId,
                format = "flac",
                bitrate = "2000",
                time = song.time,
                sign = song.sign,
            ),
        )

        assertEquals("kuwo" to "98765", requestPlatform to requestSongId)
        assertEquals("kuwo", fields["platform"])
        assertEquals("98765", fields["songid"])
    }

    @Test
    fun myhkwWithoutMediaIdFailsInsteadOfSendingNumericId() {
        val explicit = sampleSong(
            id = "12345",
            platform = "wyy",
            upstreamPlatform = "myhkw",
            upstreamMediaId = "",
        )
        val restoredLegacy = sampleSong(
            id = "12345",
            platform = "wyy",
            upstreamPlatform = "",
            upstreamMediaId = "",
        )

        listOf(explicit, restoredLegacy).forEach { song ->
            val error = assertThrows(IOException::class.java) {
                hiCnRequestPlatformAndId(song)
            }
            assertTrue(error.message.orEmpty().contains("media_id"))
        }
    }

    @Test
    fun mp3OnlyApiErrorIsExplicitAndNotRetried() {
        val message = formatFlacSiteApiError(
            code = -1,
            detail = "明月浩空仅支持 MP3 音频",
            operation = "下载地址解析",
        )

        assertNotNull(message)
        assertTrue(message!!.contains("仅支持 MP3 音频"))
        assertTrue(message.contains("不会自动降级"))
        assertFalse(isFlacRetryableResolutionError(IOException(message)))
    }

    @Test
    fun restoredCandidateMatchesExactIdAndCompatiblePlatform() {
        val restored = sampleSong(id = "12345", platform = "wyy")
        val wrongPlatform = sampleSong(id = "12345", platform = "kuwo")
        val wrongId = sampleSong(id = "99999", platform = "wyy")
        val fresh = sampleSong(
            id = "12345",
            platform = "wyy",
            upstreamPlatform = "myhkw",
            upstreamMediaId = "myhkw:wy:track-abc",
            time = "1700000100",
            sign = "fresh-sign",
        )

        val matched = selectRestoredSourceCandidate(
            restored,
            listOf(wrongPlatform, wrongId, fresh),
        )

        assertEquals(fresh, matched)
        assertNull(selectRestoredSourceCandidate(restored, listOf(wrongPlatform, wrongId)))
        assertEquals(
            fresh,
            selectRestoredSourceCandidate(restored.copy(platform = "netease"), listOf(fresh)),
        )
    }

    @Test
    fun upstreamPlatformNormalizationHandlesPrefixedAndMissingValues() {
        assertEquals("myhkw", hiCnUpstreamPlatform("myhkw:wy", "kuwo"))
        assertEquals("myhkw", hiCnUpstreamPlatform("myhkw", "kuwo"))
        assertEquals("kuwo", hiCnUpstreamPlatform("", "kuwo"))
        assertEquals("myhkw", hiCnUpstreamPlatform("wyy", "myhkw"))
        assertEquals("myhkw", hiCnUpstreamPlatform("migu", "myhkw"))
        assertEquals("kuwo", hiCnUpstreamPlatform("migu", "kuwo"))
        assertEquals("myhkw", hiCnUpstreamPlatform("kuwo", "myhkw"))
    }

    private fun formFields(form: FormBody): Map<String, String> =
        (0 until form.size).associate { index -> form.name(index) to form.value(index) }

    private fun sampleSong(
        id: String,
        platform: String,
        upstreamPlatform: String = "",
        upstreamMediaId: String = "",
        time: String = "1700000000",
        sign: String = "signed-value",
    ) = FlacSiteSong(
        id = id,
        platform = platform,
        title = "晴天",
        artist = "周杰伦",
        album = "叶惠美",
        sign = sign,
        time = time,
        coverUrl = "",
        upstreamPlatform = upstreamPlatform,
        upstreamMediaId = upstreamMediaId,
    )
}
