package com.wulinlee.musicmeta

/**
 * Checks audio container signatures from already-read file-header bytes.
 *
 * File access stays with AudioDownloader so this class remains a JVM-testable
 * byte-level validator and does not change download or temporary-file behavior.
 */
internal object AudioFileSignature {
    fun matches(head: ByteArray, count: Int, extension: String): Boolean {
        if (count < 4) return false
        return when (extension.lowercase()) {
            "mp3" -> (count >= 3 && head[0] == 0x49.toByte() && head[1] == 0x44.toByte() && head[2] == 0x33.toByte()) ||
                (head[0] == 0xff.toByte() && (head[1].toInt() and 0xe0) == 0xe0)
            "flac" -> head.copyOfRange(0, 4).contentEquals(byteArrayOf(0x66, 0x4c, 0x61, 0x43))
            "m4a", "aac" -> (count >= 8 && String(head, 4, 4, Charsets.US_ASCII) == "ftyp") ||
                (head[0] == 0xff.toByte() && (head[1].toInt() and 0xf6) == 0xf0)
            "ogg", "opus" -> String(head, 0, 4, Charsets.US_ASCII) == "OggS"
            "wav" -> String(head, 0, 4, Charsets.US_ASCII) == "RIFF" &&
                String(head, 8, 4, Charsets.US_ASCII) == "WAVE"
            "wma" -> head[0] == 0x30.toByte() && head[1] == 0x26.toByte() &&
                head[2] == 0xb2.toByte() && head[3] == 0x75.toByte()
            else -> true
        }
    }
}
