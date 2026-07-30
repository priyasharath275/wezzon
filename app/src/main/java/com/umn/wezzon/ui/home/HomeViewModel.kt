package com.umn.wezzon.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.android.gms.maps.model.LatLng
import com.umn.wezzon.data.BsmReporter
import com.umn.wezzon.data.BsmSample
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * UI state for the plain map screen: just the camera position/zoom
 * and the device's live GPS location + heading, used to place the
 * car icon on the map.
 */
data class HomeUiState(
    val latitude: Double = 44.9778,   // initial camera center (Minneapolis)
    val longitude: Double = -93.2650,
    val zoom: Float = 12f,
    val userLocation: LatLng? = null,
    val userBearing: Float = 0f,
    val userSpeedMps: Float = 0f,     // raw GPS speed, meters/second
    val carScale: Float = 1f
)

class HomeViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    // ---------- BSM (Basic Safety Message) uplink, fixed 10Hz cadence ----------
    private val bsmReporter = BsmReporter()

    // Latest known sample, read by the 10Hz loop on every tick regardless
    // of whether a new GPS fix has arrived since the last tick.
    @Volatile private var latestBsmSample: BsmSample? = null

    init {
        bsmReporter.start(viewModelScope) { latestBsmSample }
    }

    /**
     * Called on every GPS fix with the raw location fields the BSM needs.
     * [gpsHeadingDeg] is the GPS course-over-ground if the fix has one;
     * when absent, falls back to the live compass bearing already tracked
     * in [uiState] (never a stale snapshot, since this reads the current
     * StateFlow value at call time).
     */
    fun reportBsmSample(
        lat: Double,
        lon: Double,
        speedMps: Float,
        gpsHeadingDeg: Float?,
        elevM: Double?,
        accuracyM: Float?
    ) {
        latestBsmSample = BsmSample(
            lat = lat,
            lon = lon,
            speedMps = speedMps,
            headingDeg = gpsHeadingDeg ?: _uiState.value.userBearing,
            elevM = elevM,
            accuracyM = accuracyM
        )
    }

    /**
     * Called on every GPS fix. Updates the marker position, speed and,
     * optionally, the camera zoom (e.g. on the first fix).
     */
    fun updateLocation(
        lat: Double,
        lng: Double,
        zoom: Float? = null,
        speedMps: Float? = null
    ) {
        val current = _uiState.value
        val newZoom = zoom ?: current.zoom
        _uiState.value = current.copy(
            latitude = lat,
            longitude = lng,
            zoom = newZoom,
            userLocation = LatLng(lat, lng),
            carScale = deriveCarScale(newZoom),
            userSpeedMps = speedMps ?: current.userSpeedMps
        )
    }

    /** Called from the compass sensor to rotate the car icon. */
    fun updateBearing(bearing: Float) {
        _uiState.value = _uiState.value.copy(userBearing = bearing)
    }

    /** Keep the car icon a sensible size as the user zooms in/out. */
    fun onCameraZoomChanged(zoom: Float) {
        val current = _uiState.value
        val newScale = deriveCarScale(zoom)
        if (zoom == current.zoom && newScale == current.carScale) return
        _uiState.value = current.copy(zoom = zoom, carScale = newScale)
    }

    private fun deriveCarScale(zoom: Float): Float =
        when {
            zoom >= 18f -> 0.8f
            zoom >= 16f -> 0.6f
            zoom >= 14f -> 0.4f
            else -> 0.3f
        }

    override fun onCleared() {
        super.onCleared()
        bsmReporter.stop()
    }
}