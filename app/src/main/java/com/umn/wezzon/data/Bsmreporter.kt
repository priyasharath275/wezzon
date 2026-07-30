package com.umn.wezzon.data

import java.time.Instant
import java.time.ZoneOffset
import java.util.Locale
import java.util.UUID
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject

/**
 * A single GPS/heading sample used to build a BSM report.
 * `elevM`/`accuracyM` are optional since not every location fix has them.
 */
data class BsmSample(
    val lat: Double,
    val lon: Double,
    val speedMps: Float,
    val headingDeg: Float,
    val elevM: Double? = null,
    val accuracyM: Float? = null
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
    }

    // 7-bit rolling message counter, per J2735 (wraps 0..127).
    private var msgCnt = 0

    // Temporary vehicle ID, stable for this app run (matches the
    // 4-byte/8-hex-char format from the example, e.g. "F98AFE17").
    private val tmpId: String = Random.nextBytes(4).joinToString("") { "%02X".format(it) }

    private var job: Job? = null

    /**
     * Starts the 10Hz send loop on [scope]. [sample] is polled on every
     * tick for the latest known location/heading — pass a lambda that
     * reads whatever "last known" state your app already tracks (it can
     * return null before the first GPS fix; the message is still sent
     * with "unavailable" fields, as required). [userId] is polled the
     * same way for the persisted per-device UUID (may be null briefly on
     * startup, before it's loaded from disk).
     */
    fun start(
        scope: CoroutineScope,
        sample: () -> BsmSample?,
        userId: () -> String? = { null }
    ) {
        if (job?.isActive == true) return
        job = scope.launch {
            var tick = 0L
            while (isActive) {
                client.connect(sourceId) // no-op if already connected/connecting
                val json = buildBsmJson(sample(), userId())
                val queued = client.send(json)

                // Log once per second (every 10th tick at 10Hz), not every
                // frame, so you can watch it running without flooding Logcat.
                // Set to true temporarily to print every single frame.
                if (tick % RATE_HZ == 0L) {
                    android.util.Log.d(
                        TAG,
                        "tick=$tick queued=$queued msgCnt=$msgCnt -> $json"
                    )
                }
                tick++

                delay(PERIOD_MS)
            }
        }
    }

    /** Frames the server has echoed back for this sender, at the same 10Hz cadence. */
    val receivedUpdates get() = client.received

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

    private fun buildBsmJson(sample: BsmSample?, userId: String?): String {
        val secMark = secMarkNow()
        msgCnt = (msgCnt + 1) % 128

        val userIdText = userId ?: "unavailable"
        val speedMps = sample?.speedMps ?: 0f
        val headingDeg = sample?.headingDeg ?: 0f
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
        val speedText = String.format(Locale.US, "%.2fm/s", speedMps)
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
            put("speedMps", speedMps.toDouble())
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
            put("sourceId", sourceId)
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