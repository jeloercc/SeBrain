// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 julian M

package com.sebrain.cognition

import com.sebrain.core.crypto.CapturePayload
import com.sebrain.core.crypto.OutboxEntryCodec
import com.sebrain.core.crypto.VaultKeyException
import java.io.File
import java.time.Instant
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class LockedCognitionTest {
    private val f = LockedFixture()
    private var outboxPublic = { f.outboxKey.public }
    private val seen = mutableListOf<String>()
    private val cognition get() = LockedCognition(f.queue, f.outbox, { outboxPublic() }, 1, f.inboxAgree) { Instant.parse("2026-12-02T03:00:00Z") }

    private fun extract(payload: CapturePayload): LockedCognition.Extracted {
        seen += payload.text
        return LockedCognition.Extracted(LockedFixture.valid(), "gemma.litertlm")
    }

    @After
    fun tearDown() {
        f.delete()
    }

    @Test
    fun aQueuedCaptureEndsUpEncryptedInTheOutboxAndStaysQueuedUntilTheMerge() {
        val id = f.enqueue("Dentist with Ana on Thursday")
        val outcome = cognition.next(::extract)
        assertEquals(LockedCognition.Outcome(LockedCognition.Step.DONE, OutboxEntry.STATUS_OK), outcome)
        assertEquals(listOf("Dentist with Ana on Thursday"), seen)
        assertTrue(f.outbox.has(id))
        assertEquals("the queue entry stays until the merge", 1, f.queue.size())

        val file = f.outbox.entries().single()
        assertFalse("no plaintext on disk", String(file.readBytes(), Charsets.ISO_8859_1).contains("Dentist"))
        val entry = OutboxEntry.decode(OutboxEntryCodec.decrypt(file.readBytes(), f.outboxAgree).payload)
        assertEquals(id, entry.segmentId)
        assertEquals(LockedFixture.FIELDS, entry.fields)
        assertEquals("2026-12-02T03:00:00Z", entry.extractedAt)
    }

    @Test
    fun capturesAlreadyInTheOutboxAreNotProcessedTwice() {
        f.enqueue("one")
        f.enqueue("two")
        assertEquals(LockedCognition.Step.DONE, cognition.next(::extract).step)
        assertEquals(LockedCognition.Step.DONE, cognition.next(::extract).step)
        assertEquals(LockedCognition.Step.EMPTY, cognition.next(::extract).step)
        assertEquals(2, seen.size)
        assertEquals(setOf("one", "two"), seen.toSet())
    }

    @Test
    fun aModelErrorWritesNothingAndKeepsTheCapture() {
        f.enqueue("text")
        assertThrows(IllegalStateException::class.java) { cognition.next { error("engine") } }
        assertEquals(0, f.outbox.size())
        assertEquals(1, f.queue.size())
        assertEquals(LockedCognition.Step.DONE, cognition.next(::extract).step)
    }

    @Test
    fun withoutAnOutboxKeyNothingIsDecrypted() {
        f.enqueue("text")
        outboxPublic = { null }
        assertEquals(LockedCognition.Step.NO_OUTBOX_KEY, cognition.next(::extract).step)
        assertTrue(seen.isEmpty())
        assertEquals(1, f.queue.size())
    }

    @Test
    fun anUnreadableEntryIsDroppedAndItsCaptureLeftToTheVault() {
        val id = f.enqueue("text")
        File(f.queue.dir, "$id.seg").writeBytes(ByteArray(300))
        assertEquals(LockedCognition.Step.DROPPED, cognition.next(::extract).step)
        assertEquals(0, f.queue.size())
        assertEquals(0, f.outbox.size())
    }

    @Test
    fun aStrictKeyThatRefusesWhileLockedDropsTheEntry() {
        f.enqueue("text")
        val refusing = LockedCognition(f.queue, f.outbox, { f.outboxKey.public }, 1, { _, _ -> throw VaultKeyException.DeviceLocked() })
        assertEquals(LockedCognition.Step.DROPPED, refusing.next(::extract).step)
        assertTrue(seen.isEmpty())
    }

    @Test
    fun aFullOutboxStopsBeforeDecrypting() {
        val full = Outbox(f.outbox.dir, maxEntries = 1)
        f.enqueue("one")
        f.enqueue("two")
        val limited = LockedCognition(f.queue, full, { f.outboxKey.public }, 1, f.inboxAgree)
        assertEquals(LockedCognition.Step.DONE, limited.next(::extract).step)
        assertEquals(LockedCognition.Step.OUTBOX_FULL, limited.next(::extract).step)
        assertEquals(1, seen.size)
    }
}
