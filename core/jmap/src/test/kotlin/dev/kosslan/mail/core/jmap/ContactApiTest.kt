package dev.kosslan.mail.core.jmap

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

class ContactApiTest {
    private lateinit var server: MockWebServer
    private lateinit var client: JmapClient
    private lateinit var api: ContactApi

    @BeforeEach
    fun setUp() {
        server = MockWebServer()
        server.start()
        client = JmapClient(OkHttpClient())
        api = ContactApi(client)
    }

    @AfterEach
    fun tearDown() {
        server.close()
    }

    @Test
    @DisplayName("should fetch address books")
    fun fetchesAddressBooks() = runTest {
        connect()
        enqueue(
            "AddressBook/get",
            """{"accountId":"acc-1","list":[{"id":"ab-1","name":"Personal"}]}""",
        )

        val books = api.getAddressBooks()

        assertEquals(listOf(AddressBookDto(id = "ab-1", name = "Personal")), books)
        assertEquals("acc-1", requestArguments().string("accountId"))
    }

    @Test
    @DisplayName("should query contacts with text filter")
    fun queriesContactsWithTextFilter() = runTest {
        connect()
        enqueue(
            "ContactCard/query",
            """{"accountId":"acc-1","ids":["c1","c2"]}""",
        )

        val ids = api.queryContacts(ContactQueryFilter(text = "john"))

        assertEquals(listOf("c1", "c2"), ids)
        assertEquals("john", requestArguments().objectValue("filter")?.string("text"))
    }

    @Test
    @DisplayName("should omit filter when none provided")
    fun omitsFilterWhenNoneProvided() = runTest {
        connect()
        enqueue("ContactCard/query", """{"accountId":"acc-1","ids":[]}""")

        api.queryContacts()

        assertFalse("filter" in requestArguments())
    }

    @Test
    @DisplayName("ContactCard query omits unsupported sort for Stalwart")
    fun contactCardQueryOmitsUnsupportedSortForStalwart() = runTest {
        connect()
        enqueue("ContactCard/query", """{"accountId":"acc-1","ids":[]}""")

        api.queryContacts(ContactQueryFilter(text = "Jane"))

        assertFalse("sort" in requestArguments())
    }

    @Test
    @DisplayName("should fetch contacts by id")
    fun fetchesContactsById() = runTest {
        connect()
        enqueue(
            "ContactCard/get",
            """
            {
              "accountId":"acc-1",
              "list":[
                {"id":"c1","name":{"components":[{"kind":"given","value":"John"}]}}
              ]
            }
            """.trimIndent(),
        )

        val contacts = api.getContacts(listOf("c1"))

        assertEquals("c1", contacts.single().string("id"))
        assertEquals("c1", requestArguments().arrayStrings("ids").single())
    }

    @Test
    @DisplayName("should create a contact in the specified address book")
    fun createsContactInSpecifiedAddressBook() = runTest {
        connect()
        enqueue(
            "ContactCard/set",
            """
            {
              "accountId":"acc-1",
              "created":{"new-contact":{"id":"c-new","addressBookIds":{"ab-1":true}}}
            }
            """.trimIndent(),
        )

        val created =
            api.createContact(
                json("""{"name":{"components":[{"kind":"given","value":"Jane"}]}}"""),
                "ab-1",
            )

        assertEquals("c-new", created.string("id"))
        val payload =
            requestArguments()
                .objectValue("create")
                ?.objectValue("new-contact")
        assertTrue(payload?.objectValue("addressBookIds")?.boolean("ab-1") == true)
    }

    @Test
    @DisplayName("should update contact fields")
    fun updatesContactFields() = runTest {
        connect()
        enqueue("ContactCard/set", """{"accountId":"acc-1","updated":{"c1":null}}""")

        api.updateContact("c1", json("""{"kind":"individual"}"""))

        assertEquals(
            "individual",
            requestArguments().objectValue("update")?.objectValue("c1")?.string("kind"),
        )
    }

