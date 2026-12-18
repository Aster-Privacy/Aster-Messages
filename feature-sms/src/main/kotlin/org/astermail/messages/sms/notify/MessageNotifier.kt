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

package org.astermail.messages.sms.notify

import android.annotation.SuppressLint
import android.os.Build
import android.Manifest
import android.app.ActivityManager
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.graphics.drawable.Icon
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import androidx.core.content.LocusIdCompat
import kotlinx.coroutines.flow.first
import org.astermail.messages.sms.R
import org.astermail.messages.sms.data.ContactResolver
import org.astermail.messages.sms.data.MmsReader
import org.astermail.messages.sms.data.SmsRepository
import org.astermail.messages.sms.model.Message
import org.astermail.messages.sms.model.MessageBox
import org.astermail.messages.sms.mms.MmsSettingsShortcut
import org.astermail.messages.sms.receiver.NotificationActionReceiver
import org.astermail.messages.sms.settings.AppSettings
import org.astermail.messages.sms.settings.LocalPrefs
import org.astermail.messages.sms.util.OtpDetector
import org.astermail.messages.sms.util.SafeLog
import org.astermail.messages.sms.util.format_for_display
import org.astermail.messages.sms.util.is_alphanumeric_sender
import java.util.concurrent.ConcurrentHashMap
import org.astermail.android.design.feedback.AsterFeedback

