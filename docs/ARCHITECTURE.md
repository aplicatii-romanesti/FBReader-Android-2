# Architecture & Dependency Reference — FBReader-Android-2 (`aplicatii.romanesti`)

This document provides the complete technical map of the project: Gradle module dependencies, multi-process Android IPC architecture, JNI/NDK native libraries, SQLite databases, fork customizations, and the multi-app white-label build pipeline.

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
  - `androidx.legacy:legacy-support-v4:1.0.0` (`:app`, `:drag-sort-listview`)
  - `com.googlecode.json-simple:json-simple:1.1.1` (`:app`, `:common`)
  - `useLibrary 'org.apache.http.legacy'` (`:app`)
- **Local JARs**:
  - `fbreader/app/libs/`: `nanohttpd-2.0.5.jar`, `httpmime-4.2.5.jar`, `pdfparse.jar`
  - `fbreader/common/libs/`: `LingvoIntegration_2.5.2.12.jar`, `open-dictionary-api-1.2.1.jar`

---

## 2. Multi-Process & IPC Architecture

FBReader runs across **multiple Android OS processes** (defined via `android:process` in `fbreader/app/src/main/AndroidManifest.xml`), communicating via **AIDL bound services** and **package-scoped broadcasts**.

```mermaid
flowchart LR
    subgraph MainProc["Main Process (default)"]
        FBReader["FBReaderMolitfelnic<br/>(Main Reader Activity)"]
        FBApp["FBReaderApp"]
        SearchProvider["BookSearchHintProvider<br/>(ContentProvider)"]
        TOC["TOCActivity / CancelActivity"]
        ApiSvc["ApiService"]
    end

    subgraph LibSvcProc["Process :libraryService"]
        LibSvc["LibraryService<br/>(LibraryInterface.Stub)"]
        BookColl["BookCollection"]
        BooksDB[("books.db<br/>(SQLiteBooksDatabase)")]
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
    LibAct -->|"BookCollectionShadow<br/>(LibraryInterface.aidl)"| LibSvc
    BookmarksProc -->|"BookCollectionShadow"| LibSvc

    FBReader -->|"ConfigShadow<br/>(ConfigInterface.aidl)"| CfgSvc
    LibSvc -->|"ConfigShadow"| CfgSvc
    NetProc -->|"ConfigShadow"| CfgSvc

    FBReader -->|"DataService.Connection<br/>(DataInterface.aidl)"| DataProc
    LibSvc -->|"DataService.Connection"| DataProc

    LibSvc --> BookColl --> BooksDB
    CfgSvc --> CfgDB

    LocalSearch -->|"ContentResolver query"| SearchProvider
    SearchProvider -.->|"DIRECT SQLite open<br/>(cross-process lock risk!)"| BooksDB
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
| `DataInterface.aidl` | `:app` | Local HTTP data server (`DataService`, `:dataService`) |
| `BookDownloaderInterface.aidl` | `:app` | Legacy network book downloader (disabled in manifest) |

### SQLite Databases
1. **`books.db`** (owned by `SQLiteBooksDatabase` in `:libraryService`, ALSO opened directly by `BookSearchHintProvider` in main process):
   - Tables: `Books`, `Files`, `Authors`, `BookAuthor`, `Tags`, `BookTag`, `Series`, `BookSeries`, `BookState` (reading positions), `Bookmarks`, `HighlightingStyle`, `Labels`, `BookLabel`, `BookHistory`, `BookUid`, `BookHash`, `Options`, etc.
   - Custom View: `BookSearchHintsV2` (created lazily by `BookSearchHintProvider`, joining `Books` and `Files`).
2. **`config.db`** (owned by `SQLiteConfig` in `:configService`):
   - Schema version `2`, single table `config(groupName, name, value)`.
   - Stores all `ZLOption` settings including `Files/BookCollectionVersion` (the APK `versionCode` last indexed by `FBReaderApp.copyBooksToSDCard`).
3. **`cookie.db`** (`SQLiteCookieDatabase` in `romanesti_molitfelnic.network`): legacy HTTP cookie store.

---

## 3. Native C/C++ (NDK) Layer

Built via `ndkBuild` (`Android.mk`, `-j6`) across 4 ABIs (`armeabi-v7a`, `arm64-v8a`, `x86`, `x86_64`) in the single `fat` product flavor.

| Shared Library | Module | `Android.mk` Path | Functionality |
| :--- | :--- | :--- | :--- |
| `libLineBreak-v2.so` | `:app` | `fbreader/app/src/main/jni/Android.mk` | Unicode line-breaking (`liblinebreak-2.0`) |
| `libNativeFormats-v4.so` | `:text-formats` | `fbreader/text-formats/src/main/jni/Android.mk` | Core C++ eBook format parsers (EPUB/OEB, FB2, HTML/XHTML, MOBI/PDB, RTF, DOC, TXT), CSS parser, language detector, ZIP/GZIP streams, static `expat-2.0.1` |
| `libDeflatingDecompressor-v3.so` | `:zip-amse` | `fbreader/zip-amse/src/main/jni/Android.mk` | Native zlib inflate/decompression for `org.amse.ys.zip` |

> **JNI Reflection Warning**: `libNativeFormats-v4.so` invokes Java classes (`ZLibrary`, `ZLFile`, `ZLFileImage`, `PluginCollection`, `NativeFormatPlugin`, `Encoding`, `Paths`, `Book`, `ZLTextPlainModel$EntryIteratorImpl`, etc.) by exact name/signature via JNI. See `proguard.cfg` for the complete list of JNI-referenced Java symbols.

---

## 4. Core Reading & Embedded Asset Flow

```mermaid
sequenceDiagram
    participant Act as FBReaderMolitfelnic (Main)
    participant App as FBReaderApp (Main)
    participant Cfg as ConfigService (:configService)
    participant Lib as LibraryService (:libraryService)
    participant DB as books.db
    participant Search as BookSearchHintProvider (Main)

    Act->>Cfg: Config.Instance().runOnConnect() -> countDown()
    Act->>Lib: BookCollectionShadow.bindToService()
    Note over Lib,DB: LibraryService opens SQLiteBooksDatabase<br/>if db.version < BuildConfig.VERSION_CODE:<br/>drop_all() wipes ENTIRE books.db!
    Act->>App: copyBooksToSDCard(this) [after config latch]
    Note over App: Shows ProgressDialog & counts assets/data/SDCard<br/>on UI thread BEFORE checking TestIfCopyIsRequired()
    App->>Cfg: Read Files/BookCollectionVersion
    alt APK versionCode > BookCollectionVersion
        loop For every file in assets/data/SDCard/**
            App->>Lib: Collection.getBookByFile("data/SDCard/...")
            Lib->>DB: Insert FileInfo + Book metadata (ZLResourceFile)
            App->>Lib: Collection.saveBook(book)
        end
        App->>Cfg: Set Files/BookCollectionVersion = versionCode
        App->>Search: provider.resetDbConnection()
    end
    App->>Lib: Open last book or BookUtil.getFirstFile()
```

### Virtual Filesystem Dispatch (`ZLFile.createFileByPath`)
- Paths **starting with `/`** -> `ZLPhysicalFile` (real POSIX filesystem file; supports `FileInfoSet.check()`, SHA-1 hashing, direct native C++ `ZLUnixFileInputStream`).
- Paths **NOT starting with `/`** (e.g., `data/SDCard/Books/...`) -> `ZLResourceFile` -> `ZLAndroidLibrary.AndroidAssetsFile` (reads APK assets via `AssetManager`; `getPhysicalFile()` returns `null`, native C++ falls back to JNI `JavaInputStream`).

---

## 5. Fork Customizations Registry (`aplicatii.romanesti`)

| Area | Files | Behavior |
| :--- | :--- | :--- |
| **Embedded Books Registration** | `FBReaderApp.java`, `FBReaderMolitfelnic.java`, `Paths.java`, `FileFirstLevelTree.java`, `BookUtil.java` | Walks `assets/data/SDCard` and registers EPUBs as `ZLResourceFile`s; tracks last-indexed `versionCode` in `config.db` (`Files/BookCollectionVersion`); exposes `data/SDCard` in file browser; `BookUtil.getFirstFile()` opens app's primary EPUB (fallback: `intro-ro.epub`). |
| **DB Full Reset on Upgrade** | `SQLiteBooksDatabase.java` | Uses `BuildConfig.VERSION_CODE` as SQLite DB version and calls `drop_all()` on any version increment. Made class `public` for `BookSearchHintProvider`. |
| **Custom Local Search** | `org/nicolae/search_molitfelnic/BookSearchHintProvider.java`, `LocalLibrarySearchActivity.java`, `res/xml/searchable_for_local_library_activity.xml` | ContentProvider querying `BookSearchHintsV2` view in `books.db` for book title + folder suggestions and Romanian voice search; dispatches `LOCAL_SEARCH_RESULT_VIEW` to `FBReaderMolitfelnic`. |
| **Romanian Locale Lock** | `ZLTreeResource.java`, `ZLLanguageUtil.java`, `BookUtil.java` | Forces `Locale("ro", "RO")` and `"ro"` across UI strings and intro help files. |
| **Reader & UI Tweaks** | `FBReaderMolitfelnic.java`, `MenuData.java`, `PreferenceActivity.java`, `PageTurningOptions.java`, `TipsActivity.java`, `AndroidManifest.xml` | Sticky immersive fullscreen; flick-only default paging (`byFlick`); tips disabled; network library, OPDS catalogs, sync service, and external storage/internet permissions disabled. |
| **Temp Dir & Crash Reports** | `Paths.java`, `BugReportActivity.java` | Forces `TempDirectoryOption` to `context.getExternalCacheDir()` (avoiding `/sdcard/.FBReader`); sends crash emails to `aplicatii.romanesti@gmail.com`. |
| **Android 13/14+ Fixes** | `FBReaderIntents.java`, `LocalLibrarySearchActivity.java`, `ConfigShadow.java`, `BookCollectionShadow.java`, `ApiClientImplementation.java` | Explicit `.setPackage(DEFAULT_PACKAGE)` on internal intents; `Context.RECEIVER_NOT_EXPORTED` on runtime broadcast receivers. |

---

## 6. White-Label Multi-App Build Pipeline

Official builds run in `/home/aplicatii-romanesti/FBReader-Android-2/scripts` (clean clone of `molitfelnic` branch — NOT `-dev`).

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
