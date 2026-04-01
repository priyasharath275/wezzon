package com.umn.wezzon.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.google.android.gms.maps.model.LatLng
import com.umn.wezzon.data.CarOverlayConfig
import com.umn.wezzon.data.ChargerOverlayConfig
import com.umn.wezzon.data.Data
import com.umn.wezzon.data.PaymentCardsRepository
import com.umn.wezzon.data.UserPrefsRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class BoundaryAreaUi(
    val id: String,
    val name: String,
    val polygonPoints: List<LatLng>,
    val markerPosition: LatLng,
    val availableChargers: Int,
    val defaultMapImageName: String?,
    val levels: List<ParkingLevelUi> = emptyList(),
    val address: String
) {
    val requiresLevelSelection: Boolean
        get() = levels.isNotEmpty()

    fun level(levelId: String?): ParkingLevelUi? =
        levelId?.let { wantedLevelId ->
            levels.firstOrNull { it.id == wantedLevelId }
        }

    fun resolveMapImageName(levelId: String?): String? =
        level(levelId)?.mapImageName ?: defaultMapImageName
}

data class ParkingLevelUi(
    val id: String,
    val label: String,
    val mapImageName: String,
    val carOverlayConfig: CarOverlayConfig? = null,
    val chargerOverlayConfig: ChargerOverlayConfig? = null
)

data class ReservationState(
    val secondsRemaining: Int,
    val levelId: String? = null
)

data class HereModeState(
    val areaId: String,
    val levelId: String? = null
)

private const val RESERVATION_DURATION_SECONDS = 15 * 60

data class HomeUiState(
    val latitude: Double = 44.9778,
    val longitude: Double = -93.2650,
    val zoom: Float = 12f,
    val areas: List<BoundaryAreaUi> = emptyList(),
    val userLocation: LatLng? = null,
    val userBearing: Float = 0f,
    val carScale: Float = 1f,
    val selectedArea: BoundaryAreaUi? = null,
    val levelSelections: Map<String, String?> = emptyMap(),
    val reservations: Map<String, ReservationState> = emptyMap(),
    val hereMode: HereModeState? = null,
    val carOverlayConfigs: Map<String, CarOverlayConfig> = emptyMap(),
    val chargerOverlayConfigs: Map<String, ChargerOverlayConfig> = emptyMap()
)

sealed interface HomeUiAction {
    object OpenLoginDrawer : HomeUiAction
    object NavigateToPayment : HomeUiAction
}

