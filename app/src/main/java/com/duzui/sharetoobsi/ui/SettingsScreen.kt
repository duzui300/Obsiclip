package com.duzui.sharetoobsi.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.duzui.sharetoobsi.BookDraft
import com.duzui.sharetoobsi.R
import com.duzui.sharetoobsi.ShareUiState
import com.duzui.sharetoobsi.TargetDraft
import com.duzui.sharetoobsi.UiNotice
import com.duzui.sharetoobsi.data.AppLanguage
import com.duzui.sharetoobsi.data.BookEntity
import com.duzui.sharetoobsi.data.FormatEntity
import com.duzui.sharetoobsi.data.ProfileEntity
import com.duzui.sharetoobsi.data.TargetEntity
import com.duzui.sharetoobsi.domain.CleanupOptions
import com.duzui.sharetoobsi.domain.SettingsSearch
import com.duzui.sharetoobsi.domain.Template
import com.duzui.sharetoobsi.domain.WriteMode
import com.duzui.sharetoobsi.send.CollectorStatus

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    state: ShareUiState,
    notice: UiNotice?,
    onUndo: () -> Unit,
    onNoticeShown: () -> Unit,
    onBack: () -> Unit,
    language: AppLanguage,
    onLanguage: (AppLanguage) -> Unit,
    onVault: (String) -> Unit,
    onHeading: (String) -> Unit,
    onTemplate: (String) -> Unit,
    onPathTemplate: (String) -> Unit,
    onTags: (String) -> Unit,
    onMode: (WriteMode) -> Unit,
    onAutoReadClipboard: (Boolean) -> Unit,
    onAutoWriteImports: (Boolean) -> Unit,
    onReturnToSource: (Boolean) -> Unit,
    onCleanup: (CleanupOptions) -> Unit,
    onDefaultProfileId: (String) -> Unit,
    onSaveProfile: (Long?, String, String, String, String) -> Unit,
    onDeleteProfile: (ProfileEntity) -> Unit,
    onSetAppMapping: (String, String) -> Unit,
    onClearAppMapping: (String) -> Unit,
    onSaveTarget: (TargetDraft) -> Unit,
    onMoveTarget: (Int, Int) -> Unit,
    onDeleteTarget: (TargetEntity) -> Unit,
    onDefaultTargetId: (Long?) -> Unit,
    onSaveFormat: (Long?, String, String) -> Unit,
    onDeleteFormat: (FormatEntity) -> Unit,
    onSaveBook: (BookDraft) -> Unit,
    onMoveBook: (Int, Int) -> Unit,
    onDeleteBook: (BookEntity) -> Unit,
    onDeriveSkeletonPath: (String) -> String,
    onOpenHistory: () -> Unit,
    onRetryOutbox: () -> Unit,
    collectorStatus: CollectorStatus,
    onArmKindleImport: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenPendingImport: () -> Unit,
) {
    val settings = state.settings
    val snackbar = remember { SnackbarHostState() }
    val undoLabel = stringResource(R.string.action_undo)
    val endOfFile = stringResource(R.string.settings_end_of_file)
    val noAuthorYear = stringResource(R.string.settings_no_author_year)

    LaunchedEffect(notice) {
        if (notice != null) {
            val result = snackbar.showSnackbar(
                message = notice.text,
                actionLabel = if (notice.undoable) undoLabel else null,
                duration = if (notice.undoable) SnackbarDuration.Long else SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed && notice.undoable) {
                onUndo()
            }
            onNoticeShown()
        }
    }

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var editingTarget by remember { mutableStateOf<TargetEntity?>(null) }
    var addingTarget by remember { mutableStateOf(false) }
    var editingBook by remember { mutableStateOf<BookEntity?>(null) }
    var addingBook by remember { mutableStateOf(false) }
    var profileMenu by remember { mutableStateOf(false) }
    var defaultTargetMenu by remember { mutableStateOf(false) }
    var languageMenu by remember { mutableStateOf(false) }

    var collapsed by rememberSaveable {
        mutableStateOf(ArrayList(SettingsSection.entries.map { it.name }))
    }

    fun toggle(section: SettingsSection) {
        val key = section.name
        collapsed = if (key in collapsed) {
            ArrayList(collapsed.filterNot { it == key })
        } else {
            ArrayList(collapsed + key)
        }
    }

    fun expandSection(section: SettingsSection) {
        val key = section.name
        if (key in collapsed) collapsed = ArrayList(collapsed.filterNot { it == key })
    }

    // Live self-explanatory summaries for every collapsed card.
    val vaultSummary = buildString {
        append(settings.vault.ifBlank { stringResource(R.string.settings_summary_vault_unset) })
        if (settings.heading.isNotBlank()) append(" · ").append(settings.heading)
    }
    val defaultTargetName = state.savedTargets.firstOrNull { it.id == settings.defaultTargetId }?.name
        ?: state.savedTargets.firstOrNull()?.name
        ?: stringResource(R.string.settings_first_target)
    val destinationsSummary = if (state.savedTargets.isEmpty()) {
        stringResource(R.string.settings_summary_destinations_empty)
    } else {
        stringResource(R.string.settings_summary_destinations, state.savedTargets.size, defaultTargetName)
    }
    val booksSummary = if (state.savedBooks.isEmpty()) {
        stringResource(R.string.settings_summary_books_empty)
    } else {
        stringResource(R.string.settings_summary_books, state.savedBooks.size, state.savedBooks.first().title)
    }
    val formatsSummary = stringResource(
        R.string.settings_summary_formats,
        state.formats.size,
        settings.tags.ifBlank { "—" },
    )
    val modeLabel = stringResource(
        if (settings.mode == WriteMode.ADVANCED) R.string.settings_mode_advanced_label
        else R.string.settings_mode_official_label
    )
    val writeModeSummary = stringResource(
        if (settings.returnToSource) R.string.settings_summary_mode_return_on
        else R.string.settings_summary_mode_return_off,
        modeLabel,
    )
    val activeCleanupCount = listOf(
        settings.cleanup.normalize,
        settings.cleanup.stripBoilerplate,
        settings.cleanup.stripLoneUrlLines,
        settings.cleanup.dropLinkFooterLines,
        settings.cleanup.unwrapLines,
        settings.cleanup.collapseBlankLines,
        settings.cleanup.wrapQuote,
        settings.cleanup.wrapHighlight,
    ).count { it }
    val defaultProfileLabel = state.availableProfiles
        .firstOrNull { it.id == settings.defaultProfileId }
        ?.let { profileLabel(it) }
        ?: stringResource(R.string.profile_generic)
    val cleanupSummary = stringResource(R.string.settings_summary_cleanup, activeCleanupCount, defaultProfileLabel)
    val customRulesSummary = if (state.userProfiles.isEmpty()) {
        stringResource(R.string.settings_summary_custom_rules_empty)
    } else {
        stringResource(R.string.settings_summary_custom_rules, state.userProfiles.size)
    }
    val appRulesSummary = if (state.appMappings.isEmpty()) {
        stringResource(R.string.settings_summary_app_rules_empty)
    } else {
        stringResource(R.string.settings_summary_app_rules, state.appMappings.size)
    }
    val recordsSummary = stringResource(R.string.settings_summary_records, state.history.size, state.outboxCount)
    val collectorBaseSummary = when (collectorStatus) {
        CollectorStatus.Running -> stringResource(R.string.settings_summary_collector_ready)
        CollectorStatus.EnabledNotRunning -> stringResource(R.string.settings_summary_collector_stuck)
        CollectorStatus.NotEnabled -> stringResource(R.string.settings_summary_collector_off)
    }
    val experimentalSummary = if (state.pendingImportCount > 0) {
        "$collectorBaseSummary · " + stringResource(R.string.settings_summary_collector_pending, state.pendingImportCount)
    } else {
        collectorBaseSummary
    }
    val currentLanguageSummary = languageLabel(language)

    val summaries = mapOf(
        SettingsSection.WriteTarget to vaultSummary,
        SettingsSection.Destinations to destinationsSummary,
        SettingsSection.Books to booksSummary,
        SettingsSection.Formats to formatsSummary,
        SettingsSection.WriteMode to writeModeSummary,
        SettingsSection.Cleanup to cleanupSummary,
        SettingsSection.CustomRules to customRulesSummary,
        SettingsSection.AppRules to appRulesSummary,
        SettingsSection.Records to recordsSummary,
        SettingsSection.Experimental to experimentalSummary,
        SettingsSection.Language to currentLanguageSummary,
    )

    val searching = searchQuery.isNotBlank()
    val visibleSections = SettingsSection.entries.filter { section ->
        val title = stringResource(section.labelRes)
        SettingsSearch.matches(searchQuery, title, summaries[section].orEmpty(), section.keywords)
    }

    if (addingTarget || editingTarget != null) {
        AddTargetDialog(
            existing = editingTarget,
            defaultPath = settings.pathTemplate,
            defaultHeading = settings.heading,
            formats = state.formats,
            onDismiss = {
                addingTarget = false
                editingTarget = null
            },
            onSave = { draft ->
                onSaveTarget(draft)
                addingTarget = false
                editingTarget = null
            },
        )
    }
    if (addingBook || editingBook != null) {
        AddBookDialog(
            existing = editingBook,
            deriveSkeletonPath = onDeriveSkeletonPath,
            onDismiss = {
                addingBook = false
                editingBook = null
            },
            onSave = { draft ->
                onSaveBook(draft)
                addingBook = false
                editingBook = null
            },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
                actions = {
                    val allExpanded = collapsed.isEmpty()
                    TextButton(
                        onClick = {
                            collapsed = if (allExpanded) {
                                ArrayList(SettingsSection.entries.map { it.name })
                            } else {
                                ArrayList()
                            }
                        },
                    ) {
                        Text(
                            stringResource(
                                if (allExpanded) R.string.settings_collapse_all
                                else R.string.settings_expand_all
                            )
                        )
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { insets ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(insets)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Keyboard-first quick filter: narrows sections and auto-expands matches.
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text(stringResource(R.string.settings_search_hint)) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = if (searching) {
                    {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.settings_search_clear))
                        }
                    }
                } else {
                    null
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            // Context-aware attention strip: surfaces actionable issues without digging.
            if (!searching) {
                if (state.pendingImportCount > 0) {
                    AttentionBanner(
                        text = stringResource(R.string.settings_pending_import),
                        actionLabel = stringResource(R.string.settings_open_pending, state.pendingImportCount),
                        isError = false,
                        onAction = onOpenPendingImport,
                    )
                }
                if (state.outboxCount > 0) {
                    AttentionBanner(
                        text = stringResource(R.string.share_outbox_banner, state.outboxCount),
                        actionLabel = stringResource(R.string.share_outbox_retry),
                        isError = true,
                        onAction = onRetryOutbox,
                    )
                }
                if (settings.vault.isBlank()) {
                    AttentionBanner(
                        text = stringResource(R.string.settings_context_vault_missing),
                        actionLabel = stringResource(R.string.settings_context_set_vault),
                        isError = true,
                        onAction = { expandSection(SettingsSection.WriteTarget) },
                    )
                }
            }

            if (visibleSections.isEmpty()) {
                EmptyStateBox(
                    message = stringResource(R.string.settings_search_empty, searchQuery),
                    actionLabel = stringResource(R.string.settings_search_clear),
                    onAction = { searchQuery = "" },
                )
            } else {
                SettingsGroup.entries.forEach { group ->
                    val groupSections = visibleSections.filter { it.group == group }
                    if (groupSections.isNotEmpty()) {
                        Text(
                            stringResource(group.labelRes),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 4.dp, top = 4.dp),
                        )

                        groupSections.forEach { section ->
                            val isExpanded = searching || section.name !in collapsed
                            val isWarning = (section == SettingsSection.Records && state.outboxCount > 0) ||
                                (section == SettingsSection.Experimental && collectorStatus == CollectorStatus.EnabledNotRunning) ||
                                (section == SettingsSection.WriteTarget && settings.vault.isBlank())

                            SectionCard(
                                title = stringResource(section.labelRes),
                                summary = summaries[section].orEmpty(),
                                expanded = isExpanded,
                                highlightSummaryAsError = isWarning,
                                onToggle = { toggle(section) },
                            ) {
                                when (section) {
                                    SettingsSection.WriteTarget -> {
                                        OptimisticField(
                                            label = stringResource(R.string.settings_vault_name),
                                            value = settings.vault,
                                            onChange = onVault,
                                        )
                                        OptimisticField(
                                            label = stringResource(R.string.settings_default_heading),
                                            value = settings.heading,
                                            onChange = onHeading,
                                            supporting = stringResource(R.string.settings_default_heading_hint),
                                        )
                                        OptimisticField(
                                            label = stringResource(R.string.settings_default_path),
                                            value = settings.pathTemplate,
                                            onChange = onPathTemplate,
                                            supporting = stringResource(R.string.settings_path_placeholders),
                                        )
                                    }

                                    SettingsSection.Destinations -> {
                                        Text(
                                            stringResource(R.string.settings_destinations_hint),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )

                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(stringResource(R.string.settings_default_inbox), modifier = Modifier.weight(1f))
                                            OutlinedButton(onClick = { defaultTargetMenu = true }) {
                                                Text(
                                                    state.savedTargets.firstOrNull { it.id == settings.defaultTargetId }?.name
                                                        ?: stringResource(R.string.settings_first_target)
                                                )
                                            }
                                            DropdownMenu(
                                                expanded = defaultTargetMenu,
                                                onDismissRequest = { defaultTargetMenu = false },
                                            ) {
                                                DropdownMenuItem(
                                                    text = { Text(stringResource(R.string.settings_first_target)) },
                                                    onClick = {
                                                        onDefaultTargetId(null)
                                                        defaultTargetMenu = false
                                                    },
                                                )
                                                state.savedTargets.forEach { target ->
                                                    DropdownMenuItem(
                                                        text = { Text(target.name) },
                                                        onClick = {
                                                            onDefaultTargetId(target.id)
                                                            defaultTargetMenu = false
                                                        },
                                                    )
                                                }
                                            }
                                        }

                                        if (state.savedTargets.isEmpty()) {
                                            EmptyStateBox(
                                                message = stringResource(R.string.settings_empty_destinations),
                                                actionLabel = stringResource(R.string.settings_add_destination),
                                                onAction = { addingTarget = true },
                                            )
                                        } else {
                                            Button(onClick = { addingTarget = true }) {
                                                Text(stringResource(R.string.settings_add_destination))
                                            }
                                            if (state.savedTargets.size > 1) {
                                                Text(
                                                    stringResource(R.string.settings_drag_hint),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }

                                            val targetReorder = rememberReorderState(state.savedTargets.size)
                                            state.savedTargets.forEachIndexed { index, target ->
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    modifier = Modifier.reorderDrag(
                                                        key = target.id,
                                                        index = index,
                                                        state = targetReorder,
                                                        horizontal = false,
                                                        onMove = onMoveTarget,
                                                    ),
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(target.name, style = MaterialTheme.typography.bodyMedium)
                                                        Text(
                                                            buildString {
                                                                append(target.path)
                                                                if (target.heading.isBlank()) {
                                                                    append(endOfFile)
                                                                } else {
                                                                    append(" › ").append(target.heading)
                                                                }
                                                                state.formats.firstOrNull { it.id == target.formatId }?.let {
                                                                    append(" · ").append(it.name)
                                                                }
                                                            },
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        )
                                                    }
                                                    IconButton(onClick = { editingTarget = target }) {
                                                        Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.action_edit))
                                                    }
                                                    IconButton(onClick = { onDeleteTarget(target) }) {
                                                        Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.action_delete))
                                                    }
                                                }
                                                if (index < state.savedTargets.lastIndex) HorizontalDivider()
                                            }
                                        }
                                    }

                                    SettingsSection.Books -> {
                                        Text(
                                            stringResource(R.string.settings_books_hint),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        if (state.savedBooks.isEmpty()) {
                                            EmptyStateBox(
                                                message = stringResource(R.string.settings_empty_books),
                                                actionLabel = stringResource(R.string.settings_add_book),
                                                onAction = { addingBook = true },
                                            )
                                        } else {
                                            Button(onClick = { addingBook = true }) {
                                                Text(stringResource(R.string.settings_add_book))
                                            }
                                            if (state.savedBooks.size > 1) {
                                                Text(
                                                    stringResource(R.string.settings_drag_hint),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }

                                            val bookReorder = rememberReorderState(state.savedBooks.size)
                                            state.savedBooks.forEachIndexed { index, book ->
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    modifier = Modifier.reorderDrag(
                                                        key = book.id,
                                                        index = index,
                                                        state = bookReorder,
                                                        horizontal = false,
                                                        onMove = onMoveBook,
                                                    ),
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(book.title, style = MaterialTheme.typography.bodyMedium)
                                                        Text(
                                                            listOfNotNull(
                                                                book.author.takeIf { it.isNotBlank() },
                                                                book.year.takeIf { it.isNotBlank() },
                                                            ).joinToString(" · ").ifBlank { noAuthorYear },
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        )
                                                    }
                                                    IconButton(onClick = { editingBook = book }) {
                                                        Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.action_edit))
                                                    }
                                                    IconButton(onClick = { onDeleteBook(book) }) {
                                                        Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.action_delete))
                                                    }
                                                }
                                                if (index < state.savedBooks.lastIndex) HorizontalDivider()
                                            }
                                        }
                                    }

                                    SettingsSection.Formats -> {
                                        OptimisticField(
                                            label = stringResource(R.string.settings_default_format),
                                            value = settings.template,
                                            onChange = onTemplate,
                                            supporting = stringResource(R.string.settings_placeholders_prefix) +
                                                Template.placeholders.joinToString(" ") { "{$it}" },
                                            singleLine = false,
                                        )
                                        OptimisticField(
                                            label = stringResource(R.string.settings_tags),
                                            value = settings.tags,
                                            onChange = onTags,
                                        )
                                        FormatsSection(
                                            formats = state.formats,
                                            onSave = onSaveFormat,
                                            onDelete = onDeleteFormat,
                                        )
                                    }

                                    SettingsSection.WriteMode -> {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            FilterChip(
                                                selected = settings.mode == WriteMode.ADVANCED,
                                                onClick = { onMode(WriteMode.ADVANCED) },
                                                label = { Text(stringResource(R.string.settings_mode_advanced_label)) },
                                            )
                                            FilterChip(
                                                selected = settings.mode == WriteMode.OFFICIAL,
                                                onClick = { onMode(WriteMode.OFFICIAL) },
                                                label = { Text(stringResource(R.string.settings_mode_official_label)) },
                                            )
                                        }
                                        Text(
                                            if (settings.mode == WriteMode.ADVANCED) {
                                                stringResource(R.string.settings_mode_advanced_hint)
                                            } else {
                                                stringResource(R.string.settings_mode_official_hint)
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Toggle(
                                            stringResource(R.string.settings_return_to_source),
                                            settings.returnToSource,
                                            onReturnToSource,
                                        )
                                        Text(
                                            stringResource(R.string.settings_return_to_source_hint),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Toggle(
                                            stringResource(R.string.settings_read_clipboard_on_open),
                                            settings.autoReadClipboard,
                                            onAutoReadClipboard,
                                        )
                                        Text(
                                            stringResource(R.string.settings_read_clipboard_hint),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }

                                    SettingsSection.Cleanup -> {
                                        val cleanup = settings.cleanup
                                        Toggle(stringResource(R.string.cleanup_normalise), cleanup.normalize) {
                                            onCleanup(cleanup.copy(normalize = it))
                                        }
                                        Toggle(stringResource(R.string.cleanup_strip), cleanup.stripBoilerplate) {
                                            onCleanup(cleanup.copy(stripBoilerplate = it))
                                        }
                                        Toggle(stringResource(R.string.cleanup_lone_urls), cleanup.stripLoneUrlLines) {
                                            onCleanup(cleanup.copy(stripLoneUrlLines = it))
                                        }
                                        Toggle(stringResource(R.string.cleanup_link_footer), cleanup.dropLinkFooterLines) {
                                            onCleanup(cleanup.copy(dropLinkFooterLines = it))
                                        }
                                        Toggle(stringResource(R.string.cleanup_unwrap), cleanup.unwrapLines) {
                                            onCleanup(cleanup.copy(unwrapLines = it))
                                        }
                                        Toggle(stringResource(R.string.cleanup_blank_runs), cleanup.collapseBlankLines) {
                                            onCleanup(cleanup.copy(collapseBlankLines = it))
                                        }
                                        Toggle(stringResource(R.string.cleanup_quote), cleanup.wrapQuote) {
                                            onCleanup(cleanup.copy(wrapQuote = it))
                                        }
                                        Toggle(stringResource(R.string.cleanup_highlight), cleanup.wrapHighlight) {
                                            onCleanup(cleanup.copy(wrapHighlight = it))
                                        }

                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(stringResource(R.string.settings_default_profile), modifier = Modifier.weight(1f))
                                            OutlinedButton(onClick = { profileMenu = true }) {
                                                Text(defaultProfileLabel)
                                            }
                                            DropdownMenu(
                                                expanded = profileMenu,
                                                onDismissRequest = { profileMenu = false },
                                            ) {
                                                state.availableProfiles.forEach { profile ->
                                                    DropdownMenuItem(
                                                        text = { Text(profileLabel(profile)) },
                                                        onClick = {
                                                            onDefaultProfileId(profile.id)
                                                            profileMenu = false
                                                        },
                                                    )
                                                }
                                            }
                                        }
                                        Text(
                                            stringResource(R.string.settings_default_profile_hint),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }

                                    SettingsSection.CustomRules -> {
                                        RulesSection(
                                            userProfiles = state.userProfiles,
                                            placeholderTemplate = settings.template,
                                            initialSample = state.raw,
                                            onSave = onSaveProfile,
                                            onDelete = onDeleteProfile,
                                        )
                                    }

                                    SettingsSection.AppRules -> {
                                        AppProfileSection(
                                            installedApps = state.installedApps,
                                            mappings = state.appMappings,
                                            availableProfiles = state.availableProfiles,
                                            onSet = onSetAppMapping,
                                            onClear = onClearAppMapping,
                                        )
                                    }

                                    SettingsSection.Records -> {
                                        OutlinedButton(onClick = onOpenHistory, modifier = Modifier.fillMaxWidth()) {
                                            Text(stringResource(R.string.settings_history_button, state.history.size))
                                        }
                                        Text(
                                            stringResource(R.string.settings_outbox_hint),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Button(onClick = onRetryOutbox) {
                                            Text(
                                                if (state.outboxCount > 0) {
                                                    stringResource(R.string.settings_retry_now_count, state.outboxCount)
                                                } else {
                                                    stringResource(R.string.settings_retry_now)
                                                }
                                            )
                                        }
                                    }

                                    SettingsSection.Experimental -> {
                                        Text(
                                            stringResource(R.string.settings_experimental_intro),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Text(
                                            stringResource(R.string.settings_experimental_warning),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        if (state.pendingImportCount > 0) {
                                            Button(onClick = onOpenPendingImport) {
                                                Text(stringResource(R.string.settings_open_pending, state.pendingImportCount))
                                            }
                                        }
                                        when (collectorStatus) {
                                            CollectorStatus.Running -> {
                                                Text(
                                                    stringResource(R.string.settings_collector_ready),
                                                    style = MaterialTheme.typography.bodySmall,
                                                )
                                                Button(onClick = onArmKindleImport) {
                                                    Text(stringResource(R.string.settings_start_collect))
                                                }
                                            }

                                            CollectorStatus.EnabledNotRunning -> {
                                                Text(
                                                    stringResource(R.string.settings_collector_not_running),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.error,
                                                )
                                                OutlinedButton(onClick = onOpenAccessibilitySettings) {
                                                    Text(stringResource(R.string.settings_open_accessibility))
                                                }
                                            }

                                            CollectorStatus.NotEnabled -> {
                                                Text(
                                                    stringResource(R.string.settings_collector_off),
                                                    style = MaterialTheme.typography.bodySmall,
                                                )
                                                OutlinedButton(onClick = onOpenAccessibilitySettings) {
                                                    Text(stringResource(R.string.settings_enable_accessibility))
                                                }
                                            }
                                        }
                                        Toggle(
                                            stringResource(R.string.settings_auto_write_imports),
                                            settings.autoWriteImports,
                                            onAutoWriteImports,
                                        )
                                        Text(
                                            stringResource(R.string.settings_auto_write_hint),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }

                                    SettingsSection.Language -> {
                                        Text(
                                            stringResource(R.string.settings_language_hint),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        OutlinedButton(
                                            onClick = { languageMenu = true },
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Text(currentLanguageSummary)
                                        }
                                        DropdownMenu(
                                            expanded = languageMenu,
                                            onDismissRequest = { languageMenu = false },
                                        ) {
                                            AppLanguage.entries.forEach { option ->
                                                DropdownMenuItem(
                                                    text = { Text(languageLabel(option)) },
                                                    onClick = {
                                                        onLanguage(option)
                                                        languageMenu = false
                                                    },
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private enum class SettingsGroup(val labelRes: Int) {
    Obsidian(R.string.settings_group_obsidian),
    Rules(R.string.settings_group_rules),
    Activity(R.string.settings_group_activity),
    App(R.string.settings_group_app),
}

private enum class SettingsSection(
    val labelRes: Int,
    val group: SettingsGroup,
    val keywords: String,
) {
    WriteTarget(R.string.section_write_target, SettingsGroup.Obsidian, "vault heading path 仓库 标题 路径"),
    Destinations(R.string.section_destinations, SettingsGroup.Obsidian, "destination target inbox 目的地 收件箱"),
    Books(R.string.section_books, SettingsGroup.Obsidian, "book title author year 书籍 书名 作者"),
    Formats(R.string.section_formats, SettingsGroup.Obsidian, "format template tag markdown 模板 格式 标签"),
    WriteMode(R.string.section_write_mode, SettingsGroup.Obsidian, "uri advanced official clipboard return 写入 剪贴板 返回"),
    Cleanup(R.string.section_cleanup, SettingsGroup.Rules, "cleanup unwrap quote highlight url boilerplate 清洗 换行 引用 高亮"),
    CustomRules(R.string.section_custom_rules, SettingsGroup.Rules, "regex custom rule profile 正则 自定义 规则"),
    AppRules(R.string.section_app_rules, SettingsGroup.Rules, "app package mapping 绑定 包名"),
    Records(R.string.section_records, SettingsGroup.Activity, "history outbox retry queue 历史 待发 重发"),
    Experimental(R.string.section_experimental, SettingsGroup.Activity, "kindle notebook accessibility import 抓取 无障碍 实验"),
    Language(R.string.section_language, SettingsGroup.App, "language locale english chinese 语言 中文 英文"),
}

@Composable
fun languageLabel(language: AppLanguage): String = when (language) {
    AppLanguage.System -> stringResource(R.string.language_system)
    AppLanguage.English -> stringResource(R.string.language_english)
    AppLanguage.Chinese -> stringResource(R.string.language_chinese)
}

@Composable
private fun SectionCard(
    title: String,
    summary: String,
    expanded: Boolean,
    highlightSummaryAsError: Boolean,
    onToggle: () -> Unit,
    content: @Composable () -> Unit,
) {
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        label = "sectionChevron",
    )
    Surface(
        shape = RoundedCornerShape(16.dp),
        tonalElevation = if (expanded) 2.dp else 1.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggle)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    Text(
                        summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (highlightSummaryAsError) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Icon(
                    imageVector = Icons.Filled.KeyboardArrowDown,
                    contentDescription = stringResource(
                        if (expanded) R.string.action_collapse else R.string.action_expand
                    ),
                    modifier = Modifier.rotate(chevronRotation),
                )
            }
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    HorizontalDivider()
                    content()
                }
            }
        }
    }
}

@Composable
private fun AttentionBanner(
    text: String,
    actionLabel: String,
    isError: Boolean,
    onAction: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isError) {
                MaterialTheme.colorScheme.errorContainer
            } else {
                MaterialTheme.colorScheme.primaryContainer
            },
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text,
                style = MaterialTheme.typography.bodySmall,
                color = if (isError) {
                    MaterialTheme.colorScheme.onErrorContainer
                } else {
                    MaterialTheme.colorScheme.onPrimaryContainer
                },
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onAction) { Text(actionLabel) }
        }
    }
}

@Composable
private fun EmptyStateBox(
    message: String,
    actionLabel: String,
    onAction: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(onClick = onAction) { Text(actionLabel) }
        }
    }
}

/**
 * Optimistic text field: updates local state immediately on every keystroke so DataStore
 * round-trips never drop characters or jump the cursor.
 */
@Composable
private fun OptimisticField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    supporting: String? = null,
    singleLine: Boolean = true,
) {
    var local by remember { mutableStateOf(value) }
    LaunchedEffect(value) {
        if (value != local) local = value
    }
    OutlinedTextField(
        value = local,
        onValueChange = { next ->
            local = next
            onChange(next)
        },
        label = { Text(label) },
        supportingText = supporting?.let { { Text(it) } },
        singleLine = singleLine,
        keyboardOptions = KeyboardOptions(
            imeAction = if (singleLine) ImeAction.Done else ImeAction.Default,
        ),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun Toggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
