// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 julian M

package com.sebrain.cognition

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.UUID

/**
 * The outbox folder: one entry per capture, `<segment id>.obx`, encrypted to K_outbox
 * (OutboxEntryCodec). Written while the phone is locked, read only by the merge after unlock.
 */
class Outbox(val dir: File, private val maxEntries: Int = MAX_ENTRIES) {
    /** Writes atomically (temporary file, fsync, rename) and reads it back before returning. */
    fun write(segmentId: UUID, blob: ByteArray) {
        dir.mkdirs()
        val target = file(segmentId)
        val temporary = File(dir, "$segmentId$TMP")
        FileOutputStream(temporary).use { out ->
            out.write(blob)
            out.fd.sync()
        }
        if (!temporary.renameTo(target)) {
            temporary.delete()
            throw IOException("Could not store outbox entry")
        }
        if (!target.readBytes().contentEquals(blob)) {
            target.delete()
            throw IOException("Outbox entry did not read back")
        }
    }

    fun has(segmentId: UUID): Boolean = file(segmentId).isFile

    /** Oldest first. Leftover temporary files from an interrupted write are deleted. */
    fun entries(): List<File> {
        dir.listFiles { f -> f.name.endsWith(TMP) }?.forEach { it.delete() }
        return dir.listFiles { f -> f.isFile && f.name.endsWith(SUFFIX) }.orEmpty()
            .sortedWith(compareBy({ it.lastModified() }, { it.name }))
    }

    fun size(): Int = dir.listFiles { f -> f.isFile && f.name.endsWith(SUFFIX) }?.size ?: 0

    /** At the limit, locked cognition stops and the queue waits; the vault is unaffected. */
    fun isFull(): Boolean = size() >= maxEntries

    fun remove(file: File): Boolean = file.delete()

    /** Unreadable entries are kept apart, still encrypted, instead of being deleted. */
    fun quarantine(file: File) {
        val quarantine = File(dir, "quarantine").apply { mkdirs() }
        if (!file.renameTo(File(quarantine, file.name))) file.delete()
    }

    private fun file(segmentId: UUID) = File(dir, "$segmentId$SUFFIX")

    companion object {
        /** From the design's proposal (docs/design-vault-session.md). */
        const val MAX_ENTRIES = 500
        private const val SUFFIX = ".obx"
        private const val TMP = ".tmp"
    }
}
