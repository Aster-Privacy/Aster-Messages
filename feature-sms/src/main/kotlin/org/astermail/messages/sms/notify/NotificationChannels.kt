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

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.os.Build
import android.provider.Settings
import androidx.annotation.RequiresApi
import org.astermail.messages.sms.util.SafeLog
import org.astermail.messages.sms.R

object NotificationChannels {
    const val messages = "messages"
    const val otp = "otp"
    const val silent = "silent"
    const val failures = "failures"

    fun ensure(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val audio = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION_COMMUNICATION_INSTANT)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val sound = Settings.System.DEFAULT_NOTIFICATION_URI
        val message_channel = NotificationChannel(messages, context.getString(R.string.channel_messages), NotificationManager.IMPORTANCE_HIGH).apply {
            description = context.getString(R.string.channel_messages_description)
            enableVibration(true)
            enableLights(true)
            setSound(sound, audio)
            setShowBadge(true)
            lockscreenVisibility = Notification.VISIBILITY_PRIVATE
        }
        val otp_channel = NotificationChannel(otp, context.getString(R.string.channel_otp), NotificationManager.IMPORTANCE_HIGH).apply {
            description = context.getString(R.string.channel_otp_description)
            enableVibration(true)
            setSound(sound, audio)
            setShowBadge(true)
            lockscreenVisibility = Notification.VISIBILITY_PRIVATE
        }
        val silent_channel = NotificationChannel(silent, context.getString(R.string.channel_silent), NotificationManager.IMPORTANCE_LOW).apply {
            description = context.getString(R.string.channel_silent_description)
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_PRIVATE
        }
        val failure_channel = NotificationChannel(failures, context.getString(R.string.channel_failures), NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = context.getString(R.string.channel_failures_description)
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_PRIVATE
        }
        manager.createNotificationChannels(listOf(message_channel, otp_channel, silent_channel, failure_channel))
    }

    fun conversation_channel_id(thread_id: Long): String = "$conversation_prefix$thread_id"

    fun channel_for_thread(context: Context, thread_id: Long): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R || thread_id <= 0) return null
        val manager = context.getSystemService(NotificationManager::class.java) ?: return null
        return try {
            manager.getNotificationChannel(messages, ConversationShortcuts.shortcut_id(thread_id))?.id
        } catch (e: RuntimeException) {
            SafeLog.w("conversation channel lookup failed: ${e.javaClass.simpleName}")
            null
        }
    }

    fun conversation_settings_intent(context: Context, thread_id: Long, title: String, hide_title: Boolean): Intent {
        ensure(context)
        val base = Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            .putExtra(Settings.EXTRA_CHANNEL_ID, messages)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R || thread_id <= 0) return base
        val manager = context.getSystemService(NotificationManager::class.java) ?: return base
        val shortcut = ConversationShortcuts.shortcut_id(thread_id)
        val name = if (hide_title) context.getString(R.string.channel_messages) else title.ifBlank { context.getString(R.string.channel_messages) }
        try {
            val existing = manager.getNotificationChannel(messages, shortcut)
            if (existing != null) {
                if (existing.name?.toString() != name) rename(manager, existing, name)
            } else {
                val parent = manager.getNotificationChannel(messages)
                val channel = NotificationChannel(
                    conversation_channel_id(thread_id),
                    name,
                    parent?.importance ?: NotificationManager.IMPORTANCE_HIGH,
                ).apply {
                    setConversationId(messages, shortcut)
                    description = context.getString(R.string.notify_conversation_channel_description)
                    enableVibration(parent?.shouldVibrate() ?: true)
                    setSound(parent?.sound ?: Settings.System.DEFAULT_NOTIFICATION_URI, parent?.audioAttributes)
                    setShowBadge(true)
                    lockscreenVisibility = Notification.VISIBILITY_PRIVATE
                }
                manager.createNotificationChannel(channel)
            }
        } catch (e: RuntimeException) {
            SafeLog.w("conversation channel create failed: ${e.javaClass.simpleName}")
            return base
        }
        return base.putExtra(Settings.EXTRA_CONVERSATION_ID, shortcut)
    }

    fun delete_conversation(context: Context, thread_id: Long) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R || thread_id <= 0) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        try {
            val existing = manager.getNotificationChannel(messages, ConversationShortcuts.shortcut_id(thread_id)) ?: return
            manager.deleteNotificationChannel(existing.id)
        } catch (e: RuntimeException) {
            SafeLog.w("conversation channel delete failed: ${e.javaClass.simpleName}")
        }
    }

    fun hide_conversation_names(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val generic = context.getString(R.string.channel_messages)
        try {
            manager.notificationChannels
                .filter { it.id.startsWith(conversation_prefix) && it.name?.toString() != generic }
                .forEach { rename(manager, it, generic) }
        } catch (e: RuntimeException) {
            SafeLog.w("conversation channel rename failed: ${e.javaClass.simpleName}")
        }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun rename(manager: NotificationManager, existing: NotificationChannel, name: String) {
        val renamed = NotificationChannel(existing.id, name, existing.importance).apply {
            description = existing.description
            existing.conversationId?.let { setConversationId(existing.parentChannelId ?: messages, it) }
        }
        manager.createNotificationChannel(renamed)
    }

    private const val conversation_prefix = "conversation_"
}
