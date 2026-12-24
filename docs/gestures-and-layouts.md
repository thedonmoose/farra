# Gestures & Layouts

When `ConnectionState.Connected` has `uhidReady = true`, `TouchpadScreen` exposes two input views switched via the `PAD | KEYS` rocker in the `46dp` `TouchpadTopBar`, with minimize, gear (`Settings`), and quit grouped on the right (`40 × 46dp` touch targets, `34dp` caps). `Debug Panel`, `Release All Inputs`, and `Disconnect` live in the `SettingsScreen` `Session` card, enabled only while `uhidReady`.

`TouchpadTopBar` uses a non-overlapping three-slot layout so controls never collide on ~`400dp` widths; the rocker stays centered when space allows and otherwise shifts between the start and end slots:

```text
[● FARRA FD-01]      [PAD | KEYS]      [_] [⚙] [✕]
```

| Control | Action |
|---|---|
| `_` (Minimize) | Single tap. Closes the debug sheet, resets touchpad input, `releaseAll()`, then `moveTaskToBack(true)`; the effective `RestoreTrigger` activates in `onStop()` once Farra leaves the foreground. If Farra is the only task on its display, a home activity is launched on that display first. Virtual HID devices stay attached. |
| `✕` (Quit, red tint) | Single tap, no confirmation. Same input reset, dismisses restore UI, then `MainViewModel.quit` tears down HID and calls `finishAndRemoveTask()`. |

`StatusScreen` uses the same bar with only the gear and `✕` (Quit).

### Minimize & Restore (`RestoreTrigger`)

`SettingsScreen` > `Minimize & Restore` selects `AppSettings.restoreTrigger` (persisted as `restore_trigger`, default `NONE`):

| Trigger | Restore path | Permission |
|---|---|---|
| `None` | Recents or launcher icon | — |
| `Notification` | Silent `IMPORTANCE_LOW` notification; tap and `Restore` start `LaunchActivity`, `Quit` hits non-exported `FarraActionReceiver` | `POST_NOTIFICATIONS` |
| `Floating Pill` | Pull Tab: a `12×64dp` `TYPE_APPLICATION_OVERLAY` tab docked to the left or right edge of the display Farra ran on | `SYSTEM_ALERT_WINDOW` (`Settings.canDrawOverlays`) |

Selecting a trigger without its permission requests it (notification runtime prompt, or the overlay-permission settings screen with the selection applied on `MainActivity.onResume()` if granted). A saved trigger that lost its permission shows an inline hint with `Grant` / `Open Settings`, and Minimize falls back to `None`.

| Pull Tab gesture | Result |
|---|---|
| Pull inward `≥ 72dp` and release, or flick inward (`≥ 24dp` at `≥ 600dp/s`) | Starts `LaunchActivity`; releasing short of `72dp` springs back |
| Tap | Slides out `×` (Quit) and `FARRA` (Restore) for `3s`; tapping elsewhere retracts them. A second tap on the same spot lands on `FARRA` |
| Drag along the edge | Moves the tab vertically, clamped inside system bars, cutouts, and mandatory gesture insets |
| Drag past the display center (after `250ms` if the drag began as a pull) | Docks to the opposite edge |

## View 1 — Full Touchpad (`InputMode.PAD`)

`SettingsScreen` > `Touchpad` > `Pad Layout` selects `AppSettings.padLayout` (persisted as `pad_layout`). The pad is a flat surface with a crosshair per active touch; it shows no text.

| `PadLayout` | Layout below `TouchpadTopBar` (`46dp`) |
|---|---|
| `BOTTOM` (default) | `TouchpadSurfaceView` (`weight(1f)`) → `RawMouseButtonPanel` bar (`84dp`, split `LEFT` \| `RIGHT`, each with a held-state LED) |
| `VERTICAL_SPINE` | `84dp` column (`LEFT`, `ScrollStrip`, `RIGHT` at `168:112:118`) beside a full-height `TouchpadSurfaceView`. `Spine Side` (`AppSettings.padSpineSide`, persisted as `pad_spine_side`, default `LEFT`) picks the edge |

In `VERTICAL_SPINE`, each control receives only its own pointers, so `LEFT` can be held or the strip scrolled while another finger glides on the pad. `LEFT` / `RIGHT` stay held until the finger lifts, even if it slides off the button.

### Gesture Behavior

