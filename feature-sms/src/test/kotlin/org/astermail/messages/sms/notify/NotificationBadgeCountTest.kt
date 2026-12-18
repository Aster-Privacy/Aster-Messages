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
import android.app.NotificationManager
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.astermail.messages.sms.data.ContactResolver
import org.astermail.messages.sms.data.MessagePage
import org.astermail.messages.sms.data.SmsRepository
import org.astermail.messages.sms.model.DeliveryState
import org.astermail.messages.sms.model.Message
import org.astermail.messages.sms.model.MessageBox
import org.astermail.messages.sms.settings.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NotificationBadgeCountTest {

    private lateinit var app: Application
    private lateinit var manager: NotificationManager
    private lateinit var repository: SmsRepository
    private lateinit var notifier: MessageNotifier

    @Before
    fun setup() {
        app = RuntimeEnvironment.getApplication()
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        manager = app.getSystemService(NotificationManager::class.java)
        NotificationChannels.ensure(app)
        repository = mockk(relaxed = true)
        every { repository.can_read() } returns true
        every { repository.recent_messages(any(), any()) } returns MessagePage(emptyList(), true)
        every { repository.thread_members(any()) } returns emptyList()
        every { repository.display_address(any()) } answers { firstArg() }
        val contacts = mockk<ContactResolver>(relaxed = true)
        every { contacts.lookup(any()) } returns null
        notifier = MessageNotifier(
            context = app,
            settings = AppSettings(app),
            contacts = contacts,
            repository = repository,
            thread_prefs = null,
            app_lock_enabled = { false },
        )
    }

    private fun incoming(id: Long, thread_id: Long) = Message(
        id = id,
        thread_id = thread_id,
        address = "5550100",
        body = "hello $id",
        date = 1_700_000_000_000L + id,
        date_sent = 0L,
        box = MessageBox.inbox,
        delivery = DeliveryState.none,
        read = false,
        sub_id = -1,
        is_mms = false,
        error_code = 0,
    )

    private fun thread_number(thread_id: Long): Int = manager.activeNotifications
        .single { it.tag == MessageNotifier.thread_tag && it.id == NotificationPrivacy.thread_notification_id(thread_id) }
        .notification.number

    @Test
    fun app_icon_counter_shows_every_unread_message_in_the_thread() = runTest {
        every { repository.unread_counts() } returns mapOf(5L to 12)
        notifier.notify_incoming(incoming(100L, 5L))
        assertEquals(12, thread_number(5L))
    }

    @Test
    fun app_icon_counter_never_drops_below_the_messages_shown() = runTest {
        every { repository.unread_counts() } returns emptyMap()
        notifier.notify_incoming(incoming(101L, 6L))
        notifier.notify_incoming(incoming(102L, 6L))
        assertEquals(2, thread_number(6L))
    }

    @Test
    fun badge_count_prefers_the_stored_unread_total() {
        assertEquals(12, NotificationPrivacy.badge_count(8, 12))
        assertEquals(3, NotificationPrivacy.badge_count(3, null))
        assertEquals(3, NotificationPrivacy.badge_count(3, 1))
        assertEquals(1, NotificationPrivacy.badge_count(0, 0))
    }
}
