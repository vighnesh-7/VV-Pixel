# VV Pixel

**VV Pixel** is a native Kotlin & Jetpack Compose companion utility engineered for Google Pixel devices (Pixel 10 / Android 14–16). It fills stock Android UX gaps with one-tap **5G / LTE** switching, biometric-safe **screen locking**, Motorola-style **Shake to Torch**, an accurate **Hotspot Client Monitor**, **Material You home screen widgets & 1×1 shortcuts**, **Doodle clocks**, and **Quick Settings** power tiles—built with zero root, least-privilege permissions, and battery-optimized background architecture.

---

## Interface Screenshots

### App Dashboard (Latest Material 3 UI) & Overlays

| Dashboard Overview | Clock Widgets, QS Tiles & Permissions | Quick Volume Overlay | Ringer Mode Choices |
| :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/app_dashboard.png" width="210" alt="VV Pixel Dashboard Overview" /> | <img src="docs/screenshots/app_dashboard_qs.png" width="210" alt="VV Pixel Quick Settings Grid and Permissions" /> | <img src="docs/screenshots/app_volume_overlay.png" width="210" alt="VV Pixel Quick Volume Overlay" /> | <img src="docs/screenshots/app_ringer_dialog.png" width="210" alt="VV Pixel Ringer Mode Choices Dialog" /> |

### System Quick Settings Tiles & Home Screen Shortcuts / Widgets

| Quick Settings Panel | Home Screen Shortcuts & Widgets |
| :---: | :---: |
| <img src="docs/screenshots/qs_tiles.jpg" width="280" alt="VV Pixel Quick Settings Tiles" /> | <img src="docs/screenshots/homescreen_shortcuts.jpg" width="280" alt="VV Pixel 1x1 Shortcuts and Home Screen Widgets" /> |

---

## Implemented Features (Dashboard Order)

### System Pulse Overview
* **Live Hero Status Strip**: Displays real-time **Assist**, **Torch**, **Radio (`5G` / `LTE`)**, and **Setup (`x/3`)** readiness pills at the top of the app with bundled `Plus Jakarta Sans` & `Inter` typography and Material You Dynamic Color theming.

### 1. Accessibility & Safety Controls
* **Master Kill Switch (`VV Pixel Features`)**: Instantly enables or pauses all Accessibility-driven capabilities from the dashboard or the **VV Features** Quick Settings tile (`AccessibilityMasterState`, `AccessibilityMasterTileService`).
* **Auto disable accessibility**: Monitors foreground window transitions (`TYPE_WINDOW_STATE_CHANGED`) and automatically calls `disableSelf()` when user-selected banking or sensitive apps open (`AppPickerBottomSheet`), displaying the configured app count inline (`Manage Target apps [count]`).
* **Biometric-Safe Screen Lock**: Executes `AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN` so Fingerprint and Face Unlock remain active after locking.
* **Transparent OS Assistive Metadata**: Declares `android:appCategory="accessibility"`, `android:isAccessibilityTool="true"`, `android:summary`, `android:description`, `android:settingsActivity`, and explicit capability restrictions (`canPerformGestures="false"`, `canTakeScreenshot="false"`, etc.) in `AndroidManifest.xml` and `accessibility_service_config.xml`.

### 2. Gestures (`ShakeTorchService` & `BootReceiver`)
* **Shake to Torch**: Detects sidewise lateral shake gestures to toggle the rear camera flashlight via `CameraManager.setTorchMode` inside a `specialUse` foreground service.
* **Live Force Vector & Sensitivity Slider**: Real-time lateral acceleration meter (`m/s²`) and customizable threshold (`8.0 – 22.0 m/s²`), with the preview accelerometer only active while Shake to Torch is enabled.
* **Persistent State Across Reboots**: Restores the Shake to Torch preference on `BOOT_COMPLETED`, `MY_PACKAGE_REPLACED`, and Accessibility Service reconnects.

