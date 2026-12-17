package com.podbattery

import com.podbattery.ui.SettingsRow
import androidx.activity.compose.BackHandler
import com.podbattery.ui.TapUnlock
import com.podbattery.ui.TestSound
import com.podbattery.ui.DebugMode
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
import android.widget.Toast
import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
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
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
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
import com.podbattery.data.StatusStore
import com.podbattery.model.AirPodsStatus
import com.podbattery.popup.BackgroundScan
import com.podbattery.popup.PopupOverlay
import com.podbattery.ui.ActionButton
import com.podbattery.ui.BatteryViewModel
import com.podbattery.ui.BodyText
import com.podbattery.ui.BudRing
import com.podbattery.ble.AapStatus
import com.podbattery.ble.ListeningMode
import com.podbattery.ble.EarDetectionPrefs
import com.podbattery.ui.i18n.English
import com.podbattery.ui.i18n.Language
import com.podbattery.ui.i18n.LanguagePrefs
import com.podbattery.ui.i18n.LocalStrings
import com.podbattery.ui.i18n.Strings
import com.podbattery.ble.AapProbe
import com.podbattery.ble.HeadGesturePrefs
import com.podbattery.service.BatteryService
import com.podbattery.service.CallGestures
import com.podbattery.ble.NoiseControl
import com.podbattery.ble.PressAction
import com.podbattery.ble.PressControl
import com.podbattery.ble.PressPrefs
import com.podbattery.ble.PressType
import com.podbattery.ui.CaseBar
import com.podbattery.ui.PacketInspector
import com.podbattery.ui.Panel
import com.podbattery.ui.SearchingText
import com.podbattery.ui.SectionLabel
import com.podbattery.ui.Segmented
import com.podbattery.ui.StatusDot
import com.podbattery.ui.UiState
import com.podbattery.ui.skinBackground
import com.podbattery.ui.theme.AppStyle
import com.podbattery.ui.theme.AppTheme
import com.podbattery.ui.theme.LocalSkin
import com.podbattery.ui.theme.StylePrefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.podbattery.ui.Searching as SearchingAnimation

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val style by StylePrefs.flow(this).collectAsState()
            val current = style ?: AppStyle.CYBER
            AppTheme(current) {
                val skin = LocalSkin.current
                // Status bar icons: light on dark backgrounds, dark on light ones.
                LaunchedEffect(skin.dark) {
                    val bars = if (skin.dark) {
                        SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    }
                    enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
                }
                val language by LanguagePrefs.flow(this).collectAsState()
                val current = language ?: Language.EN
                // Hebrew is right-to-left; the earbuds row stays left-to-right (see Dashboard).
                CompositionLocalProvider(
                    LocalStrings provides Strings.of(current),
                    LocalLayoutDirection provides if (current.rtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
                ) { App() }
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
    val skin = LocalSkin.current
    val t = LocalStrings.current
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

    var overlayAllowed by remember { mutableStateOf(PopupOverlay.canShow(context)) }

    // Scan only while the app is visible; (re-)arm the case-open popup scan every time.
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
    val debugMode by DebugMode.flow(context).collectAsState()
    val tapUnlock = remember { TapUnlock() }

    if (showDebug && debugMode == true) {
        SnifferScreen(state, vm::clearCapture) { showDebug = false }
        return
    }

    Column(
        Modifier
            .fillMaxSize()
            .skinBackground(skin)
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Header(state, hasPermission) {
            // Hidden debug tools: tap the title 7 times.
            if (debugMode != true && tapUnlock.tap(System.currentTimeMillis())) {
                DebugMode.set(context, true)
                Toast.makeText(context, t.debugModeOn, Toast.LENGTH_SHORT).show()
            }
        }

        when {
            !hasPermission -> Notice(
                accent = skin.accent2,
                title = t.accessRequired,
                message = t.accessMessage,
                action = t.grantPermissions,
                onAction = requestAll,
            )
            state.bluetoothOff -> Notice(
                accent = skin.mid,
                title = t.bluetoothIsOff,
                message = t.bluetoothMessage,
                action = t.turnOnBluetooth,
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
                accent = skin.low,
                title = t.scanFailed,
                message = state.error!!,
                action = t.retry,
                onAction = vm::start,
            )
            state.status == null -> SearchingPanel()
            else -> Dashboard(state.status!!)
        }

        if (state.status?.hasAnc == true) NoiseControlPanel()

        GesturesPanel(hasAnc = state.status?.hasAnc == true)

        if (hasPermission && !notificationsReady) {
            Notice(
                accent = skin.accent2,
                title = t.alertsDisabled,
                message = t.alertsMessage,
                action = t.enableAlerts,
                onAction = requestAll,
            )
        }

        AppearancePanel()

        // Normal mode: the panel is only needed to grant the overlay permission.
        if (hasPermission && (!overlayAllowed || debugMode == true)) {
            PopupPanel(
                overlayAllowed = overlayAllowed,
                onAllowOverlay = {
                    context.startActivity(
                        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                    )
                },
                showTest = debugMode == true,
                onTest = state.status?.let { s -> { PopupOverlay.show(context, s) } },
            )
        }

        if (debugMode == true) {
            DebugPanel(
                state,
                onOpenSniffer = { showDebug = true },
                onHide = { DebugMode.set(context, false) },
            )
        }
    }
}

@Composable
private fun Header(state: UiState, hasPermission: Boolean, onTitleTap: () -> Unit) {
    val skin = LocalSkin.current
    val t = LocalStrings.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(
            Modifier
                .weight(1f)
                // No ripple: the unlock stays hidden.
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onTitleTap)
        ) {
            if (skin.isCyber) {
                Text(
                    "PODBATTERY",
                    color = skin.accent,
                    fontFamily = skin.font,
                    fontWeight = FontWeight.Bold,
                    fontSize = 26.sp,
                    letterSpacing = 4.sp,
                    style = TextStyle(shadow = Shadow(skin.accent, Offset.Zero, 28f)),
                )
                SectionLabel("airpods link")
            } else {
                Text("PodBattery", color = skin.text, fontWeight = FontWeight.Bold, fontSize = 34.sp)
            }
        }
        when {
            !hasPermission -> StatusDot(t.locked, skin.accent2, pulsing = false)
            state.bluetoothOff -> StatusDot(t.bluetoothOff, skin.mid, pulsing = false)
            state.error != null -> StatusDot(t.error, skin.low, pulsing = true)
            state.status != null -> StatusDot(if (skin.isCyber) t.linked else t.connected, skin.good.takeIf { !skin.isCyber } ?: skin.terminal, pulsing = true)
            else -> StatusDot(t.scanning, skin.accent, pulsing = true)
        }
    }
}

