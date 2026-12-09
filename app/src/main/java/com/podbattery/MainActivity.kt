package com.podbattery

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.podbattery.ble.toHex
import com.podbattery.model.AirPodsStatus
import com.podbattery.model.LidState
import com.podbattery.ui.BatteryViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val context = LocalContext.current
            val colors = if (isSystemInDarkTheme()) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            MaterialTheme(colorScheme = colors) { App() }
        }
    }
}

// Android 12 shows notifications without asking; 13+ needs POST_NOTIFICATIONS.
private val NOTIFICATION_PERMISSIONS = buildList {
    add(Manifest.permission.BLUETOOTH_CONNECT)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
}
private val ALL_PERMISSIONS = arrayOf(Manifest.permission.BLUETOOTH_SCAN) + NOTIFICATION_PERMISSIONS

@Composable
private fun App(vm: BatteryViewModel = viewModel()) {
    val context = LocalContext.current
    fun granted(permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    // Scan = see the battery on this screen. Connect + notifications = the connection notification.
    var hasPermission by remember { mutableStateOf(granted(Manifest.permission.BLUETOOTH_SCAN)) }
    var notificationsReady by remember { mutableStateOf(NOTIFICATION_PERMISSIONS.all(::granted)) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        hasPermission = granted(Manifest.permission.BLUETOOTH_SCAN)
        notificationsReady = NOTIFICATION_PERMISSIONS.all(::granted)
    }
    val requestAll = { permissionLauncher.launch(ALL_PERMISSIONS) }
    val enableBluetooth = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {}

    // Scan only while the app is visible.
    LifecycleStartEffect(hasPermission) {
        if (hasPermission) vm.start()
        onStopOrDispose { vm.stop() }
    }

    val state by vm.state.collectAsStateWithLifecycle()
    var showDebug by rememberSaveable { mutableStateOf(false) }

    Scaffold { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
        ) {
            Text("PodBattery", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(16.dp))

            when {
                !hasPermission -> {
                    Text("Nearby devices permission is needed to read the AirPods broadcast.")
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = requestAll) { Text("Grant permissions") }
                }
                state.bluetoothOff -> {
                    Text("Bluetooth is off. Turn it on to read your AirPods' battery.")
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = {
                        // Scanning resumes automatically once Bluetooth is on.
                        if (granted(Manifest.permission.BLUETOOTH_CONNECT)) {
                            enableBluetooth.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
                        } else {
                            context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
                        }
                    }) { Text("Turn on Bluetooth") }
                }
                state.error != null -> {
                    Text(state.error!!, color = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = vm::start) { Text("Retry") }
                }
                state.status == null -> Text("Looking for your AirPods Pro 3… open the case next to the phone.")
                else -> BatteryRow(state.status!!)
            }

            if (hasPermission && !notificationsReady) {
                Spacer(Modifier.height(16.dp))
                Text(
                    "Allow notifications to see the battery whenever your AirPods connect.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(8.dp))
                Button(onClick = requestAll) { Text("Enable notification") }
            }

            Spacer(Modifier.height(24.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Raw packets (debug)", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Switch(checked = showDebug, onCheckedChange = { showDebug = it })
            }
            if (showDebug) {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(state.packets, key = { it.address }) { p ->
                        Column(Modifier.padding(top = 8.dp)) {
                            val ageSec = ((state.now - p.timestamp).coerceAtLeast(0) / 1000)
                            Text(
                                "${p.address}  ·  rssi ${p.rssi}  ·  ${ageSec}s ago",
                                style = MaterialTheme.typography.labelMedium.copy(textDirection = TextDirection.Ltr),
                            )
                            // Force LTR so RTL languages don't reorder the bytes.
                            Text(
                                p.bytes.toHex(),
                                modifier = Modifier.fillMaxWidth(),
                                fontFamily = FontFamily.Monospace,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    textDirection = TextDirection.Ltr,
                                    textAlign = TextAlign.Left,
                                ),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BatteryRow(status: AirPodsStatus) {
    Column {
        val lid = when (status.lid) {
            LidState.OPEN -> "  ·  case open"
            LidState.CLOSED -> "  ·  case closed"
            LidState.UNKNOWN -> ""
        }
        Text("${status.modelName}$lid", style = MaterialTheme.typography.labelLarge)
        Spacer(Modifier.height(8.dp))
        // Left/Right are physical sides, so keep this row left-to-right even in RTL languages.
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BatteryCard("Left", status.left, status.leftCharging, status.leftInEar, Modifier.weight(1f))
                BatteryCard("Case", status.case, status.caseCharging, inEar = false, Modifier.weight(1f))
                BatteryCard("Right", status.right, status.rightCharging, status.rightInEar, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun BatteryCard(
    label: String,
    percent: Int?,
    charging: Boolean,
    inEar: Boolean,
    modifier: Modifier = Modifier,
) {
    Card(modifier) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(label, style = MaterialTheme.typography.labelLarge)
            Text(
                percent?.let { "$it%" } ?: "–",
                style = MaterialTheme.typography.headlineSmall,
            )
            if (charging) Text("charging", style = MaterialTheme.typography.labelSmall)
            if (inEar) Text("in ear", style = MaterialTheme.typography.labelSmall)
        }
    }
}
