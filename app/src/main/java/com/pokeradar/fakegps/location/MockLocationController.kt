package com.pokeradar.fakegps.location

import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.location.provider.ProviderProperties
import android.os.Build
import android.os.SystemClock

/**
 * Wraps [LocationManager]'s test-provider APIs to broadcast a fake location to
 * every app on the device, including this one.
 *
 * This only works while the user has explicitly selected this app as the
 * "mock location app" under Settings > Developer options > Select mock
 * location app. There is no way to enable that programmatically; Android
 * requires an explicit, user-driven choice, and [start] surfaces a
 * [SecurityException] to the caller when it hasn't been made yet.
 */
class MockLocationController(context: Context) {

    private val locationManager =
        context.getSystemService(Context.LOCATION_SERVICE) as LocationManager

    private val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
    private var started = false

    /** @throws SecurityException if this app isn't selected as the mock location app. */
    @Suppress("DEPRECATION")
    fun start() {
        if (started) return
        providers.forEach { provider ->
            locationManager.addTestProvider(
                provider,
                /* requiresNetwork = */ false,
                /* requiresSatellite = */ false,
                /* requiresCell = */ false,
                /* hasMonetaryCost = */ false,
                /* supportsAltitude = */ true,
                /* supportsSpeed = */ true,
                /* supportsBearing = */ true,
                /* powerRequirement = */ providerPowerRequirement(),
                /* accuracy = */ providerAccuracy(),
            )
            locationManager.setTestProviderEnabled(provider, true)
        }
        started = true
    }

    fun setLocation(lat: Double, lon: Double, accuracyMeters: Float = 5f) {
        if (!started) return
        val now = System.currentTimeMillis()
        val elapsed = SystemClock.elapsedRealtimeNanos()
        providers.forEach { provider ->
            val location = Location(provider).apply {
                latitude = lat
                longitude = lon
                altitude = 0.0
                accuracy = accuracyMeters
                bearing = 0f
                speed = 0f
                time = now
                elapsedRealtimeNanos = elapsed
            }
            locationManager.setTestProviderLocation(provider, location)
        }
    }

    fun stop() {
        if (!started) return
        providers.forEach { provider ->
            runCatching {
                locationManager.setTestProviderEnabled(provider, false)
                locationManager.removeTestProvider(provider)
            }
        }
        started = false
    }

    private fun providerPowerRequirement(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) ProviderProperties.POWER_USAGE_LOW else 1

    private fun providerAccuracy(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) ProviderProperties.ACCURACY_FINE else 1
}
