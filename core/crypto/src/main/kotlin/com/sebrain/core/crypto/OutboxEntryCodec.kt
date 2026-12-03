// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 julian M

package com.sebrain.core.crypto

import java.nio.ByteBuffer
import java.security.PublicKey
import java.util.UUID

/**
 * Outbox entry: [EciesEnvelope] with magic "SBOX" and label "sebrain/outbox/v1", encrypted to
 * K_outbox. The plaintext is a 4-byte big-endian length, the payload, then zero padding up to a
 * multiple of 4 KiB, so file sizes say little about what was extracted.
 */
object OutboxEntryCodec {
    private val envelope = EciesEnvelope("SBOX", "sebrain/outbox/v1")
    const val PAD_BYTES = 4096
    private const val LENGTH_BYTES = 4

    class Parsed(val keyId: Byte, val segmentId: UUID, val payload: ByteArray)

    fun encrypt(payload: ByteArray, recipient: PublicKey, keyId: Byte, segmentId: UUID): ByteArray {
        val padded = pad(payload)
        try {
            return envelope.encrypt(padded, recipient, keyId, segmentId)
        } finally {
            padded.fill(0)
        }
    }

    /** @throws IllegalArgumentException if the padding or length is malformed. */
    fun decrypt(blob: ByteArray, agree: (Byte, PublicKey) -> ByteArray): Parsed {
        val parsed = envelope.decrypt(blob, agree)
        try {
            return Parsed(parsed.keyId, parsed.messageId, unpad(parsed.plaintext))
        } finally {
            parsed.plaintext.fill(0)
        }
    }

    /** The segment id from the clear header, without any key; see [EciesEnvelope.peek]. */
    fun peekSegmentId(blob: ByteArray): UUID = envelope.peek(blob).second

    internal fun pad(payload: ByteArray): ByteArray {
        val used = LENGTH_BYTES + payload.size
        val size = (used + PAD_BYTES - 1) / PAD_BYTES * PAD_BYTES
        return ByteBuffer.allocate(size).putInt(payload.size).put(payload).array()
    }

    internal fun unpad(padded: ByteArray): ByteArray {
        require(padded.size >= LENGTH_BYTES && padded.size % PAD_BYTES == 0) { "Bad padding" }
        val length = ByteBuffer.wrap(padded).int
        require(length in 0..padded.size - LENGTH_BYTES) { "Bad length" }
        return padded.copyOfRange(LENGTH_BYTES, LENGTH_BYTES + length)
    }
}
