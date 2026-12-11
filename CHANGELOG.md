# Changelog

All notable changes to **拾曜Obsiclip** are documented in this file.

## [1.2.0] - 2026-12-11

### Added
- **Redesigned Settings UI**: Organized into four intent-driven groups (*Obsidian & Notes*, *Cleaning & Rules*, *Activity & Import*, *App*) with a top quick-jump search bar (`SettingsSearch`), live one-line summaries on collapsed cards, animated progressive disclosure, context-aware attention banners (pending Kindle import, queued outbox, blank vault), polished empty states, and optimistic text inputs.
- **One-tap Undo on delete**: Deleting destinations, books, output formats, or custom rules now shows a Snackbar with an **Undo** action that restores the item and its linked references (`defaultTargetId`, target `formatId`, and per-app rule mappings).
- **Live rule & format previews**: Test sample text line-by-line inside the custom rule editor (`Cleanup.inspect`) and preview rendered Markdown live inside the output format editor.
- **History filtering & actions**: Filter history records by status, destination, and search query (`HistoryFilter`), with one-tap Copy and Load into Editor actions.
- **Quick cleanup chips & BackHandler**: Toggle common cleanup stages inline on the share screen and navigate back cleanly from Settings/History via system Back.
- **Path validation**: Real-time path template validation (`Template.pathProblem`) catches invalid or unresolved target paths before writing.
- **Unit tests**: Expanded pure-Kotlin JVM test suite from 42 to 54 tests (`Cleanup`, `Template`, `HistoryFilter`, `SettingsSearch`, etc.).

### Fixed
- Isolated the `stripBoilerplate` toggle so toggling it no longer affects unrelated cleanup stages.
- Persisted batch-imported Kindle highlights into send history.
- Fixed initial database seed race condition and `sortOrder` assignment when adding new output formats.

### Changed
- Reorganized repository documentation: moved screenshots into `docs/screenshots/`, migrated technical architecture notes to `docs/ARCHITECTURE.md`, and refreshed `README.md` / `README.zh.md`.

## [1.1.0] - 2026-10-08

### Added
- Full **English and 简体中文** bilingual UI with zero hard-coded strings.
- In-app **Language** setting (System default / English / 简体中文) applied immediately without losing in-progress edits.
- Release APK signing configuration via `keystore.properties` (with debug builds working out of the box without it).
- AGPL-3.0 license and bilingual `README.md` / `README.zh.md`.

## [1.0.0] - 2026-10-08

### Added
- Universal Android share target and **"Process text"** integration for cleaning and appending passages to Obsidian via `obsidian://adv-uri` and `obsidian://new`.
- Independent **Destinations** (with `{title}` path templates) and **Books** metadata, both supporting long-press drag-and-drop reordering.
- Output format presets, custom regex cleaning profiles, per-app rule bindings, Direct Share shortcuts, Quick Settings tile, clipboard fallback (>16 KB), and return-to-source via `x-success`.
- Experimental **Kindle Notebook Collector** (Accessibility-based batch capture with review screen, three-state `CollectorStatus`, and background tree reading).
- History log and offline outbox queue.
