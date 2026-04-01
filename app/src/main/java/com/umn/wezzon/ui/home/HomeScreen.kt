package com.umn.wezzon.ui.home

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.Shader
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.Uri
import android.widget.Toast
import androidx.appcompat.content.res.AppCompatResources
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.core.graphics.createBitmap
import androidx.core.graphics.toColorInt
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.android.gms.location.LocationServices
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.MapsInitializer
import com.google.android.gms.maps.MapsInitializer.Renderer
import com.google.android.gms.maps.model.BitmapDescriptor
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapType
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.Polygon
import com.google.maps.android.compose.rememberCameraPositionState
import com.google.maps.android.compose.rememberUpdatedMarkerState
import com.umn.wezzon.R
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.roundToInt
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.Path as ComposePath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import com.umn.wezzon.data.CarOverlayConfig
import com.umn.wezzon.data.Data
import java.util.Locale
import androidx.compose.ui.platform.LocalDensity
import com.umn.wezzon.data.ChargerOverlayConfig
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive


@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    isLoggedIn: Boolean = false,
    hasPaymentMethod: Boolean = false,
    onOpenLoginDrawer: () -> Unit = {},
    onNavigateToPayment: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val toastMessage by viewModel.toastEvents.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // Show Toast for reservation timeout / other messages
    LaunchedEffect(toastMessage) {
        toastMessage?.let { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            viewModel.onToastShown()
        }
    }

    // --- Ensure Maps SDK is initialized before any BitmapDescriptorFactory calls ---
    val appContext = context.applicationContext
    remember(appContext) {
        MapsInitializer.initialize(appContext, Renderer.LATEST, null)
    }

    // Camera state based on ViewModel state
    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(
            LatLng(state.latitude, state.longitude),
            state.zoom
        )
    }

    val fusedLocationClient = remember {
        LocationServices.getFusedLocationProviderClient(context)
    }

    // Local state for current map type (Normal vs Satellite)
    var mapType by remember { mutableStateOf(MapType.NORMAL) }

    // Keep zoom controls but hide the built-in my-location button
    val uiSettings = remember {
        MapUiSettings(
            zoomControlsEnabled = true,
            myLocationButtonEnabled = false
        )
    }

    // Cache marker icons per "availableChargers"
    val pinIconCache = remember { mutableMapOf<Int, BitmapDescriptor>() }

    // --------- DEVICE ORIENTATION (compass) → updates bearing in ViewModel ----------
    val sensorManager = remember {
        context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    }
    val rotationVectorSensor = remember {
        sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    }

    DisposableEffect(rotationVectorSensor) {
        if (rotationVectorSensor == null) {
            onDispose { }
        } else {
            val rotationMatrix = FloatArray(9)
            val orientationAngles = FloatArray(3)

            val listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                    SensorManager.getOrientation(rotationMatrix, orientationAngles)
                    var azimuthDeg =
                        Math.toDegrees(orientationAngles[0].toDouble()).toFloat()
                    if (azimuthDeg < 0f) azimuthDeg += 360f
                    viewModel.updateBearing(azimuthDeg)
                }

                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            }

            sensorManager.registerListener(
                listener,
                rotationVectorSensor,
                SensorManager.SENSOR_DELAY_UI
            )

            onDispose {
                sensorManager.unregisterListener(listener)
            }
        }
    }

    // ---------- LOCAL SHEET STATE (for smooth enter & exit) ----------
    var sheetArea by remember { mutableStateOf<BoundaryAreaUi?>(null) }
    var sheetVisible by remember { mutableStateOf(false) }

    // Drive local sheet state from ViewModel selection
    LaunchedEffect(state.selectedArea) {
        val sel = state.selectedArea
        if (sel != null) {
            sheetArea = sel
            sheetVisible = true
        } else {
            sheetVisible = false
        }
    }

    val isCurrentSelectedReserved: Boolean = state.selectedArea?.let { selected ->
        state.reservations.containsKey(selected.id)
    } ?: false

    Box(modifier = Modifier.fillMaxSize()) {
        // ---------- MAP ----------
        GoogleMap(
            modifier = Modifier.fillMaxSize(),
            cameraPositionState = cameraPositionState,
            properties = MapProperties(
                isMyLocationEnabled = false,
                mapType = mapType
            ),
            uiSettings = uiSettings,
            onMapClick = {
                if (sheetVisible && !isCurrentSelectedReserved) {
                    sheetVisible = false
                    viewModel.clearSelection()
                }
            }
        ) {
            val zoom = cameraPositionState.position.zoom
            LaunchedEffect(zoom) {
                viewModel.onCameraZoomChanged(zoom)
            }

            val carIcon: BitmapDescriptor = remember(state.carScale) {
                bitmapDescriptorFromVector(context, R.drawable.car_icon, state.carScale)
            }

            state.areas.forEach { area ->
                if (area.polygonPoints.isNotEmpty()) {
                    val isSelected = state.selectedArea?.id == area.id

                    Polygon(
                        points = area.polygonPoints,
                        strokeColor = Color.Red,
                        strokeWidth = if (isSelected) 6f else 4f,
                        fillColor = if (isSelected) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                        } else {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                        },
                        clickable = true,
                        onClick = { viewModel.onAreaSelected(area.id) }
                    )

                    val icon = pinIconCache.getOrPut(area.availableChargers) {
                        createChargerPinIcon(
                            context = context,
                            text = area.availableChargers.toString()
                        )
                    }

                    val markerState = rememberUpdatedMarkerState(area.markerPosition)

                    Marker(
                        state = markerState,
                        icon = icon,
                        anchor = Offset(0.5f, 1f),
                        title = area.name,
                        onClick = {
                            viewModel.onAreaSelected(area.id)
                            true
                        }
                    )
                }
            }

            state.userLocation?.let { userLatLng ->
                val userMarkerState = rememberUpdatedMarkerState(userLatLng)

                Marker(
                    state = userMarkerState,
                    icon = carIcon,
                    anchor = Offset(0.5f, 0.5f),
                    rotation = state.userBearing,
                    flat = true,
                    title = "You"
                )
            }
        }

        // ---------- LAYERS BUTTON ----------
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 11.dp, bottom = 150.dp)
                .size(40.dp)
                .shadow(6.dp, CircleShape, clip = true)
                .background(
                    color = MaterialTheme.colorScheme.surface,
                    shape = CircleShape
                )
                .clickable {
                    mapType = if (mapType == MapType.NORMAL) {
                        MapType.SATELLITE
                    } else {
                        MapType.NORMAL
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.Layers,
                contentDescription = "Change map type"
            )
        }

        // ---------- CUSTOM "MY LOCATION" BUTTON ----------
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 11.dp, bottom = 100.dp)
                .size(40.dp)
                .shadow(6.dp, CircleShape, clip = true)
                .background(
                    color = MaterialTheme.colorScheme.surface,
                    shape = CircleShape
                )
                .clickable {
                    val fineGranted = ActivityCompat.checkSelfPermission(
                        context,
                        Manifest.permission.ACCESS_FINE_LOCATION
                    ) == PackageManager.PERMISSION_GRANTED
                    val coarseGranted = ActivityCompat.checkSelfPermission(
                        context,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    ) == PackageManager.PERMISSION_GRANTED

                    if (!fineGranted && !coarseGranted) return@clickable

                    fusedLocationClient.lastLocation.addOnSuccessListener { location ->
                        location ?: return@addOnSuccessListener
                        val latLng = LatLng(location.latitude, location.longitude)

                        scope.launch {
                            cameraPositionState.animate(
                                CameraUpdateFactory.newLatLngZoom(latLng, 16f)
                            )
                            viewModel.updateLocation(
                                lat = location.latitude,
                                lng = location.longitude,
                                zoom = 16f
                            )
                            viewModel.updateBearing(location.bearing)
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.MyLocation,
                contentDescription = "My location"
            )
        }

        // ---------- BOTTOM SHEET ----------
        AnimatedVisibility(
            visible = sheetVisible,
            enter = slideInVertically(
                initialOffsetY = { fullHeight -> fullHeight },
                animationSpec = tween(durationMillis = 350, easing = FastOutSlowInEasing)
            ) + fadeIn(animationSpec = tween(durationMillis = 250)),
            exit = slideOutVertically(
                targetOffsetY = { fullHeight -> fullHeight },
                animationSpec = tween(durationMillis = 350, easing = FastOutSlowInEasing)
            ) + fadeOut(animationSpec = tween(durationMillis = 200)),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            val s = sheetArea

            var sheetHeightPx by remember { mutableIntStateOf(0) }
            val dragOffset = remember { Animatable(0f) }

            if (s != null) {
                val reservationForArea = state.reservations[s.id]
                val isReservedForThisArea = reservationForArea != null
                val selectedLevelId = reservationForArea?.levelId ?: state.levelSelections[s.id]
                val selectedLevel = s.level(selectedLevelId)
                val selectedMapImageName = s.resolveMapImageName(selectedLevelId)
                val mapAssets = rememberParkingMapAssets(selectedMapImageName)
                val reserveButtonText = if (isReservedForThisArea) "Cancel" else "Reserve"
                val isReserveEnabled =
                    isReservedForThisArea || !s.requiresLevelSelection || selectedLevel != null
                val secondsRemaining = reservationForArea?.secondsRemaining ?: 0
                val timerText = if (isReservedForThisArea) {
                    val minutes = secondsRemaining / 60
                    val seconds = secondsRemaining % 60
                    String.format("%02d:%02d", minutes, seconds)
                } else ""

                val configuration = LocalConfiguration.current
                val screenWidthDp = configuration.screenWidthDp.dp

                val expandedMapHeightDp = screenWidthDp * mapAssets.expandedAspectRatio

                var isMapExpanded by remember(s.id, selectedMapImageName) {
                    mutableStateOf(false)
                }

                val collapsedMapHeight = 180.dp
                val mapHeight = if (isMapExpanded) expandedMapHeightDp else collapsedMapHeight
                val mapBitmapToShow: Bitmap? =
                    if (isMapExpanded) mapAssets.expandedBitmap else mapAssets.collapsedBitmap

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .onSizeChanged { sheetHeightPx = it.height }
                        .offset { IntOffset(x = 0, y = dragOffset.value.roundToInt()) }
                        .pointerInput(sheetHeightPx, isReservedForThisArea) {
                            if (sheetHeightPx == 0 || isReservedForThisArea) return@pointerInput

                            detectVerticalDragGestures(
                                onVerticalDrag = { _, dragAmount ->
                                    val newOffset = (dragOffset.value + dragAmount).coerceAtLeast(0f)
                                    scope.launch { dragOffset.snapTo(newOffset) }
                                },
                                onDragEnd = {
                                    val threshold = sheetHeightPx / 3f
                                    if (dragOffset.value > threshold) {
                                        sheetVisible = false
                                        viewModel.clearSelection()
                                    } else {
                                        scope.launch {
                                            dragOffset.animateTo(
                                                targetValue = 0f,
                                                animationSpec = tween(
                                                    durationMillis = 250,
                                                    easing = FastOutSlowInEasing
                                                )
                                            )
                                        }
                                    }
                                },
                                onDragCancel = {
                                    scope.launch {
                                        dragOffset.animateTo(
                                            targetValue = 0f,
                                            animationSpec = tween(
                                                durationMillis = 250,
                                                easing = FastOutSlowInEasing
                                            )
                                        )
                                    }
                                }
                            )
                        },
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 8.dp,
                    shadowElevation = 12.dp,
                    shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                            .animateContentSize(
                                animationSpec = tween(
                                    durationMillis = 250,
                                    easing = FastOutSlowInEasing
                                )
                            )
                    ) {
                        Text(
                            text = s.name,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Available chargers: ${s.availableChargers}",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(12.dp))

                        if (s.requiresLevelSelection) {
                            ParkingLevelSelector(
                                levels = s.levels,
                                selectedLevelLabel = selectedLevel?.label,
                                enabled = !isReservedForThisArea,
                                onLevelSelected = { levelId ->
                                    isMapExpanded = false
                                    viewModel.onLevelSelected(s.id, levelId)
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                        }

                        when {
                            selectedMapImageName == null -> {
                                ParkingMapPlaceholder(
                                    message = "Select a level to preview its map.",
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(collapsedMapHeight)
                                )
                            }

                            mapBitmapToShow != null -> {
                                Image(
                                    bitmap = mapBitmapToShow.asImageBitmap(),
                                    contentDescription = buildParkingMapDescription(
                                        areaName = s.name,
                                        levelLabel = selectedLevel?.label
                                    ),
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(mapHeight)
                                        .clickable { isMapExpanded = !isMapExpanded }
                                )
                            }

                            mapAssets.resId != 0 -> {
                                Image(
                                    painter = painterResource(id = mapAssets.resId),
                                    contentDescription = buildParkingMapDescription(
                                        areaName = s.name,
                                        levelLabel = selectedLevel?.label
                                    ),
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(mapHeight)
                                        .clickable { isMapExpanded = !isMapExpanded }
                                )
                            }

                            else -> {
                                ParkingMapPlaceholder(
                                    message = "Map image not found for ${s.name}.",
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(collapsedMapHeight)
                                )
                            }
                        }

                        if (isReservedForThisArea) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "Time remaining: $timerText",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 34.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                enabled = isReserveEnabled,
                                onClick = {
                                    // ✅ 1) Must be logged in
                                    if (!isLoggedIn) {
                                        onOpenLoginDrawer()
                                        Toast.makeText(
                                            context,
                                            "Please log in first to reserve.",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                        return@Button
                                    }

                                    // ✅ 2) Must have at least one saved card
                                    if (!hasPaymentMethod) {
                                        onNavigateToPayment()
                                        Toast.makeText(
                                            context,
                                            "Please add a payment card first.",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                        return@Button
                                    }

                                    // ✅ Allowed → proceed
                                    viewModel.onReserveClicked(s.id)
                                }

                            ) {
                                Text(text = reserveButtonText, fontSize = 13.sp)
                            }

                            Button(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 34.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                enabled = isReservedForThisArea,
                                onClick = {
                                    // ✅ maximize map + enter here mode editor
                                    isMapExpanded = true
                                    sheetVisible = false
                                    viewModel.onHereClicked(s.id)
                                    viewModel.clearReservationAfterHere(s.id, keepSelection = true)
                                }
                            ) {
                                Text(text = "I'm here", fontSize = 13.sp)
                            }
                        }

                        if (isReservedForThisArea) {
                            Spacer(modifier = Modifier.height(10.dp))

                            ReservedAddressRow(
                                address = s.address
                            )
                        }
                    }
                }
            }
        }
        val hereMode = state.hereMode
        if (hereMode != null) {
            val area = state.areas.firstOrNull { it.id == hereMode.areaId }
            if (area != null) {
                val selectedLevel = area.level(hereMode.levelId)
                val carCfg = selectedLevel?.carOverlayConfig
                    ?: state.carOverlayConfigs[hereMode.areaId]
                    ?: Data.carOverlayDefaults[hereMode.areaId]
                    ?: CarOverlayConfig()

                val chargerCfg = selectedLevel?.chargerOverlayConfig
                    ?: state.chargerOverlayConfigs[hereMode.areaId]
                    ?: Data.chargerOverlayDefaults[hereMode.areaId]
                    ?: ChargerOverlayConfig()

                ParkingHereModeOverlay(
                    areaId = hereMode.areaId,
                    areaName = area.name,
                    levelId = hereMode.levelId,
                    mapImageName = area.resolveMapImageName(hereMode.levelId),
                    carConfig = carCfg,
                    chargerConfig = chargerCfg,
                    onChargerConfigChange = { newCfg ->
                        viewModel.updateChargerOverlayConfig(hereMode.areaId, newCfg)
                    },
                    onClose = {
                        viewModel.onHereClosed()

                        // ✅ reset reservation so timer stops + user can reserve again
                        viewModel.clearReservationAfterHere(hereMode.areaId, keepSelection = true)

                        sheetVisible = true
                    }
                )
            } else {
                // safety fallback
                viewModel.onHereClosed()
            }
        }

    }
}

