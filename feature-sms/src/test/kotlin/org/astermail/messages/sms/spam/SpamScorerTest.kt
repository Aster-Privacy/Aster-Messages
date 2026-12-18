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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpamScorerTest {
    private fun verdict(
        body: String,
        address: String = "+15557654321",
        known: Boolean = false,
        outgoing: Boolean = false,
        not_spam: Boolean = false,
        marked: Boolean = false,
    ) = SpamScorer.score(spam_input(address, body, known, outgoing, not_spam, marked))

    @Test
    fun delivery_scam_with_shortener_is_spam() {
        val result = verdict("USPS: Your package could not be delivered. Update your address at https://bit.ly/3xYz")
        assertTrue(result.is_spam)
        assertTrue(spam_reason.shortened_link in result.reasons)
        assertTrue(spam_reason.scam_phrase in result.reasons)
    }

    @Test
    fun toll_scam_on_risky_domain_is_spam() {
        val result = verdict("Final notice: unpaid toll balance of \$6.99. Pay now at ezdrive-pay.top/x")
        assertTrue(result.is_spam)
        assertTrue(spam_reason.risky_link in result.reasons)
    }

    @Test
    fun casual_text_from_unknown_number_is_not_spam() {
        val result = verdict("Hey, are we still on for dinner tonight?")
        assertFalse(result.is_spam)
        assertEquals(1, result.score)
    }

    @Test
    fun known_contact_is_never_spam() {
        val result = verdict("You have won a gift card, click here https://bit.ly/x", known = true)
        assertEquals(spam_verdict.clean, result)
    }

    @Test
    fun thread_with_outgoing_messages_is_never_spam() {
        assertFalse(verdict("Claim your prize https://bit.ly/x gift card", outgoing = true).is_spam)
    }

    @Test
    fun not_spam_mark_wins_over_content() {
        assertFalse(verdict("You have won a gift card https://bit.ly/x", not_spam = true).is_spam)
    }

    @Test
    fun spam_mark_always_classifies_as_spam() {
        val result = verdict("Hi", known = true, marked = true)
        assertTrue(result.is_spam)
        assertEquals(listOf(spam_reason.marked_spam), result.reasons)
    }

    @Test
    fun verification_code_is_not_spam() {
        assertFalse(verdict("Your verification code is 482913. Don't share it with anyone.", address = "+15550001111").is_spam)
    }

    @Test
    fun short_code_alert_without_link_scores_low() {
        val result = verdict("Chase: your balance is \$512.40 as of today", address = "24273")
        assertEquals(0, result.score)
    }

    @Test
    fun short_code_with_shortener_keeps_its_score() {
        val result = verdict("Your account has been suspended. Verify your account at https://bit.ly/abc", address = "24273")
        assertTrue(result.is_spam)
    }

    @Test
    fun email_sender_with_prize_wording_is_spam() {
        assertTrue(verdict("Congratulations you have won a gift card", address = "promo@winner.example").is_spam)
    }

    @Test
    fun business_sender_id_with_plain_link_is_not_spam() {
        val result = verdict("Your order shipped. Track it at https://example.com/track/123", address = "SHOPCO")
        assertFalse(result.is_spam)
        assertTrue(spam_reason.sender_id_with_link in result.reasons)
    }

    @Test
    fun phrase_weight_is_capped() {
        val result = verdict("final notice final reminder unpaid toll toll balance act now limited time")
        assertEquals(1 + 4, result.score)
    }

    @Test
    fun phrase_matching_respects_word_boundaries() {
        assertEquals(1, verdict("First thing tomorrow I'll call the shop").score)
    }

    @Test
    fun invisible_format_characters_do_not_split_phrases() {
        assertTrue(spam_reason.scam_phrase in verdict("You've w\u200Bon").reasons)
        assertTrue(spam_reason.scam_phrase in verdict("You've \u202Ewon\u202C").reasons)
    }

    @Test
    fun curly_apostrophes_are_folded() {
        assertTrue(spam_reason.scam_phrase in verdict("You\u2019ve won").reasons)
    }

    @Test
    fun link_hosts_skip_emails_numbers_and_abbreviations() {
        assertEquals(listOf("example.com"), SpamScorer.link_hosts("Visit example.com today"))
        assertTrue(SpamScorer.link_hosts("Email me at bob@example.com").isEmpty())
        assertTrue(SpamScorer.link_hosts("It costs 1.50 e.g. a coffee").isEmpty())
        assertTrue(SpamScorer.link_hosts("Talk soon.Thanks").isEmpty())
    }

    @Test
    fun shortener_detection_ignores_www() {
        assertTrue(SpamScorer.is_shortener("www.bit.ly"))
        assertFalse(SpamScorer.is_shortener("example.com"))
    }

    @Test
    fun verification_code_with_a_link_is_still_scored() {
        val result = verdict("Your verification code is 482913. Confirm it at https://bit.ly/3xYz")
        assertTrue(result.is_spam)
        assertTrue(spam_reason.shortened_link in result.reasons)
        assertFalse(SpamScorer.is_plain_code("Your verification code is 482913. Confirm it at https://bit.ly/3xYz"))
        assertTrue(SpamScorer.is_plain_code("Your verification code is 482913. Don't share it with anyone."))
    }

    @Test(timeout = 3_000)
    fun long_dotted_text_is_scanned_quickly() {
        val body = "a.".repeat(200_000) + "1"
        assertTrue(SpamScorer.link_hosts(body).isEmpty())
        SpamScorer.score(spam_input("+15557654321", body))
    }

    @Test
    fun links_after_punctuation_are_still_found() {
        assertEquals(listOf("evil.top"), SpamScorer.link_hosts("(see https://evil.top/pay)"))
        assertEquals(listOf("example.com"), SpamScorer.link_hosts("Visit example.com."))
    }

    @Test
    fun links_after_an_ellipsis_are_found() {
        assertEquals(listOf("bit.ly"), SpamScorer.link_hosts("Your parcel is waiting...bit.ly/x"))
        assertEquals(listOf("evil.top"), SpamScorer.link_hosts("Pay now ..https://evil.top/pay"))
    }
}
