package com.wulinlee.musicmeta

/**
 * Capabilities exposed by a single built-in audio source.
 *
 * Playlist loading is intentionally absent: public / liked playlists remain an independent
 * data source and a provider is not required to implement playlist operations.
 */
internal enum class ProviderCapability {
    SEARCH,
    PREVIEW_URL,
    DOWNLOAD_URL,
    COVER_URL,
    LYRICS,
}

/** User-visible quality choices. Each provider maps these choices to its own upstream values. */
internal enum class ProviderAudioQuality(val label: String) {
    FLAC("FLAC"),
    MP3_320("MP3 320 kbps"),
    MP3_128("MP3 128 kbps"),
}

internal data class ProviderPlatformDescriptor(
    val id: String,
    val displayName: String,
) {
    init {
        require(id.isNotBlank()) { "Platform id must not be blank." }
        require(id == id.trim().lowercase()) { "Platform id must be canonical lowercase." }
        require(displayName.isNotBlank()) { "Platform display name must not be blank." }
    }
}

/** A provider may use no session, an optional WebView Cookie, or a required WebView Cookie. */
internal enum class ProviderSessionPolicy {
    NONE,
    OPTIONAL_WEBVIEW_COOKIE,
    REQUIRED_WEBVIEW_COOKIE,
}

internal enum class ProviderCommercialUseStatus {
    /** The repository has not verified the upstream's commercial-use terms. */
    UNVERIFIED,
    NON_COMMERCIAL_ONLY,
    COMMERCIAL_USE_ALLOWED,
}

/**
 * Source attribution and usage notice are metadata only; they do not grant a licence to upstream
 * content or APIs. Unverified commercial terms must remain visibly unverified.
 */
internal data class ProviderAttribution(
    val upstreamName: String,
    val homepageUrl: String,
    val endpointHosts: Set<String>,
    val commercialUseStatus: ProviderCommercialUseStatus,
    val usageNotice: String,
) {
    init {
        require(upstreamName.isNotBlank()) { "Upstream name must not be blank." }
        require(homepageUrl.startsWith("https://")) { "Upstream homepage must use HTTPS." }
        require(endpointHosts.isNotEmpty()) { "At least one upstream endpoint host is required." }
        require(endpointHosts.all { it.isNotBlank() && it == it.trim().lowercase() }) {
            "Endpoint hosts must be canonical lowercase hostnames."
        }
        require(usageNotice.isNotBlank()) { "An upstream usage notice is required." }
    }
}

/** Immutable manifest of one provider's public capabilities. */
internal data class ProviderDescriptor(
    val id: String,
    val displayName: String,
    val supportedPlatforms: List<ProviderPlatformDescriptor>,
    val supportedQualities: Set<ProviderAudioQuality>,
    val capabilities: Set<ProviderCapability>,
    val sessionPolicy: ProviderSessionPolicy,
    val attribution: ProviderAttribution,
) {
    init {
        require(id.isNotBlank() && id == id.trim().lowercase()) {
            "Provider id must be canonical lowercase."
        }
        require(displayName.isNotBlank()) { "Provider display name must not be blank." }
        require(supportedPlatforms.isNotEmpty()) { "A music provider must declare its platforms." }
        require(supportedPlatforms.map { it.id }.distinct().size == supportedPlatforms.size) {
            "Provider platform ids must be unique."
        }
        require(
            capabilities.none { it == ProviderCapability.PREVIEW_URL || it == ProviderCapability.DOWNLOAD_URL } ||
                supportedQualities.isNotEmpty(),
        ) { "A provider that resolves audio URLs must declare its supported qualities." }
    }

    fun supportsPlatform(platformId: String): Boolean {
        val canonical = platformId.trim().lowercase()
        return supportedPlatforms.any { it.id == canonical }
    }

    fun supports(capability: ProviderCapability): Boolean = capability in capabilities
}

/**
 * Optional WebView session material for built-in adapters only.
 *
 * The Cookie is deliberately not a data-class property (and is redacted from toString), so
 * accidental logging of a search / URL request cannot print a user's Cookie. A provider with
 * ProviderSessionPolicy.NONE never receives this Cookie. This object is not available to the
 * future declarative JSON rule engine.
 */
