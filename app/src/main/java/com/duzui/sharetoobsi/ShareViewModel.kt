package com.duzui.sharetoobsi

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.duzui.sharetoobsi.data.AppProfileEntity
import com.duzui.sharetoobsi.data.AppSettings
import com.duzui.sharetoobsi.data.BookEntity
import com.duzui.sharetoobsi.data.FormatEntity
import com.duzui.sharetoobsi.data.HistoryEntity
import com.duzui.sharetoobsi.data.OutboxEntity
import com.duzui.sharetoobsi.data.ProfileEntity
import com.duzui.sharetoobsi.data.TargetEntity
import com.duzui.sharetoobsi.domain.Cleanup
import com.duzui.sharetoobsi.domain.CleanupOptions
import com.duzui.sharetoobsi.domain.Defaults
import com.duzui.sharetoobsi.domain.PathProblem
import com.duzui.sharetoobsi.domain.SourceProfile
import com.duzui.sharetoobsi.domain.SourceProfiles
import com.duzui.sharetoobsi.domain.Template
import com.duzui.sharetoobsi.domain.TemplateValues
import com.duzui.sharetoobsi.domain.WriteMode
import com.duzui.sharetoobsi.domain.WriteRequest
import com.duzui.sharetoobsi.domain.userProfile
import com.duzui.sharetoobsi.domain.userProfileId
import com.duzui.sharetoobsi.send.ACTION_ARM_KINDLE_IMPORT
import com.duzui.sharetoobsi.send.ObsidianSender
import com.duzui.sharetoobsi.send.SendOutcome
import com.duzui.sharetoobsi.send.ShareShortcuts
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Obsidian calls this back once it has handled the URI, if the user asked to be returned. */
const val RETURN_CALLBACK = "sharetoobsi://return"

/**
 * Where the text on screen came from. Rendered into words by the screen, not here, so the
 * answer can be given in whatever language is current.
 */
enum class OriginKind { None, Shared, Clipboard }

/**
 * Derived values are computed once at construction rather than in `get()`, so one state
 * change costs one pass of the pipeline instead of one per recomposition.
 */
data class ShareUiState(
    val raw: String = "",
    /**
     * Where the text came from. A kind rather than a finished sentence: a sentence would be
     * frozen in whichever language was active when the share arrived, and would stay frozen
     * through a change of the app's language.
     */
    val origin: OriginKind = OriginKind.None,
    val sourcePackage: String? = null,
    val profile: SourceProfile = SourceProfiles.GENERIC,
    val settings: AppSettings = AppSettings(),
    /** Built-ins plus whatever the user has written. */
    val availableProfiles: List<SourceProfile> = SourceProfiles.ALL,
    val userProfiles: List<ProfileEntity> = emptyList(),
    /** Source package to profile id. */
    val appMappings: Map<String, String> = emptyMap(),
    val installedApps: List<AppEntry> = emptyList(),
    val history: List<HistoryEntity> = emptyList(),
    /** Named output formats a target can pick from. */
    val formats: List<FormatEntity> = emptyList(),
    val savedTargets: List<TargetEntity> = emptyList(),
    /** null falls back to the first target, so there is always somewhere to write. */
    val selectedTargetId: Long? = null,
    /** Books being read, kept separately from where their quotes go. */
    val savedBooks: List<BookEntity> = emptyList(),
    /** null falls back to the first book. */
    val selectedBookId: Long? = null,
    /** Set once the user hand-edits the payload; cleared whenever an input changes. */
    val payloadOverride: String? = null,
    /** Highlights read off Kindle's notebook screen, awaiting review. */
    val importEntries: List<ImportEntry> = emptyList(),
    /** A finished run the user has not looked at yet. */
    val pendingImportCount: Int = 0,
    /** Failed sends waiting in the outbox for a foreground retry. */
    val outboxCount: Int = 0,) {
    /**
     * An explicit selection first, then the user's chosen default, then whatever sorts
     * first — so there is always somewhere to write.
     */
    val chosenTarget: TargetEntity? =
        savedTargets.firstOrNull { it.id == selectedTargetId }
            ?: savedTargets.firstOrNull { it.id == settings.defaultTargetId }
            ?: savedTargets.firstOrNull()

    /** Metadata only; falls back to the first book so a capture still has an attribution. */
    val chosenBook: BookEntity? =
        savedBooks.firstOrNull { it.id == selectedBookId } ?: savedBooks.firstOrNull()

    private val chosenFormat: FormatEntity? =
        formats.firstOrNull { it.id == chosenTarget?.formatId }

    private val values: TemplateValues = TemplateValues(
        text = Cleanup.clean(raw, profile, settings.cleanup),
        // What is being read comes from the book; where it goes comes from the target.
        title = chosenBook?.title?.takeIf { it.isNotBlank() },
        author = chosenBook?.author?.takeIf { it.isNotBlank() },
        year = chosenBook?.year?.takeIf { it.isNotBlank() },
        tags = settings.tags.ifBlank { null },
        source = sourcePackage,
        date = LocalDate.now().toString(),
    )

    /**
     * Output shape, most specific first: the format the target picked, then the rule set's
     * own template, then the default. The target wins because it knows the vault's
     * convention for that note; the rule set only knows the shape of what comes in.
     */
    val effectiveTemplate: String =
        chosenFormat?.template ?: profile.template.ifBlank { settings.template }

    val payload: String = payloadOverride ?: Template.render(effectiveTemplate, values)

    /**
     * Values for one entry of a batch, so every highlight carries its own text and page
     * while the book and rules stay shared. This is what makes a batch render identically
     * to sending the same highlights one at a time.
     */
    fun valuesFor(entry: ImportEntry): TemplateValues = TemplateValues(
        text = Cleanup.clean(entry.text, profile, settings.cleanup),
        title = chosenBook?.title?.takeIf { it.isNotBlank() },
        author = chosenBook?.author?.takeIf { it.isNotBlank() },
        year = chosenBook?.year?.takeIf { it.isNotBlank() },
        tags = settings.tags.ifBlank { null },
        source = sourcePackage,
        page = entry.page,
        date = LocalDate.now().toString(),
    )

    /** The target's path, filled from the book — one target serves every book. */
    val targetPath: String = chosenTarget
        ?.let { Template.substitute(it.path, values).trim() }
        ?: Defaults.INBOX_NOTE

    /** Non-null when the resolved path has an empty filename or leftover placeholder. */
    val pathProblem: PathProblem? = Template.pathProblem(targetPath)

    /** True when the rendered payload will automatically route through the clipboard. */
    val exceedsInlineLimit: Boolean = payload.length > ObsidianSender.INLINE_LIMIT

    /**
     * A heading that does not exist makes the Advanced URI silently write nothing, so a
     * target with no heading is written without one rather than aimed at a guess.
     */
    val effectiveHeading: String? = chosenTarget?.heading?.takeIf { it.isNotBlank() }
}

