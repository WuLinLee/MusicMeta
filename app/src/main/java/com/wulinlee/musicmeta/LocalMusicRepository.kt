package com.wulinlee.musicmeta

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Operations required by the local-library repository.
 *
 * Keeping scanning and persistence behind one seam lets the orchestration be tested without
 * accessing MediaStore, SAF, or app-private files in JVM tests.
 */
internal interface LocalMusicDataSource {
    suspend fun scan(selectedTree: Uri?): List<LocalAudioTrack>

    suspend fun save(tracks: List<LocalAudioTrack>)
}

/** The scan result is kept even when saving its cache fails, matching the previous UI behavior. */
internal data class LocalMusicScanResult(
    val tracks: List<LocalAudioTrack>,
    val persistenceError: Exception? = null,
)

/** Coordinates a local-library scan and persistence without hiding cache-write failures. */
internal class LocalMusicRepository(
    private val dataSource: LocalMusicDataSource,
) {
    suspend fun scanAndPersist(selectedTree: Uri?): LocalMusicScanResult {
        val tracks = dataSource.scan(selectedTree)
        return try {
            dataSource.save(tracks)
            LocalMusicScanResult(tracks)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            LocalMusicScanResult(tracks, persistenceError = error)
        }
    }
}

/** Android adapter that reuses the existing scanner and local-track persistence format. */
internal class AndroidLocalMusicDataSource(
    private val context: Context,
) : LocalMusicDataSource {
    override suspend fun scan(selectedTree: Uri?): List<LocalAudioTrack> =
        LocalMusicScanner.scan(context, selectedTree)

    override suspend fun save(tracks: List<LocalAudioTrack>) {
        withContext(Dispatchers.IO) {
            MusicMetaPersistence.saveLocalTracks(context, tracks)
        }
    }
}
