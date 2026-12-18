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

package org.astermail.messages.account

import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URI
import java.util.Locale

const val profile_name_max_chars = 100
const val profile_color_max_chars = 9
const val account_picture_max_chars = 1024 * 1024
const val account_picture_max_bytes = 1024 * 1024L

private val account_picture_hosts = listOf("astermail.org", "aster.cx")
private val profile_data_uri = Regex("^data:image/(jpeg|jpg|png|webp);base64,.*", RegexOption.IGNORE_CASE)

fun is_aster_picture_url(value: String): Boolean {
    if (!value.startsWith("https://")) return false
    val uri = runCatching { URI(value) }.getOrNull() ?: return false
    if (!uri.scheme.equals("https", ignoreCase = true)) return false
    if (uri.rawUserInfo != null) return false
    if (uri.port != -1 && uri.port != 443) return false
    val host = uri.host?.lowercase(Locale.ROOT) ?: return false
    return account_picture_hosts.any { host == it || host.endsWith(".$it") }
}

fun clean_profile_name(value: String?): String? =
    value?.trim()?.take(profile_name_max_chars)?.trim()?.takeIf { it.isNotEmpty() }

fun clean_profile_color(value: String?): String? =
    value?.trim()?.takeIf { it.isNotEmpty() && it.length <= profile_color_max_chars }

fun clean_profile_picture(value: String?): String? {
    val picture = value?.trim()?.takeIf { it.isNotEmpty() && it.length <= account_picture_max_chars } ?: return null
    return picture.takeIf { is_aster_picture_url(it) || profile_data_uri.matches(it.take(64)) }
}

fun clean_profile(name: String?, color: String?, picture: String?): AccountProfile? {
    val clean_name = clean_profile_name(name)
    val clean_color = clean_profile_color(color)
    val clean_picture = clean_profile_picture(picture)
    if (clean_name == null && clean_color == null && clean_picture == null) return null
    return AccountProfile(clean_name, clean_color, clean_picture)
}

fun fetch_account_picture(http: OkHttpClient, url: String, max_bytes: Long = account_picture_max_bytes): ByteArray? {
    if (!is_aster_picture_url(url)) return null
    val request = runCatching { Request.Builder().url(url).get().build() }.getOrNull() ?: return null
    return runCatching {
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@use null
            val source = response.body.source()
            if (source.request(max_bytes + 1)) return@use null
            source.buffer.readByteArray().takeIf { it.isNotEmpty() }
        }
    }.getOrNull()
}
