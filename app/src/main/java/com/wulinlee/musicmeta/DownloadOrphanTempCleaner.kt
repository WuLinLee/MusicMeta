package com.wulinlee.musicmeta

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first

/**
 * Only removes aged, unreferenced files directly below cacheDir/incoming-audio.
 * It never walks user folders, Music, MediaStore or SAF trees.
 */
internal object DownloadOrphanTempCleaner {
    fun deleteOrphans(
        incomingAudioDirectory: File,
        protectedPaths: Set<String>,
        olderThanEpochMillis: Long,
    ): List<File> {
        val root = runCatching { incomingAudioDirectory.canonicalFile }.getOrNull() ?: return emptyList()
        if (!root.exists() || !root.isDirectory) return emptyList()
        val protected = protectedPaths.mapNotNullTo(mutableSetOf()) {
            runCatching { File(it).canonicalPath }.getOrNull()
        }
        return root.listFiles().orEmpty().mapNotNull { candidate ->
            val canonical = runCatching { candidate.canonicalFile }.getOrNull() ?: return@mapNotNull null
            if (!canonical.isFile || canonical.parentFile != root) return@mapNotNull null
            if (canonical.path in protected || canonical.lastModified() >= olderThanEpochMillis) {
                return@mapNotNull null
            }
            if (canonical.delete()) canonical else null
        }
    }

    suspend fun run(context: Context, store: DownloadTaskStore, nowEpochMillis: Long = System.currentTimeMillis()): Int {
        val records = store.observeTasks().first()
        val protectedPaths = records
            .filterNot { it.stage.isTerminal }
            .flatMap { listOfNotNull(it.incomingAudioPath, it.preparedAudioPath) }
            .toSet()

        val deletedFiles = deleteOrphans(
            incomingAudioDirectory = File(context.cacheDir, "incoming-audio"),
            protectedPaths = protectedPaths,
            olderThanEpochMillis = nowEpochMillis - TEMP_FILE_MAX_AGE_MILLIS,
        ).size

        records.filter { it.stage.isTerminal }.forEach { record ->
            val receipt = record.publicationReceipt
            val cleaned = when {
                receipt?.isPending == true -> TaskMediaPublisher.deletePendingPublication(context, receipt)
                receipt == null -> TaskMediaPublisher.deleteUnreceiptedStaging(context, record.submission)
                else -> true
            }
            if (cleaned && receipt != null) {
                store.savePublicationReceipt(record.submission.taskId, null, nowEpochMillis)
            }
        }

        store.pruneTerminalTasks(nowEpochMillis - TERMINAL_TASK_RETENTION_MILLIS)
        return deletedFiles
    }

    const val TEMP_FILE_MAX_AGE_MILLIS = 24L * 60L * 60L * 1000L
    const val TERMINAL_TASK_RETENTION_MILLIS = 30L * 24L * 60L * 60L * 1000L
}

internal class DownloadOrphanCleanupWorker(
    context: Context,
    parameters: WorkerParameters,
) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        return runCatching {
            DownloadOrphanTempCleaner.run(
                context = applicationContext,
                store = SqliteDownloadTaskStore(applicationContext),
            )
        }.fold(
            onSuccess = { Result.success() },
            onFailure = { Result.retry() },
        )
    }
}

internal object DownloadOrphanCleanupScheduler {
    const val UNIQUE_WORK_NAME = "musicmeta-download-orphan-cleanup"

    fun schedule(context: Context) {
        val request = androidx.work.PeriodicWorkRequestBuilder<DownloadOrphanCleanupWorker>(
            24,
            TimeUnit.HOURS,
        ).build()
        androidx.work.WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
            UNIQUE_WORK_NAME,
            androidx.work.ExistingPeriodicWorkPolicy.KEEP,
            request,
        )
    }
}
