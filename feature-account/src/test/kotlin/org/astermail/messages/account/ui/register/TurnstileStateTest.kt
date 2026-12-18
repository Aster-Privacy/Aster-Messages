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

package org.astermail.messages.account.ui.register

import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView
import io.mockk.mockk
import io.mockk.verify
import org.junit.Test

class TurnstileStateTest {
    @Test
    fun closing_the_check_clears_its_storage_and_cookies() {
        val web_view = mockk<WebView>(relaxed = true)
        val storage = mockk<WebStorage>(relaxed = true)
        val cookies = mockk<CookieManager>(relaxed = true)

        forget_turnstile_state(web_view, storage, cookies)

        verify { web_view.clearCache(true) }
        verify { storage.deleteAllData() }
        verify { cookies.removeAllCookies(null) }
        verify { cookies.flush() }
    }
}
