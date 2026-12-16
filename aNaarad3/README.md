# aNaarad (aNaarad3)

[![Android SDK](https://img.shields.io/badge/Android-SDK%2035-brightgreen.svg)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.2-blue.svg)](https://kotlinlang.org)
[![Compose](https://img.shields.io/badge/UI-Jetpack%20Compose%20Material%203-blueviolet.svg)](https://developer.android.com/jetpack/compose)
[![Plotting](https://img.shields.io/badge/Plotting-Vico%20Compose%20v2.1.3-orange.svg)](https://github.com/patrykandpatrick/vico)

**aNaarad** is a modern, responsive, 100% Jetpack Compose native Android client application designed for real-time smart home telemetry, multi-node sensor data acquisition, time-series plotting, and interactive device control.

The app communicates directly over local TCP sockets with a home telemetry server, providing live monitoring, historical data synchronization, and interactive floorplan controls.

---

## 📱 Tab Screens & Features

| Controls Tab | Sensors Tab | Settings Tab |
| :---: | :---: | :---: |
| ![Controls Tab](docs/screenshots/tab_controls.png) | ![Sensors Tab](docs/screenshots/tab_sensors.png) | ![Settings Tab](docs/screenshots/tab_settings.png) |
| **🎛️ Interactive Floorplan & Switches** | **📈 Real-Time & Historical Plotting** | **⚙️ Network, Orientation & Theme Config** |

### 1. 🎛️ Controls Tab (`ControlScreen`)
- **Interactive Floorplan Overlay**: Long-press and drag-and-drop lightbulb icons and room speak-bubbles to match your physical home layout. Position coordinates persist across app restarts.
- **Device Toggles**: Single-tap lightbulb icons or right-hand toggle buttons (`Lamp 1`, `Lamp 2`, `Lamp 3`) to control lighting circuits remotely.
- **Live Sensor Speak-Bubbles**: Real-time temperature speech bubbles positioned over room locations (`Node 1` and `Node 3`). Single-tap any speak-bubble to toggle displayed units between **°C** and **°F** with persistent preference saving.

### 2. 📈 Sensors Tab (`SensorsScreen`)
- **High-Performance Vico Plotting**: Native time-series telemetry plotting powered by **Vico Compose (v2.1.3)** with zero legacy View or Fragment overhead.
- **Historical Data & Live Telemetry**: Automatically plots historical data upon startup and appends live telemetry readings seamlessly on ping timeout.
- **Dynamic Plot Expansion & Pruning**: 
  - **Expansion**: Expanding `Plot Timerange` (e.g. `1d` $\rightarrow$ `2d`) queries older historical records from the server, extracts packets prior to current memory start via `extractOldHistoricalData()`, and prepends them to the left of the chart.
  - **Pruning**: Shrinking `Plot Timerange` (e.g. `2d` $\rightarrow$ `2h`) or appending live data automatically prunes entries older than `Plot Timerange` from index 0 in linear $O(K)$ time without sorting overhead.
- **Material 3 Clickable Y-Axis Button**: Tap the Material 3 Y-axis button (**"Temperature (C)"** / **"Temperature (F)"**) on the left side of the chart to toggle displayed plot units between °C and °F in real time.
- **Sensors Tab Blinker**: Smoothly fades the Sensors tab title to **Green** and back to normal text color via `animateColorAsState` on new telemetry arrival.

### 3. ⚙️ Settings Tab (`SettingsScreen`)
- **Server Connection**: Configure target server IP address and TCP port.
- **Screen Orientation Lock**: Choose between **Landscape** (locks app in landscape mode), **Portrait** (locks app in portrait mode), or **Device** (follows physical device sensors). Default is **Landscape**.
- **IME Done Action Inputs**: Configure `Ping Timeout`, `Plot Timerange`, and `ReSync Scale` using DHMS format inputs (e.g. `2d`, `1h30m20s`, `10m`, `45s`, `120`). Input updates are held in local state while typing and fire setting change callbacks **only when Done is pressed** on the keyboard.
- **Theme & Appearance**: Select **System**, **Light**, or **Dark** Theme Mode, or enable **Material You Dynamic Colors** (Android 12+).
- **Power & Network Controls**: Toggle CPU wake locks and Wi-Fi locks to ensure continuous background polling.

---

## 🛠️ Architecture & Tech Stack

- **UI Framework**: 100% Declarative Jetpack Compose with Material 3 (`androidx.compose.material3`).
- **Single-Activity Architecture**: Hosted by [`MainActivity.kt`](file:///home/sanjay/Projects/GitHub/aNaarad/aNaarad3/app/src/main/java/naarad/client/tabhost/MainActivity.kt) extending `ComponentActivity`, using Compose [`MainScreen`](file:///home/sanjay/Projects/GitHub/aNaarad/aNaarad3/app/src/main/java/naarad/client/tabhost/ui/MainScreen.kt) with `TabRow` and `HorizontalPager(beyondViewportPageCount = 2)`.
- **Unidirectional Data Flow (UDF)**:
  - [`MainViewModel`](file:///home/sanjay/Projects/GitHub/aNaarad/aNaarad3/app/src/main/java/naarad/client/tabhost/ui/MainViewModel.kt): Drives tab selection, swipe state, and green Sensors title blinker.
  - [`ControlViewModel`](file:///home/sanjay/Projects/GitHub/aNaarad/aNaarad3/app/src/main/java/naarad/client/tabhost/ControlViewModel.kt): Drives floorplan positions, lamp states, and speak-bubble temperatures.
  - [`PlotViewModel`](file:///home/sanjay/Projects/GitHub/aNaarad/aNaarad3/app/src/main/java/naarad/client/tabhost/ui/PlotViewModel.kt): Drives Vico chart series data, unit conversions, and range pruning.
  - [`SettingsViewModel`](file:///home/sanjay/Projects/GitHub/aNaarad/aNaarad3/app/src/main/java/naarad/client/tabhost/ui/SettingsViewModel.kt): Drives app settings, theme mode, and screen orientation preferences.
- **Data & Socket Layer**:
  - [`SettingsRepository`](file:///home/sanjay/Projects/GitHub/aNaarad/aNaarad3/app/src/main/java/naarad/client/tabhost/data/SettingsRepository.kt): Persistent preferences backed by `SharedPreferences` and reactive `StateFlow`s.
  - [`NaaradSocketRepository`](file:///home/sanjay/Projects/GitHub/aNaarad/aNaarad3/app/src/main/java/naarad/client/tabhost/data/NaaradSocketRepository.kt): Coroutine-based background TCP socket engine on `applicationScope` with non-blocking `iSleep`.
- **Target SDK**: Android 15 (API 35) \| **Min SDK**: Android 8.0 (API 26)

---

## 🚀 Building & Running

### Prerequisites
- Android Studio Ladybug or later
- JDK 17 / 21

### Build Debug APK
```bash
./gradlew app:assembleDebug
```

### Build Signed Release APK
```bash
./gradlew app:assembleRelease
```
The output APK is generated at:
`app/build/outputs/apk/release/app-release.apk`

---

## 📄 License
This project is licensed under the **GNU General Public License v3.0 (GPL-3.0)** - see the [LICENSE](LICENSE) file for details.
