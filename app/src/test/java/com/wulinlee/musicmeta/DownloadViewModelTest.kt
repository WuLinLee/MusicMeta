package com.wulinlee.musicmeta

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DownloadViewModelTest {
    @Test
    fun durableSourceIdentityMatchesTheProviderPlatformAndSongOnly() {
        val gdSource = DownloadTaskSourceReference(
            providerId = MusicSourceConfig.BACKEND_GD_STUDIO,
            platformId = "netease",
            songId = "track-42",
        )
        val hiCnSource = DownloadTaskSourceReference(
            providerId = MusicSourceConfig.BACKEND_FLAC_SITE,
            platformId = "netease",
            songId = "track-42",
        )

        assertEquals("gd:netease:track-42", downloadTaskSourceRowKey(gdSource))
        assertEquals("wyy:track-42", downloadTaskSourceRowKey(hiCnSource))
        assertEquals(null, downloadTaskSourceRowKey(null))
    }

    @Test
    fun completedDownloadEmitsResultAfterLoadingStateResets() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        try {
            val result = sampleResult()
            val workflow = FakeDownloadWorkflow { _, onProgress, _ ->
                onProgress("正在下载 测试歌曲……")
                result
            }
            val viewModel = DownloadViewModel(workflow)
            val event = async(start = CoroutineStart.UNDISPATCHED) { viewModel.events.first() }

            viewModel.start(sampleRequest())

            assertEquals(DownloadEvent.Completed(result), event.await())
            assertFalse(viewModel.state.value.isDownloading)
            assertEquals(null, viewModel.state.value.progressMessage)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun workflowFailureIsReportedAndLoadingStateResets() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        try {
            val failure = IllegalStateException("download failed")
            val viewModel = DownloadViewModel(
                FakeDownloadWorkflow { _, _, _ -> throw failure },
            )
            val event = async(start = CoroutineStart.UNDISPATCHED) { viewModel.events.first() }

            viewModel.start(sampleRequest())

            assertEquals(DownloadEvent.Failed(failure), event.await())
            assertFalse(viewModel.state.value.isDownloading)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun cancellationResetsLoadingWithoutReportingAProviderFailure() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        try {
            val viewModel = DownloadViewModel(
                FakeDownloadWorkflow { _, _, _ -> awaitCancellation() },
            )
            val received = mutableListOf<DownloadEvent>()
            val collector = launch { viewModel.events.collect { received += it } }

            viewModel.start(sampleRequest())
            assertTrue(viewModel.state.value.isDownloading)
            viewModel.cancel()
            runCurrent()

            assertFalse(viewModel.state.value.isDownloading)
            assertEquals(null, viewModel.state.value.progressMessage)
            assertTrue(received.isEmpty())
            collector.cancel()
        } finally {
            Dispatchers.resetMain()
        }
    }

 
    @Test
    fun sourceResolutionBuildsWorkflowRequestAndPreservesSelectedProviderContext() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        try {
            var receivedSong: FlacSiteSong? = null
            var receivedFormat = ""
            var receivedBitrate = ""
            var receivedCookie: String? = null
            var receivedAgent = ""
            var workflowRequest: DownloadWorkflowRequest? = null
            val workflow = FakeDownloadWorkflow { request, _, _ ->
                workflowRequest = request
                sampleResult()
            }
            val repository = DownloadUrlRepository(object : DownloadUrlDataSource {
                override suspend fun resolveDownloadUrlForSource(
                    song: FlacSiteSong,
                    format: String,
                    bitrate: String,
                    cookie: String?,
                    userAgent: String,
                ): Pair<String, Boolean> {
                    receivedSong = song
                    receivedFormat = format
                    receivedBitrate = bitrate
                    receivedCookie = cookie
                    receivedAgent = userAgent
                    return "https://cdn.example.com/audio.flac" to false
                }
            })
            val viewModel = DownloadViewModel(
                workflow = workflow,
                downloadUrlRepository = repository,
                ioDispatcher = UnconfinedTestDispatcher(testScheduler),
            )
            val completed = async(start = CoroutineStart.UNDISPATCHED) {
                viewModel.events.first { it is DownloadEvent.Completed }
            }
            val song = sampleSong()

            viewModel.startFromSource(sampleSourceRequest(song))

            assertTrue(completed.await() is DownloadEvent.Completed)
            assertEquals(song, receivedSong)
            assertEquals("flac", receivedFormat)
            assertEquals("2000", receivedBitrate)
            assertEquals("selected-cookie", receivedCookie)
            assertEquals("MusicMeta-Test-Agent", receivedAgent)
            assertEquals("https://cdn.example.com/audio.flac", workflowRequest?.url)
            assertEquals("audio/flac", workflowRequest?.mimeTypeHint)
            assertEquals("https://flac.music.hi.cn/", workflowRequest?.referer)
            assertEquals("selected-cookie", workflowRequest?.cookie)
            assertEquals(song, workflowRequest?.sourceSong)
            assertFalse(viewModel.state.value.isResolvingUrl)
            assertFalse(viewModel.state.value.isDownloading)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun gdStudioResolutionDoesNotForwardHiCnCookieToDownloadRequest() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        try {
            var workflowRequest: DownloadWorkflowRequest? = null
            val workflow = FakeDownloadWorkflow { request, _, _ ->
                workflowRequest = request
                sampleResult()
            }
            val viewModel = DownloadViewModel(
                workflow = workflow,
                downloadUrlRepository = DownloadUrlRepository(object : DownloadUrlDataSource {
                    override suspend fun resolveDownloadUrlForSource(
                        song: FlacSiteSong,
                        format: String,
                        bitrate: String,
                        cookie: String?,
                        userAgent: String,
                    ): Pair<String, Boolean> = "https://cdn.example.com/audio.mp3" to true
                }),
                ioDispatcher = UnconfinedTestDispatcher(testScheduler),
            )
            val completed = async(start = CoroutineStart.UNDISPATCHED) {
                viewModel.events.first { it is DownloadEvent.Completed }
            }

            viewModel.startFromSource(sampleSourceRequest(sampleSong()).copy(selectedQuality = "320k"))
            completed.await()

            assertEquals("https://music.gdstudio.xyz/", workflowRequest?.referer)
            assertEquals(null, workflowRequest?.cookie)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun urlResolutionFailureHasItsOwnEventAndResetsLoadingState() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        try {
            val failure = IllegalStateException("resolver failed")
            var workflowStarted = false
            val viewModel = DownloadViewModel(
                workflow = FakeDownloadWorkflow { _, _, _ ->
                    workflowStarted = true
                    sampleResult()
                },
                downloadUrlRepository = DownloadUrlRepository(object : DownloadUrlDataSource {
                    override suspend fun resolveDownloadUrlForSource(
                        song: FlacSiteSong,
                        format: String,
                        bitrate: String,
                        cookie: String?,
                        userAgent: String,
                    ): Pair<String, Boolean> = throw failure
                }),
                ioDispatcher = UnconfinedTestDispatcher(testScheduler),
            )
            val event = async(start = CoroutineStart.UNDISPATCHED) { viewModel.events.first() }

            viewModel.startFromSource(sampleSourceRequest(sampleSong()))

            val received = event.await()
            assertTrue("Expected ResolutionFailed but received $received", received is DownloadEvent.ResolutionFailed)
            val resolutionError = (received as DownloadEvent.ResolutionFailed).error
            // Coroutine stack-trace recovery may copy exceptions across dispatcher boundaries.
            // Verify the public error contract rather than relying on Throwable reference identity.
            assertEquals(failure.javaClass, resolutionError.javaClass)
            assertEquals(failure.message, resolutionError.message)
            assertFalse(workflowStarted)
            assertFalse(viewModel.state.value.isResolvingUrl)
            assertFalse(viewModel.state.value.isDownloading)
        } finally {
            Dispatchers.resetMain()
        }
    }


    @Test
    fun unsupportedResolvedUrlIsRejectedBeforeStartingAudioWorkflow() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        try {
            var workflowStarted = false
            val viewModel = DownloadViewModel(
                workflow = FakeDownloadWorkflow { _, _, _ ->
                    workflowStarted = true
                    sampleResult()
                },
                downloadUrlRepository = DownloadUrlRepository(object : DownloadUrlDataSource {
                    override suspend fun resolveDownloadUrlForSource(
                        song: FlacSiteSong,
                        format: String,
                        bitrate: String,
                        cookie: String?,
                        userAgent: String,
                    ): Pair<String, Boolean> = "blob:https://example.com/audio" to false
                }),
                ioDispatcher = UnconfinedTestDispatcher(testScheduler),
            )
            val event = async(start = CoroutineStart.UNDISPATCHED) { viewModel.events.first() }

            viewModel.startFromSource(sampleSourceRequest(sampleSong()))

            val result = event.await() as DownloadEvent.ResolutionFailed
            assertEquals("这不是有效的音频下载地址，请重新获取音源。", result.error.message)
            assertFalse(workflowStarted)
            assertFalse(viewModel.state.value.isResolvingUrl)
            assertFalse(viewModel.state.value.isDownloading)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun batchDownloadsRunSeriallyAndPreserveSkippedAndFailedItems() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        try {
            val resolved = mutableListOf<String>()
            val workflowOrder = mutableListOf<String>()
            val workflow = FakeDownloadWorkflow { request, _, _ ->
                workflowOrder += request.track?.title ?: request.sourceSong?.title.orEmpty()
                sampleResult().copy(outputFileName = request.track?.title + ".mp3")
            }
            val repository = DownloadUrlRepository(object : DownloadUrlDataSource {
                override suspend fun resolveDownloadUrlForSource(
                    song: FlacSiteSong,
                    format: String,
                    bitrate: String,
                    cookie: String?,
                    userAgent: String,
                ): Pair<String, Boolean> {
                    resolved += song.title
                    return "https://cdn.example.com/" + song.id + ".mp3" to false
                }
            })
            val viewModel = DownloadViewModel(
                workflow = workflow,
                downloadUrlRepository = repository,
                ioDispatcher = UnconfinedTestDispatcher(testScheduler),
            )
            val first = sampleSong().copy(id = "one", title = "第一首")
            val second = sampleSong().copy(id = "two", title = "第二首")

            viewModel.startBatch(
                listOf(
                    DownloadBatchWorkItem("第一首", request = sampleSourceRequest(first).copy(selectedQuality = "320k")),
                    DownloadBatchWorkItem("无法唯一匹配", skippedReason = "候选版本不唯一。"),
                    DownloadBatchWorkItem("搜索失败", failedReason = "音源接口超时。"),
                    DownloadBatchWorkItem("第二首", request = sampleSourceRequest(second).copy(selectedQuality = "FLAC")),
                ),
            )
            runCurrent()

            assertEquals(listOf("第一首", "第二首"), resolved)
            assertEquals(listOf("第一首", "第二首"), workflowOrder)
            assertEquals(
                listOf(
                    DownloadBatchStatus.SUCCESS,
                    DownloadBatchStatus.SKIPPED,
                    DownloadBatchStatus.FAILED,
                    DownloadBatchStatus.SUCCESS,
                ),
                viewModel.batchState.value.results.map { it.status },
            )
            assertFalse(viewModel.batchState.value.isRunning)
            assertEquals(4, viewModel.batchState.value.completed)
            assertFalse(viewModel.state.value.isResolvingUrl)
            assertFalse(viewModel.state.value.isDownloading)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun batchCancellationMarksCurrentAndNotYetStartedItems() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        try {
            val started = mutableListOf<String>()
            val viewModel = DownloadViewModel(
                workflow = FakeDownloadWorkflow { request, _, _ ->
                    started += request.track?.title ?: request.sourceSong?.title.orEmpty()
                    awaitCancellation()
                },
                downloadUrlRepository = DownloadUrlRepository(object : DownloadUrlDataSource {
                    override suspend fun resolveDownloadUrlForSource(
                        song: FlacSiteSong,
                        format: String,
                        bitrate: String,
                        cookie: String?,
                        userAgent: String,
                    ): Pair<String, Boolean> = "https://cdn.example.com/" + song.id + ".mp3" to false
                }),
                ioDispatcher = UnconfinedTestDispatcher(testScheduler),
            )

            viewModel.startBatch(
                listOf(
                    DownloadBatchWorkItem("当前歌曲", request = sampleSourceRequest(sampleSong())),
                    DownloadBatchWorkItem("下一首", request = sampleSourceRequest(sampleSong().copy(id = "next"))),
                ),
            )
            assertTrue(viewModel.batchState.value.isRunning)
            viewModel.cancel()
            runCurrent()

            assertEquals(listOf("测试歌曲"), started)
            assertEquals(
                listOf(DownloadBatchStatus.CANCELED, DownloadBatchStatus.CANCELED),
                viewModel.batchState.value.results.map { it.status },
            )
            assertFalse(viewModel.batchState.value.isRunning)
            assertFalse(viewModel.state.value.isResolvingUrl)
            assertFalse(viewModel.state.value.isDownloading)
        } finally {
            Dispatchers.resetMain()
        }
    }

    private fun sampleSourceRequest(song: FlacSiteSong) = DownloadSourceRequest(
        song = song,
        cookie = "selected-cookie",
        userAgent = "MusicMeta-Test-Agent",
        track = null,
        namingFormat = "song_artist",
        selectedQuality = "FLAC",
        writeAudioTags = true,
        downloadLyrics = true,
        saveWordByWordLyrics = true,
        saveTranslatedLyrics = true,
        saveRomanizationLyrics = false,
        folderRule = "none",
        playlist = null,
        destinationTreeUri = null,
    )

    private fun sampleSong() = FlacSiteSong(
        id = "source-id",
        platform = "gd:netease",
        title = "测试歌曲",
        artist = "测试歌手",
        album = "测试专辑",
        sign = "",
        time = "",
        coverUrl = "",
    )

    private fun sampleRequest() = DownloadWorkflowRequest(
        url = "https://example.com/audio.mp3",
        userAgent = "MusicMeta-Test-Agent",
        disposition = null,
        mimeTypeHint = "audio/mpeg",
        referer = "https://example.com/",
        cookie = null,
        fallbackUserAgent = "MusicMeta-Test-Agent",
        track = null,
        sourceSong = null,
        namingFormat = "song_artist",
        selectedQuality = "320k",
        writeAudioTags = false,
        downloadLyrics = false,
        saveWordByWordLyrics = false,
        saveTranslatedLyrics = false,
        saveRomanizationLyrics = false,
        folderRule = "none",
        playlist = null,
        destinationTreeUri = null,
    )

    private fun sampleResult() = DownloadWorkflowResult(
        outputFileName = "audio.mp3",
        subfolderName = null,
        track = null,
        writeAudioTags = false,
        coverAvailable = false,
        tagWriteSucceeded = true,
        lyricSummary = "未匹配歌单歌曲",
        sidecarLyricsAttempted = false,
        sidecarWriteSucceeded = true,
    )

    private class FakeDownloadWorkflow(
        private val workflow: suspend (
            DownloadWorkflowRequest,
            (String) -> Unit,
            (Exception) -> Unit,
        ) -> DownloadWorkflowResult,
    ) : DownloadWorkflow {
        override suspend fun execute(
            request: DownloadWorkflowRequest,
            onProgress: (String) -> Unit,
            onMetadataError: (Exception) -> Unit,
        ): DownloadWorkflowResult = workflow(request, onProgress, onMetadataError)
    }
}
