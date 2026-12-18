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

package org.astermail.messages.sms.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SelfNumbersTest {
    @Test
    fun outgoing_from_rows_are_self() {
        val messages = listOf(
            RcsAddrMessage(true, listOf(RcsAddrRow("+1 415 555 0100", RcsAddresses.type_from), RcsAddrRow("+14155550199", RcsAddresses.type_to))),
        )
        assertEquals(setOf("+14155550100"), SelfNumbers.infer(messages))
    }

    @Test
    fun placeholder_tokens_are_ignored() {
        val messages = listOf(
            RcsAddrMessage(true, listOf(RcsAddrRow("insert-address-token", RcsAddresses.type_from))),
        )
        assertTrue(SelfNumbers.infer(messages).isEmpty())
    }

    @Test
    fun single_recipient_inbox_messages_from_several_senders_reveal_self() {
        val first = RcsAddrMessage(false, listOf(RcsAddrRow("+14155550199", RcsAddresses.type_from), RcsAddrRow("+14155550100", RcsAddresses.type_to)))
        val second = RcsAddrMessage(false, listOf(RcsAddrRow("+14155550166", RcsAddresses.type_from), RcsAddrRow("+14155550100", RcsAddresses.type_to)))
        val group = RcsAddrMessage(
            false,
            listOf(
                RcsAddrRow("+14155550199", RcsAddresses.type_from),
                RcsAddrRow("+14155550188", RcsAddresses.type_to),
                RcsAddrRow("+14155550177", RcsAddresses.type_cc),
            ),
        )
        assertEquals(setOf("+14155550100"), SelfNumbers.infer(listOf(first, second, group)))
    }

    @Test
    fun one_sender_cannot_name_a_contact_as_self() {
        val messages = (1..5).map {
            RcsAddrMessage(false, listOf(RcsAddrRow("+14155550199", RcsAddresses.type_from), RcsAddrRow("+14155550123", RcsAddresses.type_to)))
        }
        assertTrue(SelfNumbers.infer(messages).isEmpty())
    }

    @Test
    fun a_number_that_sends_or_receives_from_us_is_never_self() {
        val spoofed_one = RcsAddrMessage(false, listOf(RcsAddrRow("+14155550199", RcsAddresses.type_from), RcsAddrRow("+14155550123", RcsAddresses.type_to)))
        val spoofed_two = RcsAddrMessage(false, listOf(RcsAddrRow("+14155550166", RcsAddresses.type_from), RcsAddrRow("+14155550123", RcsAddresses.type_to)))
        val from_contact = RcsAddrMessage(false, listOf(RcsAddrRow("+14155550123", RcsAddresses.type_from), RcsAddrRow("+14155550100", RcsAddresses.type_to)))
        assertFalse(SelfNumbers.infer(listOf(spoofed_one, spoofed_two, from_contact)).contains("+14155550123"))
        val sent = RcsAddrMessage(true, listOf(RcsAddrRow("insert-address-token", RcsAddresses.type_from), RcsAddrRow("+14155550123", RcsAddresses.type_to)))
        assertTrue(SelfNumbers.infer(listOf(spoofed_one, spoofed_two, sent)).isEmpty())
    }

    private fun inbox(from: String, vararg to: String) =
        RcsAddrMessage(false, listOf(RcsAddrRow(from, RcsAddresses.type_from)) + to.map { RcsAddrRow(it, RcsAddresses.type_to) })

    @Test
    fun inbox_rows_are_ignored_when_every_sim_reports_a_number() {
        val messages = listOf(inbox("+14155550199", "+14155550123"), inbox("+14155550166", "+14155550123"))
        assertTrue(SelfNumbers.infer(messages, trust_inbox = false).isEmpty())
        assertEquals(setOf("+14155550123"), SelfNumbers.infer(messages, trust_inbox = true))
    }

    @Test
    fun a_saved_contact_is_self_only_when_every_message_names_it() {
        val named = listOf(inbox("+14155550199", "+14155550123"), inbox("+14155550166", "+14155550123"))
        val other = inbox("+14155550177", "+14155550100", "+14155550188")
        val is_contact = { number: String -> number == "+14155550123" }
        assertEquals(setOf("+14155550123"), SelfNumbers.infer(named, is_contact = is_contact))
        assertTrue(SelfNumbers.infer(named + other, is_contact = is_contact).isEmpty())
    }

    @Test
    fun sims_are_complete_only_when_each_one_reports() {
        assertTrue(SelfNumbers.sims_complete(active = 1, reporting = 1, any_number = true))
        assertTrue(SelfNumbers.sims_complete(active = 0, reporting = 0, any_number = true))
        assertFalse(SelfNumbers.sims_complete(active = 1, reporting = 0, any_number = false))
        assertFalse(SelfNumbers.sims_complete(active = 2, reporting = 1, any_number = true))
        assertTrue(SelfNumbers.sims_complete(active = 2, reporting = 2, any_number = true))
    }

    @Test
    fun known_numbers_expire() {
        assertTrue(SelfNumbers.is_fresh(0L))
        assertTrue(SelfNumbers.is_fresh(599_999L))
        assertFalse(SelfNumbers.is_fresh(600_000L))
        assertFalse(SelfNumbers.is_fresh(-1L))
    }

    @Test
    fun usable_requires_real_digits() {
        assertFalse(SelfNumbers.is_usable("12345"))
        assertFalse(SelfNumbers.is_usable("AMAZON"))
        assertTrue(SelfNumbers.is_usable("+14155550100"))
    }

    @Test
    fun merge_normalizes_and_dedupes() {
        assertEquals(
            setOf("+14155550100", "4155550111"),
            SelfNumbers.merge(listOf("+1 415 555 0100"), listOf("+14155550100", "(415) 555-0111")),
        )
    }
}
