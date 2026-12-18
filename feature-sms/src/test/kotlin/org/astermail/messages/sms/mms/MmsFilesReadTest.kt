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

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

class MmsFilesReadTest {
    private fun temp_file(size: Int): File {
        val file = File.createTempFile("mms_read", ".pdu")
        file.deleteOnExit()
        file.writeBytes(ByteArray(size) { (it % 251).toByte() })
        return file
    }

    @Test
    fun file_over_limit_is_refused() {
        val file = temp_file(MmsFiles.max_pdu_bytes + 1)
        try {
            assertNull(MmsFiles.read(file))
        } finally {
            file.delete()
        }
    }

    @Test
    fun small_limit_refuses_larger_file() {
        val file = temp_file(4096)
        try {
            assertNull(MmsFiles.read(file, limit = 4095))
        } finally {
            file.delete()
        }
    }

    @Test
    fun file_within_limit_is_read_whole() {
        val file = temp_file(70_000)
        try {
            assertArrayEquals(file.readBytes(), MmsFiles.read(file, limit = 70_000))
        } finally {
            file.delete()
        }
    }

    @Test
    fun missing_file_is_null() {
        assertNull(MmsFiles.read(File("does_not_exist_${System.nanoTime()}.pdu")))
    }
}
