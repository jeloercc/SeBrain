// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 julian M

package com.sebrain.cognition

import com.sebrain.core.crypto.VaultKeyException
import java.io.File
import java.time.Instant
import java.util.UUID
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OutboxMergerTest {
    private val f = LockedFixture()

    /** A vault stand-in: captures by segment id, with their extraction status. */
    private val vault = mutableMapOf<UUID, String>()
    private val stored = mutableMapOf<UUID, OutboxEntry>()
    private var vaultRefuses: Exception? = null

    private val target = OutboxMerger.Target { entry ->
        vaultRefuses?.let { throw it }
        when (vault[entry.segmentId]) {
            null -> OutboxMerger.Applied.NO_CAPTURE
            "pending" -> OutboxMerger.Applied.MERGED.also { vault[entry.segmentId] = entry.status; stored[entry.segmentId] = entry }
            else -> OutboxMerger.Applied.ALREADY_DONE
        }
    }

    private fun merger(agree: (Byte, java.security.PublicKey) -> ByteArray = f.outboxAgree) = OutboxMerger(f.outbox, f.queue, agree, target)

    /** Queues [count] captures that are pending in the vault and processes them while "locked". */
    private fun processWhileLocked(count: Int): List<UUID> {
        val ids = (1..count).map { f.enqueue("capture $it").also { id -> vault[id] = "pending" } }
        val locked = LockedCognition(f.queue, f.outbox, { f.outboxKey.public }, 1, f.inboxAgree) { Instant.EPOCH }
        repeat(count) { locked.next { LockedCognition.Extracted(LockedFixture.valid(), "m") } }
        return ids
    }

    @After
    fun tearDown() {
        f.delete()
    }

    @Test
    fun mergeStoresEachResultThenDeletesOutboxAndQueueEntries() {
        val ids = processWhileLocked(3)
        val result = merger().run()
        assertEquals(3, result.merged)
        assertNull(result.stoppedBy)
        ids.forEach { assertEquals("ok", vault[it]); assertEquals(LockedFixture.FIELDS, stored[it]!!.fields) }
        assertEquals(0, f.outbox.size())
        assertEquals("no lingering copies", 0, f.queue.size())
    }

    @Test
    fun whileLockedTheMergeStopsAndKeepsEverything() {
        processWhileLocked(2)
        val result = merger { _, _ -> throw VaultKeyException.DeviceLocked() }.run()
        assertTrue(result.stoppedBy is VaultKeyException.DeviceLocked)
        assertEquals(0, result.merged)
        assertEquals(2, f.outbox.size())
        assertEquals(2, f.queue.size())
    }

    @Test
    fun aClosedVaultStopsTheMergeAndKeepsTheEntry() {
        processWhileLocked(1)
        vaultRefuses = VaultKeyException.ScreenOff()
        assertTrue(merger().run().stoppedBy is VaultKeyException.ScreenOff)
        assertEquals(1, f.outbox.size())
        vaultRefuses = null
        assertEquals(1, merger().run().merged)
    }

    /** Death after COMMIT, before deleting the entry: the rerun only deletes it. */
    @Test
    fun mergingAgainIsHarmless() {
        val (id) = processWhileLocked(1)
        val copy = f.outbox.entries().single().readBytes()
        merger().run()
        File(f.outbox.dir, "$id.obx").writeBytes(copy)
        val again = merger().run()
        assertEquals(0, again.merged)
        assertEquals(1, again.alreadyDone)
        assertEquals(0, f.outbox.size())
    }

    @Test
    fun aCaptureTheUnlockedWorkerAlreadyExtractedIsNotOverwritten() {
        val (id) = processWhileLocked(1)
        vault[id] = "ok_retry"
        assertEquals(1, merger().run().alreadyDone)
        assertNull(stored[id])
        assertEquals(0, f.queue.size())
    }

    @Test
    fun aDeletedCaptureDropsItsEntry() {
        val (id) = processWhileLocked(1)
        vault.remove(id)
        assertEquals(1, merger().run().noCapture)
        assertEquals(0, f.outbox.size())
    }

    @Test
    fun aCorruptedEntryIsQuarantinedAndItsCaptureProcessedAgain() {
        val (id) = processWhileLocked(1)
        f.outbox.entries().single().writeBytes(ByteArray(5000))
        val result = merger().run()
        assertEquals(1, result.quarantined)
        assertEquals("pending", vault[id])
        assertEquals("the queue entry is kept for another try", 1, f.queue.size())
        val locked = LockedCognition(f.queue, f.outbox, { f.outboxKey.public }, 1, f.inboxAgree)
        assertEquals(LockedCognition.Step.DONE, locked.next { LockedCognition.Extracted(LockedFixture.valid(), "m") }.step)
        assertEquals(1, merger().run().merged)
    }

    @Test
    fun anEntryFromANewerVersionIsKept() {
        val id = UUID.randomUUID()
        val blob = com.sebrain.core.crypto.OutboxEntryCodec.encrypt("""{"schema":9}""".toByteArray(), f.outboxKey.public, 1, id)
        f.outbox.write(id, blob)
        assertEquals(1, merger().run().kept)
        assertEquals(1, f.outbox.size())
    }
}
