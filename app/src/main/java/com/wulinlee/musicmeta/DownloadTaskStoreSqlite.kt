package com.wulinlee.musicmeta

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

/** Durable private SQLite storage for downloads; never stores request URLs or session headers. */
internal class SqliteDownloadTaskStore(context: Context) : DownloadTaskStore {
    private val helper = DownloadTaskDatabase(context.applicationContext)

    override suspend fun create(record: DownloadTaskRecord): Boolean = io {
        helper.writableDatabase.insertWithOnConflict(TABLE, null, record.values(), SQLiteDatabase.CONFLICT_IGNORE) != -1L
    }

    override suspend fun get(taskId: String): DownloadTaskRecord? = io {
        helper.readableDatabase.query(TABLE, null, "task_id=?", arrayOf(taskId), null, null, null, "1")
            .use { if (it.moveToFirst()) it.toRecord() else null }
    }

    override fun observeTask(taskId: String): Flow<DownloadTaskRecord?> = flow {
        while (true) {
            emit(get(taskId))
            delay(POLL_MILLIS)
        }
    }

    override fun observeTasks(batchId: String?): Flow<List<DownloadTaskRecord>> = flow {
        while (true) {
            emit(io {
                val selection = if (batchId == null) null else "batch_id=?"
                val args = if (batchId == null) null else arrayOf(batchId)
                helper.readableDatabase.query(TABLE, null, selection, args, null, null, "created_at ASC")
                    .use { cursor -> buildList { while (cursor.moveToNext()) add(cursor.toRecord()) } }
            })
            delay(POLL_MILLIS)
        }
    }

    override suspend fun transitionStage(
        taskId: String, expectedStage: DownloadTaskStage, nextStage: DownloadTaskStage, updatedAtEpochMillis: Long,
    ): Boolean = io {
        if (!expectedStage.canTransitionTo(nextStage)) return@io false
        helper.writableDatabase.update(TABLE, ContentValues().apply {
            put("stage", nextStage.name)
            put("updated_at", updatedAtEpochMillis)
            if (nextStage == DownloadTaskStage.COMPLETED) put("progress", 100)
        }, "task_id=? AND stage=?", arrayOf(taskId, expectedStage.name)) == 1
    }

    override suspend fun updateProgress(
        taskId: String, expectedStage: DownloadTaskStage, progressPercent: Int, updatedAtEpochMillis: Long,
    ): Boolean = io {
        if (progressPercent !in 0..100) return@io false
        helper.writableDatabase.update(TABLE, ContentValues().apply {
            put("progress", progressPercent)
            put("updated_at", updatedAtEpochMillis)
        }, "task_id=? AND stage=?", arrayOf(taskId, expectedStage.name)) == 1
    }

    override suspend fun savePrivateTemporaryPaths(
        taskId: String, incomingAudioPath: String?, preparedAudioPath: String?, updatedAtEpochMillis: Long,
    ): Boolean = io {
        if (!isSafePath(incomingAudioPath) || !isSafePath(preparedAudioPath)) return@io false
        helper.writableDatabase.update(TABLE, ContentValues().apply {
            putNullable("incoming_path", incomingAudioPath)
            putNullable("prepared_path", preparedAudioPath)
            put("updated_at", updatedAtEpochMillis)
        }, "task_id=? AND stage NOT IN ('COMPLETED','FAILED','CANCELLED')", arrayOf(taskId)) == 1
    }

    override suspend fun savePublicationReceipt(
        taskId: String, receipt: DownloadTaskPublicationReceipt?, updatedAtEpochMillis: Long,
    ): Boolean = io {
        helper.writableDatabase.update(TABLE, ContentValues().apply {
            putNullable("publication_kind", receipt?.destinationKind?.name)
            putNullable("publication_uri", receipt?.persistedUri())
            if (receipt == null) putNull("publication_pending")
            else put("publication_pending", if (receipt.isPending) 1 else 0)
            put("updated_at", updatedAtEpochMillis)
        }, "task_id=? AND (stage NOT IN ('COMPLETED','FAILED','CANCELLED') OR ?=1)",
            arrayOf(taskId, if (receipt == null) "1" else "0")) == 1
    }

