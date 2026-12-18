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
package org.astermail.messages.sms.local

import org.astermail.messages.sms.notify.MessageNotifier
import org.astermail.messages.sms.spam.BlockRepository

class NotifierPrefsSource(
    private val thread_prefs: ThreadPrefsRepository,
    private val blocks: BlockRepository,
) : MessageNotifier.ThreadPrefsSource {
    override suspend fun is_muted(thread_id: Long): Boolean = thread_prefs.is_muted(thread_id)

    override suspend fun is_blocked(address: String, body: String): Boolean = blocks.is_blocked_incoming(address, body)

    override suspend fun custom_title(thread_id: Long): String? = thread_prefs.custom_title(thread_id)
}
