# Arrow Guide — Floating Puzzle Assistant (Android)

**Arrow Guide** is a strictly read-only, non-intrusive floating visual assistant for **Arrow Puzzle: Tap Puzzle Games** (`com.easybrain.arrow.puzzle.game`).

- **No auto-tap, no code injection, no game modification** — you tap every move manually.
- **Works completely offline (and while online)** — zero ads, zero analytics, zero internet permission.
- **Hinglish & English UI** — Hinglish by default, switchable to English anytime.

---

## Mobile se Bina Coding ke APK Kaise Install Karein (Super Easy Steps)

1. Upar **AI Studio Settings / Export Menu** kholo aur **Generate APK / Download APK** click karo.
2. Downloaded `.apk` file apne Android phone mein open karo aur **Install** daba do *(agar phone puche to "Install unknown apps" allow kar do)*.
3. **Arrow Guide** open karo -> **Samajh Gaya — Aage Badho** dabao.
4. **Overlay Permission** aur **Notification Permission** ko **Allow** kar do.
   - *Xiaomi / Redmi / POCO users*: **MIUI / Xiaomi** card kholkar **Autostart**, **Background pop-up windows**, aur **Battery -> No restrictions** ON kar lo.
5. Bada green **Start Guide** button dabao -> Screen Capture allow karo -> **Arrow Puzzle** kholo -> floating bubble se **Scan** dabao!

---

## Local Build Steps (Optional — Developers)

```bash
# Build Debug APK
./gradlew :app:assembleDebug

# Run Solver & Vision Unit Tests
./gradlew :app:testDebugUnitTest
```

Debug APK output path: `app/build/outputs/apk/debug/app-debug.apk`

---

## Architecture

- `com.example.solver` — Pure Kotlin `ArrowSolver` (`Arrow(id, cells, head, direction)`), ray-clear check, greedy unblock heuristic + memoized DFS backtracking.
- `com.example.vision` — Pure Kotlin offline `BoardVisionDetector`, `ScreenCoordinateMapper` (status bar/notch/scale compensation), and `BoardDiffTracker` (Auto-Scan diffing).
- `com.example.capture` — Android 14+ compliant `GuideForegroundService` (`foregroundServiceType="mediaProjection"`) and `ScreenCaptureManager`.
- `com.example.overlay` — Draggable `FloatingBubbleView`, transparent full-screen touch-passthrough `HighlightOverlayView` (`FLAG_NOT_TOUCHABLE`), and `OverlayController`.
- `com.example.data` — Local DataStore Preferences (`SettingsRepository`) with per-device-resolution Calibration profiles and shared `GuideRuntimeStore`.
- `com.example.ui` — Material 3 Jetpack Compose screens: Onboarding, Home, Calibration, Diagnostic Debug View, Settings, and MIUI Guide.

---

## Manual Test Checklist

- [ ] **First Launch**: Onboarding screen opens in Hinglish, explains Overlay/Capture/Notification permissions, and switches cleanly to English.
- [ ] **Permissions**: Denying Overlay or MediaProjection shows a clear toast and never crashes.
- [ ] **Floating Bubble**: Starts cleanly on Android 14+ with persistent foreground notification; drags smoothly and expands all 6 controls (`Scan`, `Next Move`, `Show All Safe`, `Full Solution`, `Auto-Scan`, `Close`).
- [ ] **Touch Pass-Through**: While highlights are visible on screen, taps pass straight through to the game underneath without obstruction.
- [ ] **Default Mode**: Pressing `Scan` highlights all currently safe arrows in green plus dim red outlines on blocked arrows.
- [ ] **Highlight Modes**: Switching to `Next Move` shows pulsing `#1` ring; `Full Solution` numbers every arrow (`1, 2, 3...`).
- [ ] **Auto-Scan**: Turning `Auto-Scan ON` re-captures every 1.0–1.5s, detects disappeared arrows, and updates highlights automatically.
- [ ] **Calibration**: Adjusting crop & grid rows/cols saves per screen resolution (`width x height`) and persists after app restart.
- [ ] **Debug View**: Displays the last captured screenshot with detected grid lines, arrow IDs, head dots, directions, and solver sequence.
- [ ] **MIUI Guide**: Buttons launch Autostart, Background Pop-up Permissions, and Battery Saver settings with safe App Info fallback on non-Xiaomi phones.
- [ ] **Error Toasts**: Scanning outside the game shows `"Board not found, open the game and press Scan."` (or Hinglish equivalent); unsolvable detections prompt `"Detection may be wrong, open Calibration."`.
