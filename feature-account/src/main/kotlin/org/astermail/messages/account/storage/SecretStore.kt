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

package org.astermail.messages.account.storage

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import org.astermail.messages.sms.util.SafeLog
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.ProviderException
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class SecretStoreUnavailable(cause: Throwable) : IllegalStateException("secret store unavailable", cause)

private const val namespace_separator = "/"

internal fun namespaces_in(names: Collection<String>): List<String> =
    names.filter { it.contains(namespace_separator) }.map { it.substringBefore(namespace_separator) }.distinct().sorted()

class SecretStore(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(prefs_name, Context.MODE_PRIVATE)

    private val lock = Any()

    fun get(name: String): String? = read(name, strict = false)

    fun require(name: String): String? = read(name, strict = true)

    private fun read(name: String, strict: Boolean): String? = synchronized(lock) {
        val stored = prefs.getString(name, null) ?: return null
        try {
            unwrap(name, stored)
        } catch (e: GeneralSecurityException) {
            SafeLog.w("secret store entry unreadable, dropping it: ${e.javaClass.simpleName}")
            prefs.edit().remove(name).apply()
            null
        } catch (e: ProviderException) {
            SafeLog.w("secret store keystore failed: ${e.javaClass.simpleName}")
            if (strict) throw SecretStoreUnavailable(e)
            null
        } catch (e: IllegalArgumentException) {
            SafeLog.w("secret store entry malformed, dropping it")
            prefs.edit().remove(name).apply()
            null
        }
    }

    fun put(name: String, value: String?): Unit = synchronized(lock) {
        if (value == null) {
            prefs.edit().remove(name).apply()
            return
        }
        val wrapped = try {
            wrap(name, value)
        } catch (e: GeneralSecurityException) {
            throw SecretStoreUnavailable(e)
        } catch (e: ProviderException) {
            throw SecretStoreUnavailable(e)
        }
        prefs.edit().putString(name, wrapped).apply()
    }

    fun clear() = synchronized(lock) {
        prefs.edit().clear().apply()
    }

    fun remove(names: Collection<String>, namespace: String? = null) = synchronized(lock) {
        val editor = prefs.edit()
        names.forEach { editor.remove(scoped(namespace, it)) }
        editor.commit()
    }

    fun get_scoped(namespace: String, name: String): String? = get(scoped(namespace, name))

    fun namespaces(): List<String> = synchronized(lock) { namespaces_in(prefs.all.keys) }

    fun move(names: Collection<String>, from: String?, into: String?): Boolean = synchronized(lock) {
        if (from == into) return true
        val editor = prefs.edit()
        try {
            names.forEach { name ->
                val source = scoped(from, name)
                val target = scoped(into, name)
                val stored = prefs.getString(source, null)
                val value = stored?.let { unwrap(source, it) }
                if (value == null) editor.remove(target) else editor.putString(target, wrap(target, value))
                editor.remove(source)
            }
        } catch (e: GeneralSecurityException) {
            throw SecretStoreUnavailable(e)
        } catch (e: ProviderException) {
            throw SecretStoreUnavailable(e)
        } catch (e: IllegalArgumentException) {
            throw SecretStoreUnavailable(e)
        }
        editor.commit()
    }

    private fun scoped(namespace: String?, name: String): String =
        if (namespace == null) name else "$namespace$namespace_separator$name"

    private fun wrap(name: String, value: String): String {
        val cipher = Cipher.getInstance(transformation)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        cipher.updateAAD(name.toByteArray(Charsets.UTF_8))
        val plaintext = value.toByteArray(Charsets.UTF_8)
        val ciphertext = cipher.doFinal(plaintext)
        plaintext.fill(0)
        val iv = cipher.iv
        val packed = ByteArray(1 + iv.size + ciphertext.size)
        packed[0] = iv.size.toByte()
        iv.copyInto(packed, 1)
        ciphertext.copyInto(packed, 1 + iv.size)
        return Base64.getEncoder().encodeToString(packed)
    }

    private fun unwrap(name: String, stored: String): String {
        val packed = Base64.getDecoder().decode(stored)
        require(packed.size > 1) { "secret payload too short" }
        val iv_len = packed[0].toInt()
        require(iv_len in 12..16 && packed.size > 1 + iv_len) { "secret payload malformed" }
        val iv = packed.copyOfRange(1, 1 + iv_len)
        val ciphertext = packed.copyOfRange(1 + iv_len, packed.size)
        val cipher = Cipher.getInstance(transformation)
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(tag_bits, iv))
        cipher.updateAAD(name.toByteArray(Charsets.UTF_8))
        val plaintext = cipher.doFinal(ciphertext)
        val value = String(plaintext, Charsets.UTF_8)
        plaintext.fill(0)
        return value
    }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance(android_key_store).apply { load(null) }
        val existing = store.getKey(key_alias, null) as? SecretKey
        if (existing != null) return existing
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, android_key_store)
        val spec = KeyGenParameterSpec.Builder(
            key_alias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private companion object {
        const val prefs_name = "aster_account_secrets"
        const val android_key_store = "AndroidKeyStore"
        const val key_alias = "aster_messages_account_v1"
        const val transformation = "AES/GCM/NoPadding"
        const val tag_bits = 128
    }
}
