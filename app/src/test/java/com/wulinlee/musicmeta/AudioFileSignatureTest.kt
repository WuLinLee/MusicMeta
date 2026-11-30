package com.wulinlee.musicmeta

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioFileSignatureTest {
    @Test
    fun rejectsHeadersShorterThanFourBytes() {
        assertFalse(AudioFileSignature.matches(header(0x49, 0x44, 0x33), 3, "mp3"))
        assertFalse(AudioFileSignature.matches(header(0x66, 0x4c, 0x61), 3, "flac"))
    }

    @Test
    fun recognizesMp3Id3AndFrameSyncHeaders() {
        assertTrue(AudioFileSignature.matches(header(0x49, 0x44, 0x33, 0x04), 4, "mp3"))
        assertTrue(AudioFileSignature.matches(header(0xff, 0xfb, 0x90, 0x64), 4, "mp3"))
        assertTrue(AudioFileSignature.matches(header(0x49, 0x44, 0x33, 0x04), 4, "MP3"))
    }

    @Test
    fun recognizesFlacSignature() {
        assertTrue(AudioFileSignature.matches(header(0x66, 0x4c, 0x61, 0x43), 4, "flac"))
    }

    @Test
    fun recognizesM4aFtypAndAacAdtsHeaders() {
        assertTrue(
            AudioFileSignature.matches(
                header(0x00, 0x00, 0x00, 0x18, 0x66, 0x74, 0x79, 0x70),
                8,
                "m4a",
            ),
        )
        assertTrue(AudioFileSignature.matches(header(0xff, 0xf1, 0x50, 0x80), 4, "aac"))
    }

    @Test
    fun recognizesOggAndOpusContainers() {
        val oggHeader = header(0x4f, 0x67, 0x67, 0x53)
        assertTrue(AudioFileSignature.matches(oggHeader, 4, "ogg"))
        assertTrue(AudioFileSignature.matches(oggHeader, 4, "opus"))
    }

    @Test
    fun recognizesWavRiffWaveHeader() {
        assertTrue(
            AudioFileSignature.matches(
                header(0x52, 0x49, 0x46, 0x46, 0x24, 0x00, 0x00, 0x00, 0x57, 0x41, 0x56, 0x45),
                12,
                "wav",
            ),
        )
    }

    @Test
    fun recognizesWmaHeader() {
        assertTrue(AudioFileSignature.matches(header(0x30, 0x26, 0xb2, 0x75), 4, "wma"))
    }

    @Test
    fun preservesAcceptanceForUnknownExtensions() {
        assertTrue(AudioFileSignature.matches(header(0x01, 0x02, 0x03, 0x04), 4, "unknown"))
    }

    private fun header(vararg bytes: Int): ByteArray =
        ByteArray(16).apply {
            bytes.forEachIndexed { index, value -> this[index] = value.toByte() }
        }
}
