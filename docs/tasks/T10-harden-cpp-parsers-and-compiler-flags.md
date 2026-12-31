---
task_id: "T10"
title: "[T10] Harden C++ Format Parsers (OleStorage, HuffDecompressor, LineBreaker) & Compiler Flags"
epic: "Epic 2: Native C++/JNI Hardening & R8 Shrinking"
milestone: "Epic 2: Native C++/JNI Security & R8"
priority: "P1"
labels: ["priority:P1-high", "epic:2-native-r8", "area:native-jni"]
findings: ["F-NAT-03", "F-NAT-04", "F-NAT-05", "F-NAT-08"]
adrs: ["ADR-0008"]
blocked_by: ["T02", "T03"]
unblocks: ["T13", "T17"]
regime: "molitfelnic-pre-decoupling"
status: "TODO"
---

# [T10] Harden C++ Format Parsers (`OleStorage`, `HuffDecompressor`, `LineBreaker`) & Compiler Flags

## 1. Big-Picture Project & Epic Context
- **Project**: `FBReader-Android-2` (`aplicatii.romanesti` fork) — hardening native C++ parsers before opening arbitrary external eBooks (`T17`) and consolidating OS processes (`T18`, where a native crash in background indexing would also kill the main UI process).
- **Epic 2 Role**: Eliminates verified stack-VLA overflows, signed shift UB, unsigned size underflows, and out-of-bounds array accesses in `.doc` (`OleStorage.cpp`, `F-NAT-03`), `.mobi` (`HuffDecompressor.cpp`, `F-NAT-04`), and Unicode line breaking (`LineBreaker.cpp`, `F-NAT-05`), while enabling modern `-std=c++17`, `-Werror=vla`, and `-fvisibility=hidden` flags (`F-NAT-08`).

## 2. Mandatory Guardrails & Context to Read First
- **Read First**:
  - [`AGENTS.md`](../../AGENTS.md)
  - [`docs/adr/0008-native-jni-security-expat-upgrade-and-r8-enablement.md`](../adr/0008-native-jni-security-expat-upgrade-and-r8-enablement.md)
  - [`docs/AUDIT_FINDINGS.md`](../AUDIT_FINDINGS.md) (`F-NAT-03`, `F-NAT-04`, `F-NAT-05`, `F-NAT-08`)
  - [`OleStorage.cpp`](../../fbreader/text-formats/src/main/jni/NativeFormats/common/fbreader/formats/doc/OleStorage.cpp), [`HuffDecompressor.cpp`](../../fbreader/text-formats/src/main/jni/NativeFormats/common/fbreader/formats/pdb/HuffDecompressor.cpp), [`LineBreaker.cpp`](../../fbreader/app/src/main/jni/LineBreak/LineBreaker.cpp)
- **Strict Secrets Rule**: **NEVER** read `local.properties`, `local.properties.*`, `*.keystore`, or `*.jks`.
- **No C++ Exceptions Rule**: `ndk-build` compiles C++ with `-fno-exceptions` by default — never use `throw` or `.at()` in C++; return `false` / early-abort cleanly on malformed inputs!

## 3. Detailed Implementation Specification

1. **Fix `OleStorage.cpp` Sector-Shift UB & Stack VLAs (`F-NAT-03`, lines 65–190)**:
   - At lines 69–70: read `unsigned int sectorShift = OleUtil::getU2Bytes(oleBuf, 0x1e);` and `unsigned int miniSectorShift = OleUtil::getU2Bytes(oleBuf, 0x20);`.
   - Validate per MS-CFB spec: `if ((sectorShift != 9 && sectorShift != 12) || miniSectorShift != 6 || miniSectorShift >= sectorShift) { clear(); return false; }`.
   - Compute `mySectorSize = 1u << sectorShift;` and `myShortSectorSize = 1u << miniSectorShift;` using unsigned shifts, and guard `mySectorSize >= 4`.
   - Replace all 4 stack Variable Length Arrays (`char buffer[mySectorSize];` at lines 91, 110, 146, 177 — and search `:text-formats` for any other VLAs via `-Werror=vla`!) with `std::vector<char> buffer(mySectorSize)`.