/** What the add/edit target form collects. */
data class TargetDraft(
    val rowId: Long? = null,
    val name: String = "",
    val path: String = "",
    val heading: String = "",
    val formatId: Long? = null,)

/**
 * One collected highlight, with the two things review is for: whether it goes in, and what
 * it says. [suspect] means Kindle's list had collapsed it and the text may be a fragment —
 * a guess that is never written without being asked.
 */
data class ImportEntry(
    val text: String,
    val page: String? = null,
    val suspect: Boolean = false,
    /** The same passage is already in this note, going by what was written before. */
    val alreadyImported: Boolean = false,
    val included: Boolean = true,)

/** What the add/edit book form collects. */
data class BookDraft(
    val rowId: Long? = null,
    val title: String = "",
    val author: String = "",
    val year: String = "",
    val createSkeleton: Boolean = false,)

/** Transient feedback shown in a snackbar; [undoable] offers an immediate Undo action. */
data class UiNotice(
    val text: String,
    val undoable: Boolean = false,)

private sealed interface UndoAction {
    data class RestoreTarget(val target: TargetEntity, val wasDefault: Boolean) : UndoAction
    data class RestoreBook(val book: BookEntity) : UndoAction
    data class RestoreFormat(val format: FormatEntity, val affectedTargetIds: List<Long>) : UndoAction
    data class RestoreProfile(val profile: ProfileEntity, val affectedPackages: List<String>) : UndoAction
}

class ShareViewModel(application: Application) : AndroidViewModel(application) {

    private val container = AppContainer(application)
    private val targets = container.db.targets()
    private val bookDao = container.db.books()
    private val history = container.db.history()
    private val outbox = container.db.outbox()
    private val profiles = container.db.profiles()
    private val appProfiles = container.db.appProfiles()
    private val formatDao = container.db.formats()

    private val _state = MutableStateFlow(ShareUiState())
    val state: StateFlow<ShareUiState> = _state.asStateFlow()

    private val _notice = MutableStateFlow<UiNotice?>(null)
    val notice: StateFlow<UiNotice?> = _notice.asStateFlow()

    private var lastUndo: UndoAction? = null

    private fun postMessage(text: String, undo: UndoAction? = null) {
        lastUndo = undo
        _notice.value = UiNotice(text = text, undoable = undo != null)
    }

    /** A target chosen before the list finished loading, e.g. from a Direct Share shortcut. */
    private var pendingTargetId: Long? = null

    /** Same, for a book selected before the list has loaded. */
    private var pendingBookId: Long? = null

