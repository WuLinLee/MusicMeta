package com.wulinlee.musicmeta

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import java.io.File

internal data class DownloadWorkflowRequest(
    val url: String,
    val userAgent: String,
    val disposition: String?,
    val mimeTypeHint: String?,
    val referer: String,
    val cookie: String?,
    val fallbackUserAgent: String,
    val track: MusicTrack?,
    val sourceSong: FlacSiteSong?,
    val namingFormat: String,
    val selectedQuality: String,
    val writeAudioTags: Boolean,
    val downloadLyrics: Boolean,
    val saveWordByWordLyrics: Boolean,
    val saveTranslatedLyrics: Boolean,
    val saveRomanizationLyrics: Boolean,
    val folderRule: String,
    val playlist: PublicPlaylist?,
    val destinationTreeUri: Uri?,
    val resolvedSubfolderName: String? = null,
    val onTaskStage: suspend (DownloadTaskStage) -> Unit = {},
    val onTemporaryFile: suspend (DownloadTaskTemporaryFileKind, File) -> Unit = { _, _ -> },
    val publicationTaskId: String? = null,
    val existingPublicationReceipt: DownloadTaskPublicationReceipt? = null,
    val onPublicationReceipt: suspend (DownloadTaskPublicationReceipt) -> Unit = {},
    val preservePreparedFileOnPublicationCancellation: Boolean = false,
)

internal data class DownloadWorkflowResult(
    val outputFileName: String,
    val subfolderName: String?,
    val track: MusicTrack?,
    val writeAudioTags: Boolean,
    val coverAvailable: Boolean,
    val tagWriteSucceeded: Boolean,
    val lyricSummary: String,
    val sidecarLyricsAttempted: Boolean,
    val sidecarWriteSucceeded: Boolean,
)

internal interface DownloadWorkflowDataSource {
    suspend fun downloadAudio(
        url: String,
        userAgent: String,
        cookie: String?,
        disposition: String?,
        mimeTypeHint: String?,
        referer: String,
    ): File

    suspend fun prepareAudio(
        sourceFile: File,
        track: MusicTrack?,
        namingFormat: String,
        selectedQuality: String,
    ): File

    suspend fun writeAudioTags(
        outputFile: File,
        track: MusicTrack,
        assets: TrackAssets,
        lyrics: String,
    )

    suspend fun publishAudio(
        outputFile: File,
        track: MusicTrack?,
        destinationTreeUri: Uri?,
        subfolderName: String?,
    )

    suspend fun publishLyrics(
        fileName: String,
        content: String,
        destinationTreeUri: Uri?,
        subfolderName: String?,
    )

    suspend fun deleteTemporaryFile(file: File)
}

internal interface RecoverableDownloadWorkflowDataSource : DownloadWorkflowDataSource {
    suspend fun publishAudioRecoverably(
        outputFile: File,
        track: MusicTrack?,
        destinationTreeUri: Uri?,
        subfolderName: String?,
        taskId: String,
        existingReceipt: DownloadTaskPublicationReceipt?,
        onReceipt: suspend (DownloadTaskPublicationReceipt) -> Unit,
    ): Uri
}

internal interface DownloadWorkflow {
    suspend fun execute(
        request: DownloadWorkflowRequest,
        onProgress: (String) -> Unit,
        onMetadataError: (Exception) -> Unit,
    ): DownloadWorkflowResult
}

/**
 * Owns the complete download/save use case while keeping Android file / MediaStore / SAF
 * operations behind DownloadWorkflowDataSource.
 *
 * Metadata and source-lyrics failures remain best effort; audio download, format validation and
 * audio publication remain fatal. Temporary files are cleaned on success, failure and cancel.
 */
