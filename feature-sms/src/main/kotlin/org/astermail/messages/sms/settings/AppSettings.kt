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

package org.astermail.messages.sms.settings

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.telephony.TelephonyManager
import androidx.compose.runtime.Immutable
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.preferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.astermail.messages.sms.util.SafeLog

enum class ThemeModeChoice { system, light, dark }

enum class SwipeActionChoice { none, archive, delete, read, pin }

enum class BubbleTextSize(val scale: Float) {
    small(0.88f),
    standard(1f),
    large(1.12f),
    larger(1.25f),
    largest(1.4f),
}

@Immutable
data class AppSettingsState(
    val theme_mode: ThemeModeChoice,
    val color_theme: String,
    val high_contrast: Boolean,
    val filter_unknown: Boolean,
    val otp_heads_up: Boolean,
    val delivery_reports: Boolean,
    val show_previews: Boolean,
    val default_sub_id: Int,
    val group_mms: Boolean,
    val auto_download_mms: Boolean,
    val business_logos: Boolean,
    val link_previews: Boolean = false,
    val auto_download_mms_mobile: Boolean = true,
    val bubble_text_size: BubbleTextSize = BubbleTextSize.standard,
    val swipe_right_action: SwipeActionChoice = SwipeActionChoice.archive,
    val swipe_left_action: SwipeActionChoice = SwipeActionChoice.delete,
    val send_on_enter: Boolean = false,
    val emoji_suggestions: Boolean = true,
    val confirm_delete: Boolean = true,
    val confirm_swipe: Boolean = true,
    val keep_screen_on: Boolean = false,
    val hide_contact_numbers: Boolean = false,
) {
    val bubble_text_scale: Float get() = bubble_text_size.scale

    fun auto_download_mms_for(unmetered: Boolean, roaming: Boolean = false): Boolean = when {
        roaming -> false
        unmetered -> auto_download_mms
        else -> auto_download_mms_mobile
    }

    companion object {
        val default = AppSettingsState(
            theme_mode = ThemeModeChoice.system,
            color_theme = "default",
            high_contrast = false,
            filter_unknown = false,
            otp_heads_up = true,
            delivery_reports = true,
            show_previews = true,
            default_sub_id = -1,
            group_mms = true,
            auto_download_mms = true,
            business_logos = false,
            link_previews = false,
            auto_download_mms_mobile = true,
            bubble_text_size = BubbleTextSize.standard,
            swipe_right_action = SwipeActionChoice.archive,
            swipe_left_action = SwipeActionChoice.delete,
            send_on_enter = false,
            emoji_suggestions = true,
            confirm_delete = true,
            confirm_swipe = true,
            keep_screen_on = false,
            hide_contact_numbers = false,
        )
    }
}

object ThemeBoot {
    private const val prefs_name = "aster_boot"
    private const val key_theme_mode = "theme_mode"
    private const val key_color_theme = "color_theme"
    private const val key_high_contrast = "high_contrast"

    fun read_mode(context: Context): ThemeModeChoice {
        val raw = context.getSharedPreferences(prefs_name, Context.MODE_PRIVATE).getString(key_theme_mode, null)
        return ThemeModeChoice.entries.firstOrNull { it.name == raw } ?: ThemeModeChoice.system
    }

    fun write_mode(context: Context, mode: ThemeModeChoice) {
        context.getSharedPreferences(prefs_name, Context.MODE_PRIVATE).edit().putString(key_theme_mode, mode.name).apply()
    }

    fun read_appearance(context: Context): AppSettingsState {
        val prefs = context.getSharedPreferences(prefs_name, Context.MODE_PRIVATE)
        val d = AppSettingsState.default
        return d.copy(
            theme_mode = read_mode(context),
            color_theme = prefs.getString(key_color_theme, null) ?: d.color_theme,
            high_contrast = prefs.getBoolean(key_high_contrast, d.high_contrast),
        )
    }

    fun write_appearance(context: Context, settings: AppSettingsState) {
        val prefs = context.getSharedPreferences(prefs_name, Context.MODE_PRIVATE)
        val stale = prefs.getString(key_theme_mode, null) != settings.theme_mode.name ||
            prefs.getString(key_color_theme, null) != settings.color_theme ||
            !prefs.contains(key_high_contrast) ||
            prefs.getBoolean(key_high_contrast, false) != settings.high_contrast
        if (!stale) return
        prefs.edit()
            .putString(key_theme_mode, settings.theme_mode.name)
            .putString(key_color_theme, settings.color_theme)
            .putBoolean(key_high_contrast, settings.high_contrast)
            .apply()
    }
}

internal val settings_corruption_handler = ReplaceFileCorruptionHandler { error ->
    SafeLog.w("settings file replaced", error)
    AppSettings.recovered_preferences()
}