/**
 * Creates an upside-down teardrop icon with a 2.5D-ish look
 * and the charger count text in the center.
 */
private fun createChargerPinIcon(
    context: Context,
    text: String
): BitmapDescriptor {
    val density = context.resources.displayMetrics.density

    val width = (36 * density).toInt()
    val height = (48 * density).toInt()

    val bitmap = createBitmap(width, height)
    val canvas = Canvas(bitmap)

    val centerX = width / 2f
    val radius = width / 2.4f
    val circleCenterY = radius + 2 * density

    val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    paint.shader = RadialGradient(
        centerX,
        circleCenterY,
        radius,
        intArrayOf(
            "#66BB6A".toColorInt(),
            "#2E7D32".toColorInt()
        ),
        floatArrayOf(0.3f, 1f),
        Shader.TileMode.CLAMP
    )
    canvas.drawCircle(centerX, circleCenterY, radius, paint)

    paint.shader = null
    paint.color = "#2E7D32".toColorInt()
    val path = Path().apply {
        moveTo(centerX - radius / 2f, circleCenterY + radius / 2f)
        lineTo(centerX + radius / 2f, circleCenterY + radius / 2f)
        lineTo(centerX, height.toFloat())
        close()
    }
    canvas.drawPath(path, paint)

    paint.color = android.graphics.Color.WHITE
    canvas.drawCircle(centerX, circleCenterY, radius * 0.6f, paint)

    paint.color = "#212121".toColorInt()
    paint.textAlign = Paint.Align.CENTER
    paint.textSize = 12f * density
    val bounds = Rect()
    paint.getTextBounds(text, 0, text.length, bounds)
    val textY = circleCenterY - bounds.exactCenterY()
    canvas.drawText(text, centerX, textY, paint)

    return BitmapDescriptorFactory.fromBitmap(bitmap)
}