### 3. Hotspot Clients (`HotspotScanner` & `HotspotClientMonitorSection`)
* **Accurate Self-IP Exclusion**: Dynamically collects all local device IPv4 addresses (including Android's randomized Pixel hotspot bridge IPs on `ap_br_wlan*`, `ap*`, `wlan2`, `swlan*`) and excludes them from scans so the host phone is never counted as a client.
* **Verified Active Host Probing**: Filters `/proc/net/arp` and `ip neigh` by active interface & subnet, ignores `FAILED`/`INCOMPLETE`/`0x0` entries, strictly verifies TCP `ECONNREFUSED`/`ECONNRESET` responses (rejecting `EHOSTUNREACH`/`ENETUNREACH` false positives), and deduplicates devices by MAC address.
* **Overflow-Safe Material 3 Client Cards**: Resolves hostnames via mDNS (`NsdManager`) / DNS PTR, OUI vendor badges, and ping latency (`ms`). Long client names and hostnames truncate cleanly with ellipsis without colliding with latency/vendor pills or the 48dp nickname edit button; tap any client to copy its IP.

### 4. Home Screen Widgets & 1×1 Shortcuts
* **Double-Tap to Lock (`DoubleTapLockWidget`)**: 1×1 transparent invisible touch zone widget for empty home screen space; consecutive taps within `50–350ms` trigger a biometric-safe lock.
* **Lock Widget (`LockWidget2x1`)**: Dedicated Material You lock icon widget for one-tap locking.
* **Subtle Vibration Lock**: Configurable haptic feedback toggle and live-preview intensity slider (`Mild` / `Medium` / `Strong`) shared across lock, ringer, and network toggles.
* **Calculator Widget (`CalculatorWidget`)**: Interactive home screen pocket calculator (`0–9`, `+`, `−`, `×`, `÷`, `C`, `⌫`, `=`) with persisted expression/result state.
* **Ringer Mode Widget (`RingerToggleWidget`)**: Responsive horizontal/vertical pill widget to switch between **Mute**, **Vibrate**, and **Sound**, synced live with `AudioManager.RINGER_MODE_CHANGED_ACTION`.
* **1×1 5G / LTE Network Switch (`NetworkModeWidget` + Pinned Shortcut)**:
  * Occupies a **single 1×1 app-icon footprint** (`targetCellWidth="1"`, `targetCellHeight="1"`, `resizeMode="none"`).
  * Routes clicks through `NetworkModeToggleActivity` (zero-history translucent trampoline) to comply with Android 14–16 Background Activity Launch (BAL) rules.
  * Automatically updates both the **1×1 Widget** and **Pinned Home Screen Shortcut** (`ShortcutManagerCompat.updateShortcuts`) in-place between **5G** and **LTE** icons after every toggle.
* **Minimalist Clock Widgets (`DoodleClockWidgets` & `ClockPreviewComponents`)**: Four stylized clock & next-alarm widgets with Dark/Light in-app previews:
  1. **Cozy Sleepy Face** (`DoodleFaceClockWidget`)
  2. **Cute Blob Peek-a-boo** (`BlobMonsterClockWidget`)
  3. **Nothing LED Dot Grid** (`NothingPixelClockWidget`)
  4. **iOS Liquid Glass** (`LiquidGlassClockWidget`)

### 5. Quick Settings Tiles
Six custom `TileService` integrations showcased in a two-column Material You grid directly above **Core Setup Permissions**:

| Tile | Service Class | Description & Implementation |
| :--- | :--- | :--- |
| **VV Features tile** | `AccessibilityMasterTileService` | Quick toggle to kill the accessibility service (`disableSelf()`). |
| **Ringer Mode Tile** | `RingerModeTileService` | Cycle Sound, Vibrate & Silent, synced with `RingerModeWidget` and `RingerModeDetailActivity`. |
| **Adaptive Brightness** | `AdaptiveBrightnessTileService` | Toggle auto screen brightness (`SCREEN_BRIGHTNESS_MODE`) via `WRITE_SETTINGS`. |
| **Volume QS Tile** | `VolumeTileService` | Quick media & ring volume slider via translucent `VolumeControlActivity` synced with hardware keys. |
| **Caffeinate Tile** | `CaffeinateTileService` | Keep screen awake by extending `SCREEN_OFF_TIMEOUT` and restoring the original timeout when toggled off. |
| **5G / LTE Tile** | `NetworkModeTileService` | Switch active SIM (`5G` / `LTE`) via `SubscriptionManager.getDefaultDataSubscriptionId()` and armed Accessibility automation. |

### 6. Core Setup Permissions
Collapsible setup card tracking readiness across **Accessibility Service**, **System Settings Writer**, and **Mute Mode (DND) Access**.

---

## Battery & Threading Optimizations

VV Pixel is engineered for minimal idle battery impact:
* **Zero Continuous Widget Polling**: `NothingPixelClockWidget` uses Android's existing screen-on `ACTION_TIME_TICK` broadcast (once per minute, skipping redraws when time and alarm are unchanged and recycling bitmaps immediately) instead of running a continuous timer loop.
* **Hardware-Batched Background Sensor Thread**: `ShakeTorchService` runs accelerometer processing on a low-priority `HandlerThread` with 100ms hardware FIFO batching (`maxReportLatencyUs = 100_000`), only registers the sensor when `PowerManager.isInteractive` is true (auto-unregistering on `ACTION_SCREEN_OFF`), and caches thresholds in memory.
* **Dynamic Accessibility Event Scoping**: `VVPixelAccessibilityService` drops `flagIncludeNotImportantViews` and disables `TYPE_WINDOW_CONTENT_CHANGED` completely while idle; content-change listening is dynamically enabled *only* for `com.android.settings` during the brief 8-second 5G/LTE toggle window and immediately reverted afterward.
* **Idle-Friendly Dashboard**: Removed `FLAG_KEEP_SCREEN_ON`, aligned in-app clock previews to exact minute boundaries, and isolated the throttled shake preview sensor so it only activates while Shake to Torch is enabled.
* **Bounded Hotspot Scanning**: Uses cancellable coroutine jobs with a 16-permit concurrency cap (`Semaphore(16)`) and clean mDNS teardown in `finally`.

---

## Permissions & Privacy

VV Pixel operates 100% locally on-device with no cloud backend, analytics, or unused permissions:

| Permission | Purpose |
| :--- | :--- |
| `BIND_ACCESSIBILITY_SERVICE` | Biometric-safe screen locking (`GLOBAL_ACTION_LOCK_SCREEN`), double-tap lock, sensitive-app auto-disable, and 5G/LTE Settings auto-tap. |
| `WRITE_SETTINGS` | Adaptive Brightness and Caffeinate screen-timeout toggles. |
| `ACCESS_NOTIFICATION_POLICY` | Switching ringer mode into Silent/Mute cleanly. |
| `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_SPECIAL_USE` | Running the batched, screen-aware Shake to Torch listener when enabled. |
| `VIBRATE` | Subtle haptic feedback on lock, ringer, and 5G/LTE actions. |
| `RECEIVE_BOOT_COMPLETED` | Restoring Shake to Torch after device reboot if enabled. |
| `INTERNET` / `ACCESS_NETWORK_STATE` / `ACCESS_WIFI_STATE` | Discovering local hotspot interfaces and scanning connected hotspot clients on demand. |

---

## Project Structure & Testing

* **Tech Stack**: Kotlin, Jetpack Compose (Material 3 Dynamic Color + bundled `Plus Jakarta Sans` / `Inter`), Android AppWidgets (`RemoteViews`), `TileService`, `AccessibilityService`, `ShortcutManagerCompat`, Coroutines, Robolectric, and Roborazzi.
* **Compile & Unit Tests**:
  ```bash
  ./gradlew :app:assembleDebug
  ./gradlew :app:testDebugUnitTest
  ```
* **Update UI Screenshots**:
  ```bash
  ./gradlew :app:recordRoborazziDebug --tests "com.example.ReadmeScreenshotTest"
  ```
