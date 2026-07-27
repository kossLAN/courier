package dev.kosslan.mail.core.database

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ContactsAccountMailStoreTest {
    private val database =
        MailDatabase.inMemory(ApplicationProvider.getApplicationContext<Context>())
    private val store: AccountMailStore = RoomAccountMailStore(database)

    @After
    fun tearDown() {
        store.close()
    }

    @Test
    fun `address book replacement is isolated by JMAP account`() = runTest {
        store.replaceAddressBooks(
            "acc-1",
            listOf(addressBook("acc-1", "book-old", "Old")),
        )
        store.replaceAddressBooks(
            "acc-shared",
            listOf(addressBook("acc-shared", "book-shared", "Shared")),
        )

        store.replaceAddressBooks(
            "acc-1",
            listOf(addressBook("acc-1", "book-new", "New")),
        )

        assertEquals(
            listOf("acc-1:book-new", "acc-shared:book-shared"),
            store.observeAddressBooks().first().map { "${it.accountId}:${it.id}" },
        )
    }

    @Test
    fun `contact upsert and delete retain other accounts`() = runTest {
        store.replaceContactCards(
            "acc-1",
            listOf(contact("acc-1", "contact-1", "Ada")),
        )
        store.replaceContactCards(
            "acc-shared",
            listOf(contact("acc-shared", "contact-1", "Grace")),
        )

        store.upsertContactCard(contact("acc-1", "contact-1", "Ada Updated"))
        store.deleteContactCards("acc-1", setOf("contact-1"))

        assertEquals(
            listOf("acc-shared:contact-1:Grace"),
            store.observeContactCards().first().map {
                "${it.accountId}:${it.id}:${it.displayName}"
            },
        )
    }

    private fun addressBook(accountId: String, id: String, name: String): StoredAddressBook =
        StoredAddressBook(
            accountId = accountId,
            id = id,
            name = name,
            description = null,
            isDefault = false,
            isSubscribed = true,
            sortOrder = 0,
        )

    private fun contact(accountId: String, id: String, name: String): StoredContactCard =
        StoredContactCard(
            accountId = accountId,
            id = id,
            addressBookIds = setOf("book-1"),
            displayName = name,
            sortName = name,
            payloadJson = """{"id":"$id","name":{"full":"$name"}}""",
        )
}
