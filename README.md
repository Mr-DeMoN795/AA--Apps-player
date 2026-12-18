# AutoStage

**AutoStage** is an Android & Android Auto cockpit companion app built with Kotlin, Jetpack Compose, AndroidX Car App Library, and Media3. It provides a mirrored **Virtual Stage** on the Android Auto head unit for viewing and controlling phone apps directly from your car display, paired with a local **Media Deck** and **Bluetooth A2DP telemetry**.

---

## Key Features

### 1. Android Auto Virtual Stage (`CarAppService`)
- **Live App Mirror (`LIVE_MIRROR`)**: Projects your phone screen onto the car head unit's surface via `MediaProjection` + `VirtualDisplay` (`DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR`) rendered inside a `Presentation` + `TextureView`.
- **Virtual Desktop Standby (`VIRTUAL_DESKTOP`)**: Displays a live cockpit HUD on the head unit with projection status, touch-injection readiness, active app telemetry, and Bluetooth A2DP stream status, plus quick actions to toggle **Mirror** or open **Media** controls.
- **Unobstructed Top Bar**: Renders an always-visible, compact, centered 3-button control strip (**Back**, **Home**, **Recents**) in a dedicated `44.dp` header above the mirrored viewport so navigation buttons never cover app content.
- **Minimal Host Overlay**: Uses a transparent action slot in `NavigationTemplate` during active mirroring so no extra corner menu overlays the video/app viewport.

### 2. Touch, Scroll, Fling & Navigation Forwarding (`AccessibilityService`)
- **Aspect-Fit Coordinate Mapping**: `VirtualTouchAccessibilityService` translates taps on the car head unit (`SurfaceCallback.onClick`) into exact phone display coordinates using live default-display metrics (`DisplayManager.getDisplay(Display.DEFAULT_DISPLAY)`), automatically adapting between portrait and landscape orientations.
- **Coalesced Scroll & Fling Queue**: Aggregates 60 Hz `onScroll` bursts and `onFling` gestures into queued `GestureDescription` swipes without canceling in-flight gestures.
- **Reliable System Navigation**: Dispatches `Back`, `Home`, and `Recents` actions on the main thread, including an automatic left-edge swipe fallback if `GLOBAL_ACTION_BACK` returns `false`.

### 3. Auto Landscape & Adaptive Resolution Scaling
- **Auto Landscape on Virtual Stage**: Enabled by default (`forceLandscapeWhileMirroring = true`). While Live Mirroring is active, a `1×1` transparent `TYPE_ACCESSIBILITY_OVERLAY` requests `SCREEN_ORIENTATION_SENSOR_LANDSCAPE` so portrait-locked feeds and videos fill the wide car display crisply, and detaches immediately when mirroring stops or switches modes.
- **Dynamic Virtual Display Resolution**: Changes both the `TextureView`'s `SurfaceTexture` buffer size and the `VirtualDisplay` size live while preserving the car viewport's exact aspect ratio (up to `2560×1440`):
  - **Auto Match HD** (`1920×1080`, 240 DPI — default)
  - **HD 720p** (`1280×720`, 213 DPI)
  - **Ultrawide 21:9** (`1680×720`, 220 DPI)
  - **Crisp 1440p** (`2560×1440`, 320 DPI)

### 4. Bluetooth Media Deck & Car Media Controls
- **Local Video & Audio Playback**: Powered by AndroidX **Media3** (`MediaLibraryService` + `ExoPlayer`) with zero-permission system pickers (`PickVisualMedia` / `OpenDocument`), seek bar, queue history, and transport controls.
- **Android Auto Media Screen**: `CarMediaControlScreen` (`PaneTemplate`) displays current track metadata, Bluetooth audio route diagnostics, sample rate/channels, volume, and **Play/Pause** / **Next** controls.
- **Bluetooth Audio Telemetry & Focus Lock**: `BluetoothAudioRouter` monitors active A2DP / BLE Audio / USB routes, stream volume, and optional `AUDIOFOCUS_GAIN` focus lock.

