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

class ReadmeNetworkTest {
    private val root = File("..").canonicalFile

    @Test
    fun readme_says_signing_in_can_load_turnstile() {
        val screen = root.resolve("feature-account/src/main/kotlin/org/astermail/messages/account/ui/SignInScreen.kt").readText()
        assertTrue(screen.contains("TurnstileWidget("))
        val sentence = root.resolve("README.md").readLines().single { it.contains("Turnstile") }.substringAfter("creating one.")
        assertTrue(sentence.contains("signing in"))
    }

    @Test
    fun readme_names_wallpaper_thumbnails() {
        val line = root.resolve("README.md").readLines().single { it.contains("aster-wallpapers.pages.dev") }
        assertTrue(line.contains("thumbnails"))
    }
}
