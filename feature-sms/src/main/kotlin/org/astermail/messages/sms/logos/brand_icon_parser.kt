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

package org.astermail.messages.sms.logos

data class IconCandidate(val href: String, val size: Int, val touch_icon: Boolean)

private const val max_head_chars = 200_000
private const val max_link_tag_chars = 4096
private const val max_icon_candidates = 32
private const val touch_icon_default_size = 180
private const val icon_default_size = 32
private const val any_size = 256

private val attribute = Regex("""(?is)(?<![a-z-])([a-z][a-z-]*+)\s*+=\s*+(?:"([^"]*+)"|'([^']*+)'|([^\s"'>]++))""")
private val whitespace = Regex("""\s+""")

fun parse_icon_candidates(html: String): List<IconCandidate> {
    val head = html.take(max_head_chars)
    val out = ArrayList<IconCandidate>()
    for (tag in link_tags(head)) {
        val candidate = icon_candidate(tag) ?: continue
        out += candidate
        if (out.size >= max_icon_candidates) break
    }
    return out.sortedWith(compareByDescending<IconCandidate> { it.size }.thenByDescending { it.touch_icon })
}

internal fun link_tags(head: String): Sequence<String> = sequence {
    var close = -2
    var from = 0
    while (true) {
        val start = find_link_open(head, from)
        if (start < 0) break
        if (close == -2 || (close >= 0 && close < start + 5)) close = head.indexOf('>', start + 5)
        if (close < 0) break
        if (close - start <= max_link_tag_chars) {
            yield(head.substring(start, close + 1))
            from = close + 1
        } else {
            from = start + 5
        }
    }
}

private fun find_link_open(head: String, from: Int): Int {
    var index = from
    while (index <= head.length - 5) {
        val found = head.indexOf("<link", index, ignoreCase = true)
        if (found < 0) return -1
        val next = found + 5
        if (next >= head.length || !is_tag_name_char(head[next])) return found
        index = found + 1
    }
    return -1
}

private fun is_tag_name_char(c: Char): Boolean = c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' || c == '_'

private fun icon_candidate(tag: String): IconCandidate? {
    val attrs = HashMap<String, String>()
    attribute.findAll(tag).forEach { match ->
        val value = match.groupValues[2].ifEmpty { match.groupValues[3] }.ifEmpty { match.groupValues[4] }
        attrs[match.groupValues[1].lowercase()] = value
    }
    val rel = attrs["rel"]?.lowercase()?.split(whitespace)?.toSet() ?: return null
    val touch_icon = "apple-touch-icon" in rel || "apple-touch-icon-precomposed" in rel
    if (!touch_icon && "icon" !in rel) return null
    val href = attrs["href"]?.trim().orEmpty()
    if (href.isEmpty() || href.startsWith("data:", ignoreCase = true)) return null
    val type = attrs["type"].orEmpty().lowercase()
    if (type.contains("svg") || href.substringBefore('?').endsWith(".svg", ignoreCase = true)) return null
    val size = parse_icon_size(attrs["sizes"]) ?: if (touch_icon) touch_icon_default_size else icon_default_size
    return IconCandidate(href = href, size = size, touch_icon = touch_icon)
}

fun parse_icon_size(sizes: String?): Int? {
    if (sizes.isNullOrBlank()) return null
    return sizes.lowercase().split(whitespace).mapNotNull { token ->
        if (token == "any") any_size else token.substringBefore('x').toIntOrNull()
    }.maxOrNull()
}