    init {
        viewModelScope.launch {
            container.settings.settings.collect { settings ->
                // Settings reshape the payload, so a hand edit no longer applies.
                _state.update { it.copy(settings = settings, payloadOverride = null) }
            }
        }
        viewModelScope.launch {
            profiles.observeAll().collect { rows ->
                _state.update {
                    it.copy(
                        userProfiles = rows,
                        availableProfiles = SourceProfiles.ALL + rows.map { row ->
                            userProfile(row.id, row.name, row.lineRules, row.inlineRules, row.template)
                        },
                    )
                }
            }
        }
        viewModelScope.launch {
            appProfiles.observeAll().collect { rows ->
                _state.update { it.copy(appMappings = rows.associate { row -> row.packageName to row.profileId }) }
            }
        }
        viewModelScope.launch {
            bookDao.observeAll().collect { list ->
                _state.update { current ->
                    val wanted = pendingBookId ?: current.selectedBookId
                    current.copy(
                        savedBooks = list,
                        selectedBookId = wanted?.takeIf { id -> list.any { it.id == id } },
                    )
                }
            }
        }
        viewModelScope.launch {
            history.observeRecent().collect { rows -> _state.update { it.copy(history = rows) } }
        }
        viewModelScope.launch {
            outbox.observeAll().collect { rows -> _state.update { it.copy(outboxCount = rows.size) } }
        }
        viewModelScope.launch {
            withContext(Dispatchers.IO) { launchableApps(getApplication()) }.let { apps ->
                _state.update { it.copy(installedApps = apps) }
            }
        }
        viewModelScope.launch {
            formatDao.observeAll().collect { rows ->
                val currentSettings = container.settings.settings.first()
                if (!currentSettings.presetFormatsSeeded) {
                    // Offered once, then they are the user's to edit or delete.
                    container.settings.update { it.copy(presetFormatsSeeded = true) }
                    if (rows.isEmpty()) {
                        Defaults.PRESET_FORMATS.forEachIndexed { index, template ->
                            formatDao.upsert(
                                FormatEntity(
                                    name = str(PRESET_FORMAT_NAMES[index]),
                                    template = template,
                                    sortOrder = index,
                                )
                            )
                        }
                        return@collect
                    }
                }
                _state.update { it.copy(formats = rows) }
            }
        }
        viewModelScope.launch {
            targets.observeAll().collect { list ->
                val currentSettings = container.settings.settings.first()
                if (!currentSettings.defaultTargetSeeded) {
                    // Offered once, not restored when missing: from here the inbox is an
                    // ordinary target — reorderable, editable, removable — so putting it
                    // back after the user deleted it would be overriding them.
                    container.settings.update { it.copy(defaultTargetSeeded = true) }
                    if (list.none { it.path == Defaults.INBOX_NOTE }) {
                        targets.upsert(
                            TargetEntity(
                                name = str(R.string.default_inbox_name),
                                path = Defaults.INBOX_NOTE,
                                // Ahead of existing targets, which all default to 0.
                                sortOrder = -1,
                            )
                        )
                        return@collect
                    }
                }
                _state.update { current ->
                    // A target deleted since it was chosen, or chosen before the list
                    // loaded, must not stay selected pointing at nothing.
                    val wanted = pendingTargetId ?: current.selectedTargetId
                    current.copy(
                        savedTargets = list,
                        selectedTargetId = wanted?.takeIf { id -> list.any { it.id == id } },
                    )
                }
                ShareShortcuts.sync(getApplication(), list)
            }
        }
    }

    // ---- intake ------------------------------------------------------------

    fun onShare(share: IncomingShare?) {
        if (share == null || share.text.isBlank()) return
        _state.update { current ->
            current.copy(
                raw = share.text,
                origin = OriginKind.Shared,
                sourcePackage = share.sourcePackage,
                profile = resolveProfile(current, share.sourcePackage),
                payloadOverride = null,
            )
        }
    }

    /** An explicit app mapping wins; otherwise the app's own profile, then the default. */
    private fun resolveProfile(state: ShareUiState, packageName: String?): SourceProfile {
        state.appMappings[packageName]?.let { mapped ->
            state.availableProfiles.firstOrNull { it.id == mapped }?.let { return it }
        }
        val detected = SourceProfiles.forPackage(packageName)
        if (detected !== SourceProfiles.GENERIC) return detected
        return state.availableProfiles.firstOrNull { it.id == state.settings.defaultProfileId }
            ?: SourceProfiles.GENERIC
    }

    /**
     * The escape hatch for shares that are too long to go through a share sheet: select in
     * the reading app, Copy, and read it here.
     */
    fun readFromClipboard(text: String?, quiet: Boolean = false) {
        if (text.isNullOrBlank()) {
            if (!quiet) postMessage(str(R.string.vm_clipboard_empty))
            return
        }
        _state.update {
            it.copy(
                raw = text,
                origin = OriginKind.Clipboard,
                sourcePackage = null,
                payloadOverride = null,
            )
        }
    }

