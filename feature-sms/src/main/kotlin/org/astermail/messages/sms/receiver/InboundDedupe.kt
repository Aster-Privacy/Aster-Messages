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

package org.astermail.messages.sms.receiver

import org.astermail.messages.sms.util.addresses_match

object InboundDedupe {
    fun is_duplicate(row_address: String, row_date_sent: Long, address: String, date_sent: Long): Boolean {
        if (date_sent <= 0L || row_date_sent <= 0L) return false
        if (row_date_sent != date_sent) return false
        return addresses_match(row_address, address)
    }
}
