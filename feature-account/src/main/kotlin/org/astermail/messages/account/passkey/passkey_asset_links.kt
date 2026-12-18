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

package org.astermail.messages.account.passkey

import android.content.Context
import android.content.pm.PackageManager
import java.io.IOException
import java.security.MessageDigest
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.astermail.messages.account.api.AsterHttp
import org.json.JSONArray
import org.json.JSONException

const val passkey_asset_links_relation = "delegate_permission/common.get_login_creds"

fun normalize_cert_fingerprint(value: String): String =
    value.replace(":", "").trim().uppercase(Locale.ROOT)

const val asset_links_max_depth = 16

const val reply_max_depth = 64

fun json_depth_within(text: String, max_depth: Int): Boolean {
    var depth = 0
    var in_string = false
    var escaped = false
    for (c in text) {
        if (in_string) {
            when {
                escaped -> escaped = false
                c == '\\' -> escaped = true
                c == '"' -> in_string = false
            }
            continue
        }
        when (c) {
            '"' -> in_string = true
            '[', '{' -> if (++depth > max_depth) return false
            ']', '}' -> depth--
        }
    }
    return true
}

fun asset_links_grant_passkeys(asset_links_json: String, package_name: String, cert_fingerprint: String): Boolean {
    if (!json_depth_within(asset_links_json, asset_links_max_depth)) return false
    val statements = try {
        JSONArray(asset_links_json)
    } catch (e: JSONException) {
        return false
    }
    val wanted = normalize_cert_fingerprint(cert_fingerprint)
    if (wanted.isEmpty()) return false
    for (index in 0 until statements.length()) {
        val statement = statements.optJSONObject(index) ?: continue
        val relations = statement.optJSONArray("relation") ?: continue
        val has_relation = (0 until relations.length()).any { relations.optString(it) == passkey_asset_links_relation }
        if (!has_relation) continue
        val target = statement.optJSONObject("target") ?: continue
        if (target.optString("namespace") != "android_app") continue
        if (target.optString("package_name") != package_name) continue
        val fingerprints = target.optJSONArray("sha256_cert_fingerprints") ?: continue
        if ((0 until fingerprints.length()).any { normalize_cert_fingerprint(fingerprints.optString(it)) == wanted }) return true
    }
    return false
}

fun signing_cert_fingerprints(context: Context): List<String> {
    val signers = try {
        val info = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
        info.signingInfo?.apkContentsSigners.orEmpty().toList()
    } catch (e: PackageManager.NameNotFoundException) {
        emptyList()
    }
    return signers.map { signature ->
        MessageDigest.getInstance("SHA-256")
            .digest(signature.toByteArray())
            .joinToString(":") { "%02X".format(it) }
    }
}

val passkey_rp_id_allowlist = setOf("astermail.org", "app.astermail.org")

const val asset_links_max_bytes = 64L * 1024L

fun asset_links_url(rp_id: String): String? {
    val host = rp_id.trim().lowercase(Locale.ROOT)
    if (host !in passkey_rp_id_allowlist) return null
    return "https://$host/.well-known/assetlinks.json"
}

suspend fun passkeys_verified_for_app(
    context: Context,
    rp_id: String,
    http: OkHttpClient = AsterHttp.build_client(),
): Boolean? = withContext(Dispatchers.IO) {
    val url = asset_links_url(rp_id) ?: return@withContext null
    val fingerprints = signing_cert_fingerprints(context)
    if (fingerprints.isEmpty()) return@withContext null
    try {
        val no_redirects = http.newBuilder().followRedirects(false).followSslRedirects(false).build()
        no_redirects.newCall(Request.Builder().url(url).build()).execute().use { response ->
            if (!response.isSuccessful) return@use null
            val source = response.body?.source() ?: return@use null
            if (source.request(asset_links_max_bytes + 1)) return@use null
            val body = source.buffer.readUtf8()
            fingerprints.any { asset_links_grant_passkeys(body, context.packageName, it) }
        }
    } catch (e: IOException) {
        null
    }
}
