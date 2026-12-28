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

package org.astermail.messages.sms.ui

import android.Manifest
import android.annotation.SuppressLint
import android.app.LocaleConfig
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.telephony.SubscriptionManager
import androidx.activity.BackEventCompat
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import compose.icons.TablerIcons
import compose.icons.tablericons.AlertTriangle
import compose.icons.tablericons.AntennaBars5
import compose.icons.tablericons.ArrowBackUp
import compose.icons.tablericons.ArrowLeft
import compose.icons.tablericons.ArrowNarrowLeft
import compose.icons.tablericons.ArrowNarrowRight
import compose.icons.tablericons.Ban
import compose.icons.tablericons.Bell
import compose.icons.tablericons.BellOff
import compose.icons.tablericons.BrandGithub
import compose.icons.tablericons.BuildingStore
import compose.icons.tablericons.Bulb
import compose.icons.tablericons.Calendar
import compose.icons.tablericons.Check
import compose.icons.tablericons.Checks
import compose.icons.tablericons.Clock
import compose.icons.tablericons.Contrast
import compose.icons.tablericons.DeviceMobile
import compose.icons.tablericons.ExternalLink
import compose.icons.tablericons.Eye
import compose.icons.tablericons.EyeOff
import compose.icons.tablericons.FileCertificate
import compose.icons.tablericons.FileExport
import compose.icons.tablericons.FileImport
import compose.icons.tablericons.FileText
import compose.icons.tablericons.Filter
import compose.icons.tablericons.Hash
import compose.icons.tablericons.InfoCircle
import compose.icons.tablericons.Key
import compose.icons.tablericons.Keyboard
import compose.icons.tablericons.Language
import compose.icons.tablericons.LetterCase
import compose.icons.tablericons.License
import compose.icons.tablericons.Link
import compose.icons.tablericons.Lock
import compose.icons.tablericons.Message
import compose.icons.tablericons.MessageCircle
import compose.icons.tablericons.MessageOff
import compose.icons.tablericons.MoodSmile
import compose.icons.tablericons.Palette
import compose.icons.tablericons.Photo
import compose.icons.tablericons.Plus
import compose.icons.tablericons.Search
import compose.icons.tablericons.ShieldLock
import compose.icons.tablericons.Sun
import compose.icons.tablericons.Trash
import compose.icons.tablericons.Typography
import compose.icons.tablericons.Users
import compose.icons.tablericons.Volume
import compose.icons.tablericons.Wifi
import compose.icons.tablericons.X
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.astermail.android.design.AsterColorThemes
import org.astermail.android.design.AsterSpacing
import org.astermail.android.design.ColorThemeId
import org.astermail.android.design.SquircleShape
import org.astermail.android.design.aster_reduce_motion
import org.astermail.android.design.components.AsterButton
import org.astermail.android.design.components.AsterDivider
import org.astermail.android.design.components.AsterIconButton
import org.astermail.android.design.components.AsterTextField
import org.astermail.android.design.components.AsterTopBar
import org.astermail.android.design.components.aster_menu_item
import org.astermail.android.design.messages_menu
import org.astermail.android.design.feedback.AsterFeedback
import org.astermail.android.design.local_aster_colors
import org.astermail.messages.sms.R
import org.astermail.messages.sms.SmsGraph
import org.astermail.messages.sms.channel.AsterChannel
import org.astermail.messages.sms.channel.ChannelState
import org.astermail.messages.sms.notify.NotificationChannels
import org.astermail.messages.sms.send.MmsConversion
import org.astermail.messages.sms.send.SendPrefs
import org.astermail.messages.sms.send.SendPrefsState
import org.astermail.messages.sms.settings.AppSettingsState
import org.astermail.messages.sms.settings.BubbleTextSize
import org.astermail.messages.sms.settings.ClockFormatChoice
import org.astermail.messages.sms.settings.DateFormatChoice
import org.astermail.messages.sms.settings.ParityPrefs
import org.astermail.messages.sms.settings.SwipeActionChoice
import org.astermail.messages.sms.settings.ThemeModeChoice
import org.astermail.messages.sms.settings.keyword_matcher
import org.astermail.messages.sms.ui.components.local_settings_account_slot
import org.astermail.messages.sms.ui.components.remember_tap_guard
import org.astermail.messages.sms.ui.components.search_field_bg_color
import org.astermail.messages.sms.ui.components.settings_account_slot
import org.astermail.messages.sms.ui.components.settings_card_gap
import org.astermail.messages.sms.ui.components.settings_choice_row
import org.astermail.messages.sms.ui.components.settings_content_column
import org.astermail.messages.sms.ui.components.settings_footnote
import org.astermail.messages.sms.ui.components.settings_panel
import org.astermail.messages.sms.ui.components.settings_panel_row
import org.astermail.messages.sms.ui.components.settings_section_label
import org.astermail.messages.sms.ui.components.settings_step_slider
import org.astermail.messages.sms.ui.components.settings_text_inset
import org.astermail.messages.sms.ui.components.settings_text_size_preview
import org.astermail.messages.sms.ui.components.settings_theme_option_row
import org.astermail.messages.sms.ui.components.settings_theme_picker
import org.astermail.messages.sms.ui.components.settings_toggle_row
import org.astermail.messages.sms.ui.components.settings_trailing_text
import org.astermail.messages.sms.ui.motion.aster_nav_enter
import org.astermail.messages.sms.ui.motion.aster_nav_exit
import org.astermail.messages.sms.ui.motion.aster_nav_pop_enter
import org.astermail.messages.sms.ui.motion.aster_nav_pop_exit

private const val license_url = "https://www.gnu.org/licenses/agpl-3.0.html"
private const val source_url = "https://github.com/Aster-Privacy/Aster-Messages"
private const val privacy_url = "https://astermail.org/privacy"
private const val apache_url = "https://www.apache.org/licenses/LICENSE-2.0"
private val settings_external_icon = 18.dp
private val settings_back_shift = 8.dp
private val settings_back_corner = 28.dp
private const val settings_back_scale = 0.1f

private enum class settings_page { root, chats, notifications, privacy, appearance, text_size, backup, about, licenses, blocked_words }

private fun settings_page.parent(): settings_page = when (this) {
    settings_page.text_size -> settings_page.appearance
    settings_page.licenses -> settings_page.about
    else -> settings_page.root
}

private fun settings_page.depth(): Int = when (this) {
    settings_page.root -> 0
    settings_page.text_size, settings_page.licenses -> 2
    else -> 1
}

@StringRes
private fun settings_page.title_res(): Int = when (this) {
    settings_page.root -> R.string.settings_title
    settings_page.chats -> R.string.settings_conversations_and_sending
    settings_page.notifications -> R.string.settings_section_notifications
    settings_page.privacy -> R.string.settings_section_privacy
    settings_page.appearance -> R.string.settings_section_appearance
    settings_page.text_size -> R.string.settings_text_size
    settings_page.backup -> R.string.settings_section_backup_import
    settings_page.about -> R.string.settings_section_about
    settings_page.licenses -> R.string.settings_open_source
    settings_page.blocked_words -> R.string.parity_blocked_words
}

private val settings_search_bar_height = 52.dp
private val settings_search_field_shape = SquircleShape(26.dp)
private val settings_search_clear_size = 28.dp
private val blocked_word_row_min_height = 60.dp
private val blocked_word_action_shape = SquircleShape(10.dp)

private class settings_index_item(
    @StringRes val title: Int,
    val page: settings_page,
    val icon: ImageVector,
    val opens_blocked: Boolean = false,
)

