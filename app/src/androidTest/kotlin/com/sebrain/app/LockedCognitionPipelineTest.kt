// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 julian M

package com.sebrain.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.sebrain.cognition.CognitionQueue
import com.sebrain.cognition.Extraction
import com.sebrain.cognition.InboxImporter
import com.sebrain.cognition.LockedCognition
import com.sebrain.cognition.Outbox
import com.sebrain.cognition.OutboxMerger
import com.sebrain.core.crypto.OutboxKey
import com.sebrain.core.vault.CaptureStore
import com.sebrain.core.vault.ExtractionStore
import com.sebrain.ingest.Capture
import com.sebrain.ingest.IngestResult
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Balanced-mode locked cognition with real Keystore keys and a real vault: import queues the
 * segment, the locked step writes the outbox without the vault, the merge fills the extraction
 * and leaves no copies. Runs unlocked; the locked run itself is proven by the phone session
 * (scripts/run-locked-cognition-test.sh).
 */
@RunWith(AndroidJUnit4::class)
class LockedCognitionPipelineTest {
    private lateinit var vault: TestVault
    private lateinit var outboxKey: OutboxKey
    private lateinit var queue: CognitionQueue
    private lateinit var outbox: Outbox

    @Before
    fun setUp() {
        val name = "locked${System.nanoTime()}"
        vault = TestVault(InstrumentationRegistry.getInstrumentation().targetContext, name)
        outboxKey = OutboxKey("_$name")
        queue = CognitionQueue(File(vault.inbox, "queue"))
        outbox = Outbox(File(vault.dir, "outbox"))
    }

    @After
    fun tearDown() {
        outboxKey.delete()
        vault.deleteEverything()
    }

    private fun importer(queueBalanced: Boolean) = InboxImporter(
        vault.inbox, vault.session,
        agree = { keyId, peer -> (if (keyId == vault.strict.keyId) vault.strict else vault.balanced).agree(peer) },
        queue = queue, queueFor = { keyId -> queueBalanced && keyId == vault.balanced.keyId },
    )

    private val fields = Extraction.Fields(listOf("Laura"), listOf("2026-12-03"), listOf("work"), listOf(), "Meeting with Laura")

    @Test
    fun capturesAreExtractedWithoutTheVaultAndMergedAfter() {
        val ingestor = vault.ingestor()
        val ids = listOf("Reunión el jueves con Laura", "Factura pendiente").map {
            (ingestor.ingest(Capture(it, "share")) as IngestResult.Stored).segmentId
        }
        assertEquals(2, importer(queueBalanced = true).run().imported)
        assertEquals("segments left the inbox", 0, vault.segments().size)
        assertEquals("and wait in the queue", ids.toSet(), queue.entries().map { it.segmentId }.toSet())

        outboxKey.publicKey()
        vault.session.close()
        val locked = LockedCognition(queue, outbox, outboxKey::publicKeyOrNull, outboxKey.keyId, agree = { _, peer -> vault.balanced.agree(peer) })
        repeat(2) {
            assertEquals(LockedCognition.Step.DONE, locked.next { LockedCognition.Extracted(Extraction.Result(Extraction.Outcome.Valid(fields), 1), "test-model") }.step)
        }
        assertFalse("the locked step never opened the vault", vault.session.isOpen)
        assertEquals(2, outbox.size())

        val merged = OutboxMerger(outbox, queue, { _, peer -> outboxKey.agree(peer) }, OutboxMerger.VaultTarget(vault.session)).run()
        assertEquals(2, merged.merged)
        assertNull(merged.stoppedBy)
        assertEquals(0, outbox.size())
        assertEquals("no lingering copies", 0, queue.size())

        vault.session.withDatabase { db ->
            val store = ExtractionStore(db)
            for (id in ids) {
                val (captureId, status) = store.statusBySegment(id.toString())!!
                assertEquals(ExtractionStore.STATUS_OK, status)
                assertEquals("Meeting with Laura", store.get(captureId)!!.title)
            }
            assertEquals("capture text is intact", "Reunión el jueves con Laura", CaptureStore(db).findBySegmentId(ids[0])!!.text)
        }
    }

    @Test
    fun strictSegmentsAndDuplicatesAreNeverQueued() {
        val strictId = (vault.ingestor(vault.strict).ingest(Capture("Strict capture", "share")) as IngestResult.Stored).segmentId
        assertEquals(1, importer(queueBalanced = true).run().imported)
        assertEquals(0, queue.size())
        assertTrue(vault.session.withDatabase { CaptureStore(it).findBySegmentId(strictId) } != null)

        vault.ingestor().ingest(Capture("Balanced in Strict mode", "share"))
        assertEquals(1, importer(queueBalanced = false).run().imported)
        assertEquals("not queued when the mode is Strict", 0, queue.size())
    }
}
