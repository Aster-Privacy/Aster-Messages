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

package org.astermail.messages.account.sync

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import org.astermail.messages.account.api.EncryptedPreferencesPayload
import org.json.JSONException
import org.json.JSONObject
import java.security.GeneralSecurityException
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

const val preferences_key_suffix = "astermail-preferences-v1"
const val vault_salt_bytes = 16
private const val gcm_nonce_bytes = 12
private const val gcm_tag_bits = 128

const val pref_theme = "theme"
const val pref_color_theme = "color_theme"
const val pref_theme_android = "theme_android"
const val pref_color_theme_android = "color_theme_android"
const val pref_theme_sync_enabled_android = "theme_sync_enabled_android"
const val pref_high_contrast = "high_contrast"

data class SyncedAppearance(
    val theme_mode: String,
    val color_theme: String,
    val high_contrast: Boolean,
)

fun decode_base64(value: String): ByteArray =
    Base64.getDecoder().decode(value.filterNot { it.isWhitespace() })

fun encode_base64(value: ByteArray): String = Base64.getEncoder().encodeToString(value)

fun preferences_key_for_identity(identity_key: String): ByteArray =
    MessageDigest.getInstance("SHA-256").digest((identity_key + preferences_key_suffix).toByteArray(Charsets.UTF_8))

fun aes_gcm_open(key: ByteArray, nonce: ByteArray, ciphertext: ByteArray): ByteArray {
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(gcm_tag_bits, nonce))
    return cipher.doFinal(ciphertext)
}

fun aes_gcm_seal(key: ByteArray, nonce: ByteArray, plaintext: ByteArray): ByteArray {
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(gcm_tag_bits, nonce))
    return cipher.doFinal(plaintext)
}

fun preferences_key_from_vault(
    encrypted_vault: String,
    vault_nonce: String,
    password: ByteArray,
    derive_vault_key: (password: ByteArray, salt: ByteArray) -> ByteArray,
): ByteArray? {
    val vault = try {
        decode_base64(encrypted_vault)
    } catch (e: IllegalArgumentException) {
        return null
    }
    val nonce = try {
        decode_base64(vault_nonce)
    } catch (e: IllegalArgumentException) {
        return null
    }
    if (vault.size <= vault_salt_bytes || nonce.size != gcm_nonce_bytes) return null
    val salt = vault.copyOfRange(0, vault_salt_bytes)
    val ciphertext = vault.copyOfRange(vault_salt_bytes, vault.size)
    val vault_key = derive_vault_key(password, salt)
    val plaintext = try {
        aes_gcm_open(vault_key, nonce, ciphertext)
    } catch (e: GeneralSecurityException) {
        return null
    } finally {
        vault_key.fill(0)
    }
    return try {
        val parsed = JSONObject(String(plaintext, Charsets.UTF_8))
        val identity_key = parsed.optString("identity_key").ifBlank { parsed.optString("identity_private_key") }
        if (identity_key.isBlank()) null else preferences_key_for_identity(identity_key)
    } catch (e: JSONException) {
        null
    } finally {
        plaintext.fill(0)
    }
}

fun open_preferences(payload: EncryptedPreferencesPayload, key: ByteArray): String? {
    val encrypted = payload.encrypted_preferences?.takeIf { it.isNotBlank() } ?: return null
    val nonce_b64 = payload.preferences_nonce?.takeIf { it.isNotBlank() } ?: return null
    return try {
        val plaintext = aes_gcm_open(key, decode_base64(nonce_b64), decode_base64(encrypted))
        try {
            String(plaintext, Charsets.UTF_8)
        } finally {
            plaintext.fill(0)
        }
    } catch (e: GeneralSecurityException) {
        null
    } catch (e: IllegalArgumentException) {
        null
    }
}

fun seal_preferences(json: String, key: ByteArray, random: SecureRandom = SecureRandom()): EncryptedPreferencesPayload {
    val nonce = ByteArray(gcm_nonce_bytes).also { random.nextBytes(it) }
    val plaintext = json.toByteArray(Charsets.UTF_8)
    try {
        val ciphertext = aes_gcm_seal(key, nonce, plaintext)
        return EncryptedPreferencesPayload(
            encrypted_preferences = encode_base64(ciphertext),
            preferences_nonce = encode_base64(nonce),
        )
    } finally {
        plaintext.fill(0)
    }
}

private fun JsonObject.string_at(name: String): String? =
    (this[name] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull

private fun JsonObject.boolean_at(name: String): Boolean? =
    (this[name] as? JsonPrimitive)?.booleanOrNull

fun theme_sync_flag(preferences: JsonObject): Boolean =
    preferences.boolean_at(pref_theme_sync_enabled_android) ?: true

fun with_appearance_changes(
    preferences: JsonObject,
    previous: SyncedAppearance,
    current: SyncedAppearance,
): JsonObject {
    val sync = theme_sync_flag(preferences)
    val patched = LinkedHashMap<String, JsonElement>(preferences)
    if (current.theme_mode != previous.theme_mode) {
        patched[if (sync) pref_theme else pref_theme_android] = JsonPrimitive(current.theme_mode)
    }
    if (current.color_theme != previous.color_theme) {
        patched[if (sync) pref_color_theme else pref_color_theme_android] = JsonPrimitive(current.color_theme)
    }
    if (current.high_contrast != previous.high_contrast) {
        patched[pref_high_contrast] = JsonPrimitive(current.high_contrast)
    }
    return JsonObject(patched)
}

fun with_theme_sync_choice(preferences: JsonObject, enabled: Boolean): JsonObject {
    val patched = LinkedHashMap<String, JsonElement>(preferences)
    patched[pref_theme_sync_enabled_android] = JsonPrimitive(enabled)
    if (!enabled) {
        val shared_mode = preferences.string_at(pref_theme)?.takeIf { it in setOf("light", "dark", "system") } ?: "system"
        val shared_color = preferences.string_at(pref_color_theme)?.ifBlank { null } ?: "default"
        if (theme_sync_flag(preferences)) {
            patched[pref_theme_android] = JsonPrimitive(shared_mode)
            patched[pref_color_theme_android] = JsonPrimitive(shared_color)
        } else {
            val mode = preferences.string_at(pref_theme_android)?.takeIf { it in setOf("light", "dark", "system") } ?: shared_mode
            val color = preferences.string_at(pref_color_theme_android)?.ifBlank { null } ?: shared_color
            patched[pref_theme_android] = JsonPrimitive(mode)
            patched[pref_color_theme_android] = JsonPrimitive(color)
        }
    }
    return JsonObject(patched)
}
