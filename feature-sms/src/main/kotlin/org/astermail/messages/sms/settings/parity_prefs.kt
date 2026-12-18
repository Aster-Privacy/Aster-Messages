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

package org.astermail.messages.sms.settings

import android.content.Context
import android.content.SharedPreferences
import android.text.format.DateFormat
import java.text.Normalizer
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ClockFormatChoice { system, h12, h24 }

enum class DateFormatChoice(val pattern: String?) {
    system(null),
    day_month_year("dd/MM/yyyy"),
    month_day_year("MM/dd/yyyy"),
    year_month_day("yyyy-MM-dd"),
    day_month_year_dots("dd.MM.yyyy"),
}

object simple_characters {
    private val combining_marks = Regex("\\p{Mn}+")
    private val replacements = mapOf(
        'ß' to "ss", 'ẞ' to "SS", 'Æ' to "AE", 'æ' to "ae", 'Ø' to "O", 'ø' to "o", 'Œ' to "OE", 'œ' to "oe",
        'Ł' to "L", 'ł' to "l", 'Đ' to "D", 'đ' to "d", 'Þ' to "Th", 'þ' to "th", 'ı' to "i",
        Char(0x2018) to "'", Char(0x2019) to "'", Char(0x201A) to "'", Char(0x201C) to "\"", Char(0x201D) to "\"", Char(0x201E) to "\"",
        Char(0x2013) to "-", Char(0x2014) to "-", Char(0x2026) to "...", Char(0x00A0) to " ",
    )

    fun apply(text: String): String {
        if (text.all { it.code < 0x80 }) return text
        val out = StringBuilder(text.length)
        var index = 0
        while (index < text.length) {
            val cp = text.codePointAt(index)
            val count = Character.charCount(cp)
            val chunk = text.substring(index, index + count)
            out.append(convert(chunk))
            index += count
        }
        return out.toString()
    }

    private fun convert(chunk: String): String {
        if (chunk.length == 1) replacements[chunk[0]]?.let { return it }
        val script = Character.UnicodeScript.of(chunk.codePointAt(0))
        if (script != Character.UnicodeScript.LATIN) return chunk
        val stripped = combining_marks.replace(Normalizer.normalize(chunk, Normalizer.Form.NFD), "")
        return stripped.ifEmpty { chunk }
    }
}

object keyword_matcher {
    const val max_keywords = 200
    const val max_length = 64
    const val min_length = 2
    private val combining_marks = Regex("[\\p{Mn}\\p{Cf}]+")
    private val invisible = Regex("\\p{Cf}+")
    private val spaces = Regex("\\s+")
    private val lookalikes = mapOf(
        '\u0430' to 'a', '\u0435' to 'e', '\u043E' to 'o', '\u0440' to 'p', '\u0441' to 'c', '\u0443' to 'y',
        '\u0445' to 'x', '\u0456' to 'i', '\u0458' to 'j', '\u0455' to 's', '\u0501' to 'd', '\u04BB' to 'h',
        '\u03BF' to 'o', '\u03B1' to 'a', '\u03B5' to 'e', '\u03B9' to 'i', '\u03BA' to 'k', '\u03BD' to 'v',
        '\u03C1' to 'p', '\u03C4' to 't', '\u03C5' to 'u', '\u03C7' to 'x',
    )

    private val ideographic = setOf(
        Character.UnicodeScript.HAN, Character.UnicodeScript.HIRAGANA,
        Character.UnicodeScript.KATAKANA, Character.UnicodeScript.HANGUL,
    )

    fun long_enough(word: String): Boolean {
        val count = word.codePointCount(0, word.length)
        if (count >= min_length) return true
        if (count != 1) return false
        return Character.UnicodeScript.of(word.codePointAt(0)) in ideographic
    }

    fun normalize(text: String): String {
        val folded = combining_marks.replace(Normalizer.normalize(text, Normalizer.Form.NFKD), "").lowercase(Locale.ROOT)
        val mapped = buildString(folded.length) { folded.forEach { append(lookalikes[it] ?: it) } }
        return mapped.replace(spaces, " ").trim()
    }

    fun clean(raw: String): String? {
        val value = invisible.replace(raw, "").replace(spaces, " ").trim()
        if (value.isEmpty() || value.length > max_length) return null
        if (!long_enough(normalize(value))) return null
        return value
    }

