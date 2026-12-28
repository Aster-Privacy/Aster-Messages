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

package org.astermail.messages.sms

import android.content.Context
import android.net.Uri
import android.telephony.SubscriptionManager
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.astermail.messages.sms.audio.VoicePlayback
import org.astermail.messages.sms.audio.VoicePlaybackPrivacy
import org.astermail.messages.sms.data.ContactPhotoCache
import org.astermail.messages.sms.data.ContactResolver
import org.astermail.messages.sms.data.ConversationStore
import org.astermail.messages.sms.logos.BrandLogoRepository
import org.astermail.messages.sms.linkpreview.link_preview_repository
import org.astermail.messages.sms.data.OtpCleanup
import org.astermail.messages.sms.data.OtpCleanupWorker
import org.astermail.messages.sms.recycle.RecyclePurgeWorker
import org.astermail.messages.sms.data.PendingDeleteWorker
import org.astermail.messages.sms.data.PhoneFormatter
import org.astermail.messages.sms.data.pending_delete
import org.astermail.messages.sms.data.pending_delete_journal
import org.astermail.messages.sms.data.pending_delete_outcome
import org.astermail.messages.sms.data.pending_delete_runner
import org.astermail.messages.sms.data.pending_message_delete
import org.astermail.messages.sms.data.pending_thread_delete
import org.astermail.messages.sms.data.prefs_pending_delete_store
import org.astermail.messages.sms.data.SmsRepository
import org.astermail.messages.sms.mms.MmsFiles
import org.astermail.messages.sms.model.Message
import org.astermail.messages.sms.mms.MmsInboundHandler
import org.astermail.messages.sms.mms.MmsProviderReader
import org.astermail.messages.sms.mms.MmsSender
import org.astermail.messages.sms.mms.MmsStore
import org.astermail.messages.sms.mms.OutgoingDispatcher
import org.astermail.messages.sms.backup.BackupManager
import org.astermail.messages.sms.local.LocalThreadState
import org.astermail.messages.sms.local.MessagePrefs
import org.astermail.messages.sms.local.MessagesLocalDb
import org.astermail.messages.sms.local.StarredRepository
import org.astermail.messages.sms.local.NotifierPrefsSource
import org.astermail.messages.sms.local.ThreadPrefsRepository
import org.astermail.messages.sms.schedule.ScheduledMmsSender
import org.astermail.messages.sms.schedule.ScheduledSendManager
import org.astermail.messages.sms.search.RecentSearches
import org.astermail.messages.sms.search.SearchRepository
import org.astermail.messages.sms.sim.SimRepository
import org.astermail.messages.sms.spam.BlockRepository
import org.astermail.messages.sms.spam.InboxTabs
import org.astermail.messages.sms.spam.LegacyNumberKeys
import org.astermail.messages.sms.spam.SpamStore
import org.astermail.messages.sms.spam.SpamReporter
import org.astermail.messages.sms.notify.MessageNotifier
import org.astermail.messages.sms.notify.NotificationChannels
import org.astermail.messages.sms.recycle.RecycleBin
import org.astermail.messages.sms.role.SmsRoleManager
import org.astermail.messages.sms.send.SmsSender
import org.astermail.messages.sms.settings.AppSettings
import org.astermail.messages.sms.settings.AppSettingsState
import org.astermail.messages.sms.util.SafeLog
import org.astermail.messages.sms.util.comparison_key
import org.astermail.messages.sms.util.count_segments
import org.astermail.messages.sms.send.SendServices
import org.astermail.messages.sms.send.send_pipeline

interface SmsGraphProvider {
    val sms_graph: SmsGraph
}

interface MmsInbound {
    suspend fun on_wap_push(data: ByteArray, sub_id: Int)
}

interface ScheduledSend {
    suspend fun reschedule_all()
}

