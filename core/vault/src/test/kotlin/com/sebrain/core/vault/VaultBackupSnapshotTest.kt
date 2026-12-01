// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 julian M

package com.sebrain.core.vault

import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class VaultBackupSnapshotTest {
    private val record = VaultBackupSnapshot.Record(
        CaptureRecord(
            UUID.randomUUID(),
            "sha",
            "2026-11-11T22:00:00Z",
            "America/Chicago",
            "note",
            "subject",
            "body",
        ),
        "Title",
        "2026-11-11T22:01:00Z",
        listOf("tag"),
        listOf("Target"),
        "Redes/TCP",
    )

    private val conversation = VaultBackupSnapshot.Conversation(
        "Kernels",
        "2026-11-12T10:00:00Z",
        "2026-11-12T10:05:00Z",
        "They listed kernel types.",
        2,
        listOf(
            VaultBackupSnapshot.Message(true, "List the kernel types", "2026-11-12T10:00:00Z"),
            VaultBackupSnapshot.Message(false, "Monolithic, microkernel.", "2026-11-12T10:00:09Z"),
        ),
    )

    @Test
    fun logicalSnapshotRoundTrips() {
        val restored = VaultBackupSnapshot.decode(VaultBackupSnapshot.encode(listOf(record), listOf(conversation)))

        assertEquals(listOf(record), restored.records)
        assertEquals(listOf(conversation), restored.conversations)
    }

    @Test
    fun aVersionOneSnapshotIsStillReadAndHasNoConversations() {
        val old = VaultBackupSnapshot.encode(listOf(record), version = 1)
        val restored = VaultBackupSnapshot.decode(old)

        // Version 1 has neither conversations nor paths.
        assertEquals(listOf(record.copy(path = null)), restored.records)
        assertEquals(emptyList<VaultBackupSnapshot.Conversation>(), restored.conversations)

        val v2 = VaultBackupSnapshot.decode(VaultBackupSnapshot.encode(listOf(record), listOf(conversation), version = 2))
        assertEquals(listOf(record.copy(path = null)), v2.records)
        assertEquals(listOf(conversation), v2.conversations)
    }

    private val privateBrain = VaultBackupSnapshot.BrainSetting(
        "Personal", "{\"folder\":\"Personal\"}", "Answer briefly", "gemma-4-E4B", BrainRegistry.DEVICE,
        "2026-11-15T10:00:00Z", "2026-11-16T10:00:00Z",
    )
    private val openBrain = privateBrain.copy(name = "Redes", scope = "{\"folder\":\"Redes\"}", instructions = "", model = null, egress = BrainRegistry.EXTERNAL)

    @Test
    fun versionFourKeepsBrainsPinsAndTheBrainOfEachConversation() {
        val pin = VaultBackupSnapshot.Pin("Personal", record.capture.segmentId, 2)
        val inBrain = conversation.copy(brain = "Personal")
        val bytes = VaultBackupSnapshot.encode(listOf(record), listOf(inBrain, conversation), brains = listOf(privateBrain, openBrain), pins = listOf(pin))

        val restored = VaultBackupSnapshot.decode(bytes)

        assertEquals(4, restored.version)
        assertEquals(listOf(privateBrain, openBrain), restored.brains)
        assertEquals(listOf(pin), restored.pins)
        assertEquals(listOf(inBrain, conversation), restored.conversations)
    }

    @Test
    fun aVersionThreeSnapshotSaysItHasNoBrainSettings() {
        val v3 = VaultBackupSnapshot.decode(VaultBackupSnapshot.encode(listOf(record), listOf(conversation), version = 3))

        // Restore treats this as "settings unknown" and makes every brain private.
        assertEquals(3, v3.version)
        assertEquals(emptyList<VaultBackupSnapshot.BrainSetting>(), v3.brains)
        assertEquals(listOf(record), v3.records)
        assertEquals(listOf(conversation), v3.conversations)
    }

    @Test
    fun aSnapshotFromANewerAppIsRejected() {
        val bytes = VaultBackupSnapshot.encode(listOf(record))
        bytes[7] = 9 // The version is the int after the 4-byte magic.
        assertThrows(IllegalArgumentException::class.java) { VaultBackupSnapshot.decode(bytes) }
    }
}
