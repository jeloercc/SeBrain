// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 julian M

package com.sebrain.cognition

import java.io.File
import java.util.UUID

/**
 * Balanced mode's work queue for locked-phone cognition: the encrypted inbox segment of each
 * imported capture that still needs extraction, kept as `<segment id>.seg` (still encrypted to
 * K_inbox). The capture itself is already in the vault; this copy exists only so the phone can
 * extract it while locked, without opening the vault.
 *
 * An entry is deleted as soon as its capture is extracted, by either path, and after [maxAgeMs]
 * (then the unlocked worker extracts the capture from the vault). Files keep the segment's
 * modification time, so an entry's age is the capture's age.
 */
class CognitionQueue(
    val dir: File,
    private val maxAgeMs: Long = MAX_AGE_MS,
    private val now: () -> Long = System::currentTimeMillis,
) {
    class Entry(val segmentId: UUID, val file: File)

    /** Moves [segment] into the queue. If it cannot, the segment is deleted: no copy is left behind. */
    fun add(segment: File, segmentId: UUID): Boolean {
        dir.mkdirs()
        if (segment.renameTo(File(dir, "$segmentId$SUFFIX"))) return true
        segment.delete()
        return false
    }

    /** Oldest first. Files that are not queue entries are deleted. */
    fun entries(): List<Entry> = dir.listFiles().orEmpty()
        .mapNotNull { file ->
            val id = file.name.removeSuffix(SUFFIX).takeIf { file.isFile && file.name.endsWith(SUFFIX) }
                ?.let { runCatching { UUID.fromString(it) }.getOrNull() }
            if (id == null) file.deleteRecursively().let { null } else Entry(id, file)
        }
        .sortedWith(compareBy({ it.file.lastModified() }, { it.file.name }))

    fun size(): Int = dir.listFiles { f -> f.name.endsWith(SUFFIX) }?.size ?: 0

    fun remove(segmentId: UUID): Boolean = File(dir, "$segmentId$SUFFIX").delete()

    /** Deletes entries older than the maximum age; returns how many. */
    fun expire(): Int = retainOnly { true }

    /** Deletes expired entries and those [keep] rejects; returns how many were deleted. */
    fun retainOnly(keep: (UUID) -> Boolean): Int {
        val cutoff = now() - maxAgeMs
        return entries().count { entry ->
            val drop = entry.file.lastModified() < cutoff || !keep(entry.segmentId)
            drop && entry.file.delete()
        }
    }

    /** Deletes every entry, for a switch to Strict mode. The captures stay in the vault. */
    fun clear(): Int = retainOnly { false }

    companion object {
        /** Proposed and approved on 2026-12-01: a week covers a few nights without a charger. */
        const val MAX_AGE_MS = 7L * 24 * 60 * 60 * 1000
        private const val SUFFIX = ".seg"
    }
}
