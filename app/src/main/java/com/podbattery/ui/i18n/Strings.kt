package com.podbattery.ui.i18n

import android.content.Context
import android.content.res.Resources
import androidx.compose.runtime.staticCompositionLocalOf
import com.podbattery.ble.ListeningMode
import com.podbattery.ble.PressAction
import com.podbattery.ble.PressType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class Language(val label: String, val rtl: Boolean) {
    EN("English", rtl = false),
    HE("עברית", rtl = true),
}

/**
 * All user-facing text, one instance per language (like an i18n resource file, but typed: a missing
 * translation doesn't compile). Compose reads it from [LocalStrings]; other code uses [Strings.of].
 * Debug-mode tools stay English.
 */
data class Strings(
    // Earbuds and case
    val left: String,
    val right: String,
    val case: String,
    val charging: String,
    val inEar: String,
    val noSignal: String,
    val standby: String,
    val lidOpen: String,
    val lidClosed: String,
    val exact: String,
    // Header status
    val locked: String,
    val bluetoothOff: String,
    val error: String,
    val linked: String,
    val connected: String,
    val scanning: String,
    // Searching
    val scanningForAirPods: String,
    val lookingForAirPods: String,
    val openCaseNearPhone: String,
    // Notices
    val accessRequired: String,
    val accessMessage: String,
    val grantPermissions: String,
    val bluetoothIsOff: String,
    val bluetoothMessage: String,
    val turnOnBluetooth: String,
    val scanFailed: String,
    val retry: String,
    val alertsDisabled: String,
    val alertsMessage: String,
    val enableAlerts: String,
    val debugModeOn: String,
    // Noise control
    val noiseControl: String,
    val modeOff: String,
    val modeAnc: String,
    val modeTransparency: String,
    val modeAdaptive: String,
    val connectToChangeMode: String,
    // Gestures
    val gestures: String,
    val earDetection: String,
    val earDetectionInfo: String,
    val headGestures: String,
    val headGesturesInfo: String,
    val pressOnce: String,
    val pressTwice: String,
    val pressThreeTimes: String,
    val pressAndHold: String,
    val playPause: String,
    val nextTrack: String,
    val previousTrack: String,
    val volumeUp: String,
    val volumeDown: String,
    val voiceAssistant: String,
    val doNothing: String,
    val withDefault: (action: String) -> String,
    val holdCyclesThrough: String,
    // Appearance
    val appearance: String,
    val language: String,
    // Case-open popup
    val casePopup: String,
    val casePopupInfo: String,
    val testPopup: String,
    val openCaseForTest: String,
    val notificationFallback: String,
    val allowOverlay: String,
    // Notification and widget
    val batteryChannel: String,
    val batteryChannelInfo: String,
    val caseOpenedChannel: String,
    val caseOpenedChannelInfo: String,
    val airPodsConnected: String,
    val readingBattery: String,
    val openNearAirPods: String,
    val live: String,
    val updatedAt: (time: String) -> String,
) {
    fun mode(mode: ListeningMode) = when (mode) {
        ListeningMode.OFF -> modeOff
        ListeningMode.ANC -> modeAnc
        ListeningMode.TRANSPARENCY -> modeTransparency
        ListeningMode.ADAPTIVE -> modeAdaptive
    }

    fun pressType(type: PressType) = when (type) {
        PressType.SINGLE -> pressOnce
        PressType.DOUBLE -> pressTwice
        PressType.TRIPLE -> pressThreeTimes
        PressType.LONG -> pressAndHold
    }

    fun pressAction(action: PressAction) = when (action) {
        PressAction.PLAY_PAUSE -> playPause
        PressAction.NEXT -> nextTrack
        PressAction.PREVIOUS -> previousTrack
        PressAction.VOLUME_UP -> volumeUp
        PressAction.VOLUME_DOWN -> volumeDown
        PressAction.NOISE_CONTROL -> noiseControl
        PressAction.ASSISTANT -> voiceAssistant
        PressAction.NONE -> doNothing
    }

    companion object {
        fun of(language: Language) = when (language) {
            Language.EN -> English
            Language.HE -> Hebrew
        }

        fun of(context: Context) = of(LanguagePrefs.get(context))
    }
}

