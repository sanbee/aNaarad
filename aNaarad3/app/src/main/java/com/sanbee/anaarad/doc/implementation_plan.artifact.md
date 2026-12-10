# Architecture Migration Plan: Modern Jetpack Compose with ViewModels

This revised plan incorporates the architectural feedback from `architecture_migration_feedback.md` to migrate the **aNaarad** application from a legacy Fragment-and-ViewPager2 structure to a 100% Jetpack Compose single-Activity architecture powered by Unidirectional Data Flow (UDF), `StateFlow`, and dedicated `ViewModel`s.

---

## Executive Summary & Objectives

Currently, the app uses a hybrid architecture:
- `MainActivity` extends `FragmentActivity` and manages XML `ViewPager2` + `TabLayout`.
- UI screens are wrapped in legacy `Fragment` subclasses (`NaaradControlFragment`, `NaaradPlotFragment`, `NaaradSettingFragment`) embedding `ComposeView`.
- State management and background networking are loosely coupled via fragment callbacks, global application references (`NaaradApp`), and direct `SharedPreferences` access in UI logic.

**Target Architecture:**
1. **Single Activity (`ComponentActivity`)**: `MainActivity` will host a top-level `@Composable` `MainScreen` with `TabRow` + `HorizontalPager` (`beyondViewportPageCount = 2`), eliminating `ViewPager2`, `FragmentActivity`, and all `Fragment` classes.
2. **Unidirectional Data Flow (UDF) & StateFlow**: Each screen will be driven by immutable `StateFlow` state emitted from its dedicated `ViewModel`.
3. **Decoupled Repositories**: Preference persistence (`SettingsRepository`) and socket background operations (`NaaradSocketRepository`) are extracted into standalone, testable repositories.
4. **Resilient Background Engine**: `NaaradSocketRepository` runs on an application-level scope (`SupervisorJob() + Dispatchers.IO`) and directly observes `SettingsRepository` flows to trigger `iSleepCO_ThreadSafe.abort()` instantly when timeouts or server IPs change.

---

## Incorporating Architectural Feedback & Risk Mitigations

### 1. Direct Binding between `SettingsRepository` and `NaaradSocketRepository`
- **Mitigation**: `NaaradSocketRepository` accepts `SettingsRepository` as a dependency and collects its `pingTimeoutFlow`, `serverNameFlow`, and `serverPortFlow` within its application scope. When settings change, `NaaradSocketRepository` updates its local config and immediately calls `sleeper.abort()`, waking the socket thread without needing ViewModel bridging.

### 2. Application-Scoped Scope (`applicationScope`) — No `GlobalScope`
- **Mitigation**: `NaaradApp` exposes an application-level coroutine scope `val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)`. `NaaradSocketRepository` uses `applicationScope` so background socket jobs survive configuration changes and screen tab switches cleanly without memory leaks or `GlobalScope`.

### 3. Replay-Enabled Telemetry State Stream (`replay = 1`)
- **Mitigation**: `NaaradSocketRepository` exposes incoming sensor readings via a `SharedFlow(replay = 1, extraBufferCapacity = 64)` or `StateFlow`. When `ControlScreen` or `SensorsScreen` composes (or upon orientation change), it immediately receives the latest reading without waiting for the next 60-second poll.

### 4. Global Screen-Wake Broadcast Receiver & Pager Retain
- **Mitigation**: The screen-wake `BroadcastReceiver` (`ACTION_SCREEN_ON`, `ACTION_USER_PRESENT`) is registered at the `NaaradApp` / `NaaradSocketRepository` level. Screen wake triggers `NaaradSocketRepository.abortSleeper()` directly regardless of which tab is active.
- `HorizontalPager` will use `beyondViewportPageCount = 2` to keep all 3 tab composables alive in memory.

### 5. Dependency Injection & `NaaradViewModelFactory`
- **Mitigation**: Implement `NaaradViewModelFactory` in `NaaradApp` to inject `SettingsRepository` and `NaaradSocketRepository` into `ControlViewModel`, `PlotViewModel`, `SettingsViewModel`, and `MainViewModel`, avoiding runtime `InstantiationException`s.

