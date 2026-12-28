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

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.zIndex
import androidx.compose.ui.draw.clipToBounds
import compose.icons.tablericons.ChevronLeft
import org.astermail.messages.sms.contacts.hides_number
import org.astermail.messages.sms.contacts.local_hide_contact_numbers
import org.astermail.messages.sms.contacts.remember_number_hidden
import org.astermail.messages.sms.ui.components.select_all_enabled
import org.astermail.messages.sms.ui.components.select_all_follow
import org.astermail.messages.sms.ui.components.select_all_start
import org.astermail.messages.sms.ui.components.remember_thread_menu_state
import org.astermail.messages.sms.ui.components.thread_menu_action
import org.astermail.messages.sms.ui.components.thread_menu_capture
import org.astermail.messages.sms.ui.components.thread_message_menu
import kotlinx.coroutines.Job
import androidx.compose.animation.core.animate
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.runtime.mutableFloatStateOf
import org.astermail.messages.sms.ui.components.thread_drag_select_session
import org.astermail.messages.sms.ui.components.thread_list_gestures
import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.withFrameMillis
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.astermail.messages.sms.audio.VoicePlaybackPrivacy
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import coil.compose.AsyncImage
import compose.icons.TablerIcons
import compose.icons.tablericons.ArrowForwardUp
import compose.icons.tablericons.CalendarTime
import compose.icons.tablericons.Copy
import compose.icons.tablericons.DeviceMobile
import compose.icons.tablericons.DotsVertical
import compose.icons.tablericons.Flag
import compose.icons.tablericons.ShieldCheck
import compose.icons.tablericons.InfoCircle
import compose.icons.tablericons.Lock
import compose.icons.tablericons.Paperclip
import compose.icons.tablericons.Phone
import compose.icons.tablericons.Trash
import compose.icons.tablericons.X
import kotlin.math.max
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.astermail.android.design.components.app_toast
import org.astermail.android.design.components.top_toast
import org.astermail.android.design.AsterSpacing
import org.astermail.android.design.SquircleShape
import org.astermail.android.design.aster_reduce_motion
import org.astermail.android.design.aster_side_insets
import org.astermail.android.design.components.AsterAlertDialog
import org.astermail.android.design.components.AsterTextField
import org.astermail.android.design.components.AsterBottomSheet
import org.astermail.android.design.remember_back_guard
import org.astermail.android.design.components.AsterIconButton
import org.astermail.android.design.components.AsterSheetRow
import org.astermail.android.design.components.DialogConfirmStyle
import org.astermail.android.design.components.aster_menu_item
import org.astermail.android.design.messages_menu
import org.astermail.android.design.local_aster_colors
import org.astermail.messages.sms.R
import org.astermail.messages.sms.contacts.format_address
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntOffset
import compose.icons.tablericons.Archive
import compose.icons.tablericons.Bell
import compose.icons.tablericons.BellOff
import compose.icons.tablericons.Settings
import compose.icons.tablericons.Star
import compose.icons.tablericons.StarOff
import compose.icons.tablericons.Ban
import compose.icons.tablericons.CircleCheck
import compose.icons.tablericons.Clipboard
import compose.icons.tablericons.ExternalLink
import compose.icons.tablericons.LetterCase
import compose.icons.tablericons.Lifebuoy
import compose.icons.tablericons.Link
import compose.icons.tablericons.ListCheck
import compose.icons.tablericons.Mail
import compose.icons.tablericons.Palette
import compose.icons.tablericons.Pencil
import compose.icons.tablericons.Search
import compose.icons.tablericons.Share
import compose.icons.tablericons.Truck
import compose.icons.tablericons.UserPlus
import org.astermail.android.design.aster_menu_divider
import org.astermail.android.design.components.aster_jump_button
import org.astermail.android.design.components.aster_jump_button_shadow_room
import org.astermail.android.design.components.aster_jump_direction
import org.astermail.messages.sms.reactions.format_text_reaction
import org.astermail.messages.sms.reactions.format_text_reaction_removal
import org.astermail.messages.sms.sim.SimInfo
import org.astermail.messages.sms.ui.components.add_contact_from_link
import org.astermail.messages.sms.ui.components.contact_options_sheet
import org.astermail.messages.sms.ui.components.build_thread_items
import org.astermail.messages.sms.ui.components.share_message_content
import org.astermail.messages.sms.ui.components.thread_item
import org.astermail.messages.sms.ui.components.thread_target_kind
import org.astermail.messages.sms.ui.components.thread_voice_bubble
import org.astermail.messages.sms.SmsGraph
import org.astermail.messages.sms.channel.is_verified_sender
import org.astermail.messages.sms.notify.MuteDuration
import org.astermail.messages.sms.schedule.ScheduleSendSheet
import org.astermail.messages.sms.schedule.ScheduledMessage
import org.astermail.messages.sms.schedule.ScheduledMessageEditSheet
import org.astermail.messages.sms.schedule.ScheduledMessagesBar
import org.astermail.messages.sms.schedule.ScheduledMessagesSheet
import org.astermail.messages.sms.send.LocationFreshness
import org.astermail.messages.sms.send.LocationShareSheet
import org.astermail.messages.sms.ui.composer.composer_attach_menu
import org.astermail.messages.sms.ui.composer.composer_voice_phase
import org.astermail.messages.sms.ui.composer.incognito_text_input
import org.astermail.messages.sms.ui.composer.remember_composer_text
import org.astermail.messages.sms.ui.composer.remember_composer_voice
import org.astermail.messages.sms.ui.composer.remember_gif_picker
import org.astermail.messages.sms.ui.components.remember_tap_guard
import org.astermail.messages.sms.ui.components.thread_motion
import org.astermail.messages.sms.ui.components.thread_reply_target
import org.astermail.messages.sms.ui.components.thread_reaction_patch
import org.astermail.messages.sms.ui.components.thread_patch_reactions
import org.astermail.messages.sms.ui.components.thread_reaction_total
import org.astermail.messages.sms.ui.components.thread_reaction_entries
import org.astermail.messages.sms.ui.components.thread_reply_preview
import org.astermail.messages.sms.ui.components.thread_reactions_sheet
import org.astermail.messages.sms.ui.components.thread_emoji_default_height
import org.astermail.messages.sms.ui.components.thread_emoji_compact_height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import org.astermail.messages.sms.ui.components.remember_keyboard_height
import androidx.compose.animation.SizeTransform
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.unit.Dp
import compose.icons.tablericons.ArrowBackUp
import kotlin.math.abs
import org.astermail.messages.sms.ui.components.thread_high_contrast
import org.astermail.messages.sms.ui.components.verified_badge
import org.astermail.messages.sms.ui.components.verified_badge_gap
import org.astermail.messages.sms.mms.MmsFiles
import org.astermail.messages.sms.mms.MmsSender
import org.astermail.messages.sms.mms.mms_failure_reason
import org.astermail.messages.sms.mms.mms_failure_sim_name
import org.astermail.messages.sms.mms.open
import org.astermail.messages.sms.mms.settings_shortcut
import org.astermail.messages.sms.mms.with_mms_sim_name
import org.astermail.messages.sms.model.Attachment
import org.astermail.messages.sms.model.Message
import org.astermail.messages.sms.model.MessageBox
import org.astermail.messages.sms.settings.AppSettingsState
import org.astermail.messages.sms.ui.components.ContactAvatar
import org.astermail.messages.sms.ui.components.attachment_kind
import org.astermail.messages.sms.ui.components.bubble_position
import org.astermail.messages.sms.ui.components.bubble_status
import org.astermail.messages.sms.ui.components.thread_add_people_screen
import org.astermail.messages.sms.ui.components.thread_help_sheet
import org.astermail.messages.sms.ui.components.thread_report_spam_dialog
import org.astermail.messages.sms.ui.components.format_schedule_time
import org.astermail.messages.sms.ui.components.inbox_card_color
import org.astermail.messages.sms.ui.components.inbox_card_horizontal_margin
import org.astermail.messages.sms.ui.components.is_media_attachment
import org.astermail.messages.sms.ui.components.media_viewer
import org.astermail.messages.sms.ui.media.conversation_media
import org.astermail.messages.sms.ui.media.copy_for_export
import org.astermail.messages.sms.ui.media.export_uri
import org.astermail.messages.sms.ui.media.media_viewer_item
import org.astermail.messages.sms.ui.media.viewer_start_index
import org.astermail.messages.sms.ui.components.message_status
import org.astermail.messages.sms.ui.components.open_thread_link
import org.astermail.messages.sms.ui.components.preview_request
import org.astermail.messages.sms.ui.components.prewarm_thread_media
import org.astermail.android.design.components.shimmer
import org.astermail.android.design.components.shimmer_state
import org.astermail.android.design.components.skeleton_reveal
import org.astermail.messages.sms.ui.components.remember_theme_accent
import org.astermail.messages.sms.ui.components.remember_thread_date_labels
import org.astermail.messages.sms.ui.components.remember_thread_links
import org.astermail.messages.sms.ui.components.thread_link_preview_card
import org.astermail.messages.sms.ui.components.thread_preview_url
import org.astermail.messages.sms.ui.components.same_bubble_group
import org.astermail.messages.sms.ui.components.shows_sender_label
import org.astermail.messages.sms.ui.components.thread_sender_label
import org.astermail.messages.sms.ui.components.search_field_bg_color
import org.astermail.messages.sms.ui.components.thread_background_layer
import org.astermail.messages.sms.ui.components.thread_composer
import org.astermail.messages.sms.ui.components.thread_day_label
import org.astermail.messages.sms.ui.components.thread_emoji_panel
import org.astermail.messages.sms.ui.components.thread_has_background
import org.astermail.messages.sms.ui.components.thread_incoming_color
import org.astermail.messages.sms.ui.components.thread_link
import org.astermail.messages.sms.ui.components.thread_link_kind
import org.astermail.messages.sms.ui.components.thread_message_row
import org.astermail.messages.sms.ui.components.thread_outgoing_color
import org.astermail.messages.sms.ui.components.thread_glass_edge
import org.astermail.messages.sms.ui.components.thread_glass_surface
import org.astermail.messages.sms.ui.components.composer_capsule_shape
import org.astermail.messages.sms.ui.components.thread_overlay_tones
import org.astermail.messages.sms.ui.components.thread_link_needs_review
import org.astermail.messages.sms.ui.components.thread_link_sheet
import org.astermail.messages.sms.ui.components.thread_search_bar
import org.astermail.messages.sms.ui.components.thread_theme_sheet
import org.astermail.messages.sms.util.thread_otp_codes
import org.astermail.messages.sms.util.SafeLog
import org.astermail.messages.sms.util.count_segments
import org.astermail.messages.sms.util.strip_bidi
import org.astermail.messages.sms.util.is_safe_external_attachment
import org.astermail.messages.sms.settings.LocalPrefs
import org.astermail.messages.sms.settings.ParityPrefs
import org.astermail.android.design.feedback.AsterOpenThread
import org.astermail.android.design.feedback.AsterScrollFeedbackGuard
import org.astermail.messages.sms.send.SmsSender
import org.astermail.messages.sms.send.SatelliteSmsState
import org.astermail.messages.sms.send.observe_satellite_sms
import org.astermail.messages.sms.send.send_pipeline
import org.astermail.messages.sms.ui.components.copy_needs_notice
import org.astermail.messages.sms.ui.components.copy_sensitive
import org.astermail.messages.sms.send.DeliveryReports
import org.astermail.messages.sms.model.DeliveryState
import org.astermail.android.design.accent_container
import org.astermail.android.design.on_accent_container

private val attachment_preview_size = 74.dp
private val thread_reveal_width = 72.dp
private val subject_shape = SquircleShape(20.dp)

