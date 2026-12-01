// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 julian M

package com.sebrain.core.crypto

import java.security.PublicKey

/**
 * K_outbox: EC P-256 key agreement pair in StrongBox, with TEE as fallback, whose private part
 * requires an unlocked device. While the phone is locked, cognition encrypts its results to the
 * public part; only after unlock can they be decrypted and merged into the vault
 * (docs/design-vault-session.md, "Locked-phone processing"; Keystore behavior verified by the
 * 2026-11-08 spike in docs/benchmarks.md).
 *
 * Create it with [publicKey] while unlocked; the locked path only reads it with [publicKeyOrNull].
 * [aliasSuffix] exists so tests do not touch the real key.
 */
class OutboxKey(aliasSuffix: String = "") {
    private val key = KeystoreAgreeKey(ALIAS + aliasSuffix, unlockedRequired = true)

    val keyId: Byte get() = KEY_ID

    fun exists(): Boolean = key.exists()

    /** The public key, creating the pair on first use. */
    fun publicKey(): PublicKey = key.publicKey()

    /** The public key if the pair exists. It can be read while the device is locked. */
    fun publicKeyOrNull(): PublicKey? = key.publicKeyOrNull()

    /** ECDH with the private key; [VaultKeyException.DeviceLocked] while locked. */
    fun agree(peer: PublicKey): ByteArray = key.agree(peer) { VaultKeyException.OutboxKeyMissing(it) }

    fun securityLevel(): Int? = key.securityLevel()

    fun delete() = key.delete()

    companion object {
        const val KEY_ID: Byte = 1
        private const val ALIAS = "sebrain_k_outbox"
    }
}
