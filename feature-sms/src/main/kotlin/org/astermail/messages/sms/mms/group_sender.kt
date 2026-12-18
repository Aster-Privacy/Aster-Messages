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

package org.astermail.messages.sms.mms

import org.astermail.messages.sms.util.addresses_match
import org.astermail.messages.sms.util.normalize_address

object group_sender {
    fun pick(addresses: List<MmsAddress>, self_numbers: Collection<String>): String? =
        addresses.asSequence()
            .filter { it.type == MmsStore.type_from }
            .map { it.address.trim() }
            .firstOrNull { candidate -> usable(candidate) && self_numbers.none { self -> addresses_match(candidate, self) } }

    private fun usable(address: String): Boolean =
        address.isNotEmpty() && !address.equals(MmsStore.insert_address_token, ignoreCase = true) && normalize_address(address).isNotEmpty()
}
