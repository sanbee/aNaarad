# Architecture Migration Plan Review & Feedback

**Overall Assessment:** Yes, the migration plan is well-structured, idiomatic for modern Android, and directly solves the cross-tab polling problem. Moving your `iSleepCO_ThreadSafe` polling loop into `NaaradSocketRepository`—while having `SettingsRepository` emit preference changes via `Flow`—cleanly decouples your background socket engine from individual screens.

Here are **five practical things to watch out for** during implementation to avoid subtle bugs:

---

## 1. Wire `SettingsRepository` Directly to `NaaradSocketRepository`
* **The Risk:** In your plan, `SettingsViewModel` updates `SettingsRepository`, while `NaaradSocketRepository` runs the `iSleepCO_ThreadSafe` polling loop. If `NaaradSocketRepository` does not observe `SettingsRepository` directly, changing the polling interval in the Settings tab won't trigger `sleeper.abort()` unless a ViewModel manually bridges them.
* **The Fix:** Inject `SettingsRepository` into `NaaradSocketRepository` and collect the polling interval `Flow` inside the repository's background scope. Whenever the interval emits a new value, update the interval and call `iSleepCO_ThreadSafe.abort()` immediately.

## 2. Avoid `GlobalScope` for `NaaradSocketRepository`
* **The Risk:** Because `NaaradSocketRepository` sits below the ViewModels, it cannot use `viewModelScope`. Using `GlobalScope` makes testing difficult and can leak connections if not managed carefully.
* **The Fix:** Create a dedicated, injectable application-level scope (`CoroutineScope(SupervisorJob() + Dispatchers.IO)`) in your `NaaradApp` class (or DI container) and pass it into `NaaradSocketRepository`. Using `SupervisorJob()` ensures that a temporary socket timeout or exception doesn't permanently kill the repository's coroutine scope.

## 3. Share the Same Telemetry State Across `ControlScreen` and `SensorsScreen`
* **The Risk:** Your plan lists `sensorReadings` inside `ControlViewModel` and `series0Data`/`series1Data` inside `PlotViewModel`, plus a blinker indicator in `MainViewModel`. Because `NaaradSocketRepository` exposes telemetry via a `SharedFlow<String>`, remember that a `SharedFlow` (with default `replay = 0`) drops events if no collector is active yet.
* **The Fix:** Configure the repository's telemetry flow with `replay = 1` (or use `stateIn` / `StateFlow` for the latest reading) so that when `ControlScreen` or `SensorsScreen` first composes—or when the user rotates the phone—it immediately receives the latest sensor reading without waiting for the next 60-second poll.

## 4. Be Careful with `HorizontalPager` Page Lifecycle (`beyondViewportPageCount`)
* **The Risk:** By default in Jetpack Compose, `HorizontalPager` only composes the currently visible page and disposes of off-screen pages. If `SensorsScreen` holds the `DisposableEffect` for your screen-wake `BroadcastReceiver`, that receiver will unregister whenever the user switches to the Controls or Settings tab.
* **The Fix:** If the screen-wake `BroadcastReceiver` needs to trigger a socket sync regardless of which tab is currently open, move that listener out of `SensorsScreen` and into `MainScreen` (or an app lifecycle observer) so it stays active across all tabs.

## 5. Dependency Injection & ViewModel Creation
* **The Risk:** Notice that `ControlViewModel`, `PlotViewModel`, and `SettingsViewModel` will all require constructor parameters (`SettingsRepository`, `NaaradSocketRepository`). Calling `viewModel()` in Compose without a factory or DI framework will throw a runtime `InstantiationException` because `ViewModelProvider` only knows how to instantiate zero-argument constructors by default.
* **The Fix:** Either introduce **Hilt** (or **Koin**) to inject repositories into your ViewModels cleanly, or write a lightweight `ViewModelProvider.Factory` in `NaaradApp` to supply the singleton repositories to each ViewModel.