class SmsGraph(
    context: Context,
) {
    val app_context: Context = context.applicationContext
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val inbox_warm = AtomicBoolean(false)
    val settings = AppSettings(app_context)
    val settings_snapshot: StateFlow<AppSettingsState?> = settings.state.stateIn(scope, SharingStarted.Eagerly, null)
    val role = SmsRoleManager(app_context)
    val contacts = ContactResolver(app_context)
    val phones = PhoneFormatter(app_context)
    val local_state = LocalThreadState(app_context)
    val message_prefs = MessagePrefs(app_context)
    val repository = SmsRepository(app_context, contacts, phones, local_state)
    val mms_store = MmsStore(app_context, repository)
    val mms_reader: MmsProviderReader = MmsProviderReader(mms_store, repository)
    val local_db = MessagesLocalDb.open(app_context)
    val thread_prefs = ThreadPrefsRepository(local_db.thread_prefs())
    val blocks = BlockRepository(app_context, local_db.blocked_addresses())
    val brand_logos = BrandLogoRepository(app_context, repository, settings, scope)
    val starred = StarredRepository(local_db.starred_messages())
    val photo_cache = ContactPhotoCache(app_context, contacts, phones, scope)
    val conversations = ConversationStore(
        app_context,
        repository,
        mms_reader,
        scope,
        thread_prefs,
        blocks,
        brand_logos.logos,
        starred,
        local_state,
        photo_cache,
    )
    val otp_cleanup = OtpCleanup(repository, role, message_prefs, starred, contacts)
    val sender = SmsSender(app_context, repository)

    val notifier = MessageNotifier(app_context, settings, contacts, repository, NotifierPrefsSource(thread_prefs, blocks), mms_reader = mms_reader)

    init {
        contacts.add_listener {
            photo_cache.invalidate()
            notifier.on_contacts_changed()
            conversations.refresh()
        }
        notifier.on_thread_forgotten = { thread_id -> scope.launch(Dispatchers.IO) { forget_thread_data(thread_id) } }
    }

    suspend fun migrate_number_keys() {
        val prefs = app_context.getSharedPreferences(key_migration_prefs, Context.MODE_PRIVATE)
        if (prefs.getBoolean(key_migration_done, false)) return
        if (!repository.can_read()) return
        val index = LegacyNumberKeys.index(repository.known_addresses()) { comparison_key(it) }
        SpamStore.rewrite_keys(app_context) { keys -> LegacyNumberKeys.rewrite(keys, index) }
        val dao = local_db.unknown_decisions()
        val before = dao.all()
        val after = LegacyNumberKeys.rewrite_decisions(before, index)
        val kept = after.associateBy { it.address }
        before.filter { it.address !in kept }.forEach { dao.delete(it.address) }
        val previous = before.associateBy { it.address }
        after.filter { previous[it.address] != it }.forEach { dao.upsert(it) }
        prefs.edit().putBoolean(key_migration_done, true).apply()
    }

    suspend fun forget_thread_data(thread_id: Long) {
        if (thread_id <= 0) return
        try {
            thread_prefs.clear(thread_id)
        } catch (e: RuntimeException) {
            SafeLog.w("thread prefs not cleared: ${e.javaClass.simpleName}")
        }
        starred.forget_thread(thread_id)
        val files = File(app_context.filesDir, thread_wallpaper_dir).listFiles().orEmpty()
        files.filter { is_thread_wallpaper(it.name, thread_id) }.forEach { file ->
            if (!file.delete()) SafeLog.w("wallpaper not deleted")
        }
    }

    val mms_sender = MmsSender(app_context, repository, mms_store, sender)
    val mms_inbound: MmsInboundHandler = MmsInboundHandler(app_context, repository, mms_store, mms_reader, settings, notifier, conversations, sender)
    val outgoing = OutgoingDispatcher(settings, sender, mms_sender)
    val spam = SpamReporter(sender, blocks)
    val scheduled = ScheduledSendManager(app_context, local_db.scheduled_messages(), sender, repository, settings, conversations)
    val search = SearchRepository(repository, contacts, { thread_prefs.custom_titles_blocking() }, { tabs.flagged_thread_ids() }, { settings.state.first().hide_contact_numbers })
    val recent_searches = RecentSearches(app_context)
    val backup = BackupManager(app_context, repository, contacts, role)
    val recycle_bin = RecycleBin(app_context, repository, contacts, role) { conversations.refresh() }.also { repository.delete_capture = it }
    val sims = SimRepository(app_context, role, settings, thread_prefs)
    val tabs: InboxTabs = InboxTabs(conversations, repository, settings, local_db.unknown_decisions(), scope) { contacts.lookup(it) != null }
    val voice_playback: VoicePlayback by lazy { VoicePlayback(app_context) }
    val pending_deletes = pending_delete_journal(prefs_pending_delete_store(app_context))
    val delete_runner = pending_delete_runner(pending_deletes, repository)
    private val created_at = System.currentTimeMillis()
    private val _delete_outcomes = MutableSharedFlow<pending_delete_outcome>(extraBufferCapacity = 16)
    val delete_outcomes: SharedFlow<pending_delete_outcome> = _delete_outcomes.asSharedFlow()

    fun stage_thread_deletes(thread_ids: Collection<Long>, requested_at: Long): List<pending_delete> {
        val items = thread_ids.filter { it > 0 }.map { pending_thread_delete(it, requested_at) }
        stage(items)
        return items
    }

    fun stage_message_deletes(messages: Collection<Message>, requested_at: Long): List<pending_delete> {
        val items = messages.filter { it.id > 0 }.map { pending_message_delete(it.id, it.is_mms, it.thread_id, requested_at) }
        stage(items)
        return items
    }

    fun stage_pending_message_deletes(items: List<pending_message_delete>) {
        stage(items.filter { it.id > 0 })
    }

    private fun stage(items: List<pending_delete>) {
        if (items.isEmpty()) return
        pending_deletes.add(items)
        PendingDeleteWorker.schedule(app_context)
        stop_voice_for(items)
    }

    private fun stop_voice_for(items: List<pending_delete>) {
        val playing = voice_playback.state.value.uri ?: return
        if (!playing.startsWith(VoicePlaybackPrivacy.part_prefix)) return
        scope.launch(Dispatchers.IO) {
            val message_id = repository.mms_part_owner(playing) ?: return@launch
            val thread_id = repository.thread_id_of_message(message_id, true) ?: 0L
            if (VoicePlaybackPrivacy.removed_by(message_id, thread_id, items)) voice_playback.stop_uri(playing)
        }
    }

    fun unstage_deletes(items: Collection<pending_delete>) {
        pending_deletes.remove(items)
    }

    suspend fun commit_deletes(items: Collection<pending_delete>): pending_delete_outcome =
        publish(withContext(Dispatchers.IO) { delete_runner.settle(items) })

    suspend fun replay_pending_deletes(requested_before: Long): pending_delete_outcome =
        publish(withContext(Dispatchers.IO) { delete_runner.replay(requested_before) })

    private suspend fun publish(outcome: pending_delete_outcome): pending_delete_outcome {
        if (outcome.is_empty) return outcome
        try {
            scheduled.cancel_threads(outcome.deleted_threads)
        } catch (e: RuntimeException) {
            SafeLog.w("scheduled cancel after delete failed", e)
        }
        outcome.deleted_threads.forEach { notifier.forget_thread(it) }
        outcome.deleted_message_keys.forEach { starred.forget(it) }
        outcome.touched_threads.forEach { conversations.invalidate(it) }
        conversations.refresh_async()
        _delete_outcomes.tryEmit(outcome)
        return outcome
    }

    @Volatile
    private var started = false
    private var subscription_listener: SubscriptionManager.OnSubscriptionsChangedListener? = null

    fun start() {
        if (started) return
        started = true
        NotificationChannels.ensure(app_context)
        scheduled.mms_sender = object : ScheduledMmsSender {
            override suspend fun send(recipients: List<String>, body: String, attachments: List<String>, sub_id: Int, thread_id: Long?, subject: String?) =
                mms_sender.send(
                    recipients, body, attachments.map(Uri::parse), sub_id, thread_id,
                    subject = subject,
                    delivery_report = settings_snapshot.value?.delivery_reports == true,
                )
        }
        scheduled.converts_long_text = { text, recipient_count, sub_id ->
            send_pipeline.converts_long_text(count_segments(text).segments, recipient_count, sub_id)
        }
        scheduled.on_failed = { message, missing -> notifier.notify_scheduled_failed(message.id, message.thread_id, missing) }
        scheduled.on_cleared = { id -> notifier.cancel_scheduled(id) }
        role.refresh()
        warm_contacts()
        watch_subscriptions()
        if (role.state.value.is_default) conversations.start()
        warm_inbox()
        scope.launch {
            conversations.change_events.collect { search.on_messages_changed() }
        }
        if (role.state.value.is_default && !pending_deletes.is_empty()) {
            scope.launch {
                try {
                    replay_pending_deletes(created_at)
                } catch (e: RuntimeException) {
                    SafeLog.w("pending delete replay failed", e)
                }
            }
        }
        scope.launch(Dispatchers.IO) {
            recycle_bin.purge()
            RecyclePurgeWorker.schedule(app_context)
        }
        scope.launch(Dispatchers.IO) {
            try {
                if (!settings.link_previews.first()) link_preview_repository.get(app_context).clear()
            } catch (e: RuntimeException) {
                SafeLog.w("link preview startup clear failed", e)
            }
        }
        scope.launch(Dispatchers.IO) {
            try {
                migrate_number_keys()
            } catch (e: RuntimeException) {
                SafeLog.w("number key migration failed", e)
            }
        }
        if (role.state.value.is_default) scope.launch(Dispatchers.IO) { SendServices.pipeline(this@SmsGraph) }
        scope.launch(Dispatchers.IO) {
            message_prefs.load()
            message_prefs.auto_delete_otp.collect { enabled ->
                OtpCleanupWorker.schedule(app_context, enabled)
            }
        }
        scope.launch(Dispatchers.IO) {
            if (role.state.value.is_default) {
                try {
                    scheduled.reschedule_all()
                } catch (e: RuntimeException) {
                    SafeLog.w("scheduled reschedule failed", e)
                }
            }
            try {
                if (role.state.value.is_default) {
                    val swept = sender.sweep_stuck_outbox()
                    if (swept > 0) SafeLog.w("marked $swept stuck outbox rows failed")
                    val swept_mms = mms_sender.sweep_stuck_mms_outbox()
                    if (swept_mms > 0) SafeLog.w("marked $swept_mms stuck mms outbox rows failed")
                    MmsFiles.purge_stale(app_context, MmsFiles.referenced_names(scheduled.referenced_attachments()))
                }
            } catch (e: SecurityException) {
                SafeLog.w("stuck outbox sweep denied", e)
            }
            if (role.state.value.is_default) {
                blocks.import_system_blocks()
            }
        }
    }

    private fun watch_subscriptions() {
        try {
            val manager = app_context.getSystemService(SubscriptionManager::class.java) ?: return
            val listener = object : SubscriptionManager.OnSubscriptionsChangedListener() {
                override fun onSubscriptionsChanged() {
                    scope.launch(Dispatchers.IO) {
                        if (!repository.on_subscriptions_changed()) return@launch
                        phones.invalidate()
                        conversations.refresh()
                    }
                }
            }
            @Suppress("DEPRECATION")
            manager.addOnSubscriptionsChangedListener(listener)
            subscription_listener = listener
        } catch (e: RuntimeException) {
            SafeLog.w("subscription listener failed", e)
        }
    }

    fun on_role_changed() {
        role.refresh()
        if (subscription_listener == null) watch_subscriptions()
        phones.invalidate()
        repository.invalidate_self_numbers()
        contacts.invalidate()
        search.invalidate()
        warm_contacts()
        if (role.state.value.is_default) {
            conversations.start()
            conversations.refresh()
            scope.launch(Dispatchers.IO) { scheduled.reschedule_all() }
            scope.launch { blocks.import_system_blocks() }
            if (!pending_deletes.is_empty()) {
                scope.launch {
                    try {
                        replay_pending_deletes(PendingDeleteWorker.settled_before(created_at, System.currentTimeMillis()))
                        if (!pending_deletes.is_empty()) PendingDeleteWorker.schedule(app_context)
                    } catch (e: RuntimeException) {
                        SafeLog.w("pending delete replay failed", e)
                    }
                }
            }
        }
    }

    fun on_resume() {
        val previous = role.state.value
        val next = role.refresh()
        if (next != previous) {
            on_role_changed()
            return
        }
        if (next.is_default) conversations.refresh()
    }

    private fun warm_inbox() {
        if (!inbox_warm.compareAndSet(false, true)) return
        scope.launch { conversations.conversations.collect { } }
        scope.launch { tabs.main_conversations.collect { } }
        scope.launch { tabs.unknown_conversations.collect { } }
        scope.launch { tabs.unknown_count.collect { } }
        scope.launch { tabs.ready.collect { } }
    }

    @Volatile
    var first_frame_held = false

    @Volatile
    private var inbox_composed = false

    @Volatile
    private var inbox_presented = false

    fun begin_first_frame() {
        inbox_composed = false
        inbox_presented = false
    }

    fun mark_inbox_composed(presented: Boolean) {
        inbox_composed = true
        inbox_presented = presented
    }

    fun first_frame_ready(): Boolean {
        if (!inbox_ready()) return false
        return !inbox_composed || inbox_presented
    }

    fun inbox_ready(): Boolean {
        if (!role.state.value.is_default) return true
        return conversations.loaded.value && tabs.ready.value && settings_snapshot.value != null
    }

    private fun warm_contacts() {
        scope.launch(Dispatchers.IO) {
            contacts.preload()
            if (repository.can_read()) repository.preload_canonical_addresses()
        }
    }

    companion object {
        fun from(context: Context): SmsGraph {
            val app = context.applicationContext
            return (app as? SmsGraphProvider)?.sms_graph
                ?: throw IllegalStateException("application must implement SmsGraphProvider")
        }
    }
}

internal const val thread_wallpaper_dir = "wallpapers"

private const val key_migration_prefs = "aster_key_migration"
private const val key_migration_done = "full_number_keys_v1"

internal fun is_thread_wallpaper(file_name: String, thread_id: Long): Boolean = file_name.startsWith("${thread_id}_")