    /**
     * Opened directly rather than from a share — from the launcher or the quick settings
     * tile. [force] is for the tile, which exists for exactly this; otherwise it happens
     * only if the user turned it on.
     *
     * It always overwrites what is on screen. The app stays alive after a write, so
     * anything left over is from last time and is stale by definition — refusing to
     * replace it would mean the second capture of a session never arrived.
     */
    fun adoptClipboardIfEnabled(force: Boolean = false) {
        viewModelScope.launch {
            val settings = container.settings.settings.first()
            if (!force && !settings.autoReadClipboard) return@launch

            // Android serves the clipboard only to the focused app, and on a cold start
            // focus lands a few frames after this composition runs. A single attempt
            // therefore reads nothing and the capture silently does not happen — which is
            // exactly what made the tile look broken. Retry briefly instead.
            repeat(CLIPBOARD_ATTEMPTS) { attempt ->
                val text = ClipboardReader.read(getApplication())
                if (!text.isNullOrBlank()) {
                    readFromClipboard(text, quiet = true)
                    return@launch
                }
                if (attempt < CLIPBOARD_ATTEMPTS - 1) delay(CLIPBOARD_RETRY_MS)
            }
        }
    }

    // ---- inputs ------------------------------------------------------------

    fun setProfile(profile: SourceProfile) = edit { it.copy(profile = profile) }

    /** Also used by a Direct Share shortcut, which arrives before the list is loaded. */
    fun selectTarget(id: Long?) {
        pendingTargetId = id
        edit { it.copy(selectedTargetId = id) }
    }

    fun editPayload(value: String) = _state.update { it.copy(payloadOverride = value) }
    fun regenerate() = _state.update { it.copy(payloadOverride = null) }

    fun clearInput() = _state.update {
        it.copy(raw = "", origin = OriginKind.None, sourcePackage = null, payloadOverride = null)
    }

    fun copyToClipboard(text: String) {
        if (text.isBlank()) return
        getApplication<Application>().getSystemService(ClipboardManager::class.java)
            ?.setPrimaryClip(ClipData.newPlainText(str(R.string.clip_label), text))
        postMessage(str(R.string.vm_copied))
    }

    fun loadFromHistory(entry: HistoryEntity) {
        _state.update {
            it.copy(
                raw = entry.payload,
                origin = OriginKind.None,
                sourcePackage = null,
                payloadOverride = entry.payload,
            )
        }
    }

    fun setVault(value: String) = settings { it.copy(vault = value) }
    fun setHeading(value: String) = settings { it.copy(heading = value) }
    fun setTemplate(value: String) = settings { it.copy(template = value) }
    fun setPathTemplate(value: String) = settings { it.copy(pathTemplate = value) }
    fun setTags(value: String) = settings { it.copy(tags = value) }
    fun setMode(mode: WriteMode) = settings { it.copy(mode = mode) }
    fun setAutoReadClipboard(value: Boolean) = settings { it.copy(autoReadClipboard = value) }
    fun setReturnToSource(value: Boolean) = settings { it.copy(returnToSource = value) }
    fun setCleanup(options: CleanupOptions) = settings { it.copy(cleanup = options) }
    fun setDefaultProfileId(value: String) = settings { it.copy(defaultProfileId = value) }
    fun setDefaultTargetId(value: Long?) = settings { it.copy(defaultTargetId = value) }
    fun setAutoWriteImports(value: Boolean) = settings { it.copy(autoWriteImports = value) }

    /** Where a book's note would land, given the target currently chosen. */
    fun previewBookPath(title: String): String {
        val current = _state.value
        val target = current.chosenTarget ?: return Defaults.INBOX_NOTE
        return Template.substitute(
            target.path,
            TemplateValues(text = "", title = title.trim(), date = LocalDate.now().toString()),
        ).trim()
    }

    // ---- books -------------------------------------------------------------

    /**
     * Metadata for something being read. Kept apart from targets so a book is described
     * once and can be filed by whichever destination suits it.
     */
    fun saveBook(draft: BookDraft) {
        val title = draft.title.trim()
        if (title.isEmpty()) {
            postMessage(str(R.string.vm_need_book_title))
            return
        }
        viewModelScope.launch {
            val existing = draft.rowId?.let { id ->
                bookDao.observeAll().first().firstOrNull { it.id == id }
            }
            val id = bookDao.upsert(
                BookEntity(
                    id = draft.rowId ?: 0,
                    title = title,
                    author = draft.author.trim(),
                    year = draft.year.trim(),
                    sortOrder = existing?.sortOrder ?: _state.value.savedBooks.size,
                )
            )
            pendingBookId = id
            _state.update { it.copy(selectedBookId = id) }

            if (draft.createSkeleton) {
                val path = previewBookPath(title)
                if (writeSkeleton(title, path, draft.author.trim(), draft.year.trim())) {
                    postMessage(str(R.string.vm_book_saved_skeleton, title))
                }
            } else {
                postMessage(
                    if (existing == null) str(R.string.vm_book_added, title)
                    else str(R.string.vm_book_saved, title)
                )
            }
        }
    }

