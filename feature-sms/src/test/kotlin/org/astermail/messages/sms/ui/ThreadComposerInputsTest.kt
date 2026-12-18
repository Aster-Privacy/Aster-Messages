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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThreadComposerInputsTest {
    @Test
    fun link_text_is_added_after_the_saved_draft() {
        assertEquals("half written reply\nhello from a link", ThreadViewModel.merged_draft("half written reply", "hello from a link"))
    }

    @Test
    fun prefilled_text_is_not_stored_until_it_is_edited() {
        val alone = ThreadViewModel.open_draft(null, "text from a link")
        assertEquals("text from a link", alone.text)
        assertEquals(alone.text, alone.unedited)
        val joined = ThreadViewModel.open_draft("half written", "text from a link")
        assertEquals("half written\ntext from a link", joined.text)
        assertEquals(joined.text, joined.unedited)
    }

    @Test
    fun saved_draft_is_used_when_no_link_text_arrives() {
        assertEquals("half written reply", ThreadViewModel.merged_draft("half written reply", ""))
        assertEquals("hello", ThreadViewModel.merged_draft(null, "hello"))
        assertEquals("hello", ThreadViewModel.merged_draft("hello", "hello"))
    }

    @Test
    fun message_store_sources_are_refused() {
        assertFalse(ThreadViewModel.attachment_source_allowed("content", "mms", "org.astermail.messages"))
        assertFalse(ThreadViewModel.attachment_source_allowed("content", "MMS", "org.astermail.messages"))
        assertFalse(ThreadViewModel.attachment_source_allowed("content", "mms-sms", "org.astermail.messages"))
        assertFalse(ThreadViewModel.attachment_source_allowed("content", "com.android.providers.telephony", "org.astermail.messages"))
        assertTrue(ThreadViewModel.attachment_source_allowed("content", "media", "org.astermail.messages"))
    }

    @Test
    fun forwarded_attachments_from_this_app_are_recognised() {
        val own = "org.astermail.messages.mms"
        assertTrue(ThreadViewModel.is_own_export("content://org.astermail.messages.mms/mms/share_5.jpg", own))
        assertFalse(ThreadViewModel.is_own_export("content://org.astermail.messages.mms.other/mms/share_5.jpg", own))
        assertFalse(ThreadViewModel.is_own_export("content://10@org.astermail.messages.mms/mms/share_5.jpg", own))
        assertFalse(ThreadViewModel.is_own_export("content://media/external/images/media/5", own))
    }

    @Test
    fun reactions_are_not_sent_to_sender_names() {
        assertFalse(ThreadViewModel.can_reply_to(listOf("Prize Bank")))
        assertFalse(ThreadViewModel.can_reply_to(emptyList()))
        assertTrue(ThreadViewModel.can_reply_to(listOf("+15551234567")))
    }

    @Test
    fun wallpapers_with_huge_or_unreadable_dimensions_are_refused() {
        assertFalse(ThreadViewModel.wallpaper_size_allowed(-1, -1))
        assertFalse(ThreadViewModel.wallpaper_size_allowed(60_000, 60_000))
        assertFalse(ThreadViewModel.wallpaper_size_allowed(8000, 8000))
        assertTrue(ThreadViewModel.wallpaper_size_allowed(1080, 2400))
    }

    @Test
    fun every_typed_recipient_is_counted() {
        assertEquals(0, typed_recipient_count(" , "))
        assertEquals(1, typed_recipient_count("+15551234567,"))
        assertEquals(3, typed_recipient_count("+15551234567; 22000,\n+15557654321"))
    }
}