val English = Strings(
    left = "Left",
    right = "Right",
    case = "Case",
    charging = "Charging",
    inEar = "In ear",
    noSignal = "No signal",
    standby = "Standby",
    lidOpen = "Lid open",
    lidClosed = "Lid closed",
    exact = "Exact",
    locked = "Locked",
    bluetoothOff = "Bluetooth off",
    error = "Error",
    linked = "Linked",
    connected = "Connected",
    scanning = "Scanning",
    scanningForAirPods = "Scanning for AirPods",
    lookingForAirPods = "Looking for your AirPods",
    openCaseNearPhone = "Open the case next to your phone.",
    accessRequired = "Access required",
    accessMessage = "Nearby devices permission is needed to read the AirPods broadcast.",
    grantPermissions = "Grant permissions",
    bluetoothIsOff = "Bluetooth is off",
    bluetoothMessage = "Turn Bluetooth on to read your AirPods' battery.",
    turnOnBluetooth = "Turn on Bluetooth",
    scanFailed = "Scan failed",
    retry = "Retry",
    alertsDisabled = "Alerts disabled",
    alertsMessage = "Allow notifications to see the battery when your AirPods connect and when you open the case.",
    enableAlerts = "Enable alerts",
    debugModeOn = "Debug mode on",
    noiseControl = "Noise control",
    modeOff = "Off",
    modeAnc = "Noise Cancel",
    modeTransparency = "Transparency",
    modeAdaptive = "Adaptive",
    connectToChangeMode = "Connect your AirPods to change the mode.",
    gestures = "Gestures",
    earDetection = "Automatic ear detection",
    earDetectionInfo = "Pauses when you take an AirPod out, resumes when you put it back.",
    headGestures = "Answer calls with head gestures",
    headGesturesInfo = "Nod to answer, shake your head to decline.",
    pressOnce = "Press once",
    pressTwice = "Press twice",
    pressThreeTimes = "Press three times",
    pressAndHold = "Press and hold",
    playPause = "Play / Pause",
    nextTrack = "Next track",
    previousTrack = "Previous track",
    volumeUp = "Volume up",
    volumeDown = "Volume down",
    voiceAssistant = "Voice assistant",
    doNothing = "Do nothing",
    withDefault = { "$it (default)" },
    holdCyclesThrough = "Press and hold cycles through",
    appearance = "Appearance",
    language = "Language",
    casePopup = "Case-open popup",
    casePopupInfo = "Card slides up over any app when you open the case.",
    testPopup = "Test popup",
    openCaseForTest = "Open the case to enable the test button.",
    notificationFallback = "Using a drop-down notification. For the iPhone-style card, allow \"Display over other apps\".",
    allowOverlay = "Allow overlay",
    batteryChannel = "AirPods battery",
    batteryChannelInfo = "Battery of your AirPods while they are connected",
    caseOpenedChannel = "Case opened",
    caseOpenedChannelInfo = "Short popup with the battery when you open the AirPods case",
    airPodsConnected = "AirPods connected",
    readingBattery = "Reading battery…",
    openNearAirPods = "Open PodBattery near your AirPods",
    live = "● Live",
    updatedAt = { "Updated $it" },
)

