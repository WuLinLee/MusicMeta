package com.wulinlee.musicmeta

/**
 * Applies the user's download-folder rule to a matched playlist / track.
 *
 * This only calculates the optional subfolder name. Directory creation and MediaStore / SAF
 * publication remain in the download flow.
 */
internal object DownloadFolderResolver {
    fun resolve(
        rule: String,
        playlist: PublicPlaylist?,
        track: MusicTrack?,
    ): String? {
        val value = when (rule) {
            "playlist" -> playlist?.name
            "artist" -> track?.artists
            "album" -> track?.album
            "artist_album" -> listOfNotNull(
                track?.artists?.takeIf { it.isNotBlank() },
                track?.album?.takeIf { it.isNotBlank() },
            ).joinToString(" - ").ifBlank { null }
            else -> null
        } ?: return null
        return AudioFileNamer.sanitizeComponent(value).takeIf { it.isNotBlank() }
    }
}
