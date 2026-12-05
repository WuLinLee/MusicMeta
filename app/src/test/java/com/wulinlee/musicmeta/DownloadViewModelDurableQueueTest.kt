package com.wulinlee.musicmeta

import androidx.lifecycle.ViewModelStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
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
class DownloadViewModelDurableQueueTest {
    @Test
    fun singleSourceIsQueuedUsingOnlyStableNonSecretReference() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        try {
        val store = RecordingTaskStore()
        val scheduler = RecordingDownloadScheduler()
        val song = sampleSong().copy(sign = "one-time-signature", time = "one-time-time")
        val request = sampleSourceRequest(song)
        val viewModelStore = ViewModelStore()
        val viewModel = DownloadViewModel(
            workflow = FakeWorkflow(),
            taskStore = store,
            downloadScheduler = scheduler,
        ).also { viewModelStore.put("download", it) }

        viewModel.startFromSource(request)
        runCurrent()

        assertEquals(1, scheduler.submissions.size)
        val submission = scheduler.submissions.single()
        assertEquals(MusicSourceConfig.BACKEND_GD_STUDIO, submission.source?.providerId)
        assertEquals("netease", submission.source?.platformId)
        assertEquals(song.id, submission.source?.songId)
        assertEquals(song.title, submission.source?.searchTitle)
        val serialized = DownloadTaskJson.encode(submission)
        assertFalse(serialized.contains("selected-cookie"))
        assertFalse(serialized.contains("one-time-signature"))
        assertFalse(serialized.contains("one-time-time"))
        assertFalse(serialized.contains("https://"))
        assertEquals(DownloadTaskStage.QUEUED, store.records.values.first().stage)
        assertTrue(viewModel.state.value.isResolvingUrl || viewModel.state.value.isDownloading)
        viewModel.cancel()
        runCurrent()
        viewModelStore.clear()
        } finally { Dispatchers.resetMain() }
    }

    @Test
    fun restoredActiveTaskEmitsOneCompletionWhenItFinishesThisSession() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        try {
            val store = RecordingTaskStore()
            val submission = testSubmission(taskId = "restored-task", batchId = null)
            val now = 10L
            store.create(DownloadTaskRecord(submission, createdAtEpochMillis = now, updatedAtEpochMillis = now))
            val viewModelStore = ViewModelStore()
            val viewModel = DownloadViewModel(
                workflow = FakeWorkflow(),
                taskStore = store,
                downloadScheduler = RecordingDownloadScheduler(),
            ).also { viewModelStore.put("download", it) }
            val received = mutableListOf<DownloadEvent>()
            val collector = launch(UnconfinedTestDispatcher(testScheduler)) {
                viewModel.events.collect { received += it }
            }
            runCurrent()
            listOf(
                DownloadTaskStage.RESOLVING,
                DownloadTaskStage.DOWNLOADING,
                DownloadTaskStage.TAGGING,
                DownloadTaskStage.PUBLISHING,
                DownloadTaskStage.COMPLETED,
            ).forEach { next ->
                val current = store.records.getValue(submission.taskId).stage
                store.transitionStage(submission.taskId, current, next, now + next.ordinal)
                runCurrent()
            }
            assertEquals(
                1,
                received.filterIsInstance<DownloadEvent.TaskFinished>()
                    .count { it.stage == DownloadTaskStage.COMPLETED },
            )
            collector.cancel()
            viewModelStore.clear()
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun completedHistoricalTaskDoesNotReplayCompletionEventWhenViewModelStarts() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        try {
            val store = RecordingTaskStore()
            val submission = testSubmission(taskId = "old-completed-task", batchId = null)
            store.create(
                DownloadTaskRecord(
                    submission = submission,
                    stage = DownloadTaskStage.COMPLETED,
                    progressPercent = 100,
                    createdAtEpochMillis = 10L,
                    updatedAtEpochMillis = 20L,
                ),
            )
            val viewModelStore = ViewModelStore()
            val viewModel = DownloadViewModel(
                workflow = FakeWorkflow(),
                taskStore = store,
                downloadScheduler = RecordingDownloadScheduler(),
            ).also { viewModelStore.put("download", it) }
            val received = mutableListOf<DownloadEvent>()
            val collector = launch(UnconfinedTestDispatcher(testScheduler)) {
                viewModel.events.collect { received += it }
            }
            runCurrent()
            assertFalse(received.any {
                it is DownloadEvent.TaskFinished && it.stage == DownloadTaskStage.COMPLETED
            })
            collector.cancel()
            viewModelStore.clear()
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun newlyQueuedTaskEmitsOneCompletionEventWithItsDestination() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        try {
            val store = RecordingTaskStore()
            val scheduler = RecordingDownloadScheduler()
            val viewModelStore = ViewModelStore()
            val viewModel = DownloadViewModel(
                workflow = FakeWorkflow(),
                taskStore = store,
                downloadScheduler = scheduler,
            ).also { viewModelStore.put("download", it) }
            val received = mutableListOf<DownloadEvent>()
            val collector = launch(UnconfinedTestDispatcher(testScheduler)) {
                viewModel.events.collect { received += it }
            }
            viewModel.startFromSource(sampleSourceRequest(sampleSong()))
            runCurrent()
            val taskId = scheduler.submissions.single().taskId
            val createdAt = store.records.getValue(taskId).createdAtEpochMillis
            listOf(
                DownloadTaskStage.RESOLVING,
                DownloadTaskStage.DOWNLOADING,
                DownloadTaskStage.TAGGING,
                DownloadTaskStage.PUBLISHING,
                DownloadTaskStage.COMPLETED,
            ).forEach { next ->
                val current = store.records.getValue(taskId).stage
                store.transitionStage(taskId, current, next, createdAt + next.ordinal + 1L)
                runCurrent()
            }
            val completion = received.filterIsInstance<DownloadEvent.TaskFinished>()
                .single { it.stage == DownloadTaskStage.COMPLETED }
            assertEquals(taskId, completion.taskId)
            assertEquals("音乐目录", completion.savedLocation)
            collector.cancel()
            viewModelStore.clear()
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun batchQueuesOnlyResolvableItemsAndRetainsSkippedAndFailedResults() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        try {
        val store = RecordingTaskStore()
        val scheduler = RecordingDownloadScheduler()
        val viewModelStore = ViewModelStore()
        val viewModel = DownloadViewModel(
            workflow = FakeWorkflow(),
            taskStore = store,
            downloadScheduler = scheduler,
        ).also { viewModelStore.put("download", it) }
        val valid = sampleSourceRequest(sampleSong())
        viewModel.startBatch(
            listOf(
                DownloadBatchWorkItem("可下载歌曲", request = valid),
                DownloadBatchWorkItem("跳过歌曲", skippedReason = "未能唯一匹配。"),
                DownloadBatchWorkItem("失败歌曲", failedReason = "搜索失败。"),
            ),
        )
        runCurrent()

        assertEquals(1, scheduler.submissions.size)
        assertEquals(
            listOf(DownloadBatchStatus.QUEUED, DownloadBatchStatus.SKIPPED, DownloadBatchStatus.FAILED),
            viewModel.batchState.value.results.map { it.status },
        )
        assertEquals(3, viewModel.batchState.value.total)
        viewModel.cancel()
        runCurrent()
        viewModelStore.clear()
        } finally { Dispatchers.resetMain() }
    }

    private fun testSubmission(taskId: String, batchId: String?) = DownloadTaskSubmission(
        taskId = taskId,
        batchId = batchId,
        source = DownloadTaskSourceReference("gdstudio", "netease", "song-$taskId"),
        track = DownloadTaskTrackMetadata("测试歌曲", "测试歌手", "测试专辑"),
        selectedQuality = "FLAC", namingFormat = "song_artist", subfolderName = null,
        writeAudioTags = false, downloadLyrics = false, saveWordByWordLyrics = false,
        saveTranslatedLyrics = false, saveRomanizationLyrics = false,
        destination = DownloadTaskDestination.mediaStore(),
    )

    private fun sampleSong() = FlacSiteSong(
        id = "candidate-123",
        platform = "gd:netease",
        title = "测试歌曲",
        artist = "测试歌手",
        album = "测试专辑",
        sign = "",
        time = "",
        coverUrl = "",
    )

    private fun sampleSourceRequest(song: FlacSiteSong) = DownloadSourceRequest(
        song = song,
        cookie = "selected-cookie",
        userAgent = "private-user-agent",
        track = null,
        namingFormat = "song_artist",
        selectedQuality = "FLAC",
        writeAudioTags = true,
        downloadLyrics = true,
        saveWordByWordLyrics = true,
        saveTranslatedLyrics = false,
        saveRomanizationLyrics = false,
        folderRule = "none",
        playlist = null,
        destinationTreeUri = null,
    )

    private class FakeWorkflow : DownloadWorkflow {
        override suspend fun execute(
            request: DownloadWorkflowRequest,
            onProgress: (String) -> Unit,
            onMetadataError: (Exception) -> Unit,
        ): DownloadWorkflowResult = error("Durable source requests must not execute in the ViewModel.")
    }

    private class RecordingDownloadScheduler : DownloadScheduler {
        val submissions = mutableListOf<DownloadTaskSubmission>()
        override suspend fun enqueue(submission: DownloadTaskSubmission): String {
            submissions += submission
            return submission.taskId
        }
        override suspend fun cancel(taskId: String) = Unit
        override suspend fun cancelBatch(batchId: String): Int = 1
    }

    private class RecordingTaskStore : DownloadTaskStore {
        val records = linkedMapOf<String, DownloadTaskRecord>()
        private val taskFlows = linkedMapOf<String, MutableStateFlow<DownloadTaskRecord?>>()

        override suspend fun create(record: DownloadTaskRecord): Boolean {
            if (records.containsKey(record.submission.taskId)) return false
            records[record.submission.taskId] = record
            taskFlows[record.submission.taskId] = MutableStateFlow(record)
            return true
        }

        override suspend fun get(taskId: String): DownloadTaskRecord? = records[taskId]
        override fun observeTask(taskId: String): Flow<DownloadTaskRecord?> = taskFlows[taskId] ?: MutableStateFlow(null)
        override fun observeTasks(batchId: String?): Flow<List<DownloadTaskRecord>> = flow {
            while (true) {
                emit(records.values.filter { batchId == null || it.submission.batchId == batchId })
                delay(500)
            }
        }

        override suspend fun transitionStage(
            taskId: String,
            expectedStage: DownloadTaskStage,
            nextStage: DownloadTaskStage,
            updatedAtEpochMillis: Long,
        ): Boolean {
            val record = records[taskId] ?: return false
            if (record.stage != expectedStage || !expectedStage.canTransitionTo(nextStage)) return false
            val updated = record.copy(
                stage = nextStage,
                progressPercent = if (nextStage == DownloadTaskStage.COMPLETED) 100 else record.progressPercent,
                updatedAtEpochMillis = updatedAtEpochMillis,
            )
            records[taskId] = updated
            taskFlows[taskId]?.value = updated
            return true
        }

        override suspend fun updateProgress(
            taskId: String,
            expectedStage: DownloadTaskStage,
            progressPercent: Int,
            updatedAtEpochMillis: Long,
        ): Boolean = false

        override suspend fun savePrivateTemporaryPaths(
            taskId: String,
            incomingAudioPath: String?,
            preparedAudioPath: String?,
            updatedAtEpochMillis: Long,
        ): Boolean = false

        override suspend fun savePublicationReceipt(
            taskId: String,
            receipt: DownloadTaskPublicationReceipt?,
            updatedAtEpochMillis: Long,
        ): Boolean = false

        override suspend fun recordRetry(
            taskId: String,
            category: DownloadTaskErrorCategory,
            updatedAtEpochMillis: Long,
        ): Int? = null

        override suspend fun markFailed(
            taskId: String,
            category: DownloadTaskErrorCategory,
            updatedAtEpochMillis: Long,
        ): Boolean {
            val record = records[taskId] ?: return false
            val updated = record.copy(
                stage = DownloadTaskStage.FAILED,
                errorCategory = category,
                updatedAtEpochMillis = updatedAtEpochMillis,
            )
            records[taskId] = updated
            taskFlows[taskId]?.value = updated
            return true
        }

        override suspend fun markCancelled(taskId: String, updatedAtEpochMillis: Long): Boolean {
            val record = records[taskId] ?: return false
            val updated = record.copy(
                stage = DownloadTaskStage.CANCELLED,
                errorCategory = DownloadTaskErrorCategory.USER_CANCELLED,
                updatedAtEpochMillis = updatedAtEpochMillis,
            )
            records[taskId] = updated
            taskFlows[taskId]?.value = updated
            return true
        }

        override suspend fun pruneTerminalTasks(olderThanEpochMillis: Long): Int = 0
    }
}
