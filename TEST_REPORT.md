# Test report: Shopping 1.0.0

Date: 2026-12-03. Host: Apple M2 Mac, emulators headless with `-gpu swiftshader_indirect`.
All UI testing used the **mock** variant, because real Google sign-in can't be
automated. Screenshots are in [`screenshots/`](screenshots/).

## Devices and API levels

| AVD | Image | Screen | Result |
|---|---|---|---|
| Shopping_API34 (Pixel 6 profile) | API 34 google_apis arm64-v8a | 1080×2400 @ 420 dpi (411×914 dp) | Pass |
| Shopping_Small34 (small_phone) | API 34 google_apis arm64-v8a | 720×1280 @ 320 dpi (**360×640 dp**) | Pass |
| Shopping_Fold34 (Pixel 9 Pro Fold) | API 34 google_apis arm64-v8a | 2076×2152 @ 390 dpi, unfolded | Pass |
| Shopping_API30 (Pixel 6 profile) | API 30 google_apis arm64-v8a | 1080×2400 @ 420 dpi, **3-button navigation** | Pass |
| Shopping_API26 (Pixel 6 profile) | API 26 google_apis arm64-v8a | 1080×2400 @ 420 dpi, 3-button navigation | Pass, after fix 11 |

## Automated tests

| Suite | Where | Result |
|---|---|---|
| `ContrastTest` (10 tests) | JVM unit | Pass |
| `OrderingTest` (8 tests) | JVM unit | Pass |
| `MockFlowTest` (5 tests) | Instrumented, API 34 | Pass |
| `MockFlowTest` (5 tests) | Instrumented, API 30 | Pass |
| `MockFlowTest` (5 tests) | Instrumented, API 26 | Pass, after fixes 11 and 12 (2 failed before) |

`MockFlowTest` covers:
- Keep: add, complete, untick
- back closes Settings and Completed before the app exits
- a theme preset persists across a relaunch
- Todoist: bad token, then pick a list, add and complete
- the offline indicator, with changes kept

## Flows verified on API 34 (adb-driven, screenshots reviewed)

| Flow | Result | Screenshot |
|---|---|---|
| Setup: choose provider | Pass | `api34/01_setup.png` |
| Keep sign-in screen; app-password fallback | Pass | `api34/02_keep_login.png`, `03_keep_password.png` |
| List picker: Keep lists, "Shared" label, create field | Pass | `api34/04_picker_keep.png` |
| Main list: title top left, check and cog top right, items centred, add field at bottom | Pass | `api34/05_main_keep.png` |
| Add item: appears at the bottom, keyboard dismisses | Pass | `api34/06_added.png` |
| Complete: tick draws in the circle, then the row fades and collapses | Pass | `api34/07_completing.png`, `08_completed_milk.png` |
| Completed screen ordered newest ticked first | Pass (Bread, Milk, then seeded items by time) | `api34/09_completed_screen.png` |
| Untick: tick erases, item returns to its place | Pass | `api34/10_unticking.png` |
| Swipe to delete | Pass | `api34/11_swiping.png`, `12_after_delete.png` |
| Settings panel: presets, ring and check on the selected one, filtered text colours, list, service, sign-out, version | Pass | `api34/13_settings.png` |
| Every preset (8) on main, Completed, picker and settings | Pass, 32 screenshots | `api34/themes/` |
| Custom text colour | Pass | `api34/14_custom_text.png` |
| Theme and list persist after force-stop | Pass, after fix 5 | `api34/15_after_force_stop.png` |
| Back closes Settings, then Completed, before exit | Pass | instrumented |
| Rotation, with Completed open (state kept) | Pass | `api34/17_landscape_completed.png`, `18`, `19`, `32` |
| Font scale 1.3 | Pass, no clipping | `api34/20_font130_main.png`, `21_font130_settings.png` |
| Offline indicator; change kept; indicator clears on reconnect | Pass | `api34/22_offline_add.png` |
| Todoist: bad token message; valid token; picker; add; complete; no duplicate after id remap | Pass | `api34/23`–`26` |
| Deleted shared list returns to the picker with a message | Pass | `api34/27_deleted_list.png` |
| Very long item names wrap | Pass | `api34/28_long_names.png` |
| 220-item list scrolls | Pass, after fix 1 | `api34/29`, `30`, `31_big_list_clipped.png` |
| Process death in the background, with Completed open | Pass (restored to Completed) | — |
| Sign out clears the token and returns to sign-in | Pass | `api34/33_signed_out.png` |
| Small screen 360×640 dp: keyboard, settings, 1.3 font, landscape | Pass | `small_360x640/` |
| Foldable unfolded; simulated outer-screen size and larger display size | Pass | `fold_unfolded/`, `fold_folded/` |