private val settings_index: List<settings_index_item> = listOf(
    settings_index_item(R.string.settings_conversations_and_sending, settings_page.chats, TablerIcons.Message),
    settings_index_item(R.string.settings_default_app, settings_page.chats, TablerIcons.Message),
    settings_index_item(R.string.settings_default_sim, settings_page.chats, TablerIcons.DeviceMobile),
    settings_index_item(R.string.settings_send_on_enter, settings_page.chats, TablerIcons.Keyboard),
    settings_index_item(R.string.settings_undo_send, settings_page.chats, TablerIcons.ArrowBackUp),
    settings_index_item(R.string.settings_delivery_reports, settings_page.chats, TablerIcons.Checks),
    settings_index_item(R.string.settings_group_mms, settings_page.chats, TablerIcons.Users),
    settings_index_item(R.string.parity_simple_characters, settings_page.chats, TablerIcons.LetterCase),
    settings_index_item(R.string.settings_emoji_suggestions, settings_page.chats, TablerIcons.MoodSmile),
    settings_index_item(R.string.settings_confirm_delete, settings_page.chats, TablerIcons.Trash),
    settings_index_item(R.string.settings_keep_screen_on, settings_page.chats, TablerIcons.Bulb),
    settings_index_item(R.string.integ_conversation_sounds, settings_page.chats, TablerIcons.Volume),
    settings_index_item(R.string.channel_settings_show, settings_page.chats, TablerIcons.InfoCircle),
    settings_index_item(R.string.settings_section_swipe, settings_page.chats, TablerIcons.ArrowNarrowRight),
    settings_index_item(R.string.settings_confirm_swipe, settings_page.chats, TablerIcons.AlertTriangle),
    settings_index_item(R.string.settings_auto_download_wifi, settings_page.chats, TablerIcons.Wifi),
    settings_index_item(R.string.settings_auto_download_mobile, settings_page.chats, TablerIcons.AntennaBars5),
    settings_index_item(R.string.settings_section_notifications, settings_page.notifications, TablerIcons.Bell),
    settings_index_item(R.string.settings_notifications, settings_page.notifications, TablerIcons.Bell),
    settings_index_item(R.string.channel_messages, settings_page.notifications, TablerIcons.Message),
    settings_index_item(R.string.channel_otp, settings_page.notifications, TablerIcons.Key),
    settings_index_item(R.string.channel_silent, settings_page.notifications, TablerIcons.BellOff),
    settings_index_item(R.string.channel_failures, settings_page.notifications, TablerIcons.AlertTriangle),
    settings_index_item(R.string.settings_previews, settings_page.notifications, TablerIcons.Eye),
    settings_index_item(R.string.settings_otp_heads_up, settings_page.notifications, TablerIcons.ShieldLock),
    settings_index_item(R.string.settings_otp_auto_delete, settings_page.notifications, TablerIcons.Clock),
    settings_index_item(R.string.settings_section_privacy, settings_page.privacy, TablerIcons.ShieldLock),
    settings_index_item(R.string.settings_filter_unknown, settings_page.root, TablerIcons.Filter),
    settings_index_item(R.string.spam_blocked_list, settings_page.root, TablerIcons.Ban, opens_blocked = true),
    settings_index_item(R.string.parity_blocked_words, settings_page.blocked_words, TablerIcons.MessageOff),
    settings_index_item(R.string.settings_business_logos, settings_page.privacy, TablerIcons.BuildingStore),
    settings_index_item(R.string.settings_link_previews, settings_page.privacy, TablerIcons.Link),
    settings_index_item(R.string.settings_hide_contact_numbers, settings_page.privacy, TablerIcons.EyeOff),
    settings_index_item(R.string.settings_section_appearance, settings_page.appearance, TablerIcons.Palette),
    settings_index_item(R.string.settings_theme_mode, settings_page.appearance, TablerIcons.Sun),
    settings_index_item(R.string.settings_color_theme_section, settings_page.appearance, TablerIcons.Palette),
    settings_index_item(R.string.settings_high_contrast, settings_page.appearance, TablerIcons.Contrast),
    settings_index_item(R.string.parity_clock_format, settings_page.appearance, TablerIcons.Clock),
    settings_index_item(R.string.parity_date_format, settings_page.appearance, TablerIcons.Calendar),
    settings_index_item(R.string.settings_text_size, settings_page.text_size, TablerIcons.Typography),
    settings_index_item(R.string.settings_section_backup_import, settings_page.backup, TablerIcons.FileExport),
    settings_index_item(R.string.ui_settings_export, settings_page.backup, TablerIcons.FileExport),
    settings_index_item(R.string.ui_settings_import, settings_page.backup, TablerIcons.FileImport),
    settings_index_item(R.string.settings_section_about, settings_page.about, TablerIcons.InfoCircle),
    settings_index_item(R.string.settings_version, settings_page.about, TablerIcons.InfoCircle),
    settings_index_item(R.string.settings_source_code, settings_page.about, TablerIcons.BrandGithub),
    settings_index_item(R.string.settings_privacy_policy, settings_page.about, TablerIcons.Lock),
    settings_index_item(R.string.settings_open_source, settings_page.licenses, TablerIcons.FileCertificate),
    settings_index_item(R.string.settings_license, settings_page.about, TablerIcons.License),
)

private class oss_component(val name: String, @StringRes val license: Int, val url: String)

private val oss_components: List<oss_component> = listOf(
    oss_component("AndroidX", R.string.settings_license_apache, apache_url),
    oss_component("Jetpack Compose", R.string.settings_license_apache, apache_url),
    oss_component("Room", R.string.settings_license_apache, apache_url),
    oss_component("DataStore", R.string.settings_license_apache, apache_url),
    oss_component("WorkManager", R.string.settings_license_apache, apache_url),
    oss_component("Media3", R.string.settings_license_apache, apache_url),
    oss_component("Kotlin", R.string.settings_license_apache, apache_url),
    oss_component("kotlinx.coroutines", R.string.settings_license_apache, apache_url),
    oss_component("kotlinx.serialization", R.string.settings_license_apache, apache_url),
    oss_component("Coil", R.string.settings_license_apache, apache_url),
    oss_component("OkHttp", R.string.settings_license_apache, apache_url),
    oss_component("Compose Icons", R.string.settings_license_mit, "https://github.com/DevSrSouza/compose-icons/blob/master/LICENSE"),
    oss_component("Tabler Icons", R.string.settings_license_mit, "https://github.com/tabler/tabler-icons/blob/main/LICENSE"),
    oss_component("RustCrypto", R.string.settings_license_mit_apache, "https://github.com/RustCrypto"),
    oss_component("curve25519-dalek", R.string.settings_license_bsd, "https://github.com/dalek-cryptography/curve25519-dalek/blob/main/LICENSE"),
    oss_component("rand", R.string.settings_license_mit_apache, "https://github.com/rust-random/rand"),
    oss_component("zeroize", R.string.settings_license_mit_apache, "https://github.com/RustCrypto/utils"),
    oss_component("thiserror", R.string.settings_license_mit_apache, "https://github.com/dtolnay/thiserror"),
    oss_component("base64", R.string.settings_license_mit_apache, "https://github.com/marshallpierce/rust-base64"),
    oss_component("jni", R.string.settings_license_mit_apache, "https://github.com/jni-rs/jni-rs"),
    oss_component("Bouncy Castle", R.string.settings_license_mit, "https://www.bouncycastle.org/about/license/"),
    oss_component("Unicode CLDR", R.string.settings_license_unicode, "https://www.unicode.org/license.txt"),
    oss_component("Google Fonts", R.string.settings_license_ofl, "https://openfontlicense.org"),
)

