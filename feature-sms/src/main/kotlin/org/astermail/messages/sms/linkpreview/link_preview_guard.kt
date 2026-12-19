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
import java.util.Locale
import okhttp3.Dns

object link_preview_guard {
    private val blocked_host_suffixes = listOf(".localhost", ".local", ".internal", ".lan", ".home", ".corp", ".intranet", ".home.arpa")
    private val ipv4_literal = Regex("^\\d{1,3}(\\.\\d{1,3}){3}$")

    fun is_blocked_address(address: InetAddress): Boolean = is_blocked_bytes(address.address)

    fun is_blocked_bytes(bytes: ByteArray): Boolean = when (bytes.size) {
        4 -> is_blocked_ipv4(bytes)
        16 -> is_blocked_ipv6(bytes)
        else -> true
    }

    fun is_blocked_host_name(host: String): Boolean {
        val name = host.trim().trimEnd('.').lowercase(Locale.ROOT)
        if (name.isEmpty() || name == "localhost" || '.' !in name && ':' !in name) return true
        if (blocked_host_suffixes.any { name.endsWith(it) }) return true
        if (ipv4_literal.matches(name)) {
            val parts = name.split('.').map { it.toInt() }
            if (parts.any { it > 255 }) return true
            return is_blocked_ipv4(ByteArray(4) { parts[it].toByte() })
        }
        if (':' in name || name.startsWith("[")) {
            return try {
                is_blocked_address(InetAddress.getByName(name.removePrefix("[").removeSuffix("]")))
            } catch (e: UnknownHostException) {
                true
            } catch (e: SecurityException) {
                true
            }
        }
        return false
    }

    private fun u(byte: Byte): Int = byte.toInt() and 0xFF

    private fun is_blocked_ipv4(b: ByteArray): Boolean {
        val a0 = u(b[0])
        val a1 = u(b[1])
        val a2 = u(b[2])
        return when {
            a0 == 0 -> true
            a0 == 10 -> true
            a0 == 127 -> true
            a0 == 100 && a1 in 64..127 -> true
            a0 == 169 && a1 == 254 -> true
            a0 == 172 && a1 in 16..31 -> true
            a0 == 192 && a1 == 0 && a2 == 0 -> true
            a0 == 192 && a1 == 0 && a2 == 2 -> true
            a0 == 192 && a1 == 168 -> true
            a0 == 198 && a1 in 18..19 -> true
            a0 == 198 && a1 == 51 && a2 == 100 -> true
            a0 == 203 && a1 == 0 && a2 == 113 -> true
            a0 >= 224 -> true
            else -> false
        }
    }

    private fun is_blocked_ipv6(b: ByteArray): Boolean {
        val first_ten_zero = (0 until 10).all { b[it].toInt() == 0 }
        if (first_ten_zero && u(b[10]) == 0xFF && u(b[11]) == 0xFF) return is_blocked_ipv4(b.copyOfRange(12, 16))
        if (first_ten_zero && b[10].toInt() == 0 && b[11].toInt() == 0) return true
        val b0 = u(b[0])
        val b1 = u(b[1])
        if ((b0 and 0xFE) == 0xFC) return true
        if (b0 == 0xFE && (b1 and 0xC0) == 0x80) return true
        if (b0 == 0xFE && (b1 and 0xC0) == 0xC0) return true
        if (b0 == 0xFF) return true
        if (b0 == 0x00 && b1 == 0x64 && u(b[2]) == 0xFF && u(b[3]) == 0x9B) return is_blocked_ipv4(b.copyOfRange(12, 16))
        if (b0 == 0x20 && b1 == 0x02) return is_blocked_ipv4(b.copyOfRange(2, 6))
        if (b0 == 0x20 && b1 == 0x01 && b[2].toInt() == 0 && b[3].toInt() == 0) return true
        if (b0 == 0x20 && b1 == 0x01 && u(b[2]) == 0x0D && u(b[3]) == 0xB8) return true
        if ((b0 and 0xE0) != 0x20) return true
        return false
    }
}

class link_preview_dns(private val delegate: Dns = Dns.SYSTEM) : Dns {
    override fun lookup(hostname: String): List<InetAddress> {
        if (link_preview_guard.is_blocked_host_name(hostname)) throw UnknownHostException("host not allowed")
        val resolved = delegate.lookup(hostname)
        if (resolved.isEmpty() || resolved.any { link_preview_guard.is_blocked_address(it) }) {
            throw UnknownHostException("address not allowed")
        }
        return resolved
    }
}
