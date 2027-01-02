---
task_id: "T03"
title: "[T03] Lock Production Android 16+ (minSdk = 36) Baseline & Drop Dead 32-Bit ABIs"
epic: "Epic 0: Build Hygiene, 64-Bit ABIs & Test Foundation"
milestone: "Epic 0: Build Hygiene & Test Foundation"
priority: "P0"
labels: ["priority:P0-blocker", "epic:0-hygiene", "area:build", "area:native-jni"]
findings: ["F-BLD-02", "F-NAT-01"]
adrs: ["ADR-0005"]
blocked_by: ["T01"]
unblocks: ["T05", "T06", "T07", "T08", "T09", "T10", "T11", "T12"]
regime: "molitfelnic-pre-decoupling"
status: "DONE"
---

# [T03] Lock Production Android 16+ (`minSdk = 36`) Baseline & Drop Dead 32-Bit ABIs

## 1. Big-Picture Project & Epic Context
- **Project**: `FBReader-Android-2` (`aplicatii.romanesti` fork) — modernizing to Android 16+ (`SDK 36+`) for both the 13+ white-label Orthodox eBook apps and a clean Open-Source `FBReader-Android-2` alternative.
- **Epic 0 Role**:
  1. Root `build.gradle` currently hardcodes preview test values (`globalMinSdkVersion=37`, `globalTargetSdkVersion=37`, `globalCompileSdkVersion="android-38.0-beta2"`) (`F-BLD-02`), which blocks Android 16 (`API 36`) devices and cannot be uploaded as production AABs to Google Play.
  2. All 3 NDK modules currently compile 32-bit `armeabi-v7a` and `x86` alongside 64-bit `arm64-v8a` and `x86_64` (`F-NAT-01`). Because Android 15/16+ (`SDK >= 35`) only runs on 64-bit hardware, 32-bit ABIs are 100% dead weight — dropping them immediately removes **4.08 MiB (-43.6% native payload)** per fat APK, **1.27 MiB (-47.5%)** per AAB, and cuts NDK C/C++ build time by **50%** across all 13 apps!

## 2. Mandatory Guardrails & Context to Read First
- **Read First**:
  - [`AGENTS.md`](../../AGENTS.md)
  - [`docs/adr/0005-minimum-sdk-36-and-64bit-abi-baseline.md`](../adr/0005-minimum-sdk-36-and-64bit-abi-baseline.md)
  - [`docs/AUDIT_FINDINGS.md`](../AUDIT_FINDINGS.md) (`F-BLD-02`, `F-NAT-01`)
- **Strict Secrets Rule**: **NEVER** read `local.properties`, `local.properties.*`, `*.keystore`, or `*.jks`.
- **SDK Availability Check**: Before editing `compileSdk` / `buildToolsVersion` in root `build.gradle`, list installed SDK platforms and build-tools in `/home/aplicatii-romanesti/Android/Sdk/{platforms,build-tools}` (via `studio_list_files`) so you pick an **actually installed stable SDK 36 (or 37 if stable in SDK dir)** and never break offline/Docker builds!
- **`versionCode` Invariant**: Do **NOT** alter `abiVersionCodes = [fat: 1]` (`baseCode + 10 + abiVersion`) in [`fbreader/app/build.gradle`](../../fbreader/app/build.gradle) (lines 234–267) — `versionCode` continuity on Google Play must remain monotonic.

## 3. Detailed Implementation Specification

1. **Configure Production `minSdk = 36` Floor in Root [`build.gradle`](../../build.gradle) (`F-BLD-02`)**:
   - Inspect `/home/aplicatii-romanesti/Android/Sdk/platforms` and `/home/aplicatii-romanesti/Android/Sdk/build-tools`.
   - Set `globalMinSdkVersion = 36` (Android 16 production floor per [ADR-0005](../adr/0005-minimum-sdk-36-and-64bit-abi-baseline.md)).
   - Set `globalTargetSdkVersion = 36` (and stable `compileSdk` `36` if `android-36` is installed in `~/Android/Sdk/platforms`, with an optional `-PpreviewSdk=true` Gradle property override if preview `38-beta2` testing is ever desired without editing `build.gradle`!). Update all 11 module `compileSdk` blocks cleanly if switching from `beta(...)` to `release(project.ext.globalCompileSdkMajor)` (or centralized helper in root `build.gradle`).
2. **Drop Dead 32-Bit ABIs (`armeabi-v7a`, `x86`) (`F-NAT-01`)**:
   - [`fbreader/app/build.gradle`](../../fbreader/app/build.gradle) (line 170):
     Change `abiFilters += ['armeabi-v7a', 'arm64-v8a', 'x86', 'x86_64']` to `abiFilters += ['arm64-v8a', 'x86_64']`.
   - [`fbreader/app/src/main/jni/Application.mk`](../../fbreader/app/src/main/jni/Application.mk):
     Change `APP_ABI := armeabi-v7a arm64-v8a x86 x86_64` to `APP_ABI := arm64-v8a x86_64`.
   - [`fbreader/text-formats/src/main/jni/Application.mk`](../../fbreader/text-formats/src/main/jni/Application.mk):
     Change `APP_ABI := armeabi-v7a arm64-v8a x86 x86_64` to `APP_ABI := arm64-v8a x86_64`.
   - [`fbreader/zip-amse/src/main/jni/Application.mk`](../../fbreader/zip-amse/src/main/jni/Application.mk):
     Change `APP_ABI := armeabi-v7a arm64-v8a x86 x86_64` to `APP_ABI := arm64-v8a x86_64`.

## 4. Mandatory Automated Tests & Verification Gate
1. **Strict 64-Bit & 16 KB Page-Size Contract Enforcement**:
   - Run `scripts/verify_release_contracts.sh` **WITHOUT `--allow-32bit`** against the freshly built `app-fat-debug.apk`:
     - Must verify `lib/arm64-v8a/{libLineBreak-v2.so,libNativeFormats-v4.so,libDeflatingDecompressor-v3.so}` and `lib/x86_64/{...}` exist.
     - Must verify **zero** `lib/armeabi-v7a/*` or `lib/x86/*` entries exist in the APK.
     - Must verify all 6 `.so` files have `PT_LOAD p_align == 0x4000` (16,384 bytes) and 16 KB-aligned uncompressed ZIP offsets.
     - Must verify `minSdkVersion == 36` and `versionCode == 2067211` (for `VERSION = 2.6.72`).
2. **Add `VersionCodeAndAbiContractTest`**:
   - Add a JUnit test asserting `fbreader/app/VERSION` parses cleanly and matches the expected `major*1_000_000 + minor*10_000 + patch*100 + 11` formula.
3. **Execute Full Verification Suite**:
   - `./gradlew clean testFatDebugUnitTest :app:lintFatDebug :app:assembleFatDebug`
   - `./scripts/verify_release_contracts.sh Molitfelnic fbreader/app/build/outputs/apk/fat/debug/app-fat-debug.apk --allow-legacy-post-notifications`

## 5. Definition of Done
- [ ] Clean build compiles only `arm64-v8a` and `x86_64` native targets, cutting native payload in `app-fat-debug.apk` from ~9.35 MiB to ~5.27 MiB.
- [ ] `minSdk` is locked to `36` with clean stable `targetSdk`/`compileSdk` defaults.
- [ ] All unit tests, lint, and strict 64-bit + 16 KB contract assertions pass.
- [ ] Task marked `DONE` in `docs/tasks/T03-sdk36-baseline-and-64bit-abis.md` and `docs/tasks/README.md`.
