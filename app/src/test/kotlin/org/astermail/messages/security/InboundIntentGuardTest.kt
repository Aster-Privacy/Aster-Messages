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

package org.astermail.messages.security

import android.content.Intent
import android.net.Uri
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import java.net.URI
import java.net.URLDecoder
import kotlin.random.Random
import org.astermail.messages.sms.notify.ThreadLaunchToken
import org.astermail.messages.ui.LaunchTarget
import org.astermail.messages.ui.extra_thread_id
import org.astermail.messages.ui.launch_pops_to_list
import org.astermail.messages.ui.launch_recipient_parts
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class InboundIntentGuardTest {
    private val own = "org.astermail.messages"
    private val token = "0123456789abcdef0123456789abcdef"
    private val stream_raw = HashMap<String, String>()

    private fun fake_uri(raw: String): Uri {
        val parsed = URI(raw)
        return mockk {
            every { scheme } returns parsed.scheme
            every { authority } returns parsed.authority
            every { encodedPath } returns parsed.rawPath
            every { schemeSpecificPart } returns parsed.schemeSpecificPart
            every { encodedSchemeSpecificPart } returns parsed.rawSchemeSpecificPart
        }
    }

    private fun stream(raw: String): Uri = fake_uri(raw).also { stream_raw[it.toString()] = raw }

    @Suppress("DEPRECATION")
    private fun intent(
        intent_action: String? = null,
        data_uri: Uri? = null,
        thread_id: Long = -1L,
        presented_token: String? = null,
        text: String? = null,
        sms_body: String? = null,
        attachment: Uri? = null,
        attachments: List<Uri?>? = null,
    ): Intent = mockk {
        every { getLongExtra(extra_thread_id, -1L) } returns thread_id
        every { getStringExtra(any()) } returns null
        every { getStringExtra(ThreadLaunchToken.extra_token) } returns presented_token
        every { getStringExtra(Intent.EXTRA_TEXT) } returns text
        every { getStringExtra("sms_body") } returns sms_body
        every { data } returns data_uri
        every { action } returns intent_action
        every { getParcelableExtra<Uri>(Intent.EXTRA_STREAM) } returns attachment
        every { getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java) } returns attachment
        every { getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM) } returns attachments?.let { ArrayList(it) }
        every { getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java) } returns attachments?.let { ArrayList(it) }
    }

    @Before
    fun set_up() {
        mockkStatic(Uri::class)
        every { Uri.parse(any()) } answers {
            val raw = firstArg<String>()
            fake_uri(stream_raw[raw] ?: raw)
        }
        every { Uri.decode(any()) } answers { URLDecoder.decode(firstArg<String>().replace("+", "%2B"), "UTF-8") }
    }

    @After
    fun tear_down() {
        unmockkAll()
    }

    @Test
    fun allows_ordinary_content_uris() {
        listOf(
            "content://media/external/images/media/5",
            "content://com.example.provider/files/photo.jpg",
            "CONTENT://com.example.provider/a/b",
            "content://com.example.provider/a%20b.png",
        ).forEach { assertTrue(it, inbound_intent_guard.is_allowed_attachment(it, own)) }
    }

    @Test
    fun rejects_non_content_schemes() {
        listOf(
            "file:///data/data/org.astermail.messages/databases/messages.db",
            "file:///sdcard/Download/x.jpg",
            "http://example.com/x.jpg",
            "https://example.com/x.jpg",
            "android.resource://org.astermail.messages/raw/x",
            "javascript:alert(1)",
            "data:text/plain,hi",
            "/data/data/org.astermail.messages/files/x",
            "relative/path",
        ).forEach { assertFalse(it, inbound_intent_guard.is_allowed_attachment(it, own)) }
    }

    @Test
    fun rejects_privileged_system_providers() {
        listOf(
            "content://sms/inbox", "content://mms/part/1", "content://mms-sms/conversations", "content://telephony/carriers",
            "content://icc/adn", "content://call_log/calls", "content://contacts/people", "content://com.android.contacts/contacts",
            "content://com.android.contacts.directory/x", "content://com.android.blockednumber/blocked", "content://settings/secure",
            "content://user_dictionary/words", "content://COM.ANDROID.CONTACTS/contacts", "content://com.android.contact%73/contacts",
        ).forEach { assertFalse(it, inbound_intent_guard.is_allowed_attachment(it, own)) }
    }

    @Test
    fun rejects_the_own_app_providers() {
        listOf(
            "content://org.astermail.messages/x",
            "content://org.astermail.messages.mms/mms/1",
            "content://org.astermail.messages.fileprovider/cache/x",
            "content://ORG.ASTERMAIL.MESSAGES.MMS/mms/1",
        ).forEach { assertFalse(it, inbound_intent_guard.is_allowed_attachment(it, own)) }
        assertFalse(inbound_intent_guard.is_allowed_attachment("content://org.astermail.messages.mms/x", "ORG.ASTERMAIL.MESSAGES"))
        assertTrue(inbound_intent_guard.is_allowed_attachment("content://org.astermail.messagesx/x", own))
    }

    @Test
    fun rejects_userinfo_and_missing_authority() {
        listOf("content://user@com.example.provider/x", "content://a@org.astermail.messages.mms/x", "content:///x", "content:/x", "content:x")
            .forEach { assertFalse(it, inbound_intent_guard.is_allowed_attachment(it, own)) }
    }

    @Test
    fun rejects_path_traversal() {
        listOf(
            "content://com.example.provider/../../data/x",
            "content://com.example.provider/files/..",
            "content://com.example.provider/%2e%2e/x",
            "content://com.example.provider/%2E%2E/x",
            "content://com.example.provider/a/%2e%2E/b",
        ).forEach { assertFalse(it, inbound_intent_guard.is_allowed_attachment(it, own)) }
    }

    @Test
    fun rejects_mixed_encoding_traversal() {
        listOf(
            "content://com.example.provider/.%2e/x",
            "content://com.example.provider/%2e./x",
            "content://com.example.provider/%2E./%2E./x",
        ).forEach { assertFalse(it, inbound_intent_guard.is_allowed_attachment(it, own)) }
    }

    @Test
    fun parse_failure_is_rejected() {
        every { Uri.parse(any()) } throws IllegalArgumentException("bad")
        assertFalse(inbound_intent_guard.is_allowed_attachment("content://com.example.provider/x", own))
    }

    @Test
    fun sanitize_caps_address_and_body() {
        val target = LaunchTarget.Compose("5".repeat(10_000), "b".repeat(100_000), null)
        val clean = inbound_intent_guard.sanitize(target, own) as LaunchTarget.Compose
        assertEquals(inbound_intent_guard.max_address_chars, clean.address!!.length)
        assertEquals(inbound_intent_guard.max_shared_text_chars, clean.body!!.length)
        assertNull(clean.attachment)
    }

    @Test
    fun sanitize_keeps_every_member_of_a_group() {
        val group = (0 until 25).joinToString(", ") { "+1415555${1000 + it}" }
        val clean = inbound_intent_guard.sanitize(LaunchTarget.Compose(group, "hi", null), own) as LaunchTarget.Compose
        assertEquals(group, clean.address)
    }

    @Test
    fun sanitize_caps_the_recipient_count_and_each_recipient() {
        val many = (0 until 5_000).joinToString(",") { "+1415555${1000 + it}" }
        val clean = inbound_intent_guard.sanitize(LaunchTarget.Compose(many, null, null), own) as LaunchTarget.Compose
        assertEquals(inbound_intent_guard.max_recipients, clean.address!!.split(", ").size)
        val long = "5".repeat(10_000)
        val pair = inbound_intent_guard.sanitize(LaunchTarget.Compose("$long;$long", null, null), own) as LaunchTarget.Compose
        assertEquals(listOf(256, 256), pair.address!!.split(", ").map { it.length })
    }

    @Test
    fun sanitize_keeps_short_values_and_nulls() {
        val target = LaunchTarget.Compose("+15555550100", "hello", null)
        assertEquals(target, inbound_intent_guard.sanitize(target, own))
        assertEquals(LaunchTarget.Compose(null, null, null), inbound_intent_guard.sanitize(LaunchTarget.Compose(null, null, null), own))
    }

    @Test
    fun sanitize_drops_disallowed_attachment_but_keeps_text() {
        val target = LaunchTarget.Compose(null, "hello", "content://sms/inbox")
        assertEquals(LaunchTarget.Compose(null, "hello", null), inbound_intent_guard.sanitize(target, own))
        val allowed = LaunchTarget.Compose(null, "hello", "content://media/external/images/media/5")
        assertEquals(allowed, inbound_intent_guard.sanitize(allowed, own))
    }

    @Test
    fun sanitize_passes_other_targets_through() {
        assertNull(inbound_intent_guard.sanitize(null, own))
        assertEquals(LaunchTarget.Thread(7L), inbound_intent_guard.sanitize(LaunchTarget.Thread(7L), own))
    }

    @Test
    fun sanitize_does_not_split_surrogate_pairs() {
        val body = "a".repeat(inbound_intent_guard.max_shared_text_chars - 1) + "😀"
        val clean = inbound_intent_guard.sanitize(LaunchTarget.Compose(null, body, null), own) as LaunchTarget.Compose
        assertFalse(Character.isHighSurrogate(clean.body!!.last()))
    }

    @Test
    fun read_returns_null_for_missing_intent() {
        assertNull(inbound_intent_guard.read(null, own, token))
    }

    @Test
    fun read_survives_hostile_extras() {
        val hostile = mockk<Intent> { every { getLongExtra(any(), any()) } throws IllegalStateException("bad parcel") }
        assertNull(inbound_intent_guard.read(hostile, own, token))
        val denied = mockk<Intent> { every { getLongExtra(any(), any()) } throws SecurityException("denied") }
        assertNull(inbound_intent_guard.read(denied, own, token))
    }

    @Test
    fun trusted_thread_launch_opens_the_thread() {
        assertEquals(LaunchTarget.Thread(42L), inbound_intent_guard.read(intent(thread_id = 42L, presented_token = token), own, token))
    }

    @Test
    fun forged_or_missing_token_never_opens_a_thread() {
        listOf(null, "", token.dropLast(1), token + "0", token.uppercase(), "x").forEach { presented ->
            assertNull(presented, inbound_intent_guard.read(intent(thread_id = 42L, presented_token = presented), own, token))
        }
        assertNull(inbound_intent_guard.read(intent(thread_id = 42L, presented_token = token), own, null))
        assertNull(inbound_intent_guard.read(intent(thread_id = 42L, presented_token = ""), own, ""))
    }

    @Test
    fun seeded_random_tokens_never_open_a_thread() {
        val random = Random(20261003)
        repeat(500) {
            val guess = buildString { repeat(32) { append("0123456789abcdef"[random.nextInt(16)]) } }
            if (guess == token) return@repeat
            assertNull(inbound_intent_guard.read(intent(thread_id = random.nextLong(1, Long.MAX_VALUE), presented_token = guess), own, token))
        }
    }

    @Test
    fun non_positive_thread_ids_are_ignored() {
        listOf(0L, -1L, Long.MIN_VALUE).forEach {
            assertNull(inbound_intent_guard.read(intent(thread_id = it, presented_token = token), own, token))
        }
    }

    @Test
    fun own_thread_scheme_from_outside_is_dropped() {
        val view = intent(intent_action = Intent.ACTION_VIEW, data_uri = fake_uri("aster-sms://thread/42"))
        assertNull(inbound_intent_guard.read(view, own, token))
    }

    @Test
    fun sendto_reads_address_and_body() {
        val sendto = intent(intent_action = Intent.ACTION_SENDTO, data_uri = fake_uri("smsto:+15555550100?body=hello%20there"))
        assertEquals(LaunchTarget.Compose("+15555550100", "hello there", null), inbound_intent_guard.read(sendto, own, token))
    }

    @Test
    fun sendto_keeps_encoded_separators_inside_the_body() {
        val sendto = intent(
            intent_action = Intent.ACTION_SENDTO,
            data_uri = fake_uri("sms:5555550100?body=Tom%20%26%20Jerry%3D100%25&subject=x"),
        )
        assertEquals(LaunchTarget.Compose("5555550100", "Tom & Jerry=100%", null), inbound_intent_guard.read(sendto, own, token))
    }

    @Test
    fun sendto_keeps_several_recipients_apart() {
        val commas = intent(intent_action = Intent.ACTION_SENDTO, data_uri = fake_uri("smsto:+15555550100,555-555-0101?body=hi"))
        assertEquals(LaunchTarget.Compose("+15555550100, 5555550101", "hi", null), inbound_intent_guard.read(commas, own, token))
        val semicolons = intent(intent_action = Intent.ACTION_SENDTO, data_uri = fake_uri("mmsto:5555550100;5555550101;"))
        assertEquals(LaunchTarget.Compose("5555550100, 5555550101", null, null), inbound_intent_guard.read(semicolons, own, token))
        val encoded = intent(intent_action = Intent.ACTION_SENDTO, data_uri = fake_uri("sms:5555550100%2C5555550101"))
        assertEquals(LaunchTarget.Compose("5555550100, 5555550101", null, null), inbound_intent_guard.read(encoded, own, token))
    }

    @Test
    fun sendto_without_an_address_keeps_the_body() {
        val sendto = intent(intent_action = Intent.ACTION_SENDTO, data_uri = fake_uri("sms:?body=hello"))
        assertEquals(LaunchTarget.Compose(null, "hello", null), inbound_intent_guard.read(sendto, own, token))
    }

    @Test
    fun sendto_caps_a_huge_address() {
        val sendto = intent(intent_action = Intent.ACTION_SENDTO, data_uri = fake_uri("smsto:" + "5".repeat(5_000)))
        val target = inbound_intent_guard.read(sendto, own, token) as LaunchTarget.Compose
        assertEquals(inbound_intent_guard.max_address_chars, target.address!!.length)
    }

    @Test
    fun send_drops_a_privileged_stream_and_keeps_text() {
        val send = intent(intent_action = Intent.ACTION_SEND, text = "look", attachment = stream("content://sms/inbox"))
        assertEquals(LaunchTarget.Compose(null, "look", null), inbound_intent_guard.read(send, own, token))
    }

    @Test
    fun send_drops_an_own_provider_stream() {
        val send = intent(intent_action = Intent.ACTION_SEND, attachment = stream("content://org.astermail.messages.mms/mms/1"))
        assertEquals(LaunchTarget.Compose(null, null, null), inbound_intent_guard.read(send, own, token))
    }

    @Test
    fun send_caps_shared_text() {
        val send = intent(intent_action = Intent.ACTION_SEND, text = "x".repeat(250_000))
        val target = inbound_intent_guard.read(send, own, token) as LaunchTarget.Compose
        assertEquals(inbound_intent_guard.max_shared_text_chars, target.body!!.length)
    }

    @Test
    fun send_multiple_keeps_every_allowed_stream_in_order() {
        val first = stream("content://media/external/images/media/5")
        val second = stream("content://com.example.provider/files/clip.mp4")
        val third = stream("content://com.example.provider/files/note.vcf")
        val send = intent(intent_action = Intent.ACTION_SEND_MULTIPLE, text = "look", attachments = listOf(first, second, third))
        assertEquals(
            LaunchTarget.Compose(null, "look", first.toString(), listOf(second.toString(), third.toString())),
            inbound_intent_guard.read(send, own, token),
        )
    }

    @Test
    fun send_multiple_drops_disallowed_streams_and_keeps_the_rest() {
        val allowed = stream("content://media/external/images/media/5")
        val send = intent(
            intent_action = Intent.ACTION_SEND_MULTIPLE,
            attachments = listOf(
                stream("content://sms/inbox"),
                null,
                stream("content://org.astermail.messages.mms/mms/1"),
                allowed,
                stream("content://com.example.provider/%2e%2e/x"),
                stream("file:///sdcard/Download/x.jpg"),
                stream("content://user@com.example.provider/x"),
            ),
        )
        assertEquals(LaunchTarget.Compose(null, null, allowed.toString(), emptyList()), inbound_intent_guard.read(send, own, token))
    }

    @Test
    fun send_multiple_caps_the_number_of_streams() {
        val streams = (1..40).map { stream("content://media/external/images/media/$it") }
        val send = intent(intent_action = Intent.ACTION_SEND_MULTIPLE, attachments = streams)
        val target = inbound_intent_guard.read(send, own, token) as LaunchTarget.Compose
        assertEquals(streams.first().toString(), target.attachment)
        assertEquals(streams.subList(1, inbound_intent_guard.max_shared_attachments).map { it.toString() }, target.more_attachments)
    }

    @Test
    fun send_multiple_without_streams_keeps_text() {
        val missing = intent(intent_action = Intent.ACTION_SEND_MULTIPLE, text = "x".repeat(250_000))
        val target = inbound_intent_guard.read(missing, own, token) as LaunchTarget.Compose
        assertEquals(inbound_intent_guard.max_shared_text_chars, target.body!!.length)
        assertNull(target.attachment)
        assertTrue(target.more_attachments.isEmpty())
        val empty = intent(intent_action = Intent.ACTION_SEND_MULTIPLE, attachments = emptyList())
        assertEquals(LaunchTarget.Compose(null, null, null), inbound_intent_guard.read(empty, own, token))
    }

    @Test
    fun sanitize_filters_and_dedupes_extra_attachments() {
        val good = "content://media/external/images/media/5"
        val other = "content://com.example.provider/files/photo.jpg"
        val target = LaunchTarget.Compose(null, "hi", "content://sms/inbox", listOf(good, "file:///sdcard/x.jpg", good, other))
        assertEquals(LaunchTarget.Compose(null, "hi", good, listOf(other)), inbound_intent_guard.sanitize(target, own))
    }

    @Test
    fun unknown_actions_are_ignored() {
        listOf(null, Intent.ACTION_MAIN, Intent.ACTION_DELETE, "org.example.CUSTOM").forEach {
            assertNull(it, inbound_intent_guard.read(intent(intent_action = it), own, token))
        }
    }

    @Test
    fun line_breaks_in_a_link_split_recipients_instead_of_hiding_them() {
        val hidden = intent(intent_action = Intent.ACTION_SENDTO, data_uri = fake_uri("sms:5555550100%0Aeve@example.com?body=hi"))
        assertEquals(LaunchTarget.Compose("5555550100, eve@example.com", "hi", null), inbound_intent_guard.read(hidden, own, token))
        assertEquals(listOf("a", "b", "c", "d"), launch_recipient_parts("a\r\nb\u2028c\td"))
        assertTrue(launch_recipient_parts("a\nb").none { part -> part.any { it.isISOControl() } })
    }

    @Test
    fun overlong_attachment_uris_are_rejected() {
        val long = "content://media.example/" + "a".repeat(inbound_intent_guard.max_attachment_uri_chars)
        assertFalse(inbound_intent_guard.is_allowed_attachment(long, own))
        assertTrue(inbound_intent_guard.is_allowed_attachment("content://media.example/1", own))
    }

    @Test
    fun repeated_shares_replace_the_previous_compose_screen() {
        assertTrue(launch_pops_to_list("thread/{thread_id}?address={address}&body={body}&attachment={attachment}&message_key={message_key}&search={search}&more_attachments={more_attachments}", opening_thread = false))
        assertTrue(launch_pops_to_list("list", opening_thread = false))
        assertFalse(launch_pops_to_list("register", opening_thread = false))
        assertFalse(launch_pops_to_list("register", opening_thread = true))
        assertFalse(launch_pops_to_list("new_conversation", opening_thread = true))
        assertTrue(launch_pops_to_list("settings", opening_thread = true))
    }
}
