# Noise control switch — design (short)

**Why:** switch AirPods Pro 3 listening mode from the app instead of squeezing the stem.

**Goal:** a row on the main screen — Off · ANC · Transparency · Adaptive — that sets the mode and shows
the current one, also when it's changed on the AirPods. **Non-goals:** notification buttons, Quick
Settings tile, widget. **Anti-goal:** breaking or slowing exact battery reading.

**Approaches considered**
- **A (picked):** reuse the one AAP connection `BatteryService` already holds; send commands on it.
- B: open a second AAP connection per tap — rejected: AirPods likely accept one, would knock out
  battery reading, and adds a 1–2 s handshake per tap. LibrePods also uses a single connection.

**Design**
- `ble/AapClient`: keep the socket's output stream reachable; parse incoming
  `04 00 04 00 09 00 0D [mode] …` into the current mode; add `setMode(mode)` that writes
  `04 00 04 00 09 00 0D [mode] 00 00 00`.
- `ble/NoiseControl` (new singleton, same process): `StateFlow` of current mode (null = not
  connected) + `request(mode)`. `AapClient` registers its sender while connected and clears it on close.
- `ui`: a 4-segment control under the battery rings, both skins (Cyber/Apple). Disabled/greyed when no
  AAP connection. Tap = optimistic highlight, corrected by the AirPods' reply.
- Mode values (from LibrePods, to confirm on the phone via logcat): 1 Off, 2 ANC, 3 Transparency,
  4 Adaptive. If Off is rejected (Pro 3 hides it by default), the UI shows the mode the AirPods report.

**Result on the phone (2026-12-11):** 2/3/4 confirmed; AirPods refuse Off (mode 1) → Off button removed
from the UI for now; "Allow Off" kept as an idea in CLAUDE.md.

**Left to the builder:** exact UI styling within each skin; logging.