@Composable
fun SettingsScreen(
    graph: SmsGraph,
    on_back: () -> Unit,
    account_section: @Composable () -> Unit = {},
    on_export: (String) -> Unit = {},
    on_import: () -> Unit = {},
    on_open_blocked: () -> Unit = {},
    backup_notice: String? = null,
    backup_was_import: Boolean = false,
    backup_busy: Boolean = false,
    initial_settings: AppSettingsState? = null,
) {
    val colors = local_aster_colors.current
    val reduce_motion = aster_reduce_motion()
    var page by rememberSaveable { mutableStateOf(settings_page.root) }
    var query by rememberSaveable { mutableStateOf("") }
    var search_open by rememberSaveable { mutableStateOf(false) }
    val root_scroll = rememberScrollState()
    val settings by graph.settings.state.collectAsStateWithLifecycle(initialValue = initial_settings ?: AppSettingsState.default)
    val role by graph.role.state.collectAsStateWithLifecycle()
    val request_role = rememberRoleRequester(graph)
    val guard = remember_tap_guard()
    RoleRefreshOnResume(graph)
    val parity_context = LocalContext.current
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { ParityPrefs.load(parity_context) } }
    var back_from by remember { mutableStateOf<settings_page?>(null) }
    var back_progress by remember { mutableFloatStateOf(0f) }
    var back_edge by remember { mutableIntStateOf(BackEventCompat.EDGE_LEFT) }
    BackHandler(enabled = page == settings_page.root && search_open) {
        search_open = false
        query = ""
    }
    PredictiveBackHandler(enabled = page != settings_page.root) { events ->
        val origin = page
        back_from = origin
        back_progress = 0f
        try {
            events.collect { event ->
                back_edge = event.swipeEdge
                back_progress = event.progress
            }
            if (page == origin) page = origin.parent()
        } catch (e: CancellationException) {
            back_progress = 0f
            back_from = null
            throw e
        }
    }

    AnimatedContent(
        targetState = page,
        modifier = Modifier
            .fillMaxSize()
            .drawBehind {
                drawRect(colors.bg_primary)
            },
        transitionSpec = {
            if (targetState.depth() > initialState.depth()) {
                aster_nav_enter(reduce_motion) togetherWith aster_nav_exit(reduce_motion)
            } else {
                (aster_nav_pop_enter(reduce_motion) togetherWith aster_nav_pop_exit(reduce_motion)).apply {
                    targetContentZIndex = -1f
                }
            }
        },
        label = "settings_page",
    ) { current ->
        val scroll = if (current == settings_page.root) root_scroll else rememberScrollState()
        val open: (settings_page) -> Unit = { target ->
            if (page == current) {
                back_from = null
                back_progress = 0f
                page = target
            }
        }
        if (current == settings_page.root && search_open) settings_search_page(
            query = query,
            on_query_change = { query = it },
            on_back = {
                search_open = false
                query = ""
            },
            on_open = { target ->
                search_open = false
                query = ""
                if (target.opens_blocked) on_open_blocked() else open(target.page)
            },
        ) else settings_page_scaffold(
            title = stringResource(current.title_res()),
            on_back = {
                if (page == current) {
                    if (current == settings_page.root) {
                        guard(on_back)
                    } else {
                        back_from = null
                        back_progress = 0f
                        page = current.parent()
                    }
                }
            },
            scroll = scroll,
            trailing = if (current == settings_page.root) {
                {
                    AsterIconButton(
                        icon = TablerIcons.Search,
                        content_description = stringResource(R.string.settings_search_placeholder),
                        onClick = { search_open = true },
                    )
                }
            } else {
                null
            },
            modifier = Modifier.graphicsLayer {
                if (!reduce_motion && current == back_from && back_progress > 0f) {
                    val progress = back_progress
                    val scale = 1f - settings_back_scale * progress
                    val direction = if (back_edge == BackEventCompat.EDGE_RIGHT) -1f else 1f
                    scaleX = scale
                    scaleY = scale
                    translationX = direction * settings_back_shift.toPx() * progress
                    shape = RoundedCornerShape(settings_back_corner * progress)
                    clip = true
                }
            },
        ) {
            when (current) {
                settings_page.root -> settings_root(
                    graph = graph,
                    on_open_blocked = on_open_blocked,
                    settings = settings,
                    is_default = role.is_default,
                    on_request_role = request_role,
                    account_section = account_section,
                    on_open = open,
                )
                settings_page.chats -> settings_chats(graph, settings, role.is_default)
                settings_page.notifications -> settings_notifications(graph, settings)
                settings_page.privacy -> settings_privacy(graph, settings)
                settings_page.appearance -> settings_appearance(graph, settings, open)
                settings_page.text_size -> settings_text_size(graph, settings)
                settings_page.backup -> settings_backup(role.is_default, request_role, on_export, on_import, backup_notice, backup_was_import, backup_busy)
                settings_page.about -> settings_about(open)
                settings_page.licenses -> settings_licenses()
                settings_page.blocked_words -> settings_blocked_words()
            }
        }
    }
}

@Composable
private fun settings_page_scaffold(
    title: String,
    on_back: () -> Unit,
    scroll: ScrollState,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = local_aster_colors.current
    Column(
        modifier
            .fillMaxSize()
            .background(colors.bg_primary)
            .systemBarsPadding()
            .displayCutoutPadding(),
    ) {
        AsterTopBar(
            title = title,
            on_back = on_back,
            trailing = trailing,
        )
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(scroll),
        ) {
            settings_content_column {
                content()
                Spacer(Modifier.height(AsterSpacing.xxxl))
            }
        }
    }
}

@Composable
private fun settings_root(
    graph: SmsGraph,
    on_open_blocked: () -> Unit,
    settings: AppSettingsState,
    is_default: Boolean,
    on_request_role: () -> Unit,
    account_section: @Composable () -> Unit,
    on_open: (settings_page) -> Unit,
) {
    settings_root_rows(graph, settings, is_default, on_request_role, account_section, on_open_blocked, on_open)
}

@Composable
private fun settings_search_page(
    query: String,
    on_query_change: (String) -> Unit,
    on_back: () -> Unit,
    on_open: (settings_index_item) -> Unit,
) {
    val colors = local_aster_colors.current
    val focus_requester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val focus_manager = LocalFocusManager.current
    val dismiss_and_back = {
        focus_manager.clearFocus(force = true)
        keyboard?.hide()
        on_back()
    }
    LaunchedEffect(Unit) {
        withFrameNanos {}
        if (query.isEmpty()) focus_requester.requestFocus()
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bg_primary)
            .systemBarsPadding()
            .displayCutoutPadding()
            .imePadding(),
    ) {
        settings_search_input_bar(
            query = query,
            on_query_change = on_query_change,
            on_back = dismiss_and_back,
            focus_requester = focus_requester,
        )
        AsterDivider()
        settings_search_results(
            query = query.trim(),
            on_open = { target ->
                focus_manager.clearFocus(force = true)
                keyboard?.hide()
                on_open(target)
            },
        )
    }
}