/**
 * Convert a vector drawable into a BitmapDescriptor for Google Maps.
 */
private fun bitmapDescriptorFromVector(
    context: Context,
    resId: Int,
    scale: Float = 1f
): BitmapDescriptor {
    val drawable = AppCompatResources.getDrawable(context, resId)
        ?: return BitmapDescriptorFactory.defaultMarker()

    val baseWidth = max(1, (drawable.intrinsicWidth * scale).toInt())
    val baseHeight = max(1, (drawable.intrinsicHeight * scale).toInt())

    val bitmap = createBitmap(baseWidth, baseHeight)
    val canvas = Canvas(bitmap)
    drawable.setBounds(0, 0, canvas.width, canvas.height)
    drawable.draw(canvas)
    return BitmapDescriptorFactory.fromBitmap(bitmap)
}

private data class ParkingMapAssets(
    val resId: Int,
    val collapsedBitmap: Bitmap?,
    val expandedBitmap: Bitmap?,
    val expandedAspectRatio: Float
)

@Composable
private fun rememberParkingMapAssets(mapImageName: String?): ParkingMapAssets {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current

    val resId = remember(mapImageName, context.packageName) {
        mapImageName?.let {
            context.resources.getIdentifier(it, "drawable", context.packageName)
        } ?: 0
    }

    val targetWidthPx = with(density) { configuration.screenWidthDp.dp.roundToPx() }.coerceAtLeast(1)
    val targetHeightPx = with(density) { configuration.screenHeightDp.dp.roundToPx() }.coerceAtLeast(1)

    val rawBitmap: Bitmap? = remember(resId, targetWidthPx, targetHeightPx) {
        decodeParkingMapBitmap(
            resources = context.resources,
            resId = resId,
            targetWidthPx = targetWidthPx,
            targetHeightPx = targetHeightPx
        )
    }

    val collapsedBitmap: Bitmap? = remember(resId, rawBitmap) {
        rawBitmap?.let { src ->
            if (src.height > src.width) {
                val matrix = Matrix().apply { postRotate(90f) }
                Bitmap.createBitmap(src, 0, 0, src.width, src.height, matrix, true)
            } else {
                src
            }
        }
    }

    val expandedBitmap: Bitmap? = remember(resId, rawBitmap) {
        rawBitmap?.let { src ->
            if (src.width > src.height) {
                val matrix = Matrix().apply { postRotate(90f) }
                Bitmap.createBitmap(src, 0, 0, src.width, src.height, matrix, true)
            } else {
                src
            }
        }
    }

    val expandedAspectRatio = remember(expandedBitmap) {
        expandedBitmap?.let { bitmap ->
            if (bitmap.width == 0) 1f else bitmap.height.toFloat() / bitmap.width.toFloat()
        } ?: 1f
    }

    return ParkingMapAssets(
        resId = resId,
        collapsedBitmap = collapsedBitmap,
        expandedBitmap = expandedBitmap,
        expandedAspectRatio = expandedAspectRatio
    )
}

private fun decodeParkingMapBitmap(
    resources: Resources,
    resId: Int,
    targetWidthPx: Int,
    targetHeightPx: Int
): Bitmap? {
    if (resId == 0) return null

    val bounds = BitmapFactory.Options().apply {
        inJustDecodeBounds = true
        inScaled = false
    }
    BitmapFactory.decodeResource(resources, resId, bounds)

    val options = BitmapFactory.Options().apply {
        inScaled = false
        inPreferredConfig = Bitmap.Config.RGB_565
        inSampleSize = calculateInSampleSize(
            rawWidth = bounds.outWidth,
            rawHeight = bounds.outHeight,
            targetWidthPx = targetWidthPx,
            targetHeightPx = targetHeightPx
        )
    }

    return BitmapFactory.decodeResource(resources, resId, options)
}

private fun calculateInSampleSize(
    rawWidth: Int,
    rawHeight: Int,
    targetWidthPx: Int,
    targetHeightPx: Int
): Int {
    if (rawWidth <= 0 || rawHeight <= 0) return 1

    var inSampleSize = 1
    val maxTargetDimension = max(targetWidthPx, targetHeightPx).coerceAtLeast(1) * 2

    while (
        rawWidth / inSampleSize > maxTargetDimension ||
        rawHeight / inSampleSize > maxTargetDimension
    ) {
        inSampleSize *= 2
    }

    return inSampleSize.coerceAtLeast(1)
}

private fun buildParkingMapDescription(areaName: String, levelLabel: String?): String =
    if (levelLabel.isNullOrBlank()) {
        "Parking map for $areaName"
    } else {
        "Parking map for $areaName, $levelLabel"
    }

@Composable
private fun ParkingMapPlaceholder(
    message: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ParkingLevelSelector(
    levels: List<ParkingLevelUi>,
    selectedLevelLabel: String?,
    enabled: Boolean,
    onLevelSelected: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember(levels, enabled) { mutableStateOf(false) }

    Box(modifier = modifier) {
        CompactDropdownField(
            value = selectedLevelLabel,
            placeholder = "Select level",
            enabled = enabled,
            onClick = { expanded = true },
            modifier = Modifier.fillMaxWidth()
        )

        DropdownMenu(
            expanded = expanded && enabled,
            onDismissRequest = { expanded = false }
        ) {
            levels.forEach { level ->
                DropdownMenuItem(
                    text = { Text(level.label) },
                    onClick = {
                        expanded = false
                        onLevelSelected(level.id)
                    }
                )
            }
        }
    }
}

@Composable
private fun CompactDropdownField(
    value: String?,
    placeholder: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val displayText = value?.takeUnless { it.isBlank() } ?: placeholder
    val displayColor = if (value.isNullOrBlank()) {
        MaterialTheme.colorScheme.onSurfaceVariant
    } else {
        MaterialTheme.colorScheme.onSurface
    }

    Row(
        modifier = modifier
            .height(40.dp)
            .clip(RoundedCornerShape(4.dp))
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outline,
                shape = RoundedCornerShape(4.dp)
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = displayText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = displayColor,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 14.sp,
                lineHeight = 14.sp
            ),
            modifier = Modifier.weight(1f)
        )

        Icon(
            imageVector = Icons.Filled.ArrowDropDown,
            contentDescription = "Choose level",
            tint = if (enabled) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
            }
        )
    }
}

@Composable
private fun ReservedAddressRow(address: String) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CompactOutlinedReadOnlyField(
            text = address,
            modifier = Modifier.weight(1f)
        )

        IconButton(
            onClick = {
                if (address.isBlank()) return@IconButton
                clipboard.setText(AnnotatedString(address))
                Toast.makeText(context, "Address copied.", Toast.LENGTH_SHORT).show()
            },
            modifier = Modifier.size(40.dp)
        ) {
            Icon(Icons.Filled.ContentCopy, contentDescription = "Copy address")
        }

        IconButton(
            onClick = { openNavigationChooser(context, address) },
            modifier = Modifier.size(40.dp)
        ) {
            Icon(Icons.Filled.Send, contentDescription = "Open navigation")
        }
    }
}

