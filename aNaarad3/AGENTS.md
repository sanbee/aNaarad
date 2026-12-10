# AGENTS.md — Developer & AI Engineering Guide

Welcome to the **aNaarad (aNaarad3)** codebase. This document serves as an architectural overview, coding standards guide, and operational reference for AI agents and developers working on this project.

---

## 🏛️ Project & Architectural Overview

**aNaarad** is a native Android smart home telemetry application designed for real-time sensor data acquisition, time-series plotting, and interactive device control.

The codebase follows a **100% Jetpack Compose, Single-Activity Architecture** with **Unidirectional Data Flow (UDF)** and **Reactive Repositories**.

```
                           ┌───────────────────────────────┐
                           │         MainActivity          │
                           └───────────────┬───────────────┘
                                           │ setContent
                                           ▼
                           ┌───────────────────────────────┐
                           │          MainScreen           │
                           │  (TabRow + HorizontalPager)   │
                           └───────┬───────┬───────┬───────┘
                                   │       │       │
            ┌──────────────────────┘       │       └──────────────────────┐
            ▼                              ▼                              ▼
┌──────────────────────┐       ┌──────────────────────┐       ┌──────────────────────┐
│    ControlScreen     │       │    SensorsScreen     │       │    SettingsScreen    │
│ (Floorplan & Bulbs)  │       │ (Vico Line Chart)    │       │(Preferences & Config)│
└──────────┬───────────┘       └──────────┬───────────┘       └──────────┬───────────┘
           │                              │                              │
           ▼                              ▼                              ▼
┌──────────────────────┐       ┌──────────────────────┐       ┌──────────────────────┐
│   ControlViewModel   │       │   SensorsViewModel   │       │  SettingsViewModel   │
└──────────┬───────────┘       └──────────┬───────────┘       └──────────┬───────────┘
           │                              │                              │
           └──────────────────────────────┼──────────────────────────────┘
                                          │
                                          ▼
                      ┌──────────────────────────────────────┐
                      │    Repositories & Socket Engine      │
                      │ ┌──────────────────────────────────┐ │
                      │ │        SettingsRepository        │ │
                      │ ├──────────────────────────────────┤ │
                      │ │      NaaradSocketRepository      │ │
                      │ └──────────────────────────────────┘ │
                      └──────────────────────────────────────┘
```

---

## 📁 Repository Structure

```
app/src/main/java/com/sanbee/anaarad/
├── MainActivity.kt               # Single host Activity (ComponentActivity)
├── NaaradApp.kt                  # Application class & ViewModelProvider.Factory
├── NaaradUtils.kt                # Socket, string parsing, & preference utilities
├── iSleep.kt                     # Thread-safe coroutine sleeper (ISleep_co/_co2 are variant drafts)
├── theme/                        # Material 3 Theme, Color, and Typography
├── doc/                          # Changelog.txt + migration/refactoring history — read before big changes
├── data/
│   ├── SettingsRepository.kt     # SharedPreferences & reactive StateFlows
│   └── NaaradSocketRepository.kt # TCP socket engine (applicationScope + coroutines)
├── ui/                           # App shell only: TabRow + Pager + MainViewModel
│   ├── MainScreen.kt             # Top-level TabRow + HorizontalPager layout; wires feature screens
│   └── MainViewModel.kt          # Tab selection, swipe state, & Sensors green blinker
├── control/                      # Controls tab feature (screen + ViewModel + UiState together)
│   ├── ControlScreen.kt          # Floorplan overlay, drag-and-drop, & speak-bubbles
│   └── ControlViewModel.kt       # Lamp states, bubble temperature & position state (ControlUiState)
├── sensors/                      # Sensors tab feature
│   ├── SensorsScreen.kt          # Vico 2.1.3 Compose time-series line chart
│   └── SensorsViewModel.kt       # Chart model producer, unit conversion, & pruning (SensorsUiState)
└── settings/                     # Settings tab feature
    ├── SettingsScreen.kt         # Server IP, orientation lock, & theme settings
    └── SettingsViewModel.kt      # Settings UI state flow combiner
```

- **Package-by-feature**: each tab lives in its own package (`control/`, `sensors/`, `settings/`) with screen + ViewModel + UiState colocated and sharing the feature prefix. `ui/` holds only the shell that wires the tabs. Shared infrastructure stays in the root package and `data/`.

---

## 🔑 Key Engineering Patterns & Standards

### 1. 100% Jetpack Compose UI
- **Zero Legacy Views or Fragments**: Do not introduce XML layout files, `FragmentActivity` subclasses, or legacy `Fragment` wrappers (`Naarad*Fragment`). All UI screens belong in their feature package (`com.sanbee.anaarad.control` / `.sensors` / `.settings`) as pure `@Composable` functions.
- **Material 3**: Use `androidx.compose.material3` components exclusively (`Surface`, `Card`, `Button`, `FilterChip`, `Switch`, `OutlinedTextField`).

### 2. State Management & Unidirectional Data Flow (UDF)
- **ViewModels**: Expose immutable `StateFlow<UiState>` using `asStateFlow()`.
- **UI Composables**: Consume ViewModels via `collectAsStateWithLifecycle()` and trigger user actions via lambdas (e.g. `onLampToggle: (Int) -> Unit`).
- **State Updates**: Mutate state via `_uiState.update { current -> ... }` to ensure atomic, thread-safe updates.

### 3. Socket & Telemetry Data Handling
- **Raw Socket String Parsing**: Server socket messages contain length metadata prefixes (e.g., `"54 {"node_id":1,"degc":20.5...}"`). **Always** extract the `{...}` JSON payload using `NaaradUtils.getJSONStr(message)` before instantiating `JSONObject()`.
- **JSON Key Mapping**:
  - `node_id`: Node ID (`1` or `3`).
  - `degc`: Temperature in °C.
  - `time`: Epoch timestamp.
- **Replay & SharedFlow**: `NaaradSocketRepository` emits telemetry via `latestTelemetryFlow` and `historyDataFlow`. Accumulate multi-node history into combined lists before emitting to avoid buffer overwrites.

### 4. Plotting Engine (Vico Compose v2.1.3)
- **Model Producer**: Driven by `SensorsViewModel.modelProducer` (`CartesianChartModelProducer`).
- **Series Protection**: Only pass non-empty series (`if (coords != null && coords.first.isNotEmpty())`) to `lineSeries { ... }` inside `runTransaction` to prevent Vico `Series can’t be empty` exceptions.
- **Pruning**: Automatically trim data points older than `NaaradUtils.livePlotTimerange` relative to `globalMaxX`.

### 5. Focus & Pager Management
- **Startup Focus**: `MainScreen` uses `rememberPagerState(initialPage = 0)` to start on the **Controls** tab.
- **Off-Screen Focus Prevention**: Off-screen pager pages use `.focusProperties { canFocus = pagerState.currentPage == page }` so text fields in `SettingsScreen` do not steal focus or open the soft keyboard on launch.

---

## 🛠️ Build & Verification Commands

```bash
# Compile Kotlin sources
./gradlew :app:compileDebugKotlin

# Build Debug APK
./gradlew :app:assembleDebug

# Deploy to Device / Emulator
./gradlew :app:installDebug
```

---

## 📄 License
This codebase is licensed under the **GNU General Public License v3.0 (GPL-3.0)**.
