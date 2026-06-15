package com.example.crash_shield.ui.screens.ride

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.crash_shield.data.service.ConnectionStatus
import com.example.crash_shield.data.service.LocationService
import com.example.crash_shield.ui.viewmodel.AlertBanner
import com.example.crash_shield.ui.viewmodel.RideViewModel
import com.example.crash_shield.ui.viewmodel.RideViewModelFactory
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.rememberMultiplePermissionsState
import com.patrykandpatrick.vico.compose.cartesian.CartesianChartHost
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberBottomAxis
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberStartAxis
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.rememberCartesianChart
import com.patrykandpatrick.vico.core.cartesian.data.CartesianChartModelProducer
import com.patrykandpatrick.vico.core.cartesian.data.lineSeries
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalPermissionsApi::class)
@Composable
fun ActiveRideScreen(onNavigateBack: () -> Unit) {
    val context = LocalContext.current
    val viewModel: RideViewModel = viewModel(factory = RideViewModelFactory(context))
    val state by viewModel.state.collectAsState()
    val locationService = remember { LocationService(context) }
    val snackbarHostState = remember { SnackbarHostState() }

    // Location permissions
    val locationPermissions = rememberMultiplePermissionsState(
        permissions = listOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
    )

    // Bluetooth permissions (Android 12+)
    val bluetoothPermissions = rememberMultiplePermissionsState(
        permissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            listOf(
                Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.BLUETOOTH_SCAN
            )
        } else emptyList()
    )
    val hasBluetoothPermissions = bluetoothPermissions.allPermissionsGranted

    // SMS permission — only required when there are SMS-type contacts
    val smsPermission = rememberMultiplePermissionsState(
        permissions = listOf(Manifest.permission.SEND_SMS)
    )
    val hasSmsContacts = state.emergencyContacts.any { it.contactType == "SMS" }
    val hasSmsPermission = smsPermission.allPermissionsGranted

    var isLocationEnabled by remember { mutableStateOf(locationService.isLocationEnabled()) }
    LaunchedEffect(Unit) {
        while (true) {
            isLocationEnabled = locationService.isLocationEnabled()
            kotlinx.coroutines.delay(2000)
        }
    }

    LaunchedEffect(state.error) {
        state.error?.let {
            snackbarHostState.showSnackbar(it, duration = SnackbarDuration.Long)
            viewModel.clearError()
        }
    }

    LaunchedEffect(state.alertMessage) {
        state.alertMessage?.let {
            snackbarHostState.showSnackbar(it, duration = SnackbarDuration.Long)
            viewModel.clearAlert()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Active Ride")
                        if (state.isRiding) {
                            Text(
                                text = if (state.isPaused) "Paused - Take a rest" else "Riding in progress...",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (state.isPaused) MaterialTheme.colorScheme.tertiary
                                else MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.Default.ArrowBack, "Back")
                    }
                },
                actions = {
                    ConnectionStatusDot(state.connectionStatus)
                    Spacer(Modifier.width(8.dp))
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = if (state.isPaused)
                        MaterialTheme.colorScheme.tertiaryContainer
                    else MaterialTheme.colorScheme.primaryContainer
                )
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // Alert banner pinned at top
            AlertBannerView(banner = state.alertBanner)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (!state.isRiding) {
                    SetupCard(
                        connectionStatus = state.connectionStatus,
                        hasBluetoothPermissions = hasBluetoothPermissions,
                        hasLocationPermission = locationPermissions.allPermissionsGranted,
                        isLocationEnabled = isLocationEnabled,
                        emergencyContactsCount = state.emergencyContacts.size,
                        hasSmsContacts = hasSmsContacts,
                        hasSmsPermission = hasSmsPermission,
                        onConnectBluetooth = {
                            if (hasBluetoothPermissions) viewModel.connectBluetooth()
                            else bluetoothPermissions.launchMultiplePermissionRequest()
                        },
                        onDisconnectBluetooth = { viewModel.disconnectBluetooth() },
                        onRequestLocationPermission = { locationPermissions.launchMultiplePermissionRequest() },
                        onOpenLocationSettings = {
                            context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                        },
                        onRequestSmsPermission = { smsPermission.launchMultiplePermissionRequest() },
                        onStartRide = { viewModel.startRide() }
                    )
                } else {
                    if (state.isPaused) {
                        PausedBanner(
                            pausedDuration = state.pausedDuration,
                            onResume = { viewModel.resumeRide() },
                            onStop = { viewModel.stopRide() }
                        )
                    }

                    HelmetDataCard(
                        gForce = state.gForce,
                        temperature = state.currentTemperature,
                        humidity = state.humidity,
                        helmetStatus = state.helmetStatus,
                        connectionStatus = state.connectionStatus
                    )

                    TemperatureCardWithGraph(
                        temperature = state.currentTemperature,
                        maxTemperature = state.settings.maxTemperature,
                        temperatureHistory = state.temperatureHistory,
                        isPaused = state.isPaused
                    )

                    RideStatsCard(
                        duration = state.rideDuration,
                        maxDuration = state.settings.maxRideDuration,
                        location = state.currentLocation?.let { LocationService.getLocationString(it) },
                        isPaused = state.isPaused
                    )

                    if (!state.isPaused) {
                        ControlsCard(
                            onSendEmergencyAlert = { viewModel.sendEmergencyAlert() },
                            onPauseRide = { viewModel.pauseRide() },
                            onStopRide = { viewModel.stopRide() },
                            emergencyContactsCount = state.emergencyContacts.size
                        )
                    }
                }

                Spacer(modifier = Modifier.height(100.dp))
            }
        }
    }

    // Duration alert dialog
    if (state.showDurationAlert) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissDurationAlert() },
            icon = {
                Icon(
                    Icons.Default.AccessTime,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(48.dp)
                )
            },
            title = { Text("Ride Duration Limit Reached!", fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text("You've been riding for ${state.settings.maxRideDuration} minutes.")
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "It's recommended to take a break to prevent fatigue.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            },
            confirmButton = {
                Button(onClick = { viewModel.pauseRide(); viewModel.dismissDurationAlert() }) {
                    Icon(Icons.Default.Pause, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Take a Rest")
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissDurationAlert() }) { Text("Continue Riding") }
            }
        )
    }

    // Fall detected dialog
    if (state.showFallDialog) {
        AlertDialog(
            onDismissRequest = { /* require explicit action */ },
            icon = {
                Icon(Icons.Default.Warning, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(48.dp))
            },
            title = {
                Text("Fall Detected!", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.error)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Fall Detected! Rider may need help!")
                    if (state.alertCountdown > 0) {
                        CountdownBar(
                            countdown = state.alertCountdown,
                            accentColor = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.sendAlertAndDismissFall() },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Icon(Icons.Default.Send, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Send Message")
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissFallDialog() }) { Text("I'm OK") }
            }
        )
    }

    // High temperature dialog
    if (state.showHighTempDialog) {
        AlertDialog(
            onDismissRequest = { /* require explicit action */ },
            icon = {
                Icon(Icons.Default.Thermostat, null, tint = Color(0xFFFF9800), modifier = Modifier.size(48.dp))
            },
            title = {
                Text("High Temperature Alert!", fontWeight = FontWeight.Bold, color = Color(0xFFE65100))
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("The helmet temperature is dangerously high. Please stop and cool down.")
                    if (state.alertCountdown > 0) {
                        CountdownBar(
                            countdown = state.alertCountdown,
                            accentColor = Color(0xFFE65100)
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.sendAlertAndDismissHighTemp() },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE65100))
                ) {
                    Icon(Icons.Default.Send, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Send Message")
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissHighTempDialog() }) { Text("I'm OK") }
            }
        )
    }
}

