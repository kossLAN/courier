package dev.kosslan.mail.feature.contacts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.kosslan.mail.core.model.AddressBook
import dev.kosslan.mail.core.model.Contact
import dev.kosslan.mail.core.model.ContactDraft
import dev.kosslan.mail.core.model.ContactEmail
import dev.kosslan.mail.core.model.ContactKind
import dev.kosslan.mail.core.model.ContactPhone

@Composable
internal fun ContactEditorDialog(
    editor: ContactEditorState,
    addressBooks: List<AddressBook>,
    contacts: List<Contact>,
    onAction: (ContactsAction) -> Unit,
) {
    val draft = editor.draft
    AlertDialog(
        onDismissRequest = { onAction(ContactsAction.DismissEditor) },
        title = { ContactEditorTitle(isNew = editor.contactKey == null) },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ContactKindPicker(draft.kind) {
                    onAction(ContactsAction.EditorChanged(draft.copy(kind = it)))
                }
                OutlinedTextField(
                    value = draft.displayName,
                    onValueChange = {
                        onAction(ContactsAction.EditorChanged(draft.copy(displayName = it)))
                    },
                    label = { Text(stringResource(R.string.contacts_name)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                if (draft.kind == ContactKind.GROUP) {
                    GroupMemberPicker(editor, contacts, onAction)
                } else {
                    ContactFields(editor, onAction)
                }
                AddressBookPicker(editor, addressBooks, onAction)
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onAction(ContactsAction.SaveContact) },
                enabled = !editor.isSaving,
            ) {
                Text(stringResource(R.string.contacts_save))
            }
        },
        dismissButton = {
            Row {
                if (editor.contactKey != null) {
                    TextButton(onClick = { onAction(ContactsAction.DeleteContact) }) {
                        Text(stringResource(R.string.contacts_delete))
                    }
                }
                TextButton(onClick = { onAction(ContactsAction.DismissEditor) }) {
                    Text(stringResource(R.string.contacts_cancel))
                }
            }
        },
    )
}

@Composable
private fun ContactEditorTitle(isNew: Boolean) {
    Text(
        stringResource(
            if (isNew) R.string.contacts_add else R.string.contacts_edit,
        ),
    )
}

@Composable
private fun ContactKindPicker(kind: ContactKind, onSelect: (ContactKind) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
            selected = kind != ContactKind.GROUP,
            onClick = { onSelect(ContactKind.INDIVIDUAL) },
            label = { Text(stringResource(R.string.contacts_person)) },
        )
        FilterChip(
            selected = kind == ContactKind.GROUP,
            onClick = { onSelect(ContactKind.GROUP) },
            label = { Text(stringResource(R.string.contacts_group)) },
        )
    }
}

@Composable
private fun ContactFields(editor: ContactEditorState, onAction: (ContactsAction) -> Unit) {
    val draft = editor.draft
    val email = draft.emails.firstOrNull()?.address.orEmpty()
    val phone = draft.phones.firstOrNull()?.number.orEmpty()
    Column {
        OutlinedTextField(
            value = email,
            onValueChange = {
                onAction(
                    ContactsAction.EditorChanged(
                        draft.copy(emails = it.toContactEmails()),
                    ),
                )
            },
            label = { Text(stringResource(R.string.contacts_email)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )
        OutlinedTextField(
            value = phone,
            onValueChange = {
                onAction(
                    ContactsAction.EditorChanged(
                        draft.copy(phones = it.toContactPhones()),
                    ),
                )
            },
            label = { Text(stringResource(R.string.contacts_phone)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )
        OutlinedTextField(
            value = draft.organization.orEmpty(),
            onValueChange = {
                onAction(ContactsAction.EditorChanged(draft.copy(organization = it)))
            },
            label = { Text(stringResource(R.string.contacts_organization)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )
        OutlinedTextField(
            value = draft.notes.orEmpty(),
            onValueChange = {
                onAction(ContactsAction.EditorChanged(draft.copy(notes = it)))
            },
            label = { Text(stringResource(R.string.contacts_notes)) },
            modifier = Modifier.fillMaxWidth(),
            minLines = 2,
        )
    }
}

private fun String.toContactEmails(): List<ContactEmail> =
    takeIf(String::isNotBlank)?.let { listOf(ContactEmail("e0", it)) }.orEmpty()

private fun String.toContactPhones(): List<ContactPhone> =
    takeIf(String::isNotBlank)?.let { listOf(ContactPhone("p0", it)) }.orEmpty()

@Composable
private fun GroupMemberPicker(
    editor: ContactEditorState,
    contacts: List<Contact>,
    onAction: (ContactsAction) -> Unit,
) {
    val selected = editor.draft.memberIds
    Column {
        Text(stringResource(R.string.contacts_members))
        contacts
            .filter { it.key.accountId == editor.addressBook.accountId && !it.isGroup }
            .forEach { contact ->
                FilterChip(
                    selected = contact.key.id in selected,
                    onClick = {
                        val updated =
                            if (contact.key.id in selected) {
                                selected - contact.key.id
                            } else {
                                selected + contact.key.id
                            }
                        onAction(
                            ContactsAction.EditorChanged(editor.draft.copy(memberIds = updated)),
                        )
                    },
                    label = { Text(contact.displayName) },
                )
            }
    }
}

@Composable
private fun AddressBookPicker(
    editor: ContactEditorState,
    addressBooks: List<AddressBook>,
    onAction: (ContactsAction) -> Unit,
) {
    Text(stringResource(R.string.contacts_address_book))
    addressBooks
        .filter {
            it.key.accountId == editor.addressBook.accountId && it.mayWrite
        }.forEach { addressBook ->
            FilterChip(
                selected = editor.addressBook == addressBook.key,
                onClick = {
                    onAction(ContactsAction.EditorAddressBookChanged(addressBook.key))
                },
                modifier = Modifier.padding(end = 8.dp),
                label = { Text(addressBook.name) },
            )
        }
}
