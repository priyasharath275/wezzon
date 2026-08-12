package com.umn.wezzon.ui.home

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.HandlerThread
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Looper
import androidx.appcompat.content.res.AppCompatResources
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.graphics.createBitmap
import androidx.core.graphics.toColorInt
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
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
import com.google.maps.android.compose.rememberCameraPositionState
import com.google.maps.android.compose.rememberUpdatedMarkerState
import com.umn.wezzon.R
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp
import com.umn.wezzon.data.DeviceIdentity
import java.util.Locale
import kotlin.math.max
import kotlinx.coroutines.launch

/**
 * Plain map screen: shows the device's current GPS location as a
 * car icon. No parking lots, reservations, or charging overlays.
 */
@Composable
fun HomeScreen(
    viewModel: HomeViewModel
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // Load (or create) the persisted per-device UUID once, then hand it to
    // the ViewModel so the 10Hz BSM loop can start including it.
    LaunchedEffect(Unit) {
        val id = DeviceIdentity.getOrCreate(context)
        viewModel.setDeviceUserId(id)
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

    // Dedicated background thread for location callbacks. Using
    // Looper.getMainLooper() here previously meant the callback competed
    // with Compose recomposition work for main-thread time — if the UI
    // was busy (e.g. recomposing on every incoming downlink message, up
    // to 10x/sec), the queued location callback could get starved
    // indefinitely, even though the request itself registered successfully
    // and other apps (Google Maps) had no trouble getting fixes.
    val locationHandlerThread = remember {
        HandlerThread("WezzOnLocationThread").apply { start() }
    }
    DisposableEffect(Unit) {
        onDispose { locationHandlerThread.quitSafely() }
    }

    // --------- CONTINUOUS GPS TRACKING → drives the car marker on the map ----------
    var hasCenteredOnFirstFix by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        val fineGranted = ActivityCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarseGranted = ActivityCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        if (!fineGranted && !coarseGranted) {
            onDispose { }
        } else {
            val locationRequest = LocationRequest.Builder(
                Priority.PRIORITY_HIGH_ACCURACY,
                2_000L // update roughly every 2 seconds
            ).setMinUpdateIntervalMillis(1_000L).build()

            val callback = object : LocationCallback() {
                override fun onLocationResult(result: LocationResult) {
                    val location = result.lastLocation
                    android.util.Log.d(
                        "HomeScreen",
                        "onLocationResult: lastLocation=$location " +
                            "(lat=${location?.latitude}, lon=${location?.longitude})"
                    )
                    if (location == null) return
                    viewModel.updateLocation(
                        lat = location.latitude,
                        lng = location.longitude,
                        speedMps = if (location.hasSpeed()) location.speed else null
                    )
                    viewModel.reportBsmSample(
                        lat = location.latitude,
                        lon = location.longitude,
                        speedMps = if (location.hasSpeed()) location.speed else 0f,
                        gpsHeadingDeg = if (location.hasBearing()) location.bearing else null,
                        elevM = if (location.hasAltitude()) location.altitude else null,
                        accuracyM = if (location.hasAccuracy()) location.accuracy else null
                    )

                    if (!hasCenteredOnFirstFix) {
                        val latLng = LatLng(location.latitude, location.longitude)
                        scope.launch {
                            hasCenteredOnFirstFix = true
                            cameraPositionState.animate(
                                CameraUpdateFactory.newLatLngZoom(latLng, 16f)
                            )
                        }
                    }
                }
            }

            fusedLocationClient.requestLocationUpdates(
                locationRequest,
                callback,
                locationHandlerThread.looper
            ).addOnSuccessListener {
                android.util.Log.d("HomeScreen", "requestLocationUpdates: registered successfully")
            }.addOnFailureListener { e ->
                // This is the silent-failure case: permission can be granted
                // at the app level while system-wide Location/GPS is toggled
                // off, or Google Play services location settings are
                // unsatisfied — requestLocationUpdates fails here instead of
                // ever calling onLocationResult, with no other visible error.
                android.util.Log.e("HomeScreen", "requestLocationUpdates FAILED: ${e.message}", e)
            }

            onDispose {
                fusedLocationClient.removeLocationUpdates(callback)
            }
        }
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

    Box(modifier = Modifier.fillMaxSize()) {
        // ---------- MAP ----------
        GoogleMap(
            modifier = Modifier.fillMaxSize(),
            cameraPositionState = cameraPositionState,
            properties = MapProperties(
                isMyLocationEnabled = false,
                mapType = mapType
            ),
            uiSettings = uiSettings
        ) {
            val zoom = cameraPositionState.position.zoom
            LaunchedEffect(zoom) {
                viewModel.onCameraZoomChanged(zoom)
            }

            val dotDiameterDp = 22f
            val carIcon: BitmapDescriptor = remember {
                createDotIcon(context, android.graphics.Color.RED, dotDiameterDp)
            }
            // Other vehicles get a contrasting color by default, so your
            // own dot is visually distinct from everyone else's.
            val otherCarIcon: BitmapDescriptor = remember {
                createDotIcon(context, android.graphics.Color.parseColor("#1E88E5"), dotDiameterDp)
            }
            // South-direction vehicles specifically get a red dot too (same
            // red as "You"), for easy visual tracking against east/west/
            // north -- identified by "south" appearing in the sourceId
            // (e.g. "carla-vehicle-vehicle_south-XXXX"), since that's the
            // only identifying info WezzOn receives about each vehicle.
            val southCarIcon: BitmapDescriptor = remember {
                createDotIcon(context, android.graphics.Color.RED, dotDiameterDp)
            }

            // Dot's on-screen pixel height, used to place the label just
            // above it. A dot has no rotation, so this is a fixed size
            // (unlike the old car icon, which scaled with zoom).
            val carHeightPx = with(LocalDensity.current) { dotDiameterDp.dp.toPx() }
            val labelGapPx = with(LocalDensity.current) { 6.dp.toPx() }

            // Own position: a plain red dot, no rotation (nothing to face),
            // no floating label — the label belongs to other vehicles only.
            state.userLocation?.let { userLatLng ->
                val carMarkerState = rememberUpdatedMarkerState(userLatLng)

                Marker(
                    state = carMarkerState,
                    icon = carIcon,
                    anchor = Offset(0.5f, 0.5f),
                    flat = true,
                    title = "You"
                )
            }

            // ---------- OTHER VEHICLES: every other device currently broadcasting ----------
            state.otherVehicles.values.forEach { vehicle ->
                key(vehicle.sourceId) {
                    val otherLatLng = LatLng(vehicle.lat, vehicle.lon)
                    val otherCarMarkerState = rememberUpdatedMarkerState(otherLatLng)
                    val otherLabelMarkerState = rememberUpdatedMarkerState(otherLatLng)
                    val isSouth = vehicle.sourceId.contains("south", ignoreCase = true)

                    Marker(
                        state = otherCarMarkerState,
                        icon = if (isSouth) southCarIcon else otherCarIcon,
                        anchor = Offset(0.5f, 0.5f),
                        flat = true,
                        title = vehicle.userId?.take(8) ?: vehicle.sourceId
                    )

                    val otherLabelLines = remember(otherLatLng, vehicle.speedMps, vehicle.headingDeg) {
                        val bearing = vehicle.headingDeg?.toFloat() ?: 0f
                        // NOTE: vehicle.speedMps is already km/h here, not
                        // m/s -- both WezzOn's own uplink and the CARLA
                        // bridge now transmit km/h under that JSON key
                        // (kept for wire compatibility), so no conversion
                        // is applied on receipt; multiplying again here
                        // would silently inflate the displayed value.
                        val speedKmh = (vehicle.speedMps ?: 0.0).toFloat()
                        listOf(
                            formatCardinalLatLon(vehicle.lat, vehicle.lon),
                            String.format(
                                Locale.US,
                                "%.1f km/h  •  %s (%.0f°)",
                                speedKmh,
                                bearingToCardinal(bearing),
                                bearing
                            )
                        )
                    }
                    val otherLabelIcon = remember(otherLabelLines) {
                        createLatLngLabelIcon(context, otherLabelLines)
                    }
                    val otherLabelAnchorV = 1f + (carHeightPx / 2f + labelGapPx) / otherLabelIcon.heightPx

                    Marker(
                        state = otherLabelMarkerState,
                        icon = otherLabelIcon.descriptor,
                        anchor = Offset(0.5f, otherLabelAnchorV),
                        flat = false,
                        zIndex = 1f
                    )
                }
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
                                zoom = 16f,
                                speedMps = if (location.hasSpeed()) location.speed else null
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
    }
}

/**
 * Result of drawing the label: the marker icon plus its pixel
 * height, so the caller can anchor it precisely relative to the car icon.
 */
private data class TextIcon(
    val descriptor: BitmapDescriptor,
    val heightPx: Int
)


/** Nearest 8-point compass direction for a heading in degrees (0 = North). */
private fun bearingToCardinal(bearingDeg: Float): String {
    val directions = arrayOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
    val normalized = ((bearingDeg % 360f) + 360f) % 360f
    val index = ((normalized / 45f) + 0.5f).toInt() % 8
    return directions[index]
}

/**
 * Cardinal lat/lon format, e.g. "46.7833°N, 92.1066°W" — matches the
 * same style the CARLA bridge script uses in its own logs/overlay, so
 * the same position reads identically wherever it's displayed.
 */
private fun formatCardinalLatLon(lat: Double, lon: Double): String {
    val latDir = if (lat >= 0) "N" else "S"
    val lonDir = if (lon >= 0) "E" else "W"
    return String.format(
        Locale.US,
        "%.4f°%s, %.4f°%s",
        kotlin.math.abs(lat), latDir,
        kotlin.math.abs(lon), lonDir
    )
}

/**
 * Draws a small rounded, multi-line label (lat/lng on one line, speed +
 * heading on another) as a bitmap, used as a second marker floating
 * above the car icon.
 */
/**
 * A simple filled circle marker with a white outline for contrast against
 * the map. Used instead of a car-shaped icon so there's no rotation/
 * facing-direction to get visually wrong — a dot looks identical
 * regardless of what heading value comes with it.
 */
private fun createDotIcon(
    context: Context,
    colorArgb: Int,
    diameterDp: Float = 22f
): BitmapDescriptor {
    val density = context.resources.displayMetrics.density
    val diameterPx = (diameterDp * density).toInt().coerceAtLeast(1)
    val strokeWidthPx = 2f * density

    val bitmap = createBitmap(diameterPx, diameterPx)
    val canvas = Canvas(bitmap)
    val radius = diameterPx / 2f

    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = colorArgb
        style = Paint.Style.FILL
    }
    val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = strokeWidthPx
    }

    canvas.drawCircle(radius, radius, radius - strokeWidthPx / 2f, fillPaint)
    canvas.drawCircle(radius, radius, radius - strokeWidthPx / 2f, strokePaint)

    return BitmapDescriptorFactory.fromBitmap(bitmap)
}

private fun createLatLngLabelIcon(context: Context, lines: List<String>): TextIcon {
    val density = context.resources.displayMetrics.density

    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        textSize = 12f * density
        textAlign = Paint.Align.CENTER
    }

    val paddingH = 12f * density
    val paddingV = 6f * density
    val lineSpacing = 2f * density

    val lineBounds = lines.map { line ->
        Rect().also { textPaint.getTextBounds(line, 0, line.length, it) }
    }
    val maxLineWidth = lineBounds.maxOf { it.width() }
    val lineHeight = lineBounds.maxOf { it.height() }.toFloat()
    val totalTextHeight = lineHeight * lines.size + lineSpacing * (lines.size - 1)

    val width = max(1, (maxLineWidth + paddingH * 2).toInt())
    val height = max(1, (totalTextHeight + paddingV * 2).toInt())

    val bitmap = createBitmap(width, height)
    val canvas = Canvas(bitmap)

    val backgroundPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = "#CC1B1B1B".toColorInt()
    }
    val cornerRadius = 8f * density
    val backgroundRect = RectF(0f, 0f, width.toFloat(), height.toFloat())
    canvas.drawRoundRect(backgroundRect, cornerRadius, cornerRadius, backgroundPaint)

    var slotTop = paddingV
    lines.forEachIndexed { index, line ->
        val bounds = lineBounds[index]
        val slotCenterY = slotTop + lineHeight / 2f
        val baseline = slotCenterY - bounds.exactCenterY()
        canvas.drawText(line, width / 2f, baseline, textPaint)
        slotTop += lineHeight + lineSpacing
    }

    return TextIcon(
        descriptor = BitmapDescriptorFactory.fromBitmap(bitmap),
        heightPx = height
    )
}