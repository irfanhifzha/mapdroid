package com.example.mapdroid

import android.app.Application
import org.maplibre.android.MapLibre
import org.maplibre.android.WellKnownTileServer

class MapdroidApp : Application() {

    override fun onCreate() {
        super.onCreate()
        // Required before a MapView is instantiated. The default demotiles style needs no API key.
        MapLibre.getInstance(this, null, WellKnownTileServer.MapLibre)
    }
}
