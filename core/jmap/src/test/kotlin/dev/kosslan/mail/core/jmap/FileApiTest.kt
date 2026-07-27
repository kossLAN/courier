package dev.kosslan.mail.core.jmap

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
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

class FileApiTest {
    private lateinit var server: MockWebServer
    private lateinit var client: JmapClient
    private lateinit var api: FileApi

    @BeforeEach
    fun setUp() {
        server = MockWebServer()
        server.start()
        client = JmapClient(OkHttpClient())
        api = FileApi(client)
    }

    @AfterEach
    fun tearDown() {
        server.close()
    }

    @Test
    @DisplayName("treats blob-less nodes as folders and anything with a blob as a file")
    fun treatsBloblessNodesAsFolders() {
        assertTrue(FileNodeDto(id = "folder", name = "Folder", blobId = null).isFolder)
        assertFalse(
            FileNodeDto(id = "legacy", name = "Legacy", type = "d", blobId = "blob-1").isFolder,
        )
    }

    @Test
    @DisplayName("creates a real container node: no blobId/type/size, parentId set")
    fun createsRealContainerNode() = runTest {
        connect()
        enqueue(
            "FileNode/set",
            """{"accountId":"acc-1","created":{"new-dir":{"id":"f1"}}}""",
        )

        api.createFolder("Docs", "parent-1")

        val create = requestArguments().objectValue("create")?.objectValue("new-dir")
        assertEquals("Docs", create?.string("name"))
        assertEquals("parent-1", create?.string("parentId"))
        assertFalse("blobId" in create.orEmpty())
        assertFalse("type" in create.orEmpty())
        assertFalse("size" in create.orEmpty())
    }

    @Test
    @DisplayName("omits parentId at the root")
    fun omitsParentIdAtRoot() = runTest {
        connect()
        enqueue(
            "FileNode/set",
            """{"accountId":"acc-1","created":{"new-dir":{"id":"f1"}}}""",
        )

        api.createFolder("Docs", null)

        val create = requestArguments().objectValue("create")?.objectValue("new-dir")
        assertEquals(setOf("name"), create?.keys)
    }

    @Test
    @DisplayName("lets the server cascade into folder children")
    fun letsServerCascadeFolderChildren() = runTest {
        connect()
        enqueue("FileNode/set", """{"accountId":"acc-1","destroyed":["f1"]}""")

        api.deleteFileNodes(listOf("f1"))

        val arguments = requestArguments()
        assertEquals(listOf("f1"), arguments.arrayStrings("destroy"))
        assertTrue(arguments.boolean("onDestroyRemoveChildren") == true)
    }

    @Test
    @DisplayName("throws when the server refuses a destroy")
    fun throwsWhenServerRefusesDestroy() {
        assertThrows(JmapException::class.java) {
            runTest {
                connect()
                enqueue(
                    "FileNode/set",
                    """
                    {
                      "accountId":"acc-1",
                      "notDestroyed":{"f1":{"description":"forbidden"}}
                    }
                    """.trimIndent(),
                )
                api.deleteFileNodes(listOf("f1"))
            }
        }.also { error -> assertTrue(error.message.orEmpty().contains("forbidden")) }
    }

    @Test
    @DisplayName(
        "patches shareWith/{principalId} and requests the principals:owner capability",
    )
    fun patchesShareAndRequestsOwnerCapability() = runTest {
        connect()
        enqueue("FileNode/set", """{"accountId":"acc-1","updated":{"node-1":null}}""")
        val rights =
            FileNodeRightsDto(
                mayRead = true,
                mayAddChildren = false,
                mayRename = false,
                mayDelete = false,
                mayModifyContent = false,
                mayShare = false,
            )

        api.setFileNodeShare("node-1", "principal-2", rights)

        val envelope = requestEnvelope()
        val update =
            envelope
                .methodArguments()
                .objectValue("update")
                ?.objectValue("node-1")
        assertEquals(
            rights,
            Json.decodeFromJsonElement(
                FileNodeRightsDto.serializer(),
                update!!.getValue("shareWith/principal-2"),
            ),
        )
        assertTrue(
            envelope
                .getValue("using")
                .jsonArray
                .map { it.jsonPrimitive.content }
                .contains(JmapCapabilities.PRINCIPALS_OWNER),
        )
    }

