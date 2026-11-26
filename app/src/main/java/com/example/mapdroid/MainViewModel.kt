package com.example.mapdroid

import android.annotation.SuppressLint
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.example.mapdroid.data.MapPin
import com.example.mapdroid.data.SavedPlacesStore
import com.example.mapdroid.location.LocationProvider
import com.example.mapdroid.map.MapController
import com.example.mapdroid.ui.MapUiState
import com.example.mapdroid.util.NetworkMonitor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.maplibre.android.geometry.LatLng

class MainViewModel(application: Application) : AndroidViewModel(application) {

    val mapController = MapController(application)
    private val locationProvider = LocationProvider(application)
    private val savedPlacesStore = SavedPlacesStore(application)
    private var savedPlaces: List<MapPin> = savedPlacesStore.load()

    private val _uiState = MutableStateFlow(MapUiState(savedPlaces = savedPlaces))
    val uiState: StateFlow<MapUiState> = _uiState.asStateFlow()

    private val networkMonitor = NetworkMonitor(application) { offline ->
        _uiState.update { it.copy(isOffline = offline) }
    }

    private var followingUser = false

    init {
        mapController.onStyleLoaded = {
            _uiState.update { it.copy(isLoading = false, error = null) }
        }
        mapController.onLoadError = { message ->
            _uiState.update {
                it.copy(
                    isLoading = false,
                    error = message.ifBlank { getApplication<Application>().getString(R.string.map_load_failed) },
                )
            }
        }
        mapController.onUserGesture = { stopFollowingUser() }
        mapController.onMapLongPress = { latLng -> dropPin(latLng) }
        mapController.onPlaceTapped = { pinId -> selectPin(pinId) }
        mapController.showPins(savedPlaces, null)
        networkMonitor.start()
        refreshPermission()
    }

    fun refreshPermission() {
        _uiState.update { it.copy(hasLocationPermission = locationProvider.hasLocationPermission()) }
    }

    fun onPermissionResult(granted: Boolean) {
        _uiState.update {
            it.copy(
                hasLocationPermission = granted,
                showSettingsAction = !granted,
                message = if (granted) null else getApplication<Application>().getString(R.string.permission_denied),
            )
        }
        if (granted) locate()
    }

    @SuppressLint("MissingPermission")
    fun locate() {
        if (!locationProvider.hasLocationPermission()) {
            _uiState.update {
                it.copy(
                    message = getApplication<Application>().getString(R.string.permission_needed),
                    showSettingsAction = true,
                )
            }
            return
        }

        _uiState.update { it.copy(isLocating = true) }

        locationProvider.getCurrentLocation(
            onSuccess = { location ->
                val target = LatLng(location.latitude, location.longitude)
                followingUser = true
                mapController.updateLocationDot(target)
                mapController.focusOn(target)
                startFollowingUpdates()
                _uiState.update {
                    it.copy(
                        isLocating = false,
                        isFollowingUser = true,
                        lastKnownLocation = target,
                    )
                }
            },
            onFailure = {
                _uiState.update {
                    it.copy(
                        isLocating = false,
                        message = getApplication<Application>().getString(R.string.location_failed),
                    )
                }
            },
        )
    }

    fun onUserGesture() {
        stopFollowingUser()
    }

    fun retry() {
        _uiState.update { it.copy(isLoading = true, error = null) }
        mapController.loadStyle()
    }

    fun onResume() {
        refreshPermission()
        if (followingUser && locationProvider.hasLocationPermission()) {
            startFollowingUpdates()
        }
    }

    fun onPause() {
        locationProvider.stopUpdates()
    }

    fun consumeMessage() {
        _uiState.update { it.copy(message = null, showSettingsAction = false) }
    }

    fun dropPin(latLng: LatLng) {
        stopFollowingUser()
        val pin = MapPin(
            id = System.currentTimeMillis(),
            name = "",
            latitude = latLng.latitude,
            longitude = latLng.longitude,
            saved = false,
        )
        mapController.showPins(savedPlaces, pin)
        _uiState.update { it.copy(draftPin = pin, selectedPin = pin) }
    }

    fun selectPin(pinId: Long) {
        val pin = _uiState.value.draftPin?.takeIf { it.id == pinId }
            ?: savedPlaces.firstOrNull { it.id == pinId }
            ?: return
        _uiState.update { it.copy(selectedPin = pin) }
    }

    fun showSavedPlace(pinId: Long) {
        val pin = savedPlaces.firstOrNull { it.id == pinId } ?: return
        mapController.focusOn(pin.latLng, zoom = 14.0)
        _uiState.update { it.copy(selectedPin = pin) }
    }

    fun dismissSelectedPin() {
        _uiState.update { it.copy(selectedPin = null, draftPin = null) }
        mapController.showPins(savedPlaces, null)
    }

    fun saveSelectedPin(name: String) {
        val trimmed = name.trim()
        val pin = _uiState.value.selectedPin ?: return
        if (pin.saved || trimmed.isEmpty()) return

        val savedPin = pin.copy(name = trimmed, saved = true)
        savedPlaces = savedPlaces + savedPin
        savedPlacesStore.save(savedPlaces)
        mapController.showPins(savedPlaces, null)
        _uiState.update {
            it.copy(savedPlaces = savedPlaces, draftPin = null, selectedPin = savedPin)
        }
    }

    fun deleteSelectedPin() {
        val pin = _uiState.value.selectedPin ?: return
        if (!pin.saved) return

        savedPlaces = savedPlaces.filterNot { it.id == pin.id }
        savedPlacesStore.save(savedPlaces)
        mapController.showPins(savedPlaces, _uiState.value.draftPin)
        _uiState.update { it.copy(savedPlaces = savedPlaces, selectedPin = null) }
    }

    fun onCoordinatesCopied() {
        _uiState.update {
            it.copy(message = getApplication<Application>().getString(R.string.coordinates_copied))
        }
    }

    override fun onCleared() {
        networkMonitor.stop()
        locationProvider.stopUpdates()
    }

    @SuppressLint("MissingPermission")
    private fun startFollowingUpdates() {
        locationProvider.startUpdates { location ->
            val point = LatLng(location.latitude, location.longitude)
            mapController.updateLocationDot(point)
            if (followingUser) mapController.follow(point)
            _uiState.update { it.copy(lastKnownLocation = point) }
        }
    }

    private fun stopFollowingUser() {
        if (!followingUser) return
        followingUser = false
        locationProvider.stopUpdates()
        _uiState.update { it.copy(isFollowingUser = false) }
    }
}
