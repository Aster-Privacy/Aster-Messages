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

package org.astermail.messages.sms.reactions

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TextReactionsTest {
    private val open = "“"
    private val close = "”"
    private val grin = "😀"
    private val fire = "🔥"
    private val thumbs_up_medium = "👍🏽"
    private val family = "👨\u200D👩\u200D👧"
    private val keycap_one = "1\uFE0F\u20E3"
    private val flag_us = "🇺🇸"
    private val bare_heart = "❤"

    private data class Item(
        val key: String,
        val body: String,
        val outgoing: Boolean = false,
        val kind: TargetKind = TargetKind.text,
        val date: Long = 0L,
        val attachments: Int = 0,
        val sender: String = "a",
    )

    private fun fold(items: List<Item>): ReactionFold = fold_text_reactions(
        items_oldest_first = items,
        body = { it.body },
        is_outgoing = { it.outgoing },
        key = { it.key },
        kind = { it.kind },
        date = { it.date },
        has_attachments = { it.attachments > 0 },
        sender = { it.sender },
    )

    private fun curly(text: String) = "$open$text$close"

    @Test
    fun classic_tapbacks_map_to_emoji() {
        assertEquals(TextReaction(reaction_heart, "hi", false), parse_text_reaction("Loved ${curly("hi")}"))
        assertEquals(TextReaction(reaction_thumbs_up, "hi", false), parse_text_reaction("Liked ${curly("hi")}"))
        assertEquals(TextReaction(reaction_thumbs_down, "hi", false), parse_text_reaction("Disliked ${curly("hi")}"))
        assertEquals(TextReaction(reaction_laugh, "hi", false), parse_text_reaction("Laughed at ${curly("hi")}"))
        assertEquals(TextReaction(reaction_emphasis, "hi", false), parse_text_reaction("Emphasized ${curly("hi")}"))
        assertEquals(TextReaction(reaction_question, "hi", false), parse_text_reaction("Questioned ${curly("hi")}"))
    }

    @Test
    fun british_spelling_of_emphasis_is_parsed() {
        assertEquals(TextReaction(reaction_emphasis, "hi", false), parse_text_reaction("Emphasised ${curly("hi")}"))
    }

    @Test
    fun classic_removals_are_parsed() {
        assertEquals(TextReaction(reaction_heart, "hi", true), parse_text_reaction("Removed a heart from ${curly("hi")}"))
        assertEquals(TextReaction(reaction_thumbs_up, "hi", true), parse_text_reaction("Removed a like from ${curly("hi")}"))
        assertEquals(TextReaction(reaction_thumbs_down, "hi", true), parse_text_reaction("Removed a dislike from ${curly("hi")}"))
        assertEquals(TextReaction(reaction_laugh, "hi", true), parse_text_reaction("Removed a laugh from ${curly("hi")}"))
        assertEquals(TextReaction(reaction_emphasis, "hi", true), parse_text_reaction("Removed an exclamation from ${curly("hi")}"))
        assertEquals(TextReaction(reaction_emphasis, "hi", true), parse_text_reaction("Removed an exclamation mark from ${curly("hi")}"))
        assertEquals(TextReaction(reaction_question, "hi", true), parse_text_reaction("Removed a question mark from ${curly("hi")}"))
    }

    @Test
    fun emoji_tapbacks_are_parsed() {
        assertEquals(TextReaction(grin, "hi", false), parse_text_reaction("Reacted $grin to ${curly("hi")}"))
        assertEquals(TextReaction(fire, "see you", false), parse_text_reaction("Reacted $fire to \"see you\""))
        assertEquals(TextReaction(thumbs_up_medium, "ok", false), parse_text_reaction("Reacted $thumbs_up_medium to ${curly("ok")}"))
        assertEquals(TextReaction(family, "ok", false), parse_text_reaction("Reacted $family to ${curly("ok")}"))
        assertEquals(TextReaction(keycap_one, "ok", false), parse_text_reaction("Reacted $keycap_one to ${curly("ok")}"))
        assertEquals(TextReaction(flag_us, "ok", false), parse_text_reaction("Reacted $flag_us to ${curly("ok")}"))
        assertEquals(TextReaction(reaction_emphasis, "ok", false), parse_text_reaction("Reacted $reaction_emphasis to ${curly("ok")}"))
    }

    @Test
    fun emoji_removals_are_parsed() {
        assertEquals(TextReaction(grin, "hi", true), parse_text_reaction("Removed $grin from ${curly("hi")}"))
        assertEquals(TextReaction(grin, "hi", true), parse_text_reaction("Removed a $grin from ${curly("hi")}"))
        assertEquals(TextReaction(grin, "hi", true), parse_text_reaction("Removed a $grin reaction from ${curly("hi")}"))
    }

    @Test
    fun reacted_with_and_leading_emoji_forms_are_parsed() {
        assertEquals(TextReaction(grin, "hi", false), parse_text_reaction("Reacted with $grin to ${curly("hi")}"))
        assertEquals(TextReaction(reaction_laugh, "hi", false), parse_text_reaction("$reaction_laugh to ${curly("hi")}"))
        assertEquals(TextReaction(reaction_thumbs_up, "hi", false), parse_text_reaction("$reaction_thumbs_up to \"hi\""))
    }

    @Test
    fun straight_quotes_are_parsed_for_classic_forms() {
        assertEquals(TextReaction(reaction_heart, "dinner at 7", false), parse_text_reaction("Loved \"dinner at 7\""))
        assertEquals(TextReaction(reaction_thumbs_up, "ok", false), parse_text_reaction("Liked \"ok\""))
        assertEquals(TextReaction(reaction_laugh, "lol", false), parse_text_reaction("Laughed at \"lol\""))
    }

    @Test
    fun localized_quote_marks_are_parsed() {
        assertEquals("hi", parse_text_reaction("Loved „hi“")?.quoted)
        assertEquals("hi", parse_text_reaction("Loved «hi»")?.quoted)
        assertEquals("hi", parse_text_reaction("Loved « hi »")?.quoted)
        assertEquals("hi", parse_text_reaction("Loved ‘hi’")?.quoted)
    }

    @Test
    fun trailing_whitespace_and_newlines_are_ignored() {
        assertEquals(TextReaction(reaction_heart, "hi", false), parse_text_reaction("  Loved ${curly("hi")} \n\r\n"))
        assertEquals(TextReaction(reaction_heart, "hi", false), parse_text_reaction("Loved ${curly("hi")}\uFEFF"))
    }

    @Test
    fun case_of_the_verb_is_ignored() {
        assertEquals(TextReaction(reaction_heart, "hi", false), parse_text_reaction("loved ${curly("hi")}"))
    }

    @Test
    fun multiline_quote_is_kept() {
        assertEquals("line one\nline two", parse_text_reaction("Liked ${curly("line one\nline two")}")?.quoted)
    }

    @Test
    fun quote_containing_quotes_is_kept_whole() {
        assertEquals("he said \"go\" twice", parse_text_reaction("Loved ${curly("he said \"go\" twice")}")?.quoted)
    }

    @Test
    fun truncated_quotes_are_flagged() {
        val unicode = parse_text_reaction("Loved ${curly("This is a very long message that goes on…")}")
        assertEquals("This is a very long message that goes on…", unicode?.quoted)
        assertTrue(unicode!!.truncated)
        assertTrue(parse_text_reaction("Liked ${curly("This is a very long message...")}")!!.truncated)
        assertFalse(parse_text_reaction("Liked ${curly("short")}")!!.truncated)
    }

    @Test
    fun attachment_targets_are_parsed() {
        assertEquals(TextReaction(reaction_heart, "", false, TargetKind.image), parse_text_reaction("Loved an image"))
        assertEquals(TextReaction(reaction_thumbs_up, "", false, TargetKind.image), parse_text_reaction("Liked an image"))
        assertEquals(TextReaction(reaction_laugh, "", false, TargetKind.image), parse_text_reaction("Laughed at an image"))
        assertEquals(TextReaction(reaction_emphasis, "", false, TargetKind.video), parse_text_reaction("Emphasized a video"))
        assertEquals(TextReaction(reaction_question, "", false, TargetKind.video), parse_text_reaction("Questioned a movie"))
        assertEquals(TextReaction(reaction_thumbs_down, "", false, TargetKind.attachment), parse_text_reaction("Disliked an attachment"))
        assertEquals(TextReaction(reaction_heart, "", false, TargetKind.audio), parse_text_reaction("Loved an audio message"))
        assertEquals(TextReaction(reaction_heart, "", false, TargetKind.image), parse_text_reaction("Loved a sticker"))
        assertEquals(TextReaction(grin, "", false, TargetKind.image), parse_text_reaction("Reacted $grin to an image"))
        assertEquals(TextReaction(grin, "", false, TargetKind.video), parse_text_reaction("Reacted $grin to a video"))
        assertEquals(TextReaction(reaction_heart, "", true, TargetKind.image), parse_text_reaction("Removed a heart from an image"))
        assertEquals(TextReaction(grin, "", true, TargetKind.attachment), parse_text_reaction("Removed $grin from an attachment"))
        assertFalse(parse_text_reaction("Loved an image")!!.truncated)
    }

    @Test
    fun ordinary_messages_are_not_reactions() {
        assertNull(parse_text_reaction("I loved \"Dune\""))
        assertNull(parse_text_reaction("Liked it"))
        assertNull(parse_text_reaction("Loved \"Dune\" so much"))
        assertNull(parse_text_reaction("Loved it, thanks \"friend\" haha"))
        assertNull(parse_text_reaction("Welcome to \"Dune\""))
        assertNull(parse_text_reaction("Reacted to ${curly("hi")}"))
        assertNull(parse_text_reaction("Reacted with a sticker to ${curly("hi")}"))
        assertNull(parse_text_reaction("Loved an imagination"))
        assertNull(parse_text_reaction("Loved images"))
        assertNull(parse_text_reaction("Loved ${open}$close"))
        assertNull(parse_text_reaction("Loved"))
        assertNull(parse_text_reaction(""))
        assertNull(parse_text_reaction("Removed the heart from ${curly("hi")}"))
        assertNull(parse_text_reaction("Go to ${curly("settings")}"))
        assertFalse(is_text_reaction("See you at 7"))
    }

    @Test
    fun format_builds_emoji_fallback() {
        assertEquals("Reacted $grin to ${curly("see you soon")}", format_text_reaction(grin, "see you soon"))
        assertEquals("Reacted $grin to ${curly("a b")}", format_text_reaction(grin, "  a\n\n b  "))
    }

    @Test
    fun format_truncates_long_quotes() {
        val long = "a".repeat(120)
        val formatted = format_text_reaction(grin, long)
        assertEquals("Reacted $grin to $open${"a".repeat(80)}…$close", formatted)
        val parsed = parse_text_reaction(formatted)!!
        assertTrue(parsed.truncated)
    }

    @Test
    fun format_does_not_split_surrogate_pairs() {
        val long = fire.repeat(100)
        val formatted = format_text_reaction(grin, long)
        assertEquals("Reacted $grin to $open${fire.repeat(80)}…$close", formatted)
    }

    @Test
    fun format_handles_attachments_and_blank_bodies() {
        assertEquals("Reacted $grin to an image", format_text_reaction(grin, "", TargetKind.image))
        assertEquals("Reacted $grin to an attachment", format_text_reaction(grin, "   "))
        assertEquals(TextReaction(grin, "", false, TargetKind.image), parse_text_reaction(format_text_reaction(grin, "", TargetKind.image)))
    }

    @Test
    fun format_round_trips_through_parser() {
        assertEquals(TextReaction(reaction_heart, "dinner?", false), parse_text_reaction(format_text_reaction(reaction_heart, "dinner?")))
    }

    @Test
    fun fold_hides_matched_reaction_and_adds_badge() {
        val items = listOf(
            Item("1", "See you tonight", outgoing = true, date = 1_000),
            Item("2", "Loved ${curly("See you tonight")}", outgoing = false, date = 2_000),
        )
        val result = fold(items)
        assertEquals(setOf("2"), result.hidden_keys)
        assertEquals(mapOf("1" to listOf(ReactionBadge(reaction_heart, false, 1))), result.badges)
    }

    @Test
    fun fold_marks_outgoing_reactions_as_from_me() {
        val items = listOf(
            Item("1", "Pizza?", date = 1_000),
            Item("2", format_text_reaction(reaction_thumbs_up, "Pizza?"), outgoing = true, date = 2_000),
        )
        assertEquals(listOf(ReactionBadge(reaction_thumbs_up, true, 1)), fold(items).badges["1"])
    }

    @Test
    fun fold_leaves_unmatched_reactions_visible() {
        val items = listOf(
            Item("1", "Something else", date = 1_000),
            Item("2", "Loved ${curly("Never sent")}", date = 2_000),
        )
        val result = fold(items)
        assertTrue(result.hidden_keys.isEmpty())
        assertTrue(result.badges.isEmpty())
    }

    @Test
    fun fold_does_not_match_later_messages() {
        val items = listOf(
            Item("1", "Loved ${curly("hello")}", date = 1_000),
            Item("2", "hello", date = 2_000),
        )
        assertTrue(fold(items).hidden_keys.isEmpty())
    }

    @Test
    fun fold_matches_truncated_quotes_by_prefix() {
        val long = "I was thinking we could leave around nine and grab breakfast on the way there"
        val items = listOf(
            Item("1", long, outgoing = true, date = 1_000),
            Item("2", "Liked ${curly("I was thinking we could leave around nine…")}", date = 2_000),
            Item("3", "Loved ${curly("I was thinking we could...")}", date = 3_000),
        )
        val result = fold(items)
        assertEquals(setOf("2", "3"), result.hidden_keys)
        assertEquals(
            listOf(ReactionBadge(reaction_thumbs_up, false, 1), ReactionBadge(reaction_heart, false, 1)),
            result.badges["1"],
        )
    }

    @Test
    fun fold_normalizes_whitespace_and_quote_characters() {
        val items = listOf(
            Item("1", "It’s “fine”\n\nreally", date = 1_000),
            Item("2", "Liked \"It's \"fine\" really\"", date = 2_000),
        )
        assertEquals(setOf("2"), fold(items).hidden_keys)
    }

    @Test
    fun fold_matches_regardless_of_case() {
        val items = listOf(
            Item("1", "OK Sounds Good", date = 1_000),
            Item("2", "Liked ${curly("ok sounds good")}", date = 2_000),
        )
        assertEquals(setOf("2"), fold(items).hidden_keys)
    }

    @Test
    fun fold_prefers_nearest_earlier_duplicate() {
        val items = listOf(
            Item("1", "ok", date = 1_000),
            Item("2", "ok", date = 2_000),
            Item("3", "Liked ${curly("ok")}", date = 3_000),
        )
        val result = fold(items)
        assertEquals(setOf("2"), result.badges.keys)
    }

    @Test
    fun fold_removal_clears_badge_and_hides_both() {
        val items = listOf(
            Item("1", "hi", outgoing = true, date = 1_000),
            Item("2", "Loved ${curly("hi")}", date = 2_000),
            Item("3", "Removed a heart from ${curly("hi")}", date = 3_000),
        )
        val result = fold(items)
        assertEquals(setOf("2", "3"), result.hidden_keys)
        assertTrue(result.badges.isEmpty())
    }

    @Test
    fun fold_removal_only_affects_same_side() {
        val items = listOf(
            Item("1", "hi", date = 1_000),
            Item("2", "Loved ${curly("hi")}", outgoing = true, date = 2_000),
            Item("3", "Loved ${curly("hi")}", outgoing = false, date = 3_000),
            Item("4", "Removed a heart from ${curly("hi")}", outgoing = false, date = 4_000),
        )
        val result = fold(items)
        assertEquals(setOf("2", "3", "4"), result.hidden_keys)
        assertEquals(listOf(ReactionBadge(reaction_heart, true, 1)), result.badges["1"])
    }

    @Test
    fun fold_removal_without_badge_stays_visible() {
        val items = listOf(
            Item("1", "hi", date = 1_000),
            Item("2", "Removed a like from ${curly("hi")}", date = 2_000),
        )
        val result = fold(items)
        assertTrue(result.hidden_keys.isEmpty())
        assertTrue(result.badges.isEmpty())
    }

    @Test
    fun fold_removal_keeps_the_badge_of_another_sender() {
        val items = listOf(
            Item("1", "hi", outgoing = true, date = 1_000),
            Item("2", "Loved ${curly("hi")}", sender = "a", date = 2_000),
            Item("3", "Removed a heart from ${curly("hi")}", sender = "b", date = 3_000),
        )
        val result = fold(items)
        assertEquals(setOf("2"), result.hidden_keys)
        assertEquals(listOf(ReactionBadge(reaction_heart, false, 1)), result.badges["1"])
    }

    @Test
    fun fold_counts_a_repeated_reaction_once_per_sender() {
        val items = listOf(
            Item("1", "hi", outgoing = true, date = 1_000),
            Item("2", "Loved ${curly("hi")}", sender = "b", date = 2_000),
            Item("3", "Loved ${curly("hi")}", sender = "b", date = 3_000),
            Item("4", "Loved ${curly("hi")}", sender = "a", date = 4_000),
        )
        val result = fold(items)
        assertEquals(setOf("2", "3", "4"), result.hidden_keys)
        assertEquals(listOf(ReactionBadge(reaction_heart, false, 2)), result.badges["1"])
    }

    @Test
    fun fold_removal_targets_duplicate_that_carries_the_badge() {
        val items = listOf(
            Item("1", "ok", date = 1_000),
            Item("2", "Liked ${curly("ok")}", date = 2_000),
            Item("3", "ok", date = 3_000),
            Item("4", "Removed a like from ${curly("ok")}", date = 4_000),
        )
        val result = fold(items)
        assertEquals(setOf("2", "4"), result.hidden_keys)
        assertTrue(result.badges.isEmpty())
    }

    @Test
    fun fold_emoji_removal_matches_classic_heart_without_variation_selector() {
        val items = listOf(
            Item("1", "hi", date = 1_000),
            Item("2", "Reacted $bare_heart to ${curly("hi")}", date = 2_000),
            Item("3", "Removed a heart from ${curly("hi")}", date = 3_000),
        )
        assertTrue(fold(items).badges.isEmpty())
    }

    @Test
    fun fold_aggregates_counts_in_first_appearance_order() {
        val items = listOf(
            Item("1", "party at mine", date = 1_000),
            Item("2", "Reacted $fire to ${curly("party at mine")}", date = 2_000),
            Item("3", "Loved ${curly("party at mine")}", date = 3_000),
            Item("4", "Reacted $fire to ${curly("party at mine")}", outgoing = true, date = 4_000),
            Item("5", "Reacted $fire to ${curly("party at mine")}", sender = "b", date = 5_000),
        )
        val result = fold(items)
        assertEquals(setOf("2", "3", "4", "5"), result.hidden_keys)
        assertEquals(
            listOf(ReactionBadge(fire, true, 3), ReactionBadge(reaction_heart, false, 1)),
            result.badges["1"],
        )
    }

    @Test
    fun fold_matches_attachment_targets_by_kind() {
        val items = listOf(
            Item("1", "", kind = TargetKind.image, date = 1_000),
            Item("2", "", kind = TargetKind.video, date = 2_000),
            Item("3", "look", date = 3_000),
            Item("4", "Loved an image", date = 4_000),
            Item("5", "Laughed at a movie", date = 5_000),
            Item("6", "Liked an attachment", date = 6_000),
        )
        val result = fold(items)
        assertEquals(setOf("4", "5", "6"), result.hidden_keys)
        assertEquals(listOf(ReactionBadge(reaction_heart, false, 1)), result.badges["1"])
        assertEquals(
            listOf(ReactionBadge(reaction_laugh, false, 1), ReactionBadge(reaction_thumbs_up, false, 1)),
            result.badges["2"],
        )
    }

    @Test
    fun fold_leaves_attachment_reaction_visible_without_attachment() {
        val items = listOf(
            Item("1", "hello", date = 1_000),
            Item("2", "Loved an image", date = 2_000),
        )
        assertTrue(fold(items).hidden_keys.isEmpty())
    }

    @Test
    fun fold_ignores_targets_older_than_a_week() {
        val day = 24L * 60L * 60L * 1000L
        val items = listOf(
            Item("1", "hi", date = 0L),
            Item("2", "Loved ${curly("hi")}", date = 8 * day),
        )
        assertTrue(fold(items).hidden_keys.isEmpty())
    }

    @Test
    fun fold_ignores_targets_beyond_item_lookback() {
        val items = ArrayList<Item>()
        items += Item("target", "needle", date = 0L)
        repeat(250) { items += Item("filler$it", "filler $it", date = 1L) }
        items += Item("reaction", "Loved ${curly("needle")}", date = 2L)
        assertTrue(fold(items).hidden_keys.isEmpty())
    }

    @Test
    fun fold_does_not_target_hidden_reactions() {
        val items = listOf(
            Item("1", "hi", date = 1_000),
            Item("2", "Loved ${curly("hi")}", date = 2_000),
            Item("3", "Liked ${curly("Loved “hi”")}", date = 3_000),
        )
        val result = fold(items)
        assertEquals(setOf("2"), result.hidden_keys)
    }

    @Test
    fun fold_is_deterministic() {
        val items = listOf(
            Item("1", "a", date = 1_000),
            Item("2", "b", date = 2_000),
            Item("3", "Liked ${curly("a")}", date = 3_000),
            Item("4", "Reacted $grin to ${curly("b")}", outgoing = true, date = 4_000),
            Item("5", "Loved ${curly("a")}", date = 5_000),
        )
        val first = fold(items)
        val second = fold(items)
        assertEquals(first, second)
        assertEquals(listOf("3", "4", "5"), first.hidden_keys.toList())
        assertEquals(listOf("1", "2"), first.badges.keys.toList())
    }

    @Test
    fun fold_handles_empty_input() {
        val result = fold(emptyList())
        assertTrue(result.hidden_keys.isEmpty())
        assertTrue(result.badges.isEmpty())
    }

    @Test
    fun message_with_attachments_is_never_folded_into_a_reaction() {
        val items = listOf(
            Item("a", "see you there"),
            Item("b", "Liked ${curly("see you there")}", attachments = 1),
        )
        val result = fold(items)
        assertTrue(result.hidden_keys.isEmpty())
        assertTrue(result.badges.isEmpty())
    }
}