    fun selectBook(id: Long?) {
        pendingBookId = id
        edit { it.copy(selectedBookId = id) }
    }

    fun deleteBook(book: BookEntity) {
        viewModelScope.launch { bookDao.delete(book.id) }
        if (pendingBookId == book.id) pendingBookId = null
        _state.update {
            if (it.selectedBookId == book.id) it.copy(selectedBookId = null) else it
        }
        postMessage(str(R.string.vm_deleted_item, book.title), UndoAction.RestoreBook(book))
    }

    fun moveBook(fromIndex: Int, toIndex: Int) {
        val list = _state.value.savedBooks.toMutableList()
        if (fromIndex !in list.indices || toIndex !in list.indices || fromIndex == toIndex) return
        list.add(toIndex, list.removeAt(fromIndex))
        viewModelScope.launch {
            list.forEachIndexed { index, book ->
                if (book.sortOrder != index) bookDao.upsert(book.copy(sortOrder = index))
            }
        }
    }

    // ---- targets -----------------------------------------------------------

    /**
     * Remembers a book (or any other destination) so the next share can be filed without
     * typing. Optionally writes its skeleton, which is the only way a brand new note gets
     * the `## Quotes worth keeping` section the next write needs to aim at.
     *
     * Create and edit share this path, so editing keeps `seeded` — otherwise a book whose
     * skeleton is already written would look new again.
     */
    fun saveTarget(draft: TargetDraft) {
        val name = draft.name.trim()
        if (name.isEmpty()) {
            postMessage(str(R.string.vm_need_target_name))
            return
        }
        val path = draft.path.trim().ifBlank { _state.value.settings.pathTemplate }
        if (path.isBlank()) {
            postMessage(str(R.string.vm_need_target_path))
            return
        }

        viewModelScope.launch {
            val existing = draft.rowId?.let { id -> targets.all().firstOrNull { it.id == id } }
            val id = targets.upsert(
                TargetEntity(
                    id = draft.rowId ?: 0,
                    name = name,
                    path = path,
                    heading = draft.heading.trim(),
                    formatId = draft.formatId,
                    sortOrder = existing?.sortOrder ?: _state.value.savedTargets.size,
                )
            )
            pendingTargetId = id
            _state.update { it.copy(selectedTargetId = id) }
            postMessage(
                if (existing == null) str(R.string.vm_target_added, name)
                else str(R.string.vm_target_saved, name)
            )
        }
    }

    /**
     * Moves a target one slot and persists the whole order, so the chip row and the
     * settings list cannot drift apart — they read the same column.
     */
    fun moveTarget(fromIndex: Int, toIndex: Int) {
        val list = _state.value.savedTargets.toMutableList()
        if (fromIndex !in list.indices || toIndex !in list.indices || fromIndex == toIndex) return
        list.add(toIndex, list.removeAt(fromIndex))
        viewModelScope.launch {
            list.forEachIndexed { index, target ->
                if (target.sortOrder != index) targets.upsert(target.copy(sortOrder = index))
            }
        }
    }

    fun deleteTarget(target: TargetEntity) {
        val wasDefault = _state.value.settings.defaultTargetId == target.id
        viewModelScope.launch {
            targets.delete(target.id)
            if (wasDefault) container.settings.update { it.copy(defaultTargetId = null) }
        }
        if (pendingTargetId == target.id) pendingTargetId = null
        _state.update {
            if (it.selectedTargetId == target.id) it.copy(selectedTargetId = null) else it
        }
        postMessage(
            str(R.string.vm_deleted_item, target.name),
            UndoAction.RestoreTarget(target, wasDefault),
        )
    }

    // ---- output formats ----------------------------------------------------

    fun saveFormat(rowId: Long?, name: String, template: String) {
        if (name.isBlank()) {
            postMessage(str(R.string.vm_need_format_name))
            return
        }
        viewModelScope.launch {
            val existing = rowId?.let { id -> _state.value.formats.firstOrNull { it.id == id } }
            formatDao.upsert(
                FormatEntity(
                    id = rowId ?: 0,
                    name = name.trim(),
                    template = template,
                    sortOrder = existing?.sortOrder ?: _state.value.formats.size,
                )
            )
            postMessage(str(R.string.vm_format_saved, name))
        }
    }

    fun deleteFormat(row: FormatEntity) {
        val affected = _state.value.savedTargets.filter { it.formatId == row.id }
        viewModelScope.launch {
            formatDao.delete(row.id)
            // Targets pointing at it fall back to the default rather than to nothing.
            affected.forEach { targets.upsert(it.copy(formatId = null)) }
        }
        postMessage(
            str(R.string.vm_deleted_item, row.name),
            UndoAction.RestoreFormat(row, affected.map { it.id }),
        )
    }

