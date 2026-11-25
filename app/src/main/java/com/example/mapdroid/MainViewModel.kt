package com.example.mapdroid

import android.annotation.SuppressLint
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.example.mapdroid.location.LocationProvider
import com.example.mapdroid.map.MapController
import com.example.mapdroid.ui.MapUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.maplibre.android.geometry.LatLng

class MainViewModel(application: Application) : AndroidViewModel(application) {

    val mapController = MapController(application)
    private val locationProvider = LocationProvider(application)

    private val _uiState = MutableStateFlow(MapUiState())
    val uiState: StateFlow<MapUiState> = _uiState.asStateFlow()

    private var followingUser = false

    init {
        mapController.onStyleLoaded = {
            _uiState.update { it.copy(isLoading = false, error = null) }
        }
        mapController.onLoadError = { message ->
            _uiState.update {
                it.copy(
                    isLoading = false,
                    error = message.ifBlank { "The map could not be loaded." },
                )
            }
        }
        mapController.onUserGesture = { stopFollowingUser() }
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
                message = if (granted) null else "Location permission was denied.",
            )
        }
        if (granted) locate()
    }

    @SuppressLint("MissingPermission")
    fun locate() {
        if (!locationProvider.hasLocationPermission()) {
            _uiState.update {
                it.copy(
                    message = "Location permission is needed to show your position.",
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
                        message = "Could not get your location. Check that location is turned on.",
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

    override fun onCleared() {
        locationProvider.stopUpdates()
        mapController.onDestroy()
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