    @Test
    @DisplayName("sends null rights to revoke access")
    fun sendsNullRightsToRevokeAccess() = runTest {
        connect()
        enqueue("FileNode/set", """{"accountId":"acc-1","updated":{"node-1":null}}""")

        api.setFileNodeShare("node-1", "principal-2", null)

        val patch =
            requestArguments()
                .objectValue("update")
                ?.objectValue("node-1")
        assertTrue(patch?.get("shareWith/principal-2").toString() == "null")
    }

    @Test
    @DisplayName("throws when the server rejects or does not confirm the update")
    fun throwsWhenShareUpdateNotConfirmed() {
        assertThrows(JmapException::class.java) {
            runTest {
                connect()
                enqueue(
                    "FileNode/set",
                    """
                    {
                      "accountId":"acc-1",
                      "notUpdated":{"node-1":{"description":"no mayShare right"}}
                    }
                    """.trimIndent(),
                )
                api.setFileNodeShare("node-1", "p2", null)
            }
        }.also { error -> assertTrue(error.message.orEmpty().contains("no mayShare right")) }

        assertThrows(ProtocolException::class.java) {
            runTest {
                enqueue("FileNode/set", """{"accountId":"acc-1"}""")
                api.setFileNodeShare("node-1", "p2", null)
            }
        }.also {
            assertTrue(it.message.orEmpty().contains("Server did not confirm the share update"))
        }
    }

    @Test
    @DisplayName("namespaces ids of nodes from other principals and tags them isShared")
    fun namespacesNodesFromOtherPrincipals() = runTest {
        connect(
            accounts =
                """
                "acc-1":{"name":"me@example.com","isPersonal":true,"isReadOnly":false},
                "acc-2":{"name":"Team","isPersonal":false,"isReadOnly":false}
                """.trimIndent(),
        )
        enqueue(
            "FileNode/get",
            """
            {
              "accountId":"acc-1",
              "list":[{"id":"own-1","name":"mine.txt","parentId":null,"blobId":"b1"}]
            }
            """.trimIndent(),
        )
        enqueue(
            "FileNode/get",
            """
            {
              "accountId":"acc-2",
              "list":[
                {"id":"s1","name":"Shared Folder","parentId":null,"blobId":null},
                {"id":"s2","name":"inside.txt","parentId":"s1","blobId":"b2"}
              ]
            }
            """.trimIndent(),
        )

        val nodes = api.getAllFileNodesAcrossAccounts()

        assertEquals(3, nodes.size)
        assertFalse(nodes.single { it.id == "own-1" }.isShared)
        val folder = nodes.single { it.name == "Shared Folder" }
        assertEquals("acc-2:s1", folder.id)
        assertTrue(folder.isShared)
        assertEquals("acc-2", folder.accountId)
        assertEquals("Team", folder.accountName)
        assertEquals("acc-2:s1", nodes.single { it.name == "inside.txt" }.parentId)
    }

    @Test
    @DisplayName("skips personal accounts without the filenode capability")
    fun skipsPersonalAccountsWithoutFileCapability() = runTest {
        connect(
            accounts =
                """
                "acc-1":{"name":"me@example.com","isPersonal":true,"isReadOnly":false},
                "acc-3":{"name":"other personal","isPersonal":true,"isReadOnly":false}
                """.trimIndent(),
        )
        enqueue("FileNode/get", """{"accountId":"acc-1","list":[]}""")

        api.getAllFileNodesAcrossAccounts()

        assertEquals("acc-1", requestArguments().string("accountId"))
        assertEquals(0, server.requestCount - 2)
    }

    @Test
    @DisplayName("routes shared blobs to the owning account")
    fun routesSharedBlobsToOwningAccount() = runTest {
        connect()

        val url =
            api.getFileNodeDownloadUrl(
                FileNodeDto(
                    id = "acc-2:s2",
                    name = "inside.txt",
                    type = "text/plain",
                    blobId = "b2",
                    accountId = "acc-2",
                ),
            )

        assertTrue(url.contains("/download/acc-2/b2/"))
    }