    // ---- user profiles -----------------------------------------------------

    fun saveUserProfile(
        rowId: Long?,
        name: String,
        lineRules: String,
        inlineRules: String,
        template: String,
    ) {
        if (name.isBlank()) {
            postMessage(str(R.string.vm_need_rule_name))
            return
        }
        viewModelScope.launch {
            val id = profiles.upsert(
                ProfileEntity(
                    id = rowId ?: 0,
                    name = name.trim(),
                    lineRules = lineRules,
                    inlineRules = inlineRules,
                    template = template.trim(),
                )
            )
            // Keep the just-edited profile selected so its effect is visible immediately.
            val assembled = SourceProfiles.ALL + profiles.observeAll().first().map { row ->
                userProfile(row.id, row.name, row.lineRules, row.inlineRules, row.template)
            }
            _state.update { current ->
                val edited = assembled.firstOrNull { it.id == userProfileId(id) }
                current.copy(profile = edited ?: current.profile, payloadOverride = null)
            }
            postMessage(str(R.string.vm_rule_saved, name))
        }
    }

    fun deleteUserProfile(row: ProfileEntity) {
        val affectedPackages = _state.value.appMappings
            .filterValues { it == userProfileId(row.id) }
            .keys
            .toList()
        viewModelScope.launch {
            profiles.delete(row.id)
            // Mappings pointing at it would resolve to nothing, so clear them with it.
            affectedPackages.forEach { appProfiles.delete(it) }
        }
        postMessage(
            str(R.string.vm_deleted_item, row.name),
            UndoAction.RestoreProfile(row, affectedPackages),
        )
    }

    fun undoLastDelete() {
        val action = lastUndo ?: return
        lastUndo = null
        viewModelScope.launch {
            when (action) {
                is UndoAction.RestoreTarget -> {
                    val id = targets.upsert(action.target)
                    if (action.wasDefault) {
                        container.settings.update { it.copy(defaultTargetId = id) }
                    }
                }
                is UndoAction.RestoreBook -> bookDao.upsert(action.book)
                is UndoAction.RestoreFormat -> {
                    val id = formatDao.upsert(action.format)
                    targets.all()
                        .filter { it.id in action.affectedTargetIds }
                        .forEach { targets.upsert(it.copy(formatId = id)) }
                }
                is UndoAction.RestoreProfile -> {
                    val id = profiles.upsert(action.profile)
                    val profileId = userProfileId(id)
                    action.affectedPackages.forEach { pkg ->
                        appProfiles.upsert(AppProfileEntity(pkg, profileId))
                    }
                }
            }
            postMessage(str(R.string.vm_restored))
        }
    }

    // ---- per-app mapping ---------------------------------------------------

    fun setAppMapping(packageName: String, profileId: String) {
        viewModelScope.launch { appProfiles.upsert(AppProfileEntity(packageName, profileId)) }
    }

    fun clearAppMapping(packageName: String) {
        viewModelScope.launch { appProfiles.delete(packageName) }
    }

    // ---- history -----------------------------------------------------------

    fun resend(entry: HistoryEntity) {
        val outcome = container.sender.send(
            WriteRequest(
                vault = _state.value.settings.vault,
                filePath = entry.targetPath,
                heading = entry.heading,
                content = entry.payload,
                mode = _state.value.settings.mode,
            )
        )
        postMessage(
            when (outcome) {
            is SendOutcome.Dispatched -> str(R.string.vm_resent_to, entry.targetPath)
            SendOutcome.NoObsidian -> str(R.string.vm_no_obsidian)
            is SendOutcome.Failed -> str(R.string.vm_resend_failed, outcome.message)
            }
        )
    }

    fun clearHistory() {
        viewModelScope.launch {
            _state.value.history.forEach { history.delete(it.id) }
            postMessage(str(R.string.vm_history_cleared))
        }
    }

    fun messageShown() {
        _notice.value = null
    }

    // ---- Kindle notebook import -------------------------------------------

    /**
     * Arms the collector. There is nothing else to press: once armed it waits for Kindle's
     * notebook screen to appear and reads it there, which is the only place Kindle leaves
     * its highlights reachable.
     */
    fun armKindleImport() {
        container.kindleImport.arm()
        // Tell the service directly. It cannot infer this from an event: arming while the
        // notebook is already on screen produces no window change at all.
        getApplication<Application>().sendBroadcast(
            android.content.Intent(ACTION_ARM_KINDLE_IMPORT)
                .setPackage(getApplication<Application>().packageName)
        )
        postMessage(str(R.string.vm_import_armed))
    }

