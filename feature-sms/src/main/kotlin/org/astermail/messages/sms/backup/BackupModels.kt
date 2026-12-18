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

package org.astermail.messages.sms.backup

import kotlinx.serialization.Serializable
import org.astermail.messages.sms.util.comparison_key

enum class BackupFormat { json, xml }

@Serializable
data class BackupSms(
    val protocol: Int = 0,
    val address: String,
    val date: Long,
    val type: Int,
    val subject: String? = null,
    val body: String,
    val toa: String? = null,
    val sc_toa: String? = null,
    val service_center: String? = null,
    val read: Int = 1,
    val status: Int = -1,
    val locked: Int = 0,
    val date_sent: Long = 0L,
    val sub_id: Int = -1,
    val readable_date: String = "",
    val contact_name: String = "",
)

@Serializable
data class BackupMmsPart(
    val seq: Int = 0,
    val ct: String,
    val name: String? = null,
    val chset: String? = null,
    val cid: String? = null,
    val cl: String? = null,
    val text: String? = null,
    val data: String? = null,
)

@Serializable
data class BackupMmsAddr(
    val address: String,
    val type: Int,
    val charset: Int = 106,
)

@Serializable
data class BackupMms(
    val date: Long,
    val date_sent: Long = 0L,
    val msg_box: Int,
    val address: String,
    val m_type: Int = 0,
    val m_id: String? = null,
    val sub: String? = null,
    val ct_t: String? = null,
    val read: Int = 1,
    val sub_id: Int = -1,
    val tr_id: String? = null,
    val text_only: Int = 0,
    val readable_date: String = "",
    val contact_name: String = "",
    val parts: List<BackupMmsPart> = emptyList(),
    val addrs: List<BackupMmsAddr> = emptyList(),
) {
    val text: String
        get() = parts.filter { it.ct == "text/plain" }.mapNotNull { it.text }.joinToString(" ")
}

@Serializable
data class BackupArchive(
    val sms: List<BackupSms> = emptyList(),
    val mms: List<BackupMms> = emptyList(),
) {
    val count: Int
        get() = sms.size + mms.size
}

data class ExportResult(val sms: Int, val mms: Int) {
    val total: Int
        get() = sms + mms
}

data class ImportResult(val imported: Int, val skipped: Int, val failed: Int = 0, val incomplete: Boolean = false)

object BackupKeys {
    fun address_key(address: String): String =
        address.split('~').map { comparison_key(it) }.filter { it.isNotEmpty() }.sorted().joinToString("~")

    fun sms_key(address: String, date: Long, body: String): String = address_key(address) + "|" + date + "|" + BackupXml.xml_safe(body)

    fun mms_key(address: String, date: Long, text: String): String = "mms|" + address_key(address) + "|" + date + "|" + BackupXml.xml_safe(text)
}

object BackupDates {
    const val max_future_skew_ms = 24L * 60L * 60L * 1000L

    fun restored(date: Long, now: Long): Long = when {
        date < 0L -> 0L
        date > now + max_future_skew_ms -> 0L
        else -> date
    }

    fun restored_sent(date_sent: Long, now: Long): Long =
        if (date_sent < 0L || date_sent > now + max_future_skew_ms) 0L else date_sent

    private fun received(date: Long, date_sent: Long, now: Long): Long =
        if (date > now + max_future_skew_ms) restored_sent(date_sent, now) else restored(date, now)

    fun sms(sms: BackupSms, now: Long): BackupSms =
        sms.copy(date = received(sms.date, sms.date_sent, now), date_sent = restored_sent(sms.date_sent, now))

    fun mms(mms: BackupMms, now: Long): BackupMms =
        mms.copy(date = received(mms.date, mms.date_sent, now), date_sent = restored_sent(mms.date_sent, now))
}
