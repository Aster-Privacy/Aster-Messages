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

package org.astermail.messages.sms.contacts

import org.astermail.messages.sms.search.SearchText
import org.astermail.messages.sms.util.addresses_match
import org.astermail.messages.sms.util.normalize_address

class contact_query private constructor(
    val terms: List<String>,
    val digits: String,
    val numeric: Boolean,
) {
    val is_empty: Boolean get() = terms.isEmpty() && digits.isEmpty()

    companion object {
        private const val min_digits = 2

        fun parse(raw: String): contact_query {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return contact_query(emptyList(), "", false)
            val numeric = trimmed.none { it.isLetter() } && trimmed.any { it.isDigit() }
            val digits = if (numeric) trimmed.filter { it.isDigit() } else ""
            val terms = if (numeric) emptyList() else SearchText.terms(trimmed.replace(separators, " "))
            return contact_query(terms, if (digits.length >= min_digits) digits else "", numeric)
        }

        private val separators = Regex("[,;]")
    }
}

object contact_match {
    const val no_match = 0
    private const val score_full_prefix = 400
    private const val score_word_prefix = 300
    private const val score_contains = 200
    private const val score_number = 100
    private const val min_contains_length = 3
    private const val min_full_number_digits = 10
    private val word_breaks = charArrayOf(' ', '-', '.', '_', '\'', '(', ')', ',', '/')

    fun score(name: String, numbers: List<String>, query: contact_query): Int {
        if (query.is_empty) return no_match
        if (query.numeric) return if (query.digits.isNotEmpty() && numbers.any { number_matches(it, query.digits) }) score_number else no_match
        val folded = SearchText.fold(name).trim()
        if (folded.isEmpty()) return no_match
        val words = folded.split(*word_breaks).filter { it.isNotEmpty() }
        val joined = query.terms.joinToString(" ")
        if (folded.startsWith(joined)) return score_full_prefix + joined.length
        var all_prefix = true
        for (term in query.terms) {
            val prefix = words.any { it.startsWith(term) }
            if (prefix) continue
            all_prefix = false
            if (term.length >= 2 && term.all { it.isDigit() } && numbers.any { number_matches(it, term) }) continue
            if (term.length < min_contains_length || !folded.contains(term)) return no_match
        }
        return if (all_prefix) score_word_prefix else score_contains
    }

    fun matches(name: String, numbers: List<String>, query: contact_query): Boolean =
        score(name, numbers, query) > no_match

    fun number_matches(address: String, digits: String): Boolean {
        if (digits.isEmpty()) return false
        val own = address.filter { it.isDigit() }
        if (own.isEmpty()) return false
        if (own.contains(digits)) return true
        val trimmed = digits.trimStart('0')
        if (trimmed.length >= 2 && trimmed != digits && own.contains(trimmed)) return true
        return digits.length >= min_full_number_digits && addresses_match(address, digits)
    }
}

fun is_phone_lookup_candidate(address: String): Boolean {
    val normalized = normalize_address(address)
    return normalized.isNotEmpty() && normalized.none { it.isLetter() } && normalized.any { it.isDigit() }
}

fun email_lookup_row_matches(address: String, row_address: String?): Boolean {
    val wanted = address.substringAfterLast('<').substringBefore('>').trim()
    return wanted.isNotEmpty() && row_address != null && row_address.trim().equals(wanted, ignoreCase = true)
}

fun phone_lookup_row_matches(address: String, number: String?, normalized_number: String?): Boolean =
    (!number.isNullOrBlank() && addresses_match(address, number)) ||
        (!normalized_number.isNullOrBlank() && addresses_match(address, normalized_number))
