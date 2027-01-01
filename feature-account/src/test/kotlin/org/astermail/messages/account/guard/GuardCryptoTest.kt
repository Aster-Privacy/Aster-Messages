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

import org.bouncycastle.crypto.params.X25519PrivateKeyParameters
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.SecureRandom
import java.util.UUID

class GuardCryptoTest {
    private val request_id = UUID.fromString("00112233-4455-6677-8899-aabbccddeeff")
    private val device_id = UUID.fromString("a1a2a3a4-b1b2-c1c2-d1d2-e1e2e3e4e5e6")
    private val random = SecureRandom()

    private fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }

    @Test
    fun number_hash_matches_the_reference_vectors() {
        assertEquals("7d633c75e8df5c05c248e56bf09b4b596b0260a9ac609b993f3d7a2959f69d77", hex(GuardDigests.number_hash(request_id, 42)))
        assertEquals("c3ef3cf2523deccb046c661829841da962a6a7f9f3094d728381f37aa4c7d354", hex(GuardDigests.number_hash(request_id, 43)))
    }

    @Test(expected = IllegalArgumentException::class)
    fun number_hash_rejects_nine() {
        GuardDigests.number_hash(request_id, 9)
    }

    @Test(expected = IllegalArgumentException::class)
    fun number_hash_rejects_one_hundred() {
        GuardDigests.number_hash(request_id, 100)
    }

    @Test
    fun picked_numbers_stay_in_range() {
        repeat(500) {
            val n = guard_pick_number(random)
            assertTrue(n in GuardDigests.NUMBER_MIN..GuardDigests.NUMBER_MAX)
        }
    }

    @Test
    fun device_fingerprint_matches_the_reference_vector() {
        val value = GuardDigests.device_fingerprint(
            ed25519_pk = ByteArray(32) { 1 },
            mlkem_pk = ByteArray(1184) { 2 },
            x25519_pk = ByteArray(32) { 3 },
            action_pk = ByteArray(33) { 4 },
        )
        assertEquals("66ED 3B45 08A0 8B87 6C46", value)
    }

    @Test
    fun compress_p256_even_and_odd_y() {
        val px = ByteArray(32) { (it + 1).toByte() }
        val even = byteArrayOf(0x04) + px + ByteArray(32) { if (it == 31) 0x10 else 0x55 }
        val odd = byteArrayOf(0x04) + px + ByteArray(32) { if (it == 31) 0x11 else 0x55 }
        assertArrayEquals(byteArrayOf(0x02) + px, GuardDigests.compress_p256(even))
        assertArrayEquals(byteArrayOf(0x03) + px, GuardDigests.compress_p256(odd))
    }

    @Test
    fun code_secret_aad_matches_the_reference_vector() {
        assertEquals(
            "61737465722d67756172642d636f64652d7365637265742d7631a1a2a3a4b1b2c1c2d1d2e1e2e3e4e5e6",
            hex(GuardContextSeal.code_secret_aad(device_id)),
        )
    }

    @Test
    fun box_keys_have_the_expected_sizes() {
        val keys = generate_guard_box_keys(random)
        assertEquals(32, keys.x25519_pk.size)
        assertEquals(32, keys.ed25519_pk.size)
        assertEquals(GuardMlKem.PK_LEN, keys.mlkem_pk.size)
        assertArrayEquals(X25519PrivateKeyParameters(keys.x25519_sk, 0).generatePublicKey().encoded, keys.x25519_pk)
    }

    @Test
    fun seal_round_trips_and_wipe_clears_secrets() {
        val keys = generate_guard_box_keys(random)
        val aad = GuardContextSeal.code_secret_aad(device_id)
        val plain = ByteArray(20) { 7 }
        val sealed = GuardContextSeal.seal(plain, aad, keys.x25519_pk, keys.mlkem_pk)
        assertEquals(GuardContextSeal.HEADER_LEN + plain.size + 16, sealed.size)
        assertArrayEquals(plain, GuardContextSeal.open(sealed, aad, keys.x25519_sk, keys.mlkem_sk))
        keys.wipe()
        assertTrue(keys.x25519_sk.all { it == 0.toByte() })
        assertTrue(keys.mlkem_sk.all { it == 0.toByte() })
        assertTrue(keys.ed25519_sk.all { it == 0.toByte() })
    }

    @Test(expected = GuardSealException::class)
    fun open_with_flipped_aad_throws() {
        val keys = generate_guard_box_keys(random)
        val aad = GuardContextSeal.code_secret_aad(device_id)
        val sealed = GuardContextSeal.seal(ByteArray(20) { 7 }, aad, keys.x25519_pk, keys.mlkem_pk)
        val bad = aad.copyOf().also { it[it.size - 1] = (it[it.size - 1].toInt() xor 1).toByte() }
        GuardContextSeal.open(sealed, bad, keys.x25519_sk, keys.mlkem_sk)
    }

    @Test(expected = GuardSealException::class)
    fun open_with_wrong_version_throws() {
        val keys = generate_guard_box_keys(random)
        val aad = GuardContextSeal.code_secret_aad(device_id)
        val sealed = GuardContextSeal.seal(ByteArray(20) { 7 }, aad, keys.x25519_pk, keys.mlkem_pk)
        sealed[0] = 0x02
        GuardContextSeal.open(sealed, aad, keys.x25519_sk, keys.mlkem_sk)
    }

    @Test(expected = GuardSealException::class)
    fun open_with_other_keys_throws() {
        val keys = generate_guard_box_keys(random)
        val other = generate_guard_box_keys(random)
        val aad = GuardContextSeal.code_secret_aad(device_id)
        val sealed = GuardContextSeal.seal(ByteArray(20) { 7 }, aad, keys.x25519_pk, keys.mlkem_pk)
        GuardContextSeal.open(sealed, aad, other.x25519_sk, other.mlkem_sk)
    }

    @Test(expected = GuardSealException::class)
    fun open_short_input_throws() {
        val keys = generate_guard_box_keys(random)
        GuardContextSeal.open(ByteArray(40), ByteArray(0), keys.x25519_sk, keys.mlkem_sk)
    }

    @Test
    fun base64_is_url_safe_without_padding_and_decodes_both_alphabets() {
        val bytes = byteArrayOf(-5, -1, -2, 0, 1)
        val encoded = GuardBase64.encode(bytes)
        assertTrue(encoded.none { it == '=' || it == '+' || it == '/' })
        assertArrayEquals(bytes, GuardBase64.decode(encoded))
        assertArrayEquals(bytes, GuardBase64.decode(java.util.Base64.getEncoder().encodeToString(bytes)))
    }

    @Test
    fun rescue_normalizes_and_formats() {
        assertEquals("BCDFGHJKMN23456789BCDFGHJ", GuardCode.normalize_rescue("bcdfg-hjkmn 23456-789bc-dfghj"))
        assertEquals("BCDFG-HJKMN-23456-789BC-DFGHJ", GuardCode.format_rescue("BCDFGHJKMN23456789BCDFGHJ"))
    }

    @Test
    fun rescue_rejects_lookalike_characters_and_wrong_length() {
        assertNull(GuardCode.normalize_rescue("0CDFG-HJKMN-23456-789BC-DFGHJ"))
        assertNull(GuardCode.normalize_rescue("OCDFG-HJKMN-23456-789BC-DFGHJ"))
        assertNull(GuardCode.normalize_rescue("1CDFG-HJKMN-23456-789BC-DFGHJ"))
        assertNull(GuardCode.normalize_rescue("ICDFG-HJKMN-23456-789BC-DFGHJ"))
        assertNull(GuardCode.normalize_rescue("BCDFG-HJKMN-23456-789BC"))
    }
}
