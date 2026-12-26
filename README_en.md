# Let-Me-Touch

[简体中文](README.md) | [English](README_en.md)

**Per-app bypass for obscured touch filtering** — an LSPosed module that stops `FLAG_WINDOW_IS_OBSCURED` from swallowing taps.

> ⚠️ **This module disables a security protection.** It makes the selected apps unable to tell whether a tap came from a malicious overlay. Only enable it for apps you trust. See [Security](#security).

| Download / Releases | Link |
| --- | --- |
| LSPosed module page | https://modules.lsposed.org/module/io.github.h1ddenadm1n.letmetouch |
| All versions / Releases | https://github.com/Xposed-Modules-Repo/io.github.h1ddenadm1n.letmetouch/releases |
| Source code | https://github.com/H1DDENADM1N/Let-Me-Touch |

---

## The problem

Since API 11, `View` supports `filterTouchesWhenObscured`: when another app's visible window covers the touch point, `InputDispatcher` marks the `MotionEvent` with `FLAG_WINDOW_IS_OBSCURED`, and a protected view drops the event.

From the user's side it looks like this:

> With a floating window on screen (lyrics, translator, screen recorder, floating ball…), one specific app **stops responding to taps**. Close the overlay and it works again.

Nothing is lost by the system, and the overlay is not stealing the touch — the app is throwing the event away. Let-Me-Touch makes that decision return `true`, **only inside the processes you select**.

| Condition | Result |
| --- | --- |
| Overlay on, app not selected | Taps ignored (unchanged) |
| Overlay on, app selected, module on | Taps work |
| Overlay off | Taps work (module irrelevant) |

---

## How it works

```mermaid
flowchart TD
    A[Touch] --> B{Another UID's visible window above the touch point?}
    B -- No --> C[Clean event, tap works]
    B -- Yes --> D[InputDispatcher sets FLAG_WINDOW_IS_OBSCURED]
    D --> E[View.dispatchTouchEvent calls onFilterTouchEventForSecurity]
    E --> F{filterTouchesWhenObscured enabled on the view?}
    F -- No --> C
    F -- Yes --> G[Returns false, event dropped, nothing happens]
```

The decision happens **inside the app process**:

```java
public boolean onFilterTouchEventForSecurity(MotionEvent event) {
    if ((mViewFlags & FILTER_TOUCHES_WHEN_OBSCURED) != 0
            && (event.getFlags() & MotionEvent.FLAG_WINDOW_IS_OBSCURED) != 0) {
        return false; // drop it
    }
    return true;
}
```

So the module never touches `system_server` and never changes system flags — it only makes this method return `true`.

### Two different flags

| Flag | Owner | Meaning | Who changes it |
| --- | --- | --- | --- |
| `WINDOW_IS_OBSCURED` | Window / TouchState | Window covered by a window above | `InputDispatcher` — **not touched** |
| `FLAG_WINDOW_IS_OBSCURED` | `MotionEvent` | Event passed through an obscured area | Consumed by the view filter |

`FLAG_NOT_TOUCHABLE` only affects hit-testing (who receives the touch); it does **not** participate in obscuring detection. An overlay that receives no touches still marks the window below as obscured — that is exactly why this module exists.

### Why lowering alpha does not help

`InputManager.maximumObscuringOpacityForTouch` (AOSP default `0.8`) decides whether the system *blocks* touches passing through an overlay. The `WINDOW_IS_OBSCURED` flag is independent: any visible, cross-UID, non-trusted window covering the touch point sets it. Making the overlay more transparent only turns "taps are dropped" into "events never arrive".

> Note: `WINDOW_IS_PARTIALLY_OBSCURED` is **not** checked by the filter. That is why shrinking an overlay to a compact size (as some apps did) fixes the symptom.

---

## Install and use

**Requirements**: LSPosed (libxposed API 102), Android 8.1+ (minSdk 27).

1. Install the APK and enable the module in LSPosed.
2. Open Let-Me-Touch and read the warning on the first screen.
3. Turn on the master switch (off by default).
4. Tick the apps you want to exempt.
5. Tap **Sync selected apps to LSPosed scope** and confirm in the LSPosed dialog.
6. **Restart each selected app** — a newly scoped app only gets the module on `onPackageReady`.

Afterwards:

- Master switch, whitelist and mode changes take effect in **about 2 seconds**, no restart needed.
- Scope changes (adding an app to the LSPosed scope for the first time) **require an app restart**.

---

## Two modes

| Mode | Hook | Effect | Use |
| --- | --- | --- | --- |
| **Precise** (default) | `View.onFilterTouchEventForSecurity(MotionEvent)` → `true` | Only the framework decision is overridden; `MotionEvent` flags stay real | Everyday use |
| **Compat** (experimental) | `MotionEvent.getFlags()` masks `FLAG_WINDOW_IS_OBSCURED` and `FLAG_WINDOW_IS_PARTIALLY_OBSCURED` (Android 10+) | Also defeats the app's own secondary checks | Diagnostics only |

- Precise has the smallest blast radius: an app that inspects `getFlags()` itself still sees the truth.
- Compat affects every `getFlags()` call in the process and may confuse other security logic, so it is opt-in and labelled experimental.
- Both hooks are installed at startup and gated by the current mode on every call, so **switching modes needs no restart**.

Hooking `View.setFilterTouchesWhenObscured(boolean)` and forcing `false` was **rejected**: the XML attribute `android:filterTouchesWhenObscured` goes through `setFlags()`, so that hook does not cover everything.

---

## Verification matrix

The companion harness lives in [`tester/`](tester/) (ObscureTester). It does one thing: create a full-screen overlay that satisfies the obscuring conditions. Its APK is distributed only in the source repository Releases and never enters the LSPosed module repository.

### Baseline (module not installed)

1. Install ObscureTester, grant the overlay permission.
2. Tap **Show overlay** (`MATCH_PARENT` + `TYPE_APPLICATION_OVERLAY` + `FLAG_NOT_TOUCHABLE` + `alpha=0.8`).
3. Open GitHub, tap any row → **nothing happens**.
4. Open system Settings, tap any row → **works** (control group: Settings does not enable the protection).
5. `adb shell dumpsys input` shows `WINDOW_IS_OBSCURED` in the GitHub window's TouchState.

### With the module

| # | Scenario | Expected |
| --- | --- | --- |
| 1 | Overlay on, GitHub selected, module on | Taps work |
| 2 | Same, master switch off | Taps ignored again |
| 3 | Same, GitHub removed from whitelist | Taps ignored again |
| 4 | Settings (not selected) under the overlay | Unchanged, works |
| 4b | Repeat 1–4 at several alpha values (≤0.8) | Identical, proving alpha is irrelevant |
| 5 | Select GitHub without restarting it | Hint shown, hook not active yet |
| 6 | Reboot | Hook still active, config kept |
| 7 | Precise and Compat, scenario 1 each | Both work, Compat does not crash |
| 8 | Long press, list scrolling, fast repeated taps | No lag, no double taps, no ANR |
| 9 | Target app uninstalled / reinstalled | Leftover config causes no errors |
| 10 | `adb logcat -s LMT` | Bypass counter present; quiet when verbose logging is off |

> Above alpha 0.8 the system itself blocks touches through the overlay (`maximumObscuringOpacityForTouch`), so "taps do nothing" is unrelated to the module. ObscureTester warns when the slider goes past 0.8.

Static check: `dumpsys input` still reports `WINDOW_IS_OBSCURED` — the module only changes the in-app decision.

---

## Logging

```bash
adb logcat -s LMT
```

| Line | Meaning |
| --- | --- |
| `loaded in <process>, system_server=false` | Module loaded in a process |
| `skip <pkg> (module off or app not selected)` | In scope but not selected/off, nothing installed |
| `hooks installed for <pkg> (filter=true, flags=true), mode=precise` | Hooks installed |
| `precise bypass action=1 count=42` | Bypassed event #42 (verbose only) |
| `View#onFilterTouchEventForSecurity unavailable` | Unexpected ROM signature, Precise unavailable |

---

## Build

```bash
./gradlew.bat :app:assembleRelease :app:lintRelease      # module
cd tester && ./gradlew.bat :app:assembleDebug            # verification APK
```

| Item | Value |
| --- | --- |
| applicationId | `io.github.h1ddenadm1n.letmetouch` |
| namespace | `com.letmetouch` |
| minSdk / targetSdk / compileSdk | 27 / 36 / 37 |
| JDK / AGP / Gradle | 17+ / 9.5.3 / 9.6.0 |
| libxposed | `api:102.0.0` (compileOnly) + `service:102.0.0` (bundled) |

Release builds run R8 with `shrinkResources`; `proguard-rules.pro` keeps `com.letmetouch.ModuleMain` and the libxposed entry points.

Signing: put `keystore.properties` (`storeFile` / `storePassword` / `keyAlias` / `keyPassword`) in the repository root and `assembleRelease` signs automatically. Both the file and `*.jks` are gitignored — **never commit them**. Without it the output is `app-release-unsigned.apk`.

---

## Configuration

`PREFS = let_me_touch`, remote file `let_me_touch.properties`:

| Key | Type | Default | Meaning |
| --- | --- | --- | --- |
| `enabled` | boolean | `false` | Master switch |
| `mode` | int | `0` | 0 = Precise, 1 = Compat |
| `packages` | Set&lt;String&gt; | empty | Package whitelist |
| `verbose_log` | boolean | `false` | Log every bypass |

---

## Security

1. **The module's entire purpose is disabling a protection.** `filterTouchesWhenObscured` is the app-side last line of defence against tapjacking. Bypassing it means a malicious overlay can trick the app into authorising, transferring or deleting something.
2. You are responsible for every app you tick. The module ships **off, with an empty whitelist**.
3. Do not enable it for banking, payment or password-manager apps.
4. Compat mode has a wider blast radius and may confuse other security logic; it is experimental.
5. The module collects and uploads **nothing** and has no network permission. Configuration stays on-device.
6. Prefer upstream fixes: if the problem comes from one app's full-screen overlay, ask that app to shrink it (a compact window no longer sets `WINDOW_IS_OBSCURED`). This module is a compatibility shim.

---

## Known limitations

- **Newly selected apps need a restart** — hooks are installed in `onPackageReady`; a running process is never re-injected.
- **Java layer only** — native code reading the event flags directly bypasses the Compat hook.
- **Overridden `onFilterTouchEventForSecurity`** — the base `View` implementation is hooked; a subclass override still runs first (and usually calls `super`).
- **Multi-process apps** install hooks in each process; `logcat` will show several `hooks installed` lines.
- System state is untouched, so `dumpsys input` keeps reporting the flag. That is by design.

---

## License

Apache License 2.0 — see [LICENSE](LICENSE), [NOTICE](NOTICE).
