package com.wulinlee.musicmeta

import java.io.File
import java.io.IOException

/**
 * Validates a downloaded file against the selected quality and applies the user's file-naming
 * preference. This class does not download, tag, publish, or clean up the file.
 */
internal object DownloadedAudioPreparer {
    fun prepare(
        sourceFile: File,
        track: MusicTrack?,
        namingFormat: String,
        selectedQuality: String,
    ): File {
        val actualExtension = sourceFile.extension.lowercase()
        if (selectedQuality == "FLAC" && actualExtension != "flac") {
            throw IOException(
                "你选择的是无损 FLAC，但网站返回的文件是 " +
                    actualExtension.uppercase() +
                    "；应用不会偷偷转换格式，请切换音质或音源重试。",
            )
        }
        if (selectedQuality != "FLAC" && actualExtension != "mp3") {
            throw IOException(
                "你选择的是 " + selectedQuality + " MP3，但网站返回的是 " +
                    actualExtension.uppercase() +
                    " 文件；应用不会转换格式，请切换音质或音源重试。",
            )
        }
        return AudioFileNamer.renameForTrack(
            file = sourceFile,
            track = track,
            namingFormat = namingFormat,
            quality = selectedQuality,
        )
    }
}
