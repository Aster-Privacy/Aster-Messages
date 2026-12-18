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

package org.astermail.messages.sms.util

fun recipients_without_self(participants: Collection<String>, self_numbers: Collection<String>): List<String> {
    val cleaned = participants.map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { comparison_key(it) }
    if (cleaned.isEmpty()) return emptyList()
    val others = cleaned.filter { candidate -> self_numbers.none { self -> addresses_match(candidate, self) } }
    return if (others.isEmpty()) cleaned else others
}

fun is_thread_for_address(address: String, members: List<String>): Boolean =
    members.size == 1 && addresses_match(address, members[0])
