package com.wulinlee.musicmeta

import android.Manifest
import android.app.ActivityManager
import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.webkit.CookieManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.BackoffPolicy
import androidx.work.Configuration
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

/** WorkManager is initialized explicitly because its Startup initializer is removed. */
class MusicMetaApplication : Application(), Configuration.Provider {
    internal val playerConnection: PlayerConnection by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        PlayerConnection(this)
    }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setMinimumLoggingLevel(android.util.Log.INFO).build()

    override fun onCreate() {
        super.onCreate()
        // PR #75 deliberately removed WorkManager's App Startup initializer, so initialize once here.
        WorkManager.initialize(this, workManagerConfiguration)
        DownloadOrphanCleanupScheduler.schedule(this)
    }
}

internal class WorkManagerDownloadScheduler(
    context: Context,
) : DownloadScheduler {
    private val manager = WorkManager.getInstance(context.applicationContext)

    override suspend fun enqueue(submission: DownloadTaskSubmission): String = withContext(Dispatchers.IO) {
        val request = OneTimeWorkRequestBuilder<DownloadTaskWorker>()
            .setInputData(workDataOf(DownloadTaskWorker.KEY_TASK_ID to submission.taskId))
            .setConstraints(
                Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build(),
            )
            .setBackoffCriteria(
                BackoffPolicy.EXPONENTIAL,
                DownloadRetryPolicy.INITIAL_BACKOFF_MILLIS,
                TimeUnit.MILLISECONDS,
            )
            .addTag(DownloadTaskWorker.tagFor(submission.taskId))
            .build()
        if (submission.batchId.isNullOrBlank()) {
            manager.enqueueUniqueWork(
                "musicmeta-download-${submission.taskId}", ExistingWorkPolicy.KEEP, request,
            ).result.get()
        } else {
            manager.beginUniqueWork(
                "musicmeta-batch-${submission.batchId}", ExistingWorkPolicy.APPEND_OR_REPLACE, request,
            ).enqueue().result.get()
        }
        request.id.toString()
    }

    override suspend fun cancel(taskId: String) {
        withContext(Dispatchers.IO) {
            manager.cancelAllWorkByTag(DownloadTaskWorker.tagFor(taskId)).result.get()
        }
    }

    override suspend fun cancelBatch(batchId: String): Int {
        withContext(Dispatchers.IO) {
            manager.cancelUniqueWork("musicmeta-batch-$batchId").result.get()
        }
        return 1
    }
}