private fun thread_key_at(bounds: Map<String, ClosedFloatingPointRange<Float>>, y: Float): String? {
    var best: String? = null
    var best_distance = Float.MAX_VALUE
    for ((key, range) in bounds) {
        if (y in range) return key
        val distance = if (y < range.start) range.start - y else y - range.endInclusive
        if (distance < best_distance) {
            best_distance = distance
            best = key
        }
    }
    return best
}
private val attachment_remove_size = 22.dp
private val thread_menu_min_width = 220.dp
private val thread_menu_max_width = 288.dp
private val thread_header_height = 64.dp
private val thread_header_avatar = 40.dp
private val thread_reply_trigger = 64.dp
private val thread_reply_icon = 22.dp
private val thread_menu_blur = 22.dp
private const val glide_jump_items = 8
private const val reaction_patch_ttl_ms = 60_000L
private const val ime_pending_timeout_ms = 600L
private const val reply_quote_chars = 80
private val thread_menu_max_height = 640.dp
private val entry_rise_offset = 12.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThreadScreen(
    graph: SmsGraph,
    thread_id: Long,
    initial_address: String?,
    initial_body: String?,
    on_back: () -> Unit,
    initial_attachment: String? = null,
    initial_more_attachments: List<String> = emptyList(),
    on_forward: (String) -> Unit = {},
    on_open_settings: () -> Unit = {},
    on_add_people: (List<String>) -> Unit = {},
    initial_settings: AppSettingsState? = null,
    on_open_details: () -> Unit = {},
    open_search: Boolean = false,
    on_open_thread: (Long) -> Unit = {},
    focus_message_key: String? = null,
    on_forward_attachment: ((String) -> Unit)? = null,
) {
    val colors = local_aster_colors.current
    val context = LocalContext.current
    val hide_numbers = local_hide_contact_numbers.current
    val resources = LocalResources.current
    val reduce_motion = aster_reduce_motion()
    val keyboard = LocalSoftwareKeyboardController.current
    val vm: ThreadViewModel = viewModel(
        key = "thread_${thread_id}_${initial_address.orEmpty()}",
        factory = viewModelFactory {
            initializer {
                ThreadViewModel(graph, createSavedStateHandle(), thread_id, initial_address, initial_body, initial_attachment, initial_more_attachments)
            }
        },
    )
    val role by graph.role.state.collectAsStateWithLifecycle()
    val settings by graph.settings.state.collectAsStateWithLifecycle(initialValue = initial_settings ?: AppSettingsState.default)
    val resolved_thread by vm.thread_id.collectAsStateWithLifecycle()
    val messages by vm.messages.collectAsStateWithLifecycle()
    val messages_loaded by vm.loaded.collectAsStateWithLifecycle()
    val history_complete by vm.history_complete.collectAsStateWithLifecycle()
    prewarm_thread_media(messages)
    val title by vm.title.collectAsStateWithLifecycle()
    val recipients by vm.recipients.collectAsStateWithLifecycle()
    val draft by vm.draft.collectAsStateWithLifecycle()
    val attachments by vm.attachments.collectAsStateWithLifecycle()
    val picked_sub_id by vm.picked_sub_id.collectAsStateWithLifecycle()
    val recipient_input by vm.recipient_input.collectAsStateWithLifecycle()
    val sending by vm.sending.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val notice by vm.notice.collectAsStateWithLifecycle()
    val pending_schedule by vm.pending_schedule.collectAsStateWithLifecycle()
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    val pending by vm.pending.collectAsStateWithLifecycle()
    val blocked by vm.blocked.collectAsStateWithLifecycle()
    val blocked_state by vm.blocked_state.collectAsStateWithLifecycle()
    val reply_unsupported by vm.reply_unsupported.collectAsStateWithLifecycle()
    val theme by vm.theme.collectAsStateWithLifecycle()
    val photo_uri by vm.photo_uri.collectAsStateWithLifecycle()
    val known_contact by vm.known_contact.collectAsStateWithLifecycle()
    val subject by vm.subject.collectAsStateWithLifecycle()
    val show_subject by vm.show_subject.collectAsStateWithLifecycle()
    val undo by vm.undo.collectAsStateWithLifecycle()
    val pending_sends by vm.pending_sends.collectAsStateWithLifecycle()
    var pending_clock by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val starred_keys by vm.starred_keys.collectAsStateWithLifecycle()
    val muted_until by vm.muted_until.collectAsStateWithLifecycle()
    val archived by vm.archived.collectAsStateWithLifecycle()
    val conversations by graph.conversations.conversations.collectAsStateWithLifecycle(initialValue = emptyList())
    val downloading by graph.mms_inbound.downloading.collectAsStateWithLifecycle()
    val download_failures by graph.mms_inbound.failures.collectAsStateWithLifecycle()
    var show_delete by rememberSaveable { mutableStateOf(false) }
    var show_menu by remember { mutableStateOf(false) }
    var show_help by rememberSaveable { mutableStateOf(false) }
    var show_add_people by rememberSaveable { mutableStateOf(false) }
    var adding_people by remember { mutableStateOf(false) }
    var show_attach by rememberSaveable { mutableStateOf(false) }
    var show_sim_picker by rememberSaveable { mutableStateOf(false) }
    var show_report by rememberSaveable { mutableStateOf(false) }
    var show_theme by rememberSaveable { mutableStateOf(false) }
    var show_search by rememberSaveable { mutableStateOf(false) }
    var search_query by rememberSaveable { mutableStateOf("") }
    var search_index by rememberSaveable { mutableIntStateOf(0) }
    var emoji_open by rememberSaveable { mutableStateOf(false) }
    val reply_target by vm.reply_target.collectAsStateWithLifecycle()
    var reactions_sheet_key by remember { mutableStateOf<String?>(null) }
    var ime_pending by remember { mutableStateOf(false) }
    val composer_focus = remember { FocusRequester() }
    val reaction_patches = remember { mutableStateMapOf<String, thread_reaction_patch>() }
    LaunchedEffect(ime_pending) {
        if (ime_pending) {
            delay(ime_pending_timeout_ms)
            ime_pending = false
        }
    }
    var report_message by remember { mutableStateOf<Message?>(null) }
    var show_schedule_sheet by rememberSaveable { mutableStateOf(false) }
    var show_scheduled by rememberSaveable { mutableStateOf(false) }
    var show_exact_prompt by rememberSaveable { mutableStateOf(false) }
    var editing by remember { mutableStateOf<ScheduledMessage?>(null) }
    var show_location by rememberSaveable { mutableStateOf(false) }
    var show_mute by rememberSaveable { mutableStateOf(false) }
    var show_rename by rememberSaveable { mutableStateOf(false) }
    var show_contact_sheet by rememberSaveable { mutableStateOf(false) }
    var show_more_sheet by rememberSaveable { mutableStateOf(false) }
    val open_contact_sheet = {
        emoji_open = false
        keyboard?.hide()
        show_contact_sheet = true
    }
    val guard = remember_tap_guard()
    val guarded_back = remember_back_guard(on_back)
    var search_opened_once by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(open_search) {
        if (open_search && !search_opened_once) {
            search_opened_once = true
            show_search = true
        }
    }
    BackHandler(enabled = emoji_open || show_search || reply_target != null) {
        when {
            emoji_open -> emoji_open = false
            show_search -> {
                show_search = false
                search_query = ""
            }
            reply_target != null -> vm.set_reply_target(null)
        }
    }
    var selected_keys by rememberSaveable(thread_id, stateSaver = selection_saver) { mutableStateOf(emptySet<String>()) }
    var select_all_following by rememberSaveable(thread_id) { mutableStateOf(false) }
    var show_select_menu by rememberSaveable { mutableStateOf(false) }
    var show_delete_selected by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = selected_keys.isNotEmpty()) {
        show_select_menu = false
        selected_keys = emptySet()
    }
    var link_sheet by remember { mutableStateOf<thread_link?>(null) }
    var details_message by remember { mutableStateOf<Message?>(null) }
    var expanded_key by remember { mutableStateOf<String?>(null) }
    var camera_uri by rememberSaveable { mutableStateOf("") }
    var video_uri by rememberSaveable { mutableStateOf("") }
    val text_state = remember_composer_text(draft, vm::update_draft)
    val voice = remember_composer_voice()
    var voice_shown by rememberSaveable { mutableStateOf<ArrayList<String>?>(null) }
    val recording = voice.phase == composer_voice_phase.holding || voice.phase == composer_voice_phase.locked
    LaunchedEffect(recording) {
        if (recording) voice_shown = ArrayList(vm.attachments.value)
    }
    val gif_picker = remember_gif_picker { vm.add_attachment(it) }
    RoleRefreshOnResume(graph)

    LaunchedEffect(notice) {
        if (notice != null) {
            delay(notice_duration_ms)
            vm.show_notice(null)
        }
    }
    LaunchedEffect(undo) {
        val entry = undo ?: return@LaunchedEffect
        val toast = top_toast(
            message = entry.text,
            action_label = resources.getString(R.string.send_undo_action),
            on_action = { vm.run_undo(entry) },
            duration_ms = null,
        )
        app_toast.show(toast)
        try {
            delay(entry.duration_ms)
            vm.dismiss_undo(entry)
        } finally {
            app_toast.dismiss(toast.key)
        }
    }
    LaunchedEffect(pending_sends.isNotEmpty()) {
        while (pending_sends.isNotEmpty()) {
            withFrameMillis { pending_clock = System.currentTimeMillis() }
        }
    }
    LaunchedEffect(vm) {
        vm.send_undone.collect { text -> app_toast.show(context, text) }
    }

    DisposableEffect(resolved_thread) {
        graph.notifier.active_thread_id = resolved_thread
        onDispose {
            if (graph.notifier.active_thread_id == resolved_thread) graph.notifier.active_thread_id = -1L
            vm.persist_draft()
        }
    }
    AsterOpenThread(resolved_thread)
    LifecycleResumeEffect(resolved_thread, role.is_default) {
        if (resolved_thread > 0 && role.is_default) vm.mark_read()
        onPauseOrDispose { vm.persist_draft() }
    }
    LaunchedEffect(resolved_thread, messages.size) {
        if (resolved_thread > 0 && role.is_default) vm.mark_read()
    }

    val pick_media = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.add_attachment(uri.toString())
    }
    val pick_wallpaper = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.set_wallpaper(uri)
    }
    val take_picture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
        val uri = camera_uri
        camera_uri = ""
        if (saved && uri.isNotEmpty()) vm.add_attachment(uri)
    }
    val capture_video = rememberLauncherForActivityResult(ActivityResultContracts.CaptureVideo()) { saved ->
        val uri = video_uri
        video_uri = ""
        if (saved && uri.isNotEmpty()) vm.add_attachment(uri)
    }
    val open_document = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.add_attachment(uri.toString())
    }
    val contact_scope = rememberCoroutineScope()
    val pick_contact = rememberLauncherForActivityResult(ActivityResultContracts.PickContact()) { uri ->
        if (uri != null) {
            contact_scope.launch {
                val vcard = vcard_uri_for(context, uri)
                if (vcard != null) vm.add_attachment(vcard.toString()) else vm.show_notice(resources.getString(R.string.wire_open_failed))
            }
        }
    }
    val location_permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result.values.any { it }) show_location = true else vm.show_notice(resources.getString(R.string.wire_location_permission))
    }

    fun record_video() {
        val file = MmsFiles.file(context, "video_${System.currentTimeMillis()}.mp4")
        val uri = MmsFiles.shared_uri(context, file)
        if (uri == null) {
            vm.show_notice(resources.getString(R.string.thread_video_failed))
            return
        }
        video_uri = uri.toString()
        try {
            capture_video.launch(uri)
        } catch (e: ActivityNotFoundException) {
            video_uri = ""
            vm.show_notice(resources.getString(R.string.thread_video_failed))
        }
    }

    fun launch_picker(launch: () -> Unit) {
        try {
            launch()
        } catch (e: ActivityNotFoundException) {
            vm.show_notice(resources.getString(R.string.thread_picker_unavailable))
        }
    }

    fun handle_attachment(kind: attachment_kind) {
        when (kind) {
            attachment_kind.gallery -> launch_picker { pick_media.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) }
            attachment_kind.camera -> {
                val file = MmsFiles.file(context, "camera_${System.currentTimeMillis()}.jpg")
                val uri = MmsFiles.shared_uri(context, file)
                if (uri == null) {
                    vm.show_notice(resources.getString(R.string.wire_camera_failed))
                } else {
                    camera_uri = uri.toString()
                    try {
                        take_picture.launch(uri)
                    } catch (e: ActivityNotFoundException) {
                        camera_uri = ""
                        vm.show_notice(resources.getString(R.string.wire_camera_failed))
                    }
                }
            }
            attachment_kind.files -> launch_picker { open_document.launch(arrayOf("*/*")) }
            attachment_kind.contact -> launch_picker { pick_contact.launch(null) }
            attachment_kind.location -> {
                val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                if (fine || coarse) show_location = true else location_permissions.launch(LocationFreshness.permissions)
            }
            attachment_kind.voice -> voice.start_locked()
            attachment_kind.schedule -> show_schedule_sheet = true
        }
    }

    var viewer_attachment by remember { mutableStateOf<Attachment?>(null) }

    fun open_attachment_externally(attachment: Attachment) {
        val target = Uri.parse(attachment.uri)
        if (!is_safe_external_attachment(target.scheme, attachment.content_type, attachment.file_name)) {
            SafeLog.w("attachment open refused")
            vm.show_notice(resources.getString(R.string.wire_open_failed))
            return
        }
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(target, attachment.content_type)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            vm.show_notice(resources.getString(R.string.wire_open_failed))
        } catch (e: SecurityException) {
            SafeLog.w("attachment open denied: ${e.javaClass.simpleName}")
            vm.show_notice(resources.getString(R.string.wire_open_failed))
        }
    }

    fun open_attachment(attachment: Attachment) {
        if (is_media_attachment(attachment)) viewer_attachment = attachment else open_attachment_externally(attachment)
    }

    var media_focus_key by remember { mutableStateOf<String?>(null) }
    var media_focus_requested by remember { mutableStateOf<String?>(null) }
    var media_forwarding by remember { mutableStateOf(false) }
    viewer_attachment?.let { attachment ->
        val viewer_items = remember(messages) { conversation_media(messages) }
        val tapped_items = viewer_items.ifEmpty { listOf(media_viewer_item(attachment)) }
        val viewer_start = remember(tapped_items, attachment.uri) {
            viewer_start_index(tapped_items.map { it.attachment.uri }, attachment.uri)
        }
        media_viewer(
            items = tapped_items,
            start_index = viewer_start,
            on_dismiss = { viewer_attachment = null },
            on_open_externally = ::open_attachment_externally,
            on_notice = { vm.show_notice(it) },
            on_forward = on_forward_attachment?.let { forward ->
                { item: media_viewer_item ->
                    if (!media_forwarding) {
                        media_forwarding = true
                        graph.scope.launch {
                            val export = try {
                                copy_for_export(context, item.attachment)?.let { export_uri(context, it.file) }
                            } finally {
                                media_forwarding = false
                            }
                            withContext(Dispatchers.Main) {
                                if (export != null) forward(export.toString()) else vm.show_notice(resources.getString(R.string.media_viewer_share_failed))
                            }
                        }
                    }
                }
            },
            on_show_in_chat = { item -> media_focus_key = item.message_key },
        )
    }


    fun copy_code(code: String) {
        copy_sensitive(context, code)
        if (copy_needs_notice(Build.VERSION.SDK_INT)) app_toast.show(context, resources.getString(R.string.thread_code_copied))
    }

    fun current_quote(): String? = reply_target?.let { target ->
        val flat = target.body.replace('\n', ' ').trim()
        val clipped = if (flat.length > reply_quote_chars) flat.take(reply_quote_chars).trimEnd() + "\u2026" else flat
        resources.getString(R.string.thread_reply_quote, clipped)
    }

    fun send_now() {
        vm.send(
            on_invalid_address = resources.getString(R.string.thread_invalid_address),
            on_past = resources.getString(R.string.sched_past_time),
            on_done = resources.getString(R.string.wire_scheduled_saved),
            on_undo_text = resources.getString(R.string.send_undo_message),
            on_undone = resources.getString(R.string.send_undo_restored),
            on_fan_out = resources.getString(R.string.ui_send_fan_out),
            quote = current_quote(),
        )
    }

    val list_state = rememberLazyListState()
    AsterScrollFeedbackGuard(list_state)
    val scope = rememberCoroutineScope()
    val scroll_job = remember { arrayOfNulls<Job>(1) }
    val user_dragging by list_state.interactionSource.collectIsDraggedAsState()
    suspend fun glide_now(index: Int) {
        if (reduce_motion) {
            list_state.scrollToItem(index)
            return
        }
        val current = list_state.firstVisibleItemIndex
        if (abs(current - index) > glide_jump_items) {
            list_state.scrollToItem(if (index > current) index - glide_jump_items else index + glide_jump_items)
        }
        list_state.animateScrollToItem(index)
    }
    fun glide_to(index: Int) {
        scroll_job[0]?.cancel()
        scroll_job[0] = scope.launch { glide_now(index) }
    }
    LaunchedEffect(user_dragging) {
        if (user_dragging) {
            scroll_job[0]?.cancel()
            scroll_job[0] = null
        }
    }
    val date_labels = remember_thread_date_labels()
    val reveal = remember { Animatable(0f) }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val reveal_max_px = with(LocalDensity.current) { thread_reveal_width.toPx() }
    val reply_offset = remember { Animatable(0f) }
    var reply_key by remember { mutableStateOf<String?>(null) }
    val reply_trigger_px = with(LocalDensity.current) { thread_reply_trigger.toPx() }
    val reveal_active by remember { derivedStateOf { reveal.value > 0f } }
    val row_bounds = remember { HashMap<String, ClosedFloatingPointRange<Float>>() }
    val row_rects = remember { HashMap<String, Rect>() }
    val menu = remember_thread_menu_state()
    val menu_layer = rememberGraphicsLayer()
    var menu_delete by rememberSaveable { mutableStateOf(false) }
    val drag_select = remember { thread_drag_select_session() }
    var list_top by remember { mutableFloatStateOf(0f) }
    val items = remember(messages, date_labels) { build_thread_items(messages, date_labels) }
    val reversed = remember(items) { items.asReversed() }
    val last_outgoing_key = remember(items) { items.lastOrNull { it.is_outgoing }?.key }
    val selection_mode = selected_keys.isNotEmpty()
    val selected_items = remember(items, selected_keys) {
        if (selected_keys.isEmpty()) emptyList() else items.filter { it.key in selected_keys }
    }
    val header_selection = remember { mutableStateOf(emptyList<thread_item>()) }
    SideEffect { if (selected_items.isNotEmpty()) header_selection.value = selected_items }
    val header_items = selected_items.ifEmpty { header_selection.value }
    LaunchedEffect(items) {
        if (selected_keys.isEmpty()) return@LaunchedEffect
        val alive = items.mapTo(HashSet()) { it.key }
        val kept = selected_keys.filterTo(HashSet()) { it in alive }
        if (kept.size != selected_keys.size) selected_keys = kept
    }
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(items, select_all_following, history_complete) {
        if (!select_all_following) return@LaunchedEffect
        val step = select_all_follow(selected_keys, items.map { it.key }, history_complete)
        if (step.keys != selected_keys) selected_keys = step.keys
        select_all_following = step.following
    }
    fun toggle_selected(key: String) {
        if (key in selected_keys) select_all_following = false
        selected_keys = if (key in selected_keys) selected_keys - key else selected_keys + key
    }
    fun finish_selection() {
        show_select_menu = false
        select_all_following = false
        selected_keys = emptySet()
    }
    fun delete_now(targets: List<Message>) {
        finish_selection()
        if (targets.isEmpty()) return
        vm.delete_messages(targets, resources.getQuantityString(R.plurals.integ_messages_deleted, targets.size, targets.size))
    }
    fun toggle_star(message: Message) {
        vm.toggle_star(message, resources.getString(R.string.integ_message_starred), resources.getString(R.string.integ_star_removed))
    }
    fun start_reply(key: String) {
        val target = items.firstOrNull { it.key == key } ?: return
        if (target.message.id < 0) return
        val name = when {
            target.is_outgoing -> resources.getString(R.string.notification_you)
            recipients.size > 1 -> {
                val address = target.message.address
                strip_bidi(graph.contacts.lookup(address)?.display_name?.takeIf { hides_number(hide_numbers, it) } ?: address)
            }
            else -> strip_bidi(title.ifEmpty { recipient_input })
        }
        vm.set_reply_target(thread_reply_target(key, name, target.body.ifBlank { resources.getString(R.string.ui_attachment) }))
        emoji_open = false
        ime_pending = false
        runCatching { composer_focus.requestFocus() }
        keyboard?.show()
    }
    fun apply_reaction(target: thread_item, emoji: String, add: Boolean) {
        val key = target.key
        val current = reaction_patches[key]?.badges ?: target.reactions
        val stamp = System.nanoTime()
        reaction_patches[key] = thread_reaction_patch(thread_patch_reactions(current, emoji, add), target.reactions, stamp)
        val message = target.message
        val kind = thread_target_kind(message)
        val text = if (add) format_text_reaction(emoji, message.body, kind) else format_text_reaction_removal(emoji, message.body, kind)
        vm.send_reaction(message, text, on_failed = {
            if (reaction_patches[key]?.at == stamp) reaction_patches.remove(key)
        })
        scope.launch {
            delay(reaction_patch_ttl_ms)
            if (reaction_patches[key]?.at == stamp) reaction_patches.remove(key)
        }
    }
    LaunchedEffect(items) {
        if (reaction_patches.isEmpty()) return@LaunchedEffect
        val by_key = items.associateBy { it.key }
        reaction_patches.keys.toList().forEach { key ->
            val patch = reaction_patches[key] ?: return@forEach
            if (by_key[key]?.reactions != patch.base) reaction_patches.remove(key)
        }
    }
    val known_keys = remember(resolved_thread) { HashSet<String>() }
    val last_messages = remember(resolved_thread) { arrayOfNulls<List<Message>>(1) }
    val entry_keys = remember(resolved_thread) { mutableStateOf(emptySet<String>()) }
    val entry_progress = remember(resolved_thread) { mutableFloatStateOf(1f) }
    val entry_job = remember(resolved_thread) { arrayOfNulls<Job>(1) }
    var newest_seen by remember(resolved_thread) { mutableStateOf(0L) }
    var unseen_count by remember(resolved_thread) { mutableIntStateOf(0) }
    val near_bottom by remember { derivedStateOf { list_state.firstVisibleItemIndex <= near_bottom_items } }
    val far_from_bottom by remember {
        derivedStateOf {
            val visible = list_state.layoutInfo.visibleItemsInfo.size
            visible > 0 && list_state.firstVisibleItemIndex >= max(visible * 2, jump_min_items)
        }
    }
    SideEffect {
        if (last_messages[0] === messages) return@SideEffect
        last_messages[0] = messages
        if (messages.isEmpty()) return@SideEffect
        val previous_newest = newest_seen
        newest_seen = maxOf(previous_newest, messages.last().date)
        if (known_keys.isEmpty()) {
            messages.forEach { known_keys.add(it.key) }
            return@SideEffect
        }
        val fresh = messages.filter { known_keys.add(it.key) && it.date >= previous_newest }
        if (fresh.isEmpty()) return@SideEffect
        val incoming = fresh.filter { !it.is_outgoing }
        val own_send = incoming.size < fresh.size
        val user_scrolling = user_dragging || (list_state.isScrollInProgress && scroll_job[0]?.isActive != true)
        val at_bottom = list_state.firstVisibleItemIndex == 0
        if (at_bottom && (own_send || !user_scrolling)) list_state.requestScrollToItem(0)
        if (own_send || (near_bottom && !user_scrolling)) {
            unseen_count = 0
            if (incoming.isNotEmpty() && !reduce_motion) {
                val keys = incoming.mapTo(HashSet()) { it.key }
                entry_keys.value = items.filter { item -> item.members.any { it.key in keys } }.mapTo(HashSet()) { it.key }
                entry_progress.floatValue = 0f
                entry_job[0]?.cancel()
                entry_job[0] = scope.launch {
                    animate(0f, 1f, animationSpec = thread_motion.enter()) { value, _ -> entry_progress.floatValue = value }
                    entry_keys.value = emptySet()
                }
            }
            if (!at_bottom) glide_to(0)
        } else if (!own_send) {
            unseen_count += incoming.size
        }
    }
    LaunchedEffect(near_bottom) {
        if (near_bottom) unseen_count = 0
    }
    val near_top by remember {
        derivedStateOf {
            val info = list_state.layoutInfo
            val last_visible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            info.totalItemsCount > 0 && last_visible >= info.totalItemsCount - load_older_threshold
        }
    }
    LaunchedEffect(near_top, reversed.size, history_complete, messages_loaded) {
        if (near_top && messages_loaded && !history_complete) vm.load_older()
    }
    LaunchedEffect(items.isEmpty(), history_complete, messages_loaded) {
        if (items.isEmpty() && messages_loaded && !history_complete) vm.load_older()
    }
    LaunchedEffect(show_search, history_complete) {
        if (show_search && !history_complete) vm.load_full_history()
    }
    var focus_done by rememberSaveable(focus_message_key) { mutableStateOf(false) }
    var focus_requested by remember(focus_message_key) { mutableStateOf(false) }
    LaunchedEffect(focus_message_key, reversed) {
        val key = focus_message_key ?: return@LaunchedEffect
        if (focus_done || reversed.isEmpty()) return@LaunchedEffect
        val index = reversed.indexOfFirst { item -> item.members.any { it.key == key } }
        if (index < 0) {
            if (!focus_requested) {
                focus_requested = true
                vm.position_of(key)
            }
            return@LaunchedEffect
        }
        focus_done = true
        val target = reversed[index].key
        glide_to(index)
        expanded_key = target
        delay(focus_highlight_ms)
        if (expanded_key == target) expanded_key = null
    }
    LaunchedEffect(media_focus_key, reversed) {
        val key = media_focus_key ?: return@LaunchedEffect
        val index = reversed.indexOfFirst { item -> item.members.any { it.key == key } }
        if (index < 0) {
            when {
                history_complete -> media_focus_key = null
                media_focus_requested != key -> {
                    media_focus_requested = key
                    if (vm.position_of(key) < 0) media_focus_key = null
                }
            }
            return@LaunchedEffect
        }
        media_focus_key = null
        val target = reversed[index].key
        glide_to(index)
        expanded_key = target
        delay(focus_highlight_ms)
        if (expanded_key == target) expanded_key = null
    }
    val search_matches = remember(reversed, search_query, show_search) {
        if (!show_search || search_query.isBlank()) emptyList() else {
            reversed.indices.filter { reversed[it].body.contains(search_query, ignoreCase = true) }
        }
    }
    LaunchedEffect(search_query) { search_index = 0 }
    LaunchedEffect(search_matches, search_index) {
        val target = search_matches.getOrNull(search_index) ?: return@LaunchedEffect
        glide_to(target)
    }
    val sims by produceState(initialValue = emptyList<SimInfo>(), role.is_default) {
        value = if (role.is_default) withContext(Dispatchers.IO) { graph.sims.active_sims() } else emptyList()
    }
    val sim_label = remember(sims, picked_sub_id, prefs?.sub_id, settings.default_sub_id) {
        if (sims.size < 2) null else {
            val wanted = when {
                picked_sub_id >= 0 -> picked_sub_id
                (prefs?.sub_id ?: -1) >= 0 -> prefs?.sub_id
                else -> settings.default_sub_id
            }
            val chosen = sims.firstOrNull { it.sub_id == wanted } ?: sims.first()
            chosen.display_name.ifBlank { resources.getString(R.string.thread_sim_label, chosen.slot + 1) }
        }
    }
    val simple_characters_on by ParityPrefs.simple_characters_enabled.collectAsStateWithLifecycle()
    val segments = remember(draft, simple_characters_on, reply_target) {
        val typed = draft.trim()
        val quote = if (typed.isEmpty()) null else current_quote()
        count_segments(ParityPrefs.outgoing_text(context, if (quote.isNullOrEmpty()) typed else quote + typed))
    }
    val recipient_count = if (resolved_thread > 0) recipients.count { it.isNotBlank() } else typed_recipient_count(recipient_input)
    val send_prefs by graph.send_pipeline.prefs.state.collectAsStateWithLifecycle(initialValue = null)
    val long_text_part_limit by produceState(initialValue = 0, picked_sub_id, resolved_thread, send_prefs?.mms_threshold, settings.default_sub_id) {
        value = withContext(Dispatchers.Default) { graph.send_pipeline.long_text_part_limit(vm.sending_sub_id(resolved_thread)) }
    }
    val long_text_as_mms = pending_schedule == null && recipient_count > 0 && (recipient_count == 1 || settings.group_mms) && long_text_part_limit > 0 && segments.segments > long_text_part_limit
    val character_counter_on by ParityPrefs.character_counter_enabled.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { ParityPrefs.load(context) } }
    val raw_header_title = if (resolved_thread > 0) title.ifEmpty { recipient_input } else resources.getString(R.string.thread_new_title)
    val avatar_key = recipients.firstOrNull() ?: recipient_input
    val header_number = recipients.singleOrNull()
    val header_number_digits = header_number?.filter { it.isDigit() }.orEmpty()
    val header_title_is_number = header_number != null &&
        header_number_digits.isNotEmpty() &&
        raw_header_title.filter { it.isDigit() } == header_number_digits &&
        raw_header_title.none { it.isLetter() }
    val header_title = remember(raw_header_title, header_number, header_title_is_number, resolved_thread) {
        if (resolved_thread > 0 && header_title_is_number && header_number != null) format_address(context, header_number) else raw_header_title
    }
    val header_number_hidden = remember_number_hidden(graph.contacts, header_number)
    val header_subtitle = remember(header_number, header_title_is_number, resolved_thread, header_number_hidden) {
        if (header_number == null || resolved_thread <= 0 || header_number_digits.length < 3 || header_title_is_number || header_number_hidden) {
            null
        } else {
            format_address(context, header_number)
        }
    }
    val member_names = remember(conversations, resolved_thread) { conversations.firstOrNull { it.thread_id == resolved_thread }?.member_names ?: emptyList() }
    val wallpaper = prefs?.wallpaper_uri
    val painted = thread_has_background(theme, wallpaper)
    val high_contrast = thread_high_contrast()
    val tones = thread_overlay_tones(theme, wallpaper, colors, high_contrast)
    val sampled_accent by remember_theme_accent(theme, wallpaper)
    val outgoing_color = thread_outgoing_color(colors, sampled_accent)
    val incoming_color = thread_incoming_color(painted, colors, high_contrast)
    val has_content = draft.isNotBlank() || attachments.isNotEmpty()
    val host_view = LocalView.current
    val voice_flow = graph.voice_playback.state.collectAsStateWithLifecycle()
    val voice_playing by remember { derivedStateOf { voice_flow.value.playing } }
    val screen_on = VoicePlaybackPrivacy.keeps_screen_on(settings.keep_screen_on, voice_playing)
    DisposableEffect(screen_on, host_view) {
        host_view.keepScreenOn = screen_on
        onDispose { host_view.keepScreenOn = false }
    }
    val host_window = (host_view.context as? Activity)?.window
    DisposableEffect(host_window, host_view, tones.light, colors.is_dark) {
        val controller = host_window?.let { WindowCompat.getInsetsController(it, host_view) }
        controller?.isAppearanceLightStatusBars = tones.light
        controller?.isAppearanceLightNavigationBars = tones.light
        onDispose {
            controller?.isAppearanceLightStatusBars = !colors.is_dark
            controller?.isAppearanceLightNavigationBars = !colors.is_dark
        }
    }

    val focus_manager = LocalFocusManager.current
    var recipient_focused by remember { mutableStateOf(false) }
    var subject_focused by remember { mutableStateOf(false) }
    var search_focused by remember { mutableStateOf(false) }
    var composer_focused by remember { mutableStateOf(false) }
    var emoji_focused by remember { mutableStateOf(false) }
    LaunchedEffect(emoji_open) { if (!emoji_open) emoji_focused = false }
    val typing_focused = recipient_focused || subject_focused || search_focused || composer_focused || emoji_focused

    Box(
        Modifier
            .fillMaxSize()
            .background(colors.bg_primary)
            .onPreviewKeyEvent { event ->
                if (typing_focused || event.isCtrlPressed || event.isAltPressed || event.isMetaPressed) return@onPreviewKeyEvent false
                val code = event.utf16CodePoint
                if (code < printable_min || code == delete_code || !Character.isValidCodePoint(code)) return@onPreviewKeyEvent false
                if (event.type == KeyEventType.KeyDown) {
                    if (role.is_default) {
                        emoji_open = false
                        text_state.insert(String(Character.toChars(code)))
                    }
                    focus_manager.clearFocus()
                }
                true
            },
    ) {
        thread_background_layer(theme = theme, wallpaper_uri = wallpaper, modifier = Modifier.fillMaxSize())
        if (painted) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .windowInsetsTopHeight(WindowInsets.safeDrawing)
                    .thread_glass_surface(theme, wallpaper, tones, edge = thread_glass_edge.none),
            )
        }
        Column(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val progress = if (menu.key != null) menu.progress.value.coerceIn(0f, 1f) else 0f
                    renderEffect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && progress > 0.01f) {
                        val radius = thread_menu_blur.toPx() * progress
                        BlurEffect(radius, radius, TileMode.Decal)
                    } else {
                        null
                    }
                }
                .aster_side_insets()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top)),
        ) {
            val island_color = if (painted) tones.pill else colors.bg_primary
            val header_tint = if (painted) tones.on_pill else colors.text_primary
            val header_subtitle_tint = if (painted) tones.on_pill_muted else colors.text_secondary
            val header_single = header_items.singleOrNull()
            val single_links by remember_thread_links(
                header_single?.message?.id ?: -1L,
                header_single?.body.orEmpty(),
                header_single?.message?.date ?: 0L,
            )
            AnimatedContent(
                targetState = selection_mode,
                transitionSpec = {
                    fadeIn(thread_motion.swap(reduce_motion)) togetherWith fadeOut(thread_motion.exit(reduce_motion)) using SizeTransform(clip = false)
                },
                modifier = Modifier
                    .zIndex(1f)
                    .fillMaxWidth()
                    .then(
                        if (painted) {
                            Modifier.thread_glass_surface(theme, wallpaper, tones, edge = thread_glass_edge.bottom)
                        } else {
                            Modifier.background(island_color)
                        },
                    ),
                label = "thread_header",
            ) { selecting ->
                if (selecting) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(thread_header_height)
                            .padding(start = AsterSpacing.sm, end = AsterSpacing.xs),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AsterIconButton(
                            icon = TablerIcons.X,
                            content_description = resources.getString(R.string.ui_select_close),
                            onClick = ::finish_selection,
                            tint = header_tint,
                            icon_size = 24,
                        )
                        Spacer(Modifier.width(AsterSpacing.md))
                        AnimatedContent(
                            targetState = header_items.size,
                            transitionSpec = {
                                fadeIn(thread_motion.swap(reduce_motion)) togetherWith fadeOut(thread_motion.exit(reduce_motion)) using SizeTransform(clip = false)
                            },
                            modifier = Modifier.weight(1f),
                            label = "selected_count",
                        ) { count ->
                            Text(
                                text = resources.getString(R.string.ui_selected_count, count),
                                fontSize = 20.sp,
                                lineHeight = 26.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = header_tint,
                                maxLines = 1,
                            )
                        }
                        val copy_text = header_items.map { it.body }.filter { it.isNotBlank() }.joinToString("\n\n")
                        AsterIconButton(
                            icon = TablerIcons.Copy,
                            content_description = resources.getString(R.string.thread_copy),
                            enabled = copy_text.isNotEmpty(),
                            tint = header_tint,
                            icon_size = 24,
                            onClick = {
                                copy_sensitive(context, copy_text)
                                if (copy_needs_notice(Build.VERSION.SDK_INT)) {
                                    app_toast.show(context, resources.getString(R.string.thread_select_copied))
                                }
                                finish_selection()
                            },
                        )
                        AsterIconButton(
                            icon = TablerIcons.Share,
                            content_description = resources.getString(R.string.thread_select_share),
                            tint = header_tint,
                            icon_size = 24,
                            onClick = {
                                val shared = header_items.flatMap { item ->
                                    item.members.flatMap { member -> member.attachments.filter { it.text == null && !it.content_type.contains("smil", ignoreCase = true) } }
                                }
                                finish_selection()
                                scope.launch { share_message_content(context, copy_text, shared, vm::show_notice) }
                            },
                        )
                        if (role.is_default) {
                            AsterIconButton(
                                icon = TablerIcons.Trash,
                                content_description = resources.getString(R.string.action_delete),
                                tint = header_tint,
                                icon_size = 24,
                                onClick = {
                                    if (settings.confirm_delete) show_delete_selected = true else delete_now(selected_items.flatMap { it.members })
                                },
                            )
                        }
                        Box {
                            AsterIconButton(
                                icon = TablerIcons.DotsVertical,
                                content_description = resources.getString(R.string.ui_more_options),
                                tint = header_tint,
                                icon_size = 24,
                                onClick = { show_select_menu = true },
                            )
                            messages_menu(
                                expanded = show_select_menu,
                                on_dismiss = { show_select_menu = false },
                                min_width = thread_menu_min_width,
                                max_width = thread_menu_max_width,
                                max_height = thread_menu_max_height,
                            ) {
                                var needs_divider = false
                                if (header_single != null) {
                                    val single_message = header_single.message
                                    aster_menu_item(
                                        label = resources.getString(R.string.wire_forward),
                                        icon = TablerIcons.ArrowForwardUp,
                                        enabled = header_single.body.isNotBlank(),
                                        on_click = {
                                            finish_selection()
                                            on_forward(header_single.body)
                                        },
                                    )
                                    aster_menu_item(
                                        label = resources.getString(R.string.wire_details),
                                        icon = TablerIcons.InfoCircle,
                                        on_click = {
                                            finish_selection()
                                            details_message = single_message
                                        },
                                    )
                                    val single_starred = single_message.key in starred_keys
                                    aster_menu_item(
                                        label = resources.getString(if (single_starred) R.string.integ_unstar else R.string.integ_star),
                                        icon = if (single_starred) TablerIcons.StarOff else TablerIcons.Star,
                                        on_click = {
                                            finish_selection()
                                            toggle_star(single_message)
                                        },
                                    )
                                    val single_code = if (header_single.is_outgoing) null else remember(header_single.message.id, header_single.body) {
                                        thread_otp_codes.code(thread_otp_codes.key(header_single.message.id, header_single.body), header_single.body)
                                    }
                                    if (single_code != null) {
                                        aster_menu_item(
                                            label = resources.getString(R.string.thread_select_copy_code),
                                            icon = TablerIcons.Clipboard,
                                            on_click = {
                                                finish_selection()
                                                copy_code(single_code)
                                            },
                                        )
                                    }
                                    needs_divider = true
                                    val link_rows = single_links.distinctBy { it.kind }.filter { it.kind != thread_link_kind.date && it.kind != thread_link_kind.address }
                                    if (link_rows.isNotEmpty()) {
                                        aster_menu_divider()
                                        link_rows.forEach { link ->
                                            when (link.kind) {
                                                thread_link_kind.url -> {
                                                    aster_menu_item(
                                                        label = resources.getString(R.string.thread_select_open_link),
                                                        icon = TablerIcons.ExternalLink,
                                                        on_click = {
                                                            finish_selection()
                                                            if (link_opens_directly(link)) open_thread_link(context, link) else link_sheet = link
                                                        },
                                                    )
                                                    aster_menu_item(
                                                        label = resources.getString(R.string.thread_select_copy_link),
                                                        icon = TablerIcons.Link,
                                                        on_click = {
                                                            finish_selection()
                                                            copy_plain(context, link.value, resources.getString(R.string.thread_link_copied))
                                                        },
                                                    )
                                                }
                                                thread_link_kind.phone -> {
                                                    aster_menu_item(
                                                        label = resources.getString(R.string.thread_select_call_number, link.value),
                                                        icon = TablerIcons.Phone,
                                                        on_click = {
                                                            finish_selection()
                                                            open_thread_link(context, link)
                                                        },
                                                    )
                                                    aster_menu_item(
                                                        label = resources.getString(R.string.contact_add),
                                                        icon = TablerIcons.UserPlus,
                                                        on_click = {
                                                            finish_selection()
                                                            add_contact_from_link(context, link)
                                                        },
                                                    )
                                                    aster_menu_item(
                                                        label = resources.getString(R.string.contact_copy_number),
                                                        icon = TablerIcons.Copy,
                                                        on_click = {
                                                            finish_selection()
                                                            copy_plain(context, link.value, resources.getString(R.string.contact_number_copied))
                                                        },
                                                    )
                                                }
                                                thread_link_kind.email -> aster_menu_item(
                                                    label = resources.getString(R.string.thread_select_send_email),
                                                    icon = TablerIcons.Mail,
                                                    on_click = {
                                                        finish_selection()
                                                        open_thread_link(context, link)
                                                    },
                                                )
                                                thread_link_kind.tracking -> {
                                                    aster_menu_item(
                                                        label = resources.getString(R.string.thread_select_track),
                                                        icon = TablerIcons.Truck,
                                                        on_click = {
                                                            finish_selection()
                                                            open_thread_link(context, link)
                                                        },
                                                    )
                                                    aster_menu_item(
                                                        label = resources.getString(R.string.thread_select_copy_tracking),
                                                        icon = TablerIcons.Copy,
                                                        on_click = {
                                                            finish_selection()
                                                            copy_plain(context, link.value, resources.getString(R.string.thread_message_copied))
                                                        },
                                                    )
                                                }
                                                thread_link_kind.date, thread_link_kind.address -> Unit
                                            }
                                        }
                                    }
                                    val sender = single_message.address
                                    val unknown_sender = recipients.size > 1 || header_title.none { it.isLetter() }
                                    if (!header_single.is_outgoing && sender.any { it.isDigit() } && unknown_sender) {
                                        aster_menu_divider()
                                        val sender_link = thread_link(0, sender.length, thread_link_kind.phone, sender)
                                        if (recipients.size > 1) {
                                            val sender_hidden = remember_number_hidden(graph.contacts, sender)
                                            aster_menu_item(
                                                label = if (sender_hidden) resources.getString(R.string.thread_call) else resources.getString(R.string.thread_select_call_number, format_address(context, sender)),
                                                icon = TablerIcons.Phone,
                                                on_click = {
                                                    finish_selection()
                                                    open_thread_link(context, sender_link)
                                                },
                                            )
                                        }
                                        aster_menu_item(
                                            label = resources.getString(R.string.contact_add),
                                            icon = TablerIcons.UserPlus,
                                            on_click = {
                                                finish_selection()
                                                add_contact_from_link(context, sender_link)
                                            },
                                        )
                                        aster_menu_item(
                                            label = resources.getString(R.string.contact_copy_number),
                                            icon = TablerIcons.Copy,
                                            on_click = {
                                                finish_selection()
                                                copy_plain(context, sender, resources.getString(R.string.contact_number_copied))
                                            },
                                        )
                                    }
                                }
                                if (needs_divider) aster_menu_divider()
                                aster_menu_item(
                                    label = resources.getString(R.string.thread_select_all),
                                    icon = TablerIcons.ListCheck,
                                    enabled = select_all_enabled(header_items.size, items.size, history_complete),
                                    on_click = {
                                        show_select_menu = false
                                        val step = select_all_start(items.map { it.key }, history_complete)
                                        selected_keys = step.keys
                                        select_all_following = step.following
                                        if (step.load_history) vm.load_full_history()
                                    },
                                )
                                if (header_single != null && !header_single.is_outgoing && role.is_default) {
                                    aster_menu_divider()
                                    aster_menu_item(
                                        label = resources.getString(R.string.spam_report),
                                        icon = TablerIcons.Flag,
                                        destructive = true,
                                        on_click = {
                                            val target = header_single.message
                                            finish_selection()
                                            report_message = target
                                            show_report = true
                                        },
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(thread_header_height)
                            .padding(start = AsterSpacing.xs, end = AsterSpacing.xs),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AsterIconButton(
                            icon = TablerIcons.ChevronLeft,
                            content_description = resources.getString(R.string.action_back),
                            onClick = guarded_back,
                            tint = header_tint,
                            icon_size = 24,
                            auto_mirror = true,
                        )
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(SquircleShape(14.dp))
                                .then(if (resolved_thread > 0) Modifier.clickable(role = Role.Button, onClick = { open_contact_sheet() }) else Modifier)
                                .padding(horizontal = AsterSpacing.xs, vertical = AsterSpacing.xs),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (resolved_thread > 0) {
                                ContactAvatar(
                                    title = header_title,
                                    key = avatar_key,
                                    size = thread_header_avatar,
                                    photo_uri = photo_uri,
                                    is_group = recipients.size > 1,
                                    member_names = member_names,
                                )
                                Spacer(Modifier.width(AsterSpacing.md))
                            }
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = strip_bidi(header_title),
                                        fontSize = 18.sp,
                                        lineHeight = 24.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = header_tint,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    if (is_verified_sender(resolved_thread, avatar_key)) {
                                        Spacer(Modifier.width(verified_badge_gap))
                                        verified_badge(text_size = 16.sp)
                                    }
                                }
                                header_subtitle?.let { subtitle ->
                                    Text(
                                        text = subtitle,
                                        fontSize = 13.sp,
                                        lineHeight = 18.sp,
                                        color = header_subtitle_tint,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                        if (recipients.size == 1) {
                            AsterIconButton(
                                icon = TablerIcons.Phone,
                                tint = header_tint,
                                icon_size = 24,
                                content_description = resources.getString(R.string.thread_call),
                                onClick = {
                                    val dial = Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", recipients.first(), null))
                                    if (dial.resolveActivity(context.packageManager) != null) context.startActivity(dial)
                                },
                            )
                        }
                        if (resolved_thread > 0) {
                            Box {
                                AsterIconButton(
                                    icon = TablerIcons.DotsVertical,
                                    tint = header_tint,
                                    icon_size = 24,
                                    content_description = resources.getString(R.string.thread_more),
                                    onClick = { show_menu = true },
                                )
                                messages_menu(
                                    expanded = show_menu,
                                    on_dismiss = { show_menu = false },
                                    min_width = thread_menu_min_width,
                                    max_width = thread_menu_max_width,
                                    max_height = thread_menu_max_height,
                                ) {
                                    aster_menu_item(
                                        label = resources.getString(R.string.thread_details),
                                        icon = TablerIcons.InfoCircle,
                                        on_click = {
                                            show_menu = false
                                            open_contact_sheet()
                                        },
                                    )
                                    aster_menu_item(
                                        label = resources.getString(R.string.thread_search),
                                        icon = TablerIcons.Search,
                                        on_click = {
                                            show_menu = false
                                            emoji_open = false
                                            show_search = true
                                        },
                                    )
                                    aster_menu_item(
                                        label = resources.getString(if (prefs?.muted == true) R.string.notify_unmute else R.string.notify_mute_title),
                                        icon = if (prefs?.muted == true) TablerIcons.Bell else TablerIcons.BellOff,
                                        on_click = {
                                            show_menu = false
                                            if (prefs?.muted == true) vm.unmute() else show_mute = true
                                        },
                                    )
                                    aster_menu_item(
                                        label = resources.getString(if (blocked) R.string.spam_unblock else R.string.spam_block),
                                        icon = if (blocked) TablerIcons.CircleCheck else TablerIcons.Ban,
                                        enabled = recipients.isNotEmpty(),
                                        on_click = {
                                            show_menu = false
                                            vm.set_blocked(
                                                !blocked,
                                                resources.getString(if (blocked) R.string.spam_unblocked_notice else R.string.spam_blocked_notice, strip_bidi(header_title)),
                                            )
                                        },
                                    )
                                    aster_menu_item(
                                        label = resources.getString(R.string.thread_delete),
                                        icon = TablerIcons.Trash,
                                        destructive = true,
                                        enabled = role.is_default,
                                        on_click = {
                                            show_menu = false
                                            show_delete = true
                                        },
                                    )
                                    aster_menu_divider()
                                    aster_menu_item(
                                        label = resources.getString(R.string.ui_more_options),
                                        icon = TablerIcons.DotsVertical,
                                        on_click = {
                                            show_menu = false
                                            emoji_open = false
                                            keyboard?.hide()
                                            show_more_sheet = true
                                        },
                                    )
                                }
                            }
                        }
                        }
                    }
                }
            }
            AnimatedVisibility(
                visible = show_search,
                enter = fadeIn(thread_motion.enter(reduce_motion)) + expandVertically(thread_motion.size(reduce_motion)),
                exit = fadeOut(thread_motion.exit(reduce_motion)) + shrinkVertically(thread_motion.size(reduce_motion)),
            ) {
                val count_label = if (search_matches.isEmpty()) {
                    resources.getString(R.string.thread_search_none)
                } else {
                    resources.getString(R.string.thread_search_count, search_index + 1, search_matches.size)
                }
                incognito_text_input {
                thread_search_bar(
                    query = search_query,
                    on_query_change = { search_query = it },
                    match_count = search_matches.size,
                    current_index = search_index,
                    hint = resources.getString(R.string.thread_search_hint),
                    count_label = count_label,
                    previous_label = resources.getString(R.string.thread_search_previous),
                    next_label = resources.getString(R.string.thread_search_next),
                    close_label = resources.getString(R.string.thread_search_close),
                    on_previous = { if (search_matches.isNotEmpty()) search_index = (search_index - 1 + search_matches.size) % search_matches.size },
                    on_next = { if (search_matches.isNotEmpty()) search_index = (search_index + 1) % search_matches.size },
                    on_close = {
                        show_search = false
                        search_query = ""
                        keyboard?.hide()
                    },
                    modifier = Modifier.onFocusChanged { search_focused = it.hasFocus },
                )
                }
            }
            if (show_help) {
                thread_help_sheet(on_dismiss = { show_help = false })
            }
            if (show_add_people) {
                thread_add_people_screen(
                    existing = recipients,
                    existing_names = if (recipients.size == 1) listOf(header_title) else member_names.takeIf { it.size == recipients.size }.orEmpty(),
                    busy = adding_people,
                    on_dismiss = { if (!adding_people) show_add_people = false },
                    on_done = { people ->
                        if (!adding_people) {
                            adding_people = true
                            scope.launch {
                                val id = withContext(Dispatchers.IO) { graph.repository.get_or_create_thread_id(people) }
                                adding_people = false
                                show_add_people = false
                                if (id != null && id > 0) {
                                    on_open_thread(id)
                                } else {
                                    vm.show_notice(resources.getString(R.string.add_people_failed))
                                }
                            }
                        }
                    },
                )
            }
            if (show_theme) {
                thread_theme_sheet(
                    theme = theme,
                    wallpaper_uri = wallpaper,
                    on_dismiss = { show_theme = false },
                    on_pick_background = { background ->
                        if (theme.color != null) vm.set_theme_color(null)
                        vm.set_theme_background(background)
                        if (background == null) vm.set_wallpaper(null)
                    },
                    on_pick_photo = { launch_picker { pick_wallpaper.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) } },
                    on_use_photo = {
                        if (theme.color != null) vm.set_theme_color(null)
                        vm.set_theme_background(null)
                    },
                )
            }
            if (resolved_thread <= 0) {
                recipient_field(value = recipient_input, count = recipient_count, on_change = vm::update_recipient, on_focus = { recipient_focused = it })
            }
            RoleRequestPanel(graph, role)
            ScheduledMessagesBar(items = pending, on_open = { show_scheduled = true })
            val voice_state = graph.voice_playback.state.collectAsStateWithLifecycle()
            val play_label = resources.getString(R.string.wire_play)
            val pause_label = resources.getString(R.string.wire_pause)
            val voice_label = resources.getString(R.string.thread_voice_message)
            val voice_content: @Composable (Attachment, Color, Color) -> Unit = { attachment, bubble, text ->
                thread_voice_bubble(
                    attachment = attachment,
                    playback = voice_state,
                    on_toggle = { graph.voice_playback.toggle(attachment.uri, null) },
                    on_seek = { graph.voice_playback.seek(attachment.uri, it, null) },
                    on_speed = { graph.voice_playback.cycle_speed() },
                    accent = text,
                    on_accent = bubble,
                    text_color = text,
                    muted_color = lerp(bubble, text, 0.38f),
                    play_label = play_label,
                    pause_label = pause_label,
                    voice_label = voice_label,
                )
            }
            val ordered_keys = remember(reversed) { reversed.map { it.key } }
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clipToBounds()
                    .onGloballyPositioned { list_top = it.positionInRoot().y }
                    .thread_list_gestures(
                        reveal = reveal,
                        reveal_max_px = reveal_max_px,
                        rtl = rtl,
                        reduce_motion = reduce_motion,
                        reveal_enabled = true,
                        key_at = { y -> thread_key_at(row_bounds, list_top + y) },
                        can_drag_select = { anchor -> selection_mode || menu.key == anchor },
                        on_select_start = { anchor ->
                            if (menu.key == anchor) {
                                menu.close()
                                selected_keys = setOf(anchor)
                            }
                            drag_select.start(anchor)
                        },
                        on_select_move = { key ->
                            drag_select.move(key, selected_keys, ordered_keys)?.let { next ->
                                if (next != selected_keys) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    selected_keys = next
                                }
                            }
                        },
                        on_select_end = { drag_select.end() },
                        scroll_by = { list_state.scrollBy(it) },
                        reply_offset = reply_offset,
                        reply_enabled = role.is_default && !selection_mode && menu.key == null,
                        on_reply_start = { key -> reply_key = key },
                        on_reply_armed = { haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate) },
                        on_reply = { key -> start_reply(key) },
                    ),
            ) {
                LazyColumn(
                    state = list_state,
                    reverseLayout = true,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = AsterSpacing.md,
                        end = AsterSpacing.md,
                        top = AsterSpacing.sm,
                        bottom = AsterSpacing.sm,
                    ),
                ) {
                    itemsIndexed(reversed, key = { _, entry -> vm.display_key(entry.key) }, contentType = { _, entry -> if (entry.is_outgoing) "out" else "in" }) { index, item ->
                        val message = item.message
                        val shown_reactions = reaction_patches[item.key]?.badges ?: item.reactions
                        val download_shortcut = download_failures[message.id]?.let { mms_failure_reason(it).settings_shortcut() }
                        val first_member = item.members.first()
                        val older = reversed.getOrNull(index + 1)?.message
                        val newer = reversed.getOrNull(index - 1)?.members?.first()
                        val show_header = older == null || date_labels.needs_break(older.date, first_member.date)
                        val has_previous = older != null && !show_header && same_bubble_group(older, first_member, date_labels)
                        val has_next = newer != null && same_bubble_group(message, newer, date_labels)
                        val position = bubble_position(has_previous, has_next)
                        val status = message_status(message)
                        val status_label = when (status) {
                            bubble_status.sending -> resources.getString(R.string.thread_status_sending)
                            bubble_status.sent -> resources.getString(R.string.thread_status_sent)
                            bubble_status.delivered -> resources.getString(R.string.thread_status_delivered)
                            bubble_status.failed -> resources.getString(R.string.thread_status_not_sent)
                            bubble_status.none -> null
                        }
                        val time_label = remember(date_labels, message.date) { date_labels.time_label(message.date) }
                        val otp_key = remember(message.id, message.body) { thread_otp_codes.key(message.id, message.body) }
                        val otp_code: String? = produceState(
                            initialValue = if (message.is_outgoing) null else thread_otp_codes.peek(otp_key)?.code,
                            otp_key,
                            message.is_outgoing,
                        ) {
                            value = if (message.is_outgoing) null else withContext(Dispatchers.Default) { thread_otp_codes.code(otp_key, message.body) }
                        }.value
                        val message_links by remember_thread_links(message.id, message.body, message.date)
                        val group_thread = recipients.size > 1
                        val needs_sender_check = settings.link_previews && group_thread && !message.is_outgoing
                        val sender_is_contact by produceState(initialValue = false, message.address, needs_sender_check) {
                            value = needs_sender_check && message.address.isNotBlank() &&
                                withContext(Dispatchers.IO) { graph.contacts.lookup(message.address) != null }
                        }
                        val preview_allowed = link_preview_allowed(settings.link_previews, blocked_state, message.is_outgoing, group_thread, known_contact, sender_is_contact)
                        val preview_url = if (preview_allowed) remember(message_links, message.body) { thread_preview_url(preview_candidate_links(message_links, message.body, message.is_outgoing)) } else null
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .animateItem(
                                    fadeInSpec = null,
                                    placementSpec = if (reduce_motion) null else thread_motion.size(),
                                    fadeOutSpec = null,
                                )
                                .graphicsLayer {
                                    if (item.key in entry_keys.value) {
                                        val progress = entry_progress.floatValue
                                        alpha = progress.coerceIn(0f, 1f)
                                        translationY = (1f - progress) * entry_rise_offset.toPx()
                                    }
                                },
                        ) {
                            if (show_header) {
                                val day_label = remember(date_labels, first_member.date) { date_labels.break_label(first_member.date) }
                                thread_day_label(
                                    label = day_label,
                                    pill_color = if (painted) tones.pill else null,
                                    on_pill_color = if (painted) tones.on_scrim_muted else null,
                                )
                            }
                            if (shows_sender_label(recipients.size > 1, first_member, has_previous)) {
                                val sender_address = first_member.address
                                val unknown_label = resources.getString(R.string.thread_sender_unknown)
                                val sender_name by produceState(initialValue = "", sender_address) {
                                    value = withContext(Dispatchers.IO) {
                                        when {
                                            sender_address.isBlank() -> unknown_label
                                            else -> graph.contacts.lookup(sender_address)?.display_name?.takeIf { it.isNotBlank() }
                                                ?: format_address(context, sender_address)
                                        }
                                    }
                                }
                                if (sender_name.isNotEmpty()) {
                                    thread_sender_label(
                                        name = strip_bidi(sender_name),
                                        key = sender_address,
                                        color = if (painted) tones.on_scrim_muted else colors.text_tertiary,
                                    )
                                }
                            }
                            DisposableEffect(item.key) {
                                onDispose {
                                    row_bounds.remove(item.key)
                                    row_rects.remove(item.key)
                                }
                            }
                            Box(
                                Modifier
                                    .onGloballyPositioned {
                                        val at = it.positionInRoot()
                                        row_bounds[item.key] = at.y..(at.y + it.size.height)
                                        val rect = Rect(at.x, at.y, at.x + it.size.width, at.y + it.size.height)
                                        row_rects[item.key] = rect
                                        menu.track(item.key, rect)
                                    }
                                    .thread_menu_capture(menu, item.key, menu_layer),
                            ) {
                            thread_message_row(
                                message = message,
                                position = position,
                                status = status,
                                outgoing_color = outgoing_color,
                                incoming_color = incoming_color,
                                time_label = time_label,
                                status_label = status_label,
                                expanded = expanded_key == item.key && !selection_mode,
                                show_status = item.key == last_outgoing_key,
                                show_time = !has_next,
                                on_click = {
                                    if (selection_mode) {
                                        toggle_selected(item.key)
                                    } else {
                                        expanded_key = if (expanded_key == item.key) null else item.key
                                    }
                                },
                                on_long_click = {
                                    val rect = row_rects[item.key]
                                    if (message.id < 0) {
                                        if (message.key in pending_sends && rect != null && !selection_mode) {
                                            expanded_key = null
                                            emoji_open = false
                                            keyboard?.hide()
                                            menu.open(item.key, rect, item.is_outgoing)
                                        }
                                    } else if (selection_mode || rect == null) {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        if (selection_mode) toggle_selected(item.key) else selected_keys = setOf(item.key)
                                    } else {
                                        expanded_key = null
                                        emoji_open = false
                                        keyboard?.hide()
                                        menu.open(item.key, rect, item.is_outgoing)
                                    }
                                },
                                on_reaction_click = { emoji ->
                                    val own = shown_reactions.any { it.emoji == emoji && it.from_me }
                                    if (selection_mode) {
                                        toggle_selected(item.key)
                                    } else if (thread_reaction_total(shown_reactions) > 1) {
                                        reactions_sheet_key = item.key
                                    } else if (own && role.is_default) {
                                        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                                        apply_reaction(item, emoji, false)
                                    } else {
                                        row_rects[item.key]?.let { menu.open(item.key, it, item.is_outgoing) }
                                    }
                                },
                                on_retry = { if (role.is_default) vm.retry(message) },
                                pending_progress = pending_sends[message.key]?.let { entry -> { entry.progress(pending_clock) } },
                                retry_label = resources.getString(R.string.thread_status_not_sent_retry),
                                otp_code = otp_code,
                                copy_code_label = if (otp_code != null) resources.getString(R.string.thread_copy_code, otp_code) else "",
                                on_copy_code = { if (otp_code != null) copy_code(otp_code) },
                                search_query = if (show_search) search_query else "",
                                attachment_label = resources.getString(R.string.ui_attachment),
                                on_open_attachment = { if (selection_mode) toggle_selected(item.key) else open_attachment(it) },
                                downloading = message.id in downloading,
                                on_download = { if (role.is_default) vm.download(message) },
                                download_failed = message.id in download_failures,
                                download_label = download_failures[message.id]
                                    ?.let { context.with_mms_sim_name(resources.getString(mms_failure_reason(it).conversation_text, it), mms_failure_sim_name(message.sub_id, sims)) }
                                    ?: resources.getString(R.string.mms_download),
                                download_settings_label = download_shortcut?.let { resources.getString(it.label) },
                                on_download_settings = { if (selection_mode) toggle_selected(item.key) else download_shortcut?.open(context) },
                                downloading_label = resources.getString(R.string.mms_downloading),
                                play_label = play_label,
                                pause_label = pause_label,
                                voice_label = voice_label,
                                video_label = resources.getString(R.string.thread_video),
                                meta_color = if (painted) tones.on_scrim_muted else null,
                                links = message_links,
                                on_link_click = { link ->
                                    when {
                                        selection_mode -> toggle_selected(item.key)
                                        !link_opens_directly(link) -> link_sheet = link
                                        else -> open_thread_link(context, link)
                                    }
                                },
                                selection_mode = selection_mode,
                                selected = item.key in selected_keys,
                                reactions = shown_reactions,
                                reaction_pill_color = if (painted) tones.pill else null,
                                album = item.album,
                                voice_content = voice_content,
                                link_preview_content = if (preview_url == null) null else { bubble, on_bubble ->
                                    thread_link_preview_card(
                                        url = preview_url,
                                        bubble_color = bubble,
                                        text_color = on_bubble,
                                        enabled = !selection_mode,
                                        on_open = {
                                            message_links.firstOrNull { it.kind == thread_link_kind.url }?.let {
                                                if (link_opens_directly(it)) open_thread_link(context, it) else link_sheet = it
                                            }
                                        },
                                    )
                                },
                                text_scale = settings.bubble_text_scale,
                                modifier = Modifier
                                    .graphicsLayer {
                                        val swipe = if (reply_key == item.key) reply_offset.value else 0f
                                        translationX = if (rtl) reveal.value - swipe else swipe - reveal.value
                                    }
                                    .padding(
                                        bottom = when {
                                            shown_reactions.isNotEmpty() -> 14.dp
                                            has_next -> 2.dp
                                            else -> 12.dp
                                        },
                                    ),
                            )
                            if (reply_key == item.key && reply_offset.value > 0f) {
                                Icon(
                                    imageVector = TablerIcons.ArrowBackUp,
                                    contentDescription = null,
                                    tint = if (painted) tones.on_scrim else colors.text_secondary,
                                    modifier = Modifier
                                        .align(Alignment.CenterStart)
                                        .padding(start = AsterSpacing.xs)
                                        .size(thread_reply_icon)
                                        .graphicsLayer {
                                            val progress = (reply_offset.value / reply_trigger_px).coerceIn(0f, 1f)
                                            alpha = progress
                                            scaleX = 0.6f + 0.4f * progress
                                            scaleY = scaleX
                                        },
                                )
                            }
                            if (reveal_active && time_label.isNotEmpty()) {
                                Text(
                                    text = time_label,
                                    color = if (painted) tones.on_scrim_muted else colors.text_tertiary,
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp,
                                    maxLines = 1,
                                    modifier = Modifier
                                        .align(Alignment.CenterEnd)
                                        .clearAndSetSemantics { }
                                        .graphicsLayer {
                                            val shown = reveal.value
                                            alpha = (shown / reveal_max_px).coerceIn(0f, 1f)
                                            val rest = reveal_max_px - shown
                                            translationX = if (rtl) -rest else rest
                                        },
                                )
                            }
                            }
                        }
                    }
                }
                if (!messages_loaded && messages.isEmpty()) {
                    thread_loading_skeleton(
                        description = resources.getString(R.string.thread_loading_messages),
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                if (messages_loaded && messages.isEmpty() && pending.isEmpty()) {
                    Text(
                        text = resources.getString(R.string.thread_empty_start),
                        color = if (painted) tones.on_scrim_muted else colors.text_tertiary,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(horizontal = AsterSpacing.xl),
                    )
                }
                aster_jump_button(
                    visible = far_from_bottom,
                    direction = aster_jump_direction.down,
                    badge_count = unseen_count,
                    badge_overflow_label = resources.getString(R.string.thread_unseen_overflow),
                    content_description = if (unseen_count > 0) {
                        resources.getQuantityString(R.plurals.thread_jump_unseen, unseen_count, unseen_count)
                    } else {
                        resources.getString(R.string.thread_jump_to_bottom)
                    },
                    on_click = {
                        unseen_count = 0
                        glide_to(0)
                    },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(
                            end = AsterSpacing.lg - aster_jump_button_shadow_room,
                            bottom = AsterSpacing.sm,
                        ),
                )
            }
            Column(
                Modifier
                    .fillMaxWidth()
                    .then(
                        if (painted) Modifier else Modifier.background(colors.bg_primary),
                    ),
            ) {
            if (error != null) {
                Text(
                    text = send_error_text(context, error.orEmpty()),
                    color = colors.danger,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = AsterSpacing.lg, vertical = AsterSpacing.xs),
                )
            }
            if (notice != null) {
                Text(
                    text = notice.orEmpty(),
                    color = if (painted) tones.on_pill_muted else colors.text_secondary,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = AsterSpacing.lg, vertical = AsterSpacing.xs),
                )
            }
            if (pending_schedule != null) {
                pending_schedule_row(
                    text = resources.getString(R.string.sched_pending, format_schedule_time(context, pending_schedule ?: 0L)),
                    cancel_label = resources.getString(R.string.sched_cancel),
                    on_cancel = vm::clear_schedule,
                )
            }
            val reply_shown = reply_target
            if (role.is_default && reply_unsupported) {
                Text(
                    text = resources.getString(R.string.thread_reply_unsupported),
                    color = if (painted) tones.on_pill else colors.text_muted,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                )
            } else if (role.is_default) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = AsterSpacing.xs, bottom = AsterSpacing.sm),
                ) {
                AnimatedVisibility(
                    visible = show_subject,
                    enter = fadeIn(thread_motion.enter(reduce_motion)) + expandVertically(thread_motion.size(reduce_motion)),
                    exit = fadeOut(thread_motion.exit(reduce_motion)) + shrinkVertically(thread_motion.size(reduce_motion)),
                ) {
                    subject_field(
                        value = subject,
                        on_change = vm::set_subject,
                        container_color = Color.Transparent,
                        field_color = if (painted) tones.field else colors.bg_secondary,
                        field_surface = if (painted) Modifier.thread_glass_surface(theme, wallpaper, tones, subject_shape) else Modifier,
                        text_color = if (painted) tones.on_pill else colors.text_primary,
                        hint_color = if (painted) tones.on_pill_muted else colors.text_muted,
                        on_focus = { subject_focused = it },
                    )
                }
                val composing_mms = attachments.isNotEmpty() || (show_subject && subject.isNotBlank()) ||
                    (settings.group_mms && recipient_count > 1) || long_text_as_mms
                androidx.compose.runtime.key(vm, picked_sub_id, resolved_thread, prefs?.sub_id, settings.default_sub_id, role.ready) {
                    val satellite by remember(context) {
                        observe_satellite_sms(context.applicationContext) { vm.sending_sub_id(resolved_thread) }
                    }.collectAsStateWithLifecycle(initialValue = SatelliteSmsState.unknown)
                    val guidance = when {
                        satellite == SatelliteSmsState.unknown -> null
                        composing_mms -> R.string.satellite_mms_notice
                        satellite == SatelliteSmsState.restricted -> R.string.satellite_sms_restricted
                        else -> R.string.satellite_sms_notice
                    }
                    if (guidance != null) {
                        Text(
                            text = resources.getString(guidance),
                            color = if (painted) tones.on_pill else colors.text_secondary,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(horizontal = AsterSpacing.lg, vertical = AsterSpacing.xs)
                                .semantics { liveRegion = LiveRegionMode.Polite },
                        )
                    }
                }
                thread_composer(
                    draft = draft,
                    on_draft_change = vm::update_draft,
                    on_send = ::send_now,
                    has_content = has_content,
                    sending = sending,
                    accent = outgoing_color,
                    placeholder = resources.getString(R.string.thread_compose_hint),
                    send_label = resources.getString(R.string.thread_send),
                    plus_label = resources.getString(R.string.ui_attach),
                    emoji_label = resources.getString(R.string.thread_emoji),
                    keyboard_label = resources.getString(R.string.thread_keyboard),
                    camera_label = resources.getString(R.string.thread_quick_camera),
                    mic_label = resources.getString(R.string.thread_quick_mic),
                    emoji_open = emoji_open,
                    on_plus = { show_attach = true },
                    on_emoji = {
                        if (emoji_open) {
                            ime_pending = true
                            emoji_open = false
                            runCatching { composer_focus.requestFocus() }
                            keyboard?.show()
                        } else {
                            ime_pending = false
                            emoji_open = true
                            keyboard?.hide()
                        }
                    },
                    on_camera = { handle_attachment(attachment_kind.camera) },
                    on_video = ::record_video,
                    on_mic = { voice.start_locked() },
                    on_field_focused = {
                        if (emoji_open) {
                            ime_pending = true
                            emoji_open = false
                        }
                    },
                    segments_label = if (character_counter_on && draft.isNotEmpty() && !composing_mms && (segments.segments > 1 || segments.remaining_in_segment <= 20)) resources.getString(R.string.thread_segments, segments.remaining_in_segment, segments.segments) else null,
                    plus_open = show_attach,
                    attachments = if (attachments.isNotEmpty()) {
                        {
                            attachment_previews(
                                uris = attachments,
                                remove_label = resources.getString(R.string.wire_remove_attachment),
                                on_remove = vm::remove_attachment,
                            )
                        }
                    } else {
                        null
                    },
                    sim_label = sim_label,
                    on_sim_click = if (sims.size > 1) ({ show_sim_picker = true }) else null,
                    field_color = if (painted) tones.field else null,
                    text_color = if (painted) tones.on_pill else null,
                    hint_color = if (painted) tones.on_pill_muted else null,
                    icon_color = if (painted) tones.on_pill else null,
                    field_surface = if (painted) Modifier.thread_glass_surface(theme, wallpaper, tones, composer_capsule_shape) else Modifier,
                    text_state = text_state,
                    voice = voice,
                    on_voice_note = { uri ->
                        val shown = voice_note_shown(voice_shown, vm.attachments.value)
                        voice_shown = null
                        vm.add_attachment(uri) { if (voice_note_sends_now(shown, vm.attachments.value)) send_now() }
                    },
                    on_content_received = { vm.add_attachment(it) },
                    attach_menu = {
                        composer_attach_menu(
                            open = show_attach,
                            on_dismiss = { show_attach = false },
                            on_pick = {
                                show_attach = false
                                handle_attachment(it)
                            },
                            on_gif = gif_picker,
                        )
                    },
                    send_on_enter = settings.send_on_enter,
                    modifier = Modifier.onFocusChanged { composer_focused = it.hasFocus },
                    focus_requester = composer_focus,
                    on_field_pressed = {
                        if (emoji_open) {
                            ime_pending = true
                            emoji_open = false
                            keyboard?.show()
                        }
                    },
                    reply = if (reply_shown == null) null else {
                        {
                            thread_reply_preview(
                                title = resources.getString(R.string.thread_replying_to, reply_shown.name),
                                body = reply_shown.body,
                                accent = outgoing_color,
                                text_color = if (painted) tones.on_pill else colors.text_primary,
                                muted_color = if (painted) header_subtitle_tint else colors.text_secondary,
                                cancel_label = resources.getString(R.string.thread_reply_cancel),
                                on_cancel = { vm.set_reply_target(null) },
                            )
                        }
                    },
                )
                }
            } else {
                info_banner(
                    icon = TablerIcons.Lock,
                    text = resources.getString(R.string.thread_read_only),
                    title = resources.getString(R.string.ui_read_only_title),
                )
            }
            }
            thread_ime_slot(
                hold_panel = role.is_default && (emoji_open || ime_pending),
                show_panel = role.is_default && emoji_open,
                search_focused = emoji_focused,
                on_ime_settled = { ime_pending = false },
            ) { panel_height, compact ->
                thread_emoji_panel(
                    on_pick = text_state::insert,
                    on_backspace = text_state::backspace,
                    backspace_label = resources.getString(R.string.thread_emoji_backspace),
                    modifier = Modifier.onFocusChanged { emoji_focused = it.hasFocus },
                    on_gif = { vm.add_attachment(it) },
                    height = panel_height,
                    compact = compact,
                )
            }
        }
        val menu_item = menu.key?.let { key -> items.firstOrNull { it.key == key } }
        LaunchedEffect(menu.key, menu_item == null) {
            if (menu.key != null && menu_item == null) menu.dismiss_now()
        }
        if (menu_item != null) {
            val menu_message = menu_item.message
            val menu_body = menu_item.body
            val menu_reactions = reaction_patches[menu_item.key]?.badges ?: menu_item.reactions
            val menu_mine = remember(menu_reactions) { menu_reactions.filter { it.from_me }.mapTo(HashSet()) { it.emoji } }
            val menu_pending = pending_sends[menu_message.key]
            val menu_actions = if (menu_pending != null) {
                buildList {
                    add(thread_menu_action(resources.getString(R.string.send_undo_action), TablerIcons.ArrowBackUp) {
                        menu.close()
                        vm.undo_send(menu_message.key)
                    })
                    if (menu_body.isNotBlank()) {
                        add(thread_menu_action(resources.getString(R.string.thread_copy), TablerIcons.Copy) {
                            menu.close()
                            copy_plain(context, menu_body, resources.getString(R.string.thread_message_copied))
                        })
                    }
                }
            } else buildList {
                if (menu_body.isNotBlank()) {
                    add(thread_menu_action(resources.getString(R.string.thread_copy), TablerIcons.Copy) {
                        menu.close()
                        copy_plain(context, menu_body, resources.getString(R.string.thread_message_copied))
                    })
                    add(thread_menu_action(resources.getString(R.string.wire_forward), TablerIcons.ArrowForwardUp) {
                        menu.close()
                        on_forward(menu_body)
                    })
                    add(thread_menu_action(resources.getString(R.string.thread_select_share), TablerIcons.Share) {
                        menu.close()
                        val share = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, menu_body)
                        try {
                            context.startActivity(Intent.createChooser(share, null))
                        } catch (e: ActivityNotFoundException) {
                            vm.show_notice(resources.getString(R.string.thread_share_failed))
                        }
                    })
                }
                add(thread_menu_action(resources.getString(R.string.thread_menu_select), TablerIcons.ListCheck) {
                    menu.close()
                    selected_keys = setOf(menu_item.key)
                })
                add(thread_menu_action(resources.getString(R.string.wire_details), TablerIcons.InfoCircle) {
                    menu.close()
                    details_message = menu_message
                })
                val menu_starred = menu_message.key in starred_keys
                add(
                    thread_menu_action(
                        resources.getString(if (menu_starred) R.string.integ_unstar else R.string.integ_star),
                        if (menu_starred) TablerIcons.StarOff else TablerIcons.Star,
                    ) {
                        menu.close()
                        toggle_star(menu_message)
                    },
                )
                if (!menu_item.is_outgoing && role.is_default) {
                    add(thread_menu_action(resources.getString(R.string.spam_report), TablerIcons.Flag, destructive = true) {
                        menu.close()
                        report_message = menu_message
                        show_report = true
                    })
                }
                if (role.is_default) {
                    add(thread_menu_action(resources.getString(R.string.action_delete), TablerIcons.Trash, destructive = true) {
                        menu.close()
                        if (settings.confirm_delete) {
                            selected_keys = setOf(menu_item.key)
                            menu_delete = true
                            show_delete_selected = true
                        } else {
                            delete_now(menu_item.members)
                        }
                    })
                }
            }
            thread_message_menu(
                state = menu,
                layer = menu_layer,
                mine = menu_mine,
                actions = menu_actions,
                reactions_enabled = role.is_default && menu_pending == null,
                on_react = { emoji -> apply_reaction(menu_item, emoji, emoji !in menu_mine) },
                react_label = { resources.getString(R.string.thread_react_with, it) },
                more_label = resources.getString(R.string.thread_menu_more_reactions),
                dismiss_label = resources.getString(R.string.thread_menu_dismiss),
                backspace_label = resources.getString(R.string.thread_emoji_backspace),
            )
        }
    }
    link_sheet?.let { link ->
        thread_link_sheet(link = link, on_dismiss = { link_sheet = null })
    }
    reactions_sheet_key?.let { sheet_key ->
        val sheet_item = items.firstOrNull { it.key == sheet_key }
        val sheet_badges = sheet_item?.let { reaction_patches[it.key]?.badges ?: it.reactions }.orEmpty()
        if (sheet_item == null || sheet_badges.isEmpty()) {
            LaunchedEffect(sheet_key) { reactions_sheet_key = null }
        } else {
            val other_name = if (recipients.size == 1) strip_bidi(header_title) else null
            thread_reactions_sheet(
                title = resources.getString(R.string.thread_reactions_title),
                entries = thread_reaction_entries(sheet_badges, resources.getString(R.string.notification_you)) { count ->
                    if (other_name != null && count == 1) other_name else resources.getQuantityString(R.plurals.thread_reactions_people, count, count)
                },
                remove_label = resources.getString(R.string.thread_reactions_tap_remove),
                can_remove = role.is_default,
                on_remove = { emoji ->
                    haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                    apply_reaction(sheet_item, emoji, false)
                },
                on_dismiss = { reactions_sheet_key = null },
            )
        }
    }

    if (show_delete) {
        AsterAlertDialog(
            on_dismiss = { show_delete = false },
            title = resources.getString(R.string.thread_delete_confirm_title),
            message = resources.getString(
                if (LocalPrefs.recycle_bin_enabled(context)) R.string.ui_delete_threads_body_recycle else R.string.thread_delete_confirm_body,
            ),
            confirm_label = resources.getString(R.string.action_delete),
            cancel_label = resources.getString(R.string.action_cancel),
            confirm_style = DialogConfirmStyle.destructive,
            on_confirm = {
                show_delete = false
                vm.delete_thread(resources.getString(R.string.ui_delete_conversation_failed), on_back)
            },
        )
    }
    if (show_rename) {
        var rename_value by rememberSaveable { mutableStateOf(prefs?.custom_title.orEmpty()) }
        AsterAlertDialog(
            on_dismiss = { show_rename = false },
            title = resources.getString(R.string.thread_rename_title),
            confirm_label = resources.getString(R.string.thread_rename_save),
            cancel_label = resources.getString(R.string.action_cancel),
            on_confirm = {
                show_rename = false
                vm.set_custom_title(rename_value)
            },
            extra_content = {
                AsterTextField(
                    value = rename_value,
                    onValueChange = { rename_value = it.take(rename_max_length) },
                    placeholder = resources.getString(R.string.thread_rename_hint),
                    helper_text = resources.getString(R.string.thread_rename_helper),
                    keyboard_options = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
            },
        )
    }
    if (show_report) {
        thread_report_spam_dialog(
            on_dismiss = {
                show_report = false
                report_message = null
            },
            on_confirm = { send_to_carrier ->
                show_report = false
                vm.report_spam(
                    message = report_message,
                    send_to_carrier = send_to_carrier,
                    on_reported = resources.getString(R.string.report_spam_done),
                    on_reported_carrier = resources.getString(R.string.report_spam_done_carrier),
                    on_failed = resources.getString(R.string.report_spam_carrier_failed),
                )
                report_message = null
            },
        )
    }
    if (show_location) {
        LocationShareSheet(
            on_send = { fix ->
                show_location = false
                vm.append_location(fix.latitude, fix.longitude)
            },
            on_dismiss = { show_location = false },
        )
    }
    if (show_schedule_sheet) {
        ScheduleSendSheet(
            on_schedule = { send_at ->
                show_schedule_sheet = false
                vm.set_schedule(
                    send_at = send_at,
                    on_invalid_address = resources.getString(R.string.thread_invalid_address),
                    on_past = resources.getString(R.string.sched_past_time),
                    on_done = resources.getString(R.string.wire_scheduled_saved),
                    quote = current_quote(),
                )
                if (!graph.scheduled.can_schedule_exact() && graph.scheduled.exact_alarm_settings_intent() != null) show_exact_prompt = true
            },
            on_dismiss = { show_schedule_sheet = false },
        )
    }
    if (show_exact_prompt) {
        AsterAlertDialog(
            on_dismiss = { show_exact_prompt = false },
            title = resources.getString(R.string.send_scheduled_exact_title),
            message = resources.getString(R.string.send_scheduled_exact_body),
            confirm_label = resources.getString(R.string.send_scheduled_exact_action),
            cancel_label = resources.getString(R.string.action_cancel),
            on_confirm = {
                show_exact_prompt = false
                guard {
                    graph.scheduled.exact_alarm_settings_intent()?.let { intent ->
                        try {
                            context.startActivity(intent)
                        } catch (_: ActivityNotFoundException) {
                        }
                    }
                }
            },
        )
    }
    if (show_scheduled && pending.isNotEmpty() && editing == null) {
        ScheduledMessagesSheet(
            items = pending,
            on_send_now = { vm.send_scheduled_now(it.id, resources.getString(R.string.sched_failed)) },
            on_edit = { editing = it },
            on_delete = { vm.cancel_scheduled(it.id, resources.getString(R.string.send_scheduled_delete_refused)) { show_scheduled = false } },
            on_dismiss = { show_scheduled = false },
        )
    }
    editing?.let { item ->
        ScheduledMessageEditSheet(
            item = item,
            on_save = { body, at ->
                vm.update_scheduled(item.id, body, at, resources.getString(R.string.sched_past_time), resources.getString(R.string.sched_failed))
                editing = null
            },
            on_dismiss = { editing = null },
        )
    }
    if (show_contact_sheet) {
        contact_options_sheet(
            title = strip_bidi(header_title),
            recipients = recipients,
            avatar_key = avatar_key,
            is_group = recipients.size > 1,
            pinned = false,
            muted = prefs?.muted == true,
            blocked = blocked,
            can_modify = recipients.isNotEmpty(),
            on_dismiss = { show_contact_sheet = false },
            on_pin = {},
            on_mute = {},
            on_block = { block ->
                vm.set_blocked(
                    block,
                    resources.getString(if (block) R.string.spam_blocked_notice else R.string.spam_unblocked_notice, strip_bidi(header_title)),
                )
            },
            on_delete = { show_delete = true },
            on_open_settings = on_open_settings,
            photo_uri = photo_uri,
            member_names = member_names,
            on_notice = { vm.show_notice(it) },
            on_open_details = on_open_details,
        )
    }
    if (show_more_sheet) {
        AsterBottomSheet(on_dismiss = { show_more_sheet = false }, title = resources.getString(R.string.ui_more_options)) {
            AsterSheetRow(
                label = resources.getString(R.string.thread_rename),
                icon = TablerIcons.Pencil,
                on_click = {
                    show_more_sheet = false
                    show_rename = true
                },
            )
            AsterSheetRow(
                label = resources.getString(R.string.thread_chat_theme),
                icon = TablerIcons.Palette,
                on_click = {
                    show_more_sheet = false
                    show_theme = true
                },
            )
            if (recipients.isNotEmpty()) {
                AsterSheetRow(
                    label = resources.getString(R.string.thread_add_people),
                    icon = TablerIcons.UserPlus,
                    on_click = {
                        show_more_sheet = false
                        show_add_people = true
                    },
                )
            }
            AsterSheetRow(
                label = resources.getString(if (show_subject) R.string.thread_hide_subject else R.string.thread_show_subject),
                icon = TablerIcons.LetterCase,
                on_click = {
                    show_more_sheet = false
                    vm.toggle_subject()
                },
            )
            AsterSheetRow(
                label = resources.getString(R.string.notify_conversation_settings),
                icon = TablerIcons.Settings,
                on_click = {
                    show_more_sheet = false
                    try {
                        context.startActivity(graph.notifier.conversation_settings_intent(resolved_thread, strip_bidi(header_title)))
                    } catch (e: ActivityNotFoundException) {
                        vm.show_notice(resources.getString(R.string.wire_open_failed))
                    }
                },
            )
            AsterSheetRow(
                label = resources.getString(R.string.inbox_mark_unread),
                icon = TablerIcons.Mail,
                enabled = role.is_default && resolved_thread > 0,
                on_click = {
                    show_more_sheet = false
                    vm.mark_unread(on_back)
                },
            )
            AsterSheetRow(
                label = resources.getString(if (archived) R.string.ui_action_unarchive else R.string.ui_action_archive),
                icon = TablerIcons.Archive,
                enabled = role.is_default,
                on_click = {
                    show_more_sheet = false
                    if (archived) vm.unarchive(resources.getString(R.string.inbox_unarchived_one)) else vm.archive(on_back)
                },
            )
            if (blocked) {
                AsterSheetRow(
                    label = resources.getString(R.string.spam_mark_known),
                    icon = TablerIcons.ShieldCheck,
                    enabled = role.is_default && recipients.isNotEmpty(),
                    on_click = {
                        show_more_sheet = false
                        vm.mark_not_spam(resources.getString(R.string.spam_moved_to_inbox))
                    },
                )
            } else {
                AsterSheetRow(
                    label = resources.getString(R.string.spam_report),
                    icon = TablerIcons.Flag,
                    enabled = role.is_default && recipients.isNotEmpty(),
                    on_click = {
                        show_more_sheet = false
                        report_message = null
                        show_report = true
                    },
                )
            }
            AsterSheetRow(
                label = resources.getString(R.string.thread_help),
                icon = TablerIcons.Lifebuoy,
                on_click = {
                    show_more_sheet = false
                    show_help = true
                },
            )
        }
    }
    if (show_mute) {
        AsterBottomSheet(on_dismiss = { show_mute = false }, title = resources.getString(R.string.notify_mute_title)) {
            if (prefs?.muted == true) {
                val until = muted_until
                AsterSheetRow(
                    label = resources.getString(R.string.notify_unmute),
                    subtitle = if (until != null) {
                        resources.getString(R.string.notify_muted_until, format_schedule_time(context, until))
                    } else {
                        resources.getString(R.string.notify_muted_always)
                    },
                    icon = TablerIcons.Bell,
                    on_click = {
                        show_mute = false
                        vm.unmute()
                    },
                )
            }
            MuteDuration.entries.forEach { duration ->
                AsterSheetRow(
                    label = resources.getString(duration.label),
                    icon = TablerIcons.BellOff,
                    on_click = {
                        show_mute = false
                        vm.mute(duration)
                    },
                )
            }
        }
    }
    if (show_sim_picker) {
        AsterBottomSheet(on_dismiss = { show_sim_picker = false }, title = resources.getString(R.string.ui_sim_pick_title)) {
            sims.forEach { sim ->
                AsterSheetRow(
                    label = sim.display_name.ifBlank { resources.getString(R.string.thread_sim_label, sim.slot + 1) },
                    subtitle = sim.carrier.ifBlank { null },
                    icon = TablerIcons.DeviceMobile,
                    on_click = {
                        vm.pick_sim(sim.sub_id)
                        show_sim_picker = false
                    },
                )
            }
        }
    }
    if (show_delete_selected) {
        val targets = selected_items.flatMap { it.members }
        AsterAlertDialog(
            on_dismiss = {
                show_delete_selected = false
                if (menu_delete) {
                    menu_delete = false
                    finish_selection()
                }
            },
            title = resources.getQuantityString(R.plurals.thread_select_delete_title, targets.size, targets.size),
            message = resources.getQuantityString(
                if (LocalPrefs.recycle_bin_enabled(context)) R.plurals.thread_select_delete_body_recycle else R.plurals.thread_select_delete_body,
                targets.size,
            ),
            confirm_label = resources.getString(R.string.action_delete),
            cancel_label = resources.getString(R.string.action_cancel),
            confirm_style = DialogConfirmStyle.destructive,
            on_confirm = {
                show_delete_selected = false
                menu_delete = false
                delete_now(targets)
            },
        )
    }
    val shown_details = details_message
    val details_delivered_at by produceState<Long?>(initialValue = null, shown_details?.key) {
        val target = shown_details
        value = if (target == null || target.delivery != DeliveryState.delivered) null else withContext(Dispatchers.IO) { DeliveryReports.delivered_at(context, target) }
    }
    if (shown_details != null) {
        val sim_name = sims.firstOrNull { it.sub_id == shown_details.sub_id }?.display_name?.ifBlank { null }
            ?: shown_details.sub_id.toString()
        AsterAlertDialog(
            on_dismiss = { details_message = null },
            title = resources.getString(R.string.wire_details_title),
            message = listOfNotNull(
                resources.getString(R.string.wire_details_date, format_schedule_time(context, shown_details.date)),
                resources.getString(R.string.wire_details_sim, sim_name),
                resources.getString(R.string.wire_details_box, box_label(context, shown_details.box)),
                details_delivered_at?.let { resources.getString(R.string.send_status_delivered_at, format_schedule_time(context, it)) },
            ).joinToString("\n"),
            confirm_label = resources.getString(R.string.action_ok),
            on_confirm = { details_message = null },
        )
    }
}

