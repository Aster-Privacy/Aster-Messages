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

package org.astermail.messages.sms.notify

import org.junit.Assert.assertEquals
import org.junit.Test

class NotificationTextCleanTest {
    @Test
    fun direction_marks_are_removed_from_sender_names() {
        assertEquals("Bankexe.jpg", NotificationPrivacy.clean_name("Bank\u202Eexe.jpg"))
        assertEquals("Mom", NotificationPrivacy.clean_name("\u2067Mom\u2069\u200F"))
    }

    @Test
    fun hidden_characters_are_removed_from_previews() {
        assertEquals("Pay at site.com now", NotificationPrivacy.preview_text("Pay at \u202Asite\u200B.com\u202C now\u0007"))
    }

    @Test
    fun line_breaks_and_joined_emoji_are_kept() {
        val family = "\uD83D\uDC68\u200D\uD83D\uDC69"
        assertEquals("Hi\n$family", NotificationPrivacy.preview_text("Hi\n$family"))
    }

    @Test
    fun names_stay_on_one_line() {
        assertEquals("Ann Lee", NotificationPrivacy.clean_name(" Ann\nLee "))
    }
}
