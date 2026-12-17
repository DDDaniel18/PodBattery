<div align="center">

# 🎧 PodBattery

**iPhone-level AirPods experience on Android.**
Exact battery, case-open popup and noise control for every AirPods model, on any Android 12+ phone.

![Kotlin](https://img.shields.io/badge/Kotlin-2.1-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-UI-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white)
![Android](https://img.shields.io/badge/Android-12%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white)
![No root](https://img.shields.io/badge/root-not%20required-00C7B7?style=for-the-badge)

[Features](#-features) · [Supported AirPods](#-supported-airpods) · [How it works](#-how-it-works) · [Build](#-build--install) · [Debug mode](#-debug-mode) · [Roadmap](#-roadmap)

</div>

---

## ✨ Features

| | Feature | Details |
|---|---|---|
| 🔋 | **Exact battery** | Left, right and case to **1%**, read straight from the AirPods (not the 10% steps of the broadcast). |
| 💬 | **Case-open popup** | iPhone-style card slides up over any app when you open the case. |
| 🎚️ | **Noise control** | Switch **ANC · Transparency · Adaptive** from the app on models that have it. Follows the stem too. |
| 🔔 | **Live notification** | Battery in the shade while the AirPods are connected. |
| 🧩 | **Home-screen widget** | Glance widget that shows *LIVE* or the last update time. |
| 🎨 | **Two looks** | **Cyber** (neon, mono, cut corners) or **Apple** (iOS colors, follows dark mode). App, popup and widget follow it. |
| 🌐 | **RTL-safe** | Hebrew/Arabic phones keep *Left* on the left. |
| 🛠️ | **Hidden debug mode** | Wireshark-style packet sniffer, AAP status, test chime. |

## 🎧 Supported AirPods

| Model | Battery | Noise control | Tested |
|---|:---:|:---:|:---:|
| AirPods (1st, 2nd, 3rd gen) | ✅ | — | |
| AirPods 4 | ✅ | — | |
| AirPods 4 (ANC) | ✅ | ✅ | ✔️ |
| AirPods Pro | ✅ | ✅ | |
| AirPods Pro 2 (Lightning / USB-C) | ✅ | ✅ | |
| AirPods Pro 3 | ✅ | ✅ | ✔️ |
| AirPods Max (Lightning / USB-C) | ✅ | ✅ | |

The model is read from the BLE broadcast, or from the AAP model number when the broadcast is encrypted (AirPods 4). Untested models use IDs from the community (CAPod, LibrePods) — reports welcome.

## 🧠 How it works

Two data sources, merged into one status:

```mermaid
flowchart LR
    A[AirPods] -- "BLE broadcast<br/>Apple 0x004C, type 0x07" --> B[ProximityParser]
    A <-- "AAP over L2CAP PSM 0x1001<br/>battery · listening mode" --> C[AapClient]
    B --> D[ExactBattery.merge]
    C --> D
    C <--> N[NoiseControl]
    D --> E[Notification]
    D --> F[Widget]
    D --> G[Popup overlay]
    D --> H[App screen]
    N <--> H
```

1. **BLE broadcast:** always on, no connection needed. Battery in 10% steps, in-ear, lid state and charging.
2. **AAP (Apple Accessory Protocol):** a direct L2CAP channel to the AirPods, the same one iPhones use. Exact percentages, and two-way listening-mode control. Opened through hidden Android APIs, so no root is required.

<details>
<summary><b>📦 Protocol cheat-sheet</b></summary>

| Packet | Bytes |
|---|---|
| Battery (notification) | `04 00 04 00 04 00 [n] ([comp] 01 [pct] [status] 01)×n` · comp `02` right, `04` left, `08` case |
| Set listening mode | `04 00 04 00 09 00 0D [mode] 00 00 00` |
| Listening mode (report) | same frame, sent by the AirPods on every change |
| Modes | `01` Off · `02` ANC · `03` Transparency · `04` Adaptive |

</details>

## 🚀 Build & install

**Quick install:** grab the APK from [Releases](../../releases) (built automatically for each release).

**Build it yourself:** JDK 21, Android SDK, an Android 12+ phone with Wireless debugging on.

```bash
export JAVA_HOME="C:/Program Files/Eclipse Adoptium/jdk-21.x"
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

> [!IMPORTANT]
> Exact battery and noise control need the hidden-API policy to be relaxed once:
> ```bash
> adb shell settings put global hidden_api_policy 1
> ```
> Undo with `adb shell settings delete global hidden_api_policy`. Without it the app falls back to the 10% broadcast.

> [!TIP]
> Install over adb, not by sending the APK through a messenger. Android marks sideloaded APKs as *restricted* and blocks the overlay permission the popup needs.

Run the unit tests with `./gradlew testDebugUnitTest`.

## 🛠️ Debug mode

Tap the app title **7 times** to unlock it.

| Row | What it does |
|---|---|
| AAP connection | Live status of the direct channel |
| Test sound | Plays a soft chime to check audio really reaches the pods |
| Packet sniffer | Full-screen, Wireshark-style capture with a field tree and hex dump |
| Hide debug mode | Back to the clean everyday screen |

## 🗂️ Project structure

```
app/src/main/java/com/podbattery/
├── ble/       BLE scanner, broadcast parser, AAP client, noise control
├── service/   Foreground service, connection receiver, notification
├── popup/     Case-open overlay and its triggers
├── widget/    Glance home-screen widget
├── data/      Status store (prefs + widget refresh)
└── ui/        Compose screen, components, skins, packet inspector
```

## 🗺️ Roadmap

- [x] Exact battery over AAP
- [x] Case-open popup, widget, notification
- [x] Cyber / Apple appearance
- [x] Noise control (ANC · Transparency · Adaptive)
- [x] Hidden debug mode
- [x] Model detection for all AirPods (broadcast + AAP model number)
- [ ] Noise control **Off** (needs "Allow Off" enabled on the AirPods)
- [ ] Confirm untested models on real devices
- [ ] Verify left/right mapping of the broadcast against AAP

## 🙏 Credits

AAP protocol knowledge comes from the community's reverse-engineering work, especially [LibrePods](https://github.com/librepods-org/librepods). No code was copied.

<div align="center">
<sub>Personal project. Not affiliated with or endorsed by Apple. AirPods is a trademark of Apple Inc.</sub>
</div>
