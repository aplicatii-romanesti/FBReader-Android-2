---
task_id: "T23"
title: "[T23] Remove Legacy Hardware Support (DeviceType, Nook, YotaPhone, Trackball, Button Lights, Telephony & Ant Remnants)"
epic: "Epic 5: Dead-Code Pruning, UI Framework Refresh & UX Backlog"
milestone: "Epic 5: Codebase Pruning, UI Refresh & UX Polish"
priority: "P2"
labels: ["priority:P2-medium", "epic:5-cleanup-ux", "area:build", "area:sdk36-ui"]
findings: ["F-HW-01", "F-HW-02", "F-HW-03", "F-HW-04", "F-HW-05", "F-HW-06"]
adrs: ["ADR-0005"]
blocked_by: ["T20"]
unblocks: []
regime: "clean-core-plus-pbrand"
status: "DONE"
---

# [T23] Remove Legacy Hardware Support (`DeviceType`, Nook, YotaPhone, Trackball, Button Lights, Telephony & Ant Remnants)

## 1. Big-Picture Project & Epic Context
- **Project**: `FBReader-Android-2` — targeting Android 16+ (`minSdk = 36`, 64-bit `arm64-v8a` / `x86_64`) with a clean, maintainable Open-Source core (`T15`) and zero-mutation `-Pbrand=<App>` white-label engine (`T16`).
- **Epic 5 Role**: Complements `T20` (dead software subsystems & JARs) and can run **in parallel with `T21`** once `T20` lands. Removes all remaining 2009–2014 hardware-specific code paths cataloged in [`docs/LEGACY_HARDWARE_AUDIT.md`](../LEGACY_HARDWARE_AUDIT.md): Nook Touch / Kindle Fire 1st-gen / Samsung GT-S5830 `DeviceType` workarounds (`F-HW-01`), YotaPhone dual-screen remnants (`F-HW-02`), capacitive button-backlight controls (`F-HW-03`), physical trackball scrolling (`F-HW-04`), obsolete Apache Ant build files & commented ABI flavor blocks (`F-HW-05`), and dead `TelephonyManager` country lookups (`F-HW-06`).

## 2. Mandatory Guardrails & Context to Read First
- **Read First**:
  - [`AGENTS.md`](../../AGENTS.md)
  - [`docs/LEGACY_HARDWARE_AUDIT.md`](../LEGACY_HARDWARE_AUDIT.md) (**Full file/line inventory & DO-NOT-DELETE guardrails**)
  - [`docs/AUDIT_FINDINGS.md`](../AUDIT_FINDINGS.md) (`F-HW-01`..`F-HW-06`)
  - [`docs/adr/0005-minimum-sdk-36-and-64bit-abi-baseline.md`](../adr/0005-minimum-sdk-36-and-64bit-abi-baseline.md)
- **Strict Secrets Rule**: **NEVER** read `local.properties`, `local.properties.*`, `*.keystore`, or `*.jks`.
- **DO-NOT-DELETE Guardrails (Keep Intact!)**:
  1. **Keep `x86_64` ABI** — actively used by Android emulators, Chromebooks, and Android Desktop (`ADR-0005`).
  2. **Keep volume-key page turning & keyboard/DPad navigation** (`assets/default/keymap.xml`, `PreferenceActivity.java` keys screen) — actively used for accessibility, tablets, foldables, and Bluetooth page turners.
  3. **Keep `EncryptionMethod.KINDLE` & MOBI/AZW3 book-format parser code** (`fbreader/app/.../drm/`, `fbreader/text-formats/`) — this is an eBook file format, not Kindle Fire 1st-gen hardware.
- **Why Scheduled in Epic 5 (After `T16`)**: Deleting root `build.xml`, `ant.properties`, and `project.properties` (`F-HW-05`) is safest after `T16` retires `scripts/molitfelnic_to_any_app.sh` (which runs global `perl` sweeps across `*.xml` and `*.properties`).

