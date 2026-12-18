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

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.SystemClock
import android.util.LruCache
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import org.astermail.messages.sms.util.SafeLog

class VoiceWaveform(val levels: FloatArray, val duration_ms: Long)

const val voice_waveform_buckets = 44

private const val waveform_floor = 0.14f
private const val waveform_curve = 0.7f
private const val decode_budget_ms = 3_000L
private const val codec_timeout_us = 5_000L
private const val max_samples_per_chunk = 96
private const val max_chunks = 60_000
private const val disk_magic = 0x41575631
private const val disk_dir = "voice_waveforms"
private const val max_parallel_decodes = 2

private val waveform_cache = LruCache<String, VoiceWaveform>(128)
private val inflight = HashMap<String, Deferred<VoiceWaveform>>()
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
private val decode_scope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(max_parallel_decodes))

fun cached_voice_waveform(uri: String): VoiceWaveform? = waveform_cache.get(uri)

suspend fun load_voice_waveform(context: Context, uri: String): VoiceWaveform {
    waveform_cache.get(uri)?.let { return it }
    val app_context = context.applicationContext
    val job = synchronized(inflight) {
        inflight.getOrPut(uri) {
            decode_scope.async {
                try {
                    compute_waveform(app_context, uri).also { waveform_cache.put(uri, it) }
                } finally {
                    synchronized(inflight) { inflight.remove(uri) }
                }
            }
        }
    }
    return job.await()
}

private fun compute_waveform(context: Context, uri: String): VoiceWaveform {
    read_disk(context, uri)?.let { return it }
    val decoded = try {
        decode_levels(context, uri)
    } catch (e: IOException) {
        SafeLog.w("voice waveform decode failed", e)
        null
    } catch (e: RuntimeException) {
        SafeLog.w("voice waveform decode unavailable", e)
        null
    }
    if (decoded != null) {
        write_disk(context, uri, decoded)
        return decoded
    }
    return VoiceWaveform(fallback_levels(uri), probe_duration(context, uri))
}

private class DecodeChunk(val time_us: Long, val level: Float)

private fun decode_levels(context: Context, uri: String): VoiceWaveform? {
    val extractor = MediaExtractor()
    var codec: MediaCodec? = null
    try {
        extractor.setDataSource(context, Uri.parse(uri), null)
        var track = -1
        var format: MediaFormat? = null
        for (index in 0 until extractor.trackCount) {
            val candidate = extractor.getTrackFormat(index)
            if (candidate.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) {
                track = index
                format = candidate
                break
            }
        }
        if (track < 0 || format == null) return null
        val mime = format.getString(MediaFormat.KEY_MIME) ?: return null
        extractor.selectTrack(track)
        val duration_us = if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) else 0L
        var channels = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) format.getInteger(MediaFormat.KEY_CHANNEL_COUNT) else 1
        var encoding = AudioFormat.ENCODING_PCM_16BIT
        val decoder = MediaCodec.createDecoderByType(mime)
        codec = decoder
        decoder.configure(format, null, null, 0)
        decoder.start()
        val info = MediaCodec.BufferInfo()
        val chunks = ArrayList<DecodeChunk>()
        val started_at = SystemClock.elapsedRealtime()
        var input_done = false
        var output_done = false
        var last_time_us = 0L
        while (!output_done && chunks.size < max_chunks) {
            if (SystemClock.elapsedRealtime() - started_at > decode_budget_ms) break
            if (!input_done) {
                val input_index = decoder.dequeueInputBuffer(codec_timeout_us)
                if (input_index >= 0) {
                    val input = decoder.getInputBuffer(input_index)
                    val size = if (input == null) -1 else extractor.readSampleData(input, 0)
                    if (size < 0) {
                        decoder.queueInputBuffer(input_index, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        input_done = true
                    } else {
                        decoder.queueInputBuffer(input_index, 0, size, extractor.sampleTime.coerceAtLeast(0L), 0)
                        extractor.advance()
                    }
                }
            }
            val output_index = decoder.dequeueOutputBuffer(info, codec_timeout_us)
            when {
                output_index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    val output_format = decoder.outputFormat
                    if (output_format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                        channels = output_format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    }
                    if (output_format.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                        encoding = output_format.getInteger(MediaFormat.KEY_PCM_ENCODING)
                    }
                }
                output_index >= 0 -> {
                    if (info.size > 0) {
                        val output = decoder.getOutputBuffer(output_index)
                        if (output != null) {
                            val level = chunk_level(output, info, channels.coerceAtLeast(1), encoding)
                            chunks.add(DecodeChunk(info.presentationTimeUs, level))
                            last_time_us = max(last_time_us, info.presentationTimeUs)
                        }
                    }
                    decoder.releaseOutputBuffer(output_index, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) output_done = true
                }
            }
        }
        if (chunks.isEmpty()) return null
        val span_us = if (duration_us > 0L) duration_us else last_time_us
        val duration_ms = if (duration_us > 0L) duration_us / 1000L else last_time_us / 1000L
        return VoiceWaveform(shape_levels(bucket_levels(chunks, span_us, uri)), duration_ms)
    } finally {
        try {
            codec?.stop()
        } catch (e: IllegalStateException) {
            SafeLog.w("voice waveform codec stop", e)
        }
        codec?.release()
        extractor.release()
    }
}