## Flows verified on API 30 and API 26

API 26 and 30 were tested only after everything passed on API 34, as the amendment asked.

| Flow | API 30 | API 26 | Screenshots |
|---|---|---|---|
| Setup, sign-in (mock Keep), picker | Pass | Pass | `api30/01_setup_3button.png`, `api26/01_setup.png`, `02_picker.png` |
| Main list with 3-button nav bar, nothing under it | Pass | Pass | `api30/02_main_3button.png`, `api26/03_main.png` |
| Complete animation, Completed screen | Pass | Pass | `api30/03_completed.png`, `api26/04_completing.png`, `05_completed.png` |
| Settings panel | Pass | Pass | `api30/04_settings_light.png`, `api26/06_settings.png` |
| Light theme: dark status-bar and nav-bar icons | Pass | Pass | `api30/05_main_light_3button.png`, `api26/07_main_white.png` |
| Landscape: compact header, nav bar on the side, add field above the keyboard | — | Pass | `api26/08_landscape.png` |
| Haptics: fallbacks on API 26 ran without errors | — | Pass | logcat |

## Logcat

- No crashes, ANRs or Python exceptions in any run.
- No tokens or passwords in the logs.
- StrictMode violations from app code: **0** after fix 4. The ones left come from
  system processes (contacts provider, InsetsSourceControl).

## Errors hit and how they were fixed

1. **pip refused gkeepapi 0.16.0** ("requires a different Python: 3.9.6 not in
   '>=3.10'"). Chaquopy runs pip with the host Python, and macOS ships 3.9. Fixed by
   installing a portable CPython 3.11 build (python-build-standalone) in
   `~/.local/share` and pointing the build at it with `chaquopy.buildPython` in
   `local.properties`.
2. **`build.gradle.kts`: "Unresolved reference: util"**. Inside the `chaquopy {}`
   block, `java` resolves to a Gradle extension. Moved the properties read to the top
   level with `import java.util.Properties`.
3. **Compile errors**:
   - `WindowInsets.safeDrawing` read outside a composable: made the getters `@Composable`.
   - `FlowRow` is in `androidx.compose.foundation.layout`, not `foundation`.
   - `espresso-core` was missing from androidTest.
4. **StrictMode disk access on the main thread**:
   - `KeepBackend` resolved `noBackupFilesDir` in its constructor.
   - `Prefs.androidId` used `commit()`.

   Both now run on `Dispatchers.IO`.
5. **Saved list lost after force-stop (mock only)**. The mock generated random ids each
   time the process started, so the saved list looked deleted. Mock ids are now
   deterministic. This also confirmed the deleted-list path works.
6. **Rows drew over the header when a long list scrolled**. The list areas are now
   clipped to bounds.
7. **Header too tall on short screens**: one-line compact header when the screen height
   is under 480 dp.
8. **Text actions inset 8 dp from the content edge**: removed the extra padding.
9. **Item missing on toggle or delete navigated to the picker**. An item deleted on
   another device is now a no-op in the bridges, and only a missing *list* goes back
   to the picker.
10. **Foldable screenshots were corrupt**. On multi-display devices `screencap` writes
    a warning before the PNG data. The test helper now strips it.
11. **API 26: Back closed the keyboard instead of Settings.** Without a touch, the add
    field took focus when the list opened, so the keyboard was up and the first Back
    went to it. Opening Lists, Completed or Settings now clears focus and hides the
    keyboard first.
12. **API 26: test isolation.** `deleteSharedPreferences` removes the file but the
    process keeps serving the cached values, so a test started already signed in. The
    test setup now clears the preferences through the cached instance first. This was
    a test-only problem; the app never deletes its preferences file.

## Not verified / limits

- **Real Google Keep and Todoist accounts were not used.** The real variant builds and
  bundles the pinned libraries, and the gkeepapi and gpsoauth signatures were checked
  against the 0.16.0 and 1.1.0 sources. Sign-in and sync against Google's undocumented
  endpoints still need a manual test with a spare account.
- **Folded posture**: `adb emu fold` had no effect on the headless emulator. The outer
  screen was approximated with `wm size` and `wm density` instead.
- **Frame timing**: `gfxinfo` jank numbers on SwiftShader (software GPU), debug build,
  aren't representative and weren't used.
- **Haptics** can't be felt on an emulator. The code paths ran without errors,
  including the predefined effects on API 29+ and the one-shot fallbacks.
- 3-button navigation was verified on API 26 and 30. The API 34 devices used gesture
  navigation.
- After fix 11, the instrumented suite was rerun on API 26 only. API 30 and 34 passed
  before the fix, which only clears focus before navigating.