@Composable
private fun CompactOutlinedReadOnlyField(
    text: String,
    modifier: Modifier = Modifier
) {
    val scroll = rememberScrollState()

    Box(
        modifier = modifier
            .height(40.dp) // ✅ thinner overall height
            .clip(RoundedCornerShape(4.dp))
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outline,
                shape = RoundedCornerShape(4.dp)
            )
            .padding(horizontal = 12.dp, vertical = 6.dp), // ✅ FIX: remove extra top/bottom space
        contentAlignment = Alignment.CenterStart
    ) {
        Text(
            text = text,
            maxLines = 1,
            overflow = TextOverflow.Clip, // (or Ellipsis if you prefer)
            modifier = Modifier.horizontalScroll(scroll),
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 14.sp,
                lineHeight = 14.sp
            )
        )
    }
}

private fun openNavigationChooser(context: Context, address: String) {
    if (address.isBlank()) return

    val pm = context.packageManager

    val intents = listOf(
        // Many map apps support this:
        Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=${Uri.encode(address)}")),
        // Some apps only react to http(s) maps links:
        Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/maps/search/?api=1&query=${Uri.encode(address)}"))
    ).filter { it.resolveActivity(pm) != null }

    if (intents.isEmpty()) {
        Toast.makeText(context, "No navigation app found.", Toast.LENGTH_SHORT).show()
        return
    }

    val chooser = Intent.createChooser(intents.first(), "Open with")
    if (intents.size > 1) {
        chooser.putExtra(Intent.EXTRA_INITIAL_INTENTS, intents.drop(1).toTypedArray())
    }
    context.startActivity(chooser)
}

private const val SPOT_CONFIRMATION_DELAY_MS = 3_000L
private const val SPOT_CONFIRMATION_REMINDER_DELAY_MS = 10_000L

private data class ParkingSpotSelection(
    val id: Int,
    val label: String,
    val points: List<Offset>
)

private data class CarOverlayPlacement(
    val centerPx: Offset,
    val sizePx: Float,
    val rotationDeg: Float,
    val mirrored: Boolean
)

@Composable
private fun rememberParkingLot3Level2Spots(enabled: Boolean): List<ParkingSpotSelection> {
    val context = LocalContext.current

    return remember(enabled, context) {
        if (!enabled) {
            emptyList()
        } else {
            runCatching {
                context.resources.openRawResource(R.raw.parking3map_level_2_spots)
                    .bufferedReader()
                    .use(::parseParkingSpotSelections)
            }.getOrDefault(emptyList())
        }
    }
}

private fun parseParkingSpotSelections(reader: java.io.Reader): List<ParkingSpotSelection> {
    val locationRegex = Regex("""Location\s+(\d+):""")
    val pointRegex = Regex("""Point\s+\d+\s*:\s*\((\d+),\s*(\d+)\)""")

    val spots = mutableListOf<ParkingSpotSelection>()
    var currentLocationId: Int? = null
    var currentPoints = mutableListOf<Offset>()

    reader.forEachLine { rawLine ->
        val line = rawLine.trim()

        locationRegex.matchEntire(line)?.let { match ->
            if (currentLocationId != null && currentPoints.size == 4) {
                spots += ParkingSpotSelection(
                    id = currentLocationId!!,
                    label = "Location $currentLocationId",
                    points = currentPoints.toList()
                )
            }

            currentLocationId = match.groupValues[1].toInt()
            currentPoints = mutableListOf()
            return@forEachLine
        }

        pointRegex.matchEntire(line)?.let { match ->
            currentPoints += Offset(
                x = match.groupValues[1].toFloat(),
                y = match.groupValues[2].toFloat()
            )
        }
    }

    if (currentLocationId != null && currentPoints.size == 4) {
        spots += ParkingSpotSelection(
            id = currentLocationId!!,
            label = "Location $currentLocationId",
            points = currentPoints.toList()
        )
    }

    return spots
}

private fun ParkingSpotSelection.scaleToBox(
    imageWidthPx: Float,
    imageHeightPx: Float,
    boxWidthPx: Float,
    boxHeightPx: Float
): ParkingSpotSelection {
    val widthScale = boxWidthPx / imageWidthPx.coerceAtLeast(1f)
    val heightScale = boxHeightPx / imageHeightPx.coerceAtLeast(1f)

    return copy(
        points = points.map { point ->
            Offset(
                x = point.x * widthScale,
                y = point.y * heightScale
            )
        }
    )
}

private fun buildSpotCarPlacement(spot: ParkingSpotSelection): CarOverlayPlacement {
    val centroid = Offset(
        x = spot.points.sumOf { it.x.toDouble() }.toFloat() / spot.points.size.coerceAtLeast(1),
        y = spot.points.sumOf { it.y.toDouble() }.toFloat() / spot.points.size.coerceAtLeast(1)
    )

    val forwardEdge = if (spot.points.size >= 2) {
        distance(spot.points[0], spot.points[1])
    } else {
        0f
    }
    val backwardEdge = if (spot.points.size >= 4) {
        distance(spot.points[2], spot.points[3])
    } else {
        0f
    }
    val leftEdge = if (spot.points.size >= 4) {
        distance(spot.points[3], spot.points[0])
    } else {
        0f
    }
    val rightEdge = if (spot.points.size >= 3) {
        distance(spot.points[1], spot.points[2])
    } else {
        0f
    }

    val majorAxis = max((forwardEdge + backwardEdge) / 2f, (leftEdge + rightEdge) / 2f)
    val minorAxis = min((forwardEdge + backwardEdge) / 2f, (leftEdge + rightEdge) / 2f)
    val sizePx = min(majorAxis * 0.52f, minorAxis * 1.05f).coerceAtLeast(44f)

    val rotationDeg = if (spot.points.size >= 2) {
        Math.toDegrees(
            atan2(
                (spot.points[1].y - spot.points[0].y).toDouble(),
                (spot.points[1].x - spot.points[0].x).toDouble()
            )
        ).toFloat()
    } else {
        0f
    }

    return CarOverlayPlacement(
        centerPx = centroid,
        sizePx = sizePx,
        rotationDeg = rotationDeg,
        mirrored = true
    )
}

private fun isPointInsidePolygon(point: Offset, polygon: List<Offset>): Boolean {
    if (polygon.size < 3) return false

    var inside = false
    var previousIndex = polygon.lastIndex

    for (currentIndex in polygon.indices) {
        val current = polygon[currentIndex]
        val previous = polygon[previousIndex]

        val intersects = ((current.y > point.y) != (previous.y > point.y)) &&
            (point.x < (previous.x - current.x) * (point.y - current.y) /
            ((previous.y - current.y).takeIf { kotlin.math.abs(it) > 0.0001f } ?: 0.0001f) + current.x)

        if (intersects) inside = !inside
        previousIndex = currentIndex
    }

    return inside
}

private fun DrawScope.drawParkingSpotOutline(spot: ParkingSpotSelection, isSelected: Boolean) {
    if (spot.points.size < 3) return

    val polygonPath = ComposePath().apply {
        moveTo(spot.points.first().x, spot.points.first().y)
        for (index in 1 until spot.points.size) {
            lineTo(spot.points[index].x, spot.points[index].y)
        }
        close()
    }

    if (isSelected) {
        drawPath(
            path = polygonPath,
            color = Color.Red.copy(alpha = 0.18f)
        )
    }

    drawPath(
        path = polygonPath,
        color = Color.Red,
        style = Stroke(
            width = if (isSelected) 6f else 4f
        )
    )
}

@Composable
private fun SpotSelectionStatusBar(
    areaName: String,
    selectedSpotLabel: String?,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val message = selectedSpotLabel?.let { "Selected $it. Keep it if this is where your car is parked." }
        ?: "Select the parking spot where your car is parked in $areaName."

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = Color.Black.copy(alpha = 0.58f),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = message,
                color = Color.White,
                fontSize = 12.sp,
                modifier = Modifier.weight(1f)
            )

            IconButton(
                onClick = onClose,
                modifier = Modifier.size(28.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Close",
                    tint = Color.White
                )
            }
        }
    }
}

@Composable
private fun SpotConfirmationCard(
    spotLabel: String,
    onConfirm: () -> Unit,
    onPickAnother: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp),
        tonalElevation = 10.dp,
        shadowElevation = 12.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Text(
                text = "Is $spotLabel your parking spot?",
                style = MaterialTheme.typography.titleSmall
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Confirm to start the robot/charger flow from this exact spot.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onPickAnother) {
                    Text("Pick another")
                }
                Button(onClick = onConfirm) {
                    Text("Yes, confirm")
                }
            }
        }
    }
}

