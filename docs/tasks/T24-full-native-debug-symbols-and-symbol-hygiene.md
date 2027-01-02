---
task_id: "T24"
title: "[T24] Enable FULL Native Debug Symbols, Prune Stale 32-Bit .sym Intermediates & Preserve Release Mapping"
epic: "Epic 6: Zero-Bloat Observability, Symbols & Crash Diagnostics"
milestone: "Epic 6: Observability, Symbols & Crash Diagnostics"
priority: "P1"
labels: ["priority:P1-high", "epic:6-observability", "area:build", "area:native-jni", "area:observability"]
findings: ["F-OBS-01"]
adrs: ["ADR-0005", "ADR-0008", "ADR-0009"]
blocked_by: ["T01", "T03"]
unblocks: []
regime: "molitfelnic-pre-decoupling"
status: "TODO"
---

# [T24] Enable `FULL` Native Debug Symbols, Prune Stale 32-Bit `.sym` Intermediates & Preserve Release Mapping

## 1. Big-Picture Project & Epic Context
- **Project**: `FBReader-Android-2` (`aplicatii.romanesti` fork) — zero-bloat diagnostics across all 13+ Google Play white-label apps and the future Clean OSS Core.
- **Epic 6 Role**: Establishes complete **Play Console symbolication** with **0 bytes added to user APK downloads**.
- **Audit Findings (2027-01-02)**:
  - **Java / DEX (already good)**: `fbreader/app/build.gradle` sets `minifyEnabled false` / `shrinkResources false` (`proguard.cfg` sets `-dontshrink -dontobfuscate`). `dexdump` confirmed `app-fat-release.apk`'s `classes.dex` preserves `source_file_idx` and `positions` (full file names and line numbers).
  - **Release APK `.so` (properly stripped)**: e.g., `arm64-v8a/libNativeFormats-v4.so` is `1.2 MB` stripped in `app-fat-release.apk` vs `19 MB` unstripped in `fbreader/app/build/intermediates/merged_native_libs/fatRelease/`.
  - **Gap 1 — `SYMBOL_TABLE` only in `native-debug-symbols.zip`**: The generated archive (`fbreader/app/build/outputs/native-debug-symbols/fatRelease/native-debug-symbols.zip`, `6.4 MB` uncompressed across 10 `.sym` files) contains only `.symtab` + `.strtab` (function names, **no** `.debug_line` / `.debug_info`). Yet the unstripped `merged_native_libs/fatRelease/.../*.so` files **already contain full DWARF sections** (`.debug_loc`, `.debug_abbrev`, `.debug_info`, `.debug_ranges`, `.debug_str`, `.debug_line`).
  - **Gap 2 — Stale 32-bit `.sym` files**: `native-debug-symbols.zip` currently contains `armeabi-v7a/` and `x86/` `.sym` files (`libNativeFormats-v4.so.sym`, `libDeflatingDecompressor-v3.so.sym`) originating from `:text-formats` and `:zip-amse` build intermediates, even though `Application.mk` specifies `APP_ABI := arm64-v8a x86_64`.
  - **Gap 3 — Future R8 `mapping.txt` archival (`T13` coordination)**: `scripts/dockerbuild.sh` copies `native-debug-symbols.zip` out of Docker (`lines 127-133`), but does not yet archive `fbreader/app/build/outputs/mapping/fatRelease/mapping.txt` for when `T13` enables R8.

## 2. Mandatory Guardrails & Context to Read First
- **Read First**:
  - [`AGENTS.md`](../../AGENTS.md)
  - [`docs/AUDIT_FINDINGS.md`](../AUDIT_FINDINGS.md) (`F-OBS-01`)
  - [`docs/adr/0005-minimum-sdk-36-and-64bit-abi-baseline.md`](../adr/0005-minimum-sdk-36-and-64bit-abi-baseline.md)
  - [`docs/adr/0008-native-jni-security-expat-upgrade-and-r8-enablement.md`](../adr/0008-native-jni-security-expat-upgrade-and-r8-enablement.md)
  - [`docs/tasks/T13-fix-proguard-jni-rules-and-enable-r8.md`](T13-fix-proguard-jni-rules-and-enable-r8.md) (coordination: R8 `SourceFile,LineNumberTable` + `mapping.txt`)
