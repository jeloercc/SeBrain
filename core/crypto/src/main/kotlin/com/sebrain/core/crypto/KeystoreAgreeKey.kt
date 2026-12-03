// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 julian M

package com.sebrain.core.crypto

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyInfo
import android.security.keystore.KeyProperties
import android.security.keystore.StrongBoxUnavailableException
import java.security.GeneralSecurityException
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.ProviderException
import java.security.PublicKey
import java.security.spec.ECGenParameterSpec
import javax.crypto.KeyAgreement

/**
 * An EC P-256 key agreement pair in the Android Keystore: StrongBox, with the TEE as fallback.
 * The private part never leaves the Keystore; with [unlockedRequired] the Keystore refuses it
 * while the device is locked. The public part can always be read.
 */
internal class KeystoreAgreeKey(private val alias: String, private val unlockedRequired: Boolean) {
    fun exists(): Boolean = keyStore().containsAlias(alias)

    /** The public key, creating the pair on first use. */
    fun publicKey(): PublicKey = synchronized(LOCK) {
        if (!exists()) generate()
        keyStore().getCertificate(alias).publicKey
    }

    /** The public key if the pair exists; never creates it. */
    fun publicKeyOrNull(): PublicKey? = keyStore().getCertificate(alias)?.publicKey

    /** ECDH with the private key. [missing] builds the error if the key does not exist. */
    fun agree(peer: PublicKey, missing: (String) -> VaultKeyException): ByteArray {
        val private = privateKey() ?: throw missing(alias)
        return try {
            KeyAgreement.getInstance("ECDH", PROVIDER).run {
                init(private)
                doPhase(peer, true)
                generateSecret()
            }
        } catch (e: GeneralSecurityException) {
            throw WrapKey.mapFailure(e)
        } catch (e: ProviderException) {
            throw WrapKey.mapFailure(e)
        }
    }

    fun securityLevel(): Int? = privateKey()?.let { key ->
        KeyFactory.getInstance(key.algorithm, PROVIDER).getKeySpec(key, KeyInfo::class.java).securityLevel
    }

    fun delete() = keyStore().deleteEntry(alias)

    private fun privateKey(): PrivateKey? = keyStore().getKey(alias, null) as PrivateKey?

    private fun generate() {
        try {
            generate(strongBox = true)
        } catch (_: StrongBoxUnavailableException) {
            generate(strongBox = false)
        }
    }

    private fun generate(strongBox: Boolean) {
        val spec = KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_AGREE_KEY)
            .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
            .setUnlockedDeviceRequired(unlockedRequired)
            .setIsStrongBoxBacked(strongBox)
            .build()
        KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, PROVIDER)
            .apply { initialize(spec) }
            .generateKeyPair()
    }

    private fun keyStore() = KeyStore.getInstance(PROVIDER).apply { load(null) }

    private companion object {
        const val PROVIDER = "AndroidKeyStore"
        val LOCK = Any()
    }
}
