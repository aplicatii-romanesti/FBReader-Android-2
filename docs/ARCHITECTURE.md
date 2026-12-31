# Architecture & Dependency Reference — FBReader-Android-2 (`aplicatii.romanesti`)

This document provides the complete technical map of the project: Gradle module dependencies, multi-process Android IPC architecture, JNI/NDK native libraries, SQLite databases, fork customizations, and the multi-app white-label build pipeline.

> **Companion Documentation Suite**:
> - **Architecture Decision Records (`ADR-0001`..`0009`)**: [`docs/adr/README.md`](adr/README.md)
> - **9-Year Git History, 589-File Upstream Diff & 13-App Play Store Contracts**: [`docs/HISTORY_AND_DIVERGENCE.md`](HISTORY_AND_DIVERGENCE.md)
> - **SDK 36+ Modernization, Security & Clean-Core Decoupling Roadmap**: [`docs/MODERNIZATION_AND_DECOUPLING_ROADMAP.md`](MODERNIZATION_AND_DECOUPLING_ROADMAP.md)
> - **Long-Term Multi-Year Maintenance Playbook**: [`docs/MAINTENANCE_PLAYBOOK.md`](MAINTENANCE_PLAYBOOK.md)

---

## 1. Gradle Module Dependency Graph

The project consists of **11 Gradle subprojects** (7 `fbreader/*` core modules + 4 `third-party/*` UI libraries) configured in `settings.gradle`.

```mermaid
graph TD
    app[":app<br/>(fbreader/app)<br/>Android App + libLineBreak-v2.so"]
    api[":api<br/>(fbreader/api)<br/>AIDL Contracts & Shadows"]
    common[":common<br/>(fbreader/common)<br/>ZLibrary Core, FS, Views, Paths"]
    resources[":resources<br/>(fbreader/resources)<br/>Localized XML String Trees"]
    textFormats[":text-formats<br/>(fbreader/text-formats)<br/>Pure JNI: libNativeFormats-v4.so + expat"]
    zipAmse[":zip-amse<br/>(fbreader/zip-amse)<br/>ZIP Reader + libDeflatingDecompressor-v3.so"]
    util[":util<br/>(fbreader/util)<br/>Shared Utilities"]

    ambilWarna[":AmbilWarna<br/>(third-party/AmbilWarna)"]
    superToasts[":SuperToasts<br/>(third-party/SuperToasts)"]
    fileChooser[":android-filechooser<br/>(third-party/android-filechooser)"]
    dragSort[":drag-sort-listview<br/>(third-party/drag-sort-listview)"]

    app -->|implementation| api
    app -->|api| util
    app -->|api| common
    app -->|api| resources
    app -->|api| textFormats
    app -->|api| zipAmse
    app -->|api| ambilWarna
    app -->|api| superToasts
    app -->|api| fileChooser
    app -->|api| dragSort

    resources -->|api| common
    common -->|api| api
    common -->|api| superToasts
    common -->|api| zipAmse
    zipAmse -->|api| api
    api -->|api| util
    fileChooser -->|api| util
```

### External & Vendored Dependencies
- **Maven**:
  - `androidx.legacy:legacy-support-v4:1.0.0` (`:app`, `:drag-sort-listview` — legacy AndroidX umbrella; candidate for pruning)
  - `com.googlecode.json-simple:json-simple:1.1.1` (`:app`, `:common` — only referenced by disabled Sync/OPDS code; note `fbreader/common/libs/json-simple-1.1.1.jar` is an unreferenced orphan on disk)
  - `useLibrary 'org.apache.http.legacy'` (`:app` — only referenced by disabled `ZLNetworkManager` / `SQLiteCookieDatabase`)
- **Local JARs**:
  - `fbreader/app/libs/`: `nanohttpd-2.0.5.jar` (dead at runtime: `DataService` is commented out in manifest), `httpmime-4.2.5.jar` (dead at runtime: network disabled), `pdfparse.jar` (metadata parser for external PDF plugin)
  - `fbreader/common/libs/`: `LingvoIntegration_2.5.2.12.jar`, `open-dictionary-api-1.2.1.jar` (legacy external dictionary SDKs; note `AndroidManifest.xml` lacks `<queries>` on API 30+ and `OpenDictionaryActivity` is commented out)
- **Third-Party Modules (`third-party/*`)**:
  - `:AmbilWarna` (live: color picker), `:SuperToasts` (live: `SuperActivityToast` footnote/bookmark bars), `:android-filechooser` (legacy `java.io.File` picker, broken outside app sandbox under Scoped Storage), `:drag-sort-listview` (**100% dead at runtime** — only referenced by commented-out `CatalogManagerActivity`)