- **Strict Secrets Rule**: **NEVER** read `local.properties`, `local.properties.*`, `*.keystore`, or `*.jks`.
- **Zero-Bloat Guarantee**: `debugSymbolLevel = 'FULL'` only affects `native-debug-symbols.zip` and `BUNDLE-METADATA/com.android.tools.build.debugsymbols/` inside the AAB — Google Play strips metadata before serving APKs to users (**0 bytes added to user downloads**).

## 3. Detailed Implementation Specification
1. **Enable `FULL` Native Debug Symbols in [`fbreader/app/build.gradle`](../../fbreader/app/build.gradle)**:
   - Inside `buildTypes.release`, add:
     ```groovy
     ndk {
         debugSymbolLevel = 'FULL'
     }
     ```
2. **Prevent Stale 32-Bit `.so` / `.sym` Intermediates in `:text-formats` and `:zip-amse`**:
   - Add `ndk { abiFilters += ['arm64-v8a', 'x86_64'] }` in `fbreader/text-formats/build.gradle` and `fbreader/zip-amse/build.gradle` (matching `fbreader/app/build.gradle` and `Application.mk`), and remove stale `armeabi-v7a` / `x86` build intermediates during `clean` / rebuild.
   - Re-verify `native-debug-symbols.zip` contains **only** `arm64-v8a/` and `x86_64/` `.so.sym` (or full unstripped `.so` dbg) files with `.debug_line` and `.debug_info` sections.
3. **Archive `mapping.txt` Alongside `native-debug-symbols.zip` in [`scripts/dockerbuild.sh`](../../scripts/dockerbuild.sh)**:
   - After `bundleRelease` (and/or `assembleRelease`), copy `${BUILD_FOLDER}/fbreader/app/build/outputs/mapping/fatRelease/mapping.txt` (if present — `|| true` until `T13` enables R8) to `~/${NAME}-mapping.txt` and symlink `~/${APP}-mapping.txt`.
   - Keep `dockerbuild.sh` compatible with `scripts/test_build_scripts.sh`.
4. **Extend Verification Gate in [`scripts/verify_release_contracts.sh`](../../scripts/verify_release_contracts.sh)** *(optional flag `--symbols <zip>`)*:
   - When `--symbols <path>` is passed, verify:
     1. Zero forbidden 32-bit ABIs (`armeabi-v7a`, `x86`) in the symbol zip.
     2. Every `arm64-v8a` / `x86_64` symbol file contains `.symtab` and `.debug_line` (when built with `FULL`).
     3. Matching `BuildID[sha1]` against the APK's stripped `.so` files.

## 4. Mandatory Automated Tests & Verification Gate
1. **Build & Verify Symbols**:
   - `./gradlew :text-formats:clean :zip-amse:clean :app:assembleFatRelease` *(or verify via CI/Docker if release keystore is absent on host — do NOT touch `local.properties`)*
   - Inspect `unzip -l fbreader/app/build/outputs/native-debug-symbols/fatRelease/native-debug-symbols.zip`: confirm only `arm64-v8a/` and `x86_64/` exist.
   - Run `readelf -S` on extracted `arm64-v8a/libNativeFormats-v4.so.dbg` (or `.sym`): confirm `.debug_line` and `.debug_info` are present AND stripped APK `lib/arm64-v8a/libNativeFormats-v4.so` remains ~`1.2 MB` (unbloated).
2. **Execute Verification Suite**:
   - `bash scripts/test_build_scripts.sh`
   - `./gradlew :util:testDebugUnitTest :common:testDebugUnitTest :app:testFatDebugUnitTest :app:assembleFatDebug`
   - `bash scripts/verify_release_contracts.sh Molitfelnic fbreader/app/build/outputs/apk/fat/debug/app-fat-debug.apk --check-repo-hygiene`

## 5. Definition of Done
- [ ] `debugSymbolLevel = 'FULL'` configured on `release` with verified `.debug_line` sections and unchanged stripped APK `.so` sizes.
- [ ] `native-debug-symbols.zip` contains only `arm64-v8a` and `x86_64` (zero stale 32-bit `.sym` files).
- [ ] `scripts/dockerbuild.sh` archives `mapping.txt` when present (ready for `T13`).
- [ ] `scripts/test_build_scripts.sh`, unit tests, and contract checks pass.
- [ ] Task marked `DONE` in `docs/tasks/T24-full-native-debug-symbols-and-symbol-hygiene.md` and `docs/tasks/README.md`.
