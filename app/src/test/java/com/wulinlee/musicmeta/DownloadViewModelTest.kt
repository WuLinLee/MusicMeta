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
