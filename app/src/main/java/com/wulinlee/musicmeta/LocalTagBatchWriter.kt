package com.wulinlee.musicmeta

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.util.UUID

internal enum class LocalTagBatchStatus { SUCCESS, SKIPPED, FAILED, CANCELED }

internal data class LocalTagBatchItemResult(
    val uri: Uri,
    val title: String,
    val status: LocalTagBatchStatus,
    val message: String,
    val recoveryPath: String? = null,
)

internal interface LocalTagBatchFileAccess {
    suspend fun copyOriginalToTemp(uri: Uri): File
    suspend fun readCoverBytes(uri: Uri): ByteArray?
    suspend fun replace(uri: Uri, source: File)
    suspend fun preserveRecoveryCopy(backup: File, originalName: String): File
    fun deleteTemporary(file: File)
}

/**
 * Edits a private copy first, then replaces the original URI only after metadata and tag writing
 * succeed. If the provider write fails after truncating the target, the saved backup is restored.
 */
internal fun interface LocalAudioTagFileWriter {
    suspend fun write(file: File, track: MusicTrack, assets: TrackAssets)
}

internal class LocalTagBatchWriter(
    private val metadataProvider: TrackAssetsDataSource,
    private val files: LocalTagBatchFileAccess,
    private val tagWriter: LocalAudioTagFileWriter = LocalAudioTagFileWriter { file, track, assets ->
        withContext(Dispatchers.IO) {
            AudioTagWriter.write(
                file = file,
                track = track,
                assets = assets,
                lyrics = assets.bilingualLyrics,
                includeCover = true,
            )
        }
    },
) {
    suspend fun write(track: LocalAudioTrack): LocalTagBatchItemResult {
        val uri = track.uri
        val title = track.title.ifBlank { uri.lastPathSegment.orEmpty() }
        var backup: File? = null
        var working: File? = null
        var recovery: File? = null

        try {
            val tagTrack = MusicTrack(
                id = 0L,
                title = track.title,
                artists = track.artist,
                album = track.album,
                coverUrl = track.coverUri,
                durationMs = track.durationMs,
            )
            var assets = metadataProvider.fetchAssets(tagTrack)
            if (assets.coverBytes?.isNotEmpty() != true && track.coverUri.isNotBlank()) {
                val localCover = runCatching { files.readCoverBytes(Uri.parse(track.coverUri)) }.getOrNull()
                if (!localCover?.isNotEmpty() != true) {
                    assets = assets.copy(
                        coverBytes = localCover,
                        coverMimeType = assets.coverMimeType ?: "image/jpeg",
                    )
                }
            }

            backup = files.copyOriginalToTemp(uri)
            working = files.copyOriginalToTemp(uri)

            tagWriter.write(working!!, tagTrack, assets)
            currentCoroutineContext().ensureActive()

            // Do not interrupt a file replacement halfway through. Cancellation is observed
            // between files; replacement failure triggers a best-effort rollback from the backup.
            try {
                withContext(NonCancellable + Dispatchers.IO) {
                    files.replace(uri, working!!)
                }
            } catch (writeError: Exception) {
                val backupFile = backup
                if (backupFile != null) {
                    try {
                        withContext(NonCancellable + Dispatchers.IO) {
                            files.replace(uri, backupFile)
                        }
                    } catch (restoreError: Exception) {
                        recovery = withContext(NonCancellable + Dispatchers.IO) {
                            files.preserveRecoveryCopy(backupFile, title)
                        }
                        throw IOException(
                            "标签写入失败，且自动恢复失败。原文件备份已保留：${recovery?.absolutePath}",
                            restoreError,
                        )
                    }
                }
                throw writeError
            }

            return LocalTagBatchItemResult(
                uri = uri,
                title = title,
                status = LocalTagBatchStatus.SUCCESS,
                message = buildString {
                    append("已更新嵌入式标签")
                    if (!assets.coverBytes?.isNotEmpty() != true) append("、封面")
                    if (assets.bilingualLyrics.isNotBlank()) append("、歌词")
                },
            )
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            return LocalTagBatchItemResult(
                uri = uri,
                title = title,
                status = LocalTagBatchStatus.FAILED,
                message = error.message?.takeIf { it.isNotBlank() } ?: "标签补全失败。",
                recoveryPath = recovery?.absolutePath,
            )
        } finally {
            working?.let(files::deleteTemporary)
            backup?.takeIf { it != recovery }?.let(files::deleteTemporary)
        }
    }
}