@Composable
private fun Dashboard(status: AirPodsStatus) {
    val skin = LocalSkin.current
    val t = LocalStrings.current
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Panel(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (skin.isCyber) status.modelName.uppercase() else status.modelName,
                    color = skin.text,
                    fontFamily = skin.font,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = if (skin.isCyber) 15.sp else 17.sp,
                    letterSpacing = if (skin.isCyber) 2.sp else 0.sp,
                    modifier = Modifier.weight(1f),
                )
                when {
                    status.exact && skin.isCyber -> BodyText("${t.exact.uppercase()} · AAP", color = skin.terminal, size = 11)
                    status.exact -> BodyText(t.exact, color = skin.dim, size = 11)
                    else -> BodyText(if (skin.isCyber) "SIG ${status.rssi} dBm" else "${status.rssi} dBm", color = skin.dim, size = 11)
                }
            }
            Spacer(Modifier.height(16.dp))
            // Physical sides: Left stays on the left in every language.
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    BudRing(t.left, status.left, status.leftCharging, status.leftInEar, Modifier.weight(1f))
                    BudRing(t.right, status.right, status.rightCharging, status.rightInEar, Modifier.weight(1f))
                }
            }
        }
        CaseBar(status.case, status.caseCharging, status.lid)
    }
}

@Composable
private fun SearchingPanel() {
    val skin = LocalSkin.current
    val t = LocalStrings.current
    Panel(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            SearchingAnimation()
            SearchingText(if (skin.isCyber) t.scanningForAirPods else t.lookingForAirPods)
            Spacer(Modifier.height(6.dp))
            BodyText(t.openCaseNearPhone, color = skin.dim, size = 12)
        }
    }
}

@Composable
private fun Notice(accent: Color, title: String, message: String, action: String, onAction: () -> Unit) {
    Panel(Modifier.fillMaxWidth(), accent = accent) {
        SectionLabel(title, color = accent)
        Spacer(Modifier.height(8.dp))
        BodyText(message)
        Spacer(Modifier.height(12.dp))
        ActionButton(action, onAction, accent)
    }
}

private const val SETTLE_MS = 2_000L

