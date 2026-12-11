package com.duzui.sharetoobsi.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.unit.dp
import com.duzui.sharetoobsi.R
import com.duzui.sharetoobsi.data.FormatEntity
import com.duzui.sharetoobsi.domain.Defaults
import com.duzui.sharetoobsi.domain.Template
import com.duzui.sharetoobsi.domain.TemplateValues
import java.time.LocalDate

/**
 * Named output shapes, so a target can pick one instead of everybody editing the one
 * global template until it stops suiting anyone.
 *
 * The global template stays as "the default", which is what a target with no format of its
 * own gets — that keeps the existing edited template meaningful rather than migrating it.
 */
@Composable
fun FormatsSection(
    formats: List<FormatEntity>,
    onSave: (rowId: Long?, name: String, template: String) -> Unit,
    onDelete: (FormatEntity) -> Unit,
) {
    var editing by remember { mutableStateOf<FormatEntity?>(null) }
    var creating by remember { mutableStateOf(false) }

    if (creating || editing != null) {
        FormatEditorDialog(
            existing = editing,
            onDismiss = {
                creating = false
                editing = null
            },
            onSave = { id, name, template ->
                onSave(id, name, template)
                creating = false
                editing = null
            },
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            stringResource(R.string.formats_hint),
            style = MaterialTheme.typography.bodySmall,
        )
        OutlinedButton(onClick = { creating = true }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.formats_new))
        }

        formats.forEach { format ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(format.name, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        format.template.replace("\n", "⏎"),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                IconButton(onClick = { editing = format }) {
                    Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.action_edit))
                }
                IconButton(onClick = { onDelete(format) }) {
                    Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.action_delete))
                }
            }
        }
    }
}

@Composable
private fun FormatEditorDialog(
    existing: FormatEntity?,
    onDismiss: () -> Unit,
    onSave: (rowId: Long?, name: String, template: String) -> Unit,
) {
    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var template by remember { mutableStateOf(existing?.template.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(if (existing == null) R.string.formats_new else R.string.formats_edit)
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
                OutlinedTextField(
                    value = template,
                    onValueChange = { template = it },
                    label = { Text(stringResource(R.string.formats_template)) },
                    supportingText = {
                        Text(stringResource(R.string.settings_placeholders_prefix) + Template.placeholders.joinToString(" ") { "{$it}" })
                    },
                    minLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    stringResource(R.string.formats_example),
                    style = MaterialTheme.typography.bodySmall,
                )
                if (template.isNotBlank()) {
                    val samplePreview = Template.render(
                        template,
                        TemplateValues(
                            text = stringResource(R.string.formats_preview_sample_text),
                            title = stringResource(R.string.formats_preview_sample_title),
                            author = stringResource(R.string.formats_preview_sample_author),
                            year = "2024",
                            tags = Defaults.TAGS,
                            page = "p. 42",
                            date = LocalDate.now().toString(),
                        ),
                    )
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                stringResource(R.string.formats_preview_label),
                                style = MaterialTheme.typography.labelSmall,
                            )
                            Text(
                                samplePreview,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(existing?.id, name, template) },
                enabled = name.isNotBlank() && template.isNotBlank(),
            ) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}