---

## Phone App Structure

The phone app (`MainActivity` + `AutoStageViewModel`) uses a Material 3 dark cockpit theme with three tabs:

| Tab | Screen | Purpose |
| :--- | :--- | :--- |
| **Cockpit** | `CockpitDashboardScreen` | Live connection/projection status banner, **Start/Stop Virtual Stage** button, **Car Display Mode** switcher, **Virtual Phone Controls** (`Back`, `Home`, `Recents`) with touch telemetry, and the **System Readiness Checklist**. |
| **Media Deck** | `MediaDeckScreen` | Video/audio player preview, seek slider, queue list, local media pickers, and Bluetooth media volume control. |
| **BT & Stage** | `BluetoothAndDisplaySettingsScreen` | **Virtual Display Resolution** presets, **Bluetooth Audio Focus Lock**, **Auto-Mirror on App Launch**, **Auto Landscape on Virtual Stage**, and shortcuts to Bluetooth & Accessibility settings. |

---

## Architecture

```text
app/src/main/java/com/example/
├── MainActivity.kt                        # Edge-to-edge Compose host, MediaProjection & runtime permission launchers
├── bluetooth/
│   └── BluetoothAudioRouter.kt            # A2DP / BLE / USB audio route monitor, volume control, AudioFocus lock
├── car/
│   ├── AutoStageCarAppService.kt          # CarAppService & AutoStageSession (HostValidator, command bus)
│   ├── CarStageScreen.kt                  # NavigationTemplate with transparent mirror action strip & PAN support
│   ├── CarSurfaceController.kt            # VirtualDisplay Presentation + centered 3-button bar + TextureView + touch forwarding
│   └── CarMediaControlScreen.kt           # PaneTemplate media & Bluetooth route controller on Android Auto
├── data/
│   ├── StageModels.kt                     # DisplayPreset (aspect-fit scaling), CarStageMode, UI/telemetry models
│   ├── StagePreferencesRepository.kt      # DataStore Preferences persistence
│   └── InstalledAppsRepository.kt         # Play-compliant launcher app discovery via <queries>
├── media/
│   └── AutoStageMediaService.kt           # Media3 MediaLibraryService + ExoPlayer playback engine
├── ui/
│   ├── AutoStageViewModel.kt              # StateFlow coordination, MediaController lifecycle, projection commands
│   ├── screens/                           # CockpitDashboardScreen, MediaDeckScreen, BluetoothAndDisplaySettingsScreen
│   └── theme/                             # Dark cockpit ColorScheme, Typography, Shapes
└── virtualstage/
    ├── VirtualMirrorService.kt            # Foreground mediaProjection service managing AutoStageVirtualDisplay
    ├── VirtualTouchAccessibilityService.kt# Gesture dispatch, coordinate mapping, Back/Home/Recents, landscape overlay
    ├── VirtualStageBus.kt                 # Shared reactive state & command bus between phone, car, and services
    └── AppLaunchHelper.kt                 # App launch helper for Virtual Stage transitions
```

---

## First-Time Setup & Usage

### 1. Sideloaded / Debug Builds on Android Auto
Android Auto blocks non-Play Store car apps by default. To see **AutoStage** on your head unit:
1. Open **Android Auto** settings on your phone.
2. Scroll to the bottom and tap **Version** 10 times to enable **Developer Mode**.
3. Open the overflow menu (**⋮**) → **Developer settings** → enable **Unknown sources**.
4. Open **Customize launcher** in Android Auto settings and verify **AutoStage** is checked.

### 2. Grant Required Services on the Phone
Check the **System Readiness Checklist** on the **Cockpit** tab:
1. **Virtual Touch Accessibility** *(Required for car touch & landscape mode)*: Tap the checklist item → enable **AutoStage Virtual Touch** in Android Accessibility Settings.
2. **Bluetooth Connect & Notifications**: Grant **Bluetooth Connect** (`BLUETOOTH_CONNECT`) and **Notifications** (`POST_NOTIFICATIONS` on Android 13+) when prompted.
3. **Start Virtual Stage**: Tap **Start Virtual Stage** and approve Android's screen capture (`MediaProjection`) dialog.

