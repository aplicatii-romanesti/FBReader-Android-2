# ADR-0008: Native C++/JNI Hardening, `libexpat` Upgrade, and R8 Shrinking

- **Status**: Accepted (Implemented in Epic 2: T09–T13)
- **Date**: 2026-12-31
- **Related Commits**: `607e13180`, `005f9121f`, `a4569a7e5`
- **Related Docs**: [`proguard.cfg`](../../proguard.cfg), [`docs/MODERNIZATION_AND_DECOUPLING_ROADMAP.md`](../MODERNIZATION_AND_DECOUPLING_ROADMAP.md)

## Context and Problem Statement

Our native & build audit uncovered five critical security, stability, and build-hygiene issues across `:text-formats` (`libNativeFormats-v4.so`), `:app` (`libLineBreak-v2.so`), `:zip-amse` (`libDeflatingDecompressor-v3.so`), `.gitignore`, and R8:

1. **`.gitignore` Hides New Files in `fbreader/text-formats/`**: Line 32 of `.gitignore` lists `fbreader/text-formats/` (added accidentally in Dec 2017 commit `607e13180`). Any new `.c`/`.cpp`/`.h` file added during native upgrades is silently ignored by `git status` and wiped by `git clean -fdx`.
2. **2007 `expat-2.0.1` XML Parser Vulnerabilities**: `libNativeFormats-v4.so` statically links `expat-2.0.1` (June 2007) with `XML_DTD=1` and `XML_UseForeignDTD(XML_TRUE)`, exposing 15+ years of heap/integer overflow CVEs (CVE-2015-1283, CVE-2021-46143, CVE-2022-25235/25236/25315, CVE-2024-45490/45491/45492) and Billion Laughs DTD entity bombs — especially dangerous once Clean Core ([ADR-0006](0006-clean-core-decoupling-and-zero-mutation-whitelabel-overlays.md)) opens arbitrary user-supplied EPUB/FB2 files.
3. **C++ Parser Bounds & JNI Crash Bugs**:
   - `OleStorage.cpp` shifts `1 << uSectorShift` without bounds validation and allocates stack VLAs `char buffer[mySectorSize]`.
   - `HuffDecompressor.cpp` has unsigned underflows and 3 unchecked `//TODO need index check` dictionary dereferences.
   - `LineBreaker.cpp` lacks `breaks` array length and `nullptr` checks.
   - `DeflatingDecompressor.cpp` mutates `static z_stream* ourStreams[10]` across threads **without a mutex**.
   - `AndroidUtil.cpp` calls `env->NewStringUTF()` on raw book metadata bytes (causing fatal ART `SIGABRT` on 4-byte UTF-8 emojis or malformed bytes), `JniEnvelope.cpp` never calls `env->ExceptionCheck()`, and `JavaEncodingConverter.cpp` caches raw JNI local references across calls in C++ heap fields.
4. **R8 / Resource Shrinking Disabled & Misconfigured**:
   - `fbreader/app/build.gradle:154` points to non-existent `fbreader/app/proguard.cfg` instead of `rootProject.file('proguard.cfg')`.
   - Root `proguard.cfg` has `-dontshrink -dontobfuscate -dontoptimize` (`a4569a7e5`) and stale FBReader 1.x rules (`BookModelImpl`, `NativeBookModel`) while missing 7 active JNI classes/methods resolved in `AndroidUtil::init` (`BookModel`, `FileInfo`, `FileEncryptionInfo`, `AbstractBook#getPath`, `ZLFile#lastModified`, `SystemInfo`, `FormatPlugin`).

## Decision Outcome

1. **Fix `.gitignore` Immediately**: Remove `fbreader/text-formats/` from `.gitignore` and ignore only build outputs (`**/build/`, `**/src/main/obj/`, `**/src/main/libs/`).
2. **Upgrade `expat-2.0.1` -> `libexpat 2.6.4+` (or `2.7.x`) & Harden C++ Parsers**:
   - Replace `fbreader/text-formats/src/main/jni/expat-2.0.1/` with modern `libexpat` (`xmlparse.c`, `xmlrole.c`, `xmltok.c`, `-DXML_GE=1`) and reject untrusted internal DTD entity declarations in `ZLXMLReaderInternal.cpp` (preserving built-in `xhtml-merged.ent` character entities).
   - Add sector-shift validation + `std::vector<char>` in `OleStorage.cpp`, bounds checks in `HuffDecompressor.cpp` and `LineBreaker.cpp`, and `-std=c++17 -Wall -Wextra -Werror=vla -fvisibility=hidden -Wl,--exclude-libs,ALL`.
3. **Retire `libDeflatingDecompressor-v3.so` (`:zip-amse`)**:
   - Reimplement `org.amse.ys.zip.DeflatingDecompressor` in pure Java using `java.util.zip.Inflater(true)` (backed natively by Android Bionic's `libz.so` without the thread-unsafe 10-slot static array), removing NDK compilation from `:zip-amse` altogether.
4. **Harden JNI String, Exception & Reference Lifecycles**:
   - Replace `env->NewStringUTF(str.c_str())` in `AndroidUtil::createJavaString` with UTF-8 -> UTF-16 conversion (`U+FFFD` replacement on invalid sequences, full surrogate-pair support) + `env->NewString(utf16, len)`.
   - Add `env->ExceptionCheck()` guards in `JniEnvelope.cpp`, initialize `JNIEnv *env = nullptr` in `AndroidUtil::getEnv()`, promote `JavaEncodingConverter` fields to `NewGlobalRef`, and fix `DeleteLocalRef` leaks in `JavaNativeFormatPlugin` / `JavaFSDir`.
5. **Enable R8 Code & Resource Shrinking Safely**:
   - Point `:app/build.gradle` to `rootProject.file('proguard.cfg')`, remove `-dontshrink` / `-dontobfuscate` / `-dontoptimize`, sync JNI `-keep` rules 1-to-1 with `AndroidUtil.cpp` + `Serializable` intent extras (`FBTree$Key`, `CancelMenuHelper$ActionDescription`), and enable `minifyEnabled true` + `shrinkResources true` on release builds.

## Consequences

- **Positive**:
  - Closes remote/local file-parsing RCE and DoS vectors before opening the app to arbitrary external EPUB/FB2/MOBI/DOC files.
  - Prevents ART CheckJNI crashes on modern EPUBs containing emoji or supplementary Unicode characters in titles/TOC.
  - Eliminates 1 of the 3 NDK libraries (`libDeflatingDecompressor-v3.so`) and shrinks DEX + resource footprint via R8 (especially impactful alongside dead network/OPDS code removal).
- **Invariants**:
  - Any future addition or signature change in `NativeFormats/android/AndroidUtil.cpp` MUST update `proguard.cfg` in the exact same commit.
