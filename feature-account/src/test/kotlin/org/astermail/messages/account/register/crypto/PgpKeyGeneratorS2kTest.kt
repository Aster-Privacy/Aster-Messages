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

import org.bouncycastle.openpgp.PGPSecretKeyRing
import org.bouncycastle.openpgp.PGPUtil
import org.bouncycastle.openpgp.operator.bc.BcKeyFingerprintCalculator
import org.junit.Assert.assertTrue
import org.junit.Test

class PgpKeyGeneratorS2kTest {
    @Test
    fun private_keys_are_locked_with_a_slow_s2k() {
        val result = PgpKeyGenerator.generate("alex", "alex@astermail.org", "correct horse".toCharArray())
        val decoded = PGPUtil.getDecoderStream(result.armored_private_key.byteInputStream())
        val ring = PGPSecretKeyRing(decoded, BcKeyFingerprintCalculator())
        ring.secretKeys.forEach { key ->
            val s2k = key.s2K
            assertTrue(s2k.iterationCount >= 16_777_216L)
        }
    }
}
