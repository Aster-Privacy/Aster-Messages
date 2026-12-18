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

package org.astermail.messages.sms.ui.components

import org.astermail.messages.sms.model.Message
import org.astermail.messages.sms.util.normalize_address

fun same_sender(a: Message, b: Message): Boolean = when {
    a.is_outgoing != b.is_outgoing -> false
    a.is_outgoing -> true
    else -> same_member_address(a.address, b.address)
}

internal fun same_member_address(a: String, b: String): Boolean {
    val na = normalize_address(a)
    val nb = normalize_address(b)
    if (na.equals(nb, ignoreCase = true)) return true
    if (na.any { it.isLetter() } || nb.any { it.isLetter() }) return false
    val da = na.filter { it.isDigit() }
    val db = nb.filter { it.isDigit() }
    if (da.isEmpty() || db.isEmpty()) return false
    if (da == db) return true
    val shorter = if (da.length <= db.length) da else db
    val longer = if (da.length <= db.length) db else da
    return shorter.length == national_plan_digits && longer == "1$shorter"
}

private const val national_plan_digits = 10

fun shows_sender_label(is_group: Boolean, message: Message, has_previous: Boolean): Boolean =
    is_group && !message.is_outgoing && !has_previous
