package com.wulinlee.musicmeta

import java.io.File
import java.io.IOException
import java.io.InputStream

/**
 * Writes a downloaded audio stream to its temporary file and validates it.
 * Network response creation and MIME / filename selection stay with AudioDownloader.
 */
internal object AudioDownloadFileWriter {
    fun write(
        inputStreamProvider: () -> InputStream,
        targetFile: File,
        extension: String,
        maxAudioBytes: Long,
    ): File {
        try {
            inputStreamProvider().use { input ->
                targetFile.outputStream().buffered().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var totalBytes = 0L
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        totalBytes += count
                        if (totalBytes > maxAudioBytes) {
                            throw IOException("文件大于 1.5 GB，已停止下载。")
                        }
                        output.write(buffer, 0, count)
                    }
                }
            }
            if (!targetFile.isFile || targetFile.length() == 0L) {
                throw IOException("下载到的音频文件为空。")
            }
            if (!hasAudioSignature(targetFile, extension)) {
                throw IOException("下载站返回的内容不是有效的 ${extension.uppercase()} 音频（文件头校验失败）。请重试或切换音源，避免保存无法播放的文件。")
            }
            return targetFile
        } catch (error: Exception) {
            targetFile.delete()
            throw error
        }
    }

    private fun hasAudioSignature(file: File, extension: String): Boolean {
        val head = ByteArray(16)
        val count = file.inputStream().use { it.read(head) }
        return AudioFileSignature.matches(head, count, extension)
    }
}