// ─── Countdown bar shown inside alert dialogs ──────────────────────────────

@Composable
fun CountdownBar(countdown: Int, accentColor: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Auto-sending in ${countdown}s...",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = accentColor
            )
            Surface(
                shape = CircleShape,
                color = accentColor,
                modifier = Modifier.size(28.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        "$countdown",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White
                    )
                }
            }
        }
        LinearProgressIndicator(
            progress = { countdown / 10f },
            modifier = Modifier.fillMaxWidth(),
            color = accentColor
        )
    }
}

// ─── Connection status indicator (dot in AppBar) ───────────────────────────

@Composable
fun ConnectionStatusDot(status: ConnectionStatus) {
    val dotColor = when (status) {
        ConnectionStatus.CONNECTED -> Color(0xFF4CAF50)
        ConnectionStatus.RECONNECTING -> Color(0xFFFFC107)
        else -> Color(0xFFF44336)
    }
    val label = when (status) {
        ConnectionStatus.CONNECTED -> "Connected"
        ConnectionStatus.CONNECTING -> "Connecting..."
        ConnectionStatus.RECONNECTING -> "Reconnecting..."
        ConnectionStatus.DISCONNECTED -> "Disconnected"
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Spacer(Modifier.width(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall)
    }
}

// ─── Alert banner ──────────────────────────────────────────────────────────

@Composable
fun AlertBannerView(banner: AlertBanner?) {
    AnimatedVisibility(
        visible = banner != null,
        enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut()
    ) {
        banner?.let {
            val (bgColor, message) = when (it) {
                AlertBanner.FALL_RED -> Color(0xFFD32F2F) to "FALL DETECTED! Check on the rider!"
                AlertBanner.TEMP_ORANGE -> Color(0xFFE65100) to "HIGH TEMPERATURE ALERT!"
                AlertBanner.CLEAR_GREEN -> Color(0xFF2E7D32) to "All Clear"
            }
            Surface(color = bgColor, modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = message,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                )
            }
        }
    }
}

