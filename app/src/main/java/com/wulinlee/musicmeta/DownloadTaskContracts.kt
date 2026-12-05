package com.wulinlee.musicmeta

import kotlinx.coroutines.flow.Flow

/** Durable business stages; WorkManager's own state is a separate scheduling concern. */
internal enum class DownloadTaskStage {
    QUEUED, RESOLVING, DOWNLOADING, TAGGING, PUBLISHING, COMPLETED, FAILED, CANCELLED;

    val isTerminal: Boolean get() = this == COMPLETED || this == FAILED || this == CANCELLED

    fun canTransitionTo(next: DownloadTaskStage): Boolean {
        if (next == this || isTerminal) return false
        return when (this) {
            QUEUED -> next == RESOLVING || next == FAILED || next == CANCELLED
            RESOLVING -> next == DOWNLOADING || next == FAILED || next == CANCELLED
            DOWNLOADING -> next == TAGGING || next == FAILED || next == CANCELLED
            TAGGING -> next == PUBLISHING || next == FAILED || next == CANCELLED
            PUBLISHING -> next == COMPLETED || next == FAILED || next == CANCELLED
            COMPLETED, FAILED, CANCELLED -> false
        }
    }
}

internal enum class DownloadTaskErrorCategory(val isRetryable: Boolean) {
    NETWORK_UNAVAILABLE(true),
    NETWORK_TIMEOUT(true),
    HTTP_SERVER_ERROR(true),
    HTTP_TOO_MANY_REQUESTS(false),
    HTTP_AUTH_REJECTED(false),
    ACCESS_CHALLENGE(false),
    INVALID_AUDIO_SIGNATURE(false),
    NON_AUDIO_RESPONSE(false),
    UNSUPPORTED_REDIRECT(false),
    FORMAT_MISMATCH(false),
    STORAGE_PERMISSION(false),
    STORAGE_IO(false),
    USER_CANCELLED(false),
    UNKNOWN(false),
}

/** Up to three retries after the first attempt; WorkManager applies the actual backoff. */
internal object DownloadRetryPolicy {
    const val MAX_RETRIES = 3
    const val INITIAL_BACKOFF_MILLIS = 30_000L

    fun shouldRetry(category: DownloadTaskErrorCategory, retryCount: Int): Boolean =
        retryCount in 0 until MAX_RETRIES && category.isRetryable
}

/**
 * Stable identity used to reacquire the selected provider candidate after process death.
 * Never serialize FlacSiteSong: hi.cn sign/time are request-signature material.
 */
internal data class DownloadTaskSourceReference(
    val providerId: String,
    val platformId: String,
    val songId: String,
    val searchTitle: String = "",
    val searchArtist: String = "",
) {
    init {
        require(providerId.isNotBlank())
        require(platformId.isNotBlank())
        require(songId.isNotBlank())
    }
}

internal data class DownloadTaskTrackMetadata(
    val title: String,
    val artists: String,
    val album: String,
    val id: Long = 0L,
    val coverUrl: String = "",
    val durationMs: Long = 0L,
)

internal enum class DownloadTaskTemporaryFileKind { INCOMING_AUDIO, PREPARED_AUDIO }

internal enum class DownloadTaskDestinationKind { MEDIA_STORE, SAF_TREE }

/** A persisted SAF grant reference is necessary for recovery, but never appears in toString(). */
internal class DownloadTaskDestination private constructor(
    val kind: DownloadTaskDestinationKind,
    private val safTreeUriValue: String?,
) {
    init {
        require(
            (kind == DownloadTaskDestinationKind.SAF_TREE && !safTreeUriValue.isNullOrBlank()) ||
                (kind == DownloadTaskDestinationKind.MEDIA_STORE && safTreeUriValue == null),
        )
    }

    internal fun persistedSafTreeUri(): String? = safTreeUriValue

    override fun toString(): String = "DownloadTaskDestination(kind=$kind, safTreeUri=[REDACTED])"

    internal companion object {
        fun mediaStore() = DownloadTaskDestination(DownloadTaskDestinationKind.MEDIA_STORE, null)
        fun safTree(uri: String) = DownloadTaskDestination(DownloadTaskDestinationKind.SAF_TREE, uri)
    }
}

/**
 * Safe task input. Deliberately has no URL, Cookie, Token, User-Agent, Referer, signature,
 * FlacSiteSong or complete playlist fields.
 */
internal data class DownloadTaskSubmission(
    val taskId: String,
    val batchId: String?,
    val source: DownloadTaskSourceReference?,
    val track: DownloadTaskTrackMetadata?,
    val selectedQuality: String,
    val namingFormat: String,
    val subfolderName: String?,
    val writeAudioTags: Boolean,
    val downloadLyrics: Boolean,
    val saveWordByWordLyrics: Boolean,
    val saveTranslatedLyrics: Boolean,
    val saveRomanizationLyrics: Boolean,
    val destination: DownloadTaskDestination,
) {
    init {
        require(taskId.isNotBlank())
        require(selectedQuality.isNotBlank())
        require(namingFormat.isNotBlank())
        require(batchId == null || batchId.isNotBlank())
    }

    override fun toString(): String =
        "DownloadTaskSubmission(taskId=$taskId, batchId=$batchId, source=[SAFE_REFERENCE], " +
            "track=[OMITTED], quality=$selectedQuality, namingFormat=$namingFormat, destination=$destination)"
}

