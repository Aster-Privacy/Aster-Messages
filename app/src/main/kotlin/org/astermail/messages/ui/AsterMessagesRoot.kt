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

package org.astermail.messages.ui

import androidx.compose.runtime.saveable.rememberSaveable
import androidx.navigation.NavHostController
import org.astermail.android.design.components.app_toast_host
import androidx.lifecycle.Lifecycle
import android.app.Activity
import android.content.Intent
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NamedNavArgument
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import org.astermail.android.design.AsterTheme
import org.astermail.android.design.AsterThemeMode
import org.astermail.android.design.ColorThemeId
import org.astermail.android.design.dynamic_color_supported
import org.astermail.android.design.apply_system_bars
import org.astermail.android.design.aster_reduce_motion
import org.astermail.android.design.local_aster_colors
import org.astermail.messages.sms.contacts.local_hide_contact_numbers
import org.astermail.messages.sync_app_night_mode
import org.astermail.messages.account.AccountGraph
import org.astermail.messages.account.AccountState
import org.astermail.messages.account.lock.LockGate
import org.astermail.messages.sms.ui.composer.composer_voice_hold
import org.astermail.messages.account.ui.AccountHeaderAvatar
import org.astermail.messages.account.ui.AccountSection
import org.astermail.messages.account.ui.SignInScreen
import org.astermail.messages.account.ui.register.RegisterScreen
import org.astermail.messages.sms.R
import org.astermail.messages.sms.SmsGraph
import org.astermail.messages.sms.audio.VoicePlaybackPrivacy
import org.astermail.messages.sms.backup.BackupFormat
import org.astermail.messages.sms.notify.MuteDuration
import org.astermail.messages.sms.notify.ThreadLaunchToken
import org.astermail.messages.sms.notify.ThreadMute
import org.astermail.messages.sms.settings.ThemeBoot
import org.astermail.messages.sms.settings.ThemeModeChoice
import org.astermail.messages.sms.spam.SpamFolderScreen
import org.astermail.messages.sms.spam.SpamTargets
import org.astermail.messages.sms.recycle.RecycleBinScreen
import org.astermail.messages.sms.ui.AsterChannelScreen
import org.astermail.messages.sms.ui.ConversationDetailsScreen
import org.astermail.messages.sms.ui.ConversationListScreen
import org.astermail.messages.sms.ui.NewConversationScreen
import org.astermail.messages.sms.ui.SearchScreen
import org.astermail.messages.sms.ui.BlockedNumbersScreen
import org.astermail.messages.sms.ui.SettingsScreen
import org.astermail.messages.sms.ui.ThreadScreen
import org.astermail.messages.sms.ui.backup_create_passphrase_dialog
import org.astermail.messages.sms.ui.backup_enter_passphrase_dialog
import org.astermail.messages.sms.ui.backup_plain_export_dialog
import org.astermail.messages.sms.ui.components.local_contact_photo_cache
import org.astermail.messages.sms.ui.motion.aster_nav_enter
import org.astermail.messages.sms.ui.motion.aster_nav_exit
import org.astermail.messages.sms.ui.motion.aster_nav_pop_enter
import org.astermail.messages.sms.ui.motion.aster_nav_pop_exit
import org.astermail.messages.sms.util.normalize_address
import org.astermail.android.design.feedback.AsterFeedbackHost
import java.util.Arrays

sealed class LaunchTarget {
    data class Compose(
        val address: String?,
        val body: String?,
        val attachment: String? = null,
        val more_attachments: List<String> = emptyList(),
    ) : LaunchTarget()
    data class Thread(val thread_id: Long) : LaunchTarget()
}

