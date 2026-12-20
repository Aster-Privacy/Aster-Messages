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

import org.astermail.messages.sms.model.DeliveryState
import org.astermail.messages.sms.model.Message
import org.astermail.messages.sms.model.MessageBox

enum class bubble_status { none, sending, sent, delivered, failed }

private const val stale_send_ms = 5 * 60 * 1000L

fun message_status(message: Message, now: Long = System.currentTimeMillis()): bubble_status = when {
    !message.is_outgoing -> bubble_status.none
    message.box == MessageBox.failed || message.delivery == DeliveryState.failed -> bubble_status.failed
    message.box == MessageBox.outbox && message.satellite_pending -> bubble_status.sending
    (message.box == MessageBox.outbox || message.box == MessageBox.queued) && message.date > 0L && now - message.date > stale_send_ms -> bubble_status.failed
    message.box == MessageBox.outbox || message.box == MessageBox.queued -> bubble_status.sending
    message.delivery == DeliveryState.delivered -> bubble_status.delivered
    else -> bubble_status.sent
}