    @Test
    @DisplayName("queries then gets via back-reference")
    fun queriesThenGetsViaBackReference() = runTest {
        connect()
        server.enqueueJson(
            """
            {
              "methodResponses":[
                ["Principal/query",{"accountId":"acc-1","ids":["p1"]},"0"],
                ["Principal/get",{
                  "accountId":"acc-1",
                  "list":[{"id":"p1","name":"other","type":"individual"}]
                },"1"]
              ]
            }
            """.trimIndent(),
        )

        val principals = api.getPrincipals()

        assertEquals(
            listOf(PrincipalDto(id = "p1", name = "other", type = "individual")),
            principals,
        )
        val calls = requestEnvelope().getValue("methodCalls").jsonArray
        assertEquals("Principal/query", calls[0].jsonArray[0].jsonPrimitive.content)
        assertEquals("Principal/get", calls[1].jsonArray[0].jsonPrimitive.content)
        assertEquals(
            ResultReference("0", "Principal/query", "/ids"),
            Json.decodeFromJsonElement(
                ResultReference.serializer(),
                calls[1].jsonArray[1].jsonObject.getValue("#ids"),
            ),
        )
    }

    @Test
    @DisplayName("returns empty when the server lacks the principals capability")
    fun returnsEmptyWithoutPrincipalsCapability() = runTest {
        connect(includePrincipals = false)

        assertEquals(emptyList<PrincipalDto>(), api.getPrincipals())
        assertEquals(1, server.requestCount)
    }

    @Test
    fun `gets storage quota with ids null`() = runTest {
        connect()
        enqueue(
            "Quota/get",
            """
            {
              "accountId":"acc-1",
              "list":[
                {
                  "id":"storage",
                  "resourceType":"octets",
                  "used":25,
                  "hardLimit":100
                }
              ]
            }
            """.trimIndent(),
        )

        assertEquals(
            listOf(QuotaDto("storage", "octets", 25, 100)),
            api.getQuotas(),
        )
        assertTrue(requestArguments()["ids"].toString() == "null")
    }

    @Test
    fun `moving to root sends an explicit null parent`() = runTest {
        connect()
        enqueue("FileNode/set", """{"accountId":"acc-1","updated":{"node-1":null}}""")

        api.moveFileNode("node-1", null)

        val patch =
            requestArguments()
                .objectValue("update")
                ?.objectValue("node-1")
        assertTrue(patch?.get("parentId").toString() == "null")
    }

    private suspend fun connect(
        accounts: String =
            """
            "acc-1":{"name":"me@example.com","isPersonal":true,"isReadOnly":false}
            """.trimIndent(),
        includePrincipals: Boolean = true,
    ) {
        val principalCapabilities =
            if (includePrincipals) {
                """
                "urn:ietf:params:jmap:principals":{},
                "urn:ietf:params:jmap:principals:owner":{}
                """.trimIndent()
            } else {
                ""
            }
        server.enqueueJson(
            server.sessionJson(
                primaryAccounts =
                    """
                    "urn:ietf:params:jmap:mail":"acc-1",
                    "urn:ietf:params:jmap:core":"acc-1",
                    "urn:ietf:params:jmap:filenode":"acc-1",
                    "urn:ietf:params:jmap:quota":"acc-1"
                    """.trimIndent(),
                accounts = accounts,
                additionalCapabilities =
                    listOf(
                        """"urn:ietf:params:jmap:filenode":{}""",
                        """"urn:ietf:params:jmap:quota":{}""",
                        principalCapabilities,
                    ).filter(String::isNotBlank).joinToString(",\n"),
            ),
        )
        client.connect(server.url("/").toString(), Credentials.Basic("user", "pass"))
        server.takeRequest()
    }

    private fun enqueue(method: String, result: String) {
        server.enqueueJson("""{"methodResponses":[["$method",$result,"0"]]}""")
    }

    private fun requestEnvelope(): JsonObject =
        Json.parseToJsonElement(server.takeRequest().body?.utf8().orEmpty()).jsonObject

    private fun requestArguments(): JsonObject = requestEnvelope().methodArguments()
}

private fun JsonObject.methodArguments(): JsonObject =
    getValue("methodCalls").jsonArray.first().jsonArray[1].jsonObject

private fun JsonObject.objectValue(name: String): JsonObject? = get(name) as? JsonObject

private fun JsonObject.string(name: String): String? = get(name)?.jsonPrimitive?.content

private fun JsonObject.boolean(name: String): Boolean? =
    get(name)?.jsonPrimitive?.content?.toBooleanStrictOrNull()

private fun JsonObject.arrayStrings(name: String): List<String> =
    (get(name) as? JsonArray)?.map { it.jsonPrimitive.content }.orEmpty()