@Composable
private fun ParkingHereModeOverlay(
    areaId: String,
    areaName: String,
    levelId: String?,
    mapImageName: String?,
    carConfig: CarOverlayConfig,
    chargerConfig: ChargerOverlayConfig,
    onChargerConfigChange: (ChargerOverlayConfig) -> Unit,
    onClose: () -> Unit
) {
    val localDensity = LocalDensity.current
    val mapAssets = rememberParkingMapAssets(mapImageName)
    val resId = mapAssets.resId
    val expandedBitmap = mapAssets.expandedBitmap

    val aspect = remember(expandedBitmap) {
        val b = expandedBitmap
        if (b == null || b.height == 0) 1f else b.width.toFloat() / b.height.toFloat()
    }

    val isSpotSelectionMode = remember(areaId, levelId) {
        areaId == "parking_lot_3" && levelId == "level_2"
    }
    val parkingSpots = rememberParkingLot3Level2Spots(enabled = isSpotSelectionMode)
    val requiresSpotSelection = isSpotSelectionMode && parkingSpots.isNotEmpty()

    val enableAnimation = remember(areaId) {
        areaId == "parking_lot_2" || areaId == "parking_lot_3"
    }

    // ✅ snapshot initial charger config so it doesn't change mid-animation
    val startChargerCfg = remember(areaId) { chargerConfig.copy() }

    // Timeline state
    var showPath by remember(areaId) { mutableStateOf(false) }
    val moveProgress = remember(areaId) { Animatable(0f) }

    // ✅ UI status step
    var hereStep by remember(areaId) { mutableStateOf(HereStep.FindingCharger) }

    val scope = rememberCoroutineScope()

    var timelineJob by remember(areaId) { mutableStateOf<Job?>(null) }
    var chargingJob by remember(areaId) { mutableStateOf<Job?>(null) }
    var returnJob by remember(areaId) { mutableStateOf<Job?>(null) }
    var spotConfirmationJob by remember(areaId, levelId) { mutableStateOf<Job?>(null) }

    var selectedSpotId by remember(areaId, levelId) { mutableStateOf<Int?>(null) }
    var confirmedSpotId by remember(areaId, levelId) { mutableStateOf<Int?>(null) }
    var showSpotConfirmation by remember(areaId, levelId) { mutableStateOf(false) }
    var workflowStarted by remember(areaId, levelId, requiresSpotSelection) {
        mutableStateOf(!requiresSpotSelection)
    }

    var returnReason by remember(areaId) { mutableStateOf<ReturnReason?>(null) }

    fun scheduleSpotConfirmation(spotId: Int, delayMs: Long) {
        spotConfirmationJob?.cancel()

        if (!requiresSpotSelection || workflowStarted) return

        spotConfirmationJob = scope.launch {
            delay(delayMs)

            if (!workflowStarted && selectedSpotId == spotId && confirmedSpotId != spotId) {
                showSpotConfirmation = true
            }
        }
    }

    DisposableEffect(areaId, levelId) {
        onDispose {
            spotConfirmationJob?.cancel()
            timelineJob?.cancel()
            chargingJob?.cancel()
            returnJob?.cancel()
        }
    }

// Charging simulation (more realistic)
    val startPct = 23
    val targetPct = 100                 // ✅ full battery
    val batteryKwh = 75.0               // pack size
    val pricePerKwh = 0.35

// Charger model: DC fast charger-ish. For Level 2 AC, set e.g. 7.2f or 11f.
    val chargerMaxKw = 50f              // typical 50 kW DC fast
    val chargerMinKwAtFull = 12f        // taper floor near 100%

// Speed-up factor for the DEMO timeline (keeps numbers realistic, but animation completes fast):
// 60 = 1 real second equals 1 simulated minute
    val simulationTimeScale = 60f

    var chargePct by remember(areaId) { mutableIntStateOf(startPct) }
    var totalPriceUsd by remember(areaId) { mutableStateOf(0.0) }
    var showChargingPanel by remember(areaId) { mutableStateOf(false) }

// ✅ dynamic readouts
    var currentChargingKw by remember(areaId) { mutableStateOf(0f) }
    var remainingToFullSec by remember(areaId) { mutableIntStateOf(0) }

    // ✅ accumulate energy across ticks (THIS fixes the “stuck at 23%” bug)
    var energyKwh by remember(areaId) { mutableStateOf(batteryKwh * (startPct / 100.0)) }


    fun calcPriceUsd(currentPct: Int): Double {
        val deltaPct = (currentPct - startPct).coerceAtLeast(0)
        val energyKwh = batteryKwh * (deltaPct / 100.0)
        return energyKwh * pricePerKwh
    }

    // ✅ charging power curve (tapers after 80%)
    fun chargingPowerKw(socPct: Int): Float {
        val s = socPct.coerceIn(0, 100)

        return when {
            s < 10 -> {
                // ramp up in the first 10%
                val t = s / 10f
                lerp(25f, chargerMaxKw, t)
            }
            s < 80 -> chargerMaxKw
            else -> {
                // taper from 80% -> 100%
                val t = ((s - 80) / 20f).coerceIn(0f, 1f)
                lerp(chargerMaxKw, chargerMinKwAtFull, t)
            }
        }
    }

    // ✅ ETA to 100% using discrete 1% steps (good + simple)
    fun estimateRemainingToFullSeconds(fromPct: Int): Int {
        val from = fromPct.coerceIn(0, 100)
        if (from >= 100) return 0

        val kwhPerPct = batteryKwh / 100.0
        var hours = 0.0

        for (p in from until 100) {
            val kw = chargingPowerKw(p).toDouble().coerceAtLeast(0.1)
            hours += (kwhPerPct / kw)
        }
        return (hours * 3600.0).roundToInt().coerceAtLeast(0)
    }



    // Timing
    val PATH_DELAY_MS = 5_000L
    val MOVE_DELAY_AFTER_PATH_MS = 3_000L

    // If your charger drawable points "right" by default, keep 0.
    // If it points "up", try +90 or -90.
    val CHARGER_ICON_HEADING_OFFSET_DEG = 0f

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.70f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Spacer(Modifier.height(10.dp))

            if (expandedBitmap == null || resId == 0) {
                Text("Map image not found for this parking.", color = Color.White)
                Spacer(Modifier.height(12.dp))
                return@Column
            }

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(aspect)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.DarkGray)
            ) {
                val boxW = maxWidth
                val boxH = maxHeight

                // Convert box size to px
                val boxWPx = with(localDensity) { boxW.toPx() }.coerceAtLeast(1f)
                val boxHPx = with(localDensity) { boxH.toPx() }.coerceAtLeast(1f)

                val displaySpots = remember(parkingSpots, expandedBitmap, boxWPx, boxHPx) {
                    val imageWidthPx = expandedBitmap.width.toFloat().coerceAtLeast(1f)
                    val imageHeightPx = expandedBitmap.height.toFloat().coerceAtLeast(1f)

                    parkingSpots.map { spot ->
                        spot.scaleToBox(
                            imageWidthPx = imageWidthPx,
                            imageHeightPx = imageHeightPx,
                            boxWidthPx = boxWPx,
                            boxHeightPx = boxHPx
                        )
                    }
                }

                val activeSpotId = confirmedSpotId ?: selectedSpotId
                val activeSpot = displaySpots.firstOrNull { it.id == activeSpotId }

                // --- Sizes (dp + px) ---
                val baseCarSize = 48.dp
                val defaultCarSize = (baseCarSize.value * carConfig.scale.coerceIn(0.2f, 3f)).dp
                val defaultCarSizePx = with(localDensity) { defaultCarSize.toPx() }

                val baseChargerSize = 48.dp
                val chargerSize = (baseChargerSize.value * startChargerCfg.scale.coerceIn(0.2f, 3f)).dp
                val chargerSizePx = with(localDensity) { chargerSize.toPx() }

                val defaultCarPlacement = CarOverlayPlacement(
                    centerPx = Offset(
                        x = boxWPx * carConfig.xRatio,
                        y = boxHPx * carConfig.yRatio
                    ),
                    sizePx = defaultCarSizePx,
                    rotationDeg = carConfig.rotationDeg,
                    mirrored = false
                )
                val selectedCarPlacement = remember(activeSpot) {
                    activeSpot?.let(::buildSpotCarPlacement)
                }
                val effectiveCarPlacement = if (requiresSpotSelection) {
                    selectedCarPlacement
                } else {
                    defaultCarPlacement
                }

                // --- Centers (px) ---
                val carCenterPx = effectiveCarPlacement?.centerPx ?: defaultCarPlacement.centerPx
                val carSizePx = effectiveCarPlacement?.sizePx ?: defaultCarSizePx
                val carSize = with(localDensity) { carSizePx.toDp() }
                val carRotationDeg = effectiveCarPlacement?.rotationDeg ?: carConfig.rotationDeg
                val mirrorCarIcon = effectiveCarPlacement?.mirrored == true
                val showCarIcon = !requiresSpotSelection || activeSpot != null

                val chargerOriginPx = Offset(
                    x = boxWPx * startChargerCfg.xRatio,
                    y = boxHPx * startChargerCfg.yRatio
                )

                // ✅ End point is "next to the car" (not on top)
                val chargerEndCenterPx = remember(carCenterPx, boxWPx, boxHPx, carSizePx, chargerSizePx) {
                    computeChargerStopNearCar(
                        carCenter = carCenterPx,
                        boxW = boxWPx,
                        boxH = boxHPx,
                        carSizePx = carSizePx,
                        chargerSizePx = chargerSizePx
                    )
                }

                // ✅ Build the required path: RIGHT -> DOWN -> LEFT
                val pathPoints = remember(chargerOriginPx, chargerEndCenterPx, boxWPx) {
                    buildRightDownLeftPath(
                        start = chargerOriginPx,
                        end = chargerEndCenterPx,
                        boxW = boxWPx
                    )
                }

                val totalLen = remember(pathPoints) { polylineTotalLength(pathPoints) }

                val cornerTs = remember(pathPoints) { polylineCornerFractions(pathPoints) }

// movement “feel”
                val SPEED_PX_PER_SEC = 120f
                val CORNER_PAUSE_MS = 220L

                // --- Move along polyline (not straight) ---
                val t = moveProgress.value.coerceIn(0f, 1f)
                val distAlong = t * totalLen

                val isReturningNow = hereStep == HereStep.Returning

                val forwardPoints = pathPoints
                val reversePoints = remember(pathPoints) { pathPoints.asReversed() }

// For returning, measure distance from the END backwards
                val distAlongReverse = (totalLen - distAlong).coerceIn(0f, totalLen)

                val activePoints = if (!isReturningNow) forwardPoints else reversePoints
                val activeDist = if (!isReturningNow) distAlong else distAlongReverse

                val sample = samplePolyline(activePoints, activeDist)
                val chargerCenterPx = sample.point

                val headingDeg =
                    segmentHeadingDeg(activePoints, sample.segmentIndex) + CHARGER_ICON_HEADING_OFFSET_DEG


                // --- Offsets (dp) from centers ---
                val carX = with(localDensity) { carCenterPx.x.toDp() } - (carSize / 2)
                val carY = with(localDensity) { carCenterPx.y.toDp() } - (carSize / 2)

                val chargerX = with(localDensity) { chargerCenterPx.x.toDp() } - (chargerSize / 2)
                val chargerY = with(localDensity) { chargerCenterPx.y.toDp() } - (chargerSize / 2)

                fun startReturnWithCorners(reason: ReturnReason) {
                    if (hereStep == HereStep.Returning) return

                    returnReason = reason
                    hereStep = HereStep.Returning
                    showChargingPanel = false
                    showPath = true

                    timelineJob?.cancel()
                    chargingJob?.cancel()

                    returnJob?.cancel()
                    returnJob = scope.launch {
                        val currentT = moveProgress.value.coerceIn(0f, 1f)

                        if (currentT <= 0.001f) {
                            showPath = false
                            hereStep = if (reason == ReturnReason.UserCancelled) HereStep.Cancelled else HereStep.Completed
                            delay(600)
                            onClose()
                            return@launch
                        }

                        animateProgressAlongPolylineCorners(
                            anim = moveProgress,
                            cornerTs = cornerTs,
                            totalLenPx = totalLen,
                            targetT = 0f,
                            speedPxPerSec = SPEED_PX_PER_SEC,
                            cornerPauseMs = CORNER_PAUSE_MS
                        )

                        // ✅ IMPORTANT: hide path once charger is home
                        showPath = false

                        hereStep = if (reason == ReturnReason.UserCancelled) HereStep.Cancelled else HereStep.Completed
                        delay(700)
                        onClose()
                    }
                }


                // ✅ Start timeline once layout known
                LaunchedEffect(
                    areaId,
                    levelId,
                    enableAnimation,
                    workflowStarted,
                    requiresSpotSelection,
                    activeSpotId,
                    boxWPx,
                    boxHPx
                ) {
                    if (!enableAnimation || !workflowStarted) return@LaunchedEffect
                    if (requiresSpotSelection && activeSpot == null) return@LaunchedEffect

                    // Clean previous runs
                    timelineJob?.cancel()
                    chargingJob?.cancel()
                    returnJob?.cancel()

                    // Reset UI
                    chargePct = startPct
                    totalPriceUsd = 0.0
                    energyKwh = batteryKwh * (startPct / 100.0)   // ✅ reset accumulated energy
                    remainingToFullSec = estimateRemainingToFullSeconds(chargePct)
                    currentChargingKw = 0f

                    moveProgress.snapTo(0f)
                    hereStep = HereStep.FindingCharger

                    // Main timeline
                    timelineJob = scope.launch {
                        val PATH_DELAY_MS = 5_000L
                        val MOVE_DELAY_AFTER_PATH_MS = 3_000L
                        val CABLE_CONNECT_DELAY_MS = 5_000L

                        delay(PATH_DELAY_MS)
                        showPath = true
                        hereStep = HereStep.RouteReady

                        delay(MOVE_DELAY_AFTER_PATH_MS)
                        hereStep = HereStep.Moving

                        // forward move duration
                        animateProgressAlongPolylineCorners(
                            anim = moveProgress,
                            cornerTs = cornerTs,
                            totalLenPx = totalLen,
                            targetT = 1f,
                            speedPxPerSec = SPEED_PX_PER_SEC,
                            cornerPauseMs = CORNER_PAUSE_MS
                        )

                        // Arrived → ask for cable
                        hereStep = HereStep.AwaitingCable

                        // Assume user connects cable after 5 seconds
                        delay(CABLE_CONNECT_DELAY_MS)

                        // If cancelled during wait, stop
                        if (hereStep == HereStep.Returning) return@launch

                        // Start charging
                        hereStep = HereStep.Charging
                        showChargingPanel = true

                        chargingJob = scope.launch {
                            val tickMs = 200L

                            while (isActive && hereStep == HereStep.Charging && chargePct < targetPct) {
                                delay(tickMs)

                                // current power (kW) based on SOC taper curve
                                val kw = chargingPowerKw(chargePct)
                                currentChargingKw = kw

                                // simulated dt (hours)
                                val dtHours = (tickMs / 1000.0) * simulationTimeScale / 3600.0

                                // ✅ accumulate energy instead of recomputing from int % each tick
                                val targetEnergy = batteryKwh * (targetPct / 100.0)
                                energyKwh = (energyKwh + kw.toDouble() * dtHours).coerceAtMost(targetEnergy)

                                // derive % from accumulated energy
                                val newPct = ((energyKwh / batteryKwh) * 100.0)
                                    .toInt()
                                    .coerceIn(startPct, targetPct)

                                if (newPct != chargePct) {
                                    chargePct = newPct
                                    totalPriceUsd = calcPriceUsd(chargePct)
                                }

                                // update remaining time (changes when chargePct changes)
                                remainingToFullSec = estimateRemainingToFullSeconds(chargePct)
                            }

                            // Finished charging → return
                            if (isActive && hereStep == HereStep.Charging && chargePct >= targetPct) {
                                startReturnWithCorners(ReturnReason.Finished)
                            }
                        }


                    }

                    // expose cancel handler to UI (below)
                }

                // Background image
                Image(
                    bitmap = expandedBitmap.asImageBitmap(),
                    contentDescription = "Parking map",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )

                if (requiresSpotSelection) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(displaySpots, workflowStarted) {
                                if (workflowStarted) return@pointerInput

                                detectTapGestures { tapOffset ->
                                    val tappedSpot = displaySpots.lastOrNull { spot ->
                                        isPointInsidePolygon(tapOffset, spot.points)
                                    } ?: return@detectTapGestures

                                    if (selectedSpotId == tappedSpot.id) return@detectTapGestures

                                    selectedSpotId = tappedSpot.id
                                    confirmedSpotId = null
                                    showSpotConfirmation = false
                                    scheduleSpotConfirmation(
                                        spotId = tappedSpot.id,
                                        delayMs = SPOT_CONFIRMATION_DELAY_MS
                                    )
                                }
                            }
                    ) {
                        displaySpots.forEach { spot ->
                            drawParkingSpotOutline(
                                spot = spot,
                                isSelected = activeSpotId == spot.id
                            )
                        }
                    }
                }

                if (requiresSpotSelection && !workflowStarted) {
                    SpotSelectionStatusBar(
                        areaName = areaName,
                        selectedSpotLabel = activeSpot?.label,
                        onClose = onClose,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 10.dp)
                            .padding(horizontal = 10.dp)
                    )
                }

                // ✅ Thin status bar at top of the map
                if (enableAnimation && workflowStarted) {
                    val uiProgress = remember(hereStep, moveProgress.value) {
                        when (hereStep) {
                            HereStep.FindingCharger -> 0.10f
                            HereStep.RouteReady -> 0.35f
                            HereStep.Moving -> 0.35f + (0.60f * moveProgress.value.coerceIn(0f, 1f))
                            HereStep.AwaitingCable -> 1.00f
                            HereStep.Charging -> 1.00f
                            HereStep.Returning -> (1f - moveProgress.value.coerceIn(0f, 1f)) // return progress
                            HereStep.Completed -> 1.00f
                            HereStep.Cancelled -> 1.00f
                        }.coerceIn(0f, 1f)
                    }

                    val chargingUi = if (hereStep == HereStep.Charging && showChargingPanel) {
                        ChargingUi(
                            currentPct = chargePct,
                            targetPct = targetPct,
                            speedKw = currentChargingKw,
                            totalPriceUsd = totalPriceUsd,
                            remainingToFullSec = remainingToFullSec
                        )
                    } else null

                    HereStatusBar(
                        step = hereStep,
                        progress = uiProgress,
                        onCancel = {
                            timelineJob?.cancel()
                            chargingJob?.cancel()

                            if (hereStep == HereStep.Returning || hereStep == HereStep.Completed || hereStep == HereStep.Cancelled) {
                                onClose()
                            } else {
                                startReturnWithCorners(ReturnReason.UserCancelled)
                            }
                        },
                        chargingUi = chargingUi,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 10.dp)
                            .padding(horizontal = 10.dp)
                    )

                }


                // ✅ Path overlay: draw ONLY the remaining path from CURRENT charger position
                if (enableAnimation && workflowStarted && showPath) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val remaining = remainingPolylinePoints(activePoints, activeDist)

                        drawPolylineWithArrows(
                            points = remaining,
                            strokeWidth = 6f,
                            color = Color(0xFFFFD54F),
                            arrowSpacingPx = 90f,
                            arrowHeadLenPx = 18f,
                            arrowHeadAngleDeg = 28f,
                            arrowStrokeWidth = 5f
                        )
                    }
                }

                if (showCarIcon) {
                    Image(
                        painter = painterResource(id = R.drawable.car_icon),
                        contentDescription = "Car icon",
                        modifier = Modifier
                            .offset(x = carX, y = carY)
                            .size(carSize)
                            .graphicsLayer {
                                rotationZ = carRotationDeg
                                if (mirrorCarIcon) {
                                    scaleX = -1f
                                }
                            }
                    )
                }

                // Charger icon (moves + rotates)
                Image(
                    painter = painterResource(id = R.drawable.charger),
                    contentDescription = "Charger icon",
                    modifier = Modifier
                        .offset(x = chargerX, y = chargerY)
                        .size(chargerSize)
                        .graphicsLayer(
                            rotationZ = if (enableAnimation && workflowStarted && showPath) {
                                headingDeg
                            } else {
                                startChargerCfg.rotationDeg
                            }
                        )
                )

                androidx.compose.animation.AnimatedVisibility(
                    visible = requiresSpotSelection &&
                        !workflowStarted &&
                        showSpotConfirmation &&
                        activeSpot != null,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 16.dp, vertical = 20.dp)
                ) {
                    activeSpot?.let { spot ->
                        SpotConfirmationCard(
                            spotLabel = spot.label,
                            onConfirm = {
                                confirmedSpotId = spot.id
                                showSpotConfirmation = false
                                spotConfirmationJob?.cancel()
                                workflowStarted = true
                            },
                            onPickAnother = {
                                showSpotConfirmation = false
                                selectedSpotId?.let { chosenSpotId ->
                                    scheduleSpotConfirmation(
                                        spotId = chosenSpotId,
                                        delayMs = SPOT_CONFIRMATION_REMINDER_DELAY_MS
                                    )
                                }
                            }
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
        }
    }
}


