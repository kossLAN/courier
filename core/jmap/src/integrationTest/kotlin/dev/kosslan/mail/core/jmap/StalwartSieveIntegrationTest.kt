package dev.kosslan.mail.core.jmap

import java.util.UUID
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import okhttp3.OkHttpClient
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class StalwartSieveIntegrationTest {
    @Test
    fun `script activates and files mail and vacation round trips against Stalwart`() =
        runBlocking {
            val client = connectedClient()
            assertTrue(client.hasCapability(JmapCapabilities.SIEVE))
            assertTrue(client.hasCapability(JmapCapabilities.VACATION_RESPONSE))
            val sieve = SieveApi(client)
            val mail = MailApi(client)
            val originalActive = sieve.getScripts().firstOrNull(SieveScriptDto::isActive)
            val originalVacation = sieve.getVacationResponse()
            val suffix = UUID.randomUUID().toString()
            val mailboxName = "sieve-$suffix"
            val subject = "Android Mail Sieve $suffix"
            val content = filterScript(mailboxName, subject)
            var mailboxId: String? = null
            var scriptId: String? = null
            var outgoingId: String? = null
            var deliveredId: String? = null

            try {
                mailboxId = createMailbox(client, mailboxName)
                assertTrue(sieve.validateScript(content).isValid)
                val script = sieve.createScript("integration-$suffix", content)
                scriptId = script.id
                assertTrue(sieve.getScripts().single { it.id == script.id }.isActive)
                assertEquals(content, sieve.getScriptContent(script))

                val updatedContent = "# updated by integration test\r\n$content"
                assertTrue(sieve.validateScript(updatedContent).isValid)
                sieve.updateScript(script.id, updatedContent)
                val updated = sieve.getScripts().single { it.id == script.id }
                assertEquals(updatedContent, sieve.getScriptContent(updated))

                val identity = IdentityApi(client).getIdentities().first()
                val sent = mail.getMailboxes().list.first { it.role == "sent" }
                outgoingId =
                    SubmissionApi(client)
                        .sendEmail(
                            email =
                                OutgoingEmail(
                                    from = listOf(EmailAddressDto(identity.name, identity.email)),
                                    to = listOf(EmailAddressDto(email = identity.email)),
                                    subject = subject,
                                    textBody = "Sieve delivery integration test",
                                ),
                            identityId = identity.id,
                            sentMailboxId = sent.id,
                        ).emailId
                deliveredId = awaitDeliveredEmail(mail, mailboxId, subject)
                val delivered = mail.getEmails(listOf(deliveredId)).list.single()
                assertEquals(subject, delivered.subject)
                assertTrue(delivered.mailboxIds[mailboxId] == true)

                restoreActiveScript(sieve, originalActive)
                sieve.deleteScript(script.id)
                scriptId = null

                val vacation =
                    VacationResponseDto(
                        isEnabled = true,
                        fromDate = "2099-01-01T00:00:00Z",
                        toDate = "2099-01-02T00:00:00Z",
                        subject = "Integration vacation",
                        textBody = "Away during the integration test",
                    )
                sieve.setVacationResponse(vacation)
                assertEquals(vacation, sieve.getVacationResponse())
            } finally {
                runCatching { sieve.setVacationResponse(originalVacation) }
                runCatching { restoreActiveScript(sieve, originalActive) }
                scriptId?.let { id -> runCatching { sieve.deleteScript(id) } }
                listOfNotNull(deliveredId, outgoingId).distinct().forEach { id ->
                    runCatching { mail.destroyEmail(id) }
                }
                mailboxId?.let { id -> runCatching { destroyMailbox(client, id) } }
            }
        }

    private suspend fun awaitDeliveredEmail(
        mail: MailApi,
        mailboxId: String,
        subject: String,
    ): String = withTimeout(DELIVERY_TIMEOUT_MILLIS) {
        var deliveredId: String? = null
        while (deliveredId == null) {
            val ids = mail.queryEmails(mailboxId).ids
            if (ids.isNotEmpty()) {
                deliveredId =
                    mail
                        .getEmails(ids)
                        .list
                        .firstOrNull { it.subject == subject }
                        ?.id
            }
            if (deliveredId == null) delay(DELIVERY_POLL_MILLIS)
        }
        checkNotNull(deliveredId)
    }

    private suspend fun restoreActiveScript(sieve: SieveApi, original: SieveScriptDto?) {
        if (original == null) {
            sieve.deactivateScript()
        } else {
            sieve.activateScript(original.id)
        }
    }

    private suspend fun createMailbox(client: JmapClient, name: String): String {
        val response =
            client.request {
                call(
                    IntegrationMailboxSetMethod,
                    IntegrationMailboxSetArgs(
                        accountId = client.accountId,
                        create = mapOf(MAILBOX_CREATION_ID to IntegrationMailboxCreate(name)),
                    ),
                )
            }
        response.notCreated[MAILBOX_CREATION_ID]?.raiseIntegrationError()
        return response.created[MAILBOX_CREATION_ID]?.id
            ?: throw ProtocolException("Mailbox/set omitted the integration mailbox id")
    }

    private suspend fun destroyMailbox(client: JmapClient, id: String) {
        val response =
            client.request {
                call(
                    IntegrationMailboxSetMethod,
                    IntegrationMailboxSetArgs(
                        accountId = client.accountId,
                        destroy = listOf(id),
                    ),
                )
            }
        response.notDestroyed[id]?.raiseIntegrationError()
    }

    private suspend fun connectedClient(): JmapClient = JmapClient(OkHttpClient()).also { client ->
        client.connect(
            serverUrl = environment("STALWART_URL", SIEVE_SERVER_URL),
            credentials =
                Credentials.Basic(
                    username = environment("STALWART_TEST_USER", SIEVE_TEST_USER),
                    password = environment("STALWART_TEST_PASSWORD", SIEVE_TEST_PASSWORD),
                ),
        )
    }

    private fun filterScript(mailboxName: String, subject: String): String =
        """
        require ["fileinto"];
        if header :is "subject" "$subject" {
          fileinto "$mailboxName";
          stop;
        }

        """.trimIndent().replace("\n", "\r\n")

    private fun environment(name: String, default: String): String =
        System.getenv(name)?.takeIf(String::isNotBlank) ?: default
}

