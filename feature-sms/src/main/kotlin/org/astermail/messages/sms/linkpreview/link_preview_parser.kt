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

package org.astermail.messages.sms.linkpreview

import java.util.Locale

data class link_preview_meta(
    val title: String?,
    val description: String?,
    val image_url: String?,
    val site_name: String?,
)

object link_preview_parser {
    const val max_field_chars = 200
    const val max_html_chars = 512 * 1024
    private const val max_url_chars = 2048
    private const val max_meta_tag_chars = 4096
    private const val max_title_open_chars = 256
    private const val max_title_chars = 4096

    private val attribute = Regex("(?<![a-zA-Z_:.-])([a-zA-Z_:.-]++)\\s*+=\\s*+(\"([^\"]*+)\"|'([^']*+)'|([^\\s\"'>]++))")
    private val inner_tag = Regex("<[^>]*>")
    private val whitespace = Regex("\\s+")
    private val entity = Regex("&(#[0-9]{1,7}|#[xX][0-9a-fA-F]{1,6}|[a-zA-Z][a-zA-Z0-9]{1,31});?")

    private val named_entities = mapOf(
        "amp" to "&",
        "lt" to "<",
        "gt" to ">",
        "quot" to "\"",
        "apos" to "'",
        "nbsp" to " ",
        "ndash" to "\u2013",
        "mdash" to "\u2014",
        "hellip" to "\u2026",
        "lsquo" to "\u2018",
        "rsquo" to "\u2019",
        "ldquo" to "\u201C",
        "rdquo" to "\u201D",
        "laquo" to "\u00AB",
        "raquo" to "\u00BB",
        "middot" to "\u00B7",
        "bull" to "\u2022",
        "copy" to "\u00A9",
        "reg" to "\u00AE",
        "trade" to "\u2122",
        "euro" to "\u20AC",
        "pound" to "\u00A3",
        "yen" to "\u00A5",
        "cent" to "\u00A2",
        "deg" to "\u00B0",
        "times" to "\u00D7",
    )

    fun parse(html: String): link_preview_meta? {
        val source = if (html.length > max_html_chars) html.substring(0, max_html_chars) else html
        val properties = HashMap<String, String>()
        for (tag in meta_tags(source)) {
            val attributes = HashMap<String, String>()
            for (match in attribute.findAll(tag)) {
                val name = match.groupValues[1].lowercase(Locale.ROOT)
                val value = match.groups[3]?.value ?: match.groups[4]?.value ?: match.groups[5]?.value ?: continue
                attributes.putIfAbsent(name, value)
            }
            val key = (attributes["property"] ?: attributes["name"])?.trim()?.lowercase(Locale.ROOT) ?: continue
            val content = attributes["content"] ?: continue
            properties.putIfAbsent(key, content)
        }
        val title = clean(properties["og:title"])
            ?: clean(properties["twitter:title"])
            ?: title_text(source)?.let { clean(it.replace(inner_tag, " ")) }
        val description = clean(properties["og:description"])
            ?: clean(properties["twitter:description"])
            ?: clean(properties["description"])
        val image = clean_url(properties["og:image:secure_url"])
            ?: clean_url(properties["og:image"])
            ?: clean_url(properties["og:image:url"])
            ?: clean_url(properties["twitter:image"])
        val site_name = clean(properties["og:site_name"])
        if (title == null && description == null) return null
        return link_preview_meta(title = title, description = description, image_url = image, site_name = site_name)
    }

    internal fun meta_tags(source: String): List<String> {
        val tags = ArrayList<String>()
        val closes = forward_finder(source, ">")
        var from = 0
        while (true) {
            val start = find_tag_open(source, "<meta", from)
            if (start < 0) break
            val end = closes.next_at(start + 5)
            if (end < 0) break
            if (end - start - 5 <= max_meta_tag_chars) {
                tags += source.substring(start, end + 1)
                from = end + 1
            } else {
                from = start + 5
            }
        }
        return tags
    }

