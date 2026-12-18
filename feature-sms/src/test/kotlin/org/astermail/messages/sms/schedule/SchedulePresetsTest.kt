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

package org.astermail.messages.sms.schedule

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class SchedulePresetsTest {
    private val zone = ZoneId.of("Europe/Paris")

    private fun at(text: String): Long = LocalDateTime.parse(text).atZone(zone).toInstant().toEpochMilli()

    private fun kinds(now: Long) = SchedulePresets.compute(now, zone).map { it.kind }

    @Test
    fun morning_shows_every_preset() {
        val now = at("2026-10-01T09:00")
        assertEquals(
            listOf(SchedulePresetKind.later_today, SchedulePresetKind.tonight, SchedulePresetKind.tomorrow, SchedulePresetKind.monday),
            kinds(now),
        )
        val presets = SchedulePresets.compute(now, zone)
        assertEquals(at("2026-10-01T18:00"), presets[0].send_at)
        assertEquals(at("2026-10-02T08:00"), presets[2].send_at)
        assertEquals(at("2026-10-05T08:00"), presets[3].send_at)
    }

    @Test
    fun evening_drops_presets_less_than_an_hour_away() {
        assertEquals(listOf(SchedulePresetKind.tonight, SchedulePresetKind.tomorrow, SchedulePresetKind.monday), kinds(at("2026-10-01T17:30")))
        assertEquals(listOf(SchedulePresetKind.tomorrow, SchedulePresetKind.monday), kinds(at("2026-10-01T20:30")))
    }

    @Test
    fun sunday_skips_duplicate_monday() {
        assertEquals(DayOfWeek.SUNDAY, LocalDate.parse("2026-10-04").dayOfWeek)
        assertFalse(SchedulePresetKind.monday in kinds(at("2026-10-04T22:00")))
    }

    @Test
    fun monday_preset_is_next_week_on_monday() {
        val presets = SchedulePresets.compute(at("2026-10-05T09:00"), zone)
        assertEquals(at("2026-10-12T08:00"), presets.last().send_at)
    }

    @Test
    fun picker_date_round_trips() {
        val send_at = at("2026-12-24T23:30")
        val utc = SchedulePresets.date_picker_millis(send_at, zone)
        assertEquals(send_at, SchedulePresets.combine(utc, 23, 30, zone))
    }

    @Test
    fun past_dates_are_not_selectable() {
        val now = at("2026-10-02T10:00")
        val yesterday = LocalDate.parse("2026-10-01").atStartOfDay(ZoneId.of("UTC")).toInstant().toEpochMilli()
        val today = LocalDate.parse("2026-10-02").atStartOfDay(ZoneId.of("UTC")).toInstant().toEpochMilli()
        assertFalse(SchedulePresets.is_selectable_date(yesterday, now, zone))
        assertTrue(SchedulePresets.is_selectable_date(today, now, zone))
    }

    @Test
    fun times_must_be_in_the_future() {
        val now = at("2026-10-02T10:00")
        assertFalse(SchedulePresets.is_valid(now + 30_000L, now))
        assertTrue(SchedulePresets.is_valid(now + 60_000L, now))
    }

    @Test
    fun default_pick_is_next_full_hour() {
        val pick = SchedulePresets.default_pick(at("2026-10-02T10:20"), zone)
        assertEquals(Instant.ofEpochMilli(at("2026-10-02T11:00")), pick.toInstant())
    }
}
