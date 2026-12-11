# Architecture & Technical Notes

Technical design, Obsidian URI quirks, and codebase layout for **拾曜Obsiclip**.

## Overview

An Android share target: any app's share sheet (or its "Process text" toolbar) can hand
over a highlight or a whole note; Obsiclip cleans it, renders it into a quote, and appends
it to a named note in an Obsidian vault via `obsidian://`.

The design started around one real workflow: sharing a highlight from a reading app and
having it land under `## Quotes worth keeping` in the right book note, without typing
anything.

## Build

If `java`, `gradle`, or `adb` are not on `PATH`, use absolute paths:

```bash
export JAVA_HOME="D:/DevEnv/AndroidStudioMy/jbr"          # Android Studio's bundled JBR 21
./gradlew :app:testDebugUnitTest                          # 54 pure-logic tests, no device needed
./gradlew :app:assembleDebug
"$LOCALAPPDATA/Android/Sdk/platform-tools/adb.exe" install -r app/build/outputs/apk/debug/app-debug.apk
```

Version matrix is pinned to the local Gradle cache for offline builds: **AGP 8.2.2,
Kotlin 1.9.22, KSP 1.9.22-1.0.17, Compose compiler 1.5.10, Compose BOM 2024.02.00,
compileSdk/targetSdk 34, minSdk 26.**

The Gradle wrapper points at the Tencent mirror rather than `services.gradle.org`.
AGP 8.2.2 caps `compileSdk` at 34; raising it requires raising AGP.

Installing over USB on HyperOS / MIUI devices requires accepting the on-screen confirmation;
`INSTALL_FAILED_USER_RESTRICTED` means the prompt was missed, not that the APK is bad.

## The Obsidian Write Path

Both URI pathways were verified on device (Android 16, HyperOS, Obsidian + Advanced URI
plugin). Several behaviors below are undocumented upstream.

**`obsidian://new`** (built-in)
- Auto-creates missing parent directories.
- `append=true` is **mandatory**. Without it, writing to a file that already exists is a
  **silent no-op** — no error, no change.
- `append=true` on a missing file creates it, making it a natural upsert.
- Inserts its own `\n\n` before the appended content, so the payload must not start with
  a blank line.
- Has **no** heading parameter, and does **not** fire `x-success` on mobile.

**`obsidian://adv-uri`** (Advanced URI plugin)
- `heading=<name>&mode=append` appends at the end of that section — before whatever
  section follows. This is the only way to hit `## Quotes worth keeping`.
- **If the heading does not exist, it writes nothing and reports nothing.** `x-error`
  does not fire either. This failure is undetectable, so it must be *prevented* via the
  skeleton action.
- `separator=` controls what is inserted before the payload (default a single `\n`;
  Obsiclip passes `\n\n` so both paths separate entries identically).
- `clipboard=true` makes it read the payload off the clipboard instead of the URI.
- Fires `x-success` on mobile — but **also fires it on the missing-heading no-op**, so it
  proves only "the plugin ran", never "the write happened".

## Design Invariants

- **Never write directly to vault files.** All writes go through `obsidian://` so Obsidian
  keeps its own internal links, graph, and search index consistent.
- **Hard-wrapped vs. deliberate line breaks are indistinguishable.** `unwrapLines` is
  switchable and refuses to touch list- or heading-shaped lines. Do not make it
  unconditional.
- **Source-profile rules must demand an explicit marker** (share-chrome phrase, leading
  attribution dash, label-colon-link). A loose rule like "line contains amazon" silently
  eats a highlight *about* Amazon, which is worse than under-cleaning.
- The `## Quotes worth keeping` heading is a **vault convention**, matching
  `Templates/Book.md` and `Templates/Reading Note.md`. Changing the default causes new
  writes to land in a section the vault's live views do not read.

## Code Layout

