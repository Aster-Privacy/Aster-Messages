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

package org.astermail.messages.sms.util

enum class SmsEncoding { gsm7, ucs2 }

data class SegmentInfo(
    val segments: Int,
    val remaining_in_segment: Int,
    val encoding: SmsEncoding,
    val units_used: Int,
)

private const val gsm7_basic: String =
    "@£\$¥èéùìòÇ\nØø\rÅåΔ_ΦΓΛΩΠΨΣΘΞÆæßÉ !\"#¤%&'()*+,-./0123456789:;<=>?¡ABCDEFGHIJKLMNOPQRSTUVWXYZÄÖÑÜ§¿abcdefghijklmnopqrstuvwxyzäöñüà"
private const val gsm7_extension: String = "^{}\\[~]|€"

private val gsm7_basic_set: Set<Char> = gsm7_basic.toSet()
private val gsm7_extension_set: Set<Char> = gsm7_extension.toSet()

const val gsm7_single_limit = 160
const val gsm7_multi_limit = 153
const val ucs2_single_limit = 70
const val ucs2_multi_limit = 67

fun is_gsm7(text: String): Boolean = text.all { it in gsm7_basic_set || it in gsm7_extension_set }

fun gsm7_units(text: String): Int = text.sumOf { c -> if (c in gsm7_extension_set) 2 else 1 as Int }

fun count_segments(text: String): SegmentInfo {
    if (text.isEmpty()) return SegmentInfo(1, gsm7_single_limit, SmsEncoding.gsm7, 0)
    return if (is_gsm7(text)) {
        val units = gsm7_units(text)
        segment_info(units, gsm7_single_limit, gsm7_multi_limit, SmsEncoding.gsm7)
    } else {
        val units = text.length
        segment_info(units, ucs2_single_limit, ucs2_multi_limit, SmsEncoding.ucs2)
    }
}

private fun segment_info(units: Int, single: Int, multi: Int, encoding: SmsEncoding): SegmentInfo {
    if (units <= single) return SegmentInfo(1, single - units, encoding, units)
    val segments = (units + multi - 1) / multi
    val remaining = segments * multi - units
    return SegmentInfo(segments, remaining, encoding, units)
}
