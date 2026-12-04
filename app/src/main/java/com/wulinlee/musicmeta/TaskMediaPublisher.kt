package com.wulinlee.musicmeta

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/**
 * Idempotent audio publication for durable tasks.
 *
 * MediaStore uses a deterministic hidden pending name and the persisted row URI. SAF uses a
 * deterministic staging document and renames it only after the bytes are fully copied. A retry
 * inspects the receipt/document state before creating anything new.
 */
internal object TaskMediaPublisher {
    suspend fun publishRecoverably(
        context: Context,
        file: File,
        track: MusicTrack?,
        destinationTreeUri: Uri?,
        subfolderName: String?,
        taskId: String,
        existingReceipt: DownloadTaskPublicationReceipt?,
        onReceipt: suspend (DownloadTaskPublicationReceipt) -> Unit,
    ): Uri = withContext(Dispatchers.IO) {
        if (!file.isFile || !file.canRead()) throw IOException("用于恢复发布的临时音频文件不存在或不可读。")
        val stagingName = stagingDisplayName(taskId, file.name)
        if (destinationTreeUri != null) {
            publishSaf(
                context, file, track, destinationTreeUri, subfolderName,
                stagingName, taskId, existingReceipt, onReceipt,
            )
        } else {
            publishMediaStore(
                context, file, track, subfolderName,
                stagingName, taskId, existingReceipt, onReceipt,
            )
        }
    }

    fun isCommitted(context: Context, receipt: DownloadTaskPublicationReceipt): Boolean {
        val uri = Uri.parse(receipt.persistedUri())
        return when (receipt.destinationKind) {
            DownloadTaskDestinationKind.MEDIA_STORE -> {
                val state = queryMediaStoreRow(context, uri)
                state != null && !state.isPending
            }
            DownloadTaskDestinationKind.SAF_TREE -> {
                DocumentFile.fromSingleUri(context, uri)?.exists() == true
            }
        }
    }

    fun deletePendingPublication(context: Context, receipt: DownloadTaskPublicationReceipt): Boolean {
        if (!receipt.isPending) return true
        val uri = Uri.parse(receipt.persistedUri())
        return runCatching {
            when (receipt.destinationKind) {
                DownloadTaskDestinationKind.MEDIA_STORE -> {
                    val row = queryMediaStoreRow(context, uri) ?: return@runCatching false
                    // Never delete a row which has already been made visible in MediaStore.
                    if (!row.isPending || row.displayName?.startsWith(".musicmeta-") != true) {
                        true
                    } else {
                        context.contentResolver.delete(uri, null, null) > 0 ||
                            queryMediaStoreRow(context, uri) == null
                    }
                }
                DownloadTaskDestinationKind.SAF_TREE -> {
                    val document = DocumentFile.fromSingleUri(context, uri)
                        ?: return@runCatching false
                    if (!document.exists()) {
                        true
                    } else if (document.name?.startsWith(".musicmeta-") != true) {
                        // A SAF rename may have completed just before the worker was stopped.
                        true
                    } else {
                        document.delete() || !document.exists()
                    }
                }
            }
        }.getOrDefault(false)
    }

