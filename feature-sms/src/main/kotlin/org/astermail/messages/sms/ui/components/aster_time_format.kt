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

import android.content.Context
import android.text.format.DateFormat
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import org.astermail.messages.sms.settings.ParityPrefs
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs
import org.astermail.messages.sms.R

const val header_gap_ms = 60L * 60L * 1000L

enum class list_time_kind { none, today, yesterday, weekday, date_this_year, date_other_year }

fun list_time_kind_for(millis: Long, now: Long, zone: ZoneId = ZoneId.systemDefault()): list_time_kind {
    if (millis <= 0L) return list_time_kind.none
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val then = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()
    val days = ChronoUnit.DAYS.between(then, today)
    return when {
        days <= 0L -> list_time_kind.today
        days == 1L -> list_time_kind.yesterday
        days in 2L..6L -> list_time_kind.weekday
        then.year == today.year -> list_time_kind.date_this_year
        else -> list_time_kind.date_other_year
    }
}

fun should_show_header(prev_ms: Long, this_ms: Long, zone: ZoneId = ZoneId.systemDefault()): Boolean {
    if (prev_ms <= 0L || this_ms <= 0L) return true
    if (abs(this_ms - prev_ms) > header_gap_ms) return true
    val a = Instant.ofEpochMilli(prev_ms).atZone(zone).toLocalDate()
    val b = Instant.ofEpochMilli(this_ms).atZone(zone).toLocalDate()
    return a != b
}

data class aster_time_patterns(
    val time: String,
    val weekday: String,
    val short_date: String,
    val header_date: String,
    val header_date_year: String,
) {
    companion object {
        fun for_locale(locale: Locale, clock_24: Boolean, date_pattern: String? = null): aster_time_patterns = aster_time_patterns(
            time = DateFormat.getBestDateTimePattern(locale, if (clock_24) "Hmm" else "hmm"),
            weekday = DateFormat.getBestDateTimePattern(locale, "EEEE"),
            short_date = date_pattern ?: DateFormat.getBestDateTimePattern(locale, "yyMd"),
            header_date = DateFormat.getBestDateTimePattern(locale, "EEEMMMd"),
            header_date_year = DateFormat.getBestDateTimePattern(locale, "EEEMMMdyyyy"),
        )
    }
}

data class aster_time_words(
    val today: String,
    val yesterday: String,
    val day_time: String,
    val date_at_time: String,
) {
    companion object {
        fun from(context: Context): aster_time_words = aster_time_words(
            today = context.getString(R.string.thread_today),
            yesterday = context.getString(R.string.thread_yesterday),
            day_time = context.getString(R.string.time_day_time),
            date_at_time = context.getString(R.string.time_date_at_time),
        )
    }
}

class aster_time_format(
    val locale: Locale,
    val zone: ZoneId,
    patterns: aster_time_patterns,
    private val words: aster_time_words,
) {
    private val time_format = DateTimeFormatter.ofPattern(patterns.time, locale)
    private val weekday_format = DateTimeFormatter.ofPattern(patterns.weekday, locale)
    private val short_date_format = DateTimeFormatter.ofPattern(patterns.short_date, locale)
    private val header_date_format = DateTimeFormatter.ofPattern(patterns.header_date, locale)
    private val header_date_year_format = DateTimeFormatter.ofPattern(patterns.header_date_year, locale)

    private fun date_of(millis: Long): LocalDate = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()

    fun time_label(epoch_ms: Long): String =
        if (epoch_ms <= 0L) "" else time_format.format(Instant.ofEpochMilli(epoch_ms).atZone(zone))

    fun list_time_label(epoch_ms: Long, now: Long): String = when (list_time_kind_for(epoch_ms, now, zone)) {
        list_time_kind.none -> ""
        list_time_kind.today -> time_label(epoch_ms)
        list_time_kind.yesterday -> words.yesterday
        list_time_kind.weekday -> weekday_format.format(date_of(epoch_ms))
        list_time_kind.date_this_year, list_time_kind.date_other_year -> short_date_format.format(date_of(epoch_ms))
    }

    fun thread_header_day(epoch_ms: Long, now: Long): String = when (list_time_kind_for(epoch_ms, now, zone)) {
        list_time_kind.none -> ""
        list_time_kind.today -> words.today
        list_time_kind.yesterday -> words.yesterday
        list_time_kind.weekday -> weekday_format.format(date_of(epoch_ms))
        list_time_kind.date_this_year -> header_date_format.format(date_of(epoch_ms))
        list_time_kind.date_other_year -> header_date_year_format.format(date_of(epoch_ms))
    }

    fun thread_header_label(epoch_ms: Long, now: Long): String {
        val kind = list_time_kind_for(epoch_ms, now, zone)
        if (kind == list_time_kind.none) return ""
        val day = thread_header_day(epoch_ms, now)
        val time = time_label(epoch_ms)
        val template = when (kind) {
            list_time_kind.date_this_year, list_time_kind.date_other_year -> words.date_at_time
            else -> words.day_time
        }
        return String.format(locale, template, day, time)
    }

    fun should_show_header(prev_ms: Long, this_ms: Long): Boolean = should_show_header(prev_ms, this_ms, zone)

    companion object {
        @Volatile
        private var cached: Pair<List<Any>, aster_time_format>? = null

        fun of(context: Context): aster_time_format {
            val locale = context.resources.configuration.locales[0]
            val zone = ZoneId.systemDefault()
            val clock_24 = ParityPrefs.is_24_hour(context)
            val date_pattern = ParityPrefs.date_pattern(context)
            val key = listOf(locale, zone, clock_24, date_pattern.orEmpty())
            val current = cached
            if (current != null && current.first == key) return current.second
            val created = aster_time_format(locale, zone, aster_time_patterns.for_locale(locale, clock_24, date_pattern), aster_time_words.from(context))
            cached = key to created
            return created
        }
    }
}

@Composable
fun remember_aster_time_format(): aster_time_format {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val zone = ZoneId.systemDefault()
    val clock_choice by ParityPrefs.clock_format.collectAsState()
    val date_choice by ParityPrefs.date_format.collectAsState()
    val clock_24 = remember(context, clock_choice) { ParityPrefs.is_24_hour(context) }
    return remember(context, locale, zone, clock_24, date_choice) { aster_time_format.of(context) }
}
