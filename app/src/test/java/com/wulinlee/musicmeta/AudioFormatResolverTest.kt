package com.wulinlee.musicmeta

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class AudioFormatResolverTest {
    @Test
    fun mapsEveryExplicitAudioMimeAlias() {
        val mappings = mapOf(
            "audio/mpeg" to "mp3",
            "audio/mp3" to "mp3",
            "audio/flac" to "flac",
            "audio/x-flac" to "flac",
            "audio/mp4" to "m4a",
            "audio/x-m4a" to "m4a",
            "audio/aac" to "aac",
            "audio/aacp" to "aac",
            "audio/ogg" to "ogg",
            "audio/opus" to "opus",
            "audio/wav" to "wav",
            "audio/x-wav" to "wav",
            "audio/wave" to "wav",
            "audio/x-ms-wma" to "wma",
        )

        mappings.forEach { (mime, expectedExtension) ->
            assertEquals(
                "Unexpected extension for $mime",
                expectedExtension,
                AudioFormatResolver.inferExtension(mime) {
                    throw AssertionError("Platform MIME lookup should not be used for $mime")
                },
            )
        }
    }

    @Test
    fun knownMimeUsesTextBeforeParametersAndDoesNotCallPlatformLookup() {
        var lookupCalled = false

        val extension = AudioFormatResolver.inferExtension("audio/flac; codecs=flac") {
            lookupCalled = true
            null
        }

        assertEquals("flac", extension)
        assertFalse(lookupCalled)
    }

    @Test
    fun unknownMimeUsesPlatformLookupWithTheOriginalMimeAndLowercasesResult() {
        val suppliedMime = "application/x-audio-custom; profile=Vendor"
        var lookedUpMime: String? = null

        val extension = AudioFormatResolver.inferExtension(suppliedMime) { mime ->
            lookedUpMime = mime
            "OpUs"
        }

        assertEquals(suppliedMime, lookedUpMime)
        assertEquals("opus", extension)
    }

    @Test
    fun filenameExtensionHasPriorityOverTheInferredMimeExtension() {
        assertEquals(
            "flac",
            AudioFormatResolver.resolveExtension("FLAC", "mp3"),
        )
    }

    @Test
    fun inferredExtensionIsUsedWhenFilenameExtensionIsNotAllowed() {
        assertEquals(
            "mp3",
            AudioFormatResolver.resolveExtension("bin", "MP3"),
        )
    }

    @Test
    fun rejectsWhenNeitherFilenameNorInferredExtensionIsAllowed() {
        assertNull(AudioFormatResolver.resolveExtension("txt", "application"))
        assertNull(AudioFormatResolver.resolveExtension("", ""))
    }

    @Test
    fun keepsAnAllowedFilenameExtensionEvenWhenInferredExtensionIsUnknown() {
        assertEquals(
            "ogg",
            AudioFormatResolver.resolveExtension("ogg", "unknown"),
        )
    }
}
