package com.duzui.sharetoobsi.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.duzui.sharetoobsi.R
import com.duzui.sharetoobsi.data.HistoryEntity
import com.duzui.sharetoobsi.domain.HistoryFilter
import com.duzui.sharetoobsi.domain.OutcomeFilter
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val STAMP = DateTimeFormatter.ofPattern("MM-dd HH:mm")

/**
 * What has been written, newest first, with search and destination/outcome filters.
 *
 * Resend is offered because "dispatched" only ever meant the intent left the app — if a
 * write quietly did not land, re-sending is the only remedy available.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    entries: List<HistoryEntity>,
    onBack: () -> Unit,
    onResend: (HistoryEntity) -> Unit,
    onCopy: (String) -> Unit,
    onLoadInEditor: (HistoryEntity) -> Unit,
    onClear: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var outcomeFilter by remember { mutableStateOf(OutcomeFilter.All) }
    var targetFilter by remember { mutableStateOf<String?>(null) }
    var expandedId by remember { mutableStateOf<Long?>(null) }
    var confirmingClear by remember { mutableStateOf(false) }

    val distinctTargets = remember(entries) {
        HistoryFilter.distinctTargets(entries) { it.targetPath }
    }
    val visible = remember(entries, query, targetFilter, outcomeFilter) {
        HistoryFilter.filter(
            items = entries,
            query = query,
            targetPath = targetFilter,
            outcome = outcomeFilter,
            pathOf = { it.targetPath },
            headingOf = { it.heading },
            payloadOf = { it.payload },
            outcomeOf = { it.outcome },
        )
    }

    if (confirmingClear) {
        AlertDialog(
            onDismissRequest = { confirmingClear = false },
            title = { Text(stringResource(R.string.history_clear_confirm_title)) },
            text = { Text(stringResource(R.string.history_clear_confirm_body, entries.size)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmingClear = false
                        onClear()
                    },
                ) { Text(stringResource(R.string.history_clear)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmingClear = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.history_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
                actions = {
                    if (entries.isNotEmpty()) {
                        TextButton(onClick = { confirmingClear = true }) {
                            Text(stringResource(R.string.history_clear))
                        }
                    }
                },
            )
        },
    ) { insets ->
        if (entries.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(insets)
                    .padding(24.dp),
            ) {
                Text(stringResource(R.string.history_empty), style = MaterialTheme.typography.bodyLarge)
            }
            return@Scaffold
        }

        Column(modifier = Modifier.fillMaxSize().padding(insets)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(stringResource(R.string.history_search_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = outcomeFilter == OutcomeFilter.All,
                        onClick = { outcomeFilter = OutcomeFilter.All },
                        label = { Text(stringResource(R.string.history_filter_all)) },
                    )
                    FilterChip(
                        selected = outcomeFilter == OutcomeFilter.Sent,
                        onClick = { outcomeFilter = OutcomeFilter.Sent },
                        label = { Text(stringResource(R.string.history_filter_sent)) },
                    )
                    FilterChip(
                        selected = outcomeFilter == OutcomeFilter.Failed,
                        onClick = { outcomeFilter = OutcomeFilter.Failed },
                        label = { Text(stringResource(R.string.history_filter_failed)) },
                    )
                }
                if (distinctTargets.size > 1) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(
                            selected = targetFilter == null,
                            onClick = { targetFilter = null },
                            label = { Text(stringResource(R.string.history_filter_all_targets)) },
                        )
                        distinctTargets.forEach { path ->
                            val shortName = path.substringAfterLast('/').removeSuffix(".md").ifBlank { path }
                            FilterChip(
                                selected = targetFilter == path,
                                onClick = { targetFilter = if (targetFilter == path) null else path },
                                label = { Text(shortName) },
                            )
                        }
                    }
                }
            }
            HorizontalDivider()

            if (visible.isEmpty()) {
                Column(modifier = Modifier.fillMaxSize().padding(24.dp)) {
                    Text(stringResource(R.string.history_no_results), style = MaterialTheme.typography.bodyMedium)
                }
                return@Scaffold
            }

            LazyColumn(modifier = Modifier.weight(1f)) {
                items(visible, key = { it.id }) { entry ->
                    val expanded = expandedId == entry.id
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { expandedId = if (expanded) null else entry.id }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                stamp(entry.createdAt),
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                outcomeLabel(entry),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (entry.outcome == "Dispatched") {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.error
                                },
                            )
                        }
                        Text(
                            buildString {
                                append(entry.targetPath)
                                entry.heading?.let { append(" › ").append(it) }
                            },
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Text(
                            entry.payload,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = if (expanded) Int.MAX_VALUE else 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { onResend(entry) }) {
                                Text(stringResource(R.string.history_resend))
                            }
                            TextButton(onClick = { onCopy(entry.payload) }) {
                                Text(stringResource(R.string.history_copy))
                            }
                            TextButton(onClick = { onLoadInEditor(entry) }) {
                                Text(stringResource(R.string.history_edit_resend))
                            }
                        }
                    }
                    HorizontalDivider()
                }
            }
        }
    }
}

private fun stamp(epochMillis: Long): String =
    Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).format(STAMP)

@Composable
private fun outcomeLabel(entry: HistoryEntity): String = when (entry.outcome) {
    "Dispatched" -> stringResource(
        if (entry.viaClipboard) R.string.history_sent_clipboard else R.string.history_sent
    )
    "NoObsidian" -> stringResource(R.string.history_no_obsidian)
    else -> stringResource(R.string.history_failed)
}
