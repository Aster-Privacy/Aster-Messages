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

data class composer_edit(val text: String, val cursor: Int)

private const val zero_width_joiner = 0x200D
private const val keycap_mark = 0x20E3
private const val carriage_return = 0x0D
private const val line_feed = 0x0A

private fun is_regional_indicator(cp: Int): Boolean = cp in 0x1F1E6..0x1F1FF

private fun is_extender(cp: Int): Boolean {
    if (cp == zero_width_joiner || cp == keycap_mark) return true
    if (cp in 0xFE00..0xFE0F) return true
    if (cp in 0xE0100..0xE01EF) return true
    if (cp in 0x1F3FB..0x1F3FF) return true
    if (cp in 0xE0020..0xE007F) return true
    return when (Character.getType(cp).toByte()) {
        Character.NON_SPACING_MARK, Character.ENCLOSING_MARK, Character.COMBINING_SPACING_MARK -> true
        else -> false
    }
}

private fun is_control(cp: Int): Boolean = cp == carriage_return || cp == line_feed || Character.getType(cp).toByte() == Character.CONTROL

fun next_grapheme_boundary(text: CharSequence, index: Int): Int {
    val length = text.length
    if (index >= length) return length
    var position = index.coerceAtLeast(0)
    val first = Character.codePointAt(text, position)
    position += Character.charCount(first)
    if (first == carriage_return && position < length && text[position].code == line_feed) return position + 1
    if (is_control(first)) return position
    if (is_regional_indicator(first) && position < length) {
        val second = Character.codePointAt(text, position)
        if (is_regional_indicator(second)) position += Character.charCount(second)
    }
    var joined = false
    while (position < length) {
        val cp = Character.codePointAt(text, position)
        when {
            joined && !is_control(cp) -> {
                position += Character.charCount(cp)
                joined = false
            }
            is_extender(cp) -> {
                position += Character.charCount(cp)
                joined = cp == zero_width_joiner
            }
            else -> return position
        }
    }
    return position
}

fun previous_grapheme_boundary(text: CharSequence, index: Int): Int {
    val target = index.coerceIn(0, text.length)
    if (target == 0) return 0
    var position = 0
    var last = 0
    while (position < target) {
        last = position
        val next = next_grapheme_boundary(text, position)
        if (next <= position) return (target - 1).coerceAtLeast(0)
        position = next
    }
    return last
}

fun snap_to_code_point(text: CharSequence, index: Int): Int {
    val clamped = index.coerceIn(0, text.length)
    if (clamped in 1 until text.length && Character.isLowSurrogate(text[clamped]) && Character.isHighSurrogate(text[clamped - 1])) {
        return clamped - 1
    }
    return clamped
}

fun insert_range(text: CharSequence, selection_start: Int, selection_end: Int): IntRange {
    val start = snap_to_code_point(text, minOf(selection_start, selection_end))
    val raw_end = maxOf(selection_start, selection_end).coerceIn(0, text.length)
    if (raw_end <= minOf(selection_start, selection_end).coerceIn(0, text.length)) return start..start
    val end = if (raw_end in 1 until text.length && Character.isLowSurrogate(text[raw_end]) && Character.isHighSurrogate(text[raw_end - 1])) raw_end + 1 else raw_end
    return start..maxOf(start, end)
}

fun insert_at_selection(text: String, selection_start: Int, selection_end: Int, insert: String): composer_edit {
    val range = insert_range(text, selection_start, selection_end)
    val updated = text.substring(0, range.first) + insert + text.substring(range.last)
    return composer_edit(updated, range.first + insert.length)
}

fun delete_range_before(text: CharSequence, selection_start: Int, selection_end: Int): IntRange? {
    val start = minOf(selection_start, selection_end).coerceIn(0, text.length)
    val end = maxOf(selection_start, selection_end).coerceIn(0, text.length)
    if (start != end) return insert_range(text, start, end)
    if (start == 0) return null
    return previous_grapheme_boundary(text, start)..start
}

fun delete_before_cursor(text: String, selection_start: Int, selection_end: Int): composer_edit {
    val range = delete_range_before(text, selection_start, selection_end)
        ?: return composer_edit(text, minOf(selection_start, selection_end).coerceIn(0, text.length))
    return composer_edit(text.substring(0, range.first) + text.substring(range.last), range.first)
}
