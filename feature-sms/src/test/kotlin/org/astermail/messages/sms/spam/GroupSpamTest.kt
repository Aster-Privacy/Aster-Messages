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

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GroupSpamTest {
    private val flagged = setOf("+15555550199")

    @Test
    fun group_with_a_flagged_member_goes_to_spam() {
        assertTrue(group_has_flagged_member(listOf("+15555550100", "+15555550199"), has_outgoing = false) { it in flagged })
    }

    @Test
    fun group_the_user_wrote_in_stays_in_the_inbox() {
        assertFalse(group_has_flagged_member(listOf("+15555550100", "+15555550199"), has_outgoing = true) { it in flagged })
        assertFalse(group_has_flagged_member(listOf("+15555550100", "+15555550101"), has_outgoing = false) { it in flagged })
    }

    private val members = listOf("+15555550100", "+15555550199")
    private val scam = "Your parcel is on hold, confirm at https://bit.ly/x7Qp2"

    private fun verdict(
        spam: spam_settings = spam_settings(),
        has_outgoing: Boolean = false,
        blocked: Boolean = false,
        body: String = scam,
        trusted: Set<String> = emptySet(),
    ): Boolean = group_is_spam(members, has_outgoing, blocked, body, spam) { it in trusted }

    @Test
    fun a_blocked_member_only_moves_a_group_the_user_never_wrote_in() {
        assertTrue(verdict(blocked = true, body = "hi"))
        assertFalse(verdict(blocked = true, has_outgoing = true, body = "hi"))
    }

    @Test
    fun a_group_of_unknown_numbers_is_scored_on_its_latest_message() {
        assertTrue(verdict())
        assertFalse(verdict(body = "see you at seven"))
        assertFalse(verdict(spam = spam_settings(detect_spam = false)))
    }

    @Test
    fun a_group_with_a_known_member_is_not_scored() {
        assertFalse(verdict(trusted = setOf("+15555550100")))
        assertFalse(verdict(has_outgoing = true))
    }

    @Test
    fun block_unknown_applies_to_groups_of_unknown_numbers() {
        val settings = spam_settings(block_unknown = true, detect_spam = false)
        assertTrue(verdict(spam = settings, body = "see you at seven"))
        assertFalse(verdict(spam = settings, body = "Your code is 482913"))
        assertFalse(verdict(spam = settings, body = "see you at seven", trusted = setOf("+15555550199")))
    }
}
