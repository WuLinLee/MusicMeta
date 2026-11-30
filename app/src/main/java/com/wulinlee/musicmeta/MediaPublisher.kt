package com.wulinlee.musicmeta

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import androidx.documentfile.provider.DocumentFile
import java.io.File
import java.io.IOException

object MediaPublisher {
    internal fun mimeTypeForExtension(extension: String): String = when (extension.lowercase()) {
        "mp3" -> "audio/mpeg"
        "flac" -> "audio/flac"
        "m4a" -> "audio/mp4"
        "aac" -> "audio/aac"
        "ogg" -> "audio/ogg"
        "opus" -> "audio/opus"
        "wav" -> "audio/wav"
        "wma" -> "audio/x-ms-wma"
        else -> "application/octet-stream"
    }

    fun publish(
        context: Context,
        file: File,
        track: MusicTrack?,
        destinationTreeUri: Uri? = null,
        subfolderName: String? = null,
    ): Uri {
        val mime = mimeTypeForExtension(file.extension)

        if (destinationTreeUri != null) {
            return publishToSelectedFolder(context, file, destinationTreeUri, mime, subfolderName)
        }

        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, file.name)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, relativeMusicPath(subfolderName))
            put(MediaStore.MediaColumns.IS_PENDING, 1)
            if (track != null) {
                put(MediaStore.Audio.Media.TITLE, track.title)
                put(MediaStore.Audio.Media.ARTIST, track.artists)
                put(MediaStore.Audio.Media.ALBUM, track.album)
            }
        }
        val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: throw IOException("无法创建 Download 下载文件。")
        try {
            val output = context.contentResolver.openOutputStream(uri, "w") ?: throw IOException("无法写入音乐目录。")
            output.use { out -> file.inputStream().buffered().use { input -> input.copyTo(out) } }
            context.contentResolver.update(uri, ContentValues().apply {
                put(MediaStore.MediaColumns.IS_PENDING, 0)
            }, null, null)
            return uri
        } catch (e: Exception) {
            context.contentResolver.delete(uri, null, null)
            throw e
        }
    }

    private fun publishToSelectedFolder(
        context: Context,
        file: File,
        treeUri: Uri,
        mime: String,
        subfolderName: String?,
    ): Uri {
        val root = DocumentFile.fromTreeUri(context, treeUri)
            ?: throw IOException("无法打开所选保存目录，请重新选择。")
        if (!root.isDirectory || !root.canWrite()) {
            throw IOException("所选保存目录不可写，请重新选择一个可写文件夹。")
        }
        val directory = ensureSubfolder(root, subfolderName)

        var displayName = file.name
        if (directory.findFile(displayName) != null) {
            val base = file.nameWithoutExtension
            val extension = file.extension
            var suffix = 1
            do {
                displayName = if (extension.isBlank()) {
                    base + " (" + suffix + ")"
                } else {
                    base + " (" + suffix + ")." + extension
                }
                suffix++
                if (suffix > 1000 && directory.findFile(displayName) != null) {
                    throw IOException("目标文件夹中同名文件太多，无法安全命名。")
                }
            } while (directory.findFile(displayName) != null)
        }

        val created = directory.createFile(mime, displayName)
            ?: throw IOException("无法在所选文件夹中创建音乐文件。")
        try {
            val output = context.contentResolver.openOutputStream(created.uri, "w")
                ?: throw IOException("无法写入所选文件夹。")
            output.use { out -> file.inputStream().buffered().use { input -> input.copyTo(out) } }
            return created.uri
        } catch (error: Exception) {
            created.delete()
            throw IOException("保存到所选文件夹失败：" + (error.message ?: "未知错误"), error)
        }
    }

    fun publishText(
        context: Context,
        fileName: String,
        content: String,
        destinationTreeUri: Uri?,
        subfolderName: String? = null,
    ): Uri {
        val safeName = fileName.replace(Regex("[\\\\/:*?\"<>|]"), "_").take(180).ifBlank { "lyrics.lrc" }
        if (destinationTreeUri != null) {
            val root = DocumentFile.fromTreeUri(context, destinationTreeUri)
                ?: throw IOException("无法打开歌词保存目录。")
            if (!root.isDirectory || !root.canWrite()) throw IOException("歌词保存目录不可写。")
            val directory = ensureSubfolder(root, subfolderName)
            var targetName = safeName
            var suffix = 1
            while (directory.findFile(targetName) != null) {
                val base = safeName.substringBeforeLast('.', safeName)
                val ext = safeName.substringAfterLast('.', "")
                targetName = if (ext.isBlank()) "$base ($suffix)" else "$base ($suffix).$ext"
                suffix++
                if (suffix > 1000) throw IOException("歌词目录中同名文件过多。")
            }
            val created = directory.createFile("text/plain", targetName)
                ?: throw IOException("无法创建歌词文件。")
            try {
                context.contentResolver.openOutputStream(created.uri, "w")?.bufferedWriter(Charsets.UTF_8)?.use {
                    it.write(content)
                } ?: throw IOException("无法写入歌词文件。")
                return created.uri
            } catch (error: Exception) {
                created.delete()
                throw IOException("保存歌词失败：" + (error.message ?: "未知错误"), error)
            }
        }

        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, safeName)
            put(MediaStore.MediaColumns.MIME_TYPE, "text/plain")
            put(MediaStore.MediaColumns.RELATIVE_PATH, relativeMusicPath(subfolderName))
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = context.contentResolver.insert(MediaStore.Files.getContentUri("external"), values)
            ?: throw IOException("无法创建歌词文件。")
        try {
            context.contentResolver.openOutputStream(uri, "w")?.bufferedWriter(Charsets.UTF_8)?.use {
                it.write(content)
            } ?: throw IOException("无法写入歌词文件。")
            context.contentResolver.update(uri, ContentValues().apply {
                put(MediaStore.MediaColumns.IS_PENDING, 0)
            }, null, null)
            return uri
        } catch (error: Exception) {
            context.contentResolver.delete(uri, null, null)
            throw IOException("保存歌词失败：" + (error.message ?: "未知错误"), error)
        }
    }

    private fun ensureSubfolder(root: DocumentFile, folderName: String?): DocumentFile {
        if (folderName.isNullOrBlank()) return root
        val name = AudioFileNamer.sanitizeComponent(folderName)
        val existing = root.findFile(name)
        if (existing != null) {
            if (!existing.isDirectory || !existing.canWrite()) throw IOException("目标子文件夹不可写。")
            return existing
        }
        return root.createDirectory(name) ?: throw IOException("无法创建下载子文件夹：$name")
    }

    internal fun relativeMusicPath(folderName: String?): String {
        val parts = listOf("Download", "-07-MusicMeta") + listOfNotNull(
            folderName?.takeIf { it.isNotBlank() }?.let(AudioFileNamer::sanitizeComponent)
        )
        return parts.joinToString("/") + "/"
    }
}
