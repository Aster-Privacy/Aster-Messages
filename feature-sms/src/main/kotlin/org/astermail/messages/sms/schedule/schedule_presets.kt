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

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.TemporalAdjusters

enum class SchedulePresetKind { later_today, tonight, tomorrow, monday }

data class SchedulePreset(val kind: SchedulePresetKind, val send_at: Long)

object SchedulePresets {
    val later_today_time: LocalTime = LocalTime.of(18, 0)
    val tonight_time: LocalTime = LocalTime.of(21, 0)
    val morning_time: LocalTime = LocalTime.of(8, 0)
    const val min_lead_ms = 60 * 60_000L
    const val min_future_ms = 60_000L

    fun compute(now: Long, zone: ZoneId): List<SchedulePreset> {
        val current = Instant.ofEpochMilli(now).atZone(zone)
        val today = current.toLocalDate()
        val result = mutableListOf<SchedulePreset>()
        add_if_ahead(result, SchedulePresetKind.later_today, at(today, later_today_time, zone), now)
        add_if_ahead(result, SchedulePresetKind.tonight, at(today, tonight_time, zone), now)
        val tomorrow = today.plusDays(1)
        result += SchedulePreset(SchedulePresetKind.tomorrow, at(tomorrow, morning_time, zone))
        val monday = today.with(TemporalAdjusters.next(DayOfWeek.MONDAY))
        if (monday != tomorrow) result += SchedulePreset(SchedulePresetKind.monday, at(monday, morning_time, zone))
        return result
    }

    fun combine(date_utc_millis: Long, hour: Int, minute: Int, zone: ZoneId): Long {
        val date = Instant.ofEpochMilli(date_utc_millis).atZone(ZoneId.of("UTC")).toLocalDate()
        return at(date, LocalTime.of(hour.coerceIn(0, 23), minute.coerceIn(0, 59)), zone)
    }

    fun date_picker_millis(send_at: Long, zone: ZoneId): Long =
        Instant.ofEpochMilli(send_at).atZone(zone).toLocalDate().atStartOfDay(ZoneId.of("UTC")).toInstant().toEpochMilli()

    fun is_selectable_date(date_utc_millis: Long, now: Long, zone: ZoneId): Boolean {
        val date = Instant.ofEpochMilli(date_utc_millis).atZone(ZoneId.of("UTC")).toLocalDate()
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        return !date.isBefore(today)
    }

    fun is_valid(send_at: Long, now: Long): Boolean = send_at - now >= min_future_ms

    fun default_pick(now: Long, zone: ZoneId): ZonedDateTime {
        val current = Instant.ofEpochMilli(now).atZone(zone).plusHours(1)
        return current.withMinute(0).withSecond(0).withNano(0)
    }

    private fun add_if_ahead(target: MutableList<SchedulePreset>, kind: SchedulePresetKind, send_at: Long, now: Long) {
        if (send_at - now >= min_lead_ms) target += SchedulePreset(kind, send_at)
    }

    private fun at(date: LocalDate, time: LocalTime, zone: ZoneId): Long = ZonedDateTime.of(date, time, zone).toInstant().toEpochMilli()
}
