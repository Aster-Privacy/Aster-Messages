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

package org.astermail.messages.sms.recycle

import org.astermail.messages.sms.util.strip_bidi

enum class SettleAction { keep, partial, discard }

data class RestoreStep(val is_mms: Boolean, val index: Int)

object RecycleRules {
    const val day_ms = 24L * 60L * 60L * 1000L
    const val retention_days = 30
    const val retention_ms = retention_days * day_ms
    const val orphan_age_ms = 60L * 60L * 1000L
    const val snippet_max = 160
    const val address_max = 20
    private val id_pattern = Regex("^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$")
    private val part_pattern = Regex("^p_[0-9]{1,19}$")
    private val whitespace = Regex("\\s+")

    fun is_valid_id(id: String): Boolean = id_pattern.matches(id)

    fun is_valid_part_file(name: String): Boolean = part_pattern.matches(name)

    fun part_file_name(part_id: Long): String = "p_$part_id"

    fun is_expired(deleted_at: Long, now: Long): Boolean = deleted_at <= now - retention_ms

    fun purge_before(now: Long): Long = now - retention_ms

    fun <T> live(entries: List<T>, now: Long, deleted_at: (T) -> Long): List<T> = entries.filter { !is_expired(deleted_at(it), now) }

    fun days_left(deleted_at: Long, now: Long): Int {
        val remaining = deleted_at + retention_ms - now
        if (remaining <= 0L) return 0
        val days = (remaining + day_ms - 1L) / day_ms
        return days.coerceIn(1L, retention_days.toLong()).toInt()
    }

    fun settle_action(captured: Int, deleted: Int): SettleAction = when {
        deleted <= 0 -> SettleAction.discard
        deleted < captured -> SettleAction.partial
        else -> SettleAction.keep
    }

    fun restore_plan(sms_dates: List<Long>, mms_dates: List<Long>): List<RestoreStep> {
        val steps = sms_dates.mapIndexed { index, date -> Triple(date, 0, RestoreStep(false, index)) } +
            mms_dates.mapIndexed { index, date -> Triple(date, 1, RestoreStep(true, index)) }
        return steps.sortedWith(compareBy<Triple<Long, Int, RestoreStep>>({ it.first }, { it.second }, { it.third.index })).map { it.third }
    }

    fun should_skip_sms(exists: Boolean): Boolean = exists

    fun should_skip_mms(partial: Boolean, exists: Boolean): Boolean = partial && exists

    fun snippet(text: String): String = strip_bidi(text).replace(whitespace, " ").trim().take(snippet_max)

    fun split_addresses(raw: String): List<String> =
        raw.split('~').map { it.trim() }.filter { it.isNotEmpty() }.distinct()

    fun join_addresses(addresses: Collection<String>): String =
        addresses.map { it.trim().replace("~", "") }.filter { it.isNotEmpty() }.distinct().take(address_max).joinToString("~")

    fun orphan_folders(folders: Map<String, Long>, known: Set<String>, now: Long): List<String> =
        folders.filter { (name, modified) -> name !in known && now - modified >= orphan_age_ms }.keys.sorted()
}