@Composable
private fun settings_search_input_bar(
    query: String,
    on_query_change: (String) -> Unit,
    on_back: () -> Unit,
    focus_requester: FocusRequester,
) {
    val colors = local_aster_colors.current
    val keyboard = LocalSoftwareKeyboardController.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AsterSpacing.sm)
            .padding(top = AsterSpacing.sm, bottom = AsterSpacing.xs)
            .height(settings_search_bar_height),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsterIconButton(
            icon = TablerIcons.ArrowLeft,
            auto_mirror = true,
            content_description = stringResource(R.string.action_back),
            onClick = on_back,
        )
        Row(
            modifier = Modifier
                .weight(1f)
                .height(settings_search_bar_height)
                .padding(horizontal = AsterSpacing.sm)
                .clip(settings_search_field_shape)
                .background(search_field_bg_color(colors))
                .padding(horizontal = AsterSpacing.lg),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (query.isNotEmpty()) {
                Spacer(Modifier.width(settings_search_clear_size + AsterSpacing.sm))
            }
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                if (query.isEmpty()) {
                    Text(
                        text = stringResource(R.string.settings_search_placeholder),
                        color = colors.text_muted,
                        fontSize = 16.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = on_query_change,
                    singleLine = true,
                    textStyle = TextStyle(
                        color = colors.text_primary,
                        fontSize = 16.sp,
                        textAlign = TextAlign.Center,
                    ),
                    cursorBrush = SolidColor(colors.accent_blue),
                    keyboardOptions = KeyboardOptions(
                        autoCorrectEnabled = false,
                        imeAction = ImeAction.Search,
                    ),
                    keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focus_requester),
                )
            }
            if (query.isNotEmpty()) {
                Spacer(Modifier.width(AsterSpacing.sm))
                Box(
                    modifier = Modifier
                        .size(settings_search_clear_size)
                        .clip(CircleShape)
                        .clickable(role = Role.Button) { on_query_change("") },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = TablerIcons.X,
                        contentDescription = stringResource(R.string.settings_search_clear),
                        tint = colors.text_secondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun settings_search_message(text: String) {
    val colors = local_aster_colors.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(AsterSpacing.xxl),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = TablerIcons.Search,
                contentDescription = null,
                tint = colors.text_muted,
                modifier = Modifier.size(40.dp),
            )
            Spacer(Modifier.height(AsterSpacing.md))
            Text(
                text = text,
                color = colors.text_muted,
                fontSize = 15.sp,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun settings_search_results(query: String, on_open: (settings_index_item) -> Unit) {
    val colors = local_aster_colors.current
    val resources = LocalContext.current.resources
    val configuration = LocalConfiguration.current
    val entries = remember(configuration) {
        settings_index.map { item -> Triple(item, resources.getString(item.title), resources.getString(item.page.title_res())) }
    }
    if (query.isEmpty()) {
        settings_search_message(stringResource(R.string.settings_search_hint))
        return
    }
    val matches = remember(query, entries) {
        entries.filter { (_, title, section) ->
            title.contains(query, ignoreCase = true) || section.contains(query, ignoreCase = true)
        }
    }
    if (matches.isEmpty()) {
        settings_search_message(stringResource(R.string.settings_search_empty))
        return
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
    ) {
        settings_content_column {
            Text(
                text = pluralStringResource(R.plurals.settings_search_results_count, matches.size, matches.size),
                color = colors.text_muted,
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = AsterSpacing.lg, vertical = AsterSpacing.sm),
            )
            Spacer(Modifier.height(AsterSpacing.sm))
            settings_panel(
                rows = matches.map<Triple<settings_index_item, String, String>, @Composable () -> Unit> { (item, title, section) ->
                    {
                        key(item.title, item.page) {
                            settings_panel_row(
                                title = title,
                                subtitle = section.takeIf { item.page != settings_page.root && title != section },
                                icon = item.icon,
                                on_click = { on_open(item) },
                                show_chevron = false,
                            )
                        }
                    }
                },
            )
            Spacer(Modifier.height(AsterSpacing.lg))
        }
    }
}

@Composable
private fun settings_root_rows(
    graph: SmsGraph,
    settings: AppSettingsState,
    is_default: Boolean,
    on_request_role: () -> Unit,
    account_section: @Composable () -> Unit,
    on_open_blocked: () -> Unit,
    on_open: (settings_page) -> Unit,
) {
    val context = LocalContext.current
    val guard = remember_tap_guard()
    val scope = graph.scope
    Spacer(Modifier.height(AsterSpacing.md))
    CompositionLocalProvider(local_settings_account_slot provides settings_account_slot.header) { account_section() }
    if (!is_default) {
        settings_section_label(stringResource(R.string.settings_section_setup))
        default_app_call_to_action(on_request = on_request_role)
    }

    val show_app_language = remember { app_language_supported(context) }
    settings_section_label(stringResource(R.string.settings_section_general))
    settings_panel(
        rows = buildList<@Composable () -> Unit> {
            add {
                settings_panel_row(
                    title = stringResource(R.string.settings_section_appearance),
                    icon = TablerIcons.Palette,
                    on_click = { guard { on_open(settings_page.appearance) } },
                )
            }
            if (show_app_language) {
                add {
                    settings_panel_row(
                        title = stringResource(R.string.settings_app_language),
                        icon = TablerIcons.Language,
                        on_click = { guard { open_app_language_settings(context) } },
                    )
                }
            }
        },
    )
    Spacer(Modifier.height(settings_card_gap))

    settings_section_label(stringResource(R.string.settings_section_messages))
    settings_panel(
        rows = listOf<@Composable () -> Unit>(
            {
                settings_panel_row(
                    title = stringResource(R.string.settings_section_notifications),
                    icon = TablerIcons.Bell,
                    on_click = { guard { on_open(settings_page.notifications) } },
                )
            },
            {
                settings_panel_row(
                    title = stringResource(R.string.settings_conversations_and_sending),
                    icon = TablerIcons.Message,
                    on_click = { guard { on_open(settings_page.chats) } },
                )
            },
        ),
    )
    Spacer(Modifier.height(settings_card_gap))

    settings_section_label(stringResource(R.string.settings_section_privacy_security))
    settings_panel(
        rows = listOf<@Composable () -> Unit>(
            {
                settings_panel_row(
                    title = stringResource(R.string.settings_section_privacy),
                    icon = TablerIcons.ShieldLock,
                    on_click = { guard { on_open(settings_page.privacy) } },
                )
            },
        ),
    )
    CompositionLocalProvider(local_settings_account_slot provides settings_account_slot.security) { account_section() }
    Spacer(Modifier.height(settings_card_gap))

    settings_section_label(stringResource(R.string.settings_section_blocked_spam))
    settings_panel(
        rows = listOf<@Composable () -> Unit>(
            {
                settings_toggle_row(
                    title = stringResource(R.string.settings_filter_unknown),
                    subtitle = stringResource(R.string.settings_filter_unknown_body),
                    icon = TablerIcons.Filter,
                    show_icon = true,
                    checked = settings.filter_unknown,
                    on_checked_change = { scope.launch { graph.settings.set_filter_unknown(it) } },
                )
            },
            {
                settings_panel_row(
                    title = stringResource(R.string.spam_blocked_list),
                    icon = TablerIcons.Ban,
                    on_click = { guard(on_open_blocked) },
                )
            },
            {
                settings_panel_row(
                    title = stringResource(R.string.parity_blocked_words),
                    icon = TablerIcons.MessageOff,
                    on_click = { guard { on_open(settings_page.blocked_words) } },
                )
            },
        ),
    )
    Spacer(Modifier.height(settings_card_gap))

    settings_section_label(stringResource(R.string.settings_section_backup_data))
    settings_panel(
        rows = listOf<@Composable () -> Unit>(
            {
                settings_panel_row(
                    title = stringResource(R.string.settings_section_backup_import),
                    icon = TablerIcons.FileExport,
                    on_click = { guard { on_open(settings_page.backup) } },
                )
            },
        ),
    )
    Spacer(Modifier.height(settings_card_gap))

    settings_section_label(stringResource(R.string.settings_section_about))
    settings_panel(
        rows = listOf<@Composable () -> Unit>(
            {
                settings_panel_row(
                    title = stringResource(R.string.settings_about_app),
                    icon = TablerIcons.InfoCircle,
                    on_click = { guard { on_open(settings_page.about) } },
                )
            },
        ),
    )
    Spacer(Modifier.height(settings_card_gap))

    CompositionLocalProvider(local_settings_account_slot provides settings_account_slot.account) { account_section() }
    Spacer(Modifier.height(AsterSpacing.xxl))
}

@Composable
private fun date_format_options(): List<Pair<DateFormatChoice, String>> {
    val locale = LocalConfiguration.current.locales[0]
    val system_label = stringResource(R.string.parity_clock_system)
    return remember(locale, system_label) {
        val today = LocalDate.now()
        DateFormatChoice.entries.map { choice ->
            choice to (choice.pattern?.let { DateTimeFormatter.ofPattern(it, locale).format(today) } ?: system_label)
        }
    }
}

@Composable
private fun mms_threshold_options(): List<Pair<Int, String>> = SendPrefs.mms_threshold_choices.map { value ->
    value to when (value) {
        MmsConversion.threshold_carrier -> stringResource(R.string.send_setting_auto_mms_carrier)
        MmsConversion.threshold_never -> stringResource(R.string.send_setting_auto_mms_never)
        else -> pluralStringResource(R.plurals.send_setting_auto_mms_after, value, value)
    }
}

@Composable
private fun settings_chats(graph: SmsGraph, settings: AppSettingsState, is_default: Boolean) {
    val context = LocalContext.current
    val scope = graph.scope
    val guard = remember_tap_guard()
    val sims = remember(is_default) { active_sims(graph) }
    val sim_options = listOf(-1 to stringResource(R.string.settings_default_sim_ask)) + sims
    val swipe_options = swipe_options()
    val send_prefs = remember { SendPrefs(context.applicationContext) }
    val send_state by send_prefs.state.collectAsStateWithLifecycle(SendPrefsState())
    val conversation_sounds by AsterFeedback.conversation_sounds.collectAsStateWithLifecycle()
    val channel = remember { AsterChannel.get(context) }
    val channel_state by channel.state.collectAsStateWithLifecycle(channel.last_state ?: ChannelState.initial)
    val simple_characters_on by ParityPrefs.simple_characters_enabled.collectAsStateWithLifecycle()
    val character_counter_on by ParityPrefs.character_counter_enabled.collectAsStateWithLifecycle()
    if (is_default || sims.size > 1) {
        settings_section_label(stringResource(R.string.settings_section_setup))
        settings_panel(
            rows = buildList<@Composable () -> Unit> {
                if (is_default) {
                    add {
                        settings_panel_row(
                            title = stringResource(R.string.settings_default_app),
                            subtitle = stringResource(R.string.settings_default_app_on),
                            icon = TablerIcons.Message,
                            on_click = { guard { start_safely(context, Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)) } },
                        )
                    }
                }
                if (sims.size > 1) {
                    add {
                        settings_choice_row(
                            title = stringResource(R.string.settings_default_sim),
                            options = sim_options,
                            selected = settings.default_sub_id,
                            on_select = { scope.launch { graph.settings.set_default_sub_id(it) } },
                            icon = TablerIcons.DeviceMobile,
                        )
                    }
                }
            },
        )
    }
    settings_section_label(stringResource(R.string.settings_section_sending))
    settings_panel(
        rows = listOf<@Composable () -> Unit>(
            {
                settings_toggle_row(
                    title = stringResource(R.string.settings_send_on_enter),
                    subtitle = stringResource(R.string.settings_send_on_enter_body),
                    icon = TablerIcons.Keyboard,
                    checked = settings.send_on_enter,
                    on_checked_change = { scope.launch { graph.settings.set_send_on_enter(it) } },
                )
            },
            {
                settings_toggle_row(
                    title = stringResource(R.string.settings_undo_send),
                    subtitle = stringResource(R.string.settings_undo_send_body),
                    icon = TablerIcons.ArrowBackUp,
                    checked = send_state.undo_send,
                    on_checked_change = { scope.launch { send_prefs.set_undo_send(it) } },
                )
            },
            {
                settings_toggle_row(
                    title = stringResource(R.string.settings_delivery_reports),
                    subtitle = stringResource(R.string.settings_delivery_reports_body),
                    icon = TablerIcons.Checks,
                    checked = settings.delivery_reports,
                    on_checked_change = { scope.launch { graph.settings.set_delivery_reports(it) } },
                )
            },
            {
                settings_toggle_row(
                    title = stringResource(R.string.settings_group_mms),
                    subtitle = stringResource(R.string.settings_group_mms_body),
                    icon = TablerIcons.Users,
                    checked = settings.group_mms,
                    on_checked_change = { scope.launch { graph.settings.set_group_mms(it) } },
                )
            },
            {
                settings_choice_row(
                    title = stringResource(R.string.send_setting_auto_mms),
                    options = mms_threshold_options(),
                    selected = send_state.mms_threshold,
                    on_select = { scope.launch { send_prefs.set_mms_threshold(it) } },
                    icon = TablerIcons.Photo,
                )
            },
            {
                settings_toggle_row(
                    title = stringResource(R.string.parity_simple_characters),
                    subtitle = stringResource(R.string.parity_simple_characters_body),
                    icon = TablerIcons.LetterCase,
                    checked = simple_characters_on,
                    on_checked_change = { value -> scope.launch(Dispatchers.IO) { ParityPrefs.set_simple_characters(context, value) } },
                )
            },
            {
                settings_toggle_row(
                    title = stringResource(R.string.parity_character_counter),
                    subtitle = stringResource(R.string.parity_character_counter_body),
                    icon = TablerIcons.Hash,
                    checked = character_counter_on,
                    on_checked_change = { value -> scope.launch(Dispatchers.IO) { ParityPrefs.set_character_counter(context, value) } },
                )
            },
        ),
    )
    settings_section_label(stringResource(R.string.settings_section_conversations))
    settings_panel(
        rows = listOf<@Composable () -> Unit>(
            {
                settings_toggle_row(
                    title = stringResource(R.string.settings_emoji_suggestions),
                    subtitle = stringResource(R.string.settings_emoji_suggestions_body),
                    icon = TablerIcons.MoodSmile,
                    checked = settings.emoji_suggestions,
                    on_checked_change = { scope.launch { graph.settings.set_emoji_suggestions(it) } },
                )
            },
            {
                settings_toggle_row(
                    title = stringResource(R.string.settings_confirm_delete),
                    subtitle = stringResource(R.string.settings_confirm_delete_body),
                    icon = TablerIcons.Trash,
                    checked = settings.confirm_delete,
                    on_checked_change = { scope.launch { graph.settings.set_confirm_delete(it) } },
                )
            },
            { local_recycle_toggle_row() },
            { local_recycle_open_row(graph) },
            { local_keep_archived_row() },
            {
                settings_toggle_row(
                    title = stringResource(R.string.settings_keep_screen_on),
                    subtitle = stringResource(R.string.settings_keep_screen_on_body),
                    icon = TablerIcons.Bulb,
                    checked = settings.keep_screen_on,
                    on_checked_change = { scope.launch { graph.settings.set_keep_screen_on(it) } },
                )
            },
            {
                settings_toggle_row(
                    title = stringResource(R.string.integ_conversation_sounds),
                    subtitle = stringResource(R.string.integ_conversation_sounds_body),
                    icon = TablerIcons.Volume,
                    checked = conversation_sounds,
                    on_checked_change = { AsterFeedback.set_conversation_sounds(it) },
                )
            },
            {
                settings_toggle_row(
                    title = stringResource(R.string.channel_settings_show),
                    subtitle = stringResource(R.string.channel_settings_show_desc),
                    icon = TablerIcons.InfoCircle,
                    checked = !channel_state.hidden,
                    on_checked_change = { checked -> scope.launch { channel.set_hidden(!checked) } },
                )
            },
        ),
    )
    settings_section_label(stringResource(R.string.settings_section_swipe))
    settings_panel(
        rows = listOf<@Composable () -> Unit>(
            {
                settings_choice_row(
                    title = stringResource(R.string.settings_swipe_right),
                    options = swipe_options,
                    selected = settings.swipe_right_action,
                    on_select = { scope.launch { graph.settings.set_swipe_right_action(it) } },
                    icon = TablerIcons.ArrowNarrowRight,
                )
            },
            {
                settings_choice_row(
                    title = stringResource(R.string.settings_swipe_left),
                    options = swipe_options,
                    selected = settings.swipe_left_action,
                    on_select = { scope.launch { graph.settings.set_swipe_left_action(it) } },
                    icon = TablerIcons.ArrowNarrowLeft,
                )
            },
            {
                settings_toggle_row(
                    title = stringResource(R.string.settings_confirm_swipe),
                    subtitle = stringResource(R.string.settings_confirm_swipe_body),
                    icon = TablerIcons.AlertTriangle,
                    checked = settings.confirm_swipe,
                    on_checked_change = { scope.launch { graph.settings.set_confirm_swipe(it) } },
                )
            },
        ),
    )
    settings_section_label(stringResource(R.string.settings_section_media))
    settings_panel(
        rows = listOf<@Composable () -> Unit>(
            {
                settings_toggle_row(
                    title = stringResource(R.string.settings_auto_download_wifi),
                    subtitle = stringResource(R.string.settings_auto_download_wifi_body),
                    icon = TablerIcons.Wifi,
                    checked = settings.auto_download_mms,
                    on_checked_change = { scope.launch { graph.settings.set_auto_download_mms(it) } },
                )
            },
            {
                settings_toggle_row(
                    title = stringResource(R.string.settings_auto_download_mobile),
                    subtitle = stringResource(R.string.settings_auto_download_mobile_body),
                    icon = TablerIcons.AntennaBars5,
                    checked = settings.auto_download_mms_mobile,
                    on_checked_change = { scope.launch { graph.settings.set_auto_download_mms_mobile(it) } },
                )
            },
            { local_photo_size_row() },
        ),
    )
}

@Composable
private fun settings_notifications(graph: SmsGraph, settings: AppSettingsState) {
    val context = LocalContext.current
    val scope = graph.scope
    val guard = remember_tap_guard()
    val otp_auto_delete by graph.message_prefs.auto_delete_otp.collectAsStateWithLifecycle()
    settings_section_label(stringResource(R.string.settings_section_alerts))
    settings_panel(
        rows = listOf<@Composable () -> Unit>(
            {
                settings_panel_row(
                    title = stringResource(R.string.settings_notifications),
                    subtitle = stringResource(R.string.settings_notifications_body),
                    icon = TablerIcons.Bell,
                    on_click = { guard { open_notification_settings(context) } },
                )
            },
        ),
    )
    settings_section_label(stringResource(R.string.settings_section_categories))
    settings_panel(
        rows = listOf(
            Triple(NotificationChannels.messages, R.string.channel_messages to R.string.channel_messages_description, TablerIcons.Message),
            Triple(NotificationChannels.otp, R.string.channel_otp to R.string.channel_otp_description, TablerIcons.Key),
            Triple(NotificationChannels.silent, R.string.channel_silent to R.string.channel_silent_description, TablerIcons.BellOff),
            Triple(NotificationChannels.failures, R.string.channel_failures to R.string.channel_failures_description, TablerIcons.AlertTriangle),
        ).map<Triple<String, Pair<Int, Int>, ImageVector>, @Composable () -> Unit> { (channel, labels, icon) ->
            {
                settings_panel_row(
                    title = stringResource(labels.first),
                    subtitle = stringResource(labels.second),
                    icon = icon,
                    on_click = { guard { open_channel_settings(context, channel) } },
                )
            }
        },
    )
    settings_footnote(stringResource(R.string.settings_categories_footnote))
    settings_section_label(stringResource(R.string.settings_section_privacy))
    settings_panel(
        rows = listOf<@Composable () -> Unit>(
            {
                settings_toggle_row(
                    title = stringResource(R.string.settings_previews),
                    subtitle = stringResource(R.string.settings_previews_body),
                    icon = TablerIcons.Eye,
                    checked = settings.show_previews,
                    on_checked_change = {
                        scope.launch { graph.settings.set_show_previews(it) }
                    },
                )
            },
            { local_lock_screen_row(graph) },
        ),
    )
    settings_section_label(stringResource(R.string.settings_section_codes))
    settings_panel(
        rows = listOf<@Composable () -> Unit>(
            {
                settings_toggle_row(
                    title = stringResource(R.string.settings_otp_heads_up),
                    subtitle = stringResource(R.string.settings_otp_heads_up_body),
                    icon = TablerIcons.ShieldLock,
                    checked = settings.otp_heads_up,
                    on_checked_change = { scope.launch { graph.settings.set_otp_heads_up(it) } },
                )
            },
            {
                settings_toggle_row(
                    title = stringResource(R.string.settings_otp_auto_delete),
                    subtitle = stringResource(R.string.settings_otp_auto_delete_body),
                    icon = TablerIcons.Clock,
                    checked = otp_auto_delete,
                    on_checked_change = { graph.message_prefs.set_auto_delete_otp(it) },
                )
            },
        ),
    )
}

@Composable
private fun settings_privacy(graph: SmsGraph, settings: AppSettingsState) {
    val scope = graph.scope
    settings_section_label(stringResource(R.string.settings_section_contacts))
    settings_panel(
        rows = listOf<@Composable () -> Unit>(
            {
                settings_toggle_row(
                    title = stringResource(R.string.settings_hide_contact_numbers),
                    subtitle = stringResource(R.string.settings_hide_contact_numbers_body),
                    icon = TablerIcons.EyeOff,
                    checked = settings.hide_contact_numbers,
                    on_checked_change = { scope.launch { graph.settings.set_hide_contact_numbers(it) } },
                )
            },
        ),
    )
    settings_section_label(stringResource(R.string.settings_section_businesses))
    settings_panel(
        rows = listOf<@Composable () -> Unit>(
            {
                settings_toggle_row(
                    title = stringResource(R.string.settings_business_logos),
                    subtitle = stringResource(R.string.settings_business_logos_body),
                    icon = TablerIcons.BuildingStore,
                    checked = settings.business_logos,
                    on_checked_change = { scope.launch { graph.brand_logos.set_enabled(it) } },
                )
            },
        ),
    )
    settings_footnote(stringResource(R.string.settings_business_logos_footnote))
    settings_section_label(stringResource(R.string.settings_section_links))
    settings_panel(
        rows = listOf<@Composable () -> Unit>(
            {
                settings_toggle_row(
                    title = stringResource(R.string.settings_link_previews),
                    subtitle = stringResource(R.string.settings_link_previews_body),
                    icon = TablerIcons.Link,
                    checked = settings.link_previews,
                    on_checked_change = { scope.launch { graph.settings.set_link_previews(it) } },
                )
            },
        ),
    )
    settings_footnote(stringResource(R.string.settings_link_previews_footnote))
}

@Composable
private fun settings_appearance(graph: SmsGraph, settings: AppSettingsState, on_open: (settings_page) -> Unit) {
    val scope = graph.scope
    val context = LocalContext.current
    val clock_format by ParityPrefs.clock_format.collectAsStateWithLifecycle()
    val clock_options = listOf(
        ClockFormatChoice.system to stringResource(R.string.parity_clock_system),
        ClockFormatChoice.h12 to stringResource(R.string.parity_clock_12),
        ClockFormatChoice.h24 to stringResource(R.string.parity_clock_24),
    )
    val date_format by ParityPrefs.date_format.collectAsStateWithLifecycle()
    val date_options = date_format_options()
    Spacer(Modifier.height(AsterSpacing.md))
    settings_theme_picker(
        theme_mode = settings.theme_mode,
        color_theme_key = settings.color_theme,
        on_select_mode = { mode ->
            scope.launch {
                graph.settings.set_theme_mode(mode)
                graph.settings.set_color_theme(ColorThemeId.default.name)
            }
        },
        on_select_color_theme = { id ->
            scope.launch {
                graph.settings.set_color_theme(id.name)
                if (AsterColorThemes.is_dark_only(id)) graph.settings.set_theme_mode(ThemeModeChoice.dark)
            }
        },
    )

    Spacer(Modifier.height(AsterSpacing.xxl))
    settings_section_label(stringResource(R.string.parity_clock_format))
    settings_panel(
        rows = clock_options.map<Pair<ClockFormatChoice, String>, @Composable () -> Unit> { (value, label) ->
            {
                settings_theme_option_row(
                    title = label,
                    selected = clock_format == value,
                    on_click = { scope.launch(Dispatchers.IO) { ParityPrefs.set_clock_format(context, value) } },
                )
            }
        },
    )

    Spacer(Modifier.height(AsterSpacing.xxl))
    settings_section_label(stringResource(R.string.settings_section_display))
    settings_panel(
        rows = listOf<@Composable () -> Unit>(
            {
                settings_toggle_row(
                    title = stringResource(R.string.settings_high_contrast),
                    subtitle = stringResource(R.string.settings_high_contrast_body),
                    icon = TablerIcons.Contrast,
                    checked = settings.high_contrast,
                    on_checked_change = { scope.launch { graph.settings.set_high_contrast(it) } },
                )
            },
            {
                settings_choice_row(
                    title = stringResource(R.string.parity_date_format),
                    options = date_options,
                    selected = date_format,
                    on_select = { value -> scope.launch(Dispatchers.IO) { ParityPrefs.set_date_format(context, value) } },
                    icon = TablerIcons.Calendar,
                )
            },
            {
                settings_panel_row(
                    title = stringResource(R.string.settings_text_size),
                    icon = TablerIcons.Typography,
                    on_click = { on_open(settings_page.text_size) },
                    trailing = { settings_trailing_text(stringResource(text_size_label(settings.bubble_text_size))) },
                )
            },
        ),
    )
    Spacer(Modifier.height(AsterSpacing.xxl))
}

@Composable
private fun settings_text_size(graph: SmsGraph, settings: AppSettingsState) {
    val scope = graph.scope
    val sizes = BubbleTextSize.entries
    var index by remember(settings.bubble_text_size) { mutableIntStateOf(sizes.indexOf(settings.bubble_text_size).coerceAtLeast(0)) }
    val selected = sizes[index]
    settings_text_size_preview(scale = selected.scale)
    Spacer(Modifier.height(AsterSpacing.md))
    settings_step_slider(
        count = sizes.size,
        index = index,
        on_index_change = { next ->
            index = next
            scope.launch { graph.settings.set_bubble_text_size(sizes[next]) }
        },
        label = stringResource(R.string.settings_text_size_slider),
        value_label = stringResource(text_size_label(selected)),
    )
    settings_footnote(stringResource(R.string.settings_text_size_footnote))
}

@Composable
private fun settings_backup(
    is_default: Boolean,
    on_request_role: () -> Unit,
    on_export: (String) -> Unit,
    on_import: () -> Unit,
    backup_notice: String?,
    backup_was_import: Boolean,
    backup_busy: Boolean,
) {
    var export_menu_open by remember { mutableStateOf(false) }
    val guard = remember_tap_guard()
    Spacer(Modifier.height(AsterSpacing.lg))
    settings_panel(
        rows = buildList<@Composable () -> Unit> {
            if (!is_default) {
                add {
                    settings_panel_row(
                        title = stringResource(R.string.backup_import_current_app),
                        subtitle = stringResource(R.string.backup_import_current_app_body),
                        icon = TablerIcons.MessageCircle,
                        on_click = { guard(on_request_role) },
                    )
                }
            }
            add {
                Box {
                    settings_panel_row(
                        title = stringResource(R.string.ui_settings_export),
                        subtitle = if (backup_busy) {
                            stringResource(R.string.backup_running)
                        } else {
                            stringResource(R.string.ui_settings_export_body)
                        },
                        icon = TablerIcons.FileExport,
                        enabled = !backup_busy,
                        on_click = { export_menu_open = true },
                    )
                    messages_menu(
                        expanded = export_menu_open,
                        on_dismiss = { export_menu_open = false },
                        offset = DpOffset(settings_text_inset, 0.dp),
                    ) {
                        aster_menu_item(
                            label = stringResource(R.string.backup_export_encrypted),
                            icon = TablerIcons.Lock,
                            on_click = {
                                export_menu_open = false
                                guard { on_export("encrypted") }
                            },
                        )
                        aster_menu_item(
                            label = stringResource(R.string.ui_export_json),
                            icon = TablerIcons.FileText,
                            on_click = {
                                export_menu_open = false
                                guard { on_export("json") }
                            },
                        )
                        aster_menu_item(
                            label = stringResource(R.string.ui_export_xml),
                            icon = TablerIcons.FileText,
                            on_click = {
                                export_menu_open = false
                                guard { on_export("xml") }
                            },
                        )
                    }
                }
            }
            add {
                settings_panel_row(
                    title = stringResource(R.string.ui_settings_import),
                    subtitle = when {
                        !is_default -> stringResource(R.string.backup_not_default)
                        backup_busy -> stringResource(R.string.backup_running)
                        else -> stringResource(R.string.ui_settings_import_body)
                    },
                    icon = TablerIcons.FileImport,
                    enabled = is_default && !backup_busy,
                    on_click = { guard(on_import) },
                )
            }
            if (backup_notice != null) {
                add {
                    val backup_did_fail = backup_notice == stringResource(R.string.backup_failed)
                    settings_panel_row(
                        title = if (backup_did_fail) backup_notice else stringResource(if (backup_was_import) R.string.wire_import_done else R.string.wire_backup_done),
                        subtitle = if (backup_did_fail) null else backup_notice,
                        icon = if (backup_did_fail) TablerIcons.AlertTriangle else TablerIcons.Check,
                    )
                }
            }
        },
    )
}

@Composable
private fun settings_about(on_open: (settings_page) -> Unit) {
    val context = LocalContext.current
    val version = remember { app_version(context) }
    val guard = remember_tap_guard()
    Spacer(Modifier.height(AsterSpacing.lg))
    settings_panel(
        rows = listOf<@Composable () -> Unit>(
            {
                settings_panel_row(
                    title = stringResource(R.string.settings_version),
                    subtitle = stringResource(R.string.settings_version_body),
                    icon = TablerIcons.InfoCircle,
                    trailing = { settings_trailing_text(version) },
                )
            },
            {
                settings_panel_row(
                    title = stringResource(R.string.settings_source_code),
                    subtitle = stringResource(R.string.settings_source_code_body),
                    icon = TablerIcons.BrandGithub,
                    on_click = { guard { open_url(context, source_url) } },
                    show_chevron = false,
                    trailing = { external_mark() },
                )
            },
            {
                settings_panel_row(
                    title = stringResource(R.string.settings_privacy_policy),
                    subtitle = stringResource(R.string.settings_privacy_policy_body),
                    icon = TablerIcons.Lock,
                    on_click = { guard { open_url(context, privacy_url) } },
                    show_chevron = false,
                    trailing = { external_mark() },
                )
            },
        ),
    )
    settings_section_label(stringResource(R.string.settings_section_legal))
    settings_panel(
        rows = listOf<@Composable () -> Unit>(
            {
                settings_panel_row(
                    title = stringResource(R.string.settings_open_source),
                    subtitle = stringResource(R.string.settings_open_source_body),
                    icon = TablerIcons.FileCertificate,
                    on_click = { on_open(settings_page.licenses) },
                )
            },
            {
                settings_panel_row(
                    title = stringResource(R.string.settings_license),
                    subtitle = stringResource(R.string.settings_license_body),
                    icon = TablerIcons.License,
                    on_click = { guard { open_url(context, license_url) } },
                    show_chevron = false,
                    trailing = { external_mark() },
                )
            },
        ),
    )
}

@Composable
private fun settings_blocked_words() {
    val context = LocalContext.current
    val colors = local_aster_colors.current
    val scope = rememberCoroutineScope()
    val words by ParityPrefs.blocked_keywords.collectAsStateWithLifecycle()
    var draft by rememberSaveable { mutableStateOf("") }
    var duplicate by remember { mutableStateOf(false) }
    val cleaned = keyword_matcher.clean(draft)
    val can_add = cleaned != null && words.size < keyword_matcher.max_keywords
    val add_label = stringResource(R.string.parity_blocked_words_add)
    val submit = {
        val value = draft
        if (keyword_matcher.clean(value) != null) {
            scope.launch {
                val added = withContext(Dispatchers.IO) { ParityPrefs.add_keyword(context, value) }
                if (added) draft = "" else duplicate = true
            }
        }
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AsterSpacing.lg)
            .padding(top = AsterSpacing.lg),
    ) {
        Text(
            text = stringResource(R.string.parity_blocked_words_footnote),
            color = colors.text_tertiary,
            fontSize = 13.sp,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(AsterSpacing.md))
        AsterTextField(
            value = draft,
            onValueChange = {
                draft = it.take(keyword_matcher.max_length)
                duplicate = false
            },
            placeholder = stringResource(R.string.parity_blocked_words_placeholder),
            error_text = if (duplicate) stringResource(R.string.parity_blocked_words_duplicate) else null,
            keyboard_options = KeyboardOptions(imeAction = ImeAction.Done),
            keyboard_actions = KeyboardActions(onDone = { if (can_add) submit() }),
            leading_icon = {
                Icon(
                    imageVector = TablerIcons.MessageOff,
                    contentDescription = null,
                    tint = colors.text_tertiary,
                    modifier = Modifier.size(18.dp),
                )
            },
            trailing_icon = {
                Icon(
                    imageVector = TablerIcons.Plus,
                    contentDescription = add_label,
                    tint = if (can_add) colors.accent_blue else colors.text_muted,
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .clickable(enabled = can_add, role = Role.Button) { submit() }
                        .padding(4.dp),
                )
            },
            modifier = Modifier.fillMaxWidth(),
        )
    }
    if (words.isEmpty()) {
        Spacer(Modifier.height(AsterSpacing.lg))
        settings_panel(
            rows = listOf<@Composable () -> Unit>(
                {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = AsterSpacing.lg, vertical = AsterSpacing.xl),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(
                            imageVector = TablerIcons.MessageOff,
                            contentDescription = null,
                            tint = colors.text_tertiary,
                            modifier = Modifier.size(26.dp),
                        )
                        Spacer(Modifier.height(AsterSpacing.md))
                        Text(
                            text = stringResource(R.string.parity_blocked_words_empty),
                            color = colors.text_primary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(AsterSpacing.xs))
                        Text(
                            text = stringResource(R.string.parity_blocked_words_body),
                            color = colors.text_tertiary,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center,
                        )
                    }
                },
            ),
        )
    } else {
        Spacer(Modifier.height(AsterSpacing.md))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AsterSpacing.lg + AsterSpacing.md, vertical = AsterSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.parity_blocked_words).uppercase(),
                color = colors.text_tertiary,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.8.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(AsterSpacing.sm))
            Text(
                text = words.size.toString(),
                color = colors.text_tertiary,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
        settings_panel(
            rows = words.map<String, @Composable () -> Unit> { word ->
                {
                    key(word) {
                        blocked_word_row(
                            word = word,
                            on_remove = { scope.launch(Dispatchers.IO) { ParityPrefs.remove_keyword(context, word) } },
                        )
                    }
                }
            },
        )
    }
}

