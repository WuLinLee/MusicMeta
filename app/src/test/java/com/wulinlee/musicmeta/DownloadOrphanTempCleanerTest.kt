package com.wulinlee.musicmeta

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadOrphanTempCleanerTest {
    @Test
    fun deletesOnlyOldUnreferencedDirectChildrenOfIncomingAudio() {
        val root = Files.createTempDirectory("musicmeta-incoming").toFile()
        val outside = Files.createTempDirectory("musicmeta-outside").toFile()
        try {
            val oldOrphan = File(root, "old-orphan.flac").apply {
                writeText("orphan")
                setLastModified(1_000L)
            }
            val active = File(root, "active-download.flac").apply {
                writeText("active")
                setLastModified(1_000L)
            }
            val recent = File(root, "recent.flac").apply {
                writeText("recent")
                setLastModified(System.currentTimeMillis())
            }
            val nestedDirectory = File(root, "nested").apply { mkdirs() }
            val nestedFile = File(nestedDirectory, "nested.flac").apply {
                writeText("do not walk")
                setLastModified(1_000L)
            }
            val externalFile = File(outside, "user-audio.flac").apply {
                writeText("outside")
                setLastModified(1_000L)
            }

            val removed = DownloadOrphanTempCleaner.deleteOrphans(
                incomingAudioDirectory = root,
                protectedPaths = setOf(active.canonicalPath),
                olderThanEpochMillis = System.currentTimeMillis() - 60_000L,
            )

            assertTrue(removed.any { it == oldOrphan.canonicalFile })
            assertFalse(oldOrphan.exists())
            assertTrue(active.exists())
            assertTrue(recent.exists())
            assertTrue(nestedFile.exists())
            assertTrue(externalFile.exists())
        } finally {
            root.deleteRecursively()
            outside.deleteRecursively()
        }
    }

    @Test
    fun stagingNameIsDeterministicAndDoesNotExposeUnsafeTaskIdCharacters() {
        assertTrue(
            TaskMediaPublisher.stagingDisplayName("task/secret:42", "Song.flac")
                .matches(Regex("""\.musicmeta-tasksecret42\.pending\.flac""")),
        )
    }
}
