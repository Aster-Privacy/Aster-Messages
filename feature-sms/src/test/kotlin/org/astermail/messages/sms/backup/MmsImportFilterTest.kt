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

package org.astermail.messages.sms.backup

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MmsImportFilterTest {
    private val key = BackupKeys.mms_key("+15551234567", 1_700_000_000_000L, "")

    private fun picture(data: String) = BackupMms(
        date = 1_700_000_000_000L,
        msg_box = 1,
        address = "+15551234567",
        parts = listOf(BackupMmsPart(ct = "image/jpeg", data = data)),
    )

    @Test
    fun two_pictures_in_the_same_second_are_both_restored() {
        val filter = MmsImportFilter()
        assertTrue(filter.accept(key, picture("AAAA")))
        assertTrue(filter.accept(key, picture("BBBB")))
    }

    @Test
    fun restoring_the_same_backup_again_adds_nothing() {
        val filter = MmsImportFilter()
        repeat(2) { filter.note_existing(key) }
        assertFalse(filter.accept(key, picture("AAAA")))
        assertFalse(filter.accept(key, picture("BBBB")))
    }

    @Test
    fun a_missing_second_picture_is_restored() {
        val filter = MmsImportFilter()
        filter.note_existing(key)
        assertFalse(filter.accept(key, picture("AAAA")))
        assertTrue(filter.accept(key, picture("BBBB")))
    }

    @Test
    fun an_exact_copy_inside_one_backup_is_restored_once() {
        val filter = MmsImportFilter()
        assertTrue(filter.accept(key, picture("AAAA")))
        assertFalse(filter.accept(key, picture("AAAA")))
    }
}
