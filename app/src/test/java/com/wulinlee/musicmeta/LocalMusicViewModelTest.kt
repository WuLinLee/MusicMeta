package com.wulinlee.musicmeta

import android.net.Uri
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LocalMusicViewModelTest {
    @Test
    fun successfulScanPublishesTrackCountAndClearsLoadingState() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        try {
            val repository = LocalMusicRepository(FakeLocalMusicDataSource())
            val viewModel = LocalMusicViewModel(repository)
            val event = async(start = CoroutineStart.UNDISPATCHED) { viewModel.events.first() }

            viewModel.scan(selectedTree = null)

            assertEquals(LocalMusicEvent.ScanCompleted(trackCount = 0), event.await())
            assertFalse(viewModel.state.value.isScanning)
            assertTrue(viewModel.state.value.tracks.isEmpty())
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun scanFailureIsReportedAndDoesNotLeaveLoadingStateActive() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        try {
            val failure = IllegalStateException("scan failed")
            val repository = LocalMusicRepository(FakeLocalMusicDataSource(scanFailure = failure))
            val viewModel = LocalMusicViewModel(repository)
            val event = async(start = CoroutineStart.UNDISPATCHED) { viewModel.events.first() }

            viewModel.scan(selectedTree = null)

            val result = event.await()
            assertTrue(result is LocalMusicEvent.ScanFailed)
            assertEquals(failure, (result as LocalMusicEvent.ScanFailed).error)
            assertFalse(viewModel.state.value.isScanning)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun restoreCachedTracksReplacesTheViewModelSnapshot() {
        val viewModel = LocalMusicViewModel(LocalMusicRepository(FakeLocalMusicDataSource()))

        viewModel.restoreCachedTracks(emptyList())

        assertTrue(viewModel.state.value.tracks.isEmpty())
        assertFalse(viewModel.state.value.isScanning)
    }

    private class FakeLocalMusicDataSource(
        private val scanFailure: Exception? = null,
    ) : LocalMusicDataSource {
        override suspend fun scan(selectedTree: Uri?): List<LocalAudioTrack> {
            scanFailure?.let { throw it }
            return emptyList()
        }

        override suspend fun save(tracks: List<LocalAudioTrack>) = Unit
    }
}
