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

import org.astermail.messages.account.account_picture_max_chars
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AccountProfileAvatarTest {
    @Test
    fun https_picture_passes_through() {
        val url = "https://app.astermail.org/avatar.png"
        assertEquals(url, decode_account_picture_model(url))
    }

    @Test
    fun oversized_picture_is_rejected_before_decoding() {
        val huge = "data:image/png;base64," + "A".repeat(account_picture_max_chars)
        assertNull(decode_account_picture_model(huge))
        assertNull(decode_account_picture_model("https://" + "a".repeat(account_picture_max_chars)))
    }

    @Test
    fun https_pictures_on_other_hosts_are_rejected() {
        listOf(
            "https://tracker.example/u/1.png",
            "https://astermail.org.tracker.example/a.png",
            "https://evilastermail.org/a.png",
            "https://user@app.astermail.org/a.png",
            "https://app.astermail.org:8443/a.png",
        ).forEach { assertNull(it, decode_account_picture_model(it)) }
    }

    @Test
    fun unsupported_schemes_are_rejected() {
        listOf("http://example.com/a.png", "file:///sdcard/a.png", "content://x/y", "javascript:alert(1)", "data:image/png,raw")
            .forEach { assertNull(it, decode_account_picture_model(it)) }
    }
}