@Composable
private fun blocked_word_row(word: String, on_remove: () -> Unit) {
    val colors = local_aster_colors.current
    val remove_description = stringResource(R.string.parity_blocked_words_remove, word)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = blocked_word_row_min_height)
            .padding(horizontal = AsterSpacing.md, vertical = AsterSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = TablerIcons.MessageOff,
            contentDescription = null,
            tint = colors.text_tertiary,
            modifier = Modifier
                .size(34.dp)
                .padding(6.dp),
        )
        Text(
            text = word,
            color = colors.text_primary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(start = AsterSpacing.md, end = AsterSpacing.sm),
        )
        Text(
            text = stringResource(R.string.spam_pattern_remove),
            color = colors.danger,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier
                .clip(blocked_word_action_shape)
                .clickable(role = Role.Button, onClick = on_remove)
                .semantics { contentDescription = remove_description }
                .padding(horizontal = AsterSpacing.sm, vertical = AsterSpacing.xs),
        )
    }
}

@Composable
private fun settings_licenses() {
    val context = LocalContext.current
    val guard = remember_tap_guard()
    settings_footnote(stringResource(R.string.settings_open_source_footnote))
    Spacer(Modifier.height(AsterSpacing.md))
    settings_panel(
        rows = oss_components.map<oss_component, @Composable () -> Unit> { component ->
            {
                key(component.name) {
                    settings_panel_row(
                        title = component.name,
                        subtitle = stringResource(component.license),
                        on_click = { guard { open_url(context, component.url) } },
                        show_chevron = false,
                        trailing = { external_mark() },
                    )
                }
            }
        },
    )
}

