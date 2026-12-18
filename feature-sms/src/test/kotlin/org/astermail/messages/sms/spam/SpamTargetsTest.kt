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
import org.junit.Test

class SpamTargetsTest {
    private val same: (String, String) -> Boolean = { a, b -> a == b }
    private val contacts = setOf("5555550100", "5555550101")

    @Test
    fun blocking_a_group_spares_saved_contacts() {
        val group = listOf("5555550100", "5555550199", "5555550101", "5555550198")
        assertEquals(listOf("5555550199", "5555550198"), SpamTargets.block_targets(group) { it in contacts })
    }

    @Test
    fun a_group_of_only_contacts_is_blocked_as_asked() {
        val group = listOf("5555550100", "5555550101")
        assertEquals(group, SpamTargets.block_targets(group) { it in contacts })
    }

    @Test
    fun a_single_sender_is_blocked_even_when_saved() {
        assertEquals(listOf("5555550100"), SpamTargets.block_targets(listOf("5555550100")) { it in contacts })
        assertEquals(emptyList<String>(), SpamTargets.block_targets(emptyList()) { it in contacts })
    }

    @Test
    fun reporting_a_group_blocks_only_the_sender() {
        val members = listOf("+15550000001", "+15550000002", "+15550000003")
        assertEquals(listOf("+15550000002"), SpamTargets.report_targets(members, "+15550000002"))
    }

    @Test
    fun reporting_a_group_without_a_sender_blocks_nobody() {
        val members = listOf("+15550000001", "+15550000002")
        assertEquals(emptyList<String>(), SpamTargets.report_targets(members, null))
    }

    @Test
    fun reporting_a_single_thread_without_a_sender_blocks_the_member() {
        assertEquals(listOf("+15550000001"), SpamTargets.report_targets(listOf("+15550000001"), " "))
    }

    @Test
    fun not_spam_on_a_group_keeps_members_the_user_blocked() {
        val members = listOf("+15550000001", "+15550000002", "+15550000003")
        val blocked = listOf(
            BlockedAddress("+15550000001", "user", 1L),
            BlockedAddress("+15550000002", SpamReporter.reason_reported, 2L),
        )
        assertEquals(listOf("+15550000002", "+15550000003"), SpamTargets.release_targets(members, blocked, same))
    }

    @Test
    fun not_spam_on_a_single_thread_releases_the_member() {
        val blocked = listOf(BlockedAddress("+15550000001", "user", 1L))
        assertEquals(listOf("+15550000001"), SpamTargets.release_targets(listOf("+15550000001"), blocked, same))
    }

    @Test
    fun undoing_a_report_releases_only_blocks_the_report_added() {
        assertEquals(listOf("+15555550101"), SpamTargets.undo_targets(listOf("+15555550100", "+15555550101"), listOf(false, true)))
        assertEquals(emptyList<String>(), SpamTargets.undo_targets(listOf("+15555550100"), listOf(false)))
    }
}
