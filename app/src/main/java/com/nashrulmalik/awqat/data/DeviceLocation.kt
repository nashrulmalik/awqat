package com.nashrulmalik.awqat.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.CancellationSignal
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.concurrent.thread
import kotlin.coroutines.resume
import kotlin.math.cos

object DeviceLocation {
    const val PERMISSION = Manifest.permission.ACCESS_COARSE_LOCATION

    fun allowed(context: Context) =
        ContextCompat.checkSelfPermission(context, PERMISSION) == PackageManager.PERMISSION_GRANTED

    /**
     * The phone's approximate place, or null when it is unknown. Always answers within
     * [FIX_TIMEOUT] + [NAME_TIMEOUT], whatever the system services do.
     */
    suspend fun find(context: Context, lookup: (Location) -> Address? = { geocode(context, it) }): Place? {
        if (!allowed(context)) return null
        val location = locate(context) ?: return null
        val address = nameWithin(NAME_TIMEOUT) { lookup(location) }
        // Without an address the country, which picks the method, comes from the nearest listed city.
        return Place(
            name = address?.let(::name)
                ?: "%.2f, %.2f".format(location.latitude, location.longitude),
            country = address?.countryCode ?: nearest(location).country,
            latitude = location.latitude,
            longitude = location.longitude,
            zoneId = null,
        )
    }

    /**
     * Android moves an approximate location by up to about two kilometres. In Indonesia the locality is a
     * kecamatan, small enough for that to name the neighbouring one, so the regency or city is used there.
     */
    private fun name(address: Address): String? = with(address) {
        if (countryCode == "ID") subAdminArea ?: locality ?: adminArea else locality ?: subAdminArea ?: adminArea
    }

    /** Geocoder blocks its thread and cannot be cancelled, so give up on it instead of waiting for it. */
    private suspend fun nameWithin(millis: Long, lookup: () -> Address?): Address? {
        val answer = CompletableDeferred<Address?>()
        thread(isDaemon = true) { answer.complete(runCatching(lookup).getOrNull()) }
        return withTimeoutOrNull(millis) { answer.await() }
    }

    @Suppress("DEPRECATION") // the replacement needs Android 13
    private fun geocode(context: Context, l: Location): Address? =
        Geocoder(context, Locale.getDefault()).getFromLocation(l.latitude, l.longitude, 1)?.firstOrNull()

    private fun nearest(l: Location) = Places.all.minBy {
        val dLat = it.latitude - l.latitude
        val dLon = ((it.longitude - l.longitude + 540).mod(360.0) - 180) * cos(Math.toRadians(l.latitude))
        dLat * dLat + dLon * dLon
    }

    @SuppressLint("MissingPermission") // checked in find()
    private suspend fun locate(context: Context): Location? {
        val manager = context.getSystemService(LocationManager::class.java)
        if (!LocationManagerCompat.isLocationEnabled(manager)) return null
        val providers = manager.getProviders(true)
        val known = providers.mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }
            .maxByOrNull { it.elapsedRealtimeNanos }
        if (known != null && SystemClock.elapsedRealtimeNanos() - known.elapsedRealtimeNanos < RECENT_NANOS) return known

        // Ask every source at once; the first fix wins. An old position still beats none.
        val sources = providers - LocationManager.PASSIVE_PROVIDER
        val fix = withTimeoutOrNull(FIX_TIMEOUT) {
            channelFlow { for (source in sources) launch { request(context, manager, source)?.let { send(it) } } }
                .firstOrNull()
        }
        return fix ?: known
    }

    @SuppressLint("MissingPermission")
    private suspend fun request(context: Context, manager: LocationManager, provider: String): Location? =
        suspendCancellableCoroutine { continuation ->
            val signal = CancellationSignal()
            continuation.invokeOnCancellation { signal.cancel() }
            runCatching {
                LocationManagerCompat.getCurrentLocation(
                    manager, provider, signal, ContextCompat.getMainExecutor(context),
                ) { if (continuation.isActive) continuation.resume(it) }
            }.onFailure { if (continuation.isActive) continuation.resume(null) }
        }

    private const val FIX_TIMEOUT = 12_000L
    private const val NAME_TIMEOUT = 4_000L
    private const val RECENT_NANOS = 30 * 60 * 1_000_000_000L
}
