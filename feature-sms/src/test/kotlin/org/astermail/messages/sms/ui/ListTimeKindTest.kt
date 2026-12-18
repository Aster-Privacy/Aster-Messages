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
import org.astermail.messages.sms.ui.components.list_time_kind
import org.astermail.messages.sms.ui.components.list_time_kind_for
import org.junit.Assert.assertEquals
import org.junit.Test

class ListTimeKindTest {
    private val zone = ZoneId.of("America/New_York")

    private fun at(year: Int, month: Int, day: Int, hour: Int, minute: Int = 0): Long =
        ZonedDateTime.of(year, month, day, hour, minute, 0, 0, zone).toInstant().toEpochMilli()

    private val now = at(2026, 10, 2, 0, 5)

    @Test
    fun same_calendar_day_is_today() {
        assertEquals(list_time_kind.today, list_time_kind_for(at(2026, 10, 2, 0, 1), now, zone))
    }

    @Test
    fun just_before_midnight_is_yesterday() {
        assertEquals(list_time_kind.yesterday, list_time_kind_for(at(2026, 10, 1, 23, 59), now, zone))
    }

    @Test
    fun start_of_yesterday_is_yesterday() {
        assertEquals(list_time_kind.yesterday, list_time_kind_for(at(2026, 10, 1, 0, 0), now, zone))
    }

    @Test
    fun two_days_back_is_weekday() {
        assertEquals(list_time_kind.weekday, list_time_kind_for(at(2026, 9, 30, 23, 59), now, zone))
    }

    @Test
    fun six_days_back_is_weekday() {
        assertEquals(list_time_kind.weekday, list_time_kind_for(at(2026, 9, 26, 0, 0), now, zone))
    }

    @Test
    fun seven_days_back_is_date() {
        assertEquals(list_time_kind.date_this_year, list_time_kind_for(at(2026, 9, 25, 23, 59), now, zone))
    }

    @Test
    fun late_evening_six_days_back_from_late_now_is_weekday() {
        val late_now = at(2026, 10, 2, 23, 55)
        assertEquals(list_time_kind.weekday, list_time_kind_for(at(2026, 9, 26, 0, 1), late_now, zone))
    }

    @Test
    fun previous_year_is_full_date() {
        assertEquals(list_time_kind.date_other_year, list_time_kind_for(at(2025, 12, 20, 12), now, zone))
    }

    @Test
    fun missing_date_is_none() {
        assertEquals(list_time_kind.none, list_time_kind_for(0L, now, zone))
    }
}
