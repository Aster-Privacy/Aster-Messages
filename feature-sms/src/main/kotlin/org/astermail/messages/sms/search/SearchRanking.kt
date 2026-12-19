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

import kotlin.math.ln
import kotlin.math.pow

class SearchQuery(raw: String) {
    val text: String = raw.trim()
    val terms: List<String> = SearchText.terms(text)
    val phrase: String = terms.joinToString(" ")
    val digits: String? = PhoneMatch.query_digits(text)
    val is_empty: Boolean
        get() = terms.isEmpty()
}

object PhoneMatch {
    const val exact = 100
    const val national = 95
    const val local = 85
    const val prefix = 70
    const val partial = 50
    private const val min_partial_digits = 3
    private const val national_length = 10
    private const val local_length = 7
    private val phone_chars = "+-(). /\u00a0\u2007\u202f\u2010\u2011\u2012\u2013\u2014\u2212\uff0b\uff0d".toSet()

    private fun ascii_digit(c: Char): Char? {
        if (c in '0'..'9') return c
        if (!c.isDigit()) return null
        val value = Character.digit(c, 10)
        return if (value in 0..9) '0' + value else null
    }

    private fun only_digits(text: String): String {
        val sb = StringBuilder(text.length)
        text.forEach { c -> ascii_digit(c)?.let(sb::append) }
        return sb.toString()
    }

    fun query_digits(query: String): String? {
        val text = query.trim()
        if (text.isEmpty() || text.any { ascii_digit(it) == null && it !in phone_chars && !it.isWhitespace() }) return null
        return only_digits(text).ifEmpty { null }
    }

    fun digits(address: String): String {
        if (address.any { it.isLetter() }) return ""
        return only_digits(address)
    }

    private fun national_part(digits: String): String = when {
        digits.length == 11 && digits.startsWith("1") -> digits.substring(1)
        digits.length > 1 && digits.startsWith("0") -> digits.trimStart('0').ifEmpty { digits }
        else -> digits
    }

    fun score(address: String, query_digits: String): Int {
        val a = digits(address)
        val q = query_digits
        if (a.isEmpty() || q.isEmpty()) return 0
        if (a == q) return exact
        if (q.length >= national_length && a.length >= national_length && a.takeLast(national_length) == q.takeLast(national_length)) return national
        if (q.length >= local_length && a.length >= local_length && minOf(a.length, q.length) < national_length && a.takeLast(local_length) == q.takeLast(local_length)) return local
        if (q.length < min_partial_digits) return 0
        val q_national = national_part(q).takeIf { it.length >= min_partial_digits } ?: q
        if (a.startsWith(q) || national_part(a).startsWith(q) || national_part(a).startsWith(q_national)) return prefix
        if (a.contains(q) || a.contains(q_national)) return partial
        return 0
    }
}

object SearchRanking {
    const val quality_whole = 3
    const val quality_prefix = 2
    const val quality_substring = 1
    const val name_exact = 1000
    const val tier_whole = 900
    const val tier_prefix = 800
    const val tier_substring = 450
    const val tier_fuzzy = 350
    private const val name_step = 10
    private const val first_word_bonus = 40
    private const val phone_weight = 6
    private const val member_factor = 0.9
    private const val tie_recency = 40.0
    private const val tie_affinity = 40.0
    private const val half_life_days = 30.0
    private const val day_ms = 86_400_000.0
    private const val affinity_ceiling = 500.0
    private const val phrase_bonus = 0.25
    private const val weight_quality = 0.55
    private const val weight_recency = 0.30
    private const val weight_affinity = 0.15
    private const val fuzzy_min_length = 3
    private const val occurrence_scan = 8

    fun recency(date: Long, now: Long): Double {
        val age_days = ((now - date).coerceAtLeast(0L)) / day_ms
        return 0.5.pow(age_days / half_life_days)
    }

    fun affinity(message_count: Int): Double =
        (ln(1.0 + message_count.coerceAtLeast(0)) / ln(1.0 + affinity_ceiling)).coerceIn(0.0, 1.0)

    fun match_quality(hay: String, term: String): Int {
        if (term.isEmpty() || hay.length < term.length) return 0
        var best = 0
        var from = 0
        var seen = 0
        while (seen < occurrence_scan) {
            val index = hay.indexOf(term, from)
            if (index < 0) break
            val starts = index == 0 || !SearchText.is_word_char(hay[index - 1])
            val end = index + term.length
            val ends = end == hay.length || !SearchText.is_word_char(hay[end])
            val quality = when {
                starts && ends -> quality_whole
                starts -> quality_prefix
                else -> quality_substring
            }
            if (quality > best) best = quality
            if (best == quality_whole) break
            from = index + 1
            seen++
        }
        return best
    }

