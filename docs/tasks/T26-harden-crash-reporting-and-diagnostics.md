---
task_id: "T26"
title: "[T26] Harden Crash Reporting Pipeline, Multi-Process Handler & Zero-Permission Diagnostic Context"
epic: "Epic 6: Zero-Bloat Observability, Symbols & Crash Diagnostics"
milestone: "Epic 6: Observability, Symbols & Crash Diagnostics"
priority: "P1"
labels: ["priority:P1-high", "epic:6-observability", "area:ipc-manifest", "area:observability"]
findings: ["F-OBS-03", "F-OBS-05"]
adrs: ["ADR-0004", "ADR-0007", "ADR-0009"]
blocked_by: ["T01", "T03"]
unblocks: []
regime: "molitfelnic-pre-decoupling"
status: "TODO"
---

# [T26] Harden Crash Reporting Pipeline, Multi-Process Handler & Zero-Permission Diagnostic Context

## 1. Big-Picture Project & Epic Context
- **Project**: `FBReader-Android-2` (`aplicatii.romanesti` fork) — reliable troubleshooting of user crash reports while preserving the **zero-permission offline privacy posture** ([`ADR-0004`](../adr/0004-zero-permission-offline-privacy-posture.md)).
- **Epic 6 Role**: Fixes 4 verified blind spots in the crash-reporting pipeline discovered during the 2027-01-02 audit, and documents the `INTERNET` permission analysis & decision.
- **Coordinates With**:
  - [`T14`](T14-declarative-brand-config-and-dynamic-authority.md) — `T14` moves `aplicatii.romanesti@gmail.com` into `brand_config.xml` (`crash_report_email`); use dynamic app label (`getApplicationInfo().loadLabel(getPackageManager())`) rather than hardcoding `"FBReader"` or `"Molitfelnic"`.
  - [`T18`](T18-consolidate-multiprocess-and-sync-config.md) — retains `android:process=":crash"` on `BugReportActivity`, `FixBooksDirectoryActivity`, and `MissingNativeLibraryActivity`.

### 1.1. Design Decision: Should We Re-Enable `INTERNET` for Automated Crash Reporting? (`F-OBS-05`)
- **Will users see a permission popup on install/upgrade if `INTERNET` is re-enabled?**
  - **No.** Since Android 6.0 (API 23, and still true on Android 16 / SDK 36+), `android.permission.INTERNET` is a **`normal`** protection-level permission. Android auto-grants it silently with **no runtime popup and no Play Store upgrade approval prompt**.
- **However, what *does* change if `INTERNET` is re-enabled?**
  1. **Play Store listing & Policy disclosures**: "Network access" reappears under app permissions on Google Play. Any third-party crash SDK (Firebase Crashlytics / Sentry / ACRA) requires updating the **Google Play Data Safety form** (Crash logs, Diagnostics, App/Device IDs) and [`PrivacyPolicy.md`](../../PrivacyPolicy.md), which currently commits to *zero analytics, zero tracking, and zero network access* (`ADR-0004`).
  2. **Contract & Bloat**: `docs/play_store_contracts.json` and `scripts/verify_release_contracts.sh` explicitly forbid `INTERNET` on white-label builds. Commercial crash SDKs also add ~0.5–2+ MB of APK/DEX bloat and startup initialization overhead.
