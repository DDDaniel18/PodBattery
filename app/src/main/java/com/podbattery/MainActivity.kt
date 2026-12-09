package com.podbattery

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.podbattery.ble.RawPacket
import com.podbattery.ble.toHex
import com.podbattery.model.AirPodsStatus
import com.podbattery.popup.BackgroundScan
import com.podbattery.popup.PopupOverlay
import com.podbattery.ui.BatteryViewModel
import com.podbattery.ui.BlinkingText
import com.podbattery.ui.BudRing
import com.podbattery.ui.CaseBar
import com.podbattery.ui.CyberButton
import com.podbattery.ui.CyberPanel
import com.podbattery.ui.MonoText
import com.podbattery.ui.Radar
import com.podbattery.ui.SectionLabel
import com.podbattery.ui.StatusDot
import com.podbattery.ui.UiState
import com.podbattery.ui.cyberGrid
import com.podbattery.ui.theme.Cyber
import com.podbattery.ui.theme.CyberTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
        )
        setContent {
            CyberTheme {
                // English-only UI with physical Left/Right: keep it left-to-right in every language.
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) { App() }
            }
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

    // Scan = see the battery on this screen. Connect + notifications = notification and popup.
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

    // Scan only while the app is visible; (re-)arm the case-open popup scan every time.
    var overlayAllowed by remember { mutableStateOf(PopupOverlay.canShow(context)) }

    LifecycleStartEffect(hasPermission) {
        // Re-check when coming back from the "Display over other apps" settings screen.
        overlayAllowed = PopupOverlay.canShow(context)
        if (hasPermission) {
            vm.start()
            BackgroundScan.arm(context)
        }
        onStopOrDispose { vm.stop() }
    }

    val state by vm.state.collectAsStateWithLifecycle()
    var showDebug by rememberSaveable { mutableStateOf(false) }

    Column(
        Modifier
            .fillMaxSize()
            .cyberGrid()
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Header(state, hasPermission)

        when {
            !hasPermission -> Notice(
                accent = Cyber.Magenta,
                title = "ACCESS REQUIRED",
                message = "Nearby devices permission is needed to read the AirPods broadcast.",
                action = "Grant permissions",
                onAction = requestAll,
            )
            state.bluetoothOff -> Notice(
                accent = Cyber.Yellow,
                title = "BLUETOOTH OFFLINE",
                message = "Turn Bluetooth on to read your AirPods' battery.",
                action = "Turn on Bluetooth",
                onAction = {
                    // Scanning resumes automatically once Bluetooth is on.
                    if (granted(Manifest.permission.BLUETOOTH_CONNECT)) {
                        enableBluetooth.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
                    } else {
                        context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
                    }
                },
            )
            state.error != null -> Notice(
                accent = Cyber.Red,
                title = "SCAN FAILURE",
                message = state.error!!,
                action = "Retry",
                onAction = vm::start,
            )
            state.status == null -> Searching()
            else -> Dashboard(state.status!!)
        }

        if (hasPermission && !notificationsReady) {
            Notice(
                accent = Cyber.Magenta,
                title = "ALERTS DISABLED",
                message = "Allow notifications to see the battery when your AirPods connect and when you open the case.",
                action = "Enable alerts",
                onAction = requestAll,
            )
        }

        if (hasPermission) {
            PopupPanel(
                overlayAllowed = overlayAllowed,
                onAllowOverlay = {
                    context.startActivity(
                        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                    )
                },
                onTest = state.status?.let { s -> { PopupOverlay.show(context, s) } },
            )
        }

        DebugPanel(state.packets, state.now, showDebug, state.probeResult, vm::runProbe) { showDebug = it }
    }
}

@Composable
private fun Header(state: UiState, hasPermission: Boolean) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                "PODBATTERY",
                color = Cyber.Cyan,
                fontFamily = Cyber.Mono,
                fontWeight = FontWeight.Bold,
                fontSize = 26.sp,
                letterSpacing = 4.sp,
                style = TextStyle(shadow = Shadow(Cyber.Cyan, Offset.Zero, 28f)),
            )
            SectionLabel("airpods link")
        }
        when {
            !hasPermission -> StatusDot("LOCKED", Cyber.Magenta, pulsing = false)
            state.bluetoothOff -> StatusDot("BT OFF", Cyber.Yellow, pulsing = false)
            state.error != null -> StatusDot("ERROR", Cyber.Red, pulsing = true)
            state.status != null -> StatusDot("LINKED", Cyber.Terminal, pulsing = true)
            else -> StatusDot("SCANNING", Cyber.Cyan, pulsing = true)
        }
    }
}

