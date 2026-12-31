---
task_id: "T06"
title: "[T06] Harden Manifest Permissions, Exported Intent Filters, Ghost Services & Broadcast Scoping"
epic: "Epic 1: SDK 36+ P0 Runtime, UI & Security Fixes"
milestone: "Epic 1: SDK 36+ P0 Runtime & Security Fixes"
priority: "P0"
labels: ["priority:P0-blocker", "epic:1-sdk36", "area:ipc-manifest"]
findings: ["F-MAN-01", "F-MAN-04", "F-IPC-01", "F-IPC-02", "F-IPC-03"]
adrs: ["ADR-0004"]
blocked_by: ["T01", "T03"]
unblocks: ["T07", "T08"]
regime: "molitfelnic-pre-decoupling"
status: "TODO"
---

# [T06] Harden Manifest Permissions, Exported Intent Filters, Ghost Services & Broadcast Scoping

## 1. Big-Picture Project & Epic Context
- **Project**: `FBReader-Android-2` (`aplicatii.romanesti` fork) — enforcing our zero-permission privacy guarantee ([`PrivacyPolicy.md`](../../PrivacyPolicy.md), [ADR-0004](../adr/0004-zero-permission-offline-privacy-posture.md)) and Android 14–16+ (`SDK 36+`) component/IPC security rules across all 13+ Play Store apps and the future Clean OSS Core.
- **Epic 1 Role**: Resolves five P0 security, Play Store policy, and lifecycle defects in one cohesive pass across `AndroidManifest.xml`, `FBReaderMolitfelnic`, `LibraryService`, `SQLiteConfig`, and `ApiServerImplementation`.

## 2. Mandatory Guardrails & Context to Read First
- **Read First**:
  - [`AGENTS.md`](../../AGENTS.md)
  - [`docs/adr/0004-zero-permission-offline-privacy-posture.md`](../adr/0004-zero-permission-offline-privacy-posture.md)
  - [`docs/AUDIT_FINDINGS.md`](../AUDIT_FINDINGS.md) (`F-MAN-01`, `F-MAN-04`, `F-IPC-01`, `F-IPC-02`, `F-IPC-03`)
- **Strict Secrets Rule**: **NEVER** read `local.properties`, `local.properties.*`, `*.keystore`, or `*.jks`.
- **White-Label Regime (`molitfelnic` Pre-Decoupling)**: Preserve `FBReaderMolitfelnic` class name, `FBReaderIntents.DEFAULT_PACKAGE`, and `android.mfbreadermolitfelnic.action.*` tokens on surviving internal actions so `molitfelnic_to_any_app.sh` continues working without modification.

## 3. Detailed Implementation Specification

1. **Drop Unused `POST_NOTIFICATIONS` Permission (`F-MAN-01`)**:
   - Remove `<uses-permission android:name="android.permission.POST_NOTIFICATIONS" />` from [`fbreader/app/src/main/AndroidManifest.xml`](../../fbreader/app/src/main/AndroidManifest.xml) (line 15).
   - Remove `--allow-legacy-post-notifications` tolerance from default runs of `scripts/verify_release_contracts.sh` — the merged APK must now have **zero dangerous or network permissions**!
2. **Close Exported `fbreader-action://` Vulnerability (`F-MAN-04`)**:
   - In [`fbreader/app/src/main/AndroidManifest.xml`](../../fbreader/app/src/main/AndroidManifest.xml) (lines 86–90): remove the `<intent-filter>` declaring `<data android:scheme="fbreader-action"/>` on exported `FBReaderMolitfelnic`.
   - In [`FBReaderMolitfelnic.java`](../../fbreader/app/src/main/java/org/geometerplus/android/fbreader/FBReaderMolitfelnic.java) (`onNewIntent`, lines 417–420): verify no internal in-app caller triggers `fbreader-action://` via external implicit `Intent` (search repo for `fbreader-action` via `studio_grep` first; if any internal popup/HTML link uses it in-process, dispatch directly in Java without exposing an exported manifest intent filter).