@Composable
private fun external_mark() {
    val colors = local_aster_colors.current
    Icon(
        imageVector = TablerIcons.ExternalLink,
        contentDescription = stringResource(R.string.settings_opens_in_browser),
        tint = colors.text_muted,
        modifier = Modifier.size(settings_external_icon),
    )
}

@StringRes
private fun text_size_label(size: BubbleTextSize): Int = when (size) {
    BubbleTextSize.small -> R.string.settings_text_size_small
    BubbleTextSize.standard -> R.string.settings_text_size_standard
    BubbleTextSize.large -> R.string.settings_text_size_large
    BubbleTextSize.larger -> R.string.settings_text_size_larger
    BubbleTextSize.largest -> R.string.settings_text_size_largest
}

@Composable
private fun swipe_options(): List<Pair<SwipeActionChoice, String>> = listOf(
    SwipeActionChoice.archive to stringResource(R.string.settings_swipe_archive),
    SwipeActionChoice.delete to stringResource(R.string.settings_swipe_delete),
    SwipeActionChoice.read to stringResource(R.string.settings_swipe_read),
    SwipeActionChoice.pin to stringResource(R.string.settings_swipe_pin),
    SwipeActionChoice.none to stringResource(R.string.settings_swipe_none),
)

private fun app_version(context: Context): String = try {
    context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
} catch (e: PackageManager.NameNotFoundException) {
    ""
}

