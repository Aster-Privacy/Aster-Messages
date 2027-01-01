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

import org.bouncycastle.crypto.agreement.X25519Agreement
import org.bouncycastle.crypto.digests.SHA256Digest
import org.bouncycastle.crypto.engines.AESEngine
import org.bouncycastle.crypto.generators.HKDFBytesGenerator
import org.bouncycastle.crypto.generators.MLKEMKeyPairGenerator
import org.bouncycastle.crypto.kems.MLKEMExtractor
import org.bouncycastle.crypto.kems.MLKEMGenerator
import org.bouncycastle.crypto.modes.GCMBlockCipher
import org.bouncycastle.crypto.params.AEADParameters
import org.bouncycastle.crypto.params.Ed25519PrivateKeyParameters
import org.bouncycastle.crypto.params.HKDFParameters
import org.bouncycastle.crypto.params.KeyParameter
import org.bouncycastle.crypto.params.MLKEMKeyGenerationParameters
import org.bouncycastle.crypto.params.MLKEMParameters
import org.bouncycastle.crypto.params.MLKEMPrivateKeyParameters
import org.bouncycastle.crypto.params.MLKEMPublicKeyParameters
import org.bouncycastle.crypto.params.X25519PrivateKeyParameters
import org.bouncycastle.crypto.params.X25519PublicKeyParameters
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.Locale
import java.util.UUID

class GuardSealException(message: String) : Exception(message)

fun guard_wipe(vararg parts: ByteArray?) {
    for (part in parts) part?.fill(0)
}

object GuardBase64 {
    fun encode(bytes: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)

    fun decode(value: String): ByteArray {
        val cleaned = value.trim().replace('+', '-').replace('/', '_').trimEnd('=')
        return Base64.getUrlDecoder().decode(cleaned)
    }
}

object GuardDigests {
    private val number_label = "aster-guard-number-v1".toByteArray(Charsets.US_ASCII)
    private val fingerprint_label = "aster-bridge-device-fingerprint-v1".toByteArray(Charsets.US_ASCII)
    private const val FINGERPRINT_BYTES = 10

    const val NUMBER_MIN = 10
    const val NUMBER_MAX = 99

    fun uuid_bytes(id: UUID?): ByteArray {
        if (id == null) return ByteArray(16)
        return ByteBuffer.allocate(16)
            .order(ByteOrder.BIG_ENDIAN)
            .putLong(id.mostSignificantBits)
            .putLong(id.leastSignificantBits)
            .array()
    }

    fun number_hash(request_id: UUID, number: Int): ByteArray {
        require(number in NUMBER_MIN..NUMBER_MAX) { "number out of range" }
        val md = MessageDigest.getInstance("SHA-256")
        md.update(number_label)
        md.update(uuid_bytes(request_id))
        md.update(byteArrayOf(number.toByte()))
        return md.digest()
    }

    fun device_fingerprint(ed25519_pk: ByteArray, mlkem_pk: ByteArray, x25519_pk: ByteArray, action_pk: ByteArray): String {
        val md = MessageDigest.getInstance("SHA-256")
        md.update(fingerprint_label)
        md.update(0)
        for (key in listOf(ed25519_pk, mlkem_pk, x25519_pk, action_pk)) {
            md.update(ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(key.size).array())
            md.update(key)
        }
        return md.digest()
            .take(FINGERPRINT_BYTES)
            .joinToString("") { "%02X".format(Locale.ROOT, it.toInt() and 0xff) }
            .chunked(4)
            .joinToString(" ")
    }

    fun compress_p256(uncompressed: ByteArray): ByteArray {
        require(uncompressed.size == 65 && uncompressed[0] == 0x04.toByte()) { "expected an uncompressed point" }
        val out = ByteArray(33)
        out[0] = (0x02 or (uncompressed[64].toInt() and 1)).toByte()
        System.arraycopy(uncompressed, 1, out, 1, 32)
        return out
    }
}

fun guard_pick_number(random: SecureRandom): Int = random.nextInt(GuardDigests.NUMBER_MAX - GuardDigests.NUMBER_MIN + 1) + GuardDigests.NUMBER_MIN

