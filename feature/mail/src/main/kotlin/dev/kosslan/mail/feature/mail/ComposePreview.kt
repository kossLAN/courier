package dev.kosslan.mail.feature.mail

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import dev.kosslan.mail.core.model.EmailAddress
import dev.kosslan.mail.core.model.EmailTemplate
import dev.kosslan.mail.core.model.MailDraft
import dev.kosslan.mail.core.model.MailIdentity
import dev.kosslan.mail.core.ui.MailTheme
import java.time.Instant

@Preview(name = "Compose light", showBackground = true)
@Composable
private fun ComposeLightPreview() {
    MailTheme(darkTheme = false) {
        ComposeScreen(previewComposeState(), {}, {})
    }
}

@Preview(name = "Compose dark", showBackground = true)
@Composable
private fun ComposeDarkPreview() {
    MailTheme(darkTheme = true) {
        ComposeScreen(previewComposeState(), {}, {})
    }
}

internal fun previewComposeState(): ComposeUiState {
    val now = Instant.parse("2026-07-23T12:00:00Z")
    val identity =
        MailIdentity(
            id = "identity-1",
            name = "Alice",
            email = "alice@example.com",
        )
    return ComposeUiState(
        accountId = "account-1",
        draft =
            MailDraft(
                id = "draft-1",
                identityId = identity.id,
                from = EmailAddress(identity.name, identity.email),
                to = listOf(EmailAddress("Bob", "bob@example.com")),
                subject = "Project update",
                htmlBody = "<p>The release candidate is ready for review.</p>",
                textBody = "The release candidate is ready for review.",
                createdAt = now,
                updatedAt = now,
            ),
        toText = "bob@example.com",
        identities = listOf(identity),
        templates =
            listOf(
                EmailTemplate(
                    id = "template-1",
                    name = "Status update",
                    subject = "Weekly status",
                    body = "<p>All green.</p>",
                    createdAt = now,
                    updatedAt = now,
                ),
            ),
        isLoading = false,
    )
}