// ─── Helmet sensor data card ───────────────────────────────────────────────

@Composable
fun HelmetDataCard(
    gForce: Float,
    temperature: Float,
    humidity: Float,
    helmetStatus: String,
    connectionStatus: ConnectionStatus
) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Helmet Sensors", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                ConnectionStatusDot(connectionStatus)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceAround
            ) {
                SensorItem(
                    icon = Icons.Default.Speed,
                    value = String.format("%.2f", gForce),
                    label = "G-Force",
                    color = when {
                        gForce > 3.5f -> MaterialTheme.colorScheme.error
                        gForce > 2.5f -> Color(0xFFFF9800)
                        else -> MaterialTheme.colorScheme.primary
                    }
                )
                SensorItem(
                    icon = Icons.Default.Thermostat,
                    value = "${String.format("%.1f", temperature)}°C",
                    label = "Temperature"
                )
                SensorItem(
                    icon = Icons.Default.WaterDrop,
                    value = "${String.format("%.1f", humidity)}%",
                    label = "Humidity"
                )
                SensorItem(
                    icon = if (helmetStatus == "OK") Icons.Default.CheckCircle else Icons.Default.Warning,
                    value = helmetStatus,
                    label = "Status",
                    color = if (helmetStatus == "OK") Color(0xFF4CAF50) else MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
fun SensorItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    value: String,
    label: String,
    color: Color = MaterialTheme.colorScheme.primary
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(28.dp))
        Spacer(Modifier.height(4.dp))
        Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = color)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// ─── Setup card ────────────────────────────────────────────────────────────

