package com.wulinlee.musicmeta

import android.content.Context
import android.net.Uri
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

/** Coordinates a local-library scan and persists exactly the snapshot returned by that scan. */
internal class LocalMusicRepository(
    private val dataSource: LocalMusicDataSource,
) {
    suspend fun scanAndPersist(selectedTree: Uri?): List<LocalAudioTrack> {
        val tracks = dataSource.scan(selectedTree)
        dataSource.save(tracks)
        return tracks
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
