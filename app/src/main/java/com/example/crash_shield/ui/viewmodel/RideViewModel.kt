package com.example.crash_shield.ui.viewmodel

import android.content.Context
import android.location.Location
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.crash_shield.data.model.EmergencyContact
import com.example.crash_shield.data.model.LocationData
import com.example.crash_shield.data.model.RideSession
import com.example.crash_shield.data.model.RideSettings
import com.example.crash_shield.data.repository.RideRepository
import com.example.crash_shield.data.repository.UserRepository
import com.example.crash_shield.data.service.BluetoothManager
import com.example.crash_shield.data.service.ConnectionStatus
import com.example.crash_shield.data.service.EmergencyAlertService
import com.example.crash_shield.data.service.HelmetAlert
import com.example.crash_shield.data.service.LocationService
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

enum class AlertBanner { FALL_RED, TEMP_ORANGE, CLEAR_GREEN }

data class RideState(
    val isRiding: Boolean = false,
    val isPaused: Boolean = false,
    val isConnectingBluetooth: Boolean = false,
    val isBluetoothConnected: Boolean = false,
    val connectionStatus: ConnectionStatus = ConnectionStatus.DISCONNECTED,
    val currentTemperature: Float = 0f,
    val gForce: Float = 0f,
    val humidity: Float = 0f,
    val helmetStatus: String = "OK",
    val rideDuration: Long = 0,
    val pausedDuration: Long = 0,
    val currentLocation: Location? = null,
    val settings: RideSettings = RideSettings(),
    val emergencyContacts: List<EmergencyContact> = emptyList(),
    val sessionId: String? = null,
    val error: String? = null,
    val alertMessage: String? = null,
    val showDurationAlert: Boolean = false,
    val temperatureHistory: List<Float> = emptyList(),
    val showFallDialog: Boolean = false,
    val showHighTempDialog: Boolean = false,
    val alertBanner: AlertBanner? = null,
    val alertCountdown: Int = -1  // -1 = inactive, 1-2 = seconds remaining before auto-send
)

class RideViewModel(private val context: Context) : ViewModel() {
    private val bluetoothManager = BluetoothManager(context)
    private val locationService = LocationService(context)
    private val emergencyAlertService = EmergencyAlertService(context)
    private val rideRepository = RideRepository()
    private val userRepository = UserRepository()

    private val _state = MutableStateFlow(RideState())
    val state: StateFlow<RideState> = _state

    private var helmetDataJob: Job? = null
    private var helmetAlertJob: Job? = null
    private var connectionStatusJob: Job? = null
    private var locationJob: Job? = null
    private var durationJob: Job? = null
    private var alertCountdownJob: Job? = null
    private var currentSession: RideSession? = null
    private var rideStartTime: Long = 0
    private var pauseStartTime: Long = 0
    private var totalPausedTime: Long = 0
    private var hasShownDurationAlert = false

    init {
        loadSettings()
        loadEmergencyContacts()
        observeConnectionStatus()
    }

    private fun observeConnectionStatus() {
        connectionStatusJob = viewModelScope.launch {
            bluetoothManager.connectionStatus.collect { status ->
                _state.value = _state.value.copy(
                    connectionStatus = status,
                    isBluetoothConnected = status == ConnectionStatus.CONNECTED,
                    isConnectingBluetooth = status == ConnectionStatus.CONNECTING ||
                            status == ConnectionStatus.RECONNECTING
                )
                if (status == ConnectionStatus.RECONNECTING) {
                    _state.value = _state.value.copy(alertMessage = "Reconnecting to SmartHelmet...")
                }
                if (status == ConnectionStatus.CONNECTED && helmetDataJob?.isActive != true) {
                    startHelmetCollection()
                }
            }
        }
    }

    private fun loadSettings() {
        viewModelScope.launch {
            try {
                userRepository.getRideSettings().onSuccess { settings ->
                    _state.value = _state.value.copy(settings = settings)
                }
            } catch (e: Exception) {
                _state.value = _state.value.copy(error = "Failed to load settings: ${e.message}")
            }
        }
    }

    private fun loadEmergencyContacts() {
        viewModelScope.launch {
            try {
                userRepository.getEmergencyContacts()
                    .catch { e ->
                        _state.value = _state.value.copy(error = "Failed to load contacts: ${e.message}")
                    }
                    .collect { contacts ->
                        _state.value = _state.value.copy(emergencyContacts = contacts)
                    }
            } catch (e: Exception) {
                _state.value = _state.value.copy(error = "Error loading contacts: ${e.message}")
            }
        }
    }

