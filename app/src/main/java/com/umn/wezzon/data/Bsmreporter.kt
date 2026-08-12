package com.umn.wezzon.data

import java.time.Instant
import java.time.ZoneOffset
import java.util.Locale
import java.util.UUID
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject

/**
 * A single GPS/heading sample used to build a BSM report.
 * `headingDeg` is the GPS course-over-ground when the fix actually had
 * one — null otherwise, in which case the send loop falls back to a
 * live compass reading polled fresh on every tick (see [BsmReporter.start]),
 * rather than baking a stale compass snapshot into the sample here.
 * `elevM`/`accuracyM` are optional since not every location fix has them.
 */
data class BsmSample(
    val lat: Double,
    val lon: Double,
    val speedMps: Float,
    val headingDeg: Float?,
    val elevM: Double? = null,
    val accuracyM: Float? = null
)

/**
 * The exact payload just transmitted on a given tick — the "uplink" side
 * of the status panel, emitted the instant the frame is sent (not after
 * any network round trip), so it can be shown alongside the "downlink"
 * (server echo) with no artificial display lag between the two.
 */
data class SentBsm(
    val msgCnt: Long,
    val userId: String?,
    val lat: Double?,
    val lon: Double?,
    val headingDeg: Double?,
    val speedMps: Double?
)

/**
 * Streams a J2735-style Basic Safety Message (BSM) to the GopherTester
 * server at a fixed rate (default 10 Hz), even when the underlying GPS
 * fix hasn't changed since the last tick — the requirement is a steady
 * 10Hz cadence, not "send only on update".
 *
 * Wire format sent to the server (matches GopherTester's existing
 * request_id/target/payload envelope, with a new "bsm_data" action):
 * {
 *   "request_id": "...", "timestamp": "...",
 *   "target": {"sourceId": <sourceId>, "destinationId": <targetId>, "action": "bsm_data"},
 *   "payload": {
 *     "bsm": {
 *       "text": "core{msgCnt=...,tmpId=...,...},partII=...,regional=0,security=...",
 *       "core": {...same fields, individually...},
 *       "partII": "1[vehicleSafetyExt(133B)]", "regional": 0, "security": "signed/signer=digest"
 *     }
 *   }
 * }
 *
 * NOTE — pairing: this uses the same "phone" identity scheme GopherTester's
 * own A/B test flow uses. To receive this stream on a GopherTester device,
 * open GopherTester and set "Your phone number" to [targetId].
 */