/* ---------- helpers ---------- */

private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

private fun distance(a: Offset, b: Offset): Float {
    val dx = b.x - a.x
    val dy = b.y - a.y
    return sqrt(dx * dx + dy * dy)
}

/**
 * ✅ End point next to the car (not on top of it).
 * Default: stop to the RIGHT of the car. If too close to right edge, stop to LEFT instead.
 */
private fun computeChargerStopNearCar(
    carCenter: Offset,
    boxW: Float,
    boxH: Float,
    carSizePx: Float,
    chargerSizePx: Float
): Offset {
    val padding = chargerSizePx * 0.60f

    val sideOffset = carSizePx * 0.80f   // ✅ tweak if you want closer/farther
    var endX = carCenter.x + sideOffset
    if (endX > boxW - padding) {
        endX = carCenter.x - sideOffset
    }

    val endY = carCenter.y // keep same row; you can add a small +/− offset if you want

    return Offset(
        x = endX.coerceIn(padding, boxW - padding),
        y = endY.coerceIn(padding, boxH - padding)
    )
}

/**
 * ✅ Required shape: RIGHT -> DOWN -> LEFT
 * We pick a "laneX" that is guaranteed to be to the right of both start and end.
 */
private fun buildRightDownLeftPath(
    start: Offset,
    end: Offset,
    boxW: Float
): List<Offset> {
    val minMargin = boxW * 0.12f
    val preferredLane = boxW * 0.2f // ✅ good default for lot2 (middle-ish lane)

    val laneX = maxOf(
        preferredLane,
        start.x + minMargin,
        end.x + minMargin
    ).coerceIn(8f, boxW - 8f)

    val p1 = Offset(laneX, start.y) // right
    val p2 = Offset(laneX, end.y)   // down (or up if needed)
    val p3 = end                    // left to end

    return listOf(start, p1, p2, p3)
}

