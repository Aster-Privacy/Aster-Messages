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

import org.astermail.messages.sms.model.Message
import org.astermail.messages.sms.send.SendResult
import org.astermail.messages.sms.send.SmsSender
import org.astermail.messages.sms.util.SafeLog

class SpamReporter(
    private val sender: SmsSender,
    private val blocks: BlockRepository,
) {
    suspend fun report_7726(message: Message): SendResult {
        val result = sender.send_text(report_address, message.body, message.sub_id, null, false)
        when (result) {
            is SendResult.Queued -> SafeLog.d("spam report queued")
            is SendResult.Failed -> SafeLog.w("spam report failed: ${result.reason}")
        }
        return result
    }

    suspend fun report_and_block(message: Message): SendResult {
        val result = report_7726(message)
        blocks.block(message.address, reason_reported)
        return result
    }

    companion object {
        const val report_address = "7726"
        const val reason_reported = "reported"
    }
}
