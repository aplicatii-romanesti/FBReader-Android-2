---
task_id: "T13"
title: "[T13] Sync proguard.cfg with AndroidUtil.cpp JNI Contracts & Enable R8 Shrinking"
epic: "Epic 2: Native C++/JNI Hardening & R8 Shrinking"
milestone: "Epic 2: Native C++/JNI Security & R8"
priority: "P1"
labels: ["priority:P1-high", "epic:2-native-r8", "area:build", "area:native-jni"]
findings: ["F-BLD-03"]
adrs: ["ADR-0008"]
blocked_by: ["T09", "T10", "T11", "T12"]
unblocks: ["T14"]
regime: "molitfelnic-pre-decoupling"
status: "TODO"
---

# [T13] Sync `proguard.cfg` with `AndroidUtil.cpp` JNI Contracts & Enable R8 Shrinking

## 1. Big-Picture Project & Epic Context
- **Project**: `FBReader-Android-2` (`aplicatii.romanesti` fork) — building lean, optimized release APKs/AABs across 13+ Google Play apps and the future Clean OSS Core.
- **Epic 2 Role**: In April 2024 (`a4569a7e5`), R8 shrinking/optimization had to be completely disabled (`minifyEnabled false`, `shrinkResources false`, `-dontshrink -dontobfuscate`) because `JNI_OnLoad` in `libNativeFormats-v4.so` crashed at startup under R8. Our audit (`F-BLD-03`) discovered the exact 4 root causes:
  1. [`fbreader/app/build.gradle:154`](../../fbreader/app/build.gradle) references `'proguard.cfg'` (`fbreader/app/proguard.cfg`, which **does not exist**) instead of `rootProject.file('proguard.cfg')`!
  2. Root [`proguard.cfg:1-8`](../../proguard.cfg) contains `-dontshrink -dontobfuscate -dontoptimize` (which causes AGP to fail if `shrinkResources true` is set).
  3. Root [`proguard.cfg:87-100`](../../proguard.cfg) still keeps **deleted FBReader 1.x classes** (`BookModelImpl`, `NativeBookModel`) while **omitting 7 active classes/methods** looked up unconditionally by [`AndroidUtil::init`](../../fbreader/text-formats/src/main/jni/NativeFormats/android/util/AndroidUtil.cpp) (`BookModel`, `AbstractBook#getPath`, `FileInfo`, `FileEncryptionInfo`, `SystemInfo`, `FormatPlugin`, `ZLFile#lastModified`).
  4. `Serializable` cross-process extras (`FBTree$Key`, `CancelMenuHelper$ActionDescription`) lacked standard `Serializable` member keep rules.

## 2. Mandatory Guardrails & Context to Read First
- **Read First**:
  - [`AGENTS.md`](../../AGENTS.md)
  - [`docs/adr/0008-native-jni-security-expat-upgrade-and-r8-enablement.md`](../adr/0008-native-jni-security-expat-upgrade-and-r8-enablement.md)
  - [`docs/AUDIT_FINDINGS.md`](../AUDIT_FINDINGS.md) (`F-BLD-03`)
  - [`proguard.cfg`](../../proguard.cfg), [`fbreader/app/build.gradle`](../../fbreader/app/build.gradle), [`AndroidUtil.h`](../../fbreader/text-formats/src/main/jni/NativeFormats/android/util/AndroidUtil.h), [`AndroidUtil.cpp`](../../fbreader/text-formats/src/main/jni/NativeFormats/android/util/AndroidUtil.cpp)
  - Read the `r8-analyzer` skill if available for R8 best practices (avoiding overly broad `-keep class *` rules while keeping 100% of JNI & reflection targets).
- **Strict Secrets Rule**: **NEVER** read `local.properties`, `local.properties.*`, `*.keystore`, or `*.jks`.
  - *Note on testing R8 without reading release secrets*: In `fbreader/app/build.gradle`, `release` requires `signingConfigs.release` when `hasReleaseKeystore` is false on host; to test R8 locally on the host without touching `local.properties`, either fall back `release` `signingConfig` to `hasReleaseKeystore ? signingConfigs.release : signingConfigs.debug` ONLY when a `-PallowDebugSignForLocalR8Test=true` Gradle property is passed (never by default!), or configure a `minifiedDebug` buildType (`initWith debug; minifyEnabled true; shrinkResources true; matchingFallbacks = ['debug']`) so CI and local unit/connected tests can test full R8 shrinking anytime without release keystores! (**Configuring fallback only behind `-PallowDebugSignForLocalR8Test=true` or a dedicated R8 verification task is super clean and preserves strict release signing enforcement in Docker!**)
