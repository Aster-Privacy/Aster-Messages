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

import org.astermail.messages.sms.model.Conversation

enum class Tab { main, unknown }

object UnknownFilter {
    fun classify(
        conversation: Conversation,
        is_known_contact: Boolean,
        has_outgoing: Boolean,
        latest_body: String,
        marked_known: Boolean,
        filter_unknown: Boolean = true,
    ): Tab {
        if (!filter_unknown) return Tab.main
        if (SpamScorer.is_plain_code(latest_body) || SpamScorer.is_plain_code(conversation.snippet)) return Tab.main
        if (has_outgoing) return Tab.main
        if (is_known_contact || conversation.is_known_contact) return Tab.main
        if (marked_known) return Tab.main
        return Tab.unknown
    }
}