internal class DownloadCoordinator(
    private val dataSource: DownloadWorkflowDataSource,
    private val metadataRepository: DownloadMetadataRepository,
) : DownloadWorkflow {
    override suspend fun execute(
        request: DownloadWorkflowRequest,
        onProgress: (String) -> Unit,
        onMetadataError: (Exception) -> Unit,
    ): DownloadWorkflowResult {
        var downloadedFile: File? = null
        var outputFile: File? = null
        var activeStage: DownloadTaskStage? = null
        var cancelledDuringPublication = false

        try {
            request.onTaskStage(DownloadTaskStage.DOWNLOADING)
            activeStage = DownloadTaskStage.DOWNLOADING
            onProgress("正在下载 " + (request.track?.title ?: "音频") + "……")
            val sourceFile = dataSource.downloadAudio(
                url = request.url,
                userAgent = request.userAgent,
                cookie = request.cookie,
                disposition = request.disposition,
                mimeTypeHint = request.mimeTypeHint,
                referer = request.referer,
            )
            downloadedFile = sourceFile
            request.onTemporaryFile(DownloadTaskTemporaryFileKind.INCOMING_AUDIO, sourceFile)

            onProgress("下载完成，正在核对所选音质并写入歌曲信息……")
            val preparedFile = dataSource.prepareAudio(
                sourceFile = sourceFile,
                track = request.track,
                namingFormat = request.namingFormat,
                selectedQuality = request.selectedQuality,
            )
            outputFile = preparedFile
            request.onTemporaryFile(DownloadTaskTemporaryFileKind.PREPARED_AUDIO, preparedFile)
            request.onTaskStage(DownloadTaskStage.TAGGING)
            activeStage = DownloadTaskStage.TAGGING

            var coverAvailable = false
            var lyricSummary = "未匹配歌单歌曲"
            var tagWriteSucceeded = true
            var sidecarLyrics = ""
            var sidecarWriteSucceeded = true

            val track = request.track
            if (track != null) {
                onProgress("正在获取《" + track.title + "》的封面和歌词……")
                val metadataResult = metadataRepository.fetchGeneralAssets(track)
                metadataResult.metadataError?.let(onMetadataError)

                val safeAssets = metadataRepository.mergeSelectedSourceLyrics(
                    metadataAssets = metadataResult.assets,
                    sourceSong = request.sourceSong,
                    cookie = request.cookie,
                    userAgent = request.fallbackUserAgent,
                )
                val lyricsComposition = DownloadLyricsComposer.compose(
                    assets = safeAssets,
                    saveWordByWordLyrics = request.saveWordByWordLyrics,
                    saveTranslatedLyrics = request.saveTranslatedLyrics,
                    saveRomanizationLyrics = request.saveRomanizationLyrics,
                )
                val chosenLyrics = lyricsComposition.chosenLyrics
                // The body is stored as-is: no app-added [ti:], [ar:] or [al:] labels.
                sidecarLyrics = chosenLyrics
                coverAvailable = request.writeAudioTags &&
                    safeAssets.coverBytes != null &&
                    safeAssets.coverBytes.isNotEmpty()
                lyricSummary = when {
                    chosenLyrics.isBlank() -> "暂无歌词"
                    request.downloadLyrics -> "歌词已准备保存为 .lrc"
                    lyricsComposition.translationIncluded -> "原文及可用翻译"
                    else -> "已找到歌词"
                }

                if (request.writeAudioTags) {
                    tagWriteSucceeded = try {
                        dataSource.writeAudioTags(
                            outputFile = preparedFile,
                            track = track,
                            assets = safeAssets,
                            lyrics = chosenLyrics,
                        )
                        true
                    } catch (error: CancellationException) {
                        throw error
                    } catch (_: Exception) {
                        false
                    }
                }
            }

            val subfolderName = request.resolvedSubfolderName ?: DownloadFolderResolver.resolve(
                rule = request.folderRule,
                playlist = request.playlist,
                track = track,
            )
            request.onTaskStage(DownloadTaskStage.PUBLISHING)
            activeStage = DownloadTaskStage.PUBLISHING
            onProgress("正在保存到手机音乐库……")
            if (request.publicationTaskId != null && dataSource is RecoverableDownloadWorkflowDataSource) {
                dataSource.publishAudioRecoverably(
                    outputFile = preparedFile,
                    track = track,
                    destinationTreeUri = request.destinationTreeUri,
                    subfolderName = subfolderName,
                    taskId = request.publicationTaskId,
                    existingReceipt = request.existingPublicationReceipt,
                    onReceipt = request.onPublicationReceipt,
                )
            } else {
                dataSource.publishAudio(
                    outputFile = preparedFile,
                    track = track,
                    destinationTreeUri = request.destinationTreeUri,
                    subfolderName = subfolderName,
                )
            }

            val sidecarLyricsAttempted = request.downloadLyrics &&
                sidecarLyrics.isNotBlank() &&
                track != null
            if (sidecarLyricsAttempted) {
                sidecarWriteSucceeded = try {
                    dataSource.publishLyrics(
                        fileName = preparedFile.nameWithoutExtension + ".lrc",
                        content = sidecarLyrics,
                        destinationTreeUri = request.destinationTreeUri,
                        subfolderName = subfolderName,
                    )
                    true
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    false
                }
            }

            return DownloadWorkflowResult(
                outputFileName = preparedFile.name,
                subfolderName = subfolderName,
                track = track,
                writeAudioTags = request.writeAudioTags,
                coverAvailable = coverAvailable,
                tagWriteSucceeded = tagWriteSucceeded,
                lyricSummary = lyricSummary,
                sidecarLyricsAttempted = sidecarLyricsAttempted,
                sidecarWriteSucceeded = sidecarWriteSucceeded,
            )
        } catch (cancelled: CancellationException) {
            cancelledDuringPublication = activeStage == DownloadTaskStage.PUBLISHING
            throw cancelled
        } finally {
            withContext(NonCancellable) {
                val keepPrepared = request.preservePreparedFileOnPublicationCancellation &&
                    cancelledDuringPublication && activeStage == DownloadTaskStage.PUBLISHING
                val temporaryFiles = if (keepPrepared) {
                    listOfNotNull(downloadedFile)
                } else {
                    listOfNotNull(outputFile, downloadedFile)
                }
                temporaryFiles.distinctBy { it.absolutePath }
                    .forEach { file -> runCatching { dataSource.deleteTemporaryFile(file) } }
            }
        }
    }
}