    @Test
    @DisplayName("should destroy contacts by ids")
    fun destroysContactsByIds() = runTest {
        connect()
        enqueue(
            "ContactCard/set",
            """{"accountId":"acc-1","destroyed":["c1","c2"]}""",
        )

        api.deleteContacts(listOf("c1", "c2"))

        assertEquals(listOf("c1", "c2"), requestArguments().arrayStrings("destroy"))
    }

    @Test
    @DisplayName("creates a book and returns the created entity")
    fun createsBookAndReturnsCreatedEntity() = runTest {
        connect()
        enqueue(
            "AddressBook/set",
            """{"accountId":"acc-1","created":{"new-book":{"id":"ab-9"}}}""",
        )

        val book = api.createAddressBook("Work")

        assertEquals(AddressBookDto(id = "ab-9", name = "Work"), book)
        assertEquals(
            "Work",
            requestArguments().objectValue("create")?.objectValue("new-book")?.string("name"),
        )
    }

    @Test
    @DisplayName("throws when the server refuses to create")
    fun throwsWhenServerRefusesToCreate() {
        assertThrows(JmapException::class.java) {
            runTest {
                connect()
                enqueue(
                    "AddressBook/set",
                    """
                    {
                      "accountId":"acc-1",
                      "notCreated":{"new-book":{"description":"nope"}}
                    }
                    """.trimIndent(),
                )
                api.createAddressBook("X")
            }
        }.also { error -> assertTrue(error.message.orEmpty().contains("nope")) }
    }

    @Test
    @DisplayName("forwards only settable properties")
    fun forwardsOnlySettableProperties() = runTest {
        connect()
        enqueue("AddressBook/set", """{"accountId":"acc-1","updated":{"ab-1":null}}""")

        api.updateAddressBook("ab-1", name = "Renamed")

        val update = requestArguments().objectValue("update")?.objectValue("ab-1")
        assertEquals(setOf("name"), update?.keys)
        assertEquals("Renamed", update?.string("name"))
    }

    @Test
    @DisplayName("destroys the book by id")
    fun destroysBookById() = runTest {
        connect()
        enqueue(
            "AddressBook/set",
            """{"accountId":"acc-1","destroyed":["ab-1"]}""",
        )

        api.deleteAddressBook("ab-1")

        assertEquals(listOf("ab-1"), requestArguments().arrayStrings("destroy"))
    }

    @Test
    @DisplayName("throws when destroy fails")
    fun throwsWhenDestroyFails() {
        assertThrows(JmapException::class.java) {
            runTest {
                connect()
                enqueue(
                    "AddressBook/set",
                    """
                    {
                      "accountId":"acc-1",
                      "notDestroyed":{"ab-1":{"description":"in use"}}
                    }
                    """.trimIndent(),
                )
                api.deleteAddressBook("ab-1")
            }
        }.also { error -> assertTrue(error.message.orEmpty().contains("in use")) }
    }

    private suspend fun connect() {
        server.enqueueJson(server.sessionJson())
        client.connect(server.url("/").toString(), Credentials.Basic("user", "pass"))
        server.takeRequest()
    }

    private fun enqueue(method: String, result: String) {
        server.enqueueJson(
            """
            {
              "methodResponses": [["$method", $result, "0"]]
            }
            """.trimIndent(),
        )
    }

    private fun requestArguments(): JsonObject = Json
        .parseToJsonElement(server.takeRequest().body?.utf8().orEmpty())
        .jsonObject
        .getValue("methodCalls")
        .jsonArray
        .single()
        .jsonArray[1]
        .jsonObject

    private fun json(value: String): JsonObject = Json.parseToJsonElement(value).jsonObject
}

private fun JsonObject.objectValue(name: String): JsonObject? = get(name) as? JsonObject

private fun JsonObject.string(name: String): String? = get(name)?.jsonPrimitive?.content

private fun JsonObject.boolean(name: String): Boolean? =
    get(name)?.jsonPrimitive?.content?.toBooleanStrictOrNull()

private fun JsonObject.arrayStrings(name: String): List<String> =
    get(name)?.jsonArray?.map { it.jsonPrimitive.content }.orEmpty()