private const val notice_duration_ms = 4_000L

private const val rename_max_length = 100

private fun copy_plain(context: Context, text: String, notice: String) {
    copy_sensitive(context, text)
    if (copy_needs_notice(Build.VERSION.SDK_INT)) app_toast.show(context, notice)
}
private const val focus_highlight_ms = 1_500L

private const val near_bottom_items = 3
private const val jump_min_items = 24
private const val load_older_threshold = 15

@Composable
private fun thread_ime_slot(
    hold_panel: Boolean,
    show_panel: Boolean,
    search_focused: Boolean,
    on_ime_settled: () -> Unit,
    panel: @Composable (Dp, Boolean) -> Unit,
) {
    val density = LocalDensity.current
    val ime_px = WindowInsets.ime.getBottom(density)
    val nav_px = WindowInsets.navigationBars.getBottom(density)
    val panel_height = remember_keyboard_height() ?: thread_emoji_default_height
    val panel_px = with(density) { panel_height.roundToPx() }
    val compact_px = with(density) { thread_emoji_compact_height.roundToPx() }
    val settled = ime_px >= panel_px + nav_px
    LaunchedEffect(settled) { if (settled) on_ime_settled() }
    val compact = show_panel && search_focused && ime_px > nav_px
    val slot_px = when {
        compact -> max(ime_px + compact_px, panel_px + nav_px)
        hold_panel -> max(ime_px, panel_px + nav_px)
        else -> max(ime_px, nav_px)
    }
    Box(
        Modifier
            .fillMaxWidth()
            .height(with(density) { slot_px.toDp() }),
    ) {
        if (show_panel) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .offset { IntOffset(0, if (compact) (slot_px - ime_px - compact_px).coerceAtLeast(0) else 0) },
            ) {
                panel(if (compact) thread_emoji_compact_height else panel_height, compact)
            }
        }
    }
}
private const val printable_min = 0x20
private const val delete_code = 0x7f