fun launch_target_from_intent(intent: Intent?, expected_token: String?): LaunchTarget? {
    if (intent == null) return null
    val thread_id = intent.getLongExtra(extra_thread_id, -1L)
    val trusted = ThreadLaunchToken.matches(expected_token, intent.getStringExtra(ThreadLaunchToken.extra_token))
    if (thread_id > 0 && trusted) return LaunchTarget.Thread(thread_id)
    if (intent.data?.scheme == own_thread_scheme) return null
    return when (intent.action) {
        Intent.ACTION_SENDTO, Intent.ACTION_VIEW -> {
            val part = intent.data?.encodedSchemeSpecificPart.orEmpty()
            val body = query_body(part) ?: intent.getStringExtra(Intent.EXTRA_TEXT) ?: intent.getStringExtra("sms_body")
            LaunchTarget.Compose(launch_recipients(part.substringBefore('?')), body)
        }
        Intent.ACTION_SEND -> {
            val stream = if (Build.VERSION.SDK_INT >= 33) {
                intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                @Suppress("DEPRECATION") intent.getParcelableExtra(Intent.EXTRA_STREAM)
            }
            LaunchTarget.Compose(null, intent.getStringExtra(Intent.EXTRA_TEXT), stream?.toString())
        }
        Intent.ACTION_SEND_MULTIPLE -> {
            val streams: List<Any?>? = if (Build.VERSION.SDK_INT >= 33) {
                intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                @Suppress("DEPRECATION") intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)
            }
            val shared = streams.orEmpty().filterIsInstance<Uri>().map { it.toString() }
            LaunchTarget.Compose(null, intent.getStringExtra(Intent.EXTRA_TEXT), shared.firstOrNull(), shared.drop(1))
        }
        else -> null
    }
}

private val launch_recipient_separators = Regex("[,;\\p{Cntrl}\\u0085\\u2028\\u2029]")

internal fun launch_recipient_parts(decoded: String): List<String> =
    decoded.split(launch_recipient_separators).filter { it.isNotBlank() }

internal fun launch_pops_to_list(current_route: String?, opening_thread: Boolean): Boolean {
    if (current_route == Routes.register) return false
    if (!opening_thread) return true
    return current_route != Routes.new_conversation && current_route != Routes.thread
}

private fun launch_recipients(encoded: String): String? =
    launch_recipient_parts(Uri.decode(encoded).orEmpty())
        .map { normalize_address(it) }
        .filter { it.isNotBlank() }
        .joinToString(", ")
        .takeIf { it.isNotEmpty() }

private fun query_body(part: String): String? {
    val query = part.substringAfter('?', "")
    if (query.isEmpty()) return null
    return query.split('&')
        .map { it.substringBefore('=') to it.substringAfter('=', "") }
        .firstOrNull { it.first == "body" }
        ?.second
        ?.let { Uri.decode(it) }
        ?.takeIf { it.isNotBlank() }
}

const val extra_thread_id = "org.astermail.messages.extra.THREAD_ID"
private const val own_thread_scheme = "aster-sms"

private object Routes {
    const val list = "list"
    const val settings = "settings"
    const val sign_in = "sign_in"
    const val register = "register"
    const val blocked = "blocked"
    const val new_conversation = "new_conversation"
    const val spam = "spam"
    const val recycle = "recycle"
    const val aster_channel = "aster_channel"
    const val details = "details/{thread_id}"
    const val search = "search?query={query}"
    const val thread = "thread/{thread_id}?address={address}&body={body}&attachment={attachment}&message_key={message_key}&search={search}" +
        "&more_attachments={more_attachments}&forward={forward}"
    fun search(query: String): String = "search?query=${Uri.encode(query)}"
    fun details(thread_id: Long): String = "details/$thread_id"
    fun thread(
        thread_id: Long,
        address: String? = null,
        body: String? = null,
        attachment: String? = null,
        message_key: String? = null,
        search: Boolean = false,
        more_attachments: List<String> = emptyList(),
        forward: String? = null,
    ): String =
        "thread/$thread_id?address=${Uri.encode(address.orEmpty())}&body=${Uri.encode(body.orEmpty())}" +
            "&attachment=${Uri.encode(attachment.orEmpty())}&message_key=${Uri.encode(message_key.orEmpty())}&search=$search" +
            "&more_attachments=${Uri.encode(more_attachments.joinToString(",") { Uri.encode(it) })}" +
            "&forward=${Uri.encode(forward.orEmpty())}"
}

