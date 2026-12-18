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
import android.text.format.DateUtils
import java.util.Calendar
import org.astermail.messages.sms.settings.ParityPrefs

fun format_list_time(context: Context, millis: Long, now: Long = System.currentTimeMillis()): String =
    aster_time_format.of(context).list_time_label(millis, now)

fun format_message_time(context: Context, millis: Long): String =
    aster_time_format.of(context).time_label(millis)

fun format_day_header(context: Context, millis: Long): String =
    aster_time_format.of(context).thread_header_day(millis, System.currentTimeMillis())

@Suppress("DEPRECATION")
fun format_schedule_time(context: Context, millis: Long, show_year: Boolean = false): String {
    val clock = if (ParityPrefs.is_24_hour(context)) DateUtils.FORMAT_24HOUR else DateUtils.FORMAT_12HOUR
    val year = if (show_year) DateUtils.FORMAT_SHOW_YEAR else 0
    return DateUtils.formatDateTime(
        context,
        millis,
        DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_MONTH or clock or year,
    )
}

fun same_day(a: Long, b: Long): Boolean {
    val ca = Calendar.getInstance().apply { timeInMillis = a }
    val cb = Calendar.getInstance().apply { timeInMillis = b }
    return ca.get(Calendar.YEAR) == cb.get(Calendar.YEAR) && ca.get(Calendar.DAY_OF_YEAR) == cb.get(Calendar.DAY_OF_YEAR)
}
