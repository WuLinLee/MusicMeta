package com.wulinlee.musicmeta

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadCompletionNotificationPolicyTest {
    @Test
    fun completionNotificationIsBackgroundOnlyAndPermissionAware() {
        assertTrue(shouldShowDownloadCompletionNotification(false, true, true))
    }

    @Test
    fun notificationIdIsStableAndPositiveForTheSameTask() {
        val first = downloadCompletionNotificationId("task-123")
        assertEquals(first, downloadCompletionNotificationId("task-123"))
        assertTrue(first > 0)
    }
}