    fun deleteUnreceiptedStaging(context: Context, submission: DownloadTaskSubmission): Boolean {
        val prefix = stagingPrefix(submission.taskId)
        return runCatching {
            when (submission.destination.kind) {
                DownloadTaskDestinationKind.MEDIA_STORE -> {
                    val collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI
                    val projection = arrayOf(
                        MediaStore.MediaColumns._ID,
                        MediaStore.MediaColumns.DISPLAY_NAME,
                    )
                    val cursor = context.contentResolver.query(
                        collection,
                        projection,
                        MediaStore.MediaColumns.DISPLAY_NAME + " LIKE ? AND " +
                            MediaStore.MediaColumns.IS_PENDING + "=1",
                        arrayOf(prefix + "%"),
                        null,
                    ) ?: return@runCatching false
                    val pendingUris = cursor.use {
                        buildList {
                            while (it.moveToNext()) {
                                val name = it.getString(it.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME))
                                if (name.startsWith(prefix)) {
                                    val id = it.getLong(it.getColumnIndexOrThrow(MediaStore.MediaColumns._ID))
                                    add(ContentUris.withAppendedId(collection, id))
                                }
                            }
                        }
                    }
                    pendingUris.all { uri ->
                        context.contentResolver.delete(uri, null, null) > 0 ||
                            queryMediaStoreRow(context, uri) == null
                    }
                }
                DownloadTaskDestinationKind.SAF_TREE -> {
                    val treeUri = submission.destination.persistedSafTreeUri()?.let(Uri::parse)
                        ?: return@runCatching false
                    val root = DocumentFile.fromTreeUri(context, treeUri)
                        ?: return@runCatching false
                    val folder = if (submission.subfolderName.isNullOrBlank()) {
                        root
                    } else {
                        root.findFile(AudioFileNamer.sanitizeComponent(submission.subfolderName))
                            ?: return@runCatching true
                    }
                    if (!folder.exists()) return@runCatching true
                    folder.listFiles()
                        .filter { it.name?.startsWith(prefix) == true }
                        .all { it.delete() || !it.exists() }
                }
            }
        }.getOrDefault(false)
    }

    internal fun stagingDisplayName(taskId: String, originalFileName: String): String {
        val prefix = stagingPrefix(taskId)
        val extension = originalFileName.substringAfterLast('.', "").takeIf { it.isNotBlank() }
        return if (extension == null) prefix else "$prefix$extension"
    }

    private fun stagingPrefix(taskId: String): String {
        val safeId = taskId.filter { it.isLetterOrDigit() || it == '-' }.take(80).ifBlank { "task" }
        return ".musicmeta-$safeId.pending."
    }

    private data class MediaStoreRow(
        val uri: Uri,
        val displayName: String?,
        val isPending: Boolean,
    )

    private fun queryMediaStoreRow(context: Context, uri: Uri): MediaStoreRow? {
        val projection = arrayOf(
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.IS_PENDING,
        )
        return context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
            if (!cursor.moveToFirst()) return@use null
            val nameIndex = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
            val pendingIndex = cursor.getColumnIndex(MediaStore.MediaColumns.IS_PENDING)
            MediaStoreRow(
                uri = uri,
                displayName = if (nameIndex >= 0) cursor.getString(nameIndex) else null,
                isPending = pendingIndex >= 0 && cursor.getInt(pendingIndex) != 0,
            )
        }
    }

    private fun findMediaStoreByName(context: Context, name: String): MediaStoreRow? {
        val collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.IS_PENDING,
        )
        return context.contentResolver.query(
            collection,
            projection,
            MediaStore.MediaColumns.DISPLAY_NAME + "=?",
            arrayOf(name),
            MediaStore.MediaColumns.DATE_ADDED + " DESC",
        )?.use { cursor ->
            if (!cursor.moveToFirst()) return@use null
            val id = cursor.getLong(cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID))
            val uri = ContentUris.withAppendedId(collection, id)
            val nameIndex = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
            val pendingIndex = cursor.getColumnIndex(MediaStore.MediaColumns.IS_PENDING)
            MediaStoreRow(
                uri = uri,
                displayName = if (nameIndex >= 0) cursor.getString(nameIndex) else null,
                isPending = pendingIndex >= 0 && cursor.getInt(pendingIndex) != 0,
            )
        }
    }

    private suspend fun publishMediaStore(
        context: Context,
        file: File,
        track: MusicTrack?,
        subfolderName: String?,
        stagingName: String,
        taskId: String,
        existingReceipt: DownloadTaskPublicationReceipt?,
        onReceipt: suspend (DownloadTaskPublicationReceipt) -> Unit,
    ): Uri {
        val resolver = context.contentResolver
        val receiptUri = existingReceipt
            ?.takeIf { it.destinationKind == DownloadTaskDestinationKind.MEDIA_STORE }
            ?.let { Uri.parse(it.persistedUri()) }
        if (existingReceipt != null && receiptUri == null) {
            throw IOException("发布回执目标类型与 MediaStore 不匹配。")
        }

        var row = receiptUri?.let { queryMediaStoreRow(context, it) }
        if (receiptUri != null && row == null) {
            row = findMediaStoreByName(context, stagingName)
                ?: throw IOException("MediaStore 发布回执已失效；为避免重复文件，停止自动发布。")
        }
        if (row == null) row = findMediaStoreByName(context, stagingName)

        if (row != null && !row.isPending) {
            onReceipt(DownloadTaskPublicationReceipt(
                DownloadTaskDestinationKind.MEDIA_STORE, row.uri.toString(), false,
            ))
            return row.uri
        }

        val target = row?.uri ?: run {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, stagingName)
                put(MediaStore.MediaColumns.MIME_TYPE, MediaPublisher.mimeTypeForExtension(file.extension))
                put(MediaStore.MediaColumns.RELATIVE_PATH, MediaPublisher.relativeMusicPath(subfolderName))
                put(MediaStore.MediaColumns.IS_PENDING, 1)
                if (track != null) {
                    put(MediaStore.Audio.Media.TITLE, track.title)
                    put(MediaStore.Audio.Media.ARTIST, track.artists)
                    put(MediaStore.Audio.Media.ALBUM, track.album)
                }
            }
            resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IOException("无法创建 MediaStore 暂存文件。")
        }

        onReceipt(DownloadTaskPublicationReceipt(
            DownloadTaskDestinationKind.MEDIA_STORE, target.toString(), true,
        ))
        val output = resolver.openOutputStream(target, "w")
            ?: throw IOException("无法打开 MediaStore 暂存文件。")
        output.use { out -> file.inputStream().buffered().use { input -> input.copyTo(out) } }

        val updated = resolver.update(
            target,
            ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, file.name)
                put(MediaStore.MediaColumns.IS_PENDING, 0)
            },
            null,
            null,
        )
        if (updated <= 0) throw IOException("无法将 MediaStore 暂存音频提交为可见文件。")
        onReceipt(DownloadTaskPublicationReceipt(
            DownloadTaskDestinationKind.MEDIA_STORE, target.toString(), false,
        ))
        return target
    }

    private suspend fun publishSaf(
        context: Context,
        file: File,
        track: MusicTrack?,
        treeUri: Uri,
        subfolderName: String?,
        stagingName: String,
        taskId: String,
        existingReceipt: DownloadTaskPublicationReceipt?,
        onReceipt: suspend (DownloadTaskPublicationReceipt) -> Unit,
    ): Uri {
        val root = DocumentFile.fromTreeUri(context, treeUri)
            ?: throw IOException("无法打开所选 SAF 保存目录。")
        if (!root.isDirectory || !root.canWrite()) throw IOException("所选 SAF 保存目录不可写。")
        val directory = ensureSubfolder(root, subfolderName)
        val receiptUri = existingReceipt
            ?.takeIf { it.destinationKind == DownloadTaskDestinationKind.SAF_TREE }
            ?.let { Uri.parse(it.persistedUri()) }
        if (existingReceipt != null && receiptUri == null) {
            throw IOException("发布回执目标类型与 SAF 不匹配。")
        }

        var document = receiptUri?.let { DocumentFile.fromSingleUri(context, it) }
        if (receiptUri != null && (document == null || !document.exists())) {
            document = directory.findFile(stagingName)
                ?: throw IOException("SAF 发布回执目标已失效；为避免重复文件，停止自动发布。")
        }
        if (document == null) document = directory.findFile(stagingName)

        if (document != null && document.name != stagingName) {
            // A process may have died after renameTo(finalName) and before persisting isPending=false.
            onReceipt(DownloadTaskPublicationReceipt(
                DownloadTaskDestinationKind.SAF_TREE, document.uri.toString(), false,
            ))
            return document.uri
        }

        val stagingDocument = document ?: directory.createFile(
            MediaPublisher.mimeTypeForExtension(file.extension),
            stagingName,
        ) ?: throw IOException("无法在 SAF 目录中创建暂存文件。")

        onReceipt(DownloadTaskPublicationReceipt(
            DownloadTaskDestinationKind.SAF_TREE, stagingDocument.uri.toString(), true,
        ))
        val output = context.contentResolver.openOutputStream(stagingDocument.uri, "w")
            ?: throw IOException("无法写入 SAF 暂存文件。")
        output.use { out -> file.inputStream().buffered().use { input -> input.copyTo(out) } }

        val finalName = uniqueDisplayName(directory, file.name, stagingDocument.uri)
        if (!stagingDocument.renameTo(finalName)) {
            throw IOException("SAF 文件提供方不支持安全重命名；暂存文件已保留，未创建第二份成品。")
        }
        val committed = directory.findFile(finalName)
            ?: DocumentFile.fromSingleUri(context, stagingDocument.uri)
            ?: throw IOException("SAF 暂存文件已重命名，但无法重新定位最终文件。")
        onReceipt(DownloadTaskPublicationReceipt(
            DownloadTaskDestinationKind.SAF_TREE, committed.uri.toString(), false,
        ))
        return committed.uri
    }

    private fun ensureSubfolder(root: DocumentFile, folderName: String?): DocumentFile {
        if (folderName.isNullOrBlank()) return root
        val name = AudioFileNamer.sanitizeComponent(folderName)
        val existing = root.findFile(name)
        if (existing != null) {
            if (!existing.isDirectory || !existing.canWrite()) throw IOException("目标 SAF 子文件夹不可写。")
            return existing
        }
        return root.createDirectory(name) ?: throw IOException("无法创建 SAF 子文件夹。")
    }

    private fun uniqueDisplayName(directory: DocumentFile, desired: String, currentUri: Uri): String {
        val extension = desired.substringAfterLast('.', "").takeIf { it.isNotBlank() }
        val base = if (extension == null) desired else desired.dropLast(extension.length + 1)
        var candidate = desired
        var suffix = 1
        while (true) {
            val existing = directory.findFile(candidate)
            if (existing == null || existing.uri == currentUri) return candidate
            candidate = if (extension == null) "$base ($suffix)" else "$base ($suffix).$extension"
            suffix++
            if (suffix > 1000) throw IOException("目标 SAF 文件夹中同名文件过多。")
        }
    }
}
