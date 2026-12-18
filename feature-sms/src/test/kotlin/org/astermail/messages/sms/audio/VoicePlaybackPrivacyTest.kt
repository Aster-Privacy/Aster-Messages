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

package org.astermail.messages.sms.audio

import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VoicePlaybackPrivacyTest {
    @Test
    fun tags_inside_the_audio_file_are_not_shown() {
        val ours = MediaMetadata.Builder().setTitle("Voice message").build()
        val from_file = MediaMetadata.Builder()
            .setTitle("Voice message")
            .setArtist("Your Bank")
            .setAlbumTitle("Security team")
            .setArtworkData(byteArrayOf(1, 2, 3), MediaMetadata.PICTURE_TYPE_FRONT_COVER)
            .build()
        val item = MediaItem.Builder().setMediaId("content://mms/part/7").setMediaMetadata(ours).build()
        val player = mockk<Player>(relaxed = true)
        every { player.currentMediaItem } returns item
        every { player.mediaMetadata } returns from_file
        val shown = item_metadata_player(player).mediaMetadata
        assertEquals("Voice message", shown.title.toString())
        assertNull(shown.artist)
        assertNull(shown.albumTitle)
        assertNull(shown.artworkData)
    }

    @Test
    fun nothing_is_shown_without_a_current_item() {
        val player = mockk<Player>(relaxed = true)
        every { player.currentMediaItem } returns null
        every { player.mediaMetadata } returns MediaMetadata.Builder().setArtist("Your Bank").build()
        assertEquals(MediaMetadata.EMPTY, item_metadata_player(player).mediaMetadata)
    }

    @Test
    fun paused_playback_ends_quickly_when_the_app_is_locked() {
        assertTrue(VoicePlaybackService.paused_hold_ms(true) <= 5_000L)
        assertTrue(VoicePlaybackService.paused_hold_ms(false) > VoicePlaybackService.paused_hold_ms(true))
    }
}
