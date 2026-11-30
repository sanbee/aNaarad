# Architecture Migration Plan: Modern Jetpack Compose with ViewModels

This plan outlines an **incremental, step-by-step migration** of the **aNaarad** application to a 100% Jetpack Compose single-Activity architecture with `ViewModel`s and Unidirectional Data Flow (UDF).

> [!NOTE]
> **Incremental Execution Principle**: Every step in this plan is fully isolated and self-contained. At the completion of **EACH** step, the app builds cleanly (`:app:assembleDebug`) and is fully runnable on the device/emulator for user review and feedback before proceeding to the next step.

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

## Architectural Principles & Risk Mitigations

1. **Direct Binding (`SettingsRepository` -> `NaaradSocketRepository`)**:
   - `NaaradSocketRepository` observes `SettingsRepository.pingTimeoutFlow`, `serverNameFlow`, and `serverPortFlow` within its application scope. Updating settings instantly triggers `sleeper.abort()` on `iSleepCO_ThreadSafe` without requiring ViewModels to bridge calls.

2. **Application Scope (`applicationScope`)**:
   - `NaaradApp` provides `applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)`. `NaaradSocketRepository` operates on this app-level scope so background socket jobs survive configuration changes and tab switches cleanly without using `GlobalScope`.

3. **Replay-Enabled Telemetry State (`replay = 1`)**:
   - `NaaradSocketRepository` exposes incoming readings via `SharedFlow(replay = 1, extraBufferCapacity = 64)`. When `ControlScreen` or `SensorsScreen` composes or after a screen rotation, the latest telemetry reading renders immediately.

4. **Global Screen-Wake Receiver & Pager Retain**:
   - The screen-wake `BroadcastReceiver` (`ACTION_SCREEN_ON`, `ACTION_USER_PRESENT`) is registered at the `NaaradApp` / `NaaradSocketRepository` level. Screen wake triggers `NaaradSocketRepository.abortSleeper()` directly regardless of which tab is active.
   - `HorizontalPager` uses `beyondViewportPageCount = 2` to keep all 3 tab composables alive in memory.

5. **Dependency Injection & `NaaradViewModelFactory`**:
   - `NaaradApp` provides `NaaradViewModelFactory` to inject `SettingsRepository` and `NaaradSocketRepository` into `ControlViewModel`, `PlotViewModel`, `SettingsViewModel`, and `MainViewModel`, preventing runtime `InstantiationException`s.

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

## Step-by-Step Incremental Migration Roadmap

Each step below is executed independently. After completing each step, the app will be built and deployed for user review before proceeding to the next step.

---

### Step 1: `SettingsRepository` & `SettingsViewModel` Integration
- **Goal**: Extract preference reading/writing into `SettingsRepository` and introduce `SettingsViewModel`.
- **Changes**:
  - Create [NEW] `SettingsRepository.kt` with Kotlin `Flow` reactive streams for all preferences.
  - Create [NEW] `SettingsViewModel.kt` taking `SettingsRepository`.
  - Refactor `NaaradSettingFragment` / `SettingsScreen` to consume `SettingsViewModel` instead of directly accessing `SharedPreferences` or `NaaradAbstractFragment`.
- **Deliverable & Review**:
  - Build `:app:assembleDebug`, deploy to emulator/device.
  - **User Review Point**: Test Settings screen toggles (Theme mode, Dynamic color, Server IP, Port, Ping timeout) and verify persistence.

---

### Step 2: `NaaradSocketRepository` & Application Scope (`NaaradApp`)
- **Goal**: Centralize background socket operations and `iSleepCO_ThreadSafe` polling in `NaaradSocketRepository` decoupled from UI fragments.
- **Changes**:
  - Update `NaaradApp.kt` to initialize `applicationScope` (`CoroutineScope(SupervisorJob() + Dispatchers.IO)`), `NaaradViewModelFactory`, and the global screen-wake `BroadcastReceiver`.
  - Create [NEW] `NaaradSocketRepository.kt` managing background socket polling, history fetching, and direct observation of `SettingsRepository` flows (triggering `sleeper.abort()` on timeout changes).
  - Update `NaaradViewModel.kt` to delegate socket calls to `NaaradSocketRepository`.
- **Deliverable & Review**:
  - Build `:app:assembleDebug`, deploy to emulator/device.
  - **User Review Point**: Test live polling, setting timeout change unblocking, and screen wake triggers.

---

### Step 3: `ControlViewModel` & Floorplan `ControlScreen` Modernization
- **Goal**: Refactor `ControlViewModel` and `ControlScreen` to use Unidirectional Data Flow (UDF).
- **Changes**:
  - Refactor `ControlViewModel.kt` to observe `latestTelemetryFlow` from `NaaradSocketRepository` and `SettingsRepository`.
  - Expose `ControlUiState` (`lampStates`, `bulbPositions`, `bubblePositions`, `sensorReadings`).
  - Refactor `NaaradControlFragment` / `ControlScreen` to render using `ControlViewModel` state.
- **Deliverable & Review**:
  - Build `:app:assembleDebug`, deploy to emulator/device.
  - **User Review Point**: Test floorplan drag-and-drop bulb/bubble movements, lamp buttons, and live temperature reading bubbles.

---

### Step 4: `PlotViewModel` & `SensorsScreen` Modernization
- **Goal**: Modernize telemetry series state management and Vico chart rendering.
- **Changes**:
  - Create [NEW] `PlotViewModel.kt` observing `NaaradSocketRepository` history/live telemetry flows and `SettingsRepository` plot unit preferences.
  - Expose `PlotUiState` (`series0Data`, `series1Data`, `plotUnit`, `baseTimestamp`).
  - Refactor `NaaradPlotFragment` / `SensorsScreen` to observe `PlotViewModel` state and render Vico `CartesianChartHost` with safe non-empty series checks.
- **Deliverable & Review**:
  - Build `:app:assembleDebug`, deploy to emulator/device.
  - **User Review Point**: Test historical & live temperature plotting on the Vico chart, unit toggling (`°C`/`°F`), and screen orientation change retention.

---

### Step 5: `MainScreen`, `TabRow` + `HorizontalPager` & Pure Compose `MainActivity`
- **Goal**: Eliminate ViewPager2, TabLayout, and all legacy Fragment wrappers, achieving a 100% pure Compose single-Activity architecture.
- **Changes**:
  - Create [NEW] `MainViewModel.kt` managing selected tab index, swipe gesture enable state, and tab indicator blinker.
  - Create [NEW] `MainScreen.kt` featuring `TabRow` and `HorizontalPager(beyondViewportPageCount = 2)`.
  - Refactor `MainActivity.kt` to extend `ComponentActivity` hosting `MainScreen()`.
  - Delete legacy fragment wrappers: `NaaradControlFragment.kt`, `NaaradPlotFragment.kt`, `NaaradSettingFragment.kt`, `NaaradAbstractFragment.kt`, `NaaradPagerAdapter.kt`, and `NaaradViewModel.kt`.
- **Deliverable & Review**:
  - Build `:app:assembleDebug`, deploy to emulator/device.
  - **User Review Point**: Final end-to-end review of the single-Activity 100% Jetpack Compose application across all 3 tabs.

---

## Verification Plan

### Automated Verification (At Every Step)
- Execute `:app:compileDebugKotlin` and `:app:assembleDebug` via `gradle_build` to verify clean compilation with zero build errors.

### Manual Runtime Verification (At Every Step)
- Deploy to `emulator-5554` using `deploy` tool.
- Inspect screen UI state via `ui_state` and `take_screenshot` to confirm functional parity and zero runtime crashes.
