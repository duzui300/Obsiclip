package com.duzui.sharetoobsi.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.duzui.sharetoobsi.R
import com.duzui.sharetoobsi.data.ProfileEntity
import com.duzui.sharetoobsi.domain.Cleanup
import com.duzui.sharetoobsi.domain.CleanupOptions
import com.duzui.sharetoobsi.domain.LineDisposition
import com.duzui.sharetoobsi.domain.SourceProfile
import com.duzui.sharetoobsi.domain.compileRules

/**
 * Writes a rule set, with an inline live preview that runs the exact [Cleanup.inspect]
 * pipeline on sample text so every regex can be verified before saving.
 *
 * Rules that do not compile are named rather than dropped: a regex that silently matches
 * nothing looks exactly like a regex that works, and that is the worst thing a cleaning
 * rule can do.
 */
@Composable
fun ProfileEditorDialog(
    existing: ProfileEntity?,
    placeholderTemplate: String,
    initialSample: String = "",
    onDismiss: () -> Unit,
    onSave: (rowId: Long?, name: String, lineRules: String, inlineRules: String, template: String) -> Unit,
) {
    val defaultSample = stringResource(R.string.profile_preview_sample_default)
    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var lineRules by remember { mutableStateOf(existing?.lineRules.orEmpty()) }
    var inlineRules by remember { mutableStateOf(existing?.inlineRules.orEmpty()) }
    var template by remember { mutableStateOf(existing?.template.orEmpty()) }
    var sample by remember { mutableStateOf(initialSample.ifBlank { defaultSample }) }
    var showPreview by remember { mutableStateOf(false) }

    val compiledLines = compileRules(lineRules)
    val compiledInlines = compileRules(inlineRules)
    val previewProfile = SourceProfile(
        id = "preview",
        label = name,
        linePatterns = compiledLines.patterns,
        inlinePatterns = compiledInlines.patterns,
        template = template.trim(),
    )
    val inspection = if (showPreview) {
        Cleanup.inspect(sample, previewProfile, CleanupOptions(wrapQuote = false))
    } else {
        null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(if (existing == null) R.string.profile_new else R.string.profile_edit)
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.field_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                RulesField(
                    label = stringResource(R.string.profile_drop_lines),
                    hint = stringResource(R.string.profile_drop_lines_hint),
                    value = lineRules,
                    onValueChange = { lineRules = it },
                    invalid = compiledLines.invalid,
                )

                RulesField(
                    label = stringResource(R.string.profile_inline),
                    hint = stringResource(R.string.profile_inline_hint),
                    value = inlineRules,
                    onValueChange = { inlineRules = it },
                    invalid = compiledInlines.invalid,
                )

                OutlinedTextField(
                    value = template,
                    onValueChange = { template = it },
                    label = { Text(stringResource(R.string.profile_template)) },
                    supportingText = { Text(stringResource(R.string.profile_template_hint)) },
                    placeholder = { Text(placeholderTemplate) },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )

                TextButton(
                    onClick = { showPreview = !showPreview },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        stringResource(R.string.profile_preview_title) +
                            if (showPreview) " ▲" else " ▼"
                    )
                }

                if (showPreview && inspection != null) {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedTextField(
                                value = sample,
                                onValueChange = { sample = it },
                                label = { Text(stringResource(R.string.profile_preview_sample_label)) },
                                minLines = 3,
                                modifier = Modifier.fillMaxWidth(),
                                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            )
                            inspection.lines.forEach { item ->
                                val dropped = item.disposition == LineDisposition.DroppedByRule ||
                                    item.disposition == LineDisposition.DroppedLoneUrl ||
                                    item.disposition == LineDisposition.DroppedLinkFooter
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        dispositionLabel(item.disposition),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = when (item.disposition) {
                                            LineDisposition.Kept -> MaterialTheme.colorScheme.onSurfaceVariant
                                            LineDisposition.Edited -> MaterialTheme.colorScheme.primary
                                            else -> MaterialTheme.colorScheme.error
                                        },
                                    )
                                    Text(
                                        text = if (item.disposition == LineDisposition.Edited) {
                                            item.result
                                        } else {
                                            item.original
                                        },
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFamily = FontFamily.Monospace,
                                            textDecoration = if (dropped) TextDecoration.LineThrough else null,
                                        ),
                                        color = if (dropped) {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                    )
                                }
                            }
                            HorizontalDivider()
                            Text(
                                stringResource(R.string.profile_preview_output_label),
                                style = MaterialTheme.typography.labelSmall,
                            )
                            Text(
                                inspection.output.ifBlank { stringResource(R.string.profile_preview_empty) },
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(existing?.id, name, lineRules, inlineRules, template) },
                enabled = name.isNotBlank() &&
                    compiledLines.invalid.isEmpty() &&
                    compiledInlines.invalid.isEmpty(),
            ) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

@Composable
private fun dispositionLabel(disposition: LineDisposition): String = when (disposition) {
    LineDisposition.DroppedByRule -> stringResource(R.string.profile_badge_dropped)
    LineDisposition.DroppedLoneUrl -> stringResource(R.string.profile_badge_url)
    LineDisposition.DroppedLinkFooter -> stringResource(R.string.profile_badge_footer)
    LineDisposition.Edited -> stringResource(R.string.profile_badge_edited)
    LineDisposition.Kept -> stringResource(R.string.profile_badge_kept)
}

@Composable
private fun RulesField(
    label: String,
    hint: String,
    value: String,
    onValueChange: (String) -> Unit,
    invalid: List<String>,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(label) },
            supportingText = { Text(hint) },
            isError = invalid.isNotEmpty(),
            minLines = 3,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 120.dp),
        )
        if (invalid.isNotEmpty()) {
            Text(
                stringResource(R.string.profile_invalid) + invalid.joinToString("　"),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}
