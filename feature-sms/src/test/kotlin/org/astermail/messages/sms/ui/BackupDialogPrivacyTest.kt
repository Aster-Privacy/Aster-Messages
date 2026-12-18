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

package org.astermail.messages.sms.ui

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupDialogPrivacyTest {
    private val source = File("src/main/kotlin/org/astermail/messages/sms/ui/backup_dialogs.kt").readText()

    @Test
    fun passphrase_dialogs_stay_out_of_screenshots() {
        listOf("backup_create_passphrase_dialog", "backup_enter_passphrase_dialog").forEach { name ->
            val body = source.substringAfter("fun $name(").substringBefore("\nfun ")
            assertTrue(name, body.contains("secure = true"))
        }
    }
}
