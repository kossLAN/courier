package dev.kosslan.mail.feature.contacts

import dev.kosslan.mail.core.model.AddressBook
import dev.kosslan.mail.core.model.AddressBookKey
import dev.kosslan.mail.core.model.Contact
import dev.kosslan.mail.core.model.ContactKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ContactsViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `account change observes cached contacts and refreshes`() = runTest(dispatcher) {
        val repository = FakeContactRepository()
        repository.addressBooks.value =
            listOf(AddressBook(AddressBookKey("acc-1", "personal"), "Personal"))
        repository.contacts.value =
            listOf(Contact(ContactKey("acc-1", "ada"), displayName = "Ada Lovelace"))
        val viewModel = ContactsViewModel(FakeContactSessionManager(repository))

        viewModel.onAction(ContactsAction.AccountChanged("local-account"))
        advanceUntilIdle()

        assertEquals(
            listOf("Ada Lovelace"),
            viewModel.state.value.contacts.map {
                it.displayName
            },
        )
        assertEquals(1, repository.refreshCalls)
        assertNull(viewModel.state.value.error)
    }

    @Test
    fun `group editor persists selected members`() = runTest(dispatcher) {
        val repository = FakeContactRepository()
        repository.addressBooks.value =
            listOf(
                AddressBook(
                    AddressBookKey("acc-1", "personal"),
                    "Personal",
                    isDefault = true,
                ),
            )
        val viewModel = ContactsViewModel(FakeContactSessionManager(repository))
        viewModel.onAction(ContactsAction.AccountChanged("local-account"))
        advanceUntilIdle()

        viewModel.onAction(ContactsAction.AddContact)
        val editor = requireNotNull(viewModel.state.value.editor)
        viewModel.onAction(
            ContactsAction.EditorChanged(
                editor.draft.copy(
                    displayName = "Team",
                    kind = dev.kosslan.mail.core.model.ContactKind.GROUP,
                    memberIds = setOf("ada"),
                ),
            ),
        )
        viewModel.onAction(ContactsAction.SaveContact)
        advanceUntilIdle()

        assertEquals(setOf("ada"), repository.createdDraft?.memberIds)
        assertNull(viewModel.state.value.editor)
    }
}
