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

package org.astermail.messages.account.ui

import android.util.Base64
import android.util.LruCache
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.compose.AsyncImagePainter
import coil.request.ImageRequest
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.astermail.android.design.AsterMaterial
import org.astermail.messages.account.AccountProfile
import org.astermail.messages.account.account_picture_max_chars
import org.astermail.messages.account.api.AsterHttp
import org.astermail.messages.account.fetch_account_picture
import org.astermail.messages.account.is_aster_picture_url
import org.astermail.messages.sms.ui.components.ContactAvatar

fun account_display_name(profile: AccountProfile?, email: String): String =
    profile?.display_name?.trim()?.takeIf { it.isNotEmpty() } ?: email

fun parse_account_profile_color(hex: String?): Color? {
    val raw = hex?.trim()?.removePrefix("#") ?: return null
    val full = when (raw.length) {
        3 -> raw.map { "$it$it" }.joinToString("")
        6 -> raw
        8 -> raw.substring(0, 6)
        else -> return null
    }
    if (full.any { it !in '0'..'9' && it !in 'a'..'f' && it !in 'A'..'F' }) return null
    return Color(0xFF000000L or full.toLong(16))
}

fun decode_account_picture_model(picture: String): Any? {
    if (picture.length > account_picture_max_chars) return null
    if (picture.startsWith("https://")) return picture.takeIf { is_aster_picture_url(it) }
    if (!picture.startsWith("data:")) return null
    val comma = picture.indexOf(',')
    if (comma < 0) return null
    val meta = picture.substring(5, comma)
    if (!meta.contains("base64", ignoreCase = true)) return null
    val cleaned = picture.substring(comma + 1).filterNot { it.isWhitespace() }
    if (cleaned.isEmpty()) return null
    val bytes = runCatching { Base64.decode(cleaned, Base64.DEFAULT) }.getOrNull()
        ?: runCatching { Base64.decode(cleaned, Base64.URL_SAFE) }.getOrNull()
    return bytes?.takeIf { it.isNotEmpty() }
}

private fun account_picture_cache_key(picture: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(picture.toByteArray(Charsets.UTF_8))
    return "account_pp_" + digest.joinToString("") { "%02x".format(it) }
}

private const val account_picture_cache_bytes = 8 * 1024 * 1024

private val account_picture_models = object : LruCache<String, Any>(account_picture_cache_bytes) {
    override fun sizeOf(key: String, value: Any): Int = when (value) {
        is ByteArray -> value.size
        is String -> value.length * 2
        else -> 1
    }
}

private val account_pictures_shown = LruCache<String, Boolean>(16)

private val account_picture_http by lazy { AsterHttp.build_client() }

@Composable
fun AccountProfileAvatar(
    profile: AccountProfile?,
    email: String,
    size: Dp,
    modifier: Modifier = Modifier,
    loading: Boolean = false,
) {
    val context = LocalContext.current
    val colors = AsterMaterial.colors
    val name = account_display_name(profile, email)
    val picture = profile?.profile_picture?.trim()?.takeIf { it.isNotEmpty() }
    val cache_key = remember(picture) { picture?.takeIf { it.length <= account_picture_max_chars }?.let { account_picture_cache_key(it) } }
    var decode_failed by remember(cache_key) { mutableStateOf(false) }
    var model by remember(cache_key) { mutableStateOf(cache_key?.let { account_picture_models.get(it) }) }
    LaunchedEffect(cache_key) {
        if (model != null || picture == null || cache_key == null) return@LaunchedEffect
        val decoded = when (val parsed = withContext(Dispatchers.Default) { decode_account_picture_model(picture) }) {
            is String -> withContext(Dispatchers.IO) { fetch_account_picture(account_picture_http, parsed) }
            else -> parsed
        }
        if (decoded == null) {
            decode_failed = true
        } else {
            account_picture_models.put(cache_key, decoded)
            model = decoded
        }
    }
    val profile_color = remember(profile?.profile_color) { parse_account_profile_color(profile?.profile_color) }
    var loaded by remember(cache_key) {
        mutableStateOf(cache_key != null && account_pictures_shown.get(cache_key) == true)
    }
    var load_failed by remember(cache_key) { mutableStateOf(false) }
    LaunchedEffect(cache_key, loaded) {
        if (cache_key != null && loaded) account_pictures_shown.put(cache_key, true)
    }
    val picture_pending = picture != null && cache_key != null && !decode_failed && !load_failed
    val show_placeholder = loading || (picture_pending && !loaded)

    Box(
        modifier = modifier.size(size).clip(CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (show_placeholder) {
            Box(modifier = Modifier.size(size).background(colors.bg_selected, CircleShape))
        } else if (!loaded) {
            if (profile_color != null) {
                Box(
                    modifier = Modifier.size(size).background(profile_color, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?",
                        color = if (profile_color.luminance() > 0.5f) Color.Black else Color.White,
                        fontSize = (size.value * 0.4f).sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            } else {
                ContactAvatar(
                    title = name,
                    key = email,
                    size = size,
                    initial_weight = FontWeight.SemiBold,
                )
            }
        }
        val current_model = model
        if (!loading && picture_pending && cache_key != null && current_model != null) {
            val request = remember(cache_key, current_model, context) {
                ImageRequest.Builder(context)
                    .data(current_model)
                    .memoryCacheKey(cache_key)
                    .diskCacheKey(cache_key)
                    .crossfade(false)
                    .build()
            }
            AsyncImage(
                model = request,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                onState = { state ->
                    when (state) {
                        is AsyncImagePainter.State.Success -> loaded = true
                        is AsyncImagePainter.State.Error -> load_failed = true
                        else -> Unit
                    }
                },
                modifier = Modifier.size(size).clip(CircleShape),
            )
        }
    }
}
