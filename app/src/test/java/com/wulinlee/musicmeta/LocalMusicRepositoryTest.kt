package com.wulinlee.musicmeta

import android.net.Uri
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class LocalMusicRepositoryTest {
    @Test
    fun scanAndPersistReturnsAndSavesTheSameSnapshot() = runBlocking {
        val dataSource = FakeLocalMusicDataSource()
        val repository = LocalMusicRepository(dataSource)

        val result = repository.scanAndPersist(selectedTree = null)

        assertSame(dataSource.scannedTracks, result)
        assertEquals(listOf("scan", "save"), dataSource.calls)
        assertNull(dataSource.selectedTree)
        assertSame(dataSource.scannedTracks, dataSource.savedTracks)
    }

    @Test
    fun scanFailureDoesNotOverwriteTheSavedSnapshot() = runBlocking {
        val failure = IllegalStateException("scan failed")
        val dataSource = FakeLocalMusicDataSource(scanFailure = failure)
        val repository = LocalMusicRepository(dataSource)

        var thrown: Throwable? = null
        try {
            repository.scanAndPersist(selectedTree = null)
        } catch (error: Throwable) {
            thrown = error
        }

        assertSame(failure, thrown)
        assertEquals(listOf("scan"), dataSource.calls)
        assertNull(dataSource.savedTracks)
    }

    private class FakeLocalMusicDataSource(
        private val scanFailure: Throwable? = null,
    ) : LocalMusicDataSource {
        val scannedTracks = emptyList<LocalAudioTrack>()
        val calls = mutableListOf<String>()
        var selectedTree: Uri? = null
        var savedTracks: List<LocalAudioTrack>? = null

        override suspend fun scan(selectedTree: Uri?): List<LocalAudioTrack> {
            calls += "scan"
            this.selectedTree = selectedTree
            scanFailure?.let { throw it }
            return scannedTracks
        }

        override suspend fun save(tracks: List<LocalAudioTrack>) {
            calls += "save"
            savedTracks = tracks
        }
    }
}
