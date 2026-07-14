package com.pokeradar.fakegps.util

import kotlin.math.cos
import kotlin.math.PI

/** Helpers for small-scale geographic offsets (equirectangular approximation). */
object GeoMath {

    private const val EARTH_RADIUS_METERS = 6_371_000.0

    /**
     * Returns a new [lat, lon] pair offset from ([lat], [lon]) by ([dxMeters], [dyMeters]),
     * where +x is east and +y is north. Accurate enough for joystick-scale movements
     * (a few hundred meters at most).
     */
    fun offset(lat: Double, lon: Double, dxMeters: Double, dyMeters: Double): DoubleArray {
        val latRad = lat * PI / 180.0
        val deltaLat = (dyMeters / EARTH_RADIUS_METERS) * (180.0 / PI)
        val deltaLon = (dxMeters / (EARTH_RADIUS_METERS * cos(latRad))) * (180.0 / PI)
        return doubleArrayOf(lat + deltaLat, lon + deltaLon)
    }
}
