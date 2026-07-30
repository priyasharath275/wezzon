package com.umn.wezzon.data

import android.util.Log
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener

/**
 * Minimal WebSocket client to the GopherTester server's `/ws` endpoint.
 *
 * Speaks the same JSON wire protocol GopherTester's own client uses
 * (see GopherTester/server/main.py -> handle_message): each connection
 * identifies itself with a `phone` query param, and every frame is a
 * JSON object shaped like:
 *   { "request_id", "timestamp", "target": {sourceId, destinationId, action}, "payload": {...} }
 *
 * This client is one-way (uplink only) — it doesn't need to parse
 * server replies for BSM streaming, so incoming frames are ignored.
 */
class BsmUplinkClient(
    private val serverWsUrl: String = DEFAULT_WS_URL
) {
    companion object {
        private const val TAG = "BsmUplinkClient"

        // Same deployed GopherTester server the GopherTester app itself uses
        // (see GopherTester/app/.../data/QuicClient.kt -> SERVER_BASE), just
        // over its plain WebSocket endpoint instead of HTTP/3.
        const val DEFAULT_WS_URL = "wss://gophertester.farhadsoleimani.com/ws"
    }

    private val httpClient = OkHttpClient.Builder()
        .pingInterval(20, TimeUnit.SECONDS)
        .build()

    @Volatile private var socket: WebSocket? = null

    private val _status = MutableSharedFlow<String>(
        replay = 1,
        extraBufferCapacity = 8,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val status = _status.asSharedFlow()

    /** No-op if already connected or a connection attempt is in flight. */
    fun connect(sourceId: String) {
        if (socket != null) return

        val url = "$serverWsUrl?phone=${sourceId}"
        val request = Request.Builder().url(url).build()
        _status.tryEmit("connecting")

        socket = httpClient.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                Log.d(TAG, "onOpen")
                _status.tryEmit("open")
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                // One-way uplink; server replies (identity, etc.) aren't needed here.
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                Log.w(TAG, "onFailure: ${t.message}")
                _status.tryEmit("failure:${t.message ?: "unknown"}")
                socket = null
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                Log.d(TAG, "onClosed: $code $reason")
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
}