package com.umn.wezzon.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.android.gms.maps.model.LatLng
import com.umn.wezzon.data.BsmReporter
import com.umn.wezzon.data.BsmSample
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * A live snapshot of another vehicle's position, from the server's
 * broadcast of its BSM stream. Keyed by sourceId in [HomeUiState.otherVehicles].
 */
data class OtherVehicle(
    val sourceId: String,
    val userId: String?,
    val lat: Double,
    val lon: Double,
    val headingDeg: Double?,
    val speedMps: Double?,
    // Wall-clock time this entry was last updated. Used to detect and
    // remove vehicles that have stopped sending (e.g. destroyed in CARLA,
    // or a phone that disconnected) — without this, a vehicle's last
    // known position would stay on the map forever.
    val lastUpdatedAtMs: Long
)

/**
 * UI state for the plain map screen: the camera position/zoom, the
 * device's live GPS location + heading (used to place the car icon),
 * and the live uplink/downlink status panel — "sent*" fields reflect the
 * exact payload just transmitted (updated the instant it's sent, no
 * network wait), "received*" fields reflect what the server echoed back
 * for it (updated the instant that arrives). Showing both side by side
 * makes any gap between uplink and downlink immediately visible.
 */
data class HomeUiState(
    val latitude: Double = 44.9778,   // initial camera center (Minneapolis)
    val longitude: Double = -93.2650,
    val zoom: Float = 12f,
    val userLocation: LatLng? = null,
    val userBearing: Float = 0f,
    val userSpeedMps: Float = 0f,     // raw GPS speed, meters/second
    val carScale: Float = 1f,

    // ---- Uplink (exactly what was just sent) ----
    val sentMsgCnt: Long? = null,
    val sentUserId: String? = null,
    val sentLat: Double? = null,
    val sentLon: Double? = null,
    val sentHeadingDeg: Double? = null,
    val sentSpeedMps: Double? = null,

    // ---- Downlink (what the server echoed back, for THIS device only) ----
    val receivedMsgCnt: Long? = null,
    val receivedUserId: String? = null,
    val receivedLat: Double? = null,
    val receivedLon: Double? = null,
    val receivedHeadingDeg: Double? = null,
    val receivedSpeedMps: Double? = null,

    // ---- Every OTHER vehicle currently broadcasting, keyed by sourceId ----
    val otherVehicles: Map<String, OtherVehicle> = emptyMap()
)

class HomeViewModel : ViewModel() {

    companion object {
        // How often to check for stale other-vehicle entries.
        private const val STALE_CHECK_INTERVAL_MS = 1000L
        // A vehicle with no update in this long is considered gone (real
        // updates arrive every ~100ms at 10Hz, so this is a generous
        // multiple of that to absorb normal network jitter without
        // flickering vehicles on/off during brief hiccups).
        private const val STALE_VEHICLE_TIMEOUT_MS = 3000L
    }

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    // ---------- BSM (Basic Safety Message) uplink, fixed 10Hz cadence ----------
    private val bsmReporter = BsmReporter()

    // Latest known sample, read by the 10Hz loop on every tick regardless
    // of whether a new GPS fix has arrived since the last tick.
    @Volatile private var latestBsmSample: BsmSample? = null

    // Persisted per-device UUID; set once DataStore has loaded it (see
    // DeviceIdentity.getOrCreate, called from HomeScreen since it needs
    // a Context this plain ViewModel doesn't have).
    @Volatile private var deviceUserId: String? = null

    init {
        bsmReporter.start(
            scope = viewModelScope,
            sample = { latestBsmSample },
            userId = { deviceUserId },
            liveHeading = { _uiState.value.userBearing }
        )

        // Uplink: reflect the exact payload the instant it's transmitted.
        viewModelScope.launch {
            bsmReporter.sentUpdates.collect { s ->
                _uiState.value = _uiState.value.copy(
                    sentMsgCnt = s.msgCnt,
                    sentUserId = s.userId,
                    sentLat = s.lat,
                    sentLon = s.lon,
                    sentHeadingDeg = s.headingDeg,
                    sentSpeedMps = s.speedMps
                )
            }
        }

        // Downlink: reflect the server's round-trip echo the instant it arrives.
        // Frames from OUR OWN sourceId are the DN status-panel row (as
        // before); frames from any OTHER sourceId are a different vehicle's
        // broadcast position — those update otherVehicles instead, so the
        // map can render a marker for every vehicle currently connected.
        viewModelScope.launch {
            bsmReporter.receivedUpdates.collect { r ->
                if (r.sourceId == null || r.sourceId == bsmReporter.mySourceId) {
                    _uiState.value = _uiState.value.copy(
                        receivedMsgCnt = r.msgCnt,
                        receivedUserId = r.userId,
                        receivedLat = r.lat,
                        receivedLon = r.lon,
                        receivedHeadingDeg = r.headingDeg,
                        receivedSpeedMps = r.speedMps
                    )
                } else if (r.lat != null && r.lon != null) {
                    val updated = _uiState.value.otherVehicles.toMutableMap()
                    updated[r.sourceId] = OtherVehicle(
                        sourceId = r.sourceId,
                        userId = r.userId,
                        lat = r.lat,
                        lon = r.lon,
                        headingDeg = r.headingDeg,
                        speedMps = r.speedMps,
                        lastUpdatedAtMs = System.currentTimeMillis()
                    )
                    _uiState.value = _uiState.value.copy(otherVehicles = updated)
                }
            }
        }

        // Periodic staleness sweep: any other vehicle that hasn't sent an
        // update in a while (destroyed in CARLA, disconnected phone, etc.)
        // gets removed from the map — otherwise its last known position
        // would sit there forever with no further updates ever arriving.
        viewModelScope.launch {
            while (true) {
                kotlinx.coroutines.delay(STALE_CHECK_INTERVAL_MS)
                val now = System.currentTimeMillis()
                val current = _uiState.value.otherVehicles
                val fresh = current.filterValues { now - it.lastUpdatedAtMs <= STALE_VEHICLE_TIMEOUT_MS }
                if (fresh.size != current.size) {
                    _uiState.value = _uiState.value.copy(otherVehicles = fresh)
                }
            }
        }

        // Connection status: as soon as the socket isn't actually open
        // (connecting, failed, or closed), clear the displayed downlink
        // values back to null/"--". Without this, the panel would keep
        // showing the last-received values indefinitely even while
        // genuinely disconnected — those are stale, not live.
        viewModelScope.launch {
            bsmReporter.connectionStatus.collect { s ->
                if (s != "open") {
                    _uiState.value = _uiState.value.copy(
                        receivedMsgCnt = null,
                        receivedUserId = null,
                        receivedLat = null,
                        receivedLon = null,
                        receivedHeadingDeg = null,
                        receivedSpeedMps = null
                    )
                }
            }
        }
    }

    /** Called once, from HomeScreen, after the persisted device UUID loads. */
    fun setDeviceUserId(id: String) {
        deviceUserId = id
    }

    /**
     * Called on every GPS fix with the raw location fields the BSM needs.
     * [gpsHeadingDeg] is the GPS course-over-ground if the fix has one,
     * kept as-is (null otherwise) — deliberately NOT falling back to
     * compass here, since that would bake in a snapshot that then goes
     * stale for every 10Hz tick until the next GPS fix. Instead, the
     * live compass fallback is polled fresh on every send-loop tick (see
     * [BsmReporter.start]'s liveHeading parameter, wired up where this
     * ViewModel starts it).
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
            headingDeg = gpsHeadingDeg,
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