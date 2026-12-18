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

package org.astermail.messages.sms.mms

import org.astermail.messages.sms.data.SmsRepository
import org.astermail.messages.sms.data.retrieved_mms_thread
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MmsOriginPolicyTest {
    @Test
    fun only_http_locations_with_a_host_are_fetched() {
        assertTrue(is_mms_fetch_location("http://mmsc.example.net/get?id=1"))
        assertTrue(is_mms_fetch_location("HTTPS://MMSC.example.net:8080/x"))
        assertTrue(is_mms_fetch_location("http://[2001:db8::1]:80/x"))
        assertFalse(is_mms_fetch_location("file:///data/data/org.astermail.messages/x"))
        assertFalse(is_mms_fetch_location("content://sms/inbox"))
        assertFalse(is_mms_fetch_location("ftp://mmsc.example.net/x"))
        assertFalse(is_mms_fetch_location("http:///x"))
        assertFalse(is_mms_fetch_location("http://user@evil.example/x"))
        assertFalse(is_mms_fetch_location("http://mmsc.example.net/a b"))
        assertFalse(is_mms_fetch_location("mmsc.example.net/x"))
        assertFalse(is_mms_fetch_location(null))
        assertFalse(is_mms_fetch_location("http://a.example/" + "x".repeat(max_location_chars)))
    }

    @Test
    fun private_carrier_addresses_are_fetched() {
        listOf(
            "http://10.188.239.133/x",
            "http://172.16.0.9:8002/x",
            "http://192.168.192.192/x",
            "http://100.64.3.2/x",
            "http://[fd00::12]/x",
            "http://[::ffff:10.0.0.1]/x",
            "http://mmsc/x",
            "http://1and1.example/x",
        ).forEach { assertTrue(it, is_mms_fetch_location(it)) }
    }

    @Test
    fun hosts_that_are_never_a_carrier_server_are_not_fetched() {
        listOf(
            "http://localhost:8080/x",
            "http://a.localhost./x",
            "http://127.0.0.1/x",
            "http://127.1/x",
            "http://2130706433/x",
            "http://0x7f.0.0.1/x",
            "http://0177.0.0.1/x",
            "http://0.0.0.0/x",
            "http://169.254.169.254/x",
            "http://224.0.0.1/x",
            "http://255.255.255.255/x",
            "http://10.0.0.999/x",
            "http://[::]/x",
            "http://[::1]/x",
            "http://[::ffff:127.0.0.1]/x",
            "http://[::ffff:7f00:1]/x",
            "http://[fe80::1]/x",
            "http://[ff02::1]/x",
            "http://[not-an-address]/x",
        ).forEach { assertFalse(it, is_mms_fetch_location(it)) }
    }

    @Test
    fun ack_location_requires_a_fetchable_url() {
        assertNull(mms_notify_location("file:///sdcard/x", true))
        assertEquals("http://mmsc.example.net/a", mms_notify_location("http://mmsc.example.net/a", true))
    }

    @Test
    fun repeat_from_another_sender_is_not_the_same_origin() {
        assertFalse(is_same_mms_origin("+15550000001", "http://mmsc.example.net/a", 1, "+15550000002", "http://mmsc.example.net/a", 1))
        assertFalse(is_same_mms_origin("+15550000001", "http://mmsc.example.net/a", 1, null, "http://mmsc.example.net/a", 1))
    }

    @Test
    fun repeat_with_another_host_or_sim_is_not_the_same_origin() {
        assertFalse(is_same_mms_origin("+15550000001", "http://mmsc.example.net/a", 1, "+15550000001", "http://evil.example/a", 1))
        assertFalse(is_same_mms_origin("+15550000001", "http://mmsc.example.net/a", 1, "+15550000001", "http://mmsc.example.net/a", 2))
    }

    @Test
    fun genuine_repeat_is_the_same_origin() {
        assertTrue(is_same_mms_origin("+15550000001", "http://mmsc.example.net/a", 1, "5550000001", "http://MMSC.example.net/b", 1))
        assertTrue(is_same_mms_origin(null, "http://mmsc.example.net/a", -1, null, "http://mmsc.example.net/a", 2))
    }

    @Test
    fun blocked_or_spam_senders_are_not_downloaded_automatically() {
        assertTrue(mms_auto_download_allowed(auto_enabled = true, sender_blocked = false, marked_spam = false))
        assertFalse(mms_auto_download_allowed(auto_enabled = true, sender_blocked = true, marked_spam = false))
        assertFalse(mms_auto_download_allowed(auto_enabled = true, sender_blocked = false, marked_spam = true))
        assertFalse(mms_auto_download_allowed(auto_enabled = false, sender_blocked = false, marked_spam = false))
    }

    @Test
    fun placeholder_thread_is_used_only_when_the_sender_matches() {
        assertEquals(42L, mms_placeholder_thread(42L, "+15550000001", "5550000001"))
        assertNull(mms_placeholder_thread(42L, "+15550000001", "+15550000009"))
        assertNull(mms_placeholder_thread(42L, null, "+15550000001"))
        assertNull(mms_placeholder_thread(0L, "+15550000001", "+15550000001"))
    }

    @Test
    fun hidden_sender_with_one_cc_is_not_filed_in_that_contacts_thread() {
        val contact_thread = 7L
        val group_thread = 99L
        val placeholder = mms_placeholder_thread(contact_thread, "+15550000003", SmsRepository.unknown_sender_address)
        val thread = retrieved_mms_thread(placeholder, other_recipient_count = 1) { group_thread }
        assertEquals(group_thread, thread)
    }
}
