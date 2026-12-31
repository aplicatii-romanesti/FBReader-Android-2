---
task_id: "T22"
title: "[T22] Deliver Pending Reader & Library UX Enhancements (RootTree Folder Top, Direct Book Tap, System Dark Mode & Theme Colors)"
epic: "Epic 5: Dead-Code Pruning, UI Framework Refresh & UX Backlog"
milestone: "Epic 5: Codebase Pruning, UI Refresh & UX Polish"
priority: "P3"
labels: ["priority:P3-polish", "epic:5-cleanup-ux", "area:sdk36-ui"]
findings: ["F-UX-01", "F-UX-02", "F-UX-03", "F-UX-04"]
adrs: ["ADR-0006"]
blocked_by: ["T21"]
unblocks: []
regime: "clean-core-plus-pbrand"
status: "TODO"
---

# [T22] Deliver Pending Reader & Library UX Enhancements (`RootTree` Folder Top, Direct Book Tap, System Dark Mode & Theme Colors)

## 1. Big-Picture Project & Epic Context
- **Project**: `FBReader-Android-2` — completing the long-standing UX improvements tracked since 2018 in [`TODO_aplicatii.romanesti.txt`](../../TODO_aplicatii.romanesti.txt) alongside Day/Night theme polish for both Clean OSS Core and the 13+ Orthodox eBook apps.
- **Epic 5 Role**: Resolves the final four UX & theming findings (`F-UX-01`, `F-UX-02`, `F-UX-03`, `F-UX-04`) cleanly via `brand_config.xml` and user-configurable `ZLOption` settings.

## 2. Mandatory Guardrails & Context to Read First
- **Read First**:
  - [`AGENTS.md`](../../AGENTS.md)
  - [`TODO_aplicatii.romanesti.txt`](../../TODO_aplicatii.romanesti.txt) (items #2, #4, #6)
  - [`docs/AUDIT_FINDINGS.md`](../AUDIT_FINDINGS.md) (`F-UX-01`, `F-UX-02`, `F-UX-03`, `F-UX-04`)
  - `RootTree.java`, `LibraryActivity.java`, `ViewOptions.java`, and `fbreader/app/src/main/res/layout/*.xml`
- **Strict Secrets Rule**: **NEVER** read `local.properties`, `local.properties.*`, `*.keystore`, or `*.jks`.

## 3. Detailed Implementation Specification

1. **Place Folder Tree (`Biblioteca` / `FileFirstLevelTree`) at Top of `RootTree` (`F-UX-01`)**:
   - In `RootTree.java:34-44`: add `library_file_tree_first` boolean in `brand_config.xml` (default `true` on white-label bundled apps where subfolders like `Slujbe/`, `Acatiste/`, `Biblia/` are the primary navigation hierarchy; configurable in Settings) so `new FileFirstLevelTree(this)` appears at the top of `LibraryActivity`.
2. **Direct Tap-to-Open Book in `LibraryActivity` (`F-UX-02`)**:
   - Add `ZLBooleanOption OpenBookDirectlyFromLibraryOption` (default driven by `@bool/open_book_directly_from_library`: `true` on white-label apps, `true` or user-toggleable in Settings on Clean Core).
   - In `LibraryActivity` item click: when `OpenBookDirectlyFromLibraryOption.getValue()` is `true`, call `FBReader.openBookActivity(this, book, null)` directly instead of `showBookInfo(book)` (`BookInfoActivity` remains one tap away via the long-press context menu!).
3. **Follow System Dark Mode (`UI_MODE_NIGHT_MASK`) for Default `ColorProfile` (`F-UX-03`)**:
   - In `ViewOptions` (`ColorProfileOption`): when no explicit user override has been saved yet (or when a `"Follow system"` toggle is enabled), initialize the active profile from `Configuration.uiMode & Configuration.UI_MODE_NIGHT_MASK` (`UI_MODE_NIGHT_YES` -> `ColorProfile.NIGHT`, else `ColorProfile.DAY`), while preserving instant manual Day/Night switching from the reader toolbar/menu.
4. **Replace Hardcoded `#FFFFFF` Text Colors Across 22 XML Layouts (`F-UX-04`)**:
   - Replace hardcoded `android:textColor="#FFFFFF"` across the 22 dialog/list XML layouts in `fbreader/app/src/main/res/layout/` (`book_info.xml`, `book_info_pair.xml`, `bookmark_item.xml`, `cancel_item.xml`, `library_tree_item.xml`, `toc_tree_item.xml`, `style_item.xml`, `navigation_panel.xml`, etc.) with theme attributes (`?android:attr/textColorPrimary` / `?android:attr/textColorSecondary`) backed by a consistent DayNight `AppCompat` theme so text never turns white-on-white in light mode or black-on-black in dark mode.

## 4. Mandatory Automated Tests & Verification Gate
1. **Write `LibraryAndThemeUxTest.java` (`fbreader/app/src/test/java/...`, Robolectric)**:
   - Verify `RootTree` places `FileFirstLevelTree` at index `0` when `library_file_tree_first == true`.
   - Verify tapping a `BookTree` item in `LibraryActivity` launches `FBReader` directly (`Action.VIEW` with book extra) when `OpenBookDirectlyFromLibraryOption == true`, and launches `BookInfoActivity` when `false`.
   - Verify fresh install under `Configuration.UI_MODE_NIGHT_YES` selects `ColorProfile.NIGHT` and `UI_MODE_NIGHT_NO` selects `ColorProfile.DAY`.
   - Static XML audit test confirming zero `android:textColor="#FFFFFF"` literals remain in theme-dependent list/dialog item layouts.
2. **Execute Full Final Verification Suite**:
   - `./gradlew clean testFatDebugUnitTest :app:lintFatDebug :app:assembleFatDebug`
   - `./scripts/verify_release_contracts.sh CleanCore fbreader/app/build/outputs/apk/fat/debug/app-fat-debug.apk`
   - `./gradlew -Pbrand=Liturghier -PallowEmptyBooks=true :app:assembleFatDebug && ./scripts/verify_release_contracts.sh Liturghier fbreader/app/build/outputs/apk/fat/debug/app-fat-debug.apk`

## 5. Definition of Done
- [ ] All 4 UX & theming improvements (`RootTree` top folder tree, direct book opening on tap, system Dark Mode sync, and theme-resolved XML text colors) are implemented and unit-tested.
- [ ] Clean Core and White-Label contract checks pass 100%.
- [ ] Task marked `DONE` in `docs/tasks/T22-reader-and-library-ux-enhancements.md` and `docs/tasks/README.md`.
