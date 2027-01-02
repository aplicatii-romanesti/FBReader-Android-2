---
task_id: "T07"
title: "[T07] Implement Android 16+ Predictive Back Across Reader & Library Subtrees"
epic: "Epic 1: SDK 36+ P0 Runtime, UI & Security Fixes"
milestone: "Epic 1: SDK 36+ P0 Runtime & Security Fixes"
priority: "P0"
labels: ["priority:P0-blocker", "epic:1-sdk36", "area:sdk36-ui"]
findings: ["F-SDK-01"]
adrs: ["ADR-0005"]
blocked_by: ["T06"]
unblocks: ["T08", "T14"]
regime: "molitfelnic-pre-decoupling"
status: "DONE"
---

# [T07] Implement Android 16+ Predictive Back Across Reader & Library Subtrees

## 1. Big-Picture Project & Epic Context
- **Project**: `FBReader-Android-2` (`aplicatii.romanesti` fork) — targeting Android 16+ (`minSdk = 36`, `targetSdk = 36+`).
- **Epic 1 Role**: On `targetSdk >= 36`, Android enables Predictive Back by default and **stops dispatching `KeyEvent.KEYCODE_BACK` (`onKeyDown` / `onKeyUp`) and `Activity.onBackPressed()`** (`F-SDK-01`). Because FBReader's entire back-navigation stack was built in 2011 around `onKeyDown(KEYCODE_BACK)`, swiping Back on Android 16+ currently breaks:
  1. **`LibraryActivity` (`TreeActivity.java:105-123`)**: Swiping Back inside a subfolder (`Slujbe/`, `Biblia/`, `Acatiste/`) immediately closes `LibraryActivity` instead of navigating up to the parent folder (`myHistory`).
  2. **`FBReaderMolitfelnic` (`FBReaderMolitfelnic.java:935-942`, `ZLAndroidWidget.java:460-505`, `ShowCancelMenuAction.java:37-59`)**: Swiping Back fails to close open `PopupPanel`s (`NavigationPopup`, `TextSearchPopup`, `SelectionPopup`), fails to return from footnote/TOC hyperlink jumps (`Reader.jumpBack()`), and bypasses `CancelActivity` (*"Caută o altă carte"* / previous book).

## 2. Mandatory Guardrails & Context to Read First
- **Read First**:
  - [`AGENTS.md`](../../AGENTS.md)
  - [`docs/adr/0005-minimum-sdk-36-and-64bit-abi-baseline.md`](../adr/0005-minimum-sdk-36-and-64bit-abi-baseline.md)
  - [`docs/AUDIT_FINDINGS.md`](../AUDIT_FINDINGS.md) (`F-SDK-01`)
  - [`TreeActivity.java`](../../fbreader/app/src/main/java/org/geometerplus/android/fbreader/tree/TreeActivity.java), [`FBReaderMolitfelnic.java`](../../fbreader/app/src/main/java/org/geometerplus/android/fbreader/FBReaderMolitfelnic.java), [`ShowCancelMenuAction.java`](../../fbreader/app/src/main/java/org/geometerplus/android/fbreader/ShowCancelMenuAction.java), [`CancelMenuHelper.java`](../../fbreader/app/src/main/java/org/geometerplus/fbreader/fbreader/options/CancelMenuHelper.java)
- **Strict Secrets Rule**: **NEVER** read `local.properties`, `local.properties.*`, `*.keystore`, or `*.jks`.
- **Critical Predictive Back UX Principle**: Do **NOT** register an always-enabled `OnBackInvokedCallback` unconditionally! Under Android 16 Predictive Back, registering a `PRIORITY_DEFAULT` callback tells the OS *"the app will consume Back internally, do NOT show the system back-to-home / previous-activity preview animation"*. You **MUST** dynamically register/unregister (or toggle) the callback whenever internal back-stack state changes so root-level swipes animate natively!

## 3. Detailed Implementation Specification

Because `minSdk = 36` (locked in `T03`), platform `Activity.getOnBackInvokedDispatcher()` (`android.window.OnBackInvokedDispatcher` / `OnBackInvokedCallback`, available since API 33) works natively on all activities (including `ListActivity` subclasses before `T21` migrates them to `AppCompatActivity`!). Also set `android:enableOnBackInvokedCallback="true"` explicitly on `<application>` in `fbreader/app/src/main/AndroidManifest.xml` for clarity.

