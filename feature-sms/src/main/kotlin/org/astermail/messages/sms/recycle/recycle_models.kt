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

package org.astermail.messages.sms.recycle

import kotlinx.serialization.Serializable
import org.astermail.messages.sms.backup.BackupMms
import org.astermail.messages.sms.backup.BackupSms

@Serializable
data class RecycleMms(
    val mms: BackupMms,
    val part_files: List<String?> = emptyList(),
)

@Serializable
data class RecycleSnapshot(
    val version: Int = 1,
    val sms: List<BackupSms> = emptyList(),
    val mms: List<RecycleMms> = emptyList(),
) {
    val count: Int
        get() = sms.size + mms.size
}

data class RecycleItem(
    val id: String,
    val is_thread: Boolean,
    val title: String,
    val avatar_key: String,
    val is_group: Boolean,
    val snippet: String,
    val message_count: Int,
    val has_media: Boolean,
    val deleted_at: Long,
)

enum class RestoreOutcome { restored, not_default, missing, failed }