@Composable
private fun default_app_call_to_action(on_request: () -> Unit) {
    val colors = local_aster_colors.current
    val guard = remember_tap_guard()
    settings_panel(
        rows = listOf<@Composable () -> Unit>(
            {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(AsterSpacing.lg),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Image(
                        painter = painterResource(if (colors.is_dark) R.drawable.aster_wordmark_white else R.drawable.aster_wordmark),
                        contentDescription = stringResource(R.string.channel_name),
                        modifier = Modifier.height(22.dp),
                    )
                    Spacer(Modifier.height(AsterSpacing.md))
                    Text(
                        text = stringResource(R.string.role_title),
                        color = colors.text_primary,
                        fontSize = 15.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(AsterSpacing.xs))
                    Text(
                        text = stringResource(R.string.role_card_body),
                        color = colors.text_tertiary,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(AsterSpacing.lg))
                    AsterButton(
                        label = stringResource(R.string.role_button),
                        onClick = { guard(on_request) },
                    )
                }
            },
        ),
    )
}

private fun start_safely(context: Context, intent: Intent): Boolean = try {
    context.startActivity(intent)
    true
} catch (e: ActivityNotFoundException) {
    false
} catch (e: SecurityException) {
    false
}

private fun open_notification_settings(context: Context) {
    start_safely(
        context,
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
    )
}

