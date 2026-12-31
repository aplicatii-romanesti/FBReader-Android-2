# ADR-0005: Android 16+ (`minSdk = 36`) & 64-Bit-Only ABI Baseline

- **Status**: Proposed *(toolchain already on AGP 9.5.3 / NDK 31; SDK 36+ runtime compliance fixes queued in Epic 0 & Epic 1)*
- **Date**: 2026-12-31
- **Related Commits**: `1daa3d013`, `39c897b4e`, `a56efaa68`, `844db9585`
- **Related Docs**: [`docs/MODERNIZATION_AND_DECOUPLING_ROADMAP.md`](../MODERNIZATION_AND_DECOUPLING_ROADMAP.md)

## Context and Problem Statement

Upstream `geometer/FBReader-Android-2` was designed in 2009–2016 for Android 2.x (`minSdkVersion = 5`, `maxSdkVersion = 10`). Supporting 15+ years of legacy Android APIs accumulated massive technical debt (8-process Dalvik splits, `ListActivity`, `PreferenceActivity`, `TabHost`, `SYSTEM_UI_FLAG_*`, looper-less `Handler`s, 17 dead `SDK_INT` checks, 32-bit `armeabi-v7a`/`x86` binaries, and `RGB_565` bitmaps).

Meanwhile, raising the project floor to **Android 16 (`minSdk = 36`, `targetSdk = 36+`)** unlocks huge simplifications while enforcing strict new platform behaviors that **cannot be opted out of on `targetSdk >= 36`**:
1. **Predictive Back is enabled by default** (`KEYCODE_BACK` and `onBackPressed()` are no longer dispatched to activities!).
2. **Mandatory Edge-to-Edge & `LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS`** (`windowOptOutEdgeToEdgeEnforcement` was removed in SDK 36).
3. **Adaptive Large-Screen Enforcement** (`screenOrientation` and aspect-ratio locks are ignored on displays with `smallestScreenWidthDp >= 600dp`).
4. **Mandatory 16 KB Memory Page Size** for all 64-bit native `.so` libraries on Google Play.

*(Note: Root `build.gradle` currently has beta/RC test values `globalMinSdkVersion = 37`, `globalTargetSdkVersion = 37`, `globalCompileSdkVersion = "android-38.0-beta2"`; Play Store production releases require stable SDK levels, e.g., `minSdk = 36`, `targetSdk = 36` or stable `37`, `compileSdk = 36` or stable `37`.)*

## Considered Options

1. **Keep `minSdk = 24` or `33` with backwards-compatibility shims**: Rejected by maintainer direction — targeting modern Android (`36+`) lets us delete a decade of compatibility cruft and prepare a clean, modern codebase for the next decade.
2. **Establish `minSdk = 36` (Android 16+) + 64-bit-only ABIs (`arm64-v8a`, `x86_64`) as the permanent baseline**: Chosen.

## Decision Outcome

1. **SDK Floor & Release Guardrail**:
   - Production floor is **API 36 (Android 16)**: `globalMinSdkVersion = 36`, stable `globalTargetSdkVersion = 36` (advancing with Google Play's annual stable `targetSdk` requirement).
   - Delete all `Build.VERSION.SDK_INT < 36` branches, `@TargetApi` annotations for APIs 8–28, and Android 2.x reflection workarounds (`Class.forName("android.os.AsyncTask")`, `Nook2Util`).
2. **64-Bit-Only Native ABIs (`arm64-v8a`, `x86_64`) & 16 KB Page Alignment**:
   - Remove 32-bit `armeabi-v7a` and `x86` from `fbreader/app/build.gradle` (`abiFilters`) and all `Application.mk` files (Android 15/16+ hardware is exclusively 64-bit).
   - Retain `x86_64` alongside `arm64-v8a` for fast Android Studio emulator testing, Chromebooks, and Google Play Games on PC.
   - Maintain NDK 31+ default 16 KB ELF load-segment alignment (`PT_LOAD p_align = 0x4000`) and uncompressed 16 KB-aligned APK packaging (verified passing across all 3 `.so` libraries).
3. **Mandatory SDK 36+ UI & Lifecycle Compliance**:
   - **Predictive Back**: Register state-aware `OnBackInvokedCallback` / AndroidX `OnBackPressedCallback` in `TreeActivity` (enabled only when `myHistory` is non-empty) and `FBReader` (enabled only when a `PopupPanel` is open, `Reader.canJumpBack()`, or `CancelMenu` has multiple actions; disabled at root so system back-to-home preview animates natively).
   - **Edge-to-Edge & Display Cutouts**: Replace `setSystemUiVisibility` / `FLAG_FULLSCREEN` with `WindowInsetsControllerCompat` (`BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE`), enforce `displayCutout()` + visible `systemBars()` safe margins inside `ZLAndroidWidget` and `PopupPanel`s, and apply system-bar insets to `BookInfoActivity`, `BookmarksActivity`, `TOCActivity`, `LibraryActivity`, and Settings.
   - **Adaptive / Foldable WindowMetrics**: Replace static `ApplicationContext` `DisplayMetrics` caching in `ZLAndroidLibrary` with live Activity `WindowMetrics`, upgrade page bitmaps from `RGB_565` to `ARGB_8888`, remove synchronous `System.gc()` calls in `BitmapManagerImpl.setSize()`, and hide orientation-lock menus when `sw >= 600dp`.

## Consequences

- **Positive**:
  - Cuts fat APK size by **4.08 MiB (-43.6% native payload)**, AAB native size by **1.27 MiB (-47.5%)**, and NDK C/C++ build time by **50%** across all 13+ apps.
  - Unlocks direct use of modern platform APIs (`OnBackInvokedDispatcher`, `WindowInsetsController`, `WindowMetrics`, `NotificationChannel`, `java.nio.file`, `StandardCharsets`, `ACTION_PROCESS_TEXT`) without legacy fallback branches.
  - Eliminates P0 navigation, cutout-clipping, and button-bar-overlap bugs on Android 16+ phones, tablets, and foldables.
- **Negative / Trade-offs**:
  - Devices running Android 15 (API 35) or older will continue receiving the last pre-36 Play Store release from Google Play's multi-APK version retention rather than new `minSdk = 36` updates (ensure the prior API 33/34 Play Store artifact remains active in Play Console if legacy device installs are desired, or lower `minSdk` to `33`/`35` only if Play Console analytics show critical active user share before publishing).
