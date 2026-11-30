package com.wulinlee.musicmeta

import org.junit.Assert.assertEquals
import org.junit.Test

class MediaPublisherTest {
    @Test
    fun mapsAllSupportedAudioExtensionsToTheirMimeTypes() {
        val expected = mapOf(
            "mp3" to "audio/mpeg",
            "flac" to "audio/flac",
            "m4a" to "audio/mp4",
            "aac" to "audio/aac",
            "ogg" to "audio/ogg",
            "opus" to "audio/opus",
            "wav" to "audio/wav",
            "wma" to "audio/x-ms-wma",
        )

        expected.forEach { (extension, mimeType) ->
            assertEquals(mimeType, MediaPublisher.mimeTypeForExtension(extension))
        }
    }

    @Test
    fun mimeTypeMappingIsCaseInsensitive() {
        assertEquals("audio/mpeg", MediaPublisher.mimeTypeForExtension("MP3"))
        assertEquals("audio/flac", MediaPublisher.mimeTypeForExtension("FlAc"))
    }

    @Test
    fun unknownExtensionsUseTheGenericBinaryMimeType() {
        assertEquals(
            "application/octet-stream",
            MediaPublisher.mimeTypeForExtension("unknown"),
        )
        assertEquals(
            "application/octet-stream",
            MediaPublisher.mimeTypeForExtension(""),
        )
    }

    @Test
    fun relativeMusicPathUsesTheSharedAudioFileNamerForSubfolders() {
        assertEquals(
            "Download/-07-MusicMeta/Anime OST _ Season 2/",
            MediaPublisher.relativeMusicPath("Anime OST / Season 2"),
        )
        assertEquals(
            "Download/-07-MusicMeta/",
            MediaPublisher.relativeMusicPath(null),
        )
    }
}
