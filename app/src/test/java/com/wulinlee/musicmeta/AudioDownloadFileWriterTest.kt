package com.wulinlee.musicmeta

import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AudioDownloadFileWriterTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun writesValidAudioBytesAndClosesTheInputStream() {
        val bytes = validMp3Bytes()
        val target = temporaryFolder.newFile("song.mp3")
        var inputClosed = false
        val input = object : ByteArrayInputStream(bytes) {
            override fun close() {
                inputClosed = true
                super.close()
            }
        }

        val written = AudioDownloadFileWriter.write(
            inputStreamProvider = { input },
            targetFile = target,
            extension = "mp3",
            maxAudioBytes = bytes.size.toLong(),
        )

        assertEquals(target, written)
        assertTrue(inputClosed)
        assertArrayEquals(bytes, target.readBytes())
    }

    @Test
    fun acceptsContentExactlyAtTheDownloadLimit() {
        val bytes = validMp3Bytes()
        val target = temporaryFolder.newFile("exact.mp3")

        AudioDownloadFileWriter.write(
            inputStreamProvider = { ByteArrayInputStream(bytes) },
            targetFile = target,
            extension = "mp3",
            maxAudioBytes = bytes.size.toLong(),
        )

        assertArrayEquals(bytes, target.readBytes())
    }

    @Test
    fun rejectsContentAboveTheDownloadLimitAndDeletesTheFile() {
        val target = temporaryFolder.newFile("oversized.mp3")
        val error = org.junit.Assert.assertThrows(IOException::class.java) {
            AudioDownloadFileWriter.write(
                inputStreamProvider = { ByteArrayInputStream(validMp3Bytes()) },
                targetFile = target,
                extension = "mp3",
                maxAudioBytes = 8L,
            )
        }

        assertEquals("文件大于 1.5 GB，已停止下载。", error.message)
        assertFalse(target.exists())
    }

    @Test
    fun rejectsAnEmptyBodyAndDeletesTheFile() {
        val target = temporaryFolder.newFile("empty.mp3")
        val error = org.junit.Assert.assertThrows(IOException::class.java) {
            AudioDownloadFileWriter.write(
                inputStreamProvider = { ByteArrayInputStream(ByteArray(0)) },
                targetFile = target,
                extension = "mp3",
                maxAudioBytes = 100L,
            )
        }

        assertEquals("下载到的音频文件为空。", error.message)
        assertFalse(target.exists())
    }

    @Test
    fun rejectsAnInvalidSignatureAndDeletesTheFile() {
        val target = temporaryFolder.newFile("invalid.mp3")
        val error = org.junit.Assert.assertThrows(IOException::class.java) {
            AudioDownloadFileWriter.write(
                inputStreamProvider = { ByteArrayInputStream(ByteArray(16)) },
                targetFile = target,
                extension = "mp3",
                maxAudioBytes = 100L,
            )
        }

        assertTrue(error.message.orEmpty().contains("MP3"))
        assertFalse(target.exists())
    }

    @Test
    fun preservesAcceptanceForUnknownExtensions() {
        val bytes = ByteArray(16) { 0x01 }
        val target = temporaryFolder.newFile("custom.bin")

        AudioDownloadFileWriter.write(
            inputStreamProvider = { ByteArrayInputStream(bytes) },
            targetFile = target,
            extension = "custom",
            maxAudioBytes = bytes.size.toLong(),
        )

        assertArrayEquals(bytes, target.readBytes())
    }

    @Test
    fun deletesAPartialFileAndClosesTheStreamWhenReadingFails() {
        val target = temporaryFolder.newFile("broken.mp3")
        val bytes = validMp3Bytes()
        var firstChunkSent = false
        var inputClosed = false
        val input = object : InputStream() {
            override fun read(): Int = throw IOException("single-byte read was not expected")

            override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
                if (!firstChunkSent) {
                    firstChunkSent = true
                    System.arraycopy(bytes, 0, buffer, offset, bytes.size)
                    return bytes.size
                }
                throw IOException("stream read failed")
            }

            override fun close() {
                inputClosed = true
            }
        }
        val error = org.junit.Assert.assertThrows(IOException::class.java) {
            AudioDownloadFileWriter.write(
                inputStreamProvider = { input },
                targetFile = target,
                extension = "mp3",
                maxAudioBytes = 100L,
            )
        }

        assertEquals("stream read failed", error.message)
        assertTrue(inputClosed)
        assertFalse(target.exists())
    }

    @Test
    fun deletesTheTargetWhenOpeningTheInputStreamFails() {
        val target = temporaryFolder.newFile("open-failed.mp3")
        val error = org.junit.Assert.assertThrows(IOException::class.java) {
            AudioDownloadFileWriter.write(
                inputStreamProvider = { throw IOException("stream open failed") },
                targetFile = target,
                extension = "mp3",
                maxAudioBytes = 100L,
            )
        }

        assertEquals("stream open failed", error.message)
        assertFalse(target.exists())
    }

    private fun validMp3Bytes(): ByteArray = ByteArray(16).apply {
        this[0] = 0x49
        this[1] = 0x44
        this[2] = 0x33
        this[3] = 0x04
    }
}
