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
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class SubmissionApiTest {
    private lateinit var server: MockWebServer
    private lateinit var client: JmapClient
    private lateinit var api: SubmissionApi

    @BeforeEach
    fun setUp() {
        server = MockWebServer()
        server.start()
        client = JmapClient(OkHttpClient())
        api = SubmissionApi(client)
    }

    @AfterEach
    fun tearDown() {
        server.close()
    }

    @Test
    fun `should create email and submission in one request`() = runTest {
        connect()
        enqueueSendResponse()

        api.sendEmail(
            email =
                OutgoingEmail(
                    from = listOf(EmailAddressDto(email = "me@example.com")),
                    to = listOf(EmailAddressDto(email = "you@example.com")),
                    subject = "Hello",
                    textBody = "Hi there",
                ),
            identityId = "identity-1",
            sentMailboxId = "sent-mb",
        )

        val calls = requestCalls()
        assertEquals(2, calls.size)
        assertEquals("Email/set", calls[0].jsonArray[0].jsonPrimitive.content)
        assertEquals("EmailSubmission/set", calls[1].jsonArray[0].jsonPrimitive.content)
        val submission =
            calls[1]
                .jsonArray[1]
                .jsonObject
                .getValue("create")
                .jsonObject
                .getValue("sub-1")
                .jsonObject
        assertEquals("#draft", submission["emailId"]?.jsonPrimitive?.content)
    }

    @Test
    fun `should use htmlBody when provided`() = runTest {
        connect()
        enqueueSendResponse()

        api.sendEmail(
            email =
                OutgoingEmail(
                    from = listOf(EmailAddressDto(email = "me@example.com")),
                    to = listOf(EmailAddressDto(email = "you@example.com")),
                    subject = "Hello",
                    htmlBody = "<p>Hi there</p>",
                ),
            identityId = "identity-1",
            sentMailboxId = "sent-mb",
        )

        val emailCreate = emailCreateArguments()
        assertEquals(
            "html",
            emailCreate
                .getValue("htmlBody")
                .jsonArray
                .single()
                .jsonObject["partId"]
                ?.jsonPrimitive
                ?.content,
        )
        assertEquals(
            "<p>Hi there</p>",
            emailCreate
                .getValue("bodyValues")
                .jsonObject
                .getValue("html")
                .jsonObject["value"]
                ?.jsonPrimitive
                ?.content,
        )
    }

    @Test
    fun `should set reply headers when inReplyTo is provided`() = runTest {
        connect()
        enqueueSendResponse()

        api.sendEmail(
            email =
                OutgoingEmail(
                    from = listOf(EmailAddressDto(email = "me@example.com")),
                    to = listOf(EmailAddressDto(email = "you@example.com")),
                    subject = "Re: Hello",
                    textBody = "replying",
                    inReplyTo = "<msg-1@example.com>",
                    references = "<msg-0@example.com> <msg-1@example.com>",
                ),
            identityId = "identity-1",
            sentMailboxId = "sent-mb",
        )

        val emailCreate = emailCreateArguments()
        assertEquals(
            "<msg-1@example.com>",
            emailCreate["header:In-Reply-To:asText"]?.jsonPrimitive?.content,
        )
        assertEquals(
            "<msg-0@example.com> <msg-1@example.com>",
            emailCreate["header:References:asText"]?.jsonPrimitive?.content,
        )
    }

    @Test
    fun `deferred send uses an explicit FUTURERELEASE envelope`() = runTest {
        connect()
        enqueueSendResponse()

        val result =
            api.sendEmail(
                email =
                    OutgoingEmail(
                        from = listOf(EmailAddressDto(email = "me@example.com")),
                        to = listOf(EmailAddressDto(email = "you@example.com")),
                        cc = listOf(EmailAddressDto(email = "copy@example.com")),
                        subject = "Later",
                        textBody = "Wait for it",
                    ),
                identityId = "identity-1",
                sentMailboxId = "sent-mb",
                holdForSeconds = 90.2,
            )

        val submission =
            requestCalls()[1]
                .jsonArray[1]
                .jsonObject
                .getValue("create")
                .jsonObject
                .getValue("sub-1")
                .jsonObject
        val envelope = submission.getValue("envelope").jsonObject
        assertEquals(
            "91",
            envelope
                .getValue("mailFrom")
                .jsonObject
                .getValue("parameters")
                .jsonObject["HOLDFOR"]
                ?.jsonPrimitive
                ?.content,
        )
        assertEquals(2, envelope.getValue("rcptTo").jsonArray.size)
        assertTrue(result.scheduled)
    }

    @Test
    fun `list scheduled filters canceled and past submissions and joins email details`() = runTest {
        connect(delayedSend = true)
        enqueueScheduledResponses()

        val scheduled = api.listScheduledEmails()

        assertEquals(listOf("sub-future"), scheduled.map(ScheduledEmail::emailSubmissionId))
        assertEquals("Future message", scheduled.single().subject)
        assertEquals("thread-1", scheduled.single().threadId)
        repeat(3) { server.takeRequest() }
    }

    @Test
    fun `list scheduled returns empty when FUTURERELEASE is unavailable`() = runTest {
        connect(delayedSend = false)

        assertFalse(client.hasDelayedSend())
        assertEquals(emptyList<ScheduledEmail>(), api.listScheduledEmails())
        assertEquals(0, server.requestCount - 1)
    }

    @Test
    fun `cancel scheduled send sets undoStatus canceled`() = runTest {
        connect(delayedSend = true)
        server.enqueueJson(
            """{"methodResponses":[["EmailSubmission/set",{"updated":{"sub-1":null}},"0"]]}""",
        )

        api.cancelScheduledSend("sub-1")

        val patch =
            requestCalls()
                .single()
                .jsonArray[1]
                .jsonObject
                .getValue("update")
                .jsonObject
                .getValue("sub-1")
                .jsonObject
        assertEquals("canceled", patch["undoStatus"]?.jsonPrimitive?.content)
    }

    private fun enqueueScheduledResponses() {
        enqueueScheduledQuery()
        enqueueScheduledSubmissions()
        enqueueScheduledEmailDetails()
    }

    private fun enqueueScheduledQuery() {
        server.enqueueJson(
            """
            {
              "methodResponses": [["EmailSubmission/query", {
                "ids": ["sub-future", "sub-canceled", "sub-past"]
              }, "0"]]
            }
            """.trimIndent(),
        )
    }

    private fun enqueueScheduledSubmissions() {
        server.enqueueJson(
            """
            {
              "methodResponses": [["EmailSubmission/get", {
                "list": [
                  {
                    "id": "sub-future",
                    "emailId": "e-future",
                    "identityId": "identity-1",
                    "sendAt": "2030-01-01T10:00:00Z",
                    "undoStatus": "pending"
                  },
                  {
                    "id": "sub-canceled",
                    "emailId": "e-canceled",
                    "identityId": "identity-1",
                    "sendAt": "2030-01-01T09:00:00Z",
                    "undoStatus": "canceled"
                  },
                  {
                    "id": "sub-past",
                    "emailId": "e-past",
                    "identityId": "identity-1",
                    "sendAt": "2020-01-01T09:00:00Z",
                    "undoStatus": "pending"
                  }
                ]
              }, "0"]]
            }
            """.trimIndent(),
        )
    }

    private fun enqueueScheduledEmailDetails() {
        server.enqueueJson(
            """
            {
              "methodResponses": [["Email/get", {
                "list": [{
                  "id": "e-future",
                  "threadId": "thread-1",
                  "subject": "Future message",
                  "to": [{"email": "you@example.com"}],
                  "from": [{"email": "me@example.com"}],
                  "preview": "Preview"
                }]
              }, "0"]]
            }
            """.trimIndent(),
        )
    }

    private suspend fun connect(delayedSend: Boolean = false) {
        val session =
            if (delayedSend) {
                server
                    .sessionJson()
                    .replace(
                        """"urn:ietf:params:jmap:mail": {}""",
                        """
                        "urn:ietf:params:jmap:mail": {},
                        "urn:ietf:params:jmap:submission": {
                          "maxDelayedSend": 86400,
                          "submissionExtensions": {"FUTURERELEASE": []}
                        }
                        """.trimIndent(),
                    )
            } else {
                server.sessionJson()
            }
        server.enqueueJson(session)
        client.connect(server.url("/").toString(), Credentials.Basic("user", "pass"))
        server.takeRequest()
    }

    @Test
    fun `should save a draft with the draft keyword and destroy the replaced copy`() = runTest {
        connect()
        server.enqueueJson(
            """
            {
              "methodResponses": [
                ["Email/set", {
                  "created": {"draft": {"id": "e-new"}},
                  "destroyed": ["e-old"]
                }, "0"]
              ]
            }
            """.trimIndent(),
        )

        val created =
            api.saveDraft(
                email =
                    OutgoingEmail(
                        from = listOf(EmailAddressDto(email = "me@example.com")),
                        to = listOf(EmailAddressDto(email = "you@example.com")),
                        subject = "Half written",
                        textBody = "So far",
                    ),
                draftMailboxId = "drafts-mb",
                replaceEmailId = "e-old",
            )

        assertEquals("e-new", created)
        val calls = requestCalls()
        assertEquals(1, calls.size)
        assertEquals("Email/set", calls[0].jsonArray[0].jsonPrimitive.content)
        val arguments = calls[0].jsonArray[1].jsonObject
        assertEquals(
            "e-old",
            arguments.getValue("destroy").jsonArray.single().jsonPrimitive.content,
        )
        val create = arguments.getValue("create").jsonObject.getValue("draft").jsonObject
        assertEquals(
            "true",
            create.getValue("keywords").jsonObject["\$draft"]?.jsonPrimitive?.content,
        )
        assertEquals(
            "true",
            create.getValue("mailboxIds").jsonObject["drafts-mb"]?.jsonPrimitive?.content,
        )
    }

    private fun enqueueSendResponse() {
        server.enqueueJson(
            """
            {
              "methodResponses": [
                ["Email/set", {"created": {"draft": {"id": "e-new"}}}, "0"],
                ["EmailSubmission/set", {
                  "created": {"sub-1": {"id": "s-1", "emailId": "e-new"}}
                }, "1"]
              ]
            }
            """.trimIndent(),
        )
    }

    private fun emailCreateArguments() = requestCalls()[0]
        .jsonArray[1]
        .jsonObject
        .getValue("create")
        .jsonObject
        .getValue("draft")
        .jsonObject

    private fun requestCalls() = Json
        .parseToJsonElement(server.takeRequest().body?.utf8().orEmpty())
        .jsonObject
        .getValue("methodCalls")
        .jsonArray
}
