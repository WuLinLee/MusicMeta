package com.wulinlee.musicmeta

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class MusicSearchViewModelTest {
    @Test
    fun searchForwardsSelectedProviderArgumentsAndCapsVisibleResultsAtTwenty() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        try {
            var received: MusicSearchRequest? = null
            var receivedAllowSecondaryKeyword: Boolean? = null
            // The matcher must see the complete GD Studio first page (20 rows), not only eight.
            val candidates = (1..24).map { index -> song(index.toString()) }
            val viewModel = MusicSearchViewModel(
                MusicSearchRepository(object : MusicSearchDataSource {
                    override suspend fun search(
                        keyword: String,
                        platform: String,
                        cookie: String?,
                        userAgent: String,
                        backend: String,
                        fallbackKeyword: String?,
                        forceRefresh: Boolean,
                        allowSecondaryKeyword: Boolean,
                    ): List<FlacSiteSong> {
                        received = MusicSearchRequest(
                            keyword, platform, backend, cookie, userAgent, fallbackKeyword, forceRefresh,
                            allowSecondaryKeyword,
                        )
                        receivedAllowSecondaryKeyword = allowSecondaryKeyword
                        return candidates
                    }
                }),
            )

            val result = viewModel.search(
                MusicSearchRequest(
                    keyword = "测试歌手 测试歌曲",
                    platform = "netease",
                    backend = MusicSourceConfig.BACKEND_GD_STUDIO,
                    cookie = "verification=example",
                    userAgent = "MusicMeta-Test-Agent",
                    fallbackKeyword = "测试歌曲",
                    forceRefresh = true,
                ),
            ).await()

            assertEquals(candidates.take(20), result)
            assertEquals(candidates.take(20), viewModel.state.value.results)
            assertEquals(
                MusicSearchRequest(
                    "测试歌手 测试歌曲", "netease", MusicSourceConfig.BACKEND_GD_STUDIO,
                    "verification=example", "MusicMeta-Test-Agent", "测试歌曲", true, true,
                ),
                received,
            )
            assertEquals(true, receivedAllowSecondaryKeyword)
            assertFalse(viewModel.state.value.isSearching)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun newerSearchCancelsOlderRequestAndPreventsStaleResultsFromReplacingIt() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        try {
            var oldRequestCancelled = false
            val viewModel = MusicSearchViewModel(
                MusicSearchRepository(object : MusicSearchDataSource {
                    override suspend fun search(
                        keyword: String,
                        platform: String,
                        cookie: String?,
                        userAgent: String,
                        backend: String,
                        fallbackKeyword: String?,
                        forceRefresh: Boolean,
                        allowSecondaryKeyword: Boolean,
                    ): List<FlacSiteSong> {
                        if (keyword == "old") {
                            try {
                                awaitCancellation()
                            } finally {
                                oldRequestCancelled = true
                            }
                        }
                        return listOf(song(keyword))
                    }
                }),
            )

            val oldRequest = viewModel.search(request("old"))
            val newResults = viewModel.search(request("new")).await()
            runCatching { oldRequest.await() }

            assertTrue(oldRequestCancelled)
            assertEquals(listOf("new"), newResults.map { it.title })
            assertEquals(listOf("new"), viewModel.state.value.results.map { it.title })
            assertFalse(viewModel.state.value.isSearching)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun automaticAdvanceSearchForwardsDisabledSecondaryKeywordAndDoesNotRetryProviderFailure() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        try {
            var calls = 0
            var receivedSecondarySearchFlag: Boolean? = null
            val failure = IOException("GD Studio 公开接口失败：直连= HTTP 503；Otter代理= HTTP 503；操作=search；平台=netease")
            val viewModel = MusicSearchViewModel(
                MusicSearchRepository(object : MusicSearchDataSource {
                    override suspend fun search(
                        keyword: String,
                        platform: String,
                        cookie: String?,
                        userAgent: String,
                        backend: String,
                        fallbackKeyword: String?,
                        forceRefresh: Boolean,
                        allowSecondaryKeyword: Boolean,
                    ): List<FlacSiteSong> {
                        calls++
                        receivedSecondarySearchFlag = allowSecondaryKeyword
                        throw failure
                    }
                }),
            )
            val thrown = runCatching {
                viewModel.search(request("automatic next").copy(allowSecondaryKeyword = false)).await()
            }.exceptionOrNull()
            assertTrue(thrown is IOException)
            assertEquals(1, calls)
            assertEquals(false, receivedSecondarySearchFlag)
            assertFalse(viewModel.state.value.isSearching)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun clearResultsCancelsActiveSearchAndClearsLoadingState() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        try {
            var requestCancelled = false
            val viewModel = MusicSearchViewModel(
                MusicSearchRepository(object : MusicSearchDataSource {
                    override suspend fun search(
                        keyword: String,
                        platform: String,
                        cookie: String?,
                        userAgent: String,
                        backend: String,
                        fallbackKeyword: String?,
                        forceRefresh: Boolean,
                        allowSecondaryKeyword: Boolean,
                    ): List<FlacSiteSong> {
                        try {
                            awaitCancellation()
                        } finally {
                            requestCancelled = true
                        }
                    }
                }),
            )

            val request = viewModel.search(request("waiting"))
            viewModel.clearResults()
            runCatching { request.await() }

            assertTrue(requestCancelled)
            assertTrue(viewModel.state.value.results.isEmpty())
            assertFalse(viewModel.state.value.isSearching)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun providerFailurePropagatesAndResetsLoadingState() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        try {
            val failure = IOException("provider unavailable")
            val viewModel = MusicSearchViewModel(
                MusicSearchRepository(object : MusicSearchDataSource {
                    override suspend fun search(
                        keyword: String,
                        platform: String,
                        cookie: String?,
                        userAgent: String,
                        backend: String,
                        fallbackKeyword: String?,
                        forceRefresh: Boolean,
                        allowSecondaryKeyword: Boolean,
                    ): List<FlacSiteSong> = throw failure
                }),
            )

            val thrown = runCatching { viewModel.search(request("error")).await() }.exceptionOrNull()

            assertTrue(thrown is IOException)
            assertEquals(failure.message, thrown?.message)
            assertEquals(failure.message, viewModel.state.value.errorMessage)
            assertFalse(viewModel.state.value.isSearching)
            viewModel.clearResults()
            assertNull(viewModel.state.value.errorMessage)
        } finally {
            Dispatchers.resetMain()
        }
    }

    private fun request(keyword: String) = MusicSearchRequest(
        keyword = keyword,
        platform = "netease",
        backend = MusicSourceConfig.BACKEND_FLAC_SITE,
        cookie = null,
        userAgent = "MusicMeta-Test-Agent",
    )

    private fun song(id: String) = FlacSiteSong(
        id = id,
        platform = "wyy",
        title = id,
        artist = "测试歌手",
        album = "测试专辑",
        sign = "",
        time = "",
        coverUrl = "",
    )
}