    fun within_one_edit(a: String, b: String): Boolean {
        if (a == b) return true
        val la = a.length
        val lb = b.length
        if (kotlin.math.abs(la - lb) > 1) return false
        var i = 0
        while (i < la && i < lb && a[i] == b[i]) i++
        if (i == la || i == lb) return true
        return when {
            la == lb -> a.substring(i + 1) == b.substring(i + 1) ||
                (i + 1 < la && a[i] == b[i + 1] && a[i + 1] == b[i] && a.substring(i + 2) == b.substring(i + 2))
            la > lb -> a.substring(i + 1) == b.substring(i)
            else -> a.substring(i) == b.substring(i + 1)
        }
    }

    private fun words(folded: String): List<String> {
        val out = ArrayList<String>()
        val sb = StringBuilder()
        folded.forEach { c ->
            if (SearchText.is_word_char(c)) sb.append(c) else if (sb.isNotEmpty()) {
                out.add(sb.toString())
                sb.setLength(0)
            }
        }
        if (sb.isNotEmpty()) out.add(sb.toString())
        return out
    }

    private fun fuzzy_hit(words: List<String>, term: String): Boolean {
        if (term.length < fuzzy_min_length) return false
        return words.any { word ->
            within_one_edit(word, term) ||
                (word.length > term.length && (within_one_edit(word.take(term.length), term) || within_one_edit(word.take(term.length + 1), term)))
        }
    }

    fun name_score(name: String, terms: List<String>, fuzzy: Boolean = false): Int {
        if (name.isBlank() || terms.isEmpty()) return 0
        val folded = SearchText.fold(name).trim()
        if (folded == terms.joinToString(" ")) return name_exact
        val name_words = words(folded)
        var total = 0
        var worst = quality_whole
        var used_fuzzy = false
        var first_word_hit = false
        for (term in terms) {
            val quality = match_quality(folded, term)
            if (quality == 0) {
                if (fuzzy && fuzzy_hit(name_words, term)) used_fuzzy = true else return 0
            }
            if (quality >= quality_prefix && name_words.firstOrNull()?.startsWith(term) == true) first_word_hit = true
            if (quality < worst) worst = quality
            total += quality
        }
        val tier = when {
            used_fuzzy -> tier_fuzzy
            worst == quality_whole -> tier_whole
            worst == quality_prefix -> tier_prefix
            else -> tier_substring
        }
        return tier + total * name_step / terms.size + if (first_word_hit) first_word_bonus else 0
    }

    fun phone_score(address: String, query_digits: String?): Int {
        if (query_digits.isNullOrEmpty()) return 0
        return PhoneMatch.score(address, query_digits) * phone_weight
    }

    fun conversation_score(
        title: String,
        member_names: List<String>,
        addresses: List<String>,
        query: SearchQuery,
        date: Long,
        message_count: Int,
        now: Long,
        fuzzy: Boolean = false,
    ): Double {
        if (query.is_empty) return 0.0
        var best = name_score(title, query.terms, fuzzy).toDouble()
        member_names.forEach { member ->
            val score = name_score(member, query.terms, fuzzy) * member_factor
            if (score > best) best = score
        }
        addresses.forEach { address ->
            val score = phone_score(address, query.digits).toDouble()
            if (score > best) best = score
        }
        if (best <= 0.0) return 0.0
        return best + recency(date, now) * tie_recency + affinity(message_count) * tie_affinity
    }

    fun message_score(folded_body: String, query: SearchQuery, date: Long, message_count: Int, now: Long): Double {
        if (query.is_empty || folded_body.isEmpty()) return 0.0
        var total = 0
        for (term in query.terms) {
            val quality = match_quality(folded_body, term)
            if (quality == 0) return 0.0
            total += quality
        }
        var quality = total.toDouble() / (query.terms.size * quality_whole)
        if (query.terms.size > 1 && folded_body.contains(query.phrase)) quality = (quality + phrase_bonus).coerceAtMost(1.0)
        return 100.0 * (weight_quality * quality + weight_recency * recency(date, now) + weight_affinity * affinity(message_count))
    }

    fun contains_all(folded_body: String, terms: List<String>): Boolean = terms.all { folded_body.contains(it) }
}