    override suspend fun recordRetry(
        taskId: String, category: DownloadTaskErrorCategory, updatedAtEpochMillis: Long,
    ): Int? = io {
        if (!category.isRetryable) return@io null
        val db = helper.writableDatabase
        val statement = db.compileStatement(
            "UPDATE $TABLE SET retry_count=retry_count+1,error_category=?,updated_at=? " +
                "WHERE task_id=? AND retry_count < ? AND stage NOT IN ('COMPLETED','FAILED','CANCELLED')"
        )
        statement.bindString(1, category.name)
        statement.bindLong(2, updatedAtEpochMillis)
        statement.bindString(3, taskId)
        statement.bindLong(4, DownloadRetryPolicy.MAX_RETRIES.toLong())
        if (statement.executeUpdateDelete() != 1) return@io null
        db.rawQuery("SELECT retry_count FROM $TABLE WHERE task_id=?", arrayOf(taskId))
            .use { if (it.moveToFirst()) it.getInt(0) else null }
    }

    override suspend fun markFailed(
        taskId: String, category: DownloadTaskErrorCategory, updatedAtEpochMillis: Long,
    ): Boolean = io {
        helper.writableDatabase.update(TABLE, ContentValues().apply {
            put("stage", DownloadTaskStage.FAILED.name)
            put("error_category", category.name)
            put("updated_at", updatedAtEpochMillis)
        }, "task_id=? AND stage NOT IN ('COMPLETED','FAILED','CANCELLED')", arrayOf(taskId)) == 1
    }

    override suspend fun markCancelled(taskId: String, updatedAtEpochMillis: Long): Boolean = io {
        helper.writableDatabase.update(TABLE, ContentValues().apply {
            put("stage", DownloadTaskStage.CANCELLED.name)
            put("error_category", DownloadTaskErrorCategory.USER_CANCELLED.name)
            put("updated_at", updatedAtEpochMillis)
        }, "task_id=? AND stage NOT IN ('COMPLETED','FAILED','CANCELLED')", arrayOf(taskId)) == 1
    }

    override suspend fun pruneTerminalTasks(olderThanEpochMillis: Long): Int = io {
        helper.writableDatabase.delete(
            TABLE, "stage IN ('COMPLETED','FAILED','CANCELLED') AND updated_at < ? AND " +
                "(publication_pending IS NULL OR publication_pending=0)",
            arrayOf(olderThanEpochMillis.toString()),
        )
    }

    private fun isSafePath(path: String?): Boolean {
        if (path == null) return true
        return runCatching {
            val root = File(helper.cacheDirectory, "incoming-audio").canonicalFile
            val file = File(path).canonicalFile
            file != root && file.path.startsWith(root.path + File.separator)
        }.getOrDefault(false)
    }

    private suspend fun <T> io(block: () -> T): T = withContext(Dispatchers.IO) { block() }

    private fun DownloadTaskRecord.values() = ContentValues().apply {
        put("task_id", submission.taskId)
        putNullable("batch_id", submission.batchId)
        put("payload", DownloadTaskJson.encode(submission))
        put("stage", stage.name)
        put("progress", progressPercent)
        put("retry_count", retryCount)
        putNullable("incoming_path", incomingAudioPath)
        putNullable("prepared_path", preparedAudioPath)
        putNullable("publication_kind", publicationReceipt?.destinationKind?.name)
        putNullable("publication_uri", publicationReceipt?.persistedUri())
        if (publicationReceipt == null) putNull("publication_pending")
        else put("publication_pending", if (publicationReceipt.isPending) 1 else 0)
        putNullable("error_category", errorCategory?.name)
        put("created_at", createdAtEpochMillis)
        put("updated_at", updatedAtEpochMillis)
    }

    private fun Cursor.toRecord(): DownloadTaskRecord {
        val payload = DownloadTaskJson.decode(getString(getColumnIndexOrThrow("payload")))
        val kind = getString(getColumnIndexOrThrow("publication_kind"))
            ?.let { runCatching { DownloadTaskDestinationKind.valueOf(it) }.getOrNull() }
        val uri = getString(getColumnIndexOrThrow("publication_uri"))
        val pendingColumn = getColumnIndexOrThrow("publication_pending")
        val receipt = if (kind != null && !uri.isNullOrBlank() && !isNull(pendingColumn)) {
            DownloadTaskPublicationReceipt(kind, uri, getInt(pendingColumn) != 0)
        } else null
        val error = getString(getColumnIndexOrThrow("error_category"))
            ?.let { runCatching { DownloadTaskErrorCategory.valueOf(it) }.getOrNull() }
        return DownloadTaskRecord(
            submission = payload,
            stage = DownloadTaskStage.valueOf(getString(getColumnIndexOrThrow("stage"))),
            progressPercent = getInt(getColumnIndexOrThrow("progress")),
            retryCount = getInt(getColumnIndexOrThrow("retry_count")),
            incomingAudioPath = getString(getColumnIndexOrThrow("incoming_path")),
            preparedAudioPath = getString(getColumnIndexOrThrow("prepared_path")),
            publicationReceipt = receipt,
            errorCategory = error,
            createdAtEpochMillis = getLong(getColumnIndexOrThrow("created_at")),
            updatedAtEpochMillis = getLong(getColumnIndexOrThrow("updated_at")),
        )
    }