object GuardCode {
    const val ALPHABET = "23456789BCDFGHJKMNPQRTVWXY"
    const val RESCUE_LEN = 25
    private const val RESCUE_GROUP = 5

    fun normalize_code(input: String): String =
        input.uppercase(Locale.ROOT).filter { it != ' ' && it != '-' }

    fun normalize_rescue(input: String): String? {
        val cleaned = normalize_code(input)
        if (cleaned.length != RESCUE_LEN) return null
        if (!cleaned.all { it in ALPHABET }) return null
        return cleaned
    }

    fun format_rescue(code: String): String = code.chunked(RESCUE_GROUP).joinToString("-")
}

class GuardBoxKeys(
    val x25519_sk: ByteArray,
    val x25519_pk: ByteArray,
    val mlkem_sk: ByteArray,
    val mlkem_pk: ByteArray,
    val ed25519_pk: ByteArray,
    val ed25519_sk: ByteArray,
) {
    fun wipe() = guard_wipe(x25519_sk, mlkem_sk, ed25519_sk)
}

object GuardMlKem {
    const val PK_LEN = 1184
    const val CT_LEN = 1088
    private val params = MLKEMParameters.ml_kem_768

    class Encapsulated(val ciphertext: ByteArray, val shared_secret: ByteArray)

    fun generate(random: SecureRandom): Pair<ByteArray, ByteArray> {
        val generator = MLKEMKeyPairGenerator()
        generator.init(MLKEMKeyGenerationParameters(random, params))
        val pair = generator.generateKeyPair()
        val sk = (pair.private as MLKEMPrivateKeyParameters).withPreferredFormat(MLKEMPrivateKeyParameters.EXPANDED_KEY).encoded
        val pk = (pair.public as MLKEMPublicKeyParameters).encoded
        return sk to pk
    }

    fun encapsulate(pk: ByteArray, random: SecureRandom): Encapsulated {
        if (pk.size != PK_LEN) throw GuardSealException("bad key")
        val result = MLKEMGenerator(random).generateEncapsulated(MLKEMPublicKeyParameters(params, pk))
        return Encapsulated(result.encapsulation, result.secret)
    }

    fun decapsulate(ct: ByteArray, sk: ByteArray): ByteArray {
        if (ct.size != CT_LEN) throw GuardSealException("bad ciphertext")
        return MLKEMExtractor(MLKEMPrivateKeyParameters(params, sk)).extractSecret(ct)
    }
}

fun generate_guard_box_keys(random: SecureRandom = SecureRandom()): GuardBoxKeys {
    val (mlkem_sk, mlkem_pk) = GuardMlKem.generate(random)
    val x_sk = X25519PrivateKeyParameters(random)
    val ed_sk = Ed25519PrivateKeyParameters(random)
    return GuardBoxKeys(
        x25519_sk = x_sk.encoded,
        x25519_pk = x_sk.generatePublicKey().encoded,
        mlkem_sk = mlkem_sk,
        mlkem_pk = mlkem_pk,
        ed25519_pk = ed_sk.generatePublicKey().encoded,
        ed25519_sk = ed_sk.encoded,
    )
}

object GuardContextSeal {
    private const val VERSION: Byte = 0x01
    private const val X25519_LEN = 32
    private const val NONCE_LEN = 12
    private const val TAG_BITS = 128
    private const val TAG_LEN = 16
    const val HEADER_LEN = 1 + X25519_LEN + GuardMlKem.CT_LEN + NONCE_LEN

    private val context_label = "aster-guard-context-v1".toByteArray(Charsets.US_ASCII)
    private val code_secret_label = "aster-guard-code-secret-v1".toByteArray(Charsets.US_ASCII)
    private val random = SecureRandom()

    fun code_secret_aad(device_id: UUID): ByteArray =
        code_secret_label + GuardDigests.uuid_bytes(device_id)