1. **`TreeActivity` (`LibraryActivity`) Dynamic Back Stack (`TreeActivity.java:45-165`)**:
   - Create an `OnBackInvokedCallback` field that pops `myHistory` and calls `openTreeInternal(...)` (extracting the existing `KEYCODE_BACK` logic from `onKeyDown:105-120` into a shared `navigateUpInTree()` method).
   - Add `updateBackInvokedCallbackState()` called at the end of `onCreate`, `onNewIntent`, `openTreeInternal`, `clearHistory`, and `onDestroy`:
     - Register `OnBackInvokedCallback` (`PRIORITY_DEFAULT`) **if and only if** `!myHistory.isEmpty()`.
     - Unregister it immediately when `myHistory.isEmpty()`, so swiping Back at the root of `LibraryActivity` lets Android animate cleanly back to `FBReaderMolitfelnic`.

2. **`FBReaderMolitfelnic` Dynamic Reader Back Stack (`FBReaderMolitfelnic.java`, `PopupPanel.java`, `ShowCancelMenuAction.java`)**:
   - Determine when `FBReaderMolitfelnic` has internal back work to consume (`shouldInterceptBack()`):
     1. `myFBReaderApp != null && myFBReaderApp.getActivePopup() != null` -> on Back callback, call `myFBReaderApp.hideActivePopup()`! (Fixes popup dismissal on swipe-Back).
     2. `myFBReaderApp != null && myFBReaderApp.canJumpBack()` (check/expose non-mutating `canJumpBack()` on `FBReaderApp` mirroring `jumpBack()`'s `ZLTextWordCursor` undo stack check!) -> on Back callback, call `myFBReaderApp.jumpBack()`.
     3. Configured `ZLKeyBindings` Back key action (`<Back>`):
        - If user mapped `<Back>` to `ActionCode.SHOW_CANCEL_MENU` (default) and `new CancelMenuHelper().getActionsList(getCollection()).size() > 1`, register callback to open `CancelActivity`.
        - If `getActionsList(...).size() <= 1` (only `"Close"` action) and no popup / `canJumpBack()`, **unregister** the callback so Android 16's Predictive Back-to-Home animation plays natively and exits cleanly!
   - Refresh `updateBackInvokedCallbackState()` whenever:
     - A `PopupPanel` shows or hides (`showPanel` / `hidePanel` / `hideActivePopup`),
     - A hyperlink/TOC jump pushes onto the reader position stack or `jumpBack()` pops it,
     - `onResume()` / `BookCollectionShadow` finishes connecting, and unregister in `onDestroy()`.

3. **Clean Up Obsolete Long-Press Back Preference (`PreferenceActivity.java:740-752`)**:
   - Remove or hide `backKeyLongPressAction` in `PreferenceActivity.java` (Android gesture navigation has no long-press Back gesture).

4. **Keep Hardware Keyboard `KEYCODE_ESCAPE` / Physical Key Fallback Clean**:
   - Ensure physical external keyboard `Escape` / `Back` keys never double-fire alongside `OnBackInvokedCallback`.

## 4. Mandatory Automated Tests & Verification Gate
1. **Write Unit & Instrumented Predictive Back Tests**:
   - **Unit Test (`TreeActivityBackNavigationTest.java` & `ReaderBackStackStateTest.java`)**:
     - Verify `TreeActivity` history push registers interception, `navigateUpInTree()` pops to parent tree without finishing Activity, and reaching empty `myHistory` unregisters interception.
     - Verify `FBReaderApp` popup active -> `hideActivePopup()` priority order -> `canJumpBack()` -> `CancelMenuHelper` multi-action vs single-action passthrough.
   - **Connected Emulator Test (`PredictiveBackNavigationAndroidTest.java` in `fbreader/app/src/androidTest/...`)** *(if emulator/device connected)*:
     - Dispatch system back via `UiDevice` / `Instrumentation` inside a `LibraryActivity` subtree and inside `FBReaderMolitfelnic` with `TextSearchPopup` open, asserting in-screen pop/dismiss rather than unexpected Activity exit.
2. **Execute Verification Suite**:
   - `analyze_file` on all modified Java/XML files.
   - `./gradlew testFatDebugUnitTest :app:lintFatDebug :app:assembleFatDebug`
   - `./scripts/verify_release_contracts.sh Molitfelnic fbreader/app/build/outputs/apk/fat/debug/app-fat-debug.apk`

## 5. Definition of Done
- [x] Swiping Back in `LibraryActivity` subfolders pops to parent folder and exits cleanly with predictive back animation at root.
- [x] Swiping Back in `FBReaderMolitfelnic` dismisses open popups first, jumps back from internal footnote/TOC links second, shows `CancelActivity` when multiple cancel options exist, and exits natively otherwise.
- [x] All unit tests, lint, and binary contract checks pass.
- [x] Task marked `DONE` in `docs/tasks/T07-sdk36-predictive-back-navigation.md` and `docs/tasks/README.md`.
