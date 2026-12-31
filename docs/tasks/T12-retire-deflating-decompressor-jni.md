---
task_id: "T12"
title: "[T12] Retire libDeflatingDecompressor-v3.so (:zip-amse) in Favor of java.util.zip.Inflater"
epic: "Epic 2: Native C++/JNI Hardening & R8 Shrinking"
milestone: "Epic 2: Native C++/JNI Security & R8"
priority: "P1"
labels: ["priority:P1-high", "epic:2-native-r8", "area:native-jni"]
findings: ["F-NAT-06"]
adrs: ["ADR-0008"]
blocked_by: ["T01", "T03"]
unblocks: ["T13", "T18"]
regime: "molitfelnic-pre-decoupling"
status: "TODO"
---

# [T12] Retire `libDeflatingDecompressor-v3.so` (`:zip-amse`) in Favor of `java.util.zip.Inflater`

## 1. Big-Picture Project & Epic Context
- **Project**: `FBReader-Android-2` (`aplicatii.romanesti` fork) — modernizing to Android 16+ (`minSdk = 36`) and preparing for single-process consolidation (`T18`).
- **Epic 2 Role**: `:zip-amse` (`org.amse.ys.zip.DeflatingDecompressor`) currently compiles an entire NDK shared library (`libDeflatingDecompressor-v3.so`, 84 lines of C++) solely to call `inflateInit2(&stream, -MAX_WBITS)` and `inflate(...)` using a **`static z_stream* ourStreams[10]` array with NO mutex** (`F-NAT-06`). Concurrent ZIP reads across threads (e.g., cover loading + search/indexing + reader image decoding — which all share one process once `T18` consolidates processes!) race on `ourStreams[]` (risking memory corruption or double-free) and crash with `ZipException("cannot start inflating")` whenever >10 streams open simultaneously!
- On modern Android ART (`minSdk = 36`), `new java.util.zip.Inflater(true)` (`nowrap = true` = `-MAX_WBITS`) delegates directly to Bionic's native `libz.so` per-instance with thread-safe lifecycle management and zero 10-stream cap — letting us **completely eliminate 1 of the project's 3 NDK libraries**!

## 2. Mandatory Guardrails & Context to Read First
- **Read First**:
  - [`AGENTS.md`](../../AGENTS.md)
  - [`docs/adr/0008-native-jni-security-expat-upgrade-and-r8-enablement.md`](../adr/0008-native-jni-security-expat-upgrade-and-r8-enablement.md)
  - [`docs/AUDIT_FINDINGS.md`](../AUDIT_FINDINGS.md) (`F-NAT-06`)
  - All files in `fbreader/zip-amse/` (`build.gradle`, `src/main/java/org/amse/ys/zip/DeflatingDecompressor.java`, `Decompressor.java`, `MyBufferedInputStream.java`, `src/main/jni/DeflatingDecompressor/DeflatingDecompressor.cpp`)
- **Strict Secrets Rule**: **NEVER** read `local.properties`, `local.properties.*`, `*.keystore`, or `*.jks`.
- **Exact Byte-Level Return Contract**: Read `DeflatingDecompressor.java` and `DeflatingDecompressor.cpp` line-by-line BEFORE editing! Notice how `DeflatingDecompressor.cpp`'s `inflate(...)` packs `(inUsed << 16) | outUsed` / EOF signaling into its `long` return value — preserve `DeflatingDecompressor`'s exact `read(byte[] b, int off, int len)` / `read()` / `available()` semantics 100% identically!

## 3. Detailed Implementation Specification