## 3. Detailed Implementation Specification

### 3.1. Remove `DeviceType`, E-Ink / Nook & Kindle Fire 1st-Gen Workarounds (`F-HW-01`)
1. Delete dead classes & keymap asset:
   - `fbreader/common/src/main/java/org/geometerplus/zlibrary/ui/android/util/DeviceType.java`
   - `fbreader/app/src/main/java/org/geometerplus/android/fbreader/util/EInkUtil.java` (if still present)
   - `fbreader/app/src/main/java/org/geometerplus/fbreader/fbreader/options/EInkOptions.java`
   - `fbreader/app/src/main/java/org/geometerplus/zlibrary/ui/android/view/eink/Nook2Util.java` (and empty `eink/` directory)
   - `fbreader/app/src/main/assets/default/keymap-nook.xml`
2. Clean up all `DeviceType` callers:
   - `ZLKeyBindings.java`: remove the `DeviceType.NOOK_CLASSIC_12` branch loading `keymap-nook.xml` (always load standard `keymap.xml`).
   - `PreferenceActivity.java`: remove the `DeviceType.Instance().isEInk()` preference screen branch.
   - `FBReader.java` (renamed from `FBReaderMolitfelnic.java` in `T15`): remove the `DeviceType.KINDLE_FIRE_1ST_GENERATION` special-case branch and the `DeviceType.Instance().hasStandardSearchDialog()` fallback branch (`SearchDialogUtil`).
   - `BookmarksActivity.java`, `LibraryActivity.java`, `RunSearchAction.java`: remove all `DeviceType.Instance().hasStandardSearchDialog()` conditional branches (always use standard search flow) and delete `SearchDialogUtil` if it becomes 100% unreferenced.
   - `fbreader/resources/src/main/assets/resources/application/*.xml`: strip obsolete `<node name="eink">` entries across all locale XML files.

### 3.2. Remove YotaPhone Dual-Screen Leftovers (`F-HW-02`)
- Remove `FBReaderIntents.Action.SWITCH_YOTA_SCREEN` from `FBReaderIntents.java`.
- Remove `<base screen="Yota" family="PT Sans" fontSize="10"/>` from `fbreader/app/src/main/assets/default/styles.xml`.
- Strip `<node name="yota">`, `<node name="yotaSwitchToBackScreen">`, and `<node name="yotaSwitchToFrontScreen">` across all locale XML files in `fbreader/resources/src/main/assets/resources/application/*.xml`.

### 3.3. Remove Capacitive Button-Backlight Option & Reflection (`F-HW-03`)
- Remove `DisableButtonLightsOption` from `ZLAndroidLibrary.java`.
- Remove `setButtonLight()`, `setButtonLightInternal()`, `attrs.buttonBrightness`, and `@TargetApi(Build.VERSION_CODES.FROYO)` calls from `FBReader.java` (including `onResume`/`onPause` hooks).
- Remove the `disableButtonLights` preference entry in `PreferenceActivity.java` and `<node name="disableButtonLights">` entries across all locale XML files in `fbreader/resources/src/main/assets/resources/application/*.xml`.

### 3.4. Remove Physical Trackball Input Plumbing (`F-HW-04`)
- Delete `onTrackballEvent(MotionEvent)` in `ZLAndroidWidget.java`.
- Delete `onTrackballRotated(int diffX, int diffY)` in `ZLView.java` and `FBView.java` (plus any empty overrides).

### 3.5. Remove Apache Ant Tooling, Commented ABI Flavors & Obsolete Plugin Metadata (`F-HW-05`)
- Delete root `build.xml`, `ant.properties`, and `project.properties`.
- Remove the large commented-out `arm`/`armv7a`/`arm64v8a`/`x86`/`x8664`/`mips` product-flavor block in `fbreader/app/build.gradle`.
- Clean up or retire obsolete `min-api="8"` / `"9"` entries in `fbreader/app/src/main/assets/default/plugins.xml` (verify whether `PluginApi` / `ExternalFormatPlugin` still parses `plugins.xml`; if unused after `T20`, remove cleanly, otherwise update/prune dead Android 2.x plugin entries).