@Composable
fun AsterMessagesRoot(
    graph: SmsGraph,
    account: AccountGraph,
    launch_target: LaunchTarget?,
    on_launch_target_consumed: () -> Unit,
) {
    val context = LocalContext.current
    AsterFeedbackHost()
    val forwarded = remember { forwarded_texts() }
    val loaded_settings by graph.settings_snapshot.collectAsStateWithLifecycle()
    val boot_settings = remember { ThemeBoot.read_appearance(context) }
    val settings = loaded_settings ?: boot_settings
    LaunchedEffect(loaded_settings) {
        loaded_settings?.let { ThemeBoot.write_appearance(context, it) }
    }
    LaunchedEffect(settings.theme_mode) {
        sync_app_night_mode(context, settings.theme_mode)
    }
    val theme_mode = when (settings.theme_mode) {
        ThemeModeChoice.system -> AsterThemeMode.system
        ThemeModeChoice.light -> AsterThemeMode.light
        ThemeModeChoice.dark -> AsterThemeMode.dark
    }
    AsterTheme(
        theme_mode = theme_mode,
        high_contrast = settings.high_contrast,
        color_theme_id = resolve_color_theme(settings.color_theme),
    ) {
        val colors = local_aster_colors.current
        val resources = LocalResources.current
        val bars_dark = colors.is_dark
        val window_argb = colors.bg_primary.toArgb()
        SideEffect {
            val activity = context as? Activity ?: return@SideEffect
            apply_system_bars(activity, dark_icons = !bars_dark)
            val window = activity.window
            if ((window.decorView.background as? ColorDrawable)?.color != window_argb) {
                window.setBackgroundDrawable(ColorDrawable(window_argb))
            }
        }
        val nav = rememberNavController()
        val account_state by account.repo.state.collectAsStateWithLifecycle()
        val account_signed_in = account_state is AccountState.signed_in
        val reduce_motion = aster_reduce_motion()
        val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        val lock_enabled by account.lock.enabled.collectAsStateWithLifecycle()
        val lock_locked by account.lock.locked.collectAsStateWithLifecycle()
        val unlocked = !(lock_enabled && lock_locked)
        val show_previews = loaded_settings?.show_previews
        var privacy_seen by remember { mutableStateOf<Pair<Boolean, Boolean>?>(null) }
        LaunchedEffect(lock_enabled, show_previews) {
            val previews = show_previews ?: return@LaunchedEffect
            val previous = privacy_seen
            privacy_seen = lock_enabled to previews
            val lock_turned_on = previous?.first == false && lock_enabled
            withContext(Dispatchers.IO) { graph.notifier.on_privacy_changed(lock_turned_on, refresh = previous != null) }
        }
        LaunchedEffect(lock_enabled, lock_locked) {
            if (VoicePlaybackPrivacy.stops_on_app_lock(lock_enabled, lock_locked)) graph.voice_playback.stop()
        }
        LaunchedEffect(account) {
            composer_voice_hold.hidden_by_lock = { account.lock.enabled.value && account.lock.locked.value }
        }
        CompositionLocalProvider(
            local_contact_photo_cache provides graph.photo_cache,
            local_hide_contact_numbers provides (loaded_settings?.hide_contact_numbers == true),
        ) {
        Box(Modifier.fillMaxSize().background(colors.bg_primary)) {
            if (loaded_settings != null) LockGate(account.lock) {
            NavHost(
                navController = nav,
                startDestination = Routes.list,
                enterTransition = { aster_nav_enter(reduce_motion, rtl) },
                exitTransition = { aster_nav_exit(reduce_motion, rtl) },
                popEnterTransition = { aster_nav_pop_enter(reduce_motion, rtl) },
                popExitTransition = { aster_nav_pop_exit(reduce_motion, rtl) },
            ) {
                opaque_composable(Routes.list) {
                    ConversationListScreen(
                        graph = graph,
                        on_open_thread = { id -> nav.safe_navigate(Routes.thread(id)) },
                        on_new_message = { nav.safe_navigate(Routes.new_conversation) },
                        on_open_settings = { nav.safe_navigate(Routes.settings) },
                        account_slot = if (account_signed_in) {
                            {
                                AccountHeaderAvatar(
                                    repo = account.repo,
                                    on_open_settings = { nav.safe_navigate(Routes.settings) },
                                    on_add_account = {
                                        if (account.repo.begin_add_account()) nav.safe_navigate(Routes.sign_in)
                                    },
                                )
                            }
                        } else {
                            null
                        },
                        initial_settings = settings,
                        on_search = { query -> nav.safe_navigate(Routes.search(query)) },
                        on_pin = { id, pinned -> graph.scope.launch { graph.thread_prefs.set_pinned(id, pinned) } },
                        on_mute = { id, muted ->
                            graph.scope.launch {
                                if (muted) ThreadMute.set(graph.app_context, id, MuteDuration.always) else ThreadMute.clear(graph.app_context, id)
                            }
                        },
                        on_block = { id, blocked ->
                            graph.scope.launch(Dispatchers.IO) {
                                val recipients = graph.repository.thread_recipients(id)
                                if (blocked) {
                                    SpamTargets.block_targets(recipients) { graph.contacts.lookup(it) != null }.forEach { graph.blocks.block(it) }
                                } else {
                                    recipients.forEach { graph.blocks.unblock(it) }
                                }
                                graph.conversations.refresh_async()
                            }
                        },
                        on_open_channel = { nav.safe_navigate(Routes.aster_channel) },
                        on_open_spam = { nav.safe_navigate(Routes.spam) },
                        on_open_recycle = { nav.safe_navigate(Routes.recycle) },
                        on_open_message = { id, key -> nav.safe_navigate(Routes.thread(id, message_key = key)) },
                        on_open_address = { address -> nav.safe_navigate(Routes.thread(0L, address = address)) },
                    )
                }
                opaque_composable(Routes.spam) {
                    SpamFolderScreen(
                        graph = graph,
                        on_back = { nav.safe_pop() },
                        on_open_thread = { id -> nav.safe_navigate(Routes.thread(id)) },
                        on_open_blocked = { nav.safe_navigate(Routes.blocked) },
                    )
                }
                opaque_composable(Routes.recycle) {
                    RecycleBinScreen(graph = graph, on_back = { nav.safe_pop() })
                }
                opaque_composable(Routes.aster_channel) {
                    AsterChannelScreen(on_back = { nav.safe_pop() })
                }
                opaque_composable(
                    Routes.details,
                    arguments = listOf(navArgument("thread_id") { type = NavType.LongType }),
                ) { entry ->
                    val thread_id = entry.arguments?.getLong("thread_id") ?: 0L
                    ConversationDetailsScreen(
                        graph = graph,
                        thread_id = thread_id,
                        on_back = { nav.safe_pop() },
                        on_search = {
                            if (nav.is_settled()) {
                                nav.navigate(Routes.thread(thread_id, search = true)) {
                                    popUpTo(Routes.thread) { inclusive = true }
                                }
                            }
                        },
                        on_deleted = {
                            nav.popBackStack(Routes.list, inclusive = false)
                        },
                        on_open_settings = { nav.safe_navigate(Routes.settings) },
                    )
                }
                opaque_composable(
                    Routes.search,
                    arguments = listOf(navArgument("query") { type = NavType.StringType; defaultValue = "" }),
                ) { entry ->
                    SearchScreen(
                        graph = graph,
                        initial_query = entry.arguments?.getString("query").orEmpty(),
                        on_back = { nav.safe_pop() },
                        on_open_thread = { id -> nav.safe_navigate(Routes.thread(id)) },
                        on_open_message = { id, key -> nav.safe_navigate(Routes.thread(id, message_key = key)) },
                        on_open_address = { address -> nav.safe_navigate(Routes.thread(0L, address = address)) },
                    )
                }
                opaque_composable(Routes.new_conversation) {
                    NewConversationScreen(
                        graph = graph,
                        on_back = { nav.safe_pop() },
                        on_start = { thread_id, recipients ->
                            val route = Routes.thread(thread_id?.takeIf { it > 0L } ?: 0L, address = recipients.joinToString(", "))
                            if (nav.is_settled()) {
                                nav.navigate(route) {
                                    popUpTo(Routes.new_conversation) { inclusive = true }
                                }
                            }
                        },
                    )
                }
                opaque_composable(Routes.blocked) {
                    BlockedNumbersScreen(graph = graph, on_back = { nav.safe_pop() })
                }
                opaque_composable(Routes.sign_in) {
                    LaunchedEffect(Unit) { account.repo.resume_add_account() }
                    SignInScreen(
                        repo = account.repo,
                        on_done = { nav.popBackStack(Routes.sign_in, inclusive = true) },
                        on_back = {
                            account.repo.cancel_add_account()
                            nav.safe_pop()
                        },
                        on_register = { nav.safe_navigate(Routes.register) },
                    )
                }
                opaque_composable(Routes.register) {
                    LaunchedEffect(Unit) { account.repo.resume_add_account() }
                    RegisterScreen(
                        repo = account.repo,
                        registration = account.registration,
                        on_done = { nav.popBackStack(Routes.sign_in, inclusive = true) },
                        on_back = { nav.safe_pop() },
                    )
                }
                opaque_composable(Routes.settings) {
                    val backup_vm: BackupViewModel = viewModel(
                        factory = viewModelFactory { initializer { BackupViewModel(graph) } },
                    )
                    val backup_busy by backup_vm.busy.collectAsStateWithLifecycle()
                    val backup_prompt by backup_vm.prompt.collectAsStateWithLifecycle()
                    var create_passphrase_open by rememberSaveable { mutableStateOf(false) }
                    var plain_export_format by rememberSaveable { mutableStateOf<BackupFormat?>(null) }
                    val backup_state by backup_vm.notice.collectAsStateWithLifecycle()
                    val backup_notice = when (val notice = backup_state) {
                        is BackupNotice.exported -> resources.getQuantityString(R.plurals.backup_exported, notice.total, notice.total)
                        is BackupNotice.imported -> resources.getQuantityString(
                            if (notice.incomplete) R.plurals.backup_imported_incomplete else R.plurals.backup_imported,
                            notice.imported,
                            notice.imported,
                            notice.skipped,
                        )
                        BackupNotice.failed -> resources.getString(R.string.backup_failed)
                        null -> null
                    }
                    fun run_export(uri: Uri?, format: BackupFormat) {
                        if (uri != null) backup_vm.export(uri, format)
                    }
                    val export_encrypted = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
                        val passphrase = backup_vm.take_export_passphrase()
                        if (passphrase == null) {
                            if (uri != null) backup_vm.report_failed()
                            return@rememberLauncherForActivityResult
                        }
                        if (uri != null) backup_vm.export(uri, BackupFormat.json, passphrase) else Arrays.fill(passphrase, ' ')
                    }
                    val export_json = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
                        run_export(uri, BackupFormat.json)
                    }
                    val export_xml = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/xml")) { uri ->
                        run_export(uri, BackupFormat.xml)
                    }
                    val import_file = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                        if (uri != null) backup_vm.import(uri)
                    }
                    SettingsScreen(
                        graph = graph,
                        on_back = { nav.safe_pop() },
                        account_section = {
                            AccountSection(repo = account.repo, lock = account.lock, on_sign_in = { nav.safe_navigate(Routes.sign_in) })
                        },
                        on_export = { format ->
                            when (format) {
                                "encrypted" -> create_passphrase_open = true
                                "xml" -> plain_export_format = BackupFormat.xml
                                else -> plain_export_format = BackupFormat.json
                            }
                        },
                        on_open_blocked = { nav.safe_navigate(Routes.blocked) },
                        on_import = { import_file.launch(arrayOf("application/json", "text/xml", "application/xml", "text/plain", "*/*")) },
                        backup_notice = backup_notice,
                        backup_was_import = backup_state is BackupNotice.imported,
                        backup_busy = backup_busy,
                        initial_settings = settings,
                    )
                    if (create_passphrase_open) {
                        backup_create_passphrase_dialog(
                            on_dismiss = { create_passphrase_open = false },
                            on_confirm = { passphrase ->
                                create_passphrase_open = false
                                backup_vm.hold_export_passphrase(passphrase)
                                export_encrypted.launch("aster_messages.asterbackup")
                            },
                        )
                    }
                    plain_export_format?.let { format ->
                        backup_plain_export_dialog(
                            on_dismiss = { plain_export_format = null },
                            on_confirm = {
                                plain_export_format = null
                                if (format == BackupFormat.xml) export_xml.launch("aster_messages.xml") else export_json.launch("aster_messages.json")
                            },
                        )
                    }
                    backup_prompt?.let { prompt ->
                        key(prompt) {
                            backup_enter_passphrase_dialog(
                                wrong = prompt.wrong,
                                on_dismiss = { backup_vm.dismiss_prompt() },
                                on_confirm = { passphrase -> backup_vm.import(prompt.uri, passphrase) },
                            )
                        }
                    }
                }
                opaque_composable(
                    Routes.thread,
                    arguments = listOf(
                        navArgument("thread_id") { type = NavType.LongType },
                        navArgument("address") { type = NavType.StringType; defaultValue = "" },
                        navArgument("body") { type = NavType.StringType; defaultValue = "" },
                        navArgument("attachment") { type = NavType.StringType; defaultValue = "" },
                        navArgument("message_key") { type = NavType.StringType; defaultValue = "" },
                        navArgument("search") { type = NavType.BoolType; defaultValue = false },
                        navArgument("more_attachments") { type = NavType.StringType; defaultValue = "" },
                        navArgument("forward") { type = NavType.StringType; defaultValue = "" },
                    ),
                ) { entry ->
                    val thread_id = entry.arguments?.getLong("thread_id") ?: 0L
                    val address = entry.arguments?.getString("address").orEmpty().ifBlank { null }
                    val body = entry.arguments?.getString("body").orEmpty().ifBlank { null }
                    val attachment = entry.arguments?.getString("attachment").orEmpty().ifBlank { null }
                    val message_key = entry.arguments?.getString("message_key").orEmpty().ifBlank { null }
                    val forward_key = entry.arguments?.getString("forward").orEmpty().ifBlank { null }
                    val open_search = entry.arguments?.getBoolean("search") ?: false
                    val more_attachments = entry.arguments?.getString("more_attachments").orEmpty()
                        .split(',')
                        .filter { it.isNotEmpty() }
                        .map { Uri.decode(it) }
                    ThreadScreen(
                        graph = graph,
                        thread_id = thread_id,
                        initial_address = address,
                        initial_body = body ?: forwarded.text(forward_key),
                        initial_attachment = attachment,
                        initial_more_attachments = more_attachments,
                        on_back = { nav.safe_pop() },
                        on_forward = { text ->
                            val forward = forwarded.offer(text)
                            nav.safe_navigate(Routes.thread(0L, null, forward.body, forward = forward.key), single_top = false)
                        },
                        on_forward_attachment = { uri -> nav.safe_navigate(Routes.thread(0L, null, null, uri), single_top = false) },
                        on_open_settings = { nav.safe_navigate(Routes.settings) },
                        on_add_people = { people -> nav.safe_navigate(Routes.thread(0L, address = people.joinToString(", ")), single_top = false) },
                        initial_settings = settings,
                        on_open_details = { if (thread_id > 0L) nav.safe_navigate(Routes.details(thread_id)) },
                        open_search = open_search,
                        on_open_thread = { id -> nav.safe_navigate(Routes.thread(id), single_top = false) },
                        focus_message_key = message_key,
                    )
                }
            }
            LaunchedEffect(launch_target, unlocked) {
                if (launch_target == null || !unlocked) return@LaunchedEffect
                nav.currentBackStackEntryFlow.first()
                when (launch_target) {
                    is LaunchTarget.Thread -> {
                        val open_id = nav.currentBackStackEntry
                            ?.takeIf { it.destination.route == Routes.thread }
                            ?.arguments?.getLong("thread_id")
                        if (open_id != launch_target.thread_id) {
                            val route = nav.currentBackStackEntry?.destination?.route
                            if (route != Routes.register) account.repo.cancel_add_account()
                            nav.navigate(Routes.thread(launch_target.thread_id)) { if (launch_pops_to_list(route, opening_thread = true)) popUpTo(Routes.list) }
                        }
                    }
                    is LaunchTarget.Compose -> {
                        val route = nav.currentBackStackEntry?.destination?.route
                        nav.navigate(
                            Routes.thread(
                                0L,
                                launch_target.address,
                                launch_target.body,
                                launch_target.attachment,
                                more_attachments = launch_target.more_attachments,
                            ),
                        ) { if (launch_pops_to_list(route, opening_thread = false)) popUpTo(Routes.list) }
                    }
                }
                on_launch_target_consumed()
            }
            }
            app_toast_host()
        }
        }
    }
}

private fun NavGraphBuilder.opaque_composable(
    route: String,
    arguments: List<NamedNavArgument> = emptyList(),
    content: @Composable (NavBackStackEntry) -> Unit,
) {
    composable(route, arguments = arguments) { entry ->
        val colors = local_aster_colors.current
        Box(Modifier.fillMaxSize().background(colors.bg_primary)) {
            content(entry)
        }
    }
}

private fun resolve_color_theme(key: String): ColorThemeId =
    if (key.isBlank() && dynamic_color_supported) ColorThemeId.dynamic else ColorThemeId.from_key(key)

private fun NavHostController.is_settled(): Boolean =
    currentBackStackEntry?.lifecycle?.currentState?.isAtLeast(Lifecycle.State.RESUMED) == true

private val nav_gate = nav_tap_gate()
private val pop_gate = nav_tap_gate()

private fun NavHostController.safe_pop() {
    if (is_settled() && previousBackStackEntry != null && pop_gate.try_pass(android.os.SystemClock.uptimeMillis())) popBackStack()
}

private fun NavHostController.safe_navigate(route: String, single_top: Boolean = true) {
    if (is_settled() && nav_gate.try_pass(android.os.SystemClock.uptimeMillis())) navigate(route) { launchSingleTop = single_top }
}