@Composable
private fun thread_loading_skeleton(description: String, modifier: Modifier = Modifier) {
    val state = shimmer_state()
    Column(
        modifier = modifier
            .skeleton_reveal()
            .padding(horizontal = AsterSpacing.lg, vertical = AsterSpacing.md)
            .clearAndSetSemantics { contentDescription = description },
        verticalArrangement = Arrangement.spacedBy(AsterSpacing.sm, Alignment.Bottom),
    ) {
        skeleton_widths.forEachIndexed { index, fraction ->
            val outgoing = index % 3 == 1
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .height(36.dp)
                    .align(if (outgoing) Alignment.End else Alignment.Start)
                    .shimmer(state, RoundedCornerShape(18.dp)),
            )
        }
    }
}

private val skeleton_widths = listOf(0.55f, 0.4f, 0.7f, 0.5f, 0.35f, 0.62f, 0.45f)

private val selection_saver = Saver<Set<String>, ArrayList<String>>(
    save = { ArrayList(it) },
    restore = { it.toSet() },
)

internal suspend fun vcard_uri_for(context: Context, contact: Uri): Uri? = withContext(Dispatchers.IO) {
    try {
        context.contentResolver.query(contact, arrayOf(ContactsContract.Contacts.LOOKUP_KEY), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }?.let { Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_VCARD_URI, it) }
    } catch (e: RuntimeException) {
        SafeLog.w("contact card lookup failed: ${e.javaClass.simpleName}")
        null
    }
}

