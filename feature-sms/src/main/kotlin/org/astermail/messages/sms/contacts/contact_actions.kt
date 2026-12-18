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

package org.astermail.messages.sms.contacts

import android.Manifest
import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.telecom.PhoneAccount
import android.telecom.TelecomManager
import android.telecom.VideoProfile
import android.telephony.PhoneNumberUtils
import android.telephony.TelephonyManager
import androidx.compose.runtime.Immutable
import androidx.core.content.ContextCompat
import org.astermail.messages.sms.util.SafeLog
import org.astermail.messages.sms.util.is_short_code
import org.astermail.messages.sms.util.normalize_address
import java.util.Locale

@Immutable
data class contact_details(
    val display_name: String,
    val lookup_key: String,
    val photo_uri: String?,
)

fun is_email_address(address: String): Boolean = address.contains('@')

fun has_contacts_permission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

fun device_country_iso(context: Context): String {
    val telephony = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
    val iso = telephony?.networkCountryIso?.takeIf { it.isNotBlank() }
        ?: telephony?.simCountryIso?.takeIf { it.isNotBlank() }
        ?: Locale.getDefault().country
    return iso.uppercase(Locale.ROOT)
}

fun format_address(context: Context, address: String): String {
    val trimmed = address.trim()
    if (trimmed.isEmpty() || is_email_address(trimmed) || trimmed.any { it.isLetter() }) return trimmed
    if (is_short_code(trimmed)) return trimmed
    return PhoneNumberUtils.formatNumber(trimmed, device_country_iso(context)) ?: trimmed
}

fun lookup_contact(context: Context, address: String): contact_details? {
    if (address.isBlank() || !has_contacts_permission(context)) return null
    val email = is_email_address(address)
    if (!email && !is_phone_lookup_candidate(address)) return null
    val uri = if (email) {
        Uri.withAppendedPath(ContactsContract.CommonDataKinds.Email.CONTENT_LOOKUP_URI, Uri.encode(address.trim()))
    } else {
        Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(address.trim()))
    }
    val projection = if (email) {
        arrayOf(
            ContactsContract.CommonDataKinds.Email.DISPLAY_NAME_PRIMARY,
            ContactsContract.CommonDataKinds.Email.LOOKUP_KEY,
            ContactsContract.CommonDataKinds.Email.PHOTO_URI,
            ContactsContract.CommonDataKinds.Email.PHOTO_THUMBNAIL_URI,
            ContactsContract.CommonDataKinds.Email.ADDRESS,
        )
    } else {
        arrayOf(
            ContactsContract.PhoneLookup.DISPLAY_NAME,
            ContactsContract.PhoneLookup.LOOKUP_KEY,
            ContactsContract.PhoneLookup.PHOTO_URI,
            ContactsContract.PhoneLookup.PHOTO_THUMBNAIL_URI,
            ContactsContract.PhoneLookup.NUMBER,
            ContactsContract.PhoneLookup.NORMALIZED_NUMBER,
        )
    }
    return try {
        context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
            while (cursor.moveToNext()) {
                val matches = if (email) {
                    email_lookup_row_matches(address, cursor.getString(4))
                } else {
                    phone_lookup_row_matches(address, cursor.getString(4), cursor.getString(5))
                }
                if (!matches) continue
                val name = cursor.getString(0)
                val key = cursor.getString(1)
                if (name.isNullOrBlank() || key.isNullOrBlank()) continue
                return contact_details(name, key, cursor.getString(2) ?: cursor.getString(3))
            }
            null
        }
    } catch (e: SecurityException) {
        SafeLog.w("contact lookup denied", e)
        null
    } catch (e: IllegalArgumentException) {
        SafeLog.w("contact lookup failed", e)
        null
    }
}

fun dial_intent(address: String): Intent =
    Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", normalize_address(address), null))

fun video_call_intent(address: String): Intent =
    dial_intent(address).putExtra(TelecomManager.EXTRA_START_CALL_WITH_VIDEO_STATE, VideoProfile.STATE_BIDIRECTIONAL)

fun open_contact_intent(details: contact_details): Intent =
    Intent(Intent.ACTION_VIEW, Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_LOOKUP_URI, details.lookup_key))

fun add_contact_intent(address: String): Intent =
    Intent(ContactsContract.Intents.Insert.ACTION).apply {
        type = ContactsContract.RawContacts.CONTENT_TYPE
        if (is_email_address(address)) {
            putExtra(ContactsContract.Intents.Insert.EMAIL, address.trim())
        } else {
            putExtra(ContactsContract.Intents.Insert.PHONE, address.trim())
        }
    }

fun share_contact_intent(details: contact_details): Intent =
    Intent(Intent.ACTION_SEND).apply {
        type = ContactsContract.Contacts.CONTENT_VCARD_TYPE
        putExtra(Intent.EXTRA_STREAM, Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_VCARD_URI, details.lookup_key))
        putExtra(Intent.EXTRA_SUBJECT, details.display_name)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

fun share_address_intent(name: String?, address: String): Intent =
    Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        val text = if (name.isNullOrBlank() || name == address) address else "$name\n$address"
        putExtra(Intent.EXTRA_TEXT, text)
    }

fun can_call(context: Context, address: String): Boolean {
    if (address.isBlank() || is_email_address(address) || address.any { it.isLetter() }) return false
    if (!context.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)) return false
    return resolves(context, dial_intent(address))
}

@SuppressLint("MissingPermission")
fun can_video_call(context: Context, address: String): Boolean {
    if (!can_call(context, address) || is_short_code(address)) return false
    val telecom = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager ?: return false
    val phone_state_granted = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED
    if (!phone_state_granted) return resolves(context, video_call_intent(address))
    return try {
        telecom.callCapablePhoneAccounts.any { handle ->
            telecom.getPhoneAccount(handle)?.hasCapabilities(PhoneAccount.CAPABILITY_VIDEO_CALLING) == true
        } && resolves(context, video_call_intent(address))
    } catch (e: SecurityException) {
        resolves(context, video_call_intent(address))
    }
}

fun resolves(context: Context, intent: Intent): Boolean =
    intent.resolveActivity(context.packageManager) != null

fun launch(context: Context, intent: Intent, chooser: Boolean = false): Boolean = try {
    context.startActivity(if (chooser) Intent.createChooser(intent, null) else intent)
    true
} catch (e: ActivityNotFoundException) {
    SafeLog.w("no activity for contact action", e)
    false
} catch (e: SecurityException) {
    SafeLog.w("contact action refused", e)
    false
}

fun copy_to_clipboard(context: Context, text: String): Boolean =
    org.astermail.messages.sms.util.sensitive_clipboard.copy(context, "", text)
