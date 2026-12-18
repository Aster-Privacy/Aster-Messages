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

object SpamTargets {
    fun block_targets(members: List<String>, is_contact: (String) -> Boolean): List<String> {
        if (members.size <= 1) return members
        return members.filterNot(is_contact).ifEmpty { members }
    }

    fun report_targets(members: List<String>, sender: String?): List<String> {
        val from = sender?.trim().orEmpty()
        if (from.isNotEmpty()) return listOf(from)
        val kept = members.filter { it.isNotBlank() }.distinct()
        return if (kept.size == 1) kept else emptyList()
    }

    fun undo_targets(addresses: List<String>, newly_blocked: List<Boolean>): List<String> =
        addresses.filterIndexed { i, _ -> newly_blocked.getOrNull(i) == true }

    fun release_targets(
        members: List<String>,
        blocked: List<BlockedAddress>,
        matches: (String, String) -> Boolean,
    ): List<String> {
        val kept = members.filter { it.isNotBlank() }.distinct()
        if (kept.size <= 1) return kept
        return kept.filter { member ->
            blocked.none { entry -> matches(entry.address, member) && entry.reason != SpamReporter.reason_reported }
        }
    }
}
