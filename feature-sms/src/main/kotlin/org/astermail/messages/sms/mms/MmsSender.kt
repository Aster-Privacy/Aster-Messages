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

package org.astermail.messages.sms.mms

import android.content.Context
import android.net.Uri
import android.provider.Telephony
import android.telephony.SmsManager
import androidx.work.BackoffPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.astermail.messages.sms.data.SmsRepository
import org.astermail.messages.sms.send.SendResult
import org.astermail.messages.sms.send.MmsImageCompressor
import org.astermail.messages.sms.send.MmsVideoCompressor
import org.astermail.messages.sms.settings.LocalPrefs
import org.astermail.messages.sms.send.SmsSender
import org.astermail.messages.sms.send.strip_mp4_metadata
import org.astermail.messages.sms.ui.media.sniff_header_bytes
import org.astermail.messages.sms.ui.media.sniff_media
import org.astermail.messages.sms.util.SafeLog
import org.astermail.messages.sms.util.normalize_address
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit

class MmsSender(
    private val context: Context,
    private val repository: SmsRepository,
    private val store: MmsStore,
    private val sms_sender: SmsSender,
) {
    suspend fun send(
        recipients: List<String>,
        text: String?,
        attachments: List<Uri>,
        sub_id: Int,
        thread_id: Long?,
        subject: String? = null,
        delivery_report: Boolean = false,
    ): SendResult = withContext(Dispatchers.IO) {
        val targets = recipients.map { normalize_address(it) }.filter { it.isNotEmpty() }.distinct()
        if (targets.isEmpty()) return@withContext SendResult.Failed(reason_empty)
        val body = text?.trim().orEmpty()
        if (body.isEmpty() && attachments.isEmpty()) return@withContext SendResult.Failed(reason_empty)
        val limit = carrier_max_bytes(sub_id)
        val media = ArrayList<OutgoingPart>()
        val text_bytes = body.toByteArray(Charsets.UTF_8).size
        var used_bytes = 0
        attachments.forEachIndexed { index, uri ->
            if (!is_readable(uri)) return@withContext SendResult.Failed(reason_attachment_missing)
            val remaining = limit - header_overhead - text_bytes - used_bytes
            val part = build_media_part(uri, index, remaining, remaining / (attachments.size - index))
                ?: return@withContext SendResult.Failed(reason_too_large)
            used_bytes += part.data?.size ?: 0
            media.add(part)
        }
        val parts = ArrayList<OutgoingPart>()
        parts.add(OutgoingPart(MmsPduConstants.mime_smil, smil_content_id, "smil.xml", build_smil(body.isNotEmpty(), media), null))
        if (body.isNotEmpty()) parts.add(OutgoingPart(MmsPduConstants.mime_text_plain, text_content_id, "text_0.txt", body, null))
        parts.addAll(media)
        val total = parts.sumOf { it.data?.size ?: it.text?.toByteArray(Charsets.UTF_8)?.size ?: 0 }
        if (total > limit) return@withContext SendResult.Failed(reason_too_large)
        val resolved_thread = thread_id?.takeIf { repository.thread_exists(it) } ?: repository.get_or_create_thread_id(targets)
        val message_id = store.insert_outgoing(targets, subject, parts, resolved_thread, sub_id, related = true, delivery_report = delivery_report)
            ?: return@withContext SendResult.Failed(reason_provider)
        val stored_thread = resolved_thread ?: store.row(message_id)?.thread_id ?: 0L
        repository.note_reply(stored_thread)
        enqueue(message_id)
        SendResult.Queued(message_id, stored_thread)
    }

    suspend fun retry(message_id: Long): Boolean = withContext(Dispatchers.IO) {
        val row = store.row(message_id) ?: return@withContext false
        if (row.message_type != MmsPduConstants.message_type_send_req) return@withContext false
        if (row.box != MmsStore.box_failed) return@withContext false
        if (MmsFiles.send_in_flight(context, message_id) == MmsFiles.send_state.waiting) return@withContext false
        MmsFiles.clear_send_files(context, message_id)
        store.update_box(message_id, Telephony.Mms.MESSAGE_BOX_OUTBOX, refresh_date = true)
        enqueue(message_id)
        true
    }

    fun sweep_stuck_mms_outbox(older_than_ms: Long = 300_000L): Int {
        if (!sms_sender.is_default_sms_app()) return 0
        val ids = store.stuck_outbox_ids(older_than_ms).filter { MmsFiles.send_in_flight(context, it) != MmsFiles.send_state.waiting }
        ids.forEach { store.update_box(it, MmsStore.box_failed, SmsSender.error_code_timeout, only_if_box = Telephony.Mms.MESSAGE_BOX_OUTBOX) }
        return ids.size
    }

    fun carrier_max_bytes(sub_id: Int): Int = try {
        val values = sms_sender.sms_manager_for(sub_id).carrierConfigValues
        val configured = values?.getInt(SmsManager.MMS_CONFIG_MAX_MESSAGE_SIZE, 0) ?: 0
        if (configured > 0) configured else ImageResizer.fallback_max_bytes
    } catch (e: SecurityException) {
        SafeLog.w("carrier config denied", e)
        ImageResizer.fallback_max_bytes
    } catch (e: RuntimeException) {
        SafeLog.w("carrier config unavailable", e)
        ImageResizer.fallback_max_bytes
    }

    private fun enqueue(message_id: Long) {
        val request = OneTimeWorkRequestBuilder<MmsSendWorker>()
            .setInputData(workDataOf(MmsSendWorker.key_message_id to message_id))
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(unique_name(message_id), ExistingWorkPolicy.REPLACE, request)
    }

    private suspend fun build_media_part(uri: Uri, index: Int, budget: Int, image_budget: Int): OutgoingPart? {
        if (budget <= 0) return null
        val type = resolve_media_type(context.contentResolver.getType(uri) ?: guess_type(uri), read_header(uri))
        return if (type.startsWith("image/")) {
            val image = MmsImageCompressor.compress(context, uri, image_budget, LocalPrefs.photo_send_size(context).long_edge)
            if (image != null) {
                OutgoingPart(image.mime_type, "image_$index", "image_$index.${image.file_extension}", null, image.bytes)
            } else {
                val bytes = ImageResizer.prepare(context, uri, image_budget) ?: return null
                OutgoingPart("image/jpeg", "image_$index", "image_$index.jpg", null, bytes)
            }
        } else if (type.startsWith("video/")) {
            read_all(uri, budget)?.let { strip_mp4_metadata(it) }?.let {
                return OutgoingPart(type, "video_$index", "video_$index.${video_extension(type)}", null, it)
            }
            val video = MmsVideoCompressor.compress(context, uri, budget) ?: return null
            val clean = strip_mp4_metadata(video.bytes) ?: return null
            OutgoingPart("video/mp4", "video_$index", "video_$index.mp4", null, clean)
        } else {
            val bytes = read_all(uri, budget) ?: return null
            val extension = type.substringAfterLast('/', "bin").take(8)
            OutgoingPart(type, "file_$index", "file_$index.$extension", null, bytes)
        }
    }

    private fun read_header(uri: Uri): ByteArray = try {
        context.contentResolver.openInputStream(uri)?.use { input ->
            val buffer = ByteArray(sniff_header_bytes)
            var filled = 0
            while (filled < buffer.size) {
                val read = input.read(buffer, filled, buffer.size - filled)
                if (read < 0) break
                filled += read
            }
            buffer.copyOf(filled)
        } ?: ByteArray(0)
    } catch (e: IOException) {
        ByteArray(0)
    } catch (e: SecurityException) {
        ByteArray(0)
    } catch (e: IllegalArgumentException) {
        ByteArray(0)
    }

    private fun is_readable(uri: Uri): Boolean = try {
        context.contentResolver.openInputStream(uri)?.use { true } ?: false
    } catch (e: IOException) {
        SafeLog.w("attachment missing", e)
        false
    } catch (e: SecurityException) {
        SafeLog.w("attachment access lost", e)
        false
    } catch (e: IllegalArgumentException) {
        SafeLog.w("attachment uri invalid", e)
        false
    }

    private fun read_all(uri: Uri, budget: Int): ByteArray? = try {
        context.contentResolver.openInputStream(uri)?.use { input ->
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(16 * 1024)
            var fits = true
            while (fits) {
                val read = input.read(buffer)
                if (read < 0) break
                if (out.size() + read > budget) fits = false else out.write(buffer, 0, read)
            }
            if (fits) out.toByteArray() else null
        }
    } catch (e: IOException) {
        SafeLog.w("attachment read failed", e)
        null
    } catch (e: SecurityException) {
        SafeLog.w("attachment read denied", e)
        null
    }

    private fun video_extension(type: String): String = when (type.substringBefore(';').trim().lowercase()) {
        "video/3gpp" -> "3gp"
        "video/3gpp2" -> "3g2"
        "video/quicktime" -> "mov"
        "video/webm" -> "webm"
        else -> "mp4"
    }

    private fun guess_type(uri: Uri): String {
        val name = uri.lastPathSegment.orEmpty().lowercase()
        return when {
            name.endsWith(".jpg") || name.endsWith(".jpeg") -> "image/jpeg"
            name.endsWith(".png") -> "image/png"
            name.endsWith(".gif") -> "image/gif"
            name.endsWith(".webp") -> "image/webp"
            name.endsWith(".heic") || name.endsWith(".heif") -> "image/heif"
            name.endsWith(".avif") -> "image/avif"
            name.endsWith(".mp4") || name.endsWith(".m4v") -> "video/mp4"
            name.endsWith(".mov") -> "video/quicktime"
            name.endsWith(".webm") -> "video/webm"
            name.endsWith(".3gp") -> "video/3gpp"
            name.endsWith(".amr") -> "audio/amr"
            name.endsWith(".mp3") -> "audio/mpeg"
            name.endsWith(".vcf") -> "text/x-vcard"
            else -> "application/octet-stream"
        }
    }

    companion object {
        const val reason_empty = "empty"
        const val reason_provider = "provider"
        const val reason_too_large = "too_large"
        const val reason_attachment_missing = "attachment_missing"
        const val smil_content_id = "smil"
        const val text_content_id = "text_0"
        private const val header_overhead = 4096

        fun unique_name(message_id: Long): String = "mms_send_$message_id"

        fun resolve_media_type(declared: String, header: ByteArray): String {
            val sniffed = sniff_media(header)
            val mime = sniffed.mime ?: return declared
            val declared_media = declared.startsWith("image/") || declared.startsWith("video/")
            return if (!declared_media && (sniffed.is_image || sniffed.is_video)) mime else declared
        }

        fun build_smil(has_text: Boolean, media: List<OutgoingPart>): String {
            val body = StringBuilder()
            body.append("<smil><head><layout><root-layout/><region id=\"Image\" fit=\"meet\" top=\"0\" left=\"0\" height=\"80%\" width=\"100%\"/><region id=\"Text\" top=\"80%\" left=\"0\" height=\"20%\" width=\"100%\"/></layout></head><body>")
            if (media.isEmpty()) {
                body.append("<par dur=\"5000ms\">")
                if (has_text) body.append("<text src=\"text_0.txt\" region=\"Text\"/>")
                body.append("</par>")
            } else {
                media.forEachIndexed { index, part ->
                    body.append("<par dur=\"5000ms\">")
                    val tag = when {
                        part.content_type.startsWith("image/") -> "img"
                        part.content_type.startsWith("video/") -> "video"
                        part.content_type.startsWith("audio/") -> "audio"
                        else -> "ref"
                    }
                    body.append("<").append(tag).append(" src=\"").append(part.name).append("\" region=\"Image\"/>")
                    if (has_text && index == 0) body.append("<text src=\"text_0.txt\" region=\"Text\"/>")
                    body.append("</par>")
                }
            }
            body.append("</body></smil>")
            return body.toString()
        }
    }
}