```
domain/     pure Kotlin, no Android — the whole pipeline, covered by JVM tests
  Cleanup        the ordered stages that turn shared text into quote text (+ inspect() for live previews)
  Template       {placeholder} rendering, with empty-value pruning & pathProblem() validation
  ObsidianUri    builds both URIs; percent-encoding rules live here
  SourceProfile  share-chrome rules (universal) plus Kindle's own
  UserProfile    compiles the rules a user wrote, naming the ones that do not parse
  HistoryFilter  pure status/target/query filter for history records
  SettingsSearch multi-token case-insensitive matcher for settings quick-jump search
send/       ObsidianSender: dispatch, clipboard fallback above 16k chars, failure kinds
            ShareShortcuts: pushes saved targets as Direct Share targets
data/       Room (targets/books/formats/profiles/app_profiles/history/outbox) + DataStore
            LanguageStore: the app-language choice, in SharedPreferences because
            attachBaseContext has to read it before a DataStore flow can be collected
ui/         Compose: ShareScreen, SettingsScreen, AddTargetDialog, AddBookDialog,
            ProfileEditorDialog, SettingsFormats, SettingsProfiles, HistoryScreen,
            Reorderable, QuoteTileService
```

`domain/` deliberately has zero Android dependencies so the entire pipeline stays testable
on the JVM without a device.

### Locale Handling

The app language is installed in `attachBaseContext` rather than through `LocaleManager`
(API 33+ only), so one code path behaves identically on every supported Android version.
Changing the language calls `recreate()` to re-run that override.

Because `stringResource` reads from the active context, any text already formatted into a
string and stored in `ShareUiState` would freeze in the old language. State therefore
carries semantic enums (such as `OriginKind`), and composables render the localized text.

### Targets vs. Books

A capture pairs two independent axes:

- **A target is where it goes** — path template, section heading, output format. Because
  the path is a template, one `30-Reading/Book/{title}.md` target serves every book rather
  than duplicating a destination per title.
- **A book is what is being read** — title, author, year, and nothing else. It fills
  `{title}`, `{author}`, and `{year}` without dictating storage location.

Book titles are never inferred from shared text, because a single misread title would file
a highlight into a stray duplicate note beside the real one.

**Output template precedence (most specific first):** destination's chosen format preset >
rule set's custom template > global default template.

### Return-to-Source Flow & Activity Lifecycle

Obsidian is always brought to the foreground to process an `obsidian://` URI. When
"Return to source app after write" is enabled, Obsidian's `x-success` callback invokes
`sharetoobsi://` (`isReturnCallback` in `MainActivity`), which immediately returns focus
to the originating app. `WriteRequest.silent` is reserved for note skeleton creation.

Because the activity outlives a write, anything left on screen when reopened is stale;
adopting the clipboard overwrites it. Re-entering from the launcher while alive arrives
via `onNewIntent` rather than `onCreate`, so the tile and launcher icon each handle their
own entry path.

### Room Migrations

Room migrations are hand-written and validated against the live schema on open:
- A non-null column without `@ColumnInfo(defaultValue)` must be created without `DEFAULT`.
- `ALTER TABLE ADD COLUMN` on a non-null column requires a `DEFAULT`.
- Dropping a column requires table rebuild-copy-rename for older SQLite versions.
Always verify schema changes on a real device.

## The Kindle Collector

Kindle blocks selecting long passages in its reader view, so both sharing and copying fail.
On Kindle's Notebook / Highlights screen, however, every highlight sits in Android's
accessibility tree as plain text.

Key lessons verified on device:

- **Never read the window tree from `onAccessibilityEvent`.** That callback runs on the
  service's main thread; blocking tree reads stall the entire accessibility pipeline (up to
  5-second gaps when another window is on top). Inspect only the event's own fields in the
  callback and offload throttled tree reads to a background thread.
- **"Switched on" is not "running".** System settings can list the service as enabled
  while `dumpsys accessibility` reports `Bound services:{}`. `CollectorStatus` therefore
  models three states instead of a boolean.
- **A finished run must be discoverable in Settings as well as notifications.** Dismissing
  the completion notification previously left collected highlights stranded in storage.

Two intent subtleties: the collection notification fires an `ACTION_MAIN` intent with no
text (identical to a launcher tap) and must be checked before the launcher branch; writes
without a source app (clipboard, tile, batch) clear any remembered source and only close
if Obsidian actually opened.

Node identification is structural rather than wording-based so it works across locales:
a quote is the longest leaf text, the notebook is a scrollable list containing several of
them, the Activity class name starts a run, and a refused scroll marks the end of the list.

## Known Gaps

- The collector's length floor heuristic is unverified against notebooks containing very
  short highlights; quotes below the floor could be skipped silently.
- `x-success` is used only to return the user to the source app and is not treated as a
  verified write receipt, because Advanced URI also fires it on a missing-heading no-op.