---

## 2. Multi-Process & IPC Architecture

FBReader runs across **multiple Android OS processes** (defined via `android:process` in `fbreader/app/src/main/AndroidManifest.xml`), communicating via **AIDL bound services** and **package-scoped broadcasts**.

```mermaid
flowchart LR
    subgraph MainProc["Main Process (default)"]
        FBReader["FBReaderMolitfelnic<br/>(Main Reader Activity)"]
        FBApp["FBReaderApp"]
        SyncMgr["BundledBooksSyncManager"]
        TOC["TOCActivity / CancelActivity"]
        ApiSvc["ApiService"]
    end

    subgraph LibSvcProc["Process :libraryService"]
        LibSvc["LibraryService<br/>(LibraryInterface.Stub)"]
        BookColl["BookCollection"]
        SearchProvider["BookSearchHintProvider<br/>(ContentProvider)"]
        BooksDB[("books.db (WAL)<br/>(SQLiteBooksDatabase singleton)")]
    end

    subgraph CfgSvcProc["Process :configService"]
        CfgSvc["ConfigService<br/>(ConfigInterface.Stub)"]
        CfgDB[("config.db<br/>(SQLiteConfig)")]
    end

    subgraph LibUIProc["Process :library"]
        LibAct["LibraryActivity"]
        BookInfo["BookInfoActivity"]
        LocalSearch["LocalLibrarySearchActivity<br/>& LibrarySearchActivity"]
    end

    subgraph OtherProcs["Auxiliary Processes"]
        BookmarksProc[":bookmarks<br/>BookmarksActivity"]
        NetProc[":networkLibrary<br/>PreferenceActivity"]
        ImgProc[":imageView<br/>ImageViewActivity"]
        DataProc[":dataService<br/>DataService (HTTPD)"]
        ErrProc[":error & :crash<br/>Error/Crash Activities"]
    end

    FBReader -->|"BookCollectionShadow<br/>(LibraryInterface.aidl)"| LibSvc
    FBReader --> SyncMgr
    SyncMgr -->|"extracts to files/Books<br/>& reset(true)"| LibSvc
    LibAct -->|"BookCollectionShadow<br/>(LibraryInterface.aidl)"| LibSvc
    BookmarksProc -->|"BookCollectionShadow"| LibSvc

    FBReader -->|"ConfigShadow<br/>(ConfigInterface.aidl)"| CfgSvc
    LibSvc -->|"ConfigShadow"| CfgSvc
    NetProc -->|"ConfigShadow"| CfgSvc

    FBReader -->|"DataService.Connection<br/>(DataInterface.aidl)"| DataProc
    LibSvc -->|"DataService.Connection"| DataProc

    LibSvc --> BookColl --> BooksDB
    CfgSvc --> CfgDB

    LocalSearch -->|"ContentResolver IPC"| SearchProvider
    SearchProvider -->|"shared WAL connection"| BooksDB
    LocalSearch -->|"LOCAL_SEARCH_RESULT_VIEW"| FBReader

    LibSvc -.->|"Broadcast: LIBRARY_BOOK,<br/>LIBRARY_BUILD"| FBReader
    CfgSvc -.->|"Broadcast: CONFIG_OPTION_CHANGE"| FBReader
```

### AIDL Interfaces (9 Total)
| AIDL File | Module | Purpose |
| :--- | :--- | :--- |
| `LibraryInterface.aidl` | `:api` | Primary IPC between UI activities (`BookCollectionShadow`) and `LibraryService` (`:libraryService`) |
| `PositionWithTimestamp.aidl` | `:api` | Parcelable reading position for `LibraryInterface` |
| `ConfigInterface.aidl` | `:api` | Key/value settings IPC between `ConfigShadow` and `ConfigService` (`:configService`) |
| `ApiInterface.aidl` / `ApiObject.aidl` / `TextPosition.aidl` | `:api` | External/plugin FBReader API |
| `CoverReader.aidl` | `:api` | External format plugin cover reading |
| `DataInterface.aidl` | `:app` | Local HTTP data server (`DataService`, `:dataService` — **commented out in `AndroidManifest.xml:409`**, though `FBReaderMolitfelnic` and `LibraryService` still issue dead `bindService` calls) |
| `BookDownloaderInterface.aidl` | `:app` | Legacy network book downloader (disabled in manifest) |

