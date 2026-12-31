---
task_id: "T11"
title: "[T11] Fix JNI Modified-UTF-8 Crashes, Pending-Exception Aborts & Reference Leaks"
epic: "Epic 2: Native C++/JNI Hardening & R8 Shrinking"
milestone: "Epic 2: Native C++/JNI Security & R8"
priority: "P1"
labels: ["priority:P1-high", "epic:2-native-r8", "area:native-jni"]
findings: ["F-NAT-07"]
adrs: ["ADR-0008"]
blocked_by: ["T02", "T03"]
unblocks: ["T13", "T17"]
regime: "molitfelnic-pre-decoupling"
status: "TODO"
---

# [T11] Fix JNI Modified-UTF-8 Crashes, Pending-Exception Aborts & Reference Leaks

## 1. Big-Picture Project & Epic Context
- **Project**: `FBReader-Android-2` (`aplicatii.romanesti` fork) — hardening the C++ <-> Java JNI boundary in `libNativeFormats-v4.so` (`:text-formats`).
- **Epic 2 Role**: Modern EPUBs frequently include emojis or 4-byte supplementary Unicode symbols (`U+10000..U+10FFFF`) in titles, author names, tags, or TOC entries, and legacy `.fb2`/`.rtf`/`.mobi` files occasionally contain malformed non-UTF-8 bytes. Today `AndroidUtil::createJavaString` (`AndroidUtil.cpp:265,277`) passes raw `std::string::c_str()` directly to `env->NewStringUTF(...)`, which **immediately aborts the entire ART process (`SIGABRT: input is not valid Modified UTF-8`)** on any 4-byte UTF-8 character or invalid byte (`F-NAT-07`)! Simultaneously, `JniEnvelope.cpp` never checks `env->ExceptionCheck()`, `JavaEncodingConverter` stores raw local JNI references inside heap C++ fields, and `JavaNativeFormatPlugin`/`JavaFSDir` leak local refs and call `&data.front()` on empty vectors.

## 2. Mandatory Guardrails & Context to Read First
- **Read First**:
  - [`AGENTS.md`](../../AGENTS.md)
  - [`docs/adr/0008-native-jni-security-expat-upgrade-and-r8-enablement.md`](../adr/0008-native-jni-security-expat-upgrade-and-r8-enablement.md)
  - [`docs/AUDIT_FINDINGS.md`](../AUDIT_FINDINGS.md) (`F-NAT-07`)
  - All files under `fbreader/text-formats/src/main/jni/NativeFormats/android/` (`AndroidUtil.cpp`, `JniEnvelope.cpp`, `JavaEncodingConverter.cpp`, `JavaNativeFormatPlugin.cpp`, `JavaFSDir.cpp`, `Tag.cpp`)
- **Strict Secrets Rule**: **NEVER** read `local.properties`, `local.properties.*`, `*.keystore`, or `*.jks`.

## 3. Detailed Implementation Specification

1. **Safe UTF-8 -> UTF-16 `jstring` Construction (`AndroidUtil.cpp`, `Tag.cpp`, `JavaNativeFormatPlugin.cpp`)**:
   - Implement a fast, dependency-free UTF-8 -> UTF-16 (`std::vector<jchar>`) decoder inside `AndroidUtil::createJavaString(JNIEnv *env, const std::string &str)`:
     - Fast-path or full decode handling 1-, 2-, 3-, and **4-byte UTF-8 sequences** (encoding `U+10000..U+10FFFF` into proper UTF-16 high/low surrogate pairs `0xD800..0xDBFF` + `0xDC00..0xDFFF`).
     - Replace overlong encodings, lone surrogates (`0xD800..0xDFFF`), out-of-range codepoints (`> 0x10FFFF`), and truncated/invalid byte sequences with `U+FFFD` (`0xFFFD`) so malformed metadata never crashes ART.
     - Construct the Java string via `env->NewString(utf16.empty() ? &dummy : utf16.data(), static_cast<jsize>(utf16.size()))`.
   - Replace every remaining direct `env->NewStringUTF(...)` call on untrusted book/path data (`Tag.cpp:140`, `JavaNativeFormatPlugin.cpp:222`, etc.) with `AndroidUtil::createJavaString(env, ...)`.
