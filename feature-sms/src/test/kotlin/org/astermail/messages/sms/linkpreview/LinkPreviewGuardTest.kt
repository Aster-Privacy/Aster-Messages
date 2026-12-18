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

package org.astermail.messages.sms.linkpreview

import java.net.InetAddress
import java.net.UnknownHostException
import okhttp3.Dns
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LinkPreviewGuardTest {
    private fun bytes(vararg values: Int): ByteArray = ByteArray(values.size) { values[it].toByte() }

    @Test
    fun blocks_private_and_reserved_ipv4() {
        listOf(
            bytes(0, 0, 0, 0),
            bytes(10, 1, 2, 3),
            bytes(127, 0, 0, 1),
            bytes(100, 64, 0, 1),
            bytes(169, 254, 169, 254),
            bytes(172, 16, 0, 1),
            bytes(172, 31, 255, 255),
            bytes(192, 168, 1, 1),
            bytes(192, 0, 0, 8),
            bytes(198, 18, 0, 1),
            bytes(224, 0, 0, 1),
            bytes(255, 255, 255, 255),
        ).forEach { assertTrue(it.joinToString("."), link_preview_guard.is_blocked_bytes(it)) }
    }

    @Test
    fun allows_public_ipv4() {
        assertFalse(link_preview_guard.is_blocked_bytes(bytes(93, 184, 216, 34)))
        assertFalse(link_preview_guard.is_blocked_bytes(bytes(172, 32, 0, 1)))
        assertFalse(link_preview_guard.is_blocked_bytes(bytes(8, 8, 8, 8)))
    }

    @Test
    fun blocks_local_and_mapped_ipv6() {
        listOf("::1", "::", "fe80::1", "fc00::1", "fd12:3456::1", "ff02::1", "::ffff:127.0.0.1", "::ffff:10.0.0.1", "64:ff9b::a00:1", "2002:a00:1::", "2001:db8::1")
            .forEach { assertTrue(it, link_preview_guard.is_blocked_address(InetAddress.getByName(it))) }
    }

    @Test
    fun allows_public_ipv6() {
        assertFalse(link_preview_guard.is_blocked_address(InetAddress.getByName("2606:4700::1111")))
        assertFalse(link_preview_guard.is_blocked_bytes(ByteArray(16).also { it[10] = -1; it[11] = -1; it[12] = 8; it[13] = 8; it[14] = 8; it[15] = 8 }))
    }

    @Test
    fun blocks_internal_host_names() {
        listOf("localhost", "LOCALHOST.", "router", "printer.local", "nas.home.arpa", "app.internal", "127.0.0.1", "10.0.0.5", "999.1.1.1", "[::1]", "")
            .forEach { assertTrue(it, link_preview_guard.is_blocked_host_name(it)) }
    }

    @Test
    fun allows_public_host_names() {
        listOf("example.com", "astermail.org", "www.youtube.com", "8.8.8.8")
            .forEach { assertFalse(it, link_preview_guard.is_blocked_host_name(it)) }
    }

    @Test
    fun dns_rejects_rebinding_to_private_address() {
        val rebinding = Dns { listOf(InetAddress.getByName("93.184.216.34"), InetAddress.getByName("10.0.0.1")) }
        val result = runCatching { link_preview_dns(rebinding).lookup("example.com") }
        assertTrue(result.exceptionOrNull() is UnknownHostException)
    }

    @Test
    fun dns_rejects_blocked_name_before_lookup() {
        var called = false
        val spy = Dns {
            called = true
            listOf(InetAddress.getByName("93.184.216.34"))
        }
        val result = runCatching { link_preview_dns(spy).lookup("intranet.corp") }
        assertTrue(result.exceptionOrNull() is UnknownHostException)
        assertFalse(called)
    }

    @Test
    fun dns_passes_public_addresses() {
        val public = InetAddress.getByName("93.184.216.34")
        assertEquals(listOf(public), link_preview_dns { listOf(public) }.lookup("example.com"))
    }
}
