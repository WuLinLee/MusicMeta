package com.wulinlee.musicmeta

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicSourceProviderContractTest {
    @Test
    fun builtInDescriptorsExposeTheExistingProviderAndPlatformBoundaries() {
        val gdStudio = BuiltInProviderDescriptors.gdStudio
        val hiCn = BuiltInProviderDescriptors.hiCn

        assertEquals(MusicSourceConfig.BACKEND_GD_STUDIO, gdStudio.id)
        assertEquals(
            listOf("netease", "kuwo", "joox", "bilibili"),
            gdStudio.supportedPlatforms.map { it.id },
        )
        assertEquals(MusicSourceConfig.BACKEND_FLAC_SITE, hiCn.id)
        assertEquals(listOf("netease", "kuwo"), hiCn.supportedPlatforms.map { it.id })

        val expectedQualities = setOf(
            ProviderAudioQuality.FLAC,
            ProviderAudioQuality.MP3_320,
            ProviderAudioQuality.MP3_128,
        )
        assertEquals(expectedQualities, gdStudio.supportedQualities)
        assertEquals(expectedQualities, hiCn.supportedQualities)

        val expectedCapabilities = setOf(
            ProviderCapability.SEARCH,
            ProviderCapability.PREVIEW_URL,
            ProviderCapability.DOWNLOAD_URL,
            ProviderCapability.COVER_URL,
            ProviderCapability.LYRICS,
        )
        assertEquals(expectedCapabilities, gdStudio.capabilities)
        assertEquals(expectedCapabilities, hiCn.capabilities)
        assertEquals(ProviderSessionPolicy.NONE, gdStudio.sessionPolicy)
        assertEquals(ProviderSessionPolicy.OPTIONAL_WEBVIEW_COOKIE, hiCn.sessionPolicy)
        assertEquals(ProviderCommercialUseStatus.UNVERIFIED, gdStudio.attribution.commercialUseStatus)
        assertEquals(ProviderCommercialUseStatus.UNVERIFIED, hiCn.attribution.commercialUseStatus)
        assertTrue(gdStudio.attribution.usageNotice.contains("非商业"))
        assertTrue(hiCn.attribution.usageNotice.contains("非商业"))
    }

    @Test
    fun registryRoutesOnlyTheExactProviderAndCanonicalPlatform() {
        val gdStudio = FakeFullProvider(BuiltInProviderDescriptors.gdStudio)
        val hiCn = FakeFullProvider(BuiltInProviderDescriptors.hiCn)
        val registry = ProviderRegistry(listOf(gdStudio, hiCn))

        assertSame(gdStudio, registry.find("gdstudio", "netease"))
        assertSame(gdStudio, registry.find("GDSTUDIO", "joox"))
        assertSame(hiCn, registry.find("flac", "kuwo"))

        // JOOX belongs only to GD Studio. No fallback to another provider or platform is allowed.
        assertNull(registry.find("flac", "joox"))
        assertNull(registry.find("gdstudio", "unknown-platform"))
        assertNull(registry.find("unknown-provider", "netease"))

        // The legacy wyy value is normalized by MusicSourceConfig before provider routing.
        // The registry itself never silently rewrites platform ids.
        assertNull(registry.find("flac", "wyy"))
        val unsupported = runCatching { registry.requireProvider("flac", "joox") }.exceptionOrNull()
        assertTrue(unsupported is IllegalArgumentException)
    }

    @Test
    fun registryListsOnlyProvidersThatDeclareTheRequestedCapability() {
        val gdStudio = FakeFullProvider(BuiltInProviderDescriptors.gdStudio)
        val hiCn = FakeFullProvider(BuiltInProviderDescriptors.hiCn)
        val registry = ProviderRegistry(listOf(gdStudio, hiCn))

        assertEquals(
            setOf("gdstudio", "flac"),
            registry.supporting(ProviderCapability.SEARCH).map { it.descriptor.id }.toSet(),
        )
        assertEquals(
            setOf("gdstudio", "flac"),
            registry.supporting(ProviderCapability.DOWNLOAD_URL).map { it.descriptor.id }.toSet(),
        )
    }

    @Test
    fun searchOnlyProviderDoesNotNeedAPlaylistMethodOrAudioUrlCapability() {
        val descriptor = BuiltInProviderDescriptors.hiCn.copy(
            id = "search-only-test",
            displayName = "Search-only test provider",
            supportedQualities = emptySet(),
            capabilities = setOf(ProviderCapability.SEARCH),
        )
        val provider = SearchOnlyProvider(descriptor)
        val registry = ProviderRegistry(listOf(provider))

        assertSame(provider, registry.requireProvider("search-only-test", "netease"))
        assertTrue(registry.supporting(ProviderCapability.SEARCH).contains(provider))
        assertFalse(registry.supporting(ProviderCapability.DOWNLOAD_URL).contains(provider))
        // MusicSourceProvider has no playlist method; playlist resolution stays on PlaylistDataSource.
    }

    @Test
    fun duplicateProviderIdsAreRejectedInsteadOfReplacingAnExistingAdapter() {
        val first = SearchOnlyProvider(
            BuiltInProviderDescriptors.hiCn.copy(
                id = "duplicate",
                capabilities = setOf(ProviderCapability.SEARCH),
                supportedQualities = emptySet(),
            ),
        )
        val second = SearchOnlyProvider(
            BuiltInProviderDescriptors.gdStudio.copy(
                id = "duplicate",
                capabilities = setOf(ProviderCapability.SEARCH),
                supportedQualities = emptySet(),
            ),
        )

        val error = runCatching { ProviderRegistry(listOf(first, second)) }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
        assertTrue(error?.message.orEmpty().contains("Duplicate music provider id"))
    }

    @Test
    fun declaredCapabilitiesMustHaveTheMatchingOptionalInterface() {
        val descriptor = BuiltInProviderDescriptors.hiCn.copy(
            id = "incomplete-provider",
            capabilities = setOf(ProviderCapability.SEARCH, ProviderCapability.LYRICS),
        )
        val error = runCatching {
            ProviderRegistry(listOf(SearchOnlyProvider(descriptor)))
        }.exceptionOrNull()

        assertTrue(error is IllegalArgumentException)
        assertTrue(error?.message.orEmpty().contains("MusicLyricsProvider"))
    }

    @Test
    fun webViewCookieIsOnlyVisibleToProvidersWhoseDescriptorAllowsIt() {
        val session = ProviderSessionContext.optionalWebViewCookie("sl-session=private-value")
        val gdCookie = session.cookieHeaderFor(BuiltInProviderDescriptors.gdStudio)
        val hiCnCookie = session.cookieHeaderFor(BuiltInProviderDescriptors.hiCn)

        assertNull(gdCookie)
        assertEquals("sl-session=private-value", hiCnCookie)
        assertFalse(session.toString().contains("private-value"))
    }

    @Test
    fun requiredSessionPolicyFailsClosedWhenNoCookieWasSupplied() {
        val requiredDescriptor = BuiltInProviderDescriptors.hiCn.copy(
            sessionPolicy = ProviderSessionPolicy.REQUIRED_WEBVIEW_COOKIE,
        )
        val session = ProviderSessionContext.withoutSession()

        val error = runCatching { session.cookieHeaderFor(requiredDescriptor) }.exceptionOrNull()
        assertTrue(error is IllegalStateException)
    }

    @Test
    fun resolvedSignedUrlIsRedactedFromToString() {
        val resolved = ProviderResolvedUrl("https://cdn.example/audio?sign=private-signature")
        assertFalse(resolved.toString().contains("private-signature"))
        assertTrue(resolved.toString().contains("[REDACTED]"))
    }

    @Test
    fun providerRequestStringsDoNotExposeCookieOrUpstreamSongSignature() {
        val song = FlacSiteSong(
            id = "private-track-id",
            platform = "kuwo",
            title = "private title",
            artist = "private artist",
            album = "private album",
            sign = "private-upstream-sign",
            time = "1700000000",
            coverUrl = "",
        )
        val session = ProviderSessionContext.optionalWebViewCookie("private-cookie-value")
        val values = listOf(
            ProviderSearchRequest(
                keyword = "private search keyword",
                platformId = "kuwo",
                userAgent = "private-user-agent",
                session = session,
            ).toString(),
            ProviderUrlRequest(
                song = song,
                purpose = ProviderUrlPurpose.DOWNLOAD,
                quality = ProviderAudioQuality.FLAC,
                userAgent = "private-user-agent",
                session = session,
            ).toString(),
            ProviderCoverRequest(song).toString(),
            ProviderLyricsRequest(
                song = song,
                userAgent = "private-user-agent",
                session = session,
            ).toString(),
        )
        val serialized = values.joinToString("\\n")
        listOf(
            "private-track-id",
            "private title",
            "private artist",
            "private album",
            "private-upstream-sign",
            "private-cookie-value",
            "private search keyword",
            "private-user-agent",
        ).forEach { secret ->
            assertFalse("Request toString leaked $secret", serialized.contains(secret))
        }
    }

    private class SearchOnlyProvider(
        override val descriptor: ProviderDescriptor,
    ) : MusicSearchProvider {
        override suspend fun search(request: ProviderSearchRequest): List<FlacSiteSong> = emptyList()
    }

    private class FakeFullProvider(
        override val descriptor: ProviderDescriptor,
    ) : MusicSourceProvider,
        MusicSearchProvider,
        MusicUrlProvider,
        MusicCoverProvider,
        MusicLyricsProvider {
        override suspend fun search(request: ProviderSearchRequest): List<FlacSiteSong> = emptyList()

        override suspend fun resolveUrl(request: ProviderUrlRequest): ProviderResolvedUrl =
            ProviderResolvedUrl("https://cdn.example/audio")

        override suspend fun resolveCoverUrl(request: ProviderCoverRequest): String? = null

        override suspend fun resolveLyrics(request: ProviderLyricsRequest): PreviewLyrics =
            PreviewLyrics()
    }
}
