# 拾曜Obsiclip

> **English** · [中文](README.zh.md)

An Android share bridge for **any app**. Share a highlighted passage or a full note, and Obsiclip strips away share clutter, applies your Markdown template, and appends it directly under the exact note and heading in your Obsidian vault.

It works with any app that can share text—reading apps (Readest, Kindle, Moon+ Reader, etc.), note apps, browsers, and chats—and also registers in Android's text-selection menu under **"Process text"**, letting you capture a selection straight from the pop-up toolbar without opening a share sheet. Unlike Obsidian's built-in share target, which dumps a new standalone note into your vault root, Obsiclip lets you choose **which note**, **which heading**, and **which format**.

**Only Kindle needs workarounds**, because its reader blocks sharing and copying long passages. See [Clipboard routes](#when-an-app-blocks-sharing-common-with-kindle) and [Importing from Kindle's Notebook](#experimental-importing-from-kindles-notebook-screen) for how Obsiclip handles that; every other app works out of the box.

The UI is available in **English and 简体中文**—following your system language by default, or switchable anytime in **Settings → Language**.

---

| <img src="docs/screenshots/1en.jpg" alt="Screenshot 1" /> | <img src="docs/screenshots/2en.jpg" alt="Screenshot 2" /> | <img src="docs/screenshots/3en.jpg" alt="Screenshot 3" /> | <img src="docs/screenshots/4en.jpg" alt="Screenshot 4" /> |
| :---: | :---: | :---: | :---: |

## How It Works

Reading apps routinely wrap shared excerpts in promotional junk—intro lines, store links, and "start reading free" footers. Obsiclip runs shared text through a clean pipeline before it touches your vault:

1. **Strips share boilerplate** — Removes intro preambles (`"In ...'s book ... I read..."`), bare URLs, store promos, and `"label: link"` footers, leaving only the passage itself.
2. **Rejoins hard-wrapped lines** — Stitches together sentences broken across lines by EPUB/PDF layouts (no extra spaces between CJK characters, single spaces for Latin text, automatic hyphen rejoining) while leaving intentional lists and headings untouched.
3. **Renders Markdown templates with live editing** — Formats excerpts cleanly (e.g. `> 「僕にはまだ、お母さんが必要なんだよ。」`) with book metadata (`> — 平野啓一郎《本心》 #reading`). You can edit the result directly before sending.
4. **Writes safely via `obsidian://`** — Delegates file writes to Obsidian itself over URI, keeping your internal links, graph view, and search index intact without touching vault files behind Obsidian's back.

> [!NOTE]
> **Why Obsiclip never guesses book titles:** Auto-detecting a title from shared text works until the first time it guesses wrong and silently creates a duplicate note next to your real one. Obsiclip separates **where a note goes** (Destinations) from **what you're reading** (Books): enter a book's metadata once, and let your destination path template decide where it lands.

---

## Usage

Share text from any app, or highlight text and tap **"Process text" → 拾曜Obsiclip**. The capture screen flows from top to bottom:

- **Write to Obsidian** — Placed right below the top bar. Most shares arrive already cleaned and formatted, so you can send in one tap without scrolling.
- **Destinations** — A horizontal row of target chips. Paths support placeholders like `{title}`, so a single `"Book Notes"` destination works across every book. The resolved file path and heading are shown right underneath.
- **Books** — A second row for your active reading list. Stores metadata only (title, author, year) and never hard-codes where files live.
- **Drag to reorder** — Long-press and drag chips in either row (or rows in Settings) to keep your frequent picks up front.
- **Preview & edit** — Shows the exact Markdown that will be appended. Any manual edits stay intact until you switch destinations or books.
- **Quick cleanup chips** — Toggle individual cleanup stages inline without leaving the capture screen.

*(Tip: When adding a new book via `+`, you can check **"Create note skeleton"** to create the note and target heading up front—leave it unchecked if the note already exists.)*

### When an App Blocks Sharing (Common with Kindle)

Kindle's share sheet rejects long selections outright. Obsiclip gives you three clipboard-based paths:

1. **Quick Settings tile** — Pull down the shade and tap **Obsiclip** to pull your copied text straight in.
2. **Auto-read on open** — Launch Obsiclip from your home screen or recents to adopt the clipboard automatically (toggleable in Settings).
3. **Read clipboard button** — Tap inside the app anytime.

The flow is the same for all three: select → **Copy** → switch to Obsiclip. Copying in Kindle also skips the share intro and store links altogether.
*(Android 10+ restricts clipboard access to the foreground app, which is why a tap is required.)*

### One-Tap Direct Share

Saved destinations appear as **Direct Share shortcuts** at the top of Android's share sheet. Tapping one appends directly to Obsidian **without opening Obsiclip**, reusing your last selected book.

### Experimental: Importing from Kindle's Notebook Screen

Kindle blocks long selections in the reader, so both Share and Copy fail on long passages. On Kindle's **Notebook / Highlights** screen, however, every highlight is exposed in Android's accessibility tree as plain text.

Go to **Settings → Experimental → Start collecting**, open the book's Notebook in Kindle, and Obsiclip scrolls through the list, collects every highlight, and lets you review them before writing.

- **Scoped accessibility permission** — Strictly restricted to `com.amazon.kindle`; it cannot read any other app.
- **Review before writing** — Kindle collapses long highlights in list view. Suspected truncated entries and duplicates are unchecked by default so nothing gets silently clipped.
- **Experimental** — Relies on Kindle's current UI structure and may require updates if Amazon redesigns the Notebook screen.

---

## Obsidian Write Modes

Both URI modes have been verified on device:

| Capability | Advanced URI (Default) | Built-in URI |
| :--- | :--- | :--- |
| **Community plugin required** | Yes ([Advanced URI](https://github.com/Vinzent03/obsidian-advanced-uri)) | No |
| **Append under a specific heading** | ✅ Appends at the end of your chosen section | ❌ Appends to the end of the file only |
| **Long text (>16 KB)** | Automatic clipboard fallback | Automatic clipboard fallback |
| **Return callback (`x-success`)** | ✅ Supported on mobile | ❌ Not supported on mobile |

> [!WARNING]
> **Two undocumented Obsidian URI quirks found on device:**
> 1. Built-in `obsidian://new` **without `append=true` silently does nothing** on existing files—no error, no write.
> 2. Advanced URI **silently does nothing if the target heading does not exist** (and does not trigger `x-error`). Create the note skeleton first for new books.

---

## Settings

Settings are organized into four intent-driven groups (**Obsidian & Notes**, **Cleaning & Rules**, **Activity & Import**, and **App**), featuring a top **Quick Jump search bar**, live one-line summaries on every collapsed card, context-aware attention banners (pending Kindle imports, queued outbox, or blank vault), and one-tap **Undo** snackbars when deleting items:

- **Destinations** — Target note path templates (`{title}`, etc.), headings, format presets, and default inbox.
- **Books** — Book metadata (title, author, year).
- **Output Formats** — Global default template plus named presets with live rendered preview. Precedence: **Destination format > Rule set template > Default template**.
- **Write Mode** — Advanced URI vs. Built-in URI, auto-read clipboard on launch, and return to source app after writing.
- **Target Defaults** — Default vault name, heading, and path template for new destinations.
- **Cleaning Pipeline** — Per-stage switches and global default rule set.
- **Custom Rules** — Regex rules (`Whole-line deletion` and `Inline replacement`) with optional output templates, inline syntax-error highlighting, and an interactive **live rule preview** to test sample text before saving.
- **Per-App Rules** — Bind specific apps to rule sets. Precedence: **Pinned rule > Package match > Default rule**.
- **Language** — System default, English, or 简体中文, applied immediately without losing your current draft.
- **History & Outbox** — Filter sent records by status, destination, or keyword; copy, load back into the editor, resend in one tap, or manage queued offline writes.

> [!TIP]
> **Why Obsidian opens on write:** Android launches Obsidian to handle any `obsidian://` URI. Enable **"Return to source app after write"** so Obsiclip listens for Obsidian's `x-success` callback (`sharetoobsi://`) and switches you straight back to your reader as soon as the write finishes.

---

## Roadmap

- [x] Filter history records by status, target destination, and keyword search.
- [x] Live preview for custom regex rules (test sample text line-by-line).
- [ ] Batch import highlights exported from Amazon Notebook's web page.

---

## Build & Installation

If `java`, `gradle`, or `adb` are not on `PATH`, use absolute paths:

```bash
export JAVA_HOME="D:/DevEnv/AndroidStudioMy/jbr"          # Or Android Studio's bundled JBR
./gradlew :app:testDebugUnitTest                          # 54 pure-logic unit tests (no device required)
./gradlew :app:assembleDebug
"$LOCALAPPDATA/Android/Sdk/platform-tools/adb.exe" install -r app/build/outputs/apk/debug/app-debug.apk
```

- **Pinned offline toolchain**: **AGP 8.2.2 / Kotlin 1.9.22 / KSP 1.9.22-1.0.17 / Compose Compiler 1.5.10 / Compose BOM 2024.02.00 / compileSdk 34 / minSdk 26**.
- **HyperOS / MIUI (`INSTALL_FAILED_USER_RESTRICTED`)**: The on-screen USB install confirmation timed out. Rerun the install command and tap Confirm on your phone.

---

## See Also

- Vault conventions, schemas, and frontmatter templates: see your vault's `Vault Guide.md`.
- Architecture, Obsidian URI quirks, and code layout: [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md).
- Release history and recent changes: [`CHANGELOG.md`](CHANGELOG.md).

---

## License

[GNU AGPL-3.0](LICENSE). Use it, modify it, share it—anyone distributing it or running a modified version as a network service must publish their source under the same terms.
