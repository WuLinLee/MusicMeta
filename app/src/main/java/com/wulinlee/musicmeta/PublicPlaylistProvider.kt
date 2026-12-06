package com.wulinlee.musicmeta

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Reconstruct a playlist page in its original NetEase trackIds order.
 *
 * Song-detail batch responses may arrive in a different order. Index by source ID, then replay
 * the ordered ID list; duplicates in a playlist remain duplicates and missing detail rows do
 * not shift the metadata onto a neighbouring song.
 */
internal fun orderPlaylistTracksByIds(
    orderedIds: List<Long>,
    trackDetails: List<MusicTrack>,
): List<MusicTrack> {
    val byId = trackDetails.associateBy { it.id }
    return orderedIds.mapNotNull { id -> byId[id] }
}

/**
 * Public playlist resolver using NetEase's public read-only playlist/detail and batch song/detail endpoints.
 * GD Studio's published API documentation does not specify a playlist endpoint, so this adapter does not call one.
 */
class PublicPlaylistProvider : PlaylistDataSource {
    private val client = OkHttpClient.Builder()
        .followRedirects(true)
        .callTimeout(12, TimeUnit.SECONDS)
        .build()

    override suspend fun load(
        input: String,
        likedByUserId: Boolean,
        offset: Int,
        limit: Int,
    ): PublicPlaylist = withContext(Dispatchers.IO) {
        if (offset < 0) throw IOException("分页位置不能小于 0。")
        if (limit !in 1..100) throw IOException("每批最多读取 100 首歌曲。")
        val suppliedId = parsePlaylistId(input)
        val playlistId = if (likedByUserId) findLikedPlaylistId(suppliedId) else suppliedId

        return@withContext loadFromNetease(playlistId, offset, limit)
    }

    private fun findLikedPlaylistId(userId: Long): Long {
        val url = HttpUrl.Builder()
            .scheme("https")
            .host("music.163.com")
            .addPathSegments("api/user/playlist")
            .addQueryParameter("uid", userId.toString())
            .addQueryParameter("limit", "100")
            .addQueryParameter("offset", "0")
            .build()
        val root = JSONObject(get(url.toString(), "https://music.163.com/"))
        if (root.optInt("code", -1) != 200) {
            throw IOException("网易云没有允许读取这个用户的歌单列表（用户 ID：$userId）。红心歌单可能需要网易云账号授权。")
        }
        val playlists = root.optJSONArray("playlist") ?: root.optJSONArray("playlists")
            ?: throw IOException("网易云没有返回该用户的歌单列表。请确认输入的是用户 ID，而不是歌单 ID。")
        val liked = (0 until playlists.length())
            .mapNotNull { playlists.optJSONObject(it) }
            .firstOrNull {
                it.optInt("specialType", 0) == 5 ||
                    it.optString("name").trim() == "我喜欢的音乐"
            }
        val id = liked?.optLong("id", 0L)?.takeIf { it > 0L }
        return id ?: throw IOException(
            "没有找到这个用户的“我喜欢的音乐”歌单。请检查用户 ID；如果红心歌单是私密的，可能需要先授权网易云账号。"
        )
    }

    private fun normalizeCoverUrl(raw: String?): String {
        val value = raw?.trim().orEmpty()
        return when {
            value.isBlank() || value.equals("null", ignoreCase = true) -> ""
            value.startsWith("//") -> "https:" + value
            value.startsWith("http://", ignoreCase = true) -> "https://" + value.substringAfter("://")
            value.startsWith("https://", ignoreCase = true) -> value
            else -> ""
        }
    }

    private fun enrichMissingCovers(tracks: List<MusicTrack>): List<MusicTrack> {
        val ids = tracks.filter { it.coverUrl.isBlank() }.map { it.id }.distinct()
        if (ids.isEmpty()) return tracks
        val covers = ids.chunked(100)
            .flatMap { batch -> runCatching { fetchNeteaseTrackBatch(batch) }.getOrDefault(emptyList()) }
            .filter { it.coverUrl.isNotBlank() }
            .associateBy { it.id }
        return tracks.map { track ->
            if (track.coverUrl.isNotBlank()) track
            else {
                val replacement = covers[track.id]?.coverUrl.orEmpty()
                if (replacement.isBlank()) track else track.copy(coverUrl = normalizeCoverUrl(replacement))
            }
        }
    }

