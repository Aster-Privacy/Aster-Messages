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

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.graphics.drawable.Icon
import androidx.core.content.ContextCompat
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.astermail.messages.sms.R
import org.astermail.messages.sms.data.ContactResolver
import org.astermail.messages.sms.data.SmsRepository
import org.astermail.messages.sms.settings.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NotificationIconRefreshTest {

    private lateinit var app: Application
    private lateinit var manager: NotificationManager
    private lateinit var notifier: MessageNotifier
    private val stale_icon = android.R.drawable.sym_action_chat

    @Before
    fun setup() {
        app = RuntimeEnvironment.getApplication()
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        manager = app.getSystemService(NotificationManager::class.java)
        val repository = mockk<SmsRepository>(relaxed = true)
        every { repository.can_read() } returns false
        notifier = MessageNotifier(
            context = app,
            settings = mockk<AppSettings>(relaxed = true),
            contacts = mockk<ContactResolver>(relaxed = true),
            repository = repository,
            thread_prefs = null,
            app_lock_enabled = { false },
        )
    }

    private fun stale(title: String, group_summary: Boolean = false): Notification {
        val hidden = Notification.Builder(app, NotificationChannels.messages)
            .setSmallIcon(stale_icon)
            .setContentTitle(title)
            .build()
        return Notification.Builder(app, NotificationChannels.messages)
            .setSmallIcon(stale_icon)
            .setContentTitle(title)
            .setGroup(MessageNotifier.group_key)
            .setGroupSummary(group_summary)
            .setPublicVersion(hidden)
            .build()
    }

    private fun posted(tag: String?, id: Int): Notification =
        manager.activeNotifications.single { it.tag == tag && it.id == id }.notification

    private fun Notification.icon_res(): Int = smallIcon.resId

    @Test
    fun notifications_from_the_previous_build_get_the_current_icon() = runTest {
        manager.notify(MessageNotifier.thread_tag, 42, stale("Long thread 70"))
        manager.notify(MessageNotifier.thread_tag, 43, stale("555-0199"))
        manager.notify(null, MessageNotifier.summary_id, stale("2 new messages", group_summary = true))
        manager.notify(MessageNotifier.failure_sms_tag, 7, stale("Not sent"))
        manager.notify(MessageNotifier.scheduled_waiting_tag, 8, stale("Waiting"))

        notifier.refresh_after_update()

        val accent = ContextCompat.getColor(app, R.color.notification_accent)
        listOf(
            MessageNotifier.thread_tag to 42,
            MessageNotifier.thread_tag to 43,
            null to MessageNotifier.summary_id,
            MessageNotifier.failure_sms_tag to 7,
            MessageNotifier.scheduled_waiting_tag to 8,
        ).forEach { (tag, id) ->
            val notification = posted(tag, id)
            assertEquals("$tag/$id small icon", R.drawable.ic_notification, notification.icon_res())
            assertEquals("$tag/$id icon type", Icon.TYPE_RESOURCE, notification.smallIcon.type)
            assertEquals("$tag/$id accent", accent, notification.color)
            assertEquals("$tag/$id lock screen icon", R.drawable.ic_notification, notification.publicVersion.icon_res())
            assertTrue("$tag/$id stays quiet", notification.flags and Notification.FLAG_ONLY_ALERT_ONCE != 0)
        }
        assertEquals("Long thread 70", posted(MessageNotifier.thread_tag, 42).extras.getCharSequence(Notification.EXTRA_TITLE).toString())
    }

    @Test
    fun refresh_leaves_notifications_it_does_not_own_alone() = runTest {
        manager.notify("media", 9, stale("Playing"))
        notifier.refresh_after_update()
        assertEquals(stale_icon, posted("media", 9).icon_res())
    }

    @Test
    fun new_failure_notifications_use_the_app_icon() {
        notifier.notify_reply_failed(5L)
        assertEquals(R.drawable.ic_notification, posted(MessageNotifier.reply_failure_tag, 5).icon_res())
    }

    @Test
    fun only_known_tags_are_restyled() {
        assertTrue(MessageNotifier.restyles(MessageNotifier.thread_tag, 3, emptySet()))
        assertFalse(MessageNotifier.restyles(MessageNotifier.thread_tag, 3, setOf(3L)))
        assertTrue(MessageNotifier.restyles(null, MessageNotifier.summary_id, emptySet()))
        assertFalse(MessageNotifier.restyles(null, 99, emptySet()))
        assertTrue(MessageNotifier.restyles(MessageNotifier.failure_mms_tag, 2, emptySet()))
        assertFalse(MessageNotifier.restyles("ranker_group", 2, emptySet()))
    }
}
