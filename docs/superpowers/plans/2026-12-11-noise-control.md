# Noise Control Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Off/ANC/Transparency/Adaptive switch on the main screen, over the existing AAP connection.

**Architecture:** `AapClient` (owned by `BatteryService`) parses listening-mode packets and exposes a writer while connected. A new `NoiseControl` singleton holds the current mode as a `StateFlow` and forwards UI requests to the writer. `MainActivity` shows a `Segmented` row bound to it.

**Tech Stack:** Kotlin, Jetpack Compose, JUnit 4 (new, unit tests only).

**Spec:** `docs/superpowers/specs/2026-12-11-noise-control-design.md`

## Global Constraints

- Pinned toolchain unchanged: AGP 8.7.3, Gradle 8.11.1, Kotlin 2.1.0, JDK 21. Only new dependency: `testImplementation("junit:junit:4.13.2")`.
- Command frame: `04 00 04 00 09 00 0D [mode] 00 00 00`. Modes: 1 Off, 2 ANC, 3 Transparency, 4 Adaptive (to confirm on phone).
- Battery reading must keep working unchanged.
- Commit only after it works on the phone (CLAUDE.md); work stays on `feature/noise-control`.

## Review Focus

- Tap while not connected → nothing sent, no crash; row shown greyed.
- AAP connection drops → mode becomes null (greyed), no stale highlight.
- Write fails (socket closed mid-tap) → caught, no crash of the reader/battery flow.
- Off rejected by AirPods → UI shows the mode the AirPods report, not Off.
- Unknown mode byte (e.g. 5+) → ignored, not shown as a wrong mode.

---

### Task 1: Protocol — parse and build listening-mode packets

**Files:**
- Create: `app/src/main/java/com/podbattery/ble/ListeningMode.kt`
- Modify: `app/build.gradle.kts` (add JUnit test dep)
- Test: `app/src/test/java/com/podbattery/ble/ListeningModeTest.kt`

**Interfaces:**
- Produces: `enum class ListeningMode(val code: Int, val label: String) { OFF(1,"Off"), ANC(2,"Noise Cancel"), TRANSPARENCY(3,"Transparency"), ADAPTIVE(4,"Adaptive") }` with `companion fun fromCode(code: Int): ListeningMode?`, `fun parse(packet: ByteArray): ListeningMode?` (null unless header `04 00 04 00 09 00 0D`, size ≥ 8, known code), and `fun ListeningMode.command(): ByteArray`.

- [ ] Write tests: `parse(04 00 04 00 09 00 0D 02 00 00 00) == ANC`; `parse` of a battery packet `== null`; `parse(...0D 05...) == null`; `parse` of a 7-byte packet `== null`; `ADAPTIVE.command()` equals `04 00 04 00 09 00 0D 04 00 00 00`.
- [ ] Run `./gradlew.bat testDebugUnitTest` → FAIL (unresolved).
- [ ] Implement.
- [ ] Run tests → PASS.

### Task 2: NoiseControl holder + AapClient wiring

**Files:**
- Create: `app/src/main/java/com/podbattery/ble/NoiseControl.kt`
- Modify: `app/src/main/java/com/podbattery/ble/AapClient.kt`
- Test: `app/src/test/java/com/podbattery/ble/NoiseControlTest.kt`

**Interfaces:**
- Produces: `object NoiseControl { val mode: StateFlow<ListeningMode?>; val available: StateFlow<Boolean>; fun request(mode: ListeningMode): Boolean; fun attach(writer: (ByteArray) -> Unit); fun onReported(mode: ListeningMode); fun detach() }`. `request` returns false (and does nothing) if no writer; otherwise writes `mode.command()`, sets `mode` optimistically, returns true; write exceptions are caught → false. `detach` clears writer and sets `mode` null / `available` false.
- AapClient: after subscribing, `NoiseControl.attach { out.write(it) }`; each packet → `ListeningMode.parse(...)?.let(NoiseControl::onReported)`; in `awaitClose`/end → `NoiseControl.detach()`.

- [ ] Tests: `request` before attach returns false and mode stays null; after `attach` with a recording writer, `request(TRANSPARENCY)` writes the TRANSPARENCY command and mode == TRANSPARENCY; `onReported(ANC)` sets ANC; writer throwing → `request` returns false; `detach` → mode null, available false. (Call `detach()` in `@Before` to reset.)
- [ ] Run → FAIL. Implement. Run → PASS.
- [ ] Build `assembleDebug` → succeeds.

### Task 3: UI row

**Files:**
- Modify: `app/src/main/java/com/podbattery/ui/Components.kt` (`Segmented` gets `enabled: Boolean = true`: when false, no click and alpha 0.4)
- Modify: `app/src/main/java/com/podbattery/MainActivity.kt` (new `NoiseControlPanel()` below the battery panel, shown only when a status is present)

- [ ] `NoiseControlPanel`: `SectionLabel("Noise control")`, `Segmented(options = ListeningMode.entries.map { it to it.label }, selected = mode, onSelect = { NoiseControl.request(it) }, enabled = available)`; when not available, a dim hint "Connect AirPods to change mode". Cyber labels: short (`OFF`, `ANC`, `TRANSP`, `ADAPT`) to fit 4 segments.
- [ ] Build, install on phone, verify: tapping each mode changes it on the AirPods; squeezing the stem updates the row; logcat `AapClient` shows the `09 00 0D` packets with values matching 1–4. Fix the mode mapping if it differs.
- [ ] After user confirms: commit spec, plan and code on `feature/noise-control`.
