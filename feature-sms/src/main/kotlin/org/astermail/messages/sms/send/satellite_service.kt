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
import android.os.Build
import android.telephony.CarrierConfigManager
import android.telephony.NetworkRegistrationInfo
import android.telephony.ServiceState
import android.telephony.SubscriptionManager
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import androidx.annotation.RequiresApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

internal enum class SatelliteSmsState { available, restricted, unknown }

internal fun satellite_sms_capability(
    connected: Boolean,
    emergency_only: Boolean,
    services: Collection<Int>,
    allowed_apps: Array<String>?,
    package_name: String,
): SatelliteSmsState = when {
    !connected -> SatelliteSmsState.unknown
    emergency_only -> SatelliteSmsState.restricted
    allowed_apps != null && package_name !in allowed_apps -> SatelliteSmsState.restricted
    NetworkRegistrationInfo.SERVICE_TYPE_SMS in services -> SatelliteSmsState.available
    services.isEmpty() -> SatelliteSmsState.unknown
    else -> SatelliteSmsState.restricted
}

@RequiresApi(35)
private fun Context.satellite_state(sub_id: Int, service: ServiceState): SatelliteSmsState {
    if (!service.isUsingNonTerrestrialNetwork) return SatelliteSmsState.unknown
    val networks = service.networkRegistrationInfoList.filter { it.isNonTerrestrialNetwork }
    val services = networks.filter { it.isNetworkRegistered }.flatMap { it.availableServices }
    val allowed_apps = if (Build.VERSION.SDK_INT >= 36 && Build.VERSION.SDK_INT_FULL >= Build.VERSION_CODES_FULL.BAKLAVA_1) {
        if (checkSelfPermission(Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) return SatelliteSmsState.unknown
        val key = CarrierConfigManager.KEY_SATELLITE_SUPPORTED_MSG_APPS_STRING_ARRAY
        getSystemService(CarrierConfigManager::class.java)?.getConfigForSubId(sub_id, key)?.getStringArray(key)
    } else null
    return satellite_sms_capability(
        connected = true,
        emergency_only = service.state == ServiceState.STATE_EMERGENCY_ONLY ||
            (services.isEmpty() && networks.any { NetworkRegistrationInfo.SERVICE_TYPE_EMERGENCY in it.availableServices }),
        services = services,
        allowed_apps = allowed_apps,
        package_name = packageName,
    )
}

private fun resolve_sms_subscription(sub_id: Int): Int =
    if (sub_id >= 0) sub_id else SubscriptionManager.getDefaultSmsSubscriptionId()

internal fun satellite_sms_state(context: Context, sub_id: Int, state: ServiceState?): SatelliteSmsState {
    if (Build.VERSION.SDK_INT < 35 || state == null || sub_id < 0) return SatelliteSmsState.unknown
    return try {
        context.satellite_state(sub_id, state)
    } catch (_: RuntimeException) {
        SatelliteSmsState.unknown
    }
}

internal fun satellite_sms_state(context: Context, sub_id: Int): SatelliteSmsState {
    if (Build.VERSION.SDK_INT < 35) return SatelliteSmsState.unknown
    if (context.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) return SatelliteSmsState.unknown
    return try {
        val id = resolve_sms_subscription(sub_id)
        if (id < 0) return SatelliteSmsState.unknown
        val manager = context.getSystemService(TelephonyManager::class.java)?.createForSubscriptionId(id)
        val service = manager?.getServiceState(TelephonyManager.INCLUDE_LOCATION_DATA_NONE) ?: return SatelliteSmsState.unknown
        satellite_sms_state(context, id, service)
    } catch (_: RuntimeException) {
        SatelliteSmsState.unknown
    }
}

@RequiresApi(35)
private fun TelephonyManager.service_updates(context: Context): Flow<ServiceState> = callbackFlow {
    val listener = object : TelephonyCallback(), TelephonyCallback.ServiceStateListener {
        override fun onServiceStateChanged(serviceState: ServiceState) {
            trySend(serviceState)
        }
    }
    try {
        registerTelephonyCallback(TelephonyManager.INCLUDE_LOCATION_DATA_NONE, context.mainExecutor, listener)
    } catch (_: RuntimeException) {
        close()
        return@callbackFlow
    }
    awaitClose { runCatching { unregisterTelephonyCallback(listener) } }
}

internal fun observe_satellite_sms(context: Context, subscription: suspend () -> Int): Flow<SatelliteSmsState> = flow {
    emit(SatelliteSmsState.unknown)
    if (Build.VERSION.SDK_INT < 35) return@flow
    if (context.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) return@flow
    val id: Int
    val manager = try {
        id = resolve_sms_subscription(subscription())
        if (id < 0) return@flow
        context.getSystemService(TelephonyManager::class.java)?.createForSubscriptionId(id) ?: return@flow
    } catch (e: CancellationException) {
        throw e
    } catch (_: RuntimeException) {
        return@flow
    }
    manager.service_updates(context).conflate().map {
        satellite_sms_state(context, id, it)
    }.collect { emit(it) }
}.distinctUntilChanged().flowOn(Dispatchers.IO)