    /** How many highlights are waiting to be reviewed, for the settings entry point. */
    fun refreshPendingImport() {
        val store = container.kindleImport
        val count = if (store.finished) store.items().size else 0
        _state.update { it.copy(pendingImportCount = count) }
    }

    /** Called when the collector's notification brings the user back. */
    fun onImportOpened() {
        val items = container.kindleImport.items()
        if (items.isEmpty()) {
            postMessage(str(R.string.vm_import_nothing))
            return
        }
        viewModelScope.launch {
            val targetPath = _state.value.targetPath
            // Anything already written to this note is offered but not pre-selected: a
            // second run over the same book should not silently duplicate it.
            val seen = history.observeRecent().first()
                .filter { it.targetPath == targetPath }
                .map { it.payload }
            val entries = items.map { item ->
                val already = seen.any { it.contains(item.text.take(MATCH_LENGTH)) }
                ImportEntry(
                    text = item.text,
                    page = item.page,
                    suspect = item.suspect,
                    alreadyImported = already,
                    included = !already && !item.suspect,
                )
            }
            _state.update { it.copy(importEntries = entries) }

            if (_state.value.settings.autoWriteImports) {
                writeImport()
            } else {
                postMessage(str(R.string.vm_import_ready, entries.size))
            }
        }
    }

    fun setImportIncluded(index: Int, included: Boolean) = _state.update { current ->
        current.copy(importEntries = current.importEntries.mapIndexed { i, entry ->
            if (i == index) entry.copy(included = included) else entry
        })
    }

    fun setImportText(index: Int, text: String) = _state.update { current ->
        current.copy(importEntries = current.importEntries.mapIndexed { i, entry ->
            if (i == index) entry.copy(text = text, suspect = false) else entry
        })
    }

    fun setAllImportsIncluded(included: Boolean) = _state.update { current ->
        current.copy(importEntries = current.importEntries.map { entry ->
            // Un-ticking everything must stay possible; ticking everything must not
            // resurrect the ones already in the note.
            val safe = !entry.alreadyImported && !entry.suspect
            entry.copy(included = included && safe)
        })
    }

    fun dismissImport() = _state.update { it.copy(importEntries = emptyList()) }

    /**
     * Writes the chosen highlights as one append.
     *
     * One request rather than N: the batch either lands or it does not, a failure is a
     * single queue entry to retry, and the separator between entries is decided once. Each
     * entry still renders on its own, so the result is byte-for-byte what sending them
     * separately would produce. Long batches are already handled — the sender moves
     * anything past 16k characters onto the clipboard.
     */
    fun writeImport() {
        val current = _state.value
        val chosen = current.importEntries.filter { it.included }
        if (chosen.isEmpty()) {
            postMessage(str(R.string.vm_import_none))
            return
        }

        val block = chosen.joinToString("\n\n") { entry ->
            Template.render(current.effectiveTemplate, current.valuesFor(entry))
        }

        container.pendingReturn.remember(current.sourcePackage ?: "")
        val hasSource = current.settings.returnToSource && current.sourcePackage != null

        val outcome = container.sender.send(
            WriteRequest(
                vault = current.settings.vault,
                filePath = current.targetPath,
                heading = current.effectiveHeading,
                content = block,
                mode = current.settings.mode,
                successCallback = if (hasSource) RETURN_CALLBACK else null,
            )
        )

        record(current, outcome, payload = block)

        container.kindleImport.clear()
        _state.update { it.copy(importEntries = emptyList(), pendingImportCount = 0) }

        postMessage(
            when (outcome) {
            is SendOutcome.Dispatched -> str(R.string.vm_import_written, chosen.size, current.targetPath)
            SendOutcome.NoObsidian -> str(R.string.vm_batch_queued)
            is SendOutcome.Failed -> str(R.string.vm_batch_failed, outcome.message)
            }
        )
    }

    // ---- sending -----------------------------------------------------------

    fun send() {
        val current = _state.value
        if (current.raw.isBlank()) {
            postMessage(str(R.string.vm_nothing_to_write))
            return
        }

        // Obsidian always comes to the foreground — a URI can only be handled by starting
        // the app — and it lands on the note it wrote. Leaving for the app that shared is
        // the only way out of that, so the callback exists for exactly that.
        // Cleared first: a stale app from an earlier share would otherwise be launched by
        // a write that never had a source app at all.
        container.pendingReturn.remember(current.sourcePackage ?: "")
        val hasSource = current.settings.returnToSource && current.sourcePackage != null

        val outcome = container.sender.send(
            WriteRequest(
                vault = current.settings.vault,
                filePath = current.targetPath,
                heading = current.effectiveHeading,
                content = current.payload,
                mode = current.settings.mode,
                silent = false,
                successCallback = if (hasSource) RETURN_CALLBACK else null,
            )
        )

        record(current, outcome)

        postMessage(
            when (outcome) {
            is SendOutcome.Dispatched ->
                if (outcome.viaClipboard) str(R.string.vm_sent_clipboard) else str(R.string.vm_sent)
            SendOutcome.NoObsidian -> str(R.string.vm_send_no_obsidian)
            is SendOutcome.Failed -> str(R.string.vm_send_failed, outcome.message)
            }
        )
    }