private fun chunk_level(buffer: ByteBuffer, info: MediaCodec.BufferInfo, channels: Int, encoding: Int): Float {
    val view = buffer.duplicate().order(ByteOrder.nativeOrder())
    view.clear()
    val bytes_per_sample = when (encoding) {
        AudioFormat.ENCODING_PCM_FLOAT -> 4
        AudioFormat.ENCODING_PCM_8BIT -> 1
        else -> 2
    }
    val frame_bytes = bytes_per_sample * channels
    val available = (view.capacity() - info.offset).coerceAtLeast(0)
    val frames = info.size.coerceAtMost(available) / frame_bytes
    if (frames <= 0) return 0f
    val stride = max(1, frames / max_samples_per_chunk)
    var sum = 0.0
    var count = 0
    var frame = 0
    while (frame < frames) {
        val at = info.offset + frame * frame_bytes
        val sample = when (encoding) {
            AudioFormat.ENCODING_PCM_FLOAT -> view.getFloat(at).toDouble()
            AudioFormat.ENCODING_PCM_8BIT -> ((view.get(at).toInt() and 0xff) - 128) / 128.0
            else -> view.getShort(at) / 32768.0
        }
        sum += sample * sample
        count += 1
        frame += stride
    }
    return if (count == 0) 0f else sqrt(sum / count).toFloat()
}

private fun bucket_levels(chunks: List<DecodeChunk>, span_us: Long, uri: String): FloatArray {
    val sums = FloatArray(voice_waveform_buckets)
    val peaks = FloatArray(voice_waveform_buckets)
    val counts = IntArray(voice_waveform_buckets)
    chunks.forEachIndexed { index, chunk ->
        val position = if (span_us > 0L) {
            (chunk.time_us.toDouble() / span_us.toDouble() * voice_waveform_buckets).toInt()
        } else {
            index * voice_waveform_buckets / chunks.size
        }
        val bucket = position.coerceIn(0, voice_waveform_buckets - 1)
        sums[bucket] += chunk.level
        peaks[bucket] = max(peaks[bucket], chunk.level)
        counts[bucket] += 1
    }
    val filled = counts.count { it > 0 }
    val fallback = if (filled < voice_waveform_buckets) fallback_levels(uri) else null
    var max_level = 0f
    val raw = FloatArray(voice_waveform_buckets) { bucket ->
        if (counts[bucket] > 0) {
            val mean = sums[bucket] / counts[bucket]
            (mean * 0.6f + peaks[bucket] * 0.4f).also { max_level = max(max_level, it) }
        } else {
            -1f
        }
    }
    return FloatArray(voice_waveform_buckets) { bucket ->
        val value = raw[bucket]
        when {
            value >= 0f -> value
            fallback != null -> fallback[bucket] * max_level * 0.5f
            else -> 0f
        }
    }
}

private fun shape_levels(raw: FloatArray): FloatArray {
    val size = raw.size
    val smoothed = FloatArray(size) { index ->
        val left = raw[(index - 1).coerceAtLeast(0)]
        val right = raw[(index + 1).coerceAtMost(size - 1)]
        left * 0.25f + raw[index] * 0.5f + right * 0.25f
    }
    val peak = smoothed.maxOrNull() ?: 0f
    if (peak <= 1e-4f) return FloatArray(size) { waveform_floor }
    return FloatArray(size) { index ->
        val normalized = (smoothed[index] / peak).coerceIn(0f, 1f).pow(waveform_curve)
        waveform_floor + (1f - waveform_floor) * normalized
    }
}

private fun fallback_levels(uri: String): FloatArray {
    val random = Random(uri.hashCode().toLong() * 31L + uri.length)
    val raw = FloatArray(voice_waveform_buckets) { 0.25f + random.nextFloat() * 0.75f }
    val size = raw.size
    return FloatArray(size) { index ->
        val left = raw[(index - 1).coerceAtLeast(0)]
        val right = raw[(index + 1).coerceAtMost(size - 1)]
        (left * 0.25f + raw[index] * 0.5f + right * 0.25f).coerceIn(waveform_floor, 1f)
    }
}

private fun probe_duration(context: Context, uri: String): Long = try {
    MediaMetadataRetriever().use { retriever ->
        retriever.setDataSource(context, Uri.parse(uri))
        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
    }
} catch (e: IOException) {
    0L
} catch (e: RuntimeException) {
    0L
}

private fun disk_file(context: Context, uri: String): File {
    val digest = MessageDigest.getInstance("SHA-256").digest(uri.toByteArray(Charsets.UTF_8))
    val name = digest.joinToString("") { "%02x".format(it.toInt() and 0xff) }
    return File(File(context.cacheDir, disk_dir), "$name.bin")
}

private fun read_disk(context: Context, uri: String): VoiceWaveform? {
    val file = disk_file(context, uri)
    if (!file.isFile) return null
    return try {
        DataInputStream(file.inputStream().buffered()).use { input ->
            if (input.readInt() != disk_magic) return null
            val duration_ms = input.readLong()
            val count = input.readInt()
            if (count != voice_waveform_buckets) return null
            val levels = FloatArray(count) { input.readFloat().coerceIn(0f, 1f) }
            VoiceWaveform(levels, duration_ms)
        }
    } catch (e: IOException) {
        file.delete()
        null
    }
}

private fun write_disk(context: Context, uri: String, waveform: VoiceWaveform) {
    val file = disk_file(context, uri)
    try {
        file.parentFile?.mkdirs()
        val temp = File(file.parentFile, "${file.name}.tmp")
        DataOutputStream(temp.outputStream().buffered()).use { output ->
            output.writeInt(disk_magic)
            output.writeLong(waveform.duration_ms)
            output.writeInt(waveform.levels.size)
            waveform.levels.forEach { output.writeFloat(it) }
        }
        if (!temp.renameTo(file)) temp.delete()
    } catch (e: IOException) {
        SafeLog.w("voice waveform cache write failed", e)
    }
}