---

## Architecture Diagram

```
┌────────────────────────────────────────────────────────────────────────┐
│                        UI Layer (Jetpack Compose)                      │
│  MainActivity ───► MainScreen()                                        │
│                        ├──► ControlScreen() [Controls Tab]             │
│                        ├──► SensorsScreen() [Sensors Plot Tab]         │
│                        └──► SettingsScreen() [Settings Tab]            │
└───────────────────────────────────┬────────────────────────────────────┘
                                    │
                                    ▼ (StateFlow & UI Events)
┌────────────────────────────────────────────────────────────────────────┐
│                            ViewModel Layer                             │
│  ├── MainViewModel (Tab selection, blinker state, swipe enable state)  │
│  ├── ControlViewModel (Floorplan positions, lamp states, socket cmds)  │
│  ├── PlotViewModel (Telemetry data points, Vico chart models, units)   │
│  └── SettingsViewModel (App preferences, WiFi & WakeLock state)        │
└───────────────────────────────────┬────────────────────────────────────┘
                                    │
                                    ▼
┌────────────────────────────────────────────────────────────────────────┐
│                        Data & Repository Layer                         │
│  ├── SettingsRepository (SharedPreferences / Flow preference stream)   │
│  └── NaaradSocketRepository (iSleepCO_ThreadSafe + Socket IO Loop)    │
│            ▲                                                           │
│            └────── Direct Flow observation for Ping Timeout changes    │
└────────────────────────────────────────────────────────────────────────┘
```

---

## Proposed Changes

### Component 1: Application Scope & Dependency Injection

#### [MODIFY] [NaaradApp.kt](file:///home/sanjay/Projects/GitHub/aNaarad/aNaarad3/app/src/main/java/naarad/client/tabhost/NaaradApp.kt)
- Instantiates `applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)`.
- Instantiates singleton `SettingsRepository` and `NaaradSocketRepository`.
- Registers screen-wake `BroadcastReceiver` at application level to trigger `socketRepository.abortSleeper()`.
- Provides `NaaradViewModelFactory`.

---

### Component 2: Repository Layer

#### [NEW] [SettingsRepository.kt](file:///home/sanjay/Projects/GitHub/aNaarad/aNaarad3/app/src/main/java/naarad/client/tabhost/data/SettingsRepository.kt)
- Manages `SharedPreferences` read/write operations.
- Exposes type-safe Kotlin `Flow` streams: `serverNameFlow`, `serverPortFlow`, `pingTimeoutFlow`, `plotTimerangeFlow`, `plotUnitFlow`, `themeModeFlow`, `dynamicColorFlow`, `wifiControlFlow`, `wakeControlFlow`.

#### [NEW] [NaaradSocketRepository.kt](file:///home/sanjay/Projects/GitHub/aNaarad/aNaarad3/app/src/main/java/naarad/client/tabhost/data/NaaradSocketRepository.kt)
- Manages low-level socket IO (`openNaaradSocket`, `syncData`, `naaradGetDataHistoryEngine`, `naaradGetCurrentDataEngine`).
- Holds `val sleeper = iSleepCO_ThreadSafe()`.
- Collects `SettingsRepository.pingTimeoutFlow` on `applicationScope` and calls `sleeper.abort()` on updates.
- Exposes `latestTelemetryFlow`: `SharedFlow<String>(replay = 1, extraBufferCapacity = 64)`.
- Exposes `historyDataFlow`: `SharedFlow<List<String>>(replay = 1)`.

---

### Component 3: ViewModel Layer

#### [NEW] [MainViewModel.kt](file:///home/sanjay/Projects/GitHub/aNaarad/aNaarad3/app/src/main/java/naarad/client/tabhost/ui/MainViewModel.kt)
- Observes `latestTelemetryFlow` from `NaaradSocketRepository` to trigger tab indicator blinking ("Sensors" tab title turns green briefly).
- Manages `selectedTabIndex` and `isSwipeEnabled`.

