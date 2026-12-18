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
import org.junit.Test

class RegisterSessionChoiceTest {
    private val register_ui = File("src/main/kotlin/org/astermail/messages/account/ui/register")

    @Test
    fun sign_up_offers_no_session_choice_the_device_cannot_honor() {
        val strings = File("src/main/res/values/strings_register.xml").readText()
        assertFalse(strings.contains("register_keep_me_signed_in"))
        register_ui.listFiles { file -> file.extension == "kt" }!!.forEach { file ->
            assertFalse(file.name, file.readText().contains("remember_me"))
        }
    }
}
