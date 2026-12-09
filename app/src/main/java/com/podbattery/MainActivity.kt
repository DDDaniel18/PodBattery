package com.podbattery

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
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
import androidx.compose.material3.Text
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.podbattery.ble.toHex
import com.podbattery.model.AirPodsStatus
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

@Composable
private fun App(vm: BatteryViewModel = viewModel()) {
    val context = LocalContext.current
    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> hasPermission = granted }

    // Scan only while the app is visible.
    LifecycleStartEffect(hasPermission) {
        if (hasPermission) vm.start()
        onStopOrDispose { vm.stop() }
    }

    val state by vm.state.collectAsStateWithLifecycle()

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
                    Button(onClick = { permissionLauncher.launch(Manifest.permission.BLUETOOTH_SCAN) }) {
                        Text("Grant permission")
                    }
                }
                state.error != null -> {
                    Text(state.error!!, color = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = vm::start) { Text("Retry") }
                }
                state.status == null -> Text("Looking for AirPods… open the case near the phone.")
                else -> BatteryRow(state.status!!)
            }

            Spacer(Modifier.height(24.dp))
            Text("Raw packets (debug)", style = MaterialTheme.typography.titleMedium)
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(state.packets, key = { it.address }) { p ->
                    Column(Modifier.padding(top = 8.dp)) {
                        Text("${p.address}  rssi ${p.rssi}", style = MaterialTheme.typography.labelMedium)
                        Text(p.bytes.toHex(), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun BatteryRow(status: AirPodsStatus) {
    Column {
        Text("${status.modelName}  ·  rssi ${status.rssi}", style = MaterialTheme.typography.labelLarge)
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BatteryCard("Left", status.left, status.leftCharging, Modifier.weight(1f))
            BatteryCard("Right", status.right, status.rightCharging, Modifier.weight(1f))
            BatteryCard("Case", status.case, status.caseCharging, Modifier.weight(1f))
        }
    }
}

@Composable
private fun BatteryCard(label: String, percent: Int?, charging: Boolean, modifier: Modifier = Modifier) {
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
        }
    }
}
