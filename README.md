<div align="center">
  <img src="docs/images/app-icon.png" alt="Night Lite App Icon" width="110" height="110" />
  <h1>Night Lite</h1>
  <p><strong>Ultra-low screen dimmer, warm blue-light filter, and bedtime overlay utility for Android.</strong></p>
  <p>
    <a href="releases/NightLite-debug.apk"><strong>Download APK (Debug)</strong></a>
    &nbsp;•&nbsp;
    <a href="#features">Features</a>
    &nbsp;•&nbsp;
    <a href="#preview">Preview</a>
    &nbsp;•&nbsp;
    <a href="#permissions">Permissions</a>
    &nbsp;•&nbsp;
    <a href="#build-from-source">Build from Source</a>
  </p>
</div>

<p align="center">
  <img src="docs/images/hero-banner.jpg" alt="Night Lite hero preview" width="100%" />
</p>

---

## Overview

**Night Lite** lowers your screen brightness far below Android's standard minimum using a non-intrusive system overlay window (`SYSTEM_ALERT_WINDOW`). Designed around a warm obsidian and tungsten amber interface, it helps protect your eyes during late-night reading, streaming, and bedroom use without harsh glare or sudden flashes of light.

---

## Preview

<p align="center">
  <img src="docs/images/feature-showcase.jpg" alt="Night Lite concept showcase: Dimmer dial, warm color modes, and sleep timer tools" width="100%" />
  <br />
  <sub><em>Concept preview of the Night Lite dimming dial, warm filter modes, and sleep tools.</em></sub>
</p>

<p align="center">
  <img src="docs/images/ambient-glow.jpg" alt="Night Lite nocturnal ambient banner artwork" width="100%" />
  <br />
  <sub><em>In-app ambient status banner artwork crafted for comfortable low-light viewing.</em></sub>
</p>

---

## Features

### Screen Dimming & Controls
- **Ultra-Low System Overlay**: Draws a touch-transparent translucent dimming layer over apps, the status bar, and the navigation bar (Android 7.0+ / API 24+).
- **Tactile Power Dial**: Central animated ON/OFF dial with live dimming percentage, radial gauge arc, and optional haptic feedback.
- **Precision Sliders & Steppers**: Smooth dimming (`5%` up to your chosen safety limit) and warmth/tint sliders with `-5%` / `+5%` stepper buttons.
- **Live Reading Preview Card**: Preview how readable text looks under your current dim level and filter tint before leaving the app.
- **In-App Preview Fallback**: Test dimming and sleep timers directly inside the app even before granting **Display over other apps** permission.
- **One-Tap Pause (30s)**: Temporarily lift the screen to full brightness for 30 seconds (great for scanning QR codes or viewing photos) without losing your settings.

### Blue-Light Filter Modes & Presets
- **Pure Dim (`OLED`)**: Neutral black dimming layer ideal for OLED battery savings.
- **Candle (`2200K`)**: Deep warm amber tint reducing harsh blue wavelengths.
- **Sunset (`3000K`)**: Balanced warm reading tone keeping text sharp and crisp.
- **Night Vision (`650nm`)**: Deep crimson red glow suited for dark bedrooms and astronomy.
- **Quiet Sage (`4200K`)**: Low-glare muted olive tone for comfortable late reading.
- **Built-In & Custom Presets**: Switch instantly between **Reading**, **Bedtime**, **Ultra Dark**, and **Astronomy**, or save and manage your own custom presets (persisted with DataStore Preferences).

### Sleep Timer & Bedtime Automation
- **Quick Sleep Timer Sheet**: Open directly from the home screen chip to choose preset durations (`15 min`, `30 min`, `45 min`, `1 hr`, `1h 30m`, `2 hrs`) or dial in any **custom duration (`1–240 min`)**.
- **Live Countdown Card**: Displays a smooth progress bar, remaining `MM:SS` timer, estimated clock turn-off time, a **+15 min** extend button, and a **Cancel** control on both the Dimmer and Schedule tabs.
- **Gentle Fade-Out**: Smoothly fades the dimming layer off when the timer ends so sudden brightness doesn't startle you awake.
- **Daily Bedtime Auto-Schedule**: Set recurring start and end times with Material 3 time pickers using `AlarmManager` (no restricted exact-alarm permission required) and automatic re-scheduling after device reboot.