@Composable
fun SetupCard(
    connectionStatus: ConnectionStatus,
    hasBluetoothPermissions: Boolean,
    hasLocationPermission: Boolean,
    isLocationEnabled: Boolean,
    emergencyContactsCount: Int,
    hasSmsContacts: Boolean,
    hasSmsPermission: Boolean,
    onConnectBluetooth: () -> Unit,
    onDisconnectBluetooth: () -> Unit,
    onRequestLocationPermission: () -> Unit,
    onOpenLocationSettings: () -> Unit,
    onRequestSmsPermission: () -> Unit,
    onStartRide: () -> Unit
) {
    val isConnected = connectionStatus == ConnectionStatus.CONNECTED
    val isConnecting = connectionStatus == ConnectionStatus.CONNECTING ||
            connectionStatus == ConnectionStatus.RECONNECTING

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text("Ride Safety Checklist", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(
                "Complete ALL 4 steps to start your ride",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                fontWeight = FontWeight.SemiBold
            )
            HorizontalDivider()

            // Step 1: Bluetooth
            ChecklistItem(
                icon = Icons.Default.Bluetooth,
                title = "1. Helmet Connection",
                description = when (connectionStatus) {
                    ConnectionStatus.CONNECTED -> "Connected to SmartHelmet"
                    ConnectionStatus.CONNECTING -> "Connecting..."
                    ConnectionStatus.RECONNECTING -> "Reconnecting..."
                    ConnectionStatus.DISCONNECTED -> "Not connected"
                },
                isComplete = isConnected,
                action = when {
                    isConnected -> {
                        {
                            OutlinedButton(onClick = onDisconnectBluetooth) {
                                Icon(Icons.Default.BluetoothDisabled, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Disconnect")
                            }
                        }
                    }
                    isConnecting -> {
                        { CircularProgressIndicator(modifier = Modifier.size(24.dp)) }
                    }
                    !hasBluetoothPermissions -> {
                        {
                            Button(onClick = onConnectBluetooth) {
                                Text("Grant BT Permission")
                            }
                        }
                    }
                    else -> {
                        {
                            Button(onClick = onConnectBluetooth) {
                                Icon(Icons.Default.Bluetooth, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Connect Helmet")
                            }
                        }
                    }
                }
            )

            // Step 2: Location permission
            ChecklistItem(
                icon = Icons.Default.CheckCircle,
                title = "2. Location Permission",
                description = if (hasLocationPermission) "Permission granted" else "Permission needed",
                isComplete = hasLocationPermission,
                action = if (!hasLocationPermission) {
                    { Button(onClick = onRequestLocationPermission) { Text("Grant Permission") } }
                } else null
            )

            // Step 3: GPS
            ChecklistItem(
                icon = Icons.Default.GpsFixed,
                title = "3. GPS Services",
                description = if (isLocationEnabled) "GPS is ON" else "GPS is OFF - Turn it on!",
                isComplete = isLocationEnabled,
                action = if (!isLocationEnabled) {
                    {
                        Button(
                            onClick = onOpenLocationSettings,
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                        ) {
                            Icon(Icons.Default.GpsFixed, null)
                            Spacer(Modifier.width(4.dp))
                            Text("Turn ON GPS")
                        }
                    }
                } else null
            )

            // Step 4: Emergency contacts
            ChecklistItem(
                icon = Icons.Default.Contacts,
                title = "4. Emergency Contacts",
                description = if (emergencyContactsCount > 0) "$emergencyContactsCount contact(s) added" else "No contacts added",
                isComplete = emergencyContactsCount > 0
            )

            // Step 5: SMS permission — only shown when at least one SMS contact exists
            if (hasSmsContacts) {
                ChecklistItem(
                    icon = Icons.Default.Sms,
                    title = "5. SMS Permission",
                    description = if (hasSmsPermission) "SMS permission granted" else "Permission needed to auto-send SMS alerts",
                    isComplete = hasSmsPermission,
                    action = if (!hasSmsPermission) {
                        {
                            Button(onClick = onRequestSmsPermission) {
                                Text("Grant SMS")
                            }
                        }
                    } else null
                )
            }

            HorizontalDivider()

            val smsReady = !hasSmsContacts || hasSmsPermission
            val allComplete = isConnected && hasLocationPermission && isLocationEnabled && emergencyContactsCount > 0 && smsReady

            Button(
                onClick = onStartRide,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                enabled = allComplete,
                colors = if (allComplete) ButtonDefaults.buttonColors()
                else ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            ) {
                Icon(
                    if (allComplete) Icons.Default.DirectionsBike else Icons.Default.Block,
                    null
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (allComplete) "START RIDE" else "COMPLETE ALL STEPS FIRST",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            if (!allComplete) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Complete all checklist items above before starting your ride.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(12.dp),
                        textAlign = TextAlign.Center,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

// ─── Paused banner ─────────────────────────────────────────────────────────

@Composable
fun PausedBanner(pausedDuration: Long, onResume: () -> Unit, onStop: () -> Unit) {
    val minutes = (pausedDuration / 60000).toInt()
    val seconds = ((pausedDuration % 60000) / 1000).toInt()

    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(Icons.Default.Pause, null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.onTertiaryContainer)
            Spacer(Modifier.height(8.dp))
            Text("Ride Paused", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onTertiaryContainer)
            Text("Rest time: ${String.format("%02d:%02d", minutes, seconds)}", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onTertiaryContainer)
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = onResume, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.PlayArrow, null)
                    Spacer(Modifier.width(4.dp))
                    Text("Resume")
                }
                OutlinedButton(onClick = onStop, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Stop, null)
                    Spacer(Modifier.width(4.dp))
                    Text("End Ride")
                }
            }
        }
    }
}

// ─── Temperature card with chart ───────────────────────────────────────────

