# Input Backends & HID Protocol

Farra abstracts virtual mouse and keyboard creation behind `HidBackend` (`uhid/HidBackend.kt`) with two implementations: Direct `/dev/uinput` and Shizuku `/dev/uhid`.

## Backend Comparison

| Dimension | Direct `/dev/uinput` | Shizuku `/dev/uhid` |
|---|---|---|
| `ActiveBackend` | `DIRECT_UINPUT` (`"Direct (/dev/uinput)"`) | `SHIZUKU` (`"Shizuku (/dev/uhid)"`) |
| `Auto` Priority | Priority 1 (probed first in app process) | Priority 2 fallback when Direct probe fails |
| Implementation | `UinputManager` → `JniUinputTransport` → `libfarra_uinput.so` (`uinput_jni.c`) | `ShizukuServiceController` → `ShizukuHidBackend` → `IFarraService` → `FarraUserService` → `UhidManager` |
| Kernel Interface | `/dev/uinput` (`O_WRONLY \| O_NONBLOCK`), `UI_SET_*` + `UI_DEV_SETUP` + `UI_DEV_CREATE` | `/dev/uhid` (`O_RDWR \| O_NONBLOCK`) via `android.system.Os`, zero JNI |
| Process / Privilege | In-process (`App Sandbox`), requires device access to `/dev/uinput` | Separate non-daemon Shizuku UserService (`:uhid`), runs as Shell (`UID 2000`) or Root (`UID 0`), requires Shizuku `>= v11` |
| Key & Button Encoding | `HidToLinuxKeyMap` maps HID Usage Page `0x07` (`0x04..0xE7`) to Linux `evdev` keycodes and buttons to `BTN_LEFT`..`BTN_EXTRA` (`0x110..0x114`) | Native USB HID report descriptors (`HidDescriptors`) sent via `UHID_CREATE2` / `UHID_INPUT2` |
| Device Identity | `BUS_VIRTUAL` (`0x06`), vendor `0x18D1`, mouse `0x4E11` (`"Farra Virtual Mouse"`), keyboard `0x4E12` (`"Farra Virtual Keyboard"`), version `1` | Same `BUS_VIRTUAL`, vendor `0x18D1`, product IDs `0x4E11` / `0x4E12`, `phys` `"farra/uhid/{mouse,keyboard}"`, `uniq` `"farra-virtual-{mouse,keyboard}-0"` |
| Batching & Drain | `nativeEmitKeyEvents` writes `EV_KEY` chunks up to `BATCH_STACK_CAP = 64` followed by `EV_SYN`/`SYN_REPORT` | `UhidDevice` drains up to `32` (`MAX_DRAIN_ITERATIONS`) `4376`-byte (`UHID_EVENT_SIZE`) kernel events on `create` and before `sendInput` |
| Caps-lock readback | `UI_SET_EVBIT EV_LED` + `UI_SET_LEDBIT` (`LED_NUML`/`LED_CAPSL`/`LED_SCROLLL`); keyboard fd opened `O_RDWR`; `farra-uinput-led` thread polls (`100` ms) via `nativeReadEvents` and decodes `EV_LED`/`LED_CAPSL` | `UHID_OUTPUT` (output report, `rtype = 1`) parsed in `UhidDevice.drainEvents`; `farra-uhid-led` thread polls the fd; `data[0]` bit `1` = Caps Lock; forwarded to the app via `ICapsLockListener` |
| Teardown | `releaseAll()` releases tracked buttons/keys; `UI_DEV_DESTROY` + `close(fd)`; kernel also cleans up fds on app exit | `releaseAll()` sends zero reports; `UHID_DESTROY` (`4` bytes) + `Os.close(fd)` on `destroyDevices()` / `FarraUserService` shutdown |

## Selection Modes (`BackendMode`)

`HidBackendController` starts in `BackendMode.AUTO` and supports runtime switching from `StatusScreen` or the `TouchpadScreen` debug sheet (`BackendModeCard.kt`):

| Mode | Label | Behavior |
|---|---|---|
| `AUTO` | `Auto` | Probes Direct `/dev/uinput`; if ready, stops any active Shizuku session and attaches Direct. On probe error, stores the reason in `BackendUiState.fallbackDiagnostic` and starts/refreshes Shizuku. |
| `DIRECT_UINPUT` | `Direct` | Probes Direct `/dev/uinput` only. Failures transition to `ConnectionState.DirectError(message)` with no Shizuku fallback. |
| `SHIZUKU` | `Shizuku` | Bypasses Direct probing and binds `FarraUserService` over Shizuku (`NotInstalled`, `WaitingForBinder`, `UnsupportedVersion`, `PermissionRequired`, `Disconnected`, `Binding`, `Connected`, `Error`). |

## HID Report Formats

Defined in `uhid/HidDescriptors.kt` and maintained by `MouseReportState` / `KeyboardReportState` in `uhid/HidInputState.kt`.

### Virtual Mouse (`MOUSE_REPORT_SIZE = 7` bytes)

| Byte(s) | Field | Type / Range | Details |
|---|---|---|---|
| `0` | Buttons (`5` bits + `3` pad) | `uint8` bitmask (`0x00..0x1F`) | `0x01` Left, `0x02` Right, `0x04` Middle, `0x08` Back, `0x10` Forward (`BUTTON_MASK_ALL = 0x1F`) |
| `1..2` | Relative X | `int16` LE (`-32767..32767`) | Generic Desktop X (`0x30`), clamped in `MouseReportState` |
| `3..4` | Relative Y | `int16` LE (`-32767..32767`) | Generic Desktop Y (`0x31`), clamped in `MouseReportState` |
| `5` | Vertical Wheel | `int8` (`-127..127`) | Generic Desktop Wheel (`0x38`) |
| `6` | Horizontal Pan | `int8` (`-127..127`) | Consumer Page (`0x0C`) AC Pan (`0x0238`) |

### Virtual Keyboard (`KEYBOARD_REPORT_SIZE = 8` bytes, 6KRO boot-compatible)

| Byte(s) | Field | Type / Range | Details |
|---|---|---|---|
| `0` | Modifier Mask | `uint8` bitmask | Bit `0..7` = `0xE0..0xE7` (`LCtrl`, `LShift`, `LAlt`, `LGui`, `RCtrl`, `RShift`, `RAlt`, `RGui`) |
| `1` | Reserved | `0x00` | 8-bit constant padding |
| `2..7` | Key Slots (`ROLLOVER_SLOTS = 6`) | `6 × uint8` (`0x00..0xE7`) | USB HID Usage Page `0x07`; `KeyboardReportState` stores active codes in `0x04..0xDF`, deduplicates repeats, and compacts on release |

The keyboard descriptor also declares a 5-bit LED output report (`0x01..0x05` + `3` constant bits); bit `1` is Caps Lock and is surfaced as `HidBackendController.capsLockOn` / `MainViewModel.capsLockOn` (`StateFlow<Boolean>`, reset to `false` on detach/teardown). `AsciiHidMapper` (`uhid/AsciiHidMapper.kt`) maps printable ASCII characters, `\n`, `\t`, and `\b` to `(usageCode, shift)` pairs for debug text injection.

## Licensing & Dependencies

- Repository license: MIT (`LICENSE`).
- Shizuku integration uses `dev.rikka.shizuku:api` and `dev.rikka.shizuku:provider` (`13.1.5`).
