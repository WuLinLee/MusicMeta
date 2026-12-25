package com.wulinlee.musicmeta

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicSourceConfigTest {
    @Test
    fun overlayToggleLabelReflectsGlobalSetting() {
        assertEquals("关闭悬浮窗", overlayToggleLabel(true))
        assertEquals("开启悬浮窗", overlayToggleLabel(false))
    }

    @Test
    fun flacSiteDownloadUrlCacheKeysIncludeSignatureAndQuality() {
        val song = FlacSiteSong(
            id = "123",
            platform = "kuwo",
            title = "测试歌曲",
            artist = "测试歌手",
            album = "测试专辑",
            sign = "sig-a",
            time = "1700000000",
            coverUrl = "",
        )
        val key = flacSiteDownloadUrlCacheKey(song, "flac", "2000")
        assertEquals(key, flacSiteDownloadUrlCacheKey(song, "FLAC", "2000"))
        assertFalse(key == flacSiteDownloadUrlCacheKey(song, "mp3", "320"))
        assertFalse(
            key == flacSiteDownloadUrlCacheKey(song.copy(sign = "sig-b"), "flac", "2000"),
        )
        assertFalse(
            key == flacSiteDownloadUrlCacheKey(song.copy(upstreamPlatform = "myhkw"), "flac", "2000"),
        )
        assertFalse(
            key == flacSiteDownloadUrlCacheKey(
                song.copy(upstreamMediaId = "myhkw:wy:other"),
                "flac",
                "2000",
            ),
        )
        assertEquals(50 * 60 * 1000L, FlacSiteDownloadUrlCache.TTL_MILLIS)
        FlacSiteDownloadUrlCache.put(key, "https://cdn.example/test.flac")
        assertEquals("https://cdn.example/test.flac", FlacSiteDownloadUrlCache.get(key))
    }

    @Test
    fun defaultsToGdStudioAndNetEase() {
        assertEquals(MusicSourceConfig.BACKEND_GD_STUDIO, MusicSourceConfig.DEFAULT_BACKEND)
        assertEquals("netease", MusicSourceConfig.DEFAULT_PLATFORM)
        assertEquals("netease", MusicSourceConfig.normalizePlatform("wyy"))
    }

    @Test
    fun gdStudioOptionsMatchCurrentlyDocumentedStableSources() {
        val ids = MusicSourceConfig.platformsFor(MusicSourceConfig.BACKEND_GD_STUDIO).map { it.id }
        assertEquals(listOf("netease", "kuwo", "joox", "bilibili"), ids)
        assertEquals("netease", MusicSourceConfig.platformForBackend(MusicSourceConfig.BACKEND_GD_STUDIO, "tencent"))
    }



    @Test
    fun flacPlatformRemainsAvailableEvenThoughGdStudioDoesNotListIt() {
        assertEquals("kuwo", MusicSourceConfig.normalizePlatform("kuwo"))
        assertEquals("kuwo", MusicSourceConfig.platformForBackend(MusicSourceConfig.BACKEND_FLAC_SITE, "kuwo"))
        assertEquals("kuwo", MusicSourceConfig.platformForBackend(MusicSourceConfig.BACKEND_GD_STUDIO, "kuwo"))
    }

    @Test
    fun platformLabelsCoverBothBackends() {
        assertEquals("酷我", MusicSourceConfig.labelForPlatform("kuwo"))
        assertEquals("网易云", MusicSourceConfig.labelForPlatform("wyy"))
        assertEquals("JOOX", MusicSourceConfig.labelForPlatform("joox"))
    }

    @Test
    fun selectedBackendAndPlatformRemainExplicitForDiagnostics() {
        assertEquals(
            MusicSourceConfig.BACKEND_GD_STUDIO,
            MusicSourceConfig.normalizeBackend(MusicSourceConfig.BACKEND_GD_STUDIO),
        )
        assertEquals(
            MusicSourceConfig.BACKEND_FLAC_SITE,
            MusicSourceConfig.normalizeBackend(MusicSourceConfig.BACKEND_FLAC_SITE),
        )
        assertEquals(
            "kuwo",
            MusicSourceConfig.platformForBackend(MusicSourceConfig.BACKEND_FLAC_SITE, "kuwo"),
        )
        assertEquals(
            "netease",
            MusicSourceConfig.platformForBackend(MusicSourceConfig.BACKEND_GD_STUDIO, "netease"),
        )
    }

    @Test
    fun gdStudioHttpErrorShowsSanitizedServerReason() {
        val message = formatGdStudioHttpErrorMessage(
            400,
            "source unavailable at https://private.example/path?token=secret",
        )
        assertTrue(message.contains("HTTP 400"))
        assertTrue(message.contains("source unavailable"))
        assertFalse(message.contains("https://"))
        assertFalse(message.contains("token=secret"))
    }



    @Test
    fun gdStudioHttpErrorRedactsStandaloneCredentialFields() {
        val message = formatGdStudioHttpErrorMessage(
            401,
            "Invalid request token=secret123 sign=deadbeef api_key=private",
        )
        assertTrue(message.contains("Invalid request"))
        assertFalse(message.contains("secret123"))
        assertFalse(message.contains("deadbeef"))
        assertFalse(message.contains("private"))
    }

    @Test
    fun hiCnRequiresSessionAndJwtCookiesButAllowsEmptySignCookie() {
        assertTrue(hasRequiredFlacSiteCookies(
            "sl-session=session-value; sl_jwt_session=jwt-value; sl_jwt_sign=",
        ))
        assertFalse(hasRequiredFlacSiteCookies(null))
        assertFalse(hasRequiredFlacSiteCookies("sl-session=session-value"))
        assertFalse(hasRequiredFlacSiteCookies("sl-session=session-value; sl_jwt_session="))
    }

    @Test
    fun hiCnCookieDiagnosticsReportOnlyPresenceState() {
        assertEquals("未提供", flacSiteSessionCookieState(null))
        assertEquals("未提供", flacSiteSessionCookieState(" "))
        assertEquals("不完整", flacSiteSessionCookieState("sl-session=session-value"))
        assertEquals(
            "完整",
            flacSiteSessionCookieState(
                "sl-session=session-value; sl_jwt_session=jwt-value; sl_jwt_sign=",
            ),
        )
    }

    @Test
    fun hiCnCanAttemptAjaxWithoutExplicitSessionCookies() {
        assertFalse(hasRequiredFlacSiteCookies(null))
        assertFalse(hasRequiredFlacSiteCookies(""))
        assertEquals(null, flacSiteCookieHeaderForRequest(null))
        assertEquals(null, flacSiteCookieHeaderForRequest(" "))
        assertEquals("sl-session=value", flacSiteCookieHeaderForRequest("sl-session=value"))
        // Missing browser cookies are not themselves evidence that the public AJAX endpoint
        // requires a challenge; the HTTP/API response determines that.
        assertFalse(isFlacSiteHtmlResponse("""<html><body>normal site home page</body></html>"""))
    }

    @Test
    fun hiCnOpensSessionPageOnlyForExplicitInteractiveChallenges() {
        assertTrue(shouldOpenFlacSessionPage("HTTP 468"))
        assertTrue(shouldOpenFlacSessionPage("SafeLine access challenge"))
        assertFalse(shouldOpenFlacSessionPage("下载站请求失败：HTTP 401"))
        assertFalse(shouldOpenFlacSessionPage("下载站请求失败：HTTP 403"))
        assertFalse(shouldOpenFlacSessionPage("下载站请求失败：HTTP 503"))
        assertFalse(shouldOpenFlacSessionPage("SocketTimeoutException: timeout"))
        assertFalse(shouldOpenFlacSessionPage("HTTP 2xx，API code=-1：服务器没有提供明确的拦截原因"))
        assertFalse(shouldOpenFlacSessionPage(formatFlacSiteHtmlResponseError("<html>normal home page</html>")))
    }

    @Test
    fun gdStudioAuthenticationErrorsNeverOpenTheHiCnSessionPage() {
        assertFalse(
            shouldOpenFlacSessionPage(
                "GD Studio signed API request failed: HTTP 401",
                MusicSourceConfig.BACKEND_GD_STUDIO,
            ),
        )
        assertFalse(
            shouldOpenFlacSessionPage(
                "SafeLine challenge HTTP 468",
                MusicSourceConfig.BACKEND_GD_STUDIO,
            ),
        )
        assertFalse(
            shouldOpenFlacSessionPage(
                "下载站请求失败：HTTP 401",
                MusicSourceConfig.BACKEND_FLAC_SITE,
            ),
        )
    }

    @Test
    fun hiCnRecognizesOnlyExplicitSafeLineHtmlChallenges() {
        assertTrue(isFlacSiteHtmlResponse("""<!doctype html><html><title>SafeLine</title></html>"""))
        assertTrue(isFlacSiteHtmlResponse("""<html><body>captcha challenge</body></html>"""))
        assertTrue(isFlacSiteHtmlDocument("""<html><body>Welcome to the site</body></html>"""))
        assertFalse(isFlacSiteHtmlResponse("""<html><body>Welcome to the site</body></html>"""))
        assertFalse(isFlacSiteHtmlDocument("""{"code":0,"data":{"list":[]}}"""))
        assertFalse(isFlacSiteHtmlResponse("""{"code":0,"data":{"list":[]}}"""))
        val normalHtmlMessage = formatFlacSiteHtmlResponseError("""<html><body>Welcome</body></html>""")
        assertTrue(normalHtmlMessage.contains("未检测到访问拦截标记"))
        assertFalse(normalHtmlMessage.contains("验证码"))
        assertFalse(normalHtmlMessage.contains("SafeLine"))
    }

    @Test
    fun hiCnWarmupCookiesMergeSetCookiePairsAndReplaceExistingValues() {
        val merged = mergeFlacSiteCookieHeader(
            "sl-session=old; keep=one; sl_jwt_sign=",
            listOf(
                "sl-session=new; Path=/; Secure; HttpOnly",
                "sl-jwt=fresh; Path=/; SameSite=Lax",
                "keep=; Max-Age=0; Path=/",
                "sl_jwt_sign=; Path=/; SameSite=Lax",
            ),
        )

        assertEquals("sl-session=new; sl_jwt_sign=; sl-jwt=fresh", merged)
    }

    @Test
    fun hiCnWarmupPreservesEmptyCookieValuesUnlessExplicitlyExpired() {
        assertEquals(
            "sl-session=ok; sl_jwt_sign=",
            mergeFlacSiteCookieHeader(
                "sl-session=ok; sl_jwt_sign=",
                listOf("sl_jwt_sign=; Path=/; Secure"),
            ),
        )
        assertEquals(
            "sl-session=ok",
            mergeFlacSiteCookieHeader(
                "sl-session=ok; sl_jwt_sign=",
                listOf("sl_jwt_sign=; Max-Age=0; Path=/"),
            ),
        )
    }

    @Test
    fun hiCnWarmupKeepsOriginalCookieWhenServerSetsNothing() {
        assertEquals(
            "sl-session=existing",
            mergeFlacSiteCookieHeader("sl-session=existing", emptyList()),
        )
        assertEquals(null, mergeFlacSiteCookieHeader(null, emptyList()))
    }

    @Test
    fun gdStudioGatewayBusinessErrorsAreNotCached() {
        assertTrue(isGdStudioApiErrorBody("""{"detail":"temporarily unavailable"}"""))
        assertTrue(isGdStudioApiErrorBody("""{"code":-1,"msg":"failed"}"""))
        assertFalse(isGdStudioApiErrorBody("""{"code":0,"data":[]}"""))
        assertFalse(isGdStudioApiErrorBody("""[{"id":"1","name":"song"}]"""))
    }

    @Test
    fun flacApiBusinessErrorDistinguishesHttpAndApiLayers() {
        val message = formatFlacSiteApiError(
            -1,
            "接口请求失败",
            "搜索",
            "平台=wyy，会话Cookie=未提供",
        )
        assertTrue(message.orEmpty().contains("HTTP 2xx"))
        assertTrue(message.orEmpty().contains("平台=wyy"))
        assertTrue(message.orEmpty().contains("会话Cookie=未提供"))
        assertTrue(message.orEmpty().contains("API code=-1"))
        assertTrue(message.orEmpty().contains("操作=搜索"))
        assertTrue(message.orEmpty().contains("接口请求失败"))
        assertTrue(message.orEmpty().contains("服务器没有提供明确的拦截原因"))
        assertFalse(message.orEmpty().contains("验证码"))
    }

    @Test
    fun flacApiErrorKeepsAllServerDetailsButRedactsCredentialsAndUrls() {
        val message = formatFlacSiteApiError(
            -1,
            "msg=upstream denied; message=retry later; error=token=secret-token; " +
                "detail=Cookie=secret-cookie https://private.example/path?token=url-secret",
            "搜索",
            "平台=wyy，会话Cookie=不完整",
        ).orEmpty()
        assertTrue(message.contains("upstream denied"))
        assertTrue(message.contains("retry later"))
        assertTrue(message.contains("Cookie=[敏感值已隐藏]"))
        assertTrue(message.contains("平台=wyy"))
        assertTrue(message.contains("会话Cookie=不完整"))
        assertFalse(message.contains("secret-token"))
        assertFalse(message.contains("secret-cookie"))
        assertFalse(message.contains("url-secret"))
        assertFalse(message.contains("https://private.example"))
    }

    @Test
    fun flacSiteSongNotFoundErrorGivesRecoverySteps() {
        val message = formatFlacSiteApiError(
            -1,
            "获取下载地址失败，Song not found or invalid response",
            "下载地址解析",
        )
        assertTrue(message.orEmpty().contains("重新搜索"))
        assertTrue(message.orEmpty().contains("切换 API 服务"))
    }

    @Test
    fun expandedLyricsPanelChoosesOppositeSideFromCover() {
        assertTrue(FloatingOverlayPlacement.lyricsPanelOnRight(8, 64, 1080))
        assertFalse(FloatingOverlayPlacement.lyricsPanelOnRight(900, 64, 1080))
    }

    @Test
    fun lyricsPanelPreferredWidthIsScaledByTwentyPercent() {
        assertEquals(334, FloatingOverlayPlacement.scaledPreferredLyricsWidthPx(356, 78))
        assertEquals(0, FloatingOverlayPlacement.scaledPreferredLyricsWidthPx(64, 78))
    }

    @Test
    fun expandedOverlayBoundsKeepCoverAnchoredAndStayWithinScreenAfterResize() {
        val coverWidth = 64
        val preferredGap = 2
        val margin = 4
        val sideControlsWidth = 28
        for (displayWidth in listOf(360, 720, 1080)) {
            val desiredGroupWidth = minOf(368, (displayWidth - 8).coerceAtLeast(64))
            val desiredLyricsWidth = (desiredGroupWidth - coverWidth - preferredGap - sideControlsWidth).coerceAtLeast(0)
            val coverPositions = listOf(
                margin,
                ((displayWidth - coverWidth) / 2).coerceAtLeast(margin),
                (displayWidth - margin - coverWidth).coerceAtLeast(margin),
            )
            for (coverX in coverPositions) {
                val onRight = FloatingOverlayPlacement.lyricsPanelOnRight(coverX, coverWidth, displayWidth)
                val gap = FloatingOverlayPlacement.panelGapPx(displayWidth, coverX, coverWidth, preferredGap, margin, onRight)
                val lyricsWidth = FloatingOverlayPlacement.lyricsWidthPx(
                    displayWidth, coverX, coverWidth, desiredLyricsWidth, gap, margin, onRight,
                    reservedSideControlsPx = sideControlsWidth,
                )
                val collapsedWidth = FloatingOverlayPlacement.windowWidthPx(coverWidth, lyricsWidth, gap, false)
                val collapsedX = FloatingOverlayPlacement.windowOriginX(coverX, lyricsWidth, gap, onRight, false)
                assertEquals(coverWidth, collapsedWidth)
                assertEquals(coverX, collapsedX)
                val expandedWidth = FloatingOverlayPlacement.windowWidthPx(
                    coverWidth, lyricsWidth, gap, true, sideControlsWidth,
                )
                val expandedX = FloatingOverlayPlacement.windowOriginX(
                    coverX, lyricsWidth, gap, onRight, true, sideControlsWidth,
                )
                assertTrue("expanded left edge must remain visible", expandedX >= margin)
                assertTrue("expanded right edge must remain visible", expandedX + expandedWidth <= displayWidth - margin)
                val coverScreenX = if (onRight) expandedX else expandedX + expandedWidth - coverWidth
                assertEquals("cover must not jump when expanding", coverX, coverScreenX)
            }
        }
    }


    @Test
    fun defaultOverlayCentersTheWholeGroupAndMaximizesLyricsWidth() {
        val coverWidth = 64
        val desiredLyricsWidth = 334
        val gap = 4
        val margin = 4
        val controlsWidth = 28
        for (displayWidth in listOf(360, 390, 720, 1080)) {
            val coverX = FloatingOverlayPlacement.centeredCoverXForExpandedGroup(
                displayWidth = displayWidth,
                coverWidthPx = coverWidth,
                desiredLyricsWidthPx = desiredLyricsWidth,
                preferredGapPx = gap,
                marginPx = margin,
                sideControlsWidthPx = controlsWidth,
            )
            val onRight = FloatingOverlayPlacement.lyricsPanelOnRight(coverX, coverWidth, displayWidth)
            assertFalse("The centered group should place the cover to the right of the lyrics", onRight)
            val actualGap = FloatingOverlayPlacement.panelGapPx(
                displayWidth, coverX, coverWidth, gap, margin, false,
            )
            val lyricsWidth = FloatingOverlayPlacement.lyricsWidthPx(
                displayWidth, coverX, coverWidth, desiredLyricsWidth,
                actualGap, margin, false, reservedSideControlsPx = controlsWidth,
            )
            assertEquals(
                minOf(desiredLyricsWidth, (displayWidth - 2 * margin - coverWidth - gap - controlsWidth).coerceAtLeast(0)),
                lyricsWidth,
            )
            val left = coverX - lyricsWidth - actualGap - controlsWidth
            val right = coverX + coverWidth
            assertTrue("expanded group must fit the left margin", left >= margin)
            assertTrue("expanded group must fit the right margin", right <= displayWidth - margin)
            assertEquals("whole group should be centered", displayWidth, left + right)
        }
    }

    @Test
    fun overlayControlsStayCloseToCoverAndKeepUsableTouchArea() {
        assertEquals(2, FloatingOverlayPlacement.panelGapPx(
            displayWidth = 1080,
            coverX = 200,
            coverWidthPx = 192,
            preferredGapPx = 2,
            marginPx = 12,
            lyricsOnRight = true,
        ))
    }

    @Test
    fun defaultFloatingLyricsFontMigratesTo1728spAndPreservesCustomSizes() {
        assertEquals(17.28f, DEFAULT_FLOATING_LYRICS_FONT_SIZE_SP, 0.001f)
        assertEquals(15.04f, PREVIOUS_DEFAULT_FLOATING_LYRICS_FONT_SIZE_SP, 0.001f)
        assertEquals(
            17.28f,
            floatingLyricsFontSizeAfterDefaultMigration(null, migrationComplete = false),
            0.001f,
        )
        assertEquals(
            17.28f,
            floatingLyricsFontSizeAfterDefaultMigration(
                PREVIOUS_DEFAULT_FLOATING_LYRICS_FONT_SIZE_SP,
                migrationComplete = false,
            ),
            0.001f,
        )
        assertEquals(
            16.5f,
            floatingLyricsFontSizeAfterDefaultMigration(16.5f, migrationComplete = false),
            0.001f,
        )
        assertEquals(
            PREVIOUS_DEFAULT_FLOATING_LYRICS_FONT_SIZE_SP,
            floatingLyricsFontSizeAfterDefaultMigration(
                PREVIOUS_DEFAULT_FLOATING_LYRICS_FONT_SIZE_SP,
                migrationComplete = true,
            ),
            0.001f,
        )
    }

    @Test
    fun defaultFloatingLyricsPanelFitsTwoDefaultLinesAndProgressArea() {
        assertEquals(70, FLOATING_LYRICS_PANEL_HEIGHT_DP)
        assertEquals(48f, floatingLyricsTextAreaHeightDp(), 0.001f)
        assertTrue(
            floatingLyricsTextAreaHeightDp() >=
                DEFAULT_FLOATING_LYRICS_FONT_SIZE_SP * 1.12f * 2f,
        )
    }

    @Test
    fun largerLyricsFontExpandsPanelOnlyAsMuchAsTwoLinesRequire() {
        assertEquals(100, floatingLyricsPanelHeightDp(MAX_FLOATING_LYRICS_FONT_SIZE_SP))
        assertTrue(
            floatingLyricsTextAreaHeightDp(MAX_FLOATING_LYRICS_FONT_SIZE_SP) >=
                MAX_FLOATING_LYRICS_FONT_SIZE_SP * 1.12f * 2f,
        )
    }

    @Test
    fun localOverlayLocateUsesCurrentDisplayedOrderRatherThanScanOrder() {
        val displayedUris = listOf("content://music/b", "content://music/c", "content://music/a")
        assertEquals(2, localTrackIndexForOverlayUri(displayedUris, "content://music/a"))
        assertEquals(-1, localTrackIndexForOverlayUri(displayedUris, "content://music/missing"))
    }

    @Test
    fun lyricFontSliderKeepsDefaultAtCenterAndProvidesHalfToDoubleRange() {
        assertEquals(0.5f, floatingLyricsFontSliderPosition(DEFAULT_FLOATING_LYRICS_FONT_SIZE_SP), 0.001f)
        assertEquals(MIN_FLOATING_LYRICS_FONT_SIZE_SP, floatingLyricsFontSizeFromSlider(0f), 0.01f)
        assertEquals(DEFAULT_FLOATING_LYRICS_FONT_SIZE_SP, floatingLyricsFontSizeFromSlider(0.5f), 0.01f)
        assertEquals(MAX_FLOATING_LYRICS_FONT_SIZE_SP, floatingLyricsFontSizeFromSlider(1f), 0.01f)
        assertEquals(0f, floatingLyricsFontSliderPosition(MIN_FLOATING_LYRICS_FONT_SIZE_SP), 0.001f)
        assertEquals(1f, floatingLyricsFontSliderPosition(MAX_FLOATING_LYRICS_FONT_SIZE_SP), 0.001f)
    }

    @Test
    fun flacAdapterOnlyOffersImplementedPlatforms() {
        val ids = MusicSourceConfig.platformsFor(MusicSourceConfig.BACKEND_FLAC_SITE).map { it.id }
        assertEquals(listOf("netease", "kuwo"), ids)
        assertEquals("myhkw", MusicSourceConfig.toFlacSitePlatform("netease"))
        assertEquals("kuwo", MusicSourceConfig.toFlacSitePlatform("kuwo"))
        assertEquals("wy", MusicSourceConfig.toFlacSiteSearchType("netease"))
        assertNull(MusicSourceConfig.toFlacSiteSearchType("kuwo"))
        assertEquals("wyy", MusicSourceConfig.toFlacSiteResultPlatform("netease"))
        assertEquals("kuwo", MusicSourceConfig.toFlacSiteResultPlatform("kuwo"))
    }

    @Test
    fun gdStudioSearchUsesTitleFallbackOnlyWhenDistinct() {
        assertEquals(
            listOf("ray (超かぐや姫！ Version) Aimer", "ray (超かぐや姫！ Version)"),
            gdStudioSearchKeywords("ray (超かぐや姫！ Version) Aimer", "ray (超かぐや姫！ Version)"),
        )
        assertEquals(listOf("Same title"), gdStudioSearchKeywords("Same title", "Same title"))
        assertEquals(
            listOf("Artist Song"),
            gdStudioSearchKeywords("Artist Song", "Song", allowSecondaryKeyword = false),
        )
        assertTrue(isGdStudioNoCandidatesError(java.io.IOException(formatGdStudioNoCandidatesMessage())))
    }


    @Test
    fun pageSizesReuseSameHundredTrackBatch() {
        val firstBatch = "playlist:123:100:1"
        assertEquals(firstBatch, playlistBatchCacheKey("playlist", "123", 25, 1))
        assertEquals(firstBatch, playlistBatchCacheKey("playlist", "123", 25, 4))
        assertEquals(firstBatch, playlistBatchCacheKey("playlist", "123", 50, 2))
        assertEquals(firstBatch, playlistBatchCacheKey("playlist", "123", 100, 1))
        assertEquals("playlist:123:100:2", playlistBatchCacheKey("playlist", "123", 25, 5))
        assertEquals("playlist:123:100:2", playlistBatchCacheKey("playlist", "123", 50, 3))
    }
}
