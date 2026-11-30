package com.wulinlee.musicmeta

import java.io.File
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AudioFileNamerTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun supportsEveryNamingFormatAndTheFallbackFormat() {
        assertEquals("Sample Song.mp3", rename("song_title", sourceName = "title.mp3").name)
        assertEquals("Sample Artist - Sample Song.mp3", rename("artist_song", sourceName = "artist-song.mp3").name)
        assertEquals(
            "Sample Song - Sample Artist [FLAC].mp3",
            rename("song_artist_quality", "FLAC", "song-quality-flac.mp3").name,
        )
        assertEquals(
            "Sample Artist - Sample Song [128k].mp3",
            rename("artist_song_quality", "128k", "artist-quality-128k.mp3").name,
        )
        assertEquals(
            "Sample Song - Sample Artist.mp3",
            rename("unrecognized_format", sourceName = "fallback.mp3").name,
        )
    }

    @Test
    fun defaultArgumentsKeepTheExistingSongArtistFallbackFormat() {
        val source = newSourceFile("default-format.MP3")
        val result = AudioFileNamer.renameForTrack(source, sampleTrack())

        assertEquals("Sample Song - Sample Artist.mp3", result.name)
    }

    @Test
    fun everyNonFlacAndNon128kQualityUsesThe320kLabel() {
        assertEquals(
            "Sample Song - Sample Artist [320k].mp3",
            rename("song_artist_quality", "320k", "quality-320k.mp3").name,
        )
        assertEquals(
            "Unknown Quality Song - Sample Artist [320k].mp3",
            rename(
                namingFormat = "song_artist_quality",
                quality = "unknown-quality",
                sourceName = "quality-other.mp3",
                track = sampleTrack(title = "Unknown Quality Song"),
            ).name,
        )
    }

    @Test
    fun sourceOriginalAndUnmatchedTrackKeepTheOriginalFile() {
        val originalFormatFile = newSourceFile("source-original.mp3")
        val originalFormatResult = AudioFileNamer.renameForTrack(
            originalFormatFile,
            sampleTrack(),
            namingFormat = "source_original",
        )
        assertEquals(originalFormatFile.absolutePath, originalFormatResult.absolutePath)
        assertTrue(originalFormatFile.isFile)

        val unmatchedFile = newSourceFile("unmatched.mp3")
        val unmatchedResult = AudioFileNamer.renameForTrack(unmatchedFile, track = null)
        assertEquals(unmatchedFile.absolutePath, unmatchedResult.absolutePath)
        assertTrue(unmatchedFile.isFile)
    }

    @Test
    fun replacesWindowsInvalidFilenameCharacters() {
        assertEquals(
            "A_B_C_D_E_F_G_H_I_J",
            AudioFileNamer.sanitizeComponent("A\\B/C:D*E?F\"G<H>I|J"),
        )
    }

    @Test
    fun collapsesWhitespaceTrimsOuterDotsAndUsesMusicForEmptyNames() {
        assertEquals(
            "Anime OST Volume 2",
            AudioFileNamer.sanitizeComponent("  Anime\tOST   Volume\n2  "),
        )
        assertEquals("Song", AudioFileNamer.sanitizeComponent("...Song..."))
        assertEquals("music", AudioFileNamer.sanitizeComponent(""))
        assertEquals("music", AudioFileNamer.sanitizeComponent("  ....  "))
    }

    @Test
    fun limitsSanitizedComponentsTo150Characters() {
        assertEquals(150, AudioFileNamer.sanitizeComponent("x".repeat(200)).length)
    }

    @Test
    fun addsASuffixInsteadOfOverwritingAnExistingTarget() {
        val sourceBytes = byteArrayOf(1, 2, 3, 4)
        val existingBytes = byteArrayOf(9, 8, 7)
        val source = newSourceFile("collision-source.mp3", sourceBytes)
        val existing = File(temporaryFolder.root, "Sample Song - Sample Artist.mp3")
        existing.writeBytes(existingBytes)

        val result = AudioFileNamer.renameForTrack(
            source,
            sampleTrack(),
            namingFormat = "song_artist",
        )

        assertEquals("Sample Song - Sample Artist (1).mp3", result.name)
        assertTrue(result.isFile)
        assertFalse(source.exists())
        assertArrayEquals(existingBytes, existing.readBytes())
        assertArrayEquals(sourceBytes, result.readBytes())
    }

    @Test
    fun renamedAudioKeepsTheExactOriginalBytes() {
        val originalBytes = byteArrayOf(0, 1, 2, 3, 0x7f, 0xff.toByte())
        val source = newSourceFile("byte-preservation.mp3", originalBytes)

        val result = AudioFileNamer.renameForTrack(
            source,
            sampleTrack(),
            namingFormat = "song_title",
        )

        assertEquals("Sample Song.mp3", result.name)
        assertFalse(source.exists())
        assertArrayEquals(originalBytes, result.readBytes())
    }

    private fun rename(
        namingFormat: String,
        quality: String = "320k",
        sourceName: String,
        track: MusicTrack = sampleTrack(),
    ): File {
        val source = newSourceFile(sourceName)
        return AudioFileNamer.renameForTrack(source, track, namingFormat, quality)
    }

    private fun newSourceFile(
        name: String,
        bytes: ByteArray = byteArrayOf(1, 2, 3),
    ): File = temporaryFolder.newFile(name).apply { writeBytes(bytes) }

    private fun sampleTrack(title: String = "Sample Song") = MusicTrack(
        id = 123L,
        title = title,
        artists = "Sample Artist",
        album = "Sample Album",
        coverUrl = "",
    )
}