    fun matches(keywords: Collection<String>, body: String): Boolean {
        if (keywords.isEmpty() || body.isBlank()) return false
        val haystack = normalize(body)
        return keywords.any { keyword ->
            val needle = normalize(keyword)
            long_enough(needle) && haystack.contains(needle)
        }
    }
}

object ParityPrefs {
    private const val file_name = "aster_parity_prefs"
    private const val key_clock = "clock_format"
    private const val key_date = "date_format"
    private const val key_simple = "simple_characters"
    private const val key_counter = "character_counter"
    private const val key_keywords = "blocked_keywords"
    private const val keyword_separator = '\n'

    @Volatile
    private var prefs: SharedPreferences? = null

    private val clock_state = MutableStateFlow(ClockFormatChoice.system)
    private val date_state = MutableStateFlow(DateFormatChoice.system)
    private val simple_state = MutableStateFlow(false)
    private val counter_state = MutableStateFlow(true)
    private val keywords_state = MutableStateFlow<List<String>>(emptyList())

    val clock_format: StateFlow<ClockFormatChoice> = clock_state.asStateFlow()
    val date_format: StateFlow<DateFormatChoice> = date_state.asStateFlow()
    val simple_characters_enabled: StateFlow<Boolean> = simple_state.asStateFlow()
    val character_counter_enabled: StateFlow<Boolean> = counter_state.asStateFlow()
    val blocked_keywords: StateFlow<List<String>> = keywords_state.asStateFlow()

    fun load(context: Context): SharedPreferences {
        prefs?.let { return it }
        synchronized(this) {
            prefs?.let { return it }
            val created = context.applicationContext.getSharedPreferences(file_name, Context.MODE_PRIVATE)
            clock_state.value = ClockFormatChoice.entries.firstOrNull { it.name == created.getString(key_clock, null) } ?: ClockFormatChoice.system
            date_state.value = DateFormatChoice.entries.firstOrNull { it.name == created.getString(key_date, null) } ?: DateFormatChoice.system
            simple_state.value = created.getBoolean(key_simple, false)
            counter_state.value = created.getBoolean(key_counter, true)
            keywords_state.value = decode(created.getString(key_keywords, null))
            prefs = created
            return created
        }
    }

    fun set_clock_format(context: Context, value: ClockFormatChoice) {
        clock_state.value = value
        load(context).edit().putString(key_clock, value.name).apply()
    }

    fun set_date_format(context: Context, value: DateFormatChoice) {
        date_state.value = value
        load(context).edit().putString(key_date, value.name).apply()
    }

    fun date_pattern(context: Context): String? {
        load(context)
        return date_state.value.pattern
    }

    fun set_character_counter(context: Context, value: Boolean) {
        counter_state.value = value
        load(context).edit().putBoolean(key_counter, value).apply()
    }

    fun set_simple_characters(context: Context, value: Boolean) {
        simple_state.value = value
        load(context).edit().putBoolean(key_simple, value).apply()
    }

    fun add_keyword(context: Context, raw: String): Boolean {
        val value = keyword_matcher.clean(raw) ?: return false
        load(context)
        val current = keywords_state.value
        if (current.size >= keyword_matcher.max_keywords) return false
        val normalized = keyword_matcher.normalize(value)
        if (current.any { keyword_matcher.normalize(it) == normalized }) return false
        save_keywords(context, current + value)
        return true
    }

    fun remove_keyword(context: Context, value: String) {
        load(context)
        save_keywords(context, keywords_state.value.filterNot { it == value })
    }

    fun is_24_hour(context: Context): Boolean {
        load(context)
        return when (clock_state.value) {
            ClockFormatChoice.system -> DateFormat.is24HourFormat(context)
            ClockFormatChoice.h12 -> false
            ClockFormatChoice.h24 -> true
        }
    }

    fun outgoing_text(context: Context, text: String): String {
        load(context)
        return if (simple_state.value) simple_characters.apply(text) else text
    }

    fun blocks_body(context: Context, body: String?): Boolean {
        if (body.isNullOrBlank()) return false
        load(context)
        return keyword_matcher.matches(keywords_state.value, body)
    }

    private fun save_keywords(context: Context, values: List<String>) {
        keywords_state.value = values
        load(context).edit().putString(key_keywords, values.joinToString(keyword_separator.toString())).apply()
    }

    private fun decode(raw: String?): List<String> =
        raw.orEmpty().split(keyword_separator).mapNotNull { keyword_matcher.clean(it) }.distinct()
}
