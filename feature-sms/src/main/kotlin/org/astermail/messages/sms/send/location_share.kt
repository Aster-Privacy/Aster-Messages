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

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.os.CancellationSignal
import androidx.core.util.Consumer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.astermail.messages.sms.util.SafeLog
import kotlin.coroutines.resume

enum class LocationAccess { precise, approximate, denied }

data class LocationFix(
    val latitude: Double,
    val longitude: Double,
    val accuracy_m: Float?,
    val age_ms: Long,
    val provider: String,
    val precise: Boolean,
) {

    val accuracy_rounded_m: Int?
        get() = accuracy_m?.let { LocationFreshness.round_accuracy(it) }
}

sealed class LocationResult {
    data class Fixed(val fix: LocationFix) : LocationResult()
    data object PermissionDenied : LocationResult()
    data object ProvidersDisabled : LocationResult()
    data object TimedOut : LocationResult()
}

object LocationFreshness {
    const val max_age_ms = 30_000L
    const val precise_timeout_ms = 20_000L
    const val fallback_timeout_ms = 10_000L
    const val good_accuracy_m = 100f

    val permissions: Array<String> = arrayOf(
        Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION,
    )

    fun access(fine_granted: Boolean, coarse_granted: Boolean): LocationAccess = when {
        fine_granted -> LocationAccess.precise
        coarse_granted -> LocationAccess.approximate
        else -> LocationAccess.denied
    }

    fun age_ms(fix_elapsed_nanos: Long, now_elapsed_nanos: Long): Long =
        ((now_elapsed_nanos - fix_elapsed_nanos) / 1_000_000L).coerceAtLeast(0L)

    fun is_fresh(age_ms: Long, max_age: Long = max_age_ms): Boolean = age_ms in 0..max_age

    fun is_usable(age_ms: Long, accuracy_m: Float?): Boolean =
        is_fresh(age_ms) && (accuracy_m == null || (accuracy_m > 0f && !accuracy_m.isNaN()))

    fun providers(access: LocationAccess, sdk: Int, enabled: (String) -> Boolean): List<String> {
        val fused = if (sdk >= Build.VERSION_CODES.S) "fused" else null
        val ordered = when (access) {
            LocationAccess.precise -> listOfNotNull(LocationManager.GPS_PROVIDER, fused, LocationManager.NETWORK_PROVIDER)
            LocationAccess.approximate -> listOfNotNull(fused, LocationManager.NETWORK_PROVIDER)
            LocationAccess.denied -> emptyList()
        }
        return ordered.filter(enabled)
    }

    fun round_accuracy(accuracy_m: Float): Int = when {
        accuracy_m < 10f -> maxOf(1, accuracy_m.toInt())
        accuracy_m < 100f -> ((accuracy_m + 4f) / 5f).toInt() * 5
        accuracy_m < 1000f -> ((accuracy_m + 9f) / 10f).toInt() * 10
        else -> ((accuracy_m + 99f) / 100f).toInt() * 100
    }

    fun better(current: LocationFix?, candidate: LocationFix): LocationFix {
        if (current == null) return candidate
        val a = current.accuracy_m ?: Float.MAX_VALUE
        val b = candidate.accuracy_m ?: Float.MAX_VALUE
        return if (b < a) candidate else current
    }
}

object LocationShare {
    fun access(context: Context): LocationAccess = LocationFreshness.access(
        granted(context, Manifest.permission.ACCESS_FINE_LOCATION),
        granted(context, Manifest.permission.ACCESS_COARSE_LOCATION),
    )

    suspend fun current_fix(context: Context): LocationResult {
        val app = context.applicationContext
        val access = access(app)
        if (access == LocationAccess.denied) return LocationResult.PermissionDenied
        val manager = app.getSystemService(LocationManager::class.java) ?: return LocationResult.ProvidersDisabled
        val providers = withContext(Dispatchers.Default) {
            LocationFreshness.providers(access, Build.VERSION.SDK_INT) { name ->
                try {
                    manager.isProviderEnabled(name)
                } catch (e: IllegalArgumentException) {
                    false
                }
            }
        }
        if (providers.isEmpty()) return LocationResult.ProvidersDisabled
        var best: LocationFix? = null
        for ((index, provider) in providers.withIndex()) {
            val timeout = if (index == 0) LocationFreshness.precise_timeout_ms else LocationFreshness.fallback_timeout_ms
            val fix = request(app, manager, provider, access, timeout) ?: continue
            best = LocationFreshness.better(best, fix)
            val accuracy = fix.accuracy_m
            if (accuracy != null && accuracy <= LocationFreshness.good_accuracy_m) break
        }
        return best?.let { LocationResult.Fixed(it) } ?: LocationResult.TimedOut
    }

    private suspend fun request(
        context: Context,
        manager: LocationManager,
        provider: String,
        access: LocationAccess,
        timeout_ms: Long,
    ): LocationFix? = withTimeoutOrNull(timeout_ms) {
        suspendCancellableCoroutine { continuation ->
            val signal = CancellationSignal()
            continuation.invokeOnCancellation { signal.cancel() }
            val consumer = Consumer<Location?> { location ->
                val fix = location?.let { to_fix(it, provider, access) }
                if (continuation.isActive) continuation.resume(fix)
            }
            try {
                LocationManagerCompat.getCurrentLocation(manager, provider, signal, ContextCompat.getMainExecutor(context), consumer)
            } catch (e: SecurityException) {
                SafeLog.w("location request denied", e)
                if (continuation.isActive) continuation.resume(null)
            } catch (e: IllegalArgumentException) {
                SafeLog.w("location provider unavailable", e)
                if (continuation.isActive) continuation.resume(null)
            }
        }
    }

    private fun to_fix(location: Location, provider: String, access: LocationAccess): LocationFix? {
        val age = LocationFreshness.age_ms(location.elapsedRealtimeNanos, SystemClock.elapsedRealtimeNanos())
        val accuracy = if (location.hasAccuracy()) location.accuracy else null
        if (!LocationFreshness.is_usable(age, accuracy)) return null
        return LocationFix(
            latitude = location.latitude,
            longitude = location.longitude,
            accuracy_m = accuracy,
            age_ms = age,
            provider = provider,
            precise = access == LocationAccess.precise,
        )
    }

    private fun granted(context: Context, permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
}
