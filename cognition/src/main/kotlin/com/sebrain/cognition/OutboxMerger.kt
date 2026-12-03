// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 julian M

package com.sebrain.cognition

import com.sebrain.core.crypto.OutboxEntryCodec
import com.sebrain.core.crypto.VaultKeyException
import com.sebrain.core.vault.ExtractionStore
import com.sebrain.core.vault.VaultSession
import com.sebrain.core.vault.VaultSessionClosingException
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.PublicKey

/**
 * Moves outbox entries into the vault after unlock. Each entry is decrypted with K_outbox
 * (refused by the Keystore while locked), stored in one transaction, and only then deleted,
 * with its queue entry. It can stop at any point and be repeated: an entry whose capture is no
 * longer pending is only deleted.
 */
class OutboxMerger(
    private val outbox: Outbox,
    private val queue: CognitionQueue,
    /** ECDH with K_outbox. */
    private val agree: (Byte, PublicKey) -> ByteArray,
    private val target: Target,
) {
    enum class Applied { MERGED, ALREADY_DONE, NO_CAPTURE }

    /** Where entries go. It throws [VaultKeyException] or [VaultSessionClosingException] when the vault cannot open. */
    fun interface Target {
        fun apply(entry: OutboxEntry): Applied
    }

    data class Result(
        val merged: Int,
        val alreadyDone: Int,
        val noCapture: Int,
        val quarantined: Int,
        /** Entries from a newer version, left in place. */
        val kept: Int,
        /** Why the merge stopped early (locked, key missing, vault closing), or null. */
        val stoppedBy: Exception?,
    )

    @Synchronized
    fun run(): Result {
        var merged = 0
        var alreadyDone = 0
        var noCapture = 0
        var quarantined = 0
        var kept = 0
        var stoppedBy: Exception? = null
        for (file in outbox.entries()) {
            val entry = try {
                read(file.readBytes())
            } catch (e: VaultKeyException) {
                stoppedBy = e
                break
            } catch (e: OutboxEntry.UnsupportedSchema) {
                kept++
                continue
            } catch (e: GeneralSecurityException) {
                quarantined += quarantine(file)
                continue
            } catch (e: IllegalArgumentException) {
                quarantined += quarantine(file)
                continue
            } catch (e: IOException) {
                quarantined += quarantine(file)
                continue
            }
            if (file.name != "${entry.segmentId}.obx") {
                quarantined += quarantine(file)
                continue
            }
            val applied = try {
                target.apply(entry)
            } catch (e: VaultKeyException) {
                stoppedBy = e
                break
            } catch (e: VaultSessionClosingException) {
                stoppedBy = e
                break
            }
            when (applied) {
                Applied.MERGED -> merged++
                Applied.ALREADY_DONE -> alreadyDone++
                Applied.NO_CAPTURE -> noCapture++
            }
            outbox.remove(file)
            queue.remove(entry.segmentId)
        }
        return Result(merged, alreadyDone, noCapture, quarantined, kept, stoppedBy)
    }

    /** An unreadable entry is set aside. Its capture is still pending, so its queue entry is processed again. */
    private fun quarantine(file: java.io.File): Int {
        outbox.quarantine(file)
        return 1
    }

    private fun read(blob: ByteArray): OutboxEntry {
        val parsed = OutboxEntryCodec.decrypt(blob, agree)
        try {
            val entry = OutboxEntry.decode(parsed.payload)
            require(entry.segmentId == parsed.segmentId) { "Segment id mismatch" }
            return entry
        } finally {
            parsed.payload.fill(0)
        }
    }

    /** The vault as the merge's [Target]: fills the capture's extraction only while it is still pending. */
    class VaultTarget(private val session: VaultSession) : Target {
        override fun apply(entry: OutboxEntry): Applied = session.withDatabase { db ->
            val store = ExtractionStore(db)
            val (id, status) = store.statusBySegment(entry.segmentId.toString()) ?: return@withDatabase Applied.NO_CAPTURE
            if (status != ExtractionStore.STATUS_PENDING) return@withDatabase Applied.ALREADY_DONE
            val fields = entry.fields
            if (fields == null) {
                store.fail(id, entry.failureCode ?: "unknown", entry.attempts)
            } else {
                store.save(
                    id,
                    ExtractionStore.Extracted(fields.people, fields.dates, fields.topics, fields.tasks, fields.title, entry.model, entry.extractedAt),
                    entry.attempts,
                )
            }
            Applied.MERGED
        }
    }
}
