---
task_id: "T09"
title: "[T09] Upgrade Bundled expat-2.0.1 (2007) to Modern libexpat & Block DTD Entity Amplification"
epic: "Epic 2: Native C++/JNI Hardening & R8 Shrinking"
milestone: "Epic 2: Native C++/JNI Security & R8"
priority: "P1"
labels: ["priority:P1-high", "epic:2-native-r8", "area:native-jni"]
findings: ["F-NAT-02"]
adrs: ["ADR-0008"]
blocked_by: ["T02", "T03"]
unblocks: ["T13", "T17"]
regime: "molitfelnic-pre-decoupling"
status: "TODO"
---

# [T09] Upgrade Bundled `expat-2.0.1` (2007) to Modern `libexpat` & Block DTD Entity Amplification

## 1. Big-Picture Project & Epic Context
- **Project**: `FBReader-Android-2` (`aplicatii.romanesti` fork) — modernizing to Android 16+ (`minSdk = 36`) and preparing Clean OSS Core (`T15`–`T17`) to safely open arbitrary user-supplied EPUB, FB2, and XHTML files.
- **Epic 2 Role**: `libNativeFormats-v4.so` (`:text-formats`) parses every EPUB (`OPFReader`, `NCXReader`, `XHTMLReader`) and FB2 book using a statically linked copy of **`expat-2.0.1` from June 2007** (`F-NAT-02`) compiled with `#define XML_DTD 1` and `XML_UseForeignDTD(myParser, XML_TRUE)`. It contains 15+ years of heap/integer overflow CVEs (including CVE-2015-1283 in `XML_GetBuffer`, CVE-2021-46143, CVE-2022-25235/25236/25315, CVE-2024-45490/45491/45492) and zero Billion Laughs DTD entity amplification protection (CVE-2013-0340).
- **Why Blocked By `T02`**: `T02` removes `fbreader/text-formats/` from `.gitignore` so new `libexpat` header/source files (`siphash.h`, etc.) are properly tracked by git!

## 2. Mandatory Guardrails & Context to Read First
- **Read First**:
  - [`AGENTS.md`](../../AGENTS.md)
  - [`docs/adr/0008-native-jni-security-expat-upgrade-and-r8-enablement.md`](../adr/0008-native-jni-security-expat-upgrade-and-r8-enablement.md)
  - [`docs/AUDIT_FINDINGS.md`](../AUDIT_FINDINGS.md) (`F-NAT-02`)
  - [`fbreader/text-formats/src/main/jni/Android.mk`](../../fbreader/text-formats/src/main/jni/Android.mk)
  - [`fbreader/text-formats/src/main/jni/NativeFormats/common/zlibrary/core/src/xml/expat/ZLXMLReaderInternal.cpp`](../../fbreader/text-formats/src/main/jni/NativeFormats/common/zlibrary/core/src/xml/expat/ZLXMLReaderInternal.cpp)
- **Strict Secrets Rule**: **NEVER** read `local.properties`, `local.properties.*`, `*.keystore`, or `*.jks`.
- **Critical Functional Requirement (`xhtml-merged.ent`)**: FBReader resolves HTML named character entities (`&nbsp;`, `&mdash;`, `&ndash;`, `&ldquo;`, Romanian/Greek entities, etc.) via its bundled local external DTD subset (`EntityFilesCollector::xhtmlDTDs()`, `assets/data/formats/xhtml/xhtml-merged.ent`) loaded in `ZLXMLReaderInternal.cpp` (`fExternalEntityRefHandler`). **Do NOT break `xhtml-merged.ent` loading!** Only block untrusted *in-document* recursive entity bombs and enforce `libexpat`'s built-in entity amplification limits!

## 3. Detailed Implementation Specification