### System Integration & Safety
- **Quick Settings Tile**: Add **Night Lite** to Android's pull-down Quick Settings shade for one-tap toggling from anywhere.
- **Persistent Notification Controls**: Adjust brightness directly from the notification bar with **+10%**, **-10%**, **Pause 30s / Resume**, and **Turn Off** actions, plus a live countdown chronometer while the sleep timer is running.
- **Anti-Lockout Safety Limit**: Choose a hard maximum dim cap (`75%`, `85%`, or `90%`) so the screen can never become completely unreadable.
- **Adaptive Responsive Layout**: Automatically switches between a bottom `NavigationBar` on phones and a side `NavigationRail` on tablets and foldables.

---

## Download & Install APK

A ready-to-install debug APK is included directly in this repository:

- **[`releases/NightLite-debug.apk`](releases/NightLite-debug.apk)**

### How to Install on Android
1. Download `NightLite-debug.apk` onto your Android device.
2. Open the file from your Downloads app or notification shade.
3. If prompted, allow **Install unknown apps** for your browser or file manager.
4. Open **Night Lite**, tap **Grant Permission**, and enable **Display over other apps** for Night Lite.
5. *(Optional)* Allow **Notifications** on Android 13+ so quick controls appear while the dimmer is active.

> **Tip:** To avoid manual APK warnings when publishing broadly, build a signed release APK/AAB in Android Studio using your own keystore.

---

## Permissions

Night Lite follows least-privilege principles and runs completely offline with no ads, trackers, or backend servers.

| Permission | Purpose |
| :--- | :--- |
| `SYSTEM_ALERT_WINDOW` | Required to draw the touch-transparent dimming and tint overlay over other apps. |
| `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_SPECIAL_USE` | Keeps the user-activated dimmer overlay and notification controls running reliably while active. |
| `POST_NOTIFICATIONS` *(Android 13+)* | Displays persistent quick actions (`-10%`, `+10%`, `Pause 30s`, `Turn Off`) and timer countdown. |
| `RECEIVE_BOOT_COMPLETED` | Re-arms your daily bedtime auto-schedule after a device restart. |

> **Android Security Note:** For your safety, Android automatically hides overlays while system permission dialogs or app installers are open.

---

## Tech Stack

- **Language & UI**: Kotlin, Jetpack Compose, Material Design 3
- **Typography**: Bundled local Google Fonts — *Outfit*, *Plus Jakarta Sans*, *JetBrains Mono*
- **Architecture**: MVVM (`ViewModel` + `StateFlow`), reactive `DimmerController` shared across UI, Service, Tile, and BroadcastReceiver
- **Persistence**: Jetpack DataStore Preferences
- **Android Services**: `DimmerOverlayService` (`WindowManager` + `ValueAnimator`), `NightLiteTileService` (`TileService`), `ScheduleReceiver` (`AlarmManager`)
- **Min / Target SDK**: API 24 (Android 7.0) / API 37

---

## Project Structure

```text
app/src/main/java/com/example/
├── MainActivity.kt                  # Edge-to-edge host, adaptive nav, permission launchers
├── data/
│   └── DimmerPreferencesRepository.kt  # DataStore persistence for settings & custom presets
├── model/
│   └── DimmerModels.kt              # Filter modes, presets, UI state, color math & formatters
├── service/
│   ├── DimmerController.kt          # Shared runtime state & service command bridge
│   ├── DimmerOverlayService.kt      # WindowManager overlay, fade animations, timer & notifications
│   ├── NightLiteTileService.kt      # Quick Settings tile
│   ├── ScheduleReceiver.kt          # Bedtime & boot BroadcastReceiver
│   └── ScheduleScheduler.kt         # Inexact daily AlarmManager scheduler
├── ui/
│   ├── components/
│   │   ├── CommonComponents.kt      # Power dial, precision sliders, ambient banner, preview card
│   │   └── SleepTimerComponents.kt  # Active countdown card & quick sleep timer modal sheet
│   ├── screens/
│   │   ├── DimmerScreen.kt          # Main control hub
│   │   ├── ModesScreen.kt           # Filter gallery & custom presets manager
│   │   └── ScheduleScreen.kt        # Sleep timer, bedtime schedule, permissions & safety
│   └── theme/                       # Nocturnal obsidian & amber Material 3 theme
└── viewmodel/
    └── DimmerViewModel.kt           # State management & in-app preview timer fallback
```

---

## Build from Source

1. Clone this repository:
   ```bash
   git clone <your-repo-url>
   cd night-lite
   ```
2. Open the project in **Android Studio** and allow Gradle to sync.
3. Build a debug APK:
   - **Android Studio**: `Build` → `Build Bundle(s) / APK(s)` → `Build APK(s)`
   - **Command Line**:
     ```bash
     ./gradlew :app:assembleDebug
     ```
   Output APK: `app/build/outputs/apk/debug/app-debug.apk`

---

## License

This project is available for personal and educational use. Feel free to customize and extend it for your own Android devices.