@Composable
private fun Dashboard(status: AirPodsStatus) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        CyberPanel(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    status.modelName.uppercase(),
                    color = Cyber.Text,
                    fontFamily = Cyber.Mono,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    letterSpacing = 2.sp,
                    modifier = Modifier.weight(1f),
                )
                if (status.exact) {
                    MonoText("EXACT · AAP", color = Cyber.Terminal, size = 11)
                } else {
                    MonoText("SIG ${status.rssi} dBm", color = Cyber.Dim, size = 11)
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                BudRing("Left", status.left, status.leftCharging, status.leftInEar, Modifier.weight(1f))
                BudRing("Right", status.right, status.rightCharging, status.rightInEar, Modifier.weight(1f))
            }
        }
        CaseBar(status.case, status.caseCharging, status.lid)
    }
}

@Composable
private fun Searching() {
    CyberPanel(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Radar(Modifier.padding(vertical = 12.dp))
            BlinkingText("SCANNING FOR AIRPODS PRO 3")
            Spacer(Modifier.height(6.dp))
            MonoText("Open the case next to your phone.", color = Cyber.Dim, size = 12)
        }
    }
}

@Composable
private fun Notice(
    accent: androidx.compose.ui.graphics.Color,
    title: String,
    message: String,
    action: String,
    onAction: () -> Unit,
) {
    CyberPanel(Modifier.fillMaxWidth(), accent = accent) {
        SectionLabel(title, color = accent)
        Spacer(Modifier.height(8.dp))
        MonoText(message)
        Spacer(Modifier.height(12.dp))
        CyberButton(action, onAction, accent)
    }
}

@Composable
private fun PopupPanel(overlayAllowed: Boolean, onAllowOverlay: () -> Unit, onTest: (() -> Unit)?) {
    CyberPanel(Modifier.fillMaxWidth(), accent = Cyber.Cyan.copy(alpha = 0.6f)) {
        SectionLabel("case-open popup")
        Spacer(Modifier.height(8.dp))
        if (overlayAllowed) {
            MonoText("Mode: iPhone-style card over other apps.")
            Spacer(Modifier.height(12.dp))
            if (onTest != null) {
                CyberButton("Test popup", onTest)
            } else {
                MonoText("Open the case to enable the test button.", color = Cyber.Dim, size = 12)
            }
        } else {
            MonoText("Mode: drop-down notification. For the iPhone-style card, allow \"Display over other apps\".")
            Spacer(Modifier.height(12.dp))
            CyberButton("Allow overlay", onAllowOverlay)
        }
    }
}

@Composable
private fun DebugPanel(
    packets: List<RawPacket>,
    now: Long,
    expanded: Boolean,
    probeResult: String?,
    onProbe: () -> Unit,
    onExpandedChange: (Boolean) -> Unit,
) {
    CyberPanel(Modifier.fillMaxWidth(), accent = Cyber.Magenta.copy(alpha = 0.6f)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("SYS.DEBUG", color = Cyber.Magenta, fontFamily = Cyber.Mono, fontSize = 13.sp, letterSpacing = 2.sp)
                SectionLabel("raw packets: ${packets.size}")
            }
            Switch(
                checked = expanded,
                onCheckedChange = onExpandedChange,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Cyber.Background,
                    checkedTrackColor = Cyber.Magenta,
                    uncheckedThumbColor = Cyber.Dim,
                    uncheckedTrackColor = Cyber.Background,
                    uncheckedBorderColor = Cyber.Dim,
                ),
            )
        }
        if (expanded) {
            Spacer(Modifier.height(12.dp))
            CyberButton("Run AAP probe", onProbe, Cyber.Magenta)
            probeResult?.let {
                Spacer(Modifier.height(8.dp))
                val color = when {
                    it.startsWith("SUCCESS") -> Cyber.Terminal
                    it.startsWith("Running") -> Cyber.Cyan
                    else -> Cyber.Red
                }
                MonoText("> $it", color = color, size = 12)
            }
            if (packets.isEmpty()) {
                Spacer(Modifier.height(8.dp))
                MonoText("> no packets", color = Cyber.Terminal, size = 11)
            }
            packets.forEach { p ->
                Spacer(Modifier.height(10.dp))
                val ageSec = (now - p.timestamp).coerceAtLeast(0) / 1000
                MonoText("> ${p.address}  rssi ${p.rssi}  ${ageSec}s ago", color = Cyber.Dim, size = 11)
                MonoText(p.bytes.toHex(), color = Cyber.Terminal, size = 11)
            }
        }
    }
}
