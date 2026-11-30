package com.wulinlee.musicmeta

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DownloadFolderResolverTest {
    @Test
    fun noneAndUnknownRulesDoNotCreateASubfolder() {
        assertNull(DownloadFolderResolver.resolve("none", samplePlaylist(), sampleTrack()))
        assertNull(DownloadFolderResolver.resolve("unknown", samplePlaylist(), sampleTrack()))
    }

    @Test
    fun playlistRuleUsesPlaylistNameAndSanitizesPathCharacters() {
        assertEquals(
            "Anime OST _ Season 2",
            DownloadFolderResolver.resolve(
                rule = "playlist",
                playlist = samplePlaylist(name = "Anime OST / Season 2"),
                track = null,
            ),
        )
        assertNull(DownloadFolderResolver.resolve("playlist", null, sampleTrack()))
    }

    @Test
    fun artistAndAlbumRulesUseTheSelectedTrackFields() {
        val track = sampleTrack(artists = "Artist A / Artist B", album = "Album: Deluxe")

        assertEquals("Artist A _ Artist B", DownloadFolderResolver.resolve("artist", null, track))
        assertEquals("Album_ Deluxe", DownloadFolderResolver.resolve("album", null, track))
        assertNull(DownloadFolderResolver.resolve("artist", null, null))
        assertNull(DownloadFolderResolver.resolve("album", null, null))
    }

    @Test
    fun artistAlbumRuleIncludesOnlyNonBlankFields() {
        assertEquals(
            "Artist A - Album A",
            DownloadFolderResolver.resolve(
                "artist_album",
                null,
                sampleTrack(artists = "Artist A", album = "Album A"),
            ),
        )
        assertEquals(
            "Artist A",
            DownloadFolderResolver.resolve(
                "artist_album",
                null,
                sampleTrack(artists = "Artist A", album = " "),
            ),
        )
        assertEquals(
            "Album A",
            DownloadFolderResolver.resolve(
                "artist_album",
                null,
                sampleTrack(artists = "", album = "Album A"),
            ),
        )
        assertNull(
            DownloadFolderResolver.resolve(
                "artist_album",
                null,
                sampleTrack(artists = " ", album = ""),
            ),
        )
    }

    @Test
    fun singleFieldRulesPreserveExistingBlankNameSanitization() {
        assertEquals(
            "music",
            DownloadFolderResolver.resolve(
                "artist",
                null,
                sampleTrack(artists = " "),
            ),
        )
        assertEquals(
            "music",
            DownloadFolderResolver.resolve(
                "playlist",
                samplePlaylist(name = ""),
                null,
            ),
        )
    }

    private fun sampleTrack(
        artists: String = "Sample Artist",
        album: String = "Sample Album",
    ) = MusicTrack(
        id = 123L,
        title = "Sample Song",
        artists = artists,
        album = album,
        coverUrl = "",
    )

    private fun samplePlaylist(name: String = "Sample Playlist") = PublicPlaylist(
        id = 456L,
        name = name,
        creator = "Sample Creator",
        coverUrl = "",
        tracks = listOf(sampleTrack()),
    )
}
