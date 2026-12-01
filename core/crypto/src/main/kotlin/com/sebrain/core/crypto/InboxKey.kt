// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 julian M

package com.sebrain.core.crypto

import java.security.PublicKey

/** Which K_inbox new segments use. Each mode has its own key, because Keystore properties are fixed. */
enum class InboxMode(val keyId: Byte, internal val alias: String, internal val unlockedRequired: Boolean) {
    STRICT(1, "sebrain_k_inbox_strict", true),
    BALANCED(2, "sebrain_k_inbox_balanced", false),
    ;

    companion object {
        /** Decided on 2026-11-09. */
        val DEFAULT = BALANCED

        fun fromKeyId(keyId: Byte): InboxMode? = entries.firstOrNull { it.keyId == keyId }
    }
}

/**
 * K_inbox: EC P-256 key agreement pair in StrongBox, with TEE as fallback.
 * [aliasSuffix] exists so tests do not touch the real keys.
 */
class InboxKey(private val mode: InboxMode, aliasSuffix: String = "") {
    private val key = KeystoreAgreeKey(mode.alias + aliasSuffix, mode.unlockedRequired)

    val keyId: Byte get() = mode.keyId

    fun exists(): Boolean = key.exists()

    /** The public key, creating the pair on first use. It can be read while the device is locked. */
    fun publicKey(): PublicKey = key.publicKey()

    /** ECDH with the private key. Fails with [VaultKeyException.DeviceLocked] if the key needs an unlocked device. */
    fun agree(peer: PublicKey): ByteArray = key.agree(peer) { VaultKeyException.InboxKeyMissing(it) }

    /** A `KeyProperties.SECURITY_LEVEL_*` value, or null if the key does not exist. */
    fun securityLevel(): Int? = key.securityLevel()

    /** Deletes the key. Call only when no pending segment references [keyId]. */
    fun delete() = key.delete()

    companion object {
        /** ECDH with the real K_inbox selected by a segment's key id. */
        fun agree(keyId: Byte, peer: PublicKey): ByteArray {
            val mode = InboxMode.fromKeyId(keyId) ?: throw VaultKeyException.UnknownInboxKey(keyId)
            return InboxKey(mode).agree(peer)
        }
    }
}
