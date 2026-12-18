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

package org.astermail.messages.sms.mms

import android.content.Intent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MmsGrantTest {
    @Test
    fun sent_and_acknowledged_pdus_are_read_only_for_the_phone_process() {
        val flags = MmsFiles.phone_grant_flags(writable = false)
        assertEquals(Intent.FLAG_GRANT_READ_URI_PERMISSION, flags)
        assertEquals(0, flags and Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
    }

    @Test
    fun downloads_can_be_written_by_the_phone_process() {
        val flags = MmsFiles.phone_grant_flags(writable = true)
        assertTrue(flags and Intent.FLAG_GRANT_WRITE_URI_PERMISSION != 0)
        assertTrue(flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
    }
}
