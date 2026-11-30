package com.wulinlee.musicmeta

import org.junit.Assert.assertEquals
import org.junit.Test

class AudioTagWriterTest {
    @Test
    fun detectsJpegFromItsSignature() {
        val bytes = byteArrayOf(0xff.toByte(), 0xd8.toByte(), 0x00)

        assertEquals("image/jpeg", AudioTagWriter.detectImageMime(bytes, "image/png"))
    }

    @Test
    fun detectsPngFromItsSignature() {
        val bytes = byteArrayOf(
            0x89.toByte(), 0x50, 0x4e, 0x47,
            0x0d, 0x0a, 0x1a, 0x0a,
        )

        assertEquals("image/png", AudioTagWriter.detectImageMime(bytes, "image/jpeg"))
    }

    @Test
    fun usesReportedImageMimeWhenSignatureIsUnknown() {
        assertEquals(
            "image/webp",
            AudioTagWriter.detectImageMime(ByteArray(8), "image/webp; charset=binary"),
        )
    }

    @Test
    fun defaultsToJpegWhenReportedMimeIsMissingOrNotAnImage() {
        val bytes = ByteArray(8)

        assertEquals("image/jpeg", AudioTagWriter.detectImageMime(bytes, null))
        assertEquals("image/jpeg", AudioTagWriter.detectImageMime(bytes, "application/octet-stream"))
    }
}
