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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchRankingTest {
    private val now = 1_800_000_000_000L
    private val day = 86_400_000L

    private fun terms(text: String) = SearchQuery(text).terms

    @Test
    fun exact_name_beats_word_prefix_beats_substring() {
        val exact = SearchRanking.name_score("Anna", terms("anna"))
        val whole = SearchRanking.name_score("Anna Smith", terms("anna"))
        val prefix = SearchRanking.name_score("Annabelle", terms("anna"))
        val substring = SearchRanking.name_score("Joanna", terms("anna"))
        assertTrue(exact > whole)
        assertTrue(whole > prefix)
        assertTrue(prefix > substring)
        assertTrue(substring > 0)
    }

    @Test
    fun first_word_prefix_beats_later_word_prefix() {
        val first = SearchRanking.name_score("Sam Lee", terms("sa"))
        val later = SearchRanking.name_score("Lee Sampson", terms("sa"))
        assertTrue(first > later)
    }

    @Test
    fun multi_word_query_matches_in_any_order() {
        assertTrue(SearchRanking.name_score("Maria Lopez", terms("lopez maria")) > 0)
        assertTrue(SearchRanking.name_score("Maria Lopez", terms("lo ma")) > 0)
        assertEquals(0, SearchRanking.name_score("Maria Lopez", terms("maria smith")))
    }

    @Test
    fun matching_ignores_case_and_diacritics() {
        assertTrue(SearchRanking.name_score("José Müller", terms("jose muller")) >= SearchRanking.tier_whole)
        assertTrue(SearchRanking.name_score("JOSE", terms("josé")) > 0)
        assertTrue(SearchRanking.name_score("Łukasz", terms("lukasz")) > 0)
        assertTrue(SearchRanking.name_score("Straße", terms("strasse")) > 0)
    }

    @Test
    fun fuzzy_only_applies_when_enabled() {
        assertEquals(0, SearchRanking.name_score("Michael", terms("micheal")))
        val fuzzy = SearchRanking.name_score("Michael", terms("micheal"), fuzzy = true)
        assertTrue(fuzzy in 1 until SearchRanking.tier_prefix)
        assertEquals(0, SearchRanking.name_score("Michael", terms("mxchxel"), fuzzy = true))
    }

    @Test
    fun within_one_edit_handles_insert_delete_replace_and_swap() {
        assertTrue(SearchRanking.within_one_edit("kate", "kate"))
        assertTrue(SearchRanking.within_one_edit("kate", "kathe"))
        assertTrue(SearchRanking.within_one_edit("kate", "kat"))
        assertTrue(SearchRanking.within_one_edit("kate", "kare"))
        assertTrue(SearchRanking.within_one_edit("kate", "ktae"))
        assertFalse(SearchRanking.within_one_edit("kate", "karen"))
    }

    @Test
    fun name_match_ranks_above_phone_and_phone_above_name_substring() {
        val by_phone = SearchRanking.conversation_score("Dentist", emptyList(), listOf("+1 (415) 555-1234"), SearchQuery("5551234"), now, 0, now)
        val name_whole = SearchRanking.conversation_score("Bob", emptyList(), emptyList(), SearchQuery("bob"), now - 400 * day, 0, now)
        val name_substring = SearchRanking.conversation_score("Kabob House", emptyList(), emptyList(), SearchQuery("bob"), now, 500, now)
        assertTrue(by_phone > 0.0)
        assertTrue(name_whole > by_phone)
        assertTrue(by_phone > name_substring)
    }

    @Test
    fun recency_and_affinity_break_ties_between_equal_names() {
        val recent = SearchRanking.conversation_score("Alex", emptyList(), emptyList(), SearchQuery("alex"), now - day, 10, now)
        val old = SearchRanking.conversation_score("Alex", emptyList(), emptyList(), SearchQuery("alex"), now - 300 * day, 10, now)
        val frequent = SearchRanking.conversation_score("Alex", emptyList(), emptyList(), SearchQuery("alex"), now - day, 400, now)
        assertTrue(recent > old)
        assertTrue(frequent > recent)
    }

    @Test
    fun group_member_names_match() {
        val score = SearchRanking.conversation_score("Trip", listOf("Priya Shah", "Tom"), emptyList(), SearchQuery("priya"), now, 0, now)
        assertTrue(score > 0.0)
    }

    @Test
    fun message_whole_word_beats_prefix_beats_substring() {
        val query = SearchQuery("park")
        val whole = SearchRanking.message_score("meet at the park", query, now, 10, now)
        val prefix = SearchRanking.message_score("parking is full", query, now, 10, now)
        val substring = SearchRanking.message_score("sparkle", query, now, 10, now)
        assertTrue(whole > prefix)
        assertTrue(prefix > substring)
        assertTrue(substring > 0.0)
    }

    @Test
    fun message_requires_every_term() {
        assertEquals(0.0, SearchRanking.message_score("dinner tonight", SearchQuery("dinner tomorrow"), now, 1, now), 0.0)
        assertTrue(SearchRanking.message_score("tonight dinner", SearchQuery("dinner tonight"), now, 1, now) > 0.0)
    }

    @Test
    fun newer_message_beats_older_with_same_match() {
        val query = SearchQuery("invoice")
        val newer = SearchRanking.message_score("your invoice", query, now - day, 5, now)
        val older = SearchRanking.message_score("your invoice", query, now - 200 * day, 5, now)
        assertTrue(newer > older)
    }

    @Test
    fun frequent_contact_beats_rare_contact() {
        val query = SearchQuery("lunch")
        val frequent = SearchRanking.message_score("lunch?", query, now, 300, now)
        val rare = SearchRanking.message_score("lunch?", query, now, 1, now)
        assertTrue(frequent > rare)
    }

    @Test
    fun exact_phrase_gets_bonus() {
        val query = SearchQuery("see yo")
        val phrase = SearchRanking.message_score("see you soon", query, now, 1, now)
        val scattered = SearchRanking.message_score("you will see", query, now, 1, now)
        assertTrue(phrase > scattered)
    }

    @Test
    fun recency_halves_every_thirty_days() {
        assertEquals(1.0, SearchRanking.recency(now, now), 1e-9)
        assertEquals(0.5, SearchRanking.recency(now - 30 * day, now), 1e-9)
    }
}