### 3. Using AutoStage in the Car
1. Connect your phone to Android Auto (USB or Wireless) and Bluetooth audio.
2. Launch **AutoStage** from the Android Auto launcher.
3. Once Virtual Stage is running on the phone, the car head unit switches to **Live App Mirror**:
   - Tap, drag/scroll, or fling anywhere inside the mirrored viewport to interact with apps on your phone.
   - Use the centered top bar (**Back**, **Home**, **Recents**) to navigate between apps without blocking the screen.
   - Switch resolution presets or toggle **Auto Landscape on Virtual Stage** anytime from the phone's **BT & Stage** tab.

---

## Permissions & Services Declared

| Component / Permission | Purpose |
| :--- | :--- |
| `androidx.car.app.NAVIGATION_TEMPLATES` & `ACCESS_SURFACE` | Renders custom interactive surfaces inside Android Auto's `NavigationTemplate`. |
| `FOREGROUND_SERVICE_MEDIA_PROJECTION` | Runs `VirtualMirrorService` for live `MediaProjection` screen capture. |
| `FOREGROUND_SERVICE_MEDIA_PLAYBACK` | Runs `AutoStageMediaService` (`MediaLibraryService`) for background media playback. |
| `BIND_ACCESSIBILITY_SERVICE` | Powers `VirtualTouchAccessibilityService` for gesture injection, `Back`/`Home`/`Recents`, and optional landscape lock during mirroring. |
| `BLUETOOTH_CONNECT` & `MODIFY_AUDIO_SETTINGS` | Reads active car Bluetooth audio routes, device names, sample rates, and manages media stream volume / audio focus. |
| `POST_NOTIFICATIONS` | Shows ongoing foreground service controls (`Stop Mirror`) on Android 13+. |

---

## Tech Stack

- **Language**: Kotlin (`2.4.21`)
- **UI**: Jetpack Compose + Material 3 (`Compose BOM 2024.09.00`)
- **Android Auto**: AndroidX Car App (`androidx.car.app:app` & `app-projected` `1.4.0`)
- **Media**: AndroidX Media3 (`1.5.1` — `media3-exoplayer`, `media3-session`, `media3-ui`)
- **Persistence**: Jetpack DataStore Preferences (`1.1.7`)
- **SDK Targets**: `minSdk 24` · `targetSdk 36` · `compileSdk 36.1` · Android Gradle Plugin `9.1.1`

---

## Building & Testing

### Prerequisites
- Android Studio (with SDK 36 installed) or JDK 17+ with Gradle.
- Optional configuration: Copy `.env.example` to `.env` if adding local secrets via the Secrets Gradle Plugin (no API keys are required to build or run AutoStage).

### Build Debug APK
```bash
./gradlew assembleDebug
```

### Run Unit Tests
```bash
./gradlew :app:testDebugUnitTest --tests "com.example.ExampleUnitTest"
```

---

## Platform Notes & Limitations

- **Unrooted Mirroring Behavior**: Standard unrooted Android restricts `MediaProjection` to mirroring the active device display rather than creating an independent hidden desktop display. Enabling **Auto Landscape on Virtual Stage** automatically rotates apps horizontally while mirroring for high readability on widescreen head units, then restores normal orientation as soon as mirroring stops.
- **Android Auto Template Chrome**: Android Auto's `NavigationTemplate` specification enforces a non-empty action strip alongside `Action.PAN`. AutoStage populates this slot with a `1×1` transparent icon during `LIVE_MIRROR` mode so the head unit's host overlay remains minimally intrusive and auto-fades when idle.
- **Host Validation**: Debug builds use `HostValidator.ALLOW_ALL_HOSTS_VALIDATOR` for Desktop Head Unit (DHU) and aftermarket head-unit compatibility; release builds use `hosts_allowlist_sample`.