/** Android adapter for the existing downloader, tag writer and MediaStore / SAF publisher. */
internal class AndroidDownloadWorkflowDataSource(
    context: Context,
) : RecoverableDownloadWorkflowDataSource {
    private val applicationContext = context.applicationContext

    override suspend fun downloadAudio(
        url: String,
        userAgent: String,
        cookie: String?,
        disposition: String?,
        mimeTypeHint: String?,
        referer: String,
    ): File = withContext(Dispatchers.IO) {
        AudioDownloader.download(
            context = applicationContext,
            url = url,
            userAgent = userAgent,
            cookie = cookie,
            disposition = disposition,
            mimeTypeHint = mimeTypeHint,
            referer = referer,
        )
    }

    override suspend fun prepareAudio(
        sourceFile: File,
        track: MusicTrack?,
        namingFormat: String,
        selectedQuality: String,
    ): File = withContext(Dispatchers.IO) {
        DownloadedAudioPreparer.prepare(
            sourceFile = sourceFile,
            track = track,
            namingFormat = namingFormat,
            selectedQuality = selectedQuality,
        )
    }

    override suspend fun writeAudioTags(
        outputFile: File,
        track: MusicTrack,
        assets: TrackAssets,
        lyrics: String,
    ) {
        withContext(Dispatchers.IO) {
            AudioTagWriter.write(
                file = outputFile,
                track = track,
                assets = assets,
                lyrics = lyrics,
                includeCover = true,
            )
        }
    }

    override suspend fun publishAudio(
        outputFile: File,
        track: MusicTrack?,
        destinationTreeUri: Uri?,
        subfolderName: String?,
    ) {
        withContext(Dispatchers.IO) {
            MediaPublisher.publish(
                context = applicationContext,
                file = outputFile,
                track = track,
                destinationTreeUri = destinationTreeUri,
                subfolderName = subfolderName,
            )
        }
    }

    override suspend fun publishAudioRecoverably(
        outputFile: File,
        track: MusicTrack?,
        destinationTreeUri: Uri?,
        subfolderName: String?,
        taskId: String,
        existingReceipt: DownloadTaskPublicationReceipt?,
        onReceipt: suspend (DownloadTaskPublicationReceipt) -> Unit,
    ): Uri = TaskMediaPublisher.publishRecoverably(
        context = applicationContext,
        file = outputFile,
        track = track,
        destinationTreeUri = destinationTreeUri,
        subfolderName = subfolderName,
        taskId = taskId,
        existingReceipt = existingReceipt,
        onReceipt = onReceipt,
    )

    override suspend fun publishLyrics(
        fileName: String,
        content: String,
        destinationTreeUri: Uri?,
        subfolderName: String?,
    ) {
        withContext(Dispatchers.IO) {
            MediaPublisher.publishText(
                context = applicationContext,
                fileName = fileName,
                content = content,
                destinationTreeUri = destinationTreeUri,
                subfolderName = subfolderName,
            )
        }
    }

    override suspend fun deleteTemporaryFile(file: File) {
        withContext(Dispatchers.IO) {
            file.delete()
        }
    }
}