    fun connectBluetooth() {
        if (!bluetoothManager.isBluetoothEnabled()) {
            _state.value = _state.value.copy(error = "Bluetooth is disabled. Please enable it first.")
            return
        }
        viewModelScope.launch {
            try {
                _state.value = _state.value.copy(error = null)
                val result = bluetoothManager.connectToHelmet()
                result.fold(
                    onSuccess = {
                        _state.value = _state.value.copy(alertMessage = "SmartHelmet connected!")
                    },
                    onFailure = { error ->
                        _state.value = _state.value.copy(error = error.message ?: "Bluetooth connection failed")
                    }
                )
            } catch (e: Exception) {
                _state.value = _state.value.copy(error = "Connection error: ${e.message}")
            }
        }
    }

    fun disconnectBluetooth() {
        helmetDataJob?.cancel()
        helmetAlertJob?.cancel()
        bluetoothManager.disconnect()
        _state.value = _state.value.copy(
            gForce = 0f,
            humidity = 0f,
            helmetStatus = "OK",
            currentTemperature = 0f,
            alertBanner = null
        )
    }

    private fun startHelmetCollection() {
        helmetDataJob?.cancel()
        helmetDataJob = viewModelScope.launch {
            bluetoothManager.helmetData
                .catch { e ->
                    _state.value = _state.value.copy(error = "Sensor read error: ${e.message}")
                }
                .collect { data ->
                    val shouldTrack = _state.value.isRiding && !_state.value.isPaused
                    val history = if (shouldTrack) {
                        _state.value.temperatureHistory.takeLast(20) + data.temperature
                    } else {
                        _state.value.temperatureHistory
                    }
                    _state.value = _state.value.copy(
                        currentTemperature = data.temperature,
                        gForce = data.gForce,
                        humidity = data.humidity,
                        helmetStatus = data.status,
                        temperatureHistory = history
                    )
                    if (shouldTrack) {
                        checkTemperatureAlert(data.temperature)
                        updateSession(data.temperature)
                    }
                }
        }

        helmetAlertJob?.cancel()
        helmetAlertJob = viewModelScope.launch {
            bluetoothManager.helmetAlert
                .catch { /* non-critical */ }
                .collect { alert ->
                    when (alert) {
                        is HelmetAlert.FallDetected -> handleFallAlert()
                        is HelmetAlert.HighTemperature -> handleHighTempAlert()
                        is HelmetAlert.Cleared -> handleAlertCleared()
                        else -> {}
                    }
                }
        }
    }

    fun startRide() {
        if (!_state.value.isBluetoothConnected) {
            _state.value = _state.value.copy(error = "Please connect to SmartHelmet first")
            return
        }
        if (!locationService.hasLocationPermission()) {
            _state.value = _state.value.copy(error = "Location permission required")
            return
        }
        if (!locationService.isLocationEnabled()) {
            _state.value = _state.value.copy(error = "Please turn ON GPS in device settings")
            return
        }
        if (_state.value.emergencyContacts.isEmpty()) {
            _state.value = _state.value.copy(error = "Please add at least one emergency contact")
            return
        }

        viewModelScope.launch {
            try {
                val location = locationService.getCurrentLocation()
                val session = RideSession(
                    startTime = System.currentTimeMillis(),
                    startLocation = location?.let { LocationData(it.latitude, it.longitude) }
                )
                rideRepository.startRide(session).fold(
                    onSuccess = { sessionId ->
                        currentSession = session.copy(id = sessionId)
                        rideStartTime = System.currentTimeMillis()
                        totalPausedTime = 0
                        hasShownDurationAlert = false
                        _state.value = _state.value.copy(
                            isRiding = true,
                            isPaused = false,
                            sessionId = sessionId,
                            error = null,
                            alertMessage = "Ride started! Stay safe!",
                            temperatureHistory = emptyList()
                        )
                        startRideMonitoring()
                    },
                    onFailure = { error ->
                        _state.value = _state.value.copy(error = error.message ?: "Failed to start ride")
                    }
                )
            } catch (e: Exception) {
                _state.value = _state.value.copy(error = "Failed to start ride: ${e.message}")
            }
        }
    }

