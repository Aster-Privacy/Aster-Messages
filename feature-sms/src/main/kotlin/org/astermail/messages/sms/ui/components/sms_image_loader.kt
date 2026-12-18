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


package org.astermail.messages.sms.ui.components

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import coil.ImageLoader
import coil.decode.BitmapFactoryDecoder
import coil.decode.DecodeResult
import coil.decode.Decoder
import coil.decode.ImageDecoderDecoder
import coil.decode.VideoFrameDecoder
import coil.fetch.SourceResult
import coil.imageLoader
import coil.request.Options
import okio.BufferedSource
import org.astermail.messages.sms.ui.media.is_decode_allowed
import org.astermail.messages.sms.ui.media.sniff_header_bytes
import org.astermail.messages.sms.ui.media.sniff_media
import java.io.IOException

private val image_size_gate = object : Decoder.Factory {
    override fun create(result: SourceResult, options: Options, imageLoader: ImageLoader): Decoder? =
        if (fits_decoder(result.source.source())) null else refused_decoder
}

private val refused_decoder = object : Decoder {
    override suspend fun decode(): DecodeResult? = throw IOException("image too large to decode")
}

internal val still_decoder_factory: Decoder.Factory = object : Decoder.Factory {
    private val still = BitmapFactoryDecoder.Factory()

    override fun create(result: SourceResult, options: Options, imageLoader: ImageLoader): Decoder? =
        image_size_gate.create(result, options, imageLoader) ?: still.create(result, options, imageLoader)
}

internal fun fits_decoder(source: BufferedSource): Boolean {
    val peek = source.peek()
    val header = if (peek.request(sniff_header_bytes.toLong())) peek.readByteArray(sniff_header_bytes.toLong()) else peek.readByteArray()
    val type = sniff_media(header)
    if (!type.is_image) return true
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeStream(source.peek().inputStream(), null, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return true
    return is_decode_allowed(type, header, bounds.outWidth, bounds.outHeight)
}

fun build_sms_image_loader(context: Context): ImageLoader = ImageLoader.Builder(context)
    .components {
        add(image_size_gate)
        add(ImageDecoderDecoder.Factory())
        add(VideoFrameDecoder.Factory())
    }
    .crossfade(false)
    .build()

@Composable
fun remember_sms_image_loader(): ImageLoader {
    val context = LocalContext.current
    return remember(context) { context.imageLoader }
}
