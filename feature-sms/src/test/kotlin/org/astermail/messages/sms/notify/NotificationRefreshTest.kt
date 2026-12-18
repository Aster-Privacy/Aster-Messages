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
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.astermail.messages.sms.data.ContactResolver
import org.astermail.messages.sms.data.MessagePage
import org.astermail.messages.sms.data.MmsReader
import org.astermail.messages.sms.data.SmsRepository
import org.astermail.messages.sms.model.DeliveryState
import org.astermail.messages.sms.model.Message
import org.astermail.messages.sms.model.MessageBox
import org.astermail.messages.sms.settings.AppSettings
import org.junit.Assert.assertEquals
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
class NotificationRefreshTest {
    private lateinit var app: Application
    private lateinit var manager: NotificationManager
    private lateinit var repository: SmsRepository
    private val mms = ArrayList<Message>()

    private val reader = object : MmsReader {
        override fun messages(thread_id: Long): List<Message> = mms.filter { it.thread_id == thread_id }
    }

    @Before
    fun setup() {
        app = RuntimeEnvironment.getApplication()
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        manager = app.getSystemService(NotificationManager::class.java)
        NotificationChannels.ensure(app)
        repository = mockk(relaxed = true)
        every { repository.can_read() } returns true
        every { repository.recent_messages(any(), any()) } returns MessagePage(emptyList(), true)
        every { repository.unread_counts() } returns null
        every { repository.thread_members(any()) } returns emptyList()
        every { repository.display_address(any()) } answers { firstArg() }
    }

    private fun notifier(prefs: MessageNotifier.ThreadPrefsSource? = null): MessageNotifier {
        val contacts = mockk<ContactResolver>(relaxed = true)
        every { contacts.lookup(any()) } returns null
        return MessageNotifier(
            context = app,
            settings = AppSettings(app),
            contacts = contacts,
            repository = repository,
            thread_prefs = prefs,
            app_lock_enabled = { false },
            mms_reader = reader,
        )
    }

    private fun incoming(id: Long, thread_id: Long, body: String, is_mms: Boolean = false) = Message(
        id = id,
        thread_id = thread_id,
        address = "5550100",
        body = body,
        date = 1_700_000_000_000L + id,
        date_sent = 0L,
        box = MessageBox.inbox,
        delivery = DeliveryState.none,
        read = false,
        sub_id = -1,
        is_mms = is_mms,
        error_code = 0,
    )

    private fun posted_text(thread_id: Long): String? = manager.activeNotifications
        .singleOrNull { it.tag == MessageNotifier.thread_tag && it.id == NotificationPrivacy.thread_notification_id(thread_id) }
        ?.notification?.extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString()

    @Test
    fun an_unread_mms_is_posted_again_after_an_update() = runTest {
        val photo = incoming(20L, 7L, "look at this", is_mms = true)
        mms.add(photo)
        every { repository.recent_messages(7L, any()) } returns MessagePage(listOf(incoming(10L, 7L, "older text")), true)
        notifier().notify_incoming(photo)
        notifier().refresh_after_update()
        assertTrue(posted_text(7L).orEmpty().contains("look at this"))
    }

    @Test
    fun a_thread_that_cannot_be_read_keeps_its_notification() = runTest {
        val notifier = notifier()
        notifier.notify_incoming(incoming(30L, 8L, "still here"))
        notifier.refresh_after_update()
        assertTrue(posted_text(8L).orEmpty().contains("still here"))
        every { repository.unread_counts() } returns emptyMap()
        notifier.refresh_after_update()
        assertEquals(null, posted_text(8L))
    }

    @Test
    fun the_message_text_reaches_the_block_check() = runTest {
        val prefs = object : MessageNotifier.ThreadPrefsSource {
            override suspend fun is_muted(thread_id: Long): Boolean = false
            override suspend fun is_blocked(address: String, body: String): Boolean = body == "hello"
        }
        val notifier = notifier(prefs)
        notifier.notify_incoming(incoming(40L, 9L, "hello"))
        assertEquals(null, posted_text(9L))
        notifier.notify_incoming(incoming(41L, 9L, "Your code is 482913"))
        assertTrue(posted_text(9L) != null)
    }
}
