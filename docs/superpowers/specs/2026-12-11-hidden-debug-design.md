# Hidden debug mode — design (short)

**Why:** the main screen is for everyday use; the debug tools (packet sniffer, AAP probe, test popup) are
only needed when debugging with Claude, but must not be lost.

**Goal:** debug tools hidden by default, unlocked on the phone without a computer.
**Non-goals:** separate builds/flavors; removing any debug code. **Anti-goal:** hiding the real
case-open popup or its "Allow overlay" setup.

**Approaches considered**
- A: two builds (everyday/debug) with the same app ID, swapped by adb install — rejected: needs the
  computer to switch.
- B: two apps side by side — rejected: both would hold the single AAP connection and both would show
  popups and notifications.
- **C (picked):** one app, hidden switch. Size cost measured: ~150 KB of a ~29 MB APK.

**Design**
- Unlock: tap the app title (PODBATTERY / PodBattery) 7 times; a short toast "Debug mode on".
- Remembered across restarts (SharedPreferences, like `StylePrefs`).
- When on: the Debug panel (sniffer + probe) and the "Test popup" button show, as today.
- When off: both are hidden. The "Case-open popup" panel shows only while the overlay permission is
  missing (to grant it); with the permission granted it's hidden (user, 2026-12-11).
- Turn off: a "Hide debug" button inside the Debug panel.
- Packet capture keeps running in the background as today (cheap, 5 min TTL, 300 cap).

**Branching:** merge `feature/noise-control` into `main` first (it's confirmed working), then build this
on `feature/hidden-debug`.

**Left to the builder:** toast wording, button styling.
