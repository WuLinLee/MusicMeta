package com.wulinlee.musicmeta

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadTaskPersistenceCodecTest {
    @Test
    fun sourceAndOptionsRoundTripWithoutSessionMaterial() {
        val submission = DownloadTaskSubmission(
            taskId = "task-1",
            batchId = "batch-1",
            source = DownloadTaskSourceReference(
                providerId = "flac", platformId = "netease", songId = "123",
                searchTitle = "Song", searchArtist = "Artist",
            ),
            track = DownloadTaskTrackMetadata(
                title = "Song", artists = "Artist", album = "Album", id = 42L,
                coverUrl = "https://example.invalid/cover.jpg", durationMs = 180000L,
            ),
            selectedQuality = "FLAC",
            namingFormat = "title_artist",
            subfolderName = "Artist",
            writeAudioTags = true,
            downloadLyrics = true,
            saveWordByWordLyrics = false,
            saveTranslatedLyrics = true,
            saveRomanizationLyrics = false,
            destination = DownloadTaskDestination.safTree("content://provider/tree/opaque"),
        )
        val encoded = DownloadTaskJson.encode(submission)
        val decoded = DownloadTaskJson.decode(encoded)

        assertEquals(submission.taskId, decoded.taskId)
        assertEquals(submission.source, decoded.source)
        assertEquals(submission.track, decoded.track)
        assertEquals(submission.destination.kind, decoded.destination.kind)
        assertEquals("content://provider/tree/opaque", decoded.destination.persistedSafTreeUri())
        assertFalse(encoded.contains("Cookie"))
        assertFalse(encoded.contains("Referer"))
        assertFalse(encoded.contains("sign"))
        assertFalse(encoded.contains("time"))
        assertFalse(encoded.contains("http://download.example"))
    }

    @Test
    fun taskAndDestinationToStringRedactPrivateUrisAndPaths() {
        val destination = DownloadTaskDestination.safTree("content://private/tree/secret")
        assertFalse(destination.toString().contains("secret"))
        val recordString = DownloadTaskRecord(
            submission = DownloadTaskSubmission(
                taskId = "task-2", batchId = null, source = null, track = null,
                selectedQuality = "320k", namingFormat = "title",
                subfolderName = null, writeAudioTags = false, downloadLyrics = false,
                saveWordByWordLyrics = false, saveTranslatedLyrics = false,
                saveRomanizationLyrics = false, destination = destination,
            ),
            incomingAudioPath = "/private/path/audio.flac",
            createdAtEpochMillis = 1L,
            updatedAtEpochMillis = 1L,
        ).toString()
        assertFalse(recordString.contains("/private/path"))
        assertFalse(recordString.contains("secret"))
        assertTrue(recordString.contains("[REDACTED]"))
    }
}
