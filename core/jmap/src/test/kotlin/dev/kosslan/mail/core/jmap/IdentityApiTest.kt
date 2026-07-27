package dev.kosslan.mail.core.jmap

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class IdentityApiTest {
    private lateinit var server: MockWebServer
    private lateinit var client: JmapClient
    private lateinit var api: IdentityApi

    @BeforeEach
    fun setUp() {
        server = MockWebServer()
        server.start()
        client = JmapClient(OkHttpClient())
        api = IdentityApi(client)
    }

    @AfterEach
    fun tearDown() {
        server.close()
    }

    @Test
    fun `should fetch identities`() = runTest {
        connect()
        server.enqueueJson(
            """
            {
              "methodResponses": [["Identity/get", {
                "list": [{"id": "id-1", "name": "Me", "email": "me@example.com"}]
              }, "0"]]
            }
            """.trimIndent(),
        )

        val result = api.getIdentities()

        val envelope = requestEnvelope()
        assertEquals(listOf("id-1"), result.map(IdentityDto::id))
        val call = envelope.getValue("methodCalls").jsonArray.single().jsonArray
        assertEquals("Identity/get", call[0].jsonPrimitive.content)
        assertEquals("acc-1", call[1].jsonObject["accountId"]?.jsonPrimitive?.content)
        assertEquals(
            setOf(JmapCapabilities.CORE, JmapCapabilities.SUBMISSION),
            envelope
                .getValue("using")
                .jsonArray
                .map { it.jsonPrimitive.content }
                .toSet(),
        )
    }

    @Test
    fun `accepts nullable RFC 8621 identity address lists`() = runTest {
        connect()
        server.enqueueJson(
            """
            {
              "methodResponses": [["Identity/get", {
                "list": [{
                  "id": "id-1",
                  "name": "Me",
                  "email": "me@example.com",
                  "replyTo": null,
                  "bcc": null
                }]
              }, "0"]]
            }
            """.trimIndent(),
        )

        val identity = api.getIdentities().single()

        assertEquals(null, identity.replyTo)
        assertEquals(null, identity.bcc)
    }

    @Test
    fun `should create a new identity`() = runTest {
        connect()
        server.enqueueJson(
            """
            {
              "methodResponses": [["Identity/set", {
                "created": {
                  "new-identity": {
                    "id": "id-new",
                    "name": "Work",
                    "email": "work@example.com"
                  }
                }
              }, "0"]]
            }
            """.trimIndent(),
        )

        val created =
            api.createIdentity(
                IdentityCreate(name = "Work", email = "work@example.com"),
            )

        assertEquals("id-new", created.id)
        assertEquals("Work", created.name)
    }

    @Test
    fun `should update identity fields`() = runTest {
        connect()
        server.enqueueJson(
            """{"methodResponses":[["Identity/set",{"updated":{"id-1":null}},"0"]]}""",
        )

        api.updateIdentity("id-1", IdentityPatch(name = "Updated Name"))

        val update = requestArguments().getValue("update").jsonObject
        assertEquals(
            "Updated Name",
            update.getValue("id-1").jsonObject["name"]?.jsonPrimitive?.content,
        )
    }

    @Test
    fun `should destroy an identity`() = runTest {
        connect()
        server.enqueueJson(
            """{"methodResponses":[["Identity/set",{"destroyed":["id-1"]},"0"]]}""",
        )

        api.deleteIdentity("id-1")

        assertEquals(
            "id-1",
            requestArguments()
                .getValue("destroy")
                .jsonArray
                .single()
                .jsonPrimitive
                .content,
        )
    }

    private suspend fun connect() {
        server.enqueueJson(server.sessionJson())
        client.connect(server.url("/").toString(), Credentials.Basic("user", "pass"))
        server.takeRequest()
    }

    private fun requestArguments() = requestEnvelope()
        .getValue("methodCalls")
        .jsonArray
        .single()
        .jsonArray[1]
        .jsonObject

    private fun requestEnvelope() = Json
        .parseToJsonElement(server.takeRequest().body?.utf8().orEmpty())
        .jsonObject
}
