package com.wulinlee.musicmeta

import java.io.File
import java.io.IOException

object AudioFileNamer {
    /** Rename the downloaded file to the selected title/artist format without changing audio data. */
    fun renameForTrack(
        file: File,
        track: MusicTrack?,
        namingFormat: String = "song_artist",
        quality: String = "320k",
    ): File {
        if (track == null || namingFormat == "source_original") return file
        val qualityLabel = when (quality) {
            "FLAC" -> "FLAC"
            "128k" -> "128k"
            else -> "320k"
        }
        val rawBase = when (namingFormat) {
            "song_title" -> track.title
            "artist_song" -> "${track.artists} - ${track.title}"
            "song_artist_quality" -> "${track.title} - ${track.artists} [${qualityLabel}]"
            "artist_song_quality" -> "${track.artists} - ${track.title} [${qualityLabel}]"
            else -> "${track.title} - ${track.artists}"
        }
        val safeBase = sanitizeComponent(rawBase)
        val extension = file.extension.lowercase()
        var target = File(file.parentFile, safeBase + "." + extension)
        var suffix = 1
        while (target.exists() && target.absolutePath != file.absolutePath) {
            target = File(file.parentFile, safeBase + " (" + suffix + ")." + extension)
            suffix++
            if (suffix > 1000) throw IOException("同名歌曲文件太多，无法安全命名。")
        }
        if (target.absolutePath == file.absolutePath) return file
        if (!file.renameTo(target)) {
            try {
                file.inputStream().buffered().use { input ->
                    target.outputStream().buffered().use { output -> input.copyTo(output) }
                }
                if (!target.isFile || target.length() != file.length()) {
                    target.delete()
                    throw IOException("无法将音频重命名为歌曲名称。")
                }
                file.delete()
            } catch (error: Exception) {
                target.delete()
                throw IOException("无法将音频重命名为歌曲名称：" + (error.message ?: "未知错误"), error)
            }
        }
        return target
    }

    fun sanitizeComponent(name: String): String = name
        .replace(Regex("[\\\\/:*?\"<>|]"), "_")
        .replace(Regex("\\s+"), " ")
        .trim()
        .trim('.')
        .take(150)
        .ifBlank { "music" }
}
