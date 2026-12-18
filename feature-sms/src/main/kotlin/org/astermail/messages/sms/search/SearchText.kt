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

package org.astermail.messages.sms.search

import java.text.Normalizer
import org.astermail.messages.sms.util.strip_bidi

class FoldedText(val text: String, val origin: IntArray)

object SearchText {
    const val escape_char = "\\"
    private const val ellipsis = "…"
    private val fold_table = arrayOfNulls<String>(Char.MAX_VALUE.code + 1)

    fun escape_like(query: String): String {
        val sb = StringBuilder(query.length + 8)
        query.forEach { c ->
            when (c) {
                '\\', '%', '_' -> {
                    sb.append('\\')
                    sb.append(c)
                }
                else -> sb.append(c)
            }
        }
        return sb.toString()
    }

    fun like_pattern(query: String): String = "%" + escape_like(query.trim()) + "%"

    private fun special_fold(c: Char): String? = when (c) {
        'ß', 'ẞ' -> "ss"
        'æ', 'Æ' -> "ae"
        'œ', 'Œ' -> "oe"
        'ø', 'Ø' -> "o"
        'ł', 'Ł' -> "l"
        'đ', 'Đ', 'ð', 'Ð' -> "d"
        'þ', 'Þ' -> "th"
        'ı', 'İ' -> "i"
        '’', '‘', 'ʼ' -> "'"
        '“', '”' -> "\""
        ' ' -> " "
        else -> null
    }

    fun fold_char(c: Char): String {
        if (c.code < 128) return if (c in 'A'..'Z') (c + 32).toString() else c.toString()
        fold_table[c.code]?.let { return it }
        val folded = special_fold(c) ?: run {
            if (c.isSurrogate()) return@run c.toString()
            val decomposed = Normalizer.normalize(c.toString(), Normalizer.Form.NFD)
            val sb = StringBuilder(decomposed.length)
            decomposed.forEach { d ->
                if (Character.getType(d) != Character.NON_SPACING_MARK.toInt()) sb.append(d.lowercaseChar())
            }
            sb.toString()
        }
        fold_table[c.code] = folded
        return folded
    }

    fun fold(text: String): String {
        var plain = true
        for (c in text) {
            if (c.code >= 128 || c in 'A'..'Z') {
                plain = false
                break
            }
        }
        if (plain) return text
        val sb = StringBuilder(text.length)
        for (c in text) {
            if (c.code < 128) sb.append(if (c in 'A'..'Z') c + 32 else c) else sb.append(fold_char(c))
        }
        return sb.toString()
    }

    fun fold_mapped(text: String): FoldedText {
        val sb = StringBuilder(text.length)
        var origin = IntArray(text.length + 8)
        var count = 0
        text.forEachIndexed { index, c ->
            val piece = fold_char(c)
            piece.forEach { p ->
                if (count == origin.size) origin = origin.copyOf(origin.size * 2)
                origin[count] = index
                sb.append(p)
                count++
            }
        }
        return FoldedText(sb.toString(), origin.copyOf(count))
    }

    fun terms(query: String): List<String> =
        fold(query).split(' ', '\t', '\n', '\r').map { it.trim() }.filter { it.isNotEmpty() }.distinct()

    fun is_word_char(c: Char): Boolean = Character.isLetterOrDigit(c)

    fun match_ranges(text: String, terms: List<String>): List<IntRange> {
        if (text.isEmpty() || terms.isEmpty()) return emptyList()
        val folded = fold_mapped(text)
        val hay = folded.text
        val raw = ArrayList<IntRange>()
        terms.forEach { term ->
            if (term.isEmpty()) return@forEach
            var from = 0
            while (from <= hay.length - term.length) {
                val index = hay.indexOf(term, from)
                if (index < 0) break
                val start = folded.origin[index]
                val end = folded.origin[index + term.length - 1]
                raw.add(start..end)
                from = index + term.length
            }
        }
        if (raw.isEmpty()) return emptyList()
        raw.sortBy { it.first }
        val merged = ArrayList<IntRange>()
        var current = raw[0]
        for (i in 1 until raw.size) {
            val next = raw[i]
            current = if (next.first <= current.last + 1) current.first..maxOf(current.last, next.last) else {
                merged.add(current)
                next
            }
        }
        merged.add(current)
        return merged
    }

    private fun flatten(body: String): String = body.replace('\n', ' ').replace('\r', ' ').replace('\t', ' ')

    fun snippet_around(body: String, query: String, radius: Int = 40): String =
        snippet_for_terms(body, terms(query), radius)

    fun snippet_for_terms(body: String, terms: List<String>, radius: Int = 40): String {
        val flat = flatten(strip_bidi(body))
        val lead = flat.indexOfFirst { !it.isWhitespace() }
        if (lead < 0) return ""
        val trimmed = flat.substring(lead).trimEnd()
        val first = match_ranges(trimmed, terms).firstOrNull()
        if (first == null) {
            return if (trimmed.length <= radius * 2) trimmed else trimmed.substring(0, safe_end(trimmed, radius * 2)).trimEnd() + ellipsis
        }
        var start = safe_start(trimmed, (first.first - radius).coerceAtLeast(0))
        var end = safe_end(trimmed, (first.last + 1 + radius).coerceAtMost(trimmed.length))
        if (start > 0) {
            val space = trimmed.indexOf(' ', start)
            if (space in start until first.first) start = space + 1
        }
        if (end < trimmed.length) {
            val space = trimmed.lastIndexOf(' ', end)
            if (space > first.last) end = space
        }
        val prefix = if (start > 0) ellipsis else ""
        val suffix = if (end < trimmed.length) ellipsis else ""
        return prefix + trimmed.substring(start, end).trim() + suffix
    }

    private fun safe_start(text: String, index: Int): Int =
        if (index in 1 until text.length && text[index].isLowSurrogate() && text[index - 1].isHighSurrogate()) index - 1 else index

    private fun safe_end(text: String, index: Int): Int =
        if (index in 1 until text.length && text[index].isLowSurrogate() && text[index - 1].isHighSurrogate()) index + 1 else index

    fun matches(haystack: String, query: String): Boolean {
        val needles = terms(query)
        if (needles.isEmpty()) return false
        val hay = fold(haystack)
        return needles.all { hay.contains(it) }
    }
}
