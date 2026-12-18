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

package org.astermail.messages.sms.util

private val blocked_external_types = setOf(
    "application/vnd.android.package-archive",
    "application/vnd.android.package-archive+zip",
    "application/x-apk",
    "application/java-archive",
    "application/x-dex",
    "application/x-sh",
    "application/x-shellscript",
    "application/x-msdownload",
    "application/x-executable",
    "application/x-x509-ca-cert",
    "application/x-x509-user-cert",
    "application/x-x509-server-cert",
    "application/x-pkcs12",
    "application/x-pkcs7-certificates",
    "application/pkcs12",
    "application/pkix-cert",
    "application/x-pem-file",
    "application/x-wifi-config",
)

private val blocked_external_suffixes = listOf(".apk", ".apks", ".xapk", ".apkm", ".dex", ".jar", ".crt", ".cer", ".p12", ".pfx", ".pem")

fun is_safe_external_attachment(scheme: String?, content_type: String?, name: String? = null): Boolean {
    if (!scheme.equals("content", ignoreCase = true)) return false
    val type = content_type?.substringBefore(';')?.trim()?.lowercase().orEmpty()
    if (type.isEmpty() || '/' !in type || '*' in type || type in blocked_external_types) return false
    val lowered = name?.trim()?.lowercase().orEmpty()
    return blocked_external_suffixes.none { lowered.endsWith(it) }
}
