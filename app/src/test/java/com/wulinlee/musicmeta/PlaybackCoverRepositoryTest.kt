package com.wulinlee.musicmeta

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class PlaybackCoverRepositoryTest {
    @Test
    fun selectedSourceCoverWinsAndSkipsMetadataFallback() = runBlocking {
        val song = sampleSong()
        val calls = mutableListOf<String>()
        val selected = FakeSelectedSourceCoverDataSource(
            calls = calls,
            result = "https://source.example/cover.jpg",
        )
        val metadata = FakeMetadataCoverDataSource(
            calls = calls,
            result = "https://metadata.example/cover.jpg",
        )
        val repository = PlaybackCoverRepository(selected, metadata)

        val result = repository.resolveCoverUrl(song)

        assertEquals("https://source.example/cover.jpg", result)
        assertEquals(listOf("selected-source"), calls)
        assertSame(song, selected.receivedSong)
    }

    @Test
    fun blankSelectedSourceCoverFallsBackToMetadataProvider() = runBlocking {
        val song = sampleSong()
        val calls = mutableListOf<String>()
        val selected = FakeSelectedSourceCoverDataSource(calls = calls, result = "")
        val metadata = FakeMetadataCoverDataSource(
            calls = calls,
            result = "https://metadata.example/cover.jpg",
        )
        val repository = PlaybackCoverRepository(selected, metadata)

        val result = repository.resolveCoverUrl(song)

        assertEquals("https://metadata.example/cover.jpg", result)
        assertEquals(listOf("selected-source", "metadata"), calls)
        assertSame(song, metadata.receivedSong)
    }

    @Test
    fun selectedSourceFailureFallsBackToMetadataProvider() = runBlocking {
        val calls = mutableListOf<String>()
        val selected = FakeSelectedSourceCoverDataSource(
            calls = calls,
            failure = IllegalStateException("selected cover unavailable"),
        )
        val metadata = FakeMetadataCoverDataSource(
            calls = calls,
            result = "https://metadata.example/cover.jpg",
        )
        val repository = PlaybackCoverRepository(selected, metadata)

        val result = repository.resolveCoverUrl(sampleSong())

        assertEquals("https://metadata.example/cover.jpg", result)
        assertEquals(listOf("selected-source", "metadata"), calls)
    }

    @Test
    fun bothCoverSourcesFailOrReturnBlankProducesBlankResult() = runBlocking {
        val calls = mutableListOf<String>()
        val selected = FakeSelectedSourceCoverDataSource(calls = calls, result = "")
        val metadata = FakeMetadataCoverDataSource(
            calls = calls,
            failure = IllegalStateException("metadata cover unavailable"),
        )
        val repository = PlaybackCoverRepository(selected, metadata)

        val result = repository.resolveCoverUrl(sampleSong())

        assertEquals("", result)
        assertEquals(listOf("selected-source", "metadata"), calls)
    }

    private class FakeSelectedSourceCoverDataSource(
        private val calls: MutableList<String>,
        private val result: String = "",
        private val failure: Exception? = null,
    ) : SelectedSourceCoverDataSource {
        var receivedSong: FlacSiteSong? = null

        override suspend fun resolveCoverUrl(song: FlacSiteSong): String {
            calls += "selected-source"
            receivedSong = song
            failure?.let { throw it }
            return result
        }
    }

    private class FakeMetadataCoverDataSource(
        private val calls: MutableList<String>,
        private val result: String = "",
        private val failure: Exception? = null,
    ) : MetadataCoverDataSource {
        var receivedSong: FlacSiteSong? = null

        override suspend fun resolveSourceCoverUrl(song: FlacSiteSong): String {
            calls += "metadata"
            receivedSong = song
            failure?.let { throw it }
            return result
        }
    }

    private fun sampleSong() = FlacSiteSong(
        id = "source-123",
        platform = "gd:netease",
        title = "测试歌曲",
        artist = "测试歌手",
        album = "测试专辑",
        sign = "signature",
        time = "1700000000",
        coverUrl = "",
    )
}
