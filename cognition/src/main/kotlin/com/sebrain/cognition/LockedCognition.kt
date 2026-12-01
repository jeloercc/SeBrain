// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 julian M

package com.sebrain.cognition

import com.sebrain.core.crypto.CapturePayload
import com.sebrain.core.crypto.InboxKey
import com.sebrain.core.crypto.InboxSegmentCodec
import com.sebrain.core.crypto.OutboxEntryCodec
import com.sebrain.core.crypto.VaultKeyException
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.PublicKey
import java.time.Instant

/**
 * Locked-phone cognition, one capture at a time (Balanced mode; docs/design-vault-session.md).
 * It never touches the vault: it reads a queue entry with K_inbox (usable while locked in
 * Balanced mode), runs the extraction, and writes the result to the outbox, encrypted to the
 * K_outbox public key. The queue entry stays until the merge after unlock has stored the result.
 */
class LockedCognition(
    private val queue: CognitionQueue,
    private val outbox: Outbox,
    /** The K_outbox public key, or null if it was never created (it is created while unlocked). */
    private val outboxKey: () -> PublicKey?,
    private val outboxKeyId: Byte,
    private val agree: (Byte, PublicKey) -> ByteArray = InboxKey::agree,
    private val now: () -> Instant = Instant::now,
) {
    /** What the model produced for one capture, and which model produced it. */
    class Extracted(val result: Extraction.Result, val model: String)

    enum class Step {
        /** An outbox entry was written. */
        DONE,

        /** The queue entry could not be read and was deleted; its capture stays in the vault for the unlocked worker. */
        DROPPED,

        /** Nothing left without an outbox entry. */
        EMPTY,
        NO_OUTBOX_KEY,
        OUTBOX_FULL,
    }

    /** [status] is the extraction's status for [Step.DONE]. */
    data class Outcome(val step: Step, val status: String? = null)

    /**
     * Processes the oldest queue entry that has no outbox entry yet. [extract] runs the model;
     * if it throws (engine error, the user came back), nothing is written and the entry stays.
     */
    fun next(extract: (CapturePayload) -> Extracted): Outcome {
        queue.expire()
        if (outbox.isFull()) return Outcome(Step.OUTBOX_FULL)
        val entry = queue.entries().firstOrNull { !outbox.has(it.segmentId) } ?: return Outcome(Step.EMPTY)
        val recipient = outboxKey() ?: return Outcome(Step.NO_OUTBOX_KEY)
        val payload = read(entry) ?: return Outcome(Step.DROPPED).also { queue.remove(entry.segmentId) }
        val extracted = extract(payload)
        val result = OutboxEntry.of(entry.segmentId, extracted.result, extracted.model, now().toString())
        val plaintext = result.encode()
        try {
            outbox.write(entry.segmentId, OutboxEntryCodec.encrypt(plaintext, recipient, outboxKeyId, entry.segmentId))
        } finally {
            plaintext.fill(0)
        }
        return Outcome(Step.DONE, result.status)
    }

    /** The capture in a queue entry, or null if it can never be read. */
    private fun read(entry: CognitionQueue.Entry): CapturePayload? {
        val parsed = try {
            InboxSegmentCodec.decrypt(entry.file.readBytes(), agree)
        } catch (e: VaultKeyException) {
            return null
        } catch (e: GeneralSecurityException) {
            return null
        } catch (e: IllegalArgumentException) {
            return null
        } catch (e: IOException) {
            return null
        }
        try {
            if (parsed.segmentId != entry.segmentId) return null
            return runCatching { CapturePayload.decode(parsed.plaintext) }.getOrNull()
        } finally {
            parsed.plaintext.fill(0)
        }
    }
}
