package com.example.mapdroid.map

import android.content.Context
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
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
 * Talks to [MapLibreMap] on behalf of the UI.
 *
 * The [MapView] itself is owned by Compose so it holds an Activity context (MapLibre's
 * attribution dialog cannot be opened from an application context) and is recreated with
 * the Activity. State that must outlive a rotation lives in [com.example.mapdroid.MainViewModel].
 */
class MapController(private val appContext: Context) {

    private var mapView: MapView? = null
    private var map: MapLibreMap? = null
    private var style: Style? = null
    private var pendingLocation: LatLng? = null

    var onStyleLoaded: () -> Unit = {}
    var onLoadError: (String) -> Unit = {}
    var onUserGesture: () -> Unit = {}

    /** Wires a freshly created [MapView] to this controller. Safe to call again after rotation. */
    fun attach(view: MapView) {
        if (mapView === view) return
        mapView = view
        map = null
        style = null

        view.onCreate(null)
        view.addOnDidFailLoadingMapListener { error -> onLoadError(error) }
        view.getMapAsync { readyMap ->
            if (mapView !== view) return@getMapAsync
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
                applyChromeMargins(view)
            }
            readyMap.addOnCameraMoveStartedListener { reason ->
                if (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) {
                    onUserGesture()
                }
            }
            loadStyle()
        }
    }

    /** Releases the [MapView]. Called from Compose when the view leaves the composition. */
    fun detach(view: MapView) {
        view.onDestroy()
        if (mapView === view) {
            mapView = null
            map = null
            style = null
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

    fun onStart() {
        mapView?.onStart()
    }

    fun onResume() {
        mapView?.onResume()
    }

    fun onPause() {
        mapView?.onPause()
    }

    fun onStop() {
        mapView?.onStop()
    }

    fun onLowMemory() {
        mapView?.onLowMemory()
    }

    /**
     * Keeps the MapLibre logo and attribution icon clear of the navigation bar and of the
     * rounded display corners on phones with gesture navigation.
     */
    private fun applyChromeMargins(view: MapView) {
        val uiSettings = map?.uiSettings ?: return
        val density = view.resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()

        val navigationBar = ViewCompat.getRootWindowInsets(view)
            ?.getInsets(WindowInsetsCompat.Type.systemBars())
            ?.bottom ?: 0
        val bottom = navigationBar + dp(10)
        uiSettings.setLogoMargins(dp(12), 0, 0, bottom)
        // Sits just right of the wordmark instead of on top of it.
        uiSettings.setAttributionMargins(dp(96), 0, 0, bottom)
    }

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
