package com.wulinlee.musicmeta

import android.content.Context
import android.net.Uri
import android.webkit.MimeTypeMap
import android.webkit.URLUtil
import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.FieldKey
import org.jaudiotagger.tag.Tag
import org.jaudiotagger.tag.images.ArtworkFactory
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

object AudioDownloader {
    private const val maxAudioBytes = 1_500L * 1024L * 1024L
    private val client = OkHttpClient.Builder()
        .followRedirects(false)
        .followSslRedirects(false)
        .callTimeout(10, TimeUnit.MINUTES)
        .build()

    fun download(
        context: Context,
        url: String,
        userAgent: String,
        cookie: String?,
        disposition: String?,
        mimeTypeHint: String?,
        referer: String,
    ): File {
        val uri = Uri.parse(url)
        require(uri.scheme?.lowercase() in setOf("http", "https") && !uri.host.isNullOrBlank()) {
            "仅支持标准 HTTP/HTTPS 音频下载链接；网页内部 blob/data 链接暂不支持。"
        }

        return executeWithSafeRedirects(url, userAgent, cookie, referer).use { response ->
            if (!response.isSuccessful) throw IOException("下载失败：HTTP ${response.code}")
            val body = response.body ?: throw IOException("网站没有返回音频文件。")
            if (body.contentLength() > maxAudioBytes) throw IOException("文件大于 1.5 GB，暂不下载。")
            val responseType = response.header("Content-Type")?.substringBefore(';')?.trim()?.lowercase().orEmpty()
            if (responseType == "text/html" || responseType.contains("json")) {
                throw IOException("拿到的是网页或接口响应，不是音频。请在网站内点击正常的下载按钮。")
            }
            val mime = responseType.ifBlank { mimeTypeHint.orEmpty() }
            val filename = URLUtil.guessFileName(
                response.request.url.toString(),
                response.header("Content-Disposition") ?: disposition,
                mime,
            )
            val extension = File(filename).extension.lowercase()
            val allowed = setOf("mp3", "flac", "m4a", "aac", "ogg", "opus", "wav", "wma")
            val inferred = when (mime.substringBefore(';').lowercase()) {
                "audio/mpeg", "audio/mp3" -> "mp3"
                "audio/flac", "audio/x-flac" -> "flac"
                "audio/mp4", "audio/x-m4a" -> "m4a"
                "audio/aac", "audio/aacp" -> "aac"
                "audio/ogg" -> "ogg"
                "audio/opus" -> "opus"
                "audio/wav", "audio/x-wav", "audio/wave" -> "wav"
                "audio/x-ms-wma" -> "wma"
                else -> MimeTypeMap.getSingleton().getExtensionFromMimeType(mime)?.lowercase().orEmpty()
            }
            val finalExtension = when {
                extension in allowed -> extension
                inferred in allowed -> inferred
                else -> throw IOException("无法识别音频格式（${mime.ifBlank { "未知类型" }}）。")
            }
            val base = (if (filename.contains('.')) filename.substringBeforeLast('.') else filename)
                .replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().trimEnd('.').take(150)
                .ifBlank { "music" }
            val folder = File(context.cacheDir, "incoming-audio").apply { mkdirs() }
            var file = File(folder, "$base.$finalExtension")
            var suffix = 1
            while (file.exists()) {
                file = File(folder, "$base ($suffix).$finalExtension")
                suffix++
                if (suffix > 1000) throw IOException("下载缓存中存在过多同名文件。")
            }

            try {
                body.byteStream().use { input ->
                    file.outputStream().buffered().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        var totalBytes = 0L
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            totalBytes += count
                            if (totalBytes > maxAudioBytes) {
                                throw IOException("文件大于 1.5 GB，已停止下载。")
                            }
                            output.write(buffer, 0, count)
                        }
                    }
                }
                if (!file.isFile || file.length() == 0L) {
                    throw IOException("下载到的音频文件为空。")
                }
                if (!hasAudioSignature(file, finalExtension)) {
                    throw IOException("下载站返回的内容不是有效的 ${finalExtension.uppercase()} 音频（文件头校验失败）。请重试或切换音源，避免保存无法播放的文件。")
                }
                file
            } catch (error: Exception) {
                file.delete()
                throw error
            }
        }
    }

    /**
     * Handle redirects manually so explicit WebView cookies are only sent to
     * the exact HTTPS host for which they were obtained, never to a redirected CDN.
     */
    private fun executeWithSafeRedirects(
        initialUrl: String,
        userAgent: String,
        cookie: String?,
        referer: String,
    ): Response {
        var currentUrl = initialUrl
        val refererUri = runCatching { Uri.parse(referer) }.getOrNull()
        val cookieHost = refererUri?.host
        val redirectCodes = setOf(300, 301, 302, 303, 307, 308)

        for (hop in 0..5) {
            val currentUri = Uri.parse(currentUrl)
            if (currentUri.scheme?.lowercase() !in setOf("http", "https") ||
                currentUri.host.isNullOrBlank()
            ) {
                throw IOException("下载重定向到了无效或不支持的地址。")
            }

            val request = Request.Builder()
                .url(currentUrl)
                .header("User-Agent", userAgent.ifBlank { fallbackUserAgent })
                .header("Accept", "audio/*, application/octet-stream, */*")
                .get()
                .apply {
                    val refererScheme = refererUri?.scheme.orEmpty()
                    val refererHost = refererUri?.host.orEmpty()
                    val sameHttpsHost = currentUri.scheme.equals("https", true) &&
                        refererScheme.equals("https", true) &&
                        currentUri.host.equals(cookieHost, ignoreCase = true)
                    if (sameHttpsHost && !cookie.isNullOrBlank()) {
                        header("Cookie", cookie)
                    }
                    if (refererScheme.lowercase() in setOf("http", "https") && refererHost.isNotBlank()) {
                        val safeReferer = if (currentUri.host.equals(refererHost, true)) {
                            referer
                        } else {
                            "$refererScheme://$refererHost/"
                        }
                        header("Referer", safeReferer)
                    }
                }
                .build()

            val response = client.newCall(request).execute()
            if (response.code !in redirectCodes) return response

            val location = response.header("Location")
            val next = location?.let { response.request.url.resolve(it) }
            response.close()
            if (next == null) throw IOException("下载站返回了不完整的重定向地址。")
            val nextUri = Uri.parse(next.toString())
            if (nextUri.scheme?.lowercase() !in setOf("http", "https") || nextUri.host.isNullOrBlank()) {
                throw IOException("下载站重定向到了不支持的地址。")
            }
            if (hop == 5) throw IOException("下载重定向次数过多。")
            currentUrl = next.toString()
        }
        throw IOException("下载重定向次数过多。")
    }

    private fun hasAudioSignature(file: File, extension: String): Boolean {
        val head = ByteArray(16)
        val count = file.inputStream().use { it.read(head) }
        if (count < 4) return false
        return when (extension.lowercase()) {
            "mp3" -> (count >= 3 && head[0] == 0x49.toByte() && head[1] == 0x44.toByte() && head[2] == 0x33.toByte()) ||
                (head[0] == 0xff.toByte() && (head[1].toInt() and 0xe0) == 0xe0)
            "flac" -> head.copyOfRange(0, 4).contentEquals(byteArrayOf(0x66, 0x4c, 0x61, 0x43))
            "m4a", "aac" -> (count >= 8 && String(head, 4, 4, Charsets.US_ASCII) == "ftyp") ||
                (head[0] == 0xff.toByte() && (head[1].toInt() and 0xf6) == 0xf0)
            "ogg", "opus" -> String(head, 0, 4, Charsets.US_ASCII) == "OggS"
            "wav" -> String(head, 0, 4, Charsets.US_ASCII) == "RIFF" &&
                String(head, 8, 4, Charsets.US_ASCII) == "WAVE"
            "wma" -> head[0] == 0x30.toByte() && head[1] == 0x26.toByte() &&
                head[2] == 0xb2.toByte() && head[3] == 0x75.toByte()
            else -> true
        }
    }

    private const val fallbackUserAgent = "Mozilla/5.0 (Linux; Android) AppleWebKit/537.36 Chrome/124.0 Mobile Safari/537.36"
}


