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

package org.astermail.messages.sms.schedule

import android.net.Uri
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import java.io.File
import java.net.URI
import kotlin.random.Random
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test

class ScheduledAttachmentsSecurityTest {
    private val dir = "/data/user/0/org.astermail.messages/files/scheduled/7"

    private fun assume_unix_separator() {
        assumeTrue(File.separatorChar == '/')
    }

    @Before
    fun set_up() {
        mockkStatic(Uri::class)
        every { Uri.parse(any()) } answers {
            val raw = firstArg<String>()
            mockk<Uri> { every { path } returns runCatching { URI(raw).path }.getOrNull() }
        }
    }

    @After
    fun tear_down() {
        unmockkAll()
    }

    @Test
    fun file_name_strips_directories_and_separators() {
        assertEquals("0_passwd", ScheduledAttachments.file_name(0, "../../../etc/passwd"))
        assertEquals("1_evil.sh", ScheduledAttachments.file_name(1, "..\\..\\evil.sh"))
        assertEquals("2_x", ScheduledAttachments.file_name(2, "/abs/path/x"))
        assertEquals("3_attachment", ScheduledAttachments.file_name(3, "dir/"))
    }

    @Test
    fun file_name_never_produces_hidden_or_relative_names() {
        listOf("..", ".", "...", ".hidden", "..env", "./.", "").forEachIndexed { index, segment ->
            val name = ScheduledAttachments.file_name(index, segment)
            val suffix = name.substringAfter('_')
            assertFalse(segment, suffix.startsWith("."))
            assertTrue(segment, name.startsWith("${index}_"))
        }
        assertEquals("0_hidden", ScheduledAttachments.file_name(0, ".hidden"))
    }

    @Test
    fun file_name_drops_control_bidi_and_null_characters() {
        assertEquals("0_photogpj.exe", ScheduledAttachments.file_name(0, "photo‮gpj.exe"))
        assertEquals("1_ab.jpg", ScheduledAttachments.file_name(1, "a\u0000b.jpg"))
        assertEquals("2_ab.jpg", ScheduledAttachments.file_name(2, "a\r\n\tb.jpg"))
        assertEquals("3_ab.jpg", ScheduledAttachments.file_name(3, "a​b﻿.jpg"))
    }

    @Test
    fun file_name_keeps_unicode_letters() {
        assertEquals("0_фото.jpg", ScheduledAttachments.file_name(0, "фото.jpg"))
        assertEquals("1_写真.png", ScheduledAttachments.file_name(1, "写真.png"))
    }

    @Test
    fun file_name_caps_length_and_keeps_the_extension() {
        val name = ScheduledAttachments.file_name(9, "a".repeat(5_000) + ".jpeg")
        assertEquals("9_", name.take(2))
        assertEquals(64, name.length - 2)
        assertTrue(name.endsWith(".jpeg"))
    }

    @Test
    fun file_name_is_safe_for_seeded_random_segments() {
        val random = Random(20261003)
        val pieces = listOf("/", "\\", ".", "..", "a", "Z", "9", "_", "-", " ", ":", "*", "?", "\"", "<", ">", "|", "\u0000", "‮", "ф", "%2F", "😀")
        repeat(5_000) {
            val segment = buildString { repeat(random.nextInt(0, 40)) { append(pieces[random.nextInt(pieces.size)]) } }
            val index = random.nextInt(0, 100)
            val name = ScheduledAttachments.file_name(index, segment)
            val suffix = name.removePrefix("${index}_")
            assertTrue(name.startsWith("${index}_"))
            assertTrue(suffix.length in 1..64)
            assertFalse(segment, name.startsWith("."))
            assertTrue(segment, suffix.all { it.isLetterOrDigit() || it == '.' || it == '_' || it == '-' })
            assertFalse(suffix == "." || suffix == "..")
        }
    }

    @Test
    fun is_owned_accepts_files_inside_the_directory() {
        assume_unix_separator()
        assertTrue(ScheduledAttachments.is_owned(dir, "file://$dir/0_photo.jpg"))
        assertTrue(ScheduledAttachments.is_owned(dir, "file://$dir/sub/1_clip.mp4"))
    }

    @Test
    fun is_owned_rejects_other_schemes_and_locations() {
        listOf(
            "content://media/external/images/1",
            "content://org.astermail.messages.mms$dir/0_photo.jpg",
            "https://example.com$dir/0_photo.jpg",
            "$dir/0_photo.jpg",
            "FILE://$dir/0_photo.jpg",
            "file://$dir",
            "file://$dir-other/0_photo.jpg",
            "file://${dir}0_photo.jpg",
            "file:///data/user/0/org.astermail.messages/databases/messages.db",
            "",
        ).forEach { assertFalse(it, ScheduledAttachments.is_owned(dir, it)) }
    }

    @Test
    fun is_owned_rejects_values_without_a_path() {
        every { Uri.parse(any()) } returns mockk { every { path } returns null }
        assertFalse(ScheduledAttachments.is_owned(dir, "file:"))
    }

    @Test
    fun is_owned_rejects_dot_segment_escapes() {
        assume_unix_separator()
        assertFalse(ScheduledAttachments.is_owned(dir, "file://$dir/../../databases/messages.db"))
        assertFalse(ScheduledAttachments.is_owned(dir, "file://$dir/./../8/0_photo.jpg"))
    }
}
