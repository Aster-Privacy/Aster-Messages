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

package org.astermail.messages.sms.data

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RcsAddressesTest {

    private fun base32(bytes: ByteArray): String {
        val alphabet = "abcdefghijklmnopqrstuvwxyz234567"
        val out = StringBuilder()
        var buffer = 0
        var bits = 0
        bytes.forEach { byte ->
            buffer = (buffer shl 8) or (byte.toInt() and 0xFF)
            bits += 8
            while (bits >= 5) {
                bits -= 5
                out.append(alphabet[(buffer shr bits) and 31])
            }
            buffer = buffer and ((1 shl bits) - 1)
        }
        if (bits > 0) out.append(alphabet[(buffer shl (5 - bits)) and 31])
        return out.toString()
    }

    private fun bot_address(payload: String): String = base32(payload.toByteArray(Charsets.UTF_8)) + "@bot.rcs.google.com"

    @Test
    fun base32_round_trips() {
        assertArrayEquals("foobar".toByteArray(), RcsAddresses.base32_decode("MZXW6YTBOI======"))
        assertArrayEquals("f".toByteArray(), RcsAddresses.base32_decode("my"))
        assertNull(RcsAddresses.base32_decode("abc1"))
        assertNull(RcsAddresses.base32_decode(""))
    }

    @Test
    fun rcs_domains_are_detected() {
        assertTrue(RcsAddresses.is_rcs_group("abcdef@rcs.google.com"))
        assertFalse(RcsAddresses.is_rcs_group("abcdef@bot.rcs.google.com"))
        assertTrue(RcsAddresses.is_rcs_bot("ABCDEF@BOT.RCS.GOOGLE.COM"))
        assertTrue(RcsAddresses.is_rcs(" abcdef@rcs.google.com "))
        assertFalse(RcsAddresses.is_rcs("+15555550100"))
        assertFalse(RcsAddresses.is_rcs("person@example.com"))
    }

    @Test
    fun bot_name_is_decoded() {
        assertEquals("Acme Store", RcsAddresses.bot_display_name(bot_address("agent;_Acme Store_;_#ff0000")))
        assertEquals("Café 😀", RcsAddresses.bot_display_name(bot_address("agent;_Café 😀_;_#00ff00")))
    }

    @Test
    fun bot_name_rejects_bad_input() {
        assertNull(RcsAddresses.bot_display_name("abcdef@rcs.google.com"))
        assertNull(RcsAddresses.bot_display_name(bot_address("agent")))
        assertNull(RcsAddresses.bot_display_name(bot_address("agent;__;_#ff0000")))
        assertNull(RcsAddresses.bot_display_name("0189@bot.rcs.google.com"))
        assertNull(RcsAddresses.bot_display_name(base32(byteArrayOf(0x61, 0x3B, 0xC3.toByte(), 0x28)) + "@bot.rcs.google.com"))
    }

    @Test
    fun bot_name_is_capped() {
        val name = RcsAddresses.bot_display_name(bot_address("agent;_" + "x".repeat(200) + "_;_#ff0000"))
        assertEquals(80, name?.length)
    }

    @Test
    fun group_members_exclude_self_and_rcs_addresses() {
        val messages = listOf(
            RcsAddrMessage(
                outgoing = true,
                addresses = listOf(
                    RcsAddrRow("+15555550100", RcsAddresses.type_from),
                    RcsAddrRow("+15555550101", RcsAddresses.type_to),
                    RcsAddrRow("+15555550102", RcsAddresses.type_to),
                    RcsAddrRow("group1@rcs.google.com", RcsAddresses.type_to),
                ),
            ),
            RcsAddrMessage(
                outgoing = false,
                addresses = listOf(
                    RcsAddrRow("+15555550103", RcsAddresses.type_from),
                    RcsAddrRow("+15555550100", RcsAddresses.type_to),
                    RcsAddrRow("insert-address-token", RcsAddresses.type_to),
                    RcsAddrRow("5555550101", RcsAddresses.type_cc),
                ),
            ),
        )
        val expected = listOf("+15555550101", "+15555550102", "+15555550103")
        assertEquals(expected, RcsAddresses.group_members(messages, emptyList()))
        assertEquals(expected, RcsAddresses.group_members(messages, listOf("+15555550100")))
    }

    @Test
    fun inbound_only_group_uses_single_recipient_as_self() {
        val messages = listOf(
            RcsAddrMessage(
                outgoing = false,
                addresses = listOf(
                    RcsAddrRow("+15555550104", RcsAddresses.type_from),
                    RcsAddrRow("+15555550100", RcsAddresses.type_to),
                ),
            ),
            RcsAddrMessage(
                outgoing = false,
                addresses = listOf(
                    RcsAddrRow("+15555550105", RcsAddresses.type_from),
                    RcsAddrRow("+15555550100", RcsAddresses.type_to),
                ),
            ),
        )
        assertEquals(listOf("+15555550104", "+15555550105"), RcsAddresses.group_members(messages, emptyList()))
    }

    @Test
    fun group_without_members_is_empty() {
        val messages = listOf(RcsAddrMessage(outgoing = true, addresses = listOf(RcsAddrRow("group1@rcs.google.com", RcsAddresses.type_to))))
        assertEquals(emptyList<String>(), RcsAddresses.group_members(messages, emptyList()))
    }

    @Test
    fun a_single_spoofed_recipient_does_not_hide_a_member() {
        val messages = listOf(
            RcsAddrMessage(
                outgoing = false,
                addresses = listOf(
                    RcsAddrRow("+15555550104", RcsAddresses.type_from),
                    RcsAddrRow("+15555550106", RcsAddresses.type_to),
                ),
            ),
            RcsAddrMessage(
                outgoing = false,
                addresses = listOf(
                    RcsAddrRow("+15555550106", RcsAddresses.type_from),
                    RcsAddrRow("+15555550100", RcsAddresses.type_to),
                    RcsAddrRow("+15555550104", RcsAddresses.type_to),
                ),
            ),
        )
        assertEquals(listOf("+15555550104", "+15555550106", "+15555550100"), RcsAddresses.group_members(messages, emptyList()))
    }

    @Test
    fun incoming_message_without_a_real_sender_names_no_members() {
        val messages = listOf(
            RcsAddrMessage(
                outgoing = false,
                addresses = listOf(
                    RcsAddrRow("x@rcs.google.com", RcsAddresses.type_from),
                    RcsAddrRow("+15555550100", RcsAddresses.type_to),
                    RcsAddrRow("+15555550107", RcsAddresses.type_cc),
                ),
            ),
        )
        assertEquals(emptyList<String>(), RcsAddresses.group_members(messages, listOf("+15555550100")))
    }
}