object AudioFileNamer {
    /** Rename the downloaded file to the selected title/artist format without changing audio data. */
    fun renameForTrack(
        file: File,
        track: MusicTrack?,
        namingFormat: String = "song_artist",
        quality: String = "320k",
    ): File {
        if (track == null || namingFormat == "source_original") return file
        val qualityLabel = when (quality) {
            "FLAC" -> "FLAC"
            "128k" -> "128k"
            else -> "320k"
        }
        val rawBase = when (namingFormat) {
            "song_title" -> track.title
            "artist_song" -> "${track.artists} - ${track.title}"
            "song_artist_quality" -> "${track.title} - ${track.artists} [${qualityLabel}]"
            "artist_song_quality" -> "${track.artists} - ${track.title} [${qualityLabel}]"
            else -> "${track.title} - ${track.artists}"
        }
        val safeBase = sanitizeComponent(rawBase)
        val extension = file.extension.lowercase()
        var target = File(file.parentFile, safeBase + "." + extension)
        var suffix = 1
        while (target.exists() && target.absolutePath != file.absolutePath) {
            target = File(file.parentFile, safeBase + " (" + suffix + ")." + extension)
            suffix++
            if (suffix > 1000) throw IOException("同名歌曲文件太多，无法安全命名。")
        }
        if (target.absolutePath == file.absolutePath) return file
        if (!file.renameTo(target)) {
            try {
                file.inputStream().buffered().use { input ->
                    target.outputStream().buffered().use { output -> input.copyTo(output) }
                }
                if (!target.isFile || target.length() != file.length()) {
                    target.delete()
                    throw IOException("无法将音频重命名为歌曲名称。")
                }
                file.delete()
            } catch (error: Exception) {
                target.delete()
                throw IOException("无法将音频重命名为歌曲名称：" + (error.message ?: "未知错误"), error)
            }
        }
        return target
    }