private fun polylineTotalLength(points: List<Offset>): Float {
    if (points.size < 2) return 0f
    var sum = 0f
    for (i in 0 until points.size - 1) {
        sum += distance(points[i], points[i + 1])
    }
    return sum
}

private data class PolySample(val point: Offset, val segmentIndex: Int)

/**
 * Returns point at "dist" along the polyline, and which segment it's on.
 */
private fun samplePolyline(points: List<Offset>, dist: Float): PolySample {
    if (points.size < 2) return PolySample(points.firstOrNull() ?: Offset.Zero, 0)

    var d = dist.coerceAtLeast(0f)
    for (i in 0 until points.size - 1) {
        val a = points[i]
        val b = points[i + 1]
        val segLen = distance(a, b)
        if (segLen <= 0.0001f) continue

        if (d <= segLen) {
            val t = (d / segLen).coerceIn(0f, 1f)
            return PolySample(
                point = Offset(
                    x = lerp(a.x, b.x, t),
                    y = lerp(a.y, b.y, t)
                ),
                segmentIndex = i
            )
        }
        d -= segLen
    }

    return PolySample(points.last(), points.size - 2)
}

/**
 * ✅ Builds the remaining polyline from current position to the end.
 * This makes the line NOT include the already-traversed part.
 */
private fun remainingPolylinePoints(points: List<Offset>, distAlong: Float): List<Offset> {
    if (points.size < 2) return points
    val sample = samplePolyline(points, distAlong)
    val idx = sample.segmentIndex

    val out = ArrayList<Offset>()
    out.add(sample.point)
    for (i in (idx + 1) until points.size) {
        out.add(points[i])
    }
    return out
}

/**
 * Draws all segments + arrows on each segment.
 */
