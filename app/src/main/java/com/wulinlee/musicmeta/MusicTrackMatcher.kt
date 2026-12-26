package com.wulinlee.musicmeta

import java.text.Normalizer
import java.util.Locale

/** Why a candidate was considered safe enough for automatic preview / queueing. */
internal enum class FlacTrackMatchBasis(val label: String) {
    SOURCE_ID("网易云原曲 ID"),
    METADATA("歌名、歌手等信息"),
}

internal data class FlacTrackMatch(
    val song: FlacSiteSong,
    val basis: FlacTrackMatchBasis,
)

private enum class TrackTitleMatch { EXACT, ALIAS }
private enum class TrackArtistMatch { EXACT, PARTIAL, MISSING, CONFLICT }

private data class RankedFlacCandidate(
    val song: FlacSiteSong,
    val score: Int,
)

/**
 * Conservative equivalent of Otter Music's title/artist predicate + candidate ranker.
 *
 * Unlike a plain search-result first(), this requires a title match and compatible artist
 * metadata. Album and duration improve ranking; ties remain unresolved rather than silently
 * selecting an arbitrary live / cover / compilation version.
 */
internal fun bestFlacTrackMatch(
    target: MusicTrack,
    candidates: List<FlacSiteSong>,
): FlacTrackMatch? {
    if (candidates.isEmpty()) return null

    // Exact NetEase song IDs are definitive across different search orderings. Check them
    // before requiring secondary metadata, but never accept a contradictory title or artist.
    val exactSourceId = candidates.firstOrNull { candidate ->
        isNetEasePlatform(candidate.platform) &&
            candidate.id.trim().toLongOrNull() == target.id &&
            titleMatchType(target.title, candidate.title) != null &&
            artistMatchType(target.artists, candidate.artist) != TrackArtistMatch.CONFLICT
    }
    if (exactSourceId != null) {
        return FlacTrackMatch(exactSourceId, FlacTrackMatchBasis.SOURCE_ID)
    }

    val eligible = candidates.distinctBy { listOf(it.platform, it.id, it.urlId).joinToString("|") }
        .mapNotNull { candidate ->
            val titleMatch = titleMatchType(target.title, candidate.title) ?: return@mapNotNull null
            val artistMatch = artistMatchType(target.artists, candidate.artist)
            if (artistMatch == TrackArtistMatch.CONFLICT) return@mapNotNull null

            val targetAlbumKey = normalizedTrackText(target.album)
            val candidateAlbumKey = normalizedTrackText(candidate.album)
            val albumExact = !isUnknownMetadata(target.album) &&
                !isUnknownMetadata(candidate.album) &&
                targetAlbumKey == candidateAlbumKey
            val durationDifference = if (target.durationMs > 0L && candidate.durationMs > 0L) {
                kotlin.math.abs(target.durationMs - candidate.durationMs)
            } else {
                null
            }

            // If artist metadata is absent, do not guess from a common title alone. Require
            // both an exact album and a close duration as independent corroboration.
            if (artistMatch == TrackArtistMatch.MISSING &&
                (!albumExact || durationDifference == null || durationDifference > 5_000L)
            ) {
                return@mapNotNull null
            }

            val score = (if (titleMatch == TrackTitleMatch.EXACT) 100 else 90) +
                when (artistMatch) {
                    TrackArtistMatch.EXACT -> 45
                    TrackArtistMatch.PARTIAL -> 28
                    TrackArtistMatch.MISSING -> 0
                    TrackArtistMatch.CONFLICT -> return@mapNotNull null
                } +
                (if (albumExact) 20 else 0) +
                durationScore(durationDifference) +
                if (!isUnknownMetadata(target.album) &&
                    !isUnknownMetadata(candidate.album) && !albumExact
                ) -12 else 0

            RankedFlacCandidate(candidate, score)
        }

    if (eligible.isEmpty()) return null

    val ranked = eligible.sortedByDescending { it.score }
    val best = ranked.first()
    if (best.score < 125) return null

    // Otter ranks by artist/title similarity. We additionally require a meaningful margin
    // so two indistinguishable versions do not produce a false positive.
    val runnerUp = ranked.getOrNull(1)
    if (runnerUp != null && best.score - runnerUp.score < 12) return null

    return FlacTrackMatch(best.song, FlacTrackMatchBasis.METADATA)
}