@Composable
fun TemperatureCardWithGraph(
    temperature: Float,
    maxTemperature: Float,
    temperatureHistory: List<Float>,
    isPaused: Boolean
) {
    val tempColor = when {
        temperature >= maxTemperature -> MaterialTheme.colorScheme.error
        temperature >= maxTemperature - 1 -> Color(0xFFFFA726)
        else -> MaterialTheme.colorScheme.primary
    }

    val pulse by rememberInfiniteTransition(label = "pulse").animateFloat(
        initialValue = if (temperature >= maxTemperature && !isPaused) 0.95f else 1f,
        targetValue = if (temperature >= maxTemperature && !isPaused) 1.05f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(600, easing = EaseInOut),
            repeatMode = RepeatMode.Reverse
        ),
        label = "temp_pulse"
    )

    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .scale(if (temperature >= maxTemperature && !isPaused) pulse else 1f),
        colors = CardDefaults.elevatedCardColors(
            containerColor = when {
                temperature >= maxTemperature && !isPaused -> MaterialTheme.colorScheme.errorContainer
                isPaused -> MaterialTheme.colorScheme.surfaceVariant
                else -> MaterialTheme.colorScheme.surface
            }
        )
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Thermostat, null, modifier = Modifier.size(48.dp), tint = tempColor)
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "${temperature.roundToInt()}°C",
                        style = MaterialTheme.typography.displayMedium,
                        fontWeight = FontWeight.Bold,
                        color = tempColor
                    )
                    Text("Head Temperature", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            Spacer(Modifier.height(16.dp))

            if (temperatureHistory.size >= 2) {
                TemperatureGraph(temperatureHistory = temperatureHistory, maxTemperature = maxTemperature)
            }

            Spacer(Modifier.height(12.dp))

            LinearProgressIndicator(
                progress = { (temperature / maxTemperature).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth(),
                color = tempColor
            )

            Spacer(Modifier.height(8.dp))
            Text("Limit: ${maxTemperature.roundToInt()}°C", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

            if (temperature >= maxTemperature && !isPaused) {
                Spacer(Modifier.height(12.dp))
                Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.error) {
                    Text(
                        "TEMPERATURE HIGH - TAKE A BREAK!",
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        color = MaterialTheme.colorScheme.onError,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
fun TemperatureGraph(temperatureHistory: List<Float>, maxTemperature: Float) {
    val modelProducer = remember { CartesianChartModelProducer() }
    LaunchedEffect(temperatureHistory) {
        modelProducer.runTransaction { lineSeries { series(temperatureHistory) } }
    }
    Card(
        modifier = Modifier.fillMaxWidth().height(180.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
    ) {
        CartesianChartHost(
            chart = rememberCartesianChart(
                rememberLineCartesianLayer(),
                startAxis = rememberStartAxis(),
                bottomAxis = rememberBottomAxis()
            ),
            modelProducer = modelProducer,
            modifier = Modifier.padding(8.dp)
        )
    }
}

// ─── Checklist item ────────────────────────────────────────────────────────

@Composable
fun ChecklistItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    description: String,
    isComplete: Boolean,
    action: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isComplete) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                modifier = Modifier.size(32.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column {
                Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
                Text(
                    description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isComplete) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    fontWeight = if (isComplete) FontWeight.Normal else FontWeight.SemiBold
                )
            }
        }
        action?.invoke()
    }
}

// ─── Ride stats card ───────────────────────────────────────────────────────

@Composable
fun RideStatsCard(duration: Long, maxDuration: Long, location: String?, isPaused: Boolean) {
    val minutes = (duration / 60000).toInt()
    val seconds = ((duration % 60000) / 1000).toInt()

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("Ride Stats", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                StatItem(
                    icon = Icons.Default.Timer,
                    value = String.format("%02d:%02d", minutes, seconds),
                    label = "Duration",
                    color = if (isPaused) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
                )
                StatItem(
                    icon = Icons.Default.Flag,
                    value = "${maxDuration}m",
                    label = "Max Duration",
                    color = MaterialTheme.colorScheme.secondary
                )
            }
            if (location != null) {
                HorizontalDivider()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.LocationOn, null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (isPaused) "Location tracking paused" else "Location tracking active",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
fun StatItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    value: String,
    label: String,
    color: Color = MaterialTheme.colorScheme.primary
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, null, tint = color, modifier = Modifier.size(32.dp))
        Spacer(Modifier.height(4.dp))
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = color)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// ─── Controls card ─────────────────────────────────────────────────────────

@Composable
fun ControlsCard(
    onSendEmergencyAlert: () -> Unit,
    onPauseRide: () -> Unit,
    onStopRide: () -> Unit,
    emergencyContactsCount: Int
) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Controls", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Button(
                onClick = onSendEmergencyAlert,
                modifier = Modifier.fillMaxWidth().height(56.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                enabled = emergencyContactsCount > 0
            ) {
                Icon(Icons.Default.Warning, null)
                Spacer(Modifier.width(8.dp))
                Text("Send Emergency Alert")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = onPauseRide, modifier = Modifier.weight(1f).height(56.dp)) {
                    Icon(Icons.Default.Pause, null)
                    Spacer(Modifier.width(4.dp))
                    Text("Pause")
                }
                OutlinedButton(onClick = onStopRide, modifier = Modifier.weight(1f).height(56.dp)) {
                    Icon(Icons.Default.Stop, null)
                    Spacer(Modifier.width(4.dp))
                    Text("End")
                }
            }
        }
    }
}
