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

package org.astermail.messages.sms.send

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Handler
import android.os.HandlerThread
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.FrameDropEffect
import androidx.media3.effect.Presentation
import androidx.media3.transformer.AudioEncoderSettings
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import java.io.File
import java.util.UUID
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.astermail.messages.sms.mms.MmsFiles
import org.astermail.messages.sms.util.SafeLog

data class VideoPlan(
    val video_bitrate: Int,
    val audio_bitrate: Int,
    val short_side: Int,
    val clip_ms: Long?,
)

class CompressedVideo(val bytes: ByteArray, val clipped: Boolean)

object MmsVideoCompressor {
    const val audio_bitrate = 32_000
    const val min_video_bitrate = 80_000
    const val max_video_bitrate = 1_200_000
    const val min_clip_ms = 3_000L
    private const val frame_rate = 24f
    private const val container_share = 0.85
    private const val assumed_duration_ms = 60_000L
    private val bitrate_steps = listOf(1.0, 0.7, 0.5)

    fun plan(duration_ms: Long, budget_bytes: Int, source_short_side: Int, step: Double = 1.0): VideoPlan? {
        if (budget_bytes <= 0) return null
        val duration = if (duration_ms > 0) duration_ms else assumed_duration_ms
        val usable_bits = budget_bytes.toLong() * 8.0 * container_share * step
        val floor = (min_video_bitrate + audio_bitrate).toDouble()
        val full_rate = usable_bits * 1000.0 / duration
        val clip_ms = if (full_rate < floor) (usable_bits * 1000.0 / floor).toLong() else null
        if (clip_ms != null && clip_ms < min_clip_ms) return null
        val video = if (clip_ms != null) {
            min_video_bitrate
        } else {
            (full_rate - audio_bitrate).toInt().coerceIn(min_video_bitrate, max_video_bitrate)
        }
        val wanted_side = when {
            video >= 700_000 -> 720
            video >= 350_000 -> 480
            video >= 180_000 -> 360
            else -> 240
        }
        val side = if (source_short_side > 0) minOf(wanted_side, source_short_side) else wanted_side
        return VideoPlan(video, audio_bitrate, side - side % 2, clip_ms)
    }

    suspend fun compress(context: Context, uri: Uri, budget_bytes: Int): CompressedVideo? = withContext(Dispatchers.IO) {
        val (duration_ms, short_side) = probe(context, uri)
        for (step in bitrate_steps) {
            val plan = plan(duration_ms, budget_bytes, short_side, step) ?: return@withContext null
            val out = MmsFiles.file(context, "video_${UUID.randomUUID()}.mp4")
            try {
                if (!export(context, uri, plan, out)) return@withContext null
                val size = out.length()
                if (size in 1..budget_bytes.toLong()) {
                    val clean = strip_mp4_metadata(out.readBytes()) ?: return@withContext null
                    return@withContext CompressedVideo(clean, plan.clip_ms != null)
                }
                SafeLog.d("compressed video over budget, trying a lower bitrate")
            } finally {
                out.delete()
            }
        }
        null
    }

    private fun probe(context: Context, uri: Uri): Pair<Long, Int> {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            duration to if (width > 0 && height > 0) minOf(width, height) else 0
        } catch (e: RuntimeException) {
            SafeLog.w("video metadata unavailable", e)
            0L to 0
        } finally {
            try {
                retriever.release()
            } catch (e: Exception) {
                SafeLog.w("video metadata release failed", e)
            }
        }
    }

    @androidx.annotation.OptIn(UnstableApi::class)
    private suspend fun export(context: Context, uri: Uri, plan: VideoPlan, out: File): Boolean {
        val thread = HandlerThread("mms_video_export").apply { start() }
        val handler = Handler(thread.looper)
        return try {
            suspendCancellableCoroutine { continuation ->
                var transformer: Transformer? = null
                handler.post {
                    try {
                        val encoders = DefaultEncoderFactory.Builder(context)
                            .setRequestedVideoEncoderSettings(VideoEncoderSettings.Builder().setBitrate(plan.video_bitrate).build())
                            .setRequestedAudioEncoderSettings(AudioEncoderSettings.Builder().setBitrate(plan.audio_bitrate).build())
                            .setEnableFallback(true)
                            .build()
                        val built = Transformer.Builder(context)
                            .setLooper(thread.looper)
                            .setVideoMimeType(MimeTypes.VIDEO_H264)
                            .setAudioMimeType(MimeTypes.AUDIO_AAC)
                            .setEncoderFactory(encoders)
                            .addListener(
                                object : Transformer.Listener {
                                    override fun onCompleted(composition: Composition, result: ExportResult) {
                                        if (continuation.isActive) continuation.resume(true)
                                    }

                                    override fun onError(composition: Composition, result: ExportResult, exception: ExportException) {
                                        SafeLog.w("video export failed: ${exception.errorCode}")
                                        if (continuation.isActive) continuation.resume(false)
                                    }
                                },
                            )
                            .build()
                        transformer = built
                        val item = MediaItem.Builder().setUri(uri)
                        plan.clip_ms?.let { item.setClippingConfiguration(MediaItem.ClippingConfiguration.Builder().setEndPositionMs(it).build()) }
                        val edited = EditedMediaItem.Builder(item.build())
                            .setEffects(
                                Effects(
                                    emptyList(),
                                    listOf(FrameDropEffect.createDefaultFrameDropEffect(frame_rate), Presentation.createForShortSide(plan.short_side)),
                                ),
                            )
                            .build()
                        val composition = Composition.Builder(EditedMediaItemSequence.withAudioAndVideoFrom(listOf(edited)))
                            .setHdrMode(Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL)
                            .build()
                        built.start(composition, out.absolutePath)
                    } catch (e: RuntimeException) {
                        SafeLog.w("video export could not start", e)
                        if (continuation.isActive) continuation.resume(false)
                    }
                }
                continuation.invokeOnCancellation { handler.post { transformer?.cancel() } }
            }
        } finally {
            thread.quitSafely()
        }
    }
}
