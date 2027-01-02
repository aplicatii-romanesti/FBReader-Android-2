---
task_id: "T14"
title: "[T14] Extract Declarative brand_config.xml, Dynamic BookSearchHintProvider Authority & Centralized Intent Actions"
epic: "Epic 3: Clean OSS Core Decoupling & Zero-Mutation -Pbrand Overlays"
milestone: "Epic 3: Clean OSS Core & -Pbrand White-Label Engine"
priority: "P1"
labels: ["priority:P1-high", "epic:3-clean-core-whitelabel", "area:whitelabel"]
findings: ["F-WL-03", "F-WL-04", "F-WL-05", "F-WL-06"]
adrs: ["ADR-0006"]
blocked_by: ["T08", "T13"]
unblocks: ["T15"]
regime: "transition-pre-package-rename"
status: "DONE"
---

# [T14] Extract Declarative `brand_config.xml`, Dynamic `BookSearchHintProvider` Authority & Centralized Intent Actions

## 1. Big-Picture Project & Epic Context
- **Project**: `FBReader-Android-2` — transitioning from a `Molitfelnic`-hardcoded source tree mutated by `perl` regexes to a **clean, brand-neutral Open-Source `FBReader-Android-2` core** that builds all **13+ Google Play Orthodox apps** via `-Pbrand=<App>` overlays ([ADR-0006](../adr/0006-clean-core-decoupling-and-zero-mutation-whitelabel-overlays.md)).
- **Epic 3 Role (Step 1 of 4)**: Before renaming Java packages/classes in `T15`, `T14` cleanly extracts **every behavioral and string customization** (`F-WL-03`, `F-WL-04`, `F-WL-05`, `F-WL-06`) out of hardcoded Java/XML logic into declarative Android resources (`res/values/brand_config.xml`) and `:api` `BuildConfig` fields. Doing this *before* `git mv` isolates behavioral decoupling from mass package movement, making both commits easy to review and 100% testable!

## 2. Mandatory Guardrails & Context to Read First
- **Read First**:
  - [`AGENTS.md`](../../AGENTS.md)
  - [`docs/adr/0006-clean-core-decoupling-and-zero-mutation-whitelabel-overlays.md`](../adr/0006-clean-core-decoupling-and-zero-mutation-whitelabel-overlays.md)
  - [`docs/HISTORY_AND_DIVERGENCE.md`](../HISTORY_AND_DIVERGENCE.md) (§3 **Bucket C** items 4–14 — complete file-by-file checklist!)
  - [`docs/AUDIT_FINDINGS.md`](../AUDIT_FINDINGS.md) (`F-WL-03`, `F-WL-04`, `F-WL-05`, `F-WL-06`)
- **Strict Secrets Rule**: **NEVER** read `local.properties`, `local.properties.*`, `*.keystore`, or `*.jks`.

## 3. Detailed Implementation Specification

1. **Fix `BookSearchHintProvider` Static `<clinit>` `UriMatcher` Trap (`F-WL-03`)**:
   - In [`BookSearchHintProvider.java`](../../fbreader/app/src/main/java/org/nicolae/search_molitfelnic/BookSearchHintProvider.java) (`line 35`):
     - Currently `private static final UriMatcher sURIMatcher = buildUriMatcher();` runs at class-load time using a static `AUTHORITY` string.
     - Refactor to an instance `private volatile UriMatcher myUriMatcher;` initialized inside `@Override public void attachInfo(Context context, ProviderInfo info)` using `info.authority` (before calling `super.attachInfo(context, info)` — note Android calls `onCreate()` *inside* `super.attachInfo()`, so assign `myAuthority` and `myUriMatcher` **before** `super.attachInfo(context, info)`!).
     - Update [`searchable_for_local_library_activity.xml`](../../fbreader/app/src/main/res/xml/searchable_for_local_library_activity.xml) to read `android:searchSuggestAuthority="@string/search_suggest_authority"`, `android:searchSuggestIntentAction="@string/search_suggest_intent_action"`, `android:searchSettingsDescription="@string/search_settings_description"`, `android:voicePromptText="@string/search_voice_prompt"`, and `android:voiceLanguage="@string/search_voice_language"`.