private val Context.settings_store: DataStore<Preferences> by preferencesDataStore(
    name = "app_settings",
    corruptionHandler = settings_corruption_handler,
)

class AppSettings(private val context: Context) {
    private object Keys {
        val theme_mode = stringPreferencesKey("theme_mode")
        val color_theme = stringPreferencesKey("color_theme")
        val high_contrast = booleanPreferencesKey("high_contrast")
        val filter_unknown = booleanPreferencesKey("filter_unknown")
        val otp_heads_up = booleanPreferencesKey("otp_heads_up")
        val delivery_reports = booleanPreferencesKey("delivery_reports")
        val show_previews = booleanPreferencesKey("show_previews")
        val default_sub_id = intPreferencesKey("default_sub_id")
        val group_mms = booleanPreferencesKey("group_mms")
        val auto_download_mms = booleanPreferencesKey("auto_download_mms")
        val business_logos = booleanPreferencesKey("business_logos")
        val link_previews = booleanPreferencesKey("link_previews")
        val auto_download_mms_mobile = booleanPreferencesKey("auto_download_mms_mobile")
        val bubble_text_size = stringPreferencesKey("bubble_text_size")
        val swipe_right_action = stringPreferencesKey("swipe_right_action")
        val swipe_left_action = stringPreferencesKey("swipe_left_action")
        val send_on_enter = booleanPreferencesKey("send_on_enter")
        val emoji_suggestions = booleanPreferencesKey("emoji_suggestions")
        val confirm_delete = booleanPreferencesKey("confirm_delete")
        val confirm_swipe = booleanPreferencesKey("confirm_swipe")
        val keep_screen_on = booleanPreferencesKey("keep_screen_on")
        val hide_contact_numbers = booleanPreferencesKey("hide_contact_numbers")
    }

    companion object {
        internal fun recovered_preferences(): Preferences = preferencesOf(
            Keys.show_previews to false,
            Keys.auto_download_mms to false,
            Keys.auto_download_mms_mobile to false,
            Keys.link_previews to false,
            Keys.business_logos to false,
            Keys.hide_contact_numbers to true,
        )
    }

    val state: Flow<AppSettingsState> = context.settings_store.data.map { prefs ->
        val d = AppSettingsState.default
        val auto_wifi = prefs[Keys.auto_download_mms] ?: d.auto_download_mms
        AppSettingsState(
            theme_mode = ThemeModeChoice.entries.firstOrNull { it.name == prefs[Keys.theme_mode] } ?: d.theme_mode,
            color_theme = prefs[Keys.color_theme] ?: d.color_theme,
            high_contrast = prefs[Keys.high_contrast] ?: d.high_contrast,
            filter_unknown = prefs[Keys.filter_unknown] ?: d.filter_unknown,
            otp_heads_up = prefs[Keys.otp_heads_up] ?: d.otp_heads_up,
            delivery_reports = prefs[Keys.delivery_reports] ?: d.delivery_reports,
            show_previews = prefs[Keys.show_previews] ?: d.show_previews,
            default_sub_id = prefs[Keys.default_sub_id] ?: d.default_sub_id,
            group_mms = prefs[Keys.group_mms] ?: d.group_mms,
            auto_download_mms = auto_wifi,
            business_logos = prefs[Keys.business_logos] ?: d.business_logos,
            link_previews = prefs[Keys.link_previews] ?: d.link_previews,
            auto_download_mms_mobile = prefs[Keys.auto_download_mms_mobile] ?: auto_wifi,
            bubble_text_size = BubbleTextSize.entries.firstOrNull { it.name == prefs[Keys.bubble_text_size] } ?: d.bubble_text_size,
            swipe_right_action = SwipeActionChoice.entries.firstOrNull { it.name == prefs[Keys.swipe_right_action] } ?: d.swipe_right_action,
            swipe_left_action = SwipeActionChoice.entries.firstOrNull { it.name == prefs[Keys.swipe_left_action] } ?: d.swipe_left_action,
            send_on_enter = prefs[Keys.send_on_enter] ?: d.send_on_enter,
            emoji_suggestions = prefs[Keys.emoji_suggestions] ?: d.emoji_suggestions,
            confirm_delete = prefs[Keys.confirm_delete] ?: d.confirm_delete,
            confirm_swipe = prefs[Keys.confirm_swipe] ?: d.confirm_swipe,
            keep_screen_on = prefs[Keys.keep_screen_on] ?: d.keep_screen_on,
            hide_contact_numbers = prefs[Keys.hide_contact_numbers] ?: d.hide_contact_numbers,
        )
    }

    private fun <T> field(pick: (AppSettingsState) -> T): Flow<T> = state.map(pick).distinctUntilChanged()