    private fun startRideMonitoring() {
        locationJob = viewModelScope.launch {
            try {
                locationService.getLocationUpdates()
                    .catch { /* Location errors are not critical */ }
                    .collect { location ->
                        _state.value = _state.value.copy(currentLocation = location)
                    }
            } catch (_: Exception) {}
        }

        durationJob = viewModelScope.launch {
            try {
                while (_state.value.isRiding) {
                    if (!_state.value.isPaused) {
                        val actualRideTime = System.currentTimeMillis() - rideStartTime - totalPausedTime
                        _state.value = _state.value.copy(rideDuration = actualRideTime)
                        checkDurationAlert(actualRideTime)
                    } else {
                        val pausedTime = System.currentTimeMillis() - pauseStartTime
                        _state.value = _state.value.copy(pausedDuration = pausedTime)
                    }
                    delay(1000)
                }
            } catch (e: Exception) {
                _state.value = _state.value.copy(error = "Duration tracking error: ${e.message}")
            }
        }
    }

    private fun checkTemperatureAlert(temperature: Float) {
        if (temperature >= _state.value.settings.maxTemperature) {
            _state.value = _state.value.copy(alertMessage = "High Temperature! Take a break.")
        }
    }

    private fun checkDurationAlert(duration: Long) {
        val durationMinutes = duration / 60000
        if (durationMinutes >= _state.value.settings.maxRideDuration &&
            !hasShownDurationAlert && !_state.value.isPaused
        ) {
            hasShownDurationAlert = true
            _state.value = _state.value.copy(showDurationAlert = true)
        }
    }

    private fun handleFallAlert() {
        if (!_state.value.isRiding) return
        vibratePhone(2000L)
        playAlertTone(2000)
        _state.value = _state.value.copy(showFallDialog = true, alertBanner = AlertBanner.FALL_RED)
        startAlertCountdown(isFall = true)
    }

    private fun handleHighTempAlert() {
        if (!_state.value.isRiding) return
        vibratePhone(1000L)
        _state.value = _state.value.copy(showHighTempDialog = true, alertBanner = AlertBanner.TEMP_ORANGE)
        startAlertCountdown(isFall = false)
    }

    private fun handleAlertCleared() {
        if (!_state.value.isRiding) return
        cancelAlertCountdown()
        _state.value = _state.value.copy(
            showFallDialog = false,
            showHighTempDialog = false,
            alertBanner = AlertBanner.CLEAR_GREEN
        )
        viewModelScope.launch {
            delay(3000)
            if (_state.value.alertBanner == AlertBanner.CLEAR_GREEN) {
                _state.value = _state.value.copy(alertBanner = null)
            }
        }
    }

    private fun startAlertCountdown(isFall: Boolean) {
        alertCountdownJob?.cancel()
        alertCountdownJob = viewModelScope.launch {
            for (i in 2 downTo 1) {
                _state.value = _state.value.copy(alertCountdown = i)
                delay(1000)
            }
            // Countdown reached zero — auto-send without user interaction
            _state.value = _state.value.copy(alertCountdown = 0)
            sendEmergencyAlert()
            _state.value = _state.value.copy(
                alertCountdown = -1,
                showFallDialog = if (isFall) false else _state.value.showFallDialog,
                showHighTempDialog = if (!isFall) false else _state.value.showHighTempDialog
            )
        }
    }

    private fun cancelAlertCountdown() {
        alertCountdownJob?.cancel()
        alertCountdownJob = null
        _state.value = _state.value.copy(alertCountdown = -1)
    }

    // User pressed "Send Message" — send immediately and cancel countdown
    fun sendAlertAndDismissFall() {
        cancelAlertCountdown()
        _state.value = _state.value.copy(showFallDialog = false)
        sendEmergencyAlert()
    }

    fun sendAlertAndDismissHighTemp() {
        cancelAlertCountdown()
        _state.value = _state.value.copy(showHighTempDialog = false)
        sendEmergencyAlert()
    }

    // User pressed "I'm OK" — cancel countdown, no alert sent
    fun dismissFallDialog() {
        cancelAlertCountdown()
        _state.value = _state.value.copy(showFallDialog = false)
    }

    fun dismissHighTempDialog() {
        cancelAlertCountdown()
        _state.value = _state.value.copy(showHighTempDialog = false)
    }

    fun pauseRide() {
        pauseStartTime = System.currentTimeMillis()
        _state.value = _state.value.copy(
            isPaused = true,
            showDurationAlert = false,
            alertMessage = "Ride paused. Take your time to rest!"
        )
    }