private fun box_label(context: Context, box: MessageBox): String = context.getString(
    when (box) {
        MessageBox.inbox -> R.string.wire_box_inbox
        MessageBox.sent -> R.string.wire_box_sent
        MessageBox.outbox -> R.string.wire_box_outbox
        MessageBox.failed -> R.string.wire_box_failed
        MessageBox.queued -> R.string.wire_box_queued
        MessageBox.draft -> R.string.wire_box_draft
    },
)

private fun send_error_text(context: Context, reason: String): String = when (reason) {
    MmsSender.reason_too_large -> context.getString(R.string.mms_too_large)
    MmsSender.reason_empty, MmsSender.reason_provider -> context.getString(R.string.mms_send_failed)
    MmsSender.reason_attachment_missing -> context.getString(R.string.mms_attachment_missing)
    SmsSender.reason_not_default -> context.getString(R.string.send_not_default)
    ThreadViewModel.error_send_failed -> context.getString(R.string.ui_send_failed)
    ThreadViewModel.error_partial_failed -> context.getString(R.string.ui_send_partial)
    ThreadViewModel.error_attachment_too_large -> context.getString(R.string.ui_attachment_too_large)
    ThreadViewModel.error_attachment_failed -> context.getString(R.string.composer_attach_failed)
    ThreadViewModel.error_wallpaper_failed -> context.getString(R.string.ui_wallpaper_failed)
    else -> reason
}

