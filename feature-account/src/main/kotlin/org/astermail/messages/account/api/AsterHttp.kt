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

package org.astermail.messages.account.api

import android.os.Build
import kotlinx.serialization.json.Json
import okhttp3.ConnectionSpec
import okhttp3.OkHttpClient
import java.time.Duration

object AsterHttp {
    const val base_url = "https://app.astermail.org"

    @Volatile
    var app_version: String = "0"

    val json: Json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        isLenient = true
        encodeDefaults = true
        coerceInputValues = true
    }

    fun user_agent(): String {
        val manufacturer = (Build.MANUFACTURER ?: "unknown").replaceFirstChar { it.uppercase() }
        val model = Build.MODEL ?: "device"
        val device_name = if (model.startsWith(manufacturer, ignoreCase = true)) model else "$manufacturer $model"
        val android_version = Build.VERSION.RELEASE ?: "0"
        return header_safe("AsterMail-Messages-Android/$app_version (Android $android_version; SDK ${Build.VERSION.SDK_INT}; $device_name)")
    }

    fun header_safe(value: String): String = buildString(value.length) {
        for (c in value) append(if (c.code in 0x20..0x7e) c else '?')
    }

    fun device_label(): String {
        val manufacturer = (Build.MANUFACTURER ?: "").trim()
        val model = (Build.MODEL ?: "").trim()
        val label = if (model.startsWith(manufacturer, ignoreCase = true)) model else "$manufacturer $model".trim()
        return label.ifEmpty { "Android" }.take(64)
    }

    fun build_client(): OkHttpClient = OkHttpClient.Builder()
        .connectionSpecs(listOf(ConnectionSpec.MODERN_TLS))
        .retryOnConnectionFailure(false)
        .followRedirects(false)
        .followSslRedirects(false)
        .connectTimeout(Duration.ofMillis(4_000))
        .readTimeout(Duration.ofMillis(15_000))
        .writeTimeout(Duration.ofMillis(15_000))
        .callTimeout(Duration.ofMillis(18_000))
        .build()
}