/** WorkRequest Data contains taskId only; secrets and time-limited provider URLs stay in memory. */
class DownloadTaskWorker(
    appContext: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {
    override suspend fun doWork(): Result {
        val taskId = inputData.getString(KEY_TASK_ID)
            ?: return Result.failure(workDataOf("reason" to "missing_task_id"))
        if (inputData.keyValueMap.keys != setOf(KEY_TASK_ID)) {
            return Result.failure(workDataOf("reason" to "unexpected_work_input"))
        }
        val store = SqliteDownloadTaskStore(applicationContext)
        val initial = store.get(taskId) ?: return Result.failure(workDataOf("reason" to "task_not_found"))
        if (initial.stage == DownloadTaskStage.COMPLETED) return Result.success()
        if (initial.stage.isTerminal) return Result.failure()

        try {
            setForeground(foregroundInfo(initial.submission.track?.title.orEmpty()))
            if (initial.stage == DownloadTaskStage.PUBLISHING) {
                resumePublication(store, initial)
            } else {
                DownloadTaskWorkerEngine.execute(applicationContext, store, initial)
            }
            store.get(taskId)
                ?.takeIf { it.stage == DownloadTaskStage.COMPLETED }
                ?.let(::showCompletionNotification)
            return Result.success()
        } catch (cancelled: CancellationException) {
            val current = store.get(taskId)
            // A WorkManager/system stop during publication must retain the prepared file and receipt.
            if (current?.stage != DownloadTaskStage.PUBLISHING) cleanupTemporaryFiles(store, taskId)
            throw cancelled
        } catch (error: Exception) {
            cleanupTemporaryFiles(store, taskId)
            val category = classify(error)
            val before = store.get(taskId)
            val retries = if (category.isRetryable) {
                store.recordRetry(taskId, category, System.currentTimeMillis())
            } else null
            val canRetry = before != null &&
                DownloadRetryPolicy.shouldRetry(category, before.retryCount) &&
                retries != null
            if (canRetry) return Result.retry()
            store.markFailed(taskId, category, System.currentTimeMillis())
            return Result.failure(workDataOf("error_category" to category.name))
        }
    }

    private suspend fun resumePublication(store: DownloadTaskStore, record: DownloadTaskRecord) {
        val taskId = record.submission.taskId
        val receipt = record.publicationReceipt
        if (receipt != null && !receipt.isPending) {
            if (!TaskMediaPublisher.isCommitted(applicationContext, receipt)) {
                throw IOException("已记录的发布回执目标不再存在；为避免重复写入，停止自动恢复。")
            }
            store.savePrivateTemporaryPaths(taskId, null, null, System.currentTimeMillis())
            if (!store.transitionStage(taskId, DownloadTaskStage.PUBLISHING, DownloadTaskStage.COMPLETED, System.currentTimeMillis())) {
                throw IOException("无法完成已发布任务的终态更新。")
            }
            return
        }

        val preparedPath = record.preparedAudioPath
            ?: throw IOException("发布中断后找不到已准备好的音频临时文件。")
        val root = File(applicationContext.cacheDir, "incoming-audio").canonicalFile
        val preparedFile = File(preparedPath).canonicalFile
        if (!preparedFile.path.startsWith(root.path + File.separator) || !preparedFile.isFile) {
            throw IOException("发布恢复文件不在应用私有临时目录或已丢失。")
        }
        val track = record.submission.track?.let {
            MusicTrack(it.id, it.title, it.artists, it.album, it.coverUrl, it.durationMs)
        }
        val treeUri = record.submission.destination.persistedSafTreeUri()?.let(android.net.Uri::parse)
        TaskMediaPublisher.publishRecoverably(
            context = applicationContext,
            file = preparedFile,
            track = track,
            destinationTreeUri = treeUri,
            subfolderName = record.submission.subfolderName,
            taskId = taskId,
            existingReceipt = receipt,
            onReceipt = { nextReceipt ->
                if (!store.savePublicationReceipt(taskId, nextReceipt, System.currentTimeMillis())) {
                    throw IOException("无法持久化发布回执。")
                }
            },
        )
        store.savePrivateTemporaryPaths(taskId, null, null, System.currentTimeMillis())
        if (!store.transitionStage(taskId, DownloadTaskStage.PUBLISHING, DownloadTaskStage.COMPLETED, System.currentTimeMillis())) {
            throw IOException("无法将恢复发布任务标记为完成。")
        }
    }

    private suspend fun cleanupTemporaryFiles(store: DownloadTaskStore, taskId: String) {
        val record = store.get(taskId) ?: return
        val root = File(applicationContext.cacheDir, "incoming-audio").canonicalFile
        listOfNotNull(record.incomingAudioPath, record.preparedAudioPath).distinct().forEach { path ->
            runCatching {
                val file = File(path).canonicalFile
                if (file.path.startsWith(root.path + File.separator)) file.delete()
            }
        }
        store.savePrivateTemporaryPaths(taskId, null, null, System.currentTimeMillis())
    }

    private fun showCompletionNotification(record: DownloadTaskRecord) {
        val processInfo = ActivityManager.RunningAppProcessInfo()
        ActivityManager.getMyMemoryState(processInfo)
        val appIsForeground = processInfo.importance <=
            ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
        val notificationManager = NotificationManagerCompat.from(applicationContext)
        val notificationsEnabled = notificationManager.areNotificationsEnabled()
        val notificationPermissionGranted = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        if (!shouldShowDownloadCompletionNotification(
                appIsForeground = appIsForeground,
                notificationsEnabled = notificationsEnabled,
                notificationPermissionGranted = notificationPermissionGranted,
            )
        ) return

        val channelManager = applicationContext.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            channelManager.createNotificationChannel(
                NotificationChannel(COMPLETED_CHANNEL_ID, "下载完成", NotificationManager.IMPORTANCE_DEFAULT),
            )
        }
        val title = record.submission.track?.title?.ifBlank { null }
            ?: record.submission.source?.searchTitle?.ifBlank { null }
            ?: "歌曲"
        val message = "《$title》已保存至${downloadTaskSavedLocation(record.submission)}。"
        val notification = NotificationCompat.Builder(applicationContext, COMPLETED_CHANNEL_ID)
            .setSmallIcon(R.mipmap.musicmeta_icon)
            .setContentTitle("下载完成")
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setAutoCancel(true)
            .setOngoing(false)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .build()
        notificationManager.notify(downloadCompletionNotificationId(record.submission.taskId), notification)
    }

    private fun foregroundInfo(title: String): ForegroundInfo {
        val manager = applicationContext.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "后台下载", NotificationManager.IMPORTANCE_LOW),
            )
        }
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.mipmap.musicmeta_icon)
            .setContentTitle("音笺正在下载")
            .setContentText(title.ifBlank { "正在处理下载任务" })
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(0, 0, true)
            .build()
        return ForegroundInfo(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
    }

    private fun classify(error: Throwable): DownloadTaskErrorCategory {
        val message = generateSequence(error) { it.cause }.mapNotNull { it.message }.joinToString(" ")
        return when {
            generateSequence(error) { it.cause }.any { it is SocketTimeoutException } ->
                DownloadTaskErrorCategory.NETWORK_TIMEOUT
            generateSequence(error) { it.cause }.any { it is UnknownHostException || it is ConnectException } ->
                DownloadTaskErrorCategory.NETWORK_UNAVAILABLE
            Regex("HTTP\\s+5\\d{2}", RegexOption.IGNORE_CASE).containsMatchIn(message) ->
                DownloadTaskErrorCategory.HTTP_SERVER_ERROR
            Regex("HTTP\\s+429", RegexOption.IGNORE_CASE).containsMatchIn(message) ->
                DownloadTaskErrorCategory.HTTP_TOO_MANY_REQUESTS
            Regex("HTTP\\s+(401|403)", RegexOption.IGNORE_CASE).containsMatchIn(message) ->
                DownloadTaskErrorCategory.HTTP_AUTH_REJECTED
            message.contains("468") || message.contains("SafeLine", true) ->
                DownloadTaskErrorCategory.ACCESS_CHALLENGE
            message.contains("签名", true) || message.contains("signature", true) ->
                DownloadTaskErrorCategory.INVALID_AUDIO_SIGNATURE
            message.contains("重定向") -> DownloadTaskErrorCategory.UNSUPPORTED_REDIRECT
            message.contains("格式") || message.contains("FLAC") || message.contains("MP3") ->
                DownloadTaskErrorCategory.FORMAT_MISMATCH
            message.contains("权限") || message.contains("授权") ->
                DownloadTaskErrorCategory.STORAGE_PERMISSION
            error is IOException -> DownloadTaskErrorCategory.UNKNOWN
            else -> DownloadTaskErrorCategory.UNKNOWN
        }
    }

    internal companion object {
        const val KEY_TASK_ID = "task_id"
        const val CHANNEL_ID = "musicmeta_download_tasks"
        const val COMPLETED_CHANNEL_ID = "musicmeta_download_completed"
        const val NOTIFICATION_ID = 7132
        fun tagFor(taskId: String) = "musicmeta-download-task:$taskId"
    }
}