- **White-Label Safety**: Notice `.cfg` files are NOT touched by `molitfelnic_to_any_app.sh` — and **zero** classes in `AndroidUtil.cpp` contain `molitfelnic` or `Molitfelnic`! Confirm `proguard.cfg` contains zero app-specific `molitfelnic` tokens so it works across all 13 variants AND Clean Core unchanged.

## 3. Detailed Implementation Specification

1. **Fix `proguardFiles` Path & Enable R8 in [`fbreader/app/build.gradle`](../../fbreader/app/build.gradle) (`lines 136-156`)**:
   - Point `proguardFiles` to `getDefaultProguardFile('proguard-android-optimize.txt'), rootProject.file('proguard.cfg')`.
   - Set `minifyEnabled true` and `shrinkResources true` on `release`.
2. **Modernize Root [`proguard.cfg`](../../proguard.cfg) 1-to-1 Against `AndroidUtil.cpp`**:
   - Remove `-dontshrink`, `-dontobfuscate`, `-dontoptimize`, `-dontpreverify`, `-verbose`, and `-optimizations ...`.
   - Keep `-keepattributes SourceFile,LineNumberTable,Signature,InnerClasses,EnclosingMethod` so crash stack traces in `BugReportActivity` remain human-readable with exact file & line numbers!
   - Replace stale `BookModelImpl` / `NativeBookModel` / dead 1.x rules with exact keep rules for every `Class_*`, `StaticMethod_*`, `Constructor_*`, `Method_*`, and `Field_*` in `AndroidUtil.cpp` (`SystemInfo`, `FileInfo`, `FileEncryptionInfo`, `ZLFile` including `lastModified()`, `ZLImage`, `ZLFileImage`, `ZLTextModel`, `ZLTextPlainModel$EntryIteratorImpl`, `Encoding`, `EncodingConverter`, `JavaEncodingCollection`, `FormatPlugin`, `NativeFormatPlugin`, `Tag`, `AbstractBook` including `getPath()`, `Book`, `BookModel` including `Book` field + all 9 methods).
   - Add standard `java.io.Serializable` member keep rules (`FBTree$Key`, `CancelMenuHelper$ActionDescription`) and keep custom XML-inflated View constructors.

## 4. Mandatory Automated Tests & Verification Gate
1. **Write Automated JNI-to-ProGuard Drift Detector Test (`JniProguardSyncTest.java` in `fbreader/app/src/test/java/...`)**:
   - Parses [`fbreader/text-formats/src/main/jni/NativeFormats/android/util/AndroidUtil.cpp`](../../fbreader/text-formats/src/main/jni/NativeFormats/android/util/AndroidUtil.cpp) at test time, extracts every JNI class descriptor (`"org/geometerplus/..."`, excluding `"java/..."`) and every JNI method/field name registered in `AndroidUtil::init`, and asserts that **every single one** appears in root [`proguard.cfg`](../../proguard.cfg)!
   - *Long-term payoff*: If anyone ever adds a JNI lookup in `AndroidUtil.cpp` 3 years from now and forgets `proguard.cfg`, `./gradlew testFatDebugUnitTest` fails immediately with the exact missing symbol!
2. **Verify Real R8 Release Shrink & Runtime Execution**:
   - Run R8 release compilation (`assembleFatRelease` using local R8 test flag orminified buildType) confirming R8 + resource shrinker succeed with zero missing-class warnings and measuring DEX + APK size reduction.
   - If an emulator/device is available, install the **R8-minified APK** and verify `JNI_OnLoad` succeeds, `intro-ro.epub` opens and renders page 1 (`HowTO.png`) + TOC, bookmarks save, and local search hints return results.
3. **Execute Verification Suite**:
   - `./gradlew testFatDebugUnitTest :app:lintFatDebug :app:assembleFatDebug`
   - `./scripts/verify_release_contracts.sh Molitfelnic fbreader/app/build/outputs/apk/fat/debug/app-fat-debug.apk`

## 5. Definition of Done
- [ ] `JniProguardSyncTest` verifies 100% 1-to-1 coverage between `AndroidUtil.cpp` and `proguard.cfg`.
- [ ] R8 (`minifyEnabled true`, `shrinkResources true`) builds cleanly with zero warnings and keeps readable `SourceFile,LineNumberTable` stacktraces.
- [ ] Task marked `DONE` in `docs/tasks/T13-fix-proguard-jni-rules-and-enable-r8.md` and `docs/tasks/README.md`.
