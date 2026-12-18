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

package org.astermail.messages.sms.data

sealed class DeleteCaptureResult {
    data object skipped : DeleteCaptureResult()
    data object failed : DeleteCaptureResult()
    data class captured(val entry_id: String?, val sms_ids: List<Long>, val mms_ids: List<Long>) : DeleteCaptureResult() {
        val total: Int
            get() = sms_ids.size + mms_ids.size
    }
}

interface DeleteCapture {
    fun capture_thread(thread_id: Long): DeleteCaptureResult
    fun capture_message(id: Long, is_mms: Boolean): DeleteCaptureResult
    fun settle(entry_id: String?, captured: Int, deleted: Int)
}
