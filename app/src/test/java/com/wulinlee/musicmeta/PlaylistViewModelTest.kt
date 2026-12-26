package com.wulinlee.musicmeta

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PlaylistViewModelTest {
    @Test
    fun restoreCachedDataOnlyInitializesTheViewModelOnce() {
        val first = samplePlaylist()
        val second = samplePlaylist().copy(name = "后续旧快照")
        val viewModel = PlaylistViewModel(
            PlaylistRepository(FakePlaylistDataSource { _, _, _, _ -> first }),
            FakePlaylistCacheDataSource(),
        )

        viewModel.restoreCachedData(first, null, emptyMap())
        viewModel.restoreCachedData(second, null, emptyMap())

        assertSame(first, viewModel.state.value.publicPlaylist)
    }

    @Test
    fun syncPersistsSelectedPlaylistBeforePublishingItToState() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        try {
            val playlist = samplePlaylist()
            val cache = FakePlaylistCacheDataSource()
            val viewModel = PlaylistViewModel(
                PlaylistRepository(FakePlaylistDataSource { _, _, _, _ -> playlist }),
                cache,
            )
            val event = async(start = CoroutineStart.UNDISPATCHED) { viewModel.events.first() }

            viewModel.syncPlaylist(mode = "liked", input = "12345")

            assertEquals(PlaylistEvent.SyncCompleted("liked", playlist), event.await())
            advanceUntilIdle()
            assertSame(playlist, viewModel.state.value.likedPlaylist)
            assertTrue(cache.savedPlaylists.contains("liked" to playlist))
            assertFalse(viewModel.state.value.isSyncing)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun loadBatchStoresTracksUnderTheExistingHundredTrackCacheKey() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        try {
            val playlist = samplePlaylist(totalCount = 250)
            val secondBatchTracks = listOf(sampleTrack(200L, "缓存歌曲"))
            val viewModel = PlaylistViewModel(
                PlaylistRepository(FakePlaylistDataSource { _, _, offset, _ ->
                    if (offset == 100) playlist.copy(tracks = secondBatchTracks) else playlist
                }),
                FakePlaylistCacheDataSource(),
            )
            viewModel.restoreCachedData(
                publicPlaylist = playlist,
                likedPlaylist = null,
                pageCache = emptyMap(),
            )

            val loaded = viewModel.loadBatch(
                mode = "playlist",
                playlistId = playlist.id,
                offset = 100,
                limit = 100,
            ).await()
            advanceUntilIdle()

            assertEquals(secondBatchTracks, loaded.tracks)
            assertEquals(
                secondBatchTracks,
                viewModel.state.value.pageCache["playlist:" + playlist.id + ":100:2"],
            )
            assertFalse(viewModel.state.value.isLoadingPage)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun filteringDebouncesAndLoadsOnlyMissingBatches() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        try {
            val playlist = samplePlaylist(totalCount = 250)
            val requestedOffsets = mutableListOf<Int>()
            val initialFirstBatch = (0 until 100).map { sampleTrack(it.toLong() + 1L, "曲目$it") }
            val dataSource = FakePlaylistDataSource { _, _, offset, _ ->
                requestedOffsets += offset
                val tracks = (offset until minOf(offset + 100, 250)).map { index ->
                    sampleTrack(index.toLong() + 1L, if (index == 219) "目标歌曲" else "曲目$index")
                }
                playlist.copy(tracks = tracks)
            }
            val viewModel = PlaylistViewModel(
                PlaylistRepository(dataSource),
                FakePlaylistCacheDataSource(),
            )
            viewModel.restoreCachedData(
                publicPlaylist = playlist.copy(tracks = initialFirstBatch),
                likedPlaylist = null,
                pageCache = mapOf(("playlist:" + playlist.id + ":100:1") to initialFirstBatch),
            )
            val event = async(start = CoroutineStart.UNDISPATCHED) {
                viewModel.events.first { it is PlaylistEvent.FilterCompleted }
            }

            viewModel.filterWholePlaylist("playlist", playlist, "目标歌曲")
            advanceUntilIdle()

            val completed = event.await() as PlaylistEvent.FilterCompleted
            assertEquals(1, completed.matchCount)
            assertEquals(listOf(100, 200), requestedOffsets)
            assertFalse(viewModel.state.value.isFilteringTracks)
            assertTrue(viewModel.state.value.pageCache.containsKey("playlist:" + playlist.id + ":100:3"))
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun changingFilterCancelsThePreviousProviderRequest() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        try {
            var firstRequestCancelled = false
            var shouldBlockNextBatch = true
            val playlist = samplePlaylist(totalCount = 250)
            val dataSource = object : PlaylistDataSource {
                override suspend fun load(
                    input: String,
                    likedByUserId: Boolean,
                    offset: Int,
                    limit: Int,
                ): PublicPlaylist {
                    if (offset == 100 && shouldBlockNextBatch) {
                        shouldBlockNextBatch = false
                        try {
                            awaitCancellation()
                        } finally {
                            firstRequestCancelled = true
                        }
                    }
                    return playlist.copy(tracks = listOf(sampleTrack(999L, "新查询歌曲")))
                }
            }
            val viewModel = PlaylistViewModel(
                PlaylistRepository(dataSource, requestTimeoutMillis = 10_000L),
                FakePlaylistCacheDataSource(),
            )
            viewModel.restoreCachedData(playlist, null, emptyMap())

            viewModel.filterWholePlaylist("playlist", playlist, "旧查询")
            advanceUntilIdle()
            viewModel.filterWholePlaylist("playlist", playlist, "新查询")
            advanceUntilIdle()

            assertTrue(firstRequestCancelled)
            assertFalse(viewModel.state.value.isFilteringTracks)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun sortingLoadFetchesOnlyMissingBatchesAndReportsProgress() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        try {
            val playlist = samplePlaylist(totalCount = 250)
            val firstBatch = (1..100).map { sampleTrack(it.toLong(), "曲目$it") }
            val offsets = mutableListOf<Int>()
            val dataSource = FakePlaylistDataSource { _, _, offset, _ ->
                offsets += offset
                val end = minOf(offset + 100, 250)
                playlist.copy(
                    tracks = (offset until end).map { index ->
                        sampleTrack(index.toLong() + 1L, "曲目$index")
                    },
                )
            }
            val viewModel = PlaylistViewModel(
                PlaylistRepository(dataSource),
                FakePlaylistCacheDataSource(),
            )
            val loadedPlaylist = playlist.copy(tracks = firstBatch)
            viewModel.restoreCachedData(loadedPlaylist, null, emptyMap())
            val events = mutableListOf<PlaylistEvent>()
            val collector = async(start = CoroutineStart.UNDISPATCHED) {
                viewModel.events.collect { events += it }
            }

            viewModel.loadWholePlaylistForSort("playlist", loadedPlaylist)
            advanceUntilIdle()
            collector.cancel()

            assertEquals(listOf(100, 200), offsets)
            assertTrue(events.any { it is PlaylistEvent.SortLoadProgress })
            assertTrue(events.any { it is PlaylistEvent.SortLoadCompleted })
            assertTrue(viewModel.state.value.pageCache.containsKey("playlist:123:100:3"))
            assertNull(viewModel.state.value.wholePlaylistLoad)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun sortingLoadDoesNotReportSuccessWhenAPageIsIncomplete() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        try {
            val playlist = samplePlaylist(totalCount = 250)
            val firstBatch = (1..100).map { sampleTrack(it.toLong(), "曲目$it") }
            val dataSource = FakePlaylistDataSource { _, _, offset, _ ->
                val end = if (offset == 100) 140 else minOf(offset + 100, 250)
                playlist.copy(
                    tracks = (offset until end).map { index ->
                        sampleTrack(index.toLong() + 1L, "曲目$index")
                    },
                )
            }
            val viewModel = PlaylistViewModel(
                PlaylistRepository(dataSource),
                FakePlaylistCacheDataSource(),
            )
            val loadedPlaylist = playlist.copy(tracks = firstBatch)
            viewModel.restoreCachedData(loadedPlaylist, null, emptyMap())
            val events = mutableListOf<PlaylistEvent>()
            val collector = async(start = CoroutineStart.UNDISPATCHED) {
                viewModel.events.collect { events += it }
            }

            viewModel.loadWholePlaylistForSort("playlist", loadedPlaylist)
            advanceUntilIdle()
            collector.cancel()

            assertTrue(events.any { it is PlaylistEvent.SortLoadFailed })
            assertFalse(events.any { it is PlaylistEvent.SortLoadCompleted })
            assertFalse(viewModel.state.value.pageCache.containsKey("playlist:123:100:2"))
            assertNull(viewModel.state.value.wholePlaylistLoad)
        } finally {
            Dispatchers.resetMain()
        }
    }

    private fun samplePlaylist(totalCount: Int = 1): PublicPlaylist = PublicPlaylist(
        id = 123L,
        name = "测试歌单",
        creator = "测试用户",
        coverUrl = "",
        tracks = listOf(sampleTrack(1L, "测试歌曲")),
        totalTrackCount = totalCount,
        nextOffset = minOf(totalCount, 100),
    )

    private fun sampleTrack(id: Long, title: String): MusicTrack = MusicTrack(
        id = id,
        title = title,
        artists = "测试歌手",
        album = "测试专辑",
        coverUrl = "",
    )

    private class FakePlaylistDataSource(
        private val response: suspend (String, Boolean, Int, Int) -> PublicPlaylist,
    ) : PlaylistDataSource {
        override suspend fun load(
            input: String,
            likedByUserId: Boolean,
            offset: Int,
            limit: Int,
        ): PublicPlaylist = response(input, likedByUserId, offset, limit)
    }

    private class FakePlaylistCacheDataSource : PlaylistCacheDataSource {
        val savedPlaylists = mutableListOf<Pair<String, PublicPlaylist>>()

        override suspend fun savePlaylist(mode: String, playlist: PublicPlaylist) {
            savedPlaylists += mode to playlist
        }

        override suspend fun savePageCache(cache: Map<String, List<MusicTrack>>) = Unit
    }
}
