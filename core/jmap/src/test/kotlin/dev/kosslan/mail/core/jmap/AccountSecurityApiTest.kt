package dev.kosslan.mail.core.jmap

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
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
import org.junit.jupiter.api.Test

class AccountSecurityApiTest {
    private lateinit var server: MockWebServer
    private lateinit var client: JmapClient
    private lateinit var api: AccountSecurityApi

    @BeforeEach
    fun setUp() {
        server = MockWebServer()
        server.start()
        client = JmapClient(OkHttpClient())
        api = AccountSecurityApi(client)
    }

    @AfterEach
    fun tearDown() {
        server.close()
    }

    @Test
    fun `absent Stalwart capability gates account security`() = runTest {
        connect(stalwartSupported = false)

        assertFalse(api.isSupported)
        val error = runCatching { api.getOverview() }.exceptionOrNull()
        assertTrue(error is UnsupportedOperationException)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun `Stalwart v1 advertises account security capability only on the account`() = runTest {
        server.enqueueJson(
            checkNotNull(
                javaClass.getResource(
                    "/stalwart/account-security-account-capability-session.json",
                ),
            ).readText(),
        )

        client.connect(server.url("/").toString(), Credentials.Basic("user", "pass"))

        assertTrue(api.isSupported)
        assertEquals("account-1", api.accountId)
    }

    @Test
    fun `loads password totp credentials and account settings`() = runTest {
        connect()
        enqueueOverviewResponses()

        val overview = api.getOverview()

        assertTrue(overview.otpEnabled)
        assertEquals("Ada", overview.displayName)
        assertEquals(EncryptionAtRest.AES_256, overview.encryptionAtRest)
        assertEquals(listOf("192.0.2.4"), overview.appPasswords.single().allowedIps)
        assertEquals(listOf("198.51.100.0/24"), overview.apiKeys.single().allowedIps)
        assertOverviewRequest(requestEnvelope())
        requestEnvelope()
    }

    private fun assertOverviewRequest(firstEnvelope: kotlinx.serialization.json.JsonObject) {
        assertEquals(
            setOf(JmapCapabilities.CORE, JmapCapabilities.STALWART),
            firstEnvelope
                .getValue("using")
                .jsonArray
                .map { it.jsonPrimitive.content }
                .toSet(),
        )
        firstEnvelope
            .getValue("methodCalls")
            .jsonArray
            .forEach { call ->
                assertEquals(
                    "security-account",
                    call.jsonArray[1].jsonObject["accountId"]?.jsonPrimitive?.content,
                )
            }
    }

    @Test
    fun `password and totp updates use the singleton patch`() = runTest {
        connect()
        repeat(3) {
            server.enqueueJson(
                """{"methodResponses":[["x:AccountPassword/set",{"updated":{"singleton":null}},"0"]]}""",
            )
        }

        api.changePassword("old-password", "new-password")
        var patch = singletonUpdate(requestEnvelope())
        assertEquals("old-password", patch["currentSecret"]?.jsonPrimitive?.content)
        assertEquals("new-password", patch["secret"]?.jsonPrimitive?.content)

        api.enableTotp("password", "otpauth://totp/Stalwart%3Aada", "123456")
        patch = singletonUpdate(requestEnvelope())
        assertEquals("password", patch["currentSecret"]?.jsonPrimitive?.content)
        assertEquals(
            "otpauth://totp/Stalwart%3Aada",
            patch["otpAuth"]
                ?.jsonObject
                ?.get("otpUrl")
                ?.jsonPrimitive
                ?.content,
        )
        assertEquals(
            "123456",
            patch["otpAuth"]
                ?.jsonObject
                ?.get("otpCode")
                ?.jsonPrimitive
                ?.content,
        )

        api.disableTotp("password")
        patch = singletonUpdate(requestEnvelope())
        assertEquals(
            JsonNull,
            patch["otpAuth"]
                ?.jsonObject
                ?.get("otpUrl"),
        )
    }

    @Test
    fun `blank display name clears Stalwart setting with explicit null`() = runTest {
        connect()
        server.enqueueJson(
            """{"methodResponses":[["x:AccountSettings/set",{"updated":{"singleton":null}},"0"]]}""",
        )

        api.updateDisplayName("")

        assertEquals(JsonNull, singletonUpdate(requestEnvelope())["description"])
    }

    @Test
    fun `creates and removes both credential kinds`() = runTest {
        connect()
        for (wireType in listOf("AppPassword", "ApiKey")) {
            server.enqueueJson(
                """
                {
                  "methodResponses":[
                    ["x:$wireType/set",{
                      "created":{"new-credential":{"id":"created-$wireType","secret":"secret-$wireType"}}
                    },"0"]
                  ]
                }
                """.trimIndent(),
            )
            server.enqueueJson(
                """
                {
                  "methodResponses":[
                    ["x:$wireType/set",{"destroyed":["created-$wireType"]},"0"]
                  ]
                }
                """.trimIndent(),
            )
        }

        for (kind in AccountCredentialKind.entries) {
            val created =
                api.createCredential(
                    kind,
                    AccountCredentialInput(
                        description = "Laptop",
                        expiresAt = "2027-01-01T00:00:00Z",
                        allowedIps = listOf("192.0.2.4", "198.51.100.0/24"),
                    ),
                )
            assertCreateRequest(kind, requestEnvelope())
            assertEquals("created-${kind.wireType}", created.id)
            assertEquals("secret-${kind.wireType}", created.secret)

            api.removeCredential(kind, created.id)
            assertEquals(created.id, destroyedId(requestEnvelope()))
        }
    }

    @Test
    fun `surfaces typed set failures`() {
        val error =
            assertThrows(MethodErrorException::class.java) {
                runTest {
                    connect()
                    server.enqueueJson(
                        """
                        {
                          "methodResponses":[
                            ["x:AccountPassword/set",{
                              "notUpdated":{
                                "singleton":{
                                  "type":"forbidden",
                                  "description":"Current password is incorrect"
                                }
                              }
                            },"0"]
                          ]
                        }
                        """.trimIndent(),
                    )
                    api.changePassword("wrong", "new-password")
                }
            }

        assertEquals("forbidden", error.type)
        assertTrue(error.message.orEmpty().contains("Current password"))
    }

    private suspend fun connect(stalwartSupported: Boolean = true) {
        val capability =
            if (stalwartSupported) {
                ""","urn:stalwart:jmap":{}"""
            } else {
                ""
            }
        val primary =
            if (stalwartSupported) {
                """
                "urn:ietf:params:jmap:mail":"mail-account",
                "urn:stalwart:jmap":"security-account"
                """.trimIndent()
            } else {
                """"urn:ietf:params:jmap:mail":"mail-account""""
            }
        server.enqueueJson(
            server.sessionJson(
                primaryAccounts = primary,
                accounts =
                    """
                    "mail-account":{
                      "name":"user@example.com",
                      "isPersonal":true,
                      "isReadOnly":false
                    },
                    "security-account":{
                      "name":"security@example.com",
                      "isPersonal":true,
                      "isReadOnly":false
                    }
                    """.trimIndent(),
                additionalCapabilities = capability.removePrefix(","),
            ),
        )
        client.connect(server.url("/").toString(), Credentials.Basic("user", "pass"))
        server.takeRequest()
    }

    private fun enqueueOverviewResponses() {
        server.enqueueJson(
            """
            {
              "methodResponses":[
                ["x:AccountPassword/get",{
                  "accountId":"security-account",
                  "list":[{"id":"singleton","secret":"****","otpAuth":{"otpUrl":"otpauth://totp/x"}}]
                },"0"],
                ["x:AppPassword/query",{"accountId":"security-account","ids":["app-1"]},"1"],
                ["x:ApiKey/query",{"accountId":"security-account","ids":["key-1"]},"2"],
                ["x:AccountSettings/get",{
                  "accountId":"security-account",
                  "list":[{
                    "id":"singleton",
                    "description":"Ada",
                    "encryptionAtRest":{"@type":"Aes256"}
                  }]
                },"3"]
              ]
            }
            """.trimIndent(),
        )
        server.enqueueJson(
            """
            {
              "methodResponses":[
                ["x:AppPassword/get",{
                  "list":[{
                    "id":"app-1",
                    "description":"Phone",
                    "createdAt":"2026-07-01T00:00:00Z",
                    "expiresAt":null,
                    "allowedIps":{"192.0.2.4":true}
                  }]
                },"0"],
                ["x:ApiKey/get",{
                  "list":[{
                    "id":"key-1",
                    "description":"Backup",
                    "createdAt":"2026-07-02T00:00:00Z",
                    "allowedIps":["198.51.100.0/24"]
                  }]
                },"1"]
              ]
            }
            """.trimIndent(),
        )
    }

    private fun assertCreateRequest(
        kind: AccountCredentialKind,
        envelope: kotlinx.serialization.json.JsonObject,
    ) {
        val createCall = envelope.getValue("methodCalls").jsonArray.single().jsonArray
        assertEquals(kind.setMethodName, createCall[0].jsonPrimitive.content)
        val create =
            createCall[1]
                .jsonObject
                .getValue("create")
                .jsonObject
                .getValue("new-credential")
                .jsonObject
        assertEquals("Laptop", create["description"]?.jsonPrimitive?.content)
        assertEquals(
            setOf("192.0.2.4", "198.51.100.0/24"),
            create
                .getValue("allowedIps")
                .jsonObject
                .keys,
        )
    }

    private fun destroyedId(envelope: kotlinx.serialization.json.JsonObject): String = envelope
        .getValue("methodCalls")
        .jsonArray
        .single()
        .jsonArray[1]
        .jsonObject
        .getValue("destroy")
        .jsonArray
        .single()
        .jsonPrimitive
        .content

    private fun requestEnvelope() = Json
        .parseToJsonElement(server.takeRequest().body?.utf8().orEmpty())
        .jsonObject

    private fun singletonUpdate(envelope: kotlinx.serialization.json.JsonObject) = envelope
        .getValue("methodCalls")
        .jsonArray
        .single()
        .jsonArray[1]
        .jsonObject
        .getValue("update")
        .jsonObject
        .getValue("singleton")
        .jsonObject
}
