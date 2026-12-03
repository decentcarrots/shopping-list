# Shopping app spec

Source: Reuben's email "please paste this into claude code" (23 Nov 2026) and his
amendment (24 Nov 2026). The amendment takes precedence where they differ.

## Amendment (applies on top of the original spec)

The app must support two backends, Google Keep and Todoist, behind one common
backend interface (lists, items, add, toggle, delete, create list, sync) so the
screens do not depend on which provider is active. On first launch, show a setup
step where the user chooses Google Keep or Todoist and signs in for that provider
only. Google Keep works exactly as specified below. Todoist uses the official
Todoist API with a personal API token entered in the app (no OAuth in this
version), and a Todoist list is a project. After sign-in, the user picks an
existing list from inside the app or creates a new one there, and Settings lets
them switch provider and switch or create lists later. The mock variant must
cover both providers. Test on one emulator (API 34) first and add API 26 and 30
only after everything passes. If you get stuck or hit the same error repeatedly,
stop and ask instead of looping.

### Local build notes
- Host is an Apple Silicon Mac, so emulator system images are arm64-v8a
  (google_apis) instead of x86_64. The APK still ships arm64-v8a and x86_64 ABIs.

## Original spec

### App
Name "Shopping". Standalone Android app, no server. It reads and edits a Google
Keep checklist directly on the phone. Polished, modern, minimal, OLED-friendly.

### Stack
- Kotlin, Jetpack Compose, Material3, single module, package app.shopping,
  minSdk 26, targetSdk/compileSdk 34, JDK 17.
- Chaquopy (plugin com.chaquo.python, ~16.0.0, Python 3.11, abiFilters arm64-v8a
  and x86_64) embeds Python. pip: gkeepapi==0.16.0 and gpsoauth==1.1.0, run
  on-device. Call from Kotlin via Python.getInstance().getModule(...).callAttr(...),
  serialised with a Mutex on Dispatchers.IO.
- Pick compatible AGP, Gradle (generate wrapper with `gradle wrapper`) and Kotlin
  versions. Isolate all Keep calls in app/src/main/python/keep_bridge.py exposing:
  exchange, master_login, login, sync, lists, items, add, toggle, delete, create.
  Return JSON strings.
- Secrets and settings in EncryptedSharedPreferences. Never log tokens. Generate
  and persist a random 16-hex android_id.

### Login
- Email field, then "Sign in with Google" opening a WebView at
  https://accounts.google.com/EmbeddedSetup (JS and DOM storage on, clear cookies
  first). In onPageFinished read the oauth_token cookie for accounts.google.com,
  call gpsoauth.exchange_token(email, oauth_token, android_id) for the master
  token, then keep.authenticate(email, master_token, sync=True,
  device_id=android_id).
- Fallback: email plus app password using gpsoauth.perform_master_login.
- Verify real gpsoauth and gkeepapi 0.16.0 signatures after pip install and adapt.
- With a stored token, log in silently on launch. On failure clear the token and
  show login.

### Screens
1. List picker: all non-trashed, non-archived Keep checklists (gkeepapi.node.List),
   including shared ones, plus a "create new list" field. Persist chosen list id
   and title; later launches open straight into it. A "Lists" action returns to
   the picker.
2. Shopping list (main): list title at top left. Top right: a completed-items icon
   (check) and a settings cog, both tinted with the current text colour. The
   unchecked items sit in the vertical centre region of the screen as a
   scrollable list, with the add-item field at the bottom. Each row has a circle
   on the left. Tapping the circle plays a drawing tick animation inside the
   circle, a short haptic burst, then the row animates out (fade and collapse) and
   moves to Completed. The circle outline and tick use the current text colour.
   Swipe to delete is allowed.
3. Completed screen (opened from the check icon, back arrow to return): shows only
   checked items, each with a ticked circle, newest ticked first. Tapping the
   circle plays an untick animation (tick erases, circle empties), a light haptic,
   and the item animates back into the main list. Order by the item's Keep
   timestamps.updated (fall back to a locally stored tick time if missing).