### 3.6. Remove `TelephonyManager` Country Lookup & Unused Imports (`F-HW-06`)
- In `ZLAndroidLibrary.java` (`defaultLanguageCodes()`): replace the `TelephonyManager.getSimCountryIso()` / `getNetworkCountryIso()` country lookup with `Locale.getDefault()` / `LocaleList.getDefault()` (`Resources.getSystem().getConfiguration().getLocales()`), and remove `import android.telephony.TelephonyManager;`.
- Remove unused `import android.telephony.TelephonyManager;` from `PackageUtil.java`.

## 4. Mandatory Automated Tests & Verification Gate
1. **Write `LegacyHardwareRemovalTest.java` (`fbreader/app/src/test/java/org/geometerplus/android/fbreader/LegacyHardwareRemovalTest.java`)**:
   - Parse every XML file under `fbreader/resources/src/main/assets/resources/application/` (and `default/styles.xml`, `default/keymap.xml`) with `DocumentBuilderFactory` to prove **100% well-formed XML** after stripping `eink`, `yota*`, and `disableButtonLights` nodes (and assert none of those dead node names remain).
   - Verify `ZLAndroidLibrary.defaultLanguageCodes()` returns valid non-empty language/country codes on Robolectric SDK 36 without invoking `TelephonyManager`.
   - Verify `assets/default/keymap.xml` still contains volume-key and DPad bindings (`KEYCODE_VOLUME_UP` / `KEYCODE_VOLUME_DOWN`) and `EncryptionMethod.KINDLE` still resolves cleanly.
   - Verify repo assertions: `DeviceType.java`, `Nook2Util.java`, `EInkOptions.java`, `keymap-nook.xml`, `build.xml`, `ant.properties`, and `project.properties` no longer exist, and zero references to `SWITCH_YOTA_SCREEN`, `DisableButtonLightsOption`, `onTrackballEvent`, or `TelephonyManager` remain in `fbreader/`.
2. **Execute Verification Suite**:
   - `analyze_file` on all modified Java, Gradle, and XML files.
   - `./gradlew clean :util:testDebugUnitTest :common:testDebugUnitTest :app:testFatDebugUnitTest :app:lintFatDebug :app:assembleFatDebug`
   - `./scripts/verify_release_contracts.sh CleanCore fbreader/app/build/outputs/apk/fat/debug/app-fat-debug.apk --check-repo-hygiene`
   - `./gradlew -Pbrand=Molitfelnic -PallowEmptyBooks=true :app:assembleFatDebug && ./scripts/verify_release_contracts.sh Molitfelnic fbreader/app/build/outputs/apk/fat/debug/app-fat-debug.apk`

## 5. Definition of Done
- [x] `DeviceType`, `EInkUtil`, `EInkOptions`, `Nook2Util`, `keymap-nook.xml`, `SWITCH_YOTA_SCREEN`, `DisableButtonLightsOption`, `onTrackballEvent`/`onTrackballRotated`, `TelephonyManager` imports/lookups, and root `build.xml`/`ant.properties`/`project.properties` are cleanly removed.
- [x] All 37 locale XML files under `fbreader/resources/src/main/assets/resources/application/` parse cleanly with zero `eink`/`yota`/`disableButtonLights` remnants.
- [x] DO-NOT-DELETE guardrails verified intact (`x86_64` ABI, volume/DPad keys, MOBI/AZW3 `EncryptionMethod.KINDLE`).
- [x] All unit tests, lint, and Clean Core + White-Label contract checks pass.
- [x] Task marked `DONE` in `docs/tasks/T23-remove-legacy-hardware-and-ant-remnants.md` and `docs/tasks/README.md`.
