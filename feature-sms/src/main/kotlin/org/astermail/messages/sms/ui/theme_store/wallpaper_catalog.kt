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

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.astermail.android.design.AsterColorThemes
import org.astermail.android.design.ColorThemeId
import org.astermail.messages.sms.R
import org.json.JSONException
import org.json.JSONObject

enum class wallpaper_category(val key: String, val label_res: Int) {
    space("space", R.string.theme_category_space),
    planets("planets", R.string.theme_category_planets),
    night_sky("night_sky", R.string.theme_category_night_sky),
    aurora("aurora", R.string.theme_category_aurora),
    cities("cities", R.string.theme_category_cities),
    landscapes("landscapes", R.string.theme_category_landscapes),
    mountains("mountains", R.string.theme_category_mountains),
    forest("forest", R.string.theme_category_forest),
    desert("desert", R.string.theme_category_desert),
    water("water", R.string.theme_category_water),
    ocean("ocean", R.string.theme_category_ocean),
    ;

    companion object {
        fun from_key(key: String?): wallpaper_category? = entries.firstOrNull { it.key == key }
    }
}

@Immutable
data class wallpaper_item(
    val slug: String,
    val category: wallpaper_category,
    val accent: Color?,
    val tint: Color,
    val credit: String,
)

enum class wallpaper_catalog_status { idle, loading, ready, failed }

object wallpaper_catalog {
    private const val manifest_path = "manifest.json"
    private const val refresh_after_ms = 12L * 60 * 60 * 1000
    private const val max_manifest_bytes = 2L * 1024 * 1024
    private const val max_credit_length = 240
    private val fallback_tint = Color(0xFF1C1C20)

    private val mutex = Mutex()
    private val items_state = MutableStateFlow<List<wallpaper_item>>(emptyList())
    val items: StateFlow<List<wallpaper_item>> = items_state.asStateFlow()

    private val status_state = MutableStateFlow(wallpaper_catalog_status.idle)
    val status: StateFlow<wallpaper_catalog_status> = status_state.asStateFlow()

    @Volatile
    private var by_slug: Map<String, wallpaper_item> = emptyMap()

    private fun manifest_file(context: Context): File = File(File(context.noBackupFilesDir, "wallpapers"), manifest_path)

    fun find(slug: String?): wallpaper_item? = slug?.let { by_slug[it] }

    suspend fun load_cached(context: Context): List<wallpaper_item> = withContext(Dispatchers.IO) {
        if (by_slug.isNotEmpty()) return@withContext items_state.value
        mutex.withLock {
            if (by_slug.isNotEmpty()) return@withLock items_state.value
            val file = manifest_file(context)
            if (!file.isFile) return@withLock emptyList()
            val parsed = try {
                parse(file.readText())
            } catch (e: IOException) {
                emptyList()
            }
            publish(parsed)
            parsed
        }
    }

    suspend fun refresh(context: Context, force: Boolean = false) = withContext(Dispatchers.IO) {
        load_cached(context)
        val file = manifest_file(context)
        val fresh = file.isFile && System.currentTimeMillis() - file.lastModified() < refresh_after_ms
        if (fresh && !force && by_slug.isNotEmpty()) {
            status_state.value = wallpaper_catalog_status.ready
            return@withContext
        }
        status_state.value = wallpaper_catalog_status.loading
        val staging = File(file.parentFile, "manifest.next")
        val parsed = try {
            wallpaper_store.fetch_to_file(staging, manifest_path, max_manifest_bytes)
            parse(staging.readText())
        } catch (e: IOException) {
            emptyList()
        }
        if (parsed.isEmpty()) {
            staging.delete()
            status_state.value = if (by_slug.isNotEmpty()) wallpaper_catalog_status.ready else wallpaper_catalog_status.failed
            return@withContext
        }
        mutex.withLock {
            if (!staging.renameTo(file)) {
                file.delete()
                staging.renameTo(file)
            }
            publish(parsed)
        }
        status_state.value = wallpaper_catalog_status.ready
    }

    private fun publish(parsed: List<wallpaper_item>) {
        if (parsed.isEmpty()) return
        by_slug = parsed.associateBy { it.slug }
        items_state.value = parsed
    }

    private fun parse(raw: String): List<wallpaper_item> = try {
        if (!json_depth_within(raw)) return emptyList()
        val array = JSONObject(raw).optJSONArray("items") ?: return emptyList()
        val seen = HashSet<String>()
        (0 until array.length()).mapNotNull { index ->
            val item = array.optJSONObject(index) ?: return@mapNotNull null
            val slug = item.optString("slug")
            if (!wallpaper_store.is_valid_slug(slug) || !seen.add(slug)) return@mapNotNull null
            val category = wallpaper_category.from_key(item.optString("category")) ?: return@mapNotNull null
            val credit = item.optString("credit").trim().take(max_credit_length)
            if (credit.isEmpty()) return@mapNotNull null
            wallpaper_item(
                slug = slug,
                category = category,
                accent = accent_of(item.optString("accent")),
                tint = tint_of(item.optString("tint")) ?: fallback_tint,
                credit = credit,
            )
        }
    } catch (e: JSONException) {
        emptyList()
    }

    private fun accent_of(key: String?): Color? {
        if (key.isNullOrBlank()) return null
        val id = ColorThemeId.entries.firstOrNull { it.name == key } ?: return null
        return AsterColorThemes.palette_for(id)?.accent_color
    }

    private fun tint_of(hex: String?): Color? {
        val clean = hex?.trim()?.removePrefix("#") ?: return null
        if (clean.length != 8 || !clean.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) return null
        val argb = clean.toLongOrNull(16) ?: return null
        return Color(argb or 0xFF000000L)
    }
}
