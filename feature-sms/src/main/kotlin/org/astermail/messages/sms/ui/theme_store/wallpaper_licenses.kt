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


package org.astermail.messages.sms.ui.theme_store

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException

object wallpaper_licenses {
    private const val licenses_path = "licenses.json"
    private const val max_licenses_bytes = 2L * 1024 * 1024
    private const val allowed_host = "commons.wikimedia.org"

    private val mutex = Mutex()

    @Volatile
    private var sources: Map<String, String>? = null

    private fun licenses_file(context: Context): File = File(File(context.noBackupFilesDir, "wallpapers"), licenses_path)

    suspend fun source_url(context: Context, slug: String): String? = withContext(Dispatchers.IO) {
        if (!wallpaper_store.is_valid_slug(slug)) return@withContext null
        sources?.get(slug)?.let { return@withContext it }
        mutex.withLock {
            sources?.get(slug)?.let { return@withLock it }
            val file = licenses_file(context)
            var parsed = if (file.isFile) read(file) else emptyMap()
            if (!parsed.containsKey(slug)) {
                val staging = File(file.parentFile, "licenses.next")
                val fetched = try {
                    wallpaper_store.fetch_to_file(staging, licenses_path, max_licenses_bytes)
                    read(staging)
                } catch (e: IOException) {
                    emptyMap()
                }
                if (fetched.isNotEmpty()) {
                    file.delete()
                    staging.renameTo(file)
                    parsed = fetched
                } else {
                    staging.delete()
                }
            }
            if (parsed.isNotEmpty()) sources = parsed
            parsed[slug]
        }
    }

    fun open_source(context: Context, url: String): Boolean {
        if (!is_allowed(url)) return false
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            .addCategory(Intent.CATEGORY_BROWSABLE)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(intent)
            true
        } catch (e: ActivityNotFoundException) {
            false
        } catch (e: SecurityException) {
            false
        }
    }

    private fun is_allowed(url: String): Boolean {
        val uri = Uri.parse(url)
        return uri.scheme == "https" && uri.host == allowed_host && uri.userInfo == null && (uri.port == -1 || uri.port == 443)
    }

    private fun read(file: File): Map<String, String> = try {
        val text = file.readText()
        if (!json_depth_within(text)) return emptyMap()
        val array = JSONArray(text)
        val out = HashMap<String, String>(array.length())
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            val slug = item.optString("slug")
            val url = item.optString("source_page_url")
            if (wallpaper_store.is_valid_slug(slug) && is_allowed(url)) out[slug] = url
        }
        out
    } catch (e: JSONException) {
        emptyMap()
    } catch (e: IOException) {
        emptyMap()
    }
}
