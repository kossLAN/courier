package dev.kosslan.mail.feature.mail

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupProperties
import dev.kosslan.mail.core.model.MailDraft
import dev.kosslan.mail.core.model.MailIdentity
import dev.kosslan.mail.core.ui.R as CoreUiR
import dev.kosslan.mail.core.ui.materialGroupArrangement
import dev.kosslan.mail.core.ui.materialGroupShape

@Composable
internal fun ComposeDetails(
    state: ComposeUiState,
    draft: MailDraft,
    onAction: (ComposeAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val itemCount =
        if (state.showCcBcc) EXPANDED_DETAIL_ITEM_COUNT else COLLAPSED_DETAIL_ITEM_COUNT
    val identityIndex = if (state.showCcBcc) EXPANDED_IDENTITY_INDEX else 1
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = materialGroupArrangement(),
    ) {
        RecipientInput(
            value = state.toText,
            label = stringResource(R.string.mail_compose_to),
            field = RecipientField.TO,
            state = state,
            shape = materialGroupShape(index = 0, itemCount = itemCount),
            onValueChange = { onAction(ComposeAction.ToChanged(it)) },
            onAction = onAction,
            trailingContent = {
                TextButton(onClick = { onAction(ComposeAction.ToggleCcBcc) }) {
                    Text(stringResource(R.string.mail_compose_cc_bcc))
                }
            },
        )
        if (state.showCcBcc) {
            RecipientInput(
                value = state.ccText,
                label = stringResource(R.string.mail_compose_cc),
                field = RecipientField.CC,
                state = state,
                shape = materialGroupShape(index = 1, itemCount = itemCount),
                onValueChange = { onAction(ComposeAction.CcChanged(it)) },
                onAction = onAction,
            )
            RecipientInput(
                value = state.bccText,
                label = stringResource(R.string.mail_compose_bcc),
                field = RecipientField.BCC,
                state = state,
                shape = materialGroupShape(index = 2, itemCount = itemCount),
                onValueChange = { onAction(ComposeAction.BccChanged(it)) },
                onAction = onAction,
            )
        }
        IdentityPicker(
            identities = state.identities,
            selectedId = draft.identityId,
            shape = materialGroupShape(index = identityIndex, itemCount = itemCount),
            onAction = onAction,
        )
        SubjectField(
            subject = draft.subject,
            shape = materialGroupShape(index = itemCount - 1, itemCount = itemCount),
            onAction = onAction,
        )
    }
}

@Composable
private fun RecipientInput(
    value: String,
    label: String,
    field: RecipientField,
    state: ComposeUiState,
    shape: Shape,
    onValueChange: (String) -> Unit,
    onAction: (ComposeAction) -> Unit,
    modifier: Modifier = Modifier,
    trailingContent: @Composable (() -> Unit)? = null,
) {
    Box(modifier = modifier.fillMaxWidth()) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = shape,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp).padding(start = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ComposeFieldLabel(label)
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    modifier = Modifier.weight(1f).padding(horizontal = 10.dp, vertical = 14.dp),
                    textStyle =
                        MaterialTheme.typography.bodyLarge.copy(
                            color = MaterialTheme.colorScheme.onSurface,
                        ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                )
                trailingContent?.invoke()
            }
        }
        DropdownMenu(
            expanded =
                state.activeRecipientField == field &&
                    state.recipientSuggestions.isNotEmpty(),
            onDismissRequest = {
                onAction(ComposeAction.DismissRecipientSuggestions)
            },
            // Never take focus: stealing it from the text field closes the
            // keyboard mid-typing and makes autocomplete unusable.
            properties = PopupProperties(focusable = false),
        ) {
            state.recipientSuggestions.forEach { suggestion ->
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(suggestion.displayName)
                            Text(
                                text = suggestion.email,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    },
                    onClick = {
                        onAction(ComposeAction.RecipientSuggestionSelected(field, suggestion))
                    },
                )
            }
        }
    }
}

@Composable
private fun IdentityPicker(
    identities: List<MailIdentity>,
    selectedId: String?,
    shape: Shape,
    onAction: (ComposeAction) -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val selected = identities.firstOrNull { it.id == selectedId } ?: identities.firstOrNull()
    val selectedLabel =
        selected?.let {
            stringResource(R.string.mail_compose_identity, it.name, it.email)
        }.orEmpty()
    Box {
        Surface(
            onClick = { expanded = identities.size > 1 },
            modifier = Modifier.fillMaxWidth(),
            enabled = identities.size > 1,
            shape = shape,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 54.dp)
                        .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ComposeFieldLabel(stringResource(R.string.mail_compose_from))
                Text(
                    text = selectedLabel,
                    modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyLarge,
                )
                if (identities.size > 1) {
                    Icon(
                        painterResource(CoreUiR.drawable.ic_app_arrow_drop_down),
                        contentDescription = null,
                    )
                }
            }
        }
        IdentityDropdownMenu(
            identities = identities,
            expanded = expanded,
            onDismiss = { expanded = false },
            onSelect = { identityId ->
                expanded = false
                onAction(ComposeAction.IdentitySelected(identityId))
            },
        )
    }
}

@Composable
private fun IdentityDropdownMenu(
    identities: List<MailIdentity>,
    expanded: Boolean,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        modifier = modifier,
    ) {
        identities.forEach { identity ->
            DropdownMenuItem(
                text = {
                    Text(
                        stringResource(
                            R.string.mail_compose_identity,
                            identity.name,
                            identity.email,
                        ),
                    )
                },
                onClick = { onSelect(identity.id) },
            )
        }
    }
}

@Composable
private fun SubjectField(subject: String, shape: Shape, onAction: (ComposeAction) -> Unit) {
    val textStyle =
        MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        BasicTextField(
            value = subject,
            onValueChange = { onAction(ComposeAction.SubjectChanged(it)) },
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 54.dp)
                    .padding(horizontal = 16.dp, vertical = 15.dp),
            textStyle = textStyle,
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            decorationBox = { innerField ->
                if (subject.isEmpty()) {
                    Text(
                        text = stringResource(R.string.mail_compose_subject),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = textStyle,
                    )
                }
                innerField()
            },
        )
    }
}

@Composable
private fun ComposeFieldLabel(text: String) {
    Text(
        text = text,
        modifier = Modifier.width(52.dp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        style = MaterialTheme.typography.labelLarge,
    )
}

private const val EXPANDED_DETAIL_ITEM_COUNT = 5
private const val COLLAPSED_DETAIL_ITEM_COUNT = 3
private const val EXPANDED_IDENTITY_INDEX = 3
