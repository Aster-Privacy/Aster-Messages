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

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import androidx.core.content.LocusIdCompat
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import org.astermail.messages.sms.R
import org.astermail.messages.sms.util.SafeLog

class ShortcutStamps {
    private val entries = LinkedHashMap<Long, String>()

    @Synchronized
    fun matches(thread_id: Long, stamp: String): Boolean = entries[thread_id] == stamp

    @Synchronized
    fun record(thread_id: Long, stamp: String, capacity: Int) {
        entries.remove(thread_id)
        entries[thread_id] = stamp
        val limit = capacity.coerceAtLeast(1)
        val oldest = entries.keys.iterator()
        while (entries.size > limit && oldest.hasNext()) {
            oldest.next()
            oldest.remove()
        }
    }

    @Synchronized
    fun remove(thread_id: Long) {
        entries.remove(thread_id)
    }

    @Synchronized
    fun clear() {
        entries.clear()
    }
}

object ConversationShortcuts {
    const val action_bubble = "org.astermail.messages.action.BUBBLE_THREAD"
    const val extra_thread_id = "org.astermail.messages.extra.THREAD_ID"
    private const val bubble_height_dp = 600

    private val pushed = ShortcutStamps()

    private const val shortcut_prefix = "thread_"

    fun shortcut_id(thread_id: Long): String = shortcut_prefix + thread_id

    fun push(context: Context, thread_id: Long, title: String, icon: IconCompat, persons: List<Person>): Boolean {
        if (thread_id <= 0) return false
        val stamp = "$title|${persons.size}|${icon.hashCode()}"
        if (pushed.matches(thread_id, stamp)) return true
        val intent = thread_intent(context, thread_id) ?: return false
        val id = shortcut_id(thread_id)
        val info = ShortcutInfoCompat.Builder(context, id)
            .setShortLabel(title.ifBlank { " " })
            .setLongLived(true)
            .setLocusId(LocusIdCompat(id))
            .setIcon(icon)
            .setIntent(intent)
            .setPersons(persons.toTypedArray())
            .build()
        return try {
            ShortcutManagerCompat.pushDynamicShortcut(context, info)
            pushed.record(thread_id, stamp, ShortcutManagerCompat.getMaxShortcutCountPerActivity(context) - 1)
            true
        } catch (e: RuntimeException) {
            SafeLog.w("conversation shortcut push failed: ${e.javaClass.simpleName}")
            false
        }
    }

    private fun thread_intent(context: Context, thread_id: Long): Intent? {
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return null
        intent.action = Intent.ACTION_VIEW
        intent.data = Uri.parse("aster-sms://thread/$thread_id")
        intent.putExtra(extra_thread_id, thread_id)
        ThreadLaunchToken.stamp(context, intent)
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        return intent
    }

    internal fun thread_id_of(shortcut_id: String): Long? =
        shortcut_id.takeIf { it.startsWith(shortcut_prefix) }?.removePrefix(shortcut_prefix)?.toLongOrNull()?.takeIf { it > 0 }

    private fun reset_pinned(context: Context, only_thread_id: Long? = null) {
        try {
            val thread_ids = ShortcutManagerCompat.getShortcuts(context, ShortcutManagerCompat.FLAG_MATCH_PINNED)
                .mapNotNull { thread_id_of(it.id) }
                .filter { only_thread_id == null || it == only_thread_id }
            if (thread_ids.isEmpty()) return
            val label = context.applicationInfo.loadLabel(context.packageManager).toString().ifBlank { context.packageName }
            val icon = IconCompat.createWithResource(context, context.applicationInfo.icon.takeIf { it != 0 } ?: R.drawable.ic_aster_logo)
            val person = Person.Builder().setName(label).build()
            val plain = thread_ids.mapNotNull { thread_id ->
                val intent = thread_intent(context, thread_id) ?: return@mapNotNull null
                ShortcutInfoCompat.Builder(context, shortcut_id(thread_id))
                    .setShortLabel(label)
                    .setIcon(icon)
                    .setIntent(intent)
                    .setPerson(person)
                    .build()
            }
            if (!ShortcutManagerCompat.updateShortcuts(context, plain)) SafeLog.w("pinned shortcut update refused")
        } catch (e: RuntimeException) {
            SafeLog.w("pinned shortcut update failed: ${e.javaClass.simpleName}")
        }
    }

    fun remove(context: Context, thread_id: Long) {
        pushed.remove(thread_id)
        reset_pinned(context, thread_id)
        try {
            ShortcutManagerCompat.removeLongLivedShortcuts(context, listOf(shortcut_id(thread_id)))
        } catch (e: RuntimeException) {
            SafeLog.w("conversation shortcut remove failed: ${e.javaClass.simpleName}")
        }
    }

    fun remove_all(context: Context) {
        pushed.clear()
        reset_pinned(context)
        try {
            val ids = ShortcutManagerCompat.getShortcuts(context, ShortcutManagerCompat.FLAG_MATCH_DYNAMIC or ShortcutManagerCompat.FLAG_MATCH_CACHED)
                .map { it.id }
                .filter { it.startsWith(shortcut_prefix) }
            if (ids.isNotEmpty()) ShortcutManagerCompat.removeLongLivedShortcuts(context, ids)
            ShortcutManagerCompat.removeAllDynamicShortcuts(context)
        } catch (e: RuntimeException) {
            SafeLog.w("conversation shortcut clear failed: ${e.javaClass.simpleName}")
        }
    }

    fun bubble_metadata(context: Context, thread_id: Long, icon: IconCompat): NotificationCompat.BubbleMetadata? {
        val intent = Intent(action_bubble).apply {
            setPackage(context.packageName)
            data = Uri.parse("aster-sms://bubble/$thread_id")
            putExtra(extra_thread_id, thread_id)
        }
        val resolved = try {
            context.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        } catch (e: RuntimeException) {
            null
        } ?: return null
        intent.setClassName(context.packageName, resolved.activityInfo.name)
        val request = NotificationPrivacy.request_code(thread_id, NotificationPrivacy.slot_bubble)
        val pending = PendingIntent.getActivity(context, request, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
        return NotificationCompat.BubbleMetadata.Builder(pending, icon)
            .setDesiredHeight(bubble_height_dp)
            .setSuppressNotification(false)
            .build()
    }
}
