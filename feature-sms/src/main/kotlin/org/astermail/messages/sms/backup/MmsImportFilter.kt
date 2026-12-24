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

import java.security.MessageDigest

internal class MmsImportFilter {
    private val existing = HashMap<String, Int>()
    private val seen = HashMap<String, HashSet<String>>()

    fun note_existing(key: String) {
        existing[key] = (existing[key] ?: 0) + 1
    }

    fun accept(key: String, mms: BackupMms): Boolean {
        val fingerprints = seen.getOrPut(key) { HashSet(1) }
        if (!fingerprints.add(fingerprint(mms))) return false
        return fingerprints.size > (existing[key] ?: 0)
    }

    private fun fingerprint(mms: BackupMms): String {
        val digest = MessageDigest.getInstance("SHA-256")
        digest.add_field(mms.m_id)
        for (part in mms.parts) {
            digest.add_field(part.ct)
            digest.add_field(part.text)
            digest.add_field(part.data)
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun MessageDigest.add_field(value: String?) {
        val bytes = value.orEmpty().toByteArray(Charsets.UTF_8)
        update("${bytes.size}:".toByteArray(Charsets.UTF_8))
        update(bytes)
    }
}
