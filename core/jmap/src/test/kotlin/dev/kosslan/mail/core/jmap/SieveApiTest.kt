package dev.kosslan.mail.core.jmap

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

class SieveApiTest {
    private lateinit var server: MockWebServer
    private lateinit var client: JmapClient
    private lateinit var api: SieveApi

    @BeforeEach
    fun setUp() {
        server = MockWebServer()
        server.start()
        client = JmapClient(OkHttpClient())
        api = SieveApi(client)
    }

    @AfterEach
    fun tearDown() {
        server.close()
    }

    @Test
    @DisplayName("uses the RFC 9661 account and combines global and per-account capabilities")
    fun usesSieveAccountAndCapabilities() = runTest {
        connect()
        enqueue(
            "SieveScript/get",
            """
            {
              "accountId":"acc-sieve",
              "list":[{"id":"s1","name":null,"blobId":"b1","isActive":false}]
            }
            """.trimIndent(),
        )

        val scripts = api.getScripts()

        assertEquals("acc-sieve", api.accountId)
        assertNull(scripts.single().name)
        assertEquals("acc-sieve", requestArguments().string("accountId"))
        assertEquals(
            SieveCapabilitiesDto(
                implementation = "Stalwart 0.16.7",
                maxSizeScriptName = 512,
                maxSizeScript = 65_536,
                maxNumberScripts = 20,
                maxNumberRedirects = 4,
                sieveExtensions = listOf("fileinto", "vacation"),
                notificationMethods = listOf("mailto"),
                externalLists = emptyList(),
            ),
            api.getCapabilities(),
        )
    }

    @Test
    @DisplayName("falls back to the mail account when no Sieve primary is advertised")
    fun fallsBackToMailAccount() = runTest {
        connect(includeSievePrimary = false)

        assertEquals("acc-mail", api.accountId)
    }

    @Test
    @DisplayName("uploads application/sieve and atomically creates and activates the script")
    fun createsAndActivatesScript() = runTest {
        connect()
        server.enqueueJson("""{"blobId":"blob-new","type":"application/sieve","size":5}""")
        enqueue(
            "SieveScript/set",
            """
            {
              "accountId":"acc-sieve",
              "created":{"new-script":{"id":"script-new","isActive":true}}
            }
            """.trimIndent(),
        )

        val script = api.createScript("Filters", "keep;")

        assertEquals(SieveScriptDto("script-new", "Filters", "blob-new", true), script)
        val upload = server.takeRequest()
        assertEquals("/upload/acc-sieve/", upload.url.encodedPath)
        assertEquals("application/sieve", upload.headers["Content-Type"])
        assertEquals("5", upload.headers["Content-Length"])
        assertEquals("keep;", upload.body?.utf8())
        val arguments = requestArguments()
        assertEquals("#new-script", arguments.string("onSuccessActivateScript"))
        val create = arguments.objectValue("create")?.objectValue("new-script")
        assertEquals("Filters", create?.string("name"))
        assertEquals("blob-new", create?.string("blobId"))
    }

    @Test
    @DisplayName("uploads and updates an existing script without rewriting its name")
    fun updatesScriptContent() = runTest {
        connect()
        server.enqueueJson("""{"blobId":"blob-next","type":"application/sieve","size":6}""")
        enqueue(
            "SieveScript/set",
            """{"accountId":"acc-sieve","updated":{"script-1":{"isActive":true}}}""",
        )

        api.updateScript("script-1", "discard;")

        server.takeRequest()
        val arguments = requestArguments()
        val patch = arguments.objectValue("update")?.objectValue("script-1")
        assertEquals(setOf("blobId"), patch?.keys)
        assertEquals("blob-next", patch?.string("blobId"))
        assertEquals("script-1", arguments.string("onSuccessActivateScript"))
    }

    @Test
    @DisplayName("requires the server to confirm activation")
    fun requiresActivationConfirmation() {
        val error =
            assertThrows(ProtocolException::class.java) {
                runTest {
                    connect()
                    enqueue("SieveScript/set", """{"accountId":"acc-sieve"}""")
                    api.activateScript("missing")
                }
            }

        assertTrue(error.message.orEmpty().contains("did not confirm"))
    }

    @Test
    @DisplayName("deactivates the current script through the RFC 9661 set argument")
    fun deactivatesCurrentScript() = runTest {
        connect()
        enqueue(
            "SieveScript/set",
            """{"accountId":"acc-sieve","updated":{"script-1":{"isActive":false}}}""",
        )

        api.deactivateScript()

        assertEquals(true, requestArguments().boolean("onSuccessDeactivateScript"))
    }

    @Test
    @DisplayName("returns the server validation description for invalid Sieve")
    fun validatesScript() = runTest {
        connect()
        server.enqueueJson("""{"blobId":"bad-blob","type":"application/sieve","size":4}""")
        enqueue(
            "SieveScript/validate",
            """
            {
              "accountId":"acc-sieve",
              "error":{"type":"invalidSieve","description":"line 1: unexpected token"}
            }
            """.trimIndent(),
        )

        val result = api.validateScript("bad!")

        assertFalse(result.isValid)
        assertEquals(listOf("line 1: unexpected token"), result.errors)
        server.takeRequest()
        assertEquals("bad-blob", requestArguments().string("blobId"))
    }