> **Multi-Process Reality Check ([ADR-0007](adr/0007-multi-process-consolidation.md))**: Today **8 OS processes** are active (`default`, `:libraryService`, `:configService`, `:library`, `:bookmarks`, `:networkLibrary` [which hosts **only** `PreferenceActivity`!], `:imageView`, and `:error`/`:crash`). `SQLiteConfig.sendChangeEvent()` and `ApiServerImplementation.sendEvent()` currently omit `.setPackage(DEFAULT_PACKAGE)`. Consolidating to **1 App Process + `:crash`** is planned in [ADR-0007](adr/0007-multi-process-consolidation.md).

### SQLite Databases
1. **`books.db`** (singleton `SQLiteBooksDatabase` in `:libraryService`, WAL mode, shared by `LibraryService` and `BookSearchHintProvider`):
   - Fixed schema version `42` (user data preserved across all app upgrades; one-time `updateTables41()` migrates legacy `data/SDCard/Books/...` rows to `<filesDir>/Books/...`).
   - Tables: `Books`, `Files`, `Authors`, `BookAuthor`, `Tags`, `BookTag`, `Series`, `BookSeries`, `BookState` (reading positions), `Bookmarks`, `HighlightingStyle`, `Labels`, `BookLabel`, `BookHistory`, `BookUid`, `BookHash`, `Options`, etc.
   - Custom View: `BookSearchHintsV2` (owned by `SQLiteBooksDatabase`, joining `Books` and `Files` with clean relative `suggest_text_2` paths and `b.exists = 1`).
2. **`config.db`** (owned by `SQLiteConfig` in `:configService`):
   - Schema version `2`, single table `config(groupName, name, value)`.
   - Stores all `ZLOption` settings including `Files/BookCollectionVersion` (last synced APK `versionCode`) and `Files/BooksDirectory` (`<filesDir>/Books`).
3. **`cookie.db`** (`SQLiteCookieDatabase` in `romanesti_molitfelnic.network`): legacy HTTP cookie store.

---

## 3. Native C/C++ (NDK) Layer

Built via `ndkBuild` (`Android.mk`, `-j6`) across 4 ABIs (`armeabi-v7a`, `arm64-v8a`, `x86`, `x86_64`) in the single `fat` product flavor.

| Shared Library | Module | `Android.mk` Path | Functionality |
| :--- | :--- | :--- | :--- |
| `libLineBreak-v2.so` | `:app` | `fbreader/app/src/main/jni/Android.mk` | Unicode line-breaking (`liblinebreak-2.0`) |
| `libNativeFormats-v4.so` | `:text-formats` | `fbreader/text-formats/src/main/jni/Android.mk` | Core C++ eBook format parsers (EPUB/OEB, FB2, HTML/XHTML, MOBI/PDB, RTF, DOC, TXT), CSS parser, language detector, ZIP/GZIP streams, static `expat-2.0.1` |
| `libDeflatingDecompressor-v3.so` | `:zip-amse` | `fbreader/zip-amse/src/main/jni/Android.mk` | Native zlib inflate/decompression for `org.amse.ys.zip` |

> **16 KB Page Size & JNI Reflection Warning ([ADR-0008](adr/0008-native-jni-security-expat-upgrade-and-r8-enablement.md))**:
> - **16 KB Page Alignment**: Verified passing under NDK `31.0.16996043` (`PT_LOAD p_align = 0x4000` and 16 KB-aligned uncompressed APK ZIP offsets on all `arm64-v8a` and `x86_64` `.so` libraries). On `minSdk = 36+`, 32-bit `armeabi-v7a` and `x86` are dead weight ([ADR-0005](adr/0005-minimum-sdk-36-and-64bit-abi-baseline.md)).
> - **JNI Reflection & R8**: `libNativeFormats-v4.so` (`NativeFormats/android/AndroidUtil.cpp`) resolves Java classes (`ZLFile`, `ZLFileImage`, `FileInfo`, `FileEncryptionInfo`, `SystemInfo`, `FormatPlugin`, `NativeFormatPlugin`, `Encoding`, `AbstractBook`, `Book`, `BookModel`, `Tag`, etc.) by exact name/signature in `JNI_OnLoad`. Root `proguard.cfg` currently contains stale FBReader 1.x rules (`BookModelImpl`, `NativeBookModel`) and `-dontshrink` — see [ADR-0008](adr/0008-native-jni-security-expat-upgrade-and-r8-enablement.md) before enabling R8.

---

## 4. Core Reading & App-Private Bundled Books Flow

