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

package org.astermail.messages.sms.ui.theme_store

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JsonDepthTest {
    @Test
    fun deeply_nested_manifests_are_refused_before_parsing() {
        assertFalse(json_depth_within("[".repeat(100_000)))
        assertFalse(json_depth_within("{\"items\":" + "[".repeat(40) + "]".repeat(40) + "}"))
    }

    @Test
    fun normal_manifests_pass() {
        assertTrue(json_depth_within("{\"items\":[{\"slug\":\"a\",\"credit\":\"x\"}]}"))
        assertTrue(json_depth_within("[{\"slug\":\"b\",\"source_page_url\":\"https://commons.wikimedia.org/\"}]"))
    }

    @Test
    fun brackets_inside_strings_do_not_count() {
        assertTrue(json_depth_within("[{\"credit\":\"" + "[".repeat(100) + "\\\"\"}]"))
    }
}