    fun resumeRide() {
        val pauseDuration = System.currentTimeMillis() - pauseStartTime
        totalPausedTime += pauseDuration
        hasShownDurationAlert = false
        _state.value = _state.value.copy(
            isPaused = false,
            pausedDuration = 0,
            alertMessage = "Ride resumed. Stay safe!"
        )
    }

    fun dismissDurationAlert() {
        _state.value = _state.value.copy(showDurationAlert = false)
    }

    private suspend fun updateSession(temperature: Float) {
        try {
            currentSession?.let { session ->
                val updated = session.copy(
                    maxTemperatureRecorded = maxOf(session.maxTemperatureRecorded, temperature),
                    totalDuration = System.currentTimeMillis() - session.startTime
                )
                currentSession = updated
                rideRepository.updateRide(session.id, updated)
            }
        } catch (_: Exception) {}
    }

    fun sendEmergencyAlert() {
        viewModelScope.launch {
            try {
                val contacts = _state.value.emergencyContacts
                if (contacts.isEmpty()) {
                    _state.value = _state.value.copy(error = "No emergency contacts available")
                    return@launch
                }
                emergencyAlertService.sendEmergencyAlert(
                    contacts,
                    _state.value.settings.customMessage,
                    _state.value.currentLocation
                ).fold(
                    onSuccess = {
                        currentSession = currentSession?.copy(emergencyTriggered = true)
                        _state.value = _state.value.copy(
                            alertMessage = "Emergency alert sent to ${contacts.size} contacts!"
                        )
                    },
                    onFailure = { error ->
                        _state.value = _state.value.copy(error = error.message ?: "Failed to send alert")
                    }
                )
            } catch (e: Exception) {
                _state.value = _state.value.copy(error = "Emergency alert error: ${e.message}")
            }
        }
    }

    fun stopRide() {
        viewModelScope.launch {
            try {
                cancelAlertCountdown()
                locationJob?.cancel()
                durationJob?.cancel()

                currentSession?.let { session ->
                    val location = _state.value.currentLocation
                    rideRepository.endRide(
                        session.id,
                        session.copy(
                            endTime = System.currentTimeMillis(),
                            endLocation = location?.let { LocationData(it.latitude, it.longitude) },
                            totalDuration = System.currentTimeMillis() - session.startTime
                        )
                    )
                }

                if (_state.value.isPaused) {
                    totalPausedTime += System.currentTimeMillis() - pauseStartTime
                }

                _state.value = RideState(
                    isBluetoothConnected = _state.value.isBluetoothConnected,
                    connectionStatus = _state.value.connectionStatus,
                    currentTemperature = _state.value.currentTemperature,
                    gForce = _state.value.gForce,
                    humidity = _state.value.humidity,
                    helmetStatus = _state.value.helmetStatus,
                    settings = _state.value.settings,
                    emergencyContacts = _state.value.emergencyContacts,
                    alertMessage = "Ride ended! Total time: ${_state.value.rideDuration / 60000} minutes"
                )

                rideStartTime = 0
                totalPausedTime = 0
                hasShownDurationAlert = false
            } catch (e: Exception) {
                _state.value = _state.value.copy(error = "Error ending ride: ${e.message}")
            }
        }
    }

    private fun vibratePhone(durationMs: Long) {
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                vm.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(durationMs)
            }
        } catch (_: Exception) {}
    }

    private fun playAlertTone(durationMs: Int = 2000) {
        try {
            val toneGen = ToneGenerator(AudioManager.STREAM_ALARM, 100)
            toneGen.startTone(ToneGenerator.TONE_CDMA_EMERGENCY_RINGBACK, durationMs)
            viewModelScope.launch {
                delay((durationMs + 200).toLong())
                toneGen.release()
            }
        } catch (_: Exception) {}
    }

    fun clearAlert() {
        _state.value = _state.value.copy(alertMessage = null)
    }

    fun clearError() {
        _state.value = _state.value.copy(error = null)
    }

    override fun onCleared() {
        super.onCleared()
        alertCountdownJob?.cancel()
        helmetDataJob?.cancel()
        helmetAlertJob?.cancel()
        connectionStatusJob?.cancel()
        locationJob?.cancel()
        durationJob?.cancel()
        bluetoothManager.disconnect()
    }
}