private fun isNetEasePlatform(platform: String): Boolean {
    val normalized = platform.trim().lowercase(Locale.ROOT).removePrefix("gd:")
    return normalized == "netease" || normalized == "wyy"
}

private fun durationScore(differenceMs: Long?): Int = when {
    differenceMs == null -> 0
    differenceMs <= 2_000L -> 20
    differenceMs <= 5_000L -> 14
    differenceMs <= 12_000L -> 7
    differenceMs <= 30_000L -> 0
    else -> -15
}

private fun titleMatchType(target: String, candidate: String): TrackTitleMatch? {
    val targetKey = normalizedTrackText(target)
    val candidateKey = normalizedTrackText(candidate)
    if (targetKey.isBlank() || candidateKey.isBlank()) return null
    if (targetKey == candidateKey) return TrackTitleMatch.EXACT

    // Match parenthetical aliases in the same limited way as Otter's isNameMatch. Do not
    // strip every parenthetical: "(Live)", "(Remix)" and other version tags must remain distinct.
    val targetAliases = bracketAliases(target)
    val candidateAliases = bracketAliases(candidate)
    return if (targetAliases.contains(candidateKey) || candidateAliases.contains(targetKey)) {
        TrackTitleMatch.ALIAS
    } else {
        null
    }
}

private fun bracketAliases(value: String): Set<String> {
    val pattern = Regex("[\\(\\[（【{]([^\\)\\]）】}]*)[\\)\\]）】}]")
    return pattern.findAll(value)
        .map { normalizedTrackText(it.groupValues[1]) }
        .filter { it.isNotBlank() }
        .toSet()
}

private fun artistMatchType(target: String, candidate: String): TrackArtistMatch {
    val targetArtists = normalizedArtistSet(target)
    val candidateArtists = normalizedArtistSet(candidate)
    if (targetArtists.isEmpty() || candidateArtists.isEmpty()) return TrackArtistMatch.MISSING
    if (targetArtists == candidateArtists) return TrackArtistMatch.EXACT
    return if (targetArtists.intersect(candidateArtists).isNotEmpty()) {
        TrackArtistMatch.PARTIAL
    } else {
        TrackArtistMatch.CONFLICT
    }
}

private fun normalizedArtistSet(value: String): Set<String> {
    if (isUnknownMetadata(value)) return emptySet()
    val separator = Regex("(?i)\\s*(?:/|、|,|，|;|；|&|\\bfeat\\.?\\b|\\bft\\.?\\b)\\s*")
    return value.split(separator)
        .map(::normalizedTrackText)
        .filter { it.isNotBlank() && !isUnknownMetadata(it) }
        .toSet()
}

private fun isUnknownMetadata(value: String): Boolean {
    val normalized = normalizedTrackText(value)
    return normalized.isBlank() ||
        normalized in setOf("未知", "未知歌手", "未知专辑", "unknown", "unknownartist", "unknownalbum", "none", "null", "na")
}

private fun normalizedTrackText(value: String): String =
    Normalizer.normalize(value.trim(), Normalizer.Form.NFKC)
        .lowercase(Locale.ROOT)
        .filter { it.isLetterOrDigit() }

/**
 * A playlist row may only be inherited when the started audio source is a verified match for
 * that row. Local files and global search results never inherit a previously selected playlist row.
 */
internal fun playlistTrackForPlayback(
    selectedTrack: MusicTrack?,
    song: FlacSiteSong,
): MusicTrack? {
    if (selectedTrack == null || song.platform == "local") return null
    return selectedTrack.takeIf { bestFlacTrackMatch(it, listOf(song)) != null }
}