```mermaid
sequenceDiagram
    participant Act as FBReaderMolitfelnic (Main)
    participant Sync as BundledBooksSyncManager (Main)
    participant Cfg as ConfigService (:configService)
    participant Lib as LibraryService (:libraryService)
    participant DB as books.db (WAL, v42)

    Act->>Lib: BookCollectionShadow.bindToService() [chains Config.runOnConnect()]
    Note over Lib,DB: LibraryService opens SQLiteBooksDatabase.getInstance()<br/>Fixed schema v42 (WAL): migrates legacy asset rows via updateTables41()<br/>Preserves all bookmarks, BookState, BookLabel, BookHistory!
    Act->>Sync: syncIfNeeded(activity, collection, onComplete)
    Sync->>Cfg: Read Files/BookCollectionVersion
    alt APK versionCode != BookCollectionVersion or .bundled_manifest missing
        Note over Sync: Shows lifecycle-safe AlertDialog + ProgressBar on UI thread<br/>Extracts/diffs assets/data/SDCard/Books/** -> files/Books/**<br/>(skip unchanged via CRC32, atomic .tmp->rename, prune removed)
        Sync->>Cfg: Set Files/BookCollectionVersion = versionCode
        Sync->>Lib: collection.reset(true) [scans files/Books as ZLPhysicalFile]
    end
    Sync-->>Act: onComplete() on main thread
    Act->>Lib: Open last book or BookUtil.getFirstFile() (physical files/Books/...)
```

### Virtual Filesystem Dispatch (`ZLFile.createFileByPath`)
- Paths **starting with `/`** (all extracted books under `context.getFilesDir()/Books`) -> `ZLPhysicalFile` (real POSIX filesystem file; full `FileInfoSet.check()`, real SHA-1 hashing, direct native C++ `ZLUnixFileInputStream`).
- Paths **NOT starting with `/`** (only upstream `data/intro/intro-ro.epub` help book and UI resources) -> `ZLResourceFile` -> `ZLAndroidLibrary.AndroidAssetsFile` (clean upstream `AssetManager.open(getPath())`).

---

## 5. Fork Customizations Registry (`aplicatii.romanesti`)

| Area | Files | Behavior |
| :--- | :--- | :--- |
| **App-Private Bundled Books Sync** | `BundledBooksSyncManager.java`, `FBReaderMolitfelnic.java`, `Paths.java`, `ZLAndroidApplication.java`, `BookUtil.java` | Extracts bundled EPUBs from `assets/data/SDCard/Books/**` to `context.getFilesDir()/Books` on first launch/upgrade via CRC32 manifest diff + atomic writes; `Paths` points `BooksDirectory` to `<filesDir>/Books`; `BookUtil.getFirstFile()` resolves to extracted physical EPUB (fallback: `intro-ro.epub`). All 2018 Nicolae direct-from-asset workarounds (`readEntry()`, `ZERO_HASH` hack, `FileFirstLevelTree.addEmbeddedBooksDir()`, `CountDownLatch`, `drop_all()`) have been removed. |
| **Data-Preserving SQLite DB** | `SQLiteBooksDatabase.java`, `LibraryService.java` | Fixed schema version `42` with WAL mode and singleton connection shared inside `:libraryService`; `updateTables41()` migrates legacy `data/SDCard/Books/...` rows to physical paths preserving user data; topological `loadFileInfos()`. |
| **Custom Local Search** | `org/nicolae/search_molitfelnic/BookSearchHintProvider.java`, `LocalLibrarySearchActivity.java`, `res/xml/searchable_for_local_library_activity.xml` | ContentProvider running in `:libraryService` querying `BookSearchHintsV2` view in `books.db` for book title + folder suggestions and Romanian voice search; dispatches `LOCAL_SEARCH_RESULT_VIEW` to `FBReaderMolitfelnic`. |
| **Romanian Locale Lock** | `ZLTreeResource.java`, `ZLLanguageUtil.java`, `BookUtil.java` | Forces `Locale("ro", "RO")` and `"ro"` across UI strings and intro help files. |
| **Reader & UI Tweaks** | `FBReaderMolitfelnic.java`, `MenuData.java`, `PreferenceActivity.java`, `PageTurningOptions.java`, `TipsActivity.java`, `AndroidManifest.xml` | Sticky immersive fullscreen; flick-only default paging (`byFlick`); tips disabled; network library, OPDS catalogs, sync service, and external storage/internet permissions disabled. |
| **Temp Dir & Crash Reports** | `Paths.java`, `BugReportActivity.java` | Forces `TempDirectoryOption` to `context.getExternalCacheDir()` (fallback `getCacheDir()`); sends crash emails to `aplicatii.romanesti@gmail.com`. |
| **Android 13/14+ Fixes** | `FBReaderIntents.java`, `LibraryService.java`, `LocalLibrarySearchActivity.java`, `ConfigShadow.java`, `BookCollectionShadow.java`, `ApiClientImplementation.java` | Explicit `.setPackage(DEFAULT_PACKAGE)` on internal intents/broadcasts; `Context.RECEIVER_NOT_EXPORTED` on runtime broadcast receivers. |

