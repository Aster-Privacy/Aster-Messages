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

package org.astermail.messages.account

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class BuildToolPinTest {
    private val repo_root = File("..").canonicalFile
    private val install_line = Regex("cargo install cargo-ndk\\b[^\\n]*")

    @Test
    fun workflows_install_a_pinned_cargo_ndk() {
        listOf(".github/workflows/build.yml", ".github/workflows/codeql.yml").forEach { path ->
            val installs = install_line.findAll(File(repo_root, path).readText()).map { it.value }.toList()
            assertTrue(path, installs.isNotEmpty())
            installs.forEach { line ->
                assertTrue(line, Regex("--version \\d+\\.\\d+\\.\\d+\\b").containsMatchIn(line))
                assertTrue(line, line.contains("--locked"))
            }
        }
    }

    @Test
    fun native_build_script_refuses_an_unpinned_cargo_ndk() {
        val script = File(repo_root, "rust/aster-crypto-ffi/scripts/build_android.sh").readText()
        assertTrue(Regex("required_cargo_ndk=\"\\d+\\.\\d+\\.\\d+\"").containsMatchIn(script))
        assertTrue(script.contains("\"\$installed_cargo_ndk\" != \"\$required_cargo_ndk\""))
    }
}
