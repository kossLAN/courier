package dev.kosslan.mail.feature.contacts

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import dev.kosslan.mail.core.model.AddressBook
import dev.kosslan.mail.core.model.AddressBookKey
import dev.kosslan.mail.core.model.Contact
import dev.kosslan.mail.core.model.ContactEmail
import dev.kosslan.mail.core.model.ContactKey
import dev.kosslan.mail.core.model.ContactKind
import dev.kosslan.mail.core.model.ContactPhone
import dev.kosslan.mail.core.ui.MailTheme

@Preview(name = "Contacts light", showBackground = true)
@Composable
private fun ContactsLightPreview() {
    MailTheme(darkTheme = false) {
        ContactsScreen(previewContactsState(), {}, {})
    }
}

@Preview(name = "Contacts dark", showBackground = true)
@Composable
private fun ContactsDarkPreview() {
    MailTheme(darkTheme = true) {
        ContactsScreen(previewContactsState(), {}, {})
    }
}

internal fun previewContactsState(): ContactsUiState {
    val accountId = "account-1"
    val addressBook =
        AddressBook(AddressBookKey(accountId, "personal"), "Personal", isDefault = true)
    return ContactsUiState(
        accountId = accountId,
        addressBooks = listOf(addressBook),
        contacts =
            listOf(
                Contact(
                    key = ContactKey(accountId, "ada"),
                    displayName = "Ada Lovelace",
                    givenName = "Ada",
                    surname = "Lovelace",
                    emails = listOf(ContactEmail("e0", "ada@example.com", isWork = true)),
                    phones = listOf(ContactPhone("p0", "+1 555 0100")),
                    addressBookIds = setOf(addressBook.key.id),
                ),
                Contact(
                    key = ContactKey(accountId, "team"),
                    kind = ContactKind.GROUP,
                    displayName = "Release team",
                    addressBookIds = setOf(addressBook.key.id),
                    memberIds = setOf("ada", "grace"),
                ),
            ),
    )
}
