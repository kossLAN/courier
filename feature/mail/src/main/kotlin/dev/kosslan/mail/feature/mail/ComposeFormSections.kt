package dev.kosslan.mail.feature.mail

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.kosslan.mail.core.model.ComposeBodyFormat
import dev.kosslan.mail.core.model.DraftAttachment
import dev.kosslan.mail.core.model.EmailTemplate
import dev.kosslan.mail.core.ui.R as CoreUiR
import dev.kosslan.mail.core.ui.RichTextCommand
import dev.kosslan.mail.core.ui.RichTextEditorController
import kotlinx.coroutines.launch

@Composable
internal fun BodyFormatPicker(format: ComposeBodyFormat, onAction: (ComposeAction) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilterChip(
            selected = format == ComposeBodyFormat.RICH_TEXT,
            onClick = {
                onAction(ComposeAction.BodyFormatChanged(ComposeBodyFormat.RICH_TEXT))
            },
            label = { Text(stringResource(R.string.mail_compose_rich_text)) },
        )
        FilterChip(
            selected = format == ComposeBodyFormat.PLAIN_TEXT,
            onClick = {
                onAction(ComposeAction.BodyFormatChanged(ComposeBodyFormat.PLAIN_TEXT))
            },
            label = { Text(stringResource(R.string.mail_compose_plain_text)) },
        )
    }
}

@Composable
internal fun FormattingToolbar(controller: RichTextEditorController) {
    val selection by controller.selection.collectAsState()
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FormatChip(R.string.mail_format_bold, selection.bold) {
            controller.execute(RichTextCommand.BOLD)
        }
        FormatChip(R.string.mail_format_italic, selection.italic) {
            controller.execute(RichTextCommand.ITALIC)
        }
        FormatChip(R.string.mail_format_underline, selection.underline) {
            controller.execute(RichTextCommand.UNDERLINE)
        }
        FormatChip(R.string.mail_format_bullets, selection.unorderedList) {
            controller.execute(RichTextCommand.UNORDERED_LIST)
        }
        FormatChip(R.string.mail_format_numbered, selection.orderedList) {
            controller.execute(RichTextCommand.ORDERED_LIST)
        }
        FormatChip(R.string.mail_format_quote, selection.blockQuote) {
            controller.execute(RichTextCommand.BLOCK_QUOTE)
        }
    }
}

@Composable
private fun FormatChip(labelResource: Int, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(stringResource(labelResource)) },
    )
}

@Composable
internal fun AttachmentSection(
    attachments: List<DraftAttachment>,
    onAction: (ComposeAction) -> Unit,
) {
    if (attachments.isEmpty()) return
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        attachments.forEach { attachment ->
            AssistChip(
                onClick = { onAction(ComposeAction.AttachmentRemoved(attachment.id)) },
                label = {
                    Text(
                        stringResource(
                            R.string.mail_compose_remove_attachment,
                            attachment.name,
                        ),
                    )
                },
            )
        }
    }
}

@Composable
internal fun TemplateButton(
    templates: List<EmailTemplate>,
    controller: RichTextEditorController,
    isRichText: Boolean,
    onAction: (ComposeAction) -> Unit,
) {
    var showSaveDialog by rememberSaveable { mutableStateOf(false) }
    var expanded by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Box {
        TextButton(onClick = { expanded = true }) {
            Text(text = stringResource(R.string.mail_compose_templates))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            templates.forEach { template ->
                DropdownMenuItem(
                    text = { Text(template.name) },
                    onClick = {
                        expanded = false
                        onAction(ComposeAction.TemplateSelected(template))
                    },
                    trailingIcon = {
                        IconButton(
                            onClick = {
                                onAction(ComposeAction.TemplateDeleted(template.id))
                            },
                        ) {
                            Icon(
                                painter = painterResource(CoreUiR.drawable.ic_app_delete),
                                contentDescription =
                                    stringResource(
                                        R.string.mail_template_delete,
                                        template.name,
                                    ),
                            )
                        }
                    },
                )
            }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.mail_template_save)) },
                onClick = {
                    expanded = false
                    showSaveDialog = true
                },
            )
        }
        if (showSaveDialog) {
            SaveTemplateDialog(
                onDismiss = { showSaveDialog = false },
                onSave = { name ->
                    scope.launch {
                        val html = if (isRichText) controller.getHtml() else null
                        onAction(ComposeAction.TemplateSaved(name, html))
                        showSaveDialog = false
                    }
                },
            )
        }
    }
}

@Composable
private fun SaveTemplateDialog(onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.mail_template_save_title)) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(stringResource(R.string.mail_template_name)) },
                singleLine = true,
            )
        },
        confirmButton = {
            TextButton(onClick = { onSave(name) }, enabled = name.isNotBlank()) {
                Text(stringResource(R.string.mail_template_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.mail_cancel))
            }
        },
    )
}
