package dev.kosslan.mail.core.jmap

/** Lightweight object state tokens used by the foreground polling fallback. */
public data class MailStateTokens(public val mailboxState: String, public val emailState: String)

/** Lightweight mail-state operations for one connected [JmapClient]. */
public class MailStateApi(private val client: JmapClient) {
    /**
     * Fetches current mailbox and email object state without downloading objects.
     *
     * Both probes are batched into one HTTP request so foreground fallback
     * polling remains lightweight.
     */
    public suspend fun getStateTokens(): MailStateTokens {
        val builder = JmapRequestBuilder()
        val mailboxCall =
            builder.call(
                MailboxGetMethod,
                MailboxGetArgs(accountId = client.accountId, ids = emptyList()),
            )
        val emailCall =
            builder.call(
                EmailGetMethod,
                EmailGetArgs(
                    accountId = client.accountId,
                    ids = emptyList(),
                    properties = listOf("id"),
                ),
            )
        val response = client.execute(builder.build())
        return MailStateTokens(
            mailboxState = response[mailboxCall].state,
            emailState = response[emailCall].state,
        )
    }
}