    /** Retries only ever happen while the app is on screen — see the note on the outbox. */
    fun retryOutbox() {
        viewModelScope.launch {
            val queued = outbox.observeAll().first()
            if (queued.isEmpty()) {
                postMessage(str(R.string.vm_queue_empty))
                return@launch
            }
            var sent = 0
            var failed = 0
            queued.forEach { entry ->
                val outcome = container.sender.send(
                    WriteRequest(
                        vault = entry.vault,
                        filePath = entry.filePath,
                        heading = entry.heading,
                        content = entry.payload,
                        mode = runCatching { WriteMode.valueOf(entry.mode) }
                            .getOrDefault(WriteMode.ADVANCED),
                    )
                )
                if (outcome is SendOutcome.Dispatched) {
                    outbox.delete(entry)
                    sent++
                } else {
                    outbox.recordFailure(entry.id, outcome.toString())
                    failed++
                }
            }
            postMessage(str(R.string.vm_retry_done, sent, failed))
        }
    }

    // ---- plumbing ----------------------------------------------------------

    /**
     * Written through the official URI on purpose: it has no heading parameter, so it works
     * on a note that does not exist yet and cannot no-op the way a missing heading does.
     */
    private fun writeSkeleton(name: String, path: String, author: String, year: String): Boolean {
        val skeleton = Defaults.bookSkeleton(
            title = name,
            author = author.ifBlank { null },
            year = year.ifBlank { null },
            date = LocalDate.now().toString(),
        )
        val outcome = container.sender.send(
            WriteRequest(
                vault = _state.value.settings.vault,
                filePath = path,
                heading = null,
                content = skeleton,
                mode = WriteMode.OFFICIAL,
                // Not a reading action, so it should not land the user in the new note.
                silent = true,
            )
        )
        return when (outcome) {
            is SendOutcome.Dispatched -> true
            SendOutcome.NoObsidian -> {
                postMessage(str(R.string.vm_skeleton_no_obsidian))
                false
            }
            is SendOutcome.Failed -> {
                postMessage(str(R.string.vm_skeleton_failed, outcome.message))
                false
            }
        }
    }

    private fun record(
        state: ShareUiState,
        outcome: SendOutcome,
        payload: String = state.payload,
    ) {
        viewModelScope.launch {
            history.insert(
                HistoryEntity(
                    createdAt = System.currentTimeMillis(),
                    targetPath = state.targetPath,
                    heading = state.effectiveHeading,
                    payload = payload,
                    outcome = outcome::class.simpleName ?: "Unknown",
                    viaClipboard = (outcome as? SendOutcome.Dispatched)?.viaClipboard == true,
                    detail = (outcome as? SendOutcome.Failed)?.message.orEmpty(),
                )
            )
            if (outcome !is SendOutcome.Dispatched) {
                outbox.insert(
                    OutboxEntity(
                        createdAt = System.currentTimeMillis(),
                        vault = state.settings.vault,
                        filePath = state.targetPath,
                        heading = state.effectiveHeading,
                        payload = payload,
                        mode = state.settings.mode.name,
                        lastError = outcome.toString(),
                    )
                )
            }
        }
    }

    /** Any input change invalidates a hand-edited payload. */
    private fun edit(transform: (ShareUiState) -> ShareUiState) =
        _state.update { transform(it).copy(payloadOverride = null) }

    private fun settings(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch { container.settings.update(transform) }
    }

    /** This is an AndroidViewModel so its messages can be localised, not only its screens. */
    private fun str(id: Int, vararg args: Any): String =
        getApplication<Application>().getString(id, *args)

    private companion object {
        /** Same order as [Defaults.PRESET_FORMATS]; the names are text, the templates are not. */
        val PRESET_FORMAT_NAMES = listOf(
            R.string.format_preset_blockquote,
            R.string.format_preset_plain,
            R.string.format_preset_with_source,
            R.string.format_preset_highlight,
            R.string.format_preset_dated,
            R.string.format_preset_heading,
        )

        /**
         * Android only serves the clipboard to the focused app. On a cold start focus
         * arrives a few frames after the first composition, so the read is retried rather
         * than treating the first empty answer as "nothing to capture".
         */
        /** How much of a quote to look for when checking whether it was written before. */
        const val MATCH_LENGTH = 40
        const val CLIPBOARD_ATTEMPTS = 6
        const val CLIPBOARD_RETRY_MS = 250L
    }
}