@Composable
private fun pending_schedule_row(text: String, cancel_label: String, on_cancel: () -> Unit) {
    val colors = local_aster_colors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = inbox_card_horizontal_margin, vertical = AsterSpacing.xs)
            .background(colors.accent_container, SquircleShape(18.dp))
            .padding(start = AsterSpacing.lg, end = AsterSpacing.xs, top = AsterSpacing.xs, bottom = AsterSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AsterSpacing.sm),
    ) {
        Icon(imageVector = TablerIcons.CalendarTime, contentDescription = null, tint = colors.on_accent_container, modifier = Modifier.size(20.dp))
        Text(
            text = text,
            fontSize = 14.sp,
            color = colors.on_accent_container,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        AsterIconButton(icon = TablerIcons.X, content_description = cancel_label, onClick = on_cancel, tint = colors.on_accent_container)
    }
}

@Composable
private fun attachment_previews(uris: List<String>, remove_label: String, on_remove: (String) -> Unit) {
    val colors = local_aster_colors.current
    val context = LocalContext.current
    val edge_px = with(LocalDensity.current) { attachment_preview_size.roundToPx() }
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = AsterSpacing.sm, end = AsterSpacing.sm, top = AsterSpacing.sm, bottom = 0.dp),
        horizontalArrangement = Arrangement.spacedBy(AsterSpacing.sm),
    ) {
        items(uris, key = { it }) { uri ->
            val mime by produceState(initialValue = "", uri) {
                value = withContext(Dispatchers.IO) { context.contentResolver.getType(Uri.parse(uri)).orEmpty() }
            }
            val is_visual = mime.startsWith("image/") || mime.startsWith("video/")
            Box(
                modifier = Modifier
                    .size(attachment_preview_size)
                    .clip(SquircleShape(16.dp))
                    .background(colors.bg_secondary),
                contentAlignment = Alignment.Center,
            ) {
                if (is_visual) {
                    AsyncImage(
                        model = remember(uri, edge_px) { preview_request(context, uri, edge_px) },
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(
                        imageVector = TablerIcons.Paperclip,
                        contentDescription = null,
                        tint = colors.text_secondary,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(5.dp)
                        .size(attachment_remove_size)
                        .clip(CircleShape)
                        .background(colors.bg_primary)
                        .clickable(role = Role.Button, onClick = { on_remove(uri) }),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = TablerIcons.X,
                        contentDescription = remove_label,
                        tint = colors.text_primary,
                        modifier = Modifier.size(13.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun recipient_field(value: String, count: Int, on_change: (String) -> Unit, on_focus: (Boolean) -> Unit) {
    val colors = local_aster_colors.current
    val resources = LocalResources.current
    Column {
        Box(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = AsterSpacing.lg, vertical = AsterSpacing.xs)
                .background(search_field_bg_color(colors), SquircleShape(24.dp))
                .padding(horizontal = AsterSpacing.lg, vertical = 14.dp),
        ) {
            val hint = resources.getString(R.string.thread_to_hint)
            if (value.isEmpty()) {
                Text(hint, color = colors.text_muted, fontSize = 16.sp, modifier = Modifier.clearAndSetSemantics { })
            }
            incognito_text_input {
                BasicTextField(
                    value = value,
                    onValueChange = on_change,
                    singleLine = true,
                    textStyle = TextStyle(color = colors.text_primary, fontSize = 16.sp),
                    cursorBrush = SolidColor(colors.accent_blue),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { on_focus(it.isFocused) }
                        .semantics { contentDescription = hint },
                )
            }
        }
        if (count > 1) {
            Text(
                resources.getQuantityString(R.plurals.thread_recipient_count, count, count),
                color = colors.text_muted,
                fontSize = 13.sp,
                modifier = Modifier.padding(horizontal = AsterSpacing.xxl, vertical = AsterSpacing.xs),
            )
        }
    }
}

internal fun typed_recipient_count(input: String): Int = input.split(',', ';', '\n').count { it.isNotBlank() }

@Composable
private fun subject_field(
    value: String,
    on_change: (String) -> Unit,
    container_color: Color,
    field_color: Color,
    text_color: Color,
    hint_color: Color,
    on_focus: (Boolean) -> Unit,
    field_surface: Modifier = Modifier,
) {
    val colors = local_aster_colors.current
    val resources = LocalResources.current
    Box(
        Modifier
            .fillMaxWidth()
            .background(container_color)
            .padding(start = 56.dp, end = 60.dp, top = AsterSpacing.xs, bottom = 0.dp)
            .clip(subject_shape)
            .then(field_surface)
            .background(field_color, subject_shape)
            .padding(horizontal = AsterSpacing.lg, vertical = 10.dp),
    ) {
        val hint = resources.getString(R.string.thread_subject_hint)
        if (value.isEmpty()) {
            Text(hint, color = hint_color, fontSize = 15.sp, modifier = Modifier.clearAndSetSemantics { })
        }
        incognito_text_input {
            BasicTextField(
                value = value,
                onValueChange = on_change,
                singleLine = true,
                textStyle = TextStyle(color = text_color, fontSize = 15.sp),
                cursorBrush = SolidColor(colors.accent_blue),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { on_focus(it.isFocused) }
                    .semantics { contentDescription = hint },
            )
        }
    }
}

@Composable
private fun info_banner(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String, title: String? = null) {
    val colors = local_aster_colors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = inbox_card_horizontal_margin, vertical = AsterSpacing.xs)
            .background(inbox_card_color(colors), SquircleShape(18.dp))
            .padding(AsterSpacing.lg),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AsterSpacing.md),
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = colors.text_secondary, modifier = Modifier.size(22.dp))
        Column {
            if (title != null) {
                Text(text = title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = colors.text_primary)
                Spacer(Modifier.height(2.dp))
            }
            Text(text = text, fontSize = 14.sp, lineHeight = 20.sp, color = colors.text_secondary)
        }
    }
}

internal fun link_opens_directly(link: thread_link): Boolean =
    link.kind != thread_link_kind.phone && !thread_link_needs_review(link)

internal fun link_preview_allowed(
    enabled: Boolean,
    blocked: Boolean?,
    outgoing: Boolean,
    group_thread: Boolean,
    thread_has_contact: Boolean,
    sender_is_contact: Boolean,
): Boolean = enabled && blocked == false && (outgoing || if (group_thread) sender_is_contact else thread_has_contact)

internal fun voice_note_shown(at_start: List<String>?, now: List<String>): List<String> = at_start ?: now.toList()

internal fun voice_note_sends_now(shown: List<String>, current: List<String>): Boolean =
    current.size == shown.size + 1 && current.subList(0, shown.size) == shown

private const val quote_openers = "\"\u201C\u201E\u00AB\u2018'"
private const val quote_closers = "\"\u201D\u201C\u00BB\u2019'"

internal fun quoted_reply_length(body: String): Int {
    val line_end = body.indexOf('\n')
    if (line_end <= 0) return 0
    val first = body.substring(0, line_end).trim()
    if (first.length < 2 || first.first() !in quote_openers || first.last() !in quote_closers) return 0
    return line_end + 1
}

internal fun preview_candidate_links(links: List<thread_link>, body: String, outgoing: Boolean): List<thread_link> {
    if (!outgoing) return links
    val quoted = quoted_reply_length(body)
    return if (quoted == 0) links else links.filter { it.start >= quoted }
}
