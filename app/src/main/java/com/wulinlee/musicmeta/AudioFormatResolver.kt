package com.wulinlee.musicmeta

/**
 * Resolves audio extensions without Android or file-system dependencies.
 *
 * The platform lookup is injected so Android's MimeTypeMap remains the fallback
 * for MIME types not handled by the explicit mappings below.
 */
internal object AudioFormatResolver {
    private val allowedExtensions = setOf("mp3", "flac", "m4a", "aac", "ogg", "opus", "wav", "wma")

    fun inferExtension(
        mime: String,
        platformMimeTypeLookup: (String) -> String?,
    ): String = when (mime.substringBefore(';').lowercase()) {
        "audio/mpeg", "audio/mp3" -> "mp3"
        "audio/flac", "audio/x-flac" -> "flac"
        "audio/mp4", "audio/x-m4a" -> "m4a"
        "audio/aac", "audio/aacp" -> "aac"
        "audio/ogg" -> "ogg"
        "audio/opus" -> "opus"
        "audio/wav", "audio/x-wav", "audio/wave" -> "wav"
        "audio/x-ms-wma" -> "wma"
        else -> platformMimeTypeLookup(mime)?.lowercase().orEmpty()
    }

    fun resolveExtension(filenameExtension: String, inferredExtension: String): String? {
        val extension = filenameExtension.lowercase()
        val inferred = inferredExtension.lowercase()
        return when {
            extension in allowedExtensions -> extension
            inferred in allowedExtensions -> inferred
            else -> null
        }
    }
}