class MessageNotifier(
    private val context: Context,
    private val settings: AppSettings,
    private val contacts: ContactResolver,
    private val repository: SmsRepository,
    private val thread_prefs: ThreadPrefsSource?,
    private val app_lock_enabled: () -> Boolean = { read_app_lock_enabled(context) },
    private val mms_reader: MmsReader? = null,
) {
    interface ThreadPrefsSource {
        suspend fun is_muted(thread_id: Long): Boolean
        suspend fun is_blocked(address: String, body: String): Boolean
        suspend fun custom_title(thread_id: Long): String? = null
    }

    private class Line(
        val id: Long,
        val is_mms: Boolean,
        val body: String,
        val time: Long,
        val outgoing: Boolean,
        val address: String,
    )

    private class ThreadState {
        val lines = ArrayList<Line>()
        @Volatile var title: String = ""
        @Volatile var last_alert: Long = 0L
        @Volatile var unread: Int = 0
        @Volatile var has_code: Boolean = false
    }

    private val threads = ConcurrentHashMap<Long, ThreadState>()
    private val avatars = NotificationAvatars(context)
    private val watcher = ReadStateWatcher(
        context,
        watched_threads = { threads.keys + posted_threads() },
        unread_counts = { if (repository.can_read()) repository.unread_counts() else null },
        on_read = { cancel_thread(it) },
    )

    init {
        watcher.resume()
    }

    private fun posted_thread_ids(): List<Int> = try {
        context.getSystemService(NotificationManager::class.java)?.activeNotifications
            ?.filter { it.tag == thread_tag }
            ?.map { it.id }
            .orEmpty()
    } catch (e: RuntimeException) {
        SafeLog.w("active notifications unavailable: ${e.javaClass.simpleName}")
        emptyList()
    }

    private fun posted_threads(): Set<Long> = posted_thread_ids().map { it.toLong() }.toSet()

    private fun evict_old_threads(incoming_id: Int) {
        val posted = try {
            context.getSystemService(NotificationManager::class.java)?.activeNotifications
                ?.filter { it.tag == thread_tag }
                ?.map { it.id to it.postTime }
                .orEmpty()
        } catch (e: RuntimeException) {
            SafeLog.w("active notifications unavailable: ${e.javaClass.simpleName}")
            return
        }
        val evicted = NotificationPrivacy.threads_to_evict(posted, incoming_id, max_thread_notifications)
        if (evicted.isEmpty()) return
        try {
            val manager = NotificationManagerCompat.from(context)
            evicted.forEach { id ->
                threads.remove(id.toLong())
                manager.cancel(thread_tag, id)
            }
        } catch (e: SecurityException) {
            SafeLog.w("notification cancel denied", e)
        }
    }

    private fun posted_lock_sensitive(): List<Pair<String, Int>> = try {
        context.getSystemService(NotificationManager::class.java)?.activeNotifications
            ?.filter { cancels_on_lock(it.tag) }
            ?.mapNotNull { entry -> entry.tag?.let { tag -> tag to entry.id } }
            .orEmpty()
    } catch (e: RuntimeException) {
        SafeLog.w("active notifications unavailable: ${e.javaClass.simpleName}")
        emptyList()
    }

    @Volatile
    var active_thread_id: Long = -1L

    private fun can_post(): Boolean {
        if (android.os.Build.VERSION.SDK_INT < 33) return NotificationManagerCompat.from(context).areNotificationsEnabled()
        return ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    }

    private fun app_in_foreground(): Boolean {
        val info = ActivityManager.RunningAppProcessInfo()
        ActivityManager.getMyMemoryState(info)
        return info.importance == ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
    }

    private fun lock_enabled(): Boolean = try {
        app_lock_enabled()
    } catch (e: RuntimeException) {
        SafeLog.w("app lock state unavailable", e)
        true
    }

    fun thread_is_visible(thread_id: Long): Boolean = thread_id > 0 && thread_id == active_thread_id && app_in_foreground()

    suspend fun notify_incoming(message: Message, repost: Boolean = false, settings_shortcut: MmsSettingsShortcut? = null) {
        if (thread_prefs?.is_blocked(message.address, message.body) == true) return
        if (repost && thread_is_visible(message.thread_id)) return
        if (thread_is_visible(message.thread_id)) {
            AsterFeedback.incoming_in_open_thread(message.thread_id, "in:" + message.id)
            repository.mark_thread_read(message.thread_id)
            cancel_thread(message.thread_id)
            return
        }
        if (!can_post()) return
        val prefs = settings.state.first()
        val locked = lock_enabled()
        val mode = NotificationPrivacy.content_mode(prefs.show_previews, locked)
        val contact = contacts.lookup(message.address)
        val sender_name = NotificationPrivacy.clean_name(contact?.display_name ?: display_name(message.address))
        val otp = OtpDetector.detect(message.body)?.takeIf { NotificationPrivacy.is_copyable_code(it) }
        val muted = resolve_muted(message.thread_id)
        val unknown_filtered = prefs.filter_unknown && contact == null
        val base_channel = when {
            muted -> NotificationChannels.silent
            otp != null && prefs.otp_heads_up -> NotificationChannels.otp
            unknown_filtered -> NotificationChannels.silent
            else -> NotificationChannels.messages
        }
        val channel = if (base_channel == NotificationChannels.messages) {
            NotificationChannels.channel_for_thread(context, message.thread_id) ?: base_channel
        } else {
            base_channel
        }
        val shows_sender = NotificationPrivacy.shows_sender(mode)
        val members = if (shows_sender) members_of(message.thread_id) else emptyList()
        val is_group = members.size > 1
        val custom_title = if (shows_sender) thread_prefs?.custom_title(message.thread_id) else null
        val conversation_title = custom_title ?: if (is_group) group_title(message.thread_id, sender_name) else sender_name
        val fresh = !threads.containsKey(message.thread_id)
        val state = threads.getOrPut(message.thread_id) { ThreadState() }
        if (fresh) seed_unread(state, message)
        val preview_body = NotificationPrivacy.preview_text(message.body)
        val incoming = Line(message.id, message.is_mms, preview_body, message.date, false, message.address)
        val duplicate = synchronized(state) { add_line(state, incoming) } || repost
        state.has_code = NotificationPrivacy.keeps_code_local(state.has_code, otp != null)
        state.title = conversation_title
        val now = System.currentTimeMillis()
        val quiet = NotificationPrivacy.alert_quietly(duplicate, state.last_alert, now)
        if (!quiet) state.last_alert = now
        val snapshot = synchronized(state) { state.lines.toList() }
        val incoming_count = snapshot.count { !it.outgoing }.coerceAtLeast(1)
        val badge_count = NotificationPrivacy.badge_count(incoming_count, stored_unread(message.thread_id))
        state.unread = badge_count
        val require_auth = NotificationPrivacy.actions_require_auth(mode)
        val lock_level = LockScreenPrivacy.effective(LocalPrefs.lock_screen_level(context), mode, otp != null)
        val lock_title = if (LockScreenPrivacy.shows_sender(lock_level)) conversation_title else null
        val lock_text = when {
            lock_title == null -> null
            LockScreenPrivacy.shows_body(lock_level) && preview_body.isNotBlank() -> preview_body
            else -> hidden_title(incoming_count)
        }
        val builder = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(ContextCompat.getColor(context, R.color.notification_accent))
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(if (base_channel == NotificationChannels.silent) NotificationCompat.PRIORITY_LOW else NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setOnlyAlertOnce(quiet)
            .setSilent(duplicate)
            .setWhen(message.date)
            .setShowWhen(true)
            .setNumber(badge_count)
            .setContentIntent(open_thread_intent(message.thread_id))
            .setDeleteIntent(action_intent(NotificationActionReceiver.action_dismissed, message.thread_id, message.address, NotificationPrivacy.slot_dismissed))
            .setGroup(group_key)
            .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
            .setVisibility(LockScreenPrivacy.visibility(lock_level))
            .setPublicVersion(public_version(channel, incoming_count, message.date, lock_title, lock_text))
            .setAllowSystemGeneratedContextualActions(false)
            .setLocalOnly(NotificationPrivacy.local_only(mode, state.has_code))
        val code_in_title = otp != null && NotificationPrivacy.shows_body(mode)
        if (shows_sender) {
            val avatar_seed = if (is_group) members.firstOrNull().orEmpty().ifEmpty { conversation_title } else message.address
            val shortcut_icon = avatars.shortcut_icon(avatar_seed, conversation_title, if (is_group) null else contact?.photo_uri)
            val people = HashMap<String, Person>()
            val sender = person_for(message.address, people)
            val shortcut_ready = ConversationShortcuts.push(
                context,
                message.thread_id,
                conversation_title,
                shortcut_icon,
                if (is_group) members.map { person_for(it, people) } else listOf(sender),
            )
            if (shortcut_ready) {
                val shortcut_id = ConversationShortcuts.shortcut_id(message.thread_id)
                builder.setShortcutId(shortcut_id)
                builder.setLocusId(LocusIdCompat(shortcut_id))
                if (mode == NotificationContentMode.full && !locked) {
                    ConversationShortcuts.bubble_metadata(context, message.thread_id, shortcut_icon)?.let(builder::setBubbleMetadata)
                }
            }
            if (code_in_title) {
                builder.setContentTitle(context.getString(R.string.notification_code_subtext, otp))
                builder.setContentText(preview_body)
                builder.setSubText(conversation_title)
                builder.setStyle(NotificationCompat.BigTextStyle().bigText(preview_body))
                builder.setLargeIcon(avatars.person_bitmap(message.address, sender_name, contact?.photo_uri))
            } else {
                val self = Person.Builder().setName(context.getString(R.string.notification_you)).setKey(self_key).build()
                val style = NotificationCompat.MessagingStyle(self).setGroupConversation(is_group)
                if (is_group) style.setConversationTitle(conversation_title)
                snapshot.forEach { line ->
                    val text = if (NotificationPrivacy.shows_body(mode)) line.body else context.getString(R.string.notification_hidden_body)
                    style.addMessage(text, line.time, if (line.outgoing) self else person_for(line.address, people))
                }
                builder.setStyle(style)
            }
        } else {
            builder.setContentTitle(hidden_title(incoming_count))
        }
        if (otp != null && NotificationPrivacy.offers_copy_code(mode)) builder.addAction(copy_code_action(message, otp, mode))
        if (!is_alphanumeric_sender(message.address)) {
            reply_action(message.thread_id, message.address, NotificationPrivacy.reply_opens_app(mode), NotificationPrivacy.shows_body(mode) && otp == null)
                ?.let(builder::addAction)
        }
        settings_shortcut?.let { shortcut -> settings_action(message.thread_id, shortcut)?.let(builder::addAction) }
        if (NotificationPrivacy.background_actions_shown(mode)) {
            builder.addAction(mark_read_action(message.thread_id, message.address, require_auth))
            builder.addAction(delete_action(message, snapshot.filter { !it.outgoing && it.id > 0 }))
        }
        val thread_notification_id = NotificationPrivacy.thread_notification_id(message.thread_id)
        evict_old_threads(thread_notification_id)
        post(thread_tag, thread_notification_id, builder)
        post_summary(mode)
        watcher.ensure_watching()
        SafeLog.d("notified thread ${message.thread_id} on $channel${if (duplicate) " as update" else ""}")
    }

    private fun display_name(address: String): String = try {
        repository.display_address(address)
    } catch (e: RuntimeException) {
        format_for_display(address)
    }

    private fun stored_unread(thread_id: Long): Int? = try {
        if (thread_id > 0 && repository.can_read()) repository.unread_counts()?.get(thread_id) else null
    } catch (e: RuntimeException) {
        SafeLog.w("unread count unavailable: ${e.javaClass.simpleName}")
        null
    }

    private fun members_of(thread_id: Long): List<String> = try {
        repository.thread_members(thread_id)
    } catch (e: RuntimeException) {
        SafeLog.w("thread members unavailable: ${e.javaClass.simpleName}")
        emptyList()
    }

    private fun group_title(thread_id: Long, fallback: String): String = try {
        NotificationPrivacy.clean_name(repository.thread_title(thread_id)).ifBlank { fallback }
    } catch (e: RuntimeException) {
        fallback
    }

    private fun person_for(address: String, cache: MutableMap<String, Person>): Person = cache.getOrPut(address) {
        val contact = contacts.lookup(address)
        val name = NotificationPrivacy.clean_name(contact?.display_name ?: display_name(address))
        val builder = Person.Builder()
            .setName(name)
            .setKey(address)
            .setImportant(contact != null)
            .setIcon(avatars.person_icon(address, name, contact?.photo_uri))
        contact?.lookup_key?.let { builder.setUri(Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_LOOKUP_URI, it).toString()) }
        builder.build()
    }

    private suspend fun resolve_muted(thread_id: Long): Boolean {
        val flagged = thread_prefs?.is_muted(thread_id) == true
        val until = ThreadMute.muted_until(context, thread_id)
        if (!flagged) {
            if (until != null) ThreadMute.forget(context, thread_id)
            return false
        }
        if (!ThreadMute.is_expired(until, System.currentTimeMillis())) return true
        try {
            ThreadMute.clear(context, thread_id)
        } catch (e: RuntimeException) {
            SafeLog.w("expired mute clear failed: ${e.javaClass.simpleName}")
        }
        return false
    }

    private fun recent_messages(thread_id: Long): List<Message> {
        val sms = repository.recent_messages(thread_id, max_lines).messages
        val mms = mms_reader?.recent_messages(thread_id, max_lines)?.messages.orEmpty().map {
            if (it.needs_download) it.copy(body = context.getString(R.string.mms_download_prompt)) else it
        }
        return (sms + mms).sortedBy { it.date }.takeLast(max_lines)
    }

    private fun has_no_unread(thread_id: Long): Boolean = try {
        repository.unread_counts()?.containsKey(thread_id) == false
    } catch (e: RuntimeException) {
        SafeLog.w("unread count unavailable: ${e.javaClass.simpleName}")
        false
    }

    private fun seed_unread(state: ThreadState, message: Message) {
        if (message.thread_id <= 0) return
        val recent = try {
            recent_messages(message.thread_id)
        } catch (e: RuntimeException) {
            SafeLog.w("notification history seed failed: ${e.javaClass.simpleName}")
            return
        }
        val replied_at = recent.filter { it.is_outgoing }.maxOfOrNull { it.date } ?: Long.MIN_VALUE
        val unread = recent.filter { it.box == MessageBox.inbox && !it.read && it.date > replied_at && !(it.id == message.id && it.is_mms == message.is_mms) }
        val bodies = unread.map { NotificationPrivacy.preview_text(it.body) }
        if (bodies.any { OtpDetector.detect(it) != null }) state.has_code = true
        synchronized(state) {
            unread.forEachIndexed { index, entry -> state.lines.add(Line(entry.id, entry.is_mms, bodies[index], entry.date, false, entry.address)) }
        }
    }

    private fun add_line(state: ThreadState, line: Line): Boolean {
        val index = state.lines.indexOfFirst {
            NotificationPrivacy.same_message(it.id, it.is_mms, it.body, it.time, line.id, line.is_mms, line.body, line.time)
        }
        if (index >= 0) {
            state.lines[index] = line
            return true
        }
        state.lines.add(line)
        state.lines.sortBy { it.time }
        while (state.lines.size > max_lines) state.lines.removeAt(0)
        return false
    }

    fun append_own_reply(thread_id: Long, text: String) {
        val state = threads[thread_id]
        if (state != null) synchronized(state) { state.lines.add(Line(0L, false, text, System.currentTimeMillis(), true, self_key)) }
        cancel_thread(thread_id)
    }

    fun cancel_thread(thread_id: Long) {
        threads.remove(thread_id)
        try {
            val manager = NotificationManagerCompat.from(context)
            val id = NotificationPrivacy.thread_notification_id(thread_id)
            manager.cancel(thread_tag, id)
            if (id != summary_id) manager.cancel(id)
            if (threads.isNotEmpty()) {
                refresh_summary()
            } else if (posted_thread_ids().none { it != id }) {
                manager.cancel(summary_id)
            }
        } catch (e: SecurityException) {
            SafeLog.w("notification cancel denied", e)
        }
        watcher.stop_if_idle()
    }

    fun on_dismissed(thread_id: Long) {
        threads.remove(thread_id)
        watcher.stop_if_idle()
    }

    fun forget_thread(thread_id: Long) {
        cancel_thread(thread_id)
        ThreadMute.forget(context, thread_id)
        ConversationShortcuts.remove(context, thread_id)
        NotificationChannels.delete_conversation(context, thread_id)
        on_thread_forgotten?.invoke(thread_id)
    }

    @Volatile
    var on_thread_forgotten: ((Long) -> Unit)? = null

    fun on_contacts_changed() {
        avatars.clear()
    }

    suspend fun on_privacy_changed(lock_turned_on: Boolean = false, refresh: Boolean = true) {
        avatars.clear()
        val locked = lock_enabled()
        if (locked) {
            ConversationShortcuts.remove_all(context)
            NotificationChannels.hide_conversation_names(context)
        }
        if (!locked || !lock_turned_on) {
            if (refresh) refresh_posted(keep_unresolved = false)
            return
        }
        val posted = posted_lock_sensitive()
        threads.clear()
        try {
            val manager = NotificationManagerCompat.from(context)
            posted.forEach { (tag, id) -> manager.cancel(tag, id) }
            manager.cancel(summary_id)
        } catch (e: SecurityException) {
            SafeLog.w("notification cancel denied", e)
        }
        watcher.stop_if_idle()
    }

    private suspend fun refresh_posted(keep_unresolved: Boolean): Set<Long> {
        if (!can_post() || !repository.can_read()) return emptySet()
        val handled = HashSet<Long>()
        posted_threads().forEach { thread_id ->
            val latest = try {
                recent_messages(thread_id)
                    .filter { it.box == MessageBox.inbox && !it.read }
                    .maxByOrNull { it.date }
            } catch (e: RuntimeException) {
                SafeLog.w("notification refresh read failed: ${e.javaClass.simpleName}")
                return@forEach
            }
            when {
                latest != null -> notify_incoming(latest, repost = true)
                keep_unresolved && !has_no_unread(thread_id) -> return@forEach
                else -> cancel_thread(thread_id)
            }
            handled.add(thread_id)
        }
        return handled
    }

    suspend fun refresh_after_update() {
        if (!can_post()) return
        val rebuilt = refresh_posted(keep_unresolved = true)
        restyle_posted(rebuilt)
    }

    @SuppressLint("MissingPermission")
    private fun restyle_posted(rebuilt_threads: Set<Long>) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val posted = try {
            manager.activeNotifications.orEmpty()
        } catch (e: RuntimeException) {
            SafeLog.w("active notifications unavailable: ${e.javaClass.simpleName}")
            return
        }
        val icon = Icon.createWithResource(context, R.drawable.ic_notification)
        val accent = ContextCompat.getColor(context, R.color.notification_accent)
        posted.filter { restyles(it.tag, it.id, rebuilt_threads) }.forEach { entry ->
            try {
                val builder = Notification.Builder.recoverBuilder(context, entry.notification)
                    .setSmallIcon(icon)
                    .setColor(accent)
                    .setOnlyAlertOnce(true)
                entry.notification.publicVersion?.let { hidden ->
                    builder.setPublicVersion(
                        Notification.Builder.recoverBuilder(context, hidden).setSmallIcon(icon).setColor(accent).build(),
                    )
                }
                manager.notify(entry.tag, entry.id, builder.build())
            } catch (e: RuntimeException) {
                SafeLog.w("notification restyle failed: ${e.javaClass.simpleName}")
            }
        }
    }

    fun conversation_settings_intent(thread_id: Long, title: String): Intent =
        NotificationChannels.conversation_settings_intent(context, thread_id, title, lock_enabled())

    fun notify_send_failed(message_id: Long) {
        val message = repository.message_by_id(message_id) ?: return
        notify_send_failed(message)
    }

    fun notify_send_failed(message: Message) {
        if (!can_post()) return
        val locked = lock_enabled()
        val mode = NotificationPrivacy.content_mode(show_previews = true, app_lock_enabled = locked)
        val lock_level = LockScreenPrivacy.effective(LocalPrefs.lock_screen_level(context), mode, false)
        val failed_title = context.getString(R.string.notification_send_failed_title)
        val body = if (locked) {
            context.getString(R.string.notification_send_failed_body_hidden)
        } else {
            val contact = contacts.lookup(message.address)
            val title = NotificationPrivacy.clean_name(contact?.display_name ?: format_for_display(message.address))
            context.getString(R.string.notification_send_failed_body, title)
        }
        val public_builder = NotificationCompat.Builder(context, NotificationChannels.failures)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(ContextCompat.getColor(context, R.color.notification_accent))
            .setContentTitle(failed_title)
            .setCategory(NotificationCompat.CATEGORY_ERROR)
        val builder = NotificationCompat.Builder(context, NotificationChannels.failures)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(ContextCompat.getColor(context, R.color.notification_accent))
            .setContentTitle(failed_title)
            .setContentText(body)
            .setCategory(NotificationCompat.CATEGORY_ERROR)
            .setAutoCancel(true)
            .setContentIntent(open_thread_intent(message.thread_id))
            .setVisibility(LockScreenPrivacy.visibility(lock_level))
            .setPublicVersion(public_builder.build())
            .setAllowSystemGeneratedContextualActions(false)
            .setLocalOnly(locked)
        val tag = if (message.is_mms) failure_mms_tag else failure_sms_tag
        post(tag, NotificationPrivacy.message_notification_id(message.id), builder)
    }

    fun notify_reply_failed(thread_id: Long) {
        if (!can_post()) return
        val title = context.getString(R.string.reliability_reply_failed_title)
        val builder = failure_builder(title, context.getString(R.string.reliability_reply_failed_body))
            .setContentIntent(open_thread_intent(thread_id))
        post(reply_failure_tag, NotificationPrivacy.thread_notification_id(thread_id), builder)
    }

    fun notify_scheduled_failed(id: Long, thread_id: Long, missing_attachment: Boolean) {
        if (!can_post()) return
        val title = context.getString(R.string.reliability_scheduled_failed_title)
        val body = context.getString(
            if (missing_attachment) R.string.reliability_scheduled_missing_body else R.string.reliability_scheduled_failed_body,
        )
        val builder = failure_builder(title, body)
            .setContentIntent(open_thread_intent(thread_id))
        if (NotificationPrivacy.offers_scheduled_retry(missing_attachment, lock_enabled())) builder.addAction(retry_scheduled_action(id))
        cancel_tagged(scheduled_waiting_tag, id)
        post(scheduled_failure_tag, NotificationPrivacy.message_notification_id(id), builder)
    }

    fun notify_scheduled_waiting(id: Long, thread_id: Long) {
        if (!can_post()) return
        val title = context.getString(R.string.reliability_scheduled_waiting_title)
        val builder = failure_builder(title, context.getString(R.string.reliability_scheduled_waiting_body))
            .setContentIntent(open_thread_intent(thread_id))
        post(scheduled_waiting_tag, NotificationPrivacy.message_notification_id(id), builder)
    }

    fun cancel_scheduled(id: Long) {
        cancel_tagged(scheduled_failure_tag, id)
        cancel_tagged(scheduled_waiting_tag, id)
    }

    private fun cancel_tagged(tag: String, id: Long) {
        try {
            NotificationManagerCompat.from(context).cancel(tag, NotificationPrivacy.message_notification_id(id))
        } catch (e: SecurityException) {
            SafeLog.w("notification cancel denied", e)
        }
    }

    private fun failure_builder(title: String, body: String): NotificationCompat.Builder {
        val public_builder = NotificationCompat.Builder(context, NotificationChannels.failures)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(ContextCompat.getColor(context, R.color.notification_accent))
            .setContentTitle(title)
            .setCategory(NotificationCompat.CATEGORY_ERROR)
        return NotificationCompat.Builder(context, NotificationChannels.failures)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(ContextCompat.getColor(context, R.color.notification_accent))
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setCategory(NotificationCompat.CATEGORY_ERROR)
            .setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(public_builder.build())
            .setAllowSystemGeneratedContextualActions(false)
            .setLocalOnly(lock_enabled())
    }

    private fun retry_scheduled_action(id: Long): NotificationCompat.Action {
        val intent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = NotificationActionReceiver.action_retry_scheduled
            putExtra(NotificationActionReceiver.extra_scheduled_id, id)
            data = Uri.parse("aster-sms://scheduled-retry/$id")
        }
        val pending = PendingIntent.getBroadcast(
            context,
            NotificationPrivacy.message_notification_id(id),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Action.Builder(R.drawable.ic_notification, context.getString(R.string.reliability_retry), pending)
            .setShowsUserInterface(false)
            .setAuthenticationRequired(true)
            .build()
    }

    @Volatile
    private var last_mode: NotificationContentMode = NotificationContentMode.hide_all

    private fun refresh_summary() {
        if (threads.isNotEmpty() && summary_posted()) post_summary(last_mode, 1)
    }

    private fun summary_posted(): Boolean = try {
        context.getSystemService(NotificationManager::class.java)?.activeNotifications
            ?.any { it.tag == null && it.id == summary_id } == true
    } catch (e: RuntimeException) {
        SafeLog.w("active notifications unavailable: ${e.javaClass.simpleName}")
        false
    }

    private fun post_summary(mode: NotificationContentMode, minimum_threads: Int = 2) {
        last_mode = mode
        if (threads.size < minimum_threads) return
        var total = 0
        val titles = ArrayList<String>()
        for (state in threads.values) {
            total += maxOf(state.unread, synchronized(state) { state.lines.count { !it.outgoing } })
            state.title.takeIf { it.isNotBlank() }?.let(titles::add)
        }
        val count = total.coerceAtLeast(threads.size)
        val heading = context.resources.getQuantityString(R.plurals.notification_new_messages, count, count)
        val lock_level = LockScreenPrivacy.effective(LocalPrefs.lock_screen_level(context), mode, false)
        val lock_names = if (LockScreenPrivacy.shows_sender(lock_level) && titles.isNotEmpty()) {
            titles.distinct().joinToString(context.getString(R.string.notify_summary_separator))
        } else {
            null
        }
        val builder = NotificationCompat.Builder(context, NotificationChannels.silent)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(ContextCompat.getColor(context, R.color.notification_accent))
            .setContentTitle(heading)
            .setGroup(group_key)
            .setGroupSummary(true)
            .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
            .setSilent(true)
            .setNumber(count)
            .setAutoCancel(true)
            .setContentIntent(open_list_intent())
            .setVisibility(LockScreenPrivacy.visibility(lock_level))
            .setPublicVersion(public_version(NotificationChannels.silent, count, System.currentTimeMillis(), lock_names?.let { heading }, lock_names))
            .setAllowSystemGeneratedContextualActions(false)
            .setLocalOnly(mode == NotificationContentMode.hide_all)
        if (NotificationPrivacy.shows_sender(mode) && titles.isNotEmpty()) {
            val names = titles.distinct()
            builder.setContentText(names.joinToString(context.getString(R.string.notify_summary_separator)))
            val inbox = NotificationCompat.InboxStyle().setBigContentTitle(heading)
            names.take(summary_lines).forEach { inbox.addLine(it) }
            if (names.size > summary_lines) {
                val more = names.size - summary_lines
                inbox.setSummaryText(context.resources.getQuantityString(R.plurals.notify_summary_more, more, more))
            }
            builder.setStyle(inbox)
        }
        post(null, summary_id, builder)
    }

    private fun hidden_title(count: Int): String =
        if (count <= 1) {
            context.getString(R.string.notification_hidden_body)
        } else {
            context.resources.getQuantityString(R.plurals.notification_new_messages, count, count)
        }

    private fun public_version(channel: String, count: Int, time: Long, title: String? = null, text: String? = null): Notification {
        val builder = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(ContextCompat.getColor(context, R.color.notification_accent))
            .setContentTitle(title?.takeIf { it.isNotBlank() } ?: hidden_title(count))
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setWhen(time)
            .setShowWhen(true)
        if (!title.isNullOrBlank() && !text.isNullOrBlank()) {
            builder.setContentText(text)
            builder.setStyle(NotificationCompat.BigTextStyle().bigText(text))
        }
        return builder.build()
    }

    @SuppressLint("MissingPermission")
    private fun post(tag: String?, id: Int, builder: NotificationCompat.Builder) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            SafeLog.w("notification permission missing")
            return
        }
        try {
            NotificationManagerCompat.from(context).notify(tag, id, builder.build())
        } catch (e: SecurityException) {
            SafeLog.w("notification post denied", e)
        } catch (e: RuntimeException) {
            SafeLog.w("notification post failed: ${e.javaClass.simpleName}")
        }
    }

    private fun launch_intent(): Intent? = context.packageManager.getLaunchIntentForPackage(context.packageName)

    private fun open_thread_intent(thread_id: Long): PendingIntent? {
        val intent = launch_intent() ?: return null
        intent.putExtra(NotificationActionReceiver.extra_thread_id, thread_id)
        ThreadLaunchToken.stamp(context, intent)
        intent.data = Uri.parse("aster-sms://thread/$thread_id")
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        val request = NotificationPrivacy.request_code(thread_id, NotificationPrivacy.slot_open)
        return PendingIntent.getActivity(context, request, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun open_list_intent(): PendingIntent? {
        val intent = launch_intent() ?: return null
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        return PendingIntent.getActivity(context, summary_id, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun action_intent(action: String, thread_id: Long, address: String, slot: Int, mutable: Boolean = false): PendingIntent {
        val intent = Intent(context, NotificationActionReceiver::class.java).apply {
            this.action = action
            putExtra(NotificationActionReceiver.extra_thread_id, thread_id)
            putExtra(NotificationActionReceiver.extra_address, address)
            data = Uri.parse("aster-sms://notification/$thread_id/$slot")
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or if (mutable) PendingIntent.FLAG_MUTABLE else PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getBroadcast(context, NotificationPrivacy.request_code(thread_id, slot), intent, flags)
    }

    private fun reply_action(thread_id: Long, address: String, opens_app: Boolean, smart_replies: Boolean): NotificationCompat.Action? {
        if (opens_app) {
            val open = open_thread_intent(thread_id) ?: return null
            return NotificationCompat.Action.Builder(R.drawable.ic_notification, context.getString(R.string.notification_reply), open)
                .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_REPLY)
                .setShowsUserInterface(true)
                .build()
        }
        val remote = RemoteInput.Builder(NotificationActionReceiver.key_reply_text)
            .setLabel(context.getString(R.string.notification_reply))
            .build()
        val pending = action_intent(NotificationActionReceiver.action_reply, thread_id, address, NotificationPrivacy.slot_reply, mutable = true)
        return NotificationCompat.Action.Builder(R.drawable.ic_notification, context.getString(R.string.notification_reply), pending)
            .addRemoteInput(remote)
            .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_REPLY)
            .setAllowGeneratedReplies(smart_replies)
            .setShowsUserInterface(false)
            .build()
    }

    private fun mark_read_action(thread_id: Long, address: String, require_auth: Boolean): NotificationCompat.Action {
        val pending = action_intent(NotificationActionReceiver.action_mark_read, thread_id, address, NotificationPrivacy.slot_mark_read)
        return NotificationCompat.Action.Builder(R.drawable.ic_notification, context.getString(R.string.notification_mark_read), pending)
            .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_MARK_AS_READ)
            .setShowsUserInterface(false)
            .setAuthenticationRequired(require_auth)
            .build()
    }

    private fun delete_action(message: Message, shown: List<Line>): NotificationCompat.Action {
        val targets = shown.ifEmpty { listOf(Line(message.id, message.is_mms, message.body, message.date, false, message.address)) }
        val intent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = NotificationActionReceiver.action_delete
            putExtra(NotificationActionReceiver.extra_thread_id, message.thread_id)
            putExtra(NotificationActionReceiver.extra_message_id, message.id)
            putExtra(NotificationActionReceiver.extra_is_mms, message.is_mms)
            putExtra(NotificationActionReceiver.extra_message_ids, targets.map { it.id }.toLongArray())
            putExtra(NotificationActionReceiver.extra_mms_flags, targets.map { it.is_mms }.toBooleanArray())
            data = Uri.parse("aster-sms://notification/${message.thread_id}/${NotificationPrivacy.slot_delete}")
        }
        val request = NotificationPrivacy.request_code(message.thread_id, NotificationPrivacy.slot_delete)
        val pending = PendingIntent.getBroadcast(context, request, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Action.Builder(R.drawable.ic_notification, context.getString(R.string.notification_delete), pending)
            .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_DELETE)
            .setShowsUserInterface(false)
            .setAuthenticationRequired(true)
            .build()
    }

    private fun settings_action(thread_id: Long, shortcut: MmsSettingsShortcut): NotificationCompat.Action? {
        val intent = listOf(shortcut.action, Settings.ACTION_WIRELESS_SETTINGS)
            .map { Intent(it).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            .firstOrNull { it.resolveActivity(context.packageManager) != null }
            ?: return null
        val request = NotificationPrivacy.request_code(thread_id, NotificationPrivacy.slot_settings)
        val pending = PendingIntent.getActivity(context, request, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Action.Builder(R.drawable.ic_notification, context.getString(shortcut.label), pending)
            .setShowsUserInterface(true)
            .build()
    }

    private fun copy_code_action(message: Message, code: String, mode: NotificationContentMode): NotificationCompat.Action {
        val kind = if (message.is_mms) "mms" else "sms"
        val intent = Intent(context, CopyCodeActivity::class.java).apply {
            data = Uri.parse("aster-sms://copy/${message.thread_id}/$kind/${message.id}")
            putExtra(CopyCodeActivity.extra_code, code)
            putExtra(CopyCodeActivity.extra_thread_id, message.thread_id)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_NO_ANIMATION or
                Intent.FLAG_ACTIVITY_NO_HISTORY or
                Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
        }
        val request = NotificationPrivacy.request_code(message.thread_id, NotificationPrivacy.slot_copy_code)
        val pending = PendingIntent.getActivity(context, request, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val label = if (NotificationPrivacy.shows_body(mode)) {
            context.getString(R.string.notification_copy_code, code)
        } else {
            context.getString(R.string.notification_copy_code_hidden)
        }
        return NotificationCompat.Action.Builder(R.drawable.ic_notification, label, pending)
            .setShowsUserInterface(false)
            .setAuthenticationRequired(true)
            .build()
    }

    companion object {
        const val group_key = "org.astermail.messages.MESSAGES"
        const val summary_id = 1
        const val thread_tag = "thread"
        const val failure_sms_tag = "failure_sms"
        const val failure_mms_tag = "failure_mms"
        const val reply_failure_tag = "failure_reply"
        const val scheduled_failure_tag = "failure_scheduled"
        const val scheduled_waiting_tag = "scheduled_waiting"
        private const val self_key = "self"
        private const val max_lines = 8
        private const val summary_lines = 5
        private const val max_thread_notifications = 24
        private const val lock_prefs_name = "aster_lock_boot"
        private const val lock_key_enabled = "enabled"
        private val restyled_tags = setOf(failure_sms_tag, failure_mms_tag, reply_failure_tag, scheduled_failure_tag, scheduled_waiting_tag)

        internal fun restyles(tag: String?, id: Int, rebuilt_threads: Set<Long>): Boolean = when (tag) {
            thread_tag -> id.toLong() !in rebuilt_threads
            null -> id == summary_id
            else -> tag in restyled_tags
        }

        internal fun cancels_on_lock(tag: String?): Boolean =
            tag == thread_tag || tag == failure_sms_tag || tag == failure_mms_tag

        fun read_app_lock_enabled(context: Context): Boolean =
            context.getSharedPreferences(lock_prefs_name, Context.MODE_PRIVATE).getBoolean(lock_key_enabled, false)
    }
}
