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

package org.astermail.messages.sms.spam

import org.astermail.messages.sms.settings.keyword_matcher
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream

data class block_list_contents(
    val numbers: List<String> = emptyList(),
    val patterns: List<String> = emptyList(),
    val keywords: List<String> = emptyList(),
) {
    val total: Int get() = numbers.size + patterns.size + keywords.size
}

object block_list_file {
    const val max_bytes = 256 * 1024
    const val max_numbers = 5_000
    const val max_entry_chars = 128
    const val mime_type = "text/plain"
    const val file_name = "aster_messages_block_list.txt"
    private const val pattern_prefix = "pattern:"
    private const val keyword_prefix = "keyword:"
    private const val number_prefix = "number:"
    private val prefixes = listOf(pattern_prefix, keyword_prefix, number_prefix)

    fun encode(contents: block_list_contents): String = buildString {
        contents.numbers.filter(::writable).forEach { append(number_line(it)).append('\n') }
        contents.patterns.filter(::writable).forEach { append(pattern_prefix).append(it).append('\n') }
        contents.keywords.filter(::writable).forEach { append(keyword_prefix).append(it).append('\n') }
    }

    private fun writable(value: String): Boolean = value.isNotBlank() && value.none { it.isISOControl() }

    private fun number_line(value: String): String {
        val plain = value.trim()
        val marked = prefixes.any { plain.startsWith(it, ignoreCase = true) } || plain.any { it == ',' || it == ';' }
        return if (marked) number_prefix + plain else plain
    }

    fun read_capped(input: InputStream): String {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            if (out.size() + read > max_bytes) throw IOException("block list too large")
            out.write(buffer, 0, read)
        }
        return out.toString(Charsets.UTF_8.name())
    }

    fun decode(text: String): block_list_contents {
        val numbers = LinkedHashSet<String>()
        val patterns = LinkedHashSet<String>()
        val keywords = LinkedHashSet<String>()
        text.splitToSequence('\n', '\r')
            .map { it.trim() }
            .filter { it.isNotEmpty() && it.length <= max_entry_chars && it.none { c -> c.isISOControl() } }
            .forEach { line ->
                when {
                    line.startsWith(pattern_prefix, ignoreCase = true) ->
                        line.substring(pattern_prefix.length).trim()
                            .takeIf { it.isNotEmpty() && patterns.size < SpamStore.max_patterns }?.let { patterns.add(it) }
                    line.startsWith(number_prefix, ignoreCase = true) ->
                        line.substring(number_prefix.length).trim()
                            .takeIf { it.isNotEmpty() && numbers.size < max_numbers }?.let { numbers.add(it) }
                    line.startsWith(keyword_prefix, ignoreCase = true) ->
                        keyword_matcher.clean(line.substring(keyword_prefix.length))
                            ?.takeIf { keywords.size < keyword_matcher.max_keywords }?.let { keywords.add(it) }
                    else -> line.split(',', ';').map { it.trim() }.filter { it.isNotEmpty() }.forEach { value ->
                        if (numbers.size < max_numbers) numbers.add(value)
                    }
                }
            }
        return block_list_contents(numbers.toList(), patterns.toList(), keywords.toList())
    }
}