/** Crash-recovery receipt; URI is persisted privately but redacted from logs. */
internal class DownloadTaskPublicationReceipt(
    val destinationKind: DownloadTaskDestinationKind,
    private val publishedUriValue: String,
    val isPending: Boolean,
) {
    init { require(publishedUriValue.isNotBlank()) }

    internal fun persistedUri(): String = publishedUriValue

    override fun toString(): String =
        "DownloadTaskPublicationReceipt(destinationKind=$destinationKind, uri=[REDACTED], isPending=$isPending)"
}

/**
 * Durable UI / worker snapshot. Temporary paths must be canonical children of the app-private
 * incoming-audio directory. Error details are fixed categories, never raw exception text.
 */
internal data class DownloadTaskRecord(
    val submission: DownloadTaskSubmission,
    val stage: DownloadTaskStage = DownloadTaskStage.QUEUED,
    val progressPercent: Int = 0,
    val retryCount: Int = 0,
    val incomingAudioPath: String? = null,
    val preparedAudioPath: String? = null,
    val publicationReceipt: DownloadTaskPublicationReceipt? = null,
    val errorCategory: DownloadTaskErrorCategory? = null,
    val createdAtEpochMillis: Long,
    val updatedAtEpochMillis: Long,
) {
    init {
        require(progressPercent in 0..100)
        require(retryCount >= 0)
        require(createdAtEpochMillis >= 0L)
        require(updatedAtEpochMillis >= createdAtEpochMillis)
    }

    override fun toString(): String =
        "DownloadTaskRecord(taskId=${submission.taskId}, stage=$stage, progressPercent=$progressPercent, " +
            "retryCount=$retryCount, temporaryPaths=[REDACTED], publicationReceipt=[REDACTED], " +
            "errorCategory=$errorCategory)"
}

/**
 * Persistence boundary. Implementations must enforce stage transitions atomically and never
 * serialize/log raw URLs, Cookie, tokens, Referer, sign/time or complete source request objects.
 */
internal interface DownloadTaskStore {
    suspend fun create(record: DownloadTaskRecord): Boolean
    suspend fun get(taskId: String): DownloadTaskRecord?
    fun observeTask(taskId: String): Flow<DownloadTaskRecord?>
    fun observeTasks(batchId: String? = null): Flow<List<DownloadTaskRecord>>

    suspend fun transitionStage(
        taskId: String,
        expectedStage: DownloadTaskStage,
        nextStage: DownloadTaskStage,
        updatedAtEpochMillis: Long,
    ): Boolean

    suspend fun updateProgress(
        taskId: String,
        expectedStage: DownloadTaskStage,
        progressPercent: Int,
        updatedAtEpochMillis: Long,
    ): Boolean

    suspend fun savePrivateTemporaryPaths(
        taskId: String,
        incomingAudioPath: String?,
        preparedAudioPath: String?,
        updatedAtEpochMillis: Long,
    ): Boolean

    /** Persist a pending MediaStore / SAF receipt before copying, so retries can be idempotent. */
    suspend fun savePublicationReceipt(
        taskId: String,
        receipt: DownloadTaskPublicationReceipt?,
        updatedAtEpochMillis: Long,
    ): Boolean

    suspend fun recordRetry(
        taskId: String,
        category: DownloadTaskErrorCategory,
        updatedAtEpochMillis: Long,
    ): Int?

    suspend fun markFailed(
        taskId: String,
        category: DownloadTaskErrorCategory,
        updatedAtEpochMillis: Long,
    ): Boolean

    suspend fun markCancelled(taskId: String, updatedAtEpochMillis: Long): Boolean
    suspend fun pruneTerminalTasks(olderThanEpochMillis: Long): Int
}

internal fun downloadTaskSavedLocation(submission: DownloadTaskSubmission): String {
    val root = when (submission.destination.kind) {
        DownloadTaskDestinationKind.MEDIA_STORE -> "音乐目录"
        DownloadTaskDestinationKind.SAF_TREE -> "所选文件夹"
    }
    return submission.subfolderName
        ?.trim()
        ?.takeIf(String::isNotBlank)
        ?.let { "$root/$it" }
        ?: root
}

internal fun shouldShowDownloadCompletionNotification(
    appIsForeground: Boolean,
    notificationsEnabled: Boolean,
    notificationPermissionGranted: Boolean,
): Boolean = !appIsForeground && notificationsEnabled && notificationPermissionGranted

internal fun downloadCompletionNotificationId(taskId: String): Int =
    20_000 + ((taskId.hashCode() and 0x7fffffff) % 1_000_000_000)

/** WorkManager scheduling boundary. The WorkRequest Data contains taskId only. */
internal interface DownloadScheduler {
    suspend fun enqueue(submission: DownloadTaskSubmission): String
    suspend fun cancel(taskId: String)
    suspend fun cancelBatch(batchId: String): Int
}
