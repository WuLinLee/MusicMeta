package com.wulinlee.musicmeta

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DownloadedAudioPreparerTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun acceptsFlacAndAppliesSelectedNamingFormatWithoutChangingAudioBytes() {
        val source = temporaryFolder.newFile("download.flac")
        val originalBytes = byteArrayOf(0x66, 0x4c, 0x61, 0x43, 1, 2, 3)
        source.writeBytes(originalBytes)

        val result = DownloadedAudioPreparer.prepare(
            sourceFile = source,
            track = sampleTrack(),
            namingFormat = "song_artist_quality",
            selectedQuality = "FLAC",
        )

        assertEquals("Sample Song - Sample Artist [FLAC].flac", result.name)
        assertTrue(result.isFile)
        assertFalse(source.exists())
        assertEquals(originalBytes.toList(), result.readBytes().toList())
    }

    @Test
    fun acceptsMp3ForCompressedQualityAndUsesQualityInFileName() {
        val source = temporaryFolder.newFile("download.mp3")
        source.writeBytes(byteArrayOf(1, 2, 3, 4))

        val result = DownloadedAudioPreparer.prepare(
            sourceFile = source,
            track = sampleTrack(),
            namingFormat = "song_artist_quality",
            selectedQuality = "128k",
        )

        assertEquals("Sample Song - Sample Artist [128k].mp3", result.name)
        assertEquals(listOf<Byte>(1, 2, 3, 4), result.readBytes().toList())
    }

    @Test
    fun rejectsMp3WhenFlacWasSelectedAndKeepsTheSourceFile() {
        val source = temporaryFolder.newFile("download.mp3")
        source.writeBytes(byteArrayOf(1, 2, 3))

        val error = runCatching {
            DownloadedAudioPreparer.prepare(
                sourceFile = source,
                track = sampleTrack(),
                namingFormat = "song_artist",
                selectedQuality = "FLAC",
            )
        }.exceptionOrNull()

        assertTrue(error is java.io.IOException)
        assertTrue(error?.message.orEmpty().contains("不会偷偷转换格式"))
        assertTrue(source.isFile)
        assertEquals(listOf<Byte>(1, 2, 3), source.readBytes().toList())
    }

    @Test
    fun rejectsFlacWhenMp3WasSelectedAndKeepsTheSourceFile() {
        val source = temporaryFolder.newFile("download.flac")
        source.writeBytes(byteArrayOf(1, 2, 3))

        val error = runCatching {
            DownloadedAudioPreparer.prepare(
                sourceFile = source,
                track = sampleTrack(),
                namingFormat = "song_artist",
                selectedQuality = "320k",
            )
        }.exceptionOrNull()

        assertTrue(error is java.io.IOException)
        assertTrue(error?.message.orEmpty().contains("不会转换格式"))
        assertTrue(source.isFile)
    }

    @Test
    fun preservesOriginalFileNameWhenNoTrackIsMatched() {
        val source = temporaryFolder.newFile("site-original.mp3")
        source.writeBytes(byteArrayOf(1, 2, 3))

        val result = DownloadedAudioPreparer.prepare(
            sourceFile = source,
            track = null,
            namingFormat = "song_artist",
            selectedQuality = "320k",
        )

        assertEquals("site-original.mp3", result.name)
        assertTrue(result.exists())
        assertEquals(source.absolutePath, result.absolutePath)
    }

    @Test
    fun addsSuffixInsteadOfOverwritingAnExistingTrackFile() {
        val source = temporaryFolder.newFile("download.mp3")
        source.writeBytes(byteArrayOf(1, 2, 3))
        val existing = File(temporaryFolder.root, "Sample Song - Sample Artist.mp3")
        existing.writeBytes(byteArrayOf(9, 9, 9))

        val result = DownloadedAudioPreparer.prepare(
            sourceFile = source,
            track = sampleTrack(),
            namingFormat = "song_artist",
            selectedQuality = "320k",
        )

        assertEquals("Sample Song - Sample Artist (1).mp3", result.name)
        assertEquals(listOf<Byte>(9, 9, 9), existing.readBytes().toList())
        assertEquals(listOf<Byte>(1, 2, 3), result.readBytes().toList())
    }

    private fun sampleTrack() = MusicTrack(
        id = 123L,
        title = "Sample Song",
        artists = "Sample Artist",
        album = "Sample Album",
        coverUrl = "",
    )
}