@Serializable
private data class IntegrationMailboxCreate(val name: String)

@Serializable
private data class IntegrationMailboxSetArgs(
    val accountId: String,
    val create: Map<String, IntegrationMailboxCreate>? = null,
    val destroy: List<String>? = null,
)

@Serializable
private data class IntegrationMailboxCreated(val id: String)

@Serializable
private data class IntegrationMailboxSetResponse(
    val created: Map<String, IntegrationMailboxCreated> = emptyMap(),
    val destroyed: List<String> = emptyList(),
    val notCreated: Map<String, JsonObject> = emptyMap(),
    val notDestroyed: Map<String, JsonObject> = emptyMap(),
)

private data object IntegrationMailboxSetMethod :
    JmapMethod<IntegrationMailboxSetArgs, IntegrationMailboxSetResponse> {
    override val name: String = "Mailbox/set"
    override val capability: String = JmapCapabilities.MAIL
    override val argumentsSerializer = IntegrationMailboxSetArgs.serializer()
    override val responseSerializer = IntegrationMailboxSetResponse.serializer()
}

private fun JsonObject.raiseIntegrationError(): Nothing {
    val type = get("type")?.toString()?.trim('"') ?: "serverFail"
    val description = get("description")?.toString()?.trim('"')
    throw MethodErrorException(type, description, this)
}

private const val MAILBOX_CREATION_ID = "integration-mailbox"
private const val DELIVERY_TIMEOUT_MILLIS = 15_000L
private const val DELIVERY_POLL_MILLIS = 250L
private const val SIEVE_SERVER_URL = "http://127.0.0.1:18080"
private const val SIEVE_TEST_USER = "organizer@android-mail.test"
private const val SIEVE_TEST_PASSWORD = "integration-password"
