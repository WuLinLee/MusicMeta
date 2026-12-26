package com.wulinlee.musicmeta

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class MusicTrackMatcherTest {
    private fun sourceTrack(
        id: Long = 100L,
        title: String = "晴天",
        artists: String = "周杰伦",
        album: String = "叶惠美",
        durationMs: Long = 269_000L,
    ) = MusicTrack(id, title, artists, album, "", durationMs)

    private fun candidate(
        id: String,
        title: String = "晴天",
        artist: String = "周杰伦",
        album: String = "叶惠美",
        durationMs: Long = 269_000L,
        platform: String = "gd:netease",
    ) = FlacSiteSong(
        id = id,
        platform = platform,
        title = title,
        artist = artist,
        album = album,
        sign = "",
        time = "",
        coverUrl = "",
        durationMs = durationMs,
    )

    @Test
    fun exactNeteaseSourceIdWinsOverEarlierSearchResults() {
        val target = sourceTrack()
        val earlierSameName = candidate("200", album = "精选集")
        val exactId = candidate("100", artist = "未知歌手", album = "", durationMs = 0L)

        val match = bestFlacTrackMatch(target, listOf(earlierSameName, exactId))

        assertSame(exactId, match?.song)
        assertEquals(FlacTrackMatchBasis.SOURCE_ID, match?.basis)
    }

    @Test
    fun rejectsWrongArtistEvenWhenTitleMatchesExactly() {
        val wrong = candidate("201", artist = "翻唱歌手")
        val correct = candidate("202")

        val match = bestFlacTrackMatch(sourceTrack(), listOf(wrong, correct))

        assertSame(correct, match?.song)
    }

    @Test
    fun albumAndDurationDisambiguateSameTitleAndArtist() {
        val wrongAlbum = candidate("201", album = "精选集")
        val rightAlbum = candidate("202", album = "叶惠美")

        val match = bestFlacTrackMatch(sourceTrack(), listOf(wrongAlbum, rightAlbum))

        assertSame(rightAlbum, match?.song)
        assertEquals(FlacTrackMatchBasis.METADATA, match?.basis)
    }

    @Test
    fun ambiguousDuplicateVersionsAreNotAutomaticallySelected() {
        val first = candidate("201", album = "专辑 A", durationMs = 0L)
        val second = candidate("202", album = "专辑 B", durationMs = 0L)
        val target = sourceTrack(album = "", durationMs = 0L)

        assertNull(bestFlacTrackMatch(target, listOf(first, second)))
    }

    @Test
    fun titleMatchWithoutCompatibleArtistIsRejected() {
        assertNull(
            bestFlacTrackMatch(
                sourceTrack(),
                listOf(candidate("201", artist = "其他歌手")),
            ),
        )
    }

    @Test
    fun liveAndRemixTagsAreNotStrippedAsIfTheyWereTheSameRecording() {
        assertNull(
            bestFlacTrackMatch(
                sourceTrack(title = "晴天"),
                listOf(candidate("201", title = "晴天 (Live)")),
            ),
        )
    }

    @Test
    fun fullWidthPunctuationAndUnicodeCompatibilityFormsAreNormalized() {
        val target = sourceTrack(title = "ＨＥＬＬＯ！")
        val plain = candidate("201", title = "hello")

        assertSame(plain, bestFlacTrackMatch(target, listOf(plain))?.song)
    }

    @Test
    fun exactSourceIdIsOnlyTrustedForNeteaseCandidates() {
        val wrongPlatform = candidate(
            id = "100",
            title = "完全不同的歌",
            artist = "其他歌手",
            platform = "gd:kuwo",
        )

        assertNull(bestFlacTrackMatch(sourceTrack(), listOf(wrongPlatform)))
    }

    @Test
    fun missingArtistNeedsExactAlbumAndCloseDuration() {
        val noArtist = candidate("201", artist = "未知歌手", album = "", durationMs = 0L)
        assertNull(bestFlacTrackMatch(sourceTrack(), listOf(noArtist)))

        val corroborated = noArtist.copy(album = "叶惠美", durationMs = 269_500L)
        assertSame(corroborated, bestFlacTrackMatch(sourceTrack(), listOf(corroborated))?.song)
    }

    @Test
    fun matchingBracketAliasIsAllowedWithoutDroppingVersionTags() {
        val target = sourceTrack(title = "Song")
        val alias = candidate("201", title = "Original Name (Song)")
        assertSame(alias, bestFlacTrackMatch(target, listOf(alias))?.song)
    }

    @Test
    fun playlistIdentityIsOnlyInheritedByAVerifiedSourceMatch() {
        val selected = sourceTrack()

        assertSame(selected, playlistTrackForPlayback(selected, candidate("100")))
        assertNull(playlistTrackForPlayback(selected, candidate("201", title = "另一首歌")))
        assertNull(
            playlistTrackForPlayback(
                selected,
                candidate("local-file", platform = "local"),
            ),
        )
    }
}
