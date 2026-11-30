package com.wulinlee.musicmeta

import org.junit.Assert.assertEquals
import org.junit.Test

class AudioDownloadResponsePolicyTest {
    private val maxAudioBytes = 100L

    @Test
    fun acceptsSuccessfulAudioResponse() {
        assertEquals(
            AudioDownloadResponseInspection.Accepted("audio/mpeg"),
            inspect(statusCode = 200, contentTypeHeader = "audio/mpeg"),
        )
    }

    @Test
    fun acceptsPartialContentResponse() {
        assertEquals(
            AudioDownloadResponseInspection.Accepted("audio/flac"),
            inspect(statusCode = 206, contentTypeHeader = "audio/flac"),
        )
    }

    @Test
    fun rejectsUnsuccessfulStatusBeforeCheckingMissingBody() {
        assertEquals(
            AudioDownloadResponseInspection.Rejected("下载失败：HTTP 404"),
            inspect(statusCode = 404, bodyAvailable = false),
        )
    }

    @Test
    fun rejectsMissingResponseBody() {
        assertEquals(
            AudioDownloadResponseInspection.Rejected("网站没有返回音频文件。"),
            inspect(bodyAvailable = false, contentLength = -1L),
        )
    }

    @Test
    fun rejectsContentLengthAboveTheLimit() {
        assertEquals(
            AudioDownloadResponseInspection.Rejected("文件大于 1.5 GB，暂不下载。"),
            inspect(contentLength = maxAudioBytes + 1),
        )
    }

    @Test
    fun acceptsContentLengthAtTheLimitAndUnknownLength() {
        assertEquals(
            AudioDownloadResponseInspection.Accepted("audio/mpeg"),
            inspect(contentLength = maxAudioBytes),
        )
        assertEquals(
            AudioDownloadResponseInspection.Accepted("audio/mpeg"),
            inspect(contentLength = -1L),
        )
    }

    @Test
    fun rejectsHtmlAndJsonResponses() {
        assertEquals(
            AudioDownloadResponseInspection.Rejected(
                "拿到的是网页或接口响应，不是音频。请在网站内点击正常的下载按钮。",
            ),
            inspect(contentTypeHeader = "text/html; charset=UTF-8"),
        )
        assertEquals(
            AudioDownloadResponseInspection.Rejected(
                "拿到的是网页或接口响应，不是音频。请在网站内点击正常的下载按钮。",
            ),
            inspect(contentTypeHeader = "application/problem+json"),
        )
    }

    @Test
    fun normalizesContentTypeBeforeReturningIt() {
        assertEquals(
            AudioDownloadResponseInspection.Accepted("audio/flac"),
            inspect(contentTypeHeader = "  Audio/FLAC ; codecs=flac "),
        )
    }

    private fun inspect(
        statusCode: Int = 200,
        bodyAvailable: Boolean = true,
        contentLength: Long = 50L,
        contentTypeHeader: String? = "audio/mpeg",
    ) = AudioDownloadResponsePolicy.inspect(
        statusCode = statusCode,
        bodyAvailable = bodyAvailable,
        contentLength = contentLength,
        contentTypeHeader = contentTypeHeader,
        maxAudioBytes = maxAudioBytes,
    )

    @Test
    fun leavesMissingContentTypeEmptyForTheExistingMimeHintFallback() {
        assertEquals(
            AudioDownloadResponseInspection.Accepted(""),
            inspect(contentTypeHeader = null),
        )
    }

    @Test
    fun rejectsOversizedHtmlBeforeCheckingItsContentType() {
        assertEquals(
            AudioDownloadResponseInspection.Rejected("文件大于 1.5 GB，暂不下载。"),
            inspect(
                contentLength = maxAudioBytes + 1,
                contentTypeHeader = "text/html",
            ),
        )
    }
}