    private fun parseGdStudioTrack(song: JSONObject?): MusicTrack? {
        if (song == null) return null
        val id = song.optLong("id", 0L)
        if (id <= 0L) return null
        val albumValue = song.opt("al") ?: song.opt("album")
        val albumObject = albumValue as? JSONObject
        val albumName = when (albumValue) {
            is JSONObject -> albumValue.optString("name")
            is String -> albumValue
            else -> ""
        }
        val artistArray = song.optJSONArray("ar") ?: song.optJSONArray("artists")
        val artistNames = if (artistArray == null) {
            song.optString("artist")
        } else {
            (0 until artistArray.length()).mapNotNull { index ->
                when (val artist = artistArray.opt(index)) {
                    is JSONObject -> artist.optString("name").ifBlank { null }
                    is String -> artist.trim().ifBlank { null }
                    is Number -> artist.toString()
                    else -> null
                }
            }.joinToString(" / ")
        }
        val otherAlbum = song.optJSONObject("album")
        val cover = listOf(
            albumObject?.optString("picUrl"), albumObject?.optString("pic_url"),
            albumObject?.optString("coverUrl"), albumObject?.optString("cover_url"),
            albumObject?.optString("coverImgUrl"), albumObject?.optString("blurPicUrl"),
            albumObject?.optString("pic"), albumObject?.optString("image"),
            albumObject?.optString("picture"), albumObject?.optString("imgUrl"),
            otherAlbum?.optString("picUrl"), otherAlbum?.optString("pic_url"),
            otherAlbum?.optString("coverUrl"), otherAlbum?.optString("cover_url"),
            otherAlbum?.optString("coverImgUrl"), otherAlbum?.optString("blurPicUrl"),
            otherAlbum?.optString("pic"), otherAlbum?.optString("image"),
            song.optString("picUrl"), song.optString("pic_url"),
            song.optString("coverUrl"), song.optString("cover_url"),
            song.optString("coverImgUrl"), song.optString("pic"),
            song.optString("image"), song.optString("picture"), song.optString("imgUrl")
        ).mapNotNull { it?.trim() }
            .firstOrNull { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
            ?.let(::normalizeCoverUrl)
            .orEmpty()

        return MusicTrack(
            id = id,
            title = song.optString("name").ifBlank { "未知歌曲" },
            artists = artistNames.ifBlank { "未知歌手" },
            album = albumName,
            coverUrl = cover,
            durationMs = song.optLong("dt", song.optLong("duration", 0L)),
        )
    }

    private fun loadFromNetease(playlistId: Long, offset: Int, limit: Int): PublicPlaylist {
        val detailUrl = HttpUrl.Builder()
            .scheme("https")
            .host("music.163.com")
            .addPathSegments("api/v6/playlist/detail")
            .addQueryParameter("id", playlistId.toString())
            .addQueryParameter("n", "1")
            .build()

        val json = JSONObject(get(detailUrl.toString(), "https://music.163.com/"))
        if (json.optInt("code") != 200) {
            throw IOException("网易云歌单详情返回代码 " + json.optInt("code") + "。")
        }
        val playlist = json.optJSONObject("playlist")
            ?: throw IOException("网易云没有返回歌单信息。")
        val idsArray = playlist.optJSONArray("trackIds")
        val trackIdEntries = if (idsArray != null) {
            (0 until idsArray.length()).mapNotNull { index ->
                val entry = idsArray.optJSONObject(index) ?: return@mapNotNull null
                val trackId = entry.optLong("id").takeIf { it > 0L } ?: return@mapNotNull null
                trackId to entry.optLong("at", 0L).coerceAtLeast(0L)
            }
        } else emptyList()
        val allIds = trackIdEntries.map { it.first }
        val addedAtById = trackIdEntries
            .filter { it.second > 0L }
            .associate { it.first to it.second }

        val previewArray = playlist.optJSONArray("tracks")
        val previewTracks = if (previewArray != null) {
            (0 until previewArray.length()).mapNotNull { parseGdStudioTrack(previewArray.optJSONObject(it)) }
        } else emptyList()
        val sourceIds = if (allIds.isNotEmpty()) allIds else previewTracks.map { it.id }
        val totalCount = maxOf(
            playlist.optInt("trackCount", 0),
            sourceIds.size,
            previewTracks.size,
        )
        if (sourceIds.isEmpty()) throw IOException("网易云没有返回歌曲 ID。")
        if (offset >= sourceIds.size) {
            return PublicPlaylist(
                id = playlistId,
                name = playlist.optString("name").ifBlank { "网易云歌单 " + playlistId },
                creator = playlist.optJSONObject("creator")?.optString("nickname").orEmpty(),
                coverUrl = normalizeCoverUrl(playlist.optString("coverImgUrl")),
                tracks = emptyList(),
                totalTrackCount = totalCount,
                nextOffset = totalCount,
            )
        }
        val pageIds = sourceIds.drop(offset).take(limit)
        if (pageIds.isEmpty()) throw IOException("歌单已没有更多可读取的歌曲。")

        val fetched = try {
            fetchNeteaseTrackBatch(pageIds)
        } catch (error: Exception) {
            val previewPage = previewTracks.filter { it.id in pageIds }
            if (previewPage.isEmpty()) throw error
            previewPage
        }
        // Batch detail endpoints are not required to preserve request order. Restore the
        // playlist's authoritative trackIds order before exposing the page to the UI/player.
        val orderedPageTracks = orderPlaylistTracksByIds(
            pageIds,
            (fetched + previewTracks.filter { it.id in pageIds }).distinctBy { it.id },
        )
        val tracks = enrichMissingCovers(orderedPageTracks).map { track ->
            val addedAtMs = addedAtById[track.id] ?: track.playlistAddedAtMs
            if (addedAtMs > 0L) track.copy(playlistAddedAtMs = addedAtMs) else track
        }
        if (tracks.isEmpty()) {
            throw IOException("网易云没有返回这一批歌曲的详情，请稍后重试。")
        }

        val creator = playlist.optJSONObject("creator")?.optString("nickname").orEmpty()
        return PublicPlaylist(
            id = playlistId,
            name = playlist.optString("name").ifBlank { "网易云歌单 " + playlistId },
            creator = creator,
            coverUrl = normalizeCoverUrl(playlist.optString("coverImgUrl")),
            tracks = tracks,
            totalTrackCount = totalCount,
            nextOffset = minOf(offset + pageIds.size, totalCount),
        )
    }

    /**
     * Current read-only NetEase endpoint. POST avoids huge query strings for large playlists.
     * Anonymous playlist/detail often contains only a small tracks preview; trackIds is the
     * full list, so each batch is explicitly requested.
     */
    private fun fetchNeteaseTrackBatch(ids: List<Long>): List<MusicTrack> {
        val url = HttpUrl.Builder()
            .scheme("https")
            .host("music.163.com")
            .addPathSegments("api/v3/song/detail")
            .build()
        val c = JSONArray().apply {
            ids.forEach { id -> put(JSONObject().put("id", id)) }
        }.toString()
        val request = Request.Builder()
            .url(url)
            .header("Referer", "https://music.163.com/")
            .header("User-Agent", userAgent)
            .post(FormBody.Builder().add("c", c).build())
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("网易云批量歌曲详情请求失败：HTTP ${response.code}")
            val json = JSONObject(response.body?.string() ?: throw IOException("网易云批量接口返回空内容。"))
            val songs = json.optJSONArray("songs") ?: throw IOException("网易云批量接口没有 songs 字段。")
            return (0 until songs.length()).mapNotNull { index ->
                parseGdStudioTrack(songs.optJSONObject(index))
            }
        }
    }

    private fun parsePlaylistId(input: String): Long {
        val value = input.trim()
        if (value.matches(Regex("\\d{4,20}"))) return value.toLong()
        val id = Regex("(?:[?&]|/)(?:id=)?(\\d{4,20})(?:[&#/]|\\z)")
            .findAll(value).lastOrNull()?.groupValues?.getOrNull(1)?.toLongOrNull()
        return id ?: throw IOException("请输入网易云歌单 ID（纯数字）或完整歌单链接。")
    }

    private fun get(url: String, referer: String): String {
        val request = Request.Builder()
            .url(url)
            .header("Referer", referer)
            .header("Origin", referer.trimEnd('/'))
            .header("X-Requested-With", "XMLHttpRequest")
            .header("User-Agent", userAgent)
            .get()
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("请求失败：HTTP ${response.code}")
            val body = response.body?.string() ?: throw IOException("服务器返回空内容。")
            if (body.trimStart().startsWith("<!doctype html", true) || body.trimStart().startsWith("<html", true)) {
                throw IOException("接口返回了网页而不是 JSON，可能遇到访问验证。")
            }
            return body
        }
    }

    private companion object {
        const val userAgent = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/124.0 Mobile Safari/537.36"
    }
}
