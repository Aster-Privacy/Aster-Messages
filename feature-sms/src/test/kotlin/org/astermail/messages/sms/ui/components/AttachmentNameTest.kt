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

package org.astermail.messages.sms.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class AttachmentNameTest {
    @Test
    fun direction_overrides_cannot_disguise_the_extension() {
        assertEquals("invoicefdp.exe", display_attachment_name("invoice\u202Efdp.exe", "File"))
        assertEquals("photo.jpg.apk", display_attachment_name("photo\u2066.jpg\u2069.apk", "File"))
        assertEquals("notes.txt", display_attachment_name("no\u200Btes.txt\n", "File"))
    }

    @Test
    fun plain_names_are_unchanged() {
        assertEquals("Report 2026.pdf", display_attachment_name("Report 2026.pdf", "File"))
        assertEquals("File", display_attachment_name("  ", "File"))
    }
}