    private fun ContentValues.putNullable(key: String, value: String?) {
        if (value == null) putNull(key) else put(key, value)
    }

    private class DownloadTaskDatabase(context: Context) :
        SQLiteOpenHelper(context, "musicmeta_download_tasks.db", null, 1) {
        val cacheDirectory: File = context.cacheDir

        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL(
                """CREATE TABLE $TABLE (
                    task_id TEXT PRIMARY KEY NOT NULL, batch_id TEXT, payload TEXT NOT NULL,
                    stage TEXT NOT NULL, progress INTEGER NOT NULL DEFAULT 0, retry_count INTEGER NOT NULL DEFAULT 0,
                    incoming_path TEXT, prepared_path TEXT, publication_kind TEXT, publication_uri TEXT,
                    publication_pending INTEGER, error_category TEXT, created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL
                )"""
            )
            db.execSQL("CREATE INDEX index_download_tasks_batch ON $TABLE(batch_id,created_at)")
            db.execSQL("CREATE INDEX index_download_tasks_stage ON $TABLE(stage,updated_at)")
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
    }

    private companion object {
        const val TABLE = "download_tasks"
        const val POLL_MILLIS = 500L
    }
}

internal object DownloadTaskJson {
    fun encode(value: DownloadTaskSubmission): String = JSONObject().apply {
        put("taskId", value.taskId)
        put("batchId", value.batchId)
        put("source", value.source?.let {
            JSONObject().put("providerId", it.providerId).put("platformId", it.platformId)
                .put("songId", it.songId).put("searchTitle", it.searchTitle).put("searchArtist", it.searchArtist)
        })
        put("track", value.track?.let {
            JSONObject().put("id", it.id).put("title", it.title).put("artists", it.artists)
                .put("album", it.album).put("coverUrl", it.coverUrl).put("durationMs", it.durationMs)
        })
        put("quality", value.selectedQuality)
        put("namingFormat", value.namingFormat)
        put("subfolderName", value.subfolderName)
        put("writeAudioTags", value.writeAudioTags)
        put("downloadLyrics", value.downloadLyrics)
        put("saveWordByWordLyrics", value.saveWordByWordLyrics)
        put("saveTranslatedLyrics", value.saveTranslatedLyrics)
        put("saveRomanizationLyrics", value.saveRomanizationLyrics)
        put("destinationKind", value.destination.kind.name)
        put("safTreeUri", value.destination.persistedSafTreeUri())
    }.toString()

    fun decode(json: String): DownloadTaskSubmission {
        val root = JSONObject(json)
        val source = root.optJSONObject("source")
        val track = root.optJSONObject("track")
        val kind = DownloadTaskDestinationKind.valueOf(root.getString("destinationKind"))
        val destination = if (kind == DownloadTaskDestinationKind.MEDIA_STORE) {
            DownloadTaskDestination.mediaStore()
        } else {
            DownloadTaskDestination.safTree(root.getString("safTreeUri"))
        }
        return DownloadTaskSubmission(
            taskId = root.getString("taskId"),
            batchId = root.optString("batchId").takeIf(String::isNotBlank),
            source = source?.let {
                DownloadTaskSourceReference(
                    providerId = it.getString("providerId"), platformId = it.getString("platformId"),
                    songId = it.getString("songId"), searchTitle = it.optString("searchTitle"),
                    searchArtist = it.optString("searchArtist"),
                )
            },
            track = track?.let {
                DownloadTaskTrackMetadata(
                    title = it.getString("title"), artists = it.getString("artists"),
                    album = it.getString("album"), id = it.optLong("id"),
                    coverUrl = it.optString("coverUrl"), durationMs = it.optLong("durationMs"),
                )
            },
            selectedQuality = root.getString("quality"),
            namingFormat = root.getString("namingFormat"),
            subfolderName = root.optString("subfolderName").takeIf(String::isNotBlank),
            writeAudioTags = root.optBoolean("writeAudioTags"),
            downloadLyrics = root.optBoolean("downloadLyrics"),
            saveWordByWordLyrics = root.optBoolean("saveWordByWordLyrics"),
            saveTranslatedLyrics = root.optBoolean("saveTranslatedLyrics"),
            saveRomanizationLyrics = root.optBoolean("saveRomanizationLyrics"),
            destination = destination,
        )
    }
}