    fun seal(plaintext: ByteArray, aad: ByteArray, x25519_pk: ByteArray, mlkem_pk: ByteArray): ByteArray {
        if (x25519_pk.size != X25519_LEN || mlkem_pk.size != GuardMlKem.PK_LEN) throw GuardSealException("bad key")
        val eph = X25519PrivateKeyParameters(random)
        val eph_pk = eph.generatePublicKey().encoded
        val x_shared = agree(eph, x25519_pk)
        val encap = GuardMlKem.encapsulate(mlkem_pk, random)
        val key = derive_key(x_shared, encap.shared_secret, eph_pk, encap.ciphertext, aad)
        guard_wipe(x_shared, encap.shared_secret)
        val nonce = ByteArray(NONCE_LEN).also { random.nextBytes(it) }
        try {
            val ct = gcm(true, key, nonce, aad, plaintext)
            return byteArrayOf(VERSION) + eph_pk + encap.ciphertext + nonce + ct
        } finally {
            guard_wipe(key)
        }
    }

    fun open(sealed: ByteArray, aad: ByteArray, x25519_sk: ByteArray, mlkem_sk: ByteArray): ByteArray {
        if (sealed.size < HEADER_LEN + TAG_LEN) throw GuardSealException("short input")
        if (sealed[0] != VERSION) throw GuardSealException("bad version")
        if (x25519_sk.size != X25519_LEN) throw GuardSealException("bad key")
        var pos = 1
        val eph_pk = sealed.copyOfRange(pos, pos + X25519_LEN).also { pos += X25519_LEN }
        val mlkem_ct = sealed.copyOfRange(pos, pos + GuardMlKem.CT_LEN).also { pos += GuardMlKem.CT_LEN }
        val nonce = sealed.copyOfRange(pos, pos + NONCE_LEN).also { pos += NONCE_LEN }
        val ct = sealed.copyOfRange(pos, sealed.size)
        val x_shared = agree(X25519PrivateKeyParameters(x25519_sk, 0), eph_pk)
        val mlkem_shared = try {
            GuardMlKem.decapsulate(mlkem_ct, mlkem_sk)
        } catch (t: Throwable) {
            guard_wipe(x_shared)
            throw GuardSealException("bad key")
        }
        val key = derive_key(x_shared, mlkem_shared, eph_pk, mlkem_ct, aad)
        guard_wipe(x_shared, mlkem_shared)
        try {
            return gcm(false, key, nonce, aad, ct)
        } finally {
            guard_wipe(key)
        }
    }

    private fun agree(sk: X25519PrivateKeyParameters, peer_pk: ByteArray): ByteArray {
        if (peer_pk.size != X25519_LEN) throw GuardSealException("bad key")
        val shared = ByteArray(X25519_LEN)
        val agreement = X25519Agreement()
        agreement.init(sk)
        try {
            agreement.calculateAgreement(X25519PublicKeyParameters(peer_pk, 0), shared, 0)
        } catch (t: IllegalStateException) {
            throw GuardSealException("bad key")
        }
        if (shared.all { it == 0.toByte() }) throw GuardSealException("bad key")
        return shared
    }

    private fun derive_key(
        x_shared: ByteArray,
        mlkem_shared: ByteArray,
        eph_pk: ByteArray,
        mlkem_ct: ByteArray,
        aad: ByteArray,
    ): ByteArray {
        val ikm = x_shared + mlkem_shared
        val info = eph_pk + mlkem_ct + aad
        val generator = HKDFBytesGenerator(SHA256Digest())
        generator.init(HKDFParameters(ikm, context_label, info))
        val key = ByteArray(32)
        generator.generateBytes(key, 0, key.size)
        guard_wipe(ikm)
        return key
    }

    private fun gcm(encrypt: Boolean, key: ByteArray, nonce: ByteArray, aad: ByteArray, input: ByteArray): ByteArray {
        val cipher = GCMBlockCipher.newInstance(AESEngine.newInstance())
        cipher.init(encrypt, AEADParameters(KeyParameter(key), TAG_BITS, nonce, aad))
        val out = ByteArray(cipher.getOutputSize(input.size))
        val n = cipher.processBytes(input, 0, input.size, out, 0)
        val total = try {
            n + cipher.doFinal(out, n)
        } catch (t: Throwable) {
            out.fill(0)
            throw GuardSealException("open failed")
        }
        return if (total == out.size) out else out.copyOf(total)
    }
}
