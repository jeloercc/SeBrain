// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 julian M

package com.sebrain.core.crypto

import java.nio.ByteBuffer
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.PublicKey
import java.security.spec.ECGenParameterSpec
import java.util.UUID
import javax.crypto.AEADBadTagException
import javax.crypto.KeyAgreement
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class OutboxEntryCodecTest {
    private fun pair(): KeyPair = KeyPairGenerator.getInstance("EC")
        .apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()

    private val outbox = pair()

    private fun agreeWith(pair: KeyPair) = { _: Byte, peer: PublicKey ->
        KeyAgreement.getInstance("ECDH").run { init(pair.private); doPhase(peer, true); generateSecret() }
    }

    @Test
    fun roundTripKeepsPayloadKeyIdAndSegmentId() {
        val id = UUID.randomUUID()
        val payload = """{"schema":1,"title":"Dentist"}""".toByteArray()
        val blob = OutboxEntryCodec.encrypt(payload, outbox.public, OutboxKey.KEY_ID, id)
        val parsed = OutboxEntryCodec.decrypt(blob, agreeWith(outbox))
        assertArrayEquals(payload, parsed.payload)
        assertEquals(OutboxKey.KEY_ID, parsed.keyId)
        assertEquals(id, parsed.segmentId)
        assertEquals(id, OutboxEntryCodec.peekSegmentId(blob))
    }

    @Test
    fun plaintextIsPaddedToWholeBlocksSoSizesLeakLittle() {
        val small = OutboxEntryCodec.encrypt(ByteArray(10), outbox.public, 1, UUID.randomUUID())
        val larger = OutboxEntryCodec.encrypt(ByteArray(3000), outbox.public, 1, UUID.randomUUID())
        assertEquals("same block, same size", small.size, larger.size)
        val big = OutboxEntryCodec.encrypt(ByteArray(5000), outbox.public, 1, UUID.randomUUID())
        assertEquals(OutboxEntryCodec.PAD_BYTES, big.size - small.size)
        assertArrayEquals(ByteArray(0), OutboxEntryCodec.decrypt(OutboxEntryCodec.encrypt(ByteArray(0), outbox.public, 1, UUID.randomUUID()), agreeWith(outbox)).payload)
    }

    @Test
    fun anotherKeyCannotReadAnEntry() {
        val blob = OutboxEntryCodec.encrypt("x".toByteArray(), outbox.public, 1, UUID.randomUUID())
        assertThrows(AEADBadTagException::class.java) { OutboxEntryCodec.decrypt(blob, agreeWith(pair())) }
    }

    @Test
    fun tamperingWithHeaderOrBodyIsDetected() {
        val blob = OutboxEntryCodec.encrypt("x".toByteArray(), outbox.public, 1, UUID.randomUUID())
        for (index in listOf(6, blob.size - 1)) {
            val changed = blob.copyOf().also { it[index] = (it[index] + 1).toByte() }
            assertThrows(AEADBadTagException::class.java) { OutboxEntryCodec.decrypt(changed, agreeWith(outbox)) }
        }
    }

    @Test
    fun inboxSegmentsAndOutboxEntriesCannotBeConfused() {
        val id = UUID.randomUUID()
        val segment = InboxSegmentCodec.encrypt("x".toByteArray(), outbox.public, 1, id)
        assertThrows(IllegalArgumentException::class.java) { OutboxEntryCodec.decrypt(segment, agreeWith(outbox)) }
        val entry = OutboxEntryCodec.encrypt("x".toByteArray(), outbox.public, 1, id)
        assertThrows(IllegalArgumentException::class.java) { InboxSegmentCodec.decrypt(entry, agreeWith(outbox)) }
    }

    @Test
    fun malformedPaddingIsRejected() {
        assertThrows(IllegalArgumentException::class.java) { OutboxEntryCodec.unpad(ByteArray(100)) }
        val lying = ByteBuffer.allocate(OutboxEntryCodec.PAD_BYTES).putInt(OutboxEntryCodec.PAD_BYTES).array()
        assertThrows(IllegalArgumentException::class.java) { OutboxEntryCodec.unpad(lying) }
    }

    /** Existing inbox segments must still read after the move to EciesEnvelope: the layout is unchanged. */
    @Test
    fun inboxSegmentLayoutIsUnchanged() {
        val id = UUID.randomUUID()
        val blob = InboxSegmentCodec.encrypt("secret".toByteArray(), outbox.public, 2, id)
        assertArrayEquals("SBSG".toByteArray(), blob.copyOfRange(0, 4))
        assertEquals(1.toByte(), blob[4])
        assertEquals(2.toByte(), blob[5])
        val header = ByteBuffer.wrap(blob, 6, 16)
        assertEquals(id, UUID(header.long, header.long))
        // header 125 bytes + 6 bytes of ciphertext + 16-byte tag
        assertEquals(125 + 6 + 16, blob.size)
        assertEquals(2.toByte() to id, InboxSegmentCodec.peek(blob))
    }
}