@Composable
private fun NoiseControlPanel() {
    val skin = LocalSkin.current
    val t = LocalStrings.current
    val scope = rememberCoroutineScope()
    val mode by NoiseControl.mode.collectAsState()
    val available by NoiseControl.available.collectAsState()
    var settleJob by remember { mutableStateOf<Job?>(null) }
    Panel(Modifier.fillMaxWidth()) {
        SectionLabel(t.noiseControl)
        Spacer(Modifier.height(10.dp))
        Segmented(
            // No Off: AirPods Pro 3 refuse it unless "Allow Off" is enabled (see CLAUDE.md ideas).
            options = ListeningMode.entries.filter { it != ListeningMode.OFF }
                .map { it to if (skin.isCyber && t == English) it.shortLabel else t.mode(it) },
            selected = mode,
            // Socket write: keep it off the main thread.
            onSelect = { m ->
                if (m != null) {
                    settleJob?.cancel()
                    settleJob = scope.launch(Dispatchers.IO) {
                        if (NoiseControl.request(m)) {
                            delay(SETTLE_MS) // AirPods normally confirm within a moment
                            NoiseControl.settle()
                        }
                    }
                }
            },
            enabled = available,
        )
        if (!available) {
            Spacer(Modifier.height(8.dp))
            BodyText(t.connectToChangeMode, color = skin.dim, size = 12)
        }
    }
}

@Composable
private fun GesturesPanel(hasAnc: Boolean) {
    val skin = LocalSkin.current
    val t = LocalStrings.current
    val context = LocalContext.current
    val earDetection by EarDetectionPrefs.flow(context).collectAsState()
    val on = earDetection != false
    Panel(Modifier.fillMaxWidth()) {
        SectionLabel(t.gestures)
        Spacer(Modifier.height(4.dp))
        SettingsRow(
            t.earDetection,
            divider = false,
            checked = on,
            onClick = { EarDetectionPrefs.set(context, !on) },
        )
        BodyText(t.earDetectionInfo, color = skin.dim, size = 12)
        Spacer(Modifier.height(8.dp))
        HeadGestureSetting()
        Spacer(Modifier.height(8.dp))
        PressSettings(hasAnc)
    }
}

@Composable
private fun HeadGestureSetting() {
    val skin = LocalSkin.current
    val t = LocalStrings.current
    val context = LocalContext.current
    val saved by HeadGesturePrefs.flow(context).collectAsState()
    val on = saved == true && CallGestures.hasPermissions(context)
    fun enable() {
        HeadGesturePrefs.set(context, true)
        // A running service registers for call events on each start.
        if (AapProbe.connectedAirPods(context) != null) runCatching {
            ContextCompat.startForegroundService(context, Intent(context, BatteryService::class.java))
        }
    }
    val askPermissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (CallGestures.hasPermissions(context)) enable()
    }
    SettingsRow(
        t.headGestures,
        divider = false,
        checked = on,
        onClick = {
            when {
                on -> HeadGesturePrefs.set(context, false)
                CallGestures.hasPermissions(context) -> enable()
                else -> askPermissions.launch(CallGestures.PERMISSIONS)
            }
        },
    )
    BodyText(t.headGesturesInfo, color = skin.dim, size = 12)
}

/** Sends the saved press settings to the AirPods (no-op while they aren't connected). */
private fun CoroutineScope.applyPressSetup(context: android.content.Context) = launch(Dispatchers.IO) {
    PressControl.setup(context).forEach(NoiseControl::send)
}

@Composable
private fun PressSettings(hasAnc: Boolean) {
    val skin = LocalSkin.current
    val t = LocalStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val actions by PressPrefs.actionsFlow(context).collectAsState()
    val savedModes by PressPrefs.modesFlow(context).collectAsState()
    val choices = PressAction.entries.filter { hasAnc || it != PressAction.NOISE_CONTROL }
    PressType.entries.forEach { type ->
        val current = actions?.get(type) ?: type.default
        ChoiceRow(
            label = t.pressType(type),
            value = t.pressAction(current),
            options = choices.map { it to (if (it == type.default) t.withDefault(t.pressAction(it)) else t.pressAction(it)) },
            onSelect = {
                PressPrefs.setAction(context, type, it)
                scope.applyPressSetup(context)
            },
        )
    }
    val holdCycles = actions?.get(PressType.LONG) == PressAction.NOISE_CONTROL
    if (hasAnc && holdCycles) {
        val modes = savedModes ?: PressPrefs.DEFAULT_MODES
        Spacer(Modifier.height(12.dp))
        BodyText(t.holdCyclesThrough, color = skin.dim, size = 12)
        ListeningMode.entries.forEach { mode ->
            val on = mode in modes
            SettingsRow(
                t.mode(mode),
                checked = on,
                divider = mode != ListeningMode.entries.first(),
                onClick = {
                    val next = if (on) modes - mode else modes + mode
                    // Like an iPhone: at least two modes, or the press does nothing.
                    if (next.size >= 2) {
                        PressPrefs.setModes(context, next)
                        scope.applyPressSetup(context)
                    }
                },
            )
        }
    }
}

@Composable
private fun <T> ChoiceRow(label: String, value: String, options: List<Pair<T, String>>, onSelect: (T) -> Unit) {
    val skin = LocalSkin.current
    var open by remember { mutableStateOf(false) }
    Box {
        SettingsRow(label, value = "$value \u203A", valueColor = skin.accent, onClick = { open = true })
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { (option, text) ->
                DropdownMenuItem(
                    text = { Text(text, fontFamily = skin.font) },
                    onClick = {
                        open = false
                        onSelect(option)
                    },
                )
            }
        }
    }
}