    @Test
    @DisplayName("uses the VacationResponse account and accepts nullable RFC 8621 fields")
    fun getsVacationResponse() = runTest {
        connect()
        enqueue(
            "VacationResponse/get",
            """
            {
              "accountId":"acc-vacation",
              "list":[{
                "id":"singleton",
                "isEnabled":false,
                "fromDate":null,
                "toDate":null,
                "subject":null,
                "textBody":null,
                "htmlBody":null
              }]
            }
            """.trimIndent(),
        )

        val vacation = api.getVacationResponse()

        assertEquals(VacationResponseDto(), vacation)
        assertEquals("acc-vacation", requestArguments().string("accountId"))
    }

    @Test
    @DisplayName("updates every mutable VacationResponse field, including explicit null resets")
    fun setsVacationResponseWithoutImmutableId() = runTest {
        connect()
        enqueue(
            "VacationResponse/set",
            """{"accountId":"acc-vacation","updated":{"singleton":null}}""",
        )

        api.setVacationResponse(
            VacationResponseDto(
                isEnabled = true,
                fromDate = "2026-08-01T00:00:00Z",
                subject = "Away",
                textBody = "Back soon",
            ),
        )

        val arguments = requestArguments()
        assertEquals("acc-vacation", arguments.string("accountId"))
        val patch = arguments.objectValue("update")?.objectValue("singleton")
        assertFalse("id" in patch.orEmpty())
        assertEquals(true, patch?.boolean("isEnabled"))
        assertEquals("2026-08-01T00:00:00Z", patch?.string("fromDate"))
        assertEquals("Away", patch?.string("subject"))
        assertEquals("Back soon", patch?.string("textBody"))
        assertEquals(JsonNull, patch?.get("toDate"))
        assertEquals(JsonNull, patch?.get("htmlBody"))
    }

    @Test
    @DisplayName("surfaces a SieveScript set error with its typed code")
    fun surfacesSetError() {
        val error =
            assertThrows(MethodErrorException::class.java) {
                runTest {
                    connect()
                    enqueue(
                        "SieveScript/set",
                        """
                        {
                          "accountId":"acc-sieve",
                          "notDestroyed":{
                            "vacation":{
                              "type":"forbidden",
                              "description":"Use VacationResponse/set"
                            }
                          }
                        }
                        """.trimIndent(),
                    )
                    api.deleteScript("vacation")
                }
            }

        assertEquals("forbidden", error.type)
        assertTrue(error.message.orEmpty().contains("VacationResponse/set"))
    }

    private suspend fun connect(includeSievePrimary: Boolean = true) {
        val sievePrimary =
            if (includeSievePrimary) {
                ""","urn:ietf:params:jmap:sieve":"acc-sieve""""
            } else {
                ""
            }
        server.enqueueJson(
            server.sessionJson(
                primaryAccounts =
                    """
                    "urn:ietf:params:jmap:mail":"acc-mail",
                    "urn:ietf:params:jmap:core":"acc-mail",
                    "urn:ietf:params:jmap:vacationresponse":"acc-vacation"
                    $sievePrimary
                    """.trimIndent(),
                accounts =
                    """
                    "acc-mail":{
                      "name":"mail@example.com",
                      "isPersonal":true,
                      "isReadOnly":false
                    },
                    "acc-sieve":{
                      "name":"sieve@example.com",
                      "isPersonal":true,
                      "isReadOnly":false,
                      "accountCapabilities":{
                        "urn:ietf:params:jmap:sieve":{
                          "maxSizeScriptName":512,
                          "maxSizeScript":65536,
                          "maxNumberScripts":20,
                          "maxNumberRedirects":4,
                          "sieveExtensions":["fileinto","vacation"],
                          "notificationMethods":["mailto"],
                          "externalLists":null
                        }
                      }
                    },
                    "acc-vacation":{
                      "name":"vacation@example.com",
                      "isPersonal":true,
                      "isReadOnly":false
                    }
                    """.trimIndent(),
                additionalCapabilities =
                    """
                    "urn:ietf:params:jmap:sieve":{"implementation":"Stalwart 0.16.7"},
                    "urn:ietf:params:jmap:vacationresponse":{}
                    """.trimIndent(),
            ),
        )
        client.connect(server.url("/").toString(), Credentials.Basic("user", "pass"))
        server.takeRequest()
    }

    private fun enqueue(method: String, result: String) {
        server.enqueueJson("""{"methodResponses":[["$method",$result,"0"]]}""")
    }

    private fun requestArguments(): JsonObject = Json
        .parseToJsonElement(server.takeRequest().body?.utf8().orEmpty())
        .jsonObject
        .getValue("methodCalls")
        .jsonArray
        .first()
        .jsonArray[1]
        .jsonObject
}

private fun JsonObject.objectValue(name: String): JsonObject? = get(name) as? JsonObject

private fun JsonObject.string(name: String): String? = get(name)?.jsonPrimitive?.content

private fun JsonObject.boolean(name: String): Boolean? =
    get(name)?.jsonPrimitive?.content?.toBooleanStrictOrNull()