#### [MODIFY] [ControlViewModel.kt](file:///home/sanjay/Projects/GitHub/aNaarad/aNaarad3/app/src/main/java/naarad/client/tabhost/ControlViewModel.kt)
- Injects `SettingsRepository` and `NaaradSocketRepository`.
- Exposes `ControlUiState` `StateFlow`:
  - `lampStates`: `List<Boolean>`
  - `bulbPositions`: `List<Offset>`
  - `bubblePositions`: `List<Offset>`
  - `sensorReadings`: `Map<Int, Pair<Float, String>>`
- Collects `latestTelemetryFlow` (replayed) and updates sensor readings state.
- Implements `toggleLamp(index)`, `updateBulbPosition(index, offset)`, and `updateBubblePosition(index, offset)`.

#### [NEW] [PlotViewModel.kt](file:///home/sanjay/Projects/GitHub/aNaarad/aNaarad3/app/src/main/java/naarad/client/tabhost/ui/PlotViewModel.kt)
- Injects `SettingsRepository` and `NaaradSocketRepository`.
- Replaces/wraps `NaaradViewModel`.
- Exposes `PlotUiState` `StateFlow`:
  - `series0Data`: `List<TelemetryDataPoint>`
  - `series1Data`: `List<TelemetryDataPoint>`
  - `plotUnit`: `"C"` or `"F"`
  - `baseTimestamp`: `Double`
- Collects telemetry flows from `NaaradSocketRepository` and builds Vico chart data points safely.
- Implements `toggleTemperatureUnit()`.

#### [NEW] [SettingsViewModel.kt](file:///home/sanjay/Projects/GitHub/aNaarad/aNaarad3/app/src/main/java/naarad/client/tabhost/ui/SettingsViewModel.kt)
- Injects `SettingsRepository` and `NaaradApp` (for WiFi/WakeLock actions).
- Exposes `SettingsUiState` `StateFlow`:
  - `serverName`: `String`
  - `serverPort`: `String`
  - `pingTimeout`: `String`
  - `plotTimerange`: `String`
  - `themeMode`: `Int`
  - `dynamicColor`: `Boolean`
  - `wifiControl`: `Boolean`
  - `wakeControl`: `Boolean`
- Implements `updateServerName()`, `updateServerPort()`, `updatePingTimeout()`, `updateThemeMode()`, `toggleWifiControl()`, `toggleWakeControl()`.

---

### Component 4: Jetpack Compose UI

#### [MODIFY] [MainActivity.kt](file:///home/sanjay/Projects/GitHub/aNaarad/aNaarad3/app/src/main/java/naarad/client/tabhost/MainActivity.kt)
- Extends `ComponentActivity`.
- Sets content to `NaaradTheme` + `MainScreen()`.
- Eliminates ViewPager2, TabLayout, and Fragment transactions.

#### [NEW] [MainScreen.kt](file:///home/sanjay/Projects/GitHub/aNaarad/aNaarad3/app/src/main/java/naarad/client/tabhost/ui/MainScreen.kt)
- Displays `PrimaryTabRow` / `TabRow` with custom tab indicators and blinking state.
- Hosts `HorizontalPager(beyondViewportPageCount = 2, userScrollEnabled = isSwipeEnabled)`.
- Renders `ControlScreen()`, `SensorsScreen()`, and `SettingsScreen()`.

#### [NEW] [ControlScreen.kt](file:///home/sanjay/Projects/GitHub/aNaarad/aNaarad3/app/src/main/java/naarad/client/tabhost/ui/ControlScreen.kt)
- Pure `@Composable fun ControlScreen(viewModel: ControlViewModel)`.
- Disables pager swipe while user drags bulbs/bubbles on floorplan.