@Composable
private fun AppearancePanel() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val t = LocalStrings.current
    val style by StylePrefs.flow(context).collectAsState()
    val language by LanguagePrefs.flow(context).collectAsState()
    Panel(Modifier.fillMaxWidth()) {
        SectionLabel(t.appearance)
        Spacer(Modifier.height(10.dp))
        Segmented(
            options = listOf(AppStyle.CYBER to "Cyber", AppStyle.APPLE to "Apple"),
            selected = style ?: AppStyle.CYBER,
            onSelect = {
                StylePrefs.set(context, it)
                scope.launch { StatusStore.refreshWidgets(context) } // widget follows the style
            },
        )
        Spacer(Modifier.height(16.dp))
        SectionLabel(t.language)
        Spacer(Modifier.height(10.dp))
        Segmented(
            options = Language.entries.map { it to it.label },
            selected = language ?: Language.EN,
            onSelect = {
                LanguagePrefs.set(context, it)
                scope.launch { StatusStore.refreshWidgets(context) }
            },
        )
    }
}

@Composable
private fun PopupPanel(overlayAllowed: Boolean, onAllowOverlay: () -> Unit, showTest: Boolean, onTest: (() -> Unit)?) {
    val skin = LocalSkin.current
    val t = LocalStrings.current
    Panel(Modifier.fillMaxWidth()) {
        SectionLabel(t.casePopup)
        Spacer(Modifier.height(8.dp))
        if (overlayAllowed) {
            BodyText(t.casePopupInfo)
            if (showTest) {
                Spacer(Modifier.height(12.dp))
                if (onTest != null) {
                    ActionButton(t.testPopup, onTest)
                } else {
                    BodyText(t.openCaseForTest, color = skin.dim, size = 12)
                }
            }
        } else {
            BodyText(t.notificationFallback)
            Spacer(Modifier.height(12.dp))
            ActionButton(t.allowOverlay, onAllowOverlay)
        }
    }
}

@Composable
private fun DebugPanel(state: UiState, onOpenSniffer: () -> Unit, onHide: () -> Unit) {
    val skin = LocalSkin.current
    val context = LocalContext.current
    var soundResult by remember { mutableStateOf<String?>(null) }
    val aapConnected by NoiseControl.available.collectAsState()
    val aapText by AapStatus.text.collectAsState()
    Panel(Modifier.fillMaxWidth(), accent = skin.accent2.copy(alpha = 0.6f)) {
        SectionLabel("Debug", color = if (skin.isCyber) skin.accent2 else null)
        Spacer(Modifier.height(4.dp))
        SettingsRow(
            "AAP connection",
            value = if (aapConnected) "Connected \u2713" else aapText,
            valueColor = if (aapConnected) skin.good else skin.low,
            divider = false,
        )
        SettingsRow(
            "Test sound",
            value = soundResult ?: "Play \u25B6",
            valueColor = when {
                soundResult == null -> skin.accent2
                soundResult!!.startsWith("Sent") -> skin.good
                else -> skin.low
            },
            onClick = { soundResult = TestSound.play(context) },
        )
        SettingsRow(
            "Packet sniffer",
            value = "${state.capture.size} pkts \u203A",
            onClick = onOpenSniffer,
        )
        SettingsRow("Hide debug mode", labelColor = skin.low, onClick = onHide)
    }
}

/** Full-screen packet sniffer (debug mode). */
@Composable
private fun SnifferScreen(state: UiState, onClear: () -> Unit, onBack: () -> Unit) {
    val skin = LocalSkin.current
    BackHandler(onBack = onBack)
    Column(
        Modifier
            .fillMaxSize()
            .skinBackground(skin)
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            Modifier.clickable(onClick = onBack).padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("\u2039", color = skin.accent2, fontSize = 28.sp, modifier = Modifier.padding(end = 10.dp))
            Text(
                if (skin.isCyber) "PACKET SNIFFER" else "Packet sniffer",
                color = skin.text,
                fontFamily = skin.font,
                fontWeight = FontWeight.SemiBold,
                fontSize = if (skin.isCyber) 16.sp else 22.sp,
                letterSpacing = if (skin.isCyber) 2.sp else 0.sp,
            )
        }
        PacketInspector(state.capture, state.captureStart, onClear)
    }
}

/** Debug output stays monospace in both styles. */
@Composable
private fun DebugLine(text: String, color: Color) {
    Text(text, color = color, fontFamily = com.podbattery.ui.theme.Cyber.Mono, fontSize = 11.sp, lineHeight = 16.sp)
}
