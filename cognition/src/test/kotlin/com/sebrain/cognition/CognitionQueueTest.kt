// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 julian M

package com.sebrain.cognition

import java.io.File
import java.nio.file.Files
import java.util.UUID
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CognitionQueueTest {
    private val root = Files.createTempDirectory("queue").toFile()
    private var now = 1_000_000_000_000L
    private val queue = CognitionQueue(File(root, "queue"), maxAgeMs = 1_000, now = { now })

    @After
    fun tearDown() {
        root.deleteRecursively()
    }

    private fun segment(id: UUID = UUID.randomUUID(), modified: Long = now): Pair<UUID, File> =
        id to File(root, "$id.seg").apply { writeText("encrypted"); setLastModified(modified) }

    @Test
    fun addMovesTheSegmentWithoutLeavingACopy() {
        val (id, file) = segment()
        assertTrue(queue.add(file, id))
        assertFalse("the inbox copy is gone", file.exists())
        assertEquals(listOf(id), queue.entries().map { it.segmentId })
        assertTrue(queue.remove(id))
        assertEquals(0, queue.size())
    }

    @Test
    fun entriesAreOldestFirst() {
        val (newer, newerFile) = segment(modified = now - 100)
        val (older, olderFile) = segment(modified = now - 500)
        queue.add(newerFile, newer)
        queue.add(olderFile, older)
        assertEquals(listOf(older, newer), queue.entries().map { it.segmentId })
    }

    @Test
    fun entriesOlderThanTheMaximumAgeAreDeleted() {
        val (old, oldFile) = segment(modified = now - 2_000)
        val (fresh, freshFile) = segment(modified = now - 10)
        queue.add(oldFile, old)
        queue.add(freshFile, fresh)
        assertEquals(1, queue.expire())
        assertEquals(listOf(fresh), queue.entries().map { it.segmentId })
    }

    @Test
    fun retainOnlyAndClearDeleteWhatIsNotNeeded() {
        val ids = (1..3).map { segment().also { (id, f) -> queue.add(f, id) }.first }
        assertEquals(2, queue.retainOnly { it == ids[1] })
        assertEquals(listOf(ids[1]), queue.entries().map { it.segmentId })
        assertEquals(1, queue.clear())
        assertEquals(0, queue.size())
    }

    @Test
    fun strayFilesInTheQueueAreDeleted() {
        queue.dir.mkdirs()
        File(queue.dir, "not-a-uuid.seg").writeText("x")
        File(queue.dir, "${UUID.randomUUID()}.tmp").writeText("x")
        assertTrue(queue.entries().isEmpty())
        assertEquals(0, queue.dir.listFiles()!!.size)
    }

    @Test
    fun theDefaultMaximumAgeIsSevenDays() {
        assertEquals(7L * 24 * 3600 * 1000, CognitionQueue.MAX_AGE_MS)
    }
}