- **Recommended Posture (Implemented by `T26`, zero permission change)**:
  - Keep `INTERNET` **disabled** (`ADR-0004` preserved).
  - Rely on **two complementary zero-permission channels**:
    1. **Play Console Android Vitals** (built into Google Play Services — requires **zero** `INTERNET` permission in our app) for automatic aggregate Java crashes, native C++ tombstones (symbolicated with `T24`'s `FULL` DWARF symbols), and ANRs.
    2. **Hardened, user-initiated local crash & exit reports** (this task): full stack trace + device/OS/ABI/process/thread metadata + `ApplicationExitInfo` (API 30+, **zero permissions**) + safe email/share/copy-to-clipboard fallback so **any user claim** can be analyzed even if the user lacks an email client.
  - *(Future Option)*: Only if Play Vitals + user-sent reports prove insufficient, propose a **separate ADR amendment** to `ADR-0004` evaluating a strictly opt-in, tiny stdlib `HttpURLConnection` crash-report POST (no heavy SDK).

## 2. Mandatory Guardrails & Context to Read First
- **Read First**:
  - [`AGENTS.md`](../../AGENTS.md)
  - [`docs/AUDIT_FINDINGS.md`](../AUDIT_FINDINGS.md) (`F-OBS-03`, `F-OBS-05`)
  - [`docs/adr/0004-zero-permission-offline-privacy-posture.md`](../adr/0004-zero-permission-offline-privacy-posture.md)
  - [`docs/adr/0007-multi-process-consolidation.md`](../adr/0007-multi-process-consolidation.md)
  - [`UncaughtExceptionHandler.java`](../../fbreader/common/src/main/java/org/geometerplus/zlibrary/ui/android/aplicatii/romanesti_molitfelnic/library/UncaughtExceptionHandler.java)
  - [`BugReportActivity.java`](../../fbreader/common/src/main/java/org/geometerplus/zlibrary/ui/android/aplicatii/romanesti_molitfelnic/error/BugReportActivity.java)
  - [`BookReadingErrorActivity.java`](../../fbreader/app/src/main/java/org/geometerplus/android/fbreader/error/BookReadingErrorActivity.java)
  - [`MissingNativeLibraryActivity.java`](../../fbreader/app/src/main/java/org/geometerplus/android/fbreader/crash/MissingNativeLibraryActivity.java)
  - [`FixBooksDirectoryActivity.java`](../../fbreader/app/src/main/java/org/geometerplus/android/fbreader/crash/FixBooksDirectoryActivity.java)
  - [`ZLAndroidApplication.java`](../../fbreader/common/src/main/java/org/geometerplus/zlibrary/ui/android/aplicatii/romanesti_molitfelnic/library/ZLAndroidApplication.java)
- **Strict Secrets Rule**: **NEVER** read `local.properties`, `local.properties.*`, `*.keystore`, or `*.jks`.
- **White-Label Token Safety**: Do **not** rename `romanesti_molitfelnic`, `FBReaderMolitfelnic`, or `BugReportActivity` paths/packages here (`T15` handles renaming). Do **not** add `INTERNET` or any new manifest permission.

## 3. Detailed Implementation Specification
1. **Install `UncaughtExceptionHandler` in `ZLAndroidApplication.onCreate()`**:
   - Register `Thread.setDefaultUncaughtExceptionHandler(new UncaughtExceptionHandler(this))` in `ZLAndroidApplication.onCreate()` so crashes inside `:libraryService`, `:configService`, `Application.onCreate()`, and background threads before any Activity starts are captured (avoid overwriting with a duplicate handler on every Activity; guard against running recursively inside the `:crash` process).
   - Replace `System.err.println(stackTrace);` in `UncaughtExceptionHandler.java:43` with `Log.e("FBReaderCrash", "Uncaught exception on thread " + thread.getName(), exception);`.
   - When launching `BugReportActivity` / `CRASH` intent from a non-`Activity` `Application` context, add `Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK`.
2. **Preserve `STACKTRACE` & Metadata Across All `CRASH` Routes**:
   - Attach `STACKTRACE` (plus thread name, process name via `Application.getProcessName()`, and UTC timestamp) to **every** `Action.CRASH` intent — not only the `ActivityNotFoundException` fallback!
   - Update `MissingNativeLibraryActivity` and `FixBooksDirectoryActivity` so users can also tap a button to inspect/send the diagnostic report (reusing `BugReportActivity` or a shared helper) when `STACKTRACE` is present.
3. **Enrich `BugReportActivity` & `BookReadingErrorActivity` + Guard `ACTION_SEND`**:
   - Extract a small helper `CrashReportFormatter` (in `:common`'s `error` package) emitting:
     - App label (`getApplicationInfo().loadLabel(getPackageManager())`), package name, version name & `versionCode`
     - `Build.MANUFACTURER`, `Build.MODEL`, `Build.DEVICE`, `Build.PRODUCT`
     - `Build.VERSION.RELEASE`, `Build.VERSION.SDK_INT`
     - `Build.SUPPORTED_ABIS` (`Arrays.toString(...)`)
     - Process name (`Application.getProcessName()`), thread name, UTC ISO-8601 timestamp
     - Full stack trace
   - Fix typo `"has been crached"` -> `"has crashed"` and replace hardcoded `"FBReader"` with dynamic app label in `BugReportActivity.java`.
   - Use `CrashReportFormatter` in `BookReadingErrorActivity.java` as well (currently sends raw `STACKTRACE` with zero device/version/ABI metadata in the body!).
   - Wrap `startActivity(sendIntent)` in `try / catch (ActivityNotFoundException)`: fall back to `Intent.ACTION_SEND` with `text/plain` (`Intent.createChooser(...)`), and if no share target exists either, copy the report to `ClipboardManager` and show a `Toast` telling the user it was copied.
4. **Zero-Permission Historical Crash Access (`ApplicationExitInfo`, API 30+)**:
   - Persist the most recent formatted crash text to `new File(context.getFilesDir(), "last_crash_report.txt")` (overwrite, capped e.g. at 64 KB — zero bloat, zero permissions) inside `UncaughtExceptionHandler` before terminating.
   - Add a small helper `CrashReportHistory` that reads `last_crash_report.txt` AND queries `ActivityManager.getHistoricalProcessExitReasons(pkg, 0, 5)` (works on `minSdk = 36`, captures native crashes/ANRs/OOM/LMK with zero permissions!) so a future About/Diagnostics button (or support request) can share recent exits on demand.
   - *(Note: `minSdk = 36` already guarantees `Application.getProcessName()` and `getHistoricalProcessExitReasons()` are always available without SDK guards.)*

## 4. Mandatory Automated Tests & Verification Gate
1. **Write `CrashReportingTest.java` (`fbreader/app/src/test/java/org/geometerplus/android/fbreader/error/CrashReportingTest.java`)**:
   - Verify `CrashReportFormatter` includes app label, package name, `versionName`/`versionCode`, `SDK_INT`, `SUPPORTED_ABIS`, process name, thread name, timestamp, and stack trace (and never contains `"crached"` or hardcoded `"FBReader"` when app label differs).
   - Verify `BugReportActivity` and `BookReadingErrorActivity` handle `ActivityNotFoundException` cleanly without crashing (Robolectric) and fall back to chooser / clipboard.
   - Verify `UncaughtExceptionHandler` attaches `STACKTRACE` even for `UnsatisfiedLinkError` / `ExceptionInInitializerError` / `CachedCharStorageException` intents and adds `FLAG_ACTIVITY_NEW_TASK` when given an `Application` context.
   - Verify `last_crash_report.txt` write respects size cap (64 KB).
2. **Execute Verification Suite**:
   - `analyze_file` on all modified/added Java files.
   - `./gradlew :util:testDebugUnitTest :common:testDebugUnitTest :app:testFatDebugUnitTest :app:lintFatDebug :app:assembleFatDebug`
   - `bash scripts/verify_release_contracts.sh Molitfelnic fbreader/app/build/outputs/apk/fat/debug/app-fat-debug.apk --check-repo-hygiene` (confirms **zero** `INTERNET` or other forbidden permissions added!).

## 5. Definition of Done
- [ ] `UncaughtExceptionHandler` registered in `ZLAndroidApplication.onCreate()` (skipped inside `:crash`) and logs via `Log.e`.
- [ ] `STACKTRACE` & metadata passed on all `Action.CRASH` routes including `FixBooksDirectoryActivity` and `MissingNativeLibraryActivity`.
- [ ] `BugReportActivity` and `BookReadingErrorActivity` use `CrashReportFormatter` and safely handle missing email clients.
- [ ] Bounded `last_crash_report.txt` + `ApplicationExitInfo` helper implemented with zero new permissions.
- [ ] `INTERNET` decision (`ADR-0004` preserved) documented and enforced by `verify_release_contracts.sh`.
- [ ] All unit tests, lint, and binary contract checks pass.
- [ ] Task marked `DONE` in `docs/tasks/T26-harden-crash-reporting-and-diagnostics.md` and `docs/tasks/README.md`.
