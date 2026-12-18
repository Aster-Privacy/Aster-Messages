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

import android.provider.Telephony
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.astermail.messages.sms.local.MessagePrefs
import org.astermail.messages.sms.local.StarredRepository
import org.astermail.messages.sms.model.message_key
import org.astermail.messages.sms.role.SmsRoleManager
import org.astermail.messages.sms.util.OtpDetector
import org.astermail.messages.sms.util.SafeLog

class OtpRow(val id: Long, val date: Long, val locked: Boolean, val body: String, val address: String = "")

class OtpCleanup(
    private val repository: SmsRepository,
    private val role: SmsRoleManager,
    private val prefs: MessagePrefs,
    private val starred: StarredRepository,
    private val contacts: ContactResolver,
) {
    suspend fun run(now: Long = System.currentTimeMillis()): Int = withContext(Dispatchers.IO) {
        prefs.load()
        if (!prefs.auto_delete_otp.value) return@withContext 0
        if (!role.is_default()) return@withContext 0
        val since = prefs.otp_enabled_since()
        if (since <= 0L) return@withContext 0
        val cutoff = now - otp_lifetime_ms
        if (cutoff <= since) return@withContext 0
        val rows = ArrayList<OtpRow>()
        repository.query(
            Telephony.Sms.CONTENT_URI,
            arrayOf(Telephony.Sms._ID, Telephony.Sms.DATE, Telephony.Sms.LOCKED, Telephony.Sms.BODY, Telephony.Sms.ADDRESS),
            "${Telephony.Sms.TYPE}=${Telephony.Sms.MESSAGE_TYPE_INBOX} AND ${Telephony.Sms.DATE}>=? AND ${Telephony.Sms.DATE}<?",
            arrayOf(since.toString(), cutoff.toString()),
            null,
        ) { cursor ->
            while (cursor.moveToNext()) {
                rows.add(OtpRow(cursor.getLong(0), cursor.getLong(1), cursor.getInt(2) == 1, cursor.getString(3).orEmpty(), cursor.getString(4).orEmpty()))
            }
        }
        if (rows.isEmpty()) return@withContext 0
        val ids = select_expired(rows, now, since, starred.key_set(), OtpDetector::is_otp) { contacts.lookup(it) != null }
        if (ids.isEmpty()) return@withContext 0
        val deleted = repository.delete_sms_ids(ids)
        if (deleted > 0) SafeLog.d("auto deleted $deleted one-time codes")
        deleted
    }

    companion object {
        const val otp_lifetime_ms = 24L * 60L * 60L * 1000L

        fun select_expired(
            rows: List<OtpRow>,
            now: Long,
            since: Long,
            starred_keys: Set<String>,
            is_otp: (String) -> Boolean,
            is_saved_contact: (String) -> Boolean = { false },
        ): List<Long> {
            val cutoff = now - otp_lifetime_ms
            return rows.filter { row ->
                row.date in since until cutoff &&
                    !row.locked &&
                    !starred_keys.contains(message_key(row.id, false)) &&
                    is_otp(row.body) &&
                    !is_saved_contact(row.address)
            }.map { it.id }
        }
    }
}