2. **Centralize All Scattered Intent Action Prefixes (`F-WL-04`)**:
   - Expose `BuildConfig.FBREADER_DEFAULT_PACKAGE` and `BuildConfig.FBREADER_ACTION_PREFIX` in `:api/build.gradle`.
   - Update [`FBReaderIntents.java`](../../fbreader/api/src/main/java/org/geometerplus/android/fbreader/api/FBReaderIntents.java) so `DEFAULT_PACKAGE = BuildConfig.FBREADER_DEFAULT_PACKAGE` and every `Action.*` constant derives from `ACTION_PREFIX = BuildConfig.FBREADER_ACTION_PREFIX` (e.g. `ACTION_PREFIX + ".VIEW"`).
   - Replace hardcoded `"android.mfbreadermolitfelnic.action.*"` literals in the 5 scattered classes with `FBReaderIntents.ACTION_PREFIX + "..."`:
     1. `fbreader/app/src/main/java/org/geometerplus/android/fbreader/api/PluginApi.java` (2 hits)
     2. `fbreader/app/src/main/java/org/geometerplus/android/fbreader/network/Util.java` (7 hits)
     3. `fbreader/app/src/main/java/org/geometerplus/android/fbreader/tips/TipsActivity.java` (2 hits)
     4. `fbreader/app/src/main/java/org/geometerplus/android/fbreader/tree/TreeActivity.java` (1 hit)
     5. `fbreader/app/src/main/java/org/nicolae/search_molitfelnic/LocalLibrarySearchActivity.java` (2 hits)

3. **Create `fbreader/app/src/main/res/values/brand_config.xml` & Wire All Behavioral Hooks (`F-WL-05`, `F-WL-06`)**:
   - Create `BrandConfig` helper (initialized once in `ZLAndroidApplication.onCreate(Context)` so non-Context classes like `BookUtil`, `ZLTreeResource`, `ZLLanguageUtil`, `PageTurningOptions`, `MenuData`, and `ZLTextBaseStyle` can read configured values cleanly!):
     - `first_bundled_book_path` (`string`): read by `BookUtil.getFirstFile()` — when non-empty, resolves via `resolveExtractedBundledBook()` / `ZLResourceFile`; when empty (`""`), falls back directly to `BookUtil.getHelpFile()`!
     - `forced_locale` (`string`, e.g. `""` vs `"ro_RO"`): read by `ZLTreeResource`, `ZLLanguageUtil`, and `BookUtil.getHelpFile()` — only calls `Locale.setDefault(...)` / overrides system language when `forced_locale` is non-empty!
     - `crash_report_email` (`string`), `about_website_url` (`string`): read by `BugReportActivity` (`:common`) and `BookReadingErrorActivity` (`:app`).
     - `default_finger_scrolling` (`string`, `"byTapAndFlick"` vs `"byFlick"`): read by `PageTurningOptions`.
     - `default_font_scale` (`string`/`float`, `"1.0"` vs `"1.5"`): read by `ZLTextBaseStyle`.
     - `default_screen_brightness` (`integer`, `0` vs `75`): read by `ZLAndroidLibrary`.
     - `enable_immersive_sticky` (`bool`), `enable_clutter_free_menu` (`bool`), `enable_network_library` (`bool`), `enable_tips` (`bool`), `enable_external_file_intents` (`bool`).
   - Localize `BundledBooksSyncManager.java`'s hardcoded Romanian dialog strings (`"Actualizare bibliotecă"`, `"Se pregătesc cărțile incluse (%1$d / %2$d)..."`) into `strings.xml` (`values/strings.xml` English default + `values-ro/strings.xml` Romanian translation!).

## 4. Mandatory Automated Tests & Verification Gate
1. **Write `BrandConfigAndDynamicProviderTest.java` (`fbreader/app/src/test/java/...`, Robolectric)**:
   - Instantiate `BookSearchHintProvider`, call `attachInfo(context, providerInfoWithAuthority("org.custom.brand.BookSearchHintProvider"))`, and assert `getType(...)` / `query(...)` matches `content://org.custom.brand.BookSearchHintProvider/search_suggest_query/test` and rejects unrelated authorities.
   - Test `BrandConfig` + `BookUtil.getFirstFile()` when `first_bundled_book_path` is `""` (returns localized `data/intro/intro-*.epub`) vs `"data/SDCard/Books/Test.epub"` (resolves physical `<filesDir>/Books/Test.epub`).
   - Test `forced_locale = ""` (preserves `Locale.US` / `Locale.GERMANY`) vs `"ro_RO"` (locks `ro_RO`).
   - Assert via static grep test that **zero** `.java` files outside `FBReaderIntents` / `BuildConfig` contain `"mfbreader"`.
2. **Execute Verification Suite**:
   - `analyze_file` on all modified Java and XML files.
   - `./gradlew testFatDebugUnitTest :app:lintFatDebug :app:assembleFatDebug`

## 5. Definition of Done
- [x] All 16 behavioral/string brand hardcodings are driven cleanly from `brand_config.xml` + `:api` `BuildConfig`.
- [x] `BookSearchHintProvider` resolves any manifest authority dynamically via `attachInfo()`.
- [x] All unit tests and `:app:lintFatDebug` pass.
- [x] Task marked `DONE` in `docs/tasks/T14-declarative-brand-config-and-dynamic-authority.md` and `docs/tasks/README.md`.