private object DownloadTaskWorkerEngine {
    suspend fun execute(context: Context, store: DownloadTaskStore, initial: DownloadTaskRecord) {
        val submission = initial.submission
        val source = submission.source ?: throw IOException("此下载任务没有可恢复的音源引用。")
        require(source.providerId == MusicSourceConfig.BACKEND_GD_STUDIO ||
            source.providerId == MusicSourceConfig.BACKEND_FLAC_SITE) { "不支持的下载服务。" }
        val taskId = submission.taskId

        suspend fun advance(next: DownloadTaskStage) {
            val latest = store.get(taskId) ?: throw IOException("下载任务记录已丢失。")
            if (latest.stage.isTerminal || latest.stage.ordinal >= next.ordinal) return
            if (!store.transitionStage(taskId, latest.stage, next, System.currentTimeMillis())) {
                val actual = store.get(taskId)?.stage
                if (actual == null || actual.isTerminal || actual.ordinal < next.ordinal) {
                    throw IOException("下载任务状态更新失败。")
                }
            }
        }

        val root = File(context.cacheDir, "incoming-audio").canonicalFile
        listOfNotNull(initial.incomingAudioPath, initial.preparedAudioPath).distinct().forEach { path ->
            runCatching {
                val old = File(path).canonicalFile
                if (old.path.startsWith(root.path + File.separator)) old.delete()
            }
        }
        store.savePrivateTemporaryPaths(taskId, null, null, System.currentTimeMillis())
        advance(DownloadTaskStage.RESOLVING)

        val provider = FlacMusicProvider()
        val userAgent = DEFAULT_USER_AGENT
        val cookie = if (source.providerId == MusicSourceConfig.BACKEND_FLAC_SITE) {
            runCatching { CookieManager.getInstance().getCookie("https://flac.music.hi.cn/") }.getOrNull()
        } else null
        val keyword = listOf(source.searchTitle, source.searchArtist).filter(String::isNotBlank).joinToString(" ")
        if (keyword.isBlank()) throw IOException("任务缺少曲目搜索信息，无法安全恢复。")
        val candidates = provider.search(
            keyword = keyword,
            platform = source.platformId,
            cookie = cookie,
            userAgent = userAgent,
            backend = source.providerId,
            fallbackKeyword = null,
            forceRefresh = true,
            allowSecondaryKeyword = false,
        )
        val song = candidates.firstOrNull {
            it.id == source.songId &&
                MusicSourceConfig.normalizePlatform(it.platform.removePrefix("gd:")) == source.platformId
        } ?: throw IOException("原曲目 ID 已无法在原服务和平台中恢复；未切换其他音源。")

        val (format, bitrate) = when (submission.selectedQuality) {
            "FLAC" -> "flac" to "2000"
            "128k" -> "mp3" to "128"
            "320k" -> "mp3" to "320"
            else -> throw IOException("不支持的下载音质。")
        }
        val (url, _) = DownloadUrlRepository(provider).resolveDownloadUrl(song, format, bitrate, cookie, userAgent)
        val meta = submission.track
        val track = meta?.let {
            MusicTrack(it.id, it.title, it.artists, it.album, it.coverUrl, it.durationMs)
        } ?: MusicTrack(
            id = song.id.toLongOrNull() ?: 0L, title = song.title, artists = song.artist,
            album = song.album, coverUrl = song.coverUrl, durationMs = song.durationMs,
        )
        val metadataRepository = DownloadMetadataRepository(
            trackAssetsDataSource = MetadataProvider(),
            sourceLyricsDataSource = provider,
        )
        val workflow = DownloadCoordinator(
            dataSource = AndroidDownloadWorkflowDataSource(context.applicationContext),
            metadataRepository = metadataRepository,
        )
        val destinationUri = submission.destination.persistedSafTreeUri()?.let(android.net.Uri::parse)
        val referer = if (source.providerId == MusicSourceConfig.BACKEND_FLAC_SITE) {
            "https://flac.music.hi.cn/"
        } else "https://music.gdstudio.xyz/"

        workflow.execute(
            request = DownloadWorkflowRequest(
                url = url,
                userAgent = userAgent,
                disposition = null,
                mimeTypeHint = null,
                referer = referer,
                cookie = cookie,
                fallbackUserAgent = userAgent,
                track = track,
                sourceSong = song,
                namingFormat = submission.namingFormat,
                selectedQuality = submission.selectedQuality,
                writeAudioTags = submission.writeAudioTags,
                downloadLyrics = submission.downloadLyrics,
                saveWordByWordLyrics = submission.saveWordByWordLyrics,
                saveTranslatedLyrics = submission.saveTranslatedLyrics,
                saveRomanizationLyrics = submission.saveRomanizationLyrics,
                folderRule = "",
                playlist = null,
                destinationTreeUri = destinationUri,
                resolvedSubfolderName = submission.subfolderName,
                publicationTaskId = taskId,
                existingPublicationReceipt = store.get(taskId)?.publicationReceipt,
                onPublicationReceipt = { receipt ->
                    if (!store.savePublicationReceipt(taskId, receipt, System.currentTimeMillis())) {
                        throw IOException("无法持久化音频发布回执。")
                    }
                },
                preservePreparedFileOnPublicationCancellation = true,
                onTaskStage = { stage -> advance(stage) },
                onTemporaryFile = { kind, file ->
                    val latest = store.get(taskId) ?: throw IOException("下载任务记录已丢失。")
                    val incoming = if (kind == DownloadTaskTemporaryFileKind.INCOMING_AUDIO) {
                        file.canonicalPath
                    } else latest.incomingAudioPath
                    val prepared = if (kind == DownloadTaskTemporaryFileKind.PREPARED_AUDIO) {
                        file.canonicalPath
                    } else latest.preparedAudioPath
                    if (!store.savePrivateTemporaryPaths(taskId, incoming, prepared, System.currentTimeMillis())) {
                        throw IOException("无法安全保存临时文件状态。")
                    }
                },
            ),
            onProgress = {},
            onMetadataError = {},
        )
        store.savePrivateTemporaryPaths(taskId, null, null, System.currentTimeMillis())
        advance(DownloadTaskStage.COMPLETED)
    }

    private const val DEFAULT_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/124.0 Mobile Safari/537.36"
}