    val bubble_text_size: Flow<BubbleTextSize> = field { it.bubble_text_size }
    val bubble_text_scale: Flow<Float> = field { it.bubble_text_scale }
    val swipe_right_action: Flow<SwipeActionChoice> = field { it.swipe_right_action }
    val swipe_left_action: Flow<SwipeActionChoice> = field { it.swipe_left_action }
    val delivery_reports: Flow<Boolean> = field { it.delivery_reports }
    val auto_download_mms_mobile: Flow<Boolean> = field { it.auto_download_mms_mobile }
    val group_mms: Flow<Boolean> = field { it.group_mms }
    val send_on_enter: Flow<Boolean> = field { it.send_on_enter }
    val emoji_suggestions: Flow<Boolean> = field { it.emoji_suggestions }
    val link_previews: Flow<Boolean> = field { it.link_previews }
    val confirm_delete: Flow<Boolean> = field { it.confirm_delete }
    val keep_screen_on: Flow<Boolean> = field { it.keep_screen_on }
    val hide_contact_numbers: Flow<Boolean> = field { it.hide_contact_numbers }

    suspend fun should_auto_download_mms(): Boolean {
        val caps = active_network_capabilities()
        val unmetered = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) == true
        val roaming = caps?.let { !it.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_ROAMING) } == true || on_roaming_network()
        return state.first().auto_download_mms_for(unmetered, roaming)
    }

    private fun on_roaming_network(): Boolean = try {
        context.getSystemService(TelephonyManager::class.java)?.isNetworkRoaming == true
    } catch (e: SecurityException) {
        false
    }

    private fun active_network_capabilities(): NetworkCapabilities? {
        val manager = context.getSystemService(ConnectivityManager::class.java) ?: return null
        return try {
            manager.getNetworkCapabilities(manager.activeNetwork)
        } catch (e: SecurityException) {
            null
        }
    }

    suspend fun set_theme_mode(mode: ThemeModeChoice) {
        ThemeBoot.write_mode(context, mode)
        context.settings_store.edit { it[Keys.theme_mode] = mode.name }
    }

    suspend fun set_color_theme(id: String) = context.settings_store.edit { it[Keys.color_theme] = id }

    suspend fun set_high_contrast(value: Boolean) = context.settings_store.edit { it[Keys.high_contrast] = value }

    suspend fun set_filter_unknown(value: Boolean) = context.settings_store.edit { it[Keys.filter_unknown] = value }

    suspend fun set_otp_heads_up(value: Boolean) = context.settings_store.edit { it[Keys.otp_heads_up] = value }

    suspend fun set_delivery_reports(value: Boolean) = context.settings_store.edit { it[Keys.delivery_reports] = value }

    suspend fun set_show_previews(value: Boolean) = context.settings_store.edit { it[Keys.show_previews] = value }

    suspend fun set_default_sub_id(value: Int) = context.settings_store.edit { it[Keys.default_sub_id] = value }

    suspend fun set_group_mms(value: Boolean) = context.settings_store.edit { it[Keys.group_mms] = value }

    suspend fun set_auto_download_mms(value: Boolean) = context.settings_store.edit { it[Keys.auto_download_mms] = value }

    suspend fun set_auto_download_mms_mobile(value: Boolean) = context.settings_store.edit { it[Keys.auto_download_mms_mobile] = value }

    suspend fun set_business_logos(value: Boolean) = context.settings_store.edit { it[Keys.business_logos] = value }

    suspend fun set_link_previews(value: Boolean) = context.settings_store.edit { it[Keys.link_previews] = value }

    suspend fun set_bubble_text_size(value: BubbleTextSize) = context.settings_store.edit { it[Keys.bubble_text_size] = value.name }

    suspend fun set_swipe_right_action(value: SwipeActionChoice) = context.settings_store.edit { it[Keys.swipe_right_action] = value.name }

    suspend fun set_swipe_left_action(value: SwipeActionChoice) = context.settings_store.edit { it[Keys.swipe_left_action] = value.name }

    suspend fun set_send_on_enter(value: Boolean) = context.settings_store.edit { it[Keys.send_on_enter] = value }

    suspend fun set_emoji_suggestions(value: Boolean) = context.settings_store.edit { it[Keys.emoji_suggestions] = value }

    suspend fun set_confirm_delete(value: Boolean) = context.settings_store.edit { it[Keys.confirm_delete] = value }

    suspend fun set_confirm_swipe(value: Boolean) = context.settings_store.edit { it[Keys.confirm_swipe] = value }

    suspend fun set_keep_screen_on(value: Boolean) = context.settings_store.edit { it[Keys.keep_screen_on] = value }
    suspend fun set_hide_contact_numbers(value: Boolean) = context.settings_store.edit { it[Keys.hide_contact_numbers] = value }
}
