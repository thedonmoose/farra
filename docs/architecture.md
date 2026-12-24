# Architecture

Farra provides virtual HID mouse and keyboard input from an Android UI to the local kernel via direct `/dev/uinput` or a Shizuku-hosted `/dev/uhid` service.

## Dataflow

```text
TouchpadScreen / StatusScreen (Compose)
  ├── TouchpadSurfaceView ──► TouchpadGestureEngine ──► TouchpadAction ──┐
  ├── RawMouseButtonPanel ────────────────────────────► setButtonHeld  ──┼──► MainViewModel
  └── PhysicalKeyboardView ─► KeyboardEngine ─────────► KeyboardAction ──┘         │
                                                                                   ▼
                                                                       HidBackendController
                                                                                   │
                                                                                   ▼
                                                                     UhidCommandBridge (farra-uhid-ipc)
                                                                                   │
                                             ┌─────────────────────────────────────┴─────────────────────────────────────┐
                                             ▼ (Priority 1: Direct)                                                      ▼ (Priority 2: Shizuku)
                                       UinputManager                                                             ShizukuHidBackend
                                             │                                                                           │ (AIDL IFarraService)
                                       JniUinputTransport                                                        FarraUserService (:uhid)
                                             │ (libfarra_uinput.so)                                                      │
                                        /dev/uinput                                                                  UhidManager ──► /dev/uhid
```

