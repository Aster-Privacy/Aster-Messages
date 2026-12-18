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
import kotlin.random.Random
import okhttp3.Dns
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LinkPreviewGuardPropertyTest {
    private data class cidr(val base: Long, val prefix: Int) {
        fun contains(address: Long): Boolean {
            val mask = if (prefix == 0) 0L else (0xFFFFFFFFL shl (32 - prefix)) and 0xFFFFFFFFL
            return address and mask == base and mask
        }
    }

    private fun ip(a: Int, b: Int, c: Int, d: Int): Long = (a.toLong() shl 24) or (b.toLong() shl 16) or (c.toLong() shl 8) or d.toLong()

    private val must_block = listOf(
        cidr(ip(0, 0, 0, 0), 8),
        cidr(ip(10, 0, 0, 0), 8),
        cidr(ip(100, 64, 0, 0), 10),
        cidr(ip(127, 0, 0, 0), 8),
        cidr(ip(169, 254, 0, 0), 16),
        cidr(ip(172, 16, 0, 0), 12),
        cidr(ip(192, 0, 0, 0), 24),
        cidr(ip(192, 0, 2, 0), 24),
        cidr(ip(192, 168, 0, 0), 16),
        cidr(ip(198, 18, 0, 0), 15),
        cidr(ip(198, 51, 100, 0), 24),
        cidr(ip(203, 0, 113, 0), 24),
        cidr(ip(224, 0, 0, 0), 3),
    )

    private fun to_bytes(address: Long): ByteArray = ByteArray(4) { ((address shr (24 - it * 8)) and 0xFF).toByte() }

    private fun dotted(address: Long): String = to_bytes(address).joinToString(".") { (it.toInt() and 0xFF).toString() }

    private fun random_inside(random: Random, range: cidr): Long {
        val host_bits = 32 - range.prefix
        val host = if (host_bits == 0) 0L else random.nextLong(0, 1L shl host_bits)
        return (range.base or host) and 0xFFFFFFFFL
    }

    private fun mapped(v4: ByteArray): ByteArray = ByteArray(16).also {
        it[10] = -1
        it[11] = -1
        v4.copyInto(it, 12)
    }

    private fun nat64(v4: ByteArray): ByteArray = ByteArray(16).also {
        it[1] = 0x64
        it[2] = 0xFF.toByte()
        it[3] = 0x9B.toByte()
        v4.copyInto(it, 12)
    }

    private fun six_to_four(v4: ByteArray): ByteArray = ByteArray(16).also {
        it[0] = 0x20
        it[1] = 0x02
        v4.copyInto(it, 2)
    }

    @Test
    fun every_address_in_a_reserved_range_is_blocked() {
        val random = Random(4242)
        for (range in must_block) {
            listOf(range.base, (range.base or ((1L shl (32 - range.prefix)) - 1)) and 0xFFFFFFFFL).forEach {
                assertTrue(dotted(it), link_preview_guard.is_blocked_bytes(to_bytes(it)))
            }
            repeat(300) {
                val address = random_inside(random, range)
                assertTrue(dotted(address), link_preview_guard.is_blocked_bytes(to_bytes(address)))
            }
        }
    }

    @Test
    fun reserved_ipv4_stays_blocked_when_wrapped_in_ipv6() {
        val random = Random(77)
        for (range in must_block) {
            repeat(50) {
                val address = random_inside(random, range)
                val v4 = to_bytes(address)
                assertTrue("mapped ${dotted(address)}", link_preview_guard.is_blocked_bytes(mapped(v4)))
                assertTrue("nat64", link_preview_guard.is_blocked_bytes(nat64(v4)))
                assertTrue("6to4", link_preview_guard.is_blocked_bytes(six_to_four(v4)))
            }
        }
    }

    @Test
    fun reserved_ipv4_literals_are_blocked_as_host_names() {
        val random = Random(9)
        for (range in must_block) {
            repeat(50) {
                val host = dotted(random_inside(random, range))
                assertTrue(host, link_preview_guard.is_blocked_host_name(host))
                assertTrue("[::ffff:$host]", link_preview_guard.is_blocked_host_name("[::ffff:$host]"))
            }
        }
    }

    @Test
    fun ipv4_guard_agrees_with_the_reference_for_random_addresses() {
        val random = Random(20261003)
        repeat(20_000) {
            val address = random.nextLong(0, 1L shl 32)
            if (must_block.any { it.contains(address) }) {
                assertTrue(dotted(address), link_preview_guard.is_blocked_bytes(to_bytes(address)))
            }
        }
    }

    @Test
    fun well_known_public_addresses_are_allowed() {
        listOf(ip(8, 8, 8, 8), ip(1, 1, 1, 1), ip(93, 184, 216, 34), ip(172, 32, 0, 1), ip(100, 128, 0, 1), ip(169, 253, 1, 1), ip(223, 255, 255, 254))
            .forEach { assertFalse(dotted(it), link_preview_guard.is_blocked_bytes(to_bytes(it))) }
    }

    @Test
    fun odd_address_lengths_are_blocked() {
        listOf(0, 1, 3, 5, 8, 15, 17, 32).forEach { assertTrue("$it", link_preview_guard.is_blocked_bytes(ByteArray(it))) }
    }

    @Test
    fun ipv6_outside_global_unicast_is_blocked() {
        val random = Random(5)
        repeat(2_000) {
            val bytes = random.nextBytes(16)
            val first = bytes[0].toInt() and 0xFF
            if (first and 0xE0 != 0x20) assertTrue(link_preview_guard.is_blocked_bytes(bytes))
        }
    }

    @Test
    fun special_ipv6_prefixes_are_blocked() {
        listOf("::1", "::", "::7f00:1", "fe80::1", "febf::1", "fec0::1", "fc00::1", "fdff::1", "ff02::1", "2001::1", "2001:0:abcd::1", "2001:db8::1", "2001:db8:ffff::1", "100::1")
            .forEach { assertTrue(it, link_preview_guard.is_blocked_address(InetAddress.getByName(it))) }
    }

    @Test
    fun internal_host_name_variants_are_blocked() {
        listOf(
            "localhost", " localhost ", "LocalHost", "localhost.", "localhost..", "a.localhost", "printer.LOCAL", "db.internal",
            "box.lan", "pc.home", "share.corp", "wiki.intranet", "x.home.arpa", "singlelabel", "", " ", ".", "[::1]", "[fe80::1]",
            "0.0.0.0", "255.255.255.255", "256.1.1.1", "1.2.3.999",
        ).forEach { assertTrue("'$it'", link_preview_guard.is_blocked_host_name(it)) }
    }

    @Test
    fun suffix_matching_does_not_block_lookalike_public_names() {
        listOf("example.com", "local.example.com", "internal-tools.example.com", "lan.example.org", "home.example.net", "corp.example.com")
            .forEach { assertFalse(it, link_preview_guard.is_blocked_host_name(it)) }
    }

    @Test
    fun dns_blocks_legacy_ipv4_spellings_after_resolution() {
        val loopback = InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1))
        val resolver = Dns { listOf(loopback) }
        listOf("127.1", "0177.0.0.1", "0x7f.0.0.1", "127.000.000.001", "rebind.example.com").forEach { host ->
            val result = runCatching { link_preview_dns(resolver).lookup(host) }
            assertTrue(host, result.exceptionOrNull() is UnknownHostException)
        }
    }

    @Test
    fun dns_blocks_dotless_numeric_hosts_before_lookup() {
        var calls = 0
        val resolver = Dns {
            calls++
            listOf(InetAddress.getByAddress(byteArrayOf(93.toByte(), 184.toByte(), 216.toByte(), 34)))
        }
        listOf("2130706433", "0x7f000001", "017700000001").forEach { host ->
            assertTrue(host, runCatching { link_preview_dns(resolver).lookup(host) }.exceptionOrNull() is UnknownHostException)
        }
        assertEquals(0, calls)
    }

    @Test
    fun dns_rejects_empty_answers() {
        val result = runCatching { link_preview_dns { emptyList() }.lookup("example.com") }
        assertTrue(result.exceptionOrNull() is UnknownHostException)
    }

    @Test
    fun dns_rejects_any_private_answer_among_many() {
        val public = InetAddress.getByAddress(byteArrayOf(93.toByte(), 184.toByte(), 216.toByte(), 34))
        val random = Random(3)
        repeat(100) {
            val range = must_block[random.nextInt(must_block.size)]
            val private = InetAddress.getByAddress(to_bytes(random_inside(random, range)))
            val answers = (List(random.nextInt(0, 4)) { public } + private).shuffled(random)
            val result = runCatching { link_preview_dns { answers }.lookup("example.com") }
            assertTrue(result.exceptionOrNull() is UnknownHostException)
        }
    }

    @Test
    fun dns_rejects_ipv6_loopback_answer() {
        val result = runCatching { link_preview_dns { listOf(InetAddress.getByName("::1")) }.lookup("example.com") }
        assertTrue(result.exceptionOrNull() is UnknownHostException)
    }

    @Test
    fun guard_is_safe_to_call_from_many_threads() {
        val failures = java.util.concurrent.atomic.AtomicInteger()
        val threads = List(8) { seed ->
            Thread {
                val random = Random(seed)
                repeat(2_000) {
                    val range = must_block[random.nextInt(must_block.size)]
                    if (!link_preview_guard.is_blocked_bytes(to_bytes(random_inside(random, range)))) failures.incrementAndGet()
                    if (!link_preview_guard.is_blocked_host_name("printer.local")) failures.incrementAndGet()
                }
            }
        }
        threads.forEach { it.start() }
        threads.forEach { it.join() }
        assertEquals(0, failures.get())
    }
}
