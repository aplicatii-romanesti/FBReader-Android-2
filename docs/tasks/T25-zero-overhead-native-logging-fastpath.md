---
task_id: "T25"
title: "[T25] Eliminate Zero-Output ZLLogger & JniEnvelope Allocation Overhead in Native Parsing"
epic: "Epic 6: Zero-Bloat Observability, Symbols & Crash Diagnostics"
milestone: "Epic 6: Observability, Symbols & Crash Diagnostics"
priority: "P1"
labels: ["priority:P1-high", "epic:6-observability", "area:native-jni", "area:observability"]
findings: ["F-OBS-02"]
adrs: ["ADR-0008", "ADR-0009"]
blocked_by: ["T02", "T03"]
unblocks: []
regime: "molitfelnic-pre-decoupling"
status: "TODO"
---

# [T25] Eliminate Zero-Output `ZLLogger` & `JniEnvelope` Allocation Overhead in Native Parsing

## 1. Big-Picture Project & Epic Context
- **Project**: `FBReader-Android-2` (`aplicatii.romanesti` fork) — keeping EPUB/FB2/MOBI/DOC native parsing fast with zero wasted allocations on every page load.
- **Epic 6 Role**: Eliminates **hidden CPU and heap allocation overhead** discovered during the 2027-01-02 debugging audit in `libNativeFormats-v4.so`. Coordinates cleanly with [`T11`](T11-jni-utf16-strings-and-ref-lifecycle.md) (which also touches `JniEnvelope.cpp` for `env->ExceptionCheck()`).
- **Verified Root Causes (`F-OBS-02`)**:
  1. [`fbreader/text-formats/src/main/jni/NativeFormats/android/JniEnvelope.cpp`](../../fbreader/text-formats/src/main/jni/NativeFormats/android/JniEnvelope.cpp) (`lines 70, 115-237`) has `//ZLLogger::Instance().registerClass(JNI_LOGGER_CLASS);` commented out — **so zero logs are emitted** — yet every JNI wrapper (`ObjectField::value`, `VoidMethod::call`, `IntMethod::call`, `LongMethod::call`, `BooleanMethod::call`, `StringMethod::call`, `ObjectMethod::call`, `ObjectArrayMethod::call`, `StaticObjectMethod::call`) unconditionally allocates and concatenates **two** `std::string`s (`"calling ... " + myName` and `"finished ... " + myName`) and performs a non-inlined call into `ZLLogger::println(...)`!
  2. [`fbreader/text-formats/src/main/jni/NativeFormats/android/zlibrary/core/logger/ZLLogger.cpp`](../../fbreader/text-formats/src/main/jni/NativeFormats/android/zlibrary/core/logger/ZLLogger.cpp) (`lines 24-34`) unconditionally **copies** `std::string m = message;` and scans the entire string for `'%'` characters **before** checking `myRegisteredClasses.find(className) != myRegisteredClasses.end()`!
  3. [`fbreader/text-formats/src/main/jni/NativeFormats/common/fbreader/formats/css/StyleSheetParser.cpp`](../../fbreader/text-formats/src/main/jni/NativeFormats/common/fbreader/formats/css/StyleSheetParser.cpp) (`line 36`) unconditionally calls `ZLLogger::Instance().registerClass("CSS-SELECTOR");`, even though zero active log statements use `"CSS-SELECTOR"`.
  4. Similar unconditional `std::string` concatenations sit at disabled call sites in `StyleSheetParser.cpp` (`CSS-IMPORT`, `FONT`), `XHTMLReader.cpp` (`CSS`, `FONT`), `OEBPlugin.cpp` (`epub`), `OEBMetaInfoReader.cpp` (`epub`), and `Doc*` (`DocPlugin`).

## 2. Mandatory Guardrails & Context to Read First
- **Read First**:
  - [`AGENTS.md`](../../AGENTS.md)
  - [`docs/AUDIT_FINDINGS.md`](../AUDIT_FINDINGS.md) (`F-OBS-02`)
  - [`docs/tasks/T11-jni-utf16-strings-and-ref-lifecycle.md`](T11-jni-utf16-strings-and-ref-lifecycle.md) (avoid merge conflicts if running concurrently with `T11`)
  - `ZLLogger.h`, `common/.../ZLLogger.cpp`, `android/.../ZLLogger.cpp`, `JniEnvelope.cpp`, `StyleSheetParser.cpp`
