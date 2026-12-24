package com.example.service

import android.util.Log
import com.example.model.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Client that connects to the MT5 Bridge running on Winlator or VPS,
 * or seamlessly bridges with the high-speed RealisticMarketSimulator.
 */
class Mt5BridgeClient(
    private val scope: CoroutineScope
) {
    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .writeTimeout(4, TimeUnit.SECONDS)
        .build()

    private var webSocket: WebSocket? = null
    private var pingJob: Job? = null
    private var pollingJob: Job? = null

    val simulator = RealisticMarketSimulator(scope)

    private val _connectionMode = MutableStateFlow(ConnectionMode.SIMULATOR)
    val connectionMode = _connectionMode.asStateFlow()

    private val _connectionState = MutableStateFlow<ConnectionState>(
        ConnectionState.Connected("شبیه‌ساز لایو", 12L)
    )
    val connectionState = _connectionState.asStateFlow()

    private val _host = MutableStateFlow("127.0.0.1")
    val host = _host.asStateFlow()

    private val _port = MutableStateFlow(8080)
    val port = _port.asStateFlow()

    private val _brokerUtcOffset = MutableStateFlow(2) // Standard European/Cyprus broker UTC+2
    val brokerUtcOffset = _brokerUtcOffset.asStateFlow()

    init {
        // Start simulator by default so user has instant live charts & trading
        simulator.start()
    }

    fun setBrokerUtcOffset(offset: Int) {
        _brokerUtcOffset.value = offset
    }

    fun setConnectionConfig(mode: ConnectionMode, newHost: String, newPort: Int) {
        _connectionMode.value = mode
        _host.value = newHost
        _port.value = newPort
        connect()
    }

    fun connect() {
        disconnect()

        when (_connectionMode.value) {
            ConnectionMode.SIMULATOR -> {
                simulator.start()
                _connectionState.value = ConnectionState.Connected("شبیه‌ساز لایو", 8L)
            }
            ConnectionMode.WINLATOR -> {
                connectToRemote("127.0.0.1", _port.value)
            }
            ConnectionMode.VPS -> {
                connectToRemote(_host.value, _port.value)
            }
        }
    }

    private fun connectToRemote(targetHost: String, targetPort: Int) {
        _connectionState.value = ConnectionState.Connecting("در حال اتصال به متاتریدر ۵ ($targetHost:$targetPort)...")

        scope.launch(Dispatchers.IO) {
            val wsUrl = "ws://$targetHost:$targetPort/ws"
            val request = Request.Builder().url(wsUrl).build()

            val listener = object : WebSocketListener() {
                var connectStartTime = System.currentTimeMillis()

                override fun onOpen(webSocket: WebSocket, response: Response) {
                    val ping = System.currentTimeMillis() - connectStartTime
                    _connectionState.value = ConnectionState.Connected("$targetHost:$targetPort", ping)
                    this@Mt5BridgeClient.webSocket = webSocket
                    subscribeSymbol(simulator.currentSymbol.value)
                    startPingLoop()
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    handleIncomingMessage(text)
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    Log.w("Mt5BridgeClient", "WS connection failed: ${t.message}. Falling back to HTTP polling/sim.")
                    _connectionState.value = ConnectionState.Error("عدم دسترسی به MT5 در $targetHost:$targetPort. حالت شبیه‌ساز فعال است.")
                    // If remote fails, fallback to local simulator so user experience is not blocked
                    simulator.start()
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    _connectionState.value = ConnectionState.Disconnected
                }
            }

            try {
                webSocket = okHttpClient.newWebSocket(request, listener)
            } catch (e: Exception) {
                _connectionState.value = ConnectionState.Error("خطای اتصال: ${e.message}")
            }
        }
    }

    private fun startPingLoop() {
        pingJob?.cancel()
        pingJob = scope.launch(Dispatchers.IO) {
            while (isActive) {
                delay(3000)
                webSocket?.send("{\"action\":\"ping\"}")
            }
        }
    }

    private fun handleIncomingMessage(text: String) {
        try {
            val json = JSONObject(text)
            val type = json.optString("type")
            when (type) {
                "pong" -> {
                    val ping = json.optLong("ping", 15L)
                    val cur = _connectionState.value
                    if (cur is ConnectionState.Connected) {
                        _connectionState.value = cur.copy(pingMs = ping)
                    }
                }
                "candles" -> {
                    // Parse candles if streaming from EA
                }
                "positions" -> {
                    // Parse positions from EA
                }
            }
        } catch (e: Exception) {
            Log.e("Mt5BridgeClient", "Failed to parse JSON: ${e.message}")
        }
    }

    fun subscribeSymbol(symbol: String) {
        webSocket?.send("{\"action\":\"subscribe\",\"symbol\":\"$symbol\"}")
    }

    fun sendOrder(symbol: String, type: OrderType, lot: Double, sl: Double = 0.0, tp: Double = 0.0) {
        if (_connectionMode.value == ConnectionMode.SIMULATOR || webSocket == null) {
            simulator.openOrder(symbol, type, lot, sl, tp)
            return
        }

        val json = JSONObject().apply {
            put("action", "order")
            put("type", type.name)
            put("symbol", symbol)
            put("lot", lot)
            put("sl", sl)
            put("tp", tp)
        }
        webSocket?.send(json.toString())
    }

    fun closePosition(ticket: Long) {
        if (_connectionMode.value == ConnectionMode.SIMULATOR || webSocket == null) {
            simulator.closePosition(ticket)
            return
        }
        val json = JSONObject().apply {
            put("action", "close")
            put("ticket", ticket)
        }
        webSocket?.send(json.toString())
    }

    fun closeAll() {
        if (_connectionMode.value == ConnectionMode.SIMULATOR || webSocket == null) {
            simulator.closeAllPositions()
            return
        }
        val json = JSONObject().apply {
            put("action", "close_all")
        }
        webSocket?.send(json.toString())
    }

    fun setBreakEven(ticket: Long) {
        if (_connectionMode.value == ConnectionMode.SIMULATOR || webSocket == null) {
            simulator.setBreakEven(ticket)
            return
        }
        val json = JSONObject().apply {
            put("action", "breakeven")
            put("ticket", ticket)
        }
        webSocket?.send(json.toString())
    }

    fun disconnect() {
        pingJob?.cancel()
        pingJob = null
        pollingJob?.cancel()
        pollingJob = null
        try {
            webSocket?.close(1000, "User disconnected")
        } catch (_: Exception) {}
        webSocket = null
        _connectionState.value = ConnectionState.Disconnected
    }
}
