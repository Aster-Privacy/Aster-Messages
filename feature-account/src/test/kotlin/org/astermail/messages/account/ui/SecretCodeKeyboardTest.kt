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

package org.astermail.messages.account.ui

import androidx.compose.ui.text.input.KeyboardType
import org.junit.Assert.assertEquals
import org.junit.Test

class SecretCodeKeyboardTest {
    @Test
    fun backup_and_rescue_codes_use_a_keyboard_that_does_not_learn() {
        val options = secret_code_keyboard_options(numeric = false)
        assertEquals(KeyboardType.Password, options.keyboardType)
        assertEquals(false, options.autoCorrectEnabled)
    }

    @Test
    fun numeric_codes_use_a_number_password_keyboard() {
        val options = secret_code_keyboard_options(numeric = true)
        assertEquals(KeyboardType.NumberPassword, options.keyboardType)
        assertEquals(false, options.autoCorrectEnabled)
    }
}