internal class ProviderSessionContext private constructor(
    private val webViewCookieHeader: String?,
) {
    internal fun cookieHeaderFor(descriptor: ProviderDescriptor): String? {
        val cookie = webViewCookieHeader?.takeIf { it.isNotBlank() }
        return when (descriptor.sessionPolicy) {
            ProviderSessionPolicy.NONE -> null
            ProviderSessionPolicy.OPTIONAL_WEBVIEW_COOKIE -> cookie
            ProviderSessionPolicy.REQUIRED_WEBVIEW_COOKIE -> cookie
                ?: throw IllegalStateException("This provider requires a WebView session Cookie.")
        }
    }

    override fun toString(): String = "ProviderSessionContext(webViewCookieHeader=[REDACTED])"

    internal companion object {
        fun withoutSession(): ProviderSessionContext = ProviderSessionContext(null)

        fun optionalWebViewCookie(cookieHeader: String?): ProviderSessionContext =
            ProviderSessionContext(cookieHeader?.takeIf { it.isNotBlank() })
    }
}

internal data class ProviderSearchRequest(
    val keyword: String,
    val platformId: String,
    val userAgent: String,
    val fallbackKeyword: String? = null,
    val forceRefresh: Boolean = false,
    val allowSecondaryKeyword: Boolean = true,
    val session: ProviderSessionContext = ProviderSessionContext.withoutSession(),
) {
    override fun toString(): String =
        "ProviderSearchRequest(platformId=$platformId, keyword=[OMITTED], " +
            "userAgent=[OMITTED], session=$session)"
}

internal enum class ProviderUrlPurpose {
    PREVIEW,
    DOWNLOAD,
}

internal data class ProviderUrlRequest(
    val song: FlacSiteSong,
    val purpose: ProviderUrlPurpose,
    val quality: ProviderAudioQuality,
    val userAgent: String,
    val session: ProviderSessionContext = ProviderSessionContext.withoutSession(),
) {
    override fun toString(): String =
        "ProviderUrlRequest(platform=${song.platform}, purpose=$purpose, quality=$quality, " +
            "song=[OMITTED], userAgent=[OMITTED], session=$session)"
}

/** URL values may be signed / short-lived; never include the raw value in diagnostic toString. */
internal class ProviderResolvedUrl(
    val url: String,
) {
    override fun toString(): String = "ProviderResolvedUrl(url=[REDACTED])"
}

internal data class ProviderCoverRequest(
    val song: FlacSiteSong,
) {
    override fun toString(): String = "ProviderCoverRequest(song=[OMITTED])"
}

internal data class ProviderLyricsRequest(
    val song: FlacSiteSong,
    val userAgent: String,
    val session: ProviderSessionContext = ProviderSessionContext.withoutSession(),
) {
    override fun toString(): String =
        "ProviderLyricsRequest(platform=${song.platform}, song=[OMITTED], " +
            "userAgent=[OMITTED], session=$session)"
}

/** Base contract only carries identity / metadata; optional operation interfaces declare support. */
internal interface MusicSourceProvider {
    val descriptor: ProviderDescriptor
}

internal interface MusicSearchProvider : MusicSourceProvider {
    suspend fun search(request: ProviderSearchRequest): List<FlacSiteSong>
}

/** One URL boundary supports preview and download purposes according to descriptor capabilities. */
internal interface MusicUrlProvider : MusicSourceProvider {
    suspend fun resolveUrl(request: ProviderUrlRequest): ProviderResolvedUrl

    fun invalidateUrl(request: ProviderUrlRequest) = Unit
}

internal interface MusicCoverProvider : MusicSourceProvider {
    suspend fun resolveCoverUrl(request: ProviderCoverRequest): String?
}

internal interface MusicLyricsProvider : MusicSourceProvider {
    suspend fun resolveLyrics(request: ProviderLyricsRequest): PreviewLyrics
}

/**
 * Exact-match registry for built-in providers.
 *
 * It intentionally has no default provider, no platform fallback and no cross-provider routing.
 * Invalid or unsupported ids return null and must be reported to the caller for an explicit
 * user-visible decision.
 */