- `LaunchActivity` (`Theme.NoDisplay`, `noHistory`, `excludeFromRecents`) serves as the `MAIN`/`LAUNCHER` entry point and uses `selectLaunchDisplayId` (`DisplaySelector.kt`) to target an active public secondary display (`Display.STATE_ON`, `(flags and FLAG_PRIVATE) == 0`, with `FLAG_PRESENTATION` or `deviceProductInfo != null`) via `ActivityOptions.setLaunchDisplayId`, falling back to `Display.DEFAULT_DISPLAY` on single-screen devices or when the secondary screen is off.
- `MainActivity` (`launchMode="singleTask"`, `android:configChanges="keyboard|keyboardHidden|navigation"`) collects `MainViewModel.state` (`StateFlow<BackendUiState>`) and `MainViewModel.settings` (`StateFlow<AppSettings>`), hosting `showSettings` (saved across instance state), `showDebugSheet`, and `inputMode` state so returning from `SettingsScreen` preserves `Pad | Keys` mode without recreating the activity on virtual HID attach/detach. It passes `MainViewModel.settingsLoaded` as `loaded` to `SettingsScreen`, `StatusScreen` (`BackendSummaryCard` and `StatusCard`), and `TouchpadScreen` (`ConnectionMetadataCard` -> `BackendModeSelector`). Otherwise it renders `StatusScreen` until `ConnectionState.Connected` with `uhid.uhidReady == true`, then switches to `TouchpadScreen`. With `android:enableOnBackInvokedCallback="true"` on `<application>`, `MainActivity` keeps `WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE` active whenever `currentDisplayId != Display.DEFAULT_DISPLAY` (across `TouchpadScreen`, `StatusScreen`, and `SettingsScreen`, clearing it only on `Display.DEFAULT_DISPLAY`), and `TouchpadScreen` (`DebugSheetOverlay`) / `SettingsScreen` (`ResetConfirmationOverlay`) render overlays in-window rather than in separate `Dialog` windows so secondary-display interactions never acquire window focus or trigger IME attachment. On Android 13, gesture swipe-back cancels cleanly without ANR while `FLAG_NOT_FOCUSABLE` is active (whereas explicit `KEYCODE_BACK` targeted at the non-default display—e.g. 3-button nav or `input -d <id> keyevent KEYCODE_BACK`—still hits `InputDispatcher`'s missing focused-window timeout unless `FLAG_NOT_FOCUSABLE` is omitted).
- **Minimize & Quit:** `TouchpadTopBar` exposes `_` (minimize) and `✕` (quit); `StatusScreen` exposes Settings and `✕` only. Minimize calls `releaseAll()` and `moveTaskToBack(true)` while virtual HID devices stay attached; `onStop()` then activates the effective `RestoreTrigger` (`resolveEffectiveRestoreTrigger`, falling back to `NONE` when its permission is revoked). If Farra is still `RESUMED` 120ms later (sole task on its display), it launches the home activity (`CATEGORY_HOME` on the default display, otherwise `resolveSecondaryHomeIntent` with `setLaunchDisplayId`; `selectSecondaryHomeComponent` prefers the default-home package, then a system app) so the task stops and the trigger shows over home rather than over Farra. `MainActivity.onResume()` / `onNewIntent()` dismiss the restore notification and floating pill via `RestoreCoordinator`.
- **Restore paths (`restore/`):** `RestoreNotifier` posts a silent `IMPORTANCE_LOW` notification whose content and `Restore` action target `LaunchActivity` (so a tap from display 0 is routed back to the secondary display by `selectLaunchDisplayId`) and whose `Quit` action targets non-exported `FarraActionReceiver`, which calls the `MainActivity` hook registered in `RestoreSession`; with no activity it dismisses the restore UI, runs the `MainViewModel` fallback teardown, then removes remaining app tasks. `FloatingPillController` attaches a `FLAG_NOT_FOCUSABLE | FLAG_NOT_TOUCH_MODAL` overlay through `createDisplayContext(display).createWindowContext(TYPE_APPLICATION_OVERLAY, null)` on the activity's display (fallback `Display.DEFAULT_DISPLAY`), stays visible during `startActivity` so the background-launch exemption applies, and is removed on resume, quit, finishing `onDestroy()`, or when a `DisplayListener` reports the display removed (display changes re-clamp it from its stored placement). Pill tap/drag/free-placement clamp and X/Y fraction math lives in pure `FloatingPillGeometry.kt`.
- **Quit teardown:** `MainViewModel.quit(onFinished)` calls `releaseAll()` then `HidBackendController.release(onDetached)`, which forwards to `UhidCommandBridge.release(onDetached)`; `onDetached` runs on the `farra-uhid-ipc` executor after backend cleanup and Shizuku unbind (also when already released). `onFinished` (`finishAndRemoveTask()`) is posted to the main thread at most once, with a `400ms` timeout fallback. `onCleared()` remains idempotent.
- `SettingsRepository` holds `AppSettings` and `loaded` state flows over `SharedPreferences` (`farra_settings`); `MainViewModel` loads and updates it on a single-thread settings executor, then posts `HidBackendController.start(backendMode)` (after load) and `setBackendMode(...)` (after a backend mode update) to the main thread. `loaded` is `false` until the first load attempt finishes. A failed load falls back to `AppSettings()` defaults, and the next save overwrites stored values. `MainActivity` applies `keepScreenOn` to `MainActivity.window`, and touchpad/haptic updates apply live. Backend mode can be changed from `SettingsScreen`, `StatusScreen` (`BackendSummaryCard`), and the `TouchpadScreen` debug sheet via `BackendModeSelector`.
- `HidBackendController` owns backend mode (`Auto`, `Direct`, `Shizuku`) and generation-guarded probing; `UhidCommandBridge` owns the single-threaded IPC executor and input state coalescing.

## Package Map

| Package | Responsibility | Android Dependency |
|---|---|---|
| `com.thedonmoose.farra` | `LaunchActivity` + `DisplaySelector`, `MainActivity` host, `FLAG_KEEP_SCREEN_ON` / `FLAG_NOT_FOCUSABLE`, lifecycle/focus hooks, `MainViewModel` routing | Activity, DisplayManager, Lifecycle, Compose, WindowManager |
| `com.thedonmoose.farra.settings` (core) | `AppSettings`, `KeyboardLayoutId`, `ModifierBehavior`, `RestoreTrigger` (+ permission resolution), `SettingsStore`, `KeyValueSettingsStore`, `SettingsRepository` | None (pure Kotlin) |
| `com.thedonmoose.farra.restore` | `RestoreCoordinator`, `RestoreNotifier`, `FarraActionReceiver`, `RestoreSession`, `FloatingPillController` (Android); `FloatingPillGeometry` (pure Kotlin) | NotificationManager, WindowManager, DisplayManager |
| `com.thedonmoose.farra.settings` (prefs) | `SharedPreferencesKeyValueStore`, `createSettingsStore` (`farra_settings`) | `android.content.Context`, `SharedPreferences` |
| `com.thedonmoose.farra.ui` | `StatusScreen`, `TouchpadScreen`, `SettingsScreen`, `PhysicalKeyboardView`, `BackendModeCard`, `UhidDebugPanel`, shared `Deck*` controls (`DeckComponents.kt`) | Compose, View, Haptics, Lifecycle |
| `com.thedonmoose.farra.ui.theme` | `FarraTheme` provider, `FarraThemeTokens` (`FarraColors` + `FarraTypography`), `FieldDeckTheme`, cap/well/bar surface modifiers, `toTouchpadPalette()` | Compose, `res/font/` |
| `com.thedonmoose.farra.touchpad` (engine) | `TouchpadConfig`, `TouchpadAction`, `TouchpadGestureEngine`, `PointerAcceleration`, `SubPixelAccumulator` | None (pure Kotlin) |
| `com.thedonmoose.farra.touchpad` (view) | `TouchpadSurfaceView` (`MotionEvent` history, etched ticks, touch crosshair, edge exclusions, long-press `Handler`), `TouchpadPalette` | View, Canvas, Handler, Haptics |
| `com.thedonmoose.farra.keyboard` | `KeyboardModel`, `KeyboardLayouts` (`THUMB_FIRST_HYBRID`, `MECHANICAL_65`, `SPLIT_THUMB_HANDHELD`), `KeyboardEngine` | None (pure Kotlin) |
| `com.thedonmoose.farra.uhid` (core) | `HidBackend`, `HidDescriptors`, `UhidProtocol`, `HidInputState`, `AsciiHidMapper`, `UhidManager` | None (pure Kotlin / `java.nio`) |
| `com.thedonmoose.farra.uhid` (`UhidDevice`) | `UhidDevice` event draining and `AndroidUhidTransport` for `/dev/uhid` | `android.system.Os` |
| `com.thedonmoose.farra.uinput` + `cpp/` | `HidToLinuxKeyMap`, `UinputManager`, `JniUinputTransport`, `uinput_jni.c` (`libfarra_uinput.so`) | JNI (`System.loadLibrary`), Linux `<linux/uinput.h>` |
| `com.thedonmoose.farra.shizuku` | `HidBackendController`, `UhidCommandBridge`, `ShizukuServiceController`, `ShizukuHidBackend`, `ShizukuState`, `UidIdentity` | Shizuku API, AIDL/Binder, `android.system.Os` |
| `com.thedonmoose.farra.service` + `aidl/` | `IFarraService.aidl`, `FarraUserService` (`:uhid` process delegating to `UhidManager`) | Binder/AIDL, `android.system.Os` |

`AppSettings.kt`, `KeyboardLayoutId.kt`, `ModifierBehavior.kt`, `RestoreTrigger.kt`, `SettingsStore.kt`, and `SettingsRepository.kt` in `settings/`, `FloatingPillGeometry.kt` in `restore/`, `ShizukuState.kt` and `UidIdentity.kt` in `shizuku/`, plus `HidToLinuxKeyMap.kt` and `UinputManager.kt` in `uinput/`, contain no `android.*` imports.

## Hot-Path & Ordering Invariants

- **Single-threaded IPC serialization:** `UhidCommandBridge` executes all backend probes, HID creation/teardown, motion drains, clicks, and key events on one daemon thread (`farra-uhid-ipc`).
- **Motion coalescing:** `dispatchTouchpadMove` and `dispatchTouchpadScroll` accumulate deltas under `motionLock` via saturating `Int` addition (`pendingMoveDx`, `pendingMoveDy`, `pendingScrollV`, `pendingScrollH`) and schedule at most one `drainPendingMotion` task (`motionDrainScheduled`) while non-zero deltas are pending.
- **Zero `StateFlow` churn on hot paths:** `dispatchTouchpadMove`, `dispatchTouchpadScroll`, `tapClick`, and `dispatchKey` do not emit `mutableState` updates on success, avoiding Compose recompositions during cursor motion or typing. `applyButtonHoldUpdate` updates `mutableState` only when `heldButtonsMask` changes or an explicit debug `actionName` is supplied.
- **Chronological drain before discrete events:** `enqueueBackendCall(..., drainMotion = true)` (used by `dispatchKey`, `tapClick`, `setButtonHeld`, `setTouchpadDragHeld`, `clickButton`, `tapKey`, `typeText`, `moveCursor`, `scroll`) flushes `drainPendingMotion` before running the discrete event so cursor moves precede clicks or keystrokes.
- **Independent left-button source refcounting:** `UhidCommandBridge` tracks `LEFT_SOURCE_BUTTON` (`RawMouseButtonPanel`), `LEFT_SOURCE_DRAG` (`TouchpadGestureEngine` long-press drag), and `LEFT_SOURCE_DEBUG` (`UhidDebugPanel`) separately; releasing one source preserves any other active hold, and `performMomentaryClick` re-presses still-held bits after releasing a tap click.
- **Cancellation & pending-motion drop:** `releaseAll()`, `destroyUhidDevices()`, `detach()`, and `release()` increment `cancelGeneration` (aborting `sweepCursor` / `typeText` loops), call `clearPendingMotion()` without draining (`drainMotion = false`), and reset local hold state.

## Stuck-Input & Lifecycle Safety Invariants

| Trigger | Local UI / Engine Action | Backend / Bridge Action |
|---|---|---|
| `Lifecycle.Event.ON_PAUSE` or `ON_STOP` | `TouchpadSurfaceView.resetInput()` (emits `DragEnd` if dragging); `RawMouseButtonPanel.releaseLocalPress()`; `PhysicalKeyboardView.resetKeyboard()` (releases non-modifiers then modifiers) | `MainActivity` calls `viewModel.releaseAll()` (`cancelGeneration++`, drops pending motion, clears holds, calls `backend.releaseAll()`) |
| `onWindowFocusChanged(false)` | Same reset across `TouchpadSurfaceView`, `RawMouseButtonPanel`, and `PhysicalKeyboardView` | `MainActivity` calls `viewModel.releaseAll()` |
| Overlay open (`showDebugSheet`) | `TouchpadSurfaceView.resetInput()` on open; `TouchpadSurfaceView`, `RawMouseButtonPanel`, and `PhysicalKeyboardView` receive `enabled = false` (`PhysicalKeyboardView` runs `resetKeyboard()`) so outside taps cannot leak input | `DragEnd` / `KeyUp` emitted by engine resets; `SettingsScreen` `Release All Inputs` calls `releaseAll()` |
| `Pad \| Keys` mode switch | `TouchpadSurfaceView.resetInput()`; leaving `KEYS` disposes `PhysicalKeyboardView` and runs `resetKeyboard()` | `TouchpadTopBar` invokes `onReleaseAll()` before switching `inputMode` |
| Opening `SettingsScreen` | `TouchpadTopBar` calls `TouchpadSurfaceView.resetInput()`; leaving `TouchpadScreen` disposes `TouchpadSurfaceView` and `PhysicalKeyboardView` | `TouchpadTopBar` calls `onReleaseAll()` before showing `SettingsScreen` |
| Pointer `ACTION_CANCEL`, view disabled, or detach | `TouchpadSurfaceView.resetInput()`; `RawMouseButtonPanel` `finally` / `onDispose` releases press; `PhysicalKeyboardView` `finally` / `onDispose` resets engine | Dispatches corresponding `DragEnd`, `button(false)`, and `KeyUp` events |
| Minimize (`_`) | Debug sheet closed, `TouchpadSurfaceView.resetInput()` | `viewModel.releaseAll()`; devices stay attached |
| Quit (`✕`) or notification `Quit` | Same local reset; restore notification / pill dismissed | `MainViewModel.quit` → `releaseAll()` + `release(onDetached)` → `finishAndRemoveTask()` |
| Disconnect, mode change, or `onCleared()` | Active UI leaves `TouchpadScreen` or disposes views | `detach()` / `release()` / `destroyUhidDevices()` clears holds, drops motion, runs `backend.releaseAll()` + `backend.destroyDevices()`, and unbinds Shizuku |
| Kernel / binder write failure | Surfaces error in `UhidUiState.uhidError` / `ConnectionState` | `UinputManager` and `UhidManager` call `releaseAndDestroyUnlocked()`; `UhidCommandBridge.handleIpcFailure` drops motion and clears holds |
| Process exit | — | Direct `/dev/uinput`: kernel closes fds and destroys virtual devices automatically. Shizuku `/dev/uhid`: non-daemon `FarraUserService` runs `destroyDevices()` (`UHID_DESTROY` + close fd) on `destroy()` / `exit()` |
