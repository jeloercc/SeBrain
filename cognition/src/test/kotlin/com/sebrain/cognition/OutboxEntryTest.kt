// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 julian M

package com.sebrain.cognition

import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class OutboxEntryTest {
    private val id = UUID.randomUUID()

    @Test
    fun aValidExtractionRoundTrips() {
        val entry = OutboxEntry.of(id, LockedFixture.valid(attempts = 2), "gemma.litertlm", "2026-12-02T03:00:00Z")
        assertEquals(OutboxEntry.STATUS_OK_RETRY, entry.status)
        assertEquals(entry, OutboxEntry.decode(entry.encode()))
        assertEquals(LockedFixture.FIELDS, OutboxEntry.decode(entry.encode()).fields)
    }

    @Test
    fun aFailureKeepsOnlyItsCode() {
        val result = Extraction.Result(Extraction.Outcome.Invalid(Extraction.Failure.TRUNCATED), 2)
        val entry = OutboxEntry.decode(OutboxEntry.of(id, result, "m", "t").encode())
        assertEquals(OutboxEntry.STATUS_FAILED, entry.status)
        assertEquals("truncated", entry.failureCode)
        assertNull(entry.fields)
    }

    @Test
    fun anEntryFromANewerVersionIsReportedNotMisread() {
        assertThrows(OutboxEntry.UnsupportedSchema::class.java) { OutboxEntry.decode("""{"schema":2}""".toByteArray()) }
        assertThrows(IllegalArgumentException::class.java) { OutboxEntry.decode("not json".toByteArray()) }
        assertThrows(IllegalArgumentException::class.java) {
            OutboxEntry.decode("""{"schema":1,"segment_id":"$id","status":"weird","attempts":1,"failure_code":"x","model":"m","extracted_at":"t"}""".toByteArray())
        }
    }

    @Test
    fun fieldsAndFailureCodeAreMutuallyExclusive() {
        assertThrows(IllegalArgumentException::class.java) { OutboxEntry(id, OutboxEntry.STATUS_OK, 1, "x", LockedFixture.FIELDS, "m", "t") }
        assertThrows(IllegalArgumentException::class.java) { OutboxEntry(id, OutboxEntry.STATUS_FAILED, 1, null, null, "m", "t") }
    }
}
