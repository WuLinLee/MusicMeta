package com.wulinlee.musicmeta

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadTaskContractsTest {
    @Test
    fun allowsOnlyTheDeclaredForwardPipeline() {
        val pipeline = listOf(
            DownloadTaskStage.QUEUED,
            DownloadTaskStage.RESOLVING,
            DownloadTaskStage.DOWNLOADING,
            DownloadTaskStage.TAGGING,
            DownloadTaskStage.PUBLISHING,
            DownloadTaskStage.COMPLETED,
        )
        pipeline.zipWithNext().forEach { (current, next) ->
            assertTrue("$current should advance to $next", current.canTransitionTo(next))
        }
        assertFalse(DownloadTaskStage.QUEUED.canTransitionTo(DownloadTaskStage.DOWNLOADING))
        assertFalse(DownloadTaskStage.RESOLVING.canTransitionTo(DownloadTaskStage.TAGGING))
        assertFalse(DownloadTaskStage.DOWNLOADING.canTransitionTo(DownloadTaskStage.PUBLISHING))
    }

    @Test
    fun everyActiveStageCanFailOrBeCancelled() {
        listOf(
            DownloadTaskStage.QUEUED,
            DownloadTaskStage.RESOLVING,
            DownloadTaskStage.DOWNLOADING,
            DownloadTaskStage.TAGGING,
            DownloadTaskStage.PUBLISHING,
        ).forEach { stage ->
            assertTrue(stage.canTransitionTo(DownloadTaskStage.FAILED))
            assertTrue(stage.canTransitionTo(DownloadTaskStage.CANCELLED))
        }
    }

    @Test
    fun terminalStagesCannotBeReopenedOrMoved() {
        listOf(
            DownloadTaskStage.COMPLETED,
            DownloadTaskStage.FAILED,
            DownloadTaskStage.CANCELLED,
        ).forEach { stage ->
            DownloadTaskStage.values().forEach { next ->
                assertFalse("$stage must not transition to $next", stage.canTransitionTo(next))
            }
        }
    }

    @Test
    fun repeatedStageUpdatesAreNotTransitions() {
        DownloadTaskStage.values().forEach { stage ->
            assertFalse(stage.canTransitionTo(stage))
        }
    }

    @Test
    fun retryPolicyAllowsOnlyTransientFailuresAndHonorsItsLimit() {
        assertTrue(DownloadRetryPolicy.shouldRetry(DownloadTaskErrorCategory.NETWORK_UNAVAILABLE, 0))
        assertTrue(DownloadRetryPolicy.shouldRetry(DownloadTaskErrorCategory.NETWORK_TIMEOUT, 2))
        assertTrue(DownloadRetryPolicy.shouldRetry(DownloadTaskErrorCategory.HTTP_SERVER_ERROR, 1))
        assertFalse(DownloadRetryPolicy.shouldRetry(DownloadTaskErrorCategory.NETWORK_TIMEOUT, 3))

        listOf(
            DownloadTaskErrorCategory.HTTP_TOO_MANY_REQUESTS,
            DownloadTaskErrorCategory.HTTP_AUTH_REJECTED,
            DownloadTaskErrorCategory.ACCESS_CHALLENGE,
            DownloadTaskErrorCategory.INVALID_AUDIO_SIGNATURE,
            DownloadTaskErrorCategory.NON_AUDIO_RESPONSE,
            DownloadTaskErrorCategory.UNSUPPORTED_REDIRECT,
            DownloadTaskErrorCategory.FORMAT_MISMATCH,
            DownloadTaskErrorCategory.STORAGE_PERMISSION,
            DownloadTaskErrorCategory.STORAGE_IO,
            DownloadTaskErrorCategory.USER_CANCELLED,
            DownloadTaskErrorCategory.UNKNOWN,
        ).forEach { category ->
            assertFalse("$category must not retry", DownloadRetryPolicy.shouldRetry(category, 0))
        }
    }

    @Test
    fun destinationPathsAndPublicationUrisAreRedactedFromDiagnostics() {
        val treeUri = "content://com.android.externalstorage.documents/tree/primary%3ADownload"
        val mediaUri = "content://media/external/downloads/123"
        val incomingPath = "/data/user/0/com.wulinlee.musicmeta/cache/incoming-audio/test.mp3"
        val preparedPath = "/data/user/0/com.wulinlee.musicmeta/cache/incoming-audio/prepared.mp3"

        val destination = DownloadTaskDestination.safTree(treeUri)
        val submission = DownloadTaskSubmission(
            taskId = "task-1",
            batchId = "batch-1",
            source = DownloadTaskSourceReference("flac", "netease", "source-id"),
            track = DownloadTaskTrackMetadata("标题", "歌手", "专辑"),
            selectedQuality = "FLAC",
            namingFormat = "song_artist",
            subfolderName = null,
            writeAudioTags = true,
            downloadLyrics = true,
            saveWordByWordLyrics = false,
            saveTranslatedLyrics = true,
            saveRomanizationLyrics = false,
            destination = destination,
        )
        val receipt = DownloadTaskPublicationReceipt(
            DownloadTaskDestinationKind.SAF_TREE,
            mediaUri,
            isPending = true,
        )
        val record = DownloadTaskRecord(
            submission = submission,
            stage = DownloadTaskStage.PUBLISHING,
            progressPercent = 50,
            retryCount = 0,
            incomingAudioPath = incomingPath,
            preparedAudioPath = preparedPath,
            publicationReceipt = receipt,
            createdAtEpochMillis = 1L,
            updatedAtEpochMillis = 2L,
        )

        val diagnostic = listOf(destination, submission, receipt, record).joinToString(" | ")
        listOf(treeUri, mediaUri, incomingPath, preparedPath).forEach {
            assertFalse("Diagnostic must redact $it", diagnostic.contains(it))
        }
        assertTrue(diagnostic.contains("[REDACTED]"))
    }

    @Test
    fun downloadCompletionNotificationRequiresBackgroundAndGrantedPermission() {
        assertTrue(shouldShowDownloadCompletionNotification(false, true, true))
        assertFalse(shouldShowDownloadCompletionNotification(true, true, true))
        assertFalse(shouldShowDownloadCompletionNotification(false, false, true))
        assertFalse(shouldShowDownloadCompletionNotification(false, true, false))
    }

    @Test
    fun downloadCompletionLocationUsesDestinationTypeAndOptionalSubfolder() {
        val submission = DownloadTaskSubmission(
            taskId = "task-location", batchId = null,
            source = DownloadTaskSourceReference("gdstudio", "netease", "song"),
            track = DownloadTaskTrackMetadata("标题", "歌手", "专辑"),
            selectedQuality = "FLAC", namingFormat = "song_artist",
            subfolderName = "网易云歌单", writeAudioTags = false,
            downloadLyrics = false, saveWordByWordLyrics = false,
            saveTranslatedLyrics = false, saveRomanizationLyrics = false,
            destination = DownloadTaskDestination.mediaStore(),
        )
        assertEquals("音乐目录/网易云歌单", downloadTaskSavedLocation(submission))
        assertEquals("所选文件夹", downloadTaskSavedLocation(submission.copy(
            subfolderName = null,
            destination = DownloadTaskDestination.safTree(
                "content://com.android.externalstorage.documents/tree/primary%3AMusic",
            ),
        )))
    }

    @Test
    fun submissionDoesNotAcceptSensitiveNetworkMaterial() {
        val submission = DownloadTaskSubmission(
            taskId = "task-42",
            batchId = null,
            source = DownloadTaskSourceReference("gdstudio", "netease", "track-42"),
            track = DownloadTaskTrackMetadata("标题", "歌手", "专辑"),
            selectedQuality = "320k",
            namingFormat = "song_artist",
            subfolderName = null,
            writeAudioTags = false,
            downloadLyrics = false,
            saveWordByWordLyrics = false,
            saveTranslatedLyrics = false,
            saveRomanizationLyrics = false,
            destination = DownloadTaskDestination.mediaStore(),
        )
        val diagnostic = submission.toString()
        assertTrue(diagnostic.contains("task-42"))
        assertFalse(diagnostic.contains("https://"))
        assertFalse(diagnostic.contains("Cookie"))
        assertFalse(diagnostic.contains("sign="))
        assertFalse(diagnostic.contains("time="))
    }
}
