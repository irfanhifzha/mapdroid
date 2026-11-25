package com.example.mapdroid.map

import android.content.Context
import com.example.mapdroid.BuildConfig
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.Point

/**
 * Owns the native [MapView] and everything that talks to [MapLibreMap].
 *
 * The instance lives in [com.example.mapdroid.MainViewModel] so rotation reuses the same
 * GL surface instead of rebuilding the renderer.
 */
class MapController(context: Context) {

    val mapView: MapView = MapView(context)

    private var map: MapLibreMap? = null
    private var style: Style? = null
    private var pendingLocation: LatLng? = null

    var onStyleLoaded: () -> Unit = {}
    var onLoadError: (String) -> Unit = {}
    var onUserGesture: () -> Unit = {}

    init {
        mapView.onCreate(null)
        mapView.addOnDidFailLoadingMapListener { error -> onLoadError(error) }
        mapView.getMapAsync { readyMap ->
            map = readyMap
            readyMap.uiSettings.apply {
                isCompassEnabled = true
                isRotateGesturesEnabled = true
                isTiltGesturesEnabled = true
                isZoomGesturesEnabled = true
                isScrollGesturesEnabled = true
                // Required by the MapLibre/OSM licences.
                isAttributionEnabled = true
                isLogoEnabled = true
            }
            readyMap.addOnCameraMoveStartedListener { reason ->
                if (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) {
                    onUserGesture()
                }
            }
            loadStyle()
        }
    }

    fun loadStyle() {
        val map = map ?: return
        style = null
        map.setStyle(Style.Builder().fromUri(BuildConfig.MAP_STYLE_URL)) { loadedStyle ->
            style = loadedStyle
            installLocationLayer(loadedStyle)
            pendingLocation?.let { drawLocation(loadedStyle, it) }
            onStyleLoaded()
        }
    }

    fun updateLocationDot(location: LatLng) {
        pendingLocation = location
        style?.let { drawLocation(it, location) }
    }

    fun zoomIn() {
        map?.animateCamera(CameraUpdateFactory.zoomIn())
    }

    fun zoomOut() {
        map?.animateCamera(CameraUpdateFactory.zoomOut())
    }

    fun resetNorth() {
        val map = map ?: return
        val position = CameraPosition.Builder(map.cameraPosition)
            .bearing(0.0)
            .tilt(0.0)
            .build()
        map.animateCamera(CameraUpdateFactory.newCameraPosition(position), ANIMATION_MS)
    }

    fun focusOn(location: LatLng) {
        val position = CameraPosition.Builder()
            .target(location)
            .zoom(15.0)
            .bearing(0.0)
            .tilt(0.0)
            .build()
        map?.animateCamera(CameraUpdateFactory.newCameraPosition(position), 800)
    }

    fun follow(location: LatLng) {
        val map = map ?: return
        val position = CameraPosition.Builder(map.cameraPosition).target(location).build()
        map.animateCamera(CameraUpdateFactory.newCameraPosition(position), 600)
    }

    fun onStart() = mapView.onStart()

    fun onResume() = mapView.onResume()

    fun onPause() = mapView.onPause()

    fun onStop() = mapView.onStop()

    fun onLowMemory() = mapView.onLowMemory()

    fun onDestroy() = mapView.onDestroy()

    private fun installLocationLayer(style: Style) {
        if (style.getSource(SOURCE_ID) == null) {
            style.addSource(GeoJsonSource(SOURCE_ID))
        }
        if (style.getLayer(LAYER_ID) == null) {
            style.addLayer(
                CircleLayer(LAYER_ID, SOURCE_ID).withProperties(
                    PropertyFactory.circleRadius(7f),
                    PropertyFactory.circleColor(DOT_COLOR),
                    PropertyFactory.circleStrokeWidth(2f),
                    PropertyFactory.circleStrokeColor("#FFFFFF"),
                ),
            )
        }
    }

    private fun drawLocation(style: Style, location: LatLng) {
        val source = style.getSource(SOURCE_ID) as? GeoJsonSource ?: return
        source.setGeoJson(
            Feature.fromGeometry(Point.fromLngLat(location.longitude, location.latitude)),
        )
    }

    private companion object {
        const val SOURCE_ID = "user-location"
        const val LAYER_ID = "user-location-dot"
        const val DOT_COLOR = "#1E88E5"
        const val ANIMATION_MS = 400
    }
}