class HomeViewModel(
    private val userRepo: UserPrefsRepository,
    private val paymentRepo: PaymentCardsRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(createInitialState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private val reservationJobs = mutableMapOf<String, Job>()

    private val _toastEvents = MutableStateFlow<String?>(null)
    val toastEvents: StateFlow<String?> = _toastEvents.asStateFlow()

    private val _uiActions = MutableSharedFlow<HomeUiAction>(extraBufferCapacity = 1)
    val uiActions: SharedFlow<HomeUiAction> = _uiActions.asSharedFlow()

    fun onHereClicked(areaId: String) {
        val current = _uiState.value
        val levelId = current.reservations[areaId]?.levelId ?: current.levelSelections[areaId]
        _uiState.value = current.copy(hereMode = HereModeState(areaId = areaId, levelId = levelId))
    }

    fun onHereClosed() {
        val current = _uiState.value
        _uiState.value = current.copy(hereMode = null)
    }

    fun updateCarOverlayConfig(areaId: String, config: CarOverlayConfig) {
        val current = _uiState.value
        _uiState.value = current.copy(
            carOverlayConfigs = current.carOverlayConfigs + (areaId to config)
        )
    }


    private fun createInitialState(): HomeUiState {
        val areas = Data.boundaryAreas

        val uiAreas: List<BoundaryAreaUi> = areas.mapNotNull { area ->
            if (area.points.isEmpty()) return@mapNotNull null
            val centroid = computeCentroid(area.points)

            BoundaryAreaUi(
                id = area.id,
                name = area.name,
                polygonPoints = area.points,
                markerPosition = centroid,
                availableChargers = area.availableChargers,
                defaultMapImageName = area.defaultMapImageName,
                levels = area.levels.map { level ->
                    ParkingLevelUi(
                        id = level.id,
                        label = level.label,
                        mapImageName = level.mapImageName,
                        carOverlayConfig = level.carOverlayConfig,
                        chargerOverlayConfig = level.chargerOverlayConfig
                    )
                },
                address = area.address
            )
        }

        val overlayConfigs = Data.carOverlayDefaults
        val chargerConfigs = Data.chargerOverlayDefaults

        return if (uiAreas.isNotEmpty()) {
            val first = uiAreas.first().markerPosition
            val initialZoom = 17f
            HomeUiState(
                latitude = first.latitude,
                longitude = first.longitude,
                zoom = initialZoom,
                areas = uiAreas,
                carScale = deriveCarScale(initialZoom),
                carOverlayConfigs = overlayConfigs,
                chargerOverlayConfigs = chargerConfigs
            )
        } else {
            val initialZoom = 12f
            HomeUiState(
                zoom = initialZoom,
                carScale = deriveCarScale(initialZoom),
                carOverlayConfigs = Data.carOverlayDefaults,
                chargerOverlayConfigs = Data.chargerOverlayDefaults
            )
        }
    }

    fun updateChargerOverlayConfig(areaId: String, config: ChargerOverlayConfig) {
        val current = _uiState.value
        _uiState.value = current.copy(
            chargerOverlayConfigs = current.chargerOverlayConfigs + (areaId to config)
        )
    }

    fun onLevelSelected(areaId: String, levelId: String?) {
        val current = _uiState.value
        _uiState.value = current.copy(
            levelSelections = current.levelSelections + (areaId to levelId)
        )
    }

    fun updateLocation(lat: Double, lng: Double, zoom: Float? = null) {
        val current = _uiState.value
        val newZoom = zoom ?: current.zoom
        _uiState.value = current.copy(
            latitude = lat,
            longitude = lng,
            zoom = newZoom,
            userLocation = LatLng(lat, lng),
            carScale = deriveCarScale(newZoom)
        )
    }

    fun updateBearing(bearing: Float) {
        _uiState.value = _uiState.value.copy(userBearing = bearing)
    }

    fun onCameraZoomChanged(zoom: Float) {
        val current = _uiState.value
        val newScale = deriveCarScale(zoom)
        if (zoom == current.zoom && newScale == current.carScale) return
        _uiState.value = current.copy(zoom = zoom, carScale = newScale)
    }

    fun onAreaSelected(areaId: String) {
        val current = _uiState.value
        val reservedAreaIds = current.reservations.keys
        val hasAnyReservation = reservedAreaIds.isNotEmpty()

        if (hasAnyReservation && !reservedAreaIds.contains(areaId)) {
            _toastEvents.value = "Another parking is already in reservation"
            return
        }

        val currentlySelectedId = current.selectedArea?.id

        val newSelected =
            if (currentlySelectedId == areaId) {
                if (reservedAreaIds.contains(areaId)) current.selectedArea else null
            } else {
                current.areas.firstOrNull { it.id == areaId }
            }

        _uiState.value = current.copy(selectedArea = newSelected)
    }

    fun clearSelection() {
        val current = _uiState.value
        val selectedId = current.selectedArea?.id
        if (selectedId != null && !current.reservations.containsKey(selectedId)) {
            _uiState.value = current.copy(selectedArea = null)
        }
    }

    /**
     * ✅ Requirement #1 (no hardcoding):
     * Reserve click checks:
     * - not logged in → open left drawer + toast
     * - logged in but no cards → navigate to Payment page
     * - else → start reservation
     *
     * Cancel is always allowed if already reserved.
     */
    fun onReserveClicked(areaId: String) {
        val current = _uiState.value
        val isCurrentlyReserved = current.reservations.containsKey(areaId)
        val area = current.areas.firstOrNull { it.id == areaId }
        val selectedLevelId = current.levelSelections[areaId]

        if (isCurrentlyReserved) {
            cancelReservation(areaId)
            return
        }

        if (area?.requiresLevelSelection == true && area.level(selectedLevelId) == null) {
            _toastEvents.value = "Choose a level first"
            return
        }

        viewModelScope.launch {
            val loggedIn = userRepo.userPrefs.first().isLoggedIn
            if (!loggedIn) {
                _toastEvents.value = "You need to login first"
                _uiActions.tryEmit(HomeUiAction.OpenLoginDrawer)
                return@launch
            }

            val hasAtLeastOneCard = paymentRepo.cards.first().isNotEmpty()
            if (!hasAtLeastOneCard) {
                _toastEvents.value = "Add a card in Payment first"
                _uiActions.tryEmit(HomeUiAction.NavigateToPayment)
                return@launch
            }

            startReservation(areaId, selectedLevelId)
        }
    }

    private fun cancelReservation(areaId: String) {
        val current = _uiState.value

        reservationJobs[areaId]?.cancel()
        reservationJobs.remove(areaId)

        val newReservations = current.reservations - areaId
        val newSelected =
            if (current.selectedArea?.id == areaId) null else current.selectedArea

        _uiState.value = current.copy(
            reservations = newReservations,
            selectedArea = newSelected
        )
    }

    private fun startReservation(areaId: String, levelId: String?) {
        val snapshot = _uiState.value

        reservationJobs[areaId]?.cancel()

        val totalSeconds = RESERVATION_DURATION_SECONDS
        _uiState.value = snapshot.copy(
            reservations = snapshot.reservations + (
                areaId to ReservationState(
                    secondsRemaining = totalSeconds,
                    levelId = levelId
                )
            ),
            levelSelections = snapshot.levelSelections + (areaId to levelId)
        )

        reservationJobs[areaId] = viewModelScope.launch {
            var remaining = totalSeconds

            while (remaining > 0 && isActive) {
                delay(1_000L)
                remaining--

                val s = _uiState.value
                if (!s.reservations.containsKey(areaId)) break

                val existing = s.reservations[areaId] ?: continue
                val updated = s.reservations.toMutableMap()
                updated[areaId] = existing.copy(secondsRemaining = remaining)

                _uiState.value = s.copy(reservations = updated)
            }

            if (remaining <= 0 && isActive) {
                val s = _uiState.value
                val updatedReservations = s.reservations - areaId
                _uiState.value = s.copy(reservations = updatedReservations)

                val areaName = s.areas.firstOrNull { it.id == areaId }?.name ?: "this spot"
                _toastEvents.value = "Reservation for $areaName expired"
            }

            reservationJobs.remove(areaId)
        }
    }

    fun onToastShown() {
        _toastEvents.value = null
    }

    fun clearReservationAfterHere(areaId: String, keepSelection: Boolean = true) {
        val current = _uiState.value

        // stop timer job
        reservationJobs[areaId]?.cancel()
        reservationJobs.remove(areaId)

        // if no reservation, nothing to do
        if (!current.reservations.containsKey(areaId)) return

        val newReservations = current.reservations - areaId

        // keepSelection=true => user returns to sheet and can tap "Reserve" again immediately
        val newSelected =
            if (!keepSelection && current.selectedArea?.id == areaId) null
            else current.selectedArea

        _uiState.value = current.copy(
            reservations = newReservations,
            selectedArea = newSelected
        )
    }


    private fun computeCentroid(points: List<LatLng>): LatLng {
        var latSum = 0.0
        var lngSum = 0.0
        for (p in points) {
            latSum += p.latitude
            lngSum += p.longitude
        }
        return LatLng(latSum / points.size, lngSum / points.size)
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
        reservationJobs.values.forEach { it.cancel() }
        reservationJobs.clear()
    }
}

class HomeViewModelFactory(
    private val userRepo: UserPrefsRepository,
    private val paymentRepo: PaymentCardsRepository
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(HomeViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return HomeViewModel(userRepo, paymentRepo) as T
        }
        error("Unknown ViewModel class")
    }
}