    internal fun title_text(source: String): String? {
        val opens = forward_finder(source, ">")
        val closes = title_closes(source)
        var from = 0
        while (true) {
            val start = find_tag_open(source, "<title", from)
            if (start < 0) return null
            from = start + 6
            val open_end = opens.next_at(from)
            if (open_end < 0) return null
            if (open_end - from > max_title_open_chars) continue
            val content_start = open_end + 1
            val slot = first_at_least(closes, content_start)
            if (slot < closes.size && closes[slot] - content_start <= max_title_chars) {
                return source.substring(content_start, closes[slot])
            }
        }
    }

    private fun title_closes(source: String): IntArray {
        val out = ArrayList<Int>()
        var index = 0
        while (true) {
            val found = source.indexOf("</title", index, ignoreCase = true)
            if (found < 0) break
            var after = found + 7
            while (after < source.length && source[after] in tag_spaces) after++
            if (after < source.length && source[after] == '>') out += found
            index = maxOf(found + 1, after)
        }
        return out.toIntArray()
    }

    private val tag_spaces = charArrayOf(' ', '\t', '\n', '\u000B', '\u000C', '\r')

    private fun first_at_least(sorted: IntArray, value: Int): Int {
        var low = 0
        var high = sorted.size
        while (low < high) {
            val mid = (low + high) ushr 1
            if (sorted[mid] < value) low = mid + 1 else high = mid
        }
        return low
    }

    private fun find_tag_open(source: String, name: String, from: Int): Int {
        var index = from
        while (index <= source.length - name.length) {
            val found = source.indexOf(name, index, ignoreCase = true)
            if (found < 0) return -1
            val next = found + name.length
            if (next >= source.length || !is_word_char(source[next])) return found
            index = found + 1
        }
        return -1
    }

    private fun is_word_char(c: Char): Boolean = c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' || c == '_'

    private class forward_finder(private val source: String, private val needle: String) {
        private var cached = -2

        fun next_at(from: Int): Int {
            if (cached == -2 || (cached >= 0 && cached < from)) cached = source.indexOf(needle, from)
            return cached
        }
    }

    fun decode_entities(text: String): String = entity.replace(text) { match ->
        val body = match.groupValues[1]
        when {
            body.startsWith("#x") || body.startsWith("#X") -> code_point_text(body.substring(2).toIntOrNull(16)) ?: match.value
            body.startsWith("#") -> code_point_text(body.substring(1).toIntOrNull()) ?: match.value
            else -> named_entities[body] ?: named_entities[body.lowercase(Locale.ROOT)] ?: match.value
        }
    }

    fun clean(raw: String?): String? {
        if (raw == null) return null
        val decoded = decode_entities(raw)
        val visible = buildString(decoded.length) {
            var index = 0
            while (index < decoded.length) {
                val code_point = decoded.codePointAt(index)
                if (!is_hidden(code_point)) appendCodePoint(code_point) else append(' ')
                index += Character.charCount(code_point)
            }
        }
        val collapsed = visible.replace(whitespace, " ").trim()
        if (collapsed.isEmpty()) return null
        return cap(collapsed, max_field_chars)
    }

    fun cap(text: String, limit: Int): String {
        if (text.codePointCount(0, text.length) <= limit) return text
        val end = text.offsetByCodePoints(0, limit - 1)
        return text.substring(0, end).trimEnd() + "\u2026"
    }

    private fun clean_url(raw: String?): String? {
        val value = raw?.let { decode_entities(it) }?.trim() ?: return null
        if (value.isEmpty() || value.length > max_url_chars) return null
        if (value.any { it.isWhitespace() || it.code < 0x20 }) return null
        return value
    }

    private fun code_point_text(code_point: Int?): String? {
        if (code_point == null || code_point <= 0 || code_point > Character.MAX_CODE_POINT) return null
        if (code_point in 0xD800..0xDFFF) return null
        return String(Character.toChars(code_point))
    }

    private fun is_hidden(code_point: Int): Boolean =
        Character.isISOControl(code_point) ||
            code_point in 0x200B..0x200F ||
            code_point in 0x202A..0x202E ||
            code_point in 0x2066..0x2069 ||
            code_point == 0xFEFF
}