private fun open_channel_settings(context: Context, channel_id: String) {
    NotificationChannels.ensure(context)
    val intent = Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        .putExtra(Settings.EXTRA_CHANNEL_ID, channel_id)
    if (!start_safely(context, intent)) open_notification_settings(context)
}

private fun open_url(context: Context, url: String) {
    start_safely(context, Intent(Intent.ACTION_VIEW, Uri.parse(url)))
}

private fun app_language_supported(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
    return try {
        val config = LocaleConfig(context)
        config.status == LocaleConfig.STATUS_SUCCESS && (config.supportedLocales?.size() ?: 0) > 1
    } catch (e: RuntimeException) {
        false
    }
}

private fun open_app_language_settings(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val intent = Intent(Settings.ACTION_APP_LOCALE_SETTINGS, Uri.parse("package:" + context.packageName))
    if (!start_safely(context, intent)) {
        start_safely(context, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + context.packageName)))
    }
}

@SuppressLint("MissingPermission")
internal fun active_sims(graph: SmsGraph): List<Pair<Int, String>> {
    if (!graph.role.state.value.is_default) return emptyList()
    if (ContextCompat.checkSelfPermission(graph.app_context, Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) return emptyList()
    return try {
        val manager = graph.app_context.getSystemService(SubscriptionManager::class.java)
        manager?.activeSubscriptionInfoList.orEmpty().map { info ->
            info.subscriptionId to (info.displayName?.toString()?.takeIf { it.isNotBlank() }
                ?: graph.app_context.getString(R.string.thread_sim_label, info.simSlotIndex + 1))
        }
    } catch (e: SecurityException) {
        emptyList()
    }
}