class BsmReporter(
    private val sourceId: String = DEFAULT_SOURCE_ID,
    private val targetId: String = DEFAULT_TARGET_ID,
    private val client: BsmUplinkClient = BsmUplinkClient()
) {
    companion object {
        const val DEFAULT_SOURCE_ID = "wezzon-vehicle-01"
        const val DEFAULT_TARGET_ID = "46547754"

        private const val RATE_HZ = 10
        private const val PERIOD_MS = 1000L / RATE_HZ
        private const val TAG = "BsmReporter"

        // Set to true to print every single tick's message to Logcat
        // (useful while actively debugging cadence/content — otherwise
        // only every 10th tick is printed, to avoid flooding the log).
        private const val LOG_EVERY_TICK = true
    }

    // Plain ever-increasing message counter — starts at 0 and just keeps
    // going for the lifetime of the app run. No wraparound: the exact
    // number sent to the server is the exact number that comes back and
    // gets displayed, permanently traceable, never reset.
    private var msgCnt = 0L

    // Temporary vehicle ID, stable for this app run (matches the
    // 4-byte/8-hex-char format from the example, e.g. "F98AFE17").
    private val tmpId: String = Random.nextBytes(4).joinToString("") { "%02X".format(it) }

    // The sourceId actually used for the WebSocket connection and every
    // outgoing message. Suffixed with tmpId so multiple WezzOn devices
    // never collide on the server's single connection-per-sourceId table
    // — without this, two devices both using the bare DEFAULT_SOURCE_ID
    // would fight over one connection slot, and the server couldn't
    // reliably broadcast either one's position to the other.
    val mySourceId: String = "$sourceId-$tmpId"

    private var job: Job? = null

    private val _sent = MutableSharedFlow<SentBsm>(
        replay = 1,
        extraBufferCapacity = 16,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    /** The exact payload of the most recently transmitted frame (uplink side). */
    val sentUpdates = _sent.asSharedFlow()

    /** Frames the server has echoed back for this sender (downlink side), same cadence. */
    val receivedUpdates get() = client.received

    /** Raw connection status ("connecting", "open", "failure:...", "closed:..."). */
    val connectionStatus get() = client.status

    /** True only while genuinely connected right now. */
    val isConnected get() = client.isOpen

    /**
     * Starts the 10Hz send loop on [scope]. [sample] is polled on every
     * tick for the latest known location/heading — pass a lambda that
     * reads whatever "last known" state your app already tracks (it can
     * return null before the first GPS fix; the message is still sent
     * with "unavailable" fields, as required). [userId] is polled the
     * same way for the persisted per-device UUID (may be null briefly on
     * startup, before it's loaded from disk). [liveHeading] is also
     * polled fresh every tick — used as the heading whenever the current
     * [sample] has no real GPS course-over-ground (`headingDeg == null`),
     * so the fallback reflects the live compass reading at send-time
     * rather than a stale value frozen at the last GPS fix.
     */
    fun start(
        scope: CoroutineScope,
        sample: () -> BsmSample?,
        userId: () -> String? = { null },
        liveHeading: () -> Float = { 0f }
    ) {
        if (job?.isActive == true) return
        job = scope.launch {
            var tick = 0L
            // Fixed-rate scheduling: each tick targets an absolute time
            // (startTime + tick * PERIOD_MS) rather than just "sleep
            // PERIOD_MS after finishing work". A plain delay(PERIOD_MS)
            // after each send would make the real cycle time
            // (processing time + PERIOD_MS) — always a little slower than
            // 10Hz. Tracking absolute target times corrects for that drift,
            // holding a precise 10.0Hz average — while clamping the delay
            // to never go negative still guarantees this never exceeds
            // 10 messages/sec even if a tick runs long.
            val startTime = System.currentTimeMillis()

            while (isActive) {
                client.connect(mySourceId) // no-op if already connected/connecting

                // Only build, send, and count a message on ticks where
                // we're actually connected. This is the fix for msgCnt
                // silently racing ahead during a disconnect: previously
                // it incremented every 100ms regardless of connection
                // state, so after e.g. 34 seconds offline it had already
                // climbed ~340, and the first message to actually get
                // through after reconnecting carried that inflated
                // number — a big, confusing jump that had nothing to do
                // with real messages sent. Now, while disconnected, we
                // just wait for the next tick and try again — msgCnt
                // stays exactly where it was.
                if (isConnected) {
                    val currentSample = sample()
                    val currentUserId = userId()
                    // Always the live compass reading, polled fresh this
                    // exact tick — deliberately matches whatever the map's
                    // floating label is showing right now, with no GPS
                    // course-over-ground override.
                    val effectiveHeadingDeg = liveHeading()
                    val json = buildBsmJson(currentSample, currentUserId, effectiveHeadingDeg)
                    val queued = client.send(json)

                    // Emit the uplink side immediately (same tick as the
                    // send call itself), so the UI can show "just sent"
                    // alongside "just echoed back" with no artificial gap.
                    _sent.tryEmit(
                        SentBsm(
                            msgCnt = msgCnt,
                            userId = currentUserId,
                            lat = currentSample?.lat,
                            lon = currentSample?.lon,
                            headingDeg = effectiveHeadingDeg.toDouble(),
                            speedMps = currentSample?.speedMps?.toDouble()
                        )
                    )

                    // Log once per second (every 10th tick at 10Hz), not
                    // every frame, so you can watch it running without
                    // flooding Logcat. NOTE: this only affects what gets
                    // PRINTED here — every counted tick still builds and
                    // sends a real message with a sequential msgCnt.
                    // Change LOG_EVERY_TICK to true to print all of them.
                    if (LOG_EVERY_TICK || tick % RATE_HZ == 0L) {
                        android.util.Log.d(
                            TAG,
                            "tick=$tick queued=$queued msgCnt=$msgCnt -> $json"
                        )
                    }
                } else if (LOG_EVERY_TICK) {
                    android.util.Log.d(TAG, "tick=$tick SKIPPED (not connected)")
                }
                tick++

                val nextTargetTime = startTime + tick * PERIOD_MS
                val remainingDelay = nextTargetTime - System.currentTimeMillis()
                delay(remainingDelay.coerceAtLeast(0L))
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
        client.close()
    }

    /** Milliseconds within the current UTC minute (0..59999), per J2735 DSecond. */
    private fun secMarkNow(): Int {
        val now = Instant.now()
        val secondOfMinute = now.atZone(ZoneOffset.UTC).second
        val millisPart = (now.toEpochMilli() % 1000L).toInt()
        return (secondOfMinute * 1000) + millisPart
    }

    private fun buildBsmJson(sample: BsmSample?, userId: String?, headingDeg: Float): String {
        val secMark = secMarkNow()
        msgCnt += 1

        val userIdText = userId ?: "unavailable"
        // NOTE: converted to km/h here (not left as raw m/s) so it matches
        // CARLA's own display convention for direct comparison during
        // testing. The JSON key is kept as "speedMps" unchanged, for wire
        // compatibility with existing parsers (GopherTester's CSV logger
        // expects that exact key) — only the VALUE it carries changed.
        val speedKmh = (sample?.speedMps ?: 0f) * 3.6f
        val latText = sample?.lat?.let { String.format(Locale.US, "%.7f", it) } ?: "unavailable"
        val lonText = sample?.lon?.let { String.format(Locale.US, "%.7f", it) } ?: "unavailable"
        val elevText = sample?.elevM?.let { String.format(Locale.US, "%.1fm", it) } ?: "unavailable"
        val accuracyText = sample?.accuracyM?.let {
            // We only have a single horizontal-accuracy radius from FusedLocationProvider,
            // not the full semi-major/semi-minor/orientation error ellipse J2735 defines,
            // so we reuse it for both axes with 0 orientation as a reasonable approximation.
            val r = Math.round(it)
            "$r/$r/0"
        } ?: "unavailable"
        val speedText = String.format(Locale.US, "%.2fkm/h", speedKmh)
        val headingText = String.format(Locale.US, "%.3fdeg", headingDeg)

        // Human-readable form matching the exact bracket format requested.
        val coreText = "core{" +
            "msgCnt=$msgCnt," +
            "tmpId=$tmpId," +
            "userId=$userIdText," +
            "secMark=$secMark," +
            "lat=$latText," +
            "lon=$lonText," +
            "elev=$elevText," +
            "accuracy=$accuracyText," +
            "tx=unavailable," +
            "speed=$speedText," +
            "heading=$headingText," +
            "steeringRaw=127," +
            "accel=unavailable," +
            "brakes=0x00:unavailable/unavailable/unavailable/unavailable/unavailable," +
            "size=unavailable" +
            "}"
        val fullText = "$coreText,partII=1[vehicleSafetyExt(133B)],regional=0,security=signed/signer=digest"

        val core = JSONObject().apply {
            put("msgCnt", msgCnt)
            put("tmpId", tmpId)
            put("userId", userIdText)
            put("secMark", secMark)
            put("lat", latText)
            put("lon", lonText)
            put("elev", elevText)
            put("accuracy", accuracyText)
            put("tx", "unavailable")
            put("speedMps", speedKmh.toDouble())
            put("headingDeg", headingDeg.toDouble())
            put("steeringRaw", 127)
            put("accel", "unavailable")
            put("brakes", "0x00:unavailable/unavailable/unavailable/unavailable/unavailable")
            put("size", "unavailable")
        }

        val bsm = JSONObject().apply {
            put("text", fullText)
            put("core", core)
            put("partII", "1[vehicleSafetyExt(133B)]")
            put("regional", 0)
            put("security", "signed/signer=digest")
        }

        val payload = JSONObject().apply {
            put("bsm", bsm)
        }

        val target = JSONObject().apply {
            put("sourceId", mySourceId)
            put("destinationId", targetId)
            put("action", "bsm_data")
        }

        return JSONObject().apply {
            put("request_id", UUID.randomUUID().toString())
            put("timestamp", Instant.now().toString())
            put("target", target)
            put("payload", payload)
        }.toString()
    }
}