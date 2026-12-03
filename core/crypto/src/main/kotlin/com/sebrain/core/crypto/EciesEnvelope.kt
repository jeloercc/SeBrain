// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 julian M

package com.sebrain.core.crypto

import java.nio.ByteBuffer
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.PublicKey
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.security.spec.X509EncodedKeySpec
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * ECIES on P-256 with one ephemeral key per message, written with the recipient's public key
 * only and read with the Keystore private key. Inbox segments ("SBSG") and outbox entries
 * ("SBOX") share it and differ by magic and HKDF label, so one can never be read as the other.
 *
 * Format: magic (4) | version (1) | key id (1) | message id (16) | ephemeral public key,
 * X.509 (91) | nonce (12) | AES-256-GCM ciphertext + tag. Everything before the ciphertext is AAD.
 * K = HKDF-SHA256(ECDH, salt = 32 zero bytes, info = label || key id || message id).
 */
class EciesEnvelope(magic: String, label: String) {
    private val magic = magic.toByteArray(Charsets.US_ASCII).also { require(it.size == MAGIC_BYTES) }
    private val label = label.toByteArray(Charsets.US_ASCII)

    class Parsed(val keyId: Byte, val messageId: UUID, val plaintext: ByteArray)

    fun encrypt(plaintext: ByteArray, recipient: PublicKey, keyId: Byte, messageId: UUID): ByteArray {
        val ephemeral = KeyPairGenerator.getInstance("EC")
            .apply { initialize(ECGenParameterSpec("secp256r1")) }
            .generateKeyPair()
        val shared = KeyAgreement.getInstance("ECDH").run {
            init(ephemeral.private)
            doPhase(recipient, true)
            generateSecret()
        }
        val key = deriveKey(shared, keyId, messageId)
        shared.fill(0)
        val nonce = ByteArray(NONCE_BYTES).also { SecureRandom().nextBytes(it) }
        val encoded = ephemeral.public.encoded
        require(encoded.size == EPHEMERAL_BYTES) { "Unexpected public key size: ${encoded.size}" }
        val header = ByteBuffer.allocate(HEADER_BYTES)
            .put(magic).put(VERSION).put(keyId)
            .putLong(messageId.mostSignificantBits).putLong(messageId.leastSignificantBits)
            .put(encoded).put(nonce)
            .array()
        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, nonce))
            cipher.updateAAD(header)
            return header + cipher.doFinal(plaintext)
        } finally {
            key.fill(0)
        }
    }

    /** [agree] performs ECDH with the private key selected by the key id. */
    fun decrypt(blob: ByteArray, agree: (Byte, PublicKey) -> ByteArray): Parsed {
        val (keyId, messageId) = peek(blob)
        val buffer = ByteBuffer.wrap(blob, MAGIC_BYTES + IDS_BYTES, EPHEMERAL_BYTES + NONCE_BYTES)
        val encoded = ByteArray(EPHEMERAL_BYTES).also { buffer.get(it) }
        val nonce = ByteArray(NONCE_BYTES).also { buffer.get(it) }
        val ephemeral = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(encoded))
        val shared = agree(keyId, ephemeral)
        val key = deriveKey(shared, keyId, messageId)
        shared.fill(0)
        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, nonce))
            cipher.updateAAD(blob, 0, HEADER_BYTES)
            return Parsed(keyId, messageId, cipher.doFinal(blob, HEADER_BYTES, blob.size - HEADER_BYTES))
        } finally {
            key.fill(0)
        }
    }

    /**
     * The key id and message id from the clear header, without any key. Both are in the AAD,
     * so they are authenticated only by a full [decrypt].
     *
     * @throws IllegalArgumentException if the blob is not this envelope.
     */
    fun peek(blob: ByteArray): Pair<Byte, UUID> {
        require(blob.size > HEADER_BYTES) { "Message too short" }
        require(blob.copyOfRange(0, MAGIC_BYTES).contentEquals(magic)) { "Bad magic" }
        val buffer = ByteBuffer.wrap(blob, MAGIC_BYTES, IDS_BYTES)
        require(buffer.get() == VERSION) { "Unsupported version" }
        return buffer.get() to UUID(buffer.long, buffer.long)
    }

    private fun deriveKey(shared: ByteArray, keyId: Byte, messageId: UUID): ByteArray {
        val info = ByteBuffer.allocate(label.size + 1 + 16)
            .put(label).put(keyId)
            .putLong(messageId.mostSignificantBits).putLong(messageId.leastSignificantBits)
            .array()
        return hkdfSha256(shared, ByteArray(32), info)
    }

    companion object {
        private const val MAGIC_BYTES = 4

        /** Version, key id and message id. */
        private const val IDS_BYTES = 1 + 1 + 16
        private const val VERSION: Byte = 1
        private const val EPHEMERAL_BYTES = 91
        private const val NONCE_BYTES = 12
        private const val HEADER_BYTES = MAGIC_BYTES + IDS_BYTES + EPHEMERAL_BYTES + NONCE_BYTES
        private const val TAG_BITS = 128

        /** HKDF-SHA256 (RFC 5869) with an output of 32 bytes. */
        fun hkdfSha256(ikm: ByteArray, salt: ByteArray, info: ByteArray): ByteArray {
            val mac = Mac.getInstance("HmacSHA256")
            mac.init(SecretKeySpec(salt, "HmacSHA256"))
            val prk = mac.doFinal(ikm)
            mac.init(SecretKeySpec(prk, "HmacSHA256"))
            mac.update(info)
            mac.update(1)
            return mac.doFinal().also { prk.fill(0) }
        }
    }
}
