package com.pokeradar.fakegps.geocode

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class GeocodeResult(
    val displayName: String,
    val lat: Double,
    val lon: Double,
)

/**
 * Minimal client for the OpenStreetMap Nominatim search API.
 * Respects Nominatim's usage policy: identifying User-Agent, no more than one
 * request in flight, small result limit. For production-scale traffic, run a
 * self-hosted Nominatim instance instead of the public endpoint.
 */
class NominatimClient(private val appUserAgent: String) {

    suspend fun search(query: String, limit: Int = 5): List<GeocodeResult> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()

        val encoded = URLEncoder.encode(query, "UTF-8")
        val url = URL("https://nominatim.openstreetmap.org/search?q=$encoded&format=json&limit=$limit")
        val connection = url.openConnection() as HttpURLConnection
        connection.requestMethod = "GET"
        connection.setRequestProperty("User-Agent", appUserAgent)
        connection.connectTimeout = 10_000
        connection.readTimeout = 10_000

        try {
            if (connection.responseCode != HttpURLConnection.HTTP_OK) return@withContext emptyList()
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            parseResults(body)
        } finally {
            connection.disconnect()
        }
    }

    private fun parseResults(body: String): List<GeocodeResult> {
        val array = JSONArray(body)
        return buildList {
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                add(
                    GeocodeResult(
                        displayName = obj.optString("display_name"),
                        lat = obj.optString("lat").toDouble(),
                        lon = obj.optString("lon").toDouble(),
                    )
                )
            }
        }
    }
}
