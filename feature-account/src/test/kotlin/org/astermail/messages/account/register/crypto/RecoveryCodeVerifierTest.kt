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

package org.astermail.messages.account.register.crypto

import org.astermail.messages.account.api.AsterHttp
import org.astermail.messages.account.api.RecoveryShareData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecoveryCodeVerifierTest {
    private val code = "ASTER-ABCD-EFGH-JKLM-NPQR"
    private val verifier_salt = ByteArray(16) { it.toByte() }
    private val expected_verifier = "963b129767ae1d93f122908262aa6fe7c2672514b000e70d9a54fd3ee6763597"
    private val expected_stored =
        "41525633000102030405060708090a0b0c0d0e0f3ddf1fcfc1a1872ce9df0ccc250098e0e0127bd1b1214031e08954b82c94cd8e"

    private fun hex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it) }

    private fun unhex(text: String): ByteArray = text.chunked(2).map { it.toInt(16).toByte() }.toByteArray()

    @Test
    fun code_verifier_matches_the_independent_vector() {
        val verifier = derive_code_verifier(raw_recovery_code_hash(code), verifier_salt)
        assertEquals(expected_verifier, hex(verifier))
        assertEquals(expected_stored, hex(salted_recovery_verifier(verifier, verifier_salt)))
    }

    @Test
    fun every_stored_form_is_recognised() {
        val raw_hash = raw_recovery_code_hash(code)
        assertTrue(matches_stored_recovery_code(code, raw_hash))
        assertTrue(matches_stored_recovery_code(code, recovery_code_verifier(raw_hash)))
        assertTrue(matches_stored_recovery_code("aster abcd efgh jklm npqr", unhex(expected_stored)))
    }

    @Test
    fun another_code_or_a_damaged_value_is_not_recognised() {
        val stored = unhex(expected_stored)
        assertFalse(matches_stored_recovery_code("ASTER-ABCD-EFGH-JKLM-NPQS", stored))
        assertFalse(matches_stored_recovery_code(code, stored.copyOf(stored.size - 1)))
        assertFalse(matches_stored_recovery_code(code, ByteArray(0)))
    }

    @Test
    fun share_request_carries_the_salt_and_the_verifier() {
        val body = AsterHttp.json.encodeToString(
            RecoveryShareData.serializer(),
            RecoveryShareData("a", "b", "c", "d", "e", "f"),
        )
        assertTrue(body.contains(""""code_hash":"a""""))
        assertTrue(body.contains(""""verifier_salt":"e""""))
        assertTrue(body.contains(""""code_verifier":"f""""))
    }
}
