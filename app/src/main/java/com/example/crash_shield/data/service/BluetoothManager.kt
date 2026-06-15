package com.example.crash_shield.data.service

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import android.content.Context
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.*
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.util.UUID

data class HelmetData(
    val gForce: Float = 0f,
    val temperature: Float = 0f,
    val humidity: Float = 0f,
    val status: String = "OK"
)

sealed class HelmetAlert {
    object None : HelmetAlert()
    object FallDetected : HelmetAlert()
    object HighTemperature : HelmetAlert()
    object Cleared : HelmetAlert()
}

enum class ConnectionStatus {
    DISCONNECTED, CONNECTING, CONNECTED, RECONNECTING
}

class BluetoothManager(private val context: Context) {

    companion object {
        private const val DEVICE_NAME = "SmartHelmet"
        private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
        private const val RECONNECT_DELAY_MS = 3000L
    }

    private val btManager =
        context.getSystemService(Context.BLUETOOTH_SERVICE) as android.bluetooth.BluetoothManager
    private val bluetoothAdapter: BluetoothAdapter? = btManager.adapter

    private var socket: BluetoothSocket? = null
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var readerJob: Job? = null
    private var shouldReconnect = false

    private val _connectionStatus = MutableStateFlow(ConnectionStatus.DISCONNECTED)
    val connectionStatus: StateFlow<ConnectionStatus> = _connectionStatus.asStateFlow()

    private val _helmetData = MutableSharedFlow<HelmetData>(
        replay = 1,
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val helmetData: SharedFlow<HelmetData> = _helmetData.asSharedFlow()

    private val _helmetAlert = MutableSharedFlow<HelmetAlert>(
        extraBufferCapacity = 16,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val helmetAlert: SharedFlow<HelmetAlert> = _helmetAlert.asSharedFlow()

    fun isBluetoothEnabled(): Boolean = bluetoothAdapter?.isEnabled == true

    @SuppressLint("MissingPermission")
    suspend fun connectToHelmet(): Result<Boolean> {
        if (bluetoothAdapter == null) {
            return Result.failure(Exception("Bluetooth not supported on this device"))
        }
        if (!bluetoothAdapter.isEnabled) {
            return Result.failure(Exception("Bluetooth is disabled. Please enable it first."))
        }
        val device = bluetoothAdapter.bondedDevices?.find { it.name == DEVICE_NAME }
            ?: return Result.failure(
                Exception("Please pair SmartHelmet in Bluetooth settings first")
            )
        return connectToDevice(device)
    }

    @SuppressLint("MissingPermission")
    private suspend fun connectToDevice(device: BluetoothDevice): Result<Boolean> =
        withContext(Dispatchers.IO) {
            try {
                _connectionStatus.value = ConnectionStatus.CONNECTING
                closeSocket()
                val newSocket = device.createRfcommSocketToServiceRecord(SPP_UUID)
                bluetoothAdapter?.cancelDiscovery()
                newSocket.connect()
                socket = newSocket
                shouldReconnect = true
                _connectionStatus.value = ConnectionStatus.CONNECTED
                startReading()
                Result.success(true)
            } catch (e: IOException) {
                _connectionStatus.value = ConnectionStatus.DISCONNECTED
                Result.failure(Exception("Connection failed: ${e.message}"))
            } catch (e: Exception) {
                _connectionStatus.value = ConnectionStatus.DISCONNECTED
                Result.failure(Exception("Connection error: ${e.message}"))
            }
        }

    private fun startReading() {
        readerJob?.cancel()
        readerJob = scope.launch(Dispatchers.IO) {
            try {
                // 8192-byte buffer so partial lines never stall in the OS buffer
                val reader = BufferedReader(InputStreamReader(socket!!.inputStream), 8192)
                // Tight loop — readLine() blocks on IO until a full line arrives,
                // then returns immediately. No delay/sleep here.
                while (isActive) {
                    val line = reader.readLine() ?: break
                    processLine(line.trim())
                }
            } catch (e: IOException) {
                if (shouldReconnect) scheduleReconnect()
            }
        }
    }

    // Non-suspending: tryEmit never blocks the reader loop
    private fun processLine(line: String) {
        when {
            line == "ALERT:FALL DETECTED!" -> _helmetAlert.tryEmit(HelmetAlert.FallDetected)
            line == "ALERT:HIGH TEMPERATURE!" -> _helmetAlert.tryEmit(HelmetAlert.HighTemperature)
            line == "Alert cleared." -> _helmetAlert.tryEmit(HelmetAlert.Cleared)
            line.startsWith("G:") -> parseDataLine(line)
        }
    }

    private fun parseDataLine(line: String) {
        // Each part is trimmed individually to strip \r or stray whitespace
        // that ESP32 Serial.println() can embed inside a token.
        // toFloatOrNull() per field: one bad token no longer drops the whole line.
        val parts = line.split(" ")
        var gForce = 0f
        var temperature = 0f
        var humidity = 0f
        var status = "OK"
        for (part in parts) {
            val token = part.trim()
            when {
                token.startsWith("G:") -> token.removePrefix("G:").toFloatOrNull()?.let { gForce = it }
                token.startsWith("T:") -> token.removePrefix("T:").toFloatOrNull()?.let { temperature = it }
                token.startsWith("H:") -> token.removePrefix("H:").toFloatOrNull()?.let { humidity = it }
                token.startsWith("S:") -> status = token.removePrefix("S:").ifBlank { status }
            }
        }
        _helmetData.tryEmit(HelmetData(gForce, temperature, humidity, status))
    }

    @SuppressLint("MissingPermission")
    private fun scheduleReconnect() {
        _connectionStatus.value = ConnectionStatus.RECONNECTING
        scope.launch {
            delay(RECONNECT_DELAY_MS)
            if (shouldReconnect) {
                val device = bluetoothAdapter?.bondedDevices?.find { it.name == DEVICE_NAME }
                if (device != null) connectToDevice(device)
                else _connectionStatus.value = ConnectionStatus.DISCONNECTED
            }
        }
    }

    fun disconnect() {
        shouldReconnect = false
        readerJob?.cancel()
        closeSocket()
        _connectionStatus.value = ConnectionStatus.DISCONNECTED
    }

    private fun closeSocket() {
        try { socket?.close() } catch (_: IOException) {}
        socket = null
    }

    fun isHelmetConnected(): Boolean = _connectionStatus.value == ConnectionStatus.CONNECTED

    // Legacy compatibility flows used by existing monitoring code
    fun getTemperatureUpdates(): Flow<Float> = helmetData.map { it.temperature }
    fun getFallDetectionUpdates(): Flow<Boolean> =
        helmetAlert.map { it is HelmetAlert.FallDetected }
}