1. **Reimplement [`DeflatingDecompressor.java`](../../fbreader/zip-amse/src/main/java/org/amse/ys/zip/DeflatingDecompressor.java) Using `java.util.zip.Inflater(true)`**:
   - Remove `static { System.loadLibrary("DeflatingDecompressor-v3"); }` and the 3 `native` methods (`startInflating`, `endInflating`, `inflate`).
   - Use an instance-owned `private Inflater myInflater = new Inflater(true);` (`nowrap = true` matches `inflateInit2(..., -MAX_WBITS)` for raw ZIP deflate streams).
   - Match every edge case of the original `read(byte[] b, int off, int len)` and `read()` loop:
     - Feed compressed input bytes from `myStream` (`MyBufferedInputStream`), tracking exact bytes consumed (`myInflater.getBytesRead()` delta) so `myStream.backSkip(...)` (if `DeflatingDecompressor` pushes unconsumed bytes back to `myStream`, verify exact `myCompressedAvailable` & `myStream` position accounting!) leaves `myStream` positioned at the exact byte following the compressed entry!
     - Handle `myInflater.finished()`, `myInflater.needsInput()`, `DataFormatException` -> `IOException` / `ZipException`, and ensure `myInflater.end()` is always called reliably when inflation finishes or in `close()` / error paths so native `z_stream` memory is freed promptly without relying on GC finalizers.
2. **Remove NDK Build from `:zip-amse`**:
   - Delete `fbreader/zip-amse/src/main/jni/` (`Android.mk`, `Application.mk`, `DeflatingDecompressor.cpp`).
   - Clean [`fbreader/zip-amse/build.gradle`](../../fbreader/zip-amse/build.gradle): remove `ndkVersion`, `externalNativeBuild` blocks, and `tasks.named('clean') { delete 'src/main/obj'; delete 'src/main/libs' }`.
3. **Update Binary Contract Expectations**:
   - Update `scripts/verify_release_contracts.sh` (if it asserts exact `.so` filenames) to expect the 2 remaining native libraries (`libLineBreak-v2.so` and `libNativeFormats-v4.so`), confirming `libDeflatingDecompressor-v3.so` is gone.

## 4. Mandatory Automated Tests & Verification Gate
1. **Write Comprehensive `:zip-amse` Correctness & 24-Thread Concurrency Suite (`DeflatingDecompressorTest.java` in `fbreader/zip-amse/src/test/java/org/amse/ys/zip/DeflatingDecompressorTest.java` + `:common` `ZLZipEntryFileTest.java`)**:
   - **Test 1 (Exact Byte Parity & Multi-Entry Stream Positioning)**: Create a real multi-entry `.epub` / `.zip` archive in memory containing `STORED` (`mimetype`) and `DEFLATED` entries (`OEBPS/ch1.xhtml`, `OEBPS/Images/HowTO.png`, 512 KB compressible text, 128 KB random uncompressible binary data, 0-byte empty entry); read every entry via `ZLArchiveEntryFile` / `ZipFile` and assert SHA-256 parity against `java.util.zip.ZipInputStream`!
   - **Test 2 (24 Concurrent Streams Across 12 Threads)**: Open 24 `ZLZipEntryFile` `InputStream`s simultaneously across a 12-thread `ExecutorService` + `CyclicBarrier` (which deterministically failed at stream #11 and raced on `ourStreams[10]` in the old JNI code!) and verify 100% SHA-256 match on all 24 concurrent reads.
   - **Test 3 (Truncated / Corrupted Deflate Entry)**: Feed corrupted deflate bytes and assert a clean `IOException` (never an infinite loop or unhandled crash).
   - **Test 4 (Real Bundled Intro EPUB)**: Open `fbreader/app/src/main/assets/data/intro/intro-ro.epub` via `ZipFile` and read every entry (`META-INF/container.xml`, `.opf`, `.xhtml`, `OEBPS/Images/HowTO.png`) verifying exact byte lengths.
2. **Execute Verification Suite**:
   - `analyze_file` on `DeflatingDecompressor.java`, `fbreader/zip-amse/build.gradle`, and new tests.
   - `./gradlew :zip-amse:testDebugUnitTest testFatDebugUnitTest :app:lintFatDebug :app:assembleFatDebug`
   - `./scripts/verify_release_contracts.sh Molitfelnic fbreader/app/build/outputs/apk/fat/debug/app-fat-debug.apk`

## 5. Definition of Done
- [ ] `:zip-amse` is 100% pure Java backed by `java.util.zip.Inflater(true)` with zero native `.so` build overhead and zero 10-stream concurrency cap.
- [ ] Multi-entry EPUB reads and 24-stream concurrent stress tests pass 100%.
- [ ] Task marked `DONE` in `docs/tasks/T12-retire-deflating-decompressor-jni.md` and `docs/tasks/README.md`.