2. **Safe `AndroidUtil::getEnv()` (`AndroidUtil.cpp:118-122`)**:
   - Initialize `JNIEnv *env = nullptr;`; if `ourJavaVM == nullptr || ourJavaVM->GetEnv(reinterpret_cast<void **>(&env), JNI_VERSION_1_4) != JNI_OK`, return `nullptr`.
3. **Pending-Exception Safety in `JniEnvelope.cpp` (`lines 58-240`)**:
   - After JNI `Call*MethodV` / `NewObjectV` calls in `JniEnvelope.cpp`, check `if (env->ExceptionCheck())`: log via `__android_log_print(ANDROID_LOG_WARN, "FBReaderJNI", ...)`, clear or propagate safely so C++ destructors/subsequent JNI calls **never** invoke JNI methods while an exception is pending (which triggers an unrecoverable ART CheckJNI abort).
4. **Fix Heap Local-Reference Lifetime Bugs & Leaks**:
   - [`JavaEncodingConverter.cpp`](../../fbreader/text-formats/src/main/jni/NativeFormats/android/encodings/JavaEncodingConverter.cpp) (`lines 42-125`):
     - Null-check `javaEncoding` (`line 72`) before calling `Method_Encoding_createConverter`.
     - Wrap `myJavaConverter`, `myInBuffer`, and `myOutBuffer` in `env->NewGlobalRef(...)` (deleting the temporary local refs immediately) and release them via `env->DeleteGlobalRef(...)` in `~JavaEncodingConverter()`.
     - Validate `decodedCount >= 0` and `!env->ExceptionCheck()` before `env->GetCharArrayRegion(...)` (`lines 120-125`).
   - [`JavaNativeFormatPlugin.cpp`](../../fbreader/text-formats/src/main/jni/NativeFormats/android/formats/JavaNativeFormatPlugin.cpp):
     - Line `284`: `env->DeleteLocalRef(javaBook);` before `readModelNative` returns.
     - Lines `216-220` & `AndroidUtil.cpp:286,293`: replace `&data.front()` with `data.empty() ? nullptr : data.data()` (fixing empty-vector C++ UB).
   - [`JavaFSDir.cpp`](../../fbreader/text-formats/src/main/jni/NativeFormats/android/filesystem/JavaFSDir.cpp) (`line 61`): `env->DeleteLocalRef(array);` in `collectFiles`.

## 4. Mandatory Automated Tests & Verification Gate
1. **Write Connected JNI UTF-8 & Reference Stress Test (`NativeJniUtf8AndLifecycleAndroidTest.java` in `fbreader/app/src/androidTest/...`)**:
   - Dynamically generate a minimal valid `.epub` ZIP in `context.getCacheDir()` whose `content.opf` and `toc.ncx` contain:
     - 4-byte UTF-8 emojis & supplementary symbols (`"Carte 📖 Ortodoxă 𝌆"`),
     - Romanian diacritics (`"Rugăciuni și Învățături"`),
     - A title/tag with an injected invalid raw UTF-8 byte (`0xFF`, `0xC0 0xAF`).
   - Run `PluginCollection.Instance(Paths.systemInfo(context)).getPlugin(file)` -> `readMetainfo(book)` and `readModel(bookModel)` **250 times in a tight loop**:
     - Assert zero ART CheckJNI aborts, surrogate-pair emojis preserved intact in `book.getTitle()`, invalid byte replaced cleanly with `\uFFFD`, and zero `JNI local reference table overflow` errors!
2. **Execute Verification Suite**:
   - `./gradlew :text-formats:assembleDebug testFatDebugUnitTest :app:lintFatDebug :app:assembleFatDebug`
   - Run `NativeJniUtf8AndLifecycleAndroidTest` if emulator/device is available.
   - `./scripts/verify_release_contracts.sh Molitfelnic fbreader/app/build/outputs/apk/fat/debug/app-fat-debug.apk`

## 5. Definition of Done
- [ ] `AndroidUtil::createJavaString` uses UTF-16 `NewString` with full 4-byte UTF-8 surrogate support and `U+FFFD` sanitization.
- [ ] `JniEnvelope`, `JavaEncodingConverter`, `JavaNativeFormatPlugin`, and `JavaFSDir` pass CheckJNI with zero pending-exception or local-ref bugs.
- [ ] All unit tests, lint, NDK builds, and binary contract checks pass.
- [ ] Task marked `DONE` in `docs/tasks/T11-jni-utf16-strings-and-ref-lifecycle.md` and `docs/tasks/README.md`.