val Hebrew = Strings(
    left = "שמאל",
    right = "ימין",
    case = "נרתיק",
    charging = "בטעינה",
    inEar = "באוזן",
    noSignal = "אין אות",
    standby = "המתנה",
    lidOpen = "מכסה פתוח",
    lidClosed = "מכסה סגור",
    exact = "מדויק",
    locked = "נעול",
    bluetoothOff = "Bluetooth כבוי",
    error = "שגיאה",
    linked = "מקושר",
    connected = "מחובר",
    scanning = "סורק",
    scanningForAirPods = "סורק אחר AirPods",
    lookingForAirPods = "מחפש את ה-AirPods שלך",
    openCaseNearPhone = "יש לפתוח את הנרתיק ליד הטלפון.",
    accessRequired = "נדרשת גישה",
    accessMessage = "נדרשת הרשאת \"מכשירים בקרבת מקום\" כדי לקרוא את השידור של ה-AirPods.",
    grantPermissions = "מתן הרשאות",
    bluetoothIsOff = "Bluetooth כבוי",
    bluetoothMessage = "יש להפעיל Bluetooth כדי לקרוא את הסוללה של ה-AirPods.",
    turnOnBluetooth = "הפעלת Bluetooth",
    scanFailed = "הסריקה נכשלה",
    retry = "ניסיון חוזר",
    alertsDisabled = "ההתראות כבויות",
    alertsMessage = "יש לאפשר התראות כדי לראות את הסוללה כשה-AirPods מתחברות וכשפותחים את הנרתיק.",
    enableAlerts = "הפעלת התראות",
    debugModeOn = "מצב דיבאג הופעל",
    noiseControl = "בקרת רעשים",
    modeOff = "כבוי",
    modeAnc = "ביטול רעשים",
    modeTransparency = "שקיפות",
    modeAdaptive = "מסתגל",
    connectToChangeMode = "יש לחבר את ה-AirPods כדי לשנות מצב.",
    gestures = "מחוות",
    earDetection = "זיהוי אוזן אוטומטי",
    earDetectionInfo = "עוצר כשמוציאים AirPod מהאוזן, וממשיך כשמחזירים.",
    headGestures = "מענה לשיחות בתנועות ראש",
    headGesturesInfo = "הנהון כדי לענות, נענוע ראש כדי לדחות.",
    pressOnce = "לחיצה אחת",
    pressTwice = "לחיצה כפולה",
    pressThreeTimes = "לחיצה משולשת",
    pressAndHold = "לחיצה ארוכה",
    playPause = "הפעלה / השהיה",
    nextTrack = "השיר הבא",
    previousTrack = "השיר הקודם",
    volumeUp = "הגברת עוצמה",
    volumeDown = "הנמכת עוצמה",
    voiceAssistant = "עוזר קולי",
    doNothing = "ללא פעולה",
    withDefault = { "$it (ברירת מחדל)" },
    holdCyclesThrough = "לחיצה ארוכה עוברת בין",
    appearance = "מראה",
    language = "שפה",
    casePopup = "חלון בפתיחת הנרתיק",
    casePopupInfo = "כרטיס עולה מעל כל אפליקציה כשפותחים את הנרתיק.",
    testPopup = "בדיקת החלון",
    openCaseForTest = "יש לפתוח את הנרתיק כדי להפעיל את כפתור הבדיקה.",
    notificationFallback = "כרגע מוצגת התראה רגילה. לכרטיס בסגנון iPhone, יש לאפשר \"הצגה מעל אפליקציות אחרות\".",
    allowOverlay = "מתן הרשאת הצגה",
    batteryChannel = "סוללת AirPods",
    batteryChannelInfo = "הסוללה של ה-AirPods כל עוד הן מחוברות",
    caseOpenedChannel = "פתיחת הנרתיק",
    caseOpenedChannelInfo = "חלון קצר עם הסוללה כשפותחים את הנרתיק",
    airPodsConnected = "AirPods מחוברות",
    readingBattery = "קורא סוללה…",
    openNearAirPods = "יש לפתוח את PodBattery ליד ה-AirPods",
    live = "● חי",
    updatedAt = { "עודכן $it" },
)

val LocalStrings = staticCompositionLocalOf { English }

/** Chosen app language. Defaults to Hebrew on a Hebrew phone, English otherwise. */
object LanguagePrefs {
    private const val PREFS = "appearance"
    private const val KEY = "language"
    private val _language = MutableStateFlow<Language?>(null)

    fun get(context: Context): Language = _language.value ?: run {
        val saved = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
        (Language.entries.firstOrNull { it.name == saved } ?: systemDefault()).also { _language.value = it }
    }

    fun flow(context: Context): StateFlow<Language?> {
        get(context)
        return _language.asStateFlow()
    }

    fun set(context: Context, language: Language) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, language.name).apply()
        _language.value = language
    }

    private fun systemDefault(): Language {
        val code = Resources.getSystem().configuration.locales[0].language
        return if (code == "he" || code == "iw") Language.HE else Language.EN
    }
}
