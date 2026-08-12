package com.umn.wezzon.data

import android.util.Log
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject

/**
 * A BSM frame received over the WebSocket — either our own message
 * echoed back (round-trip confirmation), or another connected vehicle's
 * position, broadcast by the server. [sourceId] tells the caller which:
 * compare it against this device's own sourceId to tell the two apart.
 */
data class ReceivedBsm(
    val sourceId: String?,
    val msgCnt: Long?,
    val userId: String?,
    val lat: Double?,
    val lon: Double?,
    val headingDeg: Double?,
    val speedMps: Double?
)

/**
 * WebSocket client to the GopherTester server's `/ws` endpoint.
 *
 * Speaks the same JSON wire protocol GopherTester's own client uses
 * (see GopherTester/server/main.py -> handle_message): each connection
 * identifies itself with a `phone` query param, and every frame is a
 * JSON object shaped like:
 *   { "request_id", "timestamp", "target": {sourceId, destinationId, action}, "payload": {...} }
 *
 * The server echoes every "bsm_data" frame back to its own sender as a
 * round-trip confirmation, so this client parses incoming frames too
 * (not just fire-and-forget uplink) and exposes them via [received].
 */
class BsmUplinkClient(
    private val serverWsUrl: String = DEFAULT_WS_URL
) {
    companion object {
        private const val TAG = "BsmUplinkClient"

        // GopherTester server for BSM streaming.
        const val DEFAULT_WS_URL = "wss://app.cv2x.org/ws"
    }

    private val httpClient = OkHttpClient.Builder()
        .pingInterval(20, TimeUnit.SECONDS)
        // The server also advertises HTTP/2 (h2) and HTTP/3 (QUIC) via ALPN
        // on the same port; WebSocket upgrades rely on plain HTTP/1.1
        // Upgrade semantics, so force HTTP/1.1 here to avoid ALPN picking h2
        // and breaking the handshake (was failing with a non-101 response).
        .protocols(listOf(Protocol.HTTP_1_1))
        .build()

    @Volatile private var socket: WebSocket? = null

    // True only between a real onOpen and the next onFailure/onClosed —
    // lets callers cheaply check "are we actually connected right now"
    // before doing any work, rather than assuming a connection exists
    // just because connect() was called.
    @Volatile var isOpen: Boolean = false
        private set

    private val _status = MutableSharedFlow<String>(
        replay = 1,
        extraBufferCapacity = 8,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val status = _status.asSharedFlow()

    private val _received = MutableSharedFlow<ReceivedBsm>(
        replay = 1,
        extraBufferCapacity = 16,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val received = _received.asSharedFlow()

    /** No-op if already connected or a connection attempt is in flight. */
    fun connect(sourceId: String) {
        if (socket != null) return

        val url = "$serverWsUrl?phone=${sourceId}"
        val request = Request.Builder().url(url).build()
        _status.tryEmit("connecting")

        socket = httpClient.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                Log.d(TAG, "onOpen")
                isOpen = true
                _status.tryEmit("open")
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                val bsm = parseIncoming(text)
                if (bsm != null) {
                    // Log every downlink arrival (not throttled, unlike the
                    // uplink's once-per-second log) — the volume is the same
                    // (~10/sec) but seeing every timestamp is what makes
                    // gaps/drops in the echo visible, since this side is
                    // genuinely network-round-trip-dependent unlike the
                    // locally-timed uplink.
                    Log.d(TAG, "onMessage recv msgCnt=${bsm.msgCnt} at ${System.currentTimeMillis()}")
                }
                bsm?.let { _received.tryEmit(it) }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                Log.w(TAG, "onFailure: ${t.message}")
                isOpen = false
                _status.tryEmit("failure:${t.message ?: "unknown"}")
                socket = null
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                Log.d(TAG, "onClosed: $code $reason")
                isOpen = false
                _status.tryEmit("closed:$code:$reason")
                socket = null
            }
        })
    }

    /** Returns true if the frame was queued (not necessarily delivered). */
    fun send(json: String): Boolean {
        val current = socket ?: return false
        return current.send(json)
    }

    fun close() {
        socket?.close(1000, "done")
        socket = null
    }

    /** Extracts the fields the bottom status panel needs from an echoed bsm_data frame. */
    private fun parseIncoming(text: String): ReceivedBsm? {
        return try {
            val root = JSONObject(text)
            val targetObj = root.optJSONObject("target")
            val action = targetObj?.optString("action")
            if (action != "bsm_data") return null
            val frameSourceId = targetObj?.optString("sourceId")

            val core = root.optJSONObject("payload")
                ?.optJSONObject("bsm")
                ?.optJSONObject("core")
                ?: return null

            fun optDoubleOrNull(key: String): Double? {
                val v = core.opt(key) ?: return null
                return v.toString().toDoubleOrNull()
            }

            ReceivedBsm(
                sourceId = frameSourceId,
                msgCnt = if (core.has("msgCnt")) core.optLong("msgCnt") else null,
                userId = if (core.has("userId")) core.optString("userId") else null,
                lat = optDoubleOrNull("lat"),
                lon = optDoubleOrNull("lon"),
                headingDeg = optDoubleOrNull("headingDeg"),
                speedMps = optDoubleOrNull("speedMps")
            )
        } catch (t: Throwable) {
            Log.w(TAG, "parseIncoming error: ${t.message}")
            null
        }
    }
}