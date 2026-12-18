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

package org.astermail.messages.sms.ui.composer

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PastedMediaSourceTest {
    private val own = "org.astermail.messages"

    @Test
    fun keyboard_and_gallery_content_is_accepted() {
        assertTrue(pasted_media_allowed("content", "com.google.android.inputmethod.latin.fileprovider", own))
        assertTrue(pasted_media_allowed("content", "media", own))
    }

    @Test
    fun own_provider_is_refused() {
        assertFalse(pasted_media_allowed("content", "org.astermail.messages.files", own))
        assertFalse(pasted_media_allowed("content", "ORG.ASTERMAIL.MESSAGES", own))
        assertFalse(pasted_media_allowed("content", "evil@org.astermail.messages.files", own))
    }

    @Test
    fun message_and_contact_stores_are_refused() {
        assertFalse(pasted_media_allowed("content", "mms", own))
        assertFalse(pasted_media_allowed("content", "mms-sms", own))
        assertFalse(pasted_media_allowed("content", "com.android.contacts", own))
    }

    @Test
    fun non_content_schemes_are_refused() {
        assertFalse(pasted_media_allowed("file", "", own))
        assertFalse(pasted_media_allowed(null, "media", own))
        assertFalse(pasted_media_allowed("content", null, own))
    }
}
