package com.example.mapdroid.ui

import org.maplibre.android.geometry.LatLng

/**
 * The whole screen state. One object, one collection point in Compose.
 */
data class MapUiState(
    val isLoading: Boolean = true,
    val isLocating: Boolean = false,
    val isFollowingUser: Boolean = false,
    val hasLocationPermission: Boolean = false,
    val lastKnownLocation: LatLng? = null,
    val error: String? = null,
    /** One-shot message shown in a snackbar, cleared by [MainViewModel.consumeMessage]. */
    val message: String? = null,
    val showSettingsAction: Boolean = false,
)
