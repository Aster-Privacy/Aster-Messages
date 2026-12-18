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

package org.astermail.messages.sms.ui.media

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Process
import java.io.IOException
import java.io.InputStream
import org.astermail.messages.sms.util.SafeLog

private const val media_store_authority = "media"

fun needs_read_grant(authority: String?): Boolean =
    authority.orEmpty().substringAfterLast('@').equals(media_store_authority, ignoreCase = true)

fun sender_granted_read(context: Context, uri: Uri): Boolean =
    !needs_read_grant(uri.authority) || context.checkUriPermission(
        uri,
        Process.myPid(),
        Process.myUid(),
        Intent.FLAG_GRANT_READ_URI_PERMISSION,
    ) == PackageManager.PERMISSION_GRANTED

fun release_kept_document_access(context: Context) {
    val resolver = context.contentResolver
    resolver.persistedUriPermissions.filter { it.isReadPermission }.forEach { permission ->
        try {
            resolver.releasePersistableUriPermission(permission.uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (e: SecurityException) {
            SafeLog.w("document permission not released: ${e.javaClass.simpleName}")
        }
    }
}

fun pasted_media_kind(header: ByteArray): sniffed_media? = when (val kind = sniff_media(header)) {
    sniffed_media.gif, sniffed_media.png, sniffed_media.webp, sniffed_media.jpeg, sniffed_media.mp4, sniffed_media.three_gp -> kind
    else -> null
}

fun read_header(input: InputStream, limit: Int = sniff_header_bytes): ByteArray {
    val buffer = ByteArray(limit)
    var filled = 0
    while (filled < limit) {
        val read = input.read(buffer, filled, limit - filled)
        if (read < 0) break
        if (read == 0) throw IOException("empty read")
        filled += read
    }
    return buffer.copyOf(filled)
}