---

## 6. White-Label Multi-App Build Pipeline

From the single `molitfelnic` branch, `scripts/molitfelnic_to_any_app.sh` transforms the codebase (via `perl`/`sed` token replacements and `git mv`) to build **13+ Android apps** (`Molitfelnic`, `Liturghier`, `ColindeUraturiPlugusor`, `BibliaOrtodoxa`, `BibliotecaOrtodoxa`, `BibliotecaOrtodoxa_bibliotecaortodoxa`, `Pidalion`, `Sinaxar`, `Triodul`, `Mineiele`, `VietileSfintilor`, etc.).

Builds can be run **both from Android Studio and via `scripts/dockerbuild.sh`**, producing both **APK** (`assembleRelease` / `assembleFatDebug`) and **AAB** (`bundleRelease`) bundles. Signing keys and passwords are controlled by `local.properties` (with home-directory presets `~/local.properties.docker` for Docker release APKs, `~/local.properties.docker.upload.aab` and `~/local.properties.upload` for Play Store AAB upload bundles, and `~/local.properties.outsidedocker` for Android Studio host builds). Official batch builds run in `/home/aplicatii-romanesti/FBReader-Android-2/scripts` (clean clone of `molitfelnic` branch — NOT `-dev`).

```mermaid
flowchart TD
    BooksZip["~/ToateCartile_EPUB_latest.zip<br/>+ ~/Books_with_HowTO/"] --> StageBooks["build_all_molitfelnic_based.sh<br/>populates ~/Books/"]
    StageBooks --> Loop["For each app in APPS_M_BASED"]
    Loop --> Reset["git reset --hard HEAD"]
    Reset --> Transform["molitfelnic_to_any_app.sh <App><br/>1. Copy icons (drawable-*dpi)<br/>2. Copy EPUBs from epubs.list -> assets/data/SDCard/Books/<br/>3. perl replace molitfelnic/Molitfelnic in .java/.xml/.gradle/.properties<br/>4. Patch BookUtil.java getFirstFile() path<br/>5. Rewrite strings.xml (app_name, search_hint)<br/>6. git mv 5 packages/classes"]
    Transform --> Docker["dockerbuild.sh <App><br/>Docker: mingc/android-build-box:1.29.0<br/>Mount ~/Android/Sdk -> /opt/android-sdk/"]
    Docker --> Apk["local.properties.docker<br/>./gradlew assembleRelease -> APK"]
    Docker --> Aab["local.properties.docker.upload.aab<br/>./gradlew bundleRelease -> AAB + native symbols"]
    Apk --> Reports["Build reports / errors:<br/>~/FBReader-Android-2/build/reports/"]
    Aab --> Reports
    Aab --> Outputs["Outputs symlinked in ~/ :<br/><App>.apk, <App>.aab, <App>-native-debug-symbols.zip"]
```

### Configured App Variants (`molitfelnic_to_any_app_res/`)
| Folder Name | Notes |
| :--- | :--- |
| `Molitfelnic` | Canonical template app (skips `git mv`) |
| `BibliotecaOrtodoxa_bibliotecaortodoxa` | **Special legacy package mapping**: strips `_molitfelnic`/`Molitfelnic`, maps `search_molitfelnic` -> `test`, `mfbreadermolitfelnic` -> `fbreader`, `FBReaderMolitfelnic` -> `FBReader` |
| `Apostolul`, `BibliaOrtodoxa`, `BibliotecaOrtodoxa`, `ColindeUraturiPlugusor`, `Evanghelia`, `Liturghier`, `Mineiele`, `Pidalion`, `Sinaxar`, `Triodul`, `VietileSfintilor` | Standard white-label variants driven by `name.metadata`, `epubs.list`, `epub_first_internal_path.list`, and `drawable-*dpi/fbreader.png` |
| `_Template` | Starter folder for adding new apps |
