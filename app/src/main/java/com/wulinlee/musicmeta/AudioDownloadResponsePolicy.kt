package com.wulinlee.musicmeta

internal sealed interface AudioDownloadResponseInspection {
    data class Accepted(val responseType: String) : AudioDownloadResponseInspection
    data class Rejected(val errorMessage: String) : AudioDownloadResponseInspection
}

/**
 * Checks response metadata before an audio body is written to disk.
 * This policy is deliberately independent of OkHttp and Android.
 */
internal object AudioDownloadResponsePolicy {
    fun inspect(
        statusCode: Int,
        bodyAvailable: Boolean,
        contentLength: Long,
        contentTypeHeader: String?,
        maxAudioBytes: Long,
    ): AudioDownloadResponseInspection {
        if (statusCode !in 200..299) {
            return AudioDownloadResponseInspection.Rejected("下载失败：HTTP $statusCode")
        }
        if (!bodyAvailable) {
            return AudioDownloadResponseInspection.Rejected("网站没有返回音频文件。")
        }
        if (contentLength > maxAudioBytes) {
            return AudioDownloadResponseInspection.Rejected("文件大于 1.5 GB，暂不下载。")
        }

        val responseType = contentTypeHeader
            ?.substringBefore(';')
            ?.trim()
            ?.lowercase()
            .orEmpty()
        if (responseType == "text/html" || responseType.contains("json")) {
            return AudioDownloadResponseInspection.Rejected(
                "拿到的是网页或接口响应，不是音频。请在网站内点击正常的下载按钮。",
            )
        }

        return AudioDownloadResponseInspection.Accepted(responseType)
    }
}
