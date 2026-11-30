package com.wulinlee.musicmeta

import android.content.Context
import android.net.Uri
import android.webkit.MimeTypeMap
import android.webkit.URLUtil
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
        require(AudioDownloadRedirectTargetPolicy.isSupportedTarget(uri.scheme, uri.host)) {
            "仅支持标准 HTTP/HTTPS 音频下载链接；网页内部 blob/data 链接暂不支持。"
        }

        return executeWithSafeRedirects(url, userAgent, cookie, referer).use { response ->
            val body = response.body
            val inspection = AudioDownloadResponsePolicy.inspect(
                statusCode = response.code,
                bodyAvailable = body != null,
                contentLength = body?.contentLength() ?: -1L,
                contentTypeHeader = response.header("Content-Type"),
                maxAudioBytes = maxAudioBytes,
            )
            val responseType = when (inspection) {
                is AudioDownloadResponseInspection.Accepted -> inspection.responseType
                is AudioDownloadResponseInspection.Rejected -> throw IOException(inspection.errorMessage)
            }
            val downloadBody = body ?: throw IOException("网站没有返回音频文件。")
            val mime = responseType.ifBlank { mimeTypeHint.orEmpty() }
            val filename = URLUtil.guessFileName(
                response.request.url.toString(),
                response.header("Content-Disposition") ?: disposition,
                mime,
            )
            val extension = File(filename).extension.lowercase()
            val inferred = AudioFormatResolver.inferExtension(mime) { mimeType ->
                MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType)
            }
            val finalExtension = AudioFormatResolver.resolveExtension(extension, inferred)
                ?: throw IOException("无法识别音频格式（${mime.ifBlank { "未知类型" }}）。")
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
                downloadBody.byteStream().use { input ->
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

        for (hop in 0..AudioDownloadRedirectPolicy.maxRedirects) {
            val currentUri = Uri.parse(currentUrl)
            if (!AudioDownloadRedirectTargetPolicy.isSupportedTarget(currentUri.scheme, currentUri.host)) {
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
                    val headers = AudioDownloadRequestHeaderPolicy.resolve(
                        currentScheme = currentUri.scheme,
                        currentHost = currentUri.host,
                        cookieHost = cookieHost,
                        refererScheme = refererScheme,
                        refererHost = refererHost,
                        cookie = cookie,
                        originalReferer = referer,
                    )
                    headers.cookie?.let { header("Cookie", it) }
                    headers.referer?.let { header("Referer", it) }
                }
                .build()

            val response = client.newCall(request).execute()
            if (!AudioDownloadRedirectPolicy.isRedirectStatusCode(response.code)) return response

            val location = response.header("Location")
            val next = location?.let { response.request.url.resolve(it) }
            response.close()
            if (next == null) throw IOException("下载站返回了不完整的重定向地址。")
            val nextUri = Uri.parse(next.toString())
            if (!AudioDownloadRedirectTargetPolicy.isSupportedTarget(nextUri.scheme, nextUri.host)) {
                throw IOException("下载站重定向到了不支持的地址。")
            }
            if (AudioDownloadRedirectPolicy.hasReachedMaximumRedirects(hop)) {
                throw IOException("下载重定向次数过多。")
            }
            currentUrl = next.toString()
        }
        throw IOException("下载重定向次数过多。")
    }

    private fun hasAudioSignature(file: File, extension: String): Boolean {
        val head = ByteArray(16)
        val count = file.inputStream().use { it.read(head) }
        return AudioFileSignature.matches(head, count, extension)
    }

    private const val fallbackUserAgent = "Mozilla/5.0 (Linux; Android) AppleWebKit/537.36 Chrome/124.0 Mobile Safari/537.36"
}
