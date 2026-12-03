// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 julian M

package com.sebrain.cognition

import com.sebrain.core.crypto.CapturePayload
import com.sebrain.core.crypto.InboxSegmentCodec
import java.io.File
import java.nio.file.Files
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.PublicKey
import java.security.spec.ECGenParameterSpec
import java.util.UUID
import javax.crypto.KeyAgreement

/** Software stand-ins for K_inbox and K_outbox, and folders for the queue and the outbox. */
internal class LockedFixture {
    val root: File = Files.createTempDirectory("locked").toFile()
    val inboxKey: KeyPair = pair()
    val outboxKey: KeyPair = pair()
    val queue = CognitionQueue(File(root, "inbox/queue"))
    val outbox = Outbox(File(root, "outbox"))

    val inboxAgree = agree(inboxKey)
    val outboxAgree = agree(outboxKey)

    /** Writes an inbox segment for [text] into the queue, as the importer would; returns its id. */
    fun enqueue(text: String, id: UUID = UUID.randomUUID()): UUID {
        val payload = CapturePayload("2026-12-01T22:00:00Z", "Europe/Madrid", "share", "sha", null, text)
        val segment = File(root, "$id.seg").apply { writeBytes(InboxSegmentCodec.encrypt(payload.encode(), inboxKey.public, 2, id)) }
        check(queue.add(segment, id))
        return id
    }

    fun delete() = root.deleteRecursively()

    companion object {
        fun pair(): KeyPair = KeyPairGenerator.getInstance("EC")
            .apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()

        fun agree(pair: KeyPair) = { _: Byte, peer: PublicKey ->
            KeyAgreement.getInstance("ECDH").run { init(pair.private); doPhase(peer, true); generateSecret() }
        }

        val FIELDS = Extraction.Fields(listOf("Ana"), listOf("2026-12-03"), listOf("health"), listOf("call dentist"), "Dentist")

        fun valid(attempts: Int = 1) = Extraction.Result(Extraction.Outcome.Valid(FIELDS), attempts)
    }
}
