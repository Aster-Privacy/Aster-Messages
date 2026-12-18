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

package org.astermail.messages.sms.backup

import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream

class BackupDeclarationRejected : IOException("backup xml declares a document type")

class DeclarationRejectingStream(input: InputStream) : FilterInputStream(input) {
    private var state = 0

    override fun read(): Int {
        val b = super.read()
        if (b >= 0) inspect(b)
        return b
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        val n = super.read(buffer, offset, length)
        for (i in offset until offset + n) inspect(buffer[i].toInt() and 0xff)
        return n
    }

    private fun inspect(b: Int) {
        if (b == 0) return
        state = when {
            state == 2 && (b == 'D'.code || b == 'd'.code || b == 'E'.code || b == 'e'.code) -> throw BackupDeclarationRejected()
            b == '<'.code -> 1
            state == 1 && b == '!'.code -> 2
            else -> 0
        }
    }
}
