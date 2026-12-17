# PodBattery

Android app (Kotlin + Jetpack Compose) that shows AirPods Pro 3 battery (left, right, case) on the user's
Pixel 10. Sideloaded via adb, single user, no Play Store.

## Working with the user
- Keep replies **short**. The user asks for TL;DR on long messages.
- Phone UI is Hebrew (RTL). The app follows its own language setting (see "Languages"); widgets reverse
  cells under RTL so Left stays left.
- GitHub: private repo https://github.com/DDDaniel18/PodBattery (remote `origin`, default branch `master`).
  `gh` is at `C:/Program Files/GitHub CLI/gh.exe`. New features go on `feature/*`, merged after phone check.
- Commit only after a feature is confirmed working on the phone. Stage `app/` (and specific files) only;
  phone screenshots go in `screenshots/` (gitignored).
- The user declined a low-battery alert. Don't add one.

## Build & install
```bash
export JAVA_HOME="C:/Program Files/Eclipse Adoptium/jdk-21.0.13.10002-hotspot"
./gradlew.bat assembleDebug --console=plain -q
ADB="$LOCALAPPDATA/Android/Sdk/platform-tools/adb.exe"
$ADB -s 10.0.0.18:<port> install -r app/build/outputs/apk/debug/app-debug.apk
```
- Pinned: AGP 8.7.3, Gradle 8.11.1, Kotlin 2.1.0, Compose BOM 2024.12.01, Glance 1.1.1, JDK 21
  (Gradle 8.11 can't run on Android Studio's bundled JDK 25). min SDK 31, target 35.
- adb is over Wi-Fi. If the device drops: `adb mdns services` to find ports, and if pairing is lost the
  user gives a 6-digit code: `adb pair 10.0.0.18:<pairing-port> <code>`, then `adb connect`.
- Always install via adb. A Telegram-sideloaded APK gets "restricted settings" and blocks the overlay
  permission.
- Screenshots: `adb exec-out screencap -p > <scratchpad>/x.png`. Logs:
  `adb logcat -d -v time -s AapClient:* BatteryService:*` (buffer rotates fast; read right after events).
- Phone has `settings global hidden_api_policy 1` (needed for AAP, set with user's consent; original was
  unset). To undo: `adb shell settings delete global hidden_api_policy`.

## How it works
Two data sources, merged:

1. **BLE broadcast** (`ble/ProximityParser.kt`, documented byte layout): Apple manufacturer data 0x004C,
   type 0x07, model 0x2720. 10% steps. Gives in-ear, lid state, lid-open counter (byte 8 low 3 bits),
   charging. No connection needed.
2. **AAP** (`ble/AapClient.kt`): classic L2CAP PSM 0x1001 via hidden `createInsecureL2capSocket`
   (reflection, `AapProbe.createSocket`). Send handshake, wait for the `01 00 04 00` reply, then
   set-features + request-notifications (re-sent if no battery in 3 s). Battery packet
   `04 00 04 00 04 00 [n] ([comp] 01 [pct] [status] 01)*`: comp 02=right 04=left 08=case;
   status 01=charging 04=disconnected. Exact 1% values. Case is only reported while a bud is in the case,
   so `ble/ExactBattery.kt` remembers the last exact case value (12 h, used while within 10% of the
   broadcast). Always go through `ExactBattery.merge(...)` before showing/publishing a status.

Components:
- `service/BatteryService` – foreground service started on AirPods ACL connect
  (`AirPodsConnectionReceiver`), and also by `BatteryViewModel.start()` when the app opens while the
  AirPods are already connected (e.g. after a reinstall killed it). BLE scan + AAP loop; drives the
  notification and widget; stops on disconnect/BT off. Publishes the AAP state to `ble/AapStatus`.
- `popup/` – iPhone-style overlay card (`PopupOverlay`, SYSTEM_ALERT_WINDOW). Triggered mainly by the
  AirPods connecting (`PopupTrigger.onConnected`), plus a PendingIntent background scan
  (`BackgroundScan`/`CaseOpenReceiver`) using lid counter changes. 10 s cooldown.
- `data/StatusStore` – last status in SharedPreferences + live flag; bumps a Glance state key to redraw
  the widget (`widget/BatteryWidget`).
- `ui/` – `MainActivity` screen, `BatteryViewModel`, skin-aware `Components.kt`,
  `PacketInspector.kt` (Wireshark-style debug capture using `ble/Dissector.kt`; 5 min TTL, 300 cap).
- Noise control: `ble/ListeningMode.kt` (command `04 00 04 00 09 00 0D [mode] 00 00 00`; 1 Off,
  2 ANC, 3 Transparency, 4 Adaptive, confirmed on the phone) and `ble/NoiseControl.kt` (current mode +
  `request`). Uses the same AAP connection as battery (`AapClient` attaches a `Session` while connected).
  The AirPods echo every change with the same packet; a tap not confirmed within 2 s falls back to the
  reported mode. UI row on the main screen shows ANC/Transparency/Adaptive only.
- Unit tests: `./gradlew.bat testDebugUnitTest` (JUnit, `app/src/test`).
- Hidden debug mode (`ui/DebugMode.kt`): tap the app title 7 times. Off by default, saved in prefs.
  Ask the user to unlock it when debugging on the phone. Shows:
  - Debug panel as settings-style rows (`SettingsRow` in `Components.kt`): AAP connection status,
    Test sound (`ui/TestSound.kt`, synthesized two-note chime on the media stream), Packet sniffer
    (opens full screen, `SnifferScreen`), Hide debug mode.
  - The "Case-open popup" panel with its "Test popup" button. In normal mode that panel is shown only
    while the overlay permission is missing.
- `ble/AapProbe.kt` now holds only helpers (`connectedAirPods`, `createSocket`); the old one-off probe
  button was removed because it opened a second AAP connection next to the service's.
- Appearance: `ui/theme/Skin.kt` – `AppStyle` CYBER (neon, mono, cut corners) or APPLE (iOS colors, follows
  system dark mode; green >50 / yellow 21–50 / red ≤20). Saved in `StylePrefs`; app, popup and widget
  follow it. Components read `LocalSkin`.

## Languages (required for every user-facing text)
The app is English + Hebrew, chosen under Appearance → Language (`LanguagePrefs`, default = phone language).
- **Never hard-code user-facing text.** Add a field to `data class Strings` in `ui/i18n/Strings.kt` and
  fill it in **both** `English` and `Hebrew` (the build fails if one is missing). Texts with values are
  lambdas, e.g. `updatedAt: (time: String) -> String`.
- Compose: `val t = LocalStrings.current`, then `t.someText`. Outside Compose (notification, widget,
  service): `Strings.of(context)`. A new Compose root (like `PopupOverlay`) must provide `LocalStrings`.
- Hebrew is RTL: the app sets `LocalLayoutDirection` from the language. Anything with physical sides (the
  earbuds row, popup rings) must be wrapped in `LayoutDirection.Ltr` so Left stays left.
- Hebrew wording: short, neutral (no gender), iOS-like (e.g. "יש לפתוח...", "מתן הרשאות").
- Debug-mode tools (debug panel, packet sniffer, AAP status) stay English and don't need translations.

## Ideas not done yet
- Noise control "Off": Pro 3 refuse mode 1 unless "Allow Off" is enabled (an iPhone setting stored on the
  AirPods). LibrePods seems to toggle it over AAP — find the command, add the setting, bring Off back.
- Confirm left/right mapping of the broadcast against AAP values.