- **Strict Secrets Rule**: **NEVER** read `local.properties`, `local.properties.*`, `*.keystore`, or `*.jks`.
- **No Unnecessary Logging**: Keep all diagnostic `ZLLogger` tags disabled by default in release builds; only make disabled logging **zero-cost** and preserve the ability to opt-in at compile time or via `registerClass(...)` during local native debugging.

## 3. Detailed Implementation Specification
1. **Check Registration First in [`ZLLogger.cpp`](../../fbreader/text-formats/src/main/jni/NativeFormats/android/zlibrary/core/logger/ZLLogger.cpp) & Expose Fast `isEnabled()`**:
   - Move the `className != DEFAULT_CLASS && myRegisteredClasses.find(className) == myRegisteredClasses.end()` early-return **to line 1** of `ZLLogger::println(...)` — before copying `message` or scanning for `'%'`!
   - Also note: `__android_log_print(ANDROID_LOG_WARN, tag, "%s", message.c_str())` **already** passes `message` as a `%s` argument, so the `%` -> `%%` escaping loop is completely unnecessary (it only doubles literal `%` characters in log output!). Remove the copy + `%` escaping loop entirely.
   - Add `bool ZLLogger::isRegistered(const std::string &className) const` (or an inline fast-path `if (myRegisteredClasses.empty()) return;` so when zero classes are registered, even hash/set lookup is skipped!).
2. **Eliminate Disabled `std::string` Concatenations in [`JniEnvelope.cpp`](../../fbreader/text-formats/src/main/jni/NativeFormats/android/JniEnvelope.cpp)**:
   - Wrap the `"calling ... " + myName` / `"finished ... " + myName` log calls in a `#ifdef ENABLE_FBREADER_JNI_LOGGING` macro (default off), or guard with `if (ZLLogger::Instance().isRegistered(JNI_LOGGER_CLASS))` so release builds execute zero string allocations per JNI call.
3. **Clean Up Dead Registration & Remaining Hot-Path String Builds**:
   - Remove unconditional `ZLLogger::Instance().registerClass("CSS-SELECTOR");` from `StyleSheetParser.cpp:36` (making `myRegisteredClasses` empty by default in production!).
   - Guard remaining `ZLLogger::Instance().println(...)` call sites that perform heap string concatenation (especially `XHTMLReader.cpp`, `OEBPlugin.cpp`, `OEBMetaInfoReader.cpp`, `StyleSheetParser.cpp`) with a tiny helper macro (e.g., `ZLLOG(className, expr)`) that checks `isRegistered(className)` before evaluating `expr`.

## 4. Mandatory Automated Tests & Verification Gate
1. **Verify Clean Native Compilation & Existing Tests**:
   - `./gradlew :text-formats:assembleDebug :text-formats:assembleRelease` (zero new compiler warnings on `ZLLogger`, `JniEnvelope`, `StyleSheetParser`, `XHTMLReader`, `OEBPlugin`).
   - Run `:util:testDebugUnitTest :common:testDebugUnitTest :app:testFatDebugUnitTest :app:assembleFatDebug`.
   - `bash scripts/verify_release_contracts.sh Molitfelnic fbreader/app/build/outputs/apk/fat/debug/app-fat-debug.apk --check-repo-hygiene`
2. **Static Regression Check**:
   - Confirm `grep -n "registerClass(" fbreader/text-formats/src/main/jni/NativeFormats -r` shows zero uncommented registrations in production paths.
   - Confirm `ZLLogger.cpp` no longer contains the redundant `%` -> `%%` replacement loop or pre-check `std::string` copy.

## 5. Definition of Done
- [ ] `ZLLogger::println` returns immediately when unregistered (with fast `empty()` check) and drops the redundant `%` escaping copy.
- [ ] `JniEnvelope.cpp` incurs zero `std::string` allocations per JNI call when disabled.
- [ ] Dead `registerClass("CSS-SELECTOR")` removed from `StyleSheetParser.cpp`.
- [ ] All native builds, unit tests, and binary contract checks pass.
- [ ] Task marked `DONE` in `docs/tasks/T25-zero-overhead-native-logging-fastpath.md` and `docs/tasks/README.md`.
