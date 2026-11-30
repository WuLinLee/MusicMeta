package com.wulinlee.musicmeta

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadLyricsComposerTest {
    @Test
    fun mergesTimedOriginalAndTranslationWhenEnabled() {
        val result = DownloadLyricsComposer.compose(
            assets = sampleAssets(
                originalLyrics = "[00:01.00]Hello",
                translatedLyrics = "[00:01.00]你好",
            ),
            saveWordByWordLyrics = false,
            saveTranslatedLyrics = true,
            saveRomanizationLyrics = false,
        )

        assertEquals("[00:01.00]Hello", result.primaryLyrics)
        assertEquals("[00:01.00]你好", result.matchingTranslation)
        assertEquals("[00:01.00]Hello\n[00:01.00]你好", result.chosenLyrics)
        assertTrue(result.translationIncluded)
    }

    @Test
    fun doesNotAppendTranslationToLyricsDetectedAsChinese() {
        val original = "[00:01.00]这是一首完整的中文歌曲真的很好听"
        val result = DownloadLyricsComposer.compose(
            assets = sampleAssets(
                originalLyrics = original,
                translatedLyrics = "[00:01.00]A Chinese song",
            ),
            saveWordByWordLyrics = false,
            saveTranslatedLyrics = true,
            saveRomanizationLyrics = false,
        )

        assertEquals(original, result.chosenLyrics)
        assertFalse(result.translationIncluded)
    }

    @Test
    fun usesNormalizedWordByWordLyricsAndTranslationWhenAvailable() {
        val result = DownloadLyricsComposer.compose(
            assets = sampleAssets(
                originalLyrics = "[00:01.00]Fallback original",
                translatedLyrics = "[00:01.23]Fallback translation",
                wordByWordLyrics = "[1234,800](1234,200,0)Hello(1434,200,0) world",
                wordByWordTranslatedLyrics = "[1234,800](1234,200,0)Hola(1434,200,0) mundo",
            ),
            saveWordByWordLyrics = true,
            saveTranslatedLyrics = true,
            saveRomanizationLyrics = false,
        )

        assertEquals("[00:01.23]Hello world", result.primaryLyrics)
        assertEquals("[00:01.23]Hola mundo", result.matchingTranslation)
        assertEquals(
            "[00:01.23]Hello world\n[00:01.23]Hola mundo",
            result.chosenLyrics,
        )
        assertTrue(result.translationIncluded)
    }

    @Test
    fun fallsBackToGeneralTranslationWhenWordByWordTranslationIsUnavailable() {
        val result = DownloadLyricsComposer.compose(
            assets = sampleAssets(
                translatedLyrics = "[00:01.23]General translation",
                wordByWordLyrics = "[1234,800](1234,200,0)Hello(1434,200,0) world",
                wordByWordTranslatedLyrics = "",
            ),
            saveWordByWordLyrics = true,
            saveTranslatedLyrics = true,
            saveRomanizationLyrics = false,
        )

        assertEquals("[00:01.23]General translation", result.matchingTranslation)
        assertEquals(
            "[00:01.23]Hello world\n[00:01.23]General translation",
            result.chosenLyrics,
        )
    }

    @Test
    fun appendsRomanizationAfterComposedLyrics() {
        val result = DownloadLyricsComposer.compose(
            assets = sampleAssets(
                originalLyrics = "[00:01.00]Hello",
                translatedLyrics = "",
                romanizationLyrics = "həˈləʊ",
            ),
            saveWordByWordLyrics = false,
            saveTranslatedLyrics = true,
            saveRomanizationLyrics = true,
        )

        assertEquals("[00:01.00]Hello\nhəˈləʊ", result.chosenLyrics)
        assertFalse(result.translationIncluded)
    }

    @Test
    fun translationSettingDisabledKeepsOnlyOriginalLyrics() {
        val result = DownloadLyricsComposer.compose(
            assets = sampleAssets(
                originalLyrics = "[00:01.00]Hello",
                translatedLyrics = "[00:01.00]Hola",
            ),
            saveWordByWordLyrics = false,
            saveTranslatedLyrics = false,
            saveRomanizationLyrics = false,
        )

        assertEquals("[00:01.00]Hello", result.chosenLyrics)
        assertFalse(result.translationIncluded)
    }

    @Test
    fun invalidWordByWordDataFallsBackToOriginalLyrics() {
        val result = DownloadLyricsComposer.compose(
            assets = sampleAssets(
                originalLyrics = "[00:01.00]Fallback original",
                wordByWordLyrics = "not a valid YRC or LRC",
            ),
            saveWordByWordLyrics = true,
            saveTranslatedLyrics = false,
            saveRomanizationLyrics = false,
        )

        assertEquals("[00:01.00]Fallback original", result.primaryLyrics)
        assertEquals("[00:01.00]Fallback original", result.chosenLyrics)
    }

    @Test
    fun doesNotUseTranslationWhenOriginalLyricsAreMissing() {
        val result = DownloadLyricsComposer.compose(
            assets = sampleAssets(
                originalLyrics = "",
                translatedLyrics = "[00:01.00]translation only",
            ),
            saveWordByWordLyrics = false,
            saveTranslatedLyrics = true,
            saveRomanizationLyrics = false,
        )

        assertEquals("", result.chosenLyrics)
        assertFalse(result.translationIncluded)
    }

    private fun sampleAssets(
        originalLyrics: String = "",
        translatedLyrics: String = "",
        romanizationLyrics: String = "",
        wordByWordLyrics: String = "",
        wordByWordTranslatedLyrics: String = "",
    ) = TrackAssets(
        coverBytes = null,
        coverMimeType = null,
        originalLyrics = originalLyrics,
        translatedLyrics = translatedLyrics,
        bilingualLyrics = "",
        romanizationLyrics = romanizationLyrics,
        wordByWordLyrics = wordByWordLyrics,
        wordByWordTranslatedLyrics = wordByWordTranslatedLyrics,
    )
}
