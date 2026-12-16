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
│   ControlViewModel   │       │    PlotViewModel     │       │  SettingsViewModel   │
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
app/src/main/java/naarad/client/tabhost/
├── MainActivity.kt               # Single host Activity (ComponentActivity)
├── NaaradApp.kt                  # Application class & ViewModelProvider.Factory
├── NaaradUtils.kt                # Socket, string parsing, & preference utilities
├── iSleep.kt                     # Thread-safe coroutine sleeper synchronization
├── theme/                        # Material 3 Theme, Color, and Typography
├── data/
│   ├── SettingsRepository.kt     # SharedPreferences & reactive StateFlows
│   └── NaaradSocketRepository.kt # TCP socket engine (applicationScope + coroutines)
└── ui/
    ├── MainScreen.kt             # Top-level TabRow + HorizontalPager layout
    ├── MainViewModel.kt          # Tab selection, swipe state, & Sensors green blinker
    ├── ControlScreen.kt         # Floorplan overlay, drag-and-drop, & speak-bubbles
    ├── ControlViewModel.kt       # Lamp states & bubble temperature state
    ├── SensorsScreen.kt          # Vico 2.1.3 Compose time-series line chart
    ├── PlotViewModel.kt          # Chart model producer, unit conversion, & pruning
    ├── SettingsScreen.kt         # Server IP, orientation lock, & theme settings
    └── SettingsViewModel.kt      # Settings UI state flow combiner
```

---

## 🔑 Key Engineering Patterns & Standards

### 1. 100% Jetpack Compose UI
- **Zero Legacy Views or Fragments**: Do not introduce XML layout files, `FragmentActivity` subclasses, or legacy `Fragment` wrappers (`Naarad*Fragment`). All UI screens belong in package `naarad.client.tabhost.ui` as pure `@Composable` functions.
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
- **Replay & SharedFlow**: `NaaradSocketRepository` emits live telemetry via `latestTelemetryFlow`, historical batches via `historyDataFlow`, and prepended older historical records via `oldHistoryDataFlow`.
- **Process Context Fallback**: `NaaradUtils.isWifiConnected` uses `NaaradApp.instance` as fallback context so background socket initialization is 100% reliable on launch.

### 4. Plotting Engine & Data Stream Management (Vico Compose v2.1.3)
- **Model Producer**: Driven by `PlotViewModel.modelProducer` (`CartesianChartModelProducer`).
- **Series Protection**: Only pass non-empty series (`if (coords != null && coords.first.isNotEmpty())`) to `lineSeries { ... }` inside `runTransaction` to prevent Vico `Series can’t be empty` exceptions.
- **Chronological Data Stream & $O(K)$ Pruning**:
  - `nodeSeriesData` retains strict chronological ordering ($t_0 < t_1 < \dots < t_{\text{last}}$) without invoking expensive sorting.
  - Live data appends to the end; `publishOldHistoryJSON()` prepends older historical data directly to index 0.
  - `pruneAllSeries()` prunes entries older than `livePlotTimerange` from index 0 in linear $O(K)$ deque order.
  - Expanding `plotTimerange` sets `historyFetchNeeded = true`, triggering `syncData()` to fetch, filter via `extractOldHistoricalData()`, and prepend older records.

### 5. Focus, Keyboard & Pager Management
- **Startup Focus**: `MainScreen` uses `rememberPagerState(initialPage = 0)` to start on the **Controls** tab.
- **IME Done Action**: Settings text fields (`plotTimerange`, `pingTimeout`, `reSyncTimescale`) update local state while typing and fire setting change callbacks **only when Done is pressed** on the keyboard (`ImeAction.Done`).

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
