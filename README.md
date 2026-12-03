# Shopping

A minimal, OLED-friendly Android shopping list that reads and edits a **Google Keep**
checklist or a **Todoist** project directly on the phone. No server.

Kotlin · Jetpack Compose · Material3 · minSdk 26 · target/compile 34 · JDK 17 ·
Chaquopy 16 (Python 3.11) for the Keep client.

The full spec is in [SPEC.md](SPEC.md). The test results are in [TEST_REPORT.md](TEST_REPORT.md).

## Build

Requirements:

- JDK 17
- Android SDK with platform 34 and build-tools 34
- **Python 3.11 on the build machine.** Chaquopy runs `pip` with it to fetch the
  app's Python packages. Its minor version must match the app's Python (3.11).

Tell the build where Python 3.11 is, in `local.properties` (not committed):

```properties
sdk.dir=/Users/you/Library/Android/sdk
chaquopy.buildPython=/path/to/python3.11
```

or with the `SHOPPING_BUILD_PYTHON` environment variable. Then:

```bash
./gradlew assembleDebug            # builds realDebug and mockDebug
./gradlew testRealDebugUnitTest    # unit tests (contrast, ordering)
```

Outputs:

| Variant | APK | What it talks to |
|---|---|---|
| `realDebug` | `app/build/outputs/apk/real/debug/app-real-debug.apk` | Google Keep, Todoist |
| `mockDebug` | `app/build/outputs/apk/mock/debug/app-mock-debug.apk` | fake in-memory data |
| `realRelease` | `app/build/outputs/apk/real/release/` | Google Keep, Todoist (unsigned) |

The real debug APK is also copied to `./Shopping-debug.apk`.

The **mock** variant exists only as a debug build: `mockRelease` is disabled in
`app/build.gradle.kts`, so no release can contain it. It installs alongside the real
app as `app.shopping.mock`. R8 is off for release, because it hasn't been verified with
Chaquopy.

## Emulator testing

On Apple Silicon use **arm64-v8a** `google_apis` system images. x86_64 images
won't run there. The APK still ships both `arm64-v8a` and `x86_64`.

```bash
sdkmanager "system-images;android-34;google_apis;arm64-v8a"
avdmanager create avd -n Shopping_API34 -k "system-images;android-34;google_apis;arm64-v8a" -d pixel_6
emulator -avd Shopping_API34 -no-window -no-audio -gpu swiftshader_indirect &
adb install -r -t app/build/outputs/apk/mock/debug/app-mock-debug.apk
./gradlew connectedMockDebugAndroidTest    # Compose UI tests against the mock
```

The mock variant takes test controls as launch extras:

```bash
adb shell "am start -n app.shopping.mock/app.shopping.MainActivity \
  --ef mock_fail_rate 0 --ez mock_offline true --ez mock_reset true \
  --es mock_remove_list 'Groceries'"
```

| Extra | Effect |
|---|---|
| `mock_fail_rate` | chance each sync fails as a network error (default 0.1) |
| `mock_offline` | every sync fails until it's turned off again |
| `mock_reset` | reseed the sample data |
| `mock_remove_list` | delete a list by title, as if a shared list's owner deleted it |

Mock Keep accepts any email with any app password. Mock Todoist accepts any token
except `bad`.

## Sign-in

**Google Keep:**

1. Enter your email, then tap *Sign in with Google*. A WebView opens
   `https://accounts.google.com/EmbeddedSetup`, with cookies cleared first.
2. When the `oauth_token` cookie appears, `keep_bridge.exchange` calls
   `gpsoauth.exchange_token(email, oauth_token, android_id)` to get a master token.
3. `keep_bridge.login` then calls
   `keep.authenticate(email, master_token, sync=True, device_id=android_id)`.
4. Fallback: an email and **app password** through `gpsoauth.perform_master_login`.

**Todoist:** paste a personal API token (Todoist › Settings › Integrations ›
Developer). The app uses the official API v1 (`https://api.todoist.com/api/v1`), and a
list is a Todoist project.

Tokens live only in EncryptedSharedPreferences and are never logged. App data is
excluded from backup. `android_id` is a random 16-hex id generated once per install.
With a stored token the app signs in silently on launch. If the token is rejected, the
app clears it and shows the sign-in screen again.

> **Use a spare Google account while testing.** The Keep master token gives full access
> to the Google account it belongs to.

## Sync

- While the app is visible it syncs on resume and then every 7 s.
- Adding, ticking and deleting apply locally first, then try a sync.
- If a sync fails, the change is kept and an *Offline* line shows until the next
  successful sync.
- Keep: gkeepapi's local state, including unsynced edits, is saved to
  `noBackupFilesDir/keep_state.json`, so it survives process death.
- Todoist: an ordered queue of changes is persisted (encrypted), along with a local
  cache and a local-id-to-server-id map.

## Theme rules

- Presets are offered only if text and background contrast is **≥ 7:1** (WCAG).
  `ContrastTest` asserts this.
- Custom text colours are swatches with **≥ 4.5:1** against the current background.
  They are recomputed whenever the background changes.
- Secondary text is the text colour at 60% alpha.
- Colours animate over 300 ms.
- Status and navigation bar icons follow the background's lightness.
- The default is `#000000` background with `#FFFFFF` text.
- Animations scale with the system animator duration setting, and are skipped when
  it is 0.

## Known fragility

- **gkeepapi uses undocumented Google endpoints.** Google can break it at any time,
  without notice. Don't rely on the Keep side for anything important.
- Versions are pinned: `gkeepapi==0.16.0`, `gpsoauth==1.1.0`, Chaquopy 16.0.0, Python 3.11.
- All Keep calls are isolated in [`app/src/main/python/keep_bridge.py`](app/src/main/python/keep_bridge.py),
  so a fix should only need that file.
- Google may require a browser sign-in (`BrowserLoginRequiredException`) for some
  accounts. Use the WebView flow, or an app password on an account with 2-Step
  Verification.
- Todoist's completed-task history is fetched for the last ~90 days, which is the
  maximum range the API allows.

## Licence

Copyright (c) 2026 Paul Durnien. Released under the [MIT Licence](LICENSE): free to use,
change and redistribute, as long as the copyright notice and licence are kept with it.
