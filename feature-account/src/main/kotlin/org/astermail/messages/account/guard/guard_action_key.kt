//
// Aster Communications Inc.
//
// Copyright (c) 2026 Aster Communications Inc.
//
// This file is part of this project.
//
// This program is free software: you can redistribute it and/or modify
// it under the terms of the GNU Affero General Public License as published by
// the Free Software Foundation, either version 3 of the License, or
// (at your option) any later version.
//
// This program is distributed in the hope that it will be useful,
// but WITHOUT ANY WARRANTY; without even the implied warranty of
// MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
// GNU Affero General Public License for more details.
//
// You should have received a copy of the GNU Affero General Public License
// along with this program. If not, see <https://www.gnu.org/licenses/>.
//


package org.astermail.messages.account.guard

import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.util.UUID

object GuardActionKey {
    private const val ALIAS_PREFIX = "aster_messages_guard_action_v1_"
    private const val ANDROID_KEY_STORE = "AndroidKeyStore"
    private const val COORD_LEN = 32

    fun new_alias(): String = ALIAS_PREFIX + UUID.randomUUID()

    fun create(alias: String): ByteArray {
        delete(alias)
        val pub = runCatching { generate(alias, strongbox = true) }.getOrElse {
            delete(alias)
            generate(alias, strongbox = false)
        }
        return encode_point(pub)
    }

    fun delete(alias: String) {
        runCatching {
            val store = KeyStore.getInstance(ANDROID_KEY_STORE).apply { load(null) }
            if (store.containsAlias(alias)) store.deleteEntry(alias)
        }
    }

    private fun spec(alias: String, strongbox: Boolean): KeyGenParameterSpec {
        val builder = KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_SIGN)
            .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
            .setDigests(KeyProperties.DIGEST_SHA256)
            .setUserAuthenticationRequired(true)
            .setInvalidatedByBiometricEnrollment(true)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            builder.setUserAuthenticationParameters(
                0,
                KeyProperties.AUTH_BIOMETRIC_STRONG or KeyProperties.AUTH_DEVICE_CREDENTIAL,
            )
        } else {
            @Suppress("DEPRECATION")
            builder.setUserAuthenticationValidityDurationSeconds(LEGACY_VALIDITY_SECONDS)
        }
        if (strongbox) builder.setIsStrongBoxBacked(true)
        return builder.build()
    }

    private fun generate(alias: String, strongbox: Boolean): ECPublicKey {
        val generator = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, ANDROID_KEY_STORE)
        generator.initialize(spec(alias, strongbox))
        return generator.generateKeyPair().public as ECPublicKey
    }

    fun encode_point(pub: ECPublicKey): ByteArray {
        val out = ByteArray(1 + 2 * COORD_LEN)
        out[0] = 0x04
        write_coord(pub.w.affineX, out, 1)
        write_coord(pub.w.affineY, out, 1 + COORD_LEN)
        return out
    }

    private fun write_coord(value: BigInteger, out: ByteArray, offset: Int) {
        val raw = value.toByteArray()
        val trimmed = if (raw.size > COORD_LEN) raw.copyOfRange(raw.size - COORD_LEN, raw.size) else raw
        System.arraycopy(trimmed, 0, out, offset + COORD_LEN - trimmed.size, trimmed.size)
    }

    private const val LEGACY_VALIDITY_SECONDS = 5
}
