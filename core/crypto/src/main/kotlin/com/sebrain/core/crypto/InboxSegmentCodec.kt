// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 julian M

package com.sebrain.core.crypto

import java.security.PublicKey
import java.util.UUID

/**
 * Inbox segment: [EciesEnvelope] with magic "SBSG" and label "sebrain/seg/v1". Written by
 * ingestion with the public key only, and read by cognition with K_inbox.
 */
object InboxSegmentCodec {
    private val envelope = EciesEnvelope("SBSG", "sebrain/seg/v1")

    class Parsed(val keyId: Byte, val segmentId: UUID, val plaintext: ByteArray)

    fun encrypt(plaintext: ByteArray, recipient: PublicKey, keyId: Byte, segmentId: UUID): ByteArray =
        envelope.encrypt(plaintext, recipient, keyId, segmentId)

    /** [agree] performs ECDH with the private key selected by the key id. */
    fun decrypt(blob: ByteArray, agree: (Byte, PublicKey) -> ByteArray): Parsed =
        envelope.decrypt(blob, agree).let { Parsed(it.keyId, it.messageId, it.plaintext) }

    /** The key id and segment id from the clear header; see [EciesEnvelope.peek]. */
    fun peek(blob: ByteArray): Pair<Byte, UUID> = envelope.peek(blob)

    /** HKDF-SHA256 (RFC 5869) with an output of 32 bytes. */
    fun hkdfSha256(ikm: ByteArray, salt: ByteArray, info: ByteArray): ByteArray = EciesEnvelope.hkdfSha256(ikm, salt, info)
}
