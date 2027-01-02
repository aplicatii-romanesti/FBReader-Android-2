# Legacy Hardware Support & Cleanup Audit (`SDK 36+` Baseline)

**Scope**: Read-only audit of non-phone/non-tablet hardware support, obsolete ABI/input/display quirks, and legacy resource/tooling remnants remaining in `FBReader-Android-2` after completing **Epic 0 (`T01`–`T04`)**.

**Current Target Baseline**:
- **Android 16+ (`minSdk = 36`, `targetSdk = 36`, `compileSdk = android-36`)** — optional `-PpreviewSdk=true` for preview SDK testing (`build.gradle`).
- **64-bit-only ABIs (`arm64-v8a`, `x86_64`)** — `armeabi-v7a` and `x86` were removed in `T03`.
- **Form factors actually supported**: Modern Android phones, tablets, foldables, and `x86_64` emulators/Chromebooks/desktop windowing. There is **no** Android TV/Leanback, Wear OS, Android Auto, or XR support in the manifest or source code.

---

## 1. Completed in Epic 0 (`T01`–`T04`)

These hardware/ABI items from the initial review are **already resolved** in the working tree:

| Item | Task | GitHub Issue | Status |
| :--- | :---: | :---: | :---: |
| Lock `minSdk = 36`, `targetSdk = 36`, stable `compileSdk = android-36` (with `-PpreviewSdk=true` override) | `T03` | [#8](https://github.com/aplicatii-romanesti/FBReader-Android-2/issues/8) | `DONE` |
| Remove active 32-bit ABIs (`armeabi-v7a`, `x86`) from `fbreader/app/build.gradle` and all 3 `Application.mk` files | `T03` | [#8](https://github.com/aplicatii-romanesti/FBReader-Android-2/issues/8) | `DONE` |
| Clean `.gitignore` legacy flavor dirs (`arm64v8a`, `armv7a`, `x86`, `x8664`), invalid `<service android:launchMode>`, and legacy manifest `package=` attributes | `T02` | [#7](https://github.com/aplicatii-romanesti/FBReader-Android-2/issues/7) | `DONE` |

*(Note: commented-out `arm`/`armv7a`/`arm64v8a`/`x86`/`x8664`/`mips` flavor blocks still remain in `fbreader/app/build.gradle:172-213`.)*

---

## 2. Legacy Hardware & Platform Remnants Still in the Codebase

### A. Legacy OEM & E-Ink Device Support (`DeviceType`)
Defined in `fbreader/common/src/main/java/org/geometerplus/android/util/DeviceType.java`:

1. **Barnes & Noble Nook (`NOOK`, `NOOK12`)** — *100% dead*
   - `fbreader/app/src/main/java/org/geometerplus/android/util/eink/EInkUtil.java`
   - `fbreader/app/src/main/java/org/geometerplus/android/util/eink/Nook2Util.java` (reflection on `android.hardware.EpdController`)
   - `fbreader/app/src/main/java/org/geometerplus/fbreader/fbreader/options/EInkOptions.java`
   - `fbreader/common/src/main/assets/default/keymap-nook.xml`
   - `fbreader/app/src/main/java/org/geometerplus/zlibrary/core/application/ZLKeyBindings.java` (lines 60–66)
   - `fbreader/app/src/main/java/org/geometerplus/android/fbreader/preferences/PreferenceActivity.java` (lines 295–323, `if (DeviceType.Instance().isEInk())`)
   - `DeviceType.hasStandardSearchDialog()` & `SearchDialogUtil` fallback branches (4 call sites):
     - `fbreader/app/src/main/java/org/geometerplus/android/fbreader/FBReaderMolitfelnic.java` (lines 733–753)
     - `fbreader/app/src/main/java/org/geometerplus/android/fbreader/bookmark/BookmarksActivity.java` (lines 258–262)
     - `fbreader/app/src/main/java/org/geometerplus/android/fbreader/library/LibraryActivity.java` (lines 161–165)
     - `fbreader/app/src/main/java/org/geometerplus/android/fbreader/network/action/RunSearchAction.java` (lines 79–83)
   - `eink` string nodes in **36 of 37** XML files under `fbreader/resources/src/main/assets/resources/application/`.

2. **YotaPhone Dual-Screen (`YOTA_PHONE`)** — *100% dead*
   - `DeviceType.java` (lines 26, 39–40)
   - `fbreader/api/src/main/java/org/geometerplus/android/fbreader/api/FBReaderIntents.java` (line 51, `Action.SWITCH_YOTA_SCREEN`)
   - `fbreader/app/src/main/assets/default/styles.xml` (line 4, `<base screen="Yota" family="PT Sans" fontSize="10"/>`)
   - `yota`, `yotaSwitchToBackScreen`, and `yotaSwitchToFrontScreen` nodes in **36 of 37** XML files under `fbreader/resources/src/main/assets/resources/application/`.

3. **Amazon Kindle Fire (`KINDLE_FIRE_1ST_GENERATION`, `KINDLE_FIRE_2ND_GENERATION`, `KINDLE_FIRE_HD`)** — *100% dead*
   - `DeviceType.java` (lines 27–29, 43–50)
   - `FBReaderMolitfelnic.java` (line 923, `DeviceType.Instance() != DeviceType.KINDLE_FIRE_1ST_GENERATION`)

4. **Eken M001 & Pandigital Novel (`EKEN_M001`, `PAN_DIGITAL` / `PD_Novel`)** — *dead & unused*
   - `DeviceType.java` (lines 32–33, 51–54, 74–76). `hasNoHardwareMenuButton()` has **zero callers** across the repository.

5. **Samsung Galaxy Ace (`SAMSUNG_GT_S5830`) & Capacitive Button Backlights** — *obsolete hardware UI*
   - `DeviceType.java` (lines 34, 41–42, 78–80, `hasButtonLightsBug()`)
   - `fbreader/common/src/main/java/org/geometerplus/zlibrary/ui/android/aplicatii/romanesti_molitfelnic/library/ZLAndroidLibrary.java` (lines 48, 54, `DisableButtonLightsOption`)
   - `FBReaderMolitfelnic.java` (lines 601–603, 700–702, 942–953, `setButtonLight()` / `setButtonLightInternal()` using `attrs.buttonBrightness` + `@TargetApi(Build.VERSION_CODES.FROYO)`)
   - `PreferenceActivity.java` (line 293)
   - `disableButtonLights` nodes in **36 of 37** XML files under `fbreader/resources/src/main/assets/resources/application/`.

---

### B. Legacy Physical Input Hardware
- **Physical Trackball** — *100% dead*:
  - `fbreader/app/src/main/java/org/geometerplus/zlibrary/ui/android/aplicatii/romanesti_molitfelnic/view/ZLAndroidWidget.java` (lines 325–331, `onTrackballEvent()`)
  - `fbreader/common/src/main/java/org/geometerplus/zlibrary/core/view/ZLView.java` (line 75, `onTrackballRotated()`)
  - `fbreader/app/src/main/java/org/geometerplus/fbreader/fbreader/FBView.java` (lines 334–345, `onTrackballRotated()`)
- **DPad comment**: `ZLAndroidWidget.java` line 71 (`setFocusableInTouchMode(true)` for first DPad event after dialog close).

---

### C. Telephony / Cellular Radio Lookups
- `ZLAndroidLibrary.java` (lines 32, 137–162): `defaultLanguageCodes()` queries `TelephonyManager.getSimCountryIso()` / `getNetworkCountryIso()` (largely irrelevant on Wi-Fi-only tablets/desktops and with forced `ro_RO` locale).
- `fbreader/common/src/main/java/org/geometerplus/android/util/PackageUtil.java` (line 32): unused `import android.telephony.TelephonyManager;`.

---

### D. Obsolete Screen Densities, API Qualifiers & Manifest Attributes
- **120 dpi (`ldpi`) drawables**:
  - `fbreader/app/src/main/res/drawable-ldpi/` (`fbreader.png`, `fbreader_bw.png`)
  - `third-party/AmbilWarna/res/drawable-ldpi/` (4 PNGs)
  - `third-party/android-filechooser/code/res/drawable-ldpi*` (scheduled for deletion in `T20`)
- **Pre-`sw600dp` size qualifiers**:
  - `fbreader/app/src/main/res/layout-large/` (`book_popup.xml`, `book_popup_night.xml`)
  - `third-party/AmbilWarna/res/values-xlarge-land/dimen.xml`
- **Legacy Android 3.x/4.x style/version qualifiers**:
  - `fbreader/common/src/main/res/values-v11/styles.xml` (`Theme.Holo`)
  - `fbreader/common/src/main/res/values-v14/styles.xml` (`Theme.DeviceDefault`)
  - `third-party/SuperToasts/res/values-v19/` (scheduled for deletion in `T21`)
  - `third-party/android-filechooser/code/res/{drawable-*-v11,layout-v11,values-v11,values-v14}` (scheduled for deletion in `T20`)
- **Manifest attributes** (`fbreader/app/src/main/AndroidManifest.xml`):
  - Line 5: `android:installLocation="auto"` (legacy SD-card install hint)
  - Line 14: `<supports-screens android:smallScreens="true" android:normalScreens="true" android:largeScreens="true" android:xlargeScreens="true" android:anyDensity="true"/>` (redundant since API 9)

---

### E. Legacy Build Tooling, Commented ABI Flavors & Plugin Metadata
- **Legacy Ant build files** at repo root: `build.xml` (checks `libs/armeabi/lib*.so` and imports `${sdk.dir}/tools/ant/build.xml`), `ant.properties`, `project.properties`.
- **Commented-out legacy ABI flavors** in `fbreader/app/build.gradle` (lines 172–213: `arm`, `armv7a`, `arm64v8a`, `x86`, `x8664`, `mips`).
- **Legacy plugin metadata**: `fbreader/app/src/main/assets/default/plugins.xml` still declares `min-api="8"` and `min-api="9"` for external FBReader plugins (`bookshelf`, `tts_plus`, `pdf`, `djvu`, `cbr`, `calibre_server_integration`).
- **Frozen remote git branch**: `origin/nook` (can be archived/deleted separately if no longer needed for history).

---

## 3. What to KEEP (Do Not Delete by Mistake)

1. **`x86_64` ABI**: Keep alongside `arm64-v8a` for Android Studio emulators, Chromebooks, and desktop Android.
2. **Volume-key scrolling & basic keyboard/DPad bindings** (`fbreader/common/src/main/assets/default/keymap.xml`, `PreferenceActivity.java:610-654`): Volume-button page turning is still popular on phones; arrow/`ENTER` keys support external keyboards, Chromebooks, and accessibility switch access.
3. **`EncryptionMethod.KINDLE` & MOBI/AZW3 parser code**: That is **book format** support, not Kindle hardware support. Only remove it if you intentionally drop `.mobi`/`.azw3` reading.

---

## 4. Coverage Comparison Against Planned GitHub Issues (`#6`–`#33`)

### Already Covered by Open Issues
| Issue / Task | What Hardware/Legacy Cleanup It Already Covers |
| :---: | :--- |
| **#13 (`T08`)** | Replaces deprecated `FLAG_FULLSCREEN` / `SYSTEM_UI_FLAG_IMMERSIVE_STICKY` with native `WindowInsets` & `DisplayCutout` safe insets |
| **#24 (`T19`)** | Replaces static `DisplayMetrics` with live foldable `WindowMetrics`, upgrades `RGB_565` → `ARGB_8888`, hides orientation lock on `sw >= 600dp` |
| **#25 (`T20`)** | Deletes `eink/` (`Nook2Util`), 17 dead `SDK_INT < 36` branches, `AsyncTask` reflection, `tips/`, `:android-filechooser` (incl. its `v11`/`v14`/`ldpi` resources), `:drag-sort-listview`, `httpd/`, `network/`, `sync/`, all 6 legacy JARs |
| **#26 (`T21`)** | Retires `:SuperToasts` (incl. `values-v19`) and migrates `PreferenceActivity`/`ListActivity`/`TabHost`/`ProgressDialog` |

### Gaps NOT Explicitly Listed in Any GitHub Issue
These items can be folded into existing Epic 5 issues (`T20`/`T21`) or tracked as a dedicated cleanup task:

1. **Full `DeviceType` removal** (`#25 [T20]` only explicitly names `eink/` / `Nook2Util`):
   - Delete `DeviceType.java`, `EInkUtil.java`, `EInkOptions.java`, `Nook2Util.java`
   - Remove `if (DeviceType.Instance().isEInk())` in `PreferenceActivity.java:295`
   - Remove `KINDLE_FIRE_1ST_GENERATION` check in `FBReaderMolitfelnic.java:923`
   - Remove `keymap-nook.xml` and the Nook branch in `ZLKeyBindings.java:62`
   - Remove all 4 `hasStandardSearchDialog()` / `SearchDialogUtil` fallback branches (`FBReaderMolitfelnic`, `BookmarksActivity`, `LibraryActivity`, `RunSearchAction`)
2. **YotaPhone leftovers**:
   - Remove `FBReaderIntents.Action.SWITCH_YOTA_SCREEN` (`FBReaderIntents.java:51`)
   - Remove `<base screen="Yota" family="PT Sans" fontSize="10"/>` (`fbreader/app/src/main/assets/default/styles.xml:4`)
   - Remove `yota` / `yotaSwitchToBackScreen` / `yotaSwitchToFrontScreen` nodes across 36/37 locale XMLs
3. **Capacitive button-backlight option**:
   - Remove `DisableButtonLightsOption` (`ZLAndroidLibrary.java:48,54`), `setButtonLight()`/`@TargetApi(FROYO)` (`FBReaderMolitfelnic.java:601,700,942-953`), `PreferenceActivity.java:293`
   - Remove `disableButtonLights` and `eink` nodes across 36/37 locale XMLs
4. **Physical trackball input**:
   - Remove `onTrackballEvent()` (`ZLAndroidWidget.java:325-331`) and `onTrackballRotated()` (`ZLView.java:75`, `FBView.java:334`)
5. **Legacy resource qualifiers & manifest attributes**:
   - Delete `drawable-ldpi` (`:app`, `:AmbilWarna`), `layout-large` (`:app`), `values-xlarge-land` (`:AmbilWarna`), `values-v11` & `values-v14` (`:common`)
   - Remove `<supports-screens>` and `android:installLocation="auto"` in `fbreader/app/src/main/AndroidManifest.xml`
6. **Legacy Ant tooling, commented ABI flavors & plugin `min-api`**:
   - Delete `build.xml`, `ant.properties`, `project.properties`
   - Remove commented-out `arm`/`armv7a`/`arm64v8a`/`x86`/`x8664`/`mips` flavor blocks in `fbreader/app/build.gradle:172-213`
   - Clean `min-api="8"`/`"9"` in `fbreader/app/src/main/assets/default/plugins.xml` (or prune unused plugin entries)
7. **Telephony country lookup & unused import**:
   - Remove `TelephonyManager` lookup in `ZLAndroidLibrary.defaultLanguageCodes()` and unused import in `PackageUtil.java:32`

---

## 5. Suggested Placement in Existing Roadmap

- **`#25 [T20]` (Dead-Code Pruning)**: Fold in items **1, 2, 3, 4, 6, and 7** (full `DeviceType`, Nook, YotaPhone, button lights, trackball, Ant files, commented ABI flavors, `plugins.xml`, `TelephonyManager`, and the 36 locale XML blocks).
- **`#26 [T21]` (UI Framework Refresh)**: Fold in item **5** (`drawable-ldpi`, `layout-large`, `values-xlarge-land`, `values-v11`/`v14`, `<supports-screens>`, `installLocation`).
- **Standalone optional housekeeping**: Archive/delete frozen remote branch `origin/nook`.
