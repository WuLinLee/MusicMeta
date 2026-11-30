package com.wulinlee.musicmeta

/** Lyrics content prepared for audio tags and optional LRC sidecar publishing. */
internal data class DownloadLyricsComposition(
    val primaryLyrics: String,
    val matchingTranslation: String,
    val chosenLyrics: String,
    val translationIncluded: Boolean,
)

/**
 * Pure download-lyrics composition policy.
 *
 * This class does not fetch metadata, write tags, or publish files. It only applies the existing
 * YRC normalization, translation heuristic, bilingual merge, and romanization append rules.
 */
internal object DownloadLyricsComposer {
    fun compose(
        assets: TrackAssets,
        saveWordByWordLyrics: Boolean,
        saveTranslatedLyrics: Boolean,
        saveRomanizationLyrics: Boolean,
    ): DownloadLyricsComposition {
        val normalizedWordByWordLyrics = if (saveWordByWordLyrics) {
            LrcMerger.normalizeWordByWordToLrc(assets.wordByWordLyrics)
        } else {
            ""
        }
        val usingWordByWordLyrics = normalizedWordByWordLyrics.isNotBlank()
        val primaryLyrics = if (usingWordByWordLyrics) {
            normalizedWordByWordLyrics
        } else {
            assets.originalLyrics.trim()
        }

        val normalizedWordByWordTranslation = if (usingWordByWordLyrics) {
            LrcMerger.normalizeWordByWordToLrc(assets.wordByWordTranslatedLyrics)
        } else {
            ""
        }
        val matchingTranslation = if (usingWordByWordLyrics) {
            normalizedWordByWordTranslation.ifBlank { assets.translatedLyrics }
        } else {
            assets.translatedLyrics
        }

        val translationIncluded = saveTranslatedLyrics &&
            primaryLyrics.isNotBlank() &&
            matchingTranslation.isNotBlank() &&
            shouldAppendTranslation(primaryLyrics, matchingTranslation)

        val translationToInclude = matchingTranslation.trim().takeIf { translationIncluded }.orEmpty()
        val baseLyrics = combineLyricsWithoutLabels(primaryLyrics, translationToInclude)
        val chosenLyrics = buildString {
            if (baseLyrics.isNotBlank()) append(baseLyrics)
            if (saveRomanizationLyrics && assets.romanizationLyrics.isNotBlank()) {
                if (isNotEmpty()) append("\n")
                append(assets.romanizationLyrics.trim())
            }
        }.trim()

        return DownloadLyricsComposition(
            primaryLyrics = primaryLyrics,
            matchingTranslation = matchingTranslation,
            chosenLyrics = chosenLyrics,
            translationIncluded = translationIncluded,
        )
    }

    private fun shouldAppendTranslation(original: String, translated: String): Boolean {
        if (translated.isBlank()) return false
        if (original.isBlank()) return false
        val cleaned = original.replace(Regex("\\[[^]]*]"), " ")
        val letters = cleaned.count { it.isLetter() }
        if (letters == 0) return true
        val han = cleaned.count { it in '\u4E00'..'\u9FFF' }
        val kana = cleaned.count { it in '\u3040'..'\u30FF' }
        val likelyChinese = han >= 8 && han.toDouble() / letters >= 0.28 &&
            kana.toDouble() / letters < 0.035
        return !likelyChinese
    }

    private fun combineLyricsWithoutLabels(
        original: String,
        translation: String,
    ): String {
        val source = original.trim()
        val translated = translation.trim()
        if (source.isBlank()) return ""
        if (translated.isBlank()) return source

        val lrcTimestamp = Regex("^\\s*\\[\\d{1,3}:\\d{2}(?:[.:]\\d{1,3})?]")
        val originalIsTimedLrc = source.lineSequence().any { lrcTimestamp.containsMatchIn(it) }
        val translationIsTimedLrc = translated.lineSequence().any { lrcTimestamp.containsMatchIn(it) }

        if (originalIsTimedLrc && translationIsTimedLrc) {
            return LrcMerger.merge(source, translated)
        }
        return listOf(source, translated).filter { it.isNotBlank() }.joinToString("\n")
    }
}
