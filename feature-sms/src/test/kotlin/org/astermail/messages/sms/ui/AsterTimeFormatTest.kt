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

import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale
import org.astermail.messages.sms.ui.components.aster_time_format
import org.astermail.messages.sms.ui.components.aster_time_patterns
import org.astermail.messages.sms.ui.components.aster_time_words
import org.astermail.messages.sms.ui.components.should_show_header
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AsterTimeFormatTest {
    private val zone = ZoneId.of("America/New_York")

    private fun at(year: Int, month: Int, day: Int, hour: Int, minute: Int = 0): Long =
        ZonedDateTime.of(year, month, day, hour, minute, 0, 0, zone).toInstant().toEpochMilli()

    private val now = at(2026, 10, 2, 20, 0)

    private fun format(clock_24: Boolean = false) = aster_time_format(
        locale = Locale.US,
        zone = zone,
        patterns = aster_time_patterns(
            time = if (clock_24) "HH:mm" else "h:mm a",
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
    )

    @Test
    fun list_shows_time_for_today() {
        assertEquals("6:48 PM", format().list_time_label(at(2026, 10, 2, 18, 48), now))
    }

    @Test
    fun list_respects_24_hour_clock() {
        assertEquals("18:48", format(clock_24 = true).list_time_label(at(2026, 10, 2, 18, 48), now))
    }

    @Test
    fun list_shows_yesterday() {
        assertEquals("Yesterday", format().list_time_label(at(2026, 10, 1, 9, 0), now))
    }

    @Test
    fun list_shows_weekday_within_a_week() {
        assertEquals("Tuesday", format().list_time_label(at(2026, 9, 29, 9, 0), now))
    }

    @Test
    fun list_shows_numeric_date_after_a_week() {
        assertEquals("9/23/26", format().list_time_label(at(2026, 9, 23, 9, 0), now))
        assertEquals("12/20/25", format().list_time_label(at(2025, 12, 20, 9, 0), now))
    }

    @Test
    fun list_is_blank_for_missing_date() {
        assertEquals("", format().list_time_label(0L, now))
    }

    @Test
    fun header_today_yesterday_and_weekday_carry_time() {
        assertEquals("Today 6:48 PM", format().thread_header_label(at(2026, 10, 2, 18, 48), now))
        assertEquals("Yesterday 6:48 PM", format().thread_header_label(at(2026, 10, 1, 18, 48), now))
        assertEquals("Tuesday 6:48 PM", format().thread_header_label(at(2026, 9, 29, 18, 48), now))
    }

    @Test
    fun header_older_dates_use_at_and_year_only_when_needed() {
        assertEquals("Wed, Sep 23 at 6:48 PM", format().thread_header_label(at(2026, 9, 23, 18, 48), now))
        assertEquals("Sat, Dec 20, 2025 at 6:48 PM", format().thread_header_label(at(2025, 12, 20, 18, 48), now))
    }

    @Test
    fun header_shows_after_an_hour_gap() {
        assertTrue(should_show_header(at(2026, 10, 2, 10, 0), at(2026, 10, 2, 11, 1), zone))
        assertFalse(should_show_header(at(2026, 10, 2, 10, 0), at(2026, 10, 2, 10, 59), zone))
    }

    @Test
    fun header_shows_on_a_new_day() {
        assertTrue(should_show_header(at(2026, 10, 1, 23, 50), at(2026, 10, 2, 0, 5), zone))
    }

    @Test
    fun header_shows_for_first_message() {
        assertTrue(should_show_header(0L, at(2026, 10, 2, 10, 0), zone))
    }
}