1. **Vendor Upstream Release of `libexpat` (`2.6.4` or `2.7.x`, MIT License)**:
   - Replace `fbreader/text-formats/src/main/jni/expat-2.0.1/` (or upgrade to `expat/` updating `LOCAL_C_INCLUDES` and `EXPAT_FILES` in [`fbreader/text-formats/src/main/jni/Android.mk`](../../fbreader/text-formats/src/main/jni/Android.mk)) with clean upstream `libexpat` C sources (`xmlparse.c`, `xmlrole.c`, `xmltok.c` + internal headers `ascii.h`, `asciitab.h`, `expat.h`, `expat_external.h`, `iasciitab.h`, `internal.h`, `latin1tab.h`, `nametab.h`, `siphash.h`, `utf8tab.h`, `xmlrole.h`, `xmltok.h`, `xmltok_impl.h`, `xmltok_impl.c`, `xmltok_ns.c`, and `COPYING`).
   - Configure `expat_config.h` for Android Bionic (`minSdk = 36` has `arc4random_buf` and `<sys/random.h>` `getrandom()` natively in `libc`!):
     - `#define XML_GE 1` (required by modern Expat `2.6+` whenever `XML_DTD` is defined, activating Billion Laughs accounting!).
     - `#define XML_DTD 1`, `#define XML_NS 1`, `#define XML_CONTEXT_BYTES 1024`, `#define HAVE_ARC4RANDOM_BUF 1`, `#define BYTEORDER 1234`.
2. **Harden `ZLXMLReaderInternal.cpp` (`lines 130-195`)**:
   - Configure strict Billion Laughs thresholds on `myParser`:
     - `XML_SetBillionLaughsAttackProtectionMaximumAmplification(myParser, 50.0f);`
     - `XML_SetBillionLaughsAttackProtectionActivationThreshold(myParser, 2 * 1024 * 1024);`
   - Ensure `fExternalEntityRefHandler` ONLY loads local FBReader DTD asset files from `myReader.externalDTDs()` (never arbitrary paths from the untrusted XML's `systemId` / `publicId`!), and abort cleanly via `XML_StopParser(parser, XML_FALSE)` if amplification or entity limits trigger.
3. **Verify Git Tracking**:
   - Run `git status` to confirm every new file in `fbreader/text-formats/src/main/jni/expat*/` appears as tracked/untracked properly (never silently ignored).

## 4. Mandatory Automated Tests & Verification Gate
1. **Write Connected Native XML Security & Entity Test (`ExpatSecurityAndEntityAndroidTest.java` in `fbreader/app/src/androidTest/...`)**:
   - **Test 1 (Valid Named Entities)**: Parse an in-memory/temp EPUB containing `&nbsp;`, `&mdash;`, `&laquo;`, `&raquo;`, and Romanian UTF-8 diacritics (`ăâîșțĂÂÎȘȚ`) via `PluginCollection` / `BookModel`, asserting text renders intact with resolved characters.
   - **Test 2 (Billion Laughs Bomb Rejection)**: Attempt to read metadata/model from a crafted `.fb2` / `.epub` (`content.opf`) containing a 10-level exponential `<!ENTITY lol9 "&lol8;&lol8;...">` DTD bomb; assert `BookReadingException` / graceful failure completes in `< 500 ms` with zero OOM or native crash.
   - **Test 3 (External System Entity Traversal Rejection)**: Attempt to parse an `.fb2` containing `<!DOCTYPE fb2 SYSTEM "/etc/hosts">` or `<!ENTITY xxe SYSTEM "file:///proc/self/maps">`; assert zero local file content leaks into book title/text.
2. **Execute Verification Suite**:
   - `./gradlew :text-formats:assembleDebug testFatDebugUnitTest :app:lintFatDebug :app:assembleFatDebug`
   - Run `ExpatSecurityAndEntityAndroidTest` on emulator/device if connected (`./gradlew :app:connectedFatDebugAndroidTest`).
   - `./scripts/verify_release_contracts.sh Molitfelnic fbreader/app/build/outputs/apk/fat/debug/app-fat-debug.apk`

## 5. Definition of Done
- [ ] `expat-2.0.1` is completely replaced by modern `libexpat` (`2.6.4+` / `2.7.x`) with `XML_GE=1` Billion Laughs protection and XXE block.
- [ ] `xhtml-merged.ent` character entities in real EPUBs continue resolving cleanly.
- [ ] All unit tests, lint, 64-bit NDK builds, and binary contract checks pass.
- [ ] Task marked `DONE` in `docs/tasks/T09-upgrade-libexpat-and-xml-security.md` and `docs/tasks/README.md`.