private fun DrawScope.drawPolylineWithArrows(
    points: List<Offset>,
    strokeWidth: Float,
    color: Color,
    arrowSpacingPx: Float,
    arrowHeadLenPx: Float,
    arrowHeadAngleDeg: Float,
    arrowStrokeWidth: Float
) {
    if (points.size < 2) return

    for (i in 0 until points.size - 1) {
        val a = points[i]
        val b = points[i + 1]

        drawLine(
            color = color,
            start = a,
            end = b,
            strokeWidth = strokeWidth,
            cap = StrokeCap.Round
        )

        drawArrowsAlongLine(
            start = a,
            end = b,
            spacingPx = arrowSpacingPx,
            headLenPx = arrowHeadLenPx,
            headAngleDeg = arrowHeadAngleDeg,
            strokeWidth = arrowStrokeWidth,
            color = color
        )
    }
}

/**
 * Your existing arrow helper (keep it if you already have it).
 */
private fun DrawScope.drawArrowsAlongLine(
    start: Offset,
    end: Offset,
    spacingPx: Float,
    headLenPx: Float,
    headAngleDeg: Float,
    strokeWidth: Float,
    color: Color
) {
    val vx = end.x - start.x
    val vy = end.y - start.y
    val len = sqrt(vx * vx + vy * vy)
    if (len < spacingPx * 1.2f) return

    val ux = vx / len
    val uy = vy / len

    val theta = atan2(uy, ux)
    val headAngle = (headAngleDeg * PI / 180.0).toFloat()

    var d = spacingPx
    while (d < len - spacingPx * 0.6f) {
        val tip = Offset(
            x = start.x + ux * d,
            y = start.y + uy * d
        )

        val a1 = theta + PI.toFloat() - headAngle
        val a2 = theta + PI.toFloat() + headAngle

        val p1 = Offset(
            x = tip.x + cos(a1) * headLenPx,
            y = tip.y + sin(a1) * headLenPx
        )
        val p2 = Offset(
            x = tip.x + cos(a2) * headLenPx,
            y = tip.y + sin(a2) * headLenPx
        )

        drawLine(color = color, start = tip, end = p1, strokeWidth = strokeWidth, cap = StrokeCap.Round)
        drawLine(color = color, start = tip, end = p2, strokeWidth = strokeWidth, cap = StrokeCap.Round)

        d += spacingPx
    }
}

private enum class HereStep {
    FindingCharger,
    RouteReady,
    Moving,
    AwaitingCable,   // arrived → ask user to connect cable
    Charging,        // cable connected → show charging
    Returning,       // going back to original spot
    Completed,       // done + returned
    Cancelled        // cancelled + returned
}

private enum class ReturnReason { Finished, UserCancelled }

private data class ChargingUi(
    val currentPct: Int,
    val targetPct: Int,
    val speedKw: Float,
    val totalPriceUsd: Double,
    val remainingToFullSec: Int
)

@Composable
private fun HereStatusBar(
    step: HereStep,
    progress: Float,
    onCancel: () -> Unit,
    chargingUi: ChargingUi? = null,
    modifier: Modifier = Modifier
) {
    val label = when (step) {
        HereStep.FindingCharger -> "Finding charger..."
        HereStep.RouteReady -> "Route ready..."
        HereStep.Moving -> "Charger moving..."
        HereStep.AwaitingCable -> "Arrived. Connect the cable to the car."
        HereStep.Charging -> "Charging..."
        HereStep.Returning -> "Returning charger to its original spot..."
        HereStep.Completed -> "Charging finished."
        HereStep.Cancelled -> "Cancelled."
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Color.Black.copy(alpha = 0.55f))
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .animateContentSize()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                color = Color.White,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            // ✅ Cancel button (always visible)
            IconButton(
                onClick = onCancel,
                modifier = Modifier.size(28.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Cancel",
                    tint = Color.White
                )
            }
        }

        Spacer(Modifier.height(6.dp))

        // ✅ thin progress bar
        LinearProgressIndicator(
            progress = progress.coerceIn(0f, 1f),
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
                .clip(RoundedCornerShape(999.dp))
        )

        // ✅ expandable charging panel under the bar
        if (chargingUi != null) {
            Spacer(Modifier.height(10.dp))

            val pct = chargingUi.currentPct.coerceIn(0, 100)
            val priceStr = String.format(Locale.US, "$%.2f", chargingUi.totalPriceUsd)

            val etaFull = formatHhMm(chargingUi.remainingToFullSec)


            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.Black.copy(alpha = 0.35f))
                    .padding(10.dp)
            ) {
                Text(
                    text = "Current charge: ${pct}%",
                    color = Color.White,
                    fontSize = 13.sp
                )

                Spacer(Modifier.height(6.dp))

                // "Tesla-like" charging indicator
                Text(
                    text = "Status: Charging...",
                    color = Color.White.copy(alpha = 0.9f),
                    fontSize = 12.sp
                )

                Spacer(Modifier.height(6.dp))

                LinearProgressIndicator(
                    progress = (pct / 100f).coerceIn(0f, 1f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(999.dp))
                )

                Spacer(Modifier.height(10.dp))

                Row(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Speed: ${chargingUi.speedKw.toInt()} kW",
                        color = Color.White,
                        fontSize = 12.sp,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "Total: $priceStr",
                        color = Color.White,
                        fontSize = 12.sp
                    )
                }

                Spacer(Modifier.height(6.dp))

                Text(
                    text = "Remaining to 100%: $etaFull",
                    color = Color.White.copy(alpha = 0.9f),
                    fontSize = 12.sp
                )
            }
        }
    }
}


/**
 * ✅ Forces exact heading based on current polyline segment:
 * right=0°, down=90°, left=180°, up=-90°
 */
private fun segmentHeadingDeg(points: List<Offset>, segmentIndex: Int): Float {
    if (points.size < 2) return 0f
    val i = segmentIndex.coerceIn(0, points.size - 2)
    val a = points[i]
    val b = points[i + 1]

    val dx = b.x - a.x
    val dy = b.y - a.y

    return if (kotlin.math.abs(dx) >= kotlin.math.abs(dy)) {
        // horizontal
        if (dx >= 0f) 0f else 180f
    } else {
        // vertical (Android Y grows downward)
        if (dy >= 0f) 90f else -90f
    }
}

private fun formatHhMm(seconds: Int): String {
    val s = seconds.coerceAtLeast(0)
    val h = s / 3600
    val m = (s % 3600) / 60
    return if (h > 0) String.format(Locale.US, "%dh %02dm", h, m) else String.format(Locale.US, "%dm", m)
}

private fun polylineCornerFractions(points: List<Offset>): List<Float> {
    if (points.size < 2) return listOf(0f, 1f)

    val total = polylineTotalLength(points).coerceAtLeast(0.0001f)
    var acc = 0f

    val out = ArrayList<Float>(points.size)
    out.add(0f)

    for (i in 0 until points.size - 1) {
        acc += distance(points[i], points[i + 1])
        out.add((acc / total).coerceIn(0f, 1f))
    }

    // enforce exact end
    out[out.lastIndex] = 1f
    return out.distinct()
}

private suspend fun animateProgressAlongPolylineCorners(
    anim: Animatable<Float, AnimationVector1D>,
    cornerTs: List<Float>,
    totalLenPx: Float,
    targetT: Float,
    speedPxPerSec: Float,
    cornerPauseMs: Long
) {
    val eps = 1e-4f
    val start = anim.value.coerceIn(0f, 1f)
    val target = targetT.coerceIn(0f, 1f)

    val forward = target > start
    val stops = if (forward) {
        cornerTs.filter { it > start + eps && it <= target + eps }.sorted()
    } else {
        cornerTs.filter { it < start - eps && it >= target - eps }.sortedDescending()
    }

    for ((idx, stop) in stops.withIndex()) {
        val segLenPx = kotlin.math.abs(stop - anim.value) * totalLenPx
        val durationMs = ((segLenPx / speedPxPerSec) * 1000f)
            .roundToInt()
            .coerceIn(250, 20000)

        anim.animateTo(
            targetValue = stop,
            animationSpec = tween(durationMillis = durationMs, easing = FastOutSlowInEasing)
        )

        val isLast = idx == stops.lastIndex
        if (!isLast && cornerPauseMs > 0) delay(cornerPauseMs) // slow/pause at turns
    }

    anim.snapTo(target)
}
