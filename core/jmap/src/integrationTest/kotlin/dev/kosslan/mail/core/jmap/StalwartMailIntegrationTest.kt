package dev.kosslan.mail.core.jmap

import java.util.UUID
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class StalwartMailIntegrationTest {
    @Test
    fun `password sign in and email delta converge against Stalwart`() = runBlocking {
        val client = connectedClient()
        assertTrue(client.isConnected)
        val mail = MailApi(client)
        val mailboxes = mail.getMailboxes().list
        val inbox = mailboxes.first { it.role == "inbox" }
        val sent = mailboxes.first { it.role == "sent" }
        val baselineQuery = mail.queryEmails(inbox.id)
        val baselineEmailState = mail.getEmails(emptyList()).state
        val identity = IdentityApi(client).getIdentities().first()
        val subject = "Android Mail delta ${UUID.randomUUID()}"
        var outgoingId: String? = null
        var deliveredId: String? = null

        try {
            outgoingId =
                SubmissionApi(client)
                    .sendEmail(
                        email =
                            OutgoingEmail(
                                from = listOf(EmailAddressDto(identity.name, identity.email)),
                                to = listOf(EmailAddressDto(email = identity.email)),
                                subject = subject,
                                textBody = "Delta convergence integration test",
                            ),
                        identityId = identity.id,
                        sentMailboxId = sent.id,
                    ).emailId
            deliveredId = awaitDeliveredEmail(mail, inbox.id, subject)

            val delta =
                mail.syncEmailDeltas(
                    mailboxId = inbox.id,
                    sinceQueryState = baselineQuery.queryState,
                    sinceEmailState = baselineEmailState,
                )

            assertNotNull(delta)
            val converged = checkNotNull(delta)
            assertTrue(converged.added.any { it.id == deliveredId })
            assertTrue(converged.changedEmails.any { it.id == deliveredId })
        } finally {
            listOfNotNull(deliveredId, outgoingId).distinct().forEach { id ->
                runCatching { mail.destroyEmail(id) }
            }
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
            if (deliveredId == null) {
                delay(DELIVERY_POLL_MILLIS)
            }
        }
        checkNotNull(deliveredId)
    }

    private suspend fun connectedClient(): JmapClient = JmapClient(OkHttpClient()).also { client ->
        client.connect(
            serverUrl = environment("STALWART_URL", MAIL_SERVER_URL),
            credentials =
                Credentials.Basic(
                    username = environment("STALWART_TEST_USER", MAIL_TEST_USER),
                    password = environment("STALWART_TEST_PASSWORD", MAIL_TEST_PASSWORD),
                ),
        )
    }

    private fun environment(name: String, default: String): String =
        System.getenv(name)?.takeIf(String::isNotBlank) ?: default
}

private const val MAIL_SERVER_URL = "http://127.0.0.1:18080"
private const val MAIL_TEST_USER = "organizer@android-mail.test"
private const val MAIL_TEST_PASSWORD = "integration-password"
private const val DELIVERY_TIMEOUT_MILLIS = 20_000L
private const val DELIVERY_POLL_MILLIS = 250L
