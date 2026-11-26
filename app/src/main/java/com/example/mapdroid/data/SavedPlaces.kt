package com.example.mapdroid.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import org.maplibre.android.geometry.LatLng

/**
 * A pin on the map. [saved] is false for the temporary pin created by a long press.
 */
data class MapPin(
    val id: Long,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val saved: Boolean,
) {
    val latLng: LatLng get() = LatLng(latitude, longitude)
}

/**
 * Persists saved places in SharedPreferences as a small JSON array.
 * SharedPreferences is enough here: the list is user-sized and only read at startup.
 */
class SavedPlacesStore(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): List<MapPin> {
        val raw = prefs.getString(KEY_PLACES, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.getJSONObject(index)
                    add(
                        MapPin(
                            id = item.getLong("id"),
                            name = item.getString("name"),
                            latitude = item.getDouble("latitude"),
                            longitude = item.getDouble("longitude"),
                            saved = true,
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun save(places: List<MapPin>) {
        val array = JSONArray()
        places.filter { it.saved }.forEach { pin ->
            array.put(
                JSONObject().apply {
                    put("id", pin.id)
                    put("name", pin.name)
                    put("latitude", pin.latitude)
                    put("longitude", pin.longitude)
                },
            )
        }
        prefs.edit().putString(KEY_PLACES, array.toString()).apply()
    }

    private companion object {
        const val PREFS_NAME = "saved_places"
        const val KEY_PLACES = "places"
    }
}
