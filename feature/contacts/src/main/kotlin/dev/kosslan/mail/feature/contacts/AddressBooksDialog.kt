package dev.kosslan.mail.feature.contacts

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import dev.kosslan.mail.core.model.AddressBook

@Composable
internal fun AddressBooksDialog(
    addressBooks: List<AddressBook>,
    onAction: (ContactsAction) -> Unit,
) {
    val state = remember { AddressBookDialogState() }
    AlertDialog(
        onDismissRequest = { onAction(ContactsAction.ToggleAddressBooks) },
        title = { Text(stringResource(R.string.contacts_address_books)) },
        text = { AddressBookDialogContent(addressBooks, state, onAction) },
        confirmButton = {
            TextButton(
                onClick = {
                    onAction(ContactsAction.CreateAddressBook(state.newName))
                    state.newName = ""
                },
                enabled = state.newName.isNotBlank(),
            ) {
                Text(stringResource(R.string.contacts_create))
            }
        },
        dismissButton = {
            TextButton(onClick = { onAction(ContactsAction.ToggleAddressBooks) }) {
                Text(stringResource(R.string.contacts_close))
            }
        },
    )
}

@Composable
private fun AddressBookDialogContent(
    addressBooks: List<AddressBook>,
    state: AddressBookDialogState,
    onAction: (ContactsAction) -> Unit,
) {
    Column {
        addressBooks.forEach { addressBook ->
            AddressBookRow(addressBook, state, onAction)
        }
        OutlinedTextField(
            value = state.newName,
            onValueChange = { state.newName = it },
            label = { Text(stringResource(R.string.contacts_new_address_book)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )
    }
}

@Composable
private fun AddressBookRow(
    addressBook: AddressBook,
    state: AddressBookDialogState,
    onAction: (ContactsAction) -> Unit,
) {
    if (state.editingId == addressBook.key.id) {
        AddressBookNameEditor(addressBook, state, onAction)
    } else {
        Row {
            Text(addressBook.name, modifier = Modifier.weight(1f))
            if (addressBook.mayWrite) {
                TextButton(onClick = { state.edit(addressBook) }) {
                    Text(stringResource(R.string.contacts_rename))
                }
                TextButton(
                    onClick = {
                        onAction(ContactsAction.DeleteAddressBook(addressBook.key))
                    },
                ) {
                    Text(stringResource(R.string.contacts_delete))
                }
            }
        }
    }
}

@Composable
private fun AddressBookNameEditor(
    addressBook: AddressBook,
    state: AddressBookDialogState,
    onAction: (ContactsAction) -> Unit,
) {
    Column {
        OutlinedTextField(
            value = state.editingName,
            onValueChange = { state.editingName = it },
            label = { Text(stringResource(R.string.contacts_name)) },
            modifier = Modifier.fillMaxWidth(),
        )
        TextButton(
            onClick = {
                onAction(ContactsAction.RenameAddressBook(addressBook.key, state.editingName))
                state.editingId = null
            },
        ) {
            Text(stringResource(R.string.contacts_save))
        }
    }
}

private class AddressBookDialogState {
    var newName: String by mutableStateOf("")
    var editingId: String? by mutableStateOf(null)
    var editingName: String by mutableStateOf("")

    fun edit(addressBook: AddressBook) {
        editingId = addressBook.key.id
        editingName = addressBook.name
    }
}