2. **Fix `HuffDecompressor.cpp` Underflows & Missing Dictionary Bounds (`F-NAT-04`, lines 55–180)**:
   - Guard `if (endHuffDataOffset < huffDataOffset || endHuffDataOffset - huffDataOffset > 16 * 1024 * 1024) { myErrorCode = ERROR_CORRUPTED_FILE; return; }` before `size_t huffDataSize = endHuffDataOffset - huffDataOffset;` (`line 63`).
   - Restore and enforce `if (codelen == 0 || codelen > 32) { return; }` before `myBaseTable[(codelen - 1) * 2]` (`lines 124–132`).
   - Implement the 3 literal `//TODO need index check` bounds checks (`lines 138–146`): validate `dicno < myDictCount`, `myDicts[dicno] != nullptr`, and `off1` / `off2` + slice length within the allocated CDIC record size (store per-dict byte lengths alongside `myDicts`), plus recursion depth cap (`<= 32`) on recursive `bitsDecompress` calls!
   - Guard `if (num >= size) return 0;` before `data[size - num - 1]` (`line 171`).
3. **Harden `LineBreaker.cpp` & `LineBreaker.java` JNI Bounds (`F-NAT-05`, lines 28–65)**:
   - Validate `data != nullptr && breaks != nullptr && offset >= 0 && length >= 0`.
   - Check `jsize dataLen = env->GetArrayLength(data); jsize breaksLen = env->GetArrayLength(breaks);` and bail out safely if `offset > dataLen - length || breaksLen < length` (if `length == 0`, return immediately).
   - Null-check `dataArray`, `breaksArray`, `langArray` (`if (!dataArray || !breaksArray) ...`) and release read-only `dataArray` with `JNI_ABORT` instead of `0`.
4. **Modernize Compiler & Symbol Visibility Flags (`F-NAT-08`)**:
   - In [`fbreader/app/src/main/jni/Application.mk`](../../fbreader/app/src/main/jni/Application.mk): remove unneeded `APP_STL := c++_static` (or set `APP_STL := none` since `LineBreaker.cpp` + `liblinebreak-2.0` use zero C++ stdlib symbols!).
   - In [`fbreader/app/src/main/jni/Android.mk`](../../fbreader/app/src/main/jni/Android.mk) and [`fbreader/text-formats/src/main/jni/Android.mk`](../../fbreader/text-formats/src/main/jni/Android.mk):
     - Add `LOCAL_CPPFLAGS += -std=c++17 -Werror=vla -fvisibility=hidden`
     - Add `LOCAL_CFLAGS += -Wall -Wextra -fvisibility=hidden` (fixing any additional VLA or critical UB warning exposed across `NativeFormats/`)
     - Add `LOCAL_LDFLAGS += -Wl,--exclude-libs,ALL` (ensuring `JNIEXPORT` remains visible on `JNI_OnLoad` and `Java_*` entry points!).

## 4. Mandatory Automated Tests & Verification Gate
1. **Write Connected Native Parser Hardening Test (`NativeParsersFuzzAndBoundsAndroidTest.java` in `fbreader/app/src/androidTest/...`) + Unit Tests**:
   - Test `LineBreaker` with `length = 0`, `offset + length == data.length`, and undersized `breaks` array (assert safe handling / exception rather than heap corruption).
   - Feed a crafted 512-byte `.doc` file with OLE magic header (`D0 CF 11 E0 A1 B1 1A E1`) and malicious `uSectorShift = 0x001F` (`31`) and `0x0018` (`24`) into `NativeFormatPlugin` (`doc`); assert graceful failure with zero `SIGSEGV` / stack overflow.
   - Inspect compiled `.so` dynamic symbol tables (`readelf -Ws --dyn-syms`) in `scripts/verify_release_contracts.sh` (or test script) confirming internal `XML_Parse` / `set_linebreaks_utf16` symbols are no longer globally exported in `.dynsym`, while `JNI_OnLoad` and `Java_org_*` symbols remain exported.
2. **Execute Verification Suite**:
   - `./gradlew clean testFatDebugUnitTest :app:lintFatDebug :app:assembleFatDebug`
   - `./scripts/verify_release_contracts.sh Molitfelnic fbreader/app/build/outputs/apk/fat/debug/app-fat-debug.apk`

## 5. Definition of Done
- [ ] Zero VLAs remain in C++ (`-Werror=vla` passes cleanly under `-std=c++17`).
- [ ] `OleStorage`, `HuffDecompressor`, and `LineBreaker` validate all untrusted offsets/lengths/pointers.
- [ ] Hidden symbol visibility shrinks `.dynsym` tables while preserving all `Java_*` / `JNI_OnLoad` exports and 16 KB ELF alignment.
- [ ] Task marked `DONE` in `docs/tasks/T10-harden-cpp-parsers-and-compiler-flags.md` and `docs/tasks/README.md`.