internal class AndroidLocalTagBatchFileAccess(
    private val context: Context,
) : LocalTagBatchFileAccess {
    override suspend fun copyOriginalToTemp(uri: Uri): File = withContext(Dispatchers.IO) {
        val sourceSize = runCatching {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length }
        }.getOrNull() ?: -1L
        if (sourceSize > MAX_AUDIO_BYTES) {
            throw IOException("音频文件超过 256 MB 安全处理上限，已跳过。")
        }

        val displayName = displayName(uri)
        val extension = displayName.substringAfterLast('.', "mp3")
            .takeIf { it.matches(Regex("[A-Za-z0-9]{2,6}")) } ?: "mp3"
        val directory = File(context.cacheDir, "local-tag-batch").apply { mkdirs() }
        val target = File.createTempFile("musicmeta-tag-", ".$extension", directory)
        try {
            openInput(uri).use { input ->
                FileOutputStream(target).use { output ->
                    val buffer = ByteArray(COPY_BUFFER_BYTES)
                    var total = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        total += read
                        if (total > MAX_AUDIO_BYTES) {
                            throw IOException("音频文件超过 256 MB 安全处理上限，已跳过。")
                        }
                        output.write(buffer, 0, read)
                    }
                    output.fd.sync()
                }
            }
            target
        } catch (error: Exception) {
            target.delete()
            throw error
        }
    }

    override suspend fun readCoverBytes(uri: Uri): ByteArray? = withContext(Dispatchers.IO) {
        val length = runCatching {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length }
        }.getOrNull() ?: -1L
        if (length > MAX_COVER_BYTES) return@withContext null
        runCatching {
            openInput(uri).use { input ->
                val output = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(8 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    if (output.size() + read > MAX_COVER_BYTES) return@use null
                    output.write(buffer, 0, read)
                }
                output.toByteArray()
            }
        }.getOrNull()
    }

    override suspend fun replace(uri: Uri, source: File) = withContext(Dispatchers.IO) {
        when (uri.scheme?.lowercase()) {
            "file" -> {
                val target = uri.path?.let(::File) ?: throw IOException("本地文件路径无效。")
                if (!target.isFile || !target.canWrite()) throw IOException("本地文件不可写。")
                FileInputStream(source).use { input ->
                    FileOutputStream(target, false).use { output ->
                        input.copyTo(output, COPY_BUFFER_BYTES)
                        output.fd.sync()
                    }
                }
            }
            "content" -> {
                val output = context.contentResolver.openOutputStream(uri, "rwt")
                    ?: throw IOException("系统未授予该音频文件写入权限。")
                output.use { out ->
                    FileInputStream(source).use { input -> input.copyTo(out, COPY_BUFFER_BYTES) }
                    out.flush()
                }
            }
            else -> throw IOException("不支持写入此类本地文件 URI。")
        }
    }

    override suspend fun preserveRecoveryCopy(backup: File, originalName: String): File = withContext(Dispatchers.IO) {
        val directory = File(context.filesDir, "local-tag-recovery").apply { mkdirs() }
        val safeName = originalName.replace(Regex("[\\\\/:*?\"<>|]"), "_").take(80).ifBlank { "audio" }
        val recovery = File(directory, safeName + "-" + UUID.randomUUID().toString().take(8) + ".bak")
        backup.copyTo(recovery, overwrite = false)
        recovery
    }

    override fun deleteTemporary(file: File) {
        runCatching { file.delete() }
    }

    private fun openInput(uri: Uri) = when (uri.scheme?.lowercase()) {
        "file" -> {
            val path = uri.path ?: throw IOException("本地文件路径无效。")
            FileInputStream(File(path))
        }
        "content" -> context.contentResolver.openInputStream(uri)
            ?: throw IOException("无法读取所选音频文件。")
        else -> throw IOException("不支持读取此类本地文件 URI。")
    }

    private fun displayName(uri: Uri): String {
        val fromProvider = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
        }.getOrNull()
        return fromProvider?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringAfterLast(':')?.takeIf { it.isNotBlank() }
            ?: "local-track.mp3"
    }

    private companion object {
        const val MAX_AUDIO_BYTES = 256L * 1024L * 1024L
        const val MAX_COVER_BYTES = 12 * 1024 * 1024
        const val COPY_BUFFER_BYTES = 32 * 1024
    }
}