3. **Eliminate Ghost `DataService` & `SyncService` Lifecycle Calls (`F-IPC-01`)**:
   - Both `DataService` (`AndroidManifest.xml:409`) and `SyncService` (`AndroidManifest.xml:193-200`) are commented out in `AndroidManifest.xml`:
     - In [`FBReaderMolitfelnic.java`](../../fbreader/app/src/main/java/org/geometerplus/android/fbreader/FBReaderMolitfelnic.java): remove `DataConnection` (`line 96`), `bindService(new Intent(this, DataService.class)...)` (`line 210`), `unbindService(DataConnection)` (`line 719`), and remove `SyncOperations.enableSync(...)` / `SyncOperations.quickSync(...)` calls (`lines 592, 684`).
     - In [`LibraryService.java`](../../fbreader/app/src/main/java/org/geometerplus/android/fbreader/libraryService/LibraryService.java): remove `DataConnection` `bindService` / `unbindService` calls (`lines 448, 457`) and return `""` (or `null`) safely in `getCoverUrl` without binding `DataService`.
4. **Fix Dynamic Receiver Export Flags (`F-IPC-02`)**:
   - In [`FBReaderMolitfelnic.java`](../../fbreader/app/src/main/java/org/geometerplus/android/fbreader/FBReaderMolitfelnic.java):
     - Remove `mySyncUpdateReceiver` registration/unregistration (`line 626`, currently mis-registered with `RECEIVER_EXPORTED`!) or change to `Context.RECEIVER_NOT_EXPORTED`.
     - Change `myBatteryInfoReceiver` (`Intent.ACTION_BATTERY_CHANGED`, `line 617`) to `Context.RECEIVER_NOT_EXPORTED` (Android 14+ delivers system sticky `ACTION_BATTERY_CHANGED` cleanly to `RECEIVER_NOT_EXPORTED` receivers).
5. **Scope Global Implicit Broadcasts to `DEFAULT_PACKAGE` (`F-IPC-03`)**:
   - In [`SQLiteConfig.java`](../../fbreader/app/src/main/java/org/geometerplus/android/fbreader/config/SQLiteConfig.java) (`sendChangeEvent`, line 165): add `.setPackage(FBReaderIntents.DEFAULT_PACKAGE)` to `new Intent(FBReaderIntents.Event.CONFIG_OPTION_CHANGE)`.
   - In [`ApiServerImplementation.java`](../../fbreader/app/src/main/java/org/geometerplus/android/fbreader/api/ApiServerImplementation.java) (`sendEvent`, line 43): add `.setPackage(FBReaderIntents.DEFAULT_PACKAGE)` to `new Intent(FBReaderIntents.Action.API_CALLBACK)`.

## 4. Mandatory Automated Tests & Verification Gate
1. **Write `IpcAndManifestSecurityTest`** (`fbreader/app/src/test/java/org/geometerplus/android/fbreader/IpcAndManifestSecurityTest.java`, Robolectric):
   - Test `SQLiteConfig.setValue(...)` and assert via `ShadowApplication.getBroadcastIntents()` that `CONFIG_OPTION_CHANGE` carries `intent.getPackage().equals(FBReaderIntents.DEFAULT_PACKAGE)`.
   - Test `ApiServerImplementation.sendEvent(...)` and assert `API_CALLBACK` carries `intent.getPackage().equals(FBReaderIntents.DEFAULT_PACKAGE)`.
   - Launch `FBReaderMolitfelnic` under Robolectric and assert `ShadowApplication.getBoundServiceConnections()` does **not** attempt to bind `DataService` and `getNextStartedService()` does **not** start `SyncService`.
2. **Execute Full Verification & Zero-Permission Binary Contract Gate**:
   - `analyze_file` on all modified files.
   - `./gradlew testFatDebugUnitTest :app:lintFatDebug :app:assembleFatDebug`
   - `./scripts/verify_release_contracts.sh Molitfelnic fbreader/app/build/outputs/apk/fat/debug/app-fat-debug.apk` *(strict zero-forbidden-permissions check — NO `--allow-legacy-post-notifications`!)*

## 5. Definition of Done
- [ ] Merged APK requests **zero** forbidden permissions (`POST_NOTIFICATIONS` absent) and exposes no `fbreader-action://` intent filter.
- [ ] All internal broadcasts set `.setPackage(FBReaderIntents.DEFAULT_PACKAGE)`, all dynamic receivers use `RECEIVER_NOT_EXPORTED`, and ghost `DataService`/`SyncService` calls are gone.
- [ ] All unit tests, lint, and strict binary contract checks pass.
- [ ] Task marked `DONE` in `docs/tasks/T06-ipc-manifest-and-ghost-service-hardening.md` and `docs/tasks/README.md`.
