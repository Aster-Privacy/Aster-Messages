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

package org.astermail.messages.account.ui.register

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RegisterKeyStorageCopyTest {
    private val strings = File("src/main/res/values/strings_register.xml").readText()

    @Test
    fun sign_up_copy_never_claims_keys_stay_off_the_server() {
        listOf("never sent", "never leave", "stored locally on this device").forEach { claim ->
            assertFalse(claim, strings.contains(claim, ignoreCase = true))
        }
    }

    @Test
    fun sign_up_copy_says_a_password_protected_copy_is_stored() {
        assertTrue(strings.contains("encrypted with your password before a copy is stored on our servers"))
    }
}