#### [NEW] [SensorsScreen.kt](file:///home/sanjay/Projects/GitHub/aNaarad/aNaarad3/app/src/main/java/naarad/client/tabhost/ui/SensorsScreen.kt)
- Pure `@Composable fun SensorsScreen(viewModel: PlotViewModel)`.
- Renders Vico `CartesianChartHost` with safe non-empty series validation.

#### [NEW] [SettingsScreen.kt](file:///home/sanjay/Projects/GitHub/aNaarad/aNaarad3/app/src/main/java/naarad/client/tabhost/ui/SettingsScreen.kt)
- Pure `@Composable fun SettingsScreen(viewModel: SettingsViewModel)`.

---

### Component 5: Deletions & Cleanups

#### [DELETE] [NaaradAbstractFragment.kt](file:///home/sanjay/Projects/GitHub/aNaarad/aNaarad3/app/src/main/java/naarad/client/tabhost/NaaradAbstractFragment.kt)
#### [DELETE] [NaaradControlFragment.kt](file:///home/sanjay/Projects/GitHub/aNaarad/aNaarad3/app/src/main/java/naarad/client/tabhost/NaaradControlFragment.kt)
#### [DELETE] [NaaradPlotFragment.kt](file:///home/sanjay/Projects/GitHub/aNaarad/aNaarad3/app/src/main/java/naarad/client/tabhost/NaaradPlotFragment.kt)
#### [DELETE] [NaaradSettingFragment.kt](file:///home/sanjay/Projects/GitHub/aNaarad/aNaarad3/app/src/main/java/naarad/client/tabhost/NaaradSettingFragment.kt)
#### [DELETE] [NaaradPagerAdapter.kt](file:///home/sanjay/Projects/GitHub/aNaarad/aNaarad3/app/src/main/java/naarad/client/tabhost/NaaradPagerAdapter.kt)
#### [DELETE] [NaaradViewModel.kt](file:///home/sanjay/Projects/GitHub/aNaarad/aNaarad3/app/src/main/java/naarad/client/tabhost/NaaradViewModel.kt) *(Superseded by `PlotViewModel` + `NaaradSocketRepository`)*

---

## Step-by-Step Implementation Roadmap

1. **Step 1: Application Scope & Repositories**:
   - Update `NaaradApp` with `applicationScope` and `NaaradViewModelFactory`.
   - Create `SettingsRepository` and `NaaradSocketRepository`.
   - Bind `SettingsRepository` flows directly to `NaaradSocketRepository`.

2. **Step 2: ViewModels & StateFlows**:
   - Implement `MainViewModel`, `ControlViewModel`, `PlotViewModel`, `SettingsViewModel`.

3. **Step 3: Standalone Composables**:
   - Create `ControlScreen`, `SensorsScreen`, and `SettingsScreen` composables.

4. **Step 4: MainScreen & Host Migration**:
   - Create `MainScreen` with `TabRow` and `HorizontalPager(beyondViewportPageCount = 2)`.
   - Update `MainActivity` to `ComponentActivity` hosting `MainScreen()`.

5. **Step 5: Cleanup & Deletion**:
   - Remove legacy fragment classes, adapter files, and old layout XML files (`activity_main.xml`, `activity_naarad_control.xml`, `activity_naarad_plot.xml`, `activity_naarad_setting.xml`).

---

## Verification Plan

### Automated Verification
- Execute `:app:compileDebugKotlin` and `:app:assembleDebug` via `gradle_build` to verify zero compilation or reference errors.

### Manual Runtime Verification
- Deploy to `emulator-5554` using `deploy` tool.
- Inspect screen state via `ui_state` and `take_screenshot`:
  1. Verify smooth tab switching between Controls, Sensors, and Settings tabs.
  2. Verify drag-and-drop lightbulb/speech bubble movement without accidental tab swiping.
  3. Verify ping timeout changes in Settings tab instantly wake up socket polling.
  4. Verify historical and live sensor temperature plotting on Vico chart upon tab load and configuration change (orientation rotation).
  5. Verify screen wake receiver triggers socket sync across all active tabs.