| Input | Behavior | Implementation Notes |
|---|---|---|
| 1-finger move | Relative cursor motion (`TouchpadAction.Move`) | Enters `SingleMove` once distance `> tapSlop`; scales deltas with smoothstep velocity curve (`3t² - 2t³`) and `SubPixelAccumulator`. `TouchpadSurfaceView` replays `MotionEvent` history (`0 until historySize`) before current samples. |
| 1-finger tap | Zero-delay left click (`TapClick(BUTTON_LEFT)`) | Release within `tapSlop` and `tapTimeoutMs` (`220 ms`). No double-tap-drag wait is imposed, so single taps fire immediately on `UP`. |
| Long-press & drag | Left-button drag (`DragStart` → `DragEnd`) | When `AppSettings.longPressDragEnabled` (default `true`), holding 1 finger within `longPressSlop` for `longPressTimeoutMs` (`AppSettings.longPressDragTimeoutMs`, default `500 ms`, `250..1000 ms`) triggers `LONG_PRESS` haptic, orange crosshair and well border, and `LEFT_SOURCE_DRAG` hold until pointer release. Moving past `longPressSlop` cancels long-press without emitting motion until `tapSlop` is exceeded. |
| 2-finger scroll | Natural vertical & horizontal scroll (`Scroll`) | Triggered when either finger exceeds `twoFingerSlop`; averages both deltas, divides by `scrollStep`, and accumulates via `SubPixelAccumulator`. With `naturalScroll = true`, dragging down (`+dy`) emits `+vertical` and dragging right (`+dx`) emits `-horizontal`. |
| 1-finger drag on `ScrollStrip` | Vertical scroll (`Scroll`) | `ScrollStripEngine` tracks the first pointer only, with the same `scrollStep` and `naturalScroll` direction as 2-finger scroll. A drag keeps scrolling past the strip edges; a tap does nothing. |
| 2-finger tap | Right click (`TapClick(BUTTON_RIGHT)`) | Both pointers lift within `twoFingerTapTimeoutMs` (`260 ms`), supporting staggered release (`TwoFingerTapCompleting`) within `tapSlop`. |
| 3+ fingers | Ignored (`IgnoredMultiTouch`) | Cancels active scroll/tap tracking until all pointers lift. |
| Raw `Left` / `Right` panels | Hold-to-drag mouse buttons | `awaitFirstDown` presses immediately with `CLOCK_TICK` haptic; `waitForUpOrCancellation` `finally` releases. `UhidCommandBridge` refcounts `LEFT_SOURCE_BUTTON` independently from `LEFT_SOURCE_DRAG`. |
| Edge gesture exclusion | Vertical edge swipe protection | `TouchpadSurfaceView.onLayout` sets `systemGestureExclusionRects` on left/right edges (`24dp` wide, centered up to `200dp` tall — Android's per-edge limit). |

### Touchpad Configuration (`TouchpadConfig` & `AppSettings`)

`TouchpadSurfaceView` instantiates `TouchpadConfig.fromDensity(density, naturalScroll, pointerBaseSensitivity, scrollSpeed)` (scaling dp constants by `displayMetrics.density`) and updates it from `AppSettings` only when `pointerSensitivity` (`0.4f..2.5f`), `scrollSpeed` (`0.4f..2.5f`), or `naturalScroll` changes. `AppSettings.hapticsEnabled` (`true` by default) gates `TouchpadSurfaceView`, `RawMouseButtonPanel`, and `PhysicalKeyboardView` haptic feedback. `TouchpadConfig()` also defines raw pixel defaults for unit tests.

| Parameter | `fromDensity(density, ...)` | `TouchpadConfig()` Default | Meaning |
|---|---|---|---|
| `pointerBaseSensitivity` | `1.15f` (`0.4f..2.5f`) | `1.15f` | Base cursor multiplier (`AppSettings.pointerSensitivity`) |
| `accelMinMultiplier` / `accelMaxMultiplier` | `0.75f` / `2.4f` | `0.75f` / `2.4f` | Smoothstep velocity curve bounds |
| `accelLowVelocity` / `accelHighVelocity` | `80 dp/s` / `1100 dp/s` | `200 px/s` / `2800 px/s` | Speed clamps (`minVelocityDtMs = 4`, `maxVelocityDtMs = 100`) |
| `scrollStep` | `18 dp / scrollSpeed` | `48 px` | Accumulated pointer travel per integer scroll unit (`AppSettings.scrollSpeed` `0.4f..2.5f`) |
| `naturalScroll` | `true` | `true` | Content-follows-fingers scroll direction (`AppSettings.naturalScroll`) |
| `tapSlop` | `10 dp` | `24 px` | Max travel for 1-finger tap / move threshold |
| `longPressSlop` | `3.5 dp` | `8.4 px` | Max travel before cancelling pending long-press |
| `twoFingerSlop` | `12 dp` | `28 px` | Per-finger travel threshold to enter 2-finger scroll |
| `tapTimeoutMs` | `220 ms` | `220 ms` | Max duration for 1-finger tap |
| `twoFingerTapTimeoutMs` | `260 ms` | `260 ms` | Max duration for 2-finger right-click tap |
| `longPressTimeoutMs` | `500 ms` | `500 ms` | Hold duration to trigger `DragStart` (`AppSettings.longPressDragTimeoutMs`, `250..1000 ms`) |
| `longPressDragEnabled` | `true` | `true` | When `false`, long-press is never scheduled (`AppSettings.longPressDragEnabled`) |

## View 2 — Split Touchpad Strip + Keyboard (`InputMode.KEYS`)

Layout: `TouchpadTopBar` (`46dp`) → `TouchpadSurfaceView` (`weight(0.42f)`, 42%) → `PhysicalKeyboardView` (`weight(0.58f)`, 58%). `Split-Thumb` with `Split-Thumb Pad` set to `Center` drops the strip; see [Center Spine](#center-spine-splitthumbpadpositioncenter).

### Input & Engine Mechanics

- **Strip drag capture:** `TouchpadSurfaceView` calls `parent?.requestDisallowInterceptTouchEvent(true)` on `ACTION_DOWN`, so drags starting in the 42% strip continue smoothly across the keyboard area without triggering key presses.
- **Keyboard layout (`AppSettings.keyboardLayout`, persisted as `keyboard_layout`):** Selected in `SettingsScreen` > `Keyboard` > `Layout` (default `THUMB_FIRST_HYBRID`): `Thumb-First`, `65% Mech`, or `Split-Thumb`. Changing layouts cleanly resets active pointers, releases held keys, and returns to `KeyboardLayer.PRIMARY`.
- **Modifier behavior (`AppSettings.modifierBehavior`, persisted as `modifier_behavior`):** `HOLD` (default) emits `KeyDown` on press and `KeyUp` on release for modifiers (`⇧`, `Ctrl`, `Alt`, `⌘`) without latching. `STICKY` latches a modifier released without a non-modifier key pressed during the hold; the latch is released after the next non-modifier key's `KeyUp`, by tapping the latched modifier again, by switching back to `HOLD`, or by `reset()`. Holding a modifier while pressing another key is a chord and never latches. Held and latched modifiers render pressed with an orange LED (`KeyboardUiSnapshot.latchedUsages`).
- **Double-tap `⇧` = Caps Lock:** A press of the same `⇧` key within `SHIFT_DOUBLE_TAP_WINDOW_MS` (`300 ms`) of its previous tap release emits `KEY_CAPS_LOCK` (`0x39`) `KeyDown`/`KeyUp` instead of `KEY_LEFT_SHIFT`; the host toggles. A `⇧` hold during which another key was pressed does not count as a tap, and any non-`⇧` key press between taps cancels the double-tap. In `STICKY` mode the first tap latches `⇧`; the Caps Lock tap releases that latch. While host `capsLockOn` is `true`, a single bare tap of `⇧` releases `KEY_LEFT_SHIFT` without latching, clears the double-tap detector, and emits `KEY_CAPS_LOCK` `KeyDown`/`KeyUp` to disengage Caps Lock; chording `⇧` with another key does not toggle Caps Lock. Switching layers (`!#1` / `ABC`) while `capsLockOn` is `true` also clears the double-tap detector and emits `KEY_CAPS_LOCK` `KeyDown`/`KeyUp` so returning to `PRIMARY` leaves Caps Lock off. `reset()` clears the detector and releases a held Caps Lock usage.
- **Direct 1-tap shifted symbols:** Keys with `requiresShift = true` acquire `KEY_LEFT_SHIFT` (`0xE1`) before acquiring their base usage code and release in reverse order. Per-usage `usageRefCounts` prevents releasing Shift while `⇧` or another shifted symbol is still held.
- **Lock-on-down:** `PhysicalKeyboardView` resolves `hitTestKey` once on pointer down and binds that `KeySpec` to the active pointer ID until lift. `KeyboardEngine` sends discrete `KeyDown`/`KeyUp` events.
- **Long-press secondary:** Non-letter keys with a `shiftedLabel` (number row, `,` `.`, `SYMBOLS` base punctuation) defer output on press. The timeout is `LONG_PRESS_SECONDARY_TIMEOUT_MS` (`350 ms`, not a setting).

  | Key type | On press | Release before timeout | Held to timeout | Held after timeout |
  |---|---|---|---|---|
  | Letters, modifiers, nav, `requiresShift` keys | `KeyDown` | `KeyUp` | OS auto-repeat | OS auto-repeat |
  | Long-press eligible | nothing | base usage down+up (held `⇧` applies) | secondary down+up, haptic tick, preview shows secondary | nothing; no auto-repeat |

  Secondary without `⇧` held is `⇧` + base via the ref-counted Shift path; with `⇧` held or latched (`STICKY`), `⇧` is released around the base usage and restored. In `STICKY` mode a long-press-eligible key consumes latched modifiers like any other non-modifier key; the latch is released as soon as that key's base or secondary output is emitted. Any other key going down, or a held modifier or `requiresShift` key lifting, first commits the pending key's tap (overdue ones commit the secondary), keeping output in press order. `reset()` (including gesture cancellation, which resets the keyboard) drops pending keys without output.
- **Safe release ordering:** `KeyboardEngine.reset()` emits `KeyUp` for non-modifier usages first and modifier usages second.
- **Keypress previews:** With `AppSettings.keypressPreviewEnabled` (`true` by default), `STANDARD` and `NUMBER` keys show an in-window bubble (`KeypressPreviewOverlay` in the `TouchpadScreen` root `Box`, no `Popup`, no input handling) clamped to the keyboard bounds. Releases linger `65 ms`; re-press cancels the linger. Reset, disable, pause/stop, focus loss, leaving `InputMode.KEYS`, and layer switches clear or prune previews.

### Shift/Caps-Aware Labels

`KeySpec.shiftedLabel` is the single source for both the shifted glyph and the corner hint. `resolveKeyLabel(key, shiftActive, capsLockOn = false)` returns `ResolvedKeyLabel(label, hint)` and is used by `KeyCap` and keypress previews. `shiftActive` is `KeyboardUiSnapshot.shiftActive` (a `⇧` key held, excluding a Caps Lock tap, or `KEY_LEFT_SHIFT` latched in `STICKY` mode); `capsLockOn` comes from `MainViewModel.capsLockOn` (host Caps Lock LED readback) and is passed from `MainActivity` through `TouchpadScreen` to `PhysicalKeyboardView` (both default to `false`). `keyIndicatorFor` lights the `⇧` LED, border, and legend orange while `shiftActive`, otherwise green while `capsLockOn`.

| Key kind | `shiftActive` | `capsLockOn` | Big label | Corner hint |
|---|---|---|---|---|
| Letter | no | no | `a` | none |
| Letter | yes | no | `A` | none |
| Letter | no | yes | `A` | none |
| Letter | yes | yes | `a` | none |
| Digit / punctuation with `shiftedLabel` | no | any | `1` | `!` |
| Digit / punctuation with `shiftedLabel` | yes | any | `!` | `1` |
| No `shiftedLabel` | any | any | `label` | none |

`shiftedLabel` is set on letters (uppercase), the number row, `,` `.`, and all base punctuation keys across the three layouts (including `-` `=` `;` `/` on `65% Mechanical Deck` `PRIMARY` and `` ` `` `-` `=` `[` `]` `/` `\` `;` `'` `,` `.` on `SYMBOLS`).

### `Thumb-First Hybrid` Keymap (`5 rows × 20 columns`)

#### `KeyboardLayer.PRIMARY`

| Row | Layout (`[span]` where ≠ 2) |
|---|---|
| 0 (`NUMBER`) | `1` `!` \| `2` `@` \| `3` `#` \| `4` `$` \| `5` `%` \| `6` `^` \| `7` `&` \| `8` `*` \| `9` `(` \| `0` `)` |
| 1 | `q` \| `w` \| `e` \| `r` \| `t` \| `y` \| `u` \| `i` \| `o` \| `p` |
| 2 | `[1 spacer]` \| `a` \| `s` \| `d` \| `f` \| `g` \| `h` \| `j` \| `k` \| `l` \| `[1 spacer]` |
| 3 | `⇧` `[3]` \| `z` \| `x` \| `c` \| `v` \| `b` \| `n` \| `m` \| `⌫` `[3]` |
| 4 | `!#1` `[3]` \| `Ctrl` \| `,` \| `space` `[8]` \| `.` \| `↵` `[3]` |

#### `KeyboardLayer.SYMBOLS`

| Row | Layout (`[span]` where ≠ 2; `*` = `requiresShift = true`) |
|---|---|
| 0 | `Esc` \| `@*` \| `#*` \| `$*` \| `%*` \| `^*` \| `&*` \| `**` \| `(*` \| `)*` |
| 1 | `Tab` \| `!*` \| `-` \| `_*` \| `=` \| `+*` \| `[` \| `]` \| `/` \| `\` |
| 2 | `>*` \| `` ` `` \| `~*` \| `{*` \| `}*` \| `\|*` \| `:*` \| `"*` \| `;` \| `'` |
| 3 | `⇧` `[3]` \| `Ctrl` \| `Del` \| `Home` \| `End` \| `Alt` \| **`↑`** \| `?*` \| `⌫` `[3]` |
| 4 | `ABC` `[3]` \| `⌘` \| `space` `[6]` \| **`←`** \| **`↓`** \| **`→`** \| `↵` `[3]` |

### `65% Mechanical Deck` Keymap (`5 rows × 26 columns`)

#### `KeyboardLayer.PRIMARY`

| Row | Layout (`[span]` where ≠ 2) |
|---|---|
| 0 | `Esc` \| `1` `!` \| `2` `@` \| `3` `#` \| `4` `$` \| `5` `%` \| `6` `^` \| `7` `&` \| `8` `*` \| `9` `(` \| `0` `)` \| `-` `_` \| `⌫` |
| 1 | `Tab` `[3]` \| `q` \| `w` \| `e` \| `r` \| `t` \| `y` \| `u` \| `i` \| `o` \| `p` \| `=` `+` `[3]` |
| 2 | `Ctrl` `[3]` \| `a` \| `s` \| `d` \| `f` \| `g` \| `h` \| `j` \| `k` \| `l` \| `;` `:` \| `↵` `[3]` |
| 3 | `⇧` `[4]` \| `z` \| `x` \| `c` \| `v` \| `b` \| `n` \| `m` \| `,` `<` \| `.` `>` \| **`↑`** \| `/` `?` |
| 4 | `Sym` `[3]` \| `Alt` `[3]` \| `⌘` \| `space` `[12]` \| **`←`** \| **`↓`** \| **`→`** |

#### `KeyboardLayer.SYMBOLS`

| Row | Layout (`[span]` where ≠ 2; `*` = `requiresShift = true`) |
|---|---|
| 0 | `F1`–`F12` \| `Del` |
| 1 | `` ` `` `~` \| `!*` \| `@*` \| `#*` \| `$*` \| `%*` \| `^*` \| `&*` \| `**` \| `(*` \| `)*` \| `_*` \| `+*` |
| 2 | `Ctrl` `[3]` \| `~*` \| `[` \| `]` \| `{*` \| `}*` \| `\` \| `\|*` \| `:*` \| `"*` \| `'` \| `↵` `[3]` |
| 3 | `⇧` `[4]` \| `<*` \| `>*` \| `?*` \| `Home` `[3]` \| `End` `[3]` \| `PgU` `[3]` \| `PgD` `[3]` \| **`↑`** \| `⌫` |
| 4 | `ABC` `[3]` \| `Alt` `[3]` \| `⌘` \| `space` `[12]` \| **`←`** \| **`↓`** \| **`→`** |

### `Split-Thumb Handheld` Keymap (`5 rows × 26 columns`; `SYMBOLS` R0 is `30 columns`)

#### `KeyboardLayer.PRIMARY`

| Row | Left (`10`) | Center (`6`) | Right (`10`) |
|---|---|---|---|
| 0 | `1` `!` \| `2` `@` \| `3` `#` \| `4` `$` \| `5` `%` | `[6 spacer]` | `6` `^` \| `7` `&` \| `8` `*` \| `9` `(` \| `0` `)` |
| 1 | `q` \| `w` \| `e` \| `r` \| `t` | `[6 spacer]` | `y` \| `u` \| `i` \| `o` \| `p` |
| 2 | `a` \| `s` \| `d` \| `f` \| `g` | `[6 spacer]` | `h` \| `j` \| `k` \| `l` \| `⌫` |
| 3 | `⇧` \| `z` \| `x` \| `c` \| `v` | `[2 spacer]` \| **`↑`** \| `[2 spacer]` | `b` \| `n` \| `m` \| `,` `<` \| `.` `>` |
| 4 | `!#1` `[3]` \| `Ctrl` \| `space` `[5]` | **`←`** \| **`↓`** \| **`→`** | `space` `[5]` \| `Alt` \| `↵` `[3]` |

#### `KeyboardLayer.SYMBOLS`

| Row | Left (`10`; R0 is `12`) | Center (`6`) | Right (`10`; R0 is `12`) |
|---|---|---|---|
| 0 (`30` cols) | `F1` \| `F2` \| `F3` \| `F4` \| `F5` \| `F6` | `[6 spacer]` | `F7` \| `F8` \| `F9` \| `F10` \| `F11` \| `F12` |
| 1 | `Esc` \| `Home` \| `End` \| `PgU` \| `PgD` | `[6 spacer]` | `-` `_` \| `=` `+` \| `[` `{` \| `]` `}` \| `\` `\|` |
| 2 | `Tab` \| `Del` \| `⌘` \| `` ` `` `~` \| `/` `?` | `[6 spacer]` | `;` `:` \| `'` `"` \| `,` `<` \| `.` `>` \| `⌫` |
| 3 | `⇧` \| `!*` \| `@*` \| `_*` \| `+*` | `[2 spacer]` \| **`↑`** \| `[2 spacer]` | `{*` \| `}*` \| `(*` \| `)*` \| `?*` |
| 4 | `ABC` `[3]` \| `Ctrl` \| `space` `[5]` | **`←`** \| **`↓`** \| **`→`** | `space` `[5]` \| `Alt` \| `↵` `[3]` |

### Center Spine (`SplitThumbPadPosition.CENTER`)

`SettingsScreen` > `Keyboard` > `Split-Thumb Pad` (shown while `Split-Thumb` is selected) sets `AppSettings.splitThumbPadPosition` (persisted as `split_thumb_pad_position`, default `TOP`). `CENTER` uses `KeyboardLayouts.SPLIT_THUMB_CENTER_SPINE` at full content height and places `CenterSpine` over the empty cells, positioned by `CenterSpineGeometry`:

| Control | Cells (`26`-column grid) |
|---|---|
| `TouchpadSurfaceView` | rows 0–2, cols `10..16` |
| `Left` / `Right` click (mouse icons, held until lift) | row 3, cols `10..12` / `14..16`, beside `↑` |

`PRIMARY` is identical to `Split-Thumb Handheld`. In `SYMBOLS` only row 0 changes: `F1`–`F6` \| `[36 spacer]` \| `F7`–`F12` at span `10` of `156` columns, which keeps the F-keys clear of the pad.

`PadTuning.CENTER_SPINE` applies to this pad only:

| Constant | Value | Effect |
|---|---|---|
| `CENTER_SPINE_HORIZONTAL_MULTIPLIER` | `1.6f` | Scales horizontal cursor travel after acceleration; vertical is unchanged |
| `CENTER_SPINE_TYPING_COOLDOWN_MS` | `150 ms` | After a non-modifier key goes down or up, new pad touches cannot click or drag, and motion is dropped until the cooldown ends. A key press also cancels a pending pad tap or long-press. A glide already in progress continues |
| `CENTER_SPINE_EDGE_TAP_INSET_DP` | `6 dp` | One-finger touches starting this close to the left or right pad edge move the cursor but cannot click or drag |

#### 0-Pixel Inverted-T Column-Grid Invariant

`KeyRow` enforces `keys.sumOf { it.colSpan } == totalCols` on construction, and `PhysicalKeyboardView` places and hit-tests every key from `cellWidthPx = widthPx / totalCols` using `(startCol * cellWidthPx).roundToInt()` and `((startCol + colSpan) * cellWidthPx).roundToInt()`. All three layouts keep identical pixel `left` and `right` bounds for `↑` and `↓`:

| Layout | Grid | `↑` / `↓` cols (0-indexed) | `←` / `→` cols (0-indexed) |
|---|---|---|---|
| `Thumb-First Hybrid` (`SYMBOLS`) | `20` | `13..15` | `11..13` / `15..17` |
| `65% Mechanical Deck` (both layers) | `26` | `22..24` | `20..22` / `24..26` |
| `Split-Thumb Handheld` (both layers) | `26` (`SYMBOLS` R0: `30`) | `12..14` | `10..12` / `14..16` |