internal class ProviderRegistry(
    providers: Iterable<MusicSourceProvider>,
) {
    private val providersById: Map<String, MusicSourceProvider>

    init {
        val registered = LinkedHashMap<String, MusicSourceProvider>()
        providers.forEach { provider ->
            val descriptor = provider.descriptor
            require(registered.putIfAbsent(descriptor.id, provider) == null) {
                "Duplicate music provider id: ${descriptor.id}"
            }
            validateCapabilityContract(provider)
        }
        providersById = registered.toMap()
    }

    fun allProviders(): List<MusicSourceProvider> = providersById.values.toList()

    fun descriptors(): List<ProviderDescriptor> = providersById.values.map { it.descriptor }

    fun find(providerId: String): MusicSourceProvider? =
        providersById[providerId.trim().lowercase()]

    fun find(providerId: String, platformId: String): MusicSourceProvider? =
        find(providerId)?.takeIf { it.descriptor.supportsPlatform(platformId) }

    fun requireProvider(providerId: String, platformId: String): MusicSourceProvider =
        find(providerId, platformId) ?: throw IllegalArgumentException(
            "No registered provider supports providerId=$providerId and platformId=$platformId.",
        )

    fun supporting(capability: ProviderCapability): List<MusicSourceProvider> =
        providersById.values.filter { it.descriptor.supports(capability) }

    private fun validateCapabilityContract(provider: MusicSourceProvider) {
        val declared = provider.descriptor.capabilities
        require(ProviderCapability.SEARCH !in declared || provider is MusicSearchProvider) {
            "${provider.descriptor.id} declares SEARCH but does not implement MusicSearchProvider."
        }
        require(
            ProviderCapability.PREVIEW_URL !in declared &&
                ProviderCapability.DOWNLOAD_URL !in declared || provider is MusicUrlProvider,
        ) {
            "${provider.descriptor.id} declares URL resolution but does not implement MusicUrlProvider."
        }
        require(ProviderCapability.COVER_URL !in declared || provider is MusicCoverProvider) {
            "${provider.descriptor.id} declares COVER_URL but does not implement MusicCoverProvider."
        }
        require(ProviderCapability.LYRICS !in declared || provider is MusicLyricsProvider) {
            "${provider.descriptor.id} declares LYRICS but does not implement MusicLyricsProvider."
        }
    }
}

/** Metadata catalog only; adapters are registered in a later Phase 3 step. */
internal object BuiltInProviderDescriptors {
    private const val UNVERIFIED_COMMERCIAL_NOTICE =
        "上游商业授权范围尚未在本仓库核实；在获得明确授权前应按非商业用途处理，并遵守上游服务条款。MusicMeta 不授予上游内容或 API 的使用许可。"

    val gdStudio = ProviderDescriptor(
        id = MusicSourceConfig.BACKEND_GD_STUDIO,
        displayName = "GD Studio",
        supportedPlatforms = MusicSourceConfig.gdStudioPlatforms.map {
            ProviderPlatformDescriptor(it.id, it.label)
        },
        supportedQualities = setOf(
            ProviderAudioQuality.FLAC,
            ProviderAudioQuality.MP3_320,
            ProviderAudioQuality.MP3_128,
        ),
        capabilities = setOf(
            ProviderCapability.SEARCH,
            ProviderCapability.PREVIEW_URL,
            ProviderCapability.DOWNLOAD_URL,
            ProviderCapability.COVER_URL,
            ProviderCapability.LYRICS,
        ),
        sessionPolicy = ProviderSessionPolicy.NONE,
        attribution = ProviderAttribution(
            upstreamName = "GD Studio",
            homepageUrl = "https://music.gdstudio.xyz/",
            endpointHosts = setOf(
                "music-api.gdstudio.xyz",
                "otter-music.pages.dev",
                "music.gdstudio.xyz",
                "music.gdstudio.org",
            ),
            commercialUseStatus = ProviderCommercialUseStatus.UNVERIFIED,
            usageNotice = "GD Studio 为所选音源接口；Otter Music 仅是其公共 API 请求的网络代理回退路径，不代表切换音源。$UNVERIFIED_COMMERCIAL_NOTICE",
        ),
    )

    val hiCn = ProviderDescriptor(
        id = MusicSourceConfig.BACKEND_FLAC_SITE,
        displayName = "flac.music.hi.cn",
        supportedPlatforms = MusicSourceConfig.flacSitePlatforms.map {
            ProviderPlatformDescriptor(it.id, it.label)
        },
        supportedQualities = setOf(
            ProviderAudioQuality.FLAC,
            ProviderAudioQuality.MP3_320,
            ProviderAudioQuality.MP3_128,
        ),
        capabilities = setOf(
            ProviderCapability.SEARCH,
            ProviderCapability.PREVIEW_URL,
            ProviderCapability.DOWNLOAD_URL,
            ProviderCapability.COVER_URL,
            ProviderCapability.LYRICS,
        ),
        sessionPolicy = ProviderSessionPolicy.OPTIONAL_WEBVIEW_COOKIE,
        attribution = ProviderAttribution(
            upstreamName = "flac.music.hi.cn",
            homepageUrl = "https://flac.music.hi.cn/",
            endpointHosts = setOf("flac.music.hi.cn"),
            commercialUseStatus = ProviderCommercialUseStatus.UNVERIFIED,
            usageNotice = "WebView Cookie 是可选会话；缺少 Cookie 不代表必须打开验证页面，是否受限由上游实际响应决定。$UNVERIFIED_COMMERCIAL_NOTICE",
        ),
    )
}
