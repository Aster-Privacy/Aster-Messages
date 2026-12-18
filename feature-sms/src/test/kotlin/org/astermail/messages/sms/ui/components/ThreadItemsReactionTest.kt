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

import java.time.ZoneId
import java.util.Locale
import org.astermail.messages.sms.model.Attachment
import org.astermail.messages.sms.model.DeliveryState
import org.astermail.messages.sms.model.Message
import org.astermail.messages.sms.model.MessageBox
import org.junit.Assert.assertEquals
import org.junit.Test

class ThreadItemsReactionTest {
    private val zone = ZoneId.of("America/New_York")
    private val base = 1_790_000_000_000L

    private val labels = thread_date_labels(
        aster_time_format(
            locale = Locale.US,
            zone = zone,
            patterns = aster_time_patterns(
                time = "h:mm a",
                weekday = "EEEE",
                short_date = "M/d/yy",
                header_date = "EEE, MMM d",
                header_date_year = "EEE, MMM d, yyyy",
            ),
            words = aster_time_words(
                today = "Today",
                yesterday = "Yesterday",
                day_time = "%1\$s %2\$s",
                date_at_time = "%1\$s at %2\$s",
            ),
        ),
        zone,
        base,
    )

    private fun message(
        id: Long,
        body: String,
        attachments: List<Attachment> = emptyList(),
        address: String = "+15554440002",
    ) = Message(
        id = id,
        thread_id = 1L,
        address = address,
        body = body,
        date = base + id * 1000L,
        date_sent = 0L,
        box = MessageBox.inbox,
        delivery = DeliveryState.none,
        read = true,
        sub_id = -1,
        is_mms = attachments.isNotEmpty(),
        error_code = 0,
        attachments = attachments,
    )

    @Test
    fun reaction_text_with_a_picture_stays_visible() {
        val picture = Attachment(7L, "image/jpeg", "content://mms/part/7", "photo.jpg", null)
        val items = build_thread_items(
            listOf(message(1L, "hello"), message(2L, "Loved \u201Chello\u201D", listOf(picture))),
            labels,
        )
        assertEquals(2, items.size)
        assertEquals(emptyList<Any>(), items.first().reactions)
    }

    @Test
    fun group_reactions_are_counted_by_sender() {
        val items = build_thread_items(
            listOf(
                message(1L, "hello"),
                message(2L, "Loved \u201Chello\u201D", address = "+15554440003"),
                message(3L, "Loved \u201Chello\u201D", address = "+1 555 444 0003"),
                message(4L, "Removed a heart from \u201Chello\u201D", address = "+15554440004"),
            ),
            labels,
        )
        assertEquals(2, items.size)
        assertEquals(1, items.first().reactions.single().count)
    }

    @Test
    fun plain_reaction_text_still_folds() {
        val items = build_thread_items(listOf(message(1L, "hello"), message(2L, "Loved \u201Chello\u201D")), labels)
        assertEquals(1, items.size)
        assertEquals(1, items.first().reactions.size)
    }
}