    fun sanitizeComponent(name: String): String = name
        .replace(Regex("[\\\\/:*?\"<>|]"), "_")
        .replace(Regex("\\s+"), " ")
        .trim()
        .trim('.')
        .take(150)
        .ifBlank { "music" }
}

object AudioTagWriter {
    fun write(
        file: File,
        track: MusicTrack,
        assets: TrackAssets,
        lyrics: String? = assets.bilingualLyrics,
        includeCover: Boolean = true,
    ) {
        val audioFile = try {
            AudioFileIO.read(file)
        } catch (e: Exception) {
            throw IOException("音频格式暂不支持写入内嵌标签：${file.extension}", e)
        }
        val tag: Tag = audioFile.tag ?: audioFile.createDefaultTag().also { audioFile.tag = it }
        setField(tag, FieldKey.TITLE, track.title)
        setField(tag, FieldKey.ARTIST, track.artists)
        if (track.album.isNotBlank()) setField(tag, FieldKey.ALBUM, track.album)
        if (!lyrics.isNullOrBlank()) {
            tag.setField(tag.createField(FieldKey.LYRICS, lyrics))
        }
        val cover = assets.coverBytes
        if (includeCover && cover != null && cover.isNotEmpty()) {
            val artwork = ArtworkFactory.getNew()
            artwork.binaryData = cover
            artwork.mimeType = detectImageMime(cover, assets.coverMimeType)
            artwork.pictureType = 3
            tag.setField(artwork)
        }
        try {
            audioFile.commit()
        } catch (e: Exception) {
            throw IOException("标签保存失败：${e.message ?: "未知错误"}", e)
        }
    }

    private fun setField(tag: Tag, key: FieldKey, value: String) {
        if (value.isBlank()) return
        tag.setField(tag.createField(key, value))
    }

    private fun detectImageMime(data: ByteArray, reported: String?): String = when {
        data.size >= 3 && data[0] == 0xff.toByte() && data[1] == 0xd8.toByte() -> "image/jpeg"
        data.size >= 8 && data.copyOfRange(0, 8).contentEquals(byteArrayOf(0x89.toByte(), 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a)) -> "image/png"
        else -> reported?.substringBefore(';')?.takeIf { it.startsWith("image/") } ?: "image/jpeg"
    }
}