4. Settings panel (opened from the cog, as a bottom sheet or full-screen panel,
   animated):
   - Theme presets as circles split diagonally or vertically in half: one half the
     background colour, the other half the text colour. The selected preset has a
     ring and a small check.
   - Include only presets with WCAG contrast ratio >= 7:1 between text and
     background. Compute and assert this in a unit test. Suggested presets:
     black/white (default), black/amber, black/mint, navy/white, dark green/cream,
     white/black, cream/dark brown, charcoal/yellow. No pink on white, nothing
     low-contrast.
   - A custom text-colour option: a row of text-colour swatches filtered to those
     with contrast >= 4.5:1 against the current background (recompute when the
     background changes).
   - The chosen theme recolours the entire interface (background, text, icons,
     cog, circles, checkmarks, dividers, input fields, status and navigation bars,
     system bar icon contrast). Derive secondary text as the text colour at ~60%
     alpha. Animate colour transitions (animateColorAsState, ~300 ms).
   - Persist the theme. Default: #000000 background, #FFFFFF text.
   - Also include: switch list, sign out (clears token), app version.

### Sync
Foreground only (repeatOnLifecycle STARTED): keep.sync() every 7 s and refresh.
Each add, toggle and delete applies locally then attempts a sync; on failure keep
the change and show an offline indicator until the next success. Sync on resume.

### Motion and haptics
- Haptics via HapticFeedback / VibrationEffect with fallbacks for devices without
  amplitude control: light tick on add, short burst on complete, lighter on
  untick, light tick on theme select, soft on delete.
- Animations: item add slides and fades in, complete and untick as above, list
  reordering with animateItem placement, settings panel spring, screen
  transitions with shared fade and slide, press-scale on buttons. Respect the
  system animation-scale setting (if animations are disabled, skip or shorten
  them).
- No shadows, elevation, or gradients on surfaces. Large touch targets (>= 48dp).
  Clean typography and generous spacing.

### Logo
Adaptive launcher icon: black background, a white outline shopping basket (not a
cart) centred in the safe zone, as vector drawables. Also provide a monochrome
layer for themed icons (Android 13+). Splash screen uses the same icon on black
via the SplashScreen API.

### Compatibility (must work on all phones)
- Edge-to-edge handled with insets (status, navigation, display cutouts, IME).
  Support gesture and 3-button navigation, small screens (360x640 dp) through
  large phones and foldables, portrait and landscape, font scale up to 1.3x and
  display size changes without clipping.
- Handle process death and rotation without losing the selected list or theme.
- Handle no network, expired token, Keep API errors, an empty list, a deleted
  shared list, very long item names (wrap, no overflow), and many items (200+).
- Back button behaviour: Completed and Settings close before exiting.
- Target API 26 to 34. Do not use APIs above minSdk without version checks.
  Release APK should enable R8 shrinking only if verified working with Chaquopy;
  otherwise leave it off.

### Testing on emulator
1. Install emulator, platform-tools and system images (google_apis) for API 26,
   30 and 34. Create AVDs, including a small-screen one (e.g. 360x640) and a large
   one. Use -no-window or headless if no display.
2. Real Google sign-in cannot be automated. Add a debug-only build variant "mock"
   with a fake in-memory keep_bridge (fixed sample lists and items, simulated
   latency and occasional failures) so the full UI can be tested without an
   account. The release build must never include the mock.
3. Install the APK and drive the app with adb (input tap, input swipe,
   uiautomator dump) or Compose UI tests (androidx.compose.ui:ui-test) and capture
   screenshots. Verify: login screen, picker, add item, complete with animation,
   completed screen order, untick, delete, settings, every theme preset applied to
   every screen, theme persistence after force-stop, rotation, font scale 1.3,
   offline indicator, back button behaviour.
4. Check `adb logcat` for crashes, ANRs, StrictMode violations and Python
   exceptions during every flow. Fix all.
5. Add unit tests for contrast calculation and ordering logic. Run
   `./gradlew testDebugUnitTest` and the instrumented tests.
6. Review screenshots yourself for clipping, low contrast, misalignment and
   inconsistent theming; fix and re-test.

### Deliverables
1. Working ./gradlew assembleDebug (real build) and the mock variant.
2. Copy the real APK to ./Shopping-debug.apk and print path and size.
3. README.md: build steps, emulator test steps, login flow, theme rules, known
   fragility (gkeepapi uses undocumented endpoints; versions pinned; Keep calls
   isolated in keep_bridge.py).
4. A test report listing devices and API levels tested, flows verified, bugs found
   and fixed.

Do not add features beyond this spec. Report every error hit and how it was fixed.
