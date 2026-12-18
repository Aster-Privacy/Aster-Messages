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

enum class OutgoingRoute { sms_each, mms_single, mms_each }

object OutgoingRouter {
    fun route(recipient_count: Int, has_attachments: Boolean, has_subject: Boolean, group_mms: Boolean): OutgoingRoute = when {
        (has_attachments || has_subject) && recipient_count >= 2 && !group_mms -> OutgoingRoute.mms_each
        has_attachments || has_subject -> OutgoingRoute.mms_single
        recipient_count >= 2 && group_mms -> OutgoingRoute.mms_single
        else -> OutgoingRoute.sms_each
    }

    fun route(recipients: List<String>, text: String?, attachment_count: Int, subject: String?, group_mms: Boolean): OutgoingRoute =
        route(
            recipients.count { it.isNotBlank() },
            attachment_count > 0 || recipients.any { '@' in it },
            !subject.isNullOrBlank(),
            group_mms,
        )
}
