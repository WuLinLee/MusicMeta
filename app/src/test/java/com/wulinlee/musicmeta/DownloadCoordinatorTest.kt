package com.wulinlee.musicmeta

import android.net.Uri
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class DownloadCoordinatorTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun successfulWorkflowPreservesStageOrderAndDeletesBothTemporaryFiles() = runBlocking {
        val source = sourceFile()
        val output = outputFile()
        val dataSource = FakeDownloadWorkflowDataSource(source, output)
        val coordinator = DownloadCoordinator(dataSource, metadataRepository())
        val progress = mutableListOf<String>()
        val metadataErrors = mutableListOf<Exception>()

        val result = coordinator.execute(
            request(track = sampleTrack(), sourceSong = sampleSong(), downloadLyrics = true),
            onProgress = progress::add,
            onMetadataError = metadataErrors::add,
        )

        assertEquals(
            listOf("download", "prepare", "write-tags", "publish-audio", "publish-lyrics", "delete:prepared.mp3", "delete:download.mp3"),
            dataSource.calls,
        )
        assertEquals(
            listOf(
                "正在下载 测试歌曲……",
                "下载完成，正在核对所选音质并写入歌曲信息……",
                "正在获取《测试歌曲》的封面和歌词……",
                "正在保存到手机音乐库……",
            ),
            progress,
        )
        assertTrue(metadataErrors.isEmpty())
        assertEquals("prepared.mp3", result.outputFileName)
        assertEquals("测试歌手 - 测试专辑", result.subfolderName)
        assertTrue(result.coverAvailable)
        assertTrue(result.tagWriteSucceeded)
        assertTrue(result.sidecarLyricsAttempted)
        assertTrue(result.sidecarWriteSucceeded)
        assertEquals("歌词已准备保存为 .lrc", result.lyricSummary)
        assertFalse(source.exists())
        assertFalse(output.exists())
    }

    @Test
    fun metadataFailureIsReportedButSelectedSourceLyricsAndAudioPublishingContinue() = runBlocking {
        val source = sourceFile()
        val output = outputFile()
        val dataSource = FakeDownloadWorkflowDataSource(source, output)
        val failure = IOException("metadata unavailable")
        val coordinator = DownloadCoordinator(
            dataSource,
            metadataRepository(metadataFailure = failure, sourceLyrics = PreviewLyrics(original = "[00:01.00]来源原文")),
        )
        val warnings = mutableListOf<Exception>()

        val result = coordinator.execute(
            request(track = sampleTrack(), sourceSong = sampleSong(), writeAudioTags = false),
            onProgress = {},
            onMetadataError = warnings::add,
        )

        assertEquals(listOf(failure), warnings)
        assertFalse(result.coverAvailable)
        assertTrue(result.tagWriteSucceeded)
        assertFalse(dataSource.calls.contains("write-tags"))
        assertTrue(dataSource.calls.contains("publish-audio"))
        assertFalse(source.exists())
        assertFalse(output.exists())
    }

    @Test
    fun tagAndSidecarFailuresAreNonFatalAndReportedInTheResult() = runBlocking {
        val source = sourceFile()
        val output = outputFile()
        val dataSource = FakeDownloadWorkflowDataSource(
            sourceFile = source,
            preparedFile = output,
            tagFailure = IOException("tag write failed"),
            lyricsFailure = IOException("sidecar write failed"),
        )
        val coordinator = DownloadCoordinator(
            dataSource,
            metadataRepository(sourceLyrics = PreviewLyrics(original = "[00:01.00]原文")),
        )

        val result = coordinator.execute(
            request(track = sampleTrack(), sourceSong = sampleSong(), downloadLyrics = true),
            onProgress = {},
            onMetadataError = {},
        )

        assertTrue(dataSource.calls.contains("publish-audio"))
        assertTrue(result.coverAvailable)
        assertFalse(result.tagWriteSucceeded)
        assertTrue(result.sidecarLyricsAttempted)
        assertFalse(result.sidecarWriteSucceeded)
        assertFalse(source.exists())
        assertFalse(output.exists())
    }

    @Test
    fun unmatchedWebsiteDownloadSkipsMetadataAndTagWriting() = runBlocking {
        val source = sourceFile()
        val output = outputFile()
        val dataSource = FakeDownloadWorkflowDataSource(source, output)
        val metadataCalls = mutableListOf<String>()
        val coordinator = DownloadCoordinator(
            dataSource,
            metadataRepository(calls = metadataCalls),
        )

        val result = coordinator.execute(
            request(track = null, sourceSong = null),
            onProgress = {},
            onMetadataError = {},
        )

        assertEquals("未匹配歌单歌曲", result.lyricSummary)
        assertFalse(result.coverAvailable)
        assertTrue(result.tagWriteSucceeded)
        assertFalse(result.sidecarLyricsAttempted)
        assertTrue(metadataCalls.isEmpty())
        assertFalse(dataSource.calls.contains("write-tags"))
        assertTrue(dataSource.calls.contains("publish-audio"))
        assertFalse(source.exists())
        assertFalse(output.exists())
    }

    @Test
    fun fatalAudioPublicationFailurePropagatesAndCleansTemporaryFiles() = runBlocking {
        val source = sourceFile()
        val output = outputFile()
        val failure = IOException("publish failed")
        val dataSource = FakeDownloadWorkflowDataSource(
            sourceFile = source,
            preparedFile = output,
            publishFailure = failure,
        )
        val coordinator = DownloadCoordinator(dataSource, metadataRepository())

        val thrown = runCatching {
            coordinator.execute(
                request(track = null, sourceSong = null),
                onProgress = {},
                onMetadataError = {},
            )
        }.exceptionOrNull()

        assertNotNull(thrown)
        assertEquals(failure, thrown)
        assertFalse(source.exists())
        assertFalse(output.exists())
        assertTrue(dataSource.calls.contains("delete:prepared.mp3"))
        assertTrue(dataSource.calls.contains("delete:download.mp3"))
    }

    @Test
    fun cancellationDuringPreparationPropagatesAndStillCleansDownloadedFile() = runBlocking {
        val source = sourceFile()
        val output = File(temporaryFolder.root, "prepared.mp3")
        val dataSource = FakeDownloadWorkflowDataSource(
            sourceFile = source,
            preparedFile = output,
            prepareFailure = CancellationException("cancelled"),
        )
        val coordinator = DownloadCoordinator(dataSource, metadataRepository())

        val thrown = runCatching {
            coordinator.execute(
                request(track = null, sourceSong = null),
                onProgress = {},
                onMetadataError = {},
            )
        }.exceptionOrNull()

        assertTrue(thrown is CancellationException)
        assertFalse(source.exists())
        assertFalse(output.exists())
    }

    private fun sourceFile() = File(temporaryFolder.root, "download.mp3").apply { writeBytes(byteArrayOf(1, 2, 3)) }
    private fun outputFile() = File(temporaryFolder.root, "prepared.mp3").apply { writeBytes(byteArrayOf(4, 5, 6)) }

    private fun request(
        track: MusicTrack?,
        sourceSong: FlacSiteSong?,
        writeAudioTags: Boolean = true,
        downloadLyrics: Boolean = false,
    ) = DownloadWorkflowRequest(
        url = "https://example.com/audio.mp3",
        userAgent = "MusicMeta-Test-Agent",
        disposition = null,
        mimeTypeHint = "audio/mpeg",
        referer = "https://example.com/",
        cookie = "selected-cookie",
        fallbackUserAgent = "MusicMeta-Fallback-Agent",
        track = track,
        sourceSong = sourceSong,
        namingFormat = "song_artist",
        selectedQuality = "320k",
        writeAudioTags = writeAudioTags,
        downloadLyrics = downloadLyrics,
        saveWordByWordLyrics = true,
        saveTranslatedLyrics = true,
        saveRomanizationLyrics = false,
        folderRule = "artist_album",
        playlist = null,
        destinationTreeUri = null,
    )

    private fun metadataRepository(
        metadataFailure: Exception? = null,
        sourceLyrics: PreviewLyrics = PreviewLyrics(),
        calls: MutableList<String> = mutableListOf(),
    ) = DownloadMetadataRepository(
        trackAssetsDataSource = object : TrackAssetsDataSource {
            override suspend fun fetchAssets(track: MusicTrack): TrackAssets {
                calls += "metadata"
                metadataFailure?.let { throw it }
                return sampleAssets()
            }
        },
        sourceLyricsDataSource = object : SourceLyricsDataSource {
            override suspend fun fetchLyrics(
                song: FlacSiteSong,
                cookie: String?,
                userAgent: String,
            ): PreviewLyrics {
                calls += "source-lyrics"
                assertEquals("selected-cookie", cookie)
                assertEquals("MusicMeta-Fallback-Agent", userAgent)
                return sourceLyrics
            }
        },
    )

    private fun sampleTrack() = MusicTrack(
        id = 1L,
        title = "测试歌曲",
        artists = "测试歌手",
        album = "测试专辑",
        coverUrl = "",
    )

    private fun sampleSong() = FlacSiteSong(
        id = "source-1",
        platform = "wyy",
        title = "测试歌曲",
        artist = "测试歌手",
        album = "测试专辑",
        sign = "",
        time = "",
        coverUrl = "",
    )

    private fun sampleAssets() = TrackAssets(
        coverBytes = byteArrayOf(1, 2, 3),
        coverMimeType = "image/jpeg",
        originalLyrics = "[00:01.00]原文",
        translatedLyrics = "[00:01.00]翻译",
        bilingualLyrics = "[00:01.00]双语",
    )

    private class FakeDownloadWorkflowDataSource(
        val sourceFile: File,
        val preparedFile: File,
        private val tagFailure: Exception? = null,
        private val lyricsFailure: Exception? = null,
        private val publishFailure: Exception? = null,
        private val prepareFailure: Exception? = null,
    ) : DownloadWorkflowDataSource {
        val calls = mutableListOf<String>()

        override suspend fun downloadAudio(
            url: String,
            userAgent: String,
            cookie: String?,
            disposition: String?,
            mimeTypeHint: String?,
            referer: String,
        ): File {
            calls += "download"
            return sourceFile
        }

        override suspend fun prepareAudio(
            sourceFile: File,
            track: MusicTrack?,
            namingFormat: String,
            selectedQuality: String,
        ): File {
            calls += "prepare"
            prepareFailure?.let { throw it }
            return preparedFile
        }

        override suspend fun writeAudioTags(
            outputFile: File,
            track: MusicTrack,
            assets: TrackAssets,
            lyrics: String,
        ) {
            calls += "write-tags"
            tagFailure?.let { throw it }
        }

        override suspend fun publishAudio(
            outputFile: File,
            track: MusicTrack?,
            destinationTreeUri: Uri?,
            subfolderName: String?,
        ) {
            calls += "publish-audio"
            publishFailure?.let { throw it }
        }

        override suspend fun publishLyrics(
            fileName: String,
            content: String,
            destinationTreeUri: Uri?,
            subfolderName: String?,
        ) {
            calls += "publish-lyrics"
            lyricsFailure?.let { throw it }
        }

        override suspend fun deleteTemporaryFile(file: File) {
            calls += "delete:" + file.name
            file.delete()
        }
    }
}
